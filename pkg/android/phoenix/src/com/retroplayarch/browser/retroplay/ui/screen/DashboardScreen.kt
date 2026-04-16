package com.retroplayarch.browser.retroplay.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import com.retroplayarch.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import com.retroplayarch.browser.retroplay.GameItem
import androidx.compose.ui.draw.clip
import com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme
import com.retroplayarch.browser.retroplay.ui.components.LogoPicker
import com.retroplayarch.browser.retroplay.ui.components.CategoryHeroBanner
import com.retroplayarch.browser.retroplay.ui.components.SectionHeader
import com.retroplayarch.browser.retroplay.ui.components.StatItem
import com.retroplayarch.browser.retroplay.ui.components.ModernActionCard
import com.retroplayarch.browser.retroplay.ui.components.GenreCard
import com.retroplayarch.browser.retroplay.ui.components.AlphabetBanner

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    dashboardViewModel: DashboardViewModel = viewModel(),
    onSettingsClick: () -> Unit = {},
    onSystemClick: (com.retroplayarch.browser.retroplay.ui.common.SystemItem) -> Unit = {},
    onGameClick: (com.retroplayarch.browser.retroplay.GameItem) -> Unit = {},
    onShowGameDetails: (com.retroplayarch.browser.retroplay.GameItem) -> Unit = {},
    onGlobalSearch: (String) -> Unit = {},
    onGenreClick: (String) -> Unit = {},
    onOrphanGamesClick: () -> Unit = {},
    onInstallCoreClick: (String) -> Unit = {},
    onManualSync: () -> Unit = {},
    onEdit: (com.retroplayarch.browser.retroplay.GameItem) -> Unit = {}
) {
    val uiState by dashboardViewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(dashboardViewModel.uiEvents) {
        dashboardViewModel.uiEvents.collect { event ->
            when (event) {
                is com.retroplayarch.browser.retroplay.ui.common.UiEvent.ShowSnackbar -> {
                    val message = event.message ?: event.messageRes?.takeIf { it != 0 }?.let { 
                        try { context.getString(it) } catch (e: Exception) { "" }
                    } ?: ""
                    
                    if (message.isNotEmpty()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(message)
                        }
                    }
                }
            }
        }
    }

    val theme = uiState.dynamicTheme
    val pagerState = rememberPagerState(pageCount = { 3 })
    
    // UI State for Context Menu & Dialogs
    var showLogoPicker by remember { mutableStateOf(false) }
    var logoPickerSystemName by remember { mutableStateOf("") }
    var mediaManagerGame by remember { mutableStateOf<GameItem?>(null) }
    
    var showSearchOverlay by remember { mutableStateOf(false) }
    
    var showSystemMenu by remember { mutableStateOf(false) }
    var selectedSystemForMenu by remember { mutableStateOf<com.retroplayarch.browser.retroplay.ui.common.SystemItem?>(null) }
    
    var showCoreSelector by remember { mutableStateOf(false) }
    var compatibleCoresForSelector by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectorTargetSystem by remember { mutableStateOf("") }

    var editingGame by remember { mutableStateOf<GameItem?>(null) }
    var showEnrichmentWarning by remember { mutableStateOf(false) }

    fun onAssignCoreClick(game: GameItem) {
        scope.launch {
            compatibleCoresForSelector = dashboardViewModel.getCompatibleCores(game.system)
            selectorTargetSystem = game.system
            showCoreSelector = true
        }
    }

    com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme(dynamicColorScheme = theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                var expanded by remember { mutableStateOf(false) }
                val pageName = when(pagerState.currentPage) {
                    0 -> stringResource(R.string.nav_home)
                    1 -> stringResource(R.string.nav_consoles)
                    2 -> stringResource(R.string.nav_arcades)
                    else -> "PHOENIX"
                }
                
                TopAppBar(
                    title = {
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { expanded = true }
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f))
                                    .padding(vertical = 6.dp, horizontal = 12.dp)
                            ) {
                                Text(
                                    text = pageName,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.nav_home)) },
                                    leadingIcon = { Icon(Icons.Default.Home, null) },
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(0) }
                                        expanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.nav_consoles)) },
                                    leadingIcon = { Icon(Icons.Default.VideogameAsset, null) },
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(1) }
                                        expanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.nav_arcades)) },
                                    leadingIcon = { Icon(Icons.Default.SportsEsports, null) },
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(2) }
                                        expanded = false
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    actions = {
                        IconButton(onClick = onSettingsClick) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                        }
                    }
                )
            }
        ) { padding ->
            if (uiState.isLoading) {
                com.retroplayarch.browser.retroplay.ui.components.PhoenixLoadingScreen(
                    message = stringResource(R.string.loading_optimization)
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    verticalAlignment = Alignment.Top
                ) { pageIndex ->
                    when (pageIndex) {
                        0 -> DashboardHeroPage(
                            uiState = uiState,
                            onGameClick = onGameClick,
                            onSettingsClick = onSettingsClick,
                            onGlobalSearch = onGlobalSearch,
                            onGenreClick = onGenreClick,
                            onOrphanGamesClick = onOrphanGamesClick,
                            onManualSync = { showEnrichmentWarning = true },
                            onShuffleClick = {
                                val random = dashboardViewModel.shuffleAndLaunch()
                                if (random != null) onGameClick(random)
                            },
                            onToggleFavorite = { dashboardViewModel.toggleFavorite(context, it) },
                            onEdit = onEdit, // Pass the DashboardScreen's onEdit parameter
                            onAssignCore = { onAssignCoreClick(it) },
                            onManageMedia = { mediaManagerGame = it },
                            onRemoveFromHistory = { dashboardViewModel.removeFromHistory(context, it) },
                            onRepairMetadata = { dashboardViewModel.repairMetadata(context, it) },
                            refreshTrigger = uiState.refreshTrigger
                        )
                        1 -> DashboardSystemsPage(
                            headerContent = {
                                CategoryHeroBanner(
                                    imagePath = "logos/Console.png",
                                    onSettingsClick = onSettingsClick
                                )
                            },
                            systems = uiState.systems.filter { 
                                !it.isArcade && it.name != "Hacks & Prototypes" && it.name != "Arcade Hacks & Prototypes"
                            },
                            onSystemClick = onSystemClick,
                            onSystemLongClick = { system ->
                                selectedSystemForMenu = system
                                showSystemMenu = true
                            },
                            showSectionHeaders = false
                        )
                        2 -> DashboardSystemsPage(
                            headerContent = {
                                CategoryHeroBanner(
                                    imagePath = "logos/Arcade.png",
                                    onSettingsClick = onSettingsClick
                                )
                            },
                            systems = uiState.systems.filter { it.isArcade },
                            onSystemClick = onSystemClick,
                            onSystemLongClick = { system ->
                                selectedSystemForMenu = system
                                showSystemMenu = true
                            },
                            showSectionTitle = true,
                            showSectionHeaders = true,
                            showExploreBadge = false 
                        )
                    }
                }
            }
        }

        // --- CONTEXT MENU (Bottom Sheet) ---
        if (showSystemMenu && selectedSystemForMenu != null) {
            val system = selectedSystemForMenu!!
            ModalBottomSheet(
                onDismissRequest = { showSystemMenu = false },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(modifier = Modifier.padding(bottom = 24.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        system.logo?.let {
                            AsyncImage(
                                model = it,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                            Spacer(Modifier.width(16.dp))
                        }
                        Text(
                            text = system.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    HorizontalDivider()

                    // Option: Scan System
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.menu_scan_system)) },
                        supportingContent = { Text(stringResource(R.string.menu_scan_system_desc)) },
                        leadingContent = { Icon(Icons.Default.Sync, null) },
                        modifier = Modifier.clickable {
                            showSystemMenu = false
                            dashboardViewModel.scanSystem(system.parentSystem ?: system.name)
                        }
                    )

                    // Option 1: Change Image
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.menu_change_image)) },
                        leadingContent = { Icon(Icons.Default.Image, null) },
                        modifier = Modifier.clickable {
                            showSystemMenu = false
                            logoPickerSystemName = system.name
                            showLogoPicker = true
                        }
                    )

                    // Option 2: Set Default Core
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.menu_set_core)) },
                        supportingContent = { Text(stringResource(R.string.menu_set_core_desc)) },
                        leadingContent = { Icon(Icons.Default.SettingsApplications, null) },
                        modifier = Modifier.clickable {
                            // Launch loader
                            scope.launch {
                                compatibleCoresForSelector = dashboardViewModel.getCompatibleCores(system.name)
                                selectorTargetSystem = system.name
                                showSystemMenu = false
                                showCoreSelector = true
                            }
                        }
                    )
                }
            }
        } // End Scaffold (88)

        // PHOENIX: Overlays outside Scaffold to cover Bars
        if (showLogoPicker) {
            LogoPicker(
                systemName = logoPickerSystemName,
                onDismiss = { showLogoPicker = false },
                onLogoSelected = { path ->
                    dashboardViewModel.updateSystemLogo(logoPickerSystemName, path)
                    showLogoPicker = false
                }
            )
        }
        
        if (showCoreSelector) {
            val prefs = context.getSharedPreferences("RetroPlayPrefs", android.content.Context.MODE_PRIVATE)
            val currentDefault = prefs.getString("DEFAULT_CORE_$selectorTargetSystem", "") ?: ""
            
            com.retroplayarch.browser.retroplay.ui.components.CoreSelectorDialog(
                compatibleCores = compatibleCoresForSelector,
                currentCore = currentDefault,
                onCoreSelected = { corePath, coreId, forceOverride -> 
                    dashboardViewModel.setDefaultCore(context, selectorTargetSystem, corePath, coreId, forceOverride)
                    showCoreSelector = false
                },
                onInstallCoreClick = {
                    showCoreSelector = false
                    onInstallCoreClick(selectorTargetSystem)
                },
                onDismiss = { showCoreSelector = false },
                showApplyToPlaylist = true, // SHOW checkbox
                checkboxLabel = stringResource(R.string.menu_force_override) // Custom Label
            )
        }

        if (editingGame != null) {
            com.retroplayarch.browser.retroplay.ui.components.MetadataEditOverlay(
                game = editingGame!!,
                onDismiss = { editingGame = null },
                onConfirm = { updated -> 
                    dashboardViewModel.updateGame(context, updated)
                    editingGame = null
                },
                onSearch = { q, s, f, sid, m, c -> dashboardViewModel.searchMetadataOnline(q, s, f, sid, m, c) },
                onAuto = { query -> dashboardViewModel.scrapeMetadata(context, editingGame!!, query) }
            )
        }

        if (mediaManagerGame != null) {
            com.retroplayarch.browser.retroplay.ui.components.MediaManagerDialog(
                game = mediaManagerGame!!,
                mediaStatuses = uiState.mediaStatuses,
                refreshTrigger = uiState.refreshTrigger,
                onDismiss = { mediaManagerGame = null },
                onDownloadSpecific = { types ->
                    dashboardViewModel.downloadSpecificMedia(context, mediaManagerGame!!, types)
                },
                onSelectLocal = { type ->
                    dashboardViewModel.openMediaPicker(mediaManagerGame!!, type)
                },
                onClearLocal = { type ->
                    dashboardViewModel.clearMedia(context, mediaManagerGame!!, type)
                }
            )
        }


        uiState.pickerState?.let { picker ->
            com.retroplayarch.browser.retroplay.ui.components.ThumbnailPicker(
                systemName = picker.game.system,
                thumbnailType = picker.type,
                onDismiss = { dashboardViewModel.closeMediaPicker() },
                onFileSelected = { path ->
                    dashboardViewModel.updateMediaFromPicker(context, path)
                }
            )
        }

        if (showEnrichmentWarning) {
            AlertDialog(
                onDismissRequest = { showEnrichmentWarning = false },
                title = { Text(stringResource(R.string.dialog_enrichment_title)) },
                text = { 
                    Text(stringResource(R.string.dialog_enrichment_desc))
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showEnrichmentWarning = false
                            onManualSync()
                        }
                    ) {
                        Text(stringResource(R.string.btn_continue))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEnrichmentWarning = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    } // End root Box (87)
} // End RetroPlayTheme (86)
}


