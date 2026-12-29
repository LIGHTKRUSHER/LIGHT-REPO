package com.lightkrusher.repo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object UpdateNotifications {
    const val CHANNEL_ID = "light_repo_updates"
    const val MODULE_CHANNEL_ID = "light_module_updates"
    const val TOPIC = "light_repo_updates"
    const val MODULE_TOPIC_PREFIX = "module_"
    const val ICON_BASE_URL = "https://lightkrusher.github.io/light-krusher-shizuku-repo/"
    private const val PREFS = "app_settings"
    private const val KEY_MODULE_NOTIF = "module_notif_enabled"
    private const val KEY_SYNCED_TOPICS = "module_topics_synced"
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

    fun ensureModuleChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(MODULE_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            MODULE_CHANNEL_ID,
            context.getString(R.string.notification_module_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_module_channel_desc)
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

    fun moduleNotificationsEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_MODULE_NOTIF, true)

    fun setModuleNotificationsEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_MODULE_NOTIF, enabled).apply()
        syncModuleTopics(context)
    }

    fun moduleTopic(moduleId: String): String =
        MODULE_TOPIC_PREFIX + moduleId.replace(Regex("[^A-Za-z0-9_.~-]"), "_")

    private fun catalogModuleIds(context: Context): List<String> = try {
        val file = File(context.filesDir, "catalog.json")
        if (!file.exists()) emptyList() else {
            val root = JSONArray(file.readText(Charsets.UTF_8))
            val ids = ArrayList<String>(root.length())
            for (i in 0 until root.length()) {
                val id = root.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                if (id.isNotBlank()) ids += id
            }
            ids
        }
    } catch (_: Exception) {
        emptyList()
    }

    /**
     * Sinkronkan langganan topic FCM per modul (module_<id>) sesuai katalog.
     * Modul "light-repo" dikecualikan karena update LIGHT Repo memakai topic utama.
     */
    fun syncModuleTopics(context: Context) {
        try {
            val app = context.applicationContext
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val fm = FirebaseMessaging.getInstance()
            val synced = prefs.getStringSet(KEY_SYNCED_TOPICS, emptySet())?.toSet() ?: emptySet()
            val desired = if (moduleNotificationsEnabled(app)) {
                catalogModuleIds(app)
                    .filter { it != "light-repo" }
                    .map { moduleTopic(it) }
                    .toSet()
            } else {
                emptySet()
            }
            val toAdd = desired - synced
            val toRemove = synced - desired
            toAdd.forEach { try { fm.subscribeToTopic(it) } catch (_: Exception) {} }
            toRemove.forEach { try { fm.unsubscribeFromTopic(it) } catch (_: Exception) {} }
            if (toAdd.isNotEmpty() || toRemove.isNotEmpty()) {
                prefs.edit().putStringSet(KEY_SYNCED_TOPICS, HashSet(desired)).apply()
            }
        } catch (_: Exception) {
            // Google Play Services tidak tersedia: sinkronisasi topic dilewati.
        }
    }
}

class LightMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        UpdateNotifications.subscribeToUpdates()
        UpdateNotifications.syncModuleTopics(this)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (data["type"] == "module_update") {
            handleModuleUpdate(data)
            return
        }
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

    private fun handleModuleUpdate(data: Map<String, String>) {
        if (!UpdateNotifications.moduleNotificationsEnabled(this)) return
        val moduleId = data["module"]?.trim().orEmpty()
        val version = data["version"]?.trim()?.trimStart('v', 'V').orEmpty()
        val name = data["name"]?.trim().takeUnless { it.isNullOrBlank() }
            ?: moduleId.ifBlank { "LIGHT module" }
        val title = if (version.isNotBlank()) {
            getString(R.string.notification_module_update_title, name, version)
        } else {
            name
        }
        val baseBody = getString(R.string.notification_module_update_body)
        val note = data["note"]?.trim().orEmpty()
        val body = if (note.isNotBlank()) "$baseBody\n$note" else baseBody
        val moduleIcon = loadModuleIcon(data["icon"])
        showNotification(
            title = title,
            body = body,
            id = "module:$moduleId:$version".hashCode(),
            channelId = UpdateNotifications.MODULE_CHANNEL_ID,
            largeIcon = moduleIcon,
            moduleId = moduleId,
        )
    }

    private fun loadModuleIcon(url: String?): Bitmap? {
        val value = url?.trim().orEmpty()
        if (value.isBlank() || !value.startsWith(UpdateNotifications.ICON_BASE_URL)) return null
        return try {
            val conn = (URL(value).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 5_000
                instanceFollowRedirects = true
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val bytes = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > 1024 * 1024) return null
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } finally {
                try { conn.disconnect() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showNotification(
        title: String,
        body: String,
        id: Int,
        channelId: String = UpdateNotifications.CHANNEL_ID,
        largeIcon: Bitmap? = null,
        moduleId: String? = null,
    ) {
        if (channelId == UpdateNotifications.MODULE_CHANNEL_ID) {
            UpdateNotifications.ensureModuleChannel(this)
        } else {
            UpdateNotifications.ensureChannel(this)
        }
        val intent = if (!moduleId.isNullOrBlank()) {
            Intent(Intent.ACTION_VIEW, Uri.parse("lightrepo://module/$moduleId"), this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        } else {
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
        val pending = PendingIntent.getActivity(
            this,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColor(UpdateNotifications.BRAND_COLOR)
            .setAutoCancel(true)
            .setContentIntent(pending)
        (largeIcon ?: UpdateNotifications.appIconBitmap(this))?.let { builder.setLargeIcon(it) }
        if (!moduleId.isNullOrBlank()) {
            val downloadIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("lightrepo://module/$moduleId?download=1"),
                this,
                MainActivity::class.java,
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val downloadPending = PendingIntent.getActivity(
                this,
                id xor 0x5A5A5A,
                downloadIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, getString(R.string.notification_module_action_download), downloadPending)
            builder.addAction(0, getString(R.string.notification_module_action_details), pending)
        }
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Izin POST_NOTIFICATIONS belum diberikan.
        }
    }
}
