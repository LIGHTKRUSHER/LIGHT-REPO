package com.lightkrusher.repo

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ChangelogEntry(
    val version: String,
    val date: String,
    val changes: List<String>,
)

data class ModuleItem(
    val id: String,
    val source: String,
    val name: String,
    val category: String,
    val categories: List<String>,
    val version: String,
    val subtitle: String,
    val description: String,
    val author: String,
    val size: String,
    val updated: String,
    val requires: String,
    val tags: List<String>,
    val file: String,
    val downloads: Long,
    val changelog: List<ChangelogEntry>,
    val packageName: String = "",
    val screenshots: List<String> = emptyList(),
    val checksum: String = "",
    val icon: String = "",
) {
    val badgeLetter: String
        get() = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "L"

    val accentIndex: Int
        get() = (id.hashCode() and 0x7fffffff) % 5

    val hasDownload: Boolean
        get() = file.isNotBlank()
}

data class QueueItem(
    val moduleId: String,
    val name: String,
    val version: String,
)

data class HistoryEntry(
    val moduleId: String,
    val name: String,
    val fileName: String,
    val path: String,
    val size: Long,
    val version: String,
    val timestamp: Long,
    val verified: Boolean,
)

data class PresetPack(
    val id: String,
    val titleRes: Int,
    val descriptionRes: Int,
    val moduleIds: List<String>,
)

enum class SortOrder(val labelRes: Int) {
    DEFAULT(R.string.sort_default),
    NEWEST(R.string.sort_newest),
    POPULAR(R.string.sort_popular),
    NAME(R.string.sort_name),
    SIZE(R.string.sort_size),
}

object PresetPacks {
    val all: List<PresetPack> = listOf(
        PresetPack(
            id = "gaming",
            titleRes = R.string.preset_gaming_title,
            descriptionRes = R.string.preset_gaming_desc,
            moduleIds = listOf("light-pulse", "light-flow", "light-apex"),
        ),
        PresetPack(
            id = "daily",
            titleRes = R.string.preset_daily_title,
            descriptionRes = R.string.preset_daily_desc,
            moduleIds = listOf("light-zenith", "light-multitool", "light-vanguard"),
        ),
    )

    fun modulesFor(pack: PresetPack, modules: List<ModuleItem>): List<ModuleItem> =
        pack.moduleIds.mapNotNull { id -> modules.firstOrNull { it.id == id } }
}

object HistoryCodec {
    fun toJson(entries: List<HistoryEntry>): String {
        val arr = JSONArray()
        for (entry in entries) {
            arr.put(
                JSONObject()
                    .put("moduleId", entry.moduleId)
                    .put("name", entry.name)
                    .put("fileName", entry.fileName)
                    .put("path", entry.path)
                    .put("size", entry.size)
                    .put("version", entry.version)
                    .put("timestamp", entry.timestamp)
                    .put("verified", entry.verified)
            )
        }
        return arr.toString()
    }

    fun fromJson(raw: String?): List<HistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<HistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fileName = obj.optString("fileName")
                if (fileName.isBlank()) continue
                out += HistoryEntry(
                    moduleId = obj.optString("moduleId"),
                    name = obj.optString("name").ifBlank { fileName },
                    fileName = fileName,
                    path = obj.optString("path"),
                    size = obj.optLong("size", 0L),
                    version = obj.optString("version"),
                    timestamp = obj.optLong("timestamp", 0L),
                    verified = obj.optBoolean("verified", false),
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object CatalogParser {
    const val BASE_URL = "https://lightkrusher.github.io/light-krusher-shizuku-repo/"
    const val CATALOG_URL = BASE_URL + "modules.json"
    const val I18N_BASE_URL = BASE_URL + "i18n/"

    /**
     * Kode bahasa file i18n/<lang>.json untuk locale perangkat.
     * String kosong berarti pakai modules.json asli (Bahasa Indonesia).
     */
    fun translateLangTag(locale: Locale): String {
        val lang = locale.language.lowercase(Locale.ROOT)
        return when (lang) {
            "in", "id" -> ""
            "en" -> "en"
            "vi" -> "vi"
            "tl", "fil" -> "tl"
            "zh" -> {
                val country = locale.country.uppercase(Locale.ROOT)
                if (country == "TW" || country == "HK" || country == "MO") "zh-TW" else "zh-CN"
            }
            "pt" -> "pt-BR"
            "ja" -> "ja"
            "ms" -> "ms"
            else -> "en"
        }
    }

    fun applyTranslations(items: List<ModuleItem>, i18nJson: String): List<ModuleItem> {
        val modules = try {
            JSONObject(i18nJson).optJSONObject("modules")
        } catch (_: Exception) {
            null
        } ?: return items
        return items.map { item ->
            val tr = modules.optJSONObject(item.id)
            if (tr == null) {
                item
            } else {
                val translatedTags = tr.optJSONArray("tags").stringList()
                val trChangelog = LinkedHashMap<String, List<String>>()
                val arr = tr.optJSONArray("changelog")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val entry = arr.optJSONObject(i) ?: continue
                        val version = entry.optString("version")
                        val changes = entry.optJSONArray("changes").stringList()
                        if (version.isNotBlank() && changes.isNotEmpty()) trChangelog[version] = changes
                    }
                }
                val changelog = item.changelog.map { entry ->
                    val changes = trChangelog[entry.version]
                    if (changes.isNullOrEmpty()) entry else entry.copy(changes = changes)
                }
                item.copy(
                    subtitle = tr.optString("subtitle").ifBlank { item.subtitle },
                    description = tr.optString("description").ifBlank { item.description },
                    requires = tr.optString("requires").ifBlank { item.requires },
                    tags = translatedTags.ifEmpty { item.tags },
                    changelog = changelog,
                )
            }
        }
    }

