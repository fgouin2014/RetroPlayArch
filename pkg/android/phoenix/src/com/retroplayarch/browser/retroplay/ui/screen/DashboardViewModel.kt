package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.SavedStateHandle
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.GameItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.combine

import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.ui.common.SystemProvider
import com.retroplayarch.browser.retroplay.db.GameDatabase
import com.retroplayarch.browser.retroplay.db.SystemConfigEntity

/**
 * DashboardUiState - Represents the entire state of the Home Dashboard.
 */
data class DashboardUiState(
    val heroGame: GameItem? = null,
    val continueGames: List<GameItem> = emptyList(),
    val favoriteGames: List<GameItem> = emptyList(),
    val recentGames: List<GameItem> = emptyList(),
    val systems: List<SystemItem> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val searchResults: List<GameItem> = emptyList(),
    val totalGames: Int = 0,
    val totalPlaytime: String = "0h 0m",
    val totalSessions: Int = 0,
    val mostPlayedSystem: String = "",
    val availableGenres: List<String> = emptyList(),
    val topPlayedGames: List<GameItem> = emptyList(),
    val dynamicTheme: com.retroplayarch.browser.retroplay.util.ThemeManager.DynamicColorScheme? = null,
    val refreshTrigger: Long = 0L,
    val mediaStatuses: Map<com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType, String> = emptyMap()
)

