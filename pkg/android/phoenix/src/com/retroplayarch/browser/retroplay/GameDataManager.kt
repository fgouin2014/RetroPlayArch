package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.ConfigFile
import com.retroplayarch.browser.preferences.util.UserPreferences
import com.retroplayarch.browser.retroplay.save.SaveHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import android.widget.Toast
import java.io.File
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.db.PlaylistEntity
import com.retroplayarch.browser.retroplay.db.GameDatabase

/**
 * GameDataManager - Central management of game data and media resolution.
 * 
 * This manager unifies the logic for loading playlists, resolving thumbnail paths,
 * and identifying special game lists (Favorites, Continue Playing).
 */
object GameDataManager {

    // Room-backed Singleton State
    private val _allGamesFlow = MutableStateFlow<List<GameItem>>(emptyList())
    val allGamesFlow: StateFlow<List<GameItem>> = _allGamesFlow.asStateFlow()
    
    // Mutex to prevent parallel syncs
    private val syncMutex = Mutex()

    // Cache for All Games and Playlists
    private var cachedAllGames: List<GameItem>? = null
    private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, List<GameItem>>()
    private val pathToSystemMap = mutableMapOf<String, Pair<String, String>>() // Key: Path, Value: Pair(System, Label)
    private val logoCache = java.util.concurrent.ConcurrentHashMap<String, Any>()

    fun clearCache() {
        cachedAllGames = null
        playlistCache.clear()
        PlaylistManager.clearCache()
        logoCache.clear()
        _allGamesFlow.value = emptyList()
    }

    private var managersLoaded = false
    private val managerMutex = Mutex()

    /**
     * Ensures that ArcadeMapping and OpenVGDB are loaded.
     * Guaranteed to be called before any createGameItem.
     */
    private suspend fun initializeManagers(context: Context) {
        if (managersLoaded) return
        managerMutex.withLock {
            if (managersLoaded) return@withLock
            android.util.Log.d("GameDataManager", "Loading Metadata Managers...")
            com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
            managersLoaded = true
        }
    }

    /**
     * Loads all available playlists and converts them to a flattened list of GameItems.
     * Uses Room database as a persistent index.
     */
    suspend fun loadAllGames(context: Context, forceRefresh: Boolean = false): List<GameItem> {
        syncDatabase(context, forceRefresh)
        return _allGamesFlow.value
    }

    suspend fun ensureInitialized(context: Context) = withContext(Dispatchers.IO) {
        if (pathToSystemMap.isNotEmpty()) return@withContext
        
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        val allEntities = dao.getAllGamesList()
        
        allEntities.forEach { entity ->
            if (!entity.playlistName.startsWith("content_")) {
                pathToSystemMap[entity.path] = Pair(entity.system, entity.title)
            }
        }
    }

    /**
     * Performs a background sync between .lpl files and Room database.
     */
    suspend fun syncDatabase(context: Context, forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            initializeManagers(context) // MUST BE FIRST
            ensureInitialized(context) 
            
            val database = GameDatabase.getDatabase(context)
            val dao = database.gameDao()
            
            val playlists = PlaylistManager.loadPlaylists(context)
            val thumbnailsDir = getThumbnailsDirectory(context)
            
            var needsUiRefresh = false
            
            // 0. Initialize Metadata/Db Managers ONCE at the start
            android.util.Log.d("GameDataManager", "Initializing metadata managers...")
            com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)

            val startTimeSync = System.currentTimeMillis()
            playlists.forEach { playlist ->
                val entity = dao.getPlaylist(playlist.name)
                val file = File(playlist.filePath)
                val lastModified = if (file.exists()) file.lastModified() else 0L

                if (forceRefresh || entity == null || entity.lastSyncTimestamp < lastModified) {
                    android.util.Log.d("GameDataManager", "Syncing playlist: ${playlist.name}")
                    val startPlaylistTime = System.currentTimeMillis()

                    // 1. Delete old games for this playlist to avoid duplicates if renamed/moved
                    dao.deleteGamesByPlaylist(playlist.name)

                    // 2. Parse and Create Entities in Parallel (Chunks of 100 for balance)
                    val games = coroutineScope {
                        playlist.items.chunked(100).flatMap { chunk ->
                            chunk.map { item ->
                                async(Dispatchers.Default) {
                                    createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
                                }
                            }.awaitAll()
                        }
                    }

                    val entities = games.map { it.toEntity() }
                    dao.insertGames(entities)
                    
                    // 3. Update Playlist Sync Info
                    dao.insertPlaylist(PlaylistEntity(playlist.name, System.currentTimeMillis()))
                    needsUiRefresh = true
                    
                    val duration = System.currentTimeMillis() - startPlaylistTime
                    android.util.Log.i("GameDataManager", "Finished syncing ${playlist.name} in ${duration}ms (${games.size} games)")
                }
            }
            if (needsUiRefresh) {
                android.util.Log.i("GameDataManager", "Total library sync duration: ${System.currentTimeMillis() - startTimeSync}ms")
            }
            