@Composable
fun DashboardHeroPage(
    uiState: DashboardUiState,
    onGameClick: (GameItem) -> Unit,
    onSettingsClick: () -> Unit,
    onGlobalSearch: (String) -> Unit,
    onGenreClick: (String) -> Unit,
    onOrphanGamesClick: () -> Unit,
    onManualSync: () -> Unit,
    onShuffleClick: () -> Unit = {},
    onToggleFavorite: (GameItem) -> Unit = {},
    onEdit: (GameItem) -> Unit = {},
    onAssignCore: (GameItem) -> Unit = {},
    onManageMedia: (GameItem) -> Unit = {},
    onRemoveFromHistory: (GameItem) -> Unit = {},
    onRepairMetadata: (GameItem) -> Unit = {},
    refreshTrigger: Long = 0L
) {
    val isGameFavorite: (GameItem) -> Boolean = { game ->
        uiState.favoriteGames.any { it.path == game.path }
    }

    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Banner
        item {
            val hero = uiState.heroGame
            if (uiState.isLoading) {
                androidx.compose.material3.Card(
                    modifier = Modifier.fillMaxWidth().height(280.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else if (hero != null) {
                com.retroplayarch.browser.retroplay.ui.components.HeroGameBanner(
                    game = hero,
                    isRefreshing = uiState.isRefreshing,
                    onClick = { onGameClick(hero) },
                    onSettingsClick = onSettingsClick,
                    onManualSync = onManualSync,
                    onToggleFavorite = { onToggleFavorite(it) },
                    onEdit = { onEdit(it) },
                    onAssignCore = { onAssignCore(it) },
                    onManageMedia = { game -> onManageMedia(game) },
                    onRemoveFromHistory = { onRemoveFromHistory(it) },
                    onRepairMetadata = { onRepairMetadata(it) },
                    isFavorite = isGameFavorite(hero),
                    refreshTrigger = refreshTrigger,
                    mediaStatuses = uiState.mediaStatuses
                )
            } else {
                com.retroplayarch.browser.retroplay.ui.components.EmptyStateBanner(
                    onSettingsClick = onSettingsClick,
                    onManualSync = onManualSync,
                    onRequestPermissions = onManualSync
                )
            }
        }

        // 2. Action Gallery
        item {
            ActionHeroGallery(
                onSearchClick = { onGlobalSearch("") },
                onShuffleClick = onShuffleClick,
                onGenreClick = onGenreClick,
                onOrphanGamesClick = onOrphanGamesClick,
                genres = uiState.availableGenres
            )
        }

        // 3. Stats
        item {
            StatsBanner(
                totalGames = uiState.totalGames,
                totalPlaytime = uiState.totalPlaytime,
                totalSessions = uiState.totalSessions,
                mostPlayedSystem = uiState.mostPlayedSystem
            )
        }

        // 4. Unified Continue Section
        if (uiState.continueGames.isNotEmpty()) {
            item {
                ContinueSection(
                    title = stringResource(R.string.label_continue_playing),
                    games = uiState.continueGames,
                    onGameClick = onGameClick,
                    onToggleFavorite = onToggleFavorite,
                    onEdit = onEdit,
                    onAssignCore = onAssignCore,
                    onManageMedia = onManageMedia,
                    onRemoveFromHistory = onRemoveFromHistory,
                    onRepairMetadata = onRepairMetadata,
                    isFavorite = isGameFavorite,
                    refreshTrigger = uiState.refreshTrigger
                )
            }
        }

        // 5. Favorites
        if (uiState.favoriteGames.isNotEmpty()) {
            item {
                com.retroplayarch.browser.retroplay.ui.components.FavoritesSection(
                    games = uiState.favoriteGames,
                    onGameClick = onGameClick,
                    onToggleFavorite = onToggleFavorite,
                    onEdit = onEdit,
                    onAssignCore = onAssignCore,
                    onManageMedia = onManageMedia,
                    onRepairMetadata = onRepairMetadata,
                    refreshTrigger = uiState.refreshTrigger
                )
            }
        }
    }
}

@Composable
fun DashboardSystemsPage(
    headerContent: @Composable (() -> Unit)? = null,
    systems: List<SystemItem>,
    onSystemClick: (SystemItem) -> Unit,
    onSystemLongClick: (SystemItem) -> Unit = {},
    showSectionHeaders: Boolean = true,
    showSectionTitle: Boolean = true,
    showExploreBadge: Boolean = true
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            headerContent?.invoke()
        }

        item {
            com.retroplayarch.browser.retroplay.ui.components.SystemsGrid(
                systems = systems,
                onSystemClick = onSystemClick,
                onSystemLongClick = onSystemLongClick,
                showSectionHeaders = showSectionHeaders,
                showSectionTitle = showSectionTitle,
                showExploreBadge = showExploreBadge
            )
        }
    }
}

