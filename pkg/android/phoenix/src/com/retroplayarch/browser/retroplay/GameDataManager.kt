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
import java.io.File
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

    private val _allGamesFlow = MutableStateFlow<List<GameItem>>(emptyList())
    val allGamesFlow: StateFlow<List<GameItem>> = _allGamesFlow.asStateFlow()

    private val _missingGamesFlow = MutableStateFlow<List<MissingGame>>(emptyList())
    val missingGamesFlow: StateFlow<List<MissingGame>> = _missingGamesFlow.asStateFlow()
    private val missingGamesQueue = java.util.concurrent.ConcurrentLinkedQueue<MissingGame>()
    
    // ARCADE GROUPING CONSTANTS
    const val ARCADE_THRESHOLD = 14
    val MAJOR_BRANDS = setOf(
        "Capcom", "Sega", "Konami", "Namco", "SNK", "Taito", "Data East", "Irem", 
        "Technos", "Atari", "Midway", "Cave", "Psikyo", "Banpresto", "Jaleco", "Visco",
        "Nintendo", "Sony", "Microsoft", "NEC", "Panasonic", "Bandai", "Williams",
        "Bally", "Gottlieb", "Exidy", "Universal", "Nichibutsu", "Toaplan", "Seibu",
        "Raizing", "Eighting", "Mitchell", "Tecmo", "Kaneko", "Sammy", "IGS", "Seta",
        "Epyx", "Nihon Bussan", "NMK", "UPL", "Valadon", "Stern", "Zaccaria", "Gaelco",
        "Comad", "Afega", "Aruze", "Video System", "Alpha Denshi"
    )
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

    fun getNormalizedManufacturer(rawName: String): String {
        if (rawName.isEmpty()) return ""
        var normName = MANUFACTURER_NORM[rawName] ?: rawName
        
        // Case-insensitive search for major brands
        MAJOR_BRANDS.find { brand -> 
            normName.equals(brand, ignoreCase = true) || normName.startsWith(brand, ignoreCase = true) 
        }?.let { normName = it }
        
        return normName
    }

    private suspend fun calculateFileHash(file: File): String {
        // PHOENIX V7.5: Millisecond sync check.
        // Reading 10MB of LPL text for MD5 on every navigation was causing a 5s delay.
        if (!file.exists()) return ""
        return "${file.length()}_${file.lastModified()}"
    }

    private val syncMutex = Mutex()
    private val playlistMutexMap = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    private var cachedAllGames: List<GameItem>? = null
    private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, List<GameItem>>()
    private val pathToSystemMap = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>() 
    private val logoCache = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private val ILLEGAL_CHAR_REGEX = Regex("[&*/:\\`\"<>?\\\\|]")
    private var cachedThumbnailsDir: String? = null
    
    // PHOENIX V7.2: In-Memory Media File Cache for O(1) existence checks.
    // PHOENIX V7.7: Nested Map (System -> Folder -> TreeSet) for O(log N) prefix discovery.
    private var mediaFileCache = java.util.concurrent.ConcurrentHashMap<String, java.util.TreeMap<String, java.util.TreeSet<String>>>()
    private val mediaCacheMutex = Mutex()
    private var lastMediaCacheBuildTime = 0L
    private var lastMediaCacheBuildPath: String = ""
    private const val MEDIA_CACHE_TTL = 300_000L // 5 minutes
    
    // PHOENIX V8.6: Deferred Cleanup Throttling
    private var lastCleanupTime = 0L
    private const val CLEANUP_INTERVAL = 3600_000L // 1 hour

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
        com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.clearCache()
    }
    
    /**
     * PHOENIX V7.9.3: Add a newly downloaded file to the in-memory media cache
     * so it can be resolved immediately without a full re-scan.
     */
    fun addFileToMediaCache(system: String, subDir: String, fileName: String) {
        val sysCache = mediaFileCache.getOrPut(system) { java.util.TreeMap() }
        val folderCache = sysCache.getOrPut(subDir) { java.util.TreeSet() }
        folderCache.add(fileName)
        Log.d("GameDataManager", "Cache updated for $system/$subDir: $fileName")
    }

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
                    val missingMedia = dao.getAllGamesList()
                        .filter { it.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED.name && it.imagePath.isEmpty() }
                        .take(100 - discovered.size)
                    discovered.addAll(missingMedia)
                }
                
                if (discovered.isEmpty()) return@withLock
                
                android.util.Log.i("Enrichment", "Starting background enrichment for ${discovered.size} games")
                
                // Identify systems needed
                val distinctDbs = discovered.map { it.dbName }.filter { it.isNotEmpty() }.toSet()
                distinctDbs.forEach { com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, it) }
                
                val thumbnailsDir = getThumbnailsDirectory(context)
                buildMediaCache(thumbnailsDir) // Ensure media cache is available for mapping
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
                    refreshUiData(context)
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
            val list = assetManager.list("logosLightColor") ?: return
            list.forEach { fileName ->
                if (fileName.endsWith(".png")) {
                    assetManager.open("logosLightColor/$fileName").use { input ->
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

    suspend fun getGameItemByPath(context: Context, path: String, forceRefresh: Boolean = false): GameItem? = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val thumbnailsDir = getThumbnailsDirectory(context)
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val lookupPath = path.replace("\\", "/")
        val entity = dao.getGameByPath(lookupPath)
        
        if (entity != null) {
            val item = mapEntityToItem(context, entity, thumbnailsDir, forceRefresh)
            // Re-enrich if needed (metadata might be missing but image is forced)
            return@withContext enrichGames(context, listOf(item)).firstOrNull()
        }
        return@withContext null
    }

    suspend fun refreshGameInCache(context: Context, path: String): GameItem? = withContext(Dispatchers.IO) {
        val freshGame = getGameItemByPath(context, path, forceRefresh = true) ?: return@withContext null
        
        // PHOENIX V7.8: Persist the new media paths back to DB immediately 
        // after a manual refresh/scrape/download.
        updateGameMetadata(context, freshGame)
        
        // Update the global flow so any listening UI (Library, Dashboard) sees the update
        val currentList = _allGamesFlow.value.toMutableList()
        val index = currentList.indexOfFirst { it.path == path }
        if (index != -1) {
            currentList[index] = freshGame
            _allGamesFlow.value = currentList
        }
        
        return@withContext freshGame
    }

    suspend fun updateGameMetadata(context: Context, game: GameItem) = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        dao.updateGame(mapItemToEntity(game.copy(isUserModified = true)))
    }

    // ========== LPL Decoupling ==========
    
    /**
     * Track game launch in Phoenix's own history (independent of content_history.lpl)
     */
    suspend fun trackGameLaunch(context: Context, gamePath: String) = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val game = dao.getGameByPath(gamePath) ?: return@withContext
        
        val updatedGame = game.copy(
            lastPlayed = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                .format(java.util.Date()),
            playCount = game.playCount + 1
        )
        
        dao.updateGame(updatedGame)
    }
    
    /**
     * Toggle favorite status for a game
     * Updates DB and delegates .lpl sync to PlaylistManager
     */
    suspend fun toggleFavorite(context: Context, gamePath: String): Boolean = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        
        // 1. Get current status from DB
        val game = dao.getGameByPath(gamePath) ?: return@withContext false
        val newStatus = !game.isFavorite
        
        // 2. Update DB for ALL variants of this game path
        dao.updateFavoriteStatus(gamePath, newStatus)
        
        // 3. Update LPL file for RetroArch compatibility
        PlaylistManager.toggleFavorite(context, gamePath, game.label, game.corePath, game.coreName, game.crc, game.dbName)
        
        // 4. Force a UI refresh to reflect changes immediately
        refreshUiData(context)
        
        newStatus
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
            
            // Clear previous report for a fresh start scan (only if full scan or if specifically requested)
            if (forceRefresh && specificPlaylist == null && target == ScanTarget.ALL) {
                missingGamesQueue.clear()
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
                                        mapEntityToItem(context, existing)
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

    suspend fun enrichGames(context: Context, games: List<GameItem>): List<GameItem> = withContext(Dispatchers.Default) {
        if (pathToSystemMap.isEmpty() || games.isEmpty()) return@withContext games
        
        // 1. Prepare batch lookup for games needing enrichment
        val subPlaylistGames = games.filter { game ->
            game.playlistName.startsWith("content_") || 
            game.playlistName == "Favorites" || 
            game.playlistName == "History"
        }
        
        if (subPlaylistGames.isEmpty()) return@withContext games
        
        // 2. Batch fetch needed entities from DB in one go
        val pathsToLookup = subPlaylistGames.map { it.path.replace("\\", "/").lowercase() }
        val db = GameDatabase.getDatabase(context)
        val entitiesMap = db.gameDao().getGamesByPaths(pathsToLookup).associateBy { it.path.replace("\\", "/").lowercase() }
        val thumbnailsDir = getThumbnailsDirectory(context)
        // buildMediaCache(thumbnailsDir) // Ensure cache is built before enrichment
        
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

    suspend fun loadGamesByPlaylist(context: Context, playlistName: String): List<GameItem> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        initializeManagers(context)
        
        // Granular Locking: Only one sync per playlist name at a time.
        val mutex = playlistMutexMap.getOrPut(playlistName) { Mutex() }
        
        val result = mutex.withLock {
            if (playlistCache.containsKey(playlistName)) return@withLock playlistCache[playlistName]!!

            val database = GameDatabase.getDatabase(context)
            val gameDao = database.gameDao()
            val syncDao = database.playlistSyncDao()

            // 1. Resolve LPL metadata (need the path for timestamp check)
            val playlist = PlaylistManager.loadPlaylist(context, playlistName)
            
            // LPL Decoupling Main Fix:
            // If no LPL file exists (Direct-DB scan), we MUST return the DB content directly
            if (playlist == null) {
                val directDbGames = gameDao.getGamesByPlaylistList(playlistName)
                val thumbnailsDir = getThumbnailsDirectory(context) // Resolve once
                val items = directDbGames.map { mapEntityToItem(context, it, thumbnailsDir) }
                val finalItems = enrichGames(context, items)
                playlistCache[playlistName] = finalItems
                return@withLock finalItems
            }
            
            val lplFile = File(playlist.filePath)

            // 2. Resolve synchronization state
            val syncInfo = syncDao.getSyncInfo(playlistName)
            val currentHash = calculateFileHash(lplFile)
            val dbGames = gameDao.getGamesByPlaylistList(playlistName)

            // PHOENIX V8.8: ULTRA-FAST LOADING
            // If the hash matches and we have games, WE TRUST THEM. 
            // We do NOT call enrichGames() or any media resolution during the critical UI blocking path.
            if (dbGames.isNotEmpty() && syncInfo?.contentHash == currentHash && currentHash != "") {
                val thumbnailsDir = getThumbnailsDirectory(context)
                val items = dbGames.map { mapEntityToItem(context, it, thumbnailsDir) }
                playlistCache[playlistName] = items
                
                // Optional: Trigger a background check for missing metadata if needed
                // GlobalScope.launch(Dispatchers.IO) { enrichMissingInBackground(context, items) }
                
                return@withLock items
            }

            // SYNC TRIGGERED: Only here do we perform the heavy lifting
            android.util.Log.i("Sync", "Syncing playlist [$playlistName] (Hash changed or first run)")
            val thumbnailsDir = getThumbnailsDirectory(context)
            buildMediaCache(thumbnailsDir) 

            val lplItems = playlist.items
            
            // Limit parallel enrichment to avoid SQLite/CPU saturation
            val enrichmentSemaphore = Semaphore(8) // Lowered to 8 to keep system responsive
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
            
            val finalItems = enrichGames(context, freshItems)
            
            // Atomic Persistence with Merging Strategy
            val finalEntities = finalItems.map { mapItemToEntity(it) }
            
            // PHOENIX V7.1: Instead of deleting, we merge with existing DB state to preserve 
            // the 'Winner' media cache and discovery dates.
            val existingByPath = dbGames.associateBy { it.path }
            val mergedEntities = finalEntities.map { newEntity ->
                val existing = existingByPath[newEntity.path]
                if (existing != null) {
                    newEntity.copy(
                        mediaBaseName = existing.mediaBaseName ?: newEntity.mediaBaseName,
                        mediaSystemRel = existing.mediaSystemRel ?: newEntity.mediaSystemRel,
                        discoveredAt = existing.discoveredAt.takeIf { it > 0 } ?: newEntity.discoveredAt,
                        enrichedAt = existing.enrichedAt.takeIf { it > 0 } ?: newEntity.enrichedAt,
                        localStatus = if (existing.localStatus == "IDENTIFIED") "IDENTIFIED" else newEntity.localStatus
                    )
                } else newEntity
            }
            
            database.withTransaction {
                gameDao.deleteGamesByPlaylist(playlistName)
                gameDao.insertGames(mergedEntities)
                syncDao.updateSyncInfo(com.retroplayarch.browser.retroplay.db.PlaylistSync(playlistName, System.currentTimeMillis(), currentHash))
            }
            
            playlistCache[playlistName] = finalItems
            finalItems
        }
        val duration = System.currentTimeMillis() - startTime
        android.util.Log.i("Performance", "loadGamesByPlaylist [$playlistName] took ${duration}ms")
        result
    }

    suspend fun loadContinuePlaying(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        val historyGames = loadGamesByPlaylist(context, "content_history")
        historyGames.distinctBy { it.path }.take(30).map { game ->
            val savesPair = SaveHelper.scanGameSaves(context, game.path, game.corePath)
            val latestState = savesPair.first.states.firstOrNull()
            game.copy(
                hasSaveState = savesPair.first.states.isNotEmpty() || savesPair.first.saves.isNotEmpty(),
                saveStateThumbnailPath = latestState?.screenshotPath,
                lastStatePath = latestState?.file?.absolutePath
            )
        }
    }

    private suspend fun findAbsoluteLastPlayedGame(context: Context, recentHistory: List<GameItem>): GameItem? = withContext(Dispatchers.IO) {
        // 1. Scan States for the newest file
        val (stateDir, _) = SaveHelper.getBrowserRoots(context)
        val newestFile = stateDir.walkTopDown()
            .filter { it.isFile && (it.name.endsWith(".state") || it.name.contains(".state.")) && !it.name.endsWith(".png") }
            .maxByOrNull { it.lastModified() }

        if (newestFile == null) return@withContext null

        // 2. Try to find the game item matching this file
        // We can check recent history first (high probability)
        val baseName = newestFile.nameWithoutExtension.substringBefore(".state")
        recentHistory.find { it.path.contains(baseName, ignoreCase = true) }?.let { return@withContext it }

        // 3. Fallback: Search DB by path similarity or exact match
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        // This is a bit heavy, but only happens once on load
        val allEntities = dao.getAllGamesList()
        val bestEntity = allEntities.find { it.path.contains(baseName, ignoreCase = true) }
        bestEntity?.let { mapEntityToItem(context, it) }
    }

    suspend fun loadFastSystems(context: Context): List<SystemItem> = withContext(Dispatchers.IO) {
        // LPL Decoupling: Load playlist names from BOTH files and Database
        val filePlaylists = PlaylistManager.loadPlaylistNames(context)
        val database = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        // Fetch all distinct playlist names from DB (Direct-DB support)
        val dbPlaylists = gameDao.getDistinctPlaylists()
        
        // Merge and deduplicate
        val playlistNames = (filePlaylists + dbPlaylists).distinct()
        val result = mutableListOf<SystemItem>()

        // 1. CONSOLES HEADER
        result.add(SystemItem(
            name = "Consoles", 
            type = com.retroplayarch.browser.retroplay.ui.common.SystemType.HEADER,
            logo = resolveConsoleLogo(context, null, "console")
        ))

        // Navigation / Specials
        result.add(SystemItem("Favorites", "favorites", resolveConsoleLogo(context, "favorites", "Favorites")))
        result.add(SystemItem("History", "history", resolveConsoleLogo(context, "history", "History")))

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
            val count = gameDao.getGamesByPlaylistList(name).size
            result.add(SystemItem(name = name, logo = resolveConsoleLogo(context, null, name), gameCount = count))
        }

        // Helper for Arcade Grouping
        suspend fun processArcadeSection(headerName: String, primaryPlaylist: String, subPlaylists: List<String>, logoName: String) {
            result.add(SystemItem(
                name = headerName, 
                type = com.retroplayarch.browser.retroplay.ui.common.SystemType.HEADER,
                logo = resolveConsoleLogo(context, null, logoName)
            ))
            
            val sectionItems = mutableListOf<SystemItem>()
            
            // A. Sub-Playlists (CPS, PGM, etc.)
            subPlaylists.forEach { playlist ->
                val count = gameDao.getGamesByPlaylistList(playlist).size
                if (count > 0) {
                    val cleanName = playlist
                        .replace("FBNeo - ", "")
                        .replace(" - Arcade Games", "")
                    
                    sectionItems.add(SystemItem(
                        name = cleanName,
                        logo = resolveConsoleLogo(context, null, cleanName),
                        parentSystem = playlist,
                        gameCount = count
                    ))
                }
            }
            
            // B. Dynamic Manufacturers for Primary Playlist
            val rawCounts = gameDao.getManufacturersWithCounts(primaryPlaylist)
            val groupedCounts = mutableMapOf<String, Int>()
            var othersCount = 0
            
            rawCounts.forEach { item ->
                val rawName = item.manufacturer
                var normName = MANUFACTURER_NORM[rawName] ?: rawName
                
                // Fuzzy merge for major brands
                MAJOR_BRANDS.find { normName.startsWith(it) }?.let { normName = it }
                
                if (normName in MAJOR_BRANDS || item.count >= ARCADE_THRESHOLD) {
                    groupedCounts[normName] = (groupedCounts[normName] ?: 0) + item.count
                } else {
                    othersCount += item.count
                }
            }
            
            groupedCounts.forEach { (name, count) ->
                sectionItems.add(SystemItem(
                    name = name,
                    logo = resolveConsoleLogo(context, null, name),
                    parentSystem = primaryPlaylist,
                    filterValue = name, // We might need to handle normalization in LibraryViewModel filter too?
                    gameCount = count
                ))
            }
            
            if (othersCount > 0) {
                sectionItems.add(SystemItem(
                    name = "Autres Manufacturers",
                    logoHint = "unknown",
                    logo = resolveConsoleLogo(context, null, "unknown"),
                    parentSystem = primaryPlaylist,
                    filterValue = "OTHERS_GROUPED", // Special filter for LibraryViewModel
                    gameCount = othersCount
                ))
            }
            
            // C. Unknown / Orphans
            val unknownCount = gameDao.countGamesWithoutManufacturer(primaryPlaylist)
            if (unknownCount > 0) {
                sectionItems.add(SystemItem(
                    name = "Autres Arcade",
                    logoHint = "unknown",
                    logo = resolveConsoleLogo(context, null, "unknown"),
                    parentSystem = primaryPlaylist,
                    filterValue = "UNKNOWN_ORPHAN",
                    gameCount = unknownCount
                ))
            }
            
            // Sort Alphabetically (excluding headers which are handled)
            result.addAll(sectionItems.sortedBy { it.name.lowercase() })
        }

        // 2. MAME SECTION
        val mamePrimary = playlistNames.find { it == "MAME" } ?: 
                        playlistNames.find { it.contains("MAME", ignoreCase = true) }
        
        if (mamePrimary != null) {
            val mameSubs = playlistNames.filter { 
                it != mamePrimary && it.contains("MAME", ignoreCase = true) && !it.equals("MAME", ignoreCase = true)
            }
            processArcadeSection("MAME Arcade", mamePrimary, mameSubs, "MAME")
        }

        // 3. FBNEO SECTION
        val fbneoPrimary = playlistNames.find { it == "FBNeo - Arcade Games" } ?: 
                         playlistNames.find { it.contains("FBNeo", ignoreCase = true) || it.contains("FinalBurn", ignoreCase = true) }
        
        if (fbneoPrimary != null) {
            val fbneoSubs = playlistNames.filter { 
                it != fbneoPrimary && (it.contains("CPS") || it.equals("PGM", ignoreCase = true) || it.equals("Psikyo", ignoreCase = true)) 
            }
            processArcadeSection("FBNeo Arcade", fbneoPrimary, fbneoSubs, "fbneo")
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

        // 2. Try Internal Logos (New logosLightColor set)
        val internalDir = File(context.filesDir, "logos")
        if (internalDir.exists()) {
            val candidates = mutableListOf<String>()
            // Priority 1: Exact System Name
            candidates.add(systemName)
            // Priority 2: Hint (if it's not a path)
            if (!logoHint.isNullOrEmpty() && !logoHint.startsWith("/")) candidates.add(logoHint)
            
            for (name in candidates) {
                val f = File(internalDir, "$name.png")
                if (f.exists()) {
                    logoCache[cacheKey] = f
                    return@withContext f
                }
            }
        }

        // 2. Try External Colorlogos (Legacy / User Custom)
        val externalDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/Colorlogos")
        if (externalDir.exists()) {
            val names = mutableListOf<String>()
            if (!logoHint.isNullOrEmpty()) names.add(logoHint)
            val sanitized = systemName.lowercase().replace(Regex("nintendo - |sega - |sony - |nec - |bandai - |snk - |entertainment system|portable|professional|system|color|pocket| |-"), "")
            names.add(sanitized)
            if (sanitized == "gameboy") names.add("gb")
            if (sanitized == "gameboyadvance") names.add("gba")
            if (sanitized == "gameboycolor") names.add("gbc")
            if (sanitized == "supernintendo") names.add("snes")
            if (sanitized.contains("megadrive") || sanitized.contains("genesis")) names.add("genesis")

            for (name in names) {
                if (name.isEmpty()) continue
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
        
        // 1. Try RetroArch Config
        val configPath = UserPreferences.getDefaultConfigPath(context)
        Log.i("Phoenix", "Resolving Thumbnails. Config path: $configPath")
        val config = ConfigFile(configPath)
        val raw = config.getString("thumbnails_directory")
        var path = if (!raw.isNullOrEmpty()) raw.replace("\"", "").trim() else ""
        Log.i("Phoenix", "Config thumbnails_directory: '$path'")
        
        // 2. Try Standard Fallbacks
        if (path.isEmpty() || !File(path).exists()) {
            val root = Environment.getExternalStorageDirectory()
            val candidates = listOf(
                File(root, "RetroArch/thumbnails"),
                File(root, "retroplayarch/thumbnails"),
                File(root, "RetroPlayArch/thumbnails"),
                File(context.getExternalFilesDir(null), "thumbnails")
            )
            val found = candidates.find { it.exists() }
            Log.i("Phoenix", "Fallback candidates: ${candidates.map { it.absolutePath }}")
            Log.i("Phoenix", "Found candidate: ${found?.absolutePath ?: "NONE"}")
            path = found?.absolutePath ?: candidates.first().absolutePath
        }
        
        cachedThumbnailsDir = path
        Log.i("Phoenix", "Final resolved Thumbnails Dir: '$path'")
        return path
    }

    /**
     * PHOENIX V7.2: Scans the thumbnails directory to build an in-memory map of existing images.
     * This allows us to perform "File.exists()" checks at O(1) speed during mapping.
     */
    private suspend fun buildMediaCache(thumbnailsDir: String, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && lastMediaCacheBuildPath == thumbnailsDir && (now - lastMediaCacheBuildTime) < MEDIA_CACHE_TTL) {
            return
        }

        mediaCacheMutex.withLock {
            if (!force && lastMediaCacheBuildPath == thumbnailsDir && (now - lastMediaCacheBuildTime) < MEDIA_CACHE_TTL) {
                return@withLock
            }

            val root = File(thumbnailsDir)
            if (!root.exists() || !root.isDirectory) {
                Log.w("Phoenix", "Media cache build skipped: Root '$thumbnailsDir' does not exist or is not a directory.")
                return@withLock
            }
            
            val startTime = System.currentTimeMillis()
            val newCache = java.util.concurrent.ConcurrentHashMap<String, java.util.TreeMap<String, java.util.TreeSet<String>>>()
            
            val roots = root.listFiles()?.filter { it.isDirectory }
            Log.i("Phoenix", "Building optimized media cache for ${roots?.size ?: 0} systems in '$thumbnailsDir'")
            
            roots?.forEach { systemDir ->
                val systemName = systemDir.name
                val folderMap = java.util.TreeMap<String, java.util.TreeSet<String>>()
                
                // PHOENIX V7.7: Only scan recognized Libretro subdirectories for speed
                listOf("Named_Boxarts", "Named_Snaps", "Named_Titles").forEach { subDirName ->
                    val subDir = File(systemDir, subDirName)
                    if (subDir.exists() && subDir.isDirectory) {
                        val fileSet = java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER)
                        subDir.list()?.forEach { fileName ->
                            if (fileName.endsWith(".png", true) || fileName.endsWith(".jpg", true)) {
                                fileSet.add(fileName)
                            }
                        }
                        if (fileSet.isNotEmpty()) {
                            folderMap[subDirName] = fileSet
                        }
                    }
                }
                
                if (folderMap.isNotEmpty()) {
                    newCache[systemName] = folderMap
                }
            }
            mediaFileCache = newCache
            lastMediaCacheBuildTime = System.currentTimeMillis()
            lastMediaCacheBuildPath = thumbnailsDir
            val duration = lastMediaCacheBuildTime - startTime
            Log.i("Phoenix", "Media cache built in ${duration}ms with ${mediaFileCache.size} systems and ${mediaFileCache.values.sumOf { it.size }} images")
        }
    }
    
    private suspend fun resolveMediaPaths(context: Context, game: GameItem, thumbnailsDir: String, forceRefresh: Boolean = false): GameItem {
        // Prepare base name for media matching (PHOENIX V8.6: Use internal filename if ZIP)
        val pathForNaming = if (game.path.contains("#")) game.path.substringAfterLast("#") else game.path
        val romBaseName = pathForNaming.replace("\\", "/")
            .substringAfterLast("/")
            .substringBeforeLast(".")
            .trim()
        
        val safeRomName = romBaseName.replace(ILLEGAL_CHAR_REGEX, "_")
        val safeLabel = game.label.replace(ILLEGAL_CHAR_REGEX, "_")
        val safeTitle = game.name.replace(ILLEGAL_CHAR_REGEX, "_")
        val resolvedSystem = game.mediaSystemRel ?: ThumbnailDownloader.resolveLibretroSystemName(game.system)

        // PHOENIX V8.6: Ultra-Fast Short-Circuit
        // If the system has NO media in our cache AT ALL, skip variant generation and DB lookups.
        val sysCache = mediaFileCache[resolvedSystem]
        if (sysCache == null || (sysCache["Named_Boxarts"].isNullOrEmpty() && sysCache["Named_Snaps"].isNullOrEmpty() && sysCache["Named_Titles"].isNullOrEmpty())) {
            return if (!forceRefresh && game.imagePath.isNotEmpty()) game else game.copy(
                imagePath = "", screenshotPath = "", titleScreenPath = ""
            )
        }

        // PHOENIX V7.8: DB-First Short Circuit
        // If the database already has resolved paths, we trust them IF the base file still exists in cache.
        // This makes UI navigation near-instant for millions of games.
        if (!forceRefresh && game.imagePath.isNotEmpty()) {
            val fileName = game.imagePath.substringAfterLast("/")
            val system = game.mediaSystemRel ?: resolvedSystem
            val cacheForSys = mediaFileCache[system]
            
            // Check if the file still exists in the optimized in-memory cache
            if (cacheForSys?.get("Named_Boxarts")?.contains(fileName) == true) {
                // Short-Circuit Success!
                return game
            }
        }
        
        // PHOENIX V7.7: Legacy Shortcut (mediaBaseName) fallback
        if (!game.mediaBaseName.isNullOrEmpty()) {
            val base = game.mediaBaseName
            val sysDir = "$thumbnailsDir/$resolvedSystem"
            val cacheForSys = mediaFileCache[resolvedSystem]
            if (cacheForSys != null && (
                cacheForSys["Named_Boxarts"]?.contains("$base.png") == true ||
                cacheForSys["Named_Snaps"]?.contains("$base.png") == true ||
                cacheForSys["Named_Titles"]?.contains("$base.png") == true
            )) {
                return game.copy(
                    imagePath = if (cacheForSys["Named_Boxarts"]?.contains("$base.png") == true) "$sysDir/Named_Boxarts/$base.png" else "",
                    screenshotPath = if (cacheForSys["Named_Snaps"]?.contains("$base.png") == true) "$sysDir/Named_Snaps/$base.png" else "",
                    titleScreenPath = if (cacheForSys["Named_Titles"]?.contains("$base.png") == true) "$sysDir/Named_Titles/$base.png" else "",
                    thumbnailCandidates = listOf("$sysDir/Named_Boxarts/$base.png"),
                    screenshotCandidates = listOf("$sysDir/Named_Snaps/$base.png"),
                    titleScreenCandidates = listOf("$sysDir/Named_Titles/$base.png")
                )
            }
        }
        
        // SYSTEM-AWARE PRIORITY: 
        // - Consoles: Prioritize LABEL (e.g. "Super Mario World (USA)")
        // - Arcade: Prioritize FILENAME (e.g. "sf2")
        val isArcade = game.systemCategory.startsWith("ARCADE")
        
        val sysDirs = mutableListOf<String>()
        if (isArcade) {
            // Arcade systems in LibRetro are strictly flattened.
            if (resolvedSystem == "FBNeo - Arcade Games" || resolvedSystem == "MAME") {
                sysDirs.add("$thumbnailsDir/$resolvedSystem")
                val alternate = if (resolvedSystem == "MAME") "FBNeo - Arcade Games" else "MAME"
                sysDirs.add("$thumbnailsDir/$alternate")
            } else {
                sysDirs.add("${thumbnailsDir}/$resolvedSystem")
                sysDirs.add("${thumbnailsDir}/FBNeo - Arcade Games")
                sysDirs.add("${thumbnailsDir}/MAME")
            }
        } else {
            sysDirs.add("$thumbnailsDir/$resolvedSystem")
        }

        val boxartCandidates = mutableListOf<String>()
        val snapCandidates = mutableListOf<String>()
        val titleCandidates = mutableListOf<String>()

        sysDirs.forEach { sysDir ->
            if (isArcade) {
                // Arcade: ROM Name First
                boxartCandidates.add("${sysDir}/Named_Boxarts/$safeRomName.png")
                if (game.label.isNotEmpty()) boxartCandidates.add("${sysDir}/Named_Boxarts/$safeLabel.png")
                
                // Include official Arcade name if known
                val mappingEntry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romBaseName)
                val mappingName = mappingEntry?.name
                if (!mappingName.isNullOrEmpty()) {
                    val safeMappingName = mappingName.replace(ILLEGAL_CHAR_REGEX, "_")
                    boxartCandidates.add("$sysDir/Named_Boxarts/$safeMappingName.png")
                }
                
                snapCandidates.add("$sysDir/Named_Snaps/$safeRomName.png")
                if (game.label.isNotEmpty()) snapCandidates.add("$sysDir/Named_Snaps/$safeLabel.png")
                val mappingNameForSnap = mappingEntry?.name
                if (!mappingNameForSnap.isNullOrEmpty()) {
                    val safeMappingName = mappingNameForSnap.replace(ILLEGAL_CHAR_REGEX, "_")
                    snapCandidates.add("$sysDir/Named_Snaps/$safeMappingName.png")
                }
                
                titleCandidates.add("$sysDir/Named_Titles/$safeRomName.png")
                if (game.label.isNotEmpty()) titleCandidates.add("$sysDir/Named_Titles/$safeLabel.png")
                val mappingNameForTitle = mappingEntry?.name
                if (!mappingNameForTitle.isNullOrEmpty()) {
                    val safeMappingName = mappingNameForTitle.replace(ILLEGAL_CHAR_REGEX, "_")
                    titleCandidates.add("$sysDir/Named_Titles/$safeMappingName.png")
                }
            } else {
                // Consoles: Label First (Standard RetroArch)
                val allVariants = mutableListOf<String>()
                
                // PHOENIX V7.9.3: Unified Arabic/Roman candidates for discovery
                val labels = mutableListOf<String>()
                if (game.label.isNotEmpty()) labels.add(game.label)
                if (game.name.isNotEmpty()) labels.add(game.name)
                
                val expandedLabels = labels.flatMap { 
                    listOf(it, com.retroplayarch.browser.retroplay.util.RomanNumeralUtils.replaceRomanWithArabic(it)) 
                }.distinct()
                
                expandedLabels.forEach { label ->
                    allVariants.addAll(ThumbnailDownloader.generateNameVariants(label, game.system))
                }
                allVariants.add(romBaseName)
                allVariants.add(com.retroplayarch.browser.retroplay.util.RomanNumeralUtils.replaceRomanWithArabic(romBaseName))
                
                val distinctVariants = allVariants.distinct().toMutableSet()
                
                // PHOENIX V8.4: Smart Short-Circuit
                // Only resort to expensive RDB fuzzy search (full table scan) if we haven't found a match in our local media cache.
                val systemCacheForPreCheck = mediaFileCache[resolvedSystem]
                var matchFoundInCache = false
                if (systemCacheForPreCheck != null) {
                    for (variant in distinctVariants) {
                        val vPng = "$variant.png"
                        val safeVPng = variant.replace(ILLEGAL_CHAR_REGEX, "_") + ".png"
                        if (systemCacheForPreCheck["Named_Boxarts"]?.contains(vPng) == true || 
                            systemCacheForPreCheck["Named_Boxarts"]?.contains(safeVPng) == true ||
                            systemCacheForPreCheck["Named_Snaps"]?.contains(vPng) == true ||
                            systemCacheForPreCheck["Named_Snaps"]?.contains(safeVPng) == true) {
                            matchFoundInCache = true
                            break
                        }
                    }
                }

                if (!matchFoundInCache) {
                    try {
                        // PHOENIX: Ensure system RDB is loaded to support name expansion
                        com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, game.system)
                        
                        val officialNames = com.retroplayarch.browser.retroplay.db.RDBManager.getAllOfficialNames(game.system, game.label.ifEmpty { game.name })
                        if (officialNames.isNotEmpty()) {
                            officialNames.forEach { official ->
                                distinctVariants.add(official)
                                distinctVariants.add(official.replace(ILLEGAL_CHAR_REGEX, "_"))
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("GameDataManager", "RDB official names lookup failed: ${e.message}")
                    }
                }

                // 3. Exact Name Mapping (Priority: Original -> Safe -> Additional)
                distinctVariants.forEach { variant ->
                    // Priority 1: Exact match with ROM/Label filename (supports symbols like &)
                    boxartCandidates.add("$sysDir/Named_Boxarts/$variant.png")
                    snapCandidates.add("$sysDir/Named_Snaps/$variant.png")
                    titleCandidates.add("$sysDir/Named_Titles/$variant.png")
                    
                    // Priority 2: Safe matching (Libretro standard replacements like & -> _)
                    val safeVariant = variant.replace(ILLEGAL_CHAR_REGEX, "_")
                    if (safeVariant != variant) {
                        boxartCandidates.add("$sysDir/Named_Boxarts/$safeVariant.png")
                        snapCandidates.add("$sysDir/Named_Snaps/$safeVariant.png")
                        titleCandidates.add("$sysDir/Named_Titles/$safeVariant.png")
                    }
                }
                
                // 2. Fuzzy Discovery (PHOENIX V7.7) - Using TreeSet for O(log N) prefix lookup
                val systemCache = mediaFileCache[resolvedSystem]
                if (systemCache != null) {
                    val allSearchFacets = (distinctVariants + distinctVariants.map { it.replace(ILLEGAL_CHAR_REGEX, "_") }).distinct()
                    
                    systemCache.forEach { (subDir, fileSet) ->
                        for (facet in allSearchFacets) {
                            if (facet.length < 4) continue // Skip tiny prefixes
                            
                            val startKey = facet
                            val endKey = facet + "\uFFFF"
                            val sub = fileSet.subSet(startKey, endKey)
                            
                            for (match in sub) {
                                // Double check it's a "true" logical prefix (not just string start)
                                // Lenient mode (lenient=true) treats _ as equivalent to space/ampersand
                                if (isTruePrefix(match, facet, lenient = true)) {
                                    val fullPath = "$sysDir/$subDir/$match"
                                    when (subDir) {
                                        "Named_Boxarts" -> boxartCandidates.add(fullPath)
                                        "Named_Snaps" -> snapCandidates.add(fullPath)
                                        "Named_Titles" -> titleCandidates.add(fullPath)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Shared Fallback
            boxartCandidates.add("$sysDir/Named_Boxarts/$safeTitle.png")
            snapCandidates.add("$sysDir/Named_Snaps/$safeTitle.png")
            titleCandidates.add("$sysDir/Named_Titles/$safeTitle.png")
        }

        val uniqueBoxarts = boxartCandidates.distinct().filter { it.isNotEmpty() }
        val uniqueSnaps = snapCandidates.distinct().filter { it.isNotEmpty() }
        val uniqueTitles = titleCandidates.distinct().filter { it.isNotEmpty() }

        // PHOENIX V7.2 (Image Recovery): 
        // We restore the "existence" check using the In-Memory Media Cache.
        // This is O(1) and does not call disk I/O, maintaining the 7s fix performance.
        fun findBestCandidate(candidates: List<String>, type: String): String {
            if (candidates.isEmpty()) return ""
            if (mediaFileCache.isEmpty()) {
                Log.w("Phoenix", "Media cache is EMPTY during $type resolution for ${game.label}")
            }
            
            val system = game.mediaSystemRel ?: resolvedSystem
            val systemCache = mediaFileCache[system]

            // 1. First Pass: check against cache for absolute certainty
            candidates.forEach { path ->
                val fileName = path.substringAfterLast("/")
                val subDir = when {
                    path.contains("/Named_Boxarts/") -> "Named_Boxarts"
                    path.contains("/Named_Snaps/") -> "Named_Snaps"
                    path.contains("/Named_Titles/") -> "Named_Titles"
                    else -> null
                }
                
                if (subDir != null && systemCache?.get(subDir)?.contains(fileName) == true) {
                    return path
                }
            }
            
            // 2. Second Pass: If cache is empty (scan failed or missing),
            // we return the first one as a baseline for Coil/Download.
            if (mediaFileCache.isEmpty()) {
                return candidates.firstOrNull() ?: ""
            }
            
            // PHOENIX V7.4: If cache IS populated but has no match, RETURN EMPTY.
            // Do not guess. Guessing leads to 404s and incorrect media association.
            return ""
        }

        val boxartPath = findBestCandidate(uniqueBoxarts, "Boxart")
        val snapPath = findBestCandidate(uniqueSnaps, "Snap")
        val titlePath = findBestCandidate(uniqueTitles, "Title")

        // PHOENIX V7: Identify the "Winner" candidate to cache it
        val winnerPath = boxartPath.ifEmpty { snapPath }.ifEmpty { titlePath }
        val winnerBaseName = if (winnerPath.isNotEmpty()) {
            winnerPath.substringAfterLast("/").substringBeforeLast(".png")
        } else null

        return game.copy(
            imagePath = boxartPath,
            screenshotPath = snapPath,
            titleScreenPath = titlePath,
            thumbnailCandidates = uniqueBoxarts,
            screenshotCandidates = uniqueSnaps,
            titleScreenCandidates = uniqueTitles,
            mediaSystemRel = resolvedSystem,
            mediaBaseName = winnerBaseName
        )
    }

    private fun isTruePrefix(fileName: String, prefix: String, lenient: Boolean = false): Boolean {
        val nameWithoutExt = fileName.substringBeforeLast(".")
        if (nameWithoutExt.equals(prefix, ignoreCase = true)) return true
        
        // Lenient mode: treat common replacements like _ as equivalents to non-word chars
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
                // PHOENIX: Re-enrich if ANY critical metadata is missing (likely from a previous failed match)
                val isComplete = cached.releaseyear > 0 && 
                                cached.genre.isNotEmpty() && 
                                cached.developer.isNotEmpty() && 
                                cached.description.isNotEmpty() &&
                                cached.md5.isNotEmpty()
                
                // Auto-Heal: ScreenScraper bug corrupted the label in the DB matching.
                // If the cached label diverges from the true LPL label, re-enrich it!
                val labelIsCorrupted = cached.label != item.label
                
                if (isComplete && !labelIsCorrupted) {
                    // Return cached version directly, updating only runtime/lastPlayed from LPL if newer
                    val itemFromDb = mapEntityToItem(context, cached)
                    return@withContext itemFromDb.copy(
                        lastPlayed = item.last_played ?: itemFromDb.lastPlayed,
                        playCount = item.play_count ?: itemFromDb.playCount,
                        runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
                        isFavorite = isFavoriteFromDb // Sync flag from DB or current playlist
                    )
                }
            }
        }

        // Smart Categorization: Use folder path to correct generic playlist names (like "Nintendo")
        val pathSystemInfo = PlaylistManager.identifySystemFromPath(cleanPath)
        val lplSystem = if (item.db_name.isNotEmpty()) item.db_name.removeSuffix(".lpl").removeSuffix(".rdb").intern() else safePlaylist
        
        val resolvedSystem = if (lplSystem == "Nintendo" || lplSystem == "Consoles" || lplSystem == "Playlists" || 
                                 lplSystem == "Favorites" || lplSystem == "History" || lplSystem == "content_history") {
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
        
        // 4. MAPPING
        val metaDeveloper = glMeta?.developer?.takeIf { it.isNotEmpty() } 
            ?: arcadeMeta?.manufacturer 
            ?: vgdbMeta?.get("developer") 
            ?: rdbMeta?.get("developer") as? String ?: ""
            
        val metaPublisher = glMeta?.publisher?.takeIf { it.isNotEmpty() }
            ?: arcadeMeta?.manufacturer 
            ?: vgdbMeta?.get("publisher") 
            ?: rdbMeta?.get("publisher") as? String ?: ""
            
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
        val rawTitle = glMeta?.name?.takeIf { it.isNotEmpty() }
            ?: arcadeMeta?.name 
            ?: vgdbMeta?.get("name") 
            ?: rdbMeta?.get("name")?.toString() 
            ?: item.label
        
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

        val game = GameItem(
            name = finalTitle, label = StringCache.get(item.label), description = StringCache.get(metaDescription), path = cleanPath, system = system, playlistName = playlistName,
            corePath = item.core_path.ifEmpty { defaultCorePath }, coreName = item.core_name.ifEmpty { defaultCoreName }, crc = item.crc, dbName = item.db_name,
            developer = StringCache.get(metaDeveloper), publisher = StringCache.get(metaPublisher), genre = StringCache.get(metaGenre), releaseyear = metaReleased.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0, releasemonth = 0, users = metaPlayers,
            lastPlayed = item.last_played ?: "", playCount = item.play_count ?: 0, 
            runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
            arcadeButtons = arcadeMeta?.effectiveCount ?: 0, orientation = arcadeMeta?.orientation ?: "", resolution = arcadeMeta?.resolution ?: "",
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
        return resolveMediaPaths(context, game, thumbnailsDir)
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
                    "description" to cachedMetadata.synopsis
                )
            }
        }

        // 3. ScreenScraper MD5 Lookup (if no cache AND network scraping is allowed)
        if (metadataToUse == null && md5.isNotEmpty() && allowNetworkScraping) {
            val ssMetadata = ScreenScraperManager.getMetadata(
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
                    systemeId = (ssMetadata["ss_id"]?.toIntOrNull() ?: 0)
                ))
            }
        }

        // 4. Legacy Fallbacks if ScreenScraper/Cache fails
        val rdbMeta = if (metadataToUse == null) {
            val rawDbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
            val dbName = if (rawDbName.isNotEmpty()) rawDbName else playlistName
            if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, dbName)
            if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, item.label, md5 = md5) else null
        } else null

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
        
        val rdbYear = rdbMeta?.get("releaseyear")?.toString()?.toIntOrNull() ?: 0
        val vgdbYear = vgdbMeta?.get("releaseDate")?.take(4)?.toIntOrNull() ?: 0
        val glYear = glMeta?.releaseDate?.take(4)?.toIntOrNull() ?: 0
        val ssYear = metadataToUse?.get("releaseDate")?.toString()?.take(4)?.toIntOrNull() ?: 0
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
            franchise = (rdbMeta?.get("franchise") as? String) ?: "",
            origin = (rdbMeta?.get("origin") as? String) ?: "",
            lastPlayed = item.last_played ?: "", playCount = item.play_count ?: 0, 
            runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
            arcadeButtons = 0, orientation = "", resolution = "",
            preferredOverlay = existingPreferredOverlay ?: "",
            systemCategory = "CONSOLE",
            localStatus = if (metadataToUse != null || glMeta != null || rdbMeta != null || vgdbMeta != null) com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED else com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED,
            remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE,
            enrichedAt = if (metadataToUse != null || glMeta != null || rdbMeta != null || vgdbMeta != null) System.currentTimeMillis() else 0,
            isFavorite = cached?.isFavorite == true || playlistName == "content_favorites" || playlistName == "Favorites"
        )
        return resolveMediaPaths(context, game, thumbnailsDir)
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
                val tempItem = mapEntityToItem(context, game)
                updatedMediaSystem = tempItem.mediaSystemRel
                updatedMediaBaseName = tempItem.mediaBaseName
            }
            
            if (game.systemCategory != newCategory || game.preferredOverlay != newOverlay || 
                game.mediaSystemRel != updatedMediaSystem || game.mediaBaseName != updatedMediaBaseName) {
                updatedGames.add(game.copy(
                    systemCategory = newCategory, 
                    preferredOverlay = newOverlay,
                    mediaSystemRel = updatedMediaSystem,
                    mediaBaseName = updatedMediaBaseName
                ))
            }
        }
        
        if (updatedGames.isNotEmpty()) {
            dao.insertGames(updatedGames) 
            refreshUiData(context)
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
        
        val startTime = System.currentTimeMillis()
        val orphans = allGames.filter { 
            val f = File(it.path)
            !f.exists() 
        }.map { it.path }
        
        if (orphans.isNotEmpty()) {
            Log.i("Performance", "Cleaning up ${orphans.size} orphaned games from database (took ${System.currentTimeMillis() - startTime}ms)")
            dao.deleteGamesByPaths(orphans)
            // Note: We don't trigger another refresh here to avoid UI flicker. 
            // The missing games will disappear on the next intentional refresh or app restart.
        } else {
            Log.d("Performance", "No orphaned games found (check took ${System.currentTimeMillis() - startTime}ms)")
        }
    }

    suspend fun refreshUiData(context: Context) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            refreshUiDataInternal(context)
        }
    }

    private suspend fun refreshUiDataInternal(context: Context) = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        
        // 1. Resolve Thumbnails once per scan (Fixes 7s delay from redundant I/O)
        val thumbnailsDir = getThumbnailsDirectory(context)
        buildMediaCache(thumbnailsDir) // Populate In-Memory Cache for fast resolution
        
        // 2. Just reload the flow from DB
        val allEntities = dao.getAllGamesList()
        val allItems = withContext(Dispatchers.Default) {
            // Parallel processing for mapping to avoid UI jank during thumbnails resolution
            // PHOENIX V7.7: Use smaller chunks and more parallel workers
            allEntities.chunked(250).map { chunk ->
                async { 
                    chunk.map { entity -> mapEntityToItem(context, entity, thumbnailsDir) } 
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
            _allGamesFlow.value = deduplicated
            cachedAllGames = deduplicated
            val duration = System.currentTimeMillis() - startTime
            android.util.Log.i("Performance", "refreshUiDataInternal (Total Games: ${deduplicated.size}) took ${duration}ms")
            
            // PHOENIX V8.6: Defer cleanup to background to keep dashboard load under 3s
            GlobalScope.launch(Dispatchers.IO) {
                cleanupMissingGames(context)
            }
        }
    }

    fun mapItemToEntity(i: GameItem) = GameEntity(
        path = i.path, name = i.name, label = i.label, system = i.system, playlistName = i.playlistName, corePath = i.corePath, coreName = i.coreName, crc = i.crc, dbName = i.dbName,
        developer = i.developer, publisher = i.publisher, genre = i.genre, releaseyear = i.releaseyear, releasemonth = i.releasemonth, users = i.users, description = i.description,
        playCount = i.playCount, runtimeTotalSeconds = i.runtimeTotalSeconds, lastPlayed = i.lastPlayed,
        serial = i.serial, md5 = i.md5, sha1 = i.sha1, franchise = i.franchise, origin = i.origin,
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
        titleScreenPath = i.titleScreenPath
    )

    suspend fun mapEntityToItem(context: Context, e: GameEntity, overrideThumbnailsDir: String? = null, forceRefresh: Boolean = false): GameItem {
        val thumbnailsDir = overrideThumbnailsDir ?: getThumbnailsDirectory(context)
        val item = GameItem(
            name = e.name, label = e.label, description = e.description, path = e.path, system = e.system, corePath = e.corePath, coreName = e.coreName, crc = e.crc, dbName = e.dbName,
            playlistName = e.playlistName, 
            developer = e.developer, publisher = e.publisher, genre = e.genre, releaseyear = e.releaseyear, releasemonth = e.releasemonth, users = e.users,
            serial = e.serial, md5 = e.md5, sha1 = e.sha1, franchise = e.franchise, origin = e.origin,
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
            titleScreenPath = e.titleScreenPath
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
        val thumbnailsDir = getThumbnailsDirectory(context)
        entities.map { mapEntityToItem(context, it, thumbnailsDir) }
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
}
