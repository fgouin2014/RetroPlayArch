package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ui.common.MediaStatus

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
import kotlinx.coroutines.yield
import com.retroplayarch.R
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.combine
import java.io.File
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import com.retroplayarch.browser.retroplay.ui.common.UiEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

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
    val mediaStatuses: Map<com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType, MediaStatus> = emptyMap(),
    val pickerState: PickerState? = null
)

/**
 * DashboardViewModel manages the state for the main entry screen.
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

    private var deepScanJob: kotlinx.coroutines.Job? = null
    private val isDeepScanRequested = MutableStateFlow(false)

    private val _uiEvents = Channel<UiEvent>()
    val uiEvents = _uiEvents.receiveAsFlow()

    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_SHOW_FAILURES = "show_failed_enrichments"
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var cachedAllGames: List<GameItem> = emptyList()

    fun updateSearchQuery(query: String) {
        if (cachedAllGames.isEmpty() && query.isNotEmpty()) {
            // PHOENIX V10: Trigger background indexing only when user starts searching
            viewModelScope.launch(Dispatchers.IO) {
                GameDataManager.refreshUiData(getApplication())
                // allGamesFlow will update cachedAllGames via a separate observer or manual check
            }
        }

        val currentAllGames = GameDataManager.allGamesFlow.value
        _uiState.update { state ->
            val results = if (query.length < 2) {
                emptyList()
            } else if (currentAllGames.isEmpty()) {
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
        // PHOENIX V8.9: Performance Fix - Dashboard now loads stats and Hero game
        // lazily from Room instead of subscribing to a global Flow of 30,000 items.

        // 1. Trigger initial FAST data load (bypass deep arcade scan)
        loadDashboardData(isFastStart = true)
        
        // PHOENIX V8: DELAY REMOVED. Everything is indexed and fast now.
        isDeepScanRequested.value = true

        // 2. Observe database changes for real-time refresh (Systems, Counts, Hero)
        observeDatabaseChanges()

        // PHOENIX V15: COMPLETELY REMOVED allGamesFlow. 30k items = startup death.
    }

    // PHOENIX V8: triggerArcadeScan removed as it is now always instant.

    /**
     * PHOENIX V4.2: Resource Arbitration.
     * Stops heavy background processing immediately to free up RAM/CPU for a game launch.
     */
    suspend fun prepareForGameLaunch() {
        android.util.Log.i("DashboardVM", "[ARBITRATION] Awaiting deep scan cancellation...")
        deepScanJob?.cancelAndJoin()
        deepScanJob = null
        // Explicitly clear memory pressure
        System.gc()
    }

    private fun observeDatabaseChanges() {
        val context = getApplication<Application>().applicationContext
        
        // Observe Systems Flow (includes Arcade Manufacturers) - Transitions from FAST to FULL
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                isDeepScanRequested,
                com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao().getSystemSummary(),
                com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao().getAllSystemConfigs()
            ) { isDeep, _, _ -> isDeep }
            .collectLatest { isDeep ->
                SystemProvider.getSystemsFlow(context, skipDeepArcadeScan = !isDeep)
                    .debounce(1000L) 
                    .collect { updatedSystems ->
                        _uiState.update { it.copy(systems = updatedSystems) }
                        updateDashboardStats()
                    }
            }
        }
        
        // Observe Hero and Stats triggers
        viewModelScope.launch {
            val dao = GameDatabase.getDatabase(context).gameDao()
            val thumbnailsDir = com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context)
            
            dao.getLastPlayedGame()
                .debounce(100L) // PHOENIX V6: Ultra-fast Hero update
                .collectLatest { lastHeroEntity ->
                    // Directly update the hero whenever the DAO emits, ensuring metadata (cores, playlists)
                    // stays in sync even if the path remains the same.
                    lastHeroEntity?.let { entity ->
                        val item = com.retroplayarch.browser.retroplay.GameDataManager.convertToGameItem(entity)
                        // 2. Resolve media if missing (Crucial: Use the persistent resolveMediaForItem to mirror Details screen behavior)
                        val resolvedHero = if (item.imagePath.isEmpty() || item.imagePath == com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK) {
                            com.retroplayarch.browser.retroplay.GameDataManager.resolveMediaForItem(context, item, saveToDb = true)
                        } else item
                        
                        _uiState.update { it.copy(heroGame = resolvedHero) }
                        updateDashboardStats()
                    }
                }
        }
    }

    fun manualSync() {
        deepScanJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, isLoading = _uiState.value.systems.isEmpty()) }
            try {
                withContext(Dispatchers.IO) {
                    GameDataManager.syncDatabase(getApplication(), forceRefresh = true)
                }
                loadDashboardDataInternal()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = getApplication<Application>().getString(R.string.msg_sync_failed, e.message ?: "Unknown")) }
            } finally {
                _uiState.update { it.copy(isRefreshing = false, isLoading = false) }
            }
        }
    }

    fun scanSystem(systemName: String) {
         deepScanJob = viewModelScope.launch {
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
                 _uiState.update { it.copy(error = getApplication<Application>().getString(R.string.msg_scan_failed, e.message ?: "Unknown")) }
             } finally {
                 _uiState.update { it.copy(isRefreshing = false) }
             }
         }
    }

    private fun loadDashboardData(isFastStart: Boolean = false) {
        viewModelScope.launch {
            loadDashboardDataInternal(isFastStart)
        }
    }

    private suspend fun loadDashboardDataInternal(isFastStart: Boolean = false) = withContext(Dispatchers.IO) {
        val context = getApplication<Application>().applicationContext
        val showFailures = prefs.getBoolean(KEY_SHOW_FAILURES, true)

        try {
                // 1. Parallel Load & Filter: Offload to IO to prevent UI lag
                val systemsDeferred = async { SystemProvider.getSystems(context, skipDeepArcadeScan = isFastStart) }
                
                val favoritesDeferred = async { 
                    val list = GameDataManager.loadGamesByPlaylist(context, "content_favorites")
                    if (showFailures) list else list.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED }
                }
                
                val historyDeferred = async { 
                    val list = GameDataManager.loadContinuePlaying(context)
                    list.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED && !it.path.startsWith("content://") }
                }

                // PHOENIX V5.2: Granular UI Update to eliminate "Davey!" lag
                // 1. Wait for background data
                val history = historyDeferred.await()
                val favorites = favoritesDeferred.await()
                
                // 2. Step 1: Show just 10 items + Initial Hero (Instant render)
                val initialHero = history.firstOrNull()
                _uiState.update { it.copy(
                    continueGames = history.take(10),
                    favoriteGames = favorites.take(10),
                    heroGame = it.heroGame ?: initialHero // Keep current hero if set, or use first from new history
                ) }
                
                kotlinx.coroutines.delay(50) // Force UI thread to breathe and render the 10 cards
                
                // 3. Step 2: Populate full lists and hide loader
                _uiState.update { it.copy(
                    continueGames = history,
                    favoriteGames = favorites,
                    isLoading = false
                ) }
                
                kotlinx.coroutines.yield() // Settle potential theme updates

                // 2. Resolve Hero Game and Theme (Fast)
                var latestGame: GameItem? = history.firstOrNull()
                if (latestGame != null && latestGame.screenshotPath.isEmpty() && latestGame.imagePath.isEmpty()) {
                    latestGame = GameDataManager.resolveMediaForItem(context, latestGame, saveToDb = true)
                }

                val themeResult = if (latestGame != null) {
                    val artworkPath = if (latestGame.screenshotPath.isNotEmpty()) latestGame.screenshotPath else latestGame.imagePath
                    if (artworkPath.isNotEmpty()) com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(artworkPath) else null
                } else null

                // 3. Finally, update with Systems (can be slightly slower) and Hero
                val fastSystems = systemsDeferred.await()

                _uiState.update { it.copy(
                    systems = fastSystems,
                    heroGame = latestGame,
                    dynamicTheme = themeResult
                ) }

                if (isFastStart) {
                    android.util.Log.i("PHOENIX_BENCH", "[DATA] Initial Fast Data Loaded")
                } else {
                    android.util.Log.i("PHOENIX_BENCH", "[DATA] Full Deep Scan Data Loaded")
                }

                // PHOENIX V10: Background Media Polish for Recents & Favorites
                // This ensures images show up even if they weren't in the DB cache yet.
                viewModelScope.launch(Dispatchers.IO) {
                    val polisher = mutableListOf<GameItem>()
                    val itemsToPolish = history.take(5) + favorites.take(5)
                    itemsToPolish.forEach { item ->
                        if (item.imagePath.isEmpty()) {
                            val resolved = GameDataManager.resolveMediaForItem(context, item, saveToDb = true)
                            if (resolved.imagePath.isNotEmpty()) polisher.add(resolved)
                        }
                    }
                    if (polisher.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            _uiState.update { state ->
                                state.copy(
                                    continueGames = state.continueGames.map { h -> polisher.find { it.path == h.path } ?: h },
                                    favoriteGames = state.favoriteGames.map { f -> polisher.find { it.path == f.path } ?: f }
                                )
                            }
                        }
                    }
                }

                // PHOENIX V8.9: Load stats lazily
                updateDashboardStats()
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
                    state.copy(mediaStatuses = types.associateWith { MediaStatus.DOWNLOADING })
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
                        newStatuses[type] = if (success) MediaStatus.PRESENT else MediaStatus.FAILED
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

    fun openMediaPicker(game: GameItem, type: com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType) {
        _uiState.update { it.copy(pickerState = PickerState(game, type)) }
    }

    fun closeMediaPicker() {
        _uiState.update { it.copy(pickerState = null) }
    }

    fun updateMediaFromPicker(context: android.content.Context, path: String) {
        val state = _uiState.value.pickerState ?: return
        val game = state.game
        val type = state.type

        viewModelScope.launch(Dispatchers.IO) {
            val updatedGame = when (type) {
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.BOXART -> game.copy(imagePath = path)
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.SCREENSHOT -> game.copy(screenshotPath = path)
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.TITLE -> game.copy(titleScreenPath = path)
            }
            
            com.retroplayarch.browser.retroplay.GameDataManager.updateGameMetadata(context, updatedGame)
            
            withContext(Dispatchers.Main) {
                closeMediaPicker()
                // PHOENIX FIX: Update refreshTrigger so MediaManagerDialog invalidates Coil cache
                _uiState.update { it.copy(refreshTrigger = System.currentTimeMillis()) }
                loadDashboardDataInternal()
            }
        }
    }

    fun clearMedia(context: android.content.Context, game: GameItem, type: com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType) {
        viewModelScope.launch(Dispatchers.IO) {
            val pathToDelete = when (type) {
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.BOXART -> game.imagePath
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.SCREENSHOT -> game.screenshotPath
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.TITLE -> game.titleScreenPath
            }
            // Delete from disk
            if (pathToDelete.isNotEmpty()) {
                val f = java.io.File(pathToDelete)
                if (f.exists()) f.delete()
            }
            // Clear path in DB
            val updatedGame = when (type) {
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.BOXART -> game.copy(imagePath = "")
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.SCREENSHOT -> game.copy(screenshotPath = "")
                com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.TITLE -> game.copy(titleScreenPath = "")
            }
            com.retroplayarch.browser.retroplay.GameDataManager.updateGameMetadata(context, updatedGame)

            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        mediaStatuses = it.mediaStatuses + (type to MediaStatus.MISSING),
                        refreshTrigger = System.currentTimeMillis()
                    )
                }
            }
        }
    }


    private fun updateDashboardStats() {
        viewModelScope.launch(Dispatchers.Default) {
             val context = getApplication<Application>()
             val totalSec = GameDataManager.getTotalRuntimeSeconds(context)
             val totalHours = totalSec / 3600
             val totalMins = (totalSec % 3600) / 60
             val formattedPlaytime = if (totalHours > 0) "${totalHours}h ${totalMins}m" else "${totalMins}m"
             
             val totalSessions = GameDataManager.getTotalPlayCount(context)
             val totalGames = GameDataManager.getTotalGamesCount(context)

             _uiState.update { 
                 it.copy(
                     totalGames = totalGames.toInt(),
                     totalPlaytime = formattedPlaytime,
                     totalSessions = totalSessions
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
             // PHOENIX: systemName here is the PlaylistName from SystemItem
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
            val msgRes = if (isFav) R.string.msg_added_favorites else R.string.msg_removed_favorites
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = msgRes))
            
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

    fun removeFromHistory(context: Context, game: GameItem) {
        viewModelScope.launch {
            GameDataManager.clearHistory(context, game.path)
            loadDashboardDataInternal()
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_removed_history))
        }
    }

    fun repairMetadata(context: Context, game: GameItem) {
        viewModelScope.launch {
            GameDataManager.repairMetadata(context, game.path)
            _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_repair_started))
            // The background enrichment will eventually fix the label.
            // We can also force a reload after a delay.
            kotlinx.coroutines.delay(2000)
            loadDashboardDataInternal()
        }
    }
    
    suspend fun scrapeMetadata(context: android.content.Context, game: GameItem, overrideQuery: String = ""): Map<String, String>? {
        com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
        return withContext(Dispatchers.IO) {
            val userIntentQuery = overrideQuery.trim()
            val gameLogName = File(game.path).name
            
            // Priority 1: User Manual Title Search (Local then Online)
            if (userIntentQuery.isNotEmpty()) {
                android.util.Log.d("DashboardVM", "[$gameLogName] Manual Title provided ('$userIntentQuery'), searching Local first.")
                val localResult = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                    name = userIntentQuery,
                    hintPath = game.path,
                    strict = false, 
                    bypassCache = true
                )
                if (localResult != null) return@withContext localResult

                // Fallback to Online for manual title
                android.util.Log.d("DashboardVM", "[$gameLogName] Local fail for '$userIntentQuery', trying ScreenScraper.")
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
            android.util.Log.i("DashboardVM", "[$gameLogName] No local Hash match, trying ScreenScraper (AUTO).")
            val ssResult = com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                context = context,
                romPath = game.path,
                romLabel = game.label.ifEmpty { game.name },
                crc = crc,
                md5 = md5,
                systemName = game.system
            )
            if (ssResult != null) return@withContext ssResult

            // 3. Last Fallback: Local Name match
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







    fun scrapeGame(context: android.content.Context, game: GameItem) {
         viewModelScope.launch {
            val scraped = scrapeMetadata(context, game)
            if (scraped != null) {
                val updated = game.copy(
                    description = scraped["description"] ?: "",
                    genre = scraped["genre"] ?: "",
                    releaseyear = PhoenixScannerUtils.extractYear(scraped["releaseDate"]),
                    developer = scraped["developer"] ?: "",
                    publisher = scraped["publisher"] ?: "",
                    users = scraped["players"] ?: "",
                    isUserModified = true
                )
                updateGame(context, updated)
                _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_metadata_fetched))
            } else {
                _uiEvents.send(UiEvent.ShowSnackbar(messageRes = R.string.msg_no_data_found, isError = true))
            }
         }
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

        // PHASE 1: Try ScreenScraper ID first (Exact match)
        if (ssId.isNotEmpty()) {
            try {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getGameById(context, ssId, systemName)?.let {
                    val mutableResult = it.toMutableMap()
                    mutableResult["source"] = "ONLINE (EXACT)"
                    results.add(mutableResult)
                }
            } catch (e: Exception) { android.util.Log.e("DashboardVM", "SS_ID fetch failed: ${e.message}") }
        }

        // PHASE 2: Try Hash match if no SS_ID or if results still empty
        if (results.isEmpty() && (md5.isNotEmpty() || (crc.isNotEmpty() && crc != "00000000"))) {
            try {
                com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getGameByHash(context, md5, crc, systemName)?.let {
                    val mutableResult = it.toMutableMap()
                    mutableResult["source"] = "ONLINE (HASH)"
                    results.add(mutableResult)
                }
            } catch (e: Exception) { android.util.Log.e("DashboardVM", "Hash fetch failed: ${e.message}") }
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
        } catch (e: Exception) { android.util.Log.e("DashboardVM", "Online search failed: ${e.message}") }
        
        return results.distinctBy { (it["ss_id"] ?: it["name"] ?: "").lowercase() }
    }

}
