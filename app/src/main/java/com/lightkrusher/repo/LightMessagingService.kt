package com.lightkrusher.repo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

object UpdateNotifications {
    const val CHANNEL_ID = "light_repo_updates"
    const val TOPIC = "light_repo_updates"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun subscribeToUpdates() {
        try {
            FirebaseMessaging.getInstance().subscribeToTopic(TOPIC)
        } catch (_: Exception) {
            // Google Play Services tidak tersedia: push notification dilewati.
        }
    }
}

class LightMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        UpdateNotifications.subscribeToUpdates()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val version = data["version"]?.trim()?.trimStart('v', 'V')?.takeIf { it.isNotBlank() }
        val isUpdate = data["type"] == "update" || version != null
        val title = if (isUpdate && version != null) {
            getString(R.string.notification_update_title, version)
        } else {
            message.notification?.title?.takeIf { it.isNotBlank() }
                ?: data["title"]?.takeIf { it.isNotBlank() }
                ?: getString(R.string.notification_generic_title)
        }
        val body = if (isUpdate) {
            getString(R.string.notification_update_body)
        } else {
            message.notification?.body?.takeIf { it.isNotBlank() }
                ?: data["body"].orEmpty()
        }
        showNotification(title, body, (version ?: title).hashCode())
    }

    private fun showNotification(title: String, body: String, id: Int) {
        UpdateNotifications.ensureChannel(this)
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, UpdateNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Izin POST_NOTIFICATIONS belum diberikan.
        }
    }
}
