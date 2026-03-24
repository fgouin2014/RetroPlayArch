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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.ui.components.CoreSelectorDialog
import com.retroplayarch.browser.retroplay.ui.components.GameCard
import com.retroplayarch.browser.retroplay.ui.components.PaginationFooter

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
    var showOverlayDialog by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showCoreDialog by remember { mutableStateOf(false) }
    var showMediaManagerDialog by remember { mutableStateOf(false) }
    var mediaManagerGame by remember { mutableStateOf<GameItem?>(null) }
    var editingGame by remember { mutableStateOf<GameItem?>(null) }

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
                            Icon(Icons.Default.ArrowBack, contentDescription = "Retour")
                        }
                    },
                    actions = {
                        // --- CONDITIONAL CLOSE SEARCH (Only when active) ---
                        if (uiState is LibraryUiState.Success && (uiState as LibraryUiState.Success).searchOpen) {
                            IconButton(onClick = { viewModel.toggleSearch() }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Fermer la recherche",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // --- UNIFIED SETTINGS MENU (Gear) ---
                        Box {
                            IconButton(onClick = { showSettingsMenu = true }) {
                                Icon(Icons.Default.Settings, contentDescription = "Réglages")
                            }
                                DropdownMenu(
                                    expanded = showSettingsMenu,
                                    onDismissRequest = { showSettingsMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Sélecteur de Cœurs") },
                                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                        onClick = {
                                            showSettingsMenu = false
                                            showCoreDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Images de cette page") },
                                        leadingIcon = { Icon(Icons.Default.CloudDownload, contentDescription = null) },
                                        onClick = {
                                            showSettingsMenu = false
                                            viewModel.downloadPageThumbnails(context)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Infos de cette page (SS)") },
                                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                        onClick = {
                                            showSettingsMenu = false
                                            viewModel.enrichPageWithScreenScraper(context)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Réparer les Régions (Page)") },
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
                                        text = { Text("Sélecteur d'Overlay") },
                                        leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                                        onClick = {
                                            showSettingsMenu = false
                                            showOverlayDialog = true
                                        }
                                    )
                                DropdownMenuItem(
                                    text = { Text("Paramètres Phoenix") },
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
                        Icon(Icons.Default.Shuffle, contentDescription = "Jeu Aléatoire")
                    }

                    // Small FAB for Alphabet Banner
                    SmallFloatingActionButton(
                        onClick = { viewModel.toggleAlphabet() },
                        containerColor = if (state.alphabetOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (state.alphabetOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    ) {
                        Text(
                            text = "ABC",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                        )
                    }

                    // NEW: Small FAB for Category Explorer (Genres/Eras)
                    SmallFloatingActionButton(
                        onClick = { viewModel.toggleCategoryExplorer() },
                        containerColor = if (state.showCategoryExplorer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (state.showCategoryExplorer) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    ) {
                        Icon(Icons.Default.FilterAlt, contentDescription = "Explorer par Catégories")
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
                            contentDescription = "Changer l'affichage"
                        )
                    }
                    
                    // Main FAB for Search Shade
                    FloatingActionButton(
                        onClick = { viewModel.toggleSearch() },
                        containerColor = if (state.searchOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (state.searchOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(if (state.searchOpen) Icons.Default.Close else Icons.Default.Search, contentDescription = "Recherche")
                    }
                }
            }
        }
                ) { padding ->
                    val primaryColor = MaterialTheme.colorScheme.primary
                    when (val state = uiState) {
            is LibraryUiState.Loading -> {
                com.retroplayarch.browser.retroplay.ui.components.PhoenixLoadingScreen(
                    message = "Refreshing Library..."
                )
            }
            is LibraryUiState.Success -> {
                Column(modifier = Modifier.padding(padding)) {
                    // Modular Search & Filter Zones
                    LibraryFilterShade(state, viewModel)
                    
                    if (state.isInitialLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = primaryColor)
                        }
                    } else if (state.displayGames.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Aucun jeu trouvé", style = MaterialTheme.typography.bodyLarge)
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
                                        }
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
                onSearch = { q, s -> viewModel.searchMetadata(q, s) },
                onAuto = { viewModel.scrapeMetadata(context, editingGame!!) }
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
                title = { Text("Maintenance en cours...") },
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
                Toast.makeText(context, message as CharSequence, Toast.LENGTH_LONG).show()
                settingsViewModel.clearCompletionMessage()
                // Refresh Library to reflect changes (e.g. Regions repaired)
                viewModel.refreshLibrary(context)
            }
        }
    } // End root Box (95)
} // End RetroPlayTheme (94)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryFilterShade(state: LibraryUiState.Success, viewModel: LibraryViewModel) {
    Column {
        AnimatedVisibility(
            visible = state.searchOpen,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    val immediateQuery by viewModel.immediateSearchQuery.collectAsState()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = immediateQuery,
                            onValueChange = { viewModel.search(it) },
                            placeholder = { Text("Rechercher...") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (immediateQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.search("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Effacer")
                                    }
                                }
                            },
                            singleLine = true,
                            colors = TextFieldDefaults.outlinedTextFieldColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                unfocusedBorderColor = Color.Transparent
                            )
                        )

                        // Global Search Toggle (Scope of textual search)
                        Surface(
                            onClick = { viewModel.toggleGlobalSearch() },
                            shape = RoundedCornerShape(8.dp),
                            color = if (state.globalSearchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                            border = if (!state.globalSearchEnabled) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (state.globalSearchEnabled) Icons.Default.Public else Icons.Default.Home,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (state.globalSearchEnabled) "Global" else "Local",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.showCategoryExplorer,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            CategoryExplorer(state, viewModel)
        }

        AnimatedVisibility(
            visible = state.alphabetOpen,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            AlphabetBanner(
                availableLetters = state.availableLetters,
                currentLetter = state.currentLetter,
                onLetterSelected = { viewModel.filterByLetter(it) }
            )
        }

        // Perf Counter: Subtle badge showing item count and load time
        if (state.displayGames.isNotEmpty()) {
            val totalGames = state.allGames.size
            val loadTimeS = state.loadingTimeMs / 1000f
            val perfText = if (state.loadingTimeMs > 0) {
                "${totalGames} jeux chargés en ${String.format("%.1fs", loadTimeS)}"
            } else {
                "${totalGames} jeux"
            }

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = perfText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
fun CategoryExplorer(state: LibraryUiState.Success, viewModel: LibraryViewModel) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            // Quick Filter Chips (The ONLY way to filter now, for a cleaner UI)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Genre Filter Chip
                var genreExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = state.selectedGenre.isNotEmpty(),
                        onClick = { genreExpanded = true },
                        label = { Text(state.selectedGenre.ifEmpty { "Par Genre" }) },
                        leadingIcon = { Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = genreExpanded, onDismissRequest = { genreExpanded = false }) {
                        DropdownMenuItem(text = { Text("Tous les genres") }, onClick = { viewModel.filterByGenre(""); genreExpanded = false })
                        state.availableGenres.sorted().forEach { genre ->
                            DropdownMenuItem(text = { Text(genre) }, onClick = { viewModel.filterByGenre(genre); genreExpanded = false })
                        }
                    }
                }

                // Year Filter Chip
                var yearExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = state.selectedYear.isNotEmpty(),
                        onClick = { yearExpanded = true },
                        label = { Text(state.selectedYear.ifEmpty { "Par Année" }) },
                        leadingIcon = { Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = yearExpanded, onDismissRequest = { yearExpanded = false }) {
                        DropdownMenuItem(text = { Text("Toutes les années") }, onClick = { viewModel.filterByYear(""); yearExpanded = false })
                        state.availableYears.sortedDescending().forEach { year ->
                            DropdownMenuItem(text = { Text(year) }, onClick = { viewModel.filterByYear(year); yearExpanded = false })
                        }
                    }
                }

                // Players Filter Chip (NEW)
                var playersExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = state.selectedPlayerCount.isNotEmpty(),
                        onClick = { playersExpanded = true },
                        label = { Text(state.selectedPlayerCount.ifEmpty { "Nb Joueurs" }) },
                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = playersExpanded, onDismissRequest = { playersExpanded = false }) {
                        DropdownMenuItem(text = { Text("Tous les joueurs") }, onClick = { viewModel.filterByPlayers(""); playersExpanded = false })
                        state.availablePlayers.sorted().forEach { players ->
                            DropdownMenuItem(text = { Text(players) }, onClick = { viewModel.filterByPlayers(players); playersExpanded = false })
                        }
                    }
                }

                // Manufacturer Filter Chip (NEW)
                var manufacturerExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = state.selectedManufacturer.isNotEmpty(),
                        onClick = { manufacturerExpanded = true },
                        label = { Text(state.selectedManufacturer.ifEmpty { "Par Fabricant" }) },
                        leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = manufacturerExpanded, onDismissRequest = { manufacturerExpanded = false }) {
                        DropdownMenuItem(text = { Text("Tous les fabricants") }, onClick = { viewModel.filterByManufacturer(""); manufacturerExpanded = false })
                        state.availableManufacturers.sorted().forEach { manufacturer ->
                            DropdownMenuItem(text = { Text(manufacturer) }, onClick = { viewModel.filterByManufacturer(manufacturer); manufacturerExpanded = false })
                        }
                    }
                }
            }
        }
    }
}




@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlphabetBanner(
    availableLetters: Set<String>,
    currentLetter: String,
    onLetterSelected: (String) -> Unit
) {
    val allLetters = listOf("#") + ('A'..'Z').map { it.toString() }
    
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        maxItemsInEachRow = 13
    ) {
        allLetters.forEach { letter ->
            val isAvailable = availableLetters.contains(letter)
            val isSelected = currentLetter == letter || (letter == "#" && currentLetter == "#")
            
            Surface(
                onClick = { if (isAvailable) onLetterSelected(if (isSelected) "" else letter) },
                enabled = isAvailable,
                shape = RoundedCornerShape(6.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primary 
                        else if (isAvailable) MaterialTheme.colorScheme.surface
                        else Color.Transparent,
                border = if (isAvailable && !isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else if (isAvailable) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                    )
                }
            }
        }
    }
}
