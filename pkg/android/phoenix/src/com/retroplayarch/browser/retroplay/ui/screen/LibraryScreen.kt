package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.focus.FocusRequester
import coil.compose.AsyncImage
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.ui.components.CoreSelectorDialog
import com.retroplayarch.browser.retroplay.ui.components.GameCard
import com.retroplayarch.browser.retroplay.ui.components.PaginationFooter
import com.retroplayarch.browser.retroplay.ui.components.LibraryFilterShade
import com.retroplayarch.browser.retroplay.ui.components.CategoryExplorer
import com.retroplayarch.browser.retroplay.ui.components.AlphabetBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    systemName: String,
    initialManufacturer: String? = null,
    viewModel: LibraryViewModel = viewModel(),
    onBackClick: () -> Unit,
    onSystemSelected: (com.retroplayarch.browser.retroplay.ui.common.SystemItem) -> Unit,
    onSettingsClick: () -> Unit,
    onGameClick: (GameItem) -> Unit = {},
    onCoresClick: (String) -> Unit = {},
    settingsViewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val settingsUiState by settingsViewModel.uiState.collectAsState()
    
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel.uiEvents) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is com.retroplayarch.browser.retroplay.ui.common.UiEvent.ShowSnackbar -> {
                    val message = event.message ?: event.messageRes?.let { context.getString(it) } ?: ""
                    if (message.isNotEmpty()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(message)
                        }
                    }
                }
            }
        }
    }

    var showOverlayDialog by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showCoreDialog by remember { mutableStateOf(false) }
    var showMediaManagerDialog by remember { mutableStateOf(false) }
    var mediaManagerGame by remember { mutableStateOf<GameItem?>(null) }
    var editingGame by remember { mutableStateOf<GameItem?>(null) }
    val focusRequester = remember { FocusRequester() }

    // PHOENIX: Trigger search focus when searchOpen is true (e.g. from Dashboard navigation)
    LaunchedEffect(uiState) {
        if (uiState is LibraryUiState.Success && (uiState as LibraryUiState.Success).searchOpen) {
            // Delay slightly to ensure the view is ready
            kotlinx.coroutines.delay(100)
            focusRequester.requestFocus()
        }
    }

    LaunchedEffect(systemName, initialManufacturer) {
        viewModel.loadPlaylist(context, systemName, initialManufacturer)
    }

    // STABLE SCROLL STATE: Moved to top level to prevent disposal during Loading/Success transitions.
    // We use rememberSaveable to ensure it survives process death and navigation.
    val gridState = androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState()
    
    // GUARDED RESET: Track the last system that triggered a scroll-to-top.
    // This prevents the scroll from resetting when returning from Game Details (backstack).
    var lastResetSystem by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    
    LaunchedEffect(systemName) {
        if (systemName != lastResetSystem) {
            gridState.scrollToItem(0)
            lastResetSystem = systemName
        }
    }

    val theme = (uiState as? LibraryUiState.Success)?.dynamicTheme

    com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme(dynamicColorScheme = theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                TopAppBar(
                    title = {
                        if (uiState is LibraryUiState.Success) {
                            val state = uiState as LibraryUiState.Success
                            var expanded by remember { mutableStateOf(false) }
                            val currentSystem = state.availableSystems.find { it.name == state.selectedSystem }
                            
                            Box {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { expanded = true }
                                        .padding(4.dp)
                                ) {
                                    if (currentSystem != null) {
                                        val logo = currentSystem.logo
                                        AsyncImage(
                                            model = logo,
                                            contentDescription = currentSystem.name,
                                            modifier = Modifier.height(28.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Text(state.selectedSystem, fontWeight = FontWeight.Bold)
                                    }
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }

                                DropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false }
                                ) {
                                    state.availableSystems.forEach { system ->
                                        DropdownMenuItem(
                                            text = {
                                                val logo = system.logo
                                                Box(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    AsyncImage(
                                                        model = logo,
                                                        contentDescription = system.name,
                                                        modifier = Modifier.height(32.dp),
                                                        contentScale = ContentScale.Fit
                                                    )
                                                }
                                            },
                                            onClick = {
                                                expanded = false
                                                onSystemSelected(system)
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            // Fallback Title (Manufacturer only for cleaner look)
                            val fallbackTitle = systemName.split(" - ").firstOrNull() ?: systemName
                            Text(fallbackTitle, fontWeight = FontWeight.Bold)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        // --- CONDITIONAL CLOSE SEARCH (Only when active) ---
                        if (uiState is LibraryUiState.Success && (uiState as LibraryUiState.Success).searchOpen) {
                            IconButton(onClick = { viewModel.toggleSearch() }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.close_search),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // --- UNIFIED SETTINGS MENU (Gear) ---
                        Box {
                            IconButton(onClick = { showSettingsMenu = true }) {
                                Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                            }
                            DropdownMenu(
                                expanded = showSettingsMenu,
                                onDismissRequest = { showSettingsMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_core_selector)) },
                                    leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                    onClick = {
                                        showSettingsMenu = false
                                        showCoreDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_page_thumbnails)) },
                                    leadingIcon = { Icon(Icons.Default.CloudDownload, contentDescription = null) },
                                    onClick = {
                                        showSettingsMenu = false
                                        viewModel.downloadPageThumbnails(context)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_page_info)) },
                                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                    onClick = {
                                        showSettingsMenu = false
                                        viewModel.enrichPageWithScreenScraper(context)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_repair_regions)) },
                                    leadingIcon = { Icon(Icons.Default.Public, contentDescription = null) },
                                    onClick = {
                                        showSettingsMenu = false
                                        if (uiState is LibraryUiState.Success) {
                                            val state = uiState as LibraryUiState.Success
                                            val gamePaths = state.displayGames.map { it.path }
                                            settingsViewModel.repairRegionsPage(context, gamePaths)
                                        }
                                    }
                                )
                                Divider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_overlay_selector)) },
                                    leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                                    onClick = {
                                        showSettingsMenu = false
                                        showOverlayDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_phoenix_settings)) },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = {
                                        showSettingsMenu = false
                                        onSettingsClick()
                                    }
                                )
                            }
                        }
                    }
                )

                // PHOENIX: Category Tabs for Virtual Playlists (Favorites/History)
                if (uiState is LibraryUiState.Success) {
                    val state = uiState as LibraryUiState.Success
                    if (state.isVirtualPlaylist) {
                        SecondaryTabRow(
                            selectedTabIndex = state.selectedCategoryTab.ordinal,
                            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                        ) {
                            CategoryTab.values().forEach { tab ->
                                Tab(
                                    selected = state.selectedCategoryTab == tab,
                                    onClick = { viewModel.switchCategoryTab(tab) },
                                    text = { 
                                        Text(
                                            text = if (tab == CategoryTab.CONSOLE) 
                                                stringResource(R.string.nav_consoles) else stringResource(R.string.nav_arcades),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (uiState is LibraryUiState.Success) {
                val state = uiState as LibraryUiState.Success
                PaginationFooter(
                    currentPage = state.currentPage,
                    totalPages = state.totalPages,
                    onPageSelected = { viewModel.setPage(it) }
                )
            }
        },
        floatingActionButton = {
            if (uiState is LibraryUiState.Success) {
                val state = uiState as LibraryUiState.Success
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    // Small FAB for Random Game
                    SmallFloatingActionButton(
                        onClick = { 
                            if (state.allGames.isNotEmpty()) {
                                onGameClick(state.allGames.random())
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = stringResource(R.string.btn_random_game))
                    }

                    SmallFloatingActionButton(
                        onClick = { viewModel.toggleAlphabet() },
                        containerColor = if (state.alphabetOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (state.alphabetOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    ) {
                        Text(
                            text = stringResource(R.string.abc),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                        )
                    }

                    // NEW: Small FAB for Category Explorer (Genres/Eras)
                    SmallFloatingActionButton(
                        onClick = { viewModel.toggleCategoryExplorer() },
                        containerColor = if (state.showCategoryExplorer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (state.showCategoryExplorer) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    ) {
                        Icon(Icons.Default.FilterAlt, contentDescription = stringResource(R.string.btn_category_explorer))
                    }

                    // Grid Density Toggle FAB
                    SmallFloatingActionButton(
                        onClick = { viewModel.cycleGridColumns() },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(
                            imageVector = when(state.gridColumns) {
                                1 -> Icons.Default.ViewList
                                2 -> Icons.Default.Dashboard // 2 Columns
                                else -> Icons.Default.ViewModule // 3 Columns (Dense)
                            },
                            contentDescription = stringResource(R.string.btn_change_view)
                        )
                    }
                    
                    // Main FAB for Search Shade
                    FloatingActionButton(
                        onClick = { viewModel.toggleSearch() },
                        containerColor = if (state.searchOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (state.searchOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(if (state.searchOpen) Icons.Default.Close else Icons.Default.Search, contentDescription = stringResource(R.string.search))
                    }
                }
            }
        }
                ) { padding ->
                    val primaryColor = MaterialTheme.colorScheme.primary
                    when (val state = uiState) {
            is LibraryUiState.Loading -> {
                com.retroplayarch.browser.retroplay.ui.components.PhoenixLoadingScreen(
                    message = stringResource(R.string.msg_refreshing_library)
                )
            }
            is LibraryUiState.Success -> {
                Column(modifier = Modifier.padding(padding)) {
                    // Modular Search & Filter Zones
                    val immediateQuery by viewModel.immediateSearchQuery.collectAsState()
                    LibraryFilterShade(
                        searchOpen = state.searchOpen,
                        searchQuery = immediateQuery,
                        onSearchQueryChange = { viewModel.search(it) },
                        globalSearchEnabled = state.globalSearchEnabled,
                        onToggleGlobalSearch = { viewModel.toggleGlobalSearch() },
                        showCategoryExplorer = state.showCategoryExplorer,
                        categoryExplorerContent = {
                            CategoryExplorer(
                                selectedGenre = state.selectedGenre,
                                availableGenres = state.availableGenres.toList(),
                                onGenreSelected = { viewModel.filterByGenre(it) },
                                selectedYear = state.selectedYear,
                                availableYears = state.availableYears.toList(),
                                onYearSelected = { viewModel.filterByYear(it) },
                                selectedPlayers = state.selectedPlayerCount,
                                availablePlayers = state.availablePlayers.toList(),
                                onPlayersSelected = { viewModel.filterByPlayers(it) },
                                selectedManufacturer = state.selectedManufacturer,
                                availableManufacturers = state.availableManufacturers.toList(),
                                onManufacturerSelected = { viewModel.filterByManufacturer(it) }
                            )
                        },
                        alphabetOpen = state.alphabetOpen,
                        alphabetContent = {
                            AlphabetBanner(
                                availableLetters = state.availableLetters,
                                currentLetter = state.currentLetter,
                                onLetterSelected = { viewModel.filterByLetter(it) }
                            )
                        },
                        totalGames = state.allGames.size,
                        loadingTimeMs = state.loadingTimeMs,
                        focusRequester = focusRequester
                    )
                    
                    if (state.isInitialLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = primaryColor)
                        }
                    } else if (state.displayGames.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.msg_no_games), style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        LazyVerticalStaggeredGrid(
                            state = gridState,
                            columns = StaggeredGridCells.Fixed(state.gridColumns),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalItemSpacing = 16.dp,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(state.displayGames) { game ->
                                Box {
                                    var menuExpanded by remember { mutableStateOf(false) }
                                    
                                    GameCard(
                                        game = game,
                                        showSystemBadge = state.globalSearchEnabled,
                                        onClick = {
                                            onGameClick(game)
                                        },
                                        onLongClick = {
                                            menuExpanded = true
                                        }
                                    )

                                    com.retroplayarch.browser.retroplay.ui.components.GameContextMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false },
                                        game = game,
                                        isFavorite = game.playlistName == "Favorites" || game.playlistName == "content_favorites",
                                        onPlay = { onGameClick(game) },
                                        onToggleFavorite = { viewModel.toggleFavorite(context, game) },
                                        onEdit = { editingGame = game },
                                        onAssignCore = { showCoreDialog = true },
                                        onManageMedia = {
                                            mediaManagerGame = game
                                            showMediaManagerDialog = true
                                        },
                                        onRemoveFromHistory = { viewModel.removeFromHistory(context, game) },
                                        onRepairMetadata = { viewModel.repairMetadata(context, game) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            is LibraryUiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Erreur: ${state.message}", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        } // End Scaffold (96)

        // PHOENIX: Overlays outside Scaffold to cover Bars
        if (showOverlayDialog && uiState is LibraryUiState.Success) {
            val state = uiState as LibraryUiState.Success
            val isVirtual = systemName == "History" || systemName == "Favorites" || systemName.startsWith("content_")
            
            com.retroplayarch.browser.retroplay.ui.screen.OverlaySelectorDialog(
                onDismiss = { showOverlayDialog = false },
                target = if (isVirtual) com.retroplayarch.browser.retroplay.ui.screen.OverlayTarget.GLOBAL else com.retroplayarch.browser.retroplay.ui.screen.OverlayTarget.SYSTEM,
                coreName = state.currentDefaultCorePath,
                systemName = systemName,
                romPath = "" // Explicitly pass empty for system-level overlays
            )
        }

        if (showCoreDialog && uiState is LibraryUiState.Success) {
            val state = uiState as LibraryUiState.Success
            CoreSelectorDialog(
                compatibleCores = state.compatibleCores,
                currentCore = state.currentDefaultCorePath,
                onDismiss = { showCoreDialog = false },
                onCoreSelected = { corePath, coreId, _ -> 
                    viewModel.setDefaultCore(context, corePath, coreId)
                    showCoreDialog = false
                },
                onInstallCoreClick = {
                    showCoreDialog = false
                    onCoresClick(systemName)
                },
                showApplyToPlaylist = false
            )
        }

        if (editingGame != null) {
            com.retroplayarch.browser.retroplay.ui.components.MetadataEditOverlay(
                game = editingGame!!,
                onDismiss = { editingGame = null },
                onConfirm = { updated -> 
                    viewModel.updateGame(context, updated)
                    editingGame = null
                },
                onSearch = { q, s, f, sid, m, c -> viewModel.searchMetadataOnline(q, s, f, sid, m, c) },
                onAuto = { query -> viewModel.scrapeMetadata(context, editingGame!!, query) }
            )
        }


        if (showMediaManagerDialog && mediaManagerGame != null) {
            com.retroplayarch.browser.retroplay.ui.components.MediaManagerDialog(
                game = mediaManagerGame!!,
                mediaStatuses = (uiState as? LibraryUiState.Success)?.mediaStatuses ?: emptyMap(),
                onDismiss = { 
                    showMediaManagerDialog = false 
                    mediaManagerGame = null
                },
                onDownloadSpecific = { types ->
                    viewModel.downloadSpecificMedia(context, mediaManagerGame!!, types)
                },
                onSelectLocal = { type ->
                    viewModel.openMediaPicker(mediaManagerGame!!, type)
                },
                onClearLocal = { type ->
                    viewModel.clearMedia(context, mediaManagerGame!!, type)
                }
            )
        }

        (uiState as? LibraryUiState.Success)?.pickerState?.let { picker ->
            com.retroplayarch.browser.retroplay.ui.components.ThumbnailPicker(
                systemName = picker.game.system,
                thumbnailType = picker.type,
                onDismiss = { viewModel.closeMediaPicker() },
                onFileSelected = { path ->
                    viewModel.updateMediaFromPicker(context, path)
                }
            )
        }

        // --- MAINTENANCE PROGRESS OVERLAY (PHOENIX V36) ---
        if (settingsUiState.isProcessing) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.status_maintenance)) },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        if (settingsUiState.processingProgress < 0f) {
                            CircularProgressIndicator()
                        } else {
                            LinearProgressIndicator(
                                progress = { settingsUiState.processingProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(settingsUiState.processingMessage, textAlign = TextAlign.Center)
                    }
                },
                confirmButton = {}
            )
        }
        
        // React to background task completion
        LaunchedEffect(settingsUiState.completionMessage) {
            val message = settingsUiState.completionMessage
            if (message != null) {
                scope.launch {
                    snackbarHostState.showSnackbar(message)
                }
                settingsViewModel.clearCompletionMessage()
                // Refresh Library to reflect changes (e.g. Regions repaired)
                viewModel.refreshLibrary(context)
            }
        }
    } // End root Box (95)
} // End RetroPlayTheme (94)
}

// PHOENIX: Removed local LibraryFilterShade, CategoryExplorer, and AlphabetBanner
