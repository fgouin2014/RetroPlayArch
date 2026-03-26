package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType
import com.retroplayarch.R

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
        val taskName = getApplication<Application>().getString(R.string.task_core_list)
        startTask(taskName) {
            CoreDownloader.updateExtendedIndex(getApplication())
        }
    }

    fun downloadInfoFiles() {
        val taskName = getApplication<Application>().getString(R.string.task_info_files)
        startTask(taskName) {
            AssetsDownloader.downloadInfoFiles(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadDatabases() {
        val taskName = getApplication<Application>().getString(R.string.task_databases)
        startTask(taskName) {
            AssetsDownloader.downloadDatabases(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun installBundledDatabases() {
        val taskName = getApplication<Application>().getString(R.string.task_local_db)
        startTask(taskName) {
            AssetsDownloader.extractBundledDatabases(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadAssets() {
        val taskName = getApplication<Application>().getString(R.string.task_assets)
        startTask(taskName) {
            AssetsDownloader.downloadAssets(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadCheats() {
        val taskName = getApplication<Application>().getString(R.string.task_cheats)
        startTask(taskName) {
            AssetsDownloader.downloadCheats(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadOverlays() {
        val taskName = getApplication<Application>().getString(R.string.task_overlays)
        startTask(taskName) {
            AssetsDownloader.downloadOverlays(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadShaders() {
        val taskName = getApplication<Application>().getString(R.string.task_shaders_glsl)
        startTask(taskName) {
            AssetsDownloader.downloadShaders(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadSlangShaders() {
        val taskName = getApplication<Application>().getString(R.string.task_shaders_slang)
        startTask(taskName) {
            AssetsDownloader.downloadSlangShaders(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadAudioFilters() {
        val taskName = getApplication<Application>().getString(R.string.task_audio_filters)
        startTask(taskName) {
            AssetsDownloader.downloadAudioFilters(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadVideoFilters() {
        val taskName = getApplication<Application>().getString(R.string.task_video_filters)
        startTask(taskName) {
            AssetsDownloader.downloadVideoFilters(getApplication()) { progress, status ->
                updateProgress(progress, status)
            }
        }
    }

    fun downloadAutoconfig() {
        val taskName = getApplication<Application>().getString(R.string.task_autoconfig)
        startTask(taskName) {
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
                        activeTask = if (prog.isRunning) getApplication<Application>().getString(R.string.updater_thumbnails) else null,
                        progress = prog.current,
                        statusMessage = prog.currentItem,
                        lastResult = if (!prog.isRunning && prog.summary != null) 
                                        UpdateResult(getApplication<Application>().getString(R.string.msg_update_completed), prog.summary) 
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
            activeTask = getApplication<Application>().getString(R.string.updater_thumbnails), 
            progress = 0, 
            statusMessage = getApplication<Application>().getString(R.string.status_starting_service)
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
            val connectingMsg = getApplication<Application>().getString(R.string.status_connecting)
            _uiState.update { it.copy(activeTask = name, progress = 0, statusMessage = connectingMsg, isBusy = true) }
            val result = withContext(Dispatchers.IO) { block() }
            
            val success = result as? Boolean ?: true
            _uiState.update { 
                it.copy(
                    isBusy = false, 
                    activeTask = null,
                    lastResult = if (success) UpdateResult(getApplication<Application>().getString(R.string.success_title), getApplication<Application>().getString(R.string.msg_update_completed)) else null,
                    error = if (!success) getApplication<Application>().getString(R.string.msg_update_failed, name) else null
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