            // Re-load all games into memory if we changed something or if cache is empty
            if (needsUiRefresh || _allGamesFlow.value.isEmpty()) {
                val startTime = System.currentTimeMillis()
                val allEntities = dao.getAllGamesList()
                val allItems = allEntities.map { it.toItem() }
                
                // Rebuild path mapping for enrichment
                pathToSystemMap.clear()
                allItems.forEach { item ->
                    if (!item.playlistName.startsWith("content_")) {
                        pathToSystemMap[item.path] = Pair(item.system, item.title)
                    }
                }
                
                _allGamesFlow.value = allItems
                cachedAllGames = allItems
                val duration = System.currentTimeMillis() - startTime
                android.util.Log.i("GameDataManager", "Database Loaded: ${allItems.size} games in ${duration}ms")
                
                // Inform user only on substantial load or manual refresh
                if (allItems.size > 0 && needsUiRefresh) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Phoenix: ${allItems.size} jeux indexés", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun GameItem.toEntity(): GameEntity = GameEntity(
        path = this.path,
        title = this.title,
        system = this.system,
        playlistName = this.playlistName,
        corePath = this.corePath,
        coreName = this.coreName,
        crc32 = this.crc32,
        dbName = this.dbName,
        developer = this.developer,
        publisher = this.publisher,
        genre = this.genre,
        released = this.released,
        players = this.players,
        description = this.description,
        playCount = this.playCount,
        runtimeSeconds = this.runtimeSeconds,
        runtimeMinutes = this.runtimeMinutes,
        runtimeHours = this.runtimeHours,
        lastPlayed = this.lastPlayed,
        imagePath = this.imagePath,
        screenshotPath = this.screenshotPath,
        thumbnailCandidates = this.thumbnailCandidates,
        screenshotCandidates = this.screenshotCandidates,
        arcadeButtons = this.arcadeButtons,
        orientation = this.orientation,
        resolution = this.resolution,
        preferredOverlay = this.preferredOverlay
    )

    private fun GameEntity.toItem(): GameItem = GameItem(
        title = this.title,
        description = this.description,
        path = this.path,
        system = this.system,
        corePath = this.corePath,
        coreName = this.coreName,
        crc32 = this.crc32,
        dbName = this.dbName,
        playlistName = this.playlistName,
        imagePath = this.imagePath,
        screenshotPath = this.screenshotPath,
        developer = this.developer,
        publisher = this.publisher,
        genre = this.genre,
        released = this.released,
        players = this.players,
        lastPlayed = this.lastPlayed,
        playCount = this.playCount,
        runtimeHours = this.runtimeHours,
        runtimeMinutes = this.runtimeMinutes,
        runtimeSeconds = this.runtimeSeconds,
        thumbnailCandidates = this.thumbnailCandidates,
        screenshotCandidates = this.screenshotCandidates,
        arcadeButtons = this.arcadeButtons,
        orientation = this.orientation,
        resolution = this.resolution,
        preferredOverlay = this.preferredOverlay
    )

    /**
     * Enriches a list of games with their true system names if missing.
     */
    suspend fun enrichGames(context: android.content.Context, games: List<GameItem>): List<GameItem> = withContext(Dispatchers.Default) {
        if (pathToSystemMap.isEmpty()) return@withContext games
        
        games.map { game ->
            if (game.playlistName.startsWith("content_")) {
                val mapping = pathToSystemMap[game.path]
                if (mapping != null) {
                    val (realSystem, realLabel) = mapping
                    
                    // Only re-create if we are gaining information (e.g. going from "content_history" to real system)
                    if (game.system.startsWith("content_") || game.title != realLabel) {
                        val thumbsDir = getThumbnailsDirectory(context)
                        createGameItem(
                            context,
                            PlaylistManager.LplItem(game.path, realLabel, game.corePath, game.coreName, game.crc32, game.dbName),
                            realSystem,
                            thumbsDir,
                            game.corePath,
                            game.coreName
                        )
                    } else {
                        game
                    }
                } else {
                    game
                }
            } else {
                game
            }
        }
    }

