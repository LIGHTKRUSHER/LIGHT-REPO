package com.lightkrusher.repo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

object UpdateNotifications {
    const val CHANNEL_ID = "light_repo_updates"
    const val TOPIC = "light_repo_updates"
    val BRAND_COLOR = 0xFF22D3EE.toInt()

    /**
     * Ikon aplikasi asli (file icon.png 512x512 di res/drawable-nodpi/ic_app_icon.png)
     * untuk large icon notifikasi. Bukan vector XML / hasil render ulang.
     */
    fun appIconBitmap(context: Context): Bitmap? = try {
        BitmapFactory.decodeResource(context.resources, R.drawable.ic_app_icon)
    } catch (_: Exception) {
        null
    }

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
        val builder = NotificationCompat.Builder(this, UpdateNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColor(UpdateNotifications.BRAND_COLOR)
            .setAutoCancel(true)
            .setContentIntent(pending)
        UpdateNotifications.appIconBitmap(this)?.let { builder.setLargeIcon(it) }
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Izin POST_NOTIFICATIONS belum diberikan.
        }
    }
}
