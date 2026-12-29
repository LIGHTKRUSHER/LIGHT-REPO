package com.lightkrusher.repo

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class ModuleComment(
    val id: String,
    val name: String,
    val text: String,
    val time: Long,
)

class CommentsUnavailableException(message: String) : Exception(message)

object CommentsRepository {
    private const val CONFIG_URL = "https://lightkrusher.github.io/light-krusher-shizuku-repo/comments.json"
    private const val NTFY_BASE = "https://ntfy.sh"
    private const val MAX_COMMENTS = 100
    private const val MAX_NAME = 32
    private const val MAX_TEXT = 500
    private const val PREFS = "comments_prefs"
    private const val KEY_NAME = "author_name"
    private const val CONFIG_TTL_MS = 30_000L
    private val ID_REGEX = Regex("[A-Za-z0-9_-]{6,64}")
    private val TOPIC_REGEX = Regex("[A-Za-z0-9_-]{1,64}")

    private data class Config(
        val topics: Map<String, String>,
        val archived: Map<String, List<ModuleComment>>,
    )

    @Volatile
    private var cachedConfig: Config? = null

    @Volatile
    private var cachedAt: Long = 0L

    fun storedName(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NAME, "").orEmpty()

    fun storeName(context: Context, name: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_NAME, name.trim()).apply()
    }

    suspend fun load(moduleId: String, forceRefresh: Boolean = false): List<ModuleComment> =
        withContext(Dispatchers.IO) {
            val cfg = config(forceRefresh)
            val topic = cfg.topics[moduleId]
                ?: throw CommentsUnavailableException("Comments are not available for this module yet.")
            val merged = LinkedHashMap<String, ModuleComment>()
            cfg.archived[moduleId].orEmpty().forEach { merged[it.id] = it }
            fetchRecent(topic, moduleId).forEach { merged[it.id] = it }
            merged.values
                .sortedWith(compareByDescending<ModuleComment> { it.time }.thenByDescending { it.id })
                .take(MAX_COMMENTS)
        }

    suspend fun post(
        moduleId: String,
        rawName: String,
        rawText: String,
        anonymousFallback: String,
    ): ModuleComment = withContext(Dispatchers.IO) {
        val name = clean(rawName, MAX_NAME).ifBlank {
            clean(anonymousFallback, MAX_NAME).ifBlank { "Anonymous" }
        }
        val text = clean(rawText, MAX_TEXT)
        if (text.length < 2) throw IllegalArgumentException("Comment is too short.")
        var cfg = config(false)
        var topic = cfg.topics[moduleId]
        if (topic == null) {
            cfg = config(true)
            topic = cfg.topics[moduleId]
        }
        if (topic == null) {
            throw CommentsUnavailableException("Comments are not available for this module yet.")
        }
        val id = UUID.randomUUID().toString()
        val payload = JSONObject().apply {
            put("v", 1)
            put("id", id)
            put("module", moduleId)
            put("name", name)
            put("text", text)
        }
        postText("$NTFY_BASE/$topic", payload.toString())
        ModuleComment(
            id = id,
            name = name,
            text = text,
            time = System.currentTimeMillis() / 1000L,
        )
    }

    private fun config(forceRefresh: Boolean): Config {
        val now = System.currentTimeMillis()
        val cached = cachedConfig
        if (!forceRefresh && cached != null && now - cachedAt < CONFIG_TTL_MS) return cached

        val root = JSONObject(getText(CONFIG_URL))
        val topics = LinkedHashMap<String, String>()
        val archived = LinkedHashMap<String, List<ModuleComment>>()

        root.optJSONObject("topics")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key).trim()
                if (value.isNotEmpty() && TOPIC_REGEX.matches(value)) topics[key] = value
            }
        }
        root.optJSONObject("comments")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val moduleId = keys.next()
                val list = ArrayList<ModuleComment>()
                val arr = obj.optJSONArray(moduleId)
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val parsed = parseComment(
                            id = item.optString("id"),
                            moduleId = moduleId,
                            name = item.optString("name"),
                            text = item.optString("text"),
                            time = item.optLong("time", 0L),
                        ) ?: continue
                        list += parsed
                    }
                }
                archived[moduleId] = list
            }
        }
        return Config(topics, archived).also {
            cachedConfig = it
            cachedAt = now
        }
    }

    private fun fetchRecent(topic: String, moduleId: String): List<ModuleComment> {
        val body = try {
            val encoded = URLEncoder.encode(topic, "UTF-8")
            getText("$NTFY_BASE/$encoded/json?poll=1&since=all")
        } catch (_: Exception) {
            return emptyList()
        }
        val out = ArrayList<ModuleComment>()
        body.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val event = try { JSONObject(trimmed) } catch (_: Exception) { return@forEach }
            if (event.optString("event") != "message") return@forEach
            val message = event.optString("message")
            if (message.isBlank()) return@forEach
            val payload = try { JSONObject(message) } catch (_: Exception) { return@forEach }
            if (payload.optInt("v", 0) != 1) return@forEach
            if (payload.optString("module") != moduleId) return@forEach
            val comment = parseComment(
                id = payload.optString("id"),
                moduleId = moduleId,
                name = payload.optString("name"),
                text = payload.optString("text"),
                time = event.optLong("time", System.currentTimeMillis() / 1000L),
            ) ?: return@forEach
            out += comment
        }
        return out
    }

    private fun parseComment(
        id: String,
        moduleId: String,
        name: String,
        text: String,
        time: Long,
    ): ModuleComment? {
        val cleanId = id.trim()
        if (!ID_REGEX.matches(cleanId)) return null
        val cleanName = clean(name, MAX_NAME)
        val cleanBody = clean(text, MAX_TEXT)
        if (cleanName.isEmpty() || cleanBody.length < 2) return null
        if (moduleId.isBlank()) return null
        return ModuleComment(
            id = cleanId,
            name = cleanName,
            text = cleanBody,
            time = if (time > 0) time else System.currentTimeMillis() / 1000L,
        )
    }

    private fun clean(value: String, maxLength: Int): String =
        value.replace(Regex("[\\u0000-\\u001F\\u007F]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxLength)

    private fun getText(url: String): String {
        val conn = open(url, "GET")
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            try { conn.disconnect() } catch (_: Exception) {}
        }
    }

    private fun postText(url: String, body: String) {
        val conn = open(url, "POST")
        val bytes = body.toByteArray(Charsets.UTF_8)
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
        conn.setRequestProperty("Title", "LIGHT Repo comment")
        conn.setFixedLengthStreamingMode(bytes.size)
        try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
        } finally {
            try { conn.disconnect() } catch (_: Exception) {}
        }
    }

    private fun open(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "LIGHT-Repo-Android")
        }
}
