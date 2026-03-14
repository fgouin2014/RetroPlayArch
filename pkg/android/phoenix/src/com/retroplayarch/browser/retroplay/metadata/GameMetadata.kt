package com.retroplayarch.browser.retroplay.metadata

data class GameMetadata(
    val name: String = "",
    val description: String = "",
    val developer: String = "",
    val publisher: String = "",
    val genre: String = "",
    val releaseDate: String = "",
    val rating: Float = 0f,
    val players: String = "",
    val isBios: Boolean = false,
    val isRunnable: Boolean = true
)
