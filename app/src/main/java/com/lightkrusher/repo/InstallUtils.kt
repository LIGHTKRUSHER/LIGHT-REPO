package com.lightkrusher.repo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

fun canInstallPackages(context: Context): Boolean =
    context.packageManager.canRequestPackageInstalls()

fun installApkWithPermission(context: Context, path: String) {
    if (!canInstallPackages(context)) {
        Toast.makeText(context, "Izinkan instalasi dari LIGHT Repo dulu ya", Toast.LENGTH_LONG).show()
        openInstallPermission(context)
        return
    }
    launchApkInstaller(context, path)
}

fun launchApkInstaller(context: Context, path: String): Boolean {
    val file = File(path)
    if (!file.exists() || file.length() <= 0L) {
        Toast.makeText(context, "File APK belum siap, unduh ulang ya", Toast.LENGTH_SHORT).show()
        return false
    }
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Gagal membuka installer: ${e.message ?: "tidak diketahui"}",
            Toast.LENGTH_LONG,
        ).show()
        false
    }
}

fun openInstallPermission(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val intents = listOf(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
    )
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
            // Coba halaman pengaturan berikutnya.
        }
    }
}

fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        Toast.makeText(context, "Tidak bisa membuka browser", Toast.LENGTH_SHORT).show()
    }
}
