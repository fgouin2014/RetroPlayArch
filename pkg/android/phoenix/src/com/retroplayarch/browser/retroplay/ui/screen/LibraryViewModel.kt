package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ui.common.MediaStatus

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.SavedStateHandle
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.db.RDBManager
import com.retroplayarch.browser.retroplay.db.ArcadeMappingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.retroplayarch.R
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.*
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import com.retroplayarch.browser.retroplay.ui.common.UiEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

enum class CategoryTab { CONSOLE, ARCADE }

/**
 * ViewModel for the Library Screen.
 * Handles loading game lists, Alphabetical indexing, and Paging (20 items/page).
 */
class LibraryViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val PAGE_SIZE = 20
    private val PREFS_NAME = "RetroPlayPrefs"
    private val PREF_ALPHABET_OPEN = "library_alphabet_open"
    private val KEY_SHOW_FAILURES = "show_failed_enrichments"

    private val _uiState = MutableStateFlow<LibraryUiState>(LibraryUiState.Loading)
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _uiEvents = Channel<UiEvent>()
    val uiEvents = _uiEvents.receiveAsFlow()

    private var allGames = listOf<GameItem>()
    private var globalGames = listOf<GameItem>()
    private var currentPlaylistName: String = ""
    
    private val _immediateSearchQuery = MutableStateFlow(savedStateHandle.get<String>("search") ?: "")
    val immediateSearchQuery = _immediateSearchQuery.asStateFlow()

    private var filterJob: kotlinx.coroutines.Job? = null
    private var playlistJob: kotlinx.coroutines.Job? = null
    private var dataCollectionJob: kotlinx.coroutines.Job? = null
    
    // State persistence via SavedStateHandle
    private var searchQuery: String
        get() = savedStateHandle["search"] ?: ""
        set(value) { savedStateHandle["search"] = value }

    private var currentLetter: String
        get() = savedStateHandle["current_letter"] ?: ""
        set(value) { savedStateHandle["current_letter"] = value }

    private var selectedGenre: String
        get() = savedStateHandle["genre"] ?: ""
        set(value) { savedStateHandle["genre"] = value }

    private var selectedYear: String
        get() = savedStateHandle["selected_year"] ?: ""
        set(value) { savedStateHandle["selected_year"] = value }

    private var selectedPlayerCount: String
        get() = savedStateHandle["selected_players"] ?: ""
        set(value) { savedStateHandle["selected_players"] = value }

    private var selectedManufacturer: String
        get() = savedStateHandle["selected_manufacturer"] ?: ""
        set(value) { savedStateHandle["selected_manufacturer"] = value }

    private var currentPage: Int
        get() = savedStateHandle["current_page"] ?: 0
        set(value) { savedStateHandle["current_page"] = value }

    private var globalSearchEnabled: Boolean
        get() = savedStateHandle["global"] ?: false
        set(value) { savedStateHandle["global"] = value }

    private var alphabetOpen: Boolean
        get() = savedStateHandle["alphabet_open"] ?: getApplication<Application>().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(PREF_ALPHABET_OPEN, false)
        set(value) { savedStateHandle["alphabet_open"] = value }

    private var searchOpen: Boolean
        get() = savedStateHandle["search_open"] ?: false
        set(value) { savedStateHandle["search_open"] = value }

    private var showCategoryExplorer: Boolean
        get() = savedStateHandle["category_explorer"] ?: false
        set(value) { savedStateHandle["category_explorer"] = value }

    private var gridColumns: Int
        get() = savedStateHandle["grid_columns"] ?: 2
        set(value) { savedStateHandle["grid_columns"] = value }

    private val _selectedCategoryTab = MutableStateFlow(CategoryTab.CONSOLE)
    val selectedCategoryTab: StateFlow<CategoryTab> = _selectedCategoryTab.asStateFlow()

    init {
        // PHOENIX V8.9: ONE-TIME MAINTENANCE TRIGGER
        viewModelScope.launch {
            val context = getApplication<Application>()
            val prefs = context.getSharedPreferences("phoenix_prefs", android.content.Context.MODE_PRIVATE)
            val cleaned = prefs.getBoolean("synopsis_cleaned_v2", false)
            if (!cleaned) {
                com.retroplayarch.browser.retroplay.GameDataManager.cleanExistingSynopses(context)
                prefs.edit().putBoolean("synopsis_cleaned_v2", true).apply()
            }
        }
        
        // PHOENIX V100: REACTIVE UI REFRESH
        // Observes global refresh signals from GameDataManager (triggered by ScanService or reconcileAllMedia)
        // to ensure the library UI updates immediately when background syncs finish.
        viewModelScope.launch {
            com.retroplayarch.browser.retroplay.GameDataManager.allGamesFlow.collect { list ->
                if (list.isNotEmpty() && currentPlaylistName.isNotEmpty()) {
                    android.util.Log.i("LibraryVM", "Global refresh detected for $currentPlaylistName, re-triggering data collection.")
                    startDataCollection()
                }
            }
        }
    }

    /**
     * Loads games for a specific playlist and enriches them with metadata from RDB.
     */
    fun loadPlaylist(context: Context, playlistName: String, initialManufacturer: String? = null) {
        playlistJob?.cancel()
        dataCollectionJob?.cancel()
        currentPlaylistName = playlistName
        
        playlistJob = viewModelScope.launch {
            // SOFT LOADING: Only show loading state if we have no games yet
            if (allGames.isEmpty()) {
                _uiState.value = LibraryUiState.Loading
            }
            
            try {
                // Ensure context is valid, though Application context is safe
                if (playlistName.isEmpty()) throw IllegalArgumentException("Playlist name cannot be empty")

                // 2. Map clean names to internal file names OR Unified Category Prefixes
                val targetPlaylist = when(playlistName) {
                    "Favorites" -> "content_favorites"
                    "History" -> "content_history"
                    "FBNeo Arcade" -> "ARCADE_FBNEO"
                    "MAME Arcade" -> "ARCADE_MAME"
                    "Arcade Hacks" -> "ARCADE_HACKS"
                    "Arcade Hacks & Prototypes" -> "ARCADE_HACKS"
                    else -> playlistName
                }

                // PHOENIX: For Virtual Playlists (Favorites/History), we must ensure the LPL is synced to DB 
                // since getCategoryFlow only looks at the DB.
                if (playlistName == "History" || playlistName == "Favorites") {
                    com.retroplayarch.browser.retroplay.GameDataManager.loadGamesByPlaylist(context, targetPlaylist)
                }

                // Identify if it's an Arcade view based on name
                val isArcadeView = playlistName.startsWith("Arcade") ||
                                  playlistName.contains("Arcade", ignoreCase = true) ||
                                  playlistName.contains("MAME", ignoreCase = true) ||
                                  playlistName.contains("FBNeo", ignoreCase = true)

                // Reset filters for Global Search from Dashboard
                if (playlistName == "Any" || searchQuery.isNotEmpty() || initialManufacturer != null) {
                    currentLetter = ""
                    selectedGenre = ""
                    selectedYear = ""
                    selectedPlayerCount = ""
                    selectedManufacturer = initialManufacturer ?: ""
                }

                // 3. PARALLEL DATA LOADING
                val coresDeferred = async(Dispatchers.IO) { com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(context) }
                val systemsDeferred = async(Dispatchers.IO) { com.retroplayarch.browser.retroplay.ui.common.SystemProvider.getSystems(context) }
                
                // Get logo for theme extraction (Fast call)
                val logo = GameDataManager.resolveConsoleLogo(context, null, if (playlistName.startsWith("Arcade")) playlistName.replace("Arcade ", "") else playlistName)
                val themeDeferred = async(Dispatchers.IO) {
                    try {
                        when (logo) {
                            is java.io.File -> com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(logo.absolutePath)
                            is android.graphics.Bitmap -> com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromBitmap(logo)
                            else -> null
                        }
                    } catch (e: Exception) { null }
                }

                val allLocalCores = coresDeferred.await()
                val systemsRaw = systemsDeferred.await()
                val dynamicTheme = themeDeferred.await()

                val suggestedByMapping = com.retroplayarch.browser.retroplay.CoreMapping.getCoresForConsole(playlistName).toSet()
                val isArcadeSystem = isArcadeView || com.retroplayarch.browser.retroplay.CoreMapping.getCoreType("", playlistName, "Emulator") == com.retroplayarch.browser.retroplay.CoreType.ARCADE

                val compatible = allLocalCores.filter { core ->
                    core.systems.any { it.contains(playlistName, ignoreCase = true) } ||
                    suggestedByMapping.contains(core.id) ||
                    suggestedByMapping.contains(core.id.replace("_libretro", "")) ||
                    (isArcadeSystem && core.type == com.retroplayarch.browser.retroplay.CoreType.ARCADE)
                }.map { it.id }
                
                // Effective default core resolution
                var finalDefaultPath = com.retroplayarch.browser.retroplay.PlaylistManager.getPlaylistDefaultCore(context, playlistName)?.first ?: ""
                if (finalDefaultPath.isNotEmpty() && !java.io.File(finalDefaultPath).exists() && compatible.isNotEmpty()) {
                    val firstCompatibleId = compatible.first()
                    val firstInstalled = allLocalCores.find { it.id == firstCompatibleId }
                    if (firstInstalled != null) {
                        val coresPath = com.retroplayarch.browser.retroplay.CoreDownloader.getCoresPath(context)
                        finalDefaultPath = java.io.File(coresPath, "${firstInstalled.id}_libretro_android.so").absolutePath
                    }
                }

                val systems = systemsRaw.filter { item ->
                        val isSpecial = item.name == "Favorites" || item.name == "History"
                        val isArcadeRoot = item.name == "MAME Arcade" || item.name == "FBNeo Arcade"
                        val isConsole = item.type == com.retroplayarch.browser.retroplay.ui.common.SystemType.ITEM && item.parentSystem == null
                        isSpecial || isArcadeRoot || (isConsole && !isArcadeRoot)
                    }.sortedBy { it.name }

                // Initial UI state update
                val currentState = _uiState.value
                val shouldUpdateInitialState = currentState !is LibraryUiState.Success || currentState.selectedSystem != playlistName

                if (shouldUpdateInitialState) {
                    _uiState.value = LibraryUiState.Success(
                        allGames = emptyList(), 
                        displayGames = emptyList(),
                        isInitialLoading = true, // PHOENIX: Set loading flag to avoid "0 results" flicker
                        availableSystems = systems,
                        selectedSystem = playlistName,
                        currentDefaultCorePath = finalDefaultPath,
                        compatibleCores = compatible,
                        dynamicTheme = dynamicTheme,
                        gridColumns = gridColumns,
                        searchQuery = searchQuery,
                        globalSearchEnabled = globalSearchEnabled,
                        currentLetter = currentLetter,
                        selectedGenre = selectedGenre,
                        selectedYear = selectedYear,
                        selectedPlayerCount = selectedPlayerCount,
                        selectedManufacturer = selectedManufacturer,
                        showFailuresEnabled = getApplication<Application>().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_FAILURES, true)
                    )
                } else {
                    _uiState.update { currentStateInternal ->
                        if (currentStateInternal is LibraryUiState.Success) currentStateInternal.copy(
                            availableSystems = systems,
                            currentDefaultCorePath = finalDefaultPath,
                            compatibleCores = compatible,
                            dynamicTheme = dynamicTheme
                        ) else currentStateInternal
                    }
                }

                // 5. START OBSERVING FILTERED FLOW (PHOENIX V15: Database-First)
                startDataCollection()

            } catch (e: Exception) {
                android.util.Log.e("LibraryVM", "Error loading playlist", e)
                _uiState.value = LibraryUiState.Error(getApplication<Application>().getString(R.string.msg_library_load_failed, e.message ?: "Unknown"))
            }
        }
    }

    fun downloadSpecificMedia(
        context: Context, 
        game: GameItem, 
        types: Set<ThumbnailType>
    ) {
        viewModelScope.launch {
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.status_downloading))
            try {
                withContext(Dispatchers.IO) {
                    val configPath = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(context)
                    // 1. Get destination directory
                    val thumbDir = LibraryUiState.getThumbnailsDir(context)
                    val destinationDir = thumbDir // Base dir
                    
                    // 2. Resolve System Name (Crucial for Arcade/consoles)
                    val resolvedSystem = com.retroplayarch.browser.retroplay.ThumbnailDownloader.resolveLibretroSystemName(game.system)
                    val destinationDirWithSystem = "$thumbDir/$resolvedSystem"

                    // Initialize statuses
                    _uiState.update { state ->
                        if (state is LibraryUiState.Success) state.copy(mediaStatuses = types.associateWith { MediaStatus.DOWNLOADING }) else state
                    }

                    val result = com.retroplayarch.browser.retroplay.ThumbnailDownloader.downloadForGame(
                        context = context,
                        consoleName = resolvedSystem, 
                        gameName = java.io.File(game.path).nameWithoutExtension,
                        destinationDir = destinationDirWithSystem,
                        thumbnailsBaseDir = thumbDir,
                        fallbackGameName = game.name,
                        types = types,
                        progressCallback = { type, status ->
                            _uiState.update { state ->
                                if (state is LibraryUiState.Success) {
                                    state.copy(mediaStatuses = state.mediaStatuses + (type to status))
                                } else state
                            }
                        }
                    )
                    
                    if (result.hasAnyDownload) {
                        // Final update based on result
                        _uiState.update { state ->
                            if (state is LibraryUiState.Success) {
                                val newStatuses = state.mediaStatuses.toMutableMap()
                                types.forEach { type ->
                                    val success = result.isTypeDownloaded(type)
                                    newStatuses[type] = if (success) MediaStatus.PRESENT else MediaStatus.FAILED
                                }
                                state.copy(mediaStatuses = newStatuses)
                            } else state
                        }

                        val updatedGame = com.retroplayarch.browser.retroplay.GameDataManager.refreshGameInCache(context, game.path) ?: game
                        withContext(Dispatchers.Main) {
                             _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_download_complete))
                        }
                        // Refresh metadata to show new images
                        updateGame(context, updatedGame) 
                    } else {
                         withContext(Dispatchers.Main) {
                             _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_no_images_found))
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Library download failed", e)
                withContext(Dispatchers.Main) {
                    _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_download_error, isError = true))
                }
            }
        }
    }

    fun downloadPageThumbnails(context: Context) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        if (state.displayGames.isEmpty()) return

        val gamesList = ArrayList(state.displayGames)
        val types = arrayListOf("BOXART", "SCREENSHOT", "TITLE") // Default to all types for page sync
        
        com.retroplayarch.browser.retroplay.service.ScanService.startPageThumbnailSync(context, gamesList, types)
        
        viewModelScope.launch {
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_page_download_started))
        }
    }

    fun enrichPageWithScreenScraper(context: Context) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        if (state.displayGames.isEmpty()) return

        val gamesList = ArrayList(state.displayGames)
        com.retroplayarch.browser.retroplay.service.ScanService.startPageScreenScraperEnrich(context, gamesList)
        
        viewModelScope.launch {
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_page_enrichment_started))
        }
    }

    fun setDefaultCore(context: Context, corePath: String, coreId: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val playlistName = state.selectedSystem

        viewModelScope.launch {
            if (com.retroplayarch.browser.retroplay.PlaylistManager.setPlaylistDefaultCore(context, playlistName, corePath, coreId)) {
                _uiState.update { 
                    if (it is LibraryUiState.Success) it.copy(currentDefaultCorePath = corePath) else it
                }
            }
        }
    }

    fun toggleFavorite(context: Context, game: GameItem) {
        viewModelScope.launch {
            val isFav = com.retroplayarch.browser.retroplay.GameDataManager.toggleFavorite(context, game.path)
            val msgRes = if (isFav) R.string.msg_added_favorites else R.string.msg_removed_favorites
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = msgRes))
            
            // If we are IN the Favorites playlist, we must refresh the list to remove the item
            val state = _uiState.value
            if (state is LibraryUiState.Success && state.selectedSystem == "Favorites") {
                refreshLibrary(context)
            }
        }
    }

    fun updateGame(context: Context, game: GameItem) {
        viewModelScope.launch {
            GameDataManager.updateGameMetadata(context, game)
            // PHOENIX FIX (V15): Re-trigger data collection instead of manual in-memory replacement.
            // This ensures correctly applying filters (Alphabet, Search, Genre) to the updated item.
            startDataCollection()
        }
    }

    fun removeFromHistory(context: Context, game: GameItem) {
        viewModelScope.launch {
            GameDataManager.clearHistory(context, game.path)
            refreshLibrary(context)
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_removed_history))
        }
    }

    fun clearMedia(context: Context, game: GameItem, type: ThumbnailType) {
        viewModelScope.launch {
            val updatedGame = when (type) {
                ThumbnailType.BOXART -> game.copy(imagePath = "")
                ThumbnailType.SCREENSHOT -> game.copy(screenshotPath = "")
                ThumbnailType.TITLE -> game.copy(titleScreenPath = "")
            }
            GameDataManager.updateGameMetadata(context, updatedGame)
            updateGame(context, updatedGame) // Refresh UI
        }
    }

    fun repairMetadata(context: Context, game: GameItem) {
        viewModelScope.launch {
            GameDataManager.repairMetadata(context, game.path)
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_repair_started))
            // The background enrichment will eventually fix the label.
            // We can also force a reload after a delay.
            kotlinx.coroutines.delay(2000)
            refreshLibrary(context)
        }
    }

    fun openMediaPicker(game: GameItem, type: ThumbnailType) {
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(pickerState = PickerState(game, type)) else it 
        }
    }

    fun closeMediaPicker() {
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(pickerState = null) else it 
        }
    }

    fun updateMediaFromPicker(context: Context, path: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val picker = state.pickerState ?: return
        val game = picker.game
        val type = picker.type

        viewModelScope.launch(Dispatchers.IO) {
            val updatedGame = when (type) {
                ThumbnailType.BOXART -> game.copy(imagePath = path)
                ThumbnailType.SCREENSHOT -> game.copy(screenshotPath = path)
                ThumbnailType.TITLE -> game.copy(titleScreenPath = path)
            }
            
            GameDataManager.updateGameMetadata(context, updatedGame)
            
            withContext(Dispatchers.Main) {
                closeMediaPicker()
                // Update UI state directly
                updateGame(context, updatedGame)
            }
        }
    }
    
    suspend fun scrapeMetadata(context: Context, game: GameItem, overrideQuery: String = ""): Map<String, String>? {
        com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
        return withContext(Dispatchers.IO) {
            val userIntentQuery = overrideQuery.trim()
            val gameLogName = java.io.File(game.path).name
            
            // 0. PHOENIX: High-Fidelity Arcade Mapping (Priorité #1 si système Arcade)
            val isArcade = game.system.contains("MAME", ignoreCase = true) || 
                          game.system.contains("FBNeo", ignoreCase = true) ||
                          game.system.contains("Arcade", ignoreCase = true) ||
                          game.system.contains("FinalBurn", ignoreCase = true)
            
            if (isArcade && userIntentQuery.isEmpty()) {
                 val romName = java.io.File(game.path).nameWithoutExtension
                 val arcadeEntry = ArcadeMappingManager.getEntry(romName)
                 if (arcadeEntry != null) {
                     android.util.Log.i("LibraryVM", "[$gameLogName] Arcade Match Found: ${arcadeEntry.name}")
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

            // Priority 1: User Manual Title Search (Local then Online)
            if (userIntentQuery.isNotEmpty()) {
                android.util.Log.d("LibraryVM", "[$gameLogName] Manual Title provided ('$userIntentQuery'), searching Local first.")
                val localResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                    name = userIntentQuery,
                    hintPath = game.path,
                    strict = false, 
                    bypassCache = true
                )
                if (localResult != null) return@withContext localResult

                // Fallback to Online for manual title
                android.util.Log.d("LibraryVM", "[$gameLogName] Local fail for '$userIntentQuery', trying ScreenScraper.")
                val onlineResult = com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                    context = context,
                    romPath = game.path,
                    romLabel = userIntentQuery,
                    systemName = game.system
                )
                if (onlineResult != null) return@withContext onlineResult
            }

            // Default [AUTO] Flow: Local (CRC/MD5) -> Online (CRC/MD5) -> Name match
            
            // 1. Local CRC/MD5
            val crc = game.crc.trim().uppercase()
            if (crc.isNotEmpty() && crc != "DETECT" && crc != "00000000") {
                val crcResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(crc)
                if (crcResult != null) return@withContext crcResult
            }
            val md5 = game.md5.trim().uppercase()
            if (md5.isNotEmpty()) {
                val md5Result = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByMd5(md5)
                if (md5Result != null) return@withContext md5Result
            }

            // 2. Online CRC/MD5 (PHOENIX V18: RESTORED REGRESSION)
            android.util.Log.i("LibraryVM", "[$gameLogName] No local Hash match, trying ScreenScraper (AUTO).")
            val ssResult = com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                context = context,
                romPath = game.path,
                romLabel = game.label.ifEmpty { game.name },
                crc = crc,
                md5 = md5,
                systemName = game.system
            )
            if (ssResult != null) return@withContext ssResult

            // 3. Last Fallback: Local Name match fallback (using stored label/name)
            val searchLabel = game.label.ifEmpty { game.name }.trim()
            if (searchLabel.isEmpty()) return@withContext null
            
            return@withContext com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                name = searchLabel,
                hintPath = game.path,
                strict = false,
                bypassCache = true
            )
        }
    }








    fun scrapeGame(context: Context, game: GameItem) {
         viewModelScope.launch {
            val scraped = scrapeMetadata(context, game)
            if (scraped != null) {
                val updated = game.copy(
                    name = scraped["name"] ?: game.name,
                    label = scraped["name"] ?: game.label,
                    description = scraped["description"] ?: "",
                    genre = scraped["genre"] ?: "",
                    releaseyear = PhoenixScannerUtils.extractYear(scraped["releaseDate"]),
                    developer = scraped["developer"] ?: "",
                    publisher = scraped["publisher"] ?: "",
                    users = scraped["users"] ?: scraped["players"] ?: "",
                    isUserModified = true
                )
                updateGame(context, updated)
                _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_metadata_fetched_vgdb))
            } else {
                _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_no_data_found, isError = true))
            }
         }
    }

    suspend fun searchMetadataOnline(
        query: String, 
        system: String, 
        isFilename: Boolean = false,
        ssId: String = "",
        md5: String = "",
        crc: String = ""
    ): List<Map<String, String>> {
        val context = getApplication<android.app.Application>().applicationContext
        val results = mutableListOf<Map<String, String>>()

        // PHASE 1: Try ScreenScraper ID first (Exact match)
        if (ssId.isNotEmpty()) {
            try {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getGameById(context, ssId, system)?.let {
                    val mutableResult = it.toMutableMap()
                    mutableResult["source"] = "ONLINE (EXACT)"
                    results.add(mutableResult)
                }
            } catch (e: Exception) { android.util.Log.e("LibraryVM", "SS_ID fetch failed: ${e.message}") }
        }

        // PHASE 2: Try Hash match if no SS_ID or if results still empty
        if (results.isEmpty() && (md5.isNotEmpty() || (crc.isNotEmpty() && crc != "00000000"))) {
            try {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getGameByHash(context, md5, crc, system)?.let {
                    val mutableResult = it.toMutableMap()
                    mutableResult["source"] = "ONLINE (HASH)"
                    results.add(mutableResult)
                }
            } catch (e: Exception) { android.util.Log.e("LibraryVM", "Hash fetch failed: ${e.message}") }
        }

        // PHASE 3: Fallback to Search (Manual browsing)
        try {
            val onlineResults = if (isFilename) {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.searchGamesByFilename(context, query, system)
            } else {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.searchGames(context, query, system)
            }
            // Tag them
            onlineResults.forEach { 
                val mutableResult = it.toMutableMap()
                mutableResult["source"] = "ONLINE"
                results.add(mutableResult)
            }
        } catch (e: Exception) { android.util.Log.e("LibraryVM", "Online search failed: ${e.message}") }
        
        return results.distinctBy { (it["ss_id"] ?: it["name"] ?: "").lowercase() }
    }


     /**
     * Filters by search query. Note: Search overrides Alphabet filter.
     */
    fun search(query: String) {
        _immediateSearchQuery.value = query
        searchQuery = query
        
        // Reset specific filters when a new search is initiated to avoid "throttling" results
        if (query.isNotEmpty()) {
            currentLetter = ""
            selectedGenre = ""
            selectedYear = ""
            selectedPlayerCount = ""
        }
        
        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            // Optional: add a small delay for debouncing if the list is huge?
            // for now, matching is fast enough, but cancellation is key.
            updateDisplay(0, query, currentLetter, selectedGenre, selectedYear, selectedManufacturer, globalSearchEnabled)
        }
    }

    /**
     * Forces a refresh of the library data by clearing caches and reloading.
     */
    fun refreshLibrary(context: Context) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val currentPlaylist = state.selectedSystem
        
        viewModelScope.launch {
            // Clear Caches
            GameDataManager.clearCache()
            
            // Reload
            loadPlaylist(context, currentPlaylist)
        }
    }

    /**
     * Filters by alphabet letter.
     */
    fun filterByLetter(letter: String) {
        viewModelScope.launch {
            updateDisplay(0, searchQuery, letter, selectedGenre, selectedYear, selectedManufacturer, globalSearchEnabled)
        }
    }

    fun filterByGenre(genre: String) {
        android.util.Log.d("LibraryVM", "Filtering by Genre: $genre")
        val target = if (selectedGenre == genre) "" else genre
        viewModelScope.launch {
            updateDisplay(0, searchQuery, currentLetter, target, selectedYear, selectedManufacturer, globalSearchEnabled)
        }
    }

    fun filterByYear(year: String) {
        android.util.Log.d("LibraryVM", "Filtering by Year: $year")
        val target = if (selectedYear == year) "" else year
        viewModelScope.launch {
            updateDisplay(0, searchQuery, currentLetter, selectedGenre, target, selectedManufacturer, globalSearchEnabled)
        }
    }

    fun filterByManufacturer(publisher: String) {
        android.util.Log.d("LibraryVM", "Filtering by Publisher: $publisher")
        val target = if (selectedManufacturer == publisher) "" else publisher
        viewModelScope.launch {
            updateDisplay(0, searchQuery, currentLetter, selectedGenre, selectedYear, target, globalSearchEnabled)
        }
    }

    /**
     * Changes the current page.
     */
    fun setPage(page: Int) {
        viewModelScope.launch {
            updateDisplay(page, searchQuery, currentLetter, selectedGenre, selectedYear, selectedManufacturer, globalSearchEnabled)
        }
    }

    /**
     * Toggles the alphabet banner visibility and persists the state.
     */
    fun toggleAlphabet() {
        android.util.Log.d("LibraryVM", "Toggle Alphabet: currently $alphabetOpen")
        val newState = !alphabetOpen
        alphabetOpen = newState
        if (newState) {
            searchOpen = false
            showCategoryExplorer = false
        }
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(
                alphabetOpen = newState,
                searchOpen = if (newState) false else it.searchOpen,
                showCategoryExplorer = if (newState) false else it.showCategoryExplorer
            ) else it
        }
    }

    fun toggleSearch() {
        android.util.Log.d("LibraryVM", "Toggle Search: currently $searchOpen")
        val newState = !searchOpen
        searchOpen = newState
        if (newState) {
            showCategoryExplorer = false
            alphabetOpen = false
        }
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(
                searchOpen = newState, 
                showCategoryExplorer = if (newState) false else it.showCategoryExplorer,
                alphabetOpen = if (newState) false else it.alphabetOpen
            ) else it
        }
    }

    fun toggleCategoryExplorer() {
        android.util.Log.d("LibraryVM", "Toggle CategoryExplorer: currently $showCategoryExplorer")
        val newState = !showCategoryExplorer
        showCategoryExplorer = newState
        if (newState) {
            searchOpen = false
            alphabetOpen = false
        }
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(
                showCategoryExplorer = newState, 
                searchOpen = if (newState) false else it.searchOpen,
                alphabetOpen = if (newState) false else it.alphabetOpen
            ) else it
        }
    }

    fun toggleGlobalSearch() {
        val newState = !globalSearchEnabled
        // Reset filters when switching scope to avoid landing in an empty state
        if (newState) {
            currentLetter = ""
            selectedGenre = ""
            selectedYear = ""
            selectedPlayerCount = ""
            selectedManufacturer = ""
        }
        viewModelScope.launch {
            updateDisplay(0, searchQuery, currentLetter, selectedGenre, selectedYear, selectedManufacturer, newState, System.currentTimeMillis())
        }
    }

    private fun startDataCollection() {
        dataCollectionJob?.cancel()
        dataCollectionJob = viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val startTime = System.currentTimeMillis()
            
            val flow = when {
                currentPlaylistName == "Favorites" -> GameDataManager.getCategoryFlow(context, _selectedCategoryTab.value.name, isFavorite = true)
                currentPlaylistName == "Arcade Favorites" -> GameDataManager.getCategoryFlow(context, "ARCADE", isFavorite = true)
                currentPlaylistName == "History" -> GameDataManager.getCategoryFlow(context, _selectedCategoryTab.value.name, isHistory = true)
                currentPlaylistName == "Arcade History" -> GameDataManager.getCategoryFlow(context, "ARCADE", isHistory = true)
                
                // Generic Filtered Flow for all other playlists (DB-First Search/Filter)
                else -> GameDataManager.getFilteredGamesFlow(
                    context = context,
                    playlistName = if (globalSearchEnabled) "ALL" else currentPlaylistName,
                    search = searchQuery,
                    genre = selectedGenre,
                    year = selectedYear.toIntOrNull() ?: 0,
                    manufacturer = selectedManufacturer
                )
            }

            flow.collectLatest { games ->
                withContext(Dispatchers.Default) {
                    val sortedGames = games.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayTitle })
                    
                    val showFailures = getApplication<Application>().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_FAILURES, true)
                    var sourceList = sortedGames.filter { 
                        it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.MISSING
                    }
                    
                    if (!showFailures) {
                        sourceList = sourceList.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED }
                    }
                    
                    val availableLetters = sourceList.map { getGameLetter(it) }.toSet()
                    val availableManufacturers = sortedGames.mapNotNull { if (it.publisher.isNotEmpty()) it.publisher else null }.toSet()
                    val availableGenres = sortedGames.mapNotNull { if (it.genre.isNotEmpty()) it.genre else null }.toSet()
                    val availableYears = sortedGames.map { it.releaseyear.toString() }.filter { it != "0" }.toSet()
                    
                    // Letter filter is still in-memory for now (minor compared to search/genre)
                    if (currentLetter.isNotEmpty()) {
                        sourceList = sourceList.filter { getGameLetter(it) == currentLetter }
                    }
                    
                    val totalPages = (sourceList.size + PAGE_SIZE - 1) / PAGE_SIZE
                    val safePage = currentPage.coerceIn(0, maxOf(0, totalPages - 1))
                    
                    withContext(Dispatchers.Main) {
                        allGames = sortedGames
                        _uiState.update { state ->
                            if (state is LibraryUiState.Success) {
                                state.copy(
                                    allGames = sortedGames,
                                    displayGames = getPageItems(sourceList, safePage),
                                    availableLetters = availableLetters,
                                    availableManufacturers = availableManufacturers,
                                    availableGenres = availableGenres,
                                    availableYears = availableYears,
                                    isInitialLoading = false, // PHOENIX: Data received, clear loading flag
                                    searchQuery = searchQuery,
                                    currentLetter = currentLetter,
                                    selectedGenre = selectedGenre,
                                    selectedYear = selectedYear,
                                    selectedManufacturer = selectedManufacturer,
                                    selectedPlayerCount = selectedPlayerCount,
                                    globalSearchEnabled = globalSearchEnabled,
                                    gridColumns = gridColumns,
                                    currentPage = safePage,
                                    totalPages = totalPages,
                                    loadingTimeMs = System.currentTimeMillis() - startTime,
                                    selectedCategoryTab = _selectedCategoryTab.value,
                                    isVirtualPlaylist = currentPlaylistName == "Favorites" || currentPlaylistName == "History"
                                )
                            } else state
                        }
                    }
                }
            }
        }
    }

    fun switchCategoryTab(tab: CategoryTab) {
        if (_selectedCategoryTab.value == tab) return
        _selectedCategoryTab.value = tab
        startDataCollection()
    }

    private suspend fun updateDisplay(page: Int, search: String, letter: String, genre: String, year: String, manufacturer: String, global: Boolean, startTime: Long = 0) = withContext(Dispatchers.Default) {
        val filterChanged = searchQuery != search || selectedGenre != genre || selectedYear != year || 
                           selectedManufacturer != manufacturer || globalSearchEnabled != global
        
        // Update persistent state
        searchQuery = search
        currentLetter = letter
        selectedGenre = genre
        selectedYear = year
        selectedManufacturer = manufacturer
        globalSearchEnabled = global
        currentPage = page

        if (filterChanged) {
            withContext(Dispatchers.Main) {
                startDataCollection()
            }
        } else {
            // Only page changed or letter changed
            startDataCollection() 
        }
    }

    fun filterByPlayers(players: String) {
        android.util.Log.d("LibraryVM", "Filtering by Players: $players")
        val newState = if (selectedPlayerCount == players) "" else players
        selectedPlayerCount = newState
        viewModelScope.launch {
            updateDisplay(currentPage, searchQuery, currentLetter, selectedGenre, selectedYear, selectedManufacturer, globalSearchEnabled)
        }
    }

    fun cycleGridColumns() {
        gridColumns = if (gridColumns >= 3) 1 else gridColumns + 1
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(gridColumns = gridColumns) else it
        }
    }

    private fun getPageItems(list: List<GameItem>, page: Int): List<GameItem> {
        val start = page * PAGE_SIZE
        if (start >= list.size) return emptyList()
        val end = minOf(start + PAGE_SIZE, list.size)
        return list.subList(start, end)
    }

    private fun getGameLetter(game: GameItem): String {
        val firstChar = game.displayTitle.firstOrNull()?.uppercaseChar() ?: return "#"
        return if (firstChar.isLetter()) firstChar.toString() else "#"
    }
}

