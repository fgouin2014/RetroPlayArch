package com.retroplayarch.browser.retroplay.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "games", primaryKeys = ["path", "playlistName"])
data class GameEntity(
    val path: String,
    val title: String,
    val label: String = "",
    val system: String,
    val playlistName: String,
    val corePath: String,
    val coreName: String,
    val crc32: String,
    val dbName: String,
    
    // Metadata
    val developer: String = "",
    val publisher: String = "",
    val genre: String = "",
    val released: String = "",
    val players: String = "",
    val description: String = "",
    
    // Play Stats
    val playCount: Int = 0,
    val runtimeTotalSeconds: Long = 0,
    val lastPlayed: String = "",
    
    // Media & Hardware
    val arcadeButtons: Int = 0,
    val orientation: String = "",
    val resolution: String = "",
    val preferredOverlay: String = "",
    
    // UI & Sync Flags
    val isUserModified: Boolean = false,
    
    // Scan Tracking (LPL Decoupling - Phase 43)
    val scanStatus: String = "ENRICHED", // DISCOVERED, ENRICHED, FAILED
    val discoveredAt: Long = 0,
    val enrichedAt: Long = 0,
    
    // Phase 5: Static Architecture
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