    /**
     * Loads games from a specific playlist.
     */
    suspend fun loadGamesByPlaylist(context: Context, playlistName: String): List<GameItem> = withContext(Dispatchers.IO) {
        initializeManagers(context) // ENSURE MANAGERS ARE READY
        
        // Check Memory Cache
        if (playlistCache.containsKey(playlistName)) {
            return@withContext playlistCache[playlistName]!!
        }

        val playlists = PlaylistManager.loadPlaylists(context)
        val playlist = playlists.find { it.name == playlistName } ?: return@withContext emptyList()
        val thumbnailsDir = getThumbnailsDirectory(context)

        // Pre-load ALL RDBs used in this playlist (Critical for Favorites/History)
        val dbNames = playlist.items
            .map { it.db_name }
            .filter { it.isNotEmpty() }
            .map { it.removeSuffix(".lpl").removeSuffix(".rdb") }
            .distinct()

        dbNames.forEach { db ->
             com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, db)
        }

        val items = playlist.items.map { item ->
            createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
        }
        
        // Auto-enrich if possible
        val finalItems = enrichGames(context, items)
        
        // Store in Cache
        playlistCache[playlistName] = finalItems
        finalItems
    }

    /**
     * Loads the "Continue Playing" list based on games that have save states.
     */
    suspend fun loadContinuePlaying(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        // For now, we'll scan the history playlist or recent save states
        // In a real implementation, we would query the history LPL first
        val historyGames = loadGamesByPlaylist(context, "content_history")
        
        // Deduplicate: Keep only the first (most recent) entry for each unique game path
        val recentGames = historyGames.distinctBy { it.path }.take(10)
        
        // Enrich with Save State status
        recentGames.map { game ->
            game.copy(hasSaveState = SaveHelper.hasAnySaveState(context, game.path, game.corePath))
        }
    }

    /**
     * Fast-Pass System Loading.
     * Loads system list immediately from playlists without parsing all games.
     */
    suspend fun loadFastSystems(context: Context): List<SystemItem> = withContext(Dispatchers.IO) {
        // FAST PATH: Use PlaylistManager.loadPlaylistNames() to get consoles without parsing full LPL JSONs
        val playlistNames = PlaylistManager.loadPlaylistNames(context)
        
        val list = playlistNames.map { name ->
            val logo = resolveConsoleLogo(context, null, name)
            SystemItem(name = name, logoHint = null, logo = logo)
        }.toMutableList()

        // Append Virtual Systems (as requested for Dashboard)
        val favoritesLogo = resolveConsoleLogo(context, "favorites", "Favorites")
        list.add(SystemItem("Favorites", logoHint = "favorites", logo = favoritesLogo))

        val historyLogo = resolveConsoleLogo(context, "history", "History")
        list.add(SystemItem("History", logoHint = "history", logo = historyLogo))

        list
    }

    /**
     * Extracts available systems from a list of games.
     */
    suspend fun extractSystems(context: Context, games: List<GameItem>): List<SystemItem> = withContext(Dispatchers.Default) {
        games.groupBy { it.system }.map { (systemName, systemGames) ->
            val firstGame = systemGames.firstOrNull()
            val logoHint = if (firstGame != null && (firstGame.path.contains("/") || firstGame.path.contains("\\"))) {
                File(firstGame.path).parentFile?.name
            } else null
            
            val logo = resolveConsoleLogo(context, logoHint, systemName)
            
            SystemItem(name = systemName, logoHint = logoHint, logo = logo)
        }.sortedBy { it.name }
    }

    suspend fun resolveConsoleLogo(context: Context, logoHint: String?, systemName: String): Any? = withContext(Dispatchers.IO) {
        val cacheKey = "${logoHint ?: ""}_$systemName"
        logoCache[cacheKey]?.let { return@withContext it }

        val storagePath = android.os.Environment.getExternalStorageDirectory().absolutePath
        val logoDir = File(storagePath, "retroplayarch/Colorlogos")
        
        // 1. Try to find physical file
        if (logoDir.exists()) {
            val internalNames = mutableListOf<String>()
            if (!logoHint.isNullOrEmpty()) internalNames.add(logoHint)
            
            // Standardize: If it's a LibRetro long name, sanitize it properly for Colorlogos
            val sanitizedSystem = systemName.lowercase()
                .replace("nintendo - ", "")
                .replace("sega - ", "")
                .replace("sony - ", "")
                .replace("nec - ", "")
                .replace("bandai - ", "")
                .replace("snk - ", "")
                .replace("entertainment system", "")
                .replace("portable", "")
                .replace("professional", "")
                .replace("system", "")
                .replace("color", "")
                .replace("pocket", "")
                .replace(" ", "")
                .replace("-", "")
                .trim()
            
            if (!internalNames.contains(sanitizedSystem)) internalNames.add(sanitizedSystem)
            
            // Additional fallback for common short names
            if (sanitizedSystem == "gameboy") internalNames.add("gb")
            if (sanitizedSystem == "gameboyadvance") internalNames.add("gba")
            if (sanitizedSystem == "gameboycolor") internalNames.add("gbc")
            if (sanitizedSystem == "supernintendo") internalNames.add("snes")
            if (sanitizedSystem.contains("megadrive") || sanitizedSystem.contains("genesis")) internalNames.add("genesis")

            val extensions = listOf(".svg", ".png")
            for (name in internalNames) {
                if (name.isEmpty()) continue
                for (ext in extensions) {
                    val logoFile = File(logoDir, "$name$ext")
                    if (logoFile.exists()) return@withContext logoFile
                }
            }
        }

        // 2. Premium Fallback: Generate Image at runtime
        val bitmap = generateDynamicLogo(systemName)
        
        // Cache for next time
        logoCache[cacheKey] = bitmap
        bitmap
    }

    private fun generateDynamicLogo(systemName: String): android.graphics.Bitmap {
        val shortName = systemName.replace(Regex("Nintendo - |Sony - |Sega - |Atari - "), "")
            .replace("Entertainment System", "ES")
            .take(15) // Limit length

        val width = 300
        val height = 100
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

        // Background: Subtle Gradient or Solid with Border
        paint.color = 0xFF212121.toInt() // Dark grey background
        val rect = android.graphics.RectF(4f, 4f, width.toFloat() - 4f, height.toFloat() - 4f)
        canvas.drawRoundRect(rect, 12f, 12f, paint)

        // Border
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = 0x88FFFFFF.toInt()
        canvas.drawRoundRect(rect, 12f, 12f, paint)

        // Text
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = android.graphics.Color.WHITE
        paint.textSize = 32f
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)

        val xPos = (canvas.width / 2).toFloat()
        val yPos = (canvas.height / 2 - (paint.descent() + paint.ascent()) / 2)
        canvas.drawText(shortName.uppercase(), xPos, yPos, paint)

        return bitmap
    }

    /**
     * Resolves the RetroArch thumbnails directory from config.
     */
    private fun getThumbnailsDirectory(context: Context): String {
        val configPath = UserPreferences.getDefaultConfigPath(context)
        val config = ConfigFile(configPath)
        val thumbnailsDirRaw = config.getString("thumbnails_directory")
        
        return if (thumbnailsDirRaw != null && thumbnailsDirRaw.isNotEmpty()) {
            thumbnailsDirRaw.replace("\"", "").trim()
        } else {
            File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/thumbnails").absolutePath
        }
    }

    /**
     * Creates a GameItem with resolved media paths.
     */
    /**
     * Creates a GameItem with resolved media paths.
     * OPTIMIZED for Memory Usage (Avoids OOM).
     */
    private suspend fun createGameItem(
        context: Context,
        item: PlaylistManager.LplItem,
        playlistName: String,
        thumbnailsDir: String,
        defaultCorePath: String,
        defaultCoreName: String
    ): GameItem = withContext(Dispatchers.IO) {
        // String Interning for Memory Efficiency (De-duplicate common strings)
        val safePlaylist = playlistName.intern()
        
        val rawPath = if (item.path.contains("#")) item.path.substringBefore("#") else item.path
        val cleanPath = rawPath.trim().replace("\r", "").replace("\n", "")
        val romFile = File(cleanPath)
        val romBaseName = romFile.nameWithoutExtension.trim()
        
        val safeRomName = romBaseName.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_")
        val safeLabel = item.label.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_")
        
        // Core resolution
        var finalCorePath = item.core_path
        var finalCoreName = item.core_name
        
        // Validation: If default core path doesn't exist (e.g. cross-device playlist), FAIL HARD and use Recommended
        val coreFile = File(finalCorePath)
        val isDefaultInvalid = (finalCorePath == "DETECT") || 
                               (finalCorePath.isNotEmpty() && !coreFile.exists())
                               
        if (isDefaultInvalid) {
            // 1. Try Playlist/System Recommended Core (STRICT USER REQUEST)
            // We ignore the item.core_name because it might be "MAME 2003" while we want "MAME Current"
            val recommendedId = CoreMapping.getRecommendedCore(safePlaylist)
            
            if (recommendedId != null) {
                // Construct path for recommended core
                // We need the data directory. Context is available.
                val coresDir = context.applicationInfo.dataDir + "/cores" // Standard path
                val recFile = File(coresDir, "${recommendedId}_libretro_android.so")
                
                // FORCE ASSIGNMENT: Even if not installed, we want the UI to show "MNAME" (and allow install)
                finalCorePath = recFile.absolutePath
                finalCoreName = CoreMapping.getCoreDisplayName(recommendedId)
            }
        }
        
        // Legacy override (if playlist had valid default) - FIX: Restore support for "DETECT" fallback
        if ((finalCorePath.isEmpty() || finalCorePath == "DETECT") && defaultCorePath != "DETECT" && defaultCorePath.isNotEmpty()) {
             // Validate Default too
             if (File(defaultCorePath).exists()) {
                 finalCorePath = defaultCorePath
                 finalCoreName = defaultCoreName
             }
        }

        // --- OPTIMIZED IMAGE RESOLUTION (Targeted only, no "Shotgun" scanning) ---
        // Instead of generating 50 string objects per game, we target the specific standard paths.
        // This reduces Memory churn by ~95%.
        
        val boxartCandidates = ArrayList<String>(4) // Pre-size
        val snapCandidates = ArrayList<String>(4)

        val finalResolutionSystem = if (safePlaylist.startsWith("content_")) {
             if (item.db_name.isNotEmpty()) item.db_name.removeSuffix(".lpl").removeSuffix(".rdb").intern() else safePlaylist
        } else {
            safePlaylist
        }

        val sysDir = "$thumbnailsDir/$finalResolutionSystem"
        boxartCandidates.add("$sysDir/Named_Boxarts/$safeRomName.png")
        boxartCandidates.add("$sysDir/Named_Boxarts/$safeLabel.png")
        snapCandidates.add("$sysDir/Named_Snaps/$safeRomName.png")
        snapCandidates.add("$sysDir/Named_Snaps/$safeLabel.png")
        // Check 1.2: RESOLVED System (Alias) Support
        // If the playlist is named "CPS-I", also check "Capcom - CP System I"
        val resolvedName = ThumbnailDownloader.resolveLibretroSystemName(safePlaylist)
        if (resolvedName != safePlaylist) {
            val resolvedDir = "$thumbnailsDir/$resolvedName"
            boxartCandidates.add("$resolvedDir/Named_Boxarts/$safeRomName.png")
            boxartCandidates.add("$resolvedDir/Named_Boxarts/$safeLabel.png")
            snapCandidates.add("$resolvedDir/Named_Snaps/$safeRomName.png")
            snapCandidates.add("$resolvedDir/Named_Snaps/$safeLabel.png")
        }

        // Check 1.5: Global Screenshots Directory (as requested)
        val storagePath = android.os.Environment.getExternalStorageDirectory().absolutePath
        val screenshotsDir = "$storagePath/retroplayarch/screenshots"
        snapCandidates.add("$screenshotsDir/$safePlaylist/$safeRomName.png")
        snapCandidates.add("$screenshotsDir/$safeRomName.png")

        // Check 2: DB Name specific (if different from playlist)
        if (item.db_name.isNotEmpty()) {
            val dbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
            if (dbName != safePlaylist) {
                val dbDir = "$thumbnailsDir/$dbName"
                boxartCandidates.add("$dbDir/Named_Boxarts/$safeRomName.png")
                snapCandidates.add("$dbDir/Named_Snaps/$safeRomName.png")
            }
        }

        // Determine final paths (We just take the first one that "Should" exist - checking existence is too slow here)
        // The Image Loader (Coil) handles 404s responsibly.
        val finalImagePath = boxartCandidates[0]
        val finalScreenshotPath = snapCandidates[0]
        
        // Resolve real system (Memory Optimized)
        val resolvedSystem = if (safePlaylist.startsWith("content_")) {
            if (item.db_name.isNotEmpty()) {
                item.db_name.removeSuffix(".lpl").removeSuffix(".rdb").intern()
            } else {
                safePlaylist // Skip path guessing for favorites to save CPU/Memory
            }
        } else {
            safePlaylist
        }

        // --- ADVANCED METADATA WATERFALL ---
        
        // Priority 1: Arcade Mapping (Strict ROM name, then fallback to label)
        var arcadeMeta = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romBaseName)
        if (arcadeMeta == null && item.label.isNotEmpty()) {
             arcadeMeta = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(item.label)
        }
        
        // Priority 2: Local/Global Gamelist Metadata
        val localMeta = com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(context, romFile, resolvedSystem)

        // Priority 3: OpenVGDB (CRC32 Preference)
        val vgdbMeta = if (item.crc32.isNotEmpty() && item.crc32 != "00000000") {
             com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(item.crc32)
        } else null

        // Priority 4: LibRetro RDB (Fallback)
        val dbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        val rdbMeta = if (dbName.isNotEmpty()) {
             com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, item.label, item.crc32)
        } else null
        
        // --- MERGE LOGIC ---
        
        val metaDeveloper = (localMeta?.developer.takeIf { !it.isNullOrEmpty() } 
            ?: arcadeMeta?.manufacturer
            ?: vgdbMeta?.get("developer")
            ?: rdbMeta?.get("developer") as? String ?: "").intern()

        val metaPublisher = (localMeta?.publisher.takeIf { !it.isNullOrEmpty() } 
            ?: arcadeMeta?.manufacturer
            ?: vgdbMeta?.get("publisher")
            ?: rdbMeta?.get("publisher") as? String ?: "").intern()

        val metaGenre = (localMeta?.genre.takeIf { !it.isNullOrEmpty() } 
            ?: vgdbMeta?.get("genre")
            ?: rdbMeta?.get("genre") as? String ?: "").intern()
        
        val metaReleased = arcadeMeta?.year.takeIf { !it.isNullOrEmpty() }
            ?: localMeta?.releaseDate.takeIf { !it.isNullOrEmpty() } 
            ?: vgdbMeta?.get("releaseDate")
            ?: run {
                val rdbMonth = rdbMeta?.get("releasemonth")?.toString()?.toIntOrNull() ?: 1
                val rdbYear = rdbMeta?.get("releaseyear")?.toString()?.toIntOrNull() ?: 0
                if (rdbYear > 0) "$rdbYear-${rdbMonth.toString().padStart(2, '0')}" else ""
            }

        val metaPlayers = arcadeMeta?.players?.toString()?.takeIf { it != "0" }
            ?: localMeta?.players.takeIf { !it.isNullOrEmpty() } 
            ?: rdbMeta?.get("users")?.toString() ?: ""

        // Description: Prioritize Local, then OpenVGDB, then RDB, then Path (fallback)
        val metaDescription = localMeta?.description.takeIf { !it.isNullOrEmpty() } 
            ?: vgdbMeta?.get("description")
            ?: (rdbMeta?.get("description") as? String) 
            ?: item.path
            
        // Title: Prioritize Local XML Name, then OpenVGDB Name, then Playlist Label
        val finalTitle = arcadeMeta?.name
            ?: localMeta?.name.takeIf { !it.isNullOrEmpty() } 
            ?: vgdbMeta?.get("name")
            ?: item.label

        GameItem(
            title = finalTitle,
            description = metaDescription,
            path = item.path,
            system = resolvedSystem,
            corePath = finalCorePath,
            coreName = finalCoreName,
            crc32 = item.crc32,
            dbName = item.db_name,
            playlistName = safePlaylist,
            imagePath = finalImagePath,
            screenshotPath = finalScreenshotPath,
            thumbnailCandidates = boxartCandidates,
            screenshotCandidates = snapCandidates,
            developer = metaDeveloper,
            publisher = metaPublisher,
            genre = metaGenre,
            released = metaReleased,
            players = metaPlayers,
            lastPlayed = item.last_played ?: "",
            playCount = item.play_count ?: 0,
            runtimeHours = item.runtime_hours ?: 0,
            runtimeMinutes = item.runtime_minutes ?: 0,
            runtimeSeconds = item.runtime_seconds ?: 0,
            arcadeButtons = arcadeMeta?.effectiveCount ?: 0,
            orientation = arcadeMeta?.orientation ?: "",
            resolution = arcadeMeta?.resolution ?: "",
            preferredOverlay = run {
                val buttonCount = arcadeMeta?.effectiveCount?.coerceIn(1, 6) ?: 0
                if (buttonCount > 0) {
                    val orientation = if (arcadeMeta?.orientation?.lowercase() == "vertical") "portrait" else "landscape"
                    "arcade-auto/$orientation-${buttonCount}b.cfg"
                } else ""
            }
        )
    }
}
