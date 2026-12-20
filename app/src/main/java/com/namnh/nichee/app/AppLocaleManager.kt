package com.namnh.nichee.app

import android.annotation.SuppressLint
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.Locale

enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    VIETNAMESE("vi"),
}

/**
 * Per-app locale manager supporting API 24-37 across both standard Android ROMs and regional
 * OEM ROMs (such as China-region tablet builds) that rewrite Activity/Resources locales away from
 * non-whitelisted languages like Vietnamese.
 *
 * - First attempts native `createConfigurationContext(config)`.
 * - If the ROM silently clamps the resulting `Resources` locale away from the user's chosen language,
 *   transparently wraps `Resources` with a lightweight table parsed once from the build-generated
 *   asset copy of `res/values-vi/strings.xml` (single source of truth, zero duplicate translations).
 */
object AppLocaleManager {
    private const val PREFS_NAME = "nichee_locale"
    private const val KEY_LANG = "app_language"
    private const val VI_FALLBACK_ASSET = "i18n/strings_vi.xml"

    @Volatile
    private var cachedViStrings: Map<String, String>? = null

    fun getLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_LANG, AppLanguage.ENGLISH.tag)
        return AppLanguage.entries.firstOrNull { it.tag == stored } ?: AppLanguage.ENGLISH
    }

    @SuppressLint("ApplySharedPref")
    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, language.tag)
            .commit()
    }

    /**
     * Clears any previously stored platform per-app locale override so ROMs that only whitelist
     * a subset of system locales do not rewrite the Activity's override config to another language.
     */
    fun clearPlatformLocaleOverrideIfSet(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            val localeManager = context.getSystemService(LocaleManager::class.java) ?: return
            if (!localeManager.applicationLocales.isEmpty) {
                localeManager.applicationLocales = LocaleList.getEmptyLocaleList()
            }
        } catch (_: Exception) {
            // Ignore on restricted OEM implementations
        }
    }

    fun wrapContext(base: Context): Context = createLocalizedContext(base, getLanguage(base))

    fun createLocalizedContext(base: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /**
     * Returns localized [Resources] guaranteed to resolve [language] strings even on OEM ROMs
     * where `createConfigurationContext` clamps non-system locales (e.g. `vi` -> `zh_CN`).
     */
    fun createLocalizedResources(base: Context, language: AppLanguage): Resources {
        val nativeRes = createLocalizedContext(base, language).resources
        val resolvedLang = nativeRes.configuration.locales.takeIf { !it.isEmpty }?.get(0)?.language
        if (language == AppLanguage.ENGLISH || language.tag.equals(resolvedLang, ignoreCase = true)) {
            return nativeRes
        }
        val table = loadFallbackTable(base, language)
        if (table.isEmpty()) return nativeRes
        val locale = Locale.forLanguageTag(language.tag)
        return LocalizedOverrideResources(
            delegate = nativeRes,
            locale = locale,
            overridesByEntryName = table,
        )
    }

    private fun loadFallbackTable(context: Context, language: AppLanguage): Map<String, String> {
        if (language != AppLanguage.VIETNAMESE) return emptyMap()
        cachedViStrings?.let { return it }
        return synchronized(this) {
            cachedViStrings?.let { return it }
            val parsed = try {
                context.assets.open(VI_FALLBACK_ASSET).use { stream ->
                    parseAndroidStringsXml(stream)
                }
            } catch (_: Exception) {
                emptyMap()
            }
            if (parsed.isNotEmpty()) {
                cachedViStrings = parsed
            }
            parsed
        }
    }

    internal fun parseAndroidStringsXml(stream: InputStream): Map<String, String> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")
        return parseAndroidStringsXml(parser)
    }

    internal fun parseAndroidStringsXml(parser: XmlPullParser): Map<String, String> {
        val result = HashMap<String, String>(256)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "string") {
                val entryName = parser.getAttributeValue(null, "name")
                val rawText = parser.nextText()
                if (!entryName.isNullOrBlank()) {
                    result[entryName] = unescapeAndroidString(rawText)
                }
            }
            event = parser.next()
        }
        return result
    }

    internal fun unescapeAndroidString(raw: String): String {
        val trimmed = if (raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"')) {
            raw.substring(1, raw.length - 1)
        } else {
            raw
        }
        if ('\\' !in trimmed) return trimmed
        val out = StringBuilder(trimmed.length)
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            if (ch == '\\' && i + 1 < trimmed.length) {
                when (val next = trimmed[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    '\'', '"', '\\' -> out.append(next)
                    else -> {
                        out.append(ch)
                        out.append(next)
                    }
                }
                i += 2
            } else {
                out.append(ch)
                i += 1
            }
        }
        return out.toString()
    }
}

@Suppress("DEPRECATION")
private class LocalizedOverrideResources(
    private val delegate: Resources,
    private val locale: Locale,
    private val overridesByEntryName: Map<String, String>,
) : Resources(delegate.assets, delegate.displayMetrics, delegate.configuration) {

    private fun lookupOverride(id: Int): String? {
        val entryName = try {
            delegate.getResourceEntryName(id)
        } catch (_: NotFoundException) {
            return null
        }
        return overridesByEntryName[entryName]
    }

    override fun getString(id: Int): String = lookupOverride(id) ?: delegate.getString(id)

    override fun getString(id: Int, vararg formatArgs: Any?): String {
        val raw = lookupOverride(id) ?: return delegate.getString(id, *formatArgs)
        return try {
            String.format(locale, raw, *formatArgs)
        } catch (_: Exception) {
            delegate.getString(id, *formatArgs)
        }
    }

    override fun getText(id: Int): CharSequence = lookupOverride(id) ?: delegate.getText(id)

    override fun getText(id: Int, def: CharSequence?): CharSequence? =
        lookupOverride(id) ?: delegate.getText(id, def)
}
