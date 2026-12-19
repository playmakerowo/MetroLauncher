package com.example.launchermetro.data

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import java.util.Locale

/** One language the launcher offers. [nativeName] is its name in that language, never translated. */
@Immutable
data class AppLanguageOption(val tag: String, val nativeName: String)

private const val LANGUAGE_PREFS_NAME = "launcher_language"
private const val LANGUAGE_PREFS_KEY = "tag"
private const val FALLBACK_TAG = "en"

/**
 * The launcher's own language. Null means automatic: follow the system. On API 33+ the choice is
 * the platform per-app language, so it agrees with the system settings. Below 33 it is saved in
 * SharedPreferences and applied by [wrap] in `attachBaseContext`.
 */
object AppLanguage {

    /** The languages offered, in display order. Tags match res/xml/locales_config.xml. */
    val OPTIONS: List<AppLanguageOption> = listOf(
        AppLanguageOption("en", "English"),
        AppLanguageOption("es", "Español"),
        AppLanguageOption("pt-BR", "Português (Brasil)"),
        AppLanguageOption("fr", "Français"),
        AppLanguageOption("de", "Deutsch"),
        AppLanguageOption("it", "Italiano"),
        AppLanguageOption("nl", "Nederlands"),
        AppLanguageOption("pl", "Polski"),
        AppLanguageOption("ru", "Русский"),
        AppLanguageOption("uk", "Українська"),
        AppLanguageOption("tr", "Türkçe"),
        AppLanguageOption("id", "Bahasa Indonesia"),
        AppLanguageOption("vi", "Tiếng Việt"),
        AppLanguageOption("th", "ไทย"),
        AppLanguageOption("hi", "हिन्दी"),
        AppLanguageOption("ja", "日本語"),
        AppLanguageOption("ko", "한국어"),
        AppLanguageOption("zh-Hans", "简体中文"),
        AppLanguageOption("zh-Hant", "繁體中文"),
    )

    /** Below API 33 only. Null until read; [UNSET] means automatic. Read once per process. */
    @Volatile
    private var savedTag: String? = null
    private const val UNSET = ""

    /** The chosen tag from [OPTIONS], or null for automatic. */
    fun get(context: Context): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (locales.isEmpty) return null
            return optionFor(locales.get(0))?.tag
        }
        return readSaved(context).takeIf { it != UNSET }
    }

    /**
     * Sets the language, [tag] from [OPTIONS] or null for automatic. Unknown tags are ignored.
     * Returns true when the caller must recreate the activity to apply it (below API 33); on 33+
     * the system recreates it.
     */
    fun set(context: Context, tag: String?): Boolean {
        if (tag != null && OPTIONS.none { it.tag == tag }) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            return false
        }
        val value = tag ?: UNSET
        savedTag = value
        context.applicationContext.getSharedPreferences(LANGUAGE_PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putString(LANGUAGE_PREFS_KEY, value) }
        return true
    }

    /**
     * For `attachBaseContext`. Below API 33 with a chosen language, a context with that locale;
     * otherwise [base] itself (API 33+ is handled by the system, automatic needs nothing).
     */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = readSaved(base).takeIf { it != UNSET } ?: return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    /**
     * The language the UI really uses: the chosen one, else the first system language that matches
     * an entry of [OPTIONS] (real system list, not the app override), else English.
     */
    fun effectiveTag(context: Context): String = get(context) ?: systemTag()

    /** [effectiveTag] as a [Locale], for formatters and the geocoder. */
    fun effectiveLocale(context: Context): Locale = Locale.forLanguageTag(effectiveTag(context))

    /** Two-letter code for the Open-Meteo `language` parameter. */
    fun apiLanguage(context: Context): String = effectiveTag(context).substringBefore('-')

    private fun readSaved(context: Context): String {
        savedTag?.let { return it }
        val value = context.applicationContext.getSharedPreferences(LANGUAGE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(LANGUAGE_PREFS_KEY, UNSET)
            ?.takeIf { saved -> OPTIONS.any { it.tag == saved } }
            ?: UNSET
        savedTag = value
        return value
    }

    private fun systemTag(): String {
        val locales = android.content.res.Resources.getSystem().configuration.locales
        for (index in 0 until locales.size()) {
            optionFor(locales.get(index))?.let { return it.tag }
        }
        return FALLBACK_TAG
    }

    private fun optionFor(locale: Locale): AppLanguageOption? {
        // Java still reports Indonesian as "in".
        val language = locale.language.let { if (it == "in") "id" else it }
        val tag = when (language) {
            "pt" -> "pt-BR"
            "zh" -> if (isTraditional(locale)) "zh-Hant" else "zh-Hans"
            else -> language
        }
        return OPTIONS.firstOrNull { it.tag == tag }
    }

    private fun isTraditional(locale: Locale): Boolean = when {
        locale.script.isNotEmpty() -> locale.script == "Hant"
        else -> locale.country in setOf("TW", "HK", "MO")
    }
}
