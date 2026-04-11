package com.retroplayarch.browser.retroplay

import android.content.Context
import android.os.Environment
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import com.retroplayarch.browser.retroplay.db.ArcadeMappingManager

object PlaylistManager {

    private val playlistMutex = Mutex()

    data class SystemInfo(
        val name: String,
        val isArcade: Boolean = false
    )

    private val LIBRETRO_SYSTEMS = listOf(
        // Consoles
        SystemInfo("Nintendo - Game Boy"),
        SystemInfo("Nintendo - Game Boy Color"),
        SystemInfo("Nintendo - Game Boy Advance"),
        SystemInfo("Nintendo - Nintendo Entertainment System"),
        SystemInfo("Nintendo - Famicom"),
        SystemInfo("Nintendo - Super Nintendo Entertainment System"),
        SystemInfo("Nintendo - Nintendo 64"),
        SystemInfo("Nintendo - Nintendo DS"),
        SystemInfo("Nintendo - Nintendo 3DS"),
        SystemInfo("Nintendo - GameCube"),
        SystemInfo("Nintendo - Wii"),
        SystemInfo("Sega - Mega Drive - Genesis"),
        SystemInfo("Sega - Master System - Mark III"),
        SystemInfo("Sega - Master System"), // Alias
        SystemInfo("Sega - Game Gear"),
        SystemInfo("Sega - Saturn"),
        SystemInfo("Sega - Dreamcast"),
        SystemInfo("Sega - CD"),
        SystemInfo("Sega - Mega-CD - Sega CD"),
        SystemInfo("Sega - 32X"),
        SystemInfo("Sony - PlayStation"),
        SystemInfo("Sony - PlayStation 2"),
        SystemInfo("Sony - PlayStation Portable"),
        SystemInfo("Sony - PlayStation Vita"),
        SystemInfo("Atari - 2600"),
        SystemInfo("Atari - 5200"),
        SystemInfo("Atari - 7800"),
        SystemInfo("Atari - Lynx"),
        SystemInfo("Atari - Jaguar"),
        SystemInfo("Atari - 8-bit"),
        SystemInfo("Atari - ST"),
        SystemInfo("Commodore - 64"),
        SystemInfo("Commodore - Amiga"),
        SystemInfo("Commodore - VIC-20"),
        SystemInfo("Commodore - Plus-4"),
        SystemInfo("SNK - Neo Geo Pocket"),
        SystemInfo("SNK - Neo Geo Pocket Color"),
        SystemInfo("SNK - Neo Geo CD"),
        SystemInfo("NEC - PC Engine - TurboGrafx 16"),
        SystemInfo("NEC - PC Engine SuperGrafx"),
        SystemInfo("NEC - PC Engine CD"),
        SystemInfo("NEC - SuperGrafx"),
        SystemInfo("Bandai - WonderSwan"),
        SystemInfo("Bandai - WonderSwan Color"),
        SystemInfo("Microsoft - MSX"),
        SystemInfo("Microsoft - MSX2"),
        SystemInfo("Sinclair - ZX Spectrum"),
        SystemInfo("Amstrad - CPC"),
        SystemInfo("Magnavox - Odyssey2"),
        SystemInfo("Fairchild - Channel F"),
        SystemInfo("VTech - V.Smile"),
        SystemInfo("Tiger - Game.com"),
        SystemInfo("OpenBOR", isArcade = false),
        SystemInfo("ScummVM", isArcade = false),
        
        // Arcade
        SystemInfo("MAME", isArcade = true),
        SystemInfo("MAME 2003 (0.78)", isArcade = true),
        SystemInfo("MAME 2003", isArcade = true),
        SystemInfo("MAME 2003-Plus", isArcade = true),
        SystemInfo("MAME 2010", isArcade = true),
        SystemInfo("FBNeo - Arcade Games", isArcade = true),
        SystemInfo("FinalBurn Neo", isArcade = true), // Alias
        SystemInfo("Capcom - CP System I", isArcade = true),
        SystemInfo("Capcom - CP System II", isArcade = true),
        SystemInfo("Capcom - CP System III", isArcade = true),
        SystemInfo("SNK - Neo Geo", isArcade = true),
        SystemInfo("PolyGame Master", isArcade = true),
        SystemInfo("The 3DO Company - 3DO"),
        SystemInfo("Nintendo - Virtual Boy")
    )