@Composable
fun ContinueSection(
    title: String,
    games: List<GameItem>,
    onGameClick: (GameItem) -> Unit,
    onToggleFavorite: (GameItem) -> Unit = {},
    onEdit: (GameItem) -> Unit = {},
    onAssignCore: (GameItem) -> Unit = {},
    onManageMedia: (GameItem) -> Unit = {},
    onRemoveFromHistory: (GameItem) -> Unit = {},
    onRepairMetadata: (GameItem) -> Unit = {},
    isFavorite: (GameItem) -> Boolean = { false },
    refreshTrigger: Long = 0L
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (title.isNotEmpty()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(games) { game ->
                Box {
                    var menuExpanded by remember { mutableStateOf(false) }
                    
                    com.retroplayarch.browser.retroplay.ui.components.GameCard(
                        game = game,
                        onClick = { onGameClick(game) },
                        onLongClick = { menuExpanded = true },
                        refreshTrigger = refreshTrigger,
                        modifier = Modifier.width(140.dp)
                    )

                    com.retroplayarch.browser.retroplay.ui.components.GameContextMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        game = game,
                        isFavorite = isFavorite(game),
                        onPlay = { onGameClick(game) },
                        onToggleFavorite = { onToggleFavorite(game) },
                        onEdit = { onEdit(game) },
                        onAssignCore = { onAssignCore(game) },
                        onManageMedia = { onManageMedia(game); menuExpanded = false },
                        onRemoveFromHistory = { onRemoveFromHistory(game) },
                        onRepairMetadata = { onRepairMetadata(game) }
                    )
                }
            }
        }
    }
}

