package com.aeroflow.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.aeroflow.core.util.AeroFlowConstants

/**
 * Builds the ongoing foreground-service notification with an explicit camera privacy indicator
 * and quick Pause/Resume and Stop actions. Intended to be used by `GestureControlService`
 * with `foregroundServiceType="camera"`.
 */
object GestureServiceNotification {

    const val ACTION_STOP = "com.aeroflow.overlay.action.STOP"
    const val ACTION_PAUSE_RESUME = "com.aeroflow.overlay.action.PAUSE_RESUME"

    const val CHANNEL_ID = AeroFlowConstants.SERVICE_NOTIFICATION_CHANNEL_ID
    const val NOTIFICATION_ID = AeroFlowConstants.SERVICE_NOTIFICATION_ID

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "AeroFlow Gesture Control",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows when AeroFlow is actively processing on-device camera gestures."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        isPaused: Boolean,
        activeProfileName: String = "Default",
        contentIntent: PendingIntent? = null,
        stopIntent: PendingIntent? = defaultBroadcastIntent(context, ACTION_STOP, 2001),
        pauseResumeIntent: PendingIntent? = defaultBroadcastIntent(context, ACTION_PAUSE_RESUME, 2002),
        smallIconResId: Int = android.R.drawable.ic_menu_camera
    ): Notification {
        ensureChannel(context)

        val title = if (isPaused) {
            "AeroFlow Paused • $activeProfileName"
        } else {
            "AeroFlow Active • $activeProfileName"
        }
        val privacyText = if (isPaused) {
            "Gesture detection paused. Tap Resume to continue."
        } else {
            "On-device camera active • Nothing leaves your phone"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(smallIconResId)
            .setContentTitle(title)
            .setContentText(privacyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(privacyText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
        }
        if (pauseResumeIntent != null) {
            builder.addAction(
                0,
                if (isPaused) "Resume" else "Pause",
                pauseResumeIntent
            )
        }
        if (stopIntent != null) {
            builder.addAction(
                0,
                "Stop",
                stopIntent
            )
        }

        return builder.build()
    }

    private fun defaultBroadcastIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(action).setPackage(context.packageName)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
