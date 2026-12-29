package com.lightkrusher.repo

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModuleDetailSheet(
    module: ModuleItem,
    downloads: Long,
    download: DownloadState,
    isFavorite: Boolean,
    installState: ModuleInstallState,
    compatibility: CompatibilityInfo,
    device: DeviceProfile,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: (DownloadState.Done) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onOpenSource: (ModuleItem) -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val running = download.runningFor(module.id)
    val paused = download.pausedFor(module.id)
    val done = download.doneFor(module.id)
    val failed = download.failedFor(module.id)
    val isApkModule = module.file.isBlank() || module.file.substringBefore('?').endsWith(".apk", ignoreCase = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A1220),
        contentColor = RepoText,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = RepoOutline) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModuleBadge(module, size = 50.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = module.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = RepoText,
                        fontWeight = FontWeight.Bold,
                    )
                    if (module.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = module.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepoCyanBright,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        VersionPill(module.version)
                        TagChip(
                            text = CatalogParser.categoryLabel(module.category),
                            color = RepoPurple,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF0E2630))
                                .border(1.dp, Color(0xFF184554), RoundedCornerShape(7.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_download),
                                contentDescription = null,
                                tint = RepoCyan,
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.download_count, CatalogParser.formatCount(downloads)),
                                style = MaterialTheme.typography.labelSmall,
                                color = RepoTextSoft,
                                maxLines = 1,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        painter = painterResource(if (isFavorite) R.drawable.ic_star else R.drawable.ic_star_outline),
                        contentDescription = stringResource(
                            if (isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                        ),
                        tint = if (isFavorite) RepoAmber else RepoMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = stringResource(R.string.share_module),
                        tint = RepoMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close_cd),
                        tint = RepoMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = module.description,
                style = MaterialTheme.typography.bodyMedium,
                color = RepoTextSoft,
            )

            if (module.tags.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    module.tags.forEach { tag -> TagChip(tag) }
                }
            }

            if (installState.installed || compatibility.level == CompatLevel.WARN) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (installState.installed) {
                        if (installState.hasUpdate) {
                            StatusChip(
                                text = stringResource(R.string.badge_update_version, module.version),
                                color = RepoAmber,
                                iconRes = R.drawable.ic_download,
                            )
                        } else {
                            StatusChip(
                                text = stringResource(R.string.badge_installed),
                                color = RepoGreen,
                                iconRes = R.drawable.ic_verified,
                            )
                        }
                    }
                    if (compatibility.level == CompatLevel.WARN) {
                        StatusChip(
                            text = stringResource(compatibility.labelRes),
                            color = RepoAmber,
                        )
                    }
                }
            }

            if (module.screenshots.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                SectionTitle(title = stringResource(R.string.screenshots_title))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    module.screenshots.forEach { path ->
                        ScreenshotThumb(url = CatalogParser.resolveUrl(path))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0D192C))
                    .border(1.dp, RepoOutlineSoft, RoundedCornerShape(16.dp))
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DownloadCount(count = downloads, color = RepoText)
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = listOf(module.size, CatalogParser.formatDate(module.updated))
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = RepoMuted,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(10.dp))
                when {
                    running != null -> DownloadProgressBlock(
                        running = running,
                        onPause = onPause,
                        onCancel = onCancel,
                    )
                    paused != null -> DownloadPausedBlock(
                        paused = paused,
                        onResume = onResume,
                        onCancel = onCancel,
                    )
                    done != null -> DownloadDoneBlock(
                        done = done,
                        compact = false,
                        onDownload = onDownload,
                        onInstall = onInstall,
                    )
                    failed != null -> DownloadFailedBlock(
                        failed = failed,
                        compact = false,
                        onDownload = onDownload,
                    )
                    else -> Column {
                        Button(
                            onClick = onDownload,
                            enabled = module.hasDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RepoCyan,
                                contentColor = RepoInk,
                                disabledContainerColor = RepoOutline,
                                disabledContentColor = RepoMuted,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_download),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (isApkModule) {
                                    if (module.size.isNotBlank()) {
                                        stringResource(R.string.download_apk_with_size, module.size)
                                    } else {
                                        stringResource(R.string.download_apk)
                                    }
                                } else {
                                    if (module.size.isNotBlank()) {
                                        stringResource(R.string.download_file_with_size, module.size)
                                    } else {
                                        stringResource(R.string.download_file)
                                    }
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(if (isApkModule) R.string.installer_note else R.string.installer_note_file),
                            style = MaterialTheme.typography.labelSmall,
                            color = RepoMuted,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            InfoCard(
                module = module,
                installState = installState,
                compatibility = compatibility,
                device = device,
                onOpenSource = onOpenSource,
            )

            CommentsSection(moduleId = module.id)

            if (module.changelog.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                SectionTitle(
                    title = stringResource(R.string.changelog_title),
                    subtitle = stringResource(R.string.changelog_subtitle),
                )
                Spacer(Modifier.height(8.dp))
                module.changelog.forEachIndexed { index, entry ->
                    ChangelogCard(entry = entry, latest = index == 0)
                    if (index != module.changelog.lastIndex) {
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenshotThumb(url: String) {
    var preview by remember(url) { mutableStateOf(false) }
    AsyncImage(
        model = url,
        contentDescription = stringResource(R.string.screenshot_cd),
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .width(150.dp)
            .height(267.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(RepoCardHigh)
            .border(1.dp, RepoOutlineSoft, RoundedCornerShape(14.dp))
            .clickable { preview = true },
    )
    if (preview) {
        Dialog(
            onDismissRequest = { preview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEE000000))
                    .clickable { preview = false },
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = stringResource(R.string.screenshot_cd),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                )
                IconButton(
                    onClick = { preview = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close_cd),
                        tint = RepoText,
                    )
                }
            }
        }
    }
}

@Composable
private fun deviceSummary(device: DeviceProfile): String {
    val parts = ArrayList<String>()
    parts += stringResource(R.string.device_android, Build.VERSION.RELEASE)
    if (device.ramGb > 0) parts += stringResource(R.string.device_ram, device.ramGb)
    parts += stringResource(if (device.shizukuInstalled) R.string.device_shizuku_on else R.string.device_shizuku_off)
    parts += stringResource(if (device.rootAvailable) R.string.device_root_on else R.string.device_root_off)
    return parts.joinToString(" · ")
}

@Composable
private fun InfoCard(
    module: ModuleItem,
    installState: ModuleInstallState,
    compatibility: CompatibilityInfo,
    device: DeviceProfile,
    onOpenSource: (ModuleItem) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(RepoCard)
            .border(1.dp, RepoOutlineSoft, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        InfoRow(label = stringResource(R.string.info_version), value = module.version.ifBlank { "-" })
        InfoDivider()
        InfoRow(label = stringResource(R.string.info_size), value = module.size.ifBlank { "-" })
        InfoDivider()
        InfoRow(
            label = stringResource(R.string.info_updated),
            value = CatalogParser.formatDate(module.updated).ifBlank { "-" },
        )
        if (installState.installed) {
            InfoDivider()
            InfoRow(
                label = stringResource(R.string.info_installed),
                value = stringResource(
                    R.string.installed_version_value,
                    installState.installedVersion.ifBlank { "-" },
                ),
            )
        }
        InfoDivider()
        InfoRow(
            label = stringResource(R.string.info_compatibility),
            value = stringResource(compatibility.labelRes),
        )
        InfoDivider()
        InfoRow(
            label = stringResource(R.string.info_device_profile),
            value = deviceSummary(device),
        )
        if (module.requires.isNotBlank()) {
            InfoDivider()
            InfoRow(label = stringResource(R.string.info_device), value = module.requires)
        }
        InfoDivider()
        InfoRow(label = stringResource(R.string.info_author), value = module.author.ifBlank { "LIGHT Krusher" })
        if (module.source.isNotBlank()) {
            InfoDivider()
            InfoRow(
                label = stringResource(R.string.info_source),
                value = module.source,
                accent = true,
                onClick = { onOpenSource(module) },
            )
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val base = Modifier
        .fillMaxWidth()
        .padding(vertical = 8.dp)
    Row(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = RepoMuted,
            modifier = Modifier.width(78.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = if (accent) RepoCyanBright else RepoText,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.open_link),
                style = MaterialTheme.typography.labelSmall,
                color = RepoCyan,
            )
        }
    }
}

@Composable
private fun InfoDivider() {
    HorizontalDivider(
        color = RepoOutlineSoft.copy(alpha = 0.75f),
        thickness = 1.dp,
    )
}

@Composable
private fun SectionTitle(
    title: String,
    subtitle: String = "",
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(13.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(RepoCyan),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = RepoText,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ChangelogCard(
    entry: ChangelogEntry,
    latest: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(RepoCard)
            .border(1.dp, RepoOutlineSoft, RoundedCornerShape(14.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VersionPill(entry.version)
            Spacer(Modifier.width(8.dp))
            Text(
                text = CatalogParser.formatDate(entry.date),
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
                modifier = Modifier.weight(1f),
            )
            if (latest) {
                Text(
                    text = stringResource(R.string.latest_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoGreen,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x2234D399))
                        .border(1.dp, Color(0x5534D399), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (entry.changes.isEmpty()) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = stringResource(R.string.changelog_empty),
                style = MaterialTheme.typography.bodySmall,
                color = RepoMuted,
            )
        } else {
            entry.changes.forEach { change ->
                Row(modifier = Modifier.padding(top = 7.dp)) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepoCyan,
                        modifier = Modifier.width(12.dp),
                    )
                    Text(
                        text = change,
                        style = MaterialTheme.typography.bodySmall,
                        color = RepoTextSoft,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentsSection(moduleId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable(moduleId) { mutableStateOf(false) }
    var loaded by rememberSaveable(moduleId) { mutableStateOf(false) }
    var loading by remember(moduleId) { mutableStateOf(false) }
    var loadFailed by remember(moduleId) { mutableStateOf(false) }
    var unavailable by remember(moduleId) { mutableStateOf(false) }
    var comments by remember(moduleId) { mutableStateOf<List<ModuleComment>>(emptyList()) }
    var postFailed by remember(moduleId) { mutableStateOf(false) }
    var posting by remember(moduleId) { mutableStateOf(false) }
    var name by rememberSaveable(moduleId) { mutableStateOf(CommentsRepository.storedName(context)) }
    var draft by rememberSaveable(moduleId) { mutableStateOf("") }

    fun loadComments(force: Boolean = false) {
        if (loading) return
        loading = true
        loadFailed = false
        unavailable = false
        scope.launch {
            try {
                comments = CommentsRepository.load(moduleId, force)
                loaded = true
            } catch (_: CommentsUnavailableException) {
                unavailable = true
                loaded = true
                comments = emptyList()
            } catch (_: Exception) {
                loadFailed = true
            } finally {
                loading = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(RepoCard)
                .border(1.dp, RepoOutlineSoft, RoundedCornerShape(14.dp))
                .clickable {
                    expanded = !expanded
                    if (expanded && !loaded && !loading) loadComments()
                }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(13.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(RepoCyan),
            )
            Spacer(Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.comments_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = RepoText,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                if (loaded && !unavailable) {
                    Text(
                        text = stringResource(R.string.comments_count, comments.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = RepoMuted,
                    )
                }
            }
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = RepoCyan,
                    strokeWidth = 1.8.dp,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = stringResource(if (expanded) R.string.comments_hide else R.string.comments_show),
                style = MaterialTheme.typography.labelSmall,
                color = RepoCyan,
                fontWeight = FontWeight.Bold,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RepoCard)
                    .border(1.dp, RepoOutlineSoft, RoundedCornerShape(14.dp))
                    .padding(12.dp),
            ) {
                when {
                    loading && !loaded -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = RepoCyan,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.comments_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = RepoMuted,
                            )
                        }
                    }
                    loadFailed -> {
                        Text(
                            text = stringResource(R.string.comments_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = RepoDanger,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF0E2630))
                                .border(1.dp, Color(0xFF184554), RoundedCornerShape(9.dp))
                                .clickable { loadComments(true) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.comments_retry),
                                style = MaterialTheme.typography.labelMedium,
                                color = RepoCyanBright,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    unavailable -> {
                        Text(
                            text = stringResource(R.string.comments_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = RepoMuted,
                        )
                    }
                    else -> {
                        if (comments.isEmpty()) {
                            Text(
                                text = stringResource(R.string.comments_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = RepoMuted,
                            )
                        } else {
                            comments.forEachIndexed { index, comment ->
                                CommentRow(comment)
                                if (index != comments.lastIndex) {
                                    HorizontalDivider(color = RepoOutlineSoft.copy(alpha = 0.7f))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (it.length <= 32) name = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.comments_name_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepoMuted,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = RepoText,
                                unfocusedTextColor = RepoText,
                                focusedContainerColor = RepoSurfaceVariant,
                                unfocusedContainerColor = RepoSurfaceVariant,
                                focusedBorderColor = RepoCyan.copy(alpha = 0.8f),
                                unfocusedBorderColor = RepoOutline,
                                cursorColor = RepoCyan,
                                focusedPlaceholderColor = RepoMuted,
                                unfocusedPlaceholderColor = RepoMuted,
                            ),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { if (it.length <= 500) draft = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.comments_input_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepoMuted,
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = RepoText,
                                unfocusedTextColor = RepoText,
                                focusedContainerColor = RepoSurfaceVariant,
                                unfocusedContainerColor = RepoSurfaceVariant,
                                focusedBorderColor = RepoCyan.copy(alpha = 0.8f),
                                unfocusedBorderColor = RepoOutline,
                                cursorColor = RepoCyan,
                                focusedPlaceholderColor = RepoMuted,
                                unfocusedPlaceholderColor = RepoMuted,
                            ),
                        )
                        if (postFailed) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.comments_post_error),
                                style = MaterialTheme.typography.labelSmall,
                                color = RepoDanger,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val text = draft.trim()
                                if (text.length < 2 || posting) return@Button
                                posting = true
                                postFailed = false
                                scope.launch {
                                    try {
                                        val posted = CommentsRepository.post(
                                            moduleId = moduleId,
                                            rawName = name,
                                            rawText = text,
                                            anonymousFallback = context.getString(R.string.comments_anonymous),
                                        )
                                        CommentsRepository.storeName(context, name.trim())
                                        comments = (listOf(posted) + comments.filterNot { it.id == posted.id })
                                            .sortedWith(
                                                compareByDescending<ModuleComment> { it.time }
                                                    .thenByDescending { it.id }
                                            )
                                        draft = ""
                                        loaded = true
                                    } catch (_: Exception) {
                                        postFailed = true
                                    } finally {
                                        posting = false
                                    }
                                }
                            },
                            enabled = !posting && draft.trim().length >= 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RepoCyan,
                                contentColor = RepoInk,
                                disabledContainerColor = RepoOutline,
                                disabledContentColor = RepoMuted,
                            ),
                        ) {
                            if (posting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    color = RepoInk,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = stringResource(R.string.comments_sending),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.comments_send),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: ModuleComment) {
    val timeText = remember(comment.time) {
        try {
            val locale = Locale.getDefault()
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                .format(Date(comment.time * 1000L))
        } catch (_: Exception) {
            ""
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0xFF12354A))
                .border(1.dp, Color(0xFF1E4A5F), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = comment.name.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.labelMedium,
                color = RepoCyanBright,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = RepoText,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoMuted,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodySmall,
                color = RepoTextSoft,
            )
        }
    }
}
