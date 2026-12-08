package com.vivek.reclaim.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.vivek.reclaim.BlockActivity
import com.vivek.reclaim.R
import com.vivek.reclaim.WarningActivity
import com.vivek.reclaim.data.focus.FocusSilencer
import com.vivek.reclaim.data.focus.FocusTime
import com.vivek.reclaim.data.settings.SettingsRepository
import com.vivek.reclaim.data.usage.UsageStatsRepository
import com.vivek.reclaim.domain.BlockDecision
import com.vivek.reclaim.domain.FocusRules
import com.vivek.reclaim.domain.FocusSession
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BlockerEntryPoint {
    fun settings(): SettingsRepository
    fun usage(): UsageStatsRepository
    fun silencer(): FocusSilencer
}

/**
 * Watches which app is in front and sends you to [BlockActivity] once the daily limit is used up (PRD 5.3).
 *
 * - Heads-up: a few minutes before the limit, a small pop-up says how much you have used. Once a day.
 * - Instant block: once today's limit is reached the service remembers it, so opening a blocked app again redirects
 *   straight away without measuring anything.
 * - Privacy: it reads only the package name of the window that changed. The service config
 *   (res/xml/accessibility_service_config.xml) does not allow reading screen content at all.
 * - Battery: nothing runs while no blocked app is in front. While one is, usage is re-measured at most every
 *   15 seconds (FR-15), and the loop stops as soon as another app takes over.
 */
class BlockerAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var settings: SettingsRepository
    private lateinit var usage: UsageStatsRepository
    private lateinit var silencer: FocusSilencer

    // Mirrors of the saved settings, so an event never has to wait for a disk read.
    @Volatile private var blocked: Set<String> = emptySet()
    @Volatile private var limitMinutes: Int = 0
    @Volatile private var active: Boolean = false

    /** The phone's Settings app(s): the only place where Reclaim's Accessibility switch can be reached. */
    @Volatile private var settingsPackages: Set<String> = emptySet()

    /** The local date on which the limit was last found used up. Cleared whenever the limit or the apps change. */
    @Volatile private var reachedDate: LocalDate? = null

    /** The local date (yyyy-MM-dd) of the last heads-up, kept in step with the saved value. */
    @Volatile private var warnedDate: String? = null

    /** Windows that appear over an app without it having left: the status bar / shade and the keyboard. */
    @Volatile private var neutralPackages: Set<String> = setOf("com.android.systemui")

    private var monitorJob: Job? = null

    // ---- Focus sessions ----
    @Volatile private var focusSessions: List<FocusSession> = emptyList()

    /** Apps that stay open during any focus session: Reclaim, the home screen, calls, the keyboard and system bars. */
    @Volatile private var alwaysAllowed: Set<String> = emptySet()
    @Volatile private var bootCount: Int = -1
    private var focusJob: Job? = null
    private val allowList by lazy { FocusAllowList(this) }
    @Volatile private var lastWindowPkg: String? = null
    @Volatile private var lastWindowAt: Long = 0L

    /** The blocked app that is currently in front, so the block screen can name it. */
    @Volatile private var currentBlocked: String? = null

    /** True while our own Block screen is in front. The Block screen reports this itself, so it is always right. */
    private val blockScreenVisible: Boolean get() = BlockScreenState.resumed

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityState.connected = true
        BackupBlockerService.startIfAllowed(this)
        val entry = EntryPointAccessors.fromApplication(applicationContext, BlockerEntryPoint::class.java)
        settings = entry.settings()
        usage = entry.usage()
        silencer = entry.silencer()
        runCatching { KeepAliveNotification.show(this) }.onFailure { Log.w(TAG, "Could not show the keep-running notification", it) }
        neutralPackages = neutralPackages + keyboardPackages()
        settingsPackages = findSettingsPackages()
        bootCount = FocusTime.bootCount(this)
        alwaysAllowed = allowList.alwaysAllowed() + neutralPackages
        // The moment the real Block screen is in front, the backup panel (if any) has done its job.
        BlockScreenState.onShown = { mainHandler.post { hideOverlay() } }
        scope.launch {
            var lastConfig: Pair<Int, Set<String>>? = null
            settings.settings.collect { s ->
                val config = s.dailyLimitMinutes to s.blockedPackages
                // A different limit or app list means "reached" has to be worked out again.
                if (config != lastConfig) reachedDate = null
                lastConfig = config

                blocked = s.blockedPackages
                limitMinutes = s.dailyLimitMinutes
                active = BlockDecision.isActive(s.onboardingComplete, s.blockedPackages, s.dailyLimitMinutes)
                // ISO dates sort the same as calendar dates, so keeping the later one is safe against a slow write.
                warnedDate = listOfNotNull(warnedDate, s.limitWarningDate).maxOrNull()

                if (s.focusSessions != focusSessions) {
                    focusSessions = s.focusSessions
                    restartFocusWatcher()
                }
            }
        }
        restartFocusWatcher()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val className = event.className?.toString()

        // The last real app window seen: tells the focus watcher what is in front when no new event arrives.
        if (pkg !in neutralPackages && !(pkg == packageName && className == WarningActivity::class.java.name)) {
            lastWindowPkg = pkg
            lastWindowAt = System.currentTimeMillis()
        }

        if (pkg == packageName) {
            // Our own heads-up floats over a blocked app; it must not end the monitoring of that app.
            if (className == WarningActivity::class.java.name) return
            if (className == BlockActivity::class.java.name) hideOverlay()
            // Anything else of ours, including the backup panel's own window, never counts as "leaving".
            currentBlocked = null
            stopMonitoring()
            return
        }
        if (pkg in neutralPackages) return

        // A running focus session closes everything except its allow-list, Settings included.
        val focus = activeFocus()
        if (focus != null) {
            val allowedNow = focusAllows(pkg, focus)
            Log.d(TAG, "focus event: pkg=$pkg class=$className allowed=$allowedNow")
            if (allowedNow) {
                currentBlocked = null
                stopMonitoring()
                hideOverlay()
            } else {
                blockForFocus(pkg, focus)
            }
            return
        }

        // Once today's limit is used up, the pages that could switch Reclaim off are closed until midnight.
        if (active && pkg in settingsPackages) {
            val titles = event.text.map { it.toString() }
            val protectedPage = BlockDecision.isProtectedSettingsPage(className, titles, getString(R.string.app_name))
            Log.d(TAG, "Settings page $className titles=$titles protected=$protectedPage")
            if (protectedPage) {
                scope.launch {
                    if (BlockDecision.shouldGuardSettings(active, limitReachedToday())) {
                        mainHandler.post { keepOn() }
                    }
                }
            }
        }

        // FR-16: never act on our own screens, the launcher, the dialer or settings; only on apps the user chose.
        if (active && pkg in blocked) {
            currentBlocked = pkg
            if (reachedDate == LocalDate.now(zone())) {
                Log.d(TAG, "$pkg opened, limit already used up today: blocking at once")
                redirect() // already used up today: no measuring, no delay
            } else {
                Log.d(TAG, "$pkg opened, checking today's usage against the ${limitMinutes} min limit")
                startMonitoring()
            }
        } else {
            // Another window appeared. That may be a pop-up or system dialog over the blocked app (which is still in
            // front), so the loop is not stopped here: it checks what is really in front each time round.
            currentBlocked = null
            hideOverlay()
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        // Switched off: the backup blocker takes over from here.
        AccessibilityState.connected = false
        BackupBlockerService.startIfAllowed(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AccessibilityState.connected = false
        BlockScreenState.onShown = null
        hideOverlay()
        scope.cancel()
        super.onDestroy()
    }

    private fun startMonitoring() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch {
            var misses = 0
            while (isActive) {
                val startedAt = System.nanoTime()
                val (used, front) = usedAndFrontToday()
                // Window events are not trusted to say where the user is: a pop-up or system window can hide the
                // fact that the blocked app is still in front. The usage log says what is really on screen.
                if (front != null && front in blocked) {
                    misses = 0
                    currentBlocked = front
                } else if (front != null && front in neutralPackages) {
                    // The shade or keyboard is over the app: keep watching.
                } else if (++misses >= 2) {
                    Log.d(TAG, "check: $front is in front now, not a blocked app: stopping")
                    return@launch
                } else {
                    delay(BlockDecision.MIN_RECHECK_MILLIS)
                    continue
                }
                Log.d(TAG, "check: used ${used / 60_000L} min of $limitMinutes min across ${blocked.size} apps")
                if (BlockDecision.isLimitReached(used, limitMinutes)) {
                    reachedDate = LocalDate.now(zone())
                    redirect()
                    Log.d(TAG, "Limit reached, redirected in ${(System.nanoTime() - startedAt) / 1_000_000} ms")
                    return@launch
                }
                if (BlockDecision.isWarningDue(used, limitMinutes, warnedToday())) {
                    markWarned()
                    showWarning(used)
                }
                delay(BlockDecision.nextCheckDelayMillis(used, limitMinutes, warningAlreadyShown = warnedToday()))
            }
        }
    }

    private fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
    }

    /** FR-7: foreground time in the blocked apps from local midnight to now. */
    private suspend fun usedAndFrontToday(): Pair<Long, String?> {
        val zone = zone()
        val midnight = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        return usage.usedAndFront(blocked, midnight)
    }

    /** True once today's limit is used up. Works even if the service was restarted and has not measured yet. */
    private suspend fun limitReachedToday(): Boolean {
        if (reachedDate == LocalDate.now(zone())) return true
        val reached = BlockDecision.isLimitReached(usedAndFrontToday().first, limitMinutes)
        if (reached) reachedDate = LocalDate.now(zone())
        return reached
    }

    /** Strict lock: take the person away from the page that could switch Reclaim off, and say why. */
    private fun keepOn() {
        performGlobalAction(GLOBAL_ACTION_HOME)
        Toast.makeText(this, "Reclaim stays on until tomorrow. Today's limit is used up.", Toast.LENGTH_LONG).show()
    }

    private fun findSettingsPackages(): Set<String> {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        val found = listOf(Intent(Settings.ACTION_SETTINGS), Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), details).mapNotNull {
            runCatching { packageManager.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
        }
        // "android" is the app chooser, not Settings.
        return (found + "com.android.settings").filter { it != "android" }.toSet()
    }

    // ---- Focus sessions ----------------------------------------------------------------------------------

    private fun focusAllows(pkg: String, session: FocusSession): Boolean =
        FocusRules.isAllowedDuring(pkg, session, alwaysAllowed) || allowList.isSystemWindow(pkg)

    private fun activeFocus(): FocusSession? =
        FocusRules.activeSession(focusSessions, System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount)

    private fun blockForFocus(pkg: String, session: FocusSession) {
        Log.d(TAG, "$pkg opened during a focus session: closing it")
        stopMonitoring()
        currentBlocked = pkg
        redirect(focusUntilMillis = session.endMillis)
    }

    /**
     * While a session runs, the app in front is checked every few seconds as well, because an app that was already
     * open when the session began sends no window event. Between sessions it sleeps until the next one starts.
     */
    private fun restartFocusWatcher() {
        focusJob?.cancel()
        focusJob = scope.launch {
            var sawSession = false
            var cleaned = false
            while (isActive) {
                val session = activeFocus()
                if (session == null) {
                    // Put Do Not Disturb back as it was: when a session ends, and once on start in case a crash left it on.
                    if (sawSession || !cleaned) {
                        runCatching { silencer.stop() }
                        cleaned = true
                    }
                    if (sawSession) mainHandler.post { hideFocusOverlay() }
                    sawSession = false
                    val wait = FocusRules.millisUntilNextStart(focusSessions, System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount)
                        ?: return@launch
                    delay(wait.coerceIn(500L, FOCUS_IDLE_RECHECK_MILLIS))
                    continue
                }
                if (!sawSession) runCatching { silencer.start() }
                sawSession = true
                val front = frontForFocus()
                if (front != null && !focusAllows(front, session) && !overlayUp && !blockScreenVisible) {
                    blockForFocus(front, session)
                }
                delay(FOCUS_CHECK_MILLIS)
            }
        }
    }

    /**
     * What is in front, judged from two sources. Window events are exact but this phone sends none when an app that
     * is already open comes back to the front. The usage log sees that, but can be stale if an app was killed.
     * So the newer of the two wins: the usage log only counts if it is newer than the last window event.
     */
    private suspend fun frontForFocus(): String? {
        val seen = lastWindowPkg
        val seenAt = lastWindowAt
        val usageFront = runCatching { usage.currentFrontWithTime(lookbackMillis = 30 * 60_000L) }.getOrNull()
        if (usageFront != null && usageFront.second > seenAt + 500L) return usageFront.first
        return seen
    }

    private fun hideFocusOverlay() {
        if (overlayIsFocus) hideOverlay()
    }

    private fun warnedToday(): Boolean = warnedDate == LocalDate.now(zone()).toString()

    private fun markWarned() {
        val today = LocalDate.now(zone()).toString()
        warnedDate = today
        scope.launch { settings.setLimitWarningDate(today) }
    }

    private fun showWarning(usedMillis: Long) {
        val intent = Intent(this, WarningActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(WarningActivity.EXTRA_USED_MINUTES, (usedMillis / 60_000L).toInt())
            .putExtra(WarningActivity.EXTRA_LIMIT_MINUTES, limitMinutes)
        launch(intent, "heads-up")
    }

    /**
     * Blocks the app that is in front. First choice: open our reading screen. Some phones (vivo, iQOO, Xiaomi,
     * Oppo...) refuse to let an app open screens from the background, and say nothing. So if our screen has not
     * appeared a moment later, we cover the blocked app with our own panel, which needs no permission at all.
     */
    private fun redirect(focusUntilMillis: Long? = null) {
        val intercepted = currentBlocked
        // Cover the app at once with a plain view (ready in a few milliseconds), then open the real Block screen
        // over it. The panel goes away the moment the Block screen is in front.
        mainHandler.post { if (!blockScreenVisible) showOverlay(intercepted, focusUntilMillis) }
        launch(blockScreenIntent(intercepted, focusUntilMillis), "block screen")
        mainHandler.postDelayed({
            if (BlockDecision.needsBackupPanel(blockScreenVisible, stillInBlockedApp = currentBlocked != null)) {
                Log.w(TAG, "The block screen did not appear (the phone may block background screens): showing the backup panel")
                showOverlay(intercepted, focusUntilMillis)
            }
        }, BlockDecision.BACKUP_PANEL_DELAY_MILLIS)
    }

    private fun blockScreenIntent(blockedPackage: String?, focusUntilMillis: Long? = null) = Intent(this, BlockActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(BlockActivity.EXTRA_BLOCKED_PACKAGE, blockedPackage)
        .putExtra(BlockActivity.EXTRA_FOCUS_UNTIL, focusUntilMillis ?: 0L)

    private fun launch(intent: Intent, what: String) {
        mainHandler.post {
            runCatching { startActivity(intent) }.onFailure { Log.w(TAG, "Could not open the $what", it) }
        }
    }

    // ---- The backup panel ----------------------------------------------------------------------------------

    private var overlay: View? = null // only touched on the main thread
    @Volatile private var overlayUp: Boolean = false
    private var overlayIsFocus: Boolean = false

    private fun showOverlay(blockedPackage: String?, focusUntilMillis: Long? = null) {
        if (overlay != null) return
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val panel = buildPanel(blockedPackage, focusUntilMillis)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            // Windows of this type may be added by an enabled accessibility service without any extra permission.
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        )
        val added = runCatching { windowManager.addView(panel, params) }
        if (added.isSuccess) {
            overlay = panel
            overlayUp = true
            overlayIsFocus = focusUntilMillis != null
        } else {
            // Last resort: at least take the person out of the blocked app.
            Log.w(TAG, "Could not show the backup panel, sending the user to the home screen", added.exceptionOrNull())
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun hideOverlay() {
        val view = overlay ?: return
        overlay = null
        overlayUp = false
        overlayIsFocus = false
        runCatching { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view) }
    }

    private fun buildPanel(blockedPackage: String?, focusUntilMillis: Long?): View = BlockPanel.build(
        context = this,
        blockedPackage = blockedPackage,
        focusUntilMillis = focusUntilMillis,
        onReadingList = {
            launch(blockScreenIntent(blockedPackage), "block screen")
            // If even that is refused, do not leave the blocked app uncovered: go home instead.
            mainHandler.postDelayed({
                if (!blockScreenVisible) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    hideOverlay()
                }
            }, BlockDecision.BACKUP_PANEL_DELAY_MILLIS)
        },
        onHome = {
            performGlobalAction(GLOBAL_ACTION_HOME)
            hideOverlay()
        },
    )

    private fun zone(): ZoneId = ZoneId.systemDefault()

    private fun keyboardPackages(): Set<String> {
        val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return emptySet()
        return runCatching { manager.enabledInputMethodList.map { it.packageName }.toSet() }.getOrDefault(emptySet())
    }

    private companion object {
        const val TAG = "ReclaimBlocker"
        const val FOCUS_CHECK_MILLIS = 2_000L
        const val FOCUS_IDLE_RECHECK_MILLIS = 10 * 60_000L
    }
}
