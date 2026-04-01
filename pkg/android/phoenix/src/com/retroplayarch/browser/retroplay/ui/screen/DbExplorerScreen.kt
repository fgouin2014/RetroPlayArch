package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ui.components.LogoPicker
import com.retroplayarch.browser.retroplay.ui.components.DbInspectorEditDialog
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.CoreDownloader
import com.retroplayarch.browser.retroplay.CoreInfo
import com.retroplayarch.browser.retroplay.GameDataManager
import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import com.retroplayarch.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DbExplorerScreen(
    onBackClick: () -> Unit,
    vm: DbExplorerViewModel = viewModel()
) {
    val uiState by vm.uiState.collectAsState()
    val context = LocalContext.current
    var availableCores by remember { mutableStateOf<List<CoreInfo>>(emptyList()) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        availableCores = CoreDownloader.getInstalledCores(context)
    }

    if (uiState.showFlushConfirm1) {
        AlertDialog(
            onDismissRequest = { vm.setShowFlushConfirm1(false) },
            title = { Text(stringResource(R.string.dialog_purge_db_title)) },
            text = { Text(stringResource(R.string.msg_purge_db_confirm)) },
            confirmButton = {
                TextButton(onClick = { 
                    vm.setShowFlushConfirm1(false)
                    vm.setShowFlushConfirm2(true) 
                }) { Text(stringResource(R.string.btn_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { vm.setShowFlushConfirm1(false) }) { Text(stringResource(R.string.btn_no)) }
            }
        )
    }

    if (uiState.showFlushConfirm2) {
        AlertDialog(
            onDismissRequest = { vm.setShowFlushConfirm2(false) },
            title = { Text(stringResource(R.string.dialog_purge_final_title)) },
            text = { Text(stringResource(R.string.msg_purge_final_confirm)) },
            confirmButton = {
                TextButton(onClick = { 
                    vm.setShowFlushConfirm2(false)
                    vm.flushDatabase()
                }) { 
                    Text(stringResource(R.string.btn_purge_all), color = MaterialTheme.colorScheme.error) 
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.setShowFlushConfirm2(false) }) { Text(stringResource(R.string.btn_no)) }
            }
        )
    }

    Scaffold(
        topBar = {

            TopAppBar(
                title = { Text(stringResource(R.string.db_explorer_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    // Utility buttons moved to a dedicated bar below to save top bar space
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            DbExplorerFooter(uiState, vm)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 1. Search Bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { vm.setSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                placeholder = { Text(stringResource(R.string.search_records_placeholder)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { vm.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear))
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp)
            )

            // 1b. Active Filter Indicator
            if (uiState.selectedTable == DbTable.Games && uiState.activePlaylistFilter != null) {
                Surface(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Filter: ${uiState.activePlaylistFilter}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = { vm.clearPlaylistFilter() },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.clear_filter),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 2. Table Selection
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DbTableOption(
                    title = stringResource(R.string.tab_games_count, uiState.games.size),
                    isSelected = uiState.selectedTable == DbTable.Games,
                    onClick = { vm.setSelectedTable(DbTable.Games) },
                    modifier = Modifier.weight(1f)
                )
                DbTableOption(
                    title = stringResource(R.string.tab_playlists_count, uiState.playlists.size),
                    isSelected = uiState.selectedTable == DbTable.Playlists,
                    onClick = { vm.setSelectedTable(DbTable.Playlists) },
                    modifier = Modifier.weight(1f)
                )
                DbTableOption(
                    title = stringResource(R.string.tab_systems_count, uiState.systems.size),
                    isSelected = uiState.selectedTable == DbTable.Systems,
                    onClick = { vm.setSelectedTable(DbTable.Systems) },
                    modifier = Modifier.weight(1f)
                )
                DbTableOption(
                    title = stringResource(R.string.tab_unknown_count, uiState.missingGames.size),
                    isSelected = uiState.selectedTable == DbTable.Missing,
                    onClick = { vm.setSelectedTable(DbTable.Missing) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2b. Utility ToolBar (Replaces crowded TopAppBar)
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.selectedTable == DbTable.Games) {
                        TextButton(
                            onClick = { vm.reclassifyAllGames() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Build, stringResource(R.string.btn_auto_fix), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.btn_auto_fix), style = MaterialTheme.typography.labelSmall)
                        }
                        
                        VerticalDivider(modifier = Modifier.height(24.dp), thickness = 1.dp, color = Color.Gray.copy(alpha = 0.3f))
                        
                        ColumnManagementMenu(uiState, vm)
                    }
                    
                    TextButton(
                        onClick = { vm.dumpDatabase() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Download, stringResource(R.string.btn_dump_csv), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_dump_csv), style = MaterialTheme.typography.labelSmall)
                    }
                    
                    Spacer(Modifier.weight(1f))
                    
                    IconButton(
                        onClick = { vm.setShowFlushConfirm1(true) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = stringResource(R.string.purge_db),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. Data View
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val gamesScrollState = rememberScrollState()
                when (uiState.selectedTable) {
                    DbTable.Games -> GamesTable(vm.getFilteredGames(), gamesScrollState, availableCores)
                    DbTable.Playlists -> PlaylistsTable(vm.getFilteredPlaylists(), onPlaylistClick = { vm.drillDownToPlaylist(it) })
                    DbTable.Systems -> SystemsTable(
                        systems = vm.getFilteredSystems(),
                        onUpdateConfig = { vm.updateSystemConfig(it) },
                        onSystemClick = { vm.drillDownToSystem(it) }
                    )
                    DbTable.Missing -> MissingGamesTable(vm.getFilteredMissingGames())
                }
            }
        }
    }

    // Dump Status Dialog
    if (uiState.dumpMessage.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { vm.clearDumpMessage() },
            title = { Text("Database Export") },
            text = {
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    if (uiState.isDumping) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                    }
                    Text(uiState.dumpMessage, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            },
            confirmButton = {
                if (!uiState.isDumping) {
                    TextButton(onClick = { vm.clearDumpMessage() }) { Text(stringResource(R.string.btn_ok)) }
                }
            }
        )
    }
}

@Composable
fun DbTableOption(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GamesTable(
    games: List<com.retroplayarch.browser.retroplay.db.GameEntity>,
    scrollState: ScrollState,
    availableCores: List<CoreInfo>
) {
    var selectedGame by remember { mutableStateOf<com.retroplayarch.browser.retroplay.db.GameEntity?>(null) }

    if (selectedGame != null) {
        GameDetailDialog(
            game = selectedGame!!, 
            availableCores = availableCores,
            onDismiss = { selectedGame = null }
        )
        // Redesigned: GameDetailDialog now handles the Edit flow internally or via callback
        // But since we are outside the scope, let's inject a new Composable wrapper or modify GameDetailDialog
    }

    @Composable
    fun TableHeader() {
        Row(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(vertical = 8.dp)
        ) {
            val columns = listOf(
                "Title", "Fav", "Type", "System", "Playlist", "Core", "CRC32", "Path", 
                "Played", "Runtime", "Last Played", "Genre", "Region", "Regions", "Btns", 
                "Players", "Orient", "Res", "Dev", "Pub", "Released", 
                "Serial", "MD5", "SHA1", "Franchise", "Origin",
                "Overlay", "Modified", "LocalStat", "RemStat", "DiscAt", "EnrAt", "State", "Description"
            )
            val widths = mapOf(
                "Title" to 200.dp, "Fav" to 60.dp, "System" to 150.dp, "Playlist" to 150.dp,
                "Type" to 120.dp, "Core" to 150.dp, "CRC32" to 100.dp, "Path" to 400.dp,
                "Played" to 80.dp, "Runtime" to 100.dp, "Last Played" to 150.dp,
                "Genre" to 120.dp, "Region" to 100.dp, "Regions" to 150.dp, "Btns" to 60.dp, "Players" to 60.dp,
                "Orient" to 80.dp, "Res" to 100.dp, "Dev" to 120.dp,
                "Pub" to 120.dp, "Released" to 100.dp,
                "Serial" to 120.dp, "MD5" to 260.dp, "SHA1" to 320.dp, "Franchise" to 150.dp, "Origin" to 150.dp, 
                "Overlay" to 300.dp, "Modified" to 80.dp, "LocalStat" to 100.dp, "RemStat" to 100.dp, "DiscAt" to 140.dp, "EnrAt" to 140.dp, 
                "State" to 300.dp, "Description" to 500.dp
            )

            // Collect uiState locally or use parent's (it's in the same file/scope)
            val vm: DbExplorerViewModel = viewModel()
            val uiState by vm.uiState.collectAsState()

            columns.forEach { col ->
                if (uiState.visibleColumns.contains(col)) {
                    TableCell(
                        text = col, 
                        width = widths[col] ?: 100.dp, 
                        isHeader = true,
                        onClick = { vm.setSortOption(col) },
                        isSorted = uiState.sortOption == col,
                        isAscending = uiState.sortAscending
                    )
                }
            }
        }
    }

    val vm: DbExplorerViewModel = viewModel()
    val uiState by vm.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TableHeader()

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(games) { game ->
                Row(
                    modifier = Modifier
                        .horizontalScroll(scrollState)
                        .clickable { selectedGame = game }
                        .padding(vertical = 4.dp)
                ) {
                    val columns = listOf(
                        "Title", "Fav", "Type", "System", "Playlist", "Core", "CRC32", "Path", 
                        "Played", "Runtime", "Last Played", "Genre", "Btns", 
                        "Players", "Orient", "Res", "Dev", "Pub", "Released", 
                        "Serial", "MD5", "SHA1", "Franchise", "Origin",
                        "Overlay", "Modified", "LocalStat", "RemStat", "DiscAt", "EnrAt", "State", "Description"
                    )
                    val widths = mapOf(
                        "Title" to 200.dp, "Fav" to 60.dp, "System" to 150.dp, "Playlist" to 150.dp,
                        "Type" to 120.dp, "Core" to 150.dp, "CRC32" to 100.dp, "Path" to 400.dp,
                        "Played" to 80.dp, "Runtime" to 100.dp, "Last Played" to 150.dp,
                        "Genre" to 120.dp, "Btns" to 60.dp, "Players" to 60.dp,
                        "Orient" to 80.dp, "Res" to 100.dp, "Dev" to 120.dp,
                        "Pub" to 120.dp, "Released" to 100.dp,
                        "Serial" to 120.dp, "MD5" to 260.dp, "SHA1" to 320.dp, "Franchise" to 150.dp, "Origin" to 150.dp, 
                        "Overlay" to 300.dp, "Modified" to 80.dp, "LocalStat" to 100.dp, "RemStat" to 100.dp, "DiscAt" to 140.dp, "EnrAt" to 140.dp, 
                        "State" to 300.dp, "Description" to 500.dp
                    )

                    columns.forEach { col ->
                        if (uiState.visibleColumns.contains(col)) {
                            val text = when (col) {
                                "Title" -> game.displayTitle
                                "System" -> game.system
                                "Playlist" -> game.playlistName
                                "Type" -> game.systemCategory
                                "Core" -> game.coreName
                                "CRC32" -> game.crc
                                "Path" -> game.path
                                "Played" -> game.playCount.toString()
                                "Runtime" -> {
                                    val hours = game.runtimeTotalSeconds / 3600
                                    val minutes = (game.runtimeTotalSeconds % 3600) / 60
                                    "${hours}h ${minutes}m"
                                }
                                 "Last Played" -> game.lastPlayed
                                "Genre" -> game.genre
                                "Region" -> game.region
                                "Regions" -> game.regions
                                "Btns" -> game.arcadeButtons.toString()
                                "Players" -> game.users
                                "Orient" -> game.orientation
                                "Res" -> game.resolution
                                "Dev" -> game.developer
                                "Pub" -> game.publisher
                                "Released" -> game.releaseyear.toString()
                                "Fav" -> if (game.isFavorite) "YES" else "no"
                                "Serial" -> game.serial
                                "MD5" -> game.md5
                                "SHA1" -> game.sha1
                                "Franchise" -> game.franchise
                                "Origin" -> game.origin
                                "Overlay" -> game.preferredOverlay
                                "Modified" -> if (game.isUserModified) "DIRTY" else "clean"
                                "LocalStat" -> game.localStatus
                                "RemStat" -> game.remoteStatus
                                "DiscAt" -> game.discoveredAt.toString()
                                "EnrAt" -> game.enrichedAt.toString()
                                "State" -> game.lastStatePath ?: ""
                                "Description" -> game.description
                                else -> ""
                            }
                            TableCell(text = text, width = widths[col] ?: 100.dp)
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
fun PlaylistsTable(
    playlists: List<com.retroplayarch.browser.retroplay.db.PlaylistEntity>,
    onPlaylistClick: (String) -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        items(playlists) { playlist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlaylistClick(playlist.name) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(playlist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val date = java.util.Date(playlist.lastSyncTimestamp)
                    val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                    Text(stringResource(R.string.label_last_sync, format.format(date)), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
                IconButton(onClick = { onPlaylistClick(playlist.name) }) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = stringResource(R.string.search_games_playlist),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                val vm: DbExplorerViewModel = viewModel()
                var showDeleteConfirm by remember { mutableStateOf(false) }

                if (showDeleteConfirm) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirm = false },
                        title = { Text(stringResource(R.string.dialog_delete_playlist_title)) },
                        text = { Text(stringResource(R.string.msg_delete_playlist_confirm, playlist.name)) },
                        confirmButton = {
                            TextButton(onClick = { 
                                vm.deletePlaylist(playlist.name)
                                showDeleteConfirm = false 
                            }) { Text(stringResource(R.string.btn_delete_confirm), color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.btn_cancel)) }
                        }
                    )
                }

                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Playlist",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        }
    }
}

@Composable
fun SystemsTable(
    systems: List<com.retroplayarch.browser.retroplay.db.SystemConfigEntity>,
    onUpdateConfig: (com.retroplayarch.browser.retroplay.db.SystemConfigEntity) -> Unit,
    onSystemClick: (String) -> Unit
) {
    var showLogoPickerForSystem by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        items(systems) { config ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Logo Preview
                val context = androidx.compose.ui.platform.LocalContext.current
                var fallbackLogo by remember { mutableStateOf<Any?>(null) }
                
                LaunchedEffect(config.systemName) {
                    fallbackLogo = com.retroplayarch.browser.retroplay.GameDataManager.resolveConsoleLogo(
                        context, 
                        null, 
                        if (config.systemName.startsWith("Arcade")) config.systemName.replace("Arcade ", "") else config.systemName
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .clickable { showLogoPickerForSystem = config.systemName },
                    contentAlignment = Alignment.Center
                ) {
                    if (!config.customLogoPath.isNullOrEmpty()) {
                        coil.compose.AsyncImage(
                            model = java.io.File(config.customLogoPath),
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp)
                        )
                    } else if (fallbackLogo != null) {
                        coil.compose.AsyncImage(
                            model = fallbackLogo,
                            contentDescription = null,
                            modifier = Modifier.padding(1.dp)
                        )
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    }
                }
                
                Spacer(Modifier.width(16.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Text(config.systemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (!config.customLogoPath.isNullOrEmpty()) config.customLogoPath else stringResource(R.string.label_default_logo),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!config.customLogoPath.isNullOrEmpty()) MaterialTheme.colorScheme.primary else Color.Gray,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = { onSystemClick(config.systemName) }) {
                    Icon(Icons.Default.SortByAlpha, contentDescription = "Filter Games", tint = Color(0xFF4CAF50)) // Green
                }

                IconButton(onClick = { showLogoPickerForSystem = config.systemName }) {
                    Icon(Icons.Default.Image, contentDescription = "Pick Logo", tint = Color(0xFFFFA000)) // Orange
                }

                val vm: DbExplorerViewModel = viewModel()
                var showDeleteConfirm by remember { mutableStateOf(false) }

                if (showDeleteConfirm) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirm = false },
                        title = { Text(stringResource(R.string.dialog_delete_system_title)) },
                        text = { Text(stringResource(R.string.msg_delete_system_confirm, config.systemName)) },
                        confirmButton = {
                            TextButton(onClick = { 
                                vm.deleteSystem(config.systemName)
                                showDeleteConfirm = false 
                            }) { Text(stringResource(R.string.btn_delete_confirm), color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.btn_cancel)) }
                        }
                    )
                }

                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete System",
                        tint = Color.Red // Pure Bright Red
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        }
    }

    if (showLogoPickerForSystem != null) {
        val systemName = showLogoPickerForSystem!!
        LogoPicker(
            systemName = systemName,
            onDismiss = { showLogoPickerForSystem = null },
            onLogoSelected = { path ->
                val current = (systems.find { it.systemName == systemName } ?: com.retroplayarch.browser.retroplay.db.SystemConfigEntity(systemName))
                onUpdateConfig(current.copy(customLogoPath = path))
                showLogoPickerForSystem = null
            }
        )
    }
}

@Composable
fun MissingGamesTable(
    games: List<com.retroplayarch.browser.retroplay.MissingGame>,
    vm: DbExplorerViewModel = viewModel()
) {
    Column(modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
         Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(vertical = 8.dp)
        ) {
            TableCell(text = "Action", width = 80.dp, isHeader = true)
            TableCell(text = "Filename", width = 250.dp, isHeader = true)
            TableCell(text = "System", width = 120.dp, isHeader = true)
            TableCell(text = "Reason", width = 180.dp, isHeader = true)
            TableCell(text = "CRC", width = 100.dp, isHeader = true)
            TableCell(text = "MD5", width = 220.dp, isHeader = true)
            TableCell(text = "Path", width = 350.dp, isHeader = true)
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(games) { game ->
                Row(
                   modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                   verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.width(80.dp), contentAlignment = Alignment.Center) {
                        IconButton(onClick = { vm.retryEnrichment(game) }) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.btn_retry), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    TableCell(text = game.label, width = 250.dp)
                    TableCell(text = game.system, width = 120.dp)
                    TableCell(text = game.reason, width = 180.dp)
                    TableCell(text = game.crc, width = 100.dp)
                    TableCell(text = game.md5, width = 220.dp)
                    TableCell(text = game.path, width = 350.dp)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
fun GameDetailDialog(
    game: com.retroplayarch.browser.retroplay.db.GameEntity, 
    availableCores: List<CoreInfo>,
    onDismiss: () -> Unit,
    vm: DbExplorerViewModel = viewModel()
) {
    var showEditDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (showEditDialog) {
        var item by remember { mutableStateOf<GameItem?>(null) }
        androidx.compose.runtime.LaunchedEffect(game) {
            item = GameDataManager.convertToGameItem(game)
        }

        if (item != null) {
            DbInspectorEditDialog(
                game = item!!,
                availableCores = availableCores,
                context = context,
                onDismiss = { showEditDialog = false },
                onConfirm = { updatedItem ->
                    val updatedEntity = GameDataManager.mapItemToEntity(updatedItem)
                    vm.updateGame(updatedEntity)
                    showEditDialog = false
                    onDismiss() // Close detail dialog too to refresh view
                },
                onScrap = { itemToScrap ->
                    // Map item back to entity for scraping logic
                    val entityToScrap = GameDataManager.mapItemToEntity(itemToScrap)
                    vm.scrapGame(entityToScrap)
                }
            )
        }
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
                Text(game.displayTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(game.system, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                
                DetailItem("Path", game.path)
                DetailItem("Type", game.systemCategory)
                DetailItem("Core", "${game.coreName}\n(${game.corePath})")
                DetailItem("CRC", game.crc)
                DetailItem("Playlist", game.playlistName)
                DetailItem("Genre", game.genre)
                DetailItem("Region", game.region)
                DetailItem("Regions", game.regions)
                DetailItem("Developer", game.developer)
                DetailItem("Publisher", game.publisher)
                DetailItem("Released", game.releaseyear.toString())
                DetailItem("Players", game.users)
                DetailItem("Arcade Orientation", game.orientation)
                DetailItem("Arcade Resolution", game.resolution)
                DetailItem("Smart Overlay", game.preferredOverlay)
                
                Spacer(modifier = Modifier.height(16.dp))
                Text("Description", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(game.description, style = MaterialTheme.typography.bodyMedium)
                
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { vm.scrapGame(game) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                        modifier = Modifier.height(36.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SCRAP", style = MaterialTheme.typography.labelMedium)
                    }
                    
                    Spacer(Modifier.weight(1f))
                    
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.btn_close))
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.height(36.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_edit), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun DetailItem(label: String, value: String) {
    if (value.isEmpty()) return
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    isHeader: Boolean = false,
    onClick: (() -> Unit)? = null,
    isSorted: Boolean = false,
    isAscending: Boolean = true
) {
    Row(
        modifier = Modifier
            .width(width)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = if (isHeader) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (isHeader) FontWeight.Black else FontWeight.Normal,
            color = if (isHeader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = if (isHeader) 1 else 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        if (isHeader && isSorted) {
            Icon(
                imageVector = if (isAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                contentDescription = null,
                modifier = Modifier.size(14.dp).padding(start = 4.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun ColumnManagementMenu(
    uiState: DbExplorerUiState,
    vm: DbExplorerViewModel
) {
    var expanded by remember { mutableStateOf(false) }
    var showFilterDialogForCol by remember { mutableStateOf<String?>(null) }
    
    val allColumns = listOf(
        "Title", "Fav", "Type", "System", "Playlist", "Core", "CRC32", "Path", 
        "Played", "Runtime", "Last Played", "Genre", "Btns", 
        "Players", "Orient", "Res", "Dev", "Pub", "Released", 
        "Serial", "MD5", "SHA1", "Franchise", "Origin",
        "Overlay", "Modified", "LocalStat", "RemStat", "DiscAt", "EnrAt", "State", "Description"
    )

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.Visibility, contentDescription = "Manage Columns", tint = if (uiState.columnFilters.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Text(
                "Visibility & Column Filters",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.primary
            )
            HorizontalDivider()
            
            Column(modifier = Modifier.sizeIn(maxHeight = 400.dp, maxWidth = 300.dp).verticalScroll(rememberScrollState())) {
                allColumns.forEach { col ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = uiState.visibleColumns.contains(col),
                            onCheckedChange = { vm.toggleColumn(col) }
                        )
                        Text(
                            text = col,
                            modifier = Modifier.weight(1f).clickable { vm.toggleColumn(col) },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        IconButton(onClick = { 
                            showFilterDialogForCol = col 
                            expanded = false
                        }) {
                            val isFiltered = uiState.columnFilters.containsKey(col)
                            Icon(
                                imageVector = if (isFiltered) Icons.Default.FilterList else Icons.Default.Search,
                                contentDescription = "Filter $col",
                                tint = if (isFiltered) MaterialTheme.colorScheme.primary else Color.Gray,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider()
            TextButton(
                onClick = { vm.resetColumnManagement(); expanded = false },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset All")
            }
        }
    }

    if (showFilterDialogForCol != null) {
        val col = showFilterDialogForCol!!
        var filterText by remember { mutableStateOf(uiState.columnFilters[col] ?: "") }
        
        AlertDialog(
            onDismissRequest = { showFilterDialogForCol = null },
            title = { Text("Filter column: $col") },
            text = {
                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    label = { Text("Search in $col...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { 
                    vm.setColumnFilter(col, filterText)
                    showFilterDialogForCol = null 
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    vm.setColumnFilter(col, "")
                    showFilterDialogForCol = null 
                }) {
                    Text("Clear Filter")
                }
            }
        )
    }
}

@Composable
fun DbExplorerFooter(state: DbExplorerUiState, vm: DbExplorerViewModel) {
    val filteredCount = when(state.selectedTable) {
        DbTable.Games -> vm.getFilteredGames().size
        DbTable.Playlists -> vm.getFilteredPlaylists().size
        DbTable.Systems -> vm.getFilteredSystems().size
        DbTable.Missing -> vm.getFilteredMissingGames().size
    }
    val totalCount = when(state.selectedTable) {
        DbTable.Games -> state.games.size
        DbTable.Playlists -> state.playlists.size
        DbTable.Systems -> state.systems.size
        DbTable.Missing -> state.missingGames.size
    }
    
    Surface(
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left side: Counts
            val countText = if (state.activePlaylistFilter != null && state.selectedTable == DbTable.Games) {
                "Showing $filteredCount from ${state.activePlaylistFilter}"
            } else if (state.activeSystemFilter != null && state.selectedTable == DbTable.Games) {
                "Showing $filteredCount from ${state.activeSystemFilter}"
            } else {
                "Showing $filteredCount of $totalCount ${state.selectedTable.name}"
            }
            Text(
                text = countText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Right side: Metadata/Table name
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = state.selectedTable.name.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                
                Spacer(modifier = Modifier.width(8.dp))
                
                Text(
                    text = "DB Active", 
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                )
            }
        }
    }
}
