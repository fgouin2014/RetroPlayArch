package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.AssetsDownloader
import com.retroplayarch.browser.retroplay.CoreDownloader
import com.retroplayarch.browser.retroplay.PlaylistManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.retroplayarch.browser.retroplay.db.ArcadeMappingManager
import java.io.File

class OnlineUpdaterViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(OnlineUpdaterUiState())
    val uiState: StateFlow<OnlineUpdaterUiState> = _uiState.asStateFlow()

    fun updateCoreList() {
        startTask("Core List") {
            CoreDownloader.updateExtendedIndex(getApplication())
        }
    }

    fun downloadInfoFiles() {
        startTask("Info Files") {
            AssetsDownloader.downloadInfoFiles(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadDatabases() {
        startTask("Databases") {
            AssetsDownloader.downloadDatabases(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun installBundledDatabases() {
        startTask("Local Database Install") {
            AssetsDownloader.extractBundledDatabases(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadAssets() {
        startTask("Assets") {
            AssetsDownloader.downloadAssets(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadCheats() {
        startTask("Cheats") {
            AssetsDownloader.downloadCheats(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadOverlays() {
        startTask("Overlays") {
            AssetsDownloader.downloadOverlays(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadShaders() {
        startTask("Shaders (GLSL)") {
            AssetsDownloader.downloadShaders(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadSlangShaders() {
        startTask("Shaders (Slang)") {
            AssetsDownloader.downloadSlangShaders(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadAudioFilters() {
        startTask("Audio Filters") {
            AssetsDownloader.downloadAudioFilters(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadVideoFilters() {
        startTask("Video Filters") {
            AssetsDownloader.downloadVideoFilters(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadAutoconfig() {
        startTask("Controller Configs") {
            AssetsDownloader.downloadAutoconfig(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    // --- Thumbnails Handling ---

    fun loadPlaylistsForThumbnails() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPlaylists = true) }
            val allPlaylists = withContext(Dispatchers.IO) {
                PlaylistManager.loadPlaylists(getApplication()).filter { playlist ->
                    val pathLower = playlist.filePath.lowercase()
                    val isBuiltin = pathLower.contains("/builtin/") || pathLower.contains("\\builtin\\")
                    
                    !isBuiltin && 
                    playlist.name != "content_history" && 
                    playlist.name != "content_favorites"
                }
            }
            
            val arcadePlaylists = allPlaylists.filter { playlist ->
                val sysInfo = PlaylistManager.identifySystemFromPath(playlist.filePath) ?: 
                             PlaylistManager.identifySystemFromPath(playlist.name)
                sysInfo?.isArcade == true || playlist.name.contains("MAME", true) || playlist.name.contains("FBNeo", true)
            }.sortedBy { it.name }

            val consolePlaylists = allPlaylists.filter { playlist ->
                !arcadePlaylists.contains(playlist)
            }.sortedBy { it.name }

            _uiState.update { it.copy(
                isLoadingPlaylists = false, 
                playlists = allPlaylists,
                arcadePlaylists = arcadePlaylists,
                consolePlaylists = consolePlaylists
            ) }
        }
    }

    fun startThumbnailDownload(
        targetPlaylists: List<PlaylistManager.LplPlaylist>,
        types: Set<ThumbnailType>
    ) {
        viewModelScope.launch {
            val allGames = targetPlaylists.flatMap { playlist ->
                playlist.items.map { item ->
                    val romFile = File(if (item.path.contains("#")) item.path.substringBefore("#") else item.path)
                    val romBaseName = romFile.nameWithoutExtension
                    Triple(playlist.name, romBaseName, item.label)
                }
            }

            if (allGames.isEmpty()) {
                _uiState.update { it.copy(error = "No games found in selected playlist(s)") }
                return@launch
            }

            _uiState.update { it.copy(activeTask = "Thumbnails", progress = 0, statusMessage = "Preparing...", isBusy = true) }

            withContext(Dispatchers.IO) {
                val thumbnailsDir = android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch/thumbnails"
                
                ArcadeMappingManager.ensureLoaded(getApplication())

                // PERFORMANCE: Pre-resolve all systems from games
                val systemsToPreload = mutableSetOf<String>()
                allGames.forEach { triple ->
                    val playlistName = triple.first
                    val label = triple.third
                    
                    var resolved = ThumbnailDownloader.resolveLibretroSystemName(playlistName)
                    if (resolved == playlistName && ThumbnailDownloader.getPlaylistName(playlistName) == null) {
                         // Find item to get db_name
                         val currentItem = targetPlaylists.flatMap { it.items }.find { it.label == label }
                         val dbName = currentItem?.db_name?.removeSuffix(".lpl")?.removeSuffix(".rdb")
                         if (!dbName.isNullOrEmpty()) {
                             resolved = ThumbnailDownloader.resolveLibretroSystemName(dbName)
                         }
                    }
                    systemsToPreload.add(resolved)
                }
                
                systemsToPreload.forEach { resolved ->
                    Log.i("OnlineUpdaterViewModel", "Preloading cache for strict folder: $resolved")
                    ThumbnailDownloader.preloadSystemCache(thumbnailsDir, resolved)
                }

                var successCount = 0
                var partialCount = 0
                var existingCount = 0
                var failCount = 0
                val errorLog = mutableListOf<String>()
                val skipLog = mutableListOf<String>() 

                var lastProgressUpdate = 0L
                allGames.forEachIndexed { index, triple ->
                    val (playlistName, romBaseName, label) = triple
                    
                    // Throttled UI Update: Max 10 per second to keep it "rolling"
                    val now = System.currentTimeMillis()
                    if (now - lastProgressUpdate > 100 || index == allGames.size - 1) {
                        updateProgress((index * 100 / allGames.size), label)
                        lastProgressUpdate = now
                    }
                    var resolvedSystem = ThumbnailDownloader.resolveLibretroSystemName(playlistName)
                    
                    // If the playlist name remains unknown (not mapped and not caught by regex),
                    // try using the db_name from the playlist item metadata.
                    if (resolvedSystem == playlistName && ThumbnailDownloader.getPlaylistName(playlistName) == null) {
                         // Find the item to get its db_name (mixed system support)
                         val currentItem = targetPlaylists.flatMap { it.items }.find { it.label == label }
                         val dbName = currentItem?.db_name?.removeSuffix(".lpl")?.removeSuffix(".rdb")
                         if (!dbName.isNullOrEmpty()) {
                             resolvedSystem = ThumbnailDownloader.resolveLibretroSystemName(dbName)
                         }
                    }

                    // APPLY FILTERS & RESOLVE TRUE ARCADE NAME
                    var trueLabelToDownload = label
                    val isArcade = resolvedSystem == "MAME" || resolvedSystem == "FBNeo - Arcade Games" || resolvedSystem.contains("Arcade", ignoreCase = true)
                    
                    if (isArcade) {
                        val entry = ArcadeMappingManager.getEntry(romBaseName)
                        // Use the true Name from ArcadeMapping if available (e.g. '88 Games), as Libretro uses it for thumbnails
                        if (entry != null && !entry.name.isNullOrEmpty()) {
                            trueLabelToDownload = entry.name ?: ""
                        }
                        
                        // Manufacturer filter
                        val filterManufacturer = uiState.value.selectedManufacturer
                        if (!filterManufacturer.isNullOrEmpty()) {
                            val manufacturer = entry?.manufacturer ?: ""
                            if (!manufacturer.contains(filterManufacturer, ignoreCase = true)) {
                                return@forEachIndexed // Skip this game
                            }
                        }
                    }

                    val gameThumbnailsDir = "$thumbnailsDir/$resolvedSystem"
                    val result = ThumbnailDownloader.downloadForGame(
                        context = getApplication(),
                        consoleName = resolvedSystem, 
                        gameName = romBaseName,
                        destinationDir = gameThumbnailsDir,
                        thumbnailsBaseDir = thumbnailsDir, 
                        types = types,
                        fallbackGameName = trueLabelToDownload,
                        overwrite = !uiState.value.skipExisting
                    ) { status ->
                        updateProgress((index * 100 / allGames.size), status)
                    }
                    
                    if (result.hasAnyDownload) {
                        if (result.newlyDownloaded) {
                            // Determine if it was FULL or PARTIAL based on requested types
                            val allRequestedDownloaded = types.all { type ->
                                when(type) {
                                    ThumbnailDownloader.ThumbnailType.BOXART -> result.boxartDownloaded
                                    ThumbnailDownloader.ThumbnailType.SCREENSHOT -> result.screenshotDownloaded
                                    ThumbnailDownloader.ThumbnailType.TITLE -> result.titleDownloaded
                                }
                            }
                            
                            if (allRequestedDownloaded) {
                                successCount++
                            } else {
                                partialCount++
                            }
                        } else {
                            existingCount++
                            skipLog.add("$label (Complet)")
                        }
                    } else {
                        failCount++
                        errorLog.add("$label : Introuvable sur le serveur")
                    }
                }

                
                // Cleanup Cache
                ThumbnailDownloader.clearCache()
                
                // SAVE PERSISTENT LOG
                saveThumbnailSyncLog(successCount, partialCount, existingCount, failCount, errorLog, skipLog)

                _uiState.update { 
                    it.copy(
                        isBusy = false,
                        activeTask = null,
                        lastResult = UpdateResult(
                            title = "Mise à jour des miniatures terminée",
                            message = "Ignorés (Complet) : $existingCount\nPartiels (Nouveaux types) : $partialCount\nNouveaux (Complets) : $successCount\nÉchecs : $failCount",
                            details = if (errorLog.isNotEmpty()) errorLog else null
                        )
                    )
                }
            }
        }
    }

    private fun saveThumbnailSyncLog(success: Int, partial: Int, skipped: Int, failed: Int, errors: List<String>, skips: List<String>) {
        try {
            val logDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/logs")
            if (!logDir.exists()) logDir.mkdirs()
            val logFile = File(logDir, "last_thumbnail_sync.txt")
            
            val sb = StringBuilder()
            val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            sb.append("--- RetroPlay Thumbnail Sync Log (${format.format(java.util.Date())}) ---\n\n")
            sb.append("Summary:\n")
            sb.append("- Total games processed: ${success + partial + skipped + failed}\n")
            sb.append("- Fully Skipped (All images present): $skipped\n")
            sb.append("- Partial Sync (Added missing types): $partial\n")
            sb.append("- Full Sync (Fresh downloads): $success\n")
            sb.append("- Failed/Missing on server: $failed\n\n")
            
            if (skips.isNotEmpty()) {
                sb.append("Games skipped (already on disk):\n")
                skips.forEach { sb.append("  [SKIP] $it\n") }
                sb.append("\n")
            }

            if (errors.isNotEmpty()) {
                sb.append("Detailed Errors:\n")
                errors.forEach { sb.append("  [FAIL] $it\n") }
            } else {
                sb.append("No errors recorded.\n")
            }
            
            logFile.writeText(sb.toString())
            Log.i("OnlineUpdaterViewModel", "Thumbnail sync log saved to: ${logFile.absolutePath}")
        } catch (e: Exception) {
            Log.e("OnlineUpdaterViewModel", "Failed to save thumbnail log", e)
        }
    }

    // --- Helpers ---

    private fun startTask(name: String, block: suspend () -> Any) {
        viewModelScope.launch {
            _uiState.update { it.copy(activeTask = name, progress = 0, statusMessage = "Connecting...", isBusy = true) }
            val result = withContext(Dispatchers.IO) { block() }
            
            val success = result as? Boolean ?: true
            _uiState.update { 
                it.copy(
                    isBusy = false, 
                    activeTask = null,
                    lastResult = if (success) UpdateResult("Success", "Update of $name completed successfully.") else null,
                    error = if (!success) "Failed to update $name" else null
                )
            }
        }
    }

    private fun updateProgress(progress: Int, message: String) {
        _uiState.update { it.copy(progress = progress, statusMessage = message) }
    }

    fun clearResult() {
        _uiState.update { it.copy(lastResult = null, error = null) }
    }

    fun setSkipExisting(skip: Boolean) {
        _uiState.update { it.copy(skipExisting = skip) }
    }

    fun setSelectedManufacturer(manufacturer: String?) {
        _uiState.update { it.copy(selectedManufacturer = manufacturer) }
    }
}

data class OnlineUpdaterUiState(
    val activeTask: String? = null,
    val progress: Int = 0,
    val statusMessage: String = "",
    val isBusy: Boolean = false,
    val isLoadingPlaylists: Boolean = false,
    val playlists: List<PlaylistManager.LplPlaylist> = emptyList(),
    val arcadePlaylists: List<PlaylistManager.LplPlaylist> = emptyList(),
    val consolePlaylists: List<PlaylistManager.LplPlaylist> = emptyList(),
    val skipExisting: Boolean = true,
    val selectedManufacturer: String? = null,
    val availableManufacturers: List<String> = listOf("Capcom", "SNK", "Namco", "Sega", "Konami", "Taito", "Midway", "Alpha Denshi", "Data East", "Irem", "Kaneko", "Technos", "Toaplan", "Williams"),
    val lastResult: UpdateResult? = null,
    val error: String? = null
)

data class UpdateResult(
    val title: String,
    val message: String,
    val details: List<String>? = null
)
