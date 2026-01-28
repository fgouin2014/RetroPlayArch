package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.ConfigFile
import com.retroplayarch.browser.preferences.util.UserPreferences
import com.retroplayarch.browser.retroplay.save.SaveHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.retroplayarch.browser.retroplay.ui.common.SystemItem

/**
 * GameDataManager - Central management of game data and media resolution.
 * 
 * This manager unifies the logic for loading playlists, resolving thumbnail paths,
 * and identifying special game lists (Favorites, Continue Playing).
 */
object GameDataManager {

    // Memory Cache for All Games (Global Index)
    private var cachedAllGames: List<GameItem>? = null
    
    // Per-Playlist Cache
    private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, List<GameItem>>()

    // Cache to resolve "real" systems for History/Favorites games
    private val pathToSystemMap = mutableMapOf<String, String>()

    fun clearCache() {
        cachedAllGames = null
        playlistCache.clear()
        PlaylistManager.clearCache()
    }

    /**
     * Loads all available playlists and converts them to a flattened list of GameItems.
     * Uses memory caching to avoid re-parsing files on every call.
     * Pass 'forceRefresh = true' to bypass cache.
     */
    suspend fun loadAllGames(context: Context, forceRefresh: Boolean = false): List<GameItem> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedAllGames != null) {
            return@withContext cachedAllGames!!
        }

        val startTime = System.currentTimeMillis()
        // Ensure PlaylistManager uses its cache too
        val playlists = PlaylistManager.loadPlaylists(context)
        val thumbnailsDir = getThumbnailsDirectory(context)

        // Clear and rebuild mapping
        pathToSystemMap.clear()

        // 1. Pre-load needed RDBs (Parallel)
        // Identify all unique db_names used in playlists
        val dbNames = playlists.mapNotNull { pl -> 
            // Most playlists have items with db_name. Or the playlist itself suggests a DB.
            pl.items.firstOrNull()?.db_name?.removeSuffix(".lpl")?.removeSuffix(".rdb")
            // Fallback: If playlist name matches a known system, use that?
            // For now, rely on item.db_name as it's the standard link.
        }.distinct()

        dbNames.forEach { db ->
            com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, db)
        }

        val items = playlists.flatMap { playlist ->
            val isSpecial = playlist.name.startsWith("content_")
            playlist.items.map { item ->
                val game = createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
                if (!isSpecial) {
                    pathToSystemMap[item.path] = game.system
                }
                game
            }
        }
        val duration = System.currentTimeMillis() - startTime
        android.util.Log.i("GameDataManager", "Loaded ${items.size} games from ${playlists.size} playlists in ${duration}ms")
        
        cachedAllGames = items
        items
    }

    /**
     * Enriches a list of games with their true system names if missing.
     */
    fun enrichGames(games: List<GameItem>): List<GameItem> {
        if (pathToSystemMap.isEmpty()) return games
        
        return games.map { game ->
            if (game.playlistName.startsWith("content_")) {
                val realSystem = pathToSystemMap[game.path]
                if (realSystem != null && realSystem != game.system) {
                    game.copy(system = realSystem)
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
        // Check Memory Cache
        if (playlistCache.containsKey(playlistName)) {
            return@withContext playlistCache[playlistName]!!
        }

        val playlists = PlaylistManager.loadPlaylists(context)
        val playlist = playlists.find { it.name == playlistName } ?: return@withContext emptyList()
        val thumbnailsDir = getThumbnailsDirectory(context)

        // Pre-load RDB if possible
        val dbName = playlist.items.firstOrNull()?.db_name?.removeSuffix(".lpl")?.removeSuffix(".rdb")
        if (!dbName.isNullOrEmpty()) {
             com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, dbName)
        }

        val items = playlist.items.map { item ->
            createGameItem(context, item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
        }
        
        // Auto-enrich if possible
        val finalItems = enrichGames(items)
        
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
     * Extracts available systems from a list of games.
     */
    fun extractSystems(games: List<GameItem>): List<SystemItem> {
        return games.groupBy { it.system }.map { (systemName, systemGames) ->
            val firstGame = systemGames.firstOrNull()
            val logoHint = if (firstGame != null && (firstGame.path.contains("/") || firstGame.path.contains("\\"))) {
                File(firstGame.path).parentFile?.name
            } else null
            
            SystemItem(name = systemName, logoHint = logoHint)
        }.sortedBy { it.name }
    }

    /**
     * Resolves a graphical logo for a system.
     * Searches in retroplayarch/Colorlogos/ using logoHint (ROM folder) first, then sanitized systemName.
     * Returns: File (if image exists) or android.graphics.Bitmap (generated fallback).
     */
    fun resolveConsoleLogo(context: Context, logoHint: String?, systemName: String): Any? {
        val storagePath = android.os.Environment.getExternalStorageDirectory().absolutePath
        val logoDir = File(storagePath, "retroplayarch/Colorlogos")
        
        // 1. Try to find physical file
        if (logoDir.exists()) {
            val internalNames = mutableListOf<String>()
            if (!logoHint.isNullOrEmpty()) internalNames.add(logoHint)
            
            val sanitizedSystem = systemName.lowercase()
                .replace("nintendo - ", "")
                .replace("sega - ", "")
                .replace("sony - ", "")
                .replace("nec - ", "")
                .replace("atlantis - ", "")
                .replace("bandai - ", "")
                .replace("snk - ", "")
                .replace(" ", "")
                .replace("-", "")
            
            if (!internalNames.contains(sanitizedSystem)) internalNames.add(sanitizedSystem)

            val extensions = listOf(".svg", ".png")
            for (name in internalNames) {
                for (ext in extensions) {
                    val logoFile = File(logoDir, "$name$ext")
                    if (logoFile.exists()) return logoFile
                }
            }
        }

        // 2. Premium Fallback: Generate Image at runtime
        return generateDynamicLogo(systemName)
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
    private fun createGameItem(
        context: Context,
        item: PlaylistManager.LplItem,
        playlistName: String,
        thumbnailsDir: String,
        defaultCorePath: String,
        defaultCoreName: String
    ): GameItem {
        val rawPath = if (item.path.contains("#")) item.path.substringBefore("#") else item.path
        val cleanPath = rawPath.trim().replace("\r", "").replace("\n", "")
        val romFile = File(cleanPath)
        val romBaseName = romFile.nameWithoutExtension.trim()
        
        val safeRomName = romBaseName.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_")
        val safeLabel = item.label.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_")
        
        // Core resolution
        var finalCorePath = item.core_path
        var finalCoreName = item.core_name
        if ((finalCorePath == "DETECT" || finalCorePath.isEmpty()) && defaultCorePath != "DETECT" && defaultCorePath.isNotEmpty()) {
            finalCorePath = defaultCorePath
            finalCoreName = defaultCoreName
        }

        // Thumbnail resolution (Sync with PhoenixGameListActivity logic)
        val boxartCandidates = mutableListOf<String>()
        val snapCandidates = mutableListOf<String>()

        val romDir = romFile.parentFile
        val extensions = listOf(".png", ".jpg", ".jpeg", ".PNG", ".JPG", ".JPEG")
        val mediaFolders = listOf("media", "Media")
        val boxFolders = listOf("box2d", "Box2D", "named_boxarts", "Named_Boxarts")
        val snapFolders = listOf("screenshot", "screenshots", "snaps", "named_snaps")

        // Priority 1: Check Local "media" folder
        romDir?.let { dir ->
            val searchDirs = listOfNotNull(dir, dir.parentFile)
            searchDirs.forEach { d ->
                mediaFolders.forEach { media ->
                    boxFolders.forEach { box ->
                        extensions.forEach { ext ->
                            boxartCandidates.add("${d.absolutePath}/$media/$box/$romBaseName$ext")
                        }
                    }
                    snapFolders.forEach { snap ->
                        extensions.forEach { ext ->
                            snapCandidates.add("${d.absolutePath}/$media/$snap/$romBaseName$ext")
                        }
                    }
                }
            }
        }

        // Priority 2: Check configured thumbnails directory
        val foldersToCheck = mutableListOf(playlistName)
        if (item.db_name.isNotEmpty()) {
            val dbFolderName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
            if (dbFolderName != playlistName) foldersToCheck.add(dbFolderName)
        }

        // Soft-Match for Arcade
        val arcadeKeywords = listOf("Arcade", "MAME", "FBNeo", "CPS", "NeoGeo")
        if (arcadeKeywords.any { playlistName.contains(it, ignoreCase = true) }) {
            val commonFolders = listOf("MAME", "FinalBurn Neo", "Arcade")
            foldersToCheck.addAll(commonFolders.filter { !foldersToCheck.contains(it) })
        }

        foldersToCheck.forEach { folder ->
            boxartCandidates.add("$thumbnailsDir/$folder/Named_Boxarts/$safeRomName.png")
            boxartCandidates.add("$thumbnailsDir/$folder/Named_Boxarts/$safeLabel.png")
            snapCandidates.add("$thumbnailsDir/$folder/Named_Snaps/$safeRomName.png")
            snapCandidates.add("$thumbnailsDir/$folder/Named_Snaps/$safeLabel.png")
        }

        // Return first candidates as "expected" paths, but keep full candidate list for UI retry logic
        val finalImagePath = boxartCandidates.firstOrNull() ?: ""
        val finalScreenshotPath = snapCandidates.firstOrNull() ?: ""
        
        // Resolve real system for special playlists (Favorites/History)
        val resolvedSystem = if (playlistName.startsWith("content_")) {
            if (item.db_name.isNotEmpty()) {
                item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
            } else {
                // FALLBACK: Guess from path
                val pathLower = cleanPath.lowercase()
                when {
                    pathLower.contains("/nes/") || pathLower.contains("/famicom/") -> "Nintendo - Nintendo Entertainment System"
                    pathLower.contains("/sfc/") || pathLower.contains("/snes/") || pathLower.contains("/super famicom/") -> "Nintendo - Super Nintendo Entertainment System"
                    pathLower.contains("/gba/") || pathLower.contains("/game boy advance/") -> "Nintendo - Game Boy Advance"
                    pathLower.contains("/gbc/") || pathLower.contains("/game boy color/") -> "Nintendo - Game Boy Color"
                    pathLower.contains("/gb/") || pathLower.contains("/game boy/") -> "Nintendo - Game Boy"
                    pathLower.contains("/n64/") || pathLower.contains("/nintendo 64/") -> "Nintendo - Nintendo 64"
                    pathLower.contains("/ms/") || pathLower.contains("/master system/") -> "Sega - Master System - Mark III"
                    pathLower.contains("/md/") || pathLower.contains("/genesis/") || pathLower.contains("/mega drive/") -> "Sega - Mega Drive - Genesis"
                    pathLower.contains("/gg/") || pathLower.contains("/game gear/") -> "Sega - Game Gear"
                    pathLower.contains("/psx/") || pathLower.contains("/ps1/") || pathLower.contains("/playstation/") -> "Sony - PlayStation"
                    pathLower.contains("/pce/") || pathLower.contains("/pc engine/") || pathLower.contains("/turbografx/") -> "NEC - PC Engine - TurboGrafx 16"
                    pathLower.contains("/wsc/") || pathLower.contains("/wonderswan color/") -> "Bandai - WonderSwan Color"
                    pathLower.contains("/ws/") || pathLower.contains("/wonderswan/") -> "Bandai - WonderSwan"
                    pathLower.contains("/ngp/") || pathLower.contains("/neo geo pocket/") -> "SNK - Neo Geo Pocket"
                    pathLower.contains("/ngpc/") || pathLower.contains("/neo geo pocket color/") -> "SNK - Neo Geo Pocket Color"
                    else -> playlistName // Final fallback
                }
            }
        } else {
            playlistName
        }

        // --- NEW: Local Gamelist Parser (Deep Metadata) ---
        val xmlMeta = com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(romFile)

        // --- NEW: RDB Lookup ---
        val dbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        val rdbMeta = if (dbName.isNotEmpty()) {
             com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, item.label, item.crc32)
        } else null

        // Safe Defaults or XML overrides (RDB is primary for Global Data, XML is primary for Local Overrides?)
        // Let's prioritize RDB for standard metadata, XML for local edits, then fallback.
        // Actually, XML is "local", so it should overwrite generic RDB.
        
        val metaDeveloper = xmlMeta?.developer ?: rdbMeta?.get("developer") as? String ?: ""
        val metaPublisher = xmlMeta?.publisher ?: rdbMeta?.get("publisher") as? String ?: ""
        val metaGenre = xmlMeta?.genre ?: rdbMeta?.get("genre") as? String ?: ""
        
        // Release Date logic
        val rdbMonth = rdbMeta?.get("releasemonth")?.toString()?.toIntOrNull() ?: 1
        val rdbYear = rdbMeta?.get("releaseyear")?.toString()?.toIntOrNull() ?: 0
        val rdbRelease = if (rdbYear > 0) "$rdbYear-${rdbMonth.toString().padStart(2, '0')}" else ""
        val metaReleased = xmlMeta?.releaseDate ?: rdbRelease

        val metaPlayers = xmlMeta?.players ?: rdbMeta?.get("users")?.toString() ?: ""
        val metaDescription = xmlMeta?.description ?: rdbMeta?.get("description") as? String ?: item.path

        return GameItem(
            title = item.label,
            description = metaDescription,
            path = item.path,
            system = resolvedSystem,
            corePath = finalCorePath,
            coreName = finalCoreName,
            crc32 = item.crc32,
            dbName = item.db_name,
            playlistName = playlistName,
            imagePath = finalImagePath,
            screenshotPath = finalScreenshotPath,
            thumbnailCandidates = boxartCandidates,
            screenshotCandidates = snapCandidates,
            // Rich Metadata from RDB + XML
            developer = metaDeveloper,
            publisher = metaPublisher,
            genre = metaGenre,
            released = metaReleased,
            players = metaPlayers,
            lastPlayed = item.last_played ?: "",
            playCount = item.play_count ?: 0,
            runtimeHours = item.runtime_hours ?: 0,
            runtimeMinutes = item.runtime_minutes ?: 0,
            runtimeSeconds = item.runtime_seconds ?: 0
        )
    }
}
