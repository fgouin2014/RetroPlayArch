package com.retroplayarch.browser.retroplay

import android.content.Context
import android.os.Environment
import com.google.gson.Gson
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

object PlaylistManager {

    private val playlistMutex = Mutex()

    data class LplPlaylist(
        val version: String,
        val default_core_path: String,
        val default_core_name: String,
        val label_display_mode: Int,
        val right_thumbnail_mode: Int,
        val left_thumbnail_mode: Int,
        val sort_mode: Int,
        val items: List<LplItem>
    ) {
        var name: String = ""
        var filePath: String = ""
    }

    data class LplItem(
        val path: String,
        val label: String,
        val core_path: String,
        val core_name: String,
        val crc32: String,
        val db_name: String,
        val last_played: String? = "1970-01-01 00:00:00",
        val play_count: Int? = 0,
        val runtime_hours: Int? = 0,
        val runtime_minutes: Int? = 0,
        val runtime_seconds: Int? = 0
    )

    // Memory Cache
    private var cachedPlaylists: List<LplPlaylist>? = null

    fun clearCache() {
        cachedPlaylists = null
    }
    private fun parseLplFile(file: File): LplPlaylist? {
        return try {
            val json = file.readText()
            Gson().fromJson(json, LplPlaylist::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    fun loadPlaylists(context: Context): List<LplPlaylist> {
        if (cachedPlaylists != null) {
            return cachedPlaylists!!
        }

        return kotlinx.coroutines.runBlocking {
            playlistMutex.withLock {
                // Re-check cache inside lock
                cachedPlaylists?.let { return@withLock it }

                val playlists = mutableListOf<LplPlaylist>()
                val dirs = getAllPlaylistDirectories(context)

                dirs.forEach { dir ->
                    if (dir.exists()) {
                        dir.listFiles { _, name -> name.endsWith(".lpl") }?.forEach fileLoop@{ file ->
                            val parentName = file.parentFile?.name
                            if (file.name == "content_favorites.lpl" && !parentName.equals("builtin", ignoreCase = true)) {
                                return@fileLoop
                            }

                            parseLplFile(file)?.let { 
                                it.name = file.nameWithoutExtension
                                it.filePath = file.absolutePath
                                playlists.add(it) 
                            }
                        }
                    }
                }
                cachedPlaylists = playlists
                playlists
            }
        }
    }

    /**
     * Fast Seek: Only lists the names of available playlists without parsing them.
     * This is significantly faster for Dashboard system listing.
     */
    fun loadPlaylistNames(context: Context): List<String> {
        val names = mutableSetOf<String>()
        val dirs = getAllPlaylistDirectories(context)
        
        dirs.forEach { dir ->
            if (dir.exists()) {
                dir.listFiles { _, name -> name.endsWith(".lpl") }?.forEach { file ->
                    val name = file.nameWithoutExtension
                    if (name != "content_favorites" && name != "content_history") {
                        names.add(name)
                    }
                }
            }
        }
        return names.toList().sorted()
    }
    private fun getAllPlaylistDirectories(context: Context): List<File> {
        val dirs = mutableSetOf<File>() // Use a Set to avoid duplicates
        
        // 1. DYNAMIC: Configured directory
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
             val f = File(configDirRaw)
             dirs.add(f)
             dirs.add(File(f, "builtin"))
        }

        // 3. Standard RetroPlayArch paths
        val externalRoot = Environment.getExternalStorageDirectory()
        val retroArchRoot = File(externalRoot, "retroplayarch")
        dirs.add(retroArchRoot) // Root check for content_history.lpl
        dirs.add(File(retroArchRoot, "playlists"))
        dirs.add(File(retroArchRoot, "playlists/builtin"))
        
        return dirs.filter { it.exists() && it.isDirectory }
    }

    private fun getBuiltinPlaylistDirectories(context: Context): List<File> {
        val dirs = mutableListOf<File>()
        
        // 1. DYNAMIC: Use configured directory first
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
             dirs.add(File(configDirRaw, "builtin"))
             // We don't add fallbacks if a config exists to stay "Frontend Only"
             return dirs
        }

        // 2. Fallbacks (only if no config)
        dirs.add(File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/builtin"))
        
        return dirs
    }
    fun isFavorite(context: Context, gamePath: String): Boolean {
        try {
            // STRICT: Scan builtin only
            val dirs = getBuiltinPlaylistDirectories(context)
            
            // Normalize Input
            val inputFile = File(gamePath)
            val inputPath = try { inputFile.canonicalPath } catch(e:Exception) { inputFile.absolutePath }
            
            dirs.forEach { dir ->
                val file = File(dir, "content_favorites.lpl")
                if (file.exists()) {
                    val playlist = parseLplFile(file)
                    if (playlist != null) {
                        val found = playlist.items.any { item ->
                            try {
                                val itemPath = try { File(item.path).canonicalPath } catch(e:Exception) { item.path }
                                itemPath == inputPath || item.path == gamePath
                            } catch (e: Exception) {
                                false
                            }
                        }
                        if (found) return true
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }
    fun toggleFavorite(context: Context, gamePath: String, gameLabel: String, corePath: String, coreName: String, crc32: String, dbName: String): Boolean {
        try {
            // Target File Resolution
            var targetFile: File? = null
             
            // 0. Dynamic Config
            val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
            if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                targetFile = File(configDirRaw, "builtin/content_favorites.lpl")
            }
            
            // 1. Fallback to Standard
            if (targetFile == null) {
                targetFile = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/builtin/content_favorites.lpl")
            }
            
            // Ensure parent exists
            targetFile.parentFile?.let { parent ->
                if (!parent.exists()) {
                    parent.mkdirs()
                }
            }

            // 1. Check if ANY builtin file has it (to remove)
            val dirs = getBuiltinPlaylistDirectories(context)
            var foundInFile: File? = null
            
            // Normalize Input
            val inputFile = File(gamePath)
            val inputPath = try { inputFile.canonicalPath } catch(e:Exception) { inputFile.absolutePath }

            // Scan for existing to remove
            for (dir in dirs) {
                val f = File(dir, "content_favorites.lpl")
                if (f.exists()) {
                     val playlist = parseLplFile(f)
                     if (playlist != null) {
                         if (playlist.items.any { 
                             val p = try { File(it.path).canonicalPath } catch(e:Exception) { it.path }
                             p == inputPath || it.path == gamePath 
                         }) {
                             foundInFile = f
                             break
                         }
                     }
                }
            }

            if (foundInFile != null) {
                // REMOVE
                val playlist = parseLplFile(foundInFile)
                if (playlist != null) {
                    val newItems = playlist.items.filterNot { 
                        val p = try { File(it.path).canonicalPath } catch(e:Exception) { it.path }
                        p == inputPath || it.path == gamePath 
                    }
                    val newPlaylist = playlist.copy(items = newItems)
                    val json = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                    foundInFile.writeText(json)
                }
                clearCache() // Invalidate cache
                return false
            } else {
                // ADD to TARGET
                val playlist = if (targetFile.exists()) {
                    parseLplFile(targetFile) ?: LplPlaylist(
                        version = "1.5",
                        default_core_path = "",
                        default_core_name = "",
                        label_display_mode = 0,
                        right_thumbnail_mode = 0,
                        left_thumbnail_mode = 0,
                        sort_mode = 0,
                        items = emptyList()
                    )
                } else {
                    LplPlaylist(
                        version = "1.5",
                        default_core_path = "",
                        default_core_name = "",
                        label_display_mode = 0,
                        right_thumbnail_mode = 0,
                        left_thumbnail_mode = 0,
                        sort_mode = 0,
                        items = emptyList()
                    )
                }
                
                // Add new item
                val newItem = LplItem(
                    path = gamePath,
                    label = gameLabel,
                    core_path = corePath,
                    core_name = coreName,
                    crc32 = crc32,
                    db_name = dbName
                )
                
                // Need mutable list to add
                val newItems = playlist.items.toMutableList()
                newItems.add(newItem)
                val newPlaylist = playlist.copy(items = newItems)
                
                val json = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                targetFile.writeText(json)
                clearCache() // Invalidate cache
                return true
            }

        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }
    fun updateCoreForGame(context: Context, playlistName: String, gamePath: String, corePath: String, coreName: String): Boolean {
        try {
            // Find the playlist file
            var targetFile: File? = null
            
            // 1. Check Configured Dir
            val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
            if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                val f = File(configDirRaw, "$playlistName.lpl")
                if (f.exists()) targetFile = f
            }

            // 2. Check Standard Fallbacks (only if not found in config)
            if (targetFile == null) {
                val retroPlayArchDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists")
                val f1 = File(retroPlayArchDir, "$playlistName.lpl")
                if (f1.exists()) targetFile = f1
            }

            if (targetFile == null || !targetFile.exists()) return false

            // Parse
            val playlist = parseLplFile(targetFile) ?: return false

            // Update Item
            var updated = false
            val newItems = playlist.items.map { item ->
                if (item.path == gamePath) {
                    updated = true
                    LplItem(
                        path = item.path,
                        label = item.label,
                        core_path = corePath,
                        core_name = coreName,
                        crc32 = item.crc32,
                        db_name = item.db_name
                    )
                } else {
                    item
                }
            }

            if (updated) {
                val newPlaylist = playlist.copy(items = newItems)
                // Use GsonBuilder to keep formatting clean (pretty print)
                val newJson = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                targetFile.writeText(newJson)
                clearCache() // Invalidate cache
                return true
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }
    suspend fun fixPathsBase(
        context: Context, 
        newBaseDir: File, 
        onProgress: ((String) -> Unit)? = null
    ): Pair<Int, Int> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var totalFixed = 0
        var totalAnalyzed = 0
        val TAG = "PlaylistRepair"
        
        // --- STEP 1: Pre-indexing ---
        onProgress?.invoke("Indexation du répertoire ROMs (Veuillez patienter)...")
        val fileIndex = mutableMapOf<String, File>()
        try {
            newBaseDir.walk().maxDepth(5).filter { it.isFile }.forEach { file ->
                currentCoroutineContext().ensureActive()
                fileIndex[file.name.lowercase()] = file
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Erreur lors de l'indexation", e)
        }
        
        // --- STEP 2: Repair Process ---
        val roots = getAllPlaylistDirectories(context)
        android.util.Log.d(TAG, "Exhaustive repair started. Target roots: ${roots.size}")

        roots.forEach { root ->
            // Use walk() for RECURSIVE scan to hit every .lpl file
            root.walk().maxDepth(3).filter { it.isFile && it.extension == "lpl" }.forEach { lplFile ->
                currentCoroutineContext().ensureActive()
                onProgress?.invoke("Analyse : ${lplFile.name}")
                android.util.Log.d(TAG, "Repair checking: ${lplFile.absolutePath}")
                try {
                    val playlist = parseLplFile(lplFile)
                    if (playlist != null) {
                        var updated = false
                        val newItems = playlist.items.map { item ->
                            totalAnalyzed++
                            val lowerPath = item.path.lowercase()
                            
                            // 0. Check if already valid (AND not in a deprecated location)
                            val isDeprecated = lowerPath.contains("gamelibrary-data_") || lowerPath.contains("/ra32/")
                            val currentFileToCheck = if (item.path.contains("#")) item.path.substringBefore("#") else item.path
                            
                            if (File(currentFileToCheck).exists() && !isDeprecated) {
                                return@map item 
                            }

                            // Try to fix
                            val romsMarker = listOf("/roms/", "/games/", "/retroplayarch/").find { lowerPath.contains(it) }
                            var repairedPath: String? = null

                            if (romsMarker != null) {
                                // 1. Marker-based repair (Preserve subfolders)
                                val idx = lowerPath.indexOf(romsMarker)
                                val suffix = item.path.substring(idx + romsMarker.length)
                                val candidate = File(newBaseDir, suffix).absolutePath.replace("\\", "/") 
                                val candToCheck = if (candidate.contains("#")) candidate.substringBefore("#") else candidate
                                
                                if (File(candToCheck).exists()) {
                                    repairedPath = candidate
                                }
                            }
                            
                            // 2. Fallback: Flat repair (Find file directly in root)
                            if (repairedPath == null) {
                                val fileName = (if (item.path.contains("#")) item.path.substringBefore("#") else item.path).substringAfterLast("/")
                                val directPath = File(newBaseDir, fileName)
                                if (directPath.exists()) {
                                    repairedPath = if (item.path.contains("#")) {
                                        directPath.absolutePath.replace("\\", "/") + "#" + item.path.substringAfter("#")
                                    } else {
                                        directPath.absolutePath.replace("\\", "/")
                                    }
                                }
                            }
                            
                            // 3. ULTIMATE Fallback: Deep Search (Using Search Index)
                            if (repairedPath == null) {
                                val fileName = (if (item.path.contains("#")) item.path.substringBefore("#") else item.path)
                                    .substringAfterLast("/")
                                    .lowercase()
                                
                                val found = fileIndex[fileName]
                                
                                if (found != null) {
                                    repairedPath = if (item.path.contains("#")) {
                                        found.absolutePath.replace("\\", "/") + "#" + item.path.substringAfter("#")
                                    } else {
                                        found.absolutePath.replace("\\", "/")
                                    }
                                }
                            }

                            if (repairedPath != null && item.path != repairedPath) {
                                updated = true
                                totalFixed++
                                onProgress?.invoke("Réparé : ${item.label}")
                                item.copy(path = repairedPath)
                            } else {
                                item
                            }
                        }
                        if (updated) {
                            val newPlaylist = playlist.copy(items = newItems)
                            val newJson = com.google.gson.GsonBuilder()
                                .setPrettyPrinting()
                                .disableHtmlEscaping()
                                .create()
                                .toJson(newPlaylist)
                            lplFile.writeText(newJson)
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e(TAG, "Error repairing ${lplFile.name}", e)
                }
            }
        }
        if (totalFixed > 0) clearCache()
        Pair(totalFixed, totalAnalyzed)
    }

    fun setPlaylistDefaultCore(context: Context, playlistName: String, corePath: String, coreName: String): Boolean {
        // Find the LPL file
        val allDirs = getAllPlaylistDirectories(context)
        var targetFile: File? = null
        
        for (dir in allDirs) {
            val f = File(dir, "$playlistName.lpl")
            if (f.exists()) {
                targetFile = f
                break
            }
        }
        
        if (targetFile == null) return false
        
        return try {
            val playlist = parseLplFile(targetFile) ?: return false
            // Create modified copy
            val newPlaylist = playlist.copy(
                default_core_path = corePath,
                default_core_name = coreName
            )
            // Use GsonBuilder to keep formatting clean (pretty print)
            val json = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
            targetFile.writeText(json)
            clearCache()
            true
        } catch(e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun getPlaylistDefaultCore(context: Context, playlistName: String): Pair<String, String>? {
        val allDirs = getAllPlaylistDirectories(context)
        for (dir in allDirs) {
            val f = File(dir, "$playlistName.lpl")
            if (f.exists()) {
                parseLplFile(f)?.let {
                    return Pair(it.default_core_path, it.default_core_name)
                }
            }
        }
        return null
    }

    /**
     * Helper to get configured Playlist Directory for URI permissions or file operations
     */
    fun getConfiguredPlaylistDir(context: Context): File? {
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
             return File(configDirRaw)
        }
        return null
    }

}
