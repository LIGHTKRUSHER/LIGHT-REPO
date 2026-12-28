package com.lightkrusher.repo

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

data class LanguageOption(
    val tag: String,
    val nativeLabel: String,
)

/**
 * Manages the optional in-app language override. When no override is stored
 * ("follow system"), the Android system locale is used for both UI resources
 * and catalog translations.
 */
object AppLanguage {
    private const val PREFS = "app_settings"
    private const val KEY_LANG = "app_lang"
    const val TAG_SYSTEM = ""

    val options: List<LanguageOption> = listOf(
        LanguageOption("in", "Bahasa Indonesia"),
        LanguageOption("en", "English"),
        LanguageOption("vi", "Tiếng Việt"),
        LanguageOption("tl", "Filipino"),
        LanguageOption("zh-CN", "简体中文"),
        LanguageOption("zh-TW", "繁體中文"),
        LanguageOption("pt-BR", "Português (Brasil)"),
        LanguageOption("ja", "日本語"),
        LanguageOption("ms", "Bahasa Melayu"),
    )

    @Volatile
    private var activeLocale: Locale = Locale.getDefault()

    @Volatile
    private var systemLocale: Locale = Locale.getDefault()

    fun storedTag(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANG, TAG_SYSTEM) ?: TAG_SYSTEM

    fun setTag(context: Context, tag: String) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, tag)
            .apply()
    }

    fun localeForTag(tag: String): Locale = when (tag) {
        "in" -> Locale("in", "ID")
        "en" -> Locale.ENGLISH
        "vi" -> Locale("vi", "VN")
        "tl" -> Locale("tl", "PH")
        "zh-CN" -> Locale.SIMPLIFIED_CHINESE
        "zh-TW" -> Locale.TRADITIONAL_CHINESE
        "pt-BR" -> Locale("pt", "BR")
        "ja" -> Locale.JAPANESE
        "ms" -> Locale("ms", "MY")
        else -> Locale.getDefault()
    }

    /**
     * Wrap a base context with the selected locale. Should be called from
     * Activity.attachBaseContext (and from background workers before reading
     * localized resources).
     */
    fun wrap(base: Context): Context {
        val system = base.resources.configuration.locales[0]
        systemLocale = system
        val tag = storedTag(base)
        val locale = if (tag.isBlank()) system else localeForTag(tag)
        activeLocale = locale
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    fun currentLocale(): Locale = activeLocale

    fun systemDefaultLocale(): Locale = systemLocale

    fun isFollowingSystem(context: Context): Boolean = storedTag(context).isBlank()
}
