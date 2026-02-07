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
import android.os.Environment
import java.io.File
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.db.PlaylistEntity
import com.retroplayarch.browser.retroplay.db.GameDatabase

/**
 * GameDataManager - Central management of game data and media resolution.
 */
object GameDataManager {

    private val _allGamesFlow = MutableStateFlow<List<GameItem>>(emptyList())
    val allGamesFlow: StateFlow<List<GameItem>> = _allGamesFlow.asStateFlow()
    
    private val syncMutex = Mutex()
    private var cachedAllGames: List<GameItem>? = null
    private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, List<GameItem>>()
    private val pathToSystemMap = mutableMapOf<String, Pair<String, String>>() 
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

    private suspend fun initializeManagers(context: Context) {
        if (managersLoaded) return
        managerMutex.withLock {
            if (managersLoaded) return@withLock
            com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
            managersLoaded = true
        }
    }

    suspend fun loadAllGames(context: Context, forceRefresh: Boolean = false): List<GameItem> {
        syncDatabase(context, forceRefresh)
        return _allGamesFlow.value
    }

    suspend fun getGameItemByPath(context: Context, path: String): GameItem? = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val dao = database.gameDao()
        dao.getGameByPath(path)?.let { mapEntityToItem(context, it) }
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

    suspend fun syncDatabase(context: Context, forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            initializeManagers(context)
            ensureInitialized(context) 
            
            val database = GameDatabase.getDatabase(context)
            val dao = database.gameDao()
            
            val playlists = PlaylistManager.loadPlaylists(context)
            val thumbnailsDir = getThumbnailsDirectory(context)
            
            var needsUiRefresh = false
            val concurrencySemaphore = Semaphore(8)

            playlists.forEach { playlist ->
                val entity = dao.getPlaylist(playlist.name)
                val file = File(playlist.filePath)
                val lastModified = if (file.exists()) file.lastModified() else 0L

                if (forceRefresh || entity == null || entity.lastSyncTimestamp < lastModified) {
                    dao.deleteGamesByPlaylist(playlist.name)

                    val games: List<GameItem> = coroutineScope {
                        playlist.items.map { item ->
                            async(Dispatchers.Default) {
                                concurrencySemaphore.acquire()
                                try {
                                    createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
                                } finally {
                                    concurrencySemaphore.release()
                                }
                            }
                        }.awaitAll()
                    }

                    val entities = games.map { mapItemToEntity(it) }
                    dao.insertGames(entities)
                    dao.insertPlaylist(PlaylistEntity(playlist.name, System.currentTimeMillis()))
                    needsUiRefresh = true
                }
            }
            
            if (needsUiRefresh || _allGamesFlow.value.isEmpty()) {
                val allEntities = dao.getAllGamesList()
                val allItems = withContext(Dispatchers.Default) {
                    allEntities.map { mapEntityToItem(context, it) }
                }
                
                pathToSystemMap.clear()
                allItems.forEach { item ->
                    if (!item.playlistName.startsWith("content_")) {
                        pathToSystemMap[item.path] = Pair(item.system, item.title)
                    }
                }
                
                _allGamesFlow.value = allItems
                cachedAllGames = allItems
                
                if (allItems.isNotEmpty() && needsUiRefresh) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Phoenix: ${allItems.size} jeux indexés", Toast.LENGTH_SHORT).show()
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
                    if (game.playlistName.startsWith("content_")) {
                        val mapping = pathToSystemMap[game.path]
                        if (mapping != null) {
                            val (realSystem, realLabel) = mapping
                            if (game.system.startsWith("content_") || game.title != realLabel) {
                                val thumbnailsDir = getThumbnailsDirectory(context)
                                createGameItem(
                                    context,
                                    PlaylistManager.LplItem(game.path, realLabel, game.corePath, game.coreName, game.crc32, game.dbName),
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

        val playlists = PlaylistManager.loadPlaylists(context)
        val playlist = playlists.find { it.name == playlistName } ?: return@withContext emptyList()
        val thumbnailsDir = getThumbnailsDirectory(context)

        // Batch load all required RDB systems
        val distinctDbs = playlist.items
            .map { it.db_name }
            .filter { it.isNotEmpty() }
            .map { it.removeSuffix(".lpl").removeSuffix(".rdb") }
            .distinct()
        
        distinctDbs.forEach { db ->
            com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, db)
        }

        val items = coroutineScope {
            playlist.items.map { item ->
                async {
                    createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
                }
            }.awaitAll()
        }
        val finalItems = enrichGames(context, items)
        playlistCache[playlistName] = finalItems
        finalItems
    }

    suspend fun loadContinuePlaying(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        val historyGames = loadGamesByPlaylist(context, "content_history")
        val recentGames = historyGames.distinctBy { it.path }.take(10)
        recentGames.map { game ->
            game.copy(hasSaveState = SaveHelper.hasAnySaveState(context, game.path, game.corePath))
        }
    }

    suspend fun loadFastSystems(context: Context): List<SystemItem> = withContext(Dispatchers.IO) {
        val playlistNames = PlaylistManager.loadPlaylistNames(context)
        val list = playlistNames.map { name ->
            val logo = resolveConsoleLogo(context, null, name)
            SystemItem(name = name, logoHint = null, logo = logo)
        }.toMutableList()

        list.add(SystemItem("Favorites", "favorites", resolveConsoleLogo(context, "favorites", "Favorites")))
        list.add(SystemItem("History", "history", resolveConsoleLogo(context, "history", "History")))
        list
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

        // 1. Try Internal Logos (New logosLightColor set)
        val internalDir = File(context.filesDir, "logos")
        if (internalDir.exists()) {
            val candidates = mutableListOf<String>()
            // Priority 1: Exact System Name
            candidates.add(systemName)
            // Priority 2: Hint
            if (!logoHint.isNullOrEmpty()) candidates.add(logoHint)
            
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

    private fun getThumbnailsDirectory(context: Context): String {
        val config = ConfigFile(UserPreferences.getDefaultConfigPath(context))
        val raw = config.getString("thumbnails_directory")
        return if (!raw.isNullOrEmpty()) raw.replace("\"", "").trim() else File(Environment.getExternalStorageDirectory(), "retroplayarch/thumbnails").absolutePath
    }

    private fun resolveMediaPaths(game: GameItem, thumbnailsDir: String): GameItem {
        val romBaseName = (if (game.path.contains("#")) game.path.substringBefore("#") else game.path)
            .substringAfterLast("/")
            .substringBeforeLast(".")
            .trim()
        
        val safeRomName = romBaseName.replace(Regex("[&*/:`\"<>?\\\\|]"), "_")
        val safeLabel = game.title.replace(Regex("[&*/:`\"<>?\\\\|]"), "_")
        val sysDir = "$thumbnailsDir/${game.system}"
        
        val boxartCandidates = listOf("$sysDir/Named_Boxarts/$safeRomName.png", "$sysDir/Named_Boxarts/$safeLabel.png")
        val snapCandidates = listOf("$sysDir/Named_Snaps/$safeRomName.png", "$sysDir/Named_Snaps/$safeLabel.png")
        
        return game.copy(
            imagePath = boxartCandidates[0],
            screenshotPath = snapCandidates[0],
            thumbnailCandidates = boxartCandidates,
            screenshotCandidates = snapCandidates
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
        val safePlaylist = playlistName.intern()
        val cleanPath = (if (item.path.contains("#")) item.path.substringBefore("#") else item.path).trim().replace("\r", "").replace("\n", "")
        val romBaseName = cleanPath.substringAfterLast("/").substringBeforeLast(".").trim()
        val resolvedSystem = if (item.db_name.isNotEmpty()) item.db_name.removeSuffix(".lpl").removeSuffix(".rdb").intern() else safePlaylist
        
        var arcadeMeta = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romBaseName) ?: if (item.label.isNotEmpty()) com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(item.label) else null
        
        val vgdbMeta = if (item.crc32.isNotEmpty() && item.crc32 != "00000000" && item.crc32 != "DETECT") {
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(item.crc32)
        } else if (item.label.isNotEmpty()) {
            val cleanTitle = item.label.substringBefore("(").substringBefore("[").trim()
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(cleanTitle)
        } else null
        
        val dbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        val rdbMeta = if (dbName.isNotEmpty()) com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, item.label, item.crc32) else null
        
        val metaDeveloper = (arcadeMeta?.manufacturer ?: vgdbMeta?.get("developer") ?: rdbMeta?.get("developer") as? String ?: "").intern()
        val metaPublisher = (arcadeMeta?.manufacturer ?: vgdbMeta?.get("publisher") ?: rdbMeta?.get("publisher") as? String ?: "").intern()
        val metaGenre = (vgdbMeta?.get("genre") ?: rdbMeta?.get("genre") as? String ?: "").intern()
        val metaReleased = arcadeMeta?.year.takeIf { !it.isNullOrEmpty() } ?: vgdbMeta?.get("releaseDate") ?: run {
            val rdbMonth = rdbMeta?.get("releasemonth")?.toString()?.toIntOrNull() ?: 1
            val rdbYear = rdbMeta?.get("releaseyear")?.toString()?.toIntOrNull() ?: 0
            if (rdbYear > 0) "$rdbYear-${rdbMonth.toString().padStart(2, '0')}" else ""
        }
        val metaPlayers = arcadeMeta?.players?.toString()?.takeIf { it != "0" } ?: rdbMeta?.get("users")?.toString() ?: ""
        val metaDescription = vgdbMeta?.get("description") ?: (rdbMeta?.get("description") as? String) ?: cleanPath
        val finalTitle = arcadeMeta?.name ?: vgdbMeta?.get("name") ?: item.label

        val game = GameItem(
            title = finalTitle, description = metaDescription, path = cleanPath, system = resolvedSystem, playlistName = safePlaylist,
            corePath = item.core_path.ifEmpty { defaultCorePath }, coreName = item.core_name.ifEmpty { defaultCoreName }, crc32 = item.crc32, dbName = item.db_name,
            developer = metaDeveloper, publisher = metaPublisher, genre = metaGenre, released = metaReleased, players = metaPlayers,
            lastPlayed = item.last_played ?: "", playCount = item.play_count ?: 0, 
            runtimeTotalSeconds = (item.runtime_hours ?: 0).toLong() * 3600 + (item.runtime_minutes ?: 0).toLong() * 60 + (item.runtime_seconds ?: 0).toLong(),
            arcadeButtons = arcadeMeta?.effectiveCount ?: 0, orientation = arcadeMeta?.orientation ?: "", resolution = arcadeMeta?.resolution ?: "",
            preferredOverlay = existingPreferredOverlay.takeIf { !it.isNullOrEmpty() } ?: run {
                val buttonCount = arcadeMeta?.effectiveCount?.coerceIn(1, 6) ?: 0
                if (buttonCount > 0) {
                    val orientation = if (arcadeMeta?.orientation?.lowercase() == "vertical") "portrait" else "landscape"
                    "arcade-auto/$orientation-${buttonCount}b.cfg"
                } else ""
            }
        )
        resolveMediaPaths(game, thumbnailsDir)
    }

    private fun mapItemToEntity(i: GameItem) = GameEntity(
        path = i.path, title = i.title, system = i.system, playlistName = i.playlistName, corePath = i.corePath, coreName = i.coreName, crc32 = i.crc32, dbName = i.dbName,
        developer = i.developer, publisher = i.publisher, genre = i.genre, released = i.released, players = i.players, description = i.description,
        playCount = i.playCount, runtimeTotalSeconds = i.runtimeTotalSeconds, lastPlayed = i.lastPlayed,
        arcadeButtons = i.arcadeButtons, orientation = i.orientation, resolution = i.resolution, preferredOverlay = i.preferredOverlay
    )

    private fun mapEntityToItem(context: Context, e: GameEntity): GameItem {
        val thumbnailsDir = getThumbnailsDirectory(context)
        val item = GameItem(
            title = e.title, description = e.description, path = e.path, system = e.system, corePath = e.corePath, coreName = e.coreName, crc32 = e.crc32, dbName = e.dbName,
            playlistName = e.playlistName, developer = e.developer, publisher = e.publisher,
            genre = e.genre, released = e.released, players = e.players,
            playCount = e.playCount, runtimeTotalSeconds = e.runtimeTotalSeconds, lastPlayed = e.lastPlayed,
            arcadeButtons = e.arcadeButtons, orientation = e.orientation, resolution = e.resolution, preferredOverlay = e.preferredOverlay
        )
        return resolveMediaPaths(item, thumbnailsDir)
    }
}