    private val SYSTEM_SHORTHANDS = mapOf(
        "NES" to "Nintendo - Nintendo Entertainment System",
        "Nintendo" to "Nintendo - Nintendo Entertainment System",
        "Famicom" to "Nintendo - Nintendo Entertainment System",
        "SNES" to "Nintendo - Super Nintendo Entertainment System",
        "Super Nintendo" to "Nintendo - Super Nintendo Entertainment System",
        "SFC" to "Nintendo - Super Nintendo Entertainment System",
        "N64" to "Nintendo - Nintendo 64",
        "GameBoy" to "Nintendo - Game Boy",
        "GB" to "Nintendo - Game Boy",
        "GBC" to "Nintendo - Game Boy Color",
        "GBA" to "Nintendo - Game Boy Advance",
        "NDS" to "Nintendo - Nintendo DS",
        "DS" to "Nintendo - Nintendo DS",
        "Genesis" to "Sega - Mega Drive - Genesis",
        "Mega Drive" to "Sega - Mega Drive - Genesis",
        "Megadrive" to "Sega - Mega Drive - Genesis",
        "MD" to "Sega - Mega Drive - Genesis",
        "Master System" to "Sega - Master System - Mark III",
        "SMS" to "Sega - Master System - Mark III",
        "GameGear" to "Sega - Game Gear",
        "GG" to "Sega - Game Gear",
        "PSX" to "Sony - PlayStation",
        "PS1" to "Sony - PlayStation",
        "PlayStation" to "Sony - PlayStation",
        "PSP" to "Sony - PlayStation Portable",
        "PC Engine" to "NEC - PC Engine - TurboGrafx 16",
        "PCE" to "NEC - PC Engine - TurboGrafx 16",
        "TurboGrafx" to "NEC - PC Engine - TurboGrafx 16",
        "NeoGeo" to "SNK - Neo Geo",
        "Neo Geo" to "SNK - Neo Geo",
        "NGP" to "SNK - Neo Geo Pocket",
        "NGPC" to "SNK - Neo Geo Pocket Color",
        "Sega CD" to "Sega - Mega-CD - Sega CD",
        "Mega CD" to "Sega - Mega-CD - Sega CD",
        "Saturn" to "Sega - Saturn",
        "Dreamcast" to "Sega - Dreamcast",
        "Virtual Boy" to "Nintendo - Virtual Boy",
        "VB" to "Nintendo - Virtual Boy",
        "3DO" to "The 3DO Company - 3DO"
    )

    fun identifySystemFromPath(path: String): SystemInfo? {
        val clean = path.replace("\\", "/")
        val segments = clean.split("/").reversed().map { it.trim() }.filter { it.isNotEmpty() }
        
        // PRIORITY 1: Exact Match (Case Insensitive)
        // Check ALL segments for an exact system name match first.
        // If multiple match, the deepest one wins (most specific).
        for (trimmed in segments) {
            val exact = LIBRETRO_SYSTEMS.find { it.name.equals(trimmed, ignoreCase = true) }
            if (exact != null) return exact
        }
        
        // PRIORITY 1.5: Arcade Root Check (Phase 136)
        // If any segment contains known Arcade root keywords, and we are looking at a zip/7z, 
        // give it higher weight to avoid matching brand-named subfolders (like /Atari/ in MAME).
        val looksLikeArcade = clean.contains("/mame/", ignoreCase = true) || 
                             clean.contains("/fbneo/", ignoreCase = true) || 
                             clean.contains("/arcade/", ignoreCase = true)
        
        val ext = path.substringAfterLast(".", "").lowercase()
        if (looksLikeArcade && (ext == "zip" || ext == "7z")) {
            if (clean.contains("/mame/", ignoreCase = true)) return LIBRETRO_SYSTEMS.find { it.name == "MAME" }
            return LIBRETRO_SYSTEMS.find { it.name == "FBNeo - Arcade Games" }
        }

        // PRIORITY 2: Shorthand Match (NES, SNK, PSX, etc.)
        for (trimmed in segments) {
            val shorthandTarget = SYSTEM_SHORTHANDS[trimmed] ?: SYSTEM_SHORTHANDS.entries.find { 
                it.key.equals(trimmed, ignoreCase = true) 
            }?.value
            
            if (shorthandTarget != null) {
                val match = LIBRETRO_SYSTEMS.find { it.name == shorthandTarget }
                if (match != null) {
                    Log.d("PlaylistManager", "System identified via shorthand '$trimmed' -> ${match.name}")
                    return match
                }
            }
            
            // Arcade shorthands
            val lower = trimmed.lowercase()
            if (lower == "mame") return LIBRETRO_SYSTEMS.find { it.name == "MAME" }
            if (lower == "fbneo" || lower == "arcade") return LIBRETRO_SYSTEMS.find { it.name == "FBNeo - Arcade Games" }
        }

        // PRIORITY 3: Fuzzy Segment Match
        for (trimmed in segments) {
            // PHOENIX: Avoid matching short strings like "Atari" which collide with MAME subfolders
            if (trimmed.length < 5) continue
            
            val match = LIBRETRO_SYSTEMS.find { 
                trimmed.contains(it.name, ignoreCase = true) || 
                it.name.contains(trimmed, ignoreCase = true) 
            }
            
            if (match != null) {
                val bestMatch = LIBRETRO_SYSTEMS
                    .filter { it.name.contains(trimmed, ignoreCase = true) || trimmed.contains(it.name, ignoreCase = true) }
                    .maxByOrNull { it.name.length }
                
                if (bestMatch != null) {
                    Log.d("PlaylistManager", "System identified from fuzzy segment '$trimmed' -> ${bestMatch.name}")
                    return bestMatch
                }
            }
        }
        
        return null
    }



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
        @com.google.gson.annotations.SerializedName("crc32")
        val crc: String,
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

