package com.retroplayarch.browser.retroplay

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import com.retroplayarch.browser.retroplay.scan.ScanStatus

@Parcelize
data class GameItem(
    val name: String, // Libretro 'name'
    val label: String = "",
    val description: String,
    val path: String,
    val system: String,
    val corePath: String = "",
    val coreName: String = "",
    val crc: String = "", // Libretro 'crc'
    val dbName: String = "",
    val playlistName: String = "",
    
    // Resolved Media Paths (Now dynamic, but kept in domain for UI)
    val imagePath: String = "",
    val screenshotPath: String = "",
    val titleScreenPath: String = "",
    val thumbnailCandidates: List<String> = emptyList(),
    val screenshotCandidates: List<String> = emptyList(),
    val titleScreenCandidates: List<String> = emptyList(),

    // Aligned Metadata (Libretro RDB keys)
    val developer: String = "",
    val publisher: String = "",
    val genre: String = "",
    val releaseyear: Int = 0,   // Libretro 'releaseyear'
    val releasemonth: Int = 0,  // Libretro 'releasemonth'
    val users: String = "",     // Libretro 'users' (Players)
    
    // New Parity Fields
    val serial: String = "",
    val md5: String = "",
    val sha1: String = "",
    val franchise: String = "",
    val origin: String = "",
    
    // Scan Status
    val scanStatus: ScanStatus = ScanStatus.ENRICHED,
    val discoveredAt: Long = 0,
    val enrichedAt: Long = 0,
    
    // Play Statistics (RetroPlayArch Specific)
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
