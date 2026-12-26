package com.lightkrusher.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModuleDetailSheet(
    module: ModuleItem,
    downloads: Long,
    download: DownloadState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: (DownloadState.Done) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onOpenSource: (ModuleItem) -> Unit,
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
            InfoCard(module = module, onOpenSource = onOpenSource)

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
private fun InfoCard(
    module: ModuleItem,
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
