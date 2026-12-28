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
        Toast.makeText(context, context.getString(R.string.toast_allow_install), Toast.LENGTH_LONG).show()
        openInstallPermission(context)
        return
    }
    launchApkInstaller(context, path)
}

fun launchApkInstaller(context: Context, path: String): Boolean {
    val file = File(path)
    if (!file.exists() || file.length() <= 0L) {
        Toast.makeText(context, context.getString(R.string.toast_apk_not_ready), Toast.LENGTH_SHORT).show()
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
            context.getString(
                R.string.toast_installer_failed,
                e.message ?: context.getString(R.string.unknown_error),
            ),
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
        Toast.makeText(context, context.getString(R.string.toast_browser_failed), Toast.LENGTH_SHORT).show()
    }
}

fun openDownloadedFile(context: Context, path: String, fileName: String) {
    val file = File(path)
    if (!file.exists() || file.length() <= 0L) {
        Toast.makeText(context, context.getString(R.string.toast_file_open_failed), Toast.LENGTH_SHORT).show()
        return
    }
    val extension = fileName.substringAfterLast('.', "").lowercase()
    val mime = when (extension) {
        "apk" -> "application/vnd.android.package-archive"
        "zip" -> "application/zip"
        "html", "htm" -> "text/html"
        "json" -> "application/json"
        "sh" -> "text/plain"
        "txt", "md", "prop" -> "text/plain"
        else -> "*/*"
    }
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.toast_file_open_failed), Toast.LENGTH_LONG).show()
    }
}

fun shareModule(context: Context, module: ModuleItem) {
    val link = "${CatalogParser.BASE_URL}#${module.id}"
    val text = context.getString(
        R.string.share_text,
        module.name,
        module.version,
        module.subtitle,
        link,
    )
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, module.name)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.share_via)))
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.toast_browser_failed), Toast.LENGTH_SHORT).show()
    }
}
