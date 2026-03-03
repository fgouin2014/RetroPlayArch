package com.retroplayarch.browser.retroplay.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games")
    fun getAllGames(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games")
    suspend fun getAllGamesList(): List<GameEntity>

    @Query("SELECT * FROM games WHERE playlistName = :playlistName ORDER BY name ASC")
    fun getGamesByPlaylist(playlistName: String): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE path = :path LIMIT 1")
    suspend fun getGameByPath(path: String): GameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGames(games: List<GameEntity>)

    @Query("DELETE FROM games WHERE path IN (:paths)")
    suspend fun deleteGamesByPaths(paths: List<String>)

    @Query("DELETE FROM games WHERE playlistName = :playlistName")
    suspend fun deleteGamesByPlaylist(playlistName: String)

    @Query("SELECT * FROM games WHERE name LIKE '%' || :query || '%' OR system LIKE '%' || :query || '%' ORDER BY name ASC LIMIT 50")
    fun searchGames(query: String): Flow<List<GameEntity>>

    // Playlist tracking
    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun getPlaylist(name: String): PlaylistEntity?

    @Query("SELECT * FROM playlists")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Query("UPDATE games SET preferredOverlay = :overlayPath WHERE path = :path")
    suspend fun updatePreferredOverlay(path: String, overlayPath: String)

    @Query("UPDATE games SET corePath = :corePath, coreName = :coreName WHERE system = :system AND isUserModified = 1")
    suspend fun updateCoresForSystemOverrides(system: String, corePath: String, coreName: String)

    @Update
    suspend fun updateGame(game: GameEntity)

    @Query("SELECT * FROM games WHERE playlistName = :playlistName")
    suspend fun getGamesByPlaylistList(playlistName: String): List<GameEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity)

    @Query("SELECT DISTINCT (CASE WHEN developer != '' THEN developer ELSE publisher END) as manufacturer FROM games WHERE playlistName = :playlistName AND (developer != '' OR publisher != '') ORDER BY manufacturer ASC")
    suspend fun getManufacturersByPlaylist(playlistName: String): List<String>

    @Query("SELECT (CASE WHEN developer != '' THEN developer ELSE publisher END) as manufacturer, COUNT(*) as count FROM games WHERE playlistName = :playlistName AND (developer != '' OR publisher != '') GROUP BY manufacturer ORDER BY manufacturer ASC")
    suspend fun getManufacturersWithCounts(playlistName: String): List<ManufacturerCount>

    @Query("SELECT COUNT(*) FROM games WHERE playlistName = :playlistName AND developer = '' AND publisher = ''")
    suspend fun countGamesWithoutManufacturer(playlistName: String): Int

    // System Configs (V12)
    @Query("SELECT * FROM system_configs")
    suspend fun getAllSystemConfigs(): List<SystemConfigEntity>

    @Query("SELECT * FROM system_configs WHERE systemName = :name LIMIT 1")
    suspend fun getSystemConfig(name: String): SystemConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSystemConfig(config: SystemConfigEntity)

    // Scan Status Queries (LPL Decoupling - Phase 43)
    @Query("SELECT * FROM games WHERE scanStatus = :status")
    suspend fun getByStatus(status: String): List<GameEntity>
    
    @Query("SELECT * FROM games WHERE system = :system AND scanStatus = :status")
    suspend fun getBySystemAndStatus(system: String, status: String): List<GameEntity>
    
    @Query("SELECT * FROM games WHERE system = :system")
    suspend fun getGamesBySystemList(system: String): List<GameEntity>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(game: GameEntity)
    
    @Query("DELETE FROM games")
    suspend fun deleteAll()

    @Query("SELECT DISTINCT playlistName FROM games")
    suspend fun getDistinctPlaylists(): List<String>

    @Query("SELECT DISTINCT system FROM games WHERE system IS NOT NULL AND system != '' ORDER BY system ASC")
    suspend fun getDistinctSystems(): List<String>

    @Query("DELETE FROM games WHERE system = :system")
    suspend fun deleteGamesBySystem(system: String)

    @Delete
    suspend fun delete(game: GameEntity)

    @Query("DELETE FROM playlists WHERE name = :name")
    suspend fun deletePlaylistByName(name: String)

    // Perseverance Cache (Phase 118)
    @Query("SELECT * FROM rom_metadata WHERE md5 = :fileHash")
    suspend fun getRomByHash(fileHash: String): RomMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRomMetadata(rom: RomMetadataEntity)

    @Query("DELETE FROM rom_metadata")
    suspend fun clearMetadataCache()
}

data class ManufacturerCount(
    val manufacturer: String,
    val count: Int
)
