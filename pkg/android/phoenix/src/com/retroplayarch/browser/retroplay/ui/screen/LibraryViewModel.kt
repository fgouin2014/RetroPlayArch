package com.retroplayarch.browser.retroplay.ui.screen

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async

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

    init {
        // PHOENIX V8.9: ONE-TIME MAINTENANCE TRIGGER
        viewModelScope.launch {
            val context = getApplication<Application>()
            val prefs = context.getSharedPreferences("phoenix_prefs", android.content.Context.MODE_PRIVATE)
            val cleaned = prefs.getBoolean("synopsis_cleaned_v2", false)
            if (!cleaned) {
                com.retroplayarch.browser.retroplay.GameDataManager.cleanExistingSynopses(context)
                prefs.edit().putBoolean("synopsis_cleaned_v2", true).apply()
                android.util.Log.i("Maintenance", "One-time synopsis cleanup completed.")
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

                // 2. Map clean names to internal file names
                val targetPlaylist = when(playlistName) {
                    "Favorites" -> "content_favorites"
                    "History" -> "content_history"
                    "FBNeo Arcade" -> "FBNeo Arcade"
                    "MAME Arcade" -> "MAME Arcade" 
                    else -> playlistName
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

                // 5. START OBSERVING TARGETED FLOW (PHOENIX V8.9 Optimized)
                dataCollectionJob = launch {
                    val context = getApplication<Application>().applicationContext
                    val flow = when {
                        playlistName == "Favorites" -> GameDataManager.getCategoryFlow(context, "CONSOLE", isFavorite = true)
                        playlistName == "Arcade Favorites" -> GameDataManager.getCategoryFlow(context, "ARCADE", isFavorite = true)
                        playlistName == "History" -> GameDataManager.getCategoryFlow(context, "CONSOLE", isHistory = true)
                        playlistName == "Arcade History" -> GameDataManager.getCategoryFlow(context, "ARCADE", isHistory = true)
                        
                        targetPlaylist == "MAME Arcade" || targetPlaylist == "MAME" -> GameDataManager.getCategoryFlow(context, "ARCADE_MAME")
                        targetPlaylist == "FBNeo Arcade" || targetPlaylist == "FBNeo - Arcade Games" -> GameDataManager.getCategoryFlow(context, "ARCADE_FBNEO")
                        targetPlaylist == "Arcade Hacks" -> GameDataManager.getCategoryFlow(context, "ARCADE_HACKS")
                        
                        else -> GameDataManager.getPlaylistFlow(context, playlistName)
                    }

                    flow.collectLatest { playlistGames ->
                        val collectionStartTime = System.currentTimeMillis()
                        if (playlistGames.isEmpty() && allGames.isNotEmpty()) return@collectLatest
                        
                        withContext(Dispatchers.Default) {
                             // PHOENIX V8.9: Performance Sort 
                             val sortedGames = playlistGames.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                             allGames = sortedGames
                             
                             // Global search still uses the full flow if needed, but we default to empty for speed
                             // globalGames = GameDataManager.allGamesFlow.value // Only load if search is active
                            
                            updateDisplay(currentPage, searchQuery, currentLetter, selectedGenre, selectedYear, selectedManufacturer, globalSearchEnabled, collectionStartTime)
                        }
                    }
                }

            } catch (e: Exception) {
                android.util.Log.e("LibraryVM", "Error loading playlist", e)
                _uiState.value = LibraryUiState.Error(e.message ?: "Failed to load library")
            }
        }
    }

    fun downloadSpecificMedia(
        context: Context, 
        game: GameItem, 
        types: Set<ThumbnailType>
    ) {
        viewModelScope.launch {
            android.widget.Toast.makeText(context, "Téléchargement en cours...", android.widget.Toast.LENGTH_SHORT).show()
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
                        if (state is LibraryUiState.Success) state.copy(mediaStatuses = types.associateWith { "Démarrage..." }) else state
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
                                    newStatuses[type] = if (success) "Présent" else "Manquant"
                                }
                                state.copy(mediaStatuses = newStatuses)
                            } else state
                        }

                        val updatedGame = com.retroplayarch.browser.retroplay.GameDataManager.refreshGameInCache(context, game.path) ?: game
                        withContext(Dispatchers.Main) {
                             android.widget.Toast.makeText(context, "Téléchargement terminé", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        // Refresh metadata to show new images
                        updateGame(context, updatedGame) 
                    } else {
                         withContext(Dispatchers.Main) {
                             android.widget.Toast.makeText(context, "Aucune image trouvée", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Library download failed", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, "Erreur de téléchargement", android.widget.Toast.LENGTH_SHORT).show()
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
        
        android.widget.Toast.makeText(context, "Téléchargement de la page lancé en arrière-plan", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun enrichPageWithScreenScraper(context: Context) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        if (state.displayGames.isEmpty()) return

        val gamesList = ArrayList(state.displayGames)
        com.retroplayarch.browser.retroplay.service.ScanService.startPageScreenScraperEnrich(context, gamesList)
        
        android.widget.Toast.makeText(context, "Enrichissement (ScreenScraper) lancé en arrière-plan", android.widget.Toast.LENGTH_SHORT).show()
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
            val msg = if (isFav) "Ajouté aux favoris" else "Retiré des favoris"
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            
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
            // Refresh local list to show changes
            val state = _uiState.value
            if (state is LibraryUiState.Success) {
                // Update the item in the list directly without full reload
                val newAllGames = if (allGames.isNotEmpty()) allGames.map { if (it.path == game.path) game else it } else state.allGames.map { if (it.path == game.path) game else it }
                val newDisplayGames = state.displayGames.map { if (it.path == game.path) game else it }
                
                if (allGames.isNotEmpty()) allGames = newAllGames

                 _uiState.update { 
                    if (it is LibraryUiState.Success) it.copy(allGames = newAllGames, displayGames = newDisplayGames) else it
                }
            }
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
    
    suspend fun scrapeMetadata(context: Context, game: GameItem): Map<String, String>? {
        com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
        return withContext(Dispatchers.IO) {
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(game.label, game.path, strict = false)
        }
    }

    fun scrapeGame(context: Context, game: GameItem) {
         viewModelScope.launch {
            val scraped = scrapeMetadata(context, game)
            if (scraped != null) {
                val updated = game.copy(
                    description = scraped["description"] ?: "",
                    genre = scraped["genre"] ?: "",
                    releaseyear = scraped["releaseDate"]?.take(4)?.toIntOrNull() ?: 0,
                    developer = scraped["developer"] ?: "",
                    publisher = scraped["publisher"] ?: "",
                    users = scraped["players"] ?: "",
                    isUserModified = true
                )
                updateGame(context, updated)
                android.widget.Toast.makeText(context, "Métadonnées récupérées (OpenVGDB) !", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(context, "Aucune donnée trouvée", android.widget.Toast.LENGTH_SHORT).show()
            }
         }
    }

    suspend fun searchMetadata(query: String, system: String): List<Map<String, String>> {
        return com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.searchGames(query, system)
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

    fun cycleGridColumns() {
        val next = if (gridColumns >= 3) 1 else gridColumns + 1
        gridColumns = next
        viewModelScope.launch {
            updateDisplay(currentPage, searchQuery, currentLetter, selectedGenre, selectedYear, selectedManufacturer, globalSearchEnabled, System.currentTimeMillis())
        }
    }

    private suspend fun updateDisplay(page: Int, search: String, letter: String, genre: String, year: String, manufacturer: String, global: Boolean, startTime: Long = 0) = withContext(Dispatchers.Default) {
        val currentState = _uiState.value as? LibraryUiState.Success ?: return@withContext
        
        // Update persistent state
        searchQuery = search
        currentLetter = letter
        selectedGenre = genre
        selectedYear = year
        selectedManufacturer = manufacturer
        globalSearchEnabled = global

        val baseList = if (global) globalGames else allGames
        
        // PHOENIX V8.9: DEFERRED ROOM-BASED FILTER EXTRACTION
        // Instead of 5 full map/toSet passes over 30,000 items,
        // we use optimized DISTINCT Room queries.
        val context = getApplication<Application>().applicationContext
        val currentPlaylist = if (global) "GLOBAL_SEARCH" else currentPlaylistName

        val availableGenres = if (!global && baseList.isNotEmpty()) {
            GameDataManager.getDistinctGenres(context, currentPlaylist).toSet() 
        } else if (baseList.size < 2000) baseList.mapNotNull { it.genre.takeIf { it.isNotBlank() } }.toSet() else emptySet()
        
        val availableYears = if (!global && baseList.isNotEmpty()) {
            GameDataManager.getDistinctYears(context, currentPlaylist).map { it.toString() }.toSet()
        } else if (baseList.size < 2000) baseList.mapNotNull { it.releaseyear.toString().takeIf { yr -> yr != "0" } }.toSet() else emptySet()

        val availableManufacturers = if (baseList.size < 2000) baseList.mapNotNull { 
            val raw = if (it.developer.isNotEmpty()) it.developer else it.publisher
            raw.takeIf { it.isNotBlank() } 
        }.toSet() else emptySet()
        val availablePlayers = if (baseList.size < 2000) baseList.mapNotNull { it.users.takeIf { it.isNotBlank() } }.toSet() else emptySet()
        val availableLetters = if (baseList.size < 2000) baseList.map { getGameLetter(it) }.toSet() else emptySet()

        val showFailures = getApplication<Application>().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_FAILURES, true)

        android.util.Log.d("LibraryVM", "UpdateDisplay - Base: ${if(global) "Global" else "Local"}, Total: ${baseList.size}, Genres: ${availableGenres.size}, Years: ${availableYears.size}, ShowFailures: $showFailures")
        val availableSystems = if (global) {
             GameDataManager.extractSystems(getApplication(), globalGames)
        } else currentState.availableSystems

        var sourceList = baseList
        
        // APPLY GLOBAL PREFERENCE FILTER
        if (!showFailures) {
            sourceList = sourceList.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED }
        }

        if (search.isNotEmpty()) {
            val prevSize = sourceList.size
            sourceList = sourceList.filter { it.name.contains(search, ignoreCase = true) }
            android.util.Log.d("LibrarySearch", "Query: '$search', results: ${sourceList.size} (from $prevSize)")
            if (sourceList.size < 5) {
                sourceList.forEach { android.util.Log.d("LibrarySearch", "Match: ${it.name} [${it.system}]") }
            }
        }
        
        if (letter.isNotEmpty()) {
            sourceList = sourceList.filter { getGameLetter(it) == letter }
        }

        if (genre.isNotEmpty()) {
            sourceList = sourceList.filter { it.genre.equals(genre, ignoreCase = true) }
        }

        if (year.isNotEmpty()) {
            sourceList = sourceList.filter { it.releaseyear.toString() == year }
        }

        if (manufacturer.isNotEmpty()) {
            when (manufacturer) {
                "UNKNOWN_ORPHAN" -> {
                    sourceList = sourceList.filter { it.publisher.isEmpty() && it.developer.isEmpty() }
                }
                "OTHERS_GROUPED" -> {
                    // 1. Calculate counts for this playlist based on normalized names
                    val counts = baseList.map { 
                        val raw = if (it.developer.isNotEmpty()) it.developer else it.publisher
                        if (raw.isEmpty()) "Unknown" else GameDataManager.getNormalizedManufacturer(raw)
                    }.filter { it != "Unknown" }.groupingBy { it }.eachCount()
                    
                    // 2. Filter games that belong to 'Others'
                    sourceList = sourceList.filter { 
                        val raw = if (it.developer.isNotEmpty()) it.developer else it.publisher
                        if (raw.isEmpty()) false
                        else {
                            val norm = GameDataManager.getNormalizedManufacturer(raw)
                            norm !in GameDataManager.MAJOR_BRANDS && (counts[norm] ?: 0) < GameDataManager.ARCADE_THRESHOLD
                        }
                    }
                }
                else -> {
                    sourceList = sourceList.filter { 
                        GameDataManager.getNormalizedManufacturer(it.publisher).equals(manufacturer, ignoreCase = true) || 
                        GameDataManager.getNormalizedManufacturer(it.developer).equals(manufacturer, ignoreCase = true)
                    }
                }
            }
        }

        if (selectedPlayerCount.isNotEmpty()) {
            sourceList = sourceList.filter { it.users.contains(selectedPlayerCount, ignoreCase = true) }
        }
        
        val totalPages = (sourceList.size + PAGE_SIZE - 1) / PAGE_SIZE
        val safePage = page.coerceIn(0, maxOf(0, totalPages - 1))
        currentPage = safePage
        
        _uiState.update { state ->
            if (state is LibraryUiState.Success) {
                state.copy(
                    allGames = baseList,
                    displayGames = getPageItems(sourceList, safePage),
                    availableGenres = availableGenres,
                    availableYears = availableYears,
                    availableManufacturers = availableManufacturers,
                    availablePlayers = availablePlayers,
                    availableLetters = availableLetters,
                    availableSystems = availableSystems,
                    searchQuery = search,
                    currentLetter = letter,
                    selectedGenre = genre,
                    selectedYear = year,
                    selectedManufacturer = manufacturer,
                    selectedPlayerCount = selectedPlayerCount,
                    globalSearchEnabled = global,
                    gridColumns = gridColumns,
                    currentPage = safePage,
                    totalPages = totalPages,
                    showFailuresEnabled = showFailures,
                    loadingTimeMs = if (startTime > 0) System.currentTimeMillis() - startTime else state.loadingTimeMs
                )
            } else state
        }

        // PHOENIX V10: Background Media Polish for current page
        // Ensures images show up on first load without a full global scan.
        viewModelScope.launch(Dispatchers.IO) {
            val polisher = mutableListOf<GameItem>()
            val pageItems = getPageItems(sourceList, safePage)
            pageItems.forEach { item ->
                if (item.imagePath.isEmpty()) {
                    val resolved = GameDataManager.resolveMediaForItem(context, item, saveToDb = true)
                    if (resolved.imagePath.isNotEmpty()) polisher.add(resolved)
                }
            }
            if (polisher.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    _uiState.update { state ->
                        if (state is LibraryUiState.Success) {
                            state.copy(
                                displayGames = state.displayGames.map { g -> polisher.find { it.path == g.path } ?: g }
                            )
                        } else state
                    }
                }
            }
        }
    }

    fun filterByPlayers(players: String) {
        android.util.Log.d("LibraryVM", "Filtering by Players: $players")
        val newState = if (selectedPlayerCount == players) "" else players
        selectedPlayerCount = newState
        viewModelScope.launch {
            updateDisplay(currentPage, searchQuery, currentLetter, selectedGenre, selectedYear, selectedManufacturer, globalSearchEnabled, System.currentTimeMillis())
        }
    }

    private fun getPageItems(list: List<GameItem>, page: Int): List<GameItem> {
        val start = page * PAGE_SIZE
        if (start >= list.size) return emptyList()
        val end = minOf(start + PAGE_SIZE, list.size)
        return list.subList(start, end)
    }

    private fun getGameLetter(game: GameItem): String {
        val firstChar = game.name.firstOrNull()?.uppercaseChar() ?: return "#"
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
        val loadingTimeMs: Long = 0,
        val dynamicTheme: com.retroplayarch.browser.retroplay.util.ThemeManager.DynamicColorScheme? = null,
        val mediaStatuses: Map<ThumbnailType, String> = emptyMap(),
        val pickerState: PickerState? = null
    ) : LibraryUiState()
    data class Error(val message: String) : LibraryUiState()

    companion object {
        fun getThumbnailsDir(context: android.content.Context): String {
            return com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context)
        }
    }
}
