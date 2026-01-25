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

    // Cache to resolve "real" systems for History/Favorites games
    private val pathToSystemMap = mutableMapOf<String, String>()

    /**
     * Loads all available playlists and converts them to a flattened list of GameItems.
     */
    suspend fun loadAllGames(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val playlists = PlaylistManager.loadPlaylists(context)
        val thumbnailsDir = getThumbnailsDirectory(context)

        // Clear and rebuild mapping
        pathToSystemMap.clear()

        val items = playlists.flatMap { playlist ->
            val isSpecial = playlist.name.startsWith("content_")
            playlist.items.map { item ->
                val game = createGameItem(item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
                if (!isSpecial) {
                    pathToSystemMap[item.path] = game.system
                }
                game
            }
        }
        val duration = System.currentTimeMillis() - startTime
        android.util.Log.i("GameDataManager", "Loaded ${items.size} games from ${playlists.size} playlists in ${duration}ms")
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
        val playlists = PlaylistManager.loadPlaylists(context)
        val playlist = playlists.find { it.name == playlistName } ?: return@withContext emptyList()
        val thumbnailsDir = getThumbnailsDirectory(context)

        val items = playlist.items.map { item ->
            createGameItem(item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
        }
        
        // Auto-enrich if possible
        enrichGames(items)
    }

    /**
     * Loads the "Continue Playing" list based on games that have save states.
     */
    suspend fun loadContinuePlaying(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        // For now, we'll scan the history playlist or recent save states
        // In a real implementation, we would query the history LPL first
        val historyGames = loadGamesByPlaylist(context, "content_history")
        
        // Filter those that have at least one save state? (Optional refinement)
        historyGames.take(10)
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
     */
    fun resolveConsoleLogo(context: Context, logoHint: String?, systemName: String): File? {
        val storagePath = android.os.Environment.getExternalStorageDirectory().absolutePath
        val logoDir = File(storagePath, "retroplayarch/Colorlogos")
        
        if (!logoDir.exists()) return null

        // Candidates: logoHint (from ROM folder) or sanitized systemName
        val internalNames = mutableListOf<String>()
        if (!logoHint.isNullOrEmpty()) internalNames.add(logoHint)
        
        // Sanitize systemName (e.g., "Nintendo - NES" -> "nes" if it was formatted that way, but usually it's better to just use logoHint)
        val sanitizedSystem = systemName.lowercase()
            .replace("nintendo - ", "")
            .replace("sega - ", "")
            .replace("sony - ", "")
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

        return null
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
        val resolvedSystem = if (playlistName.startsWith("content_") && item.db_name.isNotEmpty()) {
            item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
        } else {
            playlistName
        }

        // --- NEW: Local Gamelist Parser (Deep Metadata) ---
        val xmlMeta = com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(romFile)

        return GameItem(
            title = item.label,
            description = xmlMeta?.description ?: item.path,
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
            // Rich Metadata from XML
            developer = xmlMeta?.developer ?: "",
            publisher = xmlMeta?.publisher ?: "",
            genre = xmlMeta?.genre ?: "",
            released = xmlMeta?.releaseDate ?: "",
            players = xmlMeta?.players ?: ""
        )
    }
}
