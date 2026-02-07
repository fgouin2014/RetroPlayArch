package com.retroplayarch.browser.retroplay.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games")
    fun getAllGames(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games")
    suspend fun getAllGamesList(): List<GameEntity>

    @Query("SELECT * FROM games WHERE playlistName = :playlistName ORDER BY title ASC")
    fun getGamesByPlaylist(playlistName: String): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE path = :path LIMIT 1")
    suspend fun getGameByPath(path: String): GameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGames(games: List<GameEntity>)

    @Query("DELETE FROM games WHERE playlistName = :playlistName")
    suspend fun deleteGamesByPlaylist(playlistName: String)

    @Query("SELECT * FROM games WHERE title LIKE '%' || :query || '%' OR system LIKE '%' || :query || '%' ORDER BY title ASC LIMIT 50")
    fun searchGames(query: String): Flow<List<GameEntity>>

    // Playlist tracking
    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun getPlaylist(name: String): PlaylistEntity?

    @Query("SELECT * FROM playlists")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Query("UPDATE games SET preferredOverlay = :overlayPath WHERE path = :path")
    suspend fun updatePreferredOverlay(path: String, overlayPath: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity)
}
