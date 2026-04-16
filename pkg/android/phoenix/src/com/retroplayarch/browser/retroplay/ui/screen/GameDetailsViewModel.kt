package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ui.common.MediaStatus

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log

import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.SaveStateItem
import com.retroplayarch.browser.retroplay.save.SaveHelper
import com.retroplayarch.browser.retroplay.util.ThemeManager
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.db.ArcadeMappingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import com.retroplayarch.browser.retroplay.ui.common.UiEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

data class GameDetailsUiState(
    val game: GameItem? = null,
    val saveStates: List<SaveStateItem> = emptyList(),
    val dynamicTheme: ThemeManager.DynamicColorScheme? = null,
    val isFavorite: Boolean = false,
    val selectedCoreName: String = "",
    val selectedCorePath: String = "",
    val compatibleCores: List<String> = emptyList(),
    val isAutoLoadEnabled: Boolean = false,
    val isAutoSaveEnabled: Boolean = false,
    val isLoading: Boolean = true,
    val isMediaUpdating: Boolean = false,
    val enrichmentResults: List<Map<String, Any>> = emptyList(),
    val refreshTrigger: Long = 0L,
    val mediaStatuses: Map<ThumbnailType, MediaStatus> = emptyMap(),
    val isFileMissing: Boolean = false,
    val thumbnailsDir: String = "",
    val pickerState: PickerState? = null
)

class GameDetailsViewModel(application: Application) : AndroidViewModel(application) {


    private val _uiState = MutableStateFlow(GameDetailsUiState())
    val uiState: StateFlow<GameDetailsUiState> = _uiState.asStateFlow()

    private val _uiEvents = Channel<UiEvent>()
    val uiEvents = _uiEvents.receiveAsFlow()

    private var gameObservationJob: kotlinx.coroutines.Job? = null

