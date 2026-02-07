package com.retroplayarch.browser.retroplay

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class GameItem(
    val title: String,
    val description: String,
    val path: String,
    val system: String,
    val corePath: String = "",
    val coreName: String = "",
    val crc32: String = "",
    val dbName: String = "",
    val playlistName: String = "",
    
    // Resolved Media Paths (Now dynamic, but kept in domain for UI)
    val imagePath: String = "",
    val screenshotPath: String = "",
    val thumbnailCandidates: List<String> = emptyList(),
    val screenshotCandidates: List<String> = emptyList(),

    // Metadata
    val developer: String = "",
    val publisher: String = "",
    val genre: String = "",
    val released: String = "",
    val players: String = "",
    
    // Play Statistics (Consolidated)
    val lastPlayed: String = "",
    val playCount: Int = 0,
    val runtimeTotalSeconds: Long = 0,
    
    val hasSaveState: Boolean = false,
    val arcadeButtons: Int = 0,
    val orientation: String = "",
    val resolution: String = "",
    val preferredOverlay: String = ""
) : Parcelable
