package com.vivek.reclaim.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Brings the backup blocker back after the phone restarts or Reclaim is updated. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED || intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            BackupBlockerService.startIfAllowed(context)
        }
    }
}
