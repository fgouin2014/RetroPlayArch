package com.retroplayarch.browser.retroplay.db

import androidx.room.*

@Entity(tableName = "playlist_sync")
data class PlaylistSync(
    @PrimaryKey val playlistName: String,
    val lastSyncTimestamp: Long,
    val contentHash: String = ""
)

@Dao
interface PlaylistSyncDao {
    @Query("SELECT * FROM playlist_sync WHERE playlistName = :name LIMIT 1")
    suspend fun getSyncInfo(name: String): PlaylistSync?

    @Query("SELECT contentHash FROM playlist_sync WHERE playlistName = :name")
    suspend fun getSyncHash(name: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun updateSyncInfo(sync: PlaylistSync)

    @Query("DELETE FROM playlist_sync WHERE playlistName = :name")
    suspend fun deleteSyncInfo(name: String)
}
