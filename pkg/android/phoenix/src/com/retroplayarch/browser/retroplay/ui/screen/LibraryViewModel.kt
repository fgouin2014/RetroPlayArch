package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.db.RDBManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.retroplayarch.browser.retroplay.ui.common.SystemItem

/**
 * ViewModel for the Library Screen.
 * Handles loading game lists, Alphabetical indexing, and Paging (20 items/page).
 */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val PAGE_SIZE = 20
    private val PREFS_NAME = "RetroPlayPrefs"
    private val PREF_ALPHABET_OPEN = "library_alphabet_open"

    private val _uiState = MutableStateFlow<LibraryUiState>(LibraryUiState.Loading)
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var allGames = listOf<GameItem>()
    private var globalGames = listOf<GameItem>()
    private var filteredBySearch = listOf<GameItem>()
    private var filteredByAlphabet = listOf<GameItem>()

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Loads games for a specific playlist and enriches them with metadata from RDB.
     */
    fun loadPlaylist(context: Context, playlistName: String) {
        viewModelScope.launch {
            _uiState.value = LibraryUiState.Loading
            
            try {
                val games = withContext(Dispatchers.IO) {
                    val basicGames = GameDataManager.loadGamesByPlaylist(context, playlistName)
                    RDBManager.loadSystem(context, playlistName)
                    
                    basicGames.map { game ->
                        val metadata = RDBManager.getMetadata(context, playlistName, game.title, game.crc32)
                        if (metadata != null) {
                            val year = metadata["releaseyear"]?.toString() ?: ""
                            val month = metadata["releasemonth"]?.toString() ?: ""
                            val releasedStr = if (year.isNotEmpty() && month.isNotEmpty()) "$year-$month" else year
                            game.copy(
                                genre = metadata["genre"]?.toString() ?: "",
                                players = metadata["users"]?.toString() ?: "",
                                released = releasedStr
                            )
                        } else {
                            game
                        }
                    }.sortedBy { it.title.lowercase() }
                }
                
                allGames = games
                filteredBySearch = games
                
                // 3. Load all games for Global Search
                val allPlatformGames = GameDataManager.loadAllGames(context)
                globalGames = allPlatformGames.sortedBy { it.title.lowercase() }
                
                // 4. Extract Systems
                val systems = GameDataManager.extractSystems(allPlatformGames)
                
                // 5. Extract metadata categories for filters
                val genres = games.mapNotNull { it.genre.takeIf { it.isNotEmpty() } }.toSet()
                val years = games.mapNotNull { it.released.take(4).takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } } }.toSet()
                val players = games.mapNotNull { it.players.takeIf { it.isNotEmpty() } }.toSet()

                // Determine available letters
                val available = games.map { getGameLetter(it) }.toSet()
                
                // Persistence: Load alphabet open state
                val isAlphabetOpen = prefs.getBoolean(PREF_ALPHABET_OPEN, false)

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
                
                _uiState.value = LibraryUiState.Success(
                    allGames = games,
                    displayGames = getPageItems(games, 0),
                    availableLetters = available,
                    alphabetOpen = isAlphabetOpen,
                    availableSystems = systems,
                    availableGenres = genres,
                    availableYears = years,
                    availablePlayers = players,
                    selectedSystem = playlistName,
                    currentDefaultCorePath = defaultCore?.first ?: "",
                    compatibleCores = compatible,
                    totalPages = (games.size + PAGE_SIZE - 1) / PAGE_SIZE
                )
            } catch (e: Exception) {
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
        val state = _uiState.value as? LibraryUiState.Success ?: return
        updateDisplay(0, query, state.currentLetter, state.selectedGenre, state.selectedYear, state.globalSearchEnabled)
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
        val state = _uiState.value as? LibraryUiState.Success ?: return
        updateDisplay(0, state.searchQuery, letter, state.selectedGenre, state.selectedYear, state.globalSearchEnabled)
    }

    fun filterByGenre(genre: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        updateDisplay(0, state.searchQuery, state.currentLetter, if (state.selectedGenre == genre) "" else genre, state.selectedYear, state.globalSearchEnabled)
    }

    fun filterByYear(year: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        updateDisplay(0, state.searchQuery, state.currentLetter, state.selectedGenre, if (state.selectedYear == year) "" else year, state.globalSearchEnabled)
    }

    /**
     * Changes the current page.
     */
    fun setPage(page: Int) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        updateDisplay(page, state.searchQuery, state.currentLetter, state.selectedGenre, state.selectedYear, state.globalSearchEnabled)
    }

    /**
     * Toggles the alphabet banner visibility and persists the state.
     */
    fun toggleAlphabet() {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val newState = !state.alphabetOpen
        
        prefs.edit().putBoolean(PREF_ALPHABET_OPEN, newState).apply()
        
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(alphabetOpen = newState) else it
        }
    }

    fun toggleSearch() {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val newState = !state.searchOpen
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(searchOpen = newState, showCategoryExplorer = false) else it
        }
    }

    fun toggleCategoryExplorer() {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val newState = !state.showCategoryExplorer
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(showCategoryExplorer = newState, searchOpen = false) else it
        }
    }

    fun toggleGlobalSearch() {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        val newState = !state.globalSearchEnabled
        updateDisplay(0, state.searchQuery, state.currentLetter, state.selectedGenre, state.selectedYear, newState)
    }

    private fun updateDisplay(page: Int, search: String, letter: String, genre: String, year: String, global: Boolean) {
        val currentState = _uiState.value as? LibraryUiState.Success ?: return
        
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
        
        val totalPages = (sourceList.size + PAGE_SIZE - 1) / PAGE_SIZE
        val safePage = page.coerceIn(0, maxOf(0, totalPages - 1))
        
        _uiState.value = currentState.copy(
            displayGames = getPageItems(sourceList, safePage),
            searchQuery = search,
            currentLetter = letter,
            selectedGenre = genre,
            selectedYear = year,
            globalSearchEnabled = global,
            currentPage = safePage,
            totalPages = totalPages
        )
    }

    fun filterByPlayers(players: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        // Simplification: just filter by exact string for now
        updateDisplay(0, state.searchQuery, state.currentLetter, state.selectedGenre, state.selectedYear, state.globalSearchEnabled)
        _uiState.update { 
            if (it is LibraryUiState.Success) it.copy(selectedPlayerCount = if (it.selectedPlayerCount == players) "" else players) else it
        }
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
        val availableSystems: List<SystemItem> = emptyList()
    ) : LibraryUiState()
    data class Error(val message: String) : LibraryUiState()
}
