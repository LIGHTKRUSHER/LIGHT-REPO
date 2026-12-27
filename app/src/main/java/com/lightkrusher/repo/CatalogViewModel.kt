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
    private val i18nFile = File(app.filesDir, "catalog_i18n.json")

    private val _state = MutableStateFlow(CatalogUiState())
    val state: StateFlow<CatalogUiState> = _state.asStateFlow()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    private var lastStatsAttempt = 0L

    private enum class StopMode { NONE, PAUSE, CANCEL }

    private var downloadJob: Job? = null
    private var stopMode = StopMode.NONE
    @Volatile
    private var activeConnection: HttpURLConnection? = null

    init {
        val cachedStats = loadStatsCache()
        val cachedUrls = loadUrlsCache()
        if (cachedStats.isNotEmpty() || cachedUrls.isNotEmpty()) {
            _state.update { it.copy(stats = cachedStats, downloadUrls = cachedUrls) }
        }
        lastStatsAttempt = prefs.getLong("stats_at", 0L)
        loadCache()
        refresh()
    }

    private fun loadStatsCache(): Map<String, Long> {
        return try {
            val raw = prefs.getString("stats_json", null) ?: return emptyMap()
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                out[key] = obj.optLong(key, 0L).coerceAtLeast(0L)
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun loadUrlsCache(): Map<String, String> {
        return try {
            val raw = prefs.getString("urls_json", null) ?: return emptyMap()
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key, "")
                if (value.isNotBlank()) out[key] = value
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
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

    private fun localize(base: List<ModuleItem>): List<ModuleItem> {
        val lang = CatalogParser.translateLangTag(Locale.getDefault())
        if (lang.isBlank()) return base
        if (prefs.getString("catalog_lang", "") != lang) return base
        if (!i18nFile.exists()) return base
        return try {
            CatalogParser.applyTranslations(base, i18nFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            base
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
                val lang = CatalogParser.translateLangTag(Locale.getDefault())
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
                        i18nFile.writeText(translation, Charsets.UTF_8)
                        prefs.edit()
                            .putString("catalog_lang", lang)
                            .putLong("saved_at", now)
                            .apply()
                    } else {
                        if (i18nFile.exists()) i18nFile.delete()
                        prefs.edit()
                            .remove("catalog_lang")
                            .putLong("saved_at", now)
                            .apply()
                    }
                }
                _state.value = CatalogUiState(
                    modules = items,
                    loading = false,
                    refreshing = false,
                    error = null,
                    fromCache = false,
                    lastSync = now,
                    stats = _state.value.stats,
                    statsLoading = _state.value.statsLoading,
                    downloadUrls = _state.value.downloadUrls,
                )
                refreshStats(items)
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
                                fetchReleaseStats(module.source)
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
            val fresh = LinkedHashMap<String, Long>()
            val freshUrls = LinkedHashMap<String, String>()
            for ((id, result) in fetched) {
                if (result != null) {
                    fresh[id] = result.downloads
                    if (result.latestApkUrl != null) freshUrls[id] = result.latestApkUrl
                }
            }
            if (fresh.isNotEmpty()) {
                _state.update { state ->
                    val merged = LinkedHashMap(state.stats)
                    merged.putAll(fresh)
                    val mergedUrls = LinkedHashMap(state.downloadUrls)
                    mergedUrls.putAll(freshUrls)
                    val stored = JSONObject()
                    for ((key, value) in merged) stored.put(key, value)
                    val storedUrls = JSONObject()
                    for ((key, value) in mergedUrls) storedUrls.put(key, value)
                    prefs.edit()
                        .putString("stats_json", stored.toString())
                        .putString("urls_json", storedUrls.toString())
                        .putLong("stats_at", System.currentTimeMillis())
                        .apply()
                    state.copy(stats = merged, downloadUrls = mergedUrls, statsLoading = false)
                }
            } else {
                _state.update { it.copy(statsLoading = false) }
            }
        }
    }

    private data class ReleaseStats(val downloads: Long, val latestApkUrl: String?)

    private fun isDownloadableAsset(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".html") || lower.endsWith(".htm")
    }

    private fun fetchReleaseStats(source: String): ReleaseStats {
        val raw = fetchText(
            url = "https://api.github.com/repos/$source/releases?per_page=100",
            accept = "application/vnd.github+json",
        )
        val releases = JSONArray(raw)
        var total = 0L
        var latestApkUrl: String? = null
        for (i in 0 until releases.length()) {
            val release = releases.optJSONObject(i) ?: continue
            val assets = release.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val assetName = asset.optString("name")
                if (!isDownloadableAsset(assetName)) continue
                total += asset.optLong("download_count", 0L).coerceAtLeast(0L)
                if (latestApkUrl == null && !release.optBoolean("draft") && !release.optBoolean("prerelease")) {
                    val url = asset.optString("browser_download_url")
                    if (url.isNotBlank() && !Regex("debug|unsigned", RegexOption.IGNORE_CASE).containsMatchIn(assetName)) {
                        latestApkUrl = url
                    }
                }
            }
        }
        if (latestApkUrl == null) {
            for (i in 0 until releases.length()) {
                val release = releases.optJSONObject(i) ?: continue
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
                val assets = release.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val assetName = asset.optString("name")
                    if (!isDownloadableAsset(assetName)) continue
                    val url = asset.optString("browser_download_url")
                    if (url.isNotBlank()) {
                        latestApkUrl = url
                        break
                    }
                }
                if (latestApkUrl != null) break
            }
        }
        return ReleaseStats(total, latestApkUrl)
    }

    private fun downloadUrlFor(module: ModuleItem): String {
        val releaseUrl = _state.value.downloadUrls[module.id]
        if (!releaseUrl.isNullOrBlank() && (module.version.isBlank() || releaseUrl.contains(module.version, ignoreCase = true))) {
            return releaseUrl
        }
        return CatalogParser.resolveUrl(module.file)
    }

    fun downloadModule(module: ModuleItem) {
        when (val current = _download.value) {
            is DownloadState.Running -> return
            is DownloadState.Paused -> {
                if (current.moduleId == module.id) resumeDownload()
                return
            }
            else -> Unit
        }
        val url = downloadUrlFor(module)
        if (url.isBlank()) {
            _download.value = DownloadState.Failed(module.id, app.getString(R.string.error_file_unavailable))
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

    fun resumeDownload() {
        val paused = _download.value as? DownloadState.Paused ?: return
        val module = _state.value.modules.firstOrNull { it.id == paused.moduleId }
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
        try { conn?.disconnect() } catch (_: Exception) {}
        downloadJob?.cancel()
    }

    fun cancelDownload() {
        when (val current = _download.value) {
            is DownloadState.Running -> {
                stopMode = StopMode.CANCEL
                val conn = activeConnection
                activeConnection = null
                try { conn?.disconnect() } catch (_: Exception) {}
                downloadJob?.cancel()
            }
            is DownloadState.Paused -> {
                stopMode = StopMode.NONE
                val temp = File(downloadDir(), "${current.fileName}.part")
                if (temp.exists()) temp.delete()
                _download.value = DownloadState.Idle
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
                            var lastProgress = -2f
                            var lastEmit = 0L
                            conn.inputStream.use { input ->
                                FileOutputStream(temp, append).use { output ->
                                    val buffer = ByteArray(16 * 1024)
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        output.write(buffer, 0, read)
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
                            )
                            break
                        } finally {
                            if (activeConnection === conn) activeConnection = null
                            try { conn.disconnect() } catch (_: Exception) {}
                        }
                    }
                }
            } catch (e: CancellationException) {
                when (stopMode) {
                    StopMode.PAUSE -> emitPaused(module, fileName, temp, downloaded, total)
                    StopMode.CANCEL -> {
                        if (temp.exists()) temp.delete()
                        _download.value = DownloadState.Idle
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
                    }
                }
            }
        }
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
        if (_download.value is DownloadState.Failed) _download.value = DownloadState.Idle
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
}