    private suspend fun parseLplFile(file: File): LplPlaylist? = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) return@withContext null
            val json = file.readText()
            Gson().fromJson(json, LplPlaylist::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun loadPlaylists(context: Context): List<LplPlaylist> = withContext(Dispatchers.IO) {
        playlistMutex.lock()
        try {
            if (cachedPlaylists != null) {
                return@withContext cachedPlaylists!!
            }

            val playlists = mutableListOf<LplPlaylist>()
            val dirs = getAllPlaylistDirectories(context)

            dirs.forEach { dir ->
                if (dir.exists()) {
                    dir.listFiles { _, name -> name.endsWith(".lpl") }?.forEach fileLoop@{ file ->
                        val parentName = file.parentFile?.name
                        if ((file.name == "content_favorites.lpl" || file.name == "content_history.lpl") && !parentName.equals("builtin", ignoreCase = true)) {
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
            // Phoenix Integration: Load games from database to create "Virtual" playlists
            // for games scanned via Direct DB method
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                // Fetch ALL distinct playlist names in DB that don't have an LPL file
                val dbPlaylistNames = db.gameDao().getAllGamesList()
                    .map { it.playlistName }
                    .distinct()
                    .filter { it != "content_history" && it != "content_favorites" && it != "History" && it != "Favorites" }
                
                dbPlaylistNames.forEach { playlistName ->
                    val existing = playlists.find { it.name == playlistName }
                    if (existing == null) {
                        loadVirtualPlaylist(context, playlistName)?.let { playlists.add(it) }
                    }
                }
            } catch (e: Exception) {
                Log.e("PlaylistManager", "Failed to load virtual playlists from DB", e)
            }

            cachedPlaylists = playlists
            playlists
        } finally {
            playlistMutex.unlock()
        }
    }

    suspend fun loadPlaylist(context: Context, playlistName: String): LplPlaylist? {
        val dirs = getAllPlaylistDirectories(context)
        for (dir in dirs) {
            val file = File(dir, "$playlistName.lpl")
            if (file.exists()) {
                val playlist = parseLplFile(file)
                if (playlist != null) {
                    playlist.name = playlistName
                    playlist.filePath = file.absolutePath
                    return playlist
                }
            }
        }
        // Fallback: Virtual Playlist from DB
        val virtual = loadVirtualPlaylist(context, playlistName)
        if (virtual != null) return virtual
        
        // PHOENIX: ULTIMATE FALLBACK - Force a physical disk scan for missing core systems
        // If the .lpl is gone AND the DB is empty, let's look for the folder
        val systemFolder = File(Environment.getExternalStorageDirectory(), "retroplayarch/roms/$playlistName")
        if (systemFolder.exists() && systemFolder.isDirectory) {
            Log.i("PlaylistManager", "System $playlistName is empty but folder exists. Triggering reconstruction...")
            // We can return an empty playlist with the name to at least show the system 
            // while background discovery takes place
            return LplPlaylist("1.0", "", "", 0, 0, 0, 0, emptyList()).apply {
                name = playlistName
            }
        }
        
        return null
    }

    private suspend fun loadVirtualPlaylist(context: Context, playlistName: String): LplPlaylist? = withContext(Dispatchers.IO) {
        try {
            val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
            // CRITICAL OPTIMIZATION: Only fetch games for THIS specific playlist, not the whole DB!
            val games = db.gameDao().getGamesByPlaylistList(playlistName)
            
            if (games.isEmpty()) return@withContext null
            
            val virtualItems = games.map { entity ->
                LplItem(
                    path = entity.path,
                    label = entity.label.ifEmpty { entity.name },
                    core_path = entity.corePath,
                    core_name = entity.coreName,
                    crc = entity.crc,
                    db_name = entity.dbName
                )
            }
            
            return@withContext LplPlaylist(
                version = "1.0",
                default_core_path = "",
                default_core_name = "",
                label_display_mode = 0,
                right_thumbnail_mode = 0,
                left_thumbnail_mode = 0,
                sort_mode = 0,
                items = virtualItems
            ).apply {
                name = playlistName
                filePath = "" 
            }
        } catch (e: Exception) {
            Log.e("PlaylistManager", "Failed to load virtual playlist [$playlistName] from DB", e)
            null
        }
    }

    suspend fun loadPlaylistNames(context: Context): List<String> = withContext(Dispatchers.IO) {
        val names = mutableSetOf<String>()
        
        // 1. From Database (Source of Truth)
        try {
            val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
            names.addAll(db.gameDao().getDistinctPlaylists())
        } catch (e: Exception) {
            Log.e("PlaylistManager", "Failed to get playlist names from DB", e)
        }
        
        // 2. From Disk (RetroArch compatibility)
        val dirs = getAllPlaylistDirectories(context)
        dirs.forEach { dir ->
            if (dir.exists()) {
                dir.listFiles { _, name -> name.endsWith(".lpl") }?.forEach { file ->
                    val name = file.nameWithoutExtension
                    if (name != "content_favorites" && name != "content_history" && name != "History" && name != "Favorites") {
                        names.add(name)
                    }
                }
            }
        }
        names.toList().sorted()
    }

    private fun getAllPlaylistDirectories(context: Context): List<File> {
        val dirs = mutableSetOf<File>()
        
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
             val f = File(configDirRaw)
             dirs.add(f)
             dirs.add(File(f, "builtin"))
        }

        val externalRoot = Environment.getExternalStorageDirectory()
        val retroArchRoot = File(externalRoot, "retroplayarch")
        dirs.add(retroArchRoot)
        dirs.add(File(retroArchRoot, "playlists"))
        dirs.add(File(retroArchRoot, "playlists/builtin"))
        
        return dirs.filter { it.exists() && it.isDirectory }
    }

    private fun getBuiltinPlaylistDirectories(context: Context): List<File> {
        val dirs = mutableListOf<File>()
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
             dirs.add(File(configDirRaw, "builtin"))
             return dirs
        }
        dirs.add(File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/builtin"))
        return dirs
    }

    suspend fun isFavorite(context: Context, gamePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val dirs = getBuiltinPlaylistDirectories(context)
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
                        if (found) return@withContext true
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        false
    }

    suspend fun toggleFavorite(context: Context, gamePath: String, gameLabel: String, corePath: String, coreName: String, crc32: String, dbName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            var targetFile: File? = null
            val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
            if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                targetFile = File(configDirRaw, "builtin/content_favorites.lpl")
            }
            if (targetFile == null) {
                targetFile = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists/builtin/content_favorites.lpl")
            }
            
            targetFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

            val dirs = getBuiltinPlaylistDirectories(context)
            var foundInFile: File? = null
            val inputFile = File(gamePath)
            val inputPath = try { inputFile.canonicalPath } catch(e:Exception) { inputFile.absolutePath }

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
                clearCache()
                false
            } else {
                val playlist = if (targetFile.exists()) {
                    parseLplFile(targetFile) ?: LplPlaylist("1.5","", "", 0, 0, 0, 0, emptyList())
                } else {
                    LplPlaylist("1.5","", "", 0, 0, 0, 0, emptyList())
                }
                
                val newItem = LplItem(gamePath, gameLabel, corePath, coreName, crc32, dbName)
                val newItems = playlist.items.toMutableList()
                newItems.add(newItem)
                val newPlaylist = playlist.copy(items = newItems)
                
                val json = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                targetFile.writeText(json)
                clearCache()
                true
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun removeFromPlaylist(context: Context, playlistName: String, gamePath: String) = withContext(Dispatchers.IO) {
        val actualPlaylistName = when(playlistName) {
            "Favorites", "content_favorites" -> "content_favorites"
            "History", "content_history" -> "content_history"
            else -> playlistName
        }

        val allDirs = if (actualPlaylistName == "content_favorites" || actualPlaylistName == "content_history") {
            getBuiltinPlaylistDirectories(context)
        } else {
            getAllPlaylistDirectories(context)
        }

        allDirs.forEach { dir ->
            val f = File(dir, "$actualPlaylistName.lpl")
            if (f.exists()) {
                try {
                    val playlist = parseLplFile(f)
                    if (playlist != null) {
                        val inputPath = try { File(gamePath).canonicalPath } catch(e:Exception) { gamePath }
                        val originalSize = playlist.items.size
                        val newItems = playlist.items.filterNot { 
                            val p = try { File(it.path).canonicalPath } catch(e:Exception) { it.path }
                            p == inputPath || it.path == gamePath
                        }
                        
                        if (newItems.size != originalSize) {
                            val newPlaylist = playlist.copy(items = newItems)
                            val json = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                            f.writeText(json)
                            Log.d("PlaylistManager", "Physically removed $gamePath from $actualPlaylistName.lpl")
                        }
                    }
                } catch(e: Exception) {
                    Log.e("PlaylistManager", "Failed to remove $gamePath from $actualPlaylistName.lpl", e)
                }
            }
        }
        clearCache()
    }

    suspend fun removeFromHistory(context: Context, gamePath: String) {
        removeFromPlaylist(context, "content_history", gamePath)
    }

    suspend fun updateCoreForGame(context: Context, playlistName: String, gamePath: String, corePath: String, coreName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            var targetFile: File? = null
            val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
            if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                val f = File(configDirRaw, "$playlistName.lpl")
                if (f.exists()) targetFile = f
            }

            if (targetFile == null) {
                val retroPlayArchDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists")
                val f1 = File(retroPlayArchDir, "$playlistName.lpl")
                if (f1.exists()) targetFile = f1
            }

            if (targetFile == null || !targetFile.exists()) return@withContext false
            val playlist = parseLplFile(targetFile) ?: return@withContext false

            var updated = false
            val newItems = playlist.items.map { item ->
                if (item.path == gamePath) {
                    updated = true
                    LplItem(item.path, item.label, corePath, coreName, item.crc, item.db_name)
                } else {
                    item
                }
            }

            if (updated) {
                val newPlaylist = playlist.copy(items = newItems)
                val newJson = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                targetFile.writeText(newJson)
                clearCache()
                return@withContext true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        false
    }

    suspend fun fixPathsBase(context: Context, newBaseDir: File, onProgress: ((String) -> Unit)? = null): Pair<Int, Int> = withContext(Dispatchers.IO) {
        var totalFixed = 0
        var totalAnalyzed = 0
        
        onProgress?.invoke("Indexation du répertoire ROMs (Veuillez patienter)...")
        val fileIndex = mutableMapOf<String, File>()
        newBaseDir.walk().maxDepth(5).filter { it.isFile }.forEach { file ->
            currentCoroutineContext().ensureActive()
            fileIndex[file.name.lowercase()] = file
        }
        
        val roots = getAllPlaylistDirectories(context)
        roots.forEach { root ->
            root.walk().maxDepth(3).filter { it.isFile && it.extension == "lpl" }.forEach { lplFile ->
                currentCoroutineContext().ensureActive()
                onProgress?.invoke("Analyse : ${lplFile.name}")
                try {
                    val playlist = parseLplFile(lplFile)
                    if (playlist != null) {
                        var updated = false
                        val newItems = playlist.items.map { item ->
                            totalAnalyzed++
                            val lowerPath = item.path.lowercase()
                            val currentFileToCheck = if (item.path.contains("#")) item.path.substringBefore("#") else item.path
                            
                            if (File(currentFileToCheck).exists() && !lowerPath.contains("gamelibrary-data_") && !lowerPath.contains("/ra32/")) {
                                return@map item 
                            }

                            val romsMarker = listOf("/roms/", "/games/", "/retroplayarch/").find { lowerPath.contains(it) }
                            var repairedPath: String? = null

                            if (romsMarker != null) {
                                val idx = lowerPath.indexOf(romsMarker)
                                val suffix = item.path.substring(idx + romsMarker.length)
                                val candidate = File(newBaseDir, suffix).absolutePath.replace("\\", "/") 
                                if (File(if (candidate.contains("#")) candidate.substringBefore("#") else candidate).exists()) {
                                    repairedPath = candidate
                                }
                            }
                            
                            if (repairedPath == null) {
                                val fileName = (if (item.path.contains("#")) item.path.substringBefore("#") else item.path).substringAfterLast("/")
                                val directPath = File(newBaseDir, fileName)
                                if (directPath.exists()) {
                                    repairedPath = if (item.path.contains("#")) directPath.absolutePath.replace("\\", "/") + "#" + item.path.substringAfter("#") else directPath.absolutePath.replace("\\", "/")
                                }
                            }
                            
                            if (repairedPath == null) {
                                val fileName = (if (item.path.contains("#")) item.path.substringBefore("#") else item.path).substringAfterLast("/").lowercase()
                                fileIndex[fileName]?.let { found ->
                                    repairedPath = if (item.path.contains("#")) found.absolutePath.replace("\\", "/") + "#" + item.path.substringAfter("#") else found.absolutePath.replace("\\", "/")
                                }
                            }

                            val finalPath = repairedPath
                            if (finalPath != null && item.path != finalPath) {
                                updated = true
                                totalFixed++
                                onProgress?.invoke("Réparé : ${item.label}")
                                item.copy(path = finalPath)
                            } else {
                                item
                            }
                        }
                        if (updated) {
                            val newPlaylist = playlist.copy(items = newItems)
                            val newJson = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                            lplFile.writeText(newJson)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        if (totalFixed > 0) clearCache()
        Pair(totalFixed, totalAnalyzed)
    }

    suspend fun setPlaylistDefaultCore(context: Context, playlistName: String, corePath: String, coreName: String): Boolean = withContext(Dispatchers.IO) {
        // 1. Update Database (Source of Truth)
        try {
            val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
            db.gameDao().insertPlaylist(com.retroplayarch.browser.retroplay.db.PlaylistEntity(
                name = playlistName,
                lastSyncTimestamp = System.currentTimeMillis(),
                defaultCorePath = corePath,
                defaultCoreName = coreName
            ))
            // Also update the specific playlist config entry if it exists
            db.gameDao().updatePlaylistCore(playlistName, corePath, coreName)
        } catch (e: Exception) {
            Log.e("PlaylistManager", "Failed to update default core in DB for $playlistName", e)
        }

        // 2. Sync to Disk (.lpl) for RetroArch compatibility
        val allDirs = getAllPlaylistDirectories(context)
        var targetFile: File? = allDirs.map { File(it, "$playlistName.lpl") }.find { it.exists() }
        
        if (targetFile != null) {
            try {
                val playlist = parseLplFile(targetFile)
                if (playlist != null) {
                    val newPlaylist = playlist.copy(default_core_path = corePath, default_core_name = coreName)
                    val json = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(newPlaylist)
                    targetFile.writeText(json)
                }
            } catch(e: Exception) {
                e.printStackTrace()
            }
        }
        
        clearCache()
        true
    }

    suspend fun getPlaylistDefaultCore(context: Context, playlistName: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        // 1. Check Database (Source of Truth)
        try {
            val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
            val entity = db.gameDao().getPlaylist(playlistName)
            if (entity != null && entity.defaultCorePath != null && entity.defaultCoreName != null) {
                return@withContext Pair(entity.defaultCorePath!!, entity.defaultCoreName!!)
            }
        } catch (e: Exception) {
            Log.e("PlaylistManager", "Failed to get default core from DB for $playlistName", e)
        }

        // 2. Fallback to Disk (.lpl)
        getAllPlaylistDirectories(context).forEach { dir ->
            val f = File(dir, "$playlistName.lpl")
            if (f.exists()) {
                parseLplFile(f)?.let { 
                    if (it.default_core_path.isNotEmpty()) {
                        return@withContext Pair(it.default_core_path, it.default_core_name)
                    }
                }
            }
        }
        null
    }

    fun getConfiguredPlaylistDir(context: Context): File? {
        val configDirRaw = ConfigFileHelper.readConfigValue(context, "playlist_directory")
        return if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") File(configDirRaw) else null
    }
}
