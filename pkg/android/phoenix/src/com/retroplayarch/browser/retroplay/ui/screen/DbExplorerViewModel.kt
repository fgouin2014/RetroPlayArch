package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.db.GameDatabase
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.db.PlaylistEntity
import com.retroplayarch.browser.retroplay.db.SystemConfigEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DbExplorerUiState(
    val selectedTable: DbTable = DbTable.Games,
    val games: List<GameEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val systems: List<SystemConfigEntity> = emptyList(),
    val searchQuery: String = "",
    val activePlaylistFilter: String? = null,
    val activeSystemFilter: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val isDumping: Boolean = false,
    val dumpMessage: String = "",
    val missingGames: List<com.retroplayarch.browser.retroplay.MissingGame> = emptyList(),
    
    // Phase 53: Column Management
    val visibleColumns: Set<String> = DbExplorerViewModel.DEFAULT_VISIBLE_COLUMNS,
    val columnFilters: Map<String, String> = emptyMap(),
    val sortOption: String = "Title",
    val sortAscending: Boolean = true,
    
    // Confirmation States
    val showFlushConfirm1: Boolean = false,
    val showFlushConfirm2: Boolean = false
)

enum class DbTable {
    Games, Playlists, Systems, Missing
}

class DbExplorerViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        val ALL_GAME_COLUMNS = listOf(
            "Title", "Fav", "Type", "System", "Playlist", "Core", "CRC32", "Path", 
            "Played", "Runtime", "Last Played", "Genre", "Region", "Regions", "Btns", 
            "Players", "Orient", "Res", "Dev", "Pub", "Released", 
            "Serial", "MD5", "SHA1", "Franchise", "Origin",
            "Overlay", "Modified", "LocalStat", "RemStat", "DiscAt", "EnrAt", "State", "Description"
        )
        
        val DEFAULT_VISIBLE_COLUMNS = setOf(
            "Title", "Fav", "Type", "System", "Playlist", "Core", "CRC32", "Path", 
            "Played", "Runtime", "Last Played", "Genre", "Region", "Regions", "Btns", 
            "Players", "Orient", "Res", "Dev", "Pub", "Released", 
            "Serial", "MD5", "SHA1", "Franchise", "Origin",
            "Overlay", "Modified", "LocalStat", "RemStat", "DiscAt", "EnrAt", "State", "Description"
        )
    }

    private val _uiState = MutableStateFlow(DbExplorerUiState())
    val uiState: StateFlow<DbExplorerUiState> = _uiState.asStateFlow()

    private val gameDao = GameDatabase.getDatabase(application).gameDao()

    init {
        loadData()
        viewModelScope.launch {
            com.retroplayarch.browser.retroplay.GameDataManager.missingGamesFlow.collect { report ->
                _uiState.update { it.copy(missingGames = report) }
            }
        }
    }

    fun loadData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val allGames = gameDao.getAllGamesList()
                
                // --- PHASE 42 - AUTO POPULATE METADATA TABLES ---
                // We ensure SystemConfigEntity and PlaylistEntity exist for every distinct system and playlist found in Games
                val distinctPlaylists = gameDao.getDistinctPlaylists()
                val existingPlaylists = gameDao.getAllPlaylists().map { it.name }
                val newPlaylists = distinctPlaylists.filter { it !in existingPlaylists }
                newPlaylists.forEach { name ->
                    gameDao.insertPlaylist(com.retroplayarch.browser.retroplay.db.PlaylistEntity(name = name, lastSyncTimestamp = System.currentTimeMillis()))
                }
                
                val distinctSystems = gameDao.getDistinctSystems()
                val existingSystems = gameDao.getAllSystemConfigs().first().map { it.systemName }
                val newSystems = distinctSystems.filter { it !in existingSystems }
                newSystems.forEach { name ->
                    gameDao.insertSystemConfig(com.retroplayarch.browser.retroplay.db.SystemConfigEntity(systemName = name))
                }
                // ------------------------------------------------

                val allPlaylists = gameDao.getAllPlaylists()
                val allSystems = gameDao.getAllSystemConfigs().first()
                _uiState.update { 
                    it.copy(
                        games = allGames,
                        playlists = allPlaylists,
                        systems = allSystems,
                        isLoading = false,
                        error = "Load completed. Games: ${allGames.size}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun setSelectedTable(table: DbTable) {
        _uiState.update { 
            it.copy(
                selectedTable = table,
                searchQuery = "",
                activePlaylistFilter = null,
                activeSystemFilter = null
            ) 
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun drillDownToPlaylist(playlistName: String) {
        _uiState.update { 
            it.copy(
                selectedTable = DbTable.Games,
                searchQuery = "",
                activePlaylistFilter = playlistName,
                activeSystemFilter = null
            )
        }
    }

    fun drillDownToSystem(systemName: String) {
        _uiState.update { 
            it.copy(
                selectedTable = DbTable.Games,
                searchQuery = "",
                activePlaylistFilter = null,
                activeSystemFilter = systemName
            )
        }
    }

    fun clearPlaylistFilter() {
        _uiState.update { it.copy(activePlaylistFilter = null) }
    }

    fun getFilteredGames(): List<GameEntity> {
        val state = _uiState.value
        val query = state.searchQuery
        val playlistFilter = state.activePlaylistFilter
        val systemFilter = state.activeSystemFilter
        val colFilters = state.columnFilters

        var result = state.games

        // 1. Apply Playlist Filter
        if (playlistFilter != null) {
            result = result.filter { it.playlistName == playlistFilter }
        }
        
        // 1b. Apply System Filter
        if (systemFilter != null) {
            result = result.filter { it.system == systemFilter }
        }

        // 2. Apply Global Search Query
        if (query.isNotEmpty()) {
            result = result.filter {
                it.name.contains(query, ignoreCase = true) ||
                it.label.contains(query, ignoreCase = true) ||
                it.path.contains(query, ignoreCase = true)
            }
        }

        // 3. Apply Column-specific filters
        if (colFilters.isNotEmpty()) {
            result = result.filter { game ->
                colFilters.all { (col, filterText) ->
                    val fieldVal = when(col) {
                        "Title" -> game.name
                        "System" -> game.system
                        "Playlist" -> game.playlistName
                        "Type" -> game.systemCategory
                        "Core" -> game.coreName
                        "CRC32" -> game.crc
                        "Path" -> game.path
                        "Played" -> game.playCount.toString()
                        "Genre" -> game.genre
                        "Region" -> game.region
                        "Regions" -> game.regions
                        "Serial" -> game.serial
                        "MD5" -> game.md5
                        "SHA1" -> game.sha1
                        "Franchise" -> game.franchise
                        "Origin" -> game.origin
                        "Fav" -> if (game.isFavorite) "YES" else "no"
                        "Modified" -> if (game.isUserModified) "DIRTY" else "clean"
                        "DiscAt" -> game.discoveredAt.toString()
                        "EnrAt" -> game.enrichedAt.toString()
                        "State" -> game.lastStatePath ?: ""
                        "LocalStat" -> game.localStatus
                        "RemStat" -> game.remoteStatus
                        "Description" -> game.description
                        else -> ""
                    }
                    fieldVal.contains(filterText, ignoreCase = true)
                }
            }
        }

        // 4. Always apply sorting
        result = result.sortedBy { game ->
            val sortKey = when (state.sortOption) {
                "Title" -> game.name
                "System" -> game.system
                "Playlist" -> game.playlistName
                "Type" -> game.systemCategory
                "Core" -> game.coreName
                "CRC32" -> game.crc
                "Path" -> game.path
                "Played" -> game.playCount.toString()
                "Runtime" -> game.runtimeTotalSeconds.toString()
                "Last Played" -> game.lastPlayed
                "Genre" -> game.genre
                "Region" -> game.region
                "Regions" -> game.regions
                "Players" -> game.users
                "Dev" -> game.developer
                "Pub" -> game.publisher
                "Released" -> game.releaseyear.toString()
                "LocalStat" -> game.localStatus
                "RemStat" -> game.remoteStatus
                "Fav" -> if (game.isFavorite) "1" else "0"
                "Serial" -> game.serial
                "MD5" -> game.md5
                "SHA1" -> game.sha1
                "Franchise" -> game.franchise
                "Origin" -> game.origin
                "Modified" -> if (game.isUserModified) "1" else "0"
                "DiscAt" -> game.discoveredAt.toString()
                "EnrAt" -> game.enrichedAt.toString()
                else -> game.name // Default sort
            }
            sortKey.lowercase()
        }.let { sortedList ->
            if (state.sortAscending) sortedList else sortedList.reversed()
        }

        return result
    }

    fun toggleColumn(columnName: String) {
        _uiState.update { state ->
            val newVisible = if (state.visibleColumns.contains(columnName)) {
                state.visibleColumns - columnName
            } else {
                state.visibleColumns + columnName
            }
            state.copy(visibleColumns = newVisible)
        }
    }

    fun setColumnFilter(columnName: String, filter: String) {
        _uiState.update { state ->
            val newFilters = if (filter.isEmpty()) {
                state.columnFilters - columnName
            } else {
                state.columnFilters + (columnName to filter)
            }
            state.copy(columnFilters = newFilters)
        }
    }

    fun resetColumnManagement() {
        _uiState.update { state ->
            state.copy(
                columnFilters = emptyMap(),
                visibleColumns = setOf(
                    "Title", "Fav", "Type", "System", "Playlist", "Core", "CRC32", "Path", 
                    "Played", "Runtime", "Last Played", "Genre", "Region", "Regions", "Btns", 
                    "Players", "Orient", "Res", "Dev", "Pub", "Released", 
                    "Serial", "MD5", "SHA1", "Franchise", "Origin",
                    "Overlay", "Modified", "LocalStat", "RemStat", "DiscAt", "EnrAt", "State", "Description"
                )
            )
        }
    }

    fun setSortOption(option: String) {
        _uiState.update { state ->
            if (state.sortOption == option) {
                state.copy(sortAscending = !state.sortAscending)
            } else {
                state.copy(sortOption = option, sortAscending = true)
            }
        }
    }

    fun getFilteredPlaylists(): List<PlaylistEntity> {
        val query = _uiState.value.searchQuery
        return if (query.isEmpty()) {
            _uiState.value.playlists
        } else {
            _uiState.value.playlists.filter {
                it.name.contains(query, ignoreCase = true)
            }
        }
    }

    fun getFilteredSystems(): List<SystemConfigEntity> {
        val query = _uiState.value.searchQuery
        return if (query.isEmpty()) {
            _uiState.value.systems
        } else {
            _uiState.value.systems.filter {
                it.systemName.contains(query, ignoreCase = true)
            }
        }
    }

    fun updateSystemConfig(config: SystemConfigEntity) {
        viewModelScope.launch {
            gameDao.insertSystemConfig(config)
            loadData()
        }
    }
    
    fun getFilteredMissingGames(): List<com.retroplayarch.browser.retroplay.MissingGame> {
        val query = _uiState.value.searchQuery
        return if (query.isEmpty()) {
            _uiState.value.missingGames
        } else {
            _uiState.value.missingGames.filter {
                it.label.contains(query, ignoreCase = true) ||
                it.path.contains(query, ignoreCase = true) ||
                it.system.contains(query, ignoreCase = true)
            }
        }
    }

    fun flushDatabase() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val db = GameDatabase.getDatabase(getApplication())
                db.clearAllTables()
                // Data loading is already called at the end of loadData which update isLoading to false
                loadData()
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "Flush failed: ${e.message}") }
            }
        }
    }

    fun dumpDatabase() {
        _uiState.update { it.copy(isDumping = true, dumpMessage = "Préparation du dump...") }
        
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val dbFile = getApplication<Application>().getDatabasePath("PhoenixLibrary")
                val dbShm = java.io.File(dbFile.absolutePath + "-shm")
                val dbWal = java.io.File(dbFile.absolutePath + "-wal")
                
                val targetDir = java.io.File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/backups")
                if (!targetDir.exists()) targetDir.mkdirs()
                
                val filesToDump = listOf(dbFile, dbShm, dbWal)
                var successCount = 0
                
                filesToDump.forEach { source ->
                    if (source.exists()) {
                        val target = java.io.File(targetDir, source.name + ".db")
                        source.inputStream().use { input ->
                            target.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        successCount++
                    }
                }
                
                _uiState.update { it.copy(
                    isDumping = false,
                    dumpMessage = "Succès: $successCount fichiers extraits vers ${targetDir.name}"
                ) }
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.update { it.copy(
                    isDumping = false,
                    dumpMessage = "Erreur: ${e.message}"
                ) }
            }
        }
    }

    fun clearDumpMessage() {
        _uiState.update { it.copy(dumpMessage = "") }
    }

    fun updateGame(game: GameEntity) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            gameDao.updateGame(game)
            loadData() // Refresh list
        }
    }

    fun scrapGame(game: GameEntity) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val context = getApplication<Application>()
            
            // 1. Try Live ScreenScraper (Priority)
            val ssMetadata = com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                context = context,
                romPath = game.path,
                romLabel = game.name,
                crc = game.crc,
                md5 = game.md5,
                systemName = game.system
            )

            
            val meta = if (ssMetadata != null) {
                ssMetadata
            } else {
                // 2. Fallback to Local DBs
                com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
                if (game.crc.isNotEmpty() && game.crc != "00000000" && game.crc != "DETECT") {
                    com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(game.crc)
                } else {
                    null
                } ?: com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(game.name, game.path)
            }

            if (meta != null) {
                 val updatedGame = game.copy(
                    name = meta["name"] ?: game.name,
                    developer = meta["developer"] ?: game.developer,
                    publisher = meta["publisher"] ?: game.publisher,
                    genre = meta["genre"] ?: game.genre,
                    releaseyear = meta["releaseDate"]?.toIntOrNull() ?: game.releaseyear,
                    description = meta["description"] ?: game.description,
                    users = meta["players"] ?: game.users,
                    isUserModified = true
                )
                gameDao.updateGame(updatedGame)
                loadData()
            }
        }
    }

    fun deletePlaylist(playlistName: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            gameDao.deleteGamesByPlaylist(playlistName)
            gameDao.deletePlaylistByName(playlistName)
            loadData()
        }
    }

    fun deleteSystem(systemName: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            gameDao.deleteGamesBySystem(systemName)
            loadData()
        }
    }

    fun retryEnrichment(game: com.retroplayarch.browser.retroplay.MissingGame) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val entity = gameDao.getGameByPath(game.path) ?: return@launch
            scrapGame(entity)
        }
    }

    fun reclassifyAllGames() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            com.retroplayarch.browser.retroplay.GameDataManager.reclassifyGames(getApplication())
            loadData()
        }
    }

    fun setShowFlushConfirm1(show: Boolean) {
        _uiState.update { it.copy(showFlushConfirm1 = show) }
    }

    fun setShowFlushConfirm2(show: Boolean) {
        _uiState.update { it.copy(showFlushConfirm2 = show) }
    }
}
