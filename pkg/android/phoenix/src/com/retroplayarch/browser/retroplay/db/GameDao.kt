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

    @Query("SELECT * FROM games WHERE path = :path LIMIT 1")
    fun getGameByPathFlow(path: String): Flow<GameEntity?>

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

    @Query("UPDATE games SET isFavorite = :isFavorite WHERE path = :path")
    suspend fun updateFavoriteStatus(path: String, isFavorite: Boolean)

    @Query("UPDATE games SET runtimeTotalSeconds = runtimeTotalSeconds + :seconds, playCount = playCount + 1, lastPlayed = :timestamp WHERE path = :path")
    suspend fun updateRuntime(path: String, seconds: Long, timestamp: String)

    @Update
    suspend fun updateGame(game: GameEntity)

    @Query("SELECT * FROM games WHERE playlistName = :playlistName")
    suspend fun getGamesByPlaylistList(playlistName: String): List<GameEntity>

    @Query("SELECT COUNT(*) FROM games WHERE playlistName = :playlistName")
    suspend fun countGamesByPlaylist(playlistName: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET defaultCorePath = :corePath, defaultCoreName = :coreName WHERE name = :playlistName")
    suspend fun updatePlaylistCore(playlistName: String, corePath: String, coreName: String)

    @Query("SELECT DISTINCT (CASE WHEN developer != '' THEN developer ELSE publisher END) as manufacturer FROM games WHERE playlistName = :playlistName AND (developer != '' OR publisher != '') ORDER BY manufacturer ASC")
    suspend fun getManufacturersByPlaylist(playlistName: String): List<String>

    @Query("SELECT (CASE WHEN developer != '' THEN developer ELSE publisher END) as manufacturer, COUNT(*) as count FROM games WHERE playlistName = :playlistName AND (developer != '' OR publisher != '') GROUP BY manufacturer ORDER BY manufacturer ASC")
    suspend fun getManufacturersWithCounts(playlistName: String): List<ManufacturerCount>

    @Query("SELECT (CASE WHEN developer != '' THEN developer ELSE publisher END) as manufacturer, COUNT(*) as count FROM games WHERE (playlistName = :playlistName OR systemCategory LIKE :categoryPrefix || '%') AND (developer != '' OR publisher != '') GROUP BY manufacturer ORDER BY manufacturer ASC")
    suspend fun getManufacturersWithCountsByCategory(playlistName: String, categoryPrefix: String): List<ManufacturerCount>

    @Query("SELECT DISTINCT (CASE WHEN developer != '' THEN developer ELSE publisher END) as manufacturer FROM games WHERE (playlistName = :playlistName OR systemCategory LIKE :categoryPrefix || '%') AND (developer != '' OR publisher != '') ORDER BY manufacturer ASC")
    suspend fun getDistinctDevelopersByCategory(playlistName: String, categoryPrefix: String): List<String>

    @Query("SELECT COUNT(*) FROM games WHERE (playlistName = :playlistName OR systemCategory LIKE :categoryPrefix || '%') AND (developer = '' OR developer IS NULL OR developer = 'Unknown' OR developer = '?' OR developer = '(unknown)') AND (publisher = '' OR publisher IS NULL OR publisher = 'Unknown' OR publisher = '?' OR publisher = '(unknown)')")
    suspend fun countGamesWithoutManufacturerByCategory(playlistName: String, categoryPrefix: String): Int

    @Query("SELECT * FROM games WHERE (playlistName = :playlistName OR systemCategory LIKE :categoryPrefix || '%') AND (developer = '' OR developer IS NULL OR developer = 'Unknown' OR developer = '?' OR developer = '(unknown)') AND (publisher = '' OR publisher IS NULL OR publisher = 'Unknown' OR publisher = '?' OR publisher = '(unknown)')")
    suspend fun getUnknownGamesByCategory(playlistName: String, categoryPrefix: String): List<GameEntity>

    @Query("SELECT * FROM games WHERE (playlistName = :playlistName OR systemCategory LIKE :categoryPrefix || '%')")
    suspend fun getAllGamesByCategory(playlistName: String, categoryPrefix: String): List<GameEntity>

    // System Configs (V12)
    @Query("SELECT * FROM system_configs")
    fun getAllSystemConfigs(): Flow<List<SystemConfigEntity>>

    @Query("SELECT * FROM system_configs WHERE systemName = :name LIMIT 1")
    suspend fun getSystemConfig(name: String): SystemConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSystemConfig(config: SystemConfigEntity)

    // Scan Status Queries (PHOENIX V6 Split)
    @Query("SELECT * FROM games WHERE localStatus = :status")
    suspend fun getByLocalStatus(status: String): List<GameEntity>
    
    @Query("SELECT * FROM games WHERE remoteStatus = :status")
    suspend fun getByRemoteStatus(status: String): List<GameEntity>
    
    @Query("SELECT * FROM games WHERE systemCategory = :category")
    suspend fun getBySystemCategory(category: String): List<GameEntity>
    
    @Query("SELECT * FROM games WHERE systemCategory LIKE :prefix || '%'")
    suspend fun getGamesByCategoryPrefix(prefix: String): List<GameEntity>
    
    @Query("SELECT * FROM games WHERE system = :system AND localStatus = :status")
    suspend fun getBySystemAndLocalStatus(system: String, status: String): List<GameEntity>

    @Query("SELECT * FROM games WHERE system = :system AND remoteStatus = :status")
    suspend fun getBySystemAndRemoteStatus(system: String, status: String): List<GameEntity>
    
    @Query("SELECT * FROM games WHERE system = :system")
    suspend fun getGamesBySystemList(system: String): List<GameEntity>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(game: GameEntity)

    // PHOENIX: "New ROMs Only" mode — silently skips if path already exists in DB.
    // Preserves ALL existing metadata (synopsis, artworks, core overrides, etc.)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNotExists(game: GameEntity)
    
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

    // Categorical Virtual Playlists (Favorites/History)
    @Query("SELECT * FROM games WHERE isFavorite = 1 AND systemCategory IN (:categories) GROUP BY path ORDER BY name ASC")
    suspend fun getFavoritesByCategories(categories: List<String>): List<GameEntity>

    @Query("SELECT * FROM games WHERE isFavorite = 1 ORDER BY name ASC")
    fun getFavoritesFlow(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE isFavorite = 1 ORDER BY name ASC")
    suspend fun getFavoritesList(): List<GameEntity>

    @Query("SELECT COUNT(DISTINCT path) FROM games WHERE isFavorite = 1 AND systemCategory IN (:categories)")
    suspend fun countFavoritesByCategories(categories: List<String>): Int

    @Query("SELECT * FROM games WHERE lastPlayed != '' AND systemCategory IN (:categories) GROUP BY path ORDER BY lastPlayed DESC LIMIT 50")
    suspend fun getRecentByCategories(categories: List<String>): List<GameEntity>

    @Query("SELECT COUNT(DISTINCT path) FROM games WHERE lastPlayed != '' AND systemCategory IN (:categories)")
    suspend fun countRecentByCategories(categories: List<String>): Int

    @Query("SELECT COUNT(DISTINCT path) FROM games WHERE isFavorite = 1")
    fun countFavorites(): Flow<Int>

    @Query("SELECT * FROM games WHERE path IN (:paths)")
    suspend fun getGamesByPaths(paths: List<String>): List<GameEntity>

    @Query("SELECT COUNT(DISTINCT path) FROM games WHERE lastPlayed != ''")
    fun countRecent(): Flow<Int>

    @Query("SELECT system, systemCategory, COUNT(*) as count FROM games WHERE playlistName NOT LIKE 'content_%' AND playlistName != 'Favorites' AND playlistName != 'History' GROUP BY system, systemCategory")
    fun getSystemSummary(): Flow<List<SystemSummary>>

    @Query("SELECT system, systemCategory, COUNT(*) as count FROM games WHERE playlistName NOT LIKE 'content_%' AND playlistName != 'Favorites' AND playlistName != 'History' GROUP BY system, systemCategory")
    suspend fun getSystemSummaryList(): List<SystemSummary>

    // --- OPTIMIZED PHOENIX V8.9 QUERIES ---

    @Query("UPDATE games SET lastPlayed = '', runtimeTotalSeconds = 0, playCount = 0 WHERE path = :path")
    suspend fun clearHistory(path: String)

    @Query("UPDATE games SET localStatus = 'DISCOVERED', enrichedAt = 0 WHERE path = :path")
    suspend fun resetStatus(path: String)

    @Query("UPDATE games SET label = :newLabel WHERE path = :path")
    suspend fun updateLabel(path: String, newLabel: String)

    @Query("UPDATE games SET lastPlayed = :lastPlayed, playCount = :playCount, runtimeTotalSeconds = :runtime WHERE path = :path")
    suspend fun updatePlayStats(path: String, lastPlayed: String, playCount: Int, runtime: Long)

    @Query("SELECT * FROM games WHERE lastPlayed != '' ORDER BY lastPlayed DESC LIMIT 1")
    fun getLastPlayedGame(): Flow<GameEntity?>

    @Query("SELECT * FROM games ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomGame(): GameEntity?

    @Query("SELECT * FROM games WHERE playlistName = :playlistName ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomGameByPlaylist(playlistName: String): GameEntity?

    @Query("SELECT DISTINCT genre FROM games WHERE playlistName = :playlistName AND genre != '' ORDER BY genre ASC")
    suspend fun getDistinctGenresByPlaylist(playlistName: String): List<String>

    @Query("SELECT DISTINCT releaseyear FROM games WHERE playlistName = :playlistName AND releaseyear != 0 ORDER BY releaseyear DESC")
    suspend fun getDistinctYearsByPlaylist(playlistName: String): List<Int>

    @Query("SELECT COUNT(*) FROM games")
    suspend fun getTotalGamesCount(): Int

    @Query("SELECT SUM(runtimeTotalSeconds) FROM games")
    suspend fun getTotalRuntimeSeconds(): Long?

    @Query("SELECT SUM(playCount) FROM games")
    suspend fun getTotalPlayCount(): Int?

    @Query("SELECT * FROM games WHERE playlistName = :playlistName ORDER BY name ASC LIMIT :limit OFFSET :offset")
    suspend fun getGamesByPlaylistPaged(playlistName: String, limit: Int, offset: Int): List<GameEntity>

    @Query("UPDATE games SET localStatus = :status WHERE path = :path")
    suspend fun updateLocalStatus(path: String, status: String)

    @Query("DELETE FROM games WHERE path = :path")
    suspend fun deleteGameByPath(path: String)

    @Query("DELETE FROM games WHERE path LIKE 'content://%'")
    suspend fun deletePhantomEntries()

    /**
     * Unified Database-First Search and Filter Query (Phase 28)
     * Handles search, genre, year, and manufacturer filtering in a single SQL operation.
     */
    @Query("""
        SELECT * FROM games 
        WHERE (:playlistName = 'ALL' OR playlistName = :playlistName OR systemCategory LIKE :playlistName || '%')
        AND (:search = '' OR name LIKE '%' || :search || '%' OR label LIKE '%' || :search || '%')
        AND (:genre = '' OR genre = :genre)
        AND (:year = 0 OR releaseyear = :year)
        AND (:manufacturer = '' OR developer = :manufacturer OR publisher = :manufacturer)
        ORDER BY name ASC
    """)
    fun searchGamesFiltered(
        playlistName: String,
        search: String,
        genre: String,
        year: Int,
        manufacturer: String
    ): Flow<List<GameEntity>>

    @Query("SELECT md5, COUNT(*) as count FROM games WHERE md5 != '' GROUP BY md5 HAVING COUNT(*) > 1")
    suspend fun getDuplicateMd5s(): List<Md5Count>

    @Query("SELECT * FROM games WHERE md5 = :md5")
    suspend fun getGamesByMd5(md5: String): List<GameEntity>
}

data class Md5Count(
    val md5: String,
    val count: Int
)

data class SystemSummary(
    val system: String,
    val systemCategory: String,
    val count: Int
)

data class ManufacturerCount(
    val manufacturer: String,
    val count: Int
)
