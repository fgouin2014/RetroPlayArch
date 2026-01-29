package com.retroplayarch.browser.retroplay.ui.screen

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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.retroplayarch.browser.retroplay.ui.common.SystemItem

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

    private val _uiState = MutableStateFlow<LibraryUiState>(LibraryUiState.Loading)
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var allGames = listOf<GameItem>()
    private var globalGames = listOf<GameItem>()
    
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

    /**
     * Loads games for a specific playlist and enriches them with metadata from RDB.
     */
    fun loadPlaylist(context: Context, playlistName: String) {
        viewModelScope.launch {
            _uiState.value = LibraryUiState.Loading
            
            try {
                // Ensure context is valid, though Application context is safe
                if (playlistName.isEmpty()) throw IllegalArgumentException("Playlist name cannot be empty")

                // Map clean names to internal file names (Phase 52)
                val targetPlaylist = when(playlistName) {
                    "Favorites" -> "content_favorites"
                    "History" -> "content_history"
                    else -> playlistName
                }

                val games = withContext(Dispatchers.IO) {
                    val basicGames = GameDataManager.loadGamesByPlaylist(context, targetPlaylist)
                    RDBManager.loadSystem(context, targetPlaylist)
                    
                    basicGames.map { game ->
                        try {
                            val metadata = RDBManager.getMetadata(context, targetPlaylist, game.title, game.crc32)
                            if (metadata != null) {
                                val year = metadata["releaseyear"]?.toString() ?: ""
                                val month = metadata["releasemonth"]?.toString() ?: ""
                                val releasedStr = if (year.isNotEmpty() && month.isNotEmpty()) "$year-$month" else year
                                game.copy(
                                    genre = metadata["genre"]?.toString() ?: "",
                                    players = metadata["users"]?.toString() ?: "",
                                    released = releasedStr,
                                    developer = metadata["developer"]?.toString() ?: "",
                                    publisher = metadata["publisher"]?.toString() ?: "",
                                    description = metadata["description"]?.toString() ?: ""
                                )
                            } else {
                                game
                            }
                        } catch (e: Exception) {
                            // Recover from metadata error per game
                            game
                        }
                    }.sortedBy { it.title.lowercase() }
                }
                
                allGames = games
                
                // 3. Load all games for Global Search (Safe call)
                val allPlatformGames = try {
                    GameDataManager.loadAllGames(context)
                } catch (e: Exception) {
                    emptyList()
                }
                globalGames = allPlatformGames.sortedBy { it.title.lowercase() }
                
                // 4. Extract Systems and Append Favorites/History (Phase 52)
                val systems = GameDataManager.extractSystems(context, allPlatformGames).toMutableList()
                
                // Check if we actually have favorites/history before adding? 
                // User requirement implies usually seeing them. Let's add them at the end.
                // We use clean names ("Favorites") because resolveConsoleLogo uses that to generate strict fallback text.
                val favoritesLogo = GameDataManager.resolveConsoleLogo(context, "favorites", "Favorites")
                systems.add(SystemItem("Favorites", logoHint = "favorites", logo = favoritesLogo)) 
                
                val historyLogo = GameDataManager.resolveConsoleLogo(context, "history", "History")
                systems.add(SystemItem("History", logoHint = "history", logo = historyLogo))
                
                // 5. Extract metadata categories for filters
                val genres = games.mapNotNull { it.genre.takeIf { it.isNotEmpty() } }.toSet()
                val years = games.mapNotNull { it.released.take(4).takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } } }.toSet()
                val players = games.mapNotNull { it.players.takeIf { it.isNotEmpty() } }.toSet()

                // Determine available letters
                val available = games.map { getGameLetter(it) }.toSet()
                
                // Persistence: Load alphabet open state
                val isAlphabetOpen = getApplication<Application>().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(PREF_ALPHABET_OPEN, false)

                // Load Core Preference for this playlist
                val defaultCore = com.retroplayarch.browser.retroplay.PlaylistManager.getPlaylistDefaultCore(context, playlistName)
                
                // Robust Compatible Cores Detection
                val allLocalCores = com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(context)
                val suggestedByMapping = com.retroplayarch.browser.retroplay.CoreMapping.getCoresForConsole(playlistName)
                
                val compatible = allLocalCores.filter { core ->
                    core.systems.any { it.contains(playlistName, ignoreCase = true) } ||
                    suggestedByMapping.contains(core.id) ||
                    suggestedByMapping.contains(core.id.replace("_libretro", ""))
                }.map { it.id }
                
                // Dynamic Theming: Derive colors from system logo
                val logo = GameDataManager.resolveConsoleLogo(context, null, playlistName)
                val dynamicTheme = try {
                    // For Favorites/History (which might use generated bitmaps), or normal systems
                    when (logo) {
                        is java.io.File -> com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(logo.absolutePath)
                        is android.graphics.Bitmap -> com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromBitmap(logo)
                        else -> null
                    }
                } catch (e: Exception) {
                    null
                }

                _uiState.value = LibraryUiState.Success(
                    allGames = games,
                    displayGames = emptyList(), // Will be updated by updateDisplay call
                    availableLetters = available,
                    alphabetOpen = alphabetOpen,
                    searchOpen = searchOpen,
                    showCategoryExplorer = showCategoryExplorer,
                    availableSystems = systems,
                    availableGenres = genres,
                    availableYears = years,
                    availablePlayers = players,
                    selectedSystem = playlistName,
                    currentDefaultCorePath = defaultCore?.first ?: "",
                    compatibleCores = compatible,
                    gridColumns = gridColumns,
                    totalPages = (games.size + PAGE_SIZE - 1) / PAGE_SIZE,
                    dynamicTheme = dynamicTheme
                )
                
                // Perform initial filtering based on restored state (Instant Load)
                updateDisplay(currentPage, searchQuery, currentLetter, selectedGenre, selectedYear, globalSearchEnabled)

            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.value = LibraryUiState.Error(e.message ?: "Failed to load library")
            }
        }
    }

    fun setDefaultCore(context: Context, corePath: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val playlistName = state.selectedSystem
        val coreFile = java.io.File(corePath)
        val coreName = coreFile.name

        viewModelScope.launch {
            if (com.retroplayarch.browser.retroplay.PlaylistManager.setPlaylistDefaultCore(context, playlistName, corePath, coreName)) {
                _uiState.update { 
                    if (it is LibraryUiState.Success) it.copy(currentDefaultCorePath = corePath) else it
                }
            }
        }
    }

    /**
     * Filters by search query. Note: Search overrides Alphabet filter.
     */
    fun search(query: String) {
        updateDisplay(0, query, currentLetter, selectedGenre, selectedYear, globalSearchEnabled)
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
        updateDisplay(0, searchQuery, letter, selectedGenre, selectedYear, globalSearchEnabled)
    }

    fun filterByGenre(genre: String) {
        updateDisplay(0, searchQuery, currentLetter, if (selectedGenre == genre) "" else genre, selectedYear, globalSearchEnabled)
    }

    fun filterByYear(year: String) {
        updateDisplay(0, searchQuery, currentLetter, selectedGenre, if (selectedYear == year) "" else year, globalSearchEnabled)
    }

    /**
     * Changes the current page.
     */
    fun setPage(page: Int) {
        updateDisplay(page, searchQuery, currentLetter, selectedGenre, selectedYear, globalSearchEnabled)
    }

    /**
     * Toggles the alphabet banner visibility and persists the state.
     */
    fun toggleAlphabet() {
        val newState = !alphabetOpen
        alphabetOpen = newState
        
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(alphabetOpen = newState) else it
        }
    }

    fun toggleSearch() {
        val newState = !searchOpen
        searchOpen = newState
        if (newState) {
            showCategoryExplorer = false // Close explorer when searching
        }
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(searchOpen = newState, showCategoryExplorer = if (newState) false else it.showCategoryExplorer) else it
        }
    }

    fun toggleCategoryExplorer() {
        val newState = !showCategoryExplorer
        showCategoryExplorer = newState
        if (newState) {
            searchOpen = false // Close search when exploring
        }
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(showCategoryExplorer = newState, searchOpen = if (newState) false else it.searchOpen) else it
        }
    }

    fun toggleGlobalSearch() {
        updateDisplay(0, searchQuery, currentLetter, selectedGenre, selectedYear, !globalSearchEnabled)
    }

    fun cycleGridColumns() {
        val next = if (gridColumns >= 3) 1 else gridColumns + 1
        gridColumns = next
        updateDisplay(currentPage, searchQuery, currentLetter, selectedGenre, selectedYear, globalSearchEnabled)
    }

    private fun updateDisplay(page: Int, search: String, letter: String, genre: String, year: String, global: Boolean) {
        val currentState = _uiState.value as? LibraryUiState.Success ?: return
        
        // Update persistent state
        searchQuery = search
        currentLetter = letter
        selectedGenre = genre
        selectedYear = year
        globalSearchEnabled = global

        val baseList = if (global) globalGames else allGames
        
        var sourceList = baseList
        
        if (search.isNotEmpty()) {
            sourceList = sourceList.filter { it.title.contains(search, ignoreCase = true) }
        }
        
        if (letter.isNotEmpty()) {
            sourceList = sourceList.filter { getGameLetter(it) == letter }
        }

        if (genre.isNotEmpty()) {
            sourceList = sourceList.filter { it.genre.equals(genre, ignoreCase = true) }
        }

        if (year.isNotEmpty()) {
            sourceList = sourceList.filter { it.released.startsWith(year) }
        }

        if (selectedPlayerCount.isNotEmpty()) {
            sourceList = sourceList.filter { it.players.contains(selectedPlayerCount, ignoreCase = true) }
        }
        
        val totalPages = (sourceList.size + PAGE_SIZE - 1) / PAGE_SIZE
        val safePage = page.coerceIn(0, maxOf(0, totalPages - 1))
        currentPage = safePage
        
        _uiState.value = currentState.copy(
            displayGames = getPageItems(sourceList, safePage),
            searchQuery = search,
            currentLetter = letter,
            selectedGenre = genre,
            selectedYear = year,
            selectedPlayerCount = selectedPlayerCount,
            globalSearchEnabled = global,
            gridColumns = gridColumns,
            currentPage = safePage,
            totalPages = totalPages
        )
    }

    fun filterByPlayers(players: String) {
        val newState = if (selectedPlayerCount == players) "" else players
        selectedPlayerCount = newState
        updateDisplay(currentPage, searchQuery, currentLetter, selectedGenre, selectedYear, globalSearchEnabled)
    }

    private fun getPageItems(list: List<GameItem>, page: Int): List<GameItem> {
        val start = page * PAGE_SIZE
        if (start >= list.size) return emptyList()
        val end = minOf(start + PAGE_SIZE, list.size)
        return list.subList(start, end)
    }

    private fun getGameLetter(game: GameItem): String {
        val firstChar = game.title.firstOrNull()?.uppercaseChar() ?: return "#"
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
        val availableGenres: Set<String> = emptySet(),
        val availableYears: Set<String> = emptySet(),
        val availablePlayers: Set<String> = emptySet(),
        val selectedPlayerCount: String = "",
        val selectedSystem: String = "",
        val currentDefaultCorePath: String = "",
        val compatibleCores: List<String> = emptyList(),
        val currentPage: Int = 0,
        val totalPages: Int = 0,
        val alphabetOpen: Boolean = false,
        val searchOpen: Boolean = false,
        val showCategoryExplorer: Boolean = false,
        val globalSearchEnabled: Boolean = false,
        val gridColumns: Int = 2,
        val availableSystems: List<SystemItem> = emptyList(),
        val dynamicTheme: com.retroplayarch.browser.retroplay.util.ThemeManager.DynamicColorScheme? = null
    ) : LibraryUiState()
    data class Error(val message: String) : LibraryUiState()
}
