package com.lightkrusher.repo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

data class SelfUpdateInfo(
    val version: String,
    val apkUrl: String,
    val digest: String,
    val size: Long,
)

object SelfUpdate {
    private const val API_URL = "https://api.github.com/repos/LIGHTKRUSHER/LIGHT-REPO/releases/latest"
    const val PREFS = "app_settings"
    const val KEY_LAST_NOTIFIED = "bg_notified_version"
    const val KEY_AUTO_CHECK = "bg_auto_check"
    const val KEY_WIFI_ONLY = "bg_wifi_only"
    const val WORK_NAME = "light_repo_update_check"
    const val CHANNEL_BG = "light_repo_bg_updates"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun autoCheckEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_CHECK, true)

    fun wifiOnlyEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WIFI_ONLY, true)

    fun setAutoCheck(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
        if (enabled) schedule(context) else cancel(context)
    }

    fun setWifiOnly(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        if (autoCheckEnabled(context)) schedule(context)
    }

    fun schedule(context: Context) {
        if (!autoCheckEnabled(context)) {
            cancel(context)
            return
        }
        val network = if (wifiOnlyEnabled(context)) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(network)
            .build()
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInitialDelay(30, TimeUnit.MINUTES)
            .build()
        try {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        } catch (_: Exception) {
            // WorkManager tidak tersedia: cek update background dilewati.
        }
    }

    fun cancel(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        } catch (_: Exception) {
            // Abaikan.
        }
    }

    fun fetchAvailable(): SelfUpdateInfo? {
        val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "LIGHT-Repo/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(raw)
            val version = root.optString("tag_name").trim().trimStart('v', 'V')
            if (version.isBlank() || !DeviceInspector.isNewerVersion(version, BuildConfig.VERSION_NAME)) {
                return null
            }
            val assets = root.optJSONArray("assets") ?: return null
            var url = ""
            var digest = ""
            var size = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                if (Regex("debug|unsigned", RegexOption.IGNORE_CASE).containsMatchIn(name)) continue
                url = asset.optString("browser_download_url")
                digest = asset.optString("digest")
                size = asset.optLong("size", 0L)
                if (url.isNotBlank()) break
            }
            if (url.isBlank()) return null
            return SelfUpdateInfo(version = version, apkUrl = url, digest = digest, size = size)
        } finally {
            try {
                conn.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    fun notifyUpdate(context: Context, version: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
            if (manager.getNotificationChannel(CHANNEL_BG) == null) {
                val channel = NotificationChannel(
                    CHANNEL_BG,
                    context.getString(R.string.bg_update_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.bg_update_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            context,
            9101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_BG)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.bg_update_title, version))
            .setContentText(context.getString(R.string.bg_update_body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.bg_update_body)))
            .setColor(UpdateNotifications.BRAND_COLOR)
            .setAutoCancel(true)
            .setContentIntent(pending)
        UpdateNotifications.appIconBitmap(context)?.let { builder.setLargeIcon(it) }
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(context).notify(9101, notification)
        } catch (_: SecurityException) {
            // Izin POST_NOTIFICATIONS belum diberikan.
        }
    }
}

class UpdateWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val localized = AppLanguage.wrap(applicationContext)
        return try {
            val info = SelfUpdate.fetchAvailable() ?: return Result.success()
            val prefs = localized.getSharedPreferences(SelfUpdate.PREFS, Context.MODE_PRIVATE)
            if (prefs.getString(SelfUpdate.KEY_LAST_NOTIFIED, "") == info.version) {
                return Result.success()
            }
            SelfUpdate.notifyUpdate(localized, info.version)
            prefs.edit().putString(SelfUpdate.KEY_LAST_NOTIFIED, info.version).apply()
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }
}
