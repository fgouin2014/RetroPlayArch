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
                
                // 3. Load all systems for the header switcher
                val allPlatformGames = GameDataManager.loadAllGames(context)
                val systems = GameDataManager.extractSystems(allPlatformGames)
                
                // Determine available letters
                val available = games.map { getGameLetter(it) }.toSet()
                
                // Persistence: Load alphabet open state
                val isAlphabetOpen = prefs.getBoolean(PREF_ALPHABET_OPEN, false)
                
                _uiState.value = LibraryUiState.Success(
                    allGames = allGames,
                    displayGames = getPageItems(games, 0),
                    availableLetters = available,
                    alphabetOpen = isAlphabetOpen,
                    availableSystems = systems,
                    totalPages = (games.size + PAGE_SIZE - 1) / PAGE_SIZE
                )
            } catch (e: Exception) {
                _uiState.value = LibraryUiState.Error(e.message ?: "Failed to load library")
            }
        }
    }

    /**
     * Filters by search query. Note: Search overrides Alphabet filter.
     */
    fun search(query: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        
        viewModelScope.launch {
            val filtered = if (query.isEmpty()) {
                allGames
            } else {
                allGames.filter { it.title.contains(query, ignoreCase = true) }
            }
            
            filteredBySearch = filtered
            updateDisplay(0, query, "") // Reset letter when searching
        }
    }

    /**
     * Filters by alphabet letter.
     */
    fun filterByLetter(letter: String) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        
        viewModelScope.launch {
            val filtered = if (letter.isEmpty()) {
                allGames
            } else {
                allGames.filter { getGameLetter(it) == letter }
            }
            
            updateDisplay(0, "", letter)
        }
    }

    /**
     * Changes the current page.
     */
    fun setPage(page: Int) {
        val state = _uiState.value as? LibraryUiState.Success ?: return
        updateDisplay(page, state.searchQuery, state.currentLetter)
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

    private fun updateDisplay(page: Int, search: String, letter: String) {
        val currentState = _uiState.value as? LibraryUiState.Success ?: return
        
        val sourceList = if (search.isNotEmpty()) {
            allGames.filter { it.title.contains(search, ignoreCase = true) }
        } else if (letter.isNotEmpty()) {
            allGames.filter { getGameLetter(it) == letter }
        } else {
            allGames
        }
        
        val totalPages = (sourceList.size + PAGE_SIZE - 1) / PAGE_SIZE
        val safePage = page.coerceIn(0, maxOf(0, totalPages - 1))
        
        _uiState.value = currentState.copy(
            displayGames = getPageItems(sourceList, safePage),
            searchQuery = search,
            currentLetter = letter,
            currentPage = safePage,
            totalPages = totalPages
        )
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
        val currentPage: Int = 0,
        val totalPages: Int = 0,
        val alphabetOpen: Boolean = false,
        val availableSystems: List<SystemItem> = emptyList()
    ) : LibraryUiState()
    data class Error(val message: String) : LibraryUiState()
}