    fun loadGame(context: Context, game: GameItem) {
        viewModelScope.launch {
            // PHOENIX: Full Media Resolution on load to ensure absolute paths for Details Page
            val thumbDir = com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context)
            val resolvedGame = com.retroplayarch.browser.retroplay.GameDataManager.resolveMediaPaths(game, thumbDir)
            
            _uiState.update { it.copy(game = resolvedGame, isLoading = true, thumbnailsDir = thumbDir) }
            
            // PHOENIX V142: Reactive Favorite Sync
            // We observe the DB for this specific game to ensure the 'Heart' icon 
            // is always in sync, even if toggled from a context menu or another screen.
            gameObservationJob?.cancel()
            gameObservationJob = viewModelScope.launch {
                com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
                    .getGameByPathFlow(resolvedGame.path)
                    .collectLatest { entity ->
                        entity?.let {
                            _uiState.update { state -> 
                                state.copy(isFavorite = it.isFavorite) 
                            }
                        }
                    }
            }

            performFullInitialization(context, resolvedGame)
        }
    }

    fun loadGameByPath(context: Context, path: String) {
        // Optimization: Skip if already loaded
        if (_uiState.value.game?.path == path && !_uiState.value.isLoading) return

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val game = com.retroplayarch.browser.retroplay.GameDataManager.getGameItemByPath(context, path)
            if (game != null) {
                loadGame(context, game)
            } else {
                android.util.Log.e("PhoenixUI", "Game not found for path: $path")
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    /**
     * PHOENIX: Lightweight refresh for post-game return.
     * Only updates play stats and save states without re-loading the entire metadata set.
     */
    fun refreshLight(context: Context) {
        val currentGame = _uiState.value.game ?: return
        viewModelScope.launch {
            try {
                // 1. Fetch updated play stats from DB
                val updatedGame = com.retroplayarch.browser.retroplay.GameDataManager.getGameItemByPath(context, currentGame.path, lightMode = true)
                
                // 2. Scan for new save states
                val newSaves = withContext(Dispatchers.IO) {
                    loadSaveStates(context, currentGame.path, _uiState.value.selectedCoreName)
                }

                _uiState.update { it.copy(
                    game = updatedGame ?: currentGame,
                    saveStates = newSaves
                ) }
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Light refresh failed", e)
            }
        }
    }

    private fun performFullInitialization(context: Context, game: GameItem) {
        viewModelScope.launch {
            try {
                // 1. Background Work (IO)
                val sext = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    // Extract Dynamic Theme
                    val themeResult = if (game.screenshotPath.isNotEmpty()) {
                        ThemeManager.extractPaletteFromArtwork(game.screenshotPath)
                    } else null
                    
                    // Load Core Preference
                    val prefs = context.getSharedPreferences("RetroPlayPrefs", Context.MODE_PRIVATE)
                    val defaultCorePath = prefs.getString("DEFAULT_CORE_${game.system}", null)
                    val effectiveCoreFile = if (defaultCorePath != null && File(defaultCorePath).exists()) {
                        File(defaultCorePath).name 
                    } else {
                        game.coreName
                    }
                    
                    // Load Save States
                    val savesResult = loadSaveStates(context, game.path, effectiveCoreFile)
                    
                    // Check Favorite Status
                    val isFavResult = com.retroplayarch.browser.retroplay.PlaylistManager.isFavorite(context, game.path)

                    // Load Compatible Cores
                    val allLocalCores = com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(context)
                    val suggestedByMapping = com.retroplayarch.browser.retroplay.CoreMapping.getCoresForConsole(game.system).toSet()
                    
                    val recommended = allLocalCores
                        .filter { suggestedByMapping.contains(it.id) }
                        .map { it.id }
                    
                    val isArcadeSystem = com.retroplayarch.browser.retroplay.CoreMapping.getCoreType("", game.system, "Emulator") == com.retroplayarch.browser.retroplay.CoreType.ARCADE

                    val metadataCompatible = allLocalCores
                        .filter { core -> 
                            !recommended.contains(core.id) && (
                                core.systems.any { sys ->
                                    sys.contains(game.system, ignoreCase = true) || 
                                    game.system.contains(sys, ignoreCase = true) ||
                                    com.retroplayarch.browser.retroplay.CoreMapping.getConsoleForCore(core.id) == game.system
                                } || (isArcadeSystem && core.type == com.retroplayarch.browser.retroplay.CoreType.ARCADE)
                            )
                        }
                        .map { it.id }

                    val compatibleResult = recommended + metadataCompatible

                    // Determine final path to use
                    val currentDcp = defaultCorePath
                    // FIXED: Respect User-Modified Games (Database Override) over System Defaults
                    val usePref = currentDcp != null && java.io.File(currentDcp).exists() && !game.isUserModified
                    var finalPath = if (usePref) currentDcp!! else game.corePath
                    var finalName = if (usePref) java.io.File(currentDcp!!).name else game.coreName

                    // Fallback: If current core is missing but we have compatibles installed, use the first compatible
                    if (!java.io.File(finalPath).exists() && compatibleResult.isNotEmpty()) {
                        val firstCompatibleId = compatibleResult.first()
                        val firstInstalled = allLocalCores.find { it.id == firstCompatibleId }
                        if (firstInstalled != null) {
                            val coresPath = com.retroplayarch.browser.retroplay.CoreDownloader.getCoresPath(context)
                            finalPath = java.io.File(coresPath, "${firstInstalled.id}_libretro_android.so").absolutePath
                            finalName = firstInstalled.coreName
                        }
                    }

                    val coreInfo = Pair(finalName, finalPath)
                    
                    val autoLoad = checkConfigValue(context, game, finalName, "savestate_auto_load")
                    val autoSave = checkConfigValue(context, game, finalName, "savestate_auto_save")
                    
                    val isMissing = !java.io.File(game.path).exists()
                    
                    Sext(themeResult, savesResult, isFavResult, compatibleResult to coreInfo, autoLoad to autoSave, isMissing)
                }
                val (theme, saves, isFav, compInfo, autoOptions, _) = sext
                val (compatibleResult, coreInfo) = compInfo
                val (autoLoad, autoSave) = autoOptions

                // PHOENIX: Check initial media existence for Media Manager
                val initialMediaStatuses = checkMediaExistence(context, game)

                // 2. Main Thread update
                _uiState.update { 
                    it.copy(
                        dynamicTheme = theme,
                        saveStates = saves,
                        isFavorite = isFav,
                        selectedCoreName = coreInfo.first,
                        selectedCorePath = coreInfo.second,
                        compatibleCores = compatibleResult,
                        isAutoLoadEnabled = autoLoad,
                        isAutoSaveEnabled = autoSave,
                        isFileMissing = sext.sixth,
                        mediaStatuses = initialMediaStatuses,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Error initializing GameDetails for ${game.name}", e)
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    // Helper for tuple-like return in initialize
    private data class Sext<A, B, C, D, E, F>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E, val sixth: F)

    fun applyCore(context: Context, corePath: String, coreName: String) {
        val game = uiState.value.game ?: return
        
        viewModelScope.launch {
            // Reload states for the new core
            val saves = loadSaveStates(context, game.path, coreName)
            
            _uiState.update { 
                it.copy(
                    selectedCoreName = coreName,
                    selectedCorePath = corePath,
                    saveStates = saves
                )
            }
        }
    }

    fun setCore(context: Context, corePath: String, coreName: String, applyToPlaylist: Boolean) {
        val game = uiState.value.game ?: return
        
        viewModelScope.launch {
            // 1. App Preference
            val prefs = context.getSharedPreferences("RetroPlayPrefs", Context.MODE_PRIVATE)
            val systemKey = game.playlistName.ifEmpty { game.system }
            prefs.edit().putString("DEFAULT_CORE_$systemKey", corePath).apply()
            
            // 2. Persistence to LPL
            val plName = game.playlistName.ifEmpty { game.system }
            
            // Always update for this specific game (Remember)
            com.retroplayarch.browser.retroplay.PlaylistManager.updateCoreForGame(
                context, plName, game.path, corePath, coreName
            )

            // Optionally update for entire playlist
            if (applyToPlaylist) {
                com.retroplayarch.browser.retroplay.PlaylistManager.setPlaylistDefaultCore(
                    context, plName, corePath, coreName
                )
            }

            // Persistence to Database (CRITICAL FIX)
            // Ensure the DB entity is updated so that UI reflects the change on next load
            val updatedGame = game.copy(
                 corePath = corePath, 
                 coreName = coreName,
                 isUserModified = true
            )
            com.retroplayarch.browser.retroplay.GameDataManager.updateGameMetadata(context, updatedGame)

            // Update UI
            applyCore(context, corePath, coreName)
            
            // Refresh Auto-Load/Save status for new core
            _uiState.update { 
                it.copy(
                    game = updatedGame, // Update local game object too
                    isAutoLoadEnabled = checkConfigValue(context, game, coreName, "savestate_auto_load"),
                    isAutoSaveEnabled = checkConfigValue(context, game, coreName, "savestate_auto_save")
                ) 
            }
        }
    }

    fun refreshCompatibleCores(context: Context) {
        val game = uiState.value.game ?: return
        viewModelScope.launch {
            try {
                val cores = withContext(Dispatchers.IO) {
                    val allLocalCores = com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(context)
                    val suggestedByMapping = com.retroplayarch.browser.retroplay.CoreMapping.getCoresForConsole(game.system).toSet()
                    
                    val recommended = allLocalCores
                        .filter { suggestedByMapping.contains(it.id) }
                        .map { it.id }
                    
                    val isArcadeSystem = com.retroplayarch.browser.retroplay.CoreMapping.getCoreType("", game.system, "Emulator") == com.retroplayarch.browser.retroplay.CoreType.ARCADE

                    val metadataCompatible = allLocalCores
                        .filter { core -> 
                            !recommended.contains(core.id) && (
                                core.systems.any { sys ->
                                    sys.contains(game.system, ignoreCase = true) || 
                                    game.system.contains(sys, ignoreCase = true) ||
                                    com.retroplayarch.browser.retroplay.CoreMapping.getConsoleForCore(core.id) == game.system
                                } || (isArcadeSystem && core.type == com.retroplayarch.browser.retroplay.CoreType.ARCADE)
                            )
                        }
                        .map { it.id }

                    recommended + metadataCompatible
                }
                
                _uiState.update { it.copy(compatibleCores = cores) }
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Failed to refresh cores", e)
            }
        }
    }

    private fun checkConfigValue(context: Context, game: GameItem, coreName: String, key: String): Boolean {
        val coreKey = com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, coreName)
        val romName = com.retroplayarch.browser.retroplay.ConfigFileHelper.getRetroArchGameName(game.path)
        val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
        val overrideFile = File("$externalRoot/retroplayarch/config/$coreKey/$romName.cfg")
        
        if (overrideFile.exists()) {
            val content = overrideFile.readText()
            return content.contains("$key = \"true\"")
        }
        return false
    }

    fun toggleAutoLoad(context: Context) {
        val game = uiState.value.game ?: return
        val coreName = uiState.value.selectedCoreName
        val coreKey = com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, coreName)
        val romName = com.retroplayarch.browser.retroplay.ConfigFileHelper.getRetroArchGameName(game.path)
        val newState = !uiState.value.isAutoLoadEnabled

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.retroplayarch.browser.retroplay.ConfigFileHelper.setGameAutoLoad(context, coreKey, romName, newState)
            _uiState.update { it.copy(isAutoLoadEnabled = newState) }
        }
    }

    fun toggleAutoSave(context: Context) {
        val game = uiState.value.game ?: return
        val coreName = uiState.value.selectedCoreName
        val coreKey = com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, coreName)
        val romName = com.retroplayarch.browser.retroplay.ConfigFileHelper.getRetroArchGameName(game.path)
        val newState = !uiState.value.isAutoSaveEnabled

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.retroplayarch.browser.retroplay.ConfigFileHelper.setGameAutoSave(context, coreKey, romName, newState)
            _uiState.update { it.copy(isAutoSaveEnabled = newState) }
        }
    }

    private suspend fun loadSaveStates(context: Context, gamePath: String, coreFileName: String): List<SaveStateItem> {
        val scanRes = SaveHelper.scanGameSaves(context, gamePath, coreFileName)
        val dateFormat = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
        
        return scanRes.first.states.map { state ->
            SaveStateItem(
                slot = try { state.slotString.filter { it.isDigit() }.toInt() } catch (e: Exception) { -1 },
                title = state.slotString,
                date = dateFormat.format(Date(state.date)),
                path = state.file.absolutePath,
                thumbnailPath = state.screenshotPath ?: "",
                coreName = state.directoryLabel,
                isAuto = state.slotString == "Auto"
            )
        }
    }

    fun toggleFavorite(context: Context) {
        val game = uiState.value.game ?: return
        viewModelScope.launch {
            // PHOENIX V142: Use centralized toggle logic to ensure DB sync and cache invalidation
            com.retroplayarch.browser.retroplay.GameDataManager.toggleFavorite(context, game.path)
        }
    }

    fun downloadThumbnails(context: Context) {
        // Legacy wrapper for "Download All" behavior
        downloadSpecificMedia(context, setOf(
            com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.BOXART,
            com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.SCREENSHOT,
            com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.TITLE
        ))
    }

    fun downloadSpecificMedia(
        context: Context, 
        types: Set<ThumbnailType>
    ) {
        val game = uiState.value.game ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isMediaUpdating = true) }
            try {
                _uiState.update { it.copy(mediaStatuses = it.mediaStatuses + types.associateWith { MediaStatus.DOWNLOADING }) }
                val configPath = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(context)
                // 1. Get destination directory
                val thumbDir = LibraryUiState.getThumbnailsDir(context)
                val destinationDir = thumbDir // Base dir
                
                // 2. Resolve System Name
                val resolvedSystem = ThumbnailDownloader.resolveLibretroSystemName(game.system)
                val destinationDirWithSystem = "$thumbDir/$resolvedSystem"

                val result = ThumbnailDownloader.downloadForGame(
                    context = context,
                    consoleName = resolvedSystem,
                    gameName = File(game.path).nameWithoutExtension,
                    destinationDir = destinationDirWithSystem,
                    thumbnailsBaseDir = thumbDir,
                    fallbackGameName = game.name,
                    types = types,
                    progressCallback = { type, status ->
                        _uiState.update { it.copy(mediaStatuses = it.mediaStatuses + (type to status)) }
                    }
                )
                
                if (result.newlyDownloaded) {
                    // Fetch the visually updated GameItem from cache resolving the new local files
                    val updatedGame = com.retroplayarch.browser.retroplay.GameDataManager.refreshGameInCache(context, game.path) ?: game
                    loadGame(context, updatedGame)
                 // Update trigger to refresh UI
                _uiState.update { it.copy(refreshTrigger = System.currentTimeMillis()) }
                android.util.Log.d("GameDetailsVM", "Media download triggered refresh: ${_uiState.value.refreshTrigger}")
                }
                
                // Clear statuses after a short delay or set to final
                _uiState.update { 
                    it.copy(mediaStatuses = it.mediaStatuses + types.map { t -> 
                        t to (if (result.isTypeDownloaded(t)) MediaStatus.PRESENT else MediaStatus.FAILED)
                    })
                }
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Granular download failed", e)
                _uiState.update { it.copy(mediaStatuses = it.mediaStatuses + types.associateWith { MediaStatus.FAILED }) }
            } finally {
                _uiState.update { it.copy(isMediaUpdating = false) }
            }
        }
    }

    fun refreshMetadata(context: Context, game: GameItem) {
        // Optimization: Only refresh if description is empty or generic path
        if (game.description.isNotEmpty() && game.description != game.path) return

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val romFile = File(game.path)
            
            // 1. Try Local/Global XML
            val localMeta = com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(context, romFile, game.system)
            
            // 2. Try RDB
            val dbName = game.dbName.removeSuffix(".lpl").removeSuffix(".rdb")
            val rdbMeta = if (dbName.isNotEmpty()) {
                 com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, game.name, md5 = game.md5)
            } else null

            // 3. Extract New Metadata
            val newDesc = localMeta?.description.takeIf { !it.isNullOrEmpty() } 
                ?: (rdbMeta?.get("description") as? String) 
                ?: ""
            
            val newUsers = localMeta?.players.takeIf { !it.isNullOrEmpty() }
                ?: (rdbMeta?.get("users")?.toString())
                ?: ""

            if ((newDesc.isNotEmpty() && newDesc != game.description) || (newUsers.isNotEmpty() && newUsers != game.users)) {
                val updatedGame = game.copy(
                    description = if (newDesc.isNotEmpty()) newDesc else game.description,
                    users = if (newUsers.isNotEmpty()) newUsers else game.users,
                    isUserModified = true
                )
                // Persistence
                com.retroplayarch.browser.retroplay.GameDataManager.updateGameMetadata(context, updatedGame)
                
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    _uiState.update { it.copy(game = updatedGame) }
                }
            }
        }
    }

    fun updateMetadata(context: Context, updatedGame: GameItem) {
        viewModelScope.launch {
            com.retroplayarch.browser.retroplay.GameDataManager.updateGameMetadata(context, updatedGame)
            _uiState.update { it.copy(game = updatedGame) }
        }
    }

    fun deleteGameEntry(context: Context) {
        val game = uiState.value.game ?: return
        viewModelScope.launch {
            com.retroplayarch.browser.retroplay.GameDataManager.deleteGame(context, game.path)
            // The UI will likely close this activity or screen once the game is deleted
        }
    }

    fun searchMetadata(context: Context, query: String) {
        val game = uiState.value.game ?: return
        if (query.length < 2) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                // Use the RDB system name from the game item
                // Remove ".lpl" or ".rdb" suffix if present in dbName, or use system property
                val systemName = game.dbName.removeSuffix(".lpl").removeSuffix(".rdb").ifEmpty { game.system }
                
                val results = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    // Ensure the system RDB is loaded before searching
                    com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, systemName)
                    com.retroplayarch.browser.retroplay.db.RDBManager.findCandidates(systemName, query)
                }
                
                _uiState.update { it.copy(enrichmentResults = results) }
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Enrichment search failed for ${game.name}", e)
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun applyEnrichment(context: Context, metadata: Map<String, Any>, selectedFields: Set<String>) {
        val game = uiState.value.game ?: return
        
        val newName = if(selectedFields.contains("name")) metadata["name"] as? String ?: game.name else game.name
        val newDesc = if(selectedFields.contains("description")) metadata["description"] as? String ?: game.description else game.description
        val newDev = if(selectedFields.contains("developer")) metadata["developer"] as? String ?: game.developer else game.developer
        val newPub = if(selectedFields.contains("publisher")) metadata["publisher"] as? String ?: game.publisher else game.publisher
        
        val newYear = if(selectedFields.contains("releaseyear")) metadata["releaseyear"] as? Int ?: game.releaseyear else game.releaseyear
        val newUsers = if(selectedFields.contains("users")) metadata["users"] as? String ?: game.users else game.users
        
        val newGenre = if(selectedFields.contains("genre")) metadata["genre"] as? String ?: game.genre else game.genre

        val updatedGame = game.copy(
            name = newName,
            description = newDesc,
            developer = newDev,
            publisher = newPub,
            genre = newGenre,
            releaseyear = newYear,
            users = newUsers,
            isUserModified = true
        )

        updateMetadata(context, updatedGame)
        
        // Clear results after application
        _uiState.update { it.copy(enrichmentResults = emptyList()) }
    }

    suspend fun searchMetadataOnline(
        query: String, 
        systemName: String, 
        isFilename: Boolean = false,
        ssId: String = "",
        md5: String = "",
        crc: String = ""
    ): List<Map<String, String>> {
        val context = getApplication<android.app.Application>().applicationContext
        val results = mutableListOf<Map<String, String>>()
        
        // PHOENIX: In [WEB] mode, we act as a "Complement". 
        // We prioritize exact matches if we already have IDs or Hashes.
        
        // PHASE 1: Try ScreenScraper ID first (Exact match)
        if (ssId.isNotEmpty()) {
            try {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getGameById(context, ssId, systemName)?.let {
                    val mutableResult = it.toMutableMap()
                    mutableResult["source"] = "ONLINE (EXACT)"
                    results.add(mutableResult)
                }
            } catch (e: Exception) { Log.e("GameDetailsVM", "SS_ID fetch failed: ${e.message}") }
        }

        // PHASE 2: Try Hash match if no SS_ID or if results still empty
        if (results.isEmpty() && (md5.isNotEmpty() || (crc.isNotEmpty() && crc != "00000000"))) {
            try {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getGameByHash(context, md5, crc, systemName)?.let {
                    val mutableResult = it.toMutableMap()
                    mutableResult["source"] = "ONLINE (HASH)"
                    results.add(mutableResult)
                }
            } catch (e: Exception) { Log.e("GameDetailsVM", "Hash fetch failed: ${e.message}") }
        }

        // PHASE 3: Fallback to Search (Manual browsing)
        try {
            val onlineResults = if (isFilename) {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.searchGamesByFilename(context, query, systemName)
            } else {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.searchGames(context, query, systemName)
            }
            // Tag them
            onlineResults.forEach { 
                val mutableResult = it.toMutableMap()
                mutableResult["source"] = "ONLINE"
                results.add(mutableResult)
            }
        } catch (e: Exception) { Log.e("GameDetailsVM", "Online search failed: ${e.message}") }
        
        return results.distinctBy { (it["ss_id"] ?: it["name"] ?: "").lowercase() }
    }

    suspend fun scrapeMetadata(context: android.content.Context, game: GameItem, overrideQuery: String = ""): Map<String, String>? {
        com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
        val gameLogName = game.path.substringAfterLast("/")
        return withContext(Dispatchers.IO) {
            val crc = game.crc.trim().uppercase()
            val md5 = game.md5.trim().uppercase()
            val userIntentQuery = overrideQuery.trim()

            // 0. PHOENIX: High-Fidelity Arcade Mapping (Priorité #1 si système Arcade)
            val isArcade = game.system.contains("MAME", ignoreCase = true) || 
                          game.system.contains("FBNeo", ignoreCase = true) ||
                          game.system.contains("Arcade", ignoreCase = true) ||
                          game.system.contains("FinalBurn", ignoreCase = true)
            
            if (isArcade) {
                val romName = java.io.File(game.path).nameWithoutExtension
                val arcadeEntry = ArcadeMappingManager.getEntry(romName)
                if (arcadeEntry != null) {
                    android.util.Log.i("GameDetailsVM", "[$gameLogName] Arcade Match Found: ${arcadeEntry.name}")
                    return@withContext mapOf(
                        "name" to (arcadeEntry.name ?: ""),
                        "developer" to (arcadeEntry.manufacturer ?: ""),
                        "publisher" to (arcadeEntry.manufacturer ?: ""),
                        "releaseDate" to (arcadeEntry.year ?: ""),
                        "users" to if (arcadeEntry.players > 0) arcadeEntry.players.toString() else "",
                        "arcadeButtons" to if (arcadeEntry.count > 0) arcadeEntry.count.toString() else "",
                        "orientation" to (arcadeEntry.orientation ?: ""),
                        "description" to "Arcade System: ${arcadeEntry.manufacturer ?: "Generic Arcade"}"
                    )
                }
            }

            // 1. If manual search is provided, try Local first, then Online
            if (userIntentQuery.isNotEmpty()) {
                android.util.Log.d("GameDetailsVM", "[$gameLogName] Manual Title provided ('$userIntentQuery'), searching Local first.")
                val romNameWithExt = game.path.substringAfterLast("/").substringAfterLast("\\")
                val romNameNoExt = romNameWithExt.substringBeforeLast(".")

                var localResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                    name = userIntentQuery,
                    hintPath = game.path,
                    strict = false,
                    systemHint = game.system,
                    bypassCache = true // PHOENIX: Force fresh DB lookup for AUTO
                )

                // PHOENIX: Try variants for better Arcade results
                if (localResult == null) {
                    localResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                        name = romNameWithExt,
                        hintPath = game.path,
                        strict = false,
                        systemHint = game.system,
                        bypassCache = true
                    )
                }

                if (localResult == null) {
                    localResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                        name = romNameNoExt,
                        hintPath = game.path,
                        strict = false,
                        systemHint = game.system,
                        bypassCache = true
                    )
                }

                if (localResult != null) return@withContext localResult

                // Fallback to Online for manual title
                android.util.Log.d("GameDetailsVM", "[$gameLogName] Local fail for '$userIntentQuery', trying ScreenScraper.")
                val onlineResult = com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                    context = context,
                    romPath = game.path,
                    romLabel = userIntentQuery,
                    systemName = game.system
                )
                if (onlineResult != null) return@withContext onlineResult
            }

            // 2. Default [AUTO] Flow: Priority to LOCAL (CRC -> MD5 -> Name)
            android.util.Log.i("GameDetailsVM", "[$gameLogName] [AUTO] triggering Local-First identification.")
            
            // Try Local CRC Match
            if (crc.isNotEmpty() && crc != "DETECT" && crc != "00000000") {
                val crcResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(crc, sanitize = false, systemHint = game.system)
                if (crcResult != null) {
                    android.util.Log.d("GameDetailsVM", "[$gameLogName] Local SUCCESS (CRC Match).")
                    return@withContext crcResult
                }
            }
            
            // Try Local MD5 Match
            if (md5.isNotEmpty()) {
                val md5Result = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByMd5(md5, sanitize = false, systemHint = game.system)
                if (md5Result != null) {
                    android.util.Log.d("GameDetailsVM", "[$gameLogName] Local SUCCESS (MD5 Match).")
                    return@withContext md5Result
                }
            }

            // 3. Fallback: Local Name match
            val romNameNoExt = java.io.File(game.path).nameWithoutExtension
            val romNameWithExt = java.io.File(game.path).name
            
            android.util.Log.d("GameDetailsVM", "[$gameLogName] Fallback to Name match ('$romNameNoExt' or '$romNameWithExt').")

            var nameResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                name = romNameNoExt,
                hintPath = game.path,
                strict = false,
                bypassCache = true,
                sanitize = false,
                systemHint = game.system
            )

            if (nameResult == null) {
                nameResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                    name = romNameWithExt,
                    hintPath = game.path,
                    strict = false,
                    bypassCache = true,
                    sanitize = false,
                    systemHint = game.system
                )
            }

            if (nameResult != null) {
                android.util.Log.d("GameDetailsVM", "[$gameLogName] Local SUCCESS (Name Match).")
                return@withContext nameResult
            }

            // 3.5. PHOENIX: Deep RDB Lookup (Libretro SQLite) for official metadata baseline
            val dbName = game.dbName.removeSuffix(".lpl").removeSuffix(".rdb")
            if (dbName.isNotEmpty()) {
                com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, dbName)
                val rdbResult = com.retroplayarch.browser.retroplay.db.RDBManager.getMetadata(context, dbName, game.name, md5 = md5)
                if (rdbResult != null) {
                    android.util.Log.d("GameDetailsVM", "[$gameLogName] Local SUCCESS (RDB Match).")
                    // Map RDB users to string for consistency
                    val finalMap = rdbResult.toMutableMap()
                    rdbResult["users"]?.let { finalMap["users"] = it.toString() }
                    return@withContext finalMap.mapValues { it.value.toString() }
                }
            }

            // 4. Final Resort: Online Search only if everything local failed
            android.util.Log.i("GameDetailsVM", "[$gameLogName] [AUTO] Local failed, trying ScreenScraper as last resort.")
            return@withContext com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                context = context,
                romPath = game.path,
                romLabel = game.label.ifEmpty { game.name },
                crc = crc,
                md5 = md5,
                systemName = game.system
            )
        }
    }

    fun scrapeGame(context: android.content.Context, game: GameItem) {
         viewModelScope.launch {
            val scraped = scrapeMetadata(context, game)
            if (scraped != null) {
                val updated = game.copy(
                    name = (scraped["name"] ?: game.name) as String, // PHOENIX: Persistence of the new title
                    label = (scraped["name"] ?: game.label) as String, // Update display label too
                    description = (scraped["description"] ?: game.description) as String,
                    genre = (scraped["genre"] ?: game.genre) as String,
                    releaseyear = PhoenixScannerUtils.extractYear(scraped["releaseDate"] as? String),
                    developer = (scraped["developer"] ?: game.developer) as String,
                    publisher = (scraped["publisher"] ?: game.publisher) as String,
                    users = (scraped["users"] ?: scraped["players"] ?: game.users) as String, // PHOENIX: Save Player Count
                    isUserModified = true
                )
                // Refresh local state to show changes (UI Only)
                _uiState.update { it.copy(game = updated, refreshTrigger = System.currentTimeMillis()) }
                android.util.Log.i("GameDetailsVM", "[${game.path.substringAfterLast("/")}] [AUTO] SUCCESS. UI updated, awaiting manual save.")
                _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_metadata_fetched))
            } else {
                _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_no_data_found, isError = true))
            }
         }
    }


    fun openMediaPicker(game: GameItem, type: ThumbnailType) {
        _uiState.update { it.copy(pickerState = PickerState(game, type)) }
    }

    fun closeMediaPicker() {
        _uiState.update { it.copy(pickerState = null) }
    }

    fun updateMediaFromPicker(context: Context, path: String) {
        val state = _uiState.value.pickerState ?: return
        val game = state.game
        val type = state.type

        viewModelScope.launch(Dispatchers.IO) {
            val updatedGame = when (type) {
                ThumbnailType.BOXART -> game.copy(imagePath = path)
                ThumbnailType.SCREENSHOT -> game.copy(screenshotPath = path)
                ThumbnailType.TITLE -> game.copy(titleScreenPath = path)
            }
            
            com.retroplayarch.browser.retroplay.GameDataManager.updateGameMetadata(context, updatedGame)
            
            withContext(Dispatchers.Main) {
                closeMediaPicker()
                // Update local game state
                _uiState.update { 
                    it.copy(
                        game = updatedGame, 
                        mediaStatuses = it.mediaStatuses + (type to MediaStatus.PRESENT),
                        refreshTrigger = System.currentTimeMillis()
                    ) 
                }
            }
        }
    }

    fun clearMedia(context: Context, game: GameItem, type: ThumbnailType) {
        viewModelScope.launch(Dispatchers.IO) {
            val pathToDelete = when(type) {
                ThumbnailType.BOXART -> game.imagePath
                ThumbnailType.SCREENSHOT -> game.screenshotPath
                ThumbnailType.TITLE -> game.titleScreenPath
            }
            
            if (pathToDelete.isNotEmpty()) {
                val f = File(pathToDelete)
                if (f.exists()) f.delete()
            }

            val updatedGame = when (type) {
                ThumbnailType.BOXART -> game.copy(imagePath = "")
                ThumbnailType.SCREENSHOT -> game.copy(screenshotPath = "")
                ThumbnailType.TITLE -> game.copy(titleScreenPath = "")
            }
            
            com.retroplayarch.browser.retroplay.GameDataManager.updateGameMetadata(context, updatedGame)
            
            withContext(Dispatchers.Main) {
                _uiState.update { 
                    it.copy(
                        game = updatedGame, 
                        mediaStatuses = it.mediaStatuses + (type to MediaStatus.MISSING),
                        refreshTrigger = System.currentTimeMillis()
                    ) 
                }
            }
        }
    }

    private fun checkMediaExistence(context: Context, game: GameItem): Map<ThumbnailType, MediaStatus> {
        return ThumbnailType.values().associate { type ->
            val path = when(type) {
                ThumbnailType.BOXART -> game.imagePath
                ThumbnailType.SCREENSHOT -> game.screenshotPath
                ThumbnailType.TITLE -> game.titleScreenPath
            }
            type to (if (path.isNotEmpty() && File(path).exists()) MediaStatus.PRESENT else MediaStatus.MISSING)
        }
    }
}
