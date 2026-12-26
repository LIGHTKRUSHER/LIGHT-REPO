package com.lightkrusher.repo

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun RepoApp(vm: CatalogViewModel = viewModel()) {
    val catalog by vm.state.collectAsState()
    val download by vm.download.collectAsState()
    val context = LocalContext.current

    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("all") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }

    val categories = remember(catalog.modules) {
        CatalogParser.collectCategories(catalog.modules)
    }
    val categoryCounts = remember(catalog.modules, categories) {
        categories.associateWith { category ->
            catalog.modules.count { category in it.categories }
        }
    }
    val effectiveCategory = if (selectedCategory == "all" || selectedCategory in categories) {
        selectedCategory
    } else {
        "all"
    }
    val filtered = remember(catalog.modules, query, effectiveCategory) {
        val q = query.trim().lowercase()
        catalog.modules.filter { module ->
            val matchCategory = effectiveCategory == "all" || effectiveCategory in module.categories
            val matchQuery = q.isBlank() ||
                module.name.lowercase().contains(q) ||
                module.subtitle.lowercase().contains(q) ||
                module.description.lowercase().contains(q) ||
                module.version.lowercase().contains(q) ||
                module.category.lowercase().contains(q) ||
                module.categories.any { it.contains(q) } ||
                module.tags.any { it.lowercase().contains(q) }
            matchCategory && matchQuery
        }
    }
    val detailModule = selectedId?.let { id -> catalog.modules.firstOrNull { it.id == id } }

    var promptedInstall by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(download) {
        if (download is DownloadState.Running || download is DownloadState.Paused) {
            promptedInstall = null
            return@LaunchedEffect
        }
        val done = download as? DownloadState.Done ?: return@LaunchedEffect
        if (!done.fileName.endsWith(".apk", ignoreCase = true)) return@LaunchedEffect
        if (promptedInstall == done.path) return@LaunchedEffect
        promptedInstall = done.path
        if (canInstallPackages(context)) {
            launchApkInstaller(context, done.path)
        } else {
            Toast.makeText(context, context.getString(R.string.toast_allow_install), Toast.LENGTH_LONG).show()
            openInstallPermission(context)
        }
    }

    val installAction: (DownloadState.Done) -> Unit = { done ->
        if (done.fileName.endsWith(".apk", ignoreCase = true)) {
            installApkWithPermission(context, done.path)
        } else {
            openDownloadedFile(context, done.path, done.fileName)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to RepoBgTop,
                    0.28f to RepoBg,
                    1f to RepoBg,
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            AppHeader(
                refreshing = catalog.refreshing,
                onRefresh = vm::refresh,
            )
            StatsStrip(
                totalDownloads = catalog.totalDownloads,
                moduleCount = catalog.modules.size,
                loading = catalog.loading || catalog.statsLoading,
            )
            if (catalog.modules.isNotEmpty() && categories.isNotEmpty()) {
                CategoryTabBar(
                    categories = categories,
                    counts = categoryCounts,
                    totalCount = catalog.modules.size,
                    selectedCategory = effectiveCategory,
                    onSelectCategory = { selectedCategory = it },
                )
            }
            if (catalog.modules.isNotEmpty()) {
                SearchAndFilters(
                    query = query,
                    onQueryChange = { query = it },
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                when {
                    catalog.loading && catalog.modules.isEmpty() -> LoadingView()
                    catalog.modules.isEmpty() -> ErrorView(
                        message = catalog.error ?: stringResource(R.string.error_load_catalog),
                        onRetry = vm::refresh,
                    )
                    else -> CatalogList(
                        catalog = catalog,
                        filtered = filtered,
                        query = query,
                        selectedCategory = effectiveCategory,
                        download = download,
                        onClearQuery = {
                            query = ""
                            selectedCategory = "all"
                        },
                        onOpen = { module -> selectedId = module.id },
                        onDownload = { module -> vm.downloadModule(module) },
                        onInstall = installAction,
                        onPause = vm::pauseDownload,
                        onResume = vm::resumeDownload,
                        onCancel = vm::cancelDownload,
                        onRetry = vm::refresh,
                    )
                }
            }
        }
    }

    if (detailModule != null) {
        ModuleDetailSheet(
            module = detailModule,
            downloads = catalog.downloadsFor(detailModule),
            download = download,
            onDismiss = { selectedId = null },
            onDownload = { vm.downloadModule(detailModule) },
            onInstall = installAction,
            onPause = vm::pauseDownload,
            onResume = vm::resumeDownload,
            onCancel = vm::cancelDownload,
            onOpenSource = { module ->
                if (module.source.isNotBlank()) {
                    openExternalUrl(context, "https://github.com/${module.source}/releases")
                }
            },
        )
    }
}

