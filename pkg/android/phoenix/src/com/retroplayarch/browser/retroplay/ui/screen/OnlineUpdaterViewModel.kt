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

    init {
        viewModelScope.launch {
            com.retroplayarch.browser.retroplay.scan.ScanStatusProvider.progress.collect { prog ->
                if (prog.taskName == "Téléchargement des Miniatures") {
                    _uiState.update { it.copy(
                        isBusy = prog.isRunning,
                        activeTask = if (prog.isRunning) "Thumbnails" else null,
                        progress = prog.current,
                        statusMessage = prog.currentItem,
                        lastResult = if (!prog.isRunning && prog.summary != null) 
                                        UpdateResult("Mise à jour terminée", prog.summary) 
                                     else it.lastResult
                    ) }
                }
            }
        }
    }

    fun startThumbnailDownload(
        targetPlaylists: List<PlaylistManager.LplPlaylist>,
        types: Set<ThumbnailType>
    ) {
        val playlistNames = ArrayList(targetPlaylists.map { it.name })
        val typeNames = ArrayList(types.map { it.name })
        
        com.retroplayarch.browser.retroplay.service.ScanService.startThumbnailSync(
            context = getApplication(),
            playlists = playlistNames,
            types = typeNames,
            skipExisting = uiState.value.skipExisting
        )
        
        _uiState.update { it.copy(
            isBusy = true, 
            activeTask = "Thumbnails", 
            progress = 0, 
            statusMessage = "Starting background service..."
        ) }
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
