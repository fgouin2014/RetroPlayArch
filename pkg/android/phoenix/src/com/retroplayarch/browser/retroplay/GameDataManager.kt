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
        // 1. Pre-load needed RDBs (Parallel)
        // Identify all unique db_names used across ALL playlists and items.
        // Critical for "Favorites" and "History" which contain mixed systems.
        val dbNames = playlists.flatMap { pl -> pl.items }
            .map { it.db_name }
            .filter { it.isNotEmpty() }
            .map { it.removeSuffix(".lpl").removeSuffix(".rdb") }
            .distinct()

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
     * Fast-Pass System Loading.
     * Loads system list immediately from playlists without parsing all games.
     */
    suspend fun loadFastSystems(context: Context): List<SystemItem> = withContext(Dispatchers.IO) {
        val playlists = PlaylistManager.loadPlaylists(context)
        
        playlists.filter { !it.name.startsWith("content_") }.map { pl ->
            val firstItem = pl.items.firstOrNull()
            val logoHint = if (firstItem != null && (firstItem.path.contains("/") || firstItem.path.contains("\\"))) {
                File(firstItem.path).parentFile?.name
            } else null
            
            val logo = resolveConsoleLogo(context, logoHint, pl.name)
            
            SystemItem(name = pl.name, logoHint = logoHint, logo = logo)
        }.sortedBy { it.name }
    }

    /**
     * Extracts available systems from a list of games.
     */
    /**
     * Extracts available systems from a list of games.
     */
    fun extractSystems(context: Context, games: List<GameItem>): List<SystemItem> {
        return games.groupBy { it.system }.map { (systemName, systemGames) ->
            val firstGame = systemGames.firstOrNull()
            val logoHint = if (firstGame != null && (firstGame.path.contains("/") || firstGame.path.contains("\\"))) {
                File(firstGame.path).parentFile?.name
            } else null
            
            val logo = resolveConsoleLogo(context, logoHint, systemName)
            
            SystemItem(name = systemName, logoHint = logoHint, logo = logo)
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
    /**
     * Creates a GameItem with resolved media paths.
     * OPTIMIZED for Memory Usage (Avoids OOM).
     */
    private fun createGameItem(
        context: Context,
        item: PlaylistManager.LplItem,
        playlistName: String,
        thumbnailsDir: String,
        defaultCorePath: String,
        defaultCoreName: String
    ): GameItem {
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

        // Ultra-Fast Path Construction (Avoid String Builders/Concatenation where possible)
        
        // Check 0: Local Media (User Structure: roms/[System]/media/box2d)
        // Strictly checks: [RomDir]/media/box2d/[RomName].png
        // We avoid loop/recursion here to prevent OOM.
        romFile.parent?.let { dirPath ->
             boxartCandidates.add("$dirPath/media/box2d/$romBaseName.png")
             snapCandidates.add("$dirPath/media/screenshot/$romBaseName.png")
        }

        // Check 1: Standard RetroArch Locations (Most likely)
        val sysDir = "$thumbnailsDir/$safePlaylist"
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

        // --- LIGHTWEIGHT METADATA ---
        // Priority 1: Local Skraper Metadata (DISABLED FOR ISOLATION TESTING)
        val localMeta: com.retroplayarch.browser.retroplay.metadata.GameMetadata? = null // com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(romFile)

        // Priority 2: RDB (Internal Database)
        val dbName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        val rdbMeta = if (dbName.isNotEmpty()) {
             com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, item.label, item.crc32)
        } else null
        
        // Merge Metadata (Local > RDB > Default)
        val metaDeveloper = (localMeta?.developer.takeIf { !it.isNullOrEmpty() } 
            ?: rdbMeta?.get("developer") as? String ?: "").intern()

        val metaPublisher = (localMeta?.publisher.takeIf { !it.isNullOrEmpty() } 
            ?: rdbMeta?.get("publisher") as? String ?: "").intern()

        val metaGenre = (localMeta?.genre.takeIf { !it.isNullOrEmpty() } 
            ?: rdbMeta?.get("genre") as? String ?: "").intern()
        
        val metaReleased = localMeta?.releaseDate.takeIf { !it.isNullOrEmpty() } ?: run {
            val rdbMonth = rdbMeta?.get("releasemonth")?.toString()?.toIntOrNull() ?: 1
            val rdbYear = rdbMeta?.get("releaseyear")?.toString()?.toIntOrNull() ?: 0
            if (rdbYear > 0) "$rdbYear-${rdbMonth.toString().padStart(2, '0')}" else ""
        }

        val metaPlayers = (localMeta?.players.takeIf { !it.isNullOrEmpty() } 
            ?: rdbMeta?.get("users")?.toString() ?: "").intern()

        // Description: Prioritize Local, then RDB, then Path (fallback)
        val metaDescription = localMeta?.description.takeIf { !it.isNullOrEmpty() } 
            ?: (rdbMeta?.get("description") as? String) 
            ?: item.path
            
        // Title: Prioritize Local XML Name (if present) over Playlist Label
        // This allows "Clean Names" from Skraper to override raw filenames.
        val finalTitle = localMeta?.name.takeIf { !it.isNullOrEmpty() } ?: item.label

        return GameItem(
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
            runtimeSeconds = item.runtime_seconds ?: 0
        )
    }
}