@Composable
private fun AppHeader(
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_light_logo),
            contentDescription = null,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(13.dp)),
        )
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "LIGHT",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = RepoText,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = " REPO",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = RepoCyan,
                    letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.width(7.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(RepoGreen),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "NATIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoGreen,
                    letterSpacing = 0.6.sp,
                )
            }
            Text(
                text = stringResource(R.string.header_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = RepoMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onRefresh,
            enabled = !refreshing,
            modifier = Modifier.size(40.dp),
        ) {
            if (refreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = RepoCyan,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.refresh_cd),
                    tint = RepoTextSoft,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun StatsStrip(
    totalDownloads: Long,
    moduleCount: Int,
    loading: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF0D2333), Color(0xFF0B1628), Color(0xFF131735))
                )
            )
            .border(1.dp, Color(0xFF1D3550), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    tint = RepoCyan,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.total_downloads_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoMuted,
                    letterSpacing = 0.7.sp,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = CatalogParser.formatCount(totalDownloads),
                    style = MaterialTheme.typography.headlineSmall,
                    color = RepoText,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.downloads_unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoMuted,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
                if (loading && totalDownloads == 0L) {
                    Spacer(Modifier.width(7.dp))
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .size(12.dp),
                        color = RepoCyan,
                        strokeWidth = 2.dp,
                    )
                }
            }
            Text(
                text = stringResource(R.string.downloads_source),
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(42.dp)
                .background(RepoOutline.copy(alpha = 0.65f)),
        )
        Column(
            modifier = Modifier.padding(start = 14.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = stringResource(R.string.module_label),
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
                letterSpacing = 0.7.sp,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = moduleCount.toString(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = RepoText,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.apk_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoCyanBright,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
            Text(
                text = stringResource(R.string.source_official),
                style = MaterialTheme.typography.labelSmall,
                color = RepoMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SearchAndFilters(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = 4.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepoMuted,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = RepoMuted,
                    modifier = Modifier.size(19.dp),
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.clear_search_cd),
                            tint = RepoMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            textStyle = MaterialTheme.typography.bodyMedium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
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
    }
}

@Composable
private fun CategoryTabBar(
    categories: List<String>,
    counts: Map<String, Int>,
    totalCount: Int,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.category_section_label),
            style = MaterialTheme.typography.labelSmall,
            color = RepoMuted,
            letterSpacing = 1.1.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CategoryTab(
                label = stringResource(R.string.category_all),
                count = totalCount,
                selected = selectedCategory == "all",
                onClick = { onSelectCategory("all") },
            )
            categories.forEach { category ->
                CategoryTab(
                    label = categoryTitle(category),
                    count = counts[category] ?: 0,
                    selected = selectedCategory == category,
                    onClick = { onSelectCategory(category) },
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        0f to RepoOutline.copy(alpha = 0.9f),
                        1f to Color.Transparent,
                    )
                ),
        )
    }
}

@Composable
private fun categoryTitle(category: String): String {
    val res = CatalogParser.categoryTitleRes(category)
    return if (res != 0) stringResource(res) else category.replaceFirstChar { it.uppercase() }
}

@Composable
private fun CategoryTab(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = 10.dp,
        topEnd = 10.dp,
        bottomStart = 4.dp,
        bottomEnd = 4.dp,
    )
    Column(
        modifier = Modifier
            .clip(shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .background(if (selected) RepoCyan.copy(alpha = 0.09f) else Color.Transparent)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) RepoCyanBright else RepoTextSoft,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) RepoCyan.copy(alpha = 0.22f) else RepoSurfaceVariant)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) RepoCyanBright else RepoMuted,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(CircleShape)
                .background(
                    if (selected) {
                        Brush.horizontalGradient(listOf(RepoCyan, RepoPurple))
                    } else {
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                    }
                ),
        )
    }
}

