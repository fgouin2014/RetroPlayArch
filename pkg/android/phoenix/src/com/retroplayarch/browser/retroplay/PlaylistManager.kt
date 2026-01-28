package com.retroplayarch.browser.retroplay

import android.content.Context
import android.os.Environment
import com.google.gson.Gson
import java.io.File

object PlaylistManager {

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
        // Return cache if available
        if (cachedPlaylists != null) {
            return cachedPlaylists!!
        }

        val playlists = mutableListOf<LplPlaylist>()
        // FIX: Use ALL directories for console loading
        val dirs = getAllPlaylistDirectories(context)

        dirs.forEach { dir ->
            if (dir.exists()) {
                dir.listFiles { _, name -> name.endsWith(".lpl") }?.forEach { file ->
                    // STRICT FILTER: content_favorites.lpl MUST be in a 'builtin' directory
                    if (file.name == "content_favorites.lpl" && !file.parentFile.name.equals("builtin", ignoreCase = true)) {
                        return@forEach
                    }

                    parseLplFile(file)?.let { 
                        it.name = file.nameWithoutExtension
                        playlists.add(it) 
                    }
                }
            }
        }
        // Update Cache
        cachedPlaylists = playlists
        return playlists
    }
    private fun getAllPlaylistDirectories(context: Context): List<File> {
        val dirs = mutableListOf<File>()
        
        // 0. DYNAMIC: Read from retroarch.cfg
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
             val f = File(configDirRaw)
             dirs.add(f)
             dirs.add(File(f, "builtin"))
             return dirs  // STOP: Use only configured path to avoid duplicates
        }

        // Fallback paths (only used if no config found)
        // 1. External Storage (RetroPlay - Legacy Default)
        dirs.add(File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists"))
        dirs.add(File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/builtin"))
        
        return dirs
    }

    private fun getBuiltinPlaylistDirectories(context: Context): List<File> {
        val dirs = mutableListOf<File>()
        
        // 0. DYNAMIC
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
             dirs.add(File(configDirRaw, "builtin"))
        }

        // 1. External
        dirs.add(File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/builtin"))
        // 2. Scoped
        dirs.add(File(context.getExternalFilesDir(null)?.parentFile?.parentFile, "com.retroarch/files/playlists/builtin"))
        // 3. Data
        dirs.add(File("/data/data/com.retroplayarch/files/playlists/builtin"))
        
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
            if (!targetFile.parentFile.exists()) {
                targetFile.parentFile.mkdirs()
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
            
            // 1. Check RetroPlayArch dir
            val retroPlayArchDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists")
            val f1 = File(retroPlayArchDir, "$playlistName.lpl")
            if (f1.exists()) targetFile = f1

            // 2. Check Scoped Storage
            if (targetFile == null) {
                val scopedDir = File(context.getExternalFilesDir(null)?.parentFile?.parentFile, "com.retroarch/files/playlists")
                val f2 = File(scopedDir, "$playlistName.lpl")
                if (f2.exists()) targetFile = f2
            }

            // 3. Check Data Dir (Root) - Unlikely writable but check logic
            if (targetFile == null) {
                val dataDir = File("/data/data/com.retroplayarch/files/playlists")
                val f3 = File(dataDir, "$playlistName.lpl")
                if (f3.exists()) targetFile = f3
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
    fun fixPathsBase(newBaseDir: File): Int {
        var totalFixed = 0
        
        // Scan common playlist locations (reuse loadPlaylists logic or just check known locations)
        val roots = listOfNotNull(
            File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists"),
            File("/data/data/com.retroplayarch/files/playlists"),
             // Scoped storage path might vary, trying strict known ones or standard
             File(Environment.getExternalStorageDirectory(), "RetroArch/playlists")
        )

        roots.filter { it.exists() && it.isDirectory }.forEach { dir ->
            dir.listFiles { _, name -> name.endsWith(".lpl") }?.forEach { lplFile ->
                
                try {
                    val playlist = parseLplFile(lplFile)
                    if (playlist != null) {
                        var updated = false
                        val newItems = playlist.items.map { item ->
                            if (item.path.contains("/roms/")) {
                                val suffix = item.path.substringAfter("/roms/")
                                // Construct new path: UserSelectedRomsDir + Suffix
                                // Note: substringAfter removes delimiter. File(parent, child) handles separator.
                                val newPath = File(newBaseDir, suffix).absolutePath.replace("\\", "/") 
                                
                                // Only update if new path exists AND old path was different (or invalid)
                                if (File(newPath).exists() && item.path != newPath) {
                                    updated = true
                                    totalFixed++
                                    item.copy(path = newPath)
                                } else {
                                    item
                                }
                            } else {
                                item
                            }
                        }
                        if (updated) {
                            val newPlaylist = playlist.copy(items = newItems)
                            val newJson = Gson().toJson(newPlaylist)
                            lplFile.writeText(newJson)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        if (totalFixed > 0) clearCache()
        return totalFixed
    }

    fun showRepairDialog(context: Context, onFixed: (() -> Unit)? = null) {
        DirectoryPickerDialog(context, null) { selectedDir ->
            val count = fixPathsBase(selectedDir)
            if (count > 0) {
                android.widget.Toast.makeText(context, "Succès: $count jeux réparés !", android.widget.Toast.LENGTH_LONG).show()
                onFixed?.invoke()
            } else {
                android.widget.Toast.makeText(context, "Aucun chemin corrigé. Vérifiez votre sélection.", android.widget.Toast.LENGTH_LONG).show()
            }
        }.showDialog("Sélectionner votre répertoire {roms}")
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
