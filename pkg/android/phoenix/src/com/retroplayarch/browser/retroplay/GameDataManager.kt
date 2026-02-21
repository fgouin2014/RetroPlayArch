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
import android.widget.Toast
import android.util.Log
import android.os.Environment
import java.io.File
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.db.PlaylistEntity
import com.retroplayarch.browser.retroplay.db.GameDatabase

/**
 * GameDataManager - Central management of game data and media resolution.
 */
data class CategorizedHistory(
    val consoles: List<GameItem> = emptyList(),
    val mame: List<GameItem> = emptyList(),
    val fbneo: List<GameItem> = emptyList(),
    val hacks: List<GameItem> = emptyList(),
    val absoluteLast: GameItem? = null
)

data class MissingGame(
    val path: String, 
    val label: String, 
    val system: String, 
    val reason: String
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

    private fun calculateFileHash(file: File): String {
        if (!file.exists()) return ""
        return try {
            val md = java.security.MessageDigest.getInstance("MD5")
            val buffer = ByteArray(8192)
            file.inputStream().use { input ->
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    md.update(buffer, 0, bytesRead)
                }
            }
            val hash = md.digest()
            hash.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            ""
        }
    }

    private val syncMutex = Mutex()
    private var cachedAllGames: List<GameItem>? = null
    private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, List<GameItem>>()
    private val pathToSystemMap = mutableMapOf<String, Pair<String, String>>() 
    private val logoCache = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private val ILLEGAL_CHAR_REGEX = Regex("[&*/:\"<>?\\\\|]")
    private var cachedThumbnailsDir: String? = null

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
        com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.clearCache()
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
                val discovered = dao.getByStatus(com.retroplayarch.browser.retroplay.scan.ScanStatus.DISCOVERED.name).take(100)
                
                if (discovered.isEmpty()) return@withLock
                
                android.util.Log.i("Enrichment", "Starting background enrichment for ${discovered.size} games")
                
                // Identify systems needed
                val distinctDbs = discovered.map { it.dbName }.filter { it.isNotEmpty() }.toSet()
                distinctDbs.forEach { com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, it) }
                
                val thumbnailsDir = getThumbnailsDirectory(context)
                
                discovered.forEach { entity ->
                    if (!isActive) return@forEach
                    
                    val item = mapEntityToItem(context, entity)
                    val lplItem = PlaylistManager.LplItem(
                        item.path, item.label, item.corePath, item.coreName, item.crc, item.dbName,
                        item.lastPlayed, item.playCount, 
                        (item.runtimeTotalSeconds / 3600).toInt(),
                        ((item.runtimeTotalSeconds % 3600) / 60).toInt(),
                        (item.runtimeTotalSeconds % 60).toInt()
                    )
                    
                    val enriched = createGameItem(context, lplItem, item.system, thumbnailsDir, item.corePath, item.coreName, item.preferredOverlay)
                    if (enriched.scanStatus == com.retroplayarch.browser.retroplay.scan.ScanStatus.ENRICHED) {
                        // DB is updated inside createGameItem
                        android.util.Log.d("Enrichment", "Enriched: ${enriched.name}")
                    }
                    delay(100) // Be gentle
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

    suspend fun getGameItemByPath(context: Context, path: String): GameItem? = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val baseItem = dao.getGameByPath(path)?.let { mapEntityToItem(context, it) }
        baseItem?.let { enrichGames(context, listOf(it)).firstOrNull() }
    }

    suspend fun updateGameMetadata(context: Context, game: GameItem) = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        dao.updateGame(mapItemToEntity(game.copy(isUserModified = true)))
    }

    // ========== LPL Decoupling - Phase 43.2 ==========
    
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
        val game = dao.getGameByPath(gamePath) ?: return@withContext false
        
        val isFavorite = game.playlistName == "content_favorites"
        
        if (isFavorite) {
            // Remove from favorites: delete from DB and .lpl
            dao.deleteGamesByPaths(listOf(gamePath))
            // Delegate to PlaylistManager for .lpl removal
            PlaylistManager.toggleFavorite(context, gamePath, game.label, game.corePath, game.coreName, game.crc, game.dbName)
            false
        } else {
            // Add to favorites: insert to DB and .lpl
            val favoriteGame = game.copy(playlistName = "content_favorites")
            dao.insertGames(listOf(favoriteGame))
            // Delegate to PlaylistManager for .lpl addition
            PlaylistManager.toggleFavorite(context, gamePath, game.label, game.corePath, game.coreName, game.crc, game.dbName)
            true
        }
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
    
    // ========== End LPL Decoupling - Phase 43.2 ==========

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
                    ScanTarget.ALL -> true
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
                                } finally {
                                    concurrencySemaphore.release()
                                }
                            }
                        }.awaitAll()
                    }

                    val newPaths = games.map { it.path }.toSet()
                    val pathsToDelete = existingGames.keys - newPaths
                    if (pathsToDelete.isNotEmpty()) {
                        dao.deleteGamesByPaths(pathsToDelete.toList())
                    }

                    val entities = games.map { mapItemToEntity(it) }
                    dao.insertGames(entities)
                    dao.insertPlaylist(PlaylistEntity(playlist.name, System.currentTimeMillis()))
                    // Update Sync Info
            database.playlistSyncDao().updateSyncInfo(com.retroplayarch.browser.retroplay.db.PlaylistSync(playlist.name, System.currentTimeMillis(), currentHash))
                    needsUiRefresh = true
                }
            }

            // Report Generation
            if (forceRefresh) {
                val report = missingGamesQueue.toList()
                _missingGamesFlow.value = report
                
                // Persist to JSON
                try {
                    val reportFile = File(context.getExternalFilesDir(null), "scan_report.json")
                    val json = com.google.gson.Gson().toJson(report)
                    reportFile.writeText(json)
                    android.util.Log.i("GameDataManager", "Scan report saved: ${report.size} missing items")
                } catch (e: Exception) {
                    android.util.Log.e("GameDataManager", "Failed to save scan report", e)
                }
            }

            if (forceRefresh || needsUiRefresh || _allGamesFlow.value.isEmpty()) {
                onProgress?.invoke("Rechargement de la bibliothèque...")
                val allEntities = dao.getAllGamesList()
                val allItems = withContext(Dispatchers.Default) {
                    // Batch processing for mapping to avoid thread thrashing
                    allEntities.chunked(500).flatMap { chunk ->
                        chunk.map { mapEntityToItem(context, it) }
                    }
                }
                
                pathToSystemMap.clear()
                allItems.forEach { item ->
                    if (!item.playlistName.startsWith("content_")) {
                        // Store (System, Label) to allow sub-playlists (History/Favorites) 
                        // to reconstruct the original item for thumbnail matching.
                        val normPath = item.path.replace("\\", "/").lowercase()
                        pathToSystemMap[normPath] = Pair(item.system, item.label)
                    }
                }
                
                val deduplicated = allItems
                    .sortedWith(compareBy<GameItem> { it.systemCategory == "CONSOLE" }.thenByDescending { it.system.length })
                    .distinctBy { it.path }
                
                _allGamesFlow.value = deduplicated
                cachedAllGames = deduplicated
                
                // Only show toast for manual sync (forceRefresh = true)
                if (forceRefresh && allItems.isNotEmpty()) {
                    // 5. Cleanup RDB Memory after heavy sync (Phase 99)
            com.retroplayarch.browser.retroplay.db.RDBManager.unloadAll()
            
            // 6. Trigger Background Enrichment for DISCOVERED games
            triggerBackgroundEnrichment(context)

            if (needsUiRefresh) {
                val games = dao.getByStatus("ENRICHED")
                val coreGamesCount = games.size
                
                val message = when (target) {
                    ScanTarget.ARCADES -> "Librairie Arcade synchronisée ($coreGamesCount jeux)"
                    ScanTarget.CONSOLES -> "Librairie Console synchronisée ($coreGamesCount jeux)"
                    ScanTarget.ALL -> "Librairie Phoenix synchronisée ($coreGamesCount jeux)"
                }
                android.util.Log.i("Phoenix", message)
            }
        }
    }
        }
    }


    suspend fun enrichGames(context: Context, games: List<GameItem>): List<GameItem> = withContext(Dispatchers.Default) {
        if (pathToSystemMap.isEmpty()) return@withContext games
        
        coroutineScope {
            games.map { game ->
                async {
                    val isSubPlaylist = game.playlistName.startsWith("content_") || 
                                      game.playlistName == "Favorites" || 
                                      game.playlistName == "History"
                                      
                    if (isSubPlaylist) {
                        val lookupPath = game.path.replace("\\", "/").lowercase()
                        val mapping = pathToSystemMap[lookupPath]
                        if (mapping != null) {
                            val (realSystem, realLabel) = mapping
                            // RE-ENRICH: Trigger if system name is a helper/generic one, or if label mismatch
                            val needsEnrich = game.system == "Favorites" || game.system == "History" || 
                                            game.system.startsWith("content_") || game.label != realLabel
                            
                            if (needsEnrich) {
                                val thumbnailsDir = getThumbnailsDirectory(context)
                                createGameItem(
                                    context,
                                    PlaylistManager.LplItem(game.path, realLabel, game.corePath, game.coreName, game.crc, game.dbName),
                                    realSystem,
                                    thumbnailsDir,
                                    game.corePath,
                                    game.coreName,
                                    game.preferredOverlay
                                )
                            } else game
                        } else game
                    } else game
                }
            }.awaitAll()
        }
    }

    suspend fun loadGamesByPlaylist(context: Context, playlistName: String): List<GameItem> = withContext(Dispatchers.IO) {
        initializeManagers(context)
        if (playlistCache.containsKey(playlistName)) return@withContext playlistCache[playlistName]!!

        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        val syncDao = database.playlistSyncDao()

        // 1. Resolve LPL metadata (need the path for timestamp check)
        // 1. Resolve LPL metadata (need the path for timestamp check)
        val allPlaylists = PlaylistManager.loadPlaylists(context)
        val playlist = allPlaylists.find { it.name == playlistName }
        
        // LPL Decoupling Main Fix:
        // If no LPL file exists (Direct-DB scan), we MUST return the DB content directly
        // instead of aborting.
        if (playlist == null) {
            val directDbGames = gameDao.getGamesByPlaylistList(playlistName)
            val items = directDbGames.map { mapEntityToItem(context, it) }
            val finalItems = enrichGames(context, items)
            playlistCache[playlistName] = finalItems
            return@withContext finalItems
        }
        
        val lplFile = File(playlist.filePath)

        // 2. Resolve synchronization state
        val syncInfo = syncDao.getSyncInfo(playlistName)
        val currentHash = calculateFileHash(lplFile)
        val dbGames = gameDao.getGamesByPlaylistList(playlistName)

        // SMART SYNC: If DB has games AND hash matches, return immediately
        if (dbGames.isNotEmpty() && syncInfo?.contentHash == currentHash && currentHash != "") {
            val items = dbGames.map { mapEntityToItem(context, it) }
            // No need to enrich if they are all ENRICHED. 
            // Most games should be ENRICHED already. 
            // We only trigger background enrichment for DISCOVERED ones.
            val finalItems = enrichGames(context, items)
            playlistCache[playlistName] = finalItems
            return@withContext finalItems
        }

        // SYNC TRIGGERED: Load from file, enrich, and update DB
        android.util.Log.i("Sync", "Syncing playlist [$playlistName] (Hash changed or first run)")
        val thumbnailsDir = getThumbnailsDirectory(context)

        // 3. Optimization: Determine which games really need RDB enrichment
        val lplItems = playlist.items
        
        // Check which items are NOT ENRICHED in the DB
        val enrichedPaths = dbGames.filter { it.scanStatus == "ENRICHED" }.map { it.path }.toSet()
        val itemsNeedingRdb = lplItems.filter { !enrichedPaths.contains(it.path) }
        
        if (itemsNeedingRdb.isNotEmpty()) {
            val distinctDbs = itemsNeedingRdb
                .map { it.db_name }
                .filter { it.isNotEmpty() }
                .map { it.removeSuffix(".lpl").removeSuffix(".rdb") }
                .toMutableSet()
            
            // Fallback: The playlist name themselves
            distinctDbs.add(playlistName)

            distinctDbs.forEach { db ->
                com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, db)
            }
        }

        val freshItems = coroutineScope {
            playlist.items.map { item ->
                async {
                    createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
                }
            }.awaitAll()
        }
        
        val finalItems = enrichGames(context, freshItems)
        
        // Atomic Persistence
        gameDao.deleteGamesByPlaylist(playlistName)
        gameDao.insertGames(finalItems.map { mapItemToEntity(it) })
        syncDao.updateSyncInfo(com.retroplayarch.browser.retroplay.db.PlaylistSync(playlistName, System.currentTimeMillis(), currentHash))
        
        playlistCache[playlistName] = finalItems
        finalItems
    }

    suspend fun loadContinuePlaying(context: Context): CategorizedHistory = withContext(Dispatchers.IO) {
        val historyGames = loadGamesByPlaylist(context, "content_history")
        val enriched = historyGames.distinctBy { it.path }.take(30).map { game ->
            val savesPair = SaveHelper.scanGameSaves(context, game.path, game.corePath)
            val latestState = savesPair.first.states.firstOrNull()
            game.copy(
                hasSaveState = savesPair.first.states.isNotEmpty() || savesPair.first.saves.isNotEmpty(),
                saveStateThumbnailPath = latestState?.screenshotPath
            )
        }

        val consoles = enriched.filter { it.systemCategory == "CONSOLE" }.take(8)

        val mame = enriched.filter { it.systemCategory == "ARCADE_MAME" }.take(8)

        val fbneo = enriched.filter { it.systemCategory == "ARCADE_FBNEO" }.take(8)

        val hacks = enriched.filter { it.systemCategory == "ARCADE_HACKS" }.take(8)

        val absoluteLast = findAbsoluteLastPlayedGame(context, enriched)

        CategorizedHistory(
            consoles = consoles,
            mame = mame,
            fbneo = fbneo,
            hacks = hacks,
            absoluteLast = absoluteLast ?: enriched.firstOrNull()
        )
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

    private fun getThumbnailsDirectory(context: Context): String {
        cachedThumbnailsDir?.let { return it }
        
        // 1. Try RetroArch Config
        val config = ConfigFile(UserPreferences.getDefaultConfigPath(context))
        val raw = config.getString("thumbnails_directory")
        var path = if (!raw.isNullOrEmpty()) raw.replace("\"", "").trim() else ""
        
        // 2. Try Standard Fallbacks
        if (path.isEmpty() || !File(path).exists()) {
            val root = Environment.getExternalStorageDirectory()
            val candidates = listOf(
                File(root, "RetroArch/thumbnails"),
                File(root, "retroplayarch/thumbnails"),
                File(context.getExternalFilesDir(null), "thumbnails")
            )
            path = candidates.find { it.exists() }?.absolutePath ?: candidates.first().absolutePath
        }
        
        cachedThumbnailsDir = path
        return path
    }

    private fun resolveMediaPaths(game: GameItem, thumbnailsDir: String): GameItem {
        // Prepare base name for media matching (strip archive separators)
        val pathForNaming = if (game.path.contains("#")) game.path.substringBefore("#") else game.path
        val romBaseName = pathForNaming.replace("\\", "/")
            .substringAfterLast("/")
            .substringBeforeLast(".")
            .trim()
        
        val safeRomName = romBaseName.replace(ILLEGAL_CHAR_REGEX, "_")
        val safeLabel = game.label.replace(ILLEGAL_CHAR_REGEX, "_")
        val safeTitle = game.name.replace(ILLEGAL_CHAR_REGEX, "_")
        val resolvedSystem = ThumbnailDownloader.resolveLibretroSystemName(game.system)
        val sysDir = "$thumbnailsDir/$resolvedSystem"
        
        // SYSTEM-AWARE PRIORITY: 
        // - Consoles: Prioritize LABEL (e.g. "Super Mario World (USA)")
        // - Arcade: Prioritize FILENAME (e.g. "sf2")
        val isArcade = game.systemCategory.startsWith("ARCADE")
        
        val boxartCandidates = mutableListOf<String>()
        val snapCandidates = mutableListOf<String>()
        val titleCandidates = mutableListOf<String>()

        if (isArcade) {
            // Arcade: ROM Name First
            boxartCandidates.add("$sysDir/Named_Boxarts/$safeRomName.png")
            if (game.label.isNotEmpty()) boxartCandidates.add("$sysDir/Named_Boxarts/$safeLabel.png")
            
            snapCandidates.add("$sysDir/Named_Snaps/$safeRomName.png")
            if (game.label.isNotEmpty()) snapCandidates.add("$sysDir/Named_Snaps/$safeLabel.png")
            
            titleCandidates.add("$sysDir/Named_Titles/$safeRomName.png")
            if (game.label.isNotEmpty()) titleCandidates.add("$sysDir/Named_Titles/$safeLabel.png")
        } else {
            // Consoles: Label First (Standard RetroArch)
            if (game.label.isNotEmpty()) boxartCandidates.add("$sysDir/Named_Boxarts/$safeLabel.png")
            boxartCandidates.add("$sysDir/Named_Boxarts/$safeRomName.png")
            
            if (game.label.isNotEmpty()) snapCandidates.add("$sysDir/Named_Snaps/$safeLabel.png")
            snapCandidates.add("$sysDir/Named_Snaps/$safeRomName.png")
            
            if (game.label.isNotEmpty()) titleCandidates.add("$sysDir/Named_Titles/$safeLabel.png")
            titleCandidates.add("$sysDir/Named_Titles/$safeRomName.png")
        }

        // Shared Fallback
        boxartCandidates.add("$sysDir/Named_Boxarts/$safeTitle.png")
        snapCandidates.add("$sysDir/Named_Snaps/$safeTitle.png")
        titleCandidates.add("$sysDir/Named_Titles/$safeTitle.png")

        return game.copy(
            imagePath = boxartCandidates.firstOrNull() ?: "",
            screenshotPath = snapCandidates.firstOrNull() ?: "",
            titleScreenPath = titleCandidates.firstOrNull() ?: "",
            thumbnailCandidates = boxartCandidates.distinct().filter { it.isNotEmpty() },
            screenshotCandidates = snapCandidates.distinct().filter { it.isNotEmpty() },
            titleScreenCandidates = titleCandidates.distinct().filter { it.isNotEmpty() }
        )
    }

    private suspend fun createGameItem(
        context: Context, 
        item: PlaylistManager.LplItem, 
        playlistName: String, 
        thumbnailsDir: String, 
        defaultCorePath: String, 
        defaultCoreName: String,
        existingPreferredOverlay: String? = null
    ): GameItem = withContext(Dispatchers.Default) {
        val safePlaylist = StringCache.get(playlistName)
        val cleanPath = item.path.trim().replace("\r", "").replace("\n", "").replace("\\", "/")
        
        // OPTIMIZATION: DB-FIRST
        // Before parsing RDBs or mapping hardware, check if we already have this game ENRICHED in Room
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val cached = dao.getGameByPath(cleanPath)
        
        if (cached != null && cached.scanStatus == "ENRICHED" && !cached.isUserModified) {
            // Return cached version directly, updating only runtime/lastPlayed from LPL if newer
            val itemFromDb = mapEntityToItem(context, cached)
            return@withContext itemFromDb.copy(
                lastPlayed = item.last_played ?: itemFromDb.lastPlayed,
                playCount = item.play_count ?: itemFromDb.playCount,
                runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong()
            )
        }

        // Smart Categorization: Use folder path to correct generic playlist names (like "Nintendo")
        val pathSystemInfo = PlaylistManager.identifySystemFromPath(cleanPath)
        val lplSystem = if (item.db_name.isNotEmpty()) item.db_name.removeSuffix(".lpl").removeSuffix(".rdb").intern() else safePlaylist
        
        val resolvedSystem = if (lplSystem == "Nintendo" || lplSystem == "Consoles" || lplSystem == "Playlists") {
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
            resolveArcadeGame(context, item, cleanPath, romBaseName, resolvedSystem, safePlaylist, thumbnailsDir, defaultCorePath, defaultCoreName, existingPreferredOverlay)
        } else {
            resolveConsoleGame(context, item, cleanPath, resolvedSystem, safePlaylist, thumbnailsDir, defaultCorePath, defaultCoreName, existingPreferredOverlay)
        }
    }

    private suspend fun resolveArcadeGame(
        context: Context, item: PlaylistManager.LplItem, cleanPath: String, romBaseName: String, 
        system: String, playlistName: String, thumbnailsDir: String, 
        defaultCorePath: String, defaultCoreName: String, existingPreferredOverlay: String?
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
        val rdbMeta = if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(dbName, item.label, item.crc) else null

        // 4. MAPPING
        val metaDeveloper = StringCache.get(arcadeMeta?.manufacturer ?: vgdbMeta?.get("developer") ?: rdbMeta?.get("developer") as? String ?: "")
        val metaPublisher = StringCache.get(arcadeMeta?.manufacturer ?: vgdbMeta?.get("publisher") ?: rdbMeta?.get("publisher") as? String ?: "")
        val metaGenre = StringCache.get(vgdbMeta?.get("genre") ?: rdbMeta?.get("genre") as? String ?: "")
        val metaReleased = arcadeMeta?.year.takeIf { !it.isNullOrEmpty() } ?: vgdbMeta?.get("releaseDate") ?: ""
        val metaPlayers = arcadeMeta?.players?.toString()?.takeIf { it != "0" } ?: rdbMeta?.get("users")?.toString() ?: ""
        
        // Description from OpenVGDB is valuable
        val rawDescription = vgdbMeta?.get("description") ?: (rdbMeta?.get("description") as? String) ?: ""
        val metaDescription = StringCache.get(if (rawDescription.length > 300) rawDescription.take(300) + "..." else rawDescription)
        
        // Title Priority: ArcadeMapping > OpenVGDB > RDB > Label
        val rawTitle = arcadeMeta?.name ?: vgdbMeta?.get("name") ?: rdbMeta?.get("name")?.toString() ?: item.label
        val finalTitle = StringCache.get(PlaylistScanner.cleanFilename(rawTitle))

        // 5. UNKNOWN LOGIC (Strict Arcade)
        // If ArcadeMapping is missing, it IS missing. We don't care if OpenVGDB found it (likely a bad match if not in Mapping)
        if (arcadeMeta == null) {
            val filename = cleanPath.substringAfterLast("/").substringAfterLast("\\")
            missingGamesQueue.add(MissingGame(cleanPath, filename, "Arcade ($system)", "No ArcadeMapping entry"))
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
            name = finalTitle, label = item.label, description = metaDescription, path = cleanPath, system = system, playlistName = playlistName,
            corePath = item.core_path.ifEmpty { defaultCorePath }, coreName = item.core_name.ifEmpty { defaultCoreName }, crc = item.crc, dbName = item.db_name,
            developer = metaDeveloper, publisher = metaPublisher, genre = metaGenre, releaseyear = metaReleased.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0, releasemonth = 0, users = metaPlayers,
            lastPlayed = item.last_played ?: "", playCount = item.play_count ?: 0, 
            runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
            arcadeButtons = arcadeMeta?.effectiveCount ?: 0, orientation = arcadeMeta?.orientation ?: "", resolution = arcadeMeta?.resolution ?: "",
            preferredOverlay = existingPreferredOverlay.takeIf { !it.isNullOrEmpty() } ?: run {
                val buttonCount = arcadeMeta?.effectiveCount?.coerceIn(1, 6) ?: 0
                if (buttonCount > 0) {
                    val manufacturer = arcadeMeta?.manufacturer?.lowercase() ?: ""
                    val isNeoGeo = manufacturer.contains("snk") || manufacturer.contains("neo geo") || system.contains("neo geo", ignoreCase = true)
                    
                    val orientation = if (arcadeMeta?.orientation?.lowercase() == "vertical") "portrait" else "landscape"
                    
                    if (isNeoGeo && orientation == "landscape") {
                        "arcade-auto/neogeo.cfg"
                    } else {
                        "arcade-auto/$orientation-${buttonCount}b.cfg"
                    }
                } else ""
            },
            systemCategory = resolvedCategory,
            scanStatus = com.retroplayarch.browser.retroplay.scan.ScanStatus.ENRICHED,
            enrichedAt = System.currentTimeMillis()
        )
        return resolveMediaPaths(game, thumbnailsDir)
    }

    private suspend fun resolveConsoleGame(
        context: Context, item: PlaylistManager.LplItem, cleanPath: String, 
        system: String, playlistName: String, thumbnailsDir: String, 
        defaultCorePath: String, defaultCoreName: String, existingPreferredOverlay: String?
    ): GameItem {
        // 1. CONSOLE PIPELINE: Source of Truth is OpenVGDB (DISABLED BY REQUEST)
        // Disabling OpenVGDB to rely strictly on RDB (which now has CRCs from Scanner)
        val vgdbMeta: Map<String, String>? = null 
        /* 
        val vgdbMeta = if (item.crc.isNotEmpty() && item.crc != "00000000" && item.crc != "DETECT") {
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(item.crc)
        } else if (item.label.isNotEmpty() && item.label.length >= 3) {
            val cleanTitle = item.label.substringBefore("(").substringBefore("[").trim()
            if (cleanTitle.length >= 3) {
                // HYBRID STRATEGY: Try Strict first (Fast), then Fuzzy (Slow but accurate)
                var meta = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(cleanTitle, cleanPath, strict = true)
                if (meta == null) {
                    meta = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(cleanTitle, cleanPath, strict = false)
                }
                meta
            } else null
        } else null
        */
        
        val rawDbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        val dbName = if (rawDbName.isNotEmpty()) rawDbName else playlistName
        
        val rdbMeta = if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(dbName, item.label, item.crc) else null
        
        val rdbDev = rdbMeta?.get("developer") as? String
        val metaDeveloper = StringCache.get(if (!rdbDev.isNullOrEmpty()) rdbDev else vgdbMeta?.get("developer") ?: "")
        
        val rdbPub = rdbMeta?.get("publisher") as? String
        val metaPublisher = StringCache.get(if (!rdbPub.isNullOrEmpty()) rdbPub else vgdbMeta?.get("publisher") ?: "")
        
        val rdbGenre = rdbMeta?.get("genre") as? String
        val metaGenre = StringCache.get(if (!rdbGenre.isNullOrEmpty()) rdbGenre else vgdbMeta?.get("genre") ?: "")
        
        // RDB Dates are usually split: Year (2020) / Month (1-12)
        val rdbYear = rdbMeta?.get("releaseyear")?.toString()?.toIntOrNull() ?: 0
        val metaReleased = if (rdbYear > 0) {
            val rdbMonth = rdbMeta?.get("releasemonth")?.toString()?.toIntOrNull() ?: 1
            "$rdbYear-${rdbMonth.toString().padStart(2, '0')}"
        } else {
             vgdbMeta?.get("releaseDate") ?: ""
        }

        // RDB Players is "users" (e.g. "1-2"), OpenVGDB is "players"
        val rdbUsers = rdbMeta?.get("users")?.toString()
        val metaPlayers = if (!rdbUsers.isNullOrEmpty()) rdbUsers else vgdbMeta?.get("players")?.toString() ?: ""
        
        // Description: OpenVGDB Priority (RDB descriptions are often empty or poor)
        // We use RDB description ONLY if OpenVGDB is missing AND RDB has a description
        val vgdbDesc = vgdbMeta?.get("description")
        val rawDescription = if (!vgdbDesc.isNullOrEmpty()) vgdbDesc else (rdbMeta?.get("description") as? String) ?: ""
        val metaDescription = StringCache.get(if (rawDescription.length > 300) rawDescription.take(300) + "..." else rawDescription)
        
        // Priority: RDB > OpenVGDB > Label
        val rdbName = rdbMeta?.get("name")?.toString()
        val rawTitle = if (!rdbName.isNullOrEmpty()) rdbName else (vgdbMeta?.get("name") ?: item.label)
        val finalTitle = StringCache.get(PlaylistScanner.cleanFilename(rawTitle))
        
        // 2. UNKNOWN LOGIC (Console)
        if (vgdbMeta == null && rdbMeta == null) {
            val filename = cleanPath.substringAfterLast("/").substringAfterLast("\\")
            missingGamesQueue.add(MissingGame(cleanPath, filename, system, "No OpenVGDB/RDB match"))
        }

        val game = GameItem(
            name = finalTitle, label = item.label, description = metaDescription, path = cleanPath, system = system, playlistName = playlistName,
            corePath = item.core_path.ifEmpty { defaultCorePath }, coreName = item.core_name.ifEmpty { defaultCoreName }, crc = item.crc, dbName = item.db_name,
            developer = metaDeveloper, publisher = metaPublisher, genre = metaGenre, releaseyear = rdbYear, releasemonth = (rdbMeta?.get("releasemonth")?.toString()?.toIntOrNull() ?: 0), users = metaPlayers,
            serial = (rdbMeta?.get("serial") as? String) ?: "",
            md5 = (rdbMeta?.get("md5") as? String) ?: "",
            sha1 = (rdbMeta?.get("sha1") as? String) ?: "",
            franchise = (rdbMeta?.get("franchise") as? String) ?: "",
            origin = (rdbMeta?.get("origin") as? String) ?: "",
            lastPlayed = item.last_played ?: "", playCount = item.play_count ?: 0, 
            runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
            arcadeButtons = 0, orientation = "", resolution = "",
            preferredOverlay = existingPreferredOverlay ?: "",
            systemCategory = "CONSOLE",
            scanStatus = if (rdbMeta != null || vgdbMeta != null) com.retroplayarch.browser.retroplay.scan.ScanStatus.ENRICHED else com.retroplayarch.browser.retroplay.scan.ScanStatus.DISCOVERED,
            enrichedAt = if (rdbMeta != null || vgdbMeta != null) System.currentTimeMillis() else 0
        )
        return resolveMediaPaths(game, thumbnailsDir)
    }

    suspend fun refreshUiData(context: Context) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val database = GameDatabase.getDatabase(context)
            val dao = database.gameDao()
            
            // Just reload the flow from DB
            val allEntities = dao.getAllGamesList()
            val allItems = withContext(Dispatchers.Default) {
                // Batch processing for mapping to avoid thread thrashing
                allEntities.chunked(500).flatMap { chunk ->
                    chunk.map { mapEntityToItem(context, it) }
                }
            }
            
            pathToSystemMap.clear()
            allItems.forEach { item ->
                if (!item.playlistName.startsWith("content_")) {
                    val normPath = item.path.replace("\\", "/").lowercase()
                    pathToSystemMap[normPath] = Pair(item.system, item.label)
                }
            }
            
            val deduplicated = allItems
                .sortedWith(compareBy<GameItem> { it.systemCategory == "CONSOLE" }.thenByDescending { it.system.length })
                .distinctBy { it.path }
            
            _allGamesFlow.value = deduplicated
            cachedAllGames = deduplicated
        }
    }

    fun mapItemToEntity(i: GameItem) = GameEntity(
        path = i.path, name = i.name, label = i.label, system = i.system, playlistName = i.playlistName, corePath = i.corePath, coreName = i.coreName, crc = i.crc, dbName = i.dbName,
        developer = i.developer, publisher = i.publisher, genre = i.genre, releaseyear = i.releaseyear, releasemonth = i.releasemonth, users = i.users, description = i.description,
        playCount = i.playCount, runtimeTotalSeconds = i.runtimeTotalSeconds, lastPlayed = i.lastPlayed,
        serial = i.serial, md5 = i.md5, sha1 = i.sha1, franchise = i.franchise, origin = i.origin,
        arcadeButtons = i.arcadeButtons, orientation = i.orientation, resolution = i.resolution, preferredOverlay = i.preferredOverlay,
        isUserModified = i.isUserModified, systemCategory = i.systemCategory,
        scanStatus = i.scanStatus.name, discoveredAt = i.discoveredAt, enrichedAt = i.enrichedAt
    )

    fun mapEntityToItem(context: Context, e: GameEntity): GameItem {
        val thumbnailsDir = getThumbnailsDirectory(context)
        val item = GameItem(
            name = e.name, label = e.label, description = e.description, path = e.path, system = e.system, corePath = e.corePath, coreName = e.coreName, crc = e.crc, dbName = e.dbName,
            playlistName = e.playlistName, 
            developer = e.developer, publisher = e.publisher, genre = e.genre, releaseyear = e.releaseyear, releasemonth = e.releasemonth, users = e.users,
            serial = e.serial, md5 = e.md5, sha1 = e.sha1, franchise = e.franchise, origin = e.origin,
            playCount = e.playCount, runtimeTotalSeconds = e.runtimeTotalSeconds, lastPlayed = e.lastPlayed,
            arcadeButtons = e.arcadeButtons, orientation = e.orientation, resolution = e.resolution, preferredOverlay = e.preferredOverlay,
            isUserModified = e.isUserModified, systemCategory = e.systemCategory,
            scanStatus = try { com.retroplayarch.browser.retroplay.scan.ScanStatus.valueOf(e.scanStatus) } catch(e: Exception) { com.retroplayarch.browser.retroplay.scan.ScanStatus.ENRICHED },
            discoveredAt = e.discoveredAt, enrichedAt = e.enrichedAt
        )
        return resolveMediaPaths(item, thumbnailsDir)
    }
}
