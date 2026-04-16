package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.ConfigFile
import com.retroplayarch.browser.preferences.util.UserPreferences
import com.retroplayarch.browser.retroplay.save.SaveHelper
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import android.widget.Toast
import android.util.Log
import android.os.Environment
import kotlinx.coroutines.FlowPreview
import java.io.File
import java.io.IOException
import java.net.URL
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.db.PlaylistEntity
import com.retroplayarch.browser.retroplay.db.GameDatabase
import com.retroplayarch.browser.retroplay.db.RomMetadataEntity
import com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager
import com.retroplayarch.browser.retroplay.scan.RomDiscoveryScanner
import com.retroplayarch.browser.retroplay.scan.ConsoleMetadataScraper
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import androidx.room.withTransaction
import com.retroplayarch.browser.retroplay.util.ArcadeHardwareResolver

/**
 * GameDataManager - Central management of game data and media resolution.
 */

data class MissingGame(
    val path: String, 
    val label: String, 
    val system: String, 
    val reason: String,
    val crc: String = "",
    val md5: String = ""
)

object GameDataManager {

    const val ASSET_FALLBACK = "file:///android_asset/img/fallback.png"

    // PHOENIX V100: Repositories and Managers for Phase 1 Refactor
    private lateinit var _repository: com.retroplayarch.browser.retroplay.repository.GameRepository
    private lateinit var _syncManager: com.retroplayarch.browser.retroplay.manager.PlaylistSyncManager
    
    // Lazy holders to avoid premature initialization before Context is ready
    private fun getRepo(context: Context): com.retroplayarch.browser.retroplay.repository.GameRepository {
        if (!::_repository.isInitialized) {
            _repository = com.retroplayarch.browser.retroplay.repository.GameRepository(context)
        }
        return _repository
    }
    
    private fun getSyncManager(context: Context): com.retroplayarch.browser.retroplay.manager.PlaylistSyncManager {
        if (!::_syncManager.isInitialized) {
            _syncManager = com.retroplayarch.browser.retroplay.manager.PlaylistSyncManager(context, getRepo(context))
        }
        return _syncManager
    }

    private val _allGamesFlow = MutableStateFlow<List<GameItem>>(emptyList())
    val allGamesFlow: kotlinx.coroutines.flow.StateFlow<List<GameItem>> = _allGamesFlow.asStateFlow()
    
    private val _missingGamesFlow = MutableStateFlow<List<MissingGame>>(emptyList())
    val missingGamesFlow: kotlinx.coroutines.flow.StateFlow<List<MissingGame>> = _missingGamesFlow.asStateFlow()
    internal val MANUFACTURER_NORM = mapOf(
        "Taito Corporation" to "Taito",
        "Taito Corporation Japan" to "Taito",
        "Taito America Corporation" to "Taito",
        "Data East Corporation" to "Data East",
        "Data East USA" to "Data East",
        "Technos Japan" to "Technos",
        "Atari Games" to "Atari",
        "Bally Midway" to "Midway",
        "Sega / Westone" to "Sega",
        "Sanritsu / Sega" to "Sega",
        "Coreland / Sega" to "Sega",
        "Alpha Denshi Co." to "Alpha Denshi",
        "Video System Co." to "Video System"
    )

    @Deprecated("Use GameRepository.getNormalizedManufacturer", ReplaceWith("com.retroplayarch.browser.retroplay.repository.GameRepository.getNormalizedManufacturer(rawName)"))
    fun getNormalizedManufacturer(rawName: String): String {
        return com.retroplayarch.browser.retroplay.repository.GameRepository.getNormalizedManufacturer(rawName)
    }

    private suspend fun calculateFileHash(file: File): String {
        // PHOENIX V7.5: Millisecond sync check.
        // Reading 10MB of LPL text for MD5 on every navigation was causing a 5s delay.
        if (!file.exists()) return ""
        return "${file.length()}_${file.lastModified()}"
    }

    private var lastHistoryFileTimestamp = 0L
    private val syncMutex = Mutex()
    private val playlistMutexMap = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    private val missingGamesQueue = java.util.concurrent.ConcurrentLinkedQueue<MissingGame>()
    private var cachedAllGames: List<GameItem>? = null

    private val MAJOR_BRANDS = com.retroplayarch.browser.retroplay.repository.GameRepository.MAJOR_BRANDS
    private val ARCADE_THRESHOLD = com.retroplayarch.browser.retroplay.repository.GameRepository.ARCADE_THRESHOLD
    private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, List<GameItem>>()
    private val pathToSystemMap = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>() 
    private val logoCache = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private val ILLEGAL_CHAR_REGEX = Regex("[&*/:\\`\"<>?\\\\|]")
    private var cachedThumbnailsDir: String? = null
    
    // PHOENIX V7.2: In-Memory Media File Cache for O(1) existence checks.
    // PHOENIX V7.7: Nested Map (System -> Folder -> TreeSet) for O(log N) prefix discovery.
    // PHOENIX V7.2: Removed in-memory Media File Cache due to user request for direct file transparency.
    private val systemBuiltSet = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val arcadeCountsCache = java.util.concurrent.ConcurrentHashMap<String, Map<String, Int>>()
    private val arcadeOthersCache = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private var lastArcadeCacheTime = 0L
    private val arcadeCacheMutex = Mutex()
    private val mediaCacheMutex = Mutex()
    private var lastMediaCacheBuildTime = 0L
    private var lastMediaCacheBuildPath: String = ""
    private const val MEDIA_CACHE_TTL = 3600_000L // 1 hour (PHOENIX V12: Extended)
    
    // PHOENIX V8.6: Deferred Cleanup Throttling
    private var lastCleanupTime = 0L
    private const val CLEANUP_INTERVAL = 86400_000L * 7 // 7 Days (PHOENIX V8.9 Optimized)

    // Memory optimization: Local cache to avoid heavy contention on JVM String.intern() table
    // during massive parallel scans (fixes "Davey!" frame drops)
    private object StringCache {
        private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
        fun get(s: String?): String {
            if (s == null) return ""
            return cache.getOrPut(s) { s }
        }
        fun clear() = cache.clear()
    }

    fun clearCache() {
        StringCache.clear()
        cachedAllGames = null
        playlistCache.clear()
        PlaylistManager.clearCache()
        logoCache.clear()
        cachedThumbnailsDir = null
        _allGamesFlow.value = emptyList()
        lastMediaCacheBuildTime = 0L
        lastMediaCacheBuildPath = ""
        systemBuiltSet.clear()
        arcadeCountsCache.clear()
        arcadeOthersCache.clear()
        lastArcadeCacheTime = 0L
        com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.clearCache()
    }

    fun invalidatePlaylistCache(playlistName: String) {
        playlistCache.remove(playlistName)
        // PHOENIX: Also clear common aliases
        if (playlistName == "content_history") playlistCache.remove("History")
        if (playlistName == "content_favorites") playlistCache.remove("Favorites")
    }

    /**
     * PHOENIX: Quick Synchronization of history from RetroArch's internal LPL.
     * This ensures Runtime and Last Played statistics are updated immediately
     * when returning from a game without a full database scan.
     */
    suspend fun quickSyncHistory(context: Context) = withContext(Dispatchers.IO) {
        try {
            val historyFile = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/content_history.lpl")
            if (historyFile.exists()) {
                val currentTimestamp = historyFile.lastModified()
                if (currentTimestamp <= lastHistoryFileTimestamp) {
                    android.util.Log.d("PhoenixSync", "QuickSync: History file unchanged, skipping parse.")
                    return@withContext
                }
                lastHistoryFileTimestamp = currentTimestamp
            }

            val history = PlaylistManager.loadPlaylist(context, "content_history") ?: return@withContext
            val database = GameDatabase.getDatabase(context)
            val dao = database.gameDao()
            
            database.withTransaction {
                history.items.forEach { item ->
                    val path = item.path.replace("\\", "/")
                    val runtime = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong()
                    val lastPlayed = item.last_played ?: ""
                    val playCount = item.play_count ?: 0
                    
                    if (lastPlayed.isNotEmpty() && lastPlayed != "1970-01-01 00:00:00") {
                        // PHOENIX: Update only if needed or newer. Room @Query Update is fast inside transaction.
                        dao.updatePlayStats(path, lastPlayed, playCount, runtime)
                    }
                }
            }
            
            // Invalidate the cache to force UI refresh
            invalidatePlaylistCache("content_history")
            android.util.Log.i("PhoenixSync", "QuickSync [BATCH]: Play stats synchronized for ${history.items.size} games.")
        } catch (e: Exception) {
            android.util.Log.e("PhoenixSync", "QuickSync: Failed to sync history from LPL", e)
        }
    }

    // --- PHOENIX V8.9: DAO WRAPPERS FOR LAZY LOADING ---


    @Deprecated("Use GameRepository", ReplaceWith("getRepo(context).getRandomGame()"))
    suspend fun getRandomGame(context: Context): GameEntity? {
        return getRepo(context).getRandomGame()
    }

    @Deprecated("Use GameRepository", ReplaceWith("getRepo(context).getTotalGamesCount()"))
    suspend fun getTotalGamesCount(context: Context): Int {
        return getRepo(context).getTotalGamesCount()
    }

    @Deprecated("Use GameRepository", ReplaceWith("getRepo(context).getTotalRuntimeSeconds()"))
    suspend fun getTotalRuntimeSeconds(context: Context): Long {
        return getRepo(context).getTotalRuntimeSeconds()
    }

    @Deprecated("Use GameRepository", ReplaceWith("getRepo(context).getTotalPlayCount()"))
    suspend fun getTotalPlayCount(context: Context): Int {
        return getRepo(context).getTotalPlayCount()
    }
    
    suspend fun getDistinctGenres(context: Context, playlist: String): List<String> {
        return GameDatabase.getDatabase(context).gameDao().getDistinctGenresByPlaylist(playlist)
    }

    suspend fun getDistinctYears(context: Context, playlist: String): List<Int> {
        return GameDatabase.getDatabase(context).gameDao().getDistinctYearsByPlaylist(playlist)
    }

    fun getPlaylistFlow(context: Context, playlistName: String): Flow<List<GameItem>> {
        val dao = GameDatabase.getDatabase(context).gameDao()
        return dao.getGamesByPlaylist(playlistName).map { entities ->
            entities.map { entity -> convertToGameItem(entity) }
        }
    }

    @OptIn(FlowPreview::class)
    fun getCategoryFlow(context: Context, category: String, isFavorite: Boolean = false, isHistory: Boolean = false): Flow<List<GameItem>> {
        val dao = GameDatabase.getDatabase(context).gameDao()
        return dao.getAllGames()
            .debounce(500L) // PHOENIX: Throttle updates during scans
            .map { allEntries ->
            allEntries.filter { game -> 
                when {
                    isFavorite -> game.isFavorite && (if (category == "CONSOLE") game.systemCategory == "CONSOLE" else game.systemCategory.startsWith("ARCADE"))
                    isHistory -> game.lastPlayed.isNotEmpty() && (if (category == "CONSOLE") game.systemCategory == "CONSOLE" else game.systemCategory.startsWith("ARCADE"))
                    else -> game.systemCategory == category
                }
            }
            .distinctBy { it.path }
            .map { filteredGame -> convertToGameItem(filteredGame) }
        }
    }

    fun getFilteredGamesFlow(
        context: Context,
        playlistName: String,
        search: String = "",
        genre: String = "",
        year: Int = 0,
        manufacturer: String = ""
    ): Flow<List<GameItem>> {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        
        val effectivePlaylist = when (playlistName) {
            "MAME Arcade" -> "ARCADE_MAME"
            "FBNeo Arcade" -> "ARCADE_FBNEO"
            "Arcade Hacks" -> "ARCADE_HACKS"
            "Arcade Hacks & Prototypes" -> "ARCADE_HACKS"
            "Any" -> "ALL"
            "GLOBAL_SEARCH" -> "ALL"
            else -> playlistName
        }

        val baseFlow = dao.searchGamesFiltered(effectivePlaylist, search, genre, year, if (effectivePlaylist.startsWith("ARCADE")) "" else manufacturer)
        
        return baseFlow
            .debounce(1000L)
            .map { entities: List<GameEntity> ->
                if (effectivePlaylist.startsWith("ARCADE") && manufacturer.isNotEmpty()) {
                    if (manufacturer == "OTHERS_GROUPED") {
                        val manufacturerCounts = entities.groupingBy { e: GameEntity ->
                            val raw = if (e.developer.isNotEmpty()) e.developer else e.publisher
                            getNormalizedManufacturer(raw)
                        }.eachCount()
                        
                        entities.filter { e: GameEntity ->
                            val romName = e.path.replace("\\", "/").substringAfterLast("/").substringBefore(".")
                            val raw = if (e.developer.isNotEmpty()) e.developer else e.publisher
                            
                            // Check if it's a Board first (Orphans/Boards are never 'Others')
                            val board = ArcadeHardwareResolver.resolve(romName, raw, e.name, e.genre)
                            if (board != null) return@filter false
                            
                            val man = getNormalizedManufacturer(raw)
                            man.isEmpty() || (man !in MAJOR_BRANDS && (manufacturerCounts[man] ?: 0) < ARCADE_THRESHOLD)
                        }
                        .distinctBy { it.path }
                        .map { e: GameEntity -> convertToGameItem(e) }
                    } else {
                        // CASE: User clicked on a specific Board (Nintendo Arcade, Casino, CPS, etc.) 
                        // OR a specific Brand (Psikyo, Konami, etc.)
                        val isBoardFilter = ArcadeHardwareResolver.isBoard(manufacturer)
                        
                        entities.filter { e: GameEntity ->
                            val romName = e.path.replace("\\", "/").substringAfterLast("/").substringBefore(".")
                            val raw = if (e.developer.isNotEmpty()) e.developer else e.publisher
                            
                            if (isBoardFilter) {
                                // PHOENIX V43: Unified Fallback (Matches Dashboard exactly)
                                // 1. Try Hardware/Board Resolution
                                val board = ArcadeHardwareResolver.resolve(romName, raw, e.name, e.genre)
                                if (board == manufacturer) return@filter true
                                
                                // 2. Try Brand/Manufacturer Resolution (Fallback)
                                val normMan = getNormalizedManufacturer(raw)
                                normMan == manufacturer
                            } else {
                                // Direct Manufacturer Selection (Old way/Library UI fallback)
                                val normMan = getNormalizedManufacturer(raw)
                                normMan == manufacturer
                            }
                        }
                        .distinctBy { it.path }
                        .map { e: GameEntity -> convertToGameItem(e) }
                    }
                } else {
                    entities.distinctBy { it.path }.map { e: GameEntity -> convertToGameItem(e) }
                }
            }
    }
    
