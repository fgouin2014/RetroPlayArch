package com.retroplayarch.browser.retroplay.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "games", primaryKeys = ["path", "playlistName"])
data class GameEntity(
    val path: String,
    val title: String,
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
    val preferredOverlay: String = ""
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey
    val name: String,
    val lastSyncTimestamp: Long
)
