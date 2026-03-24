package com.retroplayarch.browser.retroplay

/**
 * SaveStateItem - Represents a RetroArch save state (.state).
 */
data class SaveStateItem(
    val slot: Int,
    val title: String,
    val date: String,
    val path: String,
    val thumbnailPath: String = "",
    val coreName: String = "",
    val isAuto: Boolean = false
)
