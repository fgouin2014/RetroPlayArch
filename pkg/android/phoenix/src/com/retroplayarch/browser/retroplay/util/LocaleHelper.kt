package com.retroplayarch.browser.retroplay.util

import android.annotation.TargetApi
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import java.util.*

/**
 * Helper to wrap context with a specific locale.
 * Essential for runtime language switching.
 */
class LocaleHelper(base: Context) : ContextWrapper(base) {

    companion object {
        fun wrap(context: Context, language: String): ContextWrapper {
            var ctx = context
            val locale = if (language == "default") Locale.getDefault() else Locale(language)
            Locale.setDefault(locale)

            val resources = ctx.resources
            val configuration = resources.configuration

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                configuration.setLocale(locale)
                ctx = ctx.createConfigurationContext(configuration)
            } else {
                configuration.locale = locale
                resources.updateConfiguration(configuration, resources.displayMetrics)
            }

            return LocaleHelper(ctx)
        }
    }
}