/**
 * DashboardViewModel - Manages real data for the Home Dashboard.
 * 
 * Uses GameDataManager to fetch playlists, favorites, and history.
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
class DashboardViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    
    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    
    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_SHOW_FAILURES = "show_failed_enrichments"
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    
    private var cachedAllGames: List<GameItem> = emptyList()

    fun updateSearchQuery(query: String) {
        val currentAllGames = cachedAllGames
        _uiState.update { state ->
            val results = if (query.length < 2) {
                emptyList()
            } else if (currentAllGames.isEmpty()) {
                // If main cache is empty, we can't search yet
                emptyList()
            } else {
                currentAllGames.filter { 
                    it.name.contains(query, ignoreCase = true) || 
                    it.system.contains(query, ignoreCase = true)
                }.take(20)
            }
            state.copy(searchQuery = query, searchResults = results)
        }
    }

    fun shuffleAndLaunch(): GameItem? {
        val state = _uiState.value
        val currentAllGames = cachedAllGames
        
        val chosen = when {
            // 1. Try full library
            currentAllGames.isNotEmpty() -> currentAllGames.random()
            // 2. Fallback to History
            state.continueGames.isNotEmpty() -> state.continueGames.random()
            state.heroGame != null -> state.heroGame
            // 3. Fallback to Favorites
            state.favoriteGames.isNotEmpty() -> state.favoriteGames.random()
            else -> null
        }

        return chosen
    }

    init {
        // 1. Observe global games flow to update stats and search cache
        viewModelScope.launch {
            GameDataManager.allGamesFlow
                .debounce(500)
                .collectLatest { allGames ->
                // Skip empty emissions if we already have data (prevents flashes during sync)
                if (allGames.isEmpty() && cachedAllGames.isNotEmpty()) return@collectLatest
                
                val showFailures = prefs.getBoolean(KEY_SHOW_FAILURES, true)
                val filteredGames = if (showFailures) allGames else allGames.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED }

                cachedAllGames = filteredGames
                updateDashboardStats(filteredGames)
                
                // If the dashboard is currently empty or we just got games, refresh the Hero/Favs
                if (_uiState.value.heroGame == null && filteredGames.isNotEmpty()) {
                    loadDashboardDataInternal()
                }
            }
        }
        
        // 2. Auto-sync playlists on startup - REMOVED for performance (Manual sync only via Phoenix Settings)
        viewModelScope.launch {
            try {
                // Initial load: don't show spinner if we already have systems/games in DB
                withContext(Dispatchers.IO) {
                    GameDataManager.refreshUiData(getApplication())
                }
                loadDashboardDataInternal() 
                
                // withContext(Dispatchers.IO) {
                //    GameDataManager.syncDatabase(getApplication(), forceRefresh = false)
                // }
            } catch (e: Exception) {
                android.util.Log.e("DashboardVM", "Initial Load Failed", e)
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun manualSync() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, isLoading = _uiState.value.systems.isEmpty()) }
            try {
                withContext(Dispatchers.IO) {
                    GameDataManager.syncDatabase(getApplication(), forceRefresh = true)
                }
                loadDashboardDataInternal()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Sync Failed: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isRefreshing = false, isLoading = false) }
            }
        }
    }

    fun scanSystem(systemName: String) {
         viewModelScope.launch {
             _uiState.update { it.copy(isRefreshing = true) }
             try {
                 withContext(Dispatchers.IO) {
                     GameDataManager.syncDatabase(
                         getApplication(), 
                         forceRefresh = true,
                         specificPlaylist = systemName
                     )
                 }
                 // Refresh dashboard data to reflect changes (e.g. game counts)
                 loadDashboardDataInternal()
             } catch (e: Exception) {
                 android.util.Log.e("DashboardVM", "System Scan Failed: ${e.message}")
                 _uiState.update { it.copy(error = "Scan Failed: ${e.message}") }
             } finally {
                 _uiState.update { it.copy(isRefreshing = false) }
             }
         }
    }
    
    private fun loadDashboardData() {
        viewModelScope.launch {
            loadDashboardDataInternal()
        }
    }

    private suspend fun loadDashboardDataInternal() = coroutineScope {
        val context = getApplication<Application>().applicationContext
        
        try {
                // 1. Parallel Load: Systems (Fast via provider), Favorites, History
                val systemsDeferred = async { SystemProvider.getSystems(context) }
                val favoritesDeferred = async { GameDataManager.loadGamesByPlaylist(context, "content_favorites") }
                val historyDeferred = async { GameDataManager.loadContinuePlaying(context) }
                
                val showFailures = prefs.getBoolean(KEY_SHOW_FAILURES, true)

                // Wait for Fast UI Elements (Systems, Favs, Recents)
                val fastSystems = systemsDeferred.await()
                val favorites = favoritesDeferred.await().let { list ->
                    if (showFailures) list else list.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED }
                }
                val history = historyDeferred.await().let { list ->
                    if (showFailures) list else list.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED }
                }

                // Extract Dynamic Theme from Absolute Last Game
                val latestGame = history.firstOrNull() ?: _uiState.value.heroGame ?: cachedAllGames.takeIf { it.isNotEmpty() }?.random()
                val themeResult = if (latestGame != null) {
                    val path = if (latestGame.screenshotPath.isNotEmpty()) latestGame.screenshotPath else latestGame.imagePath
                    if (path.isNotEmpty()) com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(path) else null
                } else null

                _uiState.update { it.copy(
                    systems = fastSystems,
                    heroGame = latestGame,
                    continueGames = history,
                    favoriteGames = favorites,
                    dynamicTheme = themeResult,
                    isLoading = false
                ) }

                // The heavy stats calculation happens in the collectLatest block above 
                // when GameDataManager.allGamesFlow emits.
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
    }

    fun downloadSpecificMedia(context: android.content.Context, game: GameItem, types: Set<com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType>) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val thumbDir = com.retroplayarch.browser.retroplay.ui.screen.LibraryUiState.getThumbnailsDir(context)
                val resolvedSystem = com.retroplayarch.browser.retroplay.ThumbnailDownloader.resolveLibretroSystemName(game.system)
                val destinationDir = "$thumbDir/$resolvedSystem"
                
                val romFile = java.io.File(game.path)
                val romBaseName = romFile.nameWithoutExtension

                // Initialize statuses
                _uiState.update { state ->
                    state.copy(mediaStatuses = types.associateWith { "Démarrage..." })
                }

                val result = com.retroplayarch.browser.retroplay.ThumbnailDownloader.downloadForGame(
                    context = context,
                    consoleName = resolvedSystem,
                    gameName = romBaseName,
                    destinationDir = destinationDir,
                    thumbnailsBaseDir = thumbDir,
                    types = types,
                    fallbackGameName = game.label,
                    overwrite = true,
                    progressCallback = { type, status ->
                         _uiState.update { state ->
                            state.copy(mediaStatuses = state.mediaStatuses + (type to status))
                        }
                    }
                )
                
                // Final update based on result
                _uiState.update { state ->
                    val newStatuses = state.mediaStatuses.toMutableMap()
                    types.forEach { type ->
                        val success = result.isTypeDownloaded(type)
                        newStatuses[type] = if (success) "Présent" else "Manquant"
                    }
                    state.copy(mediaStatuses = newStatuses)
                }
                
                if (result.hasAnyDownload) {
                    // Make sure the GameItem knows it has new media
                    com.retroplayarch.browser.retroplay.GameDataManager.refreshGameInCache(context, game.path)
                    
                    // Update state to trigger UI refresh
                    _uiState.update { it.copy(refreshTrigger = System.currentTimeMillis()) }
                    // Reload data to update local paths if needed
                    loadDashboardDataInternal()
                }
            } catch (e: Exception) {
                android.util.Log.e("DashboardViewModel", "Error downloading media", e)
            }
        }
    }

    private fun updateDashboardStats(allGames: List<GameItem>) {
        if (allGames.isEmpty()) return
        
        viewModelScope.launch(Dispatchers.Default) {
             val totalSec = allGames.sumOf { it.runtimeTotalSeconds }
             val totalHours = totalSec / 3600
             val totalMins = (totalSec % 3600) / 60
             val formattedPlaytime = if (totalHours > 0) "${totalHours}h ${totalMins}m" else "${totalMins}m"
             
             val totalSessions = allGames.sumOf { it.playCount }
             
             val genres = allGames.mapNotNull { it.genre.takeIf { it.isNotEmpty() } }
                 .groupBy { it }
                 .mapValues { it.value.size }
                 .toList()
                 .sortedByDescending { it.second }
                 .take(10)
                 .map { it.first }

             val mostPlayedSys = allGames
                 .filter { it.runtimeTotalSeconds > 0 }
                 .groupBy { it.system }
                 .maxByOrNull { group -> group.value.sumOf { it.runtimeTotalSeconds } }
                 ?.key ?: ""

             _uiState.update { 
                 it.copy(
                     totalGames = allGames.size,
                     totalPlaytime = formattedPlaytime,
                     totalSessions = totalSessions,
                     mostPlayedSystem = mostPlayedSys,
                     availableGenres = genres,
                     topPlayedGames = allGames.filter { it.runtimeTotalSeconds > 0 }.sortedByDescending { it.runtimeTotalSeconds }.take(5),
                     recentGames = allGames.takeLast(10).reversed()
                 )
             }
        }
    }
    
    fun refresh() {
        loadDashboardData()
    }

    fun updateSystemLogo(systemName: String, logoPath: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val db = GameDatabase.getDatabase(getApplication())
                val config = db.gameDao().getSystemConfig(systemName)?.copy(customLogoPath = logoPath) 
                    ?: SystemConfigEntity(systemName, customLogoPath = logoPath)
                db.gameDao().insertSystemConfig(config)
                
                // Refresh Systems list immediately
                val context = getApplication<Application>().applicationContext
                val updatedSystems = SystemProvider.getSystems(context)
                _uiState.update { it.copy(systems = updatedSystems) }
            }
        }
    }

    fun setDefaultCore(context: android.content.Context, systemName: String, corePath: String, coreId: String, forceOverride: Boolean = false) {
        viewModelScope.launch {
             // 1. Always update Preference (Pristine games)
             val prefs = context.getSharedPreferences("RetroPlayPrefs", android.content.Context.MODE_PRIVATE)
             prefs.edit().putString("DEFAULT_CORE_$systemName", corePath).apply()
             
             // 2. If Force Override, update modified games in DB
             if (forceOverride) {
                 withContext(Dispatchers.IO) {
                     val db = GameDatabase.getDatabase(getApplication())
                     // Update all games for this system that satisfy 'isUserModified = 1'
                     // For Arcade, we might need to be careful with system name mapping, 
                     // but broadly updating based on the dashboard system name is the expected behavior here.
                     db.gameDao().updateCoresForSystemOverrides(systemName, corePath, coreId)
                 }
                 android.util.Log.d("DashboardVM", "Force Override applied for $systemName")
             } else {
                 android.util.Log.d("DashboardVM", "Set Default Core for $systemName to $corePath (Prefs only)")
             }
        }
    }

    suspend fun getCompatibleCores(systemName: String): List<String> {
        return withContext(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            val allLocalCores = com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(context)
            val suggestedByMapping = com.retroplayarch.browser.retroplay.CoreMapping.getCoresForConsole(systemName).toSet()

            val recommended = allLocalCores
                .filter { suggestedByMapping.contains(it.id) }
                .map { it.id }

            val isArcadeSystem = systemName.contains("Arcade", true) || systemName.contains("MAME", true) || systemName.contains("FBNeo", true)
            
            val metadataCompatible = allLocalCores
                .filter { core -> 
                    !recommended.contains(core.id) && (
                        core.systems.any { sys ->
                            sys.contains(systemName, ignoreCase = true) || 
                            systemName.contains(sys, ignoreCase = true) ||
                            com.retroplayarch.browser.retroplay.CoreMapping.getConsoleForCore(core.id) == systemName
                        } || (isArcadeSystem && core.type == com.retroplayarch.browser.retroplay.CoreType.ARCADE)
                    )
                }
                .map { it.id }

            recommended + metadataCompatible
        }
    }


    fun toggleFavorite(context: android.content.Context, game: GameItem) {
        viewModelScope.launch {
             val isFav = com.retroplayarch.browser.retroplay.GameDataManager.toggleFavorite(context, game.path)
            val msg = if (isFav) "Ajouté aux favoris" else "Retiré des favoris"
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            
            // Refresh Dashboard data
            loadDashboardDataInternal() 
        }
    }

    fun updateGame(context: android.content.Context, game: GameItem) {
        viewModelScope.launch {
            GameDataManager.updateGameMetadata(context, game)
            // Refresh Dashboard data
            loadDashboardDataInternal()
        }
    }
    
    suspend fun scrapeMetadata(context: android.content.Context, game: GameItem): Map<String, String>? {
        com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
        return withContext(Dispatchers.IO) {
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(game.label, game.path, strict = false)
        }
    }

    fun scrapeGame(context: android.content.Context, game: GameItem) {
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
                android.widget.Toast.makeText(context, "Métadonnées récupérées !", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(context, "Aucune donnée trouvée", android.widget.Toast.LENGTH_SHORT).show()
            }
         }
    }

    suspend fun searchMetadataOnline(query: String, systemName: String): List<Map<String, String>> {
        return com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.searchGames(query, systemName)
    }
}
