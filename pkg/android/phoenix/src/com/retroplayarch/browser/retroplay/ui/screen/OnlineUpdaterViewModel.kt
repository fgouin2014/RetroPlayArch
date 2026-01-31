package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.AssetsDownloader
import com.retroplayarch.browser.retroplay.CoreDownloader
import com.retroplayarch.browser.retroplay.PlaylistManager
import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
            val playlists = withContext(Dispatchers.IO) {
                PlaylistManager.loadPlaylists(getApplication())
            }
            _uiState.update { it.copy(isLoadingPlaylists = false, playlists = playlists) }
        }
    }

    fun startThumbnailDownload(targetPlaylists: List<PlaylistManager.LplPlaylist>) {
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
                var successCount = 0
                var existingCount = 0
                var failCount = 0
                val errorLog = mutableListOf<String>()

                allGames.forEachIndexed { index, (playlistName, romBaseName, label) ->
                    updateProgress((index * 100 / allGames.size), "Downloading: $label")
                    
                    // SMART RESOLUTION: Try to resolve the best LibRetro system name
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

                    val gameThumbnailsDir = "$thumbnailsDir/$playlistName" // We keep local folder as playlist name
                    val result = ThumbnailDownloader.downloadForGame(
                        context = getApplication(),
                        consoleName = resolvedSystem, // Use the RESOLVED name for remote lookup
                        gameName = romBaseName,
                        destinationDir = gameThumbnailsDir,
                        thumbnailsBaseDir = thumbnailsDir, // ADDED: New parameter for cross-folder existence check
                        types = setOf(
                            ThumbnailDownloader.ThumbnailType.BOXART,
                            ThumbnailDownloader.ThumbnailType.SCREENSHOT
                        ),
                        fallbackGameName = label,
                        overwrite = !uiState.value.skipExisting
                    )
                    
                    if (result.hasAnyDownload) {
                        if (result.newlyDownloaded) successCount++ else existingCount++
                    } else {
                        failCount++
                        errorLog.add("$label : Introuvable sur le serveur")
                    }
                }

                _uiState.update { 
                    it.copy(
                        isBusy = false,
                        activeTask = null,
                        lastResult = UpdateResult(
                            title = "Mise à jour des miniatures terminée",
                            message = "Nouveaux téléchargements : $successCount\nIgnorés (déjà présents) : $existingCount\nÉchecs/Introuvables : $failCount",
                            details = if (errorLog.isNotEmpty()) errorLog else null
                        )
                    )
                }
            }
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
}

data class OnlineUpdaterUiState(
    val activeTask: String? = null,
    val progress: Int = 0,
    val statusMessage: String = "",
    val isBusy: Boolean = false,
    val isLoadingPlaylists: Boolean = false,
    val playlists: List<PlaylistManager.LplPlaylist> = emptyList(),
    val skipExisting: Boolean = true,
    val lastResult: UpdateResult? = null,
    val error: String? = null
)

data class UpdateResult(
    val title: String,
    val message: String,
    val details: List<String>? = null
)
