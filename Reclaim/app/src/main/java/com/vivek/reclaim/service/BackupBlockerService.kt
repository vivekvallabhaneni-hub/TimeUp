package com.vivek.reclaim.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.vivek.reclaim.BlockActivity
import com.vivek.reclaim.WarningActivity
import com.vivek.reclaim.data.focus.FocusSilencer
import com.vivek.reclaim.data.focus.FocusTime
import com.vivek.reclaim.data.settings.SettingsRepository
import com.vivek.reclaim.data.settings.UserSettings
import com.vivek.reclaim.data.usage.UsageStatsRepository
import com.vivek.reclaim.domain.BackupDecision
import com.vivek.reclaim.domain.BlockDecision
import com.vivek.reclaim.domain.CoverReason
import com.vivek.reclaim.domain.FocusRules
import com.vivek.reclaim.domain.FocusSession
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * The backup blocker. While the Accessibility service is not running, this keeps the daily limit and focus sessions
 * working: it asks the usage log which app is in front and covers it with the same panel, using the "Display over
 * other apps" permission. It is a little slower than the accessibility service, and like every part of the app it
 * cannot run after the phone force-stops Reclaim, until Reclaim is opened again.
 */
class BackupBlockerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loop: Job? = null

    private lateinit var settings: SettingsRepository
    private lateinit var usage: UsageStatsRepository
    private lateinit var silencer: FocusSilencer
    private val allowList by lazy { FocusAllowList(this) }
    private val alwaysAllowed by lazy { allowList.alwaysAllowed() }

    private var overlay: View? = null
    private var overlayPackage: String? = null

    /** The day on which the limit was found used up, with the settings it was measured against. */
    private var reached: Triple<LocalDate, Int, Set<String>>? = null
    private var lastMeasuredAt = 0L
    private var silenced = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val entry = EntryPointAccessors.fromApplication(applicationContext, BlockerEntryPoint::class.java)
        settings = entry.settings()
        usage = entry.usage()
        silencer = entry.silencer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        runCatching { KeepAliveNotification.show(this) }.onFailure { Log.w(TAG, "Could not run in the foreground", it) }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (loop?.isActive != true) loop = scope.launch { watch() }
        return START_STICKY
    }

    override fun onDestroy() {
        hideOverlay()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun watch() {
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        while (scope.isActive) {
            if (AccessibilityState.connected || !power.isInteractive) {
                // The accessibility service is in charge, or the screen is off: nothing to do.
                hideOverlay()
                silenced = false
                delay(IDLE_MILLIS)
                continue
            }
            runCatching { check() }.onFailure { Log.w(TAG, "Backup check failed", it) }
            delay(CHECK_MILLIS)
        }
    }

    private suspend fun check() {
        val saved = settings.settings.first()
        val focus = FocusRules.activeSession(
            saved.focusSessions, System.currentTimeMillis(), SystemClock.elapsedRealtime(), FocusTime.bootCount(this),
        )
        updateSilence(focus)

        val front = usage.currentFront()
        val limitActive = BlockDecision.isActive(saved.onboardingComplete, saved.blockedPackages, saved.dailyLimitMinutes)
        val limited = front != null && front in saved.blockedPackages
        val reason = BackupDecision.coverReason(
            accessibilityRunning = AccessibilityState.connected,
            front = front,
            ownPackage = packageName,
            focusActive = focus != null,
            allowedInFocus = focus != null && front != null &&
                (FocusRules.isAllowedDuring(front, focus, alwaysAllowed) || allowList.isSystemWindow(front)),
            limitActive = limitActive,
            frontIsLimited = limited,
            limitReached = focus == null && limitActive && limited && limitReached(saved),
        )

        if (reason == CoverReason.NONE || BlockScreenState.resumed) {
            hideOverlay()
        } else if (front != overlayPackage) {
            hideOverlay()
            block(front!!, focus?.endMillis)
        }
    }

    private suspend fun updateSilence(focus: FocusSession?) {
        if (focus != null && !silenced) {
            silencer.start()
            silenced = true
        } else if (focus == null) {
            silencer.stop()
            silenced = false
        }
    }

    /** Whether today's limit is used up. Also shows the "almost out of time" heads-up, once a day. */
    private suspend fun limitReached(saved: UserSettings): Boolean {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val key = Triple(today, saved.dailyLimitMinutes, saved.blockedPackages)
        if (reached == key) return true
        if (SystemClock.elapsedRealtime() - lastMeasuredAt < MEASURE_MILLIS) return false
        lastMeasuredAt = SystemClock.elapsedRealtime()

        val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val used = usage.foregroundMillis(saved.blockedPackages, midnight, System.currentTimeMillis()).values.sum()
        if (BlockDecision.isLimitReached(used, saved.dailyLimitMinutes)) {
            reached = key
            return true
        }
        if (BlockDecision.isWarningDue(used, saved.dailyLimitMinutes, saved.limitWarningDate == today.toString())) {
            settings.setLimitWarningDate(today.toString())
            open(
                Intent(this, WarningActivity::class.java)
                    .putExtra(WarningActivity.EXTRA_USED_MINUTES, (used / 60_000L).toInt())
                    .putExtra(WarningActivity.EXTRA_LIMIT_MINUTES, saved.dailyLimitMinutes),
            )
        }
        return false
    }

    /** Covers the app at once, then opens the same Block screen the accessibility service uses. */
    private fun block(front: String, focusUntilMillis: Long?) {
        val screen = Intent(this, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(BlockActivity.EXTRA_BLOCKED_PACKAGE, front)
            .putExtra(BlockActivity.EXTRA_FOCUS_UNTIL, focusUntilMillis ?: 0L)
        val panel = BlockPanel.build(
            context = this,
            blockedPackage = front,
            focusUntilMillis = focusUntilMillis,
            onReadingList = { open(screen) },
            onHome = {
                open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                hideOverlay()
            },
        )
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        )
        runCatching { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(panel, params) }
            .onSuccess {
                overlay = panel
                overlayPackage = front
            }
            .onFailure { Log.w(TAG, "Could not cover the app", it) }
        open(screen)
    }

    private fun open(intent: Intent) {
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.w(TAG, "Could not open a screen", it) }
    }

    private fun hideOverlay() {
        val view = overlay ?: return
        overlay = null
        overlayPackage = null
        runCatching { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view) }
    }

    companion object {
        private const val TAG = "ReclaimBackup"
        private const val CHECK_MILLIS = 1_000L
        private const val IDLE_MILLIS = 2_000L
        private const val MEASURE_MILLIS = 2_000L

        /** Starts the backup blocker if "Display over other apps" has been allowed. Safe to call any number of times. */
        fun startIfAllowed(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, BackupBlockerService::class.java)) }
                .onFailure { Log.w(TAG, "Could not start the backup blocker", it) }
        }
    }
}
