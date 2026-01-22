package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.ConfigFile
import com.retroplayarch.browser.preferences.util.UserPreferences
import com.retroplayarch.browser.retroplay.save.SaveHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * GameDataManager - Central management of game data and media resolution.
 * 
 * This manager unifies the logic for loading playlists, resolving thumbnail paths,
 * and identifying special game lists (Favorites, Continue Playing).
 */
object GameDataManager {

    /**
     * Loads all available playlists and converts them to a flattened list of GameItems.
     */
    suspend fun loadAllGames(context: Context): List<GameItem> = withContext(Dispatchers.IO) {
        val playlists = PlaylistManager.loadPlaylists(context)
        val thumbnailsDir = getThumbnailsDirectory(context)

        playlists.flatMap { playlist ->
            playlist.items.map { item ->
                createGameItem(item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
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

        playlist.items.map { item ->
            createGameItem(item, playlist.name, thumbnailsDir, playlist.default_core_path, playlist.default_core_name)
        }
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

        // Thumbnail resolution (simplified from PhoenixGameListActivity logic)
        val boxartCandidates = mutableListOf<String>()
        val snapCandidates = mutableListOf<String>()

        // Check configured thumbnails directory
        val foldersToCheck = mutableListOf(playlistName)
        if (item.db_name.isNotEmpty()) {
            val dbFolderName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
            if (dbFolderName != playlistName) foldersToCheck.add(dbFolderName)
        }

        foldersToCheck.forEach { folder ->
            boxartCandidates.add("$thumbnailsDir/$folder/Named_Boxarts/$safeRomName.png")
            boxartCandidates.add("$thumbnailsDir/$folder/Named_Boxarts/$safeLabel.png")
            snapCandidates.add("$thumbnailsDir/$folder/Named_Snaps/$safeRomName.png")
            snapCandidates.add("$thumbnailsDir/$folder/Named_Snaps/$safeLabel.png")
        }

        return GameItem(
            title = item.label,
            description = item.path,
            path = item.path,
            system = playlistName,
            corePath = finalCorePath,
            coreName = finalCoreName,
            crc32 = item.crc32,
            dbName = item.db_name,
            playlistName = playlistName,
            imagePath = boxartCandidates.firstOrNull { File(it).exists() } ?: (boxartCandidates.firstOrNull() ?: ""),
            screenshotPath = snapCandidates.firstOrNull { File(it).exists() } ?: (snapCandidates.firstOrNull() ?: ""),
            thumbnailCandidates = boxartCandidates,
            screenshotCandidates = snapCandidates
        )
    }
}
