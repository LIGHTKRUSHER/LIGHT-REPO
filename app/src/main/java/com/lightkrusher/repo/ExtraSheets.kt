package com.lightkrusher.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetScaffold(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = RepoText,
                fontWeight = FontWeight.Bold,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = RepoMuted,
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SectionHeader(iconRes: Int, title: String) {
    Row(
        modifier = Modifier.padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = RepoCyan,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = RepoMuted,
        )
    }
}

@Composable
private fun LanguageRow(
    label: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            modifier = Modifier.size(38.dp),
        )
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) RepoCyanBright else RepoText,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoMuted,
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) RepoText else RepoMuted,
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = RepoInk,
                checkedTrackColor = RepoCyan,
                uncheckedThumbColor = RepoMuted,
                uncheckedTrackColor = RepoSurfaceVariant,
                uncheckedBorderColor = RepoOutline,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    autoCheck: Boolean,
    wifiOnly: Boolean,
    moduleNotifications: Boolean,
    versionName: String,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onToggleModuleNotifications: (Boolean) -> Unit,
    onPickLanguage: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val currentTag = remember { AppLanguage.storedTag(context) }
    SheetScaffold(
        title = stringResource(R.string.settings_title),
        subtitle = stringResource(R.string.settings_version, versionName),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(iconRes = R.drawable.ic_language, title = stringResource(R.string.settings_language_section))
            LanguageRow(
                label = stringResource(R.string.language_system),
                desc = stringResource(R.string.language_system_desc),
                selected = currentTag.isBlank(),
                onClick = { onPickLanguage(AppLanguage.TAG_SYSTEM) },
            )
            AppLanguage.options.forEach { option ->
                LanguageRow(
                    label = option.nativeLabel,
                    desc = "",
                    selected = currentTag == option.tag,
                    onClick = { onPickLanguage(option.tag) },
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.language_note),
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
            )
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = RepoOutlineSoft)
            Spacer(Modifier.height(12.dp))
            SectionHeader(iconRes = R.drawable.ic_download, title = stringResource(R.string.settings_update_section))
            ToggleRow(
                title = stringResource(R.string.settings_auto_update),
                desc = stringResource(R.string.settings_auto_update_desc),
                checked = autoCheck,
                enabled = true,
                onCheckedChange = onToggleAutoCheck,
            )
            ToggleRow(
                title = stringResource(R.string.settings_wifi_only),
                desc = stringResource(R.string.settings_wifi_only_desc),
                checked = wifiOnly,
                enabled = autoCheck,
                onCheckedChange = onToggleWifiOnly,
            )
            ToggleRow(
                title = stringResource(R.string.settings_module_notif_title),
                desc = stringResource(R.string.settings_module_notif_desc),
                checked = moduleNotifications,
                enabled = true,
                onCheckedChange = onToggleModuleNotifications,
            )
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = RepoOutlineSoft)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenHistory)
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_history),
                    contentDescription = null,
                    tint = RepoCyan,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = stringResource(R.string.settings_history_row),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepoText,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepoMuted,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistorySheet(
    history: List<HistoryEntry>,
    onDismiss: () -> Unit,
) {
    SheetScaffold(
        title = stringResource(R.string.history_title),
        subtitle = stringResource(R.string.history_subtitle),
        onDismiss = onDismiss,
    ) {
        if (history.isEmpty()) {
            Text(
                text = stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodySmall,
                color = RepoMuted,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            return@SheetScaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            items(
                history,
                key = { "${it.moduleId}|${it.fileName}|${it.timestamp}" },
            ) { entry ->
                HistoryRow(entry)
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry) {
    val context = LocalContext.current
    val exists = remember(entry.path) { File(entry.path).exists() }
    val isApk = entry.fileName.endsWith(".apk", ignoreCase = true)
    val dateText = remember(entry.timestamp) {
        try {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, AppLanguage.currentLocale())
                .format(Date(entry.timestamp))
        } catch (_: Exception) {
            ""
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(RepoCard)
            .border(1.dp, RepoOutlineSoft, RoundedCornerShape(14.dp))
            .padding(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = RepoText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (entry.version.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        VersionPill(entry.version)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOf(
                        dateText,
                        CatalogParser.formatBytes(entry.size),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoMuted,
                )
            }
            if (entry.verified) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_verified),
                    contentDescription = stringResource(R.string.checksum_verified),
                    tint = RepoCyan,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (exists) {
            Button(
                onClick = {
                    if (isApk) {
                        installApkWithPermission(context, entry.path)
                    } else {
                        openDownloadedFile(context, entry.path, entry.fileName)
                    }
                },
                modifier = Modifier.height(36.dp),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RepoGreen,
                    contentColor = RepoInk,
                ),
            ) {
                Text(
                    text = stringResource(if (isApk) R.string.history_reinstall else R.string.history_open),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.history_removed),
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
            )
        }
    }
}

data class FeedEntry(
    val module: ModuleItem,
    val entry: ChangelogEntry,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(
    modules: List<ModuleItem>,
    onDismiss: () -> Unit,
    onOpenModule: (String) -> Unit,
) {
    val items = remember(modules) {
        modules.flatMap { module -> module.changelog.map { entry -> FeedEntry(module, entry) } }
            .filter { it.entry.version.isNotBlank() || it.entry.changes.isNotEmpty() }
            .sortedWith(compareByDescending<FeedEntry> { it.entry.date }.thenByDescending { it.entry.version })
            .take(40)
    }
    SheetScaffold(
        title = stringResource(R.string.whats_new_title),
        subtitle = stringResource(R.string.whats_new_subtitle),
        onDismiss = onDismiss,
    ) {
        if (items.isEmpty()) {
            Text(
                text = stringResource(R.string.whats_new_empty),
                style = MaterialTheme.typography.bodySmall,
                color = RepoMuted,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            return@SheetScaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            items(
                items,
                key = { "${it.module.id}|${it.entry.version}|${it.entry.date}" },
            ) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(RepoCard)
                        .border(1.dp, RepoOutlineSoft, RoundedCornerShape(14.dp))
                        .clickable { onOpenModule(item.module.id) }
                        .padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModuleBadge(item.module, size = 32.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.module.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = RepoText,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.module.subtitle.isNotBlank()) {
                                Text(
                                    text = item.module.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RepoMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        VersionPill(item.entry.version)
                    }
                    if (item.entry.date.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = CatalogParser.formatDate(item.entry.date),
                            style = MaterialTheme.typography.labelSmall,
                            color = RepoMuted,
                        )
                    }
                    item.entry.changes.take(8).forEach { change ->
                        Row(modifier = Modifier.padding(top = 5.dp)) {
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetSheet(
    pack: PresetPack,
    modules: List<ModuleItem>,
    onDismiss: () -> Unit,
    onDownloadAll: (List<ModuleItem>) -> Unit,
    onOpenModule: (String) -> Unit,
) {
    val items = remember(pack, modules) { PresetPacks.modulesFor(pack, modules) }
    SheetScaffold(
        title = stringResource(pack.titleRes),
        subtitle = stringResource(R.string.preset_sheet_subtitle),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(pack.descriptionRes),
                style = MaterialTheme.typography.labelMedium,
                color = RepoCyanBright,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.preset_modules_count, items.size),
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
            )
            Spacer(Modifier.height(10.dp))
            items.forEach { module ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(RepoCard)
                        .border(1.dp, RepoOutlineSoft, RoundedCornerShape(12.dp))
                        .clickable { onOpenModule(module.id) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ModuleBadge(module, size = 36.dp)
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = module.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = RepoText,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (module.subtitle.isNotBlank()) {
                            Text(
                                text = module.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = RepoCyanBright,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    VersionPill(module.version)
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = { onDownloadAll(items) },
                enabled = items.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RepoCyan,
                    contentColor = RepoInk,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = stringResource(R.string.preset_download_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
