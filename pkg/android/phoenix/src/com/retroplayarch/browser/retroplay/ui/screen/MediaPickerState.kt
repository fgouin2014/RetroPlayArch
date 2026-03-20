package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType

/**
 * Shared state for Media Picker across screens.
 */
data class PickerState(
    val game: GameItem,
    val type: ThumbnailType
)