@Composable
private fun CatalogList(
    catalog: CatalogUiState,
    filtered: List<ModuleItem>,
    query: String,
    selectedCategory: String,
    download: DownloadState,
    onClearQuery: () -> Unit,
    onOpen: (ModuleItem) -> Unit,
    onDownload: (ModuleItem) -> Unit,
    onInstall: (DownloadState.Done) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (catalog.error != null) {
            item(key = "error-banner") {
                CacheErrorBanner(
                    message = catalog.error.orEmpty(),
                    fromCache = catalog.fromCache,
                    onRetry = onRetry,
                )
            }
        }
        item(key = "list-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (query.isNotBlank()) {
                        stringResource(R.string.search_results_count, filtered.size, query.trim())
                    } else {
                        stringResource(R.string.modules_title)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = RepoTextSoft,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (catalog.modules.isNotEmpty()) {
                    Text(
                        text = if (query.isBlank()) {
                            stringResource(R.string.catalog_count, filtered.size, catalog.modules.size)
                        } else {
                            stringResource(R.string.module_count, catalog.modules.size)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = RepoMuted,
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            item(key = "empty") {
                EmptyResult(
                    query = query,
                    category = selectedCategory,
                    onReset = onClearQuery,
                )
            }
        } else {
            items(filtered, key = { it.id }) { module ->
                ModuleCard(
                    module = module,
                    downloads = catalog.downloadsFor(module),
                    download = download,
                    onOpen = { onOpen(module) },
                    onDownload = { onDownload(module) },
                    onInstall = onInstall,
                    onPause = onPause,
                    onResume = onResume,
                    onCancel = onCancel,
                )
            }
        }
        item(key = "footer") {
            CatalogFooter(
                moduleCount = catalog.modules.size,
                totalDownloads = catalog.totalDownloads,
            )
        }
    }
}

@Composable
private fun ModuleCard(
    module: ModuleItem,
    downloads: Long,
    download: DownloadState,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onInstall: (DownloadState.Done) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val running = download.runningFor(module.id)
    val paused = download.pausedFor(module.id)
    val done = download.doneFor(module.id)
    val failed = download.failedFor(module.id)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(RepoCardHigh, RepoCard)))
            .border(1.dp, RepoOutlineSoft, shape)
            .clickable(onClick = onOpen)
            .padding(14.dp)
            .animateContentSize(),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            ModuleBadge(module, size = 44.dp)
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = module.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = RepoText,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(7.dp))
                    VersionPill(module.version)
                }
                if (module.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = module.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = RepoCyanBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DownloadCount(downloads)
                    Text("·", style = MaterialTheme.typography.labelSmall, color = RepoMuted)
                    Text(
                        text = module.size.ifBlank { "-" },
                        style = MaterialTheme.typography.labelSmall,
                        color = RepoMuted,
                        maxLines = 1,
                    )
                    Text("·", style = MaterialTheme.typography.labelSmall, color = RepoMuted)
                    Text(
                        text = CatalogParser.formatDate(module.updated).ifBlank { "-" },
                        style = MaterialTheme.typography.labelSmall,
                        color = RepoMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(9.dp))
        Text(
            text = module.description,
            style = MaterialTheme.typography.bodySmall,
            color = RepoTextSoft,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (module.tags.isNotEmpty()) {
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                module.tags.forEach { tag -> TagChip(tag) }
                TagChip(
                    text = CatalogParser.categoryLabel(module.category),
                    color = RepoPurple,
                )
            }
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
                compact = true,
                onDownload = onDownload,
                onInstall = onInstall,
            )
            failed != null -> DownloadFailedBlock(
                failed = failed,
                compact = true,
                onDownload = onDownload,
            )
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = module.requires.ifBlank { module.author },
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onOpen,
                    modifier = Modifier.height(36.dp),
                    contentPadding = PaddingValues(horizontal = 9.dp),
                ) {
                    Text(
                        text = stringResource(R.string.detail_button),
                        style = MaterialTheme.typography.labelMedium,
                        color = RepoTextSoft,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onDownload,
                    enabled = module.hasDownload,
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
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
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.download_button_short),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun CacheErrorBanner(
    message: String,
    fromCache: Boolean,
    onRetry: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x22FF6B81))
            .border(1.dp, Color(0x55FF6B81), RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WarnIcon(
            size = 17.dp,
            tint = RepoDanger,
        )
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(if (fromCache) R.string.error_banner_cache else R.string.error_banner_load),
                style = MaterialTheme.typography.labelMedium,
                color = RepoDanger,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = RepoTextSoft,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 10.dp)) {
            Text(stringResource(R.string.retry_short), style = MaterialTheme.typography.labelMedium, color = RepoCyanBright)
        }
    }
}