@Composable
fun StatsBanner(
    totalGames: Int,
    totalPlaytime: String,
    totalSessions: Int,
    mostPlayedSystem: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StatItem(
                label = stringResource(R.string.label_collection),
                value = "${totalGames} ${stringResource(R.string.label_games_suffix)}",
                icon = Icons.Default.Dashboard,
                modifier = Modifier.weight(1f)
            )
            StatItem(
                label = stringResource(R.string.label_playtime),
                value = totalPlaytime,
                icon = Icons.Default.History,
                modifier = Modifier.weight(1f)
            )
        }
        
        if (totalSessions > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StatItem(
                    label = stringResource(R.string.label_sessions),
                    value = "${totalSessions} ${stringResource(R.string.label_launches_suffix)}",
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    modifier = Modifier.weight(1f)
                )
                if (mostPlayedSystem.isNotEmpty()) {
                    val cleanSys = mostPlayedSystem.replace("Nintendo - ", "").replace("Sony - ", "").replace("Sega - ", "")
                    StatItem(
                        label = stringResource(R.string.label_favorite),
                        value = cleanSys,
                        icon = Icons.Default.Star,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun ActionHeroGallery(
    onSearchClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onGenreClick: (String) -> Unit,
    onOrphanGamesClick: () -> Unit,
    genres: List<String>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Main Actions (Search + Surprise)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ModernActionCard(
                text = stringResource(R.string.label_global_search_action),
                icon = Icons.Default.Search,
                onClick = onSearchClick,
                modifier = Modifier.weight(1f)
            )
            ModernActionCard(
                text = stringResource(R.string.label_surprise_me),
                icon = Icons.Default.Casino,
                onClick = onShuffleClick,
                modifier = Modifier.weight(1f)
            )
            ModernActionCard(
                text = stringResource(R.string.label_maintenance_metadata),
                icon = Icons.Default.Build,
                onClick = onOrphanGamesClick,
                modifier = Modifier.weight(1f),
                primaryColor = MaterialTheme.colorScheme.tertiary,
                secondaryColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }

        // Genre Discovery Row
        if (genres.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.label_browse_by_genre),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(genres) { genre ->
                        GenreCard(
                            genre = genre,
                            onClick = { onGenreClick(genre) }
                        )
                    }
                }
            }
        }
    }
}

// PHOENIX: Removed local StatItem, GenreCard, and Action Cards as they are now in ui.components
