package com.vivek.reclaim.service

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.vivek.reclaim.MainActivity
import com.vivek.reclaim.R

/**
 * The quiet, permanent "Reclaim is on" notification. An app showing one counts as being in use, so phone battery
 * managers are less likely to stop it in the background. It cannot rule that out.
 */
object KeepAliveNotification {
    private const val CHANNEL = "keep_running"
    private const val ID = 1

    fun show(service: Service) {
        NotificationManagerCompat.from(service).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("Blocking is on")
                .setShowBadge(false)
                .build(),
        )
        val open = PendingIntent.getActivity(
            service, 0, Intent(service, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(service, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Reclaim is on")
            .setContentText("Protecting your time")
            .setContentIntent(open)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(service, ID, notification, type)
    }
}
