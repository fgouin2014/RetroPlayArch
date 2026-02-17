package com.retroplayarch.browser.retroplay

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import com.retroplayarch.browser.retroplay.scan.ScanStatus

@Parcelize
data class GameItem(
    val title: String,
    val label: String = "",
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
    val titleScreenPath: String = "",
    val thumbnailCandidates: List<String> = emptyList(),
    val screenshotCandidates: List<String> = emptyList(),
    val titleScreenCandidates: List<String> = emptyList(),

    // Metadata
    val developer: String = "",
    val publisher: String = "",
    val genre: String = "",
    val released: String = "",
    val players: String = "",
    
    // Scan Status (LPL Decoupling - Phase 43)
    val scanStatus: ScanStatus = ScanStatus.ENRICHED,
    val discoveredAt: Long = 0,
    val enrichedAt: Long = 0,
    
    // Play Statistics (Consolidated)
    val lastPlayed: String = "",
    val playCount: Int = 0,
    val runtimeTotalSeconds: Long = 0,
    
    val hasSaveState: Boolean = false,
    val arcadeButtons: Int = 0,
    val orientation: String = "",
    val resolution: String = "",
    val preferredOverlay: String = "",
    val isUserModified: Boolean = false,
    val saveStateThumbnailPath: String? = null,
    val systemCategory: String = "CONSOLE" // CONSOLE, ARCADE_MAME, ARCADE_FBNEO, ARCADE_HACKS
) : Parcelable
