package com.vivek.reclaim.data.focus

import android.app.NotificationManager
import android.content.Context
import com.vivek.reclaim.data.permissions.PermissionChecker
import com.vivek.reclaim.data.settings.SettingsRepository
import com.vivek.reclaim.domain.DndSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns notifications down while a focus session runs, then puts the phone's Do Not Disturb settings back exactly as
 * they were. Calls (from anyone) and repeat callers still ring. It needs Do Not Disturb access, which is optional:
 * without it nothing is changed.
 */
@Singleton
class FocusSilencer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val permissions: PermissionChecker,
) {
    private val mutex = Mutex()
    private val manager get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** Starts silencing. Does nothing if it is switched off, not allowed, or already on. */
    suspend fun start() = mutex.withLock {
        val saved = settings.settings.first()
        if (!saved.silenceDuringFocus || saved.dndSaved != null || !permissions.isNotificationPolicyAccessGranted()) return@withLock
        runCatching {
            val n = manager
            val policy = n.notificationPolicy
            val before = DndSnapshot(
                interruptionFilter = n.currentInterruptionFilter,
                priorityCategories = policy.priorityCategories,
                callSenders = policy.priorityCallSenders,
                messageSenders = policy.priorityMessageSenders,
                suppressedVisualEffects = policy.suppressedVisualEffects,
            )
            // Written first, so even if the next steps fail the original settings are not lost.
            settings.setDndSaved(before.encode())
            n.notificationPolicy = NotificationManager.Policy(
                NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS,
                NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                policy.suppressedVisualEffects,
            )
            n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }
    }

    /** Puts the saved Do Not Disturb settings back. Does nothing if nothing was saved. */
    suspend fun stop() = mutex.withLock {
        val before = DndSnapshot.decode(settings.settings.first().dndSaved)
        if (before == null) {
            settings.setDndSaved(null)
            return@withLock
        }
        runCatching {
            if (permissions.isNotificationPolicyAccessGranted()) {
                val n = manager
                n.notificationPolicy = NotificationManager.Policy(
                    before.priorityCategories, before.callSenders, before.messageSenders, before.suppressedVisualEffects,
                )
                n.setInterruptionFilter(before.interruptionFilter)
            }
        }
        settings.setDndSaved(null)
    }
}
