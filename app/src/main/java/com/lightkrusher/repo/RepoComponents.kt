package com.lightkrusher.repo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun DownloadState.runningFor(id: String): DownloadState.Running? =
    (this as? DownloadState.Running)?.takeIf { it.moduleId == id }

fun DownloadState.doneFor(id: String): DownloadState.Done? =
    (this as? DownloadState.Done)?.takeIf { it.moduleId == id }

fun DownloadState.failedFor(id: String): DownloadState.Failed? =
    (this as? DownloadState.Failed)?.takeIf { it.moduleId == id }

@Composable
fun ModuleBadge(module: ModuleItem, size: Dp = 44.dp) {
    val palette = AccentPalette[module.accentIndex % AccentPalette.size]
    val shape = RoundedCornerShape((size.value * 0.28f).dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(palette[0], Color(0xFF0A1322))))
            .border(1.dp, palette[1].copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = module.badgeLetter,
            style = if (size >= 48.dp) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = palette[1],
            fontWeight = FontWeight.ExtraBold,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(if (size >= 48.dp) 7.dp else 5.dp)
                .size(if (size >= 48.dp) 7.dp else 6.dp)
                .clip(CircleShape)
                .background(palette[1]),
        )
    }
}

@Composable
fun VersionPill(text: String) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = RepoCyanBright,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFF0B2B3B))
            .border(1.dp, Color(0xFF16465A), RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun TagChip(text: String, color: Color = RepoMuted) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFF101D30))
            .border(1.dp, RepoOutlineSoft, RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun DownloadCount(
    count: Long,
    modifier: Modifier = Modifier,
    color: Color = RepoTextSoft,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_download),
            contentDescription = null,
            tint = RepoCyan,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.download_count, CatalogParser.formatCount(count)),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
fun DownloadProgressBlock(
    running: DownloadState.Running,
    modifier: Modifier = Modifier,
) {
    val fraction = running.progress
    val percent = if (fraction >= 0f) "${(fraction * 100f).toInt().coerceIn(0, 100)}%" else ""
    val sizeText = when {
        running.total > 0L -> "${CatalogParser.formatBytes(running.bytes)} / ${CatalogParser.formatBytes(running.total)}"
        running.bytes > 0L -> CatalogParser.formatBytes(running.bytes)
        else -> ""
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                color = RepoCyan,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (percent.isBlank()) stringResource(R.string.downloading) else stringResource(R.string.downloading_percent, percent),
                style = MaterialTheme.typography.labelLarge,
                color = RepoCyanBright,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            if (sizeText.isNotBlank()) {
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoMuted,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val barModifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(99.dp))
        if (fraction >= 0f) {
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                modifier = barModifier,
                color = RepoCyan,
                trackColor = RepoOutline,
                strokeCap = StrokeCap.Round,
            )
        } else {
            LinearProgressIndicator(
                modifier = barModifier,
                color = RepoCyan,
                trackColor = RepoOutline,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun DownloadDoneBlock(
    done: DownloadState.Done,
    compact: Boolean,
    onDownload: () -> Unit,
    onInstall: (DownloadState.Done) -> Unit,
    modifier: Modifier = Modifier,
) {
    val buttonHeight = if (compact) 38.dp else 44.dp
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = RepoGreen,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.ready_to_install, CatalogParser.formatBytes(done.size)),
                style = MaterialTheme.typography.labelMedium,
                color = RepoGreen,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onInstall(done) },
                modifier = Modifier
                    .weight(1f)
                    .height(buttonHeight),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RepoGreen,
                    contentColor = RepoInk,
                ),
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.install_apk),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            OutlinedButton(
                onClick = onDownload,
                modifier = Modifier.height(buttonHeight),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                border = BorderStroke(1.dp, RepoOutline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RepoTextSoft),
            ) {
                Text(
                    text = stringResource(if (compact) R.string.retry_compact else R.string.download_again),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun DownloadFailedBlock(
    failed: DownloadState.Failed,
    compact: Boolean,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buttonHeight = if (compact) 36.dp else 42.dp
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = RepoDanger,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.download_failed, failed.message),
                style = MaterialTheme.typography.labelMedium,
                color = RepoDanger,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(7.dp))
        OutlinedButton(
            onClick = onDownload,
            modifier = Modifier.height(buttonHeight),
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
            border = BorderStroke(1.dp, RepoDanger.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = RepoDanger),
        ) {
            Text(
                text = stringResource(if (compact) R.string.retry_download_compact else R.string.retry_download),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
