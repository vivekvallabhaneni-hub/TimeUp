package com.vivek.reclaim.ui.focus

import android.app.Application
import android.os.SystemClock
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vivek.reclaim.data.apps.AppRepository
import com.vivek.reclaim.data.focus.FocusTime
import com.vivek.reclaim.data.permissions.PermissionChecker
import com.vivek.reclaim.data.settings.SettingsRepository
import com.vivek.reclaim.domain.FocusRules
import com.vivek.reclaim.domain.FocusSession
import com.vivek.reclaim.domain.model.AppInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class FocusStatus { UPCOMING, RUNNING, FINISHED }

data class FocusUiState(
    val sessions: List<FocusSession> = emptyList(),
    /** Apps that can be allowed during a session. */
    val apps: List<AppInfo> = emptyList(),
    val message: String? = null,
    /** The "silence notifications during focus" switch. */
    val silence: Boolean = true,
    /** Whether Do Not Disturb access has been given. Without it the switch has no effect. */
    val dndGranted: Boolean = false,
)

@HiltViewModel
class FocusViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val appRepository: AppRepository,
    private val application: Application,
    private val permissions: PermissionChecker,
) : ViewModel() {

    private val _state = MutableStateFlow(FocusUiState())
    val state: StateFlow<FocusUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settings.settings.collect { s -> _state.update { it.copy(sessions = s.focusSessions, silence = s.silenceDuringFocus) } }
        }
        refreshPermission()
        viewModelScope.launch {
            val apps = appRepository.loadLaunchableApps().sortedBy { it.label.lowercase() }
            _state.update { it.copy(apps = apps) }
        }
    }

    fun loadIcon(packageName: String): ImageBitmap? = appRepository.loadIcon(packageName)

    fun labelOf(packageName: String): String = appRepository.labelOf(packageName)

    /** Where a session stands, judged by the uptime clock so changing the phone's date or time does not help. */
    fun statusOf(session: FocusSession): FocusStatus {
        val now = FocusRules.effectiveNow(session, System.currentTimeMillis(), SystemClock.elapsedRealtime(), FocusTime.bootCount(application))
        return when {
            FocusRules.isActive(session, now) -> FocusStatus.RUNNING
            now < session.startMillis -> FocusStatus.UPCOMING
            else -> FocusStatus.FINISHED
        }
    }

    /** Returns true when the session was saved. Otherwise the reason is in [FocusUiState.message]. */
    fun create(startMillis: Long, endMillis: Long, allowed: Set<String>, onSaved: () -> Unit) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = settings.settings.first().focusSessions.size
            val problem = FocusRules.validate(startMillis, endMillis, now, existing)
            if (problem != null) {
                _state.update { it.copy(message = problem) }
                return@launch
            }
            settings.addFocusSession(
                FocusSession(
                    id = UUID.randomUUID().toString(),
                    startMillis = startMillis,
                    endMillis = endMillis,
                    allowed = allowed,
                    anchorWall = now,
                    anchorElapsed = SystemClock.elapsedRealtime(),
                    anchorBoot = FocusTime.bootCount(application),
                ),
            )
            _state.update { it.copy(message = null) }
            onSaved()
        }
    }

    fun startNow(onSaved: () -> Unit) {
        val now = System.currentTimeMillis()
        create(now, now + FocusRules.QUICK_START_MILLIS, emptySet(), onSaved)
    }

    fun remove(session: FocusSession) {
        viewModelScope.launch {
            val removed = settings.removeFocusSession(session.id)
            _state.update { it.copy(message = if (removed) null else "A session that is running can't be stopped or removed.") }
        }
    }

    /** Called when the screen comes back, so the switch notices Do Not Disturb access just granted. */
    fun refreshPermission() {
        _state.update { it.copy(dndGranted = permissions.isNotificationPolicyAccessGranted()) }
    }

    fun setSilence(enabled: Boolean) {
        viewModelScope.launch { settings.setSilenceDuringFocus(enabled) }
    }

    fun dndAccessIntent() = permissions.notificationPolicyAccessIntent()

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }
}