    // addFileToMediaCache removed in favor of direct disk resolution

    private var managersLoaded = false
    private val managerMutex = Mutex()

    private suspend fun initializeManagers(context: Context) {
        if (managersLoaded) return
        managerMutex.withLock {
            if (managersLoaded) return@withLock
            com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
            ensureLogosInitialized(context)
            managersLoaded = true
        }
    }

    private var enrichmentJob: Job? = null
    private val enrichmentMutex = Mutex()

    fun triggerBackgroundEnrichment(context: Context) {
        if (enrichmentJob?.isActive == true) return
        
        enrichmentJob = CoroutineScope(Dispatchers.Default).launch {
             enrichmentMutex.withLock {
                val db = GameDatabase.getDatabase(context)
                val dao = db.gameDao()
                // PHOENIX V7.8: Also pick up IDENTIFIED games that are missing their persisted media paths
                val discovered = dao.getByLocalStatus(com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED.name).take(100).toMutableList()
                if (discovered.size < 100) {
                    val allGamesList = dao.getAllGamesList()
                    val missingMedia = allGamesList
                        .filter { e: GameEntity -> e.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED.name && e.imagePath.isEmpty() }
                        .take(100 - discovered.size)
                    discovered.addAll(missingMedia)
                }
                
                if (discovered.isEmpty()) return@withLock
                
                android.util.Log.i("Enrichment", "Starting background enrichment for ${discovered.size} games")
                
                // Identify systems needed
                val distinctDbs = discovered.map { e: GameEntity -> e.dbName }.filter { db: String -> db.isNotEmpty() }.toSet()
                distinctDbs.forEach { dbName: String -> com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, dbName) }
                
                val thumbnailsDir = getThumbnailsDirectory(context)
                // Build media cache removed. Direct disk checks are now used.
                val updatedEntities = mutableListOf<GameEntity>()
                
                for (entity in discovered) {
                    if (!isActive) break
                    
                    val lookupPath = entity.path.replace("\\", "/")
                    val lplItem = PlaylistManager.LplItem(
                        lookupPath, entity.label, entity.corePath, entity.coreName, entity.crc, entity.dbName,
                        entity.lastPlayed, entity.playCount, 
                        (entity.runtimeTotalSeconds / 3600).toInt(),
                        ((entity.runtimeTotalSeconds % 3600) / 60).toInt(),
                        (entity.runtimeTotalSeconds % 60).toInt()
                    )
                    
                    val enriched = createGameItem(context, lplItem, entity.system, thumbnailsDir, entity.corePath, entity.coreName, entity.preferredOverlay, allowNetworkScraping = true)
                    
                    // PERSISTENCE: Accumulate result to save in batch
                    // We update the DB if it was SCRAPED (Remote) or if it's now IDENTIFIED/FAILED (Local)
                    if (enriched.remoteStatus == com.retroplayarch.browser.retroplay.scan.RemoteStatus.SCRAPED || 
                        enriched.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED) {
                        updatedEntities.add(mapItemToEntity(enriched))
                        android.util.Log.v("Enrichment", "Enrichment ready for batch: ${enriched.name} (${enriched.localStatus}/${enriched.remoteStatus})")
                    }
                    delay(50) // Be gentle but faster
                }
                
                if (updatedEntities.isNotEmpty()) {
                    dao.insertGames(updatedEntities)
                    android.util.Log.i("Enrichment", "Saved batch of ${updatedEntities.size} enriched games to DB")
                    // Trigger UI Refresh once per batch
                    refreshUiDataInternal(context)
                }
                
                android.util.Log.i("Enrichment", "Background enrichment batch complete")
             }
        }
    }

    private fun ensureLogosInitialized(context: Context) {
        val targetDir = File(context.filesDir, "logos")
        if (targetDir.exists() && targetDir.listFiles()?.isNotEmpty() == true) return
        
        targetDir.mkdirs()
        try {
            val assetManager = context.assets
            val list = assetManager.list("logos") ?: return
            list.forEach { fileName ->
                if (fileName.endsWith(".png") || fileName.endsWith(".svg")) {
                    assetManager.open("logos/$fileName").use { input ->
                        File(targetDir, fileName).outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("Phoenix", "Failed to copy logos: ${e.message}")
        }
    }

    suspend fun loadAllGames(context: Context, forceRefresh: Boolean = false, target: ScanTarget = ScanTarget.CONSOLES): List<GameItem> {
        syncDatabase(context, target = target, forceRefresh = forceRefresh)
        return _allGamesFlow.value
    }

    suspend fun getGameItemByPath(context: Context, path: String, lightMode: Boolean = false): GameItem? = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val lookupPath = path.replace("\\", "/")
        val entity = dao.getGameByPath(lookupPath)
        
        if (entity != null) {
            val item = convertToGameItem(entity)
            if (lightMode) {
                // PHOENIX: In light mode, we skip heavy media resolution and enrichment
                return@withContext item
            }
            val thumbnailsDir = getThumbnailsDirectory(context)
            // PHOENIX V42: Force media resolution during path lookup, 
            // especially important after downloads to clear ASSET_FALLBACK.
            val resolved = resolveMediaPaths(item, thumbnailsDir, forceRefresh = true)
            return@withContext enrichGames(context, listOf(resolved)).firstOrNull()
        }
        return@withContext null
    }

    suspend fun refreshGameInCache(context: Context, path: String): GameItem? = withContext(Dispatchers.IO) {
        val freshGame = getGameItemByPath(context, path) ?: return@withContext null
        
        // PHOENIX V7.8: Persist the new media paths back to DB immediately 
        // after a manual refresh/scrape/download.
        updateGameMetadata(context, freshGame)
        
        // Update the global flow so any listening UI (Library, Dashboard) sees the update
        val currentList = _allGamesFlow.value.toMutableList()
        val index = currentList.indexOfFirst { it.path == path }
        if (index != -1) {
            currentList[index] = freshGame
            _allGamesFlow.value = currentList
            
            // Sync to internal cache as well
            cachedAllGames = currentList
        }
        
        return@withContext freshGame
    }

    @Deprecated("Use GameRepository", ReplaceWith("getRepo(context).updateGame(mapItemToEntity(game))"))
    suspend fun updateGameMetadata(context: Context, game: GameItem) = withContext(Dispatchers.IO) {
        val updatedGame = game.copy(
            isUserModified = true,
            mediaRefreshTrigger = System.currentTimeMillis()
        )
        getRepo(context).updateGame(mapItemToEntity(updatedGame))
        updateGameInFlow(updatedGame)
    }

    private fun updateGameInFlow(game: GameItem) {
        val currentList = _allGamesFlow.value.toMutableList()
        val index = currentList.indexOfFirst { it.path == game.path }
        if (index != -1) {
            currentList[index] = game
            _allGamesFlow.value = currentList
            cachedAllGames = currentList
        }
    }

    @Deprecated("Use GameRepository", ReplaceWith("getRepo(context).deleteGameByPath(path)"))
    suspend fun deleteGame(context: Context, path: String) = withContext(Dispatchers.IO) {
        getRepo(context).deleteGameByPath(path)
        val currentList = _allGamesFlow.value.toMutableList()
        currentList.removeAll { it.path == path }
        _allGamesFlow.value = currentList
    }

    // ========== LPL Decoupling ==========
    
    suspend fun toggleFavorite(context: Context, gamePath: String): Boolean = withContext(Dispatchers.IO) {
        val gameItem = getGameItemByPath(context, gamePath) ?: return@withContext false
        
        // PHOENIX: Determine current state reliably. 
        // If we are called, we want to FLIP the state.
        val syncManager = getSyncManager(context)
        val result = syncManager.toggleFavorite(gameItem)
        
        // PHOENIX V142: Force-sync the entity flag in DB immediately to avoid Snackbar inversion 
        // if the UI queries the DB before the background sync finishes.
        getRepo(context).updateFavoriteStatus(gamePath, result)
        
        invalidatePlaylistCache("content_favorites")
        refreshUiDataInternal(context)
        result
    }

    suspend fun clearHistory(context: Context, gamePath: String) = withContext(Dispatchers.IO) {
        getSyncManager(context).removeFromHistory(gamePath)
        // PHOENIX: Invalidate virtual caches to ensure immediate UI refresh
        invalidatePlaylistCache("content_history")
        refreshUiDataInternal(context)
    }

    suspend fun repairMetadata(context: Context, gamePath: String) = withContext(Dispatchers.IO) {
        getRepo(context).forceRepairMetadata(gamePath)
        // PHOENIX: Invalidate virtual caches to ensure immediate UI refresh
        invalidatePlaylistCache("content_history")
        invalidatePlaylistCache("content_favorites")
        // Trigger enrichment to pick up the repair immediately if possible
        triggerBackgroundEnrichment(context)
    }
    
    /**
     * Batch sync all favorites from DB to content_favorites.lpl
     * Re-writes entire favorites playlist from DB state
     */
    suspend fun syncFavorites(context: Context) = withContext(Dispatchers.IO) {
        try {
            val database = GameDatabase.getDatabase(context)
            val dao = database.gameDao()
            val favorites = dao.getGamesByPlaylistList("content_favorites")
            
            // Get playlist directory
            val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
            val playlistDir = if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                File(configDirRaw, "builtin")
            } else {
                File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/builtin")
            }
            
            playlistDir.mkdirs()
            val favoritesFile = File(playlistDir, "content_favorites.lpl")
            
            // Create LPL playlist object
            val items = favorites.map { game ->
                PlaylistManager.LplItem(
                    path = game.path,
                    label = game.label,
                    core_path = game.corePath,
                    core_name = game.coreName,
                    crc = game.crc,
                    db_name = game.dbName
                )
            }
            
            val playlist = PlaylistManager.LplPlaylist(
                version = "1.5",
                default_core_path = "",
                default_core_name = "",
                label_display_mode = 0,
                right_thumbnail_mode = 0,
                left_thumbnail_mode = 0,
                sort_mode = 0,
                items = items
            )
            
            // Write to file
            val json = com.google.gson.GsonBuilder()
                .setPrettyPrinting()
                .disableHtmlEscaping()
                .create()
                .toJson(playlist)
            
            favoritesFile.writeText(json)
            PlaylistManager.clearCache()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    /**
     * Export all games from DB to RetroArch-compatible .lpl files.
     * This ensures that games discovered by Phoenix are also visible in standard RetroArch.
     */
    suspend fun syncAllPlaylistsToLpl(context: Context) = withContext(Dispatchers.IO) {
        try {
            val database = GameDatabase.getDatabase(context)
            val dao = database.gameDao()
            val allGames = dao.getAllGamesList()
            
            // Filter out internal/special playlists (Favorites has its own sync, History is managed by RA)
            val exportableGames = allGames.filter { 
                !it.playlistName.startsWith("content_") && 
                it.playlistName != "Favorites" && 
                it.playlistName != "History"
            }
            
            val grouping = exportableGames.groupBy { it.playlistName }
            
            val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
            val playlistDir = if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                File(configDirRaw)
            } else {
                File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists")
            }
            playlistDir.mkdirs()

            grouping.forEach { (name, games) ->
                if (name.isEmpty()) return@forEach
                val lplFile = File(playlistDir, "$name.lpl")
                val items = games.map { game ->
                    var itemCorePath = game.corePath
                    var itemCoreName = game.coreName
                    
                    // PHOENIX: Inject recommended core if missing in DB
                    if (itemCorePath.isEmpty() || itemCorePath.equals("DETECT", ignoreCase = true) || itemCorePath.equals("NULL", ignoreCase = true)) {
                        val systemForCore = game.playlistName.ifEmpty { game.system ?: "" }
                        val recommendedId = com.retroplayarch.browser.retroplay.CoreMapping.getRecommendedCore(systemForCore)
                        
                        if (recommendedId != null) {
                            val absolute = com.retroplayarch.browser.retroplay.CoreDownloader.findCorePath(context, recommendedId)
                            if (absolute != null) {
                                itemCorePath = absolute
                                itemCoreName = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(recommendedId)
                            }
                            // Otherwise, stay as is (DETECT/Empty) to avoid breaking RA auto-detection
                        }
                    }

                    PlaylistManager.LplItem(
                        path = game.path,
                        label = game.label,
                        core_path = itemCorePath,
                        core_name = itemCoreName,
                        crc = game.crc,
                        db_name = game.dbName
                    )
                }
                
                val playlist = PlaylistManager.LplPlaylist(
                    version = "1.5",
                    default_core_path = games.firstOrNull { it.corePath.isNotEmpty() }?.corePath ?: "",
                    default_core_name = games.firstOrNull { it.coreName.isNotEmpty() }?.coreName ?: "",
                    label_display_mode = 0,
                    right_thumbnail_mode = 0,
                    left_thumbnail_mode = 0,
                    sort_mode = 0,
                    items = items
                )
                
                val json = com.google.gson.GsonBuilder()
                    .setPrettyPrinting()
                    .disableHtmlEscaping()
                    .create()
                    .toJson(playlist)
                
                lplFile.writeText(json)
            }
            android.util.Log.i("GameDataManager", "Exported ${grouping.size} LPL playlists to disk")
            PlaylistManager.clearCache()
        } catch (e: Exception) {
            android.util.Log.e("GameDataManager", "Failed to sync playlists to LPL", e)
        }
    }

    // ========== End LPL Decoupling ==========

    suspend fun ensureInitialized(context: Context) = withContext(Dispatchers.IO) {
        if (pathToSystemMap.isNotEmpty()) return@withContext
        
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val allEntities = dao.getAllGamesList()
        
        allEntities.forEach { entity ->
            if (!entity.playlistName.startsWith("content_")) {
                val normPath = entity.path.replace("\\", "/").lowercase()
                pathToSystemMap[normPath] = Pair(entity.system, entity.label)
            }
        }
    }

    enum class ScanTarget { ALL, CONSOLES, ARCADES }

    suspend fun syncDatabase(
        context: Context, 
        target: ScanTarget = ScanTarget.ALL,
        forceRefresh: Boolean = false,
        specificPlaylist: String? = null,
        onProgress: ((String) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            initializeManagers(context)
            ensureInitialized(context) 
            
            // PHOENIX V142: Global Synchronization
            // If forceRefresh is TRUE (Full Scan), we MUST clear the memory cache 
            // to ensure new ROM info or media links appear everywhere.
            if (forceRefresh) {
                clearCache()
                missingGamesQueue.clear()
                _missingGamesFlow.value = emptyList()
            }
            
            val database = GameDatabase.getDatabase(context)
            val dao = database.gameDao()
            
            val playlists = PlaylistManager.loadPlaylists(context)
            val thumbnailsDir = getThumbnailsDirectory(context)
            // Filter playlists based on ScanTarget AND specificPlaylist
            val playlistsToScan = playlists.filter { playlist ->
                if (specificPlaylist != null) {
                    return@filter playlist.name.equals(specificPlaylist, ignoreCase = true)
                }

                val isArcade = playlist.name.contains("MAME", ignoreCase = true) || 
                             playlist.name.contains("FBNeo", ignoreCase = true) || 
                             playlist.name.contains("FinalBurn", ignoreCase = true) ||
                             playlist.name.contains("Arcade", ignoreCase = true) ||
                             playlist.name.contains("CPS", ignoreCase = true) ||
                             playlist.name.contains("PGM", ignoreCase = true)

                when (target) {
                    ScanTarget.ALL -> !playlist.name.startsWith("content_") && playlist.name != "Favorites" && playlist.name != "History"
                    ScanTarget.CONSOLES -> !isArcade && !playlist.name.startsWith("content_") && playlist.name != "Favorites" && playlist.name != "History"
                    ScanTarget.ARCADES -> isArcade && !playlist.name.startsWith("content_") && playlist.name != "Favorites" && playlist.name != "History"
                }
            }

            var needsUiRefresh = false
            val concurrencySemaphore = Semaphore(8)

            playlistsToScan.forEach { playlist ->
                val syncInfo = database.playlistSyncDao().getSyncInfo(playlist.name)
                val file = File(playlist.filePath)
                val currentHash = calculateFileHash(file)

                if (forceRefresh || syncInfo == null || syncInfo.contentHash != currentHash) {
                    onProgress?.invoke("Synchro : ${playlist.name}...")
                    val existingGames = dao.getGamesByPlaylistList(playlist.name).associateBy { it.path }
                    
                    // PHOENIX: Bulk warming for high-performance sync
                    val dbName = playlist.name.removeSuffix(".lpl").removeSuffix(".rdb")
                    com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, dbName)
                    val labelsToWarm = playlist.items.map { it.label }.distinct()
                    com.retroplayarch.browser.retroplay.db.RDBManager.getMetadataBulk(context, dbName, labelsToWarm)

                    val games: List<GameItem> = coroutineScope {
                        playlist.items.map { item ->
                            async(Dispatchers.Default) {
                                concurrencySemaphore.acquire()
                                try {
                                    val cleanPath = (if (item.path.contains("#")) item.path.substringBefore("#") else item.path).trim().replace("\r", "").replace("\n", "")
                                    val existing = existingGames[cleanPath]
                                    if (existing != null && existing.isUserModified) {
                                        convertToGameItem(existing)
                                    } else {
                                        createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name, existing?.preferredOverlay)
                                    }
                                } catch (e: Exception) {
                                    android.util.Log.e("GameDataManager", "SYNC ERROR on ${item.label}", e)
                                    // Non-fatal fallback
                                    GameItem(
                                        name = PhoenixScannerUtils.cleanFilename(item.label),
                                        label = item.label,
                                        description = "",
                                        path = item.path,
                                        system = playlist.name,
                                        playlistName = playlist.name,
                                        corePath = item.core_path.ifEmpty { playlist.default_core_path },
                                        coreName = item.core_name.ifEmpty { playlist.default_core_name },
                                        localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED
                                    )
                                } finally {
                                    concurrencySemaphore.release()
                                }
                            }
                        }.awaitAll()
                    }

                    val newPaths = games.map { it.path }.toSet()
                    val pathsToDelete = existingGames.keys - newPaths
                    if (pathsToDelete.isNotEmpty()) {
                        android.util.Log.d("GameDataManager", "Sync [${playlist.name}]: Deleting ${pathsToDelete.size} orphaned games")
                        dao.deleteGamesByPaths(pathsToDelete.toList())
                    }

                    val entities = games.map { mapItemToEntity(it) }
                    android.util.Log.v("GameDataManager", "Sync [${playlist.name}]: Inserting ${entities.size} games")
                    dao.insertGames(entities)
                    dao.insertPlaylist(PlaylistEntity(playlist.name, System.currentTimeMillis()))
                    // Update Sync Info
            database.playlistSyncDao().updateSyncInfo(com.retroplayarch.browser.retroplay.db.PlaylistSync(playlist.name, System.currentTimeMillis(), currentHash))
                    needsUiRefresh = true
                }
            }

            if (forceRefresh || needsUiRefresh || _allGamesFlow.value.isEmpty()) {
                refreshUiDataInternal(context)
            }
            
            // Report Generation
            // 5. Cleanup RDB Memory after heavy sync
            com.retroplayarch.browser.retroplay.db.RDBManager.unloadAll()
            
            // 6. Force Reclassification to ensure new categories (systemCategory) are applied to existing games
            reclassifyGames(context)

            // 7. Trigger Background Enrichment for DISCOVERED games
            triggerBackgroundEnrichment(context)

            if (needsUiRefresh) {
                val gamesCount = dao.getAllGamesList().size
                
                val message = when (target) {
                    ScanTarget.ARCADES -> "Librairie Arcade synchronisée ($gamesCount jeux)"
                    ScanTarget.CONSOLES -> "Librairie Console synchronisée ($gamesCount jeux)"
                    ScanTarget.ALL -> "Librairie Phoenix synchronisée ($gamesCount jeux)"
                }
                android.util.Log.i("Phoenix", message)
            }
        }
    }

    private suspend fun enrichGames(context: Context, games: List<GameItem>): List<GameItem> = withContext(Dispatchers.Default) {
        // 1. Resolve effective systems for each game
        val pathToSystemMap = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>() 
        val subPlaylistGames = games.filter { game ->
            val sysInfo = PlaylistManager.identifySystemFromPath(game.path)
            if (sysInfo != null) {
                // PHOENIX: Restore stable mapping. 
                // First part: System Name (MAME / FBNeo). 
                // Second part: Original Game Label (NOT the system name!).
                pathToSystemMap[game.path.replace("\\", "/").lowercase()] = Pair(sysInfo.name, game.label)
                true
            } else { false }
        }
        
        if (subPlaylistGames.isEmpty()) return@withContext games
        
        // 2. Batch fetch needed entities from DB in one go
        val pathsToLookup = subPlaylistGames.map { it.path.replace("\\", "/").lowercase() }
        val db = GameDatabase.getDatabase(context)
        val entitiesMap = db.gameDao().getGamesByPaths(pathsToLookup).associateBy { it.path.replace("\\", "/").lowercase() }
        val thumbnailsDir = getThumbnailsDirectory(context)
        
        val enrichmentSemaphore = Semaphore(12) // Limit concurrent enrichment
        val enrichedResults = coroutineScope {
            subPlaylistGames.map { game ->
                val lookupPath = game.path.replace("\\", "/").lowercase()
                val mapping = pathToSystemMap[lookupPath]
                
                if (mapping != null && (game.playlistName.startsWith("content_") || game.playlistName == "Favorites" || game.playlistName == "History")) {
                    val (realSystem, realLabel) = mapping
                    val cached = entitiesMap[lookupPath]
                    
                    // CHECK IF ALREADY ENRICHED: Skip full re-creation if DB has complete metadata AND media paths
                    val isComplete = cached != null && cached.releaseyear > 0 && 
                                   cached.developer.isNotEmpty() && cached.genre.isNotEmpty() &&
                                   cached.imagePath.isNotEmpty()
                                   
                    val needsEnrich = game.system == "Favorites" || game.system == "History" || 
                                    game.system.startsWith("content_") || game.label != realLabel || !isComplete
                    
                    if (needsEnrich) {
                        async {
                            enrichmentSemaphore.withPermit {
                                createGameItem(
                                    context = context,
                                    item = com.retroplayarch.browser.retroplay.PlaylistManager.LplItem(game.path, realLabel, game.corePath, game.coreName, game.crc, game.dbName),
                                    playlistName = realSystem,
                                    thumbnailsDir = thumbnailsDir,
                                    defaultCorePath = game.corePath,
                                    defaultCoreName = game.coreName,
                                    existingPreferredOverlay = game.preferredOverlay,
                                    cachedEntity = cached
                                )
                            }
                        }
                    } else { null }
                } else { null }
            }.filterNotNull().awaitAll()
        }

        val enrichmentMap = enrichedResults.associateBy { it.path }
        games.map { enrichmentMap[it.path] ?: it }
    }

    suspend fun loadGamesByPlaylist(context: Context, playlistName: String): List<GameItem> {
        val mutex = playlistMutexMap.getOrPut(playlistName) { Mutex() }
        return mutex.withLock {
            if (playlistCache.containsKey(playlistName)) {
                return@withLock playlistCache[playlistName]!!
            }
            loadGamesByPlaylistInternal(context, playlistName)
        }
    }

    private suspend fun loadGamesByPlaylistInternal(context: Context, playlistName: String): List<GameItem> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        initializeManagers(context)
        
        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        val syncDao = database.playlistSyncDao()

        val playlist = PlaylistManager.loadPlaylist(context, playlistName)
        
        if (playlist == null) {
            val directDbGames = gameDao.getGamesByPlaylistList(playlistName)
            val items = directDbGames.map { convertToGameItem(it) }
            val finalItems = enrichGames(context, items)
            playlistCache[playlistName] = finalItems
            return@withContext finalItems
        }
        
        val lplFile = File(playlist.filePath)
        val syncInfo = syncDao.getSyncInfo(playlistName)
        val currentHash = calculateFileHash(lplFile)
        val dbGames = gameDao.getGamesByPlaylistList(playlistName)

        // PHOENIX: Direct Cache Match (Skips hashing/sync entireley)
        if (dbGames.isNotEmpty() && syncInfo?.contentHash == currentHash && currentHash != "") {
            val items = dbGames.map { convertToGameItem(it) }
            playlistCache[playlistName] = items
            return@withContext items
        }

        // PHOENIX V142: FAST PATH for Special Playlists (History / Favorites)
        // These files change constantly. We bypass full hashing/enrichment and 
        // fallback to specialized bulk-merge logic.
        val isSpecial = playlistName == "content_history" || playlistName == "content_favorites" || 
                        playlistName == "History" || playlistName == "Favorites"

        val finalItems = if (isSpecial) {
             loadSpecialPlaylistFastPath(context, playlist, dbGames)
        } else {
            val thumbnailsDir = getThumbnailsDirectory(context)
            val lplItems = playlist.items
            val enrichmentSemaphore = Semaphore(8) 
            val freshItems = coroutineScope {
                lplItems.map { item ->
                    async(Dispatchers.Default) {
                        enrichmentSemaphore.withPermit {
                            try {
                                createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
                            } catch (e: Exception) {
                                GameItem(
                                    name = PhoenixScannerUtils.cleanFilename(item.label),
                                    label = item.label, 
                                    description = "",
                                    path = item.path, 
                                    system = playlistName, 
                                    playlistName = playlistName,
                                    corePath = item.core_path.ifEmpty { playlist.default_core_path },
                                    localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
            enrichGames(context, freshItems)
        }
        
        val finalEntities = finalItems.map { mapItemToEntity(it) }
        val existingByPath = dbGames.associateBy { it.path }
        val mergedEntities = finalEntities.map { newEntity ->
            val existing = existingByPath[newEntity.path]
            if (existing != null) {
                // PHOENIX: Identity Protection (Anti-Hijack)
                val isSpecialScan = playlistName == "content_history" || playlistName == "content_favorites" || 
                                   playlistName == "History" || playlistName == "Favorites" || 
                                   playlistName.contains("Recent", ignoreCase = true)

                newEntity.copy(
                    label = if (isSpecialScan && existing.label.isNotEmpty()) existing.label else newEntity.label,
                    playlistName = if (isSpecialScan) existing.playlistName else newEntity.playlistName,
                    systemCategory = if (isSpecialScan) existing.systemCategory else newEntity.systemCategory,
                    mediaBaseName = existing.mediaBaseName ?: newEntity.mediaBaseName,
                    mediaSystemRel = existing.mediaSystemRel ?: newEntity.mediaSystemRel,
                    discoveredAt = if (existing.discoveredAt > 0) existing.discoveredAt else newEntity.discoveredAt,
                    enrichedAt = if (existing.enrichedAt > 0) existing.enrichedAt else newEntity.enrichedAt,
                    lastPlayed = if (newEntity.lastPlayed.isEmpty() || newEntity.lastPlayed == "1970-01-01 00:00:00") existing.lastPlayed else newEntity.lastPlayed,
                    isFavorite = if (playlistName == "content_favorites" || playlistName == "Favorites") true else existing.isFavorite
                )
            } else newEntity
        }
        
        database.withTransaction {
            gameDao.deleteGamesByPlaylist(playlistName)
            gameDao.insertGames(mergedEntities)
            syncDao.updateSyncInfo(com.retroplayarch.browser.retroplay.db.PlaylistSync(playlistName, System.currentTimeMillis(), currentHash))
        }
        
        playlistCache[playlistName] = finalItems
        val duration = System.currentTimeMillis() - startTime
        android.util.Log.i("Performance", "loadGamesByPlaylist [$playlistName] took ${duration}ms")
        finalItems
    }

    /**
     * PHOENIX V142: SPECIAL PLAYLIST FAST PATH
     * Optimized for History and Favorites which are essentially views into the main library.
     * We favor bulk DB lookups over individual enrichment scans.
     */
    private suspend fun loadSpecialPlaylistFastPath(
        context: Context, 
        playlist: PlaylistManager.LplPlaylist, 
        existingSpecialEntities: List<GameEntity>
    ): List<GameItem> = withContext(Dispatchers.IO) {
        val dao = GameDatabase.getDatabase(context).gameDao()
        
        // 1. Bulk Lookup: Fetch all games in history/favorites from the GLOBAL library in one query
        val paths = playlist.items.map { it.path }
        // We look for these games anywhere in the DB (likely in their original system playlists or via other scans)
        val globalEntities = dao.getGamesByPaths(paths).associateBy { it.path }
        
        // 2. Map and Merge
        playlist.items.map { lplItem ->
            // Priority 1: Use Global Enriched Metadata (if game exists in library)
            // Priority 2: Use Special Playlist's own existing entity (if already in History/Favorites)
            // Priority 3: Shell Item (if game is unknown to Phoenix)
            val globalBase = globalEntities[lplItem.path]
            val specialOld = existingSpecialEntities.find { it.path == lplItem.path }
            
            val baseItem = if (globalBase != null) {
                convertToGameItem(globalBase)
            } else if (specialOld != null) {
                convertToGameItem(specialOld)
            } else {
                // Unknown game: Minimal creation (no heavy RDB/OpenVGDB parsing here)
                GameItem(
                    name = PhoenixScannerUtils.cleanFilename(lplItem.label),
                    label = lplItem.label,
                    description = "",
                    path = lplItem.path,
                    system = playlist.name,
                    playlistName = playlist.name,
                    corePath = lplItem.core_path.ifEmpty { playlist.default_core_path },
                    coreName = lplItem.core_name.ifEmpty { playlist.default_core_name },
                    localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED
                )
            }
            
            // 3. Inject Volatile LPL data (The actual history/favorites specific data)
            baseItem.copy(
                playlistName = playlist.name, // Ensure it's marked for THIS playlist
                lastPlayed = lplItem.last_played ?: baseItem.lastPlayed,
                playCount = lplItem.play_count ?: baseItem.playCount,
                runtimeTotalSeconds = (lplItem.runtime_hours ?: 0).toLong() * 3600 + 
                                     (lplItem.runtime_minutes ?: 0).toLong() * 60 + 
                                     (lplItem.runtime_seconds ?: 0).toLong(),
                isFavorite = playlist.name == "content_favorites" || playlist.name == "Favorites" || baseItem.isFavorite
            )
        }
    }


    /**
     * PHOENIX V142: DATABASE-FIRST Dashboard History.
     * We no longer wait for RetroArch to write content_history.lpl.
     * We query our own 'games' table sorted by lastPlayed.
     */
    suspend fun loadContinuePlaying(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        val dao = GameDatabase.getDatabase(context).gameDao()
        
        // 1. Fetch from DB first (Source of Truth for Phoenix)
        val categories = listOf("CONSOLE", "ARCADE_MAME", "ARCADE_FBNEO", "ARCADE_HACKS")
        val dbRecent = dao.getRecentByCategories(categories)
        
        val historyGames = if (dbRecent.isNotEmpty()) {
            dbRecent.map { convertToGameItem(it) }
        } else {
            // Fallback to LPL only if DB is totally empty (first run or migration)
            loadGamesByPlaylist(context, "content_history")
        }

        val topRecent = historyGames.filter { it.lastPlayed.isNotEmpty() }.distinctBy { it.path }.take(30)
        
        // PHOENIX V142: Parallel Save Scanning
        coroutineScope {
            topRecent.map { game ->
                async {
                    val savesPair = SaveHelper.scanGameSaves(context, game.path, game.corePath)
                    val latestState = savesPair.first.states.firstOrNull()
                    
                    // Resolve media if missing (Crucial for Dashboard visibility)
                    val thumbnailsDir = getThumbnailsDirectory(context)
                    val resolved = if (game.imagePath.isEmpty() || game.imagePath == ASSET_FALLBACK) {
                        resolveMediaPaths(game, thumbnailsDir)
                    } else game

                    resolved.copy(
                        hasSaveState = savesPair.first.states.isNotEmpty() || savesPair.first.saves.isNotEmpty(),
                        saveStateThumbnailPath = latestState?.screenshotPath,
                        lastStatePath = latestState?.file?.absolutePath
                    )
                }
            }.awaitAll()
        }
    }


    fun getLastPlayedHeroGame(context: Context): Flow<GameItem?> {
        val database = GameDatabase.getDatabase(context)
        val thumbnailsDir = getThumbnailsDirectory(context)
        
        return database.gameDao().getLastPlayedGame().map { entity: com.retroplayarch.browser.retroplay.db.GameEntity? ->
            entity?.let {
                val item = convertToGameItem(it)
                // PHOENIX V142: Immediate media resolution for HERO
                if (item.imagePath.isEmpty() || item.imagePath == ASSET_FALLBACK) {
                    resolveMediaPaths(item, thumbnailsDir, forceRefresh = true)
                } else {
                    item
                }
            }
        }
    }

    suspend fun loadFastSystems(context: Context): List<SystemItem> = withContext(Dispatchers.IO) {
        val database = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        // PHOENIX: BATCH LOAD everything in O(1) or O(log N) instead of O(N) SQL loops.
        // 0A. Load Dynamic Configurations (Logos, visibility, etc.)
        val configs = gameDao.getAllSystemConfigs().firstOrNull()?.associateBy { it.systemName } ?: emptyMap()
        // 0B. BATCH COUNT all games across all playlists in ONE single SQL operation.
        val countsMap = gameDao.getPlaylistCounts().associate { it.playlistName to it.count }
        
        // LPL Decoupling: Load playlist names from BOTH files and Database
        // PHOENIX V100: We should only scan the disk if the DB is empty or during a full scan.
        // For Dashboard, the DB is our authoritative source of "known" playlists.
        val dbPlaylists = gameDao.getDistinctPlaylists()
        val filePlaylists = PlaylistManager.loadPlaylistNames(context) 
        val playlistNames = (filePlaylists + dbPlaylists).distinct()
        
        val result = mutableListOf<SystemItem>()

        // 1. CONSOLES HEADER
        result.add(SystemItem(
            name = "Consoles", 
            type = com.retroplayarch.browser.retroplay.ui.common.SystemType.HEADER,
            logo = resolveConsoleLogo(context, configs["Consoles"]?.customLogoPath, "Consoles")
        ))

        // Navigation / Specials
        result.add(SystemItem("Favorites", "favorites", resolveConsoleLogo(context, configs["Favorites"]?.customLogoPath, "Favorites")))
        result.add(SystemItem("History", "history", resolveConsoleLogo(context, configs["History"]?.customLogoPath, "History")))

        // Console Playlists
        val consolePlaylists = playlistNames.filter { 
            !it.contains("MAME", ignoreCase = true) && 
            !it.contains("FinalBurn", ignoreCase = true) && 
            !it.contains("FBNeo", ignoreCase = true) &&
            !it.contains("Classics", ignoreCase = true) &&
            !it.contains("CPS", ignoreCase = true) &&
            !it.equals("PGM", ignoreCase = true) &&
            !it.equals("Psikyo", ignoreCase = true) &&
            !it.startsWith("content_")
        }.sorted()
        
        consolePlaylists.forEach { name ->
            val count = countsMap[name] ?: 0
            result.add(SystemItem(
                name = name, 
                logo = resolveConsoleLogo(context, configs[name]?.customLogoPath, name), 
                gameCount = count
            ))
        }

        // Helper for Arcade Grouping
        suspend fun processArcadeSection(headerName: String, primaryPlaylist: String, subPlaylists: List<String>, logoName: String, categoryPrefix: String) {
            result.add(SystemItem(
                name = headerName, 
                type = com.retroplayarch.browser.retroplay.ui.common.SystemType.HEADER,
                logo = resolveConsoleLogo(context, configs[headerName]?.customLogoPath, logoName),
                isArcade = true
            ))
            
            val sectionItems = mutableListOf<SystemItem>()
            var othersCount = 0
            val dynamicCounts = mutableMapOf<String, Int>()

            // PHOENIX: In-Memory Cache protection against massive IO / CPU loops on return
            arcadeCacheMutex.withLock {
                val cacheKey = headerName + "_" + categoryPrefix
                val now = System.currentTimeMillis()
                val USE_CACHE_TTL = 900_000L // 15 minutes
                
                val cached = arcadeCountsCache[cacheKey]
                val cachedOthers = arcadeOthersCache[cacheKey]
                
                if (cached != null && cachedOthers != null && (now - lastArcadeCacheTime) < USE_CACHE_TTL) {
                    dynamicCounts.putAll(cached)
                    othersCount = cachedOthers
                } else {
                    // FALLBACK: Heavy computation (Once per 15 mins or after manual sync)
                    subPlaylists.forEach { playlist ->
                        val count = countsMap[playlist] ?: 0
                        if (count > 0) {
                            val cleanName = playlist
                                .replace("FBNeo - ", "")
                                .replace(" - Arcade Games", "")
                                .replace("Capcom ", "") // Normalize to "CPS-1" etc.
                                .replace("SNK ", "")
                                .trim()
                            
                            // Remap some sub-playlists to match my resolver board names
                            val targetName = when (cleanName) {
                                "CPS1" -> "Capcom CPS-1"
                                "CPS2" -> "Capcom CPS-2"
                                "CPS3" -> "Capcom CPS-3"
                                "NeoGeo" -> "SNK Neo-Geo MVS"
                                "PGM" -> "IGS PGM"
                                else -> cleanName
                            }
                            dynamicCounts[targetName] = (dynamicCounts[targetName] ?: 0) + count
                        }
                    }
                    
                    val allGames = gameDao.getAllGamesByCategory(primaryPlaylist, categoryPrefix)
                    allGames.forEach { game ->
                        if (subPlaylists.contains(game.playlistName)) return@forEach
                        val romName = game.path.replace("\\", "/").substringAfterLast("/").substringBefore(".")
                        val rawMan = if (game.developer.isNotEmpty()) game.developer else game.publisher
                        val board = ArcadeHardwareResolver.resolve(romName, rawMan, game.name, game.genre)
                        if (board != null) {
                            dynamicCounts[board] = (dynamicCounts[board] ?: 0) + 1
                        } else {
                            val normName = if (rawMan.isNotEmpty()) getNormalizedManufacturer(rawMan) else ""
                            if (normName.isNotEmpty()) {
                                dynamicCounts[normName] = (dynamicCounts[normName] ?: 0) + 1
                            } else {
                                othersCount++
                            }
                        }
                    }
                    
                    // Update Cache
                    arcadeCountsCache[cacheKey] = dynamicCounts
                    arcadeOthersCache[cacheKey] = othersCount
                    lastArcadeCacheTime = now
                }
            }
            
            // C. Build Section Items with Threshold Logic
            val MAJOR_BRANDS = com.retroplayarch.browser.retroplay.repository.GameRepository.MAJOR_BRANDS
            val ARCADE_THRESHOLD = com.retroplayarch.browser.retroplay.repository.GameRepository.ARCADE_THRESHOLD

            // PHOENIX V43: Ensure MAJOR_BRANDS (like Nintendo Arcade) are prioritized
            dynamicCounts.forEach { (name, count) ->
                if (count > 0 && (name in MAJOR_BRANDS || count >= ARCADE_THRESHOLD)) {
                    val isBoard = ArcadeHardwareResolver.isBoard(name)
                    sectionItems.add(SystemItem(
                        name = name,
                        logo = resolveConsoleLogo(context, configs[name]?.customLogoPath, name),
                        parentSystem = headerName, 
                        filterValue = name, 
                        gameCount = count,
                        isArcade = true,
                        isBoard = isBoard
                    ))
                } else if (count > 0) {
                    othersCount += count
                }
            }
            
            if (othersCount > 0) {
                sectionItems.add(SystemItem(
                    name = "Divers / Autres",
                    logoHint = "unknown",
                    logo = resolveConsoleLogo(context, configs["Divers / Autres"]?.customLogoPath, "unknown"),
                    parentSystem = headerName, 
                    filterValue = "OTHERS_GROUPED", 
                    gameCount = othersCount,
                    isArcade = true,
                    isBoard = false
                ))
            }
            
            // Sort Alphabetically
            result.addAll(sectionItems.sortedBy { it.name.lowercase() })
        }

        // 2. MAME SECTION
        val mamePrimary = playlistNames.find { it == "MAME" } ?: 
                        playlistNames.find { it.equals("MAME Arcade", ignoreCase = true) } ?:
                        playlistNames.find { it.contains("MAME", ignoreCase = true) }
        
        if (mamePrimary != null) {
            val mameSubs = playlistNames.filter { 
                it != mamePrimary && it.contains("MAME", ignoreCase = true) && !it.equals("MAME", ignoreCase = true)
            }
            processArcadeSection("MAME Arcade", mamePrimary, mameSubs, "MAME", "ARCADE_MAME")
        }

        // 3. FBNEO SECTION
        val fbneoPrimary = playlistNames.find { it == "FBNeo - Arcade Games" } ?: 
                         playlistNames.find { it.equals("FBNeo Arcade", ignoreCase = true) } ?:
                         playlistNames.find { it.contains("FBNeo", ignoreCase = true) || it.contains("FinalBurn", ignoreCase = true) }
        
        if (fbneoPrimary != null) {
            val fbneoSubs = playlistNames.filter { 
                it != fbneoPrimary && (it.contains("CPS") || it.equals("PGM", ignoreCase = true) || it.equals("Psikyo", ignoreCase = true)) 
            }
            processArcadeSection("FBNeo Arcade", fbneoPrimary, fbneoSubs, "FBNeo", "ARCADE_FBNEO")
        }

        // 4. HACKS & PROTOS SECTION
        val summaries = gameDao.getSystemSummary().first()
        val hackSummaries = summaries.filter { it.systemCategory == "ARCADE_HACKS" }
        if (hackSummaries.isNotEmpty()) {
            val hackCount = hackSummaries.sumOf { it.count }
            result.add(SystemItem(
                name = "Arcade Hacks & Prototypes", 
                type = com.retroplayarch.browser.retroplay.ui.common.SystemType.HEADER,
                logo = resolveConsoleLogo(context, configs["Arcade Hacks & Prototypes"]?.customLogoPath, "hacks"),
                isArcade = true
            ))
            result.add(SystemItem(
                name = "Arcade Hacks",
                logo = resolveConsoleLogo(context, configs["Arcade Hacks"]?.customLogoPath, "hacks"),
                parentSystem = "Arcade Hacks & Prototypes",
                gameCount = hackCount,
                isArcade = true
            ))
        }

        result
    }

    suspend fun extractSystems(context: Context, games: List<GameItem>): List<SystemItem> = withContext(Dispatchers.Default) {
        games.groupBy { it.system }.map { (systemName, systemGames) ->
            val firstGame = systemGames.firstOrNull()
            val logoHint = if (firstGame != null) File(firstGame.path).parentFile?.name else null
            val logo = resolveConsoleLogo(context, logoHint, systemName)
            SystemItem(name = systemName, logoHint = logoHint, logo = logo)
        }.sortedBy { it.name }
    }

    suspend fun resolveConsoleLogo(context: Context, logoHint: String?, systemName: String): Any? = withContext(Dispatchers.IO) {
        val cacheKey = "${logoHint ?: ""}_$systemName"
        logoCache[cacheKey]?.let { return@withContext it }

        // 1. Try Custom Logo Path (if passed from SystemConfig)
        if (!logoHint.isNullOrEmpty() && logoHint.startsWith("/")) {
            val f = File(logoHint)
            if (f.exists()) {
                logoCache[cacheKey] = f
                return@withContext f
            }
        }

        // 0. PHOENIX: Generate universal candidate names once
        val candidates = mutableListOf<String>()
        // Priority 1: Exact system name (e.g. "Nintendo - Super Nintendo Entertainment System")
        candidates.add(systemName)
        // Priority 2: Strip " - " separator → "Nintendo Super Nintendo Entertainment System"
        val nameWithoutSeparator = systemName.replace(" - ", " ")
        candidates.add(nameWithoutSeparator)
        candidates.add(nameWithoutSeparator.lowercase())
        // Priority 3: Part after " - " → "Super Nintendo Entertainment System" (handles double-manufacturer cases)
        if (systemName.contains(" - ")) {
            val afterSeparator = systemName.substringAfter(" - ")
            candidates.add(afterSeparator)
            candidates.add(afterSeparator.lowercase())
        }

        // Priority 4: Hint (if it's a relative name, not a path)
        if (!logoHint.isNullOrEmpty() && !logoHint.startsWith("/")) {
            candidates.add(logoHint)
            candidates.add(logoHint.lowercase())
        }

        // Priority 5: Fully sanitized short name (e.g. "gameboyadvance") — legacy fallback
        val sanitized = systemName.lowercase().replace(Regex("nintendo - |sega - |sony - |nec - |bandai - |snk - |entertainment system|portable|professional|system|color|pocket| |-"), "")
        if (sanitized.isNotEmpty()) {
            candidates.add(sanitized)
            if (sanitized == "gameboy") candidates.add("gb")
            if (sanitized == "gameboyadvance") candidates.add("gba")
            if (sanitized == "gameboycolor") candidates.add("gbc")
            if (sanitized == "supernintendo") candidates.add("snes")
            if (sanitized == "nintendoentertainmentsystem") candidates.add("nes")
            if (sanitized.contains("megadrive") || sanitized.contains("genesis")) candidates.add("genesis")
        }

        val finalCandidates = candidates.distinct().filter { it.isNotEmpty() }

        // 2. Try Internal Logos (New logos set)
        val internalDir = File(context.filesDir, "logos")
        if (internalDir.exists()) {
            for (name in finalCandidates) {
                for (ext in listOf(".svg", ".png")) {
                    val f = File(internalDir, "$name$ext")
                    if (f.exists()) {
                        logoCache[cacheKey] = f
                        return@withContext f
                    }
                }
            }
        }

        // 2. Try External UserLogos (User Custom)
        val externalDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/UserLogos")
        if (externalDir.exists()) {
            for (name in finalCandidates) {
                for (ext in listOf(".svg", ".png")) {
                    val f = File(externalDir, "$name$ext")
                    if (f.exists()) {
                        logoCache[cacheKey] = f
                        return@withContext f
                    }
                }
            }
        }
        
        // 3. Dynamic Fallback
        val bitmap = generateDynamicLogo(systemName)
        logoCache[cacheKey] = bitmap
        bitmap
    }

    private fun generateDynamicLogo(systemName: String): android.graphics.Bitmap {
        val shortName = systemName.replace(Regex("Nintendo - |Sony - |Sega - |Atari - "), "").replace("Entertainment System", "ES").take(15)
        val bitmap = android.graphics.Bitmap.createBitmap(300, 100, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF212121.toInt()
        val rect = android.graphics.RectF(4f, 4f, 296f, 96f)
        canvas.drawRoundRect(rect, 12f, 12f, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = 0x88FFFFFF.toInt()
        canvas.drawRoundRect(rect, 12f, 12f, paint)
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = android.graphics.Color.WHITE
        paint.textSize = 32f
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        canvas.drawText(shortName.uppercase(), 150f, 50f - (paint.descent() + paint.ascent()) / 2, paint)
        return bitmap
    }

    private fun detectSystemFromPath(path: String): String? {
        return PlaylistManager.identifySystemFromPath(path)?.name
    }

    fun getThumbnailsDirectory(context: Context): String {
        cachedThumbnailsDir?.let { return it }
        
        var path = ""
        
        // 1. Try Config Location
        try {
            val configPath = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(context)
            if (configPath != null) {
                val configFile = com.retroplayarch.browser.preferences.util.ConfigFile(configPath)
                var thumbnailsDir = configFile.getString("thumbnails_directory")
                if (!thumbnailsDir.isNullOrEmpty() && thumbnailsDir != "default") {
                    // PHOENIX: Handle Home (~) and Relative (./) paths
                    val storageRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
                    thumbnailsDir = thumbnailsDir.replace("~", storageRoot)
                    
                    var dir = File(thumbnailsDir)
                    if (!dir.isAbsolute) {
                        val configDir = File(configPath).parentFile
                        dir = File(configDir, thumbnailsDir)
                    }

                    if (dir.exists() && dir.isDirectory) {
                        path = dir.absolutePath
                        android.util.Log.i("Phoenix", "Resolved Thumbnails Dir from Config: '$path'")
                    } else {
                        android.util.Log.w("Phoenix", "Config thumbnails_directory '$thumbnailsDir' does not exist or is not a directory.")
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("GameDataManager", "Failed to resolve thumbnails_directory from config", e)
        }

        // 2. Fallbacks if config didn't work
        if (path.isEmpty()) {
            val root = android.os.Environment.getExternalStorageDirectory()
            val candidates = listOf(
                File(root, "retroplayarch/thumbnails"),
                File(root, "RetroArch/thumbnails"),
                File(root, "thumbnails")
            )

            // PHOENIX: Prefer directories that ARE NOT EMPTY
            val found = candidates.find { candidate ->
                if (candidate.exists() && candidate.isDirectory) {
                    val subDirs = candidate.list()
                    subDirs != null && subDirs.isNotEmpty()
                } else false
            }
            
            path = found?.absolutePath ?: candidates.find { it.exists() }?.absolutePath ?: File(root, "retroplayarch/thumbnails").absolutePath
        }

        cachedThumbnailsDir = path
        android.util.Log.i("Phoenix", "Final resolved Thumbnails Dir: '$path'")
        
        // PHOENIX: Diagnostic check
        val dir = File(path)
        if (dir.exists()) {
            val list = dir.list()
            android.util.Log.i("Phoenix", "Thumbnails Dir EXISTS. Sub-folders: ${list?.size ?: 0}")
        } else {
            android.util.Log.e("Phoenix", "Thumbnails Dir DOES NOT EXIST at resolved path!")
        }
        
        return path
    }

    suspend fun clearMediaCache() {
        systemBuiltSet.clear()
    }

    /**
     * PHOENIX: Resolved media paths for a GameEntity (Persistence Layer)
     */
    suspend fun resolveMediaPathsForEntity(entity: GameEntity, thumbnailsDir: String, forceRefresh: Boolean = false): GameEntity {
        val gameItem = convertToGameItem(entity)
        val resolvedItem = resolveMediaPaths(gameItem, thumbnailsDir, forceRefresh)
        
        return entity.copy(
            imagePath = resolvedItem.imagePath,
            screenshotPath = resolvedItem.screenshotPath,
            titleScreenPath = resolvedItem.titleScreenPath,
            mediaSystemRel = resolvedItem.mediaSystemRel,
            mediaBaseName = resolvedItem.mediaBaseName
        )
    }
    internal suspend fun resolveMediaPaths(game: GameItem, thumbnailsDir: String, forceRefresh: Boolean = false): GameItem {
        // PHOENIX V16.3: Strict Canonical Libretro Resolution (No Aliases, No Case-Fuzzy)
        val isArcade = game.systemCategory.startsWith("ARCADE")
        val resolvedSystem = game.mediaSystemRel ?: ThumbnailDownloader.resolveLibretroSystemName(game.system)

        // PHOENIX V16.3: Strict Canonical Libretro Resolution (No Aliases, No Case-Fuzzy)
        fun findBestCandidate(candidates: List<String>, subDir: String, folders: List<String>): String {
            val extensions = listOf(".png", ".webp", ".jpg", ".jpeg", ".svg")
            val searchFolders = folders.distinct()

            for (system in searchFolders) {
                val systemDirPath = File(thumbnailsDir, system)
                if (!systemDirPath.exists() || !systemDirPath.isDirectory) continue
                
                val subDirPath = File(systemDirPath, subDir)
                if (!subDirPath.exists() || !subDirPath.isDirectory) continue
                
                // 1. First Pass: Exact Match (Fast)
                for (c in candidates) {
                    val exactFile = File(subDirPath, c)
                    if (exactFile.exists() && exactFile.isFile) return exactFile.absolutePath

                    for (ext in extensions) {
                        val file = File(subDirPath, c + ext)
                        if (file.exists()) return file.absolutePath
                    }
                }

                // 2. Second Pass: Prefix Match (Heuristic)
                // PHOENIX V49: If no exact match found, try matching by prefix to ignore region/SGB tags.
                val files = subDirPath.listFiles() ?: continue
                for (file in files) {
                    if (!file.isFile) continue
                    for (c in candidates) {
                        if (isTruePrefix(file.name, c, lenient = true)) {
                            return file.absolutePath
                        }
                    }
                }
            }
            return ""
        }
        // PHOENIX V7.8: DB-First Short Circuit (Keep if path exists on disk)
        // Moved down to allow candidate generation for diagnostics.
        val sysDirs = mutableListOf<String>()
        if (isArcade) {
            val alternates = if (resolvedSystem == "MAME") listOf("FBNeo - Arcade Games", "Arcade", "FinalBurn Neo")
                             else if (resolvedSystem == "FBNeo - Arcade Games") listOf("MAME", "Arcade", "FinalBurn Neo")
                             else listOf("FBNeo - Arcade Games", "MAME", "Arcade", "FinalBurn Neo")
            sysDirs.add(resolvedSystem)
            sysDirs.addAll(alternates)
        } else {
            sysDirs.add(resolvedSystem)
            if (game.system != resolvedSystem) sysDirs.add(game.system)
        }

        val uniqueCandidates = com.retroplayarch.browser.retroplay.manager.MediaResolver.generateThumbnailCandidates(game)
        val uniqueBoxarts = uniqueCandidates
        val uniqueSnaps = uniqueCandidates
        val uniqueTitles = uniqueCandidates

        
        // PHOENIX V7.8 & V41: DB-First Short Circuit
        // Only skip if ALL primary media paths exist on disk.
        // If any part is missing, we fall back to cyclical resolution.
        if (!forceRefresh && 
            game.imagePath.isNotEmpty() && File(game.imagePath).exists() &&
            game.screenshotPath.isNotEmpty() && File(game.screenshotPath).exists() &&
            game.titleScreenPath.isNotEmpty() && File(game.titleScreenPath).exists() &&
            game.imagePath != ASSET_FALLBACK // Don't skip if we are already on fallback (force re-check)
        ) {
            return game.copy(
                thumbnailCandidates = uniqueBoxarts,
                screenshotCandidates = uniqueSnaps,
                titleScreenCandidates = uniqueTitles
            )
        }

        val finalBoxart = findBestCandidate(uniqueBoxarts, "Named_Boxarts", sysDirs)
        val finalSnap = findBestCandidate(uniqueSnaps, "Named_Snaps", sysDirs)
        val finalTitle = findBestCandidate(uniqueTitles, "Named_Titles", sysDirs)

        // PHOENIX V7.8: Cyclical Fallback Logic (Boxart -> Snap -> Title -> Global Fallback)
        val resolvedBoxart = finalBoxart.ifEmpty { finalSnap }.ifEmpty { finalTitle }.ifEmpty { ASSET_FALLBACK }
        val resolvedSnap = finalSnap.ifEmpty { finalTitle }.ifEmpty { finalBoxart }.ifEmpty { ASSET_FALLBACK }
        val resolvedTitle = finalTitle.ifEmpty { finalBoxart }.ifEmpty { finalSnap }.ifEmpty { ASSET_FALLBACK }

        val winnerPath = resolvedBoxart
        val winnerBaseName = if (winnerPath.isNotEmpty() && winnerPath != ASSET_FALLBACK) {
            winnerPath.substringAfterLast("/").substringBeforeLast(".")
        } else null

        return game.copy(
            imagePath = resolvedBoxart,
            screenshotPath = resolvedSnap,
            titleScreenPath = resolvedTitle,
            thumbnailCandidates = uniqueBoxarts,
            screenshotCandidates = uniqueSnaps,
            titleScreenCandidates = uniqueTitles,
            mediaSystemRel = resolvedSystem,
            mediaBaseName = winnerBaseName
        )

    }



    private fun isTruePrefix(fileName: String, prefix: String, lenient: Boolean = false): Boolean {
        // Implementation kept here for internal createGameItem check, but marked for eventual removal
        val nameWithoutExt = fileName.substringBeforeLast(".")
        if (nameWithoutExt.equals(prefix, ignoreCase = true)) return true
        val p = if (lenient) prefix.replace("_", "[\\s_&]") else java.util.regex.Pattern.quote(prefix)
        val regex = Regex("^$p(?:\\s|_|\\()", RegexOption.IGNORE_CASE)
        return regex.containsMatchIn(nameWithoutExt)
    }

    private suspend fun createGameItem(
        context: Context, 
        item: PlaylistManager.LplItem, 
        playlistName: String, 
        thumbnailsDir: String, 
        defaultCorePath: String, 
        defaultCoreName: String,
        existingPreferredOverlay: String? = null,
        allowNetworkScraping: Boolean = false,
        cachedEntity: GameEntity? = null
    ): GameItem = withContext(Dispatchers.Default) {
        val safePlaylist = StringCache.get(playlistName)
        val rawPath = item.path.trim().replace("\r", "").replace("\n", "").replace("\\", "/")
        val file = java.io.File(rawPath)
        val cleanPath = try { file.canonicalPath.replace("\\", "/") } catch(e: Exception) { rawPath }
        
        // PHOENIX: Normalize path for DB cache lookup (fixes Windows separator mismatch)
        val lookupPath = cleanPath
        
        // OPTIMIZATION: DB-FIRST
        // Before parsing RDBs or mapping hardware, check if we already have this game ENRICHED in Room
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val cached = cachedEntity ?: dao.getGameByPath(lookupPath)
        
        if (cached != null) {
            val isFavoriteFromDb = cached.isFavorite || playlistName == "content_favorites" || playlistName == "Favorites"
            
            if (cached.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED.name && !cached.isUserModified) {
                // PHOENIX V42: RE-ENRICHMENT TRIGGER for Hardware Boards
                // If the game is already identified as Arcade, but its publisher/developer string
                // is missing a specific board name (CPS, Neo-Geo, etc.), force re-enrichment once.
                val isArcade = cached.systemCategory.startsWith("ARCADE")
                val needsBoardCheck = isArcade && 
                                    !cached.publisher.contains("CPS", ignoreCase = true) && 
                                    !cached.publisher.contains("Neo-Geo", ignoreCase = true) &&
                                    !cached.publisher.contains("System ", ignoreCase = true)

                // PHOENIX: Re-enrich if ANY critical metadata is missing
                val isComplete = cached.releaseyear > 0 && 
                                cached.genre.isNotEmpty() && 
                                cached.developer.isNotEmpty() && 
                                cached.description.isNotEmpty() &&
                                cached.md5.isNotEmpty()

                // 4. SMART CACHE RETURN (PHOENIX V42: Ultra-Light Stabilization)
                if (isComplete) {
                    val itemFromDb = convertToGameItem(cached)
                    val baseItem = itemFromDb.copy(
                        lastPlayed = item.last_played ?: itemFromDb.lastPlayed,
                        playCount = item.play_count ?: itemFromDb.playCount,
                        runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
                        isFavorite = isFavoriteFromDb // Sync flag from DB or current playlist
                    )

                    // PHOENIX V42: FAST RE-RESOLUTION (Boards/Hardware)
                    // We only re-calculate the hardware board if it's missing from the cache,
                    // but we DO NOT fall through to the heavy resolveArcadeGame pipeline.
                    if (needsBoardCheck) {
                        val pathForNaming = if (cleanPath.contains("#")) cleanPath.substringBefore("#") else cleanPath
                        val romName = pathForNaming.substringAfterLast("/").substringBeforeLast(".").trim()
                        val hardware = com.retroplayarch.browser.retroplay.util.ArcadeHardwareResolver.resolve(romName, cached.publisher)
                        
                        if (hardware != null) {
                            return@withContext baseItem.copy(
                                publisher = hardware,
                                developer = hardware
                            )
                        }
                    }

                    return@withContext baseItem
                }
            }
        }

        // Smart Categorization: Use folder path to correct generic playlist names (like "Nintendo")
        val pathSystemInfo = PlaylistManager.identifySystemFromPath(cleanPath)
        val lplSystem = if (item.db_name.isNotEmpty()) item.db_name.removeSuffix(".lpl").removeSuffix(".rdb").intern() else safePlaylist
        
        val resolvedSystem = if (lplSystem == "Nintendo" || lplSystem == "Consoles" || lplSystem == "Playlists" || 
                                 lplSystem == "Favorites" || lplSystem == "History" || lplSystem == "content_history" ||
                                 lplSystem.contains("MAME", ignoreCase = true) || lplSystem.contains("Arcade", ignoreCase = true) ||
                                 lplSystem.contains("FBNeo", ignoreCase = true)) {
            pathSystemInfo?.name ?: lplSystem
        } else {
            lplSystem
        }
        
        val pathForNaming = if (cleanPath.contains("#")) cleanPath.substringBefore("#") else cleanPath
        val romBaseName = pathForNaming.substringAfterLast("/").substringBeforeLast(".").trim()
        
        val isArcade = pathSystemInfo?.isArcade ?: (
                       resolvedSystem.contains("MAME", ignoreCase = true) || 
                       resolvedSystem.contains("FBNeo", ignoreCase = true) || 
                       resolvedSystem.contains("FinalBurn", ignoreCase = true) ||
                       resolvedSystem.contains("Arcade", ignoreCase = true) ||
                       resolvedSystem.contains("Capcom", ignoreCase = true) ||
                       resolvedSystem.contains("CPS", ignoreCase = true) ||
                       resolvedSystem.contains("PGM", ignoreCase = true) ||
                       resolvedSystem.contains("NeoGeo", ignoreCase = true) ||
                       resolvedSystem.contains("Neo Geo", ignoreCase = true) ||
                       playlistName.contains("MAME", ignoreCase = true) ||
                       playlistName.contains("FBNeo", ignoreCase = true) ||
                       playlistName.contains("FinalBurn", ignoreCase = true) ||
                       playlistName.contains("Arcade", ignoreCase = true) ||
                       playlistName.contains("CPS", ignoreCase = true) ||
                       playlistName.contains("NeoGeo", ignoreCase = true))
        
        // PIPELINE SPLIT: Strict separation between Arcade and Console logic
        if (isArcade) {
            resolveArcadeGame(context, item, cleanPath, romBaseName, resolvedSystem, safePlaylist, thumbnailsDir, defaultCorePath, defaultCoreName, existingPreferredOverlay, cached)
        } else {
            resolveConsoleGame(context, item, cleanPath, resolvedSystem, safePlaylist, thumbnailsDir, defaultCorePath, defaultCoreName, existingPreferredOverlay, allowNetworkScraping, cached)
        }
    }

    private suspend fun resolveArcadeGame(
        context: Context, item: PlaylistManager.LplItem, cleanPath: String, romBaseName: String, 
        system: String, playlistName: String, thumbnailsDir: String, 
        defaultCorePath: String, defaultCoreName: String, existingPreferredOverlay: String?,
        cached: com.retroplayarch.browser.retroplay.db.GameEntity? = null
    ): GameItem {
        // 1. ARCADE PIPELINE: Source of Truth is ArcadeMapping (Hardware/Buttons)
        // We look up by ROM Name (filename without extension)
        val arcadeMeta = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romBaseName) 
            ?: if (item.label.isNotEmpty()) com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(item.label) else null
        
        // 2. ENRICHMENT: Use OpenVGDB ONLY for Description
        // We DO NOT use OpenVGDB to identify the game or its title, as ArcadeMapping is more accurate for hardware.
        val vgdbMeta = if (item.crc.isNotEmpty() && item.crc != "00000000" && item.crc != "DETECT") {
             com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(item.crc)
        } else {
            // Arcade lookup in OpenVGDB is primarily by filename for descriptions
             com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(romBaseName, cleanPath, strict = true) 
        }

        // 3. RDB Fallback (Rare for Arcade)
        val dbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        val rdbMeta = if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, item.label, md5 = cached?.md5 ?: "") else null

        // 3.5 GAMELIST.XML SUPPLEMENTATION (Phase 116)
        val glMeta = com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(context, File(cleanPath), system)
        
        // 3.8 HARDWARE RESOLUTION (PHOENIX V42: Board-First Grouping)
        val hardware = com.retroplayarch.browser.retroplay.util.ArcadeHardwareResolver.resolve(romBaseName, arcadeMeta?.manufacturer)

        // 4. MAPPING
        val rawDeveloper = glMeta?.developer?.takeIf { it.isNotEmpty() } 
            ?: arcadeMeta?.manufacturer 
            ?: vgdbMeta?.get("developer") 
            ?: rdbMeta?.get("developer") as? String ?: ""
            
        val rawPublisher = glMeta?.publisher?.takeIf { it.isNotEmpty() }
            ?: arcadeMeta?.manufacturer 
            ?: vgdbMeta?.get("publisher") 
            ?: rdbMeta?.get("publisher") as? String ?: ""

        // Inject Hardware into Manufacturer fields for categorical grouping
        val metaDeveloper = if (hardware != null) hardware else rawDeveloper
        val metaPublisher = if (hardware != null) hardware else rawPublisher
            
        val metaGenre = glMeta?.genre?.takeIf { it.isNotEmpty() }
            ?: vgdbMeta?.get("genre") 
            ?: rdbMeta?.get("genre") as? String ?: ""
            
        val metaReleased = glMeta?.releaseDate?.takeIf { it.isNotEmpty() }
            ?: arcadeMeta?.year.takeIf { !it.isNullOrEmpty() } 
            ?: vgdbMeta?.get("releaseDate") ?: ""
            
        val metaPlayers = glMeta?.players?.takeIf { it.isNotEmpty() }
            ?: arcadeMeta?.players?.toString()?.takeIf { it != "0" } 
            ?: rdbMeta?.get("users")?.toString() ?: ""
        
        // Description priority
        val metaDescription = glMeta?.description?.takeIf { it.isNotEmpty() }
            ?: vgdbMeta?.get("description") ?: (rdbMeta?.get("description") as? String) ?: ""
        
        // Title Priority: Gamelist > ArcadeMapping > OpenVGDB > RDB > Label
        val hasDbTitle = glMeta != null || arcadeMeta != null || vgdbMeta != null || rdbMeta != null
        var rawTitle = glMeta?.name?.takeIf { it.isNotEmpty() }
            ?: arcadeMeta?.name 
            ?: vgdbMeta?.get("name") 
            ?: rdbMeta?.get("name")?.toString() 
            ?: item.label

        // PHOENIX: Safeguard against generic "MAME" titles or system matches (Regression Fix)
        // If the title is just "MAME", exactly matches the system name, OR is a known generic label,
        // fall back to the ROM filename (romBaseName) which is more descriptive (e.g. 'wh2').
        val isGenericTitle = rawTitle.equals("MAME", ignoreCase = true) || 
                            rawTitle.equals(system, ignoreCase = true) ||
                            rawTitle.contains("Arcade (MAME", ignoreCase = true) || // Catch "Arcade (MAME/Arcade)"
                            (system.contains("MAME", ignoreCase = true) && rawTitle.equals("MAME", ignoreCase = true))
        
        if (arcadeMeta == null && glMeta == null && isGenericTitle) {
            rawTitle = romBaseName
        }
        
        // PHOENIX: Do NOT clean filenames if they come from a known database (Standard Libretro Nomenclature)
        val finalTitle = StringCache.get(if (hasDbTitle) rawTitle else PhoenixScannerUtils.cleanFilename(rawTitle))

        // 5. UNKNOWN LOGIC (Strict Arcade)
        // If ArcadeMapping is missing, it IS missing. We don't care if OpenVGDB found it (likely a bad match if not in Mapping)
        if (arcadeMeta == null) {
            val filename = cleanPath.substringAfterLast("/").substringAfterLast("\\")
            missingGamesQueue.add(MissingGame(cleanPath, filename, "Arcade ($system)", "No ArcadeMapping entry", item.crc, ""))
        }

        // 6. CATEGORY RESOLUTION (NEW Phase 89)
        val isHackOrExtra = arcadeMeta == null || 
                           cleanPath.contains("extras", ignoreCase = true) || 
                           cleanPath.contains("hacks", ignoreCase = true) || 
                           cleanPath.contains("homebrew", ignoreCase = true) || 
                           cleanPath.contains("prototypes", ignoreCase = true) || 
                           cleanPath.contains("translations", ignoreCase = true) ||
                           cleanPath.contains("unreleased", ignoreCase = true)

        val resolvedCategory = if (isHackOrExtra) {
            "ARCADE_HACKS"
        } else if (system.contains("MAME", ignoreCase = true)) {
            "ARCADE_MAME"
        } else {
            "ARCADE_FBNEO"
        }

        // 6.5 BOOTLEG DETECTION (NEW PHOENIX V38)
        val isBootleg = rawTitle.contains("bootleg", ignoreCase = true) || 
                       metaDeveloper.contains("bootleg", ignoreCase = true) ||
                       cleanPath.contains("bootleg", ignoreCase = true)

        val game = GameItem(
            name = finalTitle, label = StringCache.get(item.label), description = StringCache.get(metaDescription), path = cleanPath, system = system, playlistName = playlistName,
            corePath = item.core_path.ifEmpty { defaultCorePath }, coreName = item.core_name.ifEmpty { defaultCoreName }, crc = item.crc, dbName = item.db_name,
            developer = StringCache.get(metaDeveloper), publisher = StringCache.get(metaPublisher), genre = StringCache.get(metaGenre), releaseyear = PhoenixScannerUtils.extractYear(metaReleased), releasemonth = 0, users = metaPlayers,
            lastPlayed = item.last_played ?: "", playCount = item.play_count ?: 0, 
            runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
            arcadeButtons = arcadeMeta?.effectiveCount ?: 0, orientation = arcadeMeta?.orientation ?: "", resolution = arcadeMeta?.resolution ?: "",
            isBootleg = isBootleg, // PHOENIX V38
            preferredOverlay = existingPreferredOverlay.takeIf { !it.isNullOrEmpty() } ?: run {
                val buttonCount = arcadeMeta?.effectiveCount?.coerceIn(0, 6) ?: 0
                val orientation = (arcadeMeta?.orientation ?: "").lowercase()
                val manufacturer = arcadeMeta?.manufacturer?.lowercase() ?: ""
                val isNeoGeo = manufacturer.contains("snk") || manufacturer.contains("neo geo") || system.contains("neo geo", ignoreCase = true)
                
                // PHOENIX: New Arcade Overlay Mapping (RetroPlay)
                // Use retroplay-{btns}.cfg for all arcade games in the arcade-retroplay directory.
                // Fallback to orientation-based auto-overlays if button count is missing or for special systems.
                if (buttonCount >= 0) {
                     "arcade-retroplay/retroplay-$buttonCount.cfg"
                } else {
                    val targetOrientation = if (orientation == "vertical") "portrait" else "landscape"
                    if (isNeoGeo && targetOrientation == "landscape") {
                        "arcade-auto/neogeo.cfg"
                    } else {
                        "arcade-auto/$targetOrientation-${buttonCount.coerceIn(1, 6)}b.cfg"
                    }
                }
            },
            systemCategory = resolvedCategory,
            localStatus = if (hasDbTitle) com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED else com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED,
            remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE,
            enrichedAt = if (hasDbTitle) System.currentTimeMillis() else 0,
            isFavorite = cached?.isFavorite == true || playlistName == "content_favorites" || playlistName == "Favorites"
        )
        return resolveMediaPaths(game, thumbnailsDir)
    }

    private suspend fun resolveConsoleGame(
        context: Context, item: PlaylistManager.LplItem, cleanPath: String, 
        system: String, playlistName: String, thumbnailsDir: String, 
        defaultCorePath: String, defaultCoreName: String, existingPreferredOverlay: String?,
        allowNetworkScraping: Boolean = false,
        cached: com.retroplayarch.browser.retroplay.db.GameEntity? = null
    ): GameItem {
        // --- PERSEVERANCE FLOW (Console) ---
        
        // 1. MD5 Calculation (Source of Truth) - Defer if possible to avoid startup I/O
        var md5 = ""
        if (allowNetworkScraping) {
            md5 = PhoenixScannerUtils.calculateMd5(File(cleanPath))
        }
        
        // 2. Cache Lookup
        var metadataToUse: Map<String, *>? = null
        if (md5.isNotEmpty()) {
            val cachedMetadata = GameDatabase.getDatabase(context).gameDao().getRomByHash(md5)
            if (cachedMetadata != null) {
                metadataToUse = mapOf(
                    "name" to cachedMetadata.titre,
                    "developer" to cachedMetadata.developpeur,
                    "publisher" to cachedMetadata.editeur,
                    "releaseDate" to cachedMetadata.dateSortie,
                    "genre" to cachedMetadata.genre,
                    "description" to cachedMetadata.synopsis,
                    "players" to cachedMetadata.joueurs
                )
            }
        }

        // 3. ScreenScraper MD5 Lookup (if no cache AND network scraping is allowed)
        if (metadataToUse == null && md5.isNotEmpty() && allowNetworkScraping) {
            val ssMetadata = ScreenScraperManager.getMetadata(
                context = context,
                romPath = cleanPath,
                romLabel = item.label,
                crc = item.crc,
                md5 = md5,
                systemName = system
            )

            if (ssMetadata != null) {
                metadataToUse = ssMetadata
                
                // PHOENIX: Consolidate synopsis/description
                val finalDesc = ssMetadata["description"] ?: ssMetadata["synopsis"] ?: ""

                // Save to Cache for Perseverance
                GameDatabase.getDatabase(context).gameDao().insertRomMetadata(RomMetadataEntity(
                    md5 = md5,
                    titre = ssMetadata["name"],
                    developpeur = ssMetadata["developer"],
                    editeur = ssMetadata["publisher"],
                    dateSortie = ssMetadata["releaseDate"],
                    genre = ssMetadata["genre"],
                    synopsis = finalDesc,
                    systemeId = (ssMetadata["ss_id"]?.toIntOrNull() ?: 0),
                    joueurs = ssMetadata["players"] ?: ssMetadata["users"]
                ))
            }
        }

        // 4. Local Libretro RDB Lookup (Always try to get local baseline)
        val rawDbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        val dbName = if (rawDbName.isNotEmpty()) rawDbName else playlistName
        
        if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, dbName)
        var rdbMeta = if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, item.label, md5 = md5) else null

        // PHOENIX: System Recovery Safety Net
        // If the lookup failed (likely due to a custom playlist name like "Favoris"),
        // try identifying the system from the folder path as a last resort!
        if (rdbMeta == null && cleanPath.isNotEmpty()) {
            val identified = PlaylistManager.identifySystemFromPath(cleanPath)
            if (identified != null && identified.name != dbName) {
                android.util.Log.d("GameDataManager", "RDB Lookup failed for [$dbName], trying identified system: ${identified.name}")
                com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, identified.name)
                rdbMeta = com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, identified.name, item.label, md5 = md5)
            }
        }

        com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
        val vgdbMeta = if (metadataToUse == null) {
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(item.crc)
                ?: com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(item.label, cleanPath, strict = false)
        } else null

        val glMeta = if (metadataToUse == null) {
            com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(context, File(cleanPath), system)
        } else null

        // 5. Synthesis
        fun getValue(key: String, vararg fallbacks: String?): String {
            metadataToUse?.get(key)?.toString()?.takeIf { it.isNotEmpty() }?.let { return it }
            fallbacks.forEach { it?.takeIf { it.isNotEmpty() }?.let { return it } }
            return ""
        }

        val metaDeveloper = getValue("developer", glMeta?.developer, rdbMeta?.get("developer")?.toString(), vgdbMeta?.get("developer"))
        val metaPublisher = getValue("publisher", glMeta?.publisher, rdbMeta?.get("publisher")?.toString(), vgdbMeta?.get("publisher"))
        val metaGenre = getValue("genre", glMeta?.genre, rdbMeta?.get("genre")?.toString(), vgdbMeta?.get("genre"))
        val metaFranchise = getValue("franchise", rdbMeta?.get("franchise")?.toString())

        val metaOrientation = getValue("orientation", cached?.orientation)
        val metaButtons = getValue("arcadeButtons", cached?.arcadeButtons?.takeIf { it > 0 }?.toString())
        val metaRating = getValue("rating", rdbMeta?.get("rating")?.toString(), cached?.rating?.toString())

        
        val rdbYear = rdbMeta?.get("releaseyear")?.toString()?.toIntOrNull() ?: 0
        val vgdbYear = PhoenixScannerUtils.extractYear(vgdbMeta?.get("releaseDate")?.toString())
        val glYear = PhoenixScannerUtils.extractYear(glMeta?.releaseDate)
        val ssYear = PhoenixScannerUtils.extractYear(metadataToUse?.get("releaseDate")?.toString())
        val finalYear = if (ssYear > 0) ssYear else if (glYear > 0) glYear else if (rdbYear > 0) rdbYear else vgdbYear
        
        val metaPlayers = getValue("players", glMeta?.players, rdbMeta?.get("users")?.toString(), vgdbMeta?.get("players"))
        val metaDescription = getValue("description", glMeta?.description, vgdbMeta?.get("description"), rdbMeta?.get("description")?.toString())
        
        // PHOENIX: Do not use ScreenScraper/VGDB name to replace the primary GameItem name.
        // Doing so breaks Libretro thumbnail matching which depends on the exact RDB name or generic LPL name.
        val rawTitle = glMeta?.name?.takeIf { it.isNotEmpty() }
            ?: rdbMeta?.get("name")?.toString()
            ?: item.label
        
        val finalTitle = StringCache.get(if (glMeta != null || rdbMeta != null) rawTitle else PhoenixScannerUtils.cleanFilename(rawTitle))
        
        if (metadataToUse == null && glMeta == null && vgdbMeta == null && rdbMeta == null) {
            val filename = cleanPath.substringAfterLast("/").substringAfterLast("\\")
            missingGamesQueue.add(MissingGame(cleanPath, filename, system, "Perseverance fail (No MD5/API match)", item.crc, md5))
        }

        val game = GameItem(
            name = finalTitle, label = StringCache.get(item.label), description = StringCache.get(metaDescription), path = cleanPath, system = system, playlistName = playlistName,
            corePath = item.core_path.ifEmpty { defaultCorePath }, coreName = item.core_name.ifEmpty { defaultCoreName }, crc = item.crc, dbName = item.db_name,
            developer = StringCache.get(metaDeveloper), publisher = StringCache.get(metaPublisher), genre = StringCache.get(metaGenre), releaseyear = finalYear, releasemonth = rdbMeta?.get("releasemonth")?.toString()?.toIntOrNull() ?: 0, users = metaPlayers,
            serial = (rdbMeta?.get("serial") as? String) ?: "",
            md5 = md5,
            sha1 = (rdbMeta?.get("sha1") as? String) ?: "",
            franchise = StringCache.get(metaFranchise),
            origin = (rdbMeta?.get("origin") as? String) ?: "",
            lastPlayed = item.last_played ?: "", playCount = item.play_count ?: 0, 
            runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
            arcadeButtons = metaButtons.toIntOrNull() ?: 0,
            orientation = metaOrientation,
            rating = metaRating.toDoubleOrNull(),
            resolution = "",
            preferredOverlay = existingPreferredOverlay ?: "",

            systemCategory = "CONSOLE",
            localStatus = if (metadataToUse != null || glMeta != null || rdbMeta != null || vgdbMeta != null) com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED else com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED,
            remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE,
            enrichedAt = if (metadataToUse != null || glMeta != null || rdbMeta != null || vgdbMeta != null) System.currentTimeMillis() else 0,
            isFavorite = cached?.isFavorite == true || playlistName == "content_favorites" || playlistName == "Favorites"
        )
        return resolveMediaPaths(game, thumbnailsDir)
    }

    suspend fun reclassifyGames(context: Context) = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val allGames = dao.getAllGamesList()
        
        val updatedGames = mutableListOf<com.retroplayarch.browser.retroplay.db.GameEntity>()
        for (game in allGames) {
            val systemInfo = PlaylistManager.identifySystemFromPath(game.path)
            val isArcadeByPath = game.path.contains("/mame/", ignoreCase = true) || 
                                game.path.contains("/fbneo/", ignoreCase = true) || 
                                game.path.contains("/arcade/", ignoreCase = true) ||
                                game.path.contains("/fba/", ignoreCase = true)
            
            // PHOENIX: Enhanced Arcade Check (Metadata-First)
            val arcadeEntry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(game.path)
            val isArcade = (systemInfo?.isArcade == true) || isArcadeByPath || arcadeEntry != null
            
            val newCategory = if (isArcade) {
                // If it's a known MAME game or in a MAME path, mark as MAME
                if (game.system.contains("MAME", ignoreCase = true) || 
                    game.path.contains("/mame/", ignoreCase = true)) "ARCADE_MAME"
                else "ARCADE_FBNEO"
            } else {
                "CONSOLE"
            }
            
            // PHOENIX: Update overlay mapping during reclassification
            val newOverlay = if (isArcade && !game.isUserModified) {
                val buttonCount = game.arcadeButtons.takeIf { it > 0 } ?: arcadeEntry?.effectiveCount ?: 0
                "arcade-retroplay/retroplay-${buttonCount.coerceIn(0, 6)}.cfg"
            } else {
                game.preferredOverlay
            }
            
            // PHOENIX V7: Populate Media Cache if missing
            var updatedMediaSystem = game.mediaSystemRel
            var updatedMediaBaseName = game.mediaBaseName
            
            if (updatedMediaSystem == null || updatedMediaBaseName == null) {
                val tempItem = convertToGameItem(game)
                updatedMediaSystem = tempItem.mediaSystemRel
                updatedMediaBaseName = tempItem.mediaBaseName
            }
            
            // PHOENIX: Auto-Heal specialized system names (e.g. MAME -> MAME 2010)
            val updatedSystem = if (isArcade && systemInfo != null && game.system != systemInfo.name && !game.isUserModified) {
                systemInfo.name
            } else {
                game.system
            }
            
            if (game.systemCategory != newCategory || game.preferredOverlay != newOverlay || 
                game.mediaSystemRel != updatedMediaSystem || game.mediaBaseName != updatedMediaBaseName ||
                game.system != updatedSystem) {
                updatedGames.add(game.copy(
                    systemCategory = newCategory, 
                    preferredOverlay = newOverlay,
                    mediaSystemRel = updatedMediaSystem,
                    mediaBaseName = updatedMediaBaseName,
                    system = updatedSystem
                ))
            }
        }
        
        if (updatedGames.isNotEmpty()) {
            dao.insertGames(updatedGames) 
            refreshUiDataInternal(context)
        }
    }

    suspend fun cleanupMissingGames(context: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastCleanupTime) < CLEANUP_INTERVAL) {
            Log.d("GameDataManager", "Post-startup cleanup skipped (Throttled)")
            return@withContext
        }
        
        lastCleanupTime = now
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val allGames = dao.getAllGamesList()
        if (allGames.isEmpty()) return@withContext

        val startTime = System.currentTimeMillis()
        val missingPaths = mutableListOf<String>()
        
        allGames.forEach { game ->
            if (!File(game.path).exists()) {
                missingPaths.add(game.path)
            }
        }
        
        // PHOENIX V9: Safety Safeguard
        // If more than 50% of the library is missing (and we have a significant total),
        // we assume a drive is unmounted and ABORT for safety.
        if (allGames.size > 10 && missingPaths.size > (allGames.size / 2)) {
            Log.w("Performance", "Cleanup ABORTED: Too many missing files (${missingPaths.size}/${allGames.size}). Check your SD card/USB storage!")
            return@withContext
        }

        if (missingPaths.isNotEmpty()) {
            Log.i("Performance", "Marking ${missingPaths.size} games as MISSING (Audit took ${System.currentTimeMillis() - startTime}ms)")
            missingPaths.forEach { path ->
                dao.updateLocalStatus(path, com.retroplayarch.browser.retroplay.scan.LocalStatus.MISSING.name)
            }
            // Trigger UI refresh to show missing status if applicable
            refreshUiDataInternal(context)
        }
    }

    suspend fun refreshUiData(context: Context) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            refreshUiDataCore(context)
        }
    }

    private suspend fun refreshUiDataInternal(context: Context) = withContext(Dispatchers.IO) {
        // PHOENIX: This method is called by internals that might already hold the lock.
        // It's safer to have the core logic separate.
        refreshUiDataCore(context)
    }

    private suspend fun refreshUiDataCore(context: Context) = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        
        // 1. Resolve Thumbnails (PHOENIX V12: Lazy On-Demand resolution via convertToGameItem)
        // No global buildMediaCache here anymore. It's too slow (16s+).
        
        // 2. Just reload the flow from DB
        val allEntities = dao.getAllGamesList()
        val allItems = withContext(Dispatchers.Default) {
            // Parallel processing for mapping to avoid UI jank during thumbnails resolution
            // PHOENIX V7.7: Use smaller chunks and more parallel workers
            allEntities.chunked(250).map { chunk ->
                async { 
                    chunk.map { entity -> convertToGameItem(entity) } 
                }
            }.awaitAll().flatten()
        }
        
        val deduplicated = withContext(Dispatchers.Default) {
            pathToSystemMap.clear()
            allItems.forEach { item ->
                if (!item.playlistName.startsWith("content_")) {
                    val normPath = item.path.replace("\\", "/").lowercase()
                    pathToSystemMap[normPath] = Pair(item.system, item.label)
                }
            }
            
            allItems
                .sortedWith(compareBy<GameItem> { it.systemCategory == "CONSOLE" }.thenByDescending { it.system.length }.thenBy { it.name.lowercase() })
                .distinctBy { it.path }
        }
        
        withContext(Dispatchers.Main) {
            // PHOENIX V14: RESTORED for ViewModel compatibility, but be aware of 30k items memory impact.
            _allGamesFlow.value = deduplicated
            cachedAllGames = deduplicated
            val duration = System.currentTimeMillis() - startTime
            android.util.Log.i("Performance", "refreshUiDataCore (Total Games: ${deduplicated.size}) took ${duration}ms")
            
            // PHOENIX V8.6: Defer cleanup to background to keep dashboard load under 3s
            @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
            kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
            // 3. Maintenance: Skip automatic cleanup for performance (PHOENIX V8.9)
            // cleanupMissingGames(context) 
            }
        }
    }

    fun mapItemToEntity(i: GameItem) = GameEntity(
        path = i.path, name = i.name, label = i.label, system = i.system, playlistName = i.playlistName, corePath = i.corePath, coreName = i.coreName, crc = i.crc, dbName = i.dbName,
        developer = i.developer, publisher = i.publisher, genre = i.genre, releaseyear = i.releaseyear, releasemonth = i.releasemonth, users = i.users, description = i.description,
        playCount = i.playCount, runtimeTotalSeconds = i.runtimeTotalSeconds, lastPlayed = i.lastPlayed,
        serial = i.serial, md5 = i.md5, sha1 = i.sha1, franchise = i.franchise, origin = i.origin,
        region = i.region, rating = i.rating,
        arcadeButtons = i.arcadeButtons, orientation = i.orientation, resolution = i.resolution, preferredOverlay = i.preferredOverlay,
        isUserModified = i.isUserModified, systemCategory = i.systemCategory,
        localStatus = i.localStatus.name,
        remoteStatus = i.remoteStatus.name,
        discoveredAt = i.discoveredAt, enrichedAt = i.enrichedAt,
        lastStatePath = i.lastStatePath,
        isFavorite = i.isFavorite,
        mediaSystemRel = i.mediaSystemRel,
        mediaBaseName = i.mediaBaseName,
        imagePath = i.imagePath,
        screenshotPath = i.screenshotPath,
        titleScreenPath = i.titleScreenPath,
        mediaRefreshTrigger = i.mediaRefreshTrigger,
        regions = i.regions,
        isBootleg = i.isBootleg // PHOENIX V38
    )

    fun convertToGameItem(e: GameEntity): GameItem {
        val item = GameItem(
            name = e.name, label = e.label, description = e.description, path = e.path, system = e.system, corePath = e.corePath, coreName = e.coreName, crc = e.crc, dbName = e.dbName,
            playlistName = e.playlistName, 
            developer = e.developer, publisher = e.publisher, genre = e.genre, releaseyear = e.releaseyear, releasemonth = e.releasemonth, users = e.users,
            serial = e.serial, md5 = e.md5, sha1 = e.sha1, franchise = e.franchise, origin = e.origin,
            region = e.region, rating = e.rating,
            playCount = e.playCount, runtimeTotalSeconds = e.runtimeTotalSeconds, lastPlayed = e.lastPlayed,
            arcadeButtons = e.arcadeButtons, orientation = e.orientation, resolution = e.resolution, preferredOverlay = e.preferredOverlay,
            isUserModified = e.isUserModified, systemCategory = e.systemCategory,
            localStatus = try { com.retroplayarch.browser.retroplay.scan.LocalStatus.valueOf(e.localStatus) } catch(e: Exception) { com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED },
            remoteStatus = try { com.retroplayarch.browser.retroplay.scan.RemoteStatus.valueOf(e.remoteStatus) } catch(e: Exception) { com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE },
            discoveredAt = e.discoveredAt, enrichedAt = e.enrichedAt,
            lastStatePath = e.lastStatePath,
            isFavorite = e.isFavorite,
            mediaSystemRel = e.mediaSystemRel,
            mediaBaseName = e.mediaBaseName,
            imagePath = e.imagePath,
            screenshotPath = e.screenshotPath,
            titleScreenPath = e.titleScreenPath,
            mediaRefreshTrigger = e.mediaRefreshTrigger,
            regions = e.regions,
            isBootleg = e.isBootleg // PHOENIX V38
        )
                // PHOENIX V8.7: Deferred Media Resolution
        // We skip resolveMediaPaths here to make playlist loading instant (<100ms for 30k games).
        // The UI (GameCard) or a background worker will handle resolution when needed.
        return item
    }
   suspend fun getFailedEnrichments(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val entities = dao.getAllGamesList().filter { 
            it.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED.name || 
            it.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED.name ||
            it.remoteStatus == com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE.name
        }
        entities.map { convertToGameItem(it) }
    }

    /**
     * PHOENIX MAINTENANCE: Global Synopsis Cleanup
     * Iterates over all games in DB and applies PhoenixScannerUtils.cleanSynopsis.
     */
    suspend fun cleanExistingSynopses(context: Context) = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val allGames = dao.getAllGamesList()
        
        val entitiesToUpdate = allGames.mapNotNull { entity ->
            val cleaned = PhoenixScannerUtils.cleanSynopsis(entity.description)
            if (cleaned != entity.description) {
                entity.copy(description = cleaned)
            } else null
        }
        
        if (entitiesToUpdate.isNotEmpty()) {
            android.util.Log.i("Maintenance", "Cleaning ${entitiesToUpdate.size} synopses...")
            dao.insertGames(entitiesToUpdate) 
        }
    }
    /**
     * PHOENIX V10: Bulk reconciliation of media links.
     * Re-runs local path resolution for all games using existing metadata.
     * DOES NOT re-scrape from network.
     */
    suspend fun reconcileAllMedia(
        context: Context, 
        systemFilter: String? = null,
        progress: (Int, Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        val thumbnailsDir = getThumbnailsDirectory(context)
        
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val allGamesList = dao.getAllGamesList()
        
        val allGames = when (systemFilter) {
            null, "ALL_SYSTEMS" -> allGamesList
            "ALL_CONSOLES" -> allGamesList.filter { it.systemCategory == "CONSOLE" }
            "ALL_ARCADES" -> allGamesList.filter { it.systemCategory.startsWith("ARCADE") }
            else -> allGamesList.filter { it.system == systemFilter }
        }
        
        val total = allGames.size
        
        Log.i("Phoenix", "Starting Media Reconciliation for $total games (Filter: $systemFilter)...")
        
        val updatedBatch = mutableListOf<GameEntity>()
        allGames.forEachIndexed { index, entity ->
            val item = convertToGameItem(entity)
            val resolved = resolveMediaPaths(item, thumbnailsDir, forceRefresh = true)
            
            if (index < 10) {
                android.util.Log.d("Phoenix", "Reconcile [${entity.name}]: Boxart=${resolved.imagePath}")
            }

            if (resolved.imagePath != entity.imagePath || 
                resolved.screenshotPath != entity.screenshotPath || 
                resolved.titleScreenPath != entity.titleScreenPath) {
                updatedBatch.add(mapItemToEntity(resolved))
            }
            
            if (index % 50 == 0) {
                progress(index, total)
                if (updatedBatch.isNotEmpty()) {
                    dao.insertGames(updatedBatch)
                    updatedBatch.clear()
                }
            }
        }
        
        if (updatedBatch.isNotEmpty()) {
            dao.insertGames(updatedBatch)
        }
        
        Log.i("Phoenix", "Media Reconciliation Complete!")
        refreshUiDataInternal(context)
    }

    suspend fun resolveMediaForItem(context: Context, item: GameItem, saveToDb: Boolean = true): GameItem {
        val thumbnailsDir = getThumbnailsDirectory(context)
        val resolved = resolveMediaPaths(item, thumbnailsDir, forceRefresh = true)
        if (saveToDb && (resolved.imagePath != item.imagePath || 
                         resolved.screenshotPath != item.screenshotPath || 
                         resolved.titleScreenPath != item.titleScreenPath)) {
            withContext(Dispatchers.IO) {
                updateGameMetadata(context, resolved)
            }
        }
        return resolved
    }
}
