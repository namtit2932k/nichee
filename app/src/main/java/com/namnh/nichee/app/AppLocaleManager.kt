package com.namnh.nichee.app

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    VIETNAMESE("vi"),
}

/**
 * Lightweight synchronous locale store (SharedPreferences) so MainActivity.attachBaseContext
 * applies the user's chosen language (defaulting to English) cleanly across API 24-37.
 */
object AppLocaleManager {
    private const val PREFS_NAME = "nichee_locale"
    private const val KEY_LANG = "app_language"

    fun getLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_LANG, AppLanguage.ENGLISH.tag)
        return AppLanguage.entries.firstOrNull { it.tag == stored } ?: AppLanguage.ENGLISH
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, language.tag)
            .apply()
    }

    fun wrapContext(base: Context): Context {
        val lang = getLanguage(base)
        val locale = Locale.forLanguageTag(lang.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
