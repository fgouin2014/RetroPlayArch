package com.retroplayarch.browser.retroplay.util

import android.content.Context
import android.content.SharedPreferences

enum class AppLanguage(val code: String, val displayName: String) {
    DEFAULT("default", "System Default"),
    ENGLISH("en", "English"),
    FRENCH("fr", "Français"),
    SPANISH("es", "Español"),
    GERMAN("de", "Deutsch"),
    ITALIAN("it", "Italiano"),
    JAPANESE("ja", "日本語")
}

/**
 * Manages app language preferences and persistence.
 */
class LanguageManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("phoenix_prefs", Context.MODE_PRIVATE)

    var currentLanguage: AppLanguage
        get() {
            val code = prefs.getString("app_language", AppLanguage.DEFAULT.code) ?: AppLanguage.DEFAULT.code
            return AppLanguage.values().find { it.code == code } ?: AppLanguage.DEFAULT
        }
        set(value) {
            prefs.edit().putString("app_language", value.code).apply()
        }

    fun getLocaleCode(): String {
        return currentLanguage.code
    }
}
