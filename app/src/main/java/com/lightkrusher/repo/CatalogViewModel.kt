package com.lightkrusher.repo

import android.app.Application
import android.content.Context
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class CatalogUiState(
    val modules: List<ModuleItem> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false,
    val lastSync: Long = 0L,
    val stats: Map<String, Long> = emptyMap(),
    val statsLoading: Boolean = false,
) {
    fun downloadsFor(module: ModuleItem): Long =
        (stats[module.id] ?: module.downloads).coerceAtLeast(0L)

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

    private val _state = MutableStateFlow(CatalogUiState())
    val state: StateFlow<CatalogUiState> = _state.asStateFlow()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    private var lastStatsAttempt = 0L

    init {
        val cachedStats = loadStatsCache()
        if (cachedStats.isNotEmpty()) {
            _state.update { it.copy(stats = cachedStats) }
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

    private fun loadCache() {
        try {
            if (!catalogFile.exists()) return
            val items = CatalogParser.parse(catalogFile.readText(Charsets.UTF_8))
            if (items.isEmpty()) return
            _state.update {
                it.copy(
                    modules = items,
                    loading = false,
                    fromCache = true,
                    lastSync = prefs.getLong("saved_at", 0L),
                )
            }
        } catch (_: Exception) {
            // Cache rusak: abaikan, nanti ambil ulang dari jaringan.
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
                val items = withContext(Dispatchers.Default) { CatalogParser.parse(raw) }
                if (items.isEmpty()) throw IllegalStateException(app.getString(R.string.error_empty_catalog))
                val now = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    catalogFile.writeText(raw, Charsets.UTF_8)
                    prefs.edit().putLong("saved_at", now).apply()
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
                            val count = try {
                                fetchReleaseDownloads(module.source)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            module.id to count
                        }
                    }.awaitAll()
                }
            }
            val fresh = LinkedHashMap<String, Long>()
            for ((id, count) in fetched) {
                if (count != null) fresh[id] = count
            }
            if (fresh.isNotEmpty()) {
                _state.update { state ->
                    val merged = LinkedHashMap(state.stats)
                    merged.putAll(fresh)
                    val stored = JSONObject()
                    for ((key, value) in merged) stored.put(key, value)
                    prefs.edit()
                        .putString("stats_json", stored.toString())
                        .putLong("stats_at", System.currentTimeMillis())
                        .apply()
                    state.copy(stats = merged, statsLoading = false)
                }
            } else {
                _state.update { it.copy(statsLoading = false) }
            }
        }
    }

    private fun fetchReleaseDownloads(source: String): Long {
        val raw = fetchText(
            url = "https://api.github.com/repos/$source/releases?per_page=100",
            accept = "application/vnd.github+json",
        )
        val releases = JSONArray(raw)
        var total = 0L
        for (i in 0 until releases.length()) {
            val assets = releases.optJSONObject(i)?.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    total += asset.optLong("download_count", 0L).coerceAtLeast(0L)
                }
            }
        }
        return total
    }

    fun downloadModule(module: ModuleItem) {
        if (_download.value is DownloadState.Running) return
        val url = CatalogParser.resolveUrl(module.file)
        if (url.isBlank()) {
            _download.value = DownloadState.Failed(module.id, app.getString(R.string.error_file_unavailable))
            return
        }

        val fileName = CatalogParser.fileNameFor(module)
        val dir = downloadDir()
        val target = File(dir, fileName)
        val temp = File(dir, "$fileName.part")
        _download.value = DownloadState.Running(module.id, fileName, -1f, 0L, 0L)

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    dir.mkdirs()
                    if (temp.exists()) temp.delete()

                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000
                        readTimeout = 35_000
                        instanceFollowRedirects = true
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "LIGHT-Repo/${BuildConfig.VERSION_NAME}")
                        setRequestProperty("Cache-Control", "no-cache")
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) throw IllegalStateException(app.getString(R.string.error_http, code))
                        val total = conn.contentLengthLong.takeIf { it > 0L } ?: 0L
                        var downloaded = 0L
                        var lastProgress = -2f
                        var lastEmit = 0L

                        conn.inputStream.use { input ->
                            temp.outputStream().use { output ->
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
                    } finally {
                        conn.disconnect()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.IO) { if (temp.exists()) temp.delete() }
                val message = when (e) {
                    is SocketTimeoutException -> app.getString(R.string.error_timeout)
                    is UnknownHostException -> app.getString(R.string.error_no_internet)
                    else -> e.message?.takeIf { it.isNotBlank() } ?: app.getString(R.string.error_download_failed)
                }
                _download.value = DownloadState.Failed(module.id, message)
            }
        }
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
