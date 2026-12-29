package com.lightkrusher.repo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    private val deepLinkModuleId = mutableStateOf<String?>(null)
    private val deepLinkAutoDownload = mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        deepLinkModuleId.value = moduleIdFromIntent(intent)
        deepLinkAutoDownload.value = autoDownloadFromIntent(intent)
        UpdateNotifications.ensureChannel(this)
        UpdateNotifications.ensureModuleChannel(this)
        UpdateNotifications.subscribeToUpdates()
        UpdateNotifications.syncModuleTopics(this)
        SelfUpdate.schedule(this)
        setContent {
            LightRepoTheme {
                RequestNotificationPermission()
                val vm: CatalogViewModel = viewModel()
                RepoApp(
                    vm = vm,
                    deepLinkModuleId = deepLinkModuleId.value,
                    deepLinkAutoDownload = deepLinkAutoDownload.value,
                    onDeepLinkHandled = {
                        deepLinkModuleId.value = null
                        deepLinkAutoDownload.value = false
                    },
                    onPickLanguage = { tag ->
                        AppLanguage.setTag(this, tag)
                        recreate()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkModuleId.value = moduleIdFromIntent(intent)
        deepLinkAutoDownload.value = autoDownloadFromIntent(intent)
    }

    private fun autoDownloadFromIntent(intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        return data.getQueryParameter("download") == "1"
    }

    private fun moduleIdFromIntent(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (!"lightrepo".equals(data.scheme, ignoreCase = true)) return null
        if (!"module".equals(data.host, ignoreCase = true)) return null
        val id = data.lastPathSegment?.trim().orEmpty()
        return id.takeIf { it.isNotBlank() }
    }
}

@Composable
private fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
