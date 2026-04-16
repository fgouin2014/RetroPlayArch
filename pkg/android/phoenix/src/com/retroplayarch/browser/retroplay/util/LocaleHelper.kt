package com.retroplayarch.browser.retroplay.util

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import java.util.*

/**
 * Helper to wrap context with a specific locale.
 * Essential for runtime language switching.
 * 
 * PHOENIX: Optimized to AVOID the deprecated resources.updateConfiguration,
 * which is a known trigger for global configuration changes and activity relaunches.
 */
class LocaleHelper(base: Context) : ContextWrapper(base) {

    companion object {
        fun wrap(context: Context, language: String): Context {
            val locale = if (language == "default") Locale.getDefault() else Locale(language)
            Locale.setDefault(locale)

            val configuration = context.resources.configuration
            
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                configuration.setLocale(locale)
                configuration.setLayoutDirection(locale)
                context.createConfigurationContext(configuration)
            } else {
                // Legacy fallback (rarely used in this fork as we target API 24+)
                @Suppress("DEPRECATION")
                configuration.locale = locale
                @Suppress("DEPRECATION")
                context.resources.updateConfiguration(configuration, context.resources.displayMetrics)
                context
            }
        }
    }
}