@Composable
private fun WarnIcon(size: androidx.compose.ui.unit.Dp, tint: Color) {
    Icon(
        imageVector = Icons.Default.Warning,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(size),
    )
}

@Composable
private fun LoadingView() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = RepoCyan,
                strokeWidth = 3.dp,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.loading_catalog),
                style = MaterialTheme.typography.bodySmall,
                color = RepoMuted,
            )
        }
    }
}

@Composable
private fun ErrorView(
    message: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x22FF6B81))
                    .border(1.dp, Color(0x55FF6B81), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = RepoDanger,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.error_load_title),
                style = MaterialTheme.typography.titleMedium,
                color = RepoText,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = RepoMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RepoCyan,
                    contentColor = RepoInk,
                ),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(stringResource(R.string.retry_button), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun EmptyResult(
    query: String,
    category: String,
    onReset: () -> Unit,
) {
    val axmanagerEmpty = category == "axmanager" && query.isBlank()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = RepoMuted,
            modifier = Modifier.size(34.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (axmanagerEmpty) {
                stringResource(R.string.empty_axmanager_title)
            } else {
                stringResource(R.string.empty_title)
            },
            style = MaterialTheme.typography.titleSmall,
            color = RepoText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (axmanagerEmpty) {
                stringResource(R.string.empty_axmanager_subtitle)
            } else {
                stringResource(if (query.isNotBlank()) R.string.empty_subtitle_query else R.string.empty_subtitle_filter)
            },
            style = MaterialTheme.typography.bodySmall,
            color = RepoMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onReset) {
            Text(
                text = stringResource(if (axmanagerEmpty) R.string.show_all_modules else R.string.reset_search),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogFooter(
    moduleCount: Int,
    totalDownloads: Long,
) {
    val context = LocalContext.current
    val links = listOf(
        Triple(R.drawable.ic_social_telegram, stringResource(R.string.social_telegram), "https://t.me/lightkrushercommunity"),
        Triple(R.drawable.ic_social_magisk, stringResource(R.string.social_magisk), "https://www.magiskmodule.com/author/lightkrusher"),
        Triple(R.drawable.ic_social_github, stringResource(R.string.social_github), "https://github.com/LIGHTKRUSHER"),
        Triple(R.drawable.ic_bolt, stringResource(R.string.social_website), "https://lightkrusher.github.io/light-krusher-shizuku-repo/"),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = Color(0xFF0D1728),
            shape = RoundedCornerShape(99.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, RepoOutlineSoft),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    tint = RepoCyan,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.footer_stats, CatalogParser.formatCount(totalDownloads), moduleCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = RepoTextSoft,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.social_title),
            style = MaterialTheme.typography.labelSmall,
            color = RepoMuted,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(7.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            links.forEach { (icon, label, url) ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(RepoSurfaceVariant)
                        .border(1.dp, RepoOutline, RoundedCornerShape(99.dp))
                        .clickable { openExternalUrl(context, url) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = RepoCyan,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = RepoTextSoft,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.footer_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = RepoMuted,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.footer_source),
            style = MaterialTheme.typography.labelSmall,
            color = RepoMuted,
        )
    }
}