    fun parse(json: String): List<ModuleItem> {
        val root = JSONArray(json)
        val result = ArrayList<ModuleItem>(root.length())
        for (i in 0 until root.length()) {
            val obj = root.optJSONObject(i) ?: continue
            val fallbackId = "module-$i"
            val id = obj.optString("id").ifBlank { fallbackId }
            val tags = obj.optJSONArray("tags").stringList()
            val changelog = obj.optJSONArray("changelog").changelogList()
            val baseCategory = obj.optString("category").ifBlank { "apk" }.lowercase()
            val categories = obj.optJSONArray("categories").stringList()
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .ifEmpty { listOf(baseCategory) }
            result += ModuleItem(
                id = id,
                source = obj.optString("source").trim(),
                name = obj.optString("name").ifBlank { id },
                category = baseCategory,
                categories = categories,
                version = obj.optString("version"),
                subtitle = obj.optString("subtitle"),
                description = obj.optString("description"),
                author = obj.optString("author").ifBlank { "LIGHT Krusher" },
                size = obj.optString("size"),
                updated = obj.optString("updated"),
                requires = obj.optString("requires"),
                tags = tags,
                file = obj.optString("file"),
                downloads = obj.optLong("downloads", 0L).coerceAtLeast(0L),
                changelog = changelog,
                packageName = obj.optString("package").trim(),
                screenshots = obj.optJSONArray("screenshots").stringList(),
                checksum = obj.optString("sha256").ifBlank { obj.optString("digest") }.trim(),
                icon = obj.optString("icon").trim(),
            )
        }
        return result
    }

    private fun JSONArray?.stringList(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>(length())
        for (i in 0 until length()) {
            val value = optString(i)
            if (value.isNotBlank()) out += value
        }
        return out
    }

    private fun JSONArray?.changelogList(): List<ChangelogEntry> {
        if (this == null) return emptyList()
        val out = ArrayList<ChangelogEntry>(length())
        for (i in 0 until length()) {
            val entry = optJSONObject(i) ?: continue
            val changes = entry.optJSONArray("changes").stringList()
            if (changes.isEmpty() && entry.optString("version").isBlank()) continue
            out += ChangelogEntry(
                version = entry.optString("version"),
                date = entry.optString("date"),
                changes = changes,
            )
        }
        return out
    }

    fun resolveUrl(path: String): String {
        if (path.isBlank()) return ""
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return try {
            URI(BASE_URL).resolve(path).toString()
        } catch (_: Exception) {
            path
        }
    }

    fun fileNameFor(module: ModuleItem): String {
        val raw = module.file
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('/')
        val clean = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.')
        return if (clean.isBlank()) "${module.id}.apk" else clean
    }

    fun categoryLabel(category: String): String = when (category.lowercase()) {
        "apk" -> "APK"
        "plugin" -> "Plugin"
        "script" -> "Script"
        "tweak" -> "Tweak"
        else -> category.replaceFirstChar { it.uppercase() }
    }

    private val CATEGORY_ORDER = listOf("shizuku", "axmanager", "performance", "tools", "root", "catalog")

    fun collectCategories(modules: List<ModuleItem>): List<String> {
        val present = LinkedHashSet<String>()
        // Tab AxManager selalu tersedia; plugin/module dengan categories ["axmanager"] otomatis masuk.
        if (modules.isNotEmpty()) present.add("axmanager")
        modules.forEach { present.addAll(it.categories) }
        val ordered = CATEGORY_ORDER.filter { it in present }.toMutableList()
        present.filter { it !in ordered }.forEach { ordered += it }
        return ordered
    }

    fun categoryTitleRes(category: String): Int = when (category.lowercase()) {
        "shizuku" -> R.string.category_shizuku
        "axmanager" -> R.string.category_axmanager
        "performance" -> R.string.category_performance
        "tools" -> R.string.category_tools
        "root" -> R.string.category_root
        "catalog" -> R.string.category_catalog
        else -> 0
    }

    private fun isIndonesian(locale: Locale): Boolean {
        val lang = locale.language.lowercase(Locale.ROOT)
        return lang == "in" || lang == "id"
    }

    fun formatDate(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val date = LocalDate.parse(raw)
            val active = AppLanguage.currentLocale()
            val locale = when {
                isIndonesian(active) -> Locale("id", "ID")
                active.language.lowercase(Locale.ROOT) in setOf("ja", "zh", "vi", "tl", "ms", "pt") -> active
                else -> Locale.ENGLISH
            }
            val formatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
            date.format(formatter)
        } catch (_: Exception) {
            raw
        }
    }

    fun formatCount(value: Long): String {
        val n = value.coerceAtLeast(0L)
        val active = AppLanguage.currentLocale()
        val indonesian = isIndonesian(active)
        val locale = if (indonesian) Locale("id", "ID") else Locale.US
        val decimalSeparator = if (indonesian) ',' else '.'
        return when {
            n >= 1_000_000L -> {
                val num = String.format(Locale.US, "%.1f", n / 1_000_000.0).replace('.', decimalSeparator)
                if (indonesian) "$num jt" else "${num}M"
            }
            n >= 10_000L -> {
                val num = String.format(Locale.US, "%.1f", n / 1_000.0).replace('.', decimalSeparator)
                if (indonesian) "$num rb" else "${num}K"
            }
            else -> NumberFormat.getIntegerInstance(locale).format(n)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        if (bytes < kb) return "$bytes B"
        val mb = bytes / kb / kb
        if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.0f KB", bytes / kb)
    }
}
