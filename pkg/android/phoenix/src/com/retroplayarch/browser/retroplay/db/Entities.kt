package com.retroplayarch.browser.retroplay.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Ignore

@Entity(
    tableName = "games", 
    primaryKeys = ["path", "playlistName"],
    indices = [
        androidx.room.Index("system"),
        androidx.room.Index("playlistName"),
        androidx.room.Index("name"),
        androidx.room.Index("genre"),
        androidx.room.Index("releaseyear"),
        androidx.room.Index("developer"),
        androidx.room.Index("publisher"),
        androidx.room.Index("lastPlayed"),
        androidx.room.Index("localStatus"),
        androidx.room.Index("remoteStatus")
    ]
)
data class GameEntity(
    val path: String,
    val playlistName: String,
    val name: String, // Libretro 'name'
    val label: String = "",
    val system: String,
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

    // Scan Tracking (PHOENIX V6 Split)
    val localStatus: String = "IDENTIFIED", // DISCOVERED, IDENTIFIED, FAILED
    val remoteStatus: String = "NONE",      // NONE, SCRAPED, MISSING, FAILED
    val discoveredAt: Long = 0,
    val enrichedAt: Long = 0,

    // System Classification
    val systemCategory: String = "CONSOLE", // CONSOLE, ARCADE_MAME, ARCADE_FBNEO, ARCADE_HACKS
    val lastStatePath: String? = null,
    val isFavorite: Boolean = false,

    // Media Cache (PHOENIX V7)
    val mediaSystemRel: String? = null,
    val mediaBaseName: String? = null,
    val imagePath: String = "",
    val screenshotPath: String = "",
    val titleScreenPath: String = "",
    
    // Schema Migrations (V34 & V38)
    @androidx.room.ColumnInfo(defaultValue = "''")
    val region: String = "", 
    val rating: Double? = null, 
    @androidx.room.ColumnInfo(defaultValue = "''")
    val regions: String = "",
    @androidx.room.ColumnInfo(defaultValue = "0")
    val mediaRefreshTrigger: Long = 0L,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isBootleg: Boolean = false // PHOENIX V38: Bootleg/Clone Detection
) {
    @get:Ignore
    val displayTitle: String get() = label.ifEmpty { name }
}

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
    val lastSyncTimestamp: Long,
    val defaultCorePath: String? = null,
    val defaultCoreName: String? = null
)

@Entity(tableName = "rom_metadata")
data class RomMetadataEntity(
    @PrimaryKey val md5: String, // Identifiant unique du fichier
    val titre: String? = null,
    val developpeur: String? = null,
    val editeur: String? = null,
    val dateSortie: String? = null,
    val genre: String? = null,
    val synopsis: String? = null,
    val systemeId: Int = 0,
    val joueurs: String? = null,
    val lastUpdated: Long = System.currentTimeMillis()
)
