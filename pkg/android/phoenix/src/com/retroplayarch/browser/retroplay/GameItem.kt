package com.retroplayarch.browser.retroplay

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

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
    val region: String = "", // PHOENIX V34
    val rating: Double? = null, // PHOENIX V34
    
    // Scan Status
    val localStatus: com.retroplayarch.browser.retroplay.scan.LocalStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED,
    val remoteStatus: com.retroplayarch.browser.retroplay.scan.RemoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE,
    val discoveredAt: Long = 0,
    val enrichedAt: Long = 0,
    
    // Play Statistics (RetroPlayArch Specific)
    val lastPlayed: String = "",
    val playCount: Int = 0,
    val runtimeTotalSeconds: Long = 0,
    
    val hasSaveState: Boolean = false,
    val arcadeButtons: Int = 0,
    val orientation: String = "",
    val regions: String = "",
    val resolution: String = "",
    val preferredOverlay: String = "",
    val isUserModified: Boolean = false,
    val saveStateThumbnailPath: String? = null,
    val lastStatePath: String? = null,
    val systemCategory: String = "CONSOLE", // CONSOLE, ARCADE_MAME, ARCADE_FBNEO, ARCADE_HACKS
    val isFavorite: Boolean = false,

    // Media Cache (PHOENIX V7)
    val mediaSystemRel: String? = null,
    val mediaBaseName: String? = null,
    val mediaRefreshTrigger: Long = 0L,
    val isBootleg: Boolean = false // PHOENIX V38: Arcade Clone Detection
) : Parcelable {
    /**
     * PHOENIX: The primary title to show in UI. 
     * Favores the 'label' (short name from playlist) over 'name' (often long/scraped title).
     */
    val displayTitle: String get() = label.ifEmpty { name }
}
