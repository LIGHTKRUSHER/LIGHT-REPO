package com.lightkrusher.repo

import android.app.Application
import android.content.Context
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale

data class CatalogUiState(
    val modules: List<ModuleItem> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false,
    val lastSync: Long = 0L,
    val stats: Map<String, Long> = emptyMap(),
    val statsLoading: Boolean = false,
    val downloadUrls: Map<String, String> = emptyMap(),
    val digests: Map<String, String> = emptyMap(),
    val installStates: Map<String, ModuleInstallState> = emptyMap(),
    val device: DeviceProfile = DeviceProfile(),
    val favorites: Set<String> = emptySet(),
    val queue: List<QueueItem> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val selfUpdate: SelfUpdateInfo? = null,
    val autoCheckUpdate: Boolean = true,
    val wifiOnlyUpdate: Boolean = true,
    val moduleNotifications: Boolean = true,
) {
    fun downloadsFor(module: ModuleItem): Long =
        maxOf(stats[module.id] ?: 0L, module.downloads).coerceAtLeast(0L)

    val totalDownloads: Long
        get() = modules.sumOf { downloadsFor(it) }
}

sealed interface DownloadState {
    data object Idle : DownloadState

    data class Running(
        val moduleId: String,
        val fileName: String,
        val progress: Float,
        val bytes: Long,
        val total: Long,
    ) : DownloadState

    data class Paused(
        val moduleId: String,
        val fileName: String,
        val progress: Float,
        val bytes: Long,
        val total: Long,
    ) : DownloadState

    data class Done(
        val moduleId: String,
        val fileName: String,
        val path: String,
        val size: Long,
        val verified: Boolean = false,
    ) : DownloadState

    data class Failed(
        val moduleId: String,
        val message: String,
    ) : DownloadState
}

class CatalogViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val prefs = app.getSharedPreferences("repo_cache", Context.MODE_PRIVATE)
    private val catalogFile = File(app.filesDir, "catalog.json")

    private val _state = MutableStateFlow(CatalogUiState())
    val state: StateFlow<CatalogUiState> = _state.asStateFlow()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    private var lastStatsAttempt = 0L
    private var selfCheckJob: Job? = null

    private enum class StopMode { NONE, PAUSE, CANCEL }

    private var downloadJob: Job? = null
    private var stopMode = StopMode.NONE
    @Volatile
    private var activeConnection: HttpURLConnection? = null

    init {
        val cachedStats = loadLongMap("stats_json")
        val cachedUrls = loadStringMap("urls_json")
        val cachedDigests = loadStringMap("digests_json")
        val favorites = prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        val history = HistoryCodec.fromJson(prefs.getString("history_json", null))
        _state.update {
            it.copy(
                stats = cachedStats,
                downloadUrls = cachedUrls,
                digests = cachedDigests,
                favorites = favorites,
                history = history,
                autoCheckUpdate = SelfUpdate.autoCheckEnabled(app),
                wifiOnlyUpdate = SelfUpdate.wifiOnlyEnabled(app),
                moduleNotifications = UpdateNotifications.moduleNotificationsEnabled(app),
            )
        }
        lastStatsAttempt = prefs.getLong("stats_at", 0L)
        loadCache()
        refresh()
        refreshDeviceState()
    }

    private fun loadLongMap(key: String): Map<String, Long> {
        return try {
            val raw = prefs.getString(key, null) ?: return emptyMap()
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = obj.optLong(k, 0L).coerceAtLeast(0L)
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun loadStringMap(key: String): Map<String, String> {
        return try {
            val raw = prefs.getString(key, null) ?: return emptyMap()
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val value = obj.optString(k, "")
                if (value.isNotBlank()) out[k] = value
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun mapToJson(map: Map<String, *>): String {
        val obj = JSONObject()
        for ((key, value) in map) obj.put(key, value)
        return obj.toString()
    }

    private fun loadCache() {
        try {
            if (!catalogFile.exists()) return
            val base = CatalogParser.parse(catalogFile.readText(Charsets.UTF_8))
            if (base.isEmpty()) return
            _state.update {
                it.copy(
                    modules = localize(base),
                    loading = false,
                    fromCache = true,
                    lastSync = prefs.getLong("saved_at", 0L),
                )
            }
        } catch (_: Exception) {
            // Cache rusak: abaikan, nanti ambil ulang dari jaringan.
        }
    }

    private fun i18nFileFor(lang: String): File =
        File(app.filesDir, "catalog_i18n_${lang.replace(Regex("[^A-Za-z0-9_-]"), "_")}.json")

    private fun localize(base: List<ModuleItem>): List<ModuleItem> {
        val lang = CatalogParser.translateLangTag(AppLanguage.currentLocale())
        if (lang.isBlank()) return base
        val file = i18nFileFor(lang)
        if (!file.exists()) return base
        return try {
            CatalogParser.applyTranslations(base, file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            base
        }
    }

    fun reloadForLanguage() {
        viewModelScope.launch {
            val base = withContext(Dispatchers.IO) {
                try {
                    if (catalogFile.exists()) {
                        CatalogParser.parse(catalogFile.readText(Charsets.UTF_8))
                    } else {
                        emptyList()
                    }
                } catch (_: Exception) {
                    emptyList()
                }
            }
            if (base.isNotEmpty()) {
                val localized = withContext(Dispatchers.Default) { localize(base) }
                _state.update { it.copy(modules = localized, loading = false) }
            }
            refresh()
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update {
                it.copy(loading = it.modules.isEmpty(), refreshing = true, error = null)
            }
            try {
                val raw = withContext(Dispatchers.IO) {
                    fetchText("${CatalogParser.CATALOG_URL}?t=${System.currentTimeMillis()}")
                }
                val base = withContext(Dispatchers.Default) { CatalogParser.parse(raw) }
                if (base.isEmpty()) throw IllegalStateException(app.getString(R.string.error_empty_catalog))
                val lang = CatalogParser.translateLangTag(AppLanguage.currentLocale())
                val translation = if (lang.isBlank()) null else withContext(Dispatchers.IO) {
                    try {
                        fetchText("${CatalogParser.I18N_BASE_URL}$lang.json?t=${System.currentTimeMillis()}")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                val items = if (translation.isNullOrBlank()) base else withContext(Dispatchers.Default) {
                    try {
                        CatalogParser.applyTranslations(base, translation)
                    } catch (_: Exception) {
                        base
                    }
                }
                val now = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    catalogFile.writeText(raw, Charsets.UTF_8)
                    if (!translation.isNullOrBlank() && lang.isNotBlank()) {
                        i18nFileFor(lang).writeText(translation, Charsets.UTF_8)
                    }
                    prefs.edit().putLong("saved_at", now).apply()
                }
                UpdateNotifications.syncModuleTopics(app)
                _state.update {
                    it.copy(
                        modules = items,
                        loading = false,
                        refreshing = false,
                        error = null,
                        fromCache = false,
                        lastSync = now,
                    )
                }
                refreshStats(items)
                refreshDeviceState()
                checkSelfUpdate()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = e.message?.takeIf { msg -> msg.isNotBlank() } ?: app.getString(R.string.error_load_catalog),
                        fromCache = it.modules.isNotEmpty(),
                    )
                }
            }
        }
    }

    fun refreshDeviceState() {
        val modules = _state.value.modules
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                DeviceInspector.inspectDevice(app) to DeviceInspector.installedStates(app, modules)
            }
            _state.update { it.copy(device = result.first, installStates = result.second) }
        }
    }

    private fun checkSelfUpdate() {
        if (selfCheckJob?.isActive == true) return
        selfCheckJob = viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                try {
                    SelfUpdate.fetchAvailable()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            if (info != null) {
                _state.update { it.copy(selfUpdate = info) }
            }
        }
    }

    private fun refreshStats(items: List<ModuleItem>) {
        val targets = items.filter { it.source.isNotBlank() }
        if (targets.isEmpty()) return
        val now = System.currentTimeMillis()
        val hasCounts = targets.any { _state.value.stats.containsKey(it.id) || it.downloads > 0L }
        if (hasCounts && now - lastStatsAttempt < 60_000L) return
        if (_state.value.statsLoading) return
        lastStatsAttempt = now

        viewModelScope.launch {
            _state.update { it.copy(statsLoading = true) }
            val fetched = withContext(Dispatchers.IO) {
                coroutineScope {
                    targets.map { module ->
                        async {
                            val result = try {
                                fetchReleaseStats(module.source, module)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            module.id to result
                        }
                    }.awaitAll()
                }
            }
            val freshStats = LinkedHashMap<String, Long>()
            val freshUrls = LinkedHashMap<String, String>()
            val freshDigests = LinkedHashMap<String, String>()
            for ((id, result) in fetched) {
                if (result != null) {
                    freshStats[id] = result.downloads
                    if (result.latestApkUrl != null) freshUrls[id] = result.latestApkUrl
                    if (result.latestDigest.isNotBlank()) freshDigests[id] = result.latestDigest
                }
            }
            if (freshStats.isNotEmpty() || freshUrls.isNotEmpty() || freshDigests.isNotEmpty()) {
                _state.update { state ->
                    val merged = LinkedHashMap(state.stats)
                    merged.putAll(freshStats)
                    val mergedUrls = LinkedHashMap(state.downloadUrls)
                    mergedUrls.putAll(freshUrls)
                    val mergedDigests = LinkedHashMap(state.digests)
                    mergedDigests.putAll(freshDigests)
                    prefs.edit()
                        .putString("stats_json", mapToJson(merged))
                        .putString("urls_json", mapToJson(mergedUrls))
                        .putString("digests_json", mapToJson(mergedDigests))
                        .putLong("stats_at", System.currentTimeMillis())
                        .apply()
                    state.copy(
                        stats = merged,
                        downloadUrls = mergedUrls,
                        digests = mergedDigests,
                        statsLoading = false,
                    )
                }
            } else {
                _state.update { it.copy(statsLoading = false) }
            }
        }
    }

    private data class ReleaseStats(
        val downloads: Long,
        val latestApkUrl: String?,
        val latestDigest: String,
    )

    private fun isDownloadableAsset(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".html") || lower.endsWith(".htm")
    }

    private fun fetchReleaseStats(source: String, module: ModuleItem): ReleaseStats {
        val raw = fetchText(
            url = "https://api.github.com/repos/$source/releases?per_page=100",
            accept = "application/vnd.github+json",
        )
        val releases = JSONArray(raw)
        var total = 0L
        val preferZip = module.file.substringBefore('?').endsWith(".zip", ignoreCase = true)
        var latestUrl: String? = null
        var latestDigest = ""
        for (i in 0 until releases.length()) {
            val release = releases.optJSONObject(i) ?: continue
            val assets = release.optJSONArray("assets") ?: continue
            val releaseUsable = !release.optBoolean("draft") && !release.optBoolean("prerelease")
            val candidates = ArrayList<JSONObject>()
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val assetName = asset.optString("name")
                if (!isDownloadableAsset(assetName)) continue
                total += asset.optLong("download_count", 0L).coerceAtLeast(0L)
                if (releaseUsable && !Regex("debug|unsigned", RegexOption.IGNORE_CASE).containsMatchIn(assetName)) {
                    candidates += asset
                }
            }
            if (latestUrl == null && candidates.isNotEmpty()) {
                val chosen = candidates.firstOrNull { preferZip && it.optString("name").endsWith(".zip", ignoreCase = true) }
                    ?: candidates.firstOrNull { !preferZip && it.optString("name").endsWith(".apk", ignoreCase = true) }
                    ?: candidates.first()
                val url = chosen.optString("browser_download_url")
                if (url.isNotBlank()) {
                    latestUrl = url
                    latestDigest = chosen.optString("digest").trim()
                }
            }
        }
        return ReleaseStats(total, latestUrl, latestDigest)
    }

    private fun downloadUrlFor(module: ModuleItem): String {
        val releaseUrl = _state.value.downloadUrls[module.id]
        if (!releaseUrl.isNullOrBlank() && (module.version.isBlank() || releaseUrl.contains(module.version, ignoreCase = true))) {
            return releaseUrl
        }
        return CatalogParser.resolveUrl(module.file)
    }

    private fun expectedDigestFor(module: ModuleItem): String {
        val fromState = _state.value.digests[module.id]
        return (fromState?.takeIf { it.isNotBlank() } ?: module.checksum).trim()
    }

    fun downloadModule(module: ModuleItem) {
        when (val current = _download.value) {
            is DownloadState.Running -> {
                if (current.moduleId == module.id) return
                enqueue(module)
            }
            is DownloadState.Paused -> {
                if (current.moduleId == module.id) {
                    resumeDownload()
                } else {
                    val temp = File(downloadDir(), "${current.fileName}.part")
                    if (temp.exists()) temp.delete()
                    stopMode = StopMode.NONE
                    startFreshDownload(module)
                }
            }
            else -> startFreshDownload(module)
        }
    }

    fun downloadAll(modules: List<ModuleItem>) {
        if (modules.isEmpty()) return
        val current = _download.value
        val activeId = when (current) {
            is DownloadState.Running -> current.moduleId
            is DownloadState.Paused -> current.moduleId
            else -> null
        }
        val pending = modules.filter { it.id != activeId }
        if (activeId == null && pending.isNotEmpty()) {
            startFreshDownload(pending.first())
            pending.drop(1).forEach { enqueue(it) }
        } else {
            pending.forEach { enqueue(it) }
        }
    }

    private fun enqueue(module: ModuleItem) {
        val activeId = when (val d = _download.value) {
            is DownloadState.Running -> d.moduleId
            is DownloadState.Paused -> d.moduleId
            else -> null
        }
        if (activeId == module.id) return
        if (_state.value.queue.any { it.moduleId == module.id }) return
        _state.update { it.copy(queue = it.queue + QueueItem(module.id, module.name, module.version)) }
    }

    private fun startFreshDownload(module: ModuleItem) {
        val url = downloadUrlFor(module)
        if (url.isBlank()) {
            _download.value = DownloadState.Failed(module.id, app.getString(R.string.error_file_unavailable))
            scheduleNext()
            return
        }
        val fileName = CatalogParser.fileNameFor(module)
        val dir = downloadDir()
        dir.mkdirs()
        val temp = File(dir, "$fileName.part")
        if (temp.exists()) temp.delete()
        stopMode = StopMode.NONE
        _download.value = DownloadState.Running(module.id, fileName, -1f, 0L, 0L)
        startDownloadJob(module, url, fileName, temp, resume = false)
    }

    private fun selfUpdateModule(info: SelfUpdateInfo): ModuleItem = ModuleItem(
        id = SELF_UPDATE_ID,
        source = "LIGHTKRUSHER/LIGHT-REPO",
        name = "LIGHT Repo",
        category = "catalog",
        categories = listOf("catalog"),
        version = info.version,
        subtitle = "",
        description = "",
        author = "LIGHT Krusher",
        size = if (info.size > 0L) CatalogParser.formatBytes(info.size) else "",
        updated = "",
        requires = "",
        tags = emptyList(),
        file = info.apkUrl,
        downloads = 0L,
        changelog = emptyList(),
        checksum = info.digest,
    )

    fun downloadSelfUpdate() {
        val info = _state.value.selfUpdate ?: return
        downloadModule(selfUpdateModule(info))
    }

    private fun moduleForQueue(item: QueueItem): ModuleItem? {
        if (item.moduleId == SELF_UPDATE_ID) return _state.value.selfUpdate?.let { selfUpdateModule(it) }
        return _state.value.modules.firstOrNull { it.id == item.moduleId }
    }

    private fun scheduleNext() {
        if (_state.value.queue.isEmpty()) return
        viewModelScope.launch {
            delay(1200)
            val current = _download.value
            if (current is DownloadState.Running || current is DownloadState.Paused) return@launch
            val next = _state.value.queue.firstOrNull() ?: return@launch
            _state.update { it.copy(queue = it.queue.drop(1)) }
            val module = moduleForQueue(next)
            if (module == null) {
                scheduleNext()
                return@launch
            }
            startFreshDownload(module)
        }
    }

    fun removeFromQueue(moduleId: String) {
        _state.update { state -> state.copy(queue = state.queue.filterNot { it.moduleId == moduleId }) }
    }

    fun clearQueue() {
        if (_state.value.queue.isNotEmpty()) {
            _state.update { it.copy(queue = emptyList()) }
        }
    }

    fun toggleFavorite(moduleId: String) {
        val current = _state.value.favorites
        val updated = if (moduleId in current) current - moduleId else current + moduleId
        prefs.edit().putStringSet("favorites", HashSet(updated)).apply()
        _state.update { it.copy(favorites = updated) }
    }

    fun setAutoCheckUpdate(enabled: Boolean) {
        SelfUpdate.setAutoCheck(app, enabled)
        _state.update { it.copy(autoCheckUpdate = enabled) }
    }

    fun setWifiOnlyUpdate(enabled: Boolean) {
        SelfUpdate.setWifiOnly(app, enabled)
        _state.update { it.copy(wifiOnlyUpdate = enabled) }
    }

    fun setModuleNotifications(enabled: Boolean) {
        UpdateNotifications.setModuleNotificationsEnabled(app, enabled)
        _state.update { it.copy(moduleNotifications = enabled) }
    }

    fun resumeDownload() {
        val paused = _download.value as? DownloadState.Paused ?: return
        val module = if (paused.moduleId == SELF_UPDATE_ID) {
            _state.value.selfUpdate?.let { selfUpdateModule(it) }
        } else {
            _state.value.modules.firstOrNull { it.id == paused.moduleId }
        }
        if (module == null) {
            _download.value = DownloadState.Failed(paused.moduleId, app.getString(R.string.error_file_unavailable))
            return
        }
        val url = downloadUrlFor(module)
        if (url.isBlank()) {
            _download.value = DownloadState.Failed(module.id, app.getString(R.string.error_file_unavailable))
            return
        }
        val temp = File(downloadDir(), "${paused.fileName}.part")
        val canResume = temp.exists() && temp.length() > 0L
        stopMode = StopMode.NONE
        _download.value = DownloadState.Running(
            moduleId = module.id,
            fileName = paused.fileName,
            progress = paused.progress,
            bytes = if (canResume) temp.length() else 0L,
            total = paused.total,
        )
        startDownloadJob(module, url, paused.fileName, temp, resume = canResume)
    }

    fun pauseDownload() {
        if (_download.value !is DownloadState.Running) return
        stopMode = StopMode.PAUSE
        val conn = activeConnection
        activeConnection = null
        try {
            conn?.disconnect()
        } catch (_: Exception) {
        }
        downloadJob?.cancel()
    }

    fun cancelDownload() {
        when (val current = _download.value) {
            is DownloadState.Running -> {
                stopMode = StopMode.CANCEL
                val conn = activeConnection
                activeConnection = null
                try {
                    conn?.disconnect()
                } catch (_: Exception) {
                }
                downloadJob?.cancel()
            }
            is DownloadState.Paused -> {
                stopMode = StopMode.NONE
                val temp = File(downloadDir(), "${current.fileName}.part")
                if (temp.exists()) temp.delete()
                _download.value = DownloadState.Idle
                scheduleNext()
            }
            else -> Unit
        }
    }

    private fun startDownloadJob(
        module: ModuleItem,
        url: String,
        fileName: String,
        temp: File,
        resume: Boolean,
    ) {
        downloadJob?.cancel()
        val target = File(temp.parentFile, fileName)
        val expectedDigest = expectedDigestFor(module).removePrefix("sha256:").lowercase(Locale.ROOT)
        downloadJob = viewModelScope.launch {
            var downloaded = if (resume && temp.exists()) temp.length() else 0L
            var total = 0L
            try {
                withContext(Dispatchers.IO) {
                    val dir = temp.parentFile ?: downloadDir()
                    dir.mkdirs()
                    var attempt = 0
                    while (true) {
                        val existing = if (resume && attempt == 0 && temp.exists()) temp.length() else 0L
                        if (existing <= 0L && temp.exists()) temp.delete()
                        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 20_000
                            readTimeout = 35_000
                            instanceFollowRedirects = true
                            requestMethod = "GET"
                            setRequestProperty("User-Agent", "LIGHT-Repo/${BuildConfig.VERSION_NAME}")
                            setRequestProperty("Cache-Control", "no-cache")
                            if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
                        }
                        activeConnection = conn
                        var retry = false
                        try {
                            val code = conn.responseCode
                            val append: Boolean
                            if (code == HttpURLConnection.HTTP_PARTIAL && existing > 0L) {
                                val rangeStart = parseRangeStart(conn.getHeaderField("Content-Range"))
                                if (rangeStart != null && rangeStart != existing) {
                                    retry = true
                                    append = false
                                } else {
                                    val rangeTotal = parseRangeTotal(conn.getHeaderField("Content-Range"))
                                    val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: 0L
                                    total = rangeTotal ?: (existing + contentLength)
                                    downloaded = existing
                                    append = true
                                }
                            } else if (code == 416 && existing > 0L) {
                                retry = true
                                append = false
                            } else if (code in 200..299) {
                                total = conn.contentLengthLong.takeIf { it > 0L } ?: 0L
                                downloaded = 0L
                                append = false
                            } else {
                                throw IllegalStateException(app.getString(R.string.error_http, code))
                            }
                            if (retry) {
                                conn.disconnect()
                                activeConnection = null
                                if (temp.exists()) temp.delete()
                                downloaded = 0L
                                total = 0L
                                attempt += 1
                                if (attempt >= 2) throw IllegalStateException(app.getString(R.string.error_download_failed))
                                continue
                            }
                            val sha = MessageDigest.getInstance("SHA-256")
                            if (append && temp.exists() && temp.length() > 0L) {
                                temp.inputStream().use { ins ->
                                    val buf = ByteArray(16 * 1024)
                                    while (true) {
                                        val r = ins.read(buf)
                                        if (r == -1) break
                                        sha.update(buf, 0, r)
                                    }
                                }
                            }
                            var lastProgress = -2f
                            var lastEmit = 0L
                            conn.inputStream.use { input ->
                                FileOutputStream(temp, append).use { output ->
                                    val buffer = ByteArray(16 * 1024)
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        output.write(buffer, 0, read)
                                        sha.update(buffer, 0, read)
                                        downloaded += read
                                        val now = System.currentTimeMillis()
                                        val progress = if (total > 0L) {
                                            (downloaded.toFloat() / total).coerceIn(0f, 1f)
                                        } else {
                                            -1f
                                        }
                                        val changed = kotlin.math.abs(progress - lastProgress) >= 0.005f ||
                                            downloaded == total
                                        if (changed && (now - lastEmit >= 110L || downloaded == total)) {
                                            lastEmit = now
                                            lastProgress = progress
                                            _download.value = DownloadState.Running(
                                                moduleId = module.id,
                                                fileName = fileName,
                                                progress = progress,
                                                bytes = downloaded,
                                                total = total,
                                            )
                                        }
                                    }
                                }
                            }
                            if (downloaded <= 0L) throw IllegalStateException(app.getString(R.string.error_empty_file))
                            if (total > 0L && downloaded < total) {
                                throw IllegalStateException(app.getString(R.string.error_download_incomplete))
                            }
                            val actualDigest = sha.digest().joinToString("") { "%02x".format(it) }
                            val verified = expectedDigest.isNotBlank() && actualDigest == expectedDigest
                            if (expectedDigest.isNotBlank() && !verified) {
                                throw IllegalStateException(app.getString(R.string.error_checksum_mismatch))
                            }
                            // Nama file tetap: timpa file lama dengan isi rilis terbaru.
                            if (target.exists()) target.delete()
                            if (!temp.renameTo(target)) {
                                temp.copyTo(target, overwrite = true)
                                temp.delete()
                            }
                            _download.value = DownloadState.Done(
                                moduleId = module.id,
                                fileName = fileName,
                                path = target.absolutePath,
                                size = target.length(),
                                verified = verified,
                            )
                            recordHistory(module, fileName, target.absolutePath, target.length(), verified)
                            scheduleNext()
                            break
                        } finally {
                            if (activeConnection === conn) activeConnection = null
                            try {
                                conn.disconnect()
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                when (stopMode) {
                    StopMode.PAUSE -> emitPaused(module, fileName, temp, downloaded, total)
                    StopMode.CANCEL -> {
                        if (temp.exists()) temp.delete()
                        _download.value = DownloadState.Idle
                        scheduleNext()
                    }
                    StopMode.NONE -> {
                        if (temp.exists()) temp.delete()
                    }
                }
            } catch (e: Exception) {
                when (stopMode) {
                    StopMode.PAUSE -> emitPaused(module, fileName, temp, downloaded, total)
                    StopMode.CANCEL -> {
                        if (temp.exists()) temp.delete()
                        _download.value = DownloadState.Idle
                    }
                    StopMode.NONE -> {
                        if (temp.exists()) temp.delete()
                        val message = when (e) {
                            is SocketTimeoutException -> app.getString(R.string.error_timeout)
                            is UnknownHostException -> app.getString(R.string.error_no_internet)
                            else -> e.message?.takeIf { it.isNotBlank() }
                                ?: app.getString(R.string.error_download_failed)
                        }
                        _download.value = DownloadState.Failed(module.id, message)
                        scheduleNext()
                    }
                }
            }
        }
    }

    private fun recordHistory(
        module: ModuleItem,
        fileName: String,
        path: String,
        size: Long,
        verified: Boolean,
    ) {
        val entry = HistoryEntry(
            moduleId = module.id,
            name = module.name,
            fileName = fileName,
            path = path,
            size = size,
            version = module.version,
            timestamp = System.currentTimeMillis(),
            verified = verified,
        )
        val updated = (listOf(entry) + _state.value.history.filterNot {
            it.moduleId == module.id && it.fileName == fileName
        }).take(40)
        prefs.edit().putString("history_json", HistoryCodec.toJson(updated)).apply()
        _state.update { it.copy(history = updated) }
    }

    private fun emitPaused(
        module: ModuleItem,
        fileName: String,
        temp: File,
        downloaded: Long,
        total: Long,
    ) {
        if (!temp.exists() || temp.length() <= 0L) {
            _download.value = DownloadState.Idle
            return
        }
        val saved = maxOf(downloaded, temp.length())
        val progress = if (total > 0L) (saved.toFloat() / total).coerceIn(0f, 1f) else -1f
        _download.value = DownloadState.Paused(
            moduleId = module.id,
            fileName = fileName,
            progress = progress,
            bytes = saved,
            total = total,
        )
    }

    private fun parseRangeStart(header: String?): Long? {
        val match = Regex("bytes\\s+(\\d+)-").find(header ?: return null) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    private fun parseRangeTotal(header: String?): Long? {
        val match = Regex("/(\\d+)\\s*$").find(header ?: return null) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    fun resetFailedDownload() {
        if (_download.value is DownloadState.Failed) {
            _download.value = DownloadState.Idle
            scheduleNext()
        }
    }

    private fun downloadDir(): File =
        app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(app.filesDir, "Download")

    private fun fetchText(url: String, accept: String = "application/json"): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "LIGHT-Repo/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", accept)
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("Cache-Control", "no-cache")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException(app.getString(R.string.error_http, code))
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val SELF_UPDATE_ID = "self-update"
    }
}
