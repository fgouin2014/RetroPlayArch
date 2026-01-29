package com.retroplayarch.browser.retroplay.ui.common

/**
 * SystemItem - Represents a gaming system with its name and a hint for logo resolution.
 */
data class SystemItem(
    val name: String,
    val logoHint: String? = null,
    val logo: Any? = null
)
