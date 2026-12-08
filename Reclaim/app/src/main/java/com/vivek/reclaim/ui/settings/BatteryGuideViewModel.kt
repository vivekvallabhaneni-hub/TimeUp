package com.vivek.reclaim.ui.settings

import androidx.lifecycle.ViewModel
import com.vivek.reclaim.data.permissions.PermissionChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class BatteryUiState(
    val batteryUnrestricted: Boolean = false,
    val notificationsAllowed: Boolean = true,
    /** "Display over other apps" is allowed, so the backup blocker can work. */
    val backupAllowed: Boolean = false,
)

@HiltViewModel
class BatteryGuideViewModel @Inject constructor(
    private val permissions: PermissionChecker,
) : ViewModel() {
    private val _state = MutableStateFlow(BatteryUiState())
    val state: StateFlow<BatteryUiState> = _state.asStateFlow()

    /** Called when the screen comes back, so it notices what was just allowed. */
    fun refresh() {
        _state.value = BatteryUiState(
            batteryUnrestricted = permissions.isBatteryUnrestricted(),
            notificationsAllowed = permissions.areNotificationsAllowed(),
            backupAllowed = permissions.canDrawOverlays(),
        )
    }

    fun overlayPermissionIntent() = permissions.overlayPermissionIntent()

    fun appInfoIntent() = permissions.appInfoIntent()
    fun batterySettingsIntent() = permissions.batterySettingsIntent()
    fun requestUnrestrictedIntent() = permissions.requestBatteryUnrestrictedIntent()
}
