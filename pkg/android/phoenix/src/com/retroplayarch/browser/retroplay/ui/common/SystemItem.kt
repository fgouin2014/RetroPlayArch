package com.retroplayarch.browser.retroplay.ui.common

enum class SystemType {
    HEADER,
    ITEM
}

/**
 * SystemItem - Represents a gaming system with its name and a hint for logo resolution.
 */
data class SystemItem(
    val name: String,
    val logoHint: String? = null,
    val logo: Any? = null,
    val type: SystemType = SystemType.ITEM,
    val parentSystem: String? = null,
    val filterValue: String? = null,
    val gameCount: Int = 0,
    val isArcade: Boolean = false,
    val isBoard: Boolean = false
)