/**
 * UI State for Library Screen.
 */
sealed class LibraryUiState {
    object Loading : LibraryUiState()
    data class Success(
        val allGames: List<GameItem>,
        val displayGames: List<GameItem>,
        val isInitialLoading: Boolean = false,
        val availableLetters: Set<String> = emptySet(),
        val currentLetter: String = "",
        val searchQuery: String = "",
        val selectedGenre: String = "",
        val selectedYear: String = "",
        val selectedManufacturer: String = "",
        val availableGenres: Set<String> = emptySet(),
        val availableYears: Set<String> = emptySet(),
        val availableManufacturers: Set<String> = emptySet(),
        val availablePlayers: Set<String> = emptySet(),
        val selectedPlayerCount: String = "",
        val selectedSystem: String = "",
        val currentDefaultCorePath: String = "",
        val compatibleCores: List<String> = emptyList(),
        val currentPage: Int = 0,
        val totalPages: Int = 0,
        val refreshTrigger: Long = 0L,
        val alphabetOpen: Boolean = false,
        val searchOpen: Boolean = false,
        val showCategoryExplorer: Boolean = false,
        val globalSearchEnabled: Boolean = false,
        val gridColumns: Int = 2,
        val showFailuresEnabled: Boolean = true,
        val availableSystems: List<SystemItem> = emptyList(),
        val loadingTimeMs: Long = 0L,
        val dynamicTheme: com.retroplayarch.browser.retroplay.util.ThemeManager.DynamicColorScheme? = null,
        val mediaStatuses: Map<ThumbnailType, MediaStatus> = emptyMap(),
        val pickerState: PickerState? = null,
        val selectedCategoryTab: CategoryTab = CategoryTab.CONSOLE,
        val isVirtualPlaylist: Boolean = false
    ) : LibraryUiState()

    data class Error(val message: String) : LibraryUiState()

    companion object {
        fun getThumbnailsDir(context: android.content.Context): String {
            return com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context)
        }
    }
}
