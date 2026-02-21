package com.retroplayarch.browser.retroplay.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "games", primaryKeys = ["path", "playlistName"])
data class GameEntity(
    val path: String,
    val name: String, // Libretro 'name'
    val label: String = "",
    val system: String,
    val playlistName: String,
    val corePath: String,
    val coreName: String,
    val crc: String, // Libretro 'crc'
    val dbName: String,
    
    // Aligned Metadata (Libretro RDB keys)
    val developer: String = "",
    val publisher: String = "",
    val genre: String = "",
    val releaseyear: Int = 0,   // Libretro 'releaseyear'
    val releasemonth: Int = 0,  // Libretro 'releasemonth'
    val users: String = "",     // Libretro 'users' (Players)
    val description: String = "",
    
    // New Parity Fields
    val serial: String = "",
    val md5: String = "",
    val sha1: String = "",
    val franchise: String = "",
    val origin: String = "",
    
    // Play Stats (RetroPlayArch Specific)
    val playCount: Int = 0,
    val runtimeTotalSeconds: Long = 0,
    val lastPlayed: String = "",
    
    // Media & Hardware (RetroPlayArch Specific)
    val arcadeButtons: Int = 0,
    val orientation: String = "",
    val resolution: String = "",
    val preferredOverlay: String = "",
    
    // UI & Sync Flags
    val isUserModified: Boolean = false,
    
    // Scan Tracking
    val scanStatus: String = "ENRICHED", // DISCOVERED, ENRICHED, FAILED
    val discoveredAt: Long = 0,
    val enrichedAt: Long = 0,
    
    // System Classification
    val systemCategory: String = "CONSOLE" // CONSOLE, ARCADE_MAME, ARCADE_FBNEO, ARCADE_HACKS
)

@Entity(tableName = "system_configs")
data class SystemConfigEntity(
    @PrimaryKey val systemName: String,
    val customLogoPath: String? = null,
    val customCategory: String? = null
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey
    val name: String,
    val lastSyncTimestamp: Long
)
