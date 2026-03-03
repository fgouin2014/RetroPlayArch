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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val scope = rememberCoroutineScope()
    val theme = uiState.dynamicTheme
    val pagerState = rememberPagerState(pageCount = { 3 })
    val context = androidx.compose.ui.platform.LocalContext.current
    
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

    fun onAssignCoreClick(game: GameItem) {
        scope.launch {
            compatibleCoresForSelector = dashboardViewModel.getCompatibleCores(game.system)
            selectorTargetSystem = game.system
            showCoreSelector = true
        }
    }

    com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme(dynamicColorScheme = theme) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                var expanded by remember { mutableStateOf(false) }
                val pageName = when(pagerState.currentPage) {
                    0 -> "ACCUEIL"
                    1 -> "CONSOLES"
                    2 -> "ARCADES"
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
                                    text = { Text("ACCUEIL") },
                                    leadingIcon = { Icon(Icons.Default.Home, null) },
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(0) }
                                        expanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("CONSOLES") },
                                    leadingIcon = { Icon(Icons.Default.VideogameAsset, null) },
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(1) }
                                        expanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("ARCADES") },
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
                            Icon(Icons.Default.Settings, contentDescription = "Paramètres")
                        }
                    }
                )
            }
        ) { padding ->
            if (uiState.isLoading) {
                com.retroplayarch.browser.retroplay.ui.components.PhoenixLoadingScreen(
                    message = "Optimisation Phoenix..."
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
                            onManualSync = onManualSync,
                            onToggleFavorite = { dashboardViewModel.toggleFavorite(context, it) },
                            onEdit = onEdit, // Pass the DashboardScreen's onEdit parameter
                            onAssignCore = { onAssignCoreClick(it) },
                            onManageMedia = { mediaManagerGame = it },
                            refreshTrigger = uiState.refreshTrigger
                        )
                        1 -> DashboardSystemsPage(
                            headerContent = {
                                CategoryHeroBanner(
                                    imagePath = "logosLightColor/console.png",
                                    onSettingsClick = onSettingsClick
                                )
                            },
                            systems = uiState.systems.filter { 
                                val isArcade = it.name.contains("Arcade", ignoreCase = true) || 
                                              it.name.contains("MAME", ignoreCase = true) || 
                                              it.name.contains("FBNeo", ignoreCase = true) ||
                                              it.name.contains("Hacks", ignoreCase = true) ||
                                              it.parentSystem?.contains("Arcade", ignoreCase = true) == true ||
                                              it.parentSystem?.contains("MAME", ignoreCase = true) == true ||
                                              it.parentSystem?.contains("FBNeo", ignoreCase = true) == true ||
                                              it.parentSystem?.contains("Hacks", ignoreCase = true) == true
                                !isArcade && it.name != "Hacks & Prototypes" && it.name != "Arcade Hacks & Prototypes"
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
                                    imagePath = "logosLightColor/arcade.png",
                                    onSettingsClick = onSettingsClick
                                )
                            },
                            systems = uiState.systems.filter { 
                                val isArcade = it.name.contains("Arcade", ignoreCase = true) || 
                                              it.name.contains("MAME", ignoreCase = true) || 
                                              it.name.contains("FBNeo", ignoreCase = true) ||
                                              it.name.contains("Hacks", ignoreCase = true) ||
                                              it.parentSystem?.contains("Arcade", ignoreCase = true) == true ||
                                              it.parentSystem?.contains("MAME", ignoreCase = true) == true ||
                                              it.parentSystem?.contains("FBNeo", ignoreCase = true) == true ||
                                              it.parentSystem?.contains("Hacks", ignoreCase = true) == true
                                isArcade
                            },
                            onSystemClick = onSystemClick,
                            onSystemLongClick = { system ->
                                selectedSystemForMenu = system
                                showSystemMenu = true
                            },
                            showSectionTitle = true,
                            showSectionHeaders = true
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
                        headlineContent = { Text("Scanner ce système") },
                        supportingContent = { Text("Rechercher les nouveaux jeux") },
                        leadingContent = { Icon(Icons.Default.Sync, null) },
                        modifier = Modifier.clickable {
                            showSystemMenu = false
                            dashboardViewModel.scanSystem(system.parentSystem ?: system.name)
                        }
                    )

                    // Option 1: Change Image
                    ListItem(
                        headlineContent = { Text("Changer l'image du système") },
                        leadingContent = { Icon(Icons.Default.Image, null) },
                        modifier = Modifier.clickable {
                            showSystemMenu = false
                            logoPickerSystemName = system.name
                            showLogoPicker = true
                        }
                    )

                    // Option 2: Set Default Core
                    ListItem(
                        headlineContent = { Text("Définir le Cœur par Défaut") },
                        supportingContent = { Text("S'applique aux jeux sans override manuel") },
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
        }

        if (showLogoPicker) {
            LogoPicker(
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
                systemName = selectorTargetSystem,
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
                checkboxLabel = "Force Override (Écraser manuels)" // Custom Label
            )
        }

        if (editingGame != null) {
            com.retroplayarch.browser.retroplay.ui.components.MetadataEditDialog(
                game = editingGame!!,
                onDismiss = { editingGame = null },
                onConfirm = { updated -> 
                    dashboardViewModel.updateGame(context, updated)
                    editingGame = null
                },
                onScrape = { dashboardViewModel.scrapeGame(context, editingGame!!) }
            )
        }

        if (mediaManagerGame != null) {
            com.retroplayarch.browser.retroplay.ui.components.MediaManagerDialog(
                game = mediaManagerGame!!,
                onDismiss = { mediaManagerGame = null },
                onDownloadSpecific = { types ->
                    dashboardViewModel.downloadSpecificMedia(context, mediaManagerGame!!, types)
                }
            )
        }
    }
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
    onToggleFavorite: (GameItem) -> Unit = {},
    onEdit: (GameItem) -> Unit = {},
    onAssignCore: (GameItem) -> Unit = {},
    onManageMedia: (GameItem) -> Unit = {},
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
                    isFavorite = isGameFavorite(hero),
                    refreshTrigger = refreshTrigger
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
                onShuffleClick = { /* Handled in VM */ },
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

        // 4. Categorized Continue Rows
        if (uiState.continueConsoles.isNotEmpty()) {
            item {
                ContinueSection(
                    title = "🎮 Continuer les Consoles",
                    games = uiState.continueConsoles,
                    onGameClick = onGameClick,
                    onToggleFavorite = onToggleFavorite,
                    onEdit = onEdit,
                    onAssignCore = onAssignCore,
                    onManageMedia = onManageMedia,
                    isFavorite = isGameFavorite,
                    refreshTrigger = uiState.refreshTrigger
                )
            }
        }

        if (uiState.continueMame.isNotEmpty()) {
            item {
                ContinueSection(
                    title = "🕹️ Continuer MAME Arcade",
                    games = uiState.continueMame,
                    onGameClick = onGameClick,
                    onToggleFavorite = onToggleFavorite,
                    onEdit = onEdit,
                    onAssignCore = onAssignCore,
                    onManageMedia = onManageMedia,
                    isFavorite = isGameFavorite,
                    refreshTrigger = uiState.refreshTrigger
                )
            }
        }

        if (uiState.continueFbNeo.isNotEmpty()) {
            item {
                ContinueSection(
                    title = "🔥 Continuer FBNeo Arcade",
                    games = uiState.continueFbNeo,
                    onGameClick = onGameClick,
                    onToggleFavorite = onToggleFavorite,
                    onEdit = onEdit,
                    onAssignCore = onAssignCore,
                    onManageMedia = onManageMedia,
                    isFavorite = isGameFavorite,
                    refreshTrigger = uiState.refreshTrigger
                )
            }
        }

        if (uiState.continueHacks.isNotEmpty()) {
            item {
                ContinueSection(
                    title = "👾 Continuer Hacks & Prototypes",
                    games = uiState.continueHacks,
                    onGameClick = onGameClick,
                    onToggleFavorite = onToggleFavorite,
                    onEdit = onEdit,
                    onAssignCore = onAssignCore,
                    onManageMedia = onManageMedia,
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
    showSectionTitle: Boolean = true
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
                showSectionTitle = showSectionTitle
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
                        onManageMedia = { onManageMedia(game); menuExpanded = false }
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
                label = "Collection",
                value = "$totalGames Jeux",
                icon = Icons.Default.Dashboard,
                modifier = Modifier.weight(1f)
            )
            StatItem(
                label = "Temps de Jeu",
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
                    label = "Sessions",
                    value = "$totalSessions Lancements",
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    modifier = Modifier.weight(1f)
                )
                if (mostPlayedSystem.isNotEmpty()) {
                    val cleanSys = mostPlayedSystem.replace("Nintendo - ", "").replace("Sony - ", "").replace("Sega - ", "")
                    StatItem(
                        label = "Préféré",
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
            QuickSearchCard(
                onClick = onSearchClick,
                modifier = Modifier.weight(1f)
            )
            ShuffleCard(
                onClick = onShuffleClick,
                modifier = Modifier.weight(1f)
            )
            MaintenanceCard(
                onClick = onOrphanGamesClick,
                modifier = Modifier.weight(1f)
            )
        }

        // Genre Discovery Row
        if (genres.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "📂 Parcourir par Genre",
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

@Composable
fun QuickSearchCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    
    Card(
        onClick = onClick,
        modifier = modifier.height(100.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.8f),
                            secondaryColor.copy(alpha = 0.6f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "RECHERCHE\nGLOBALE",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun ShuffleCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "ShuffleScale"
    )

    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .height(100.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.8f),
                            secondaryColor.copy(alpha = 0.6f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Casino,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "SURPRISE\nME",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun GenreCard(
    genre: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.2f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = genre,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun StatItem(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(72.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.width(12.dp))
            
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
@Composable
fun TopPlayedSection(
    games: List<com.retroplayarch.browser.retroplay.GameItem>,
    onGameClick: (com.retroplayarch.browser.retroplay.GameItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxTime = games.firstOrNull()?.runtimeTotalSeconds ?: 1L

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "🏆 Top 5 Temps de Jeu",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                games.forEachIndexed { index, game ->
                    TopGameItem(
                        game = game,
                        rank = index + 1,
                        progress = game.runtimeTotalSeconds.toFloat() / maxTime.toFloat(),
                        onClick = { onGameClick(game) }
                    )
                    if (index < games.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TopGameItem(
    game: com.retroplayarch.browser.retroplay.GameItem,
    rank: Int,
    progress: Float,
    onClick: () -> Unit
) {
    val hours = game.runtimeTotalSeconds / 3600
    val minutes = (game.runtimeTotalSeconds % 3600) / 60
    val timeStr = if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(32.dp),
            shape = RoundedCornerShape(8.dp),
            color = if (rank == 1) Color(0xFFFFD700) else MaterialTheme.colorScheme.secondaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    rank.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (rank == 1) Color.Black else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = game.name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            
            Spacer(Modifier.height(8.dp))
            
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            )
        }
    }
}

@Composable
fun MaintenanceCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.tertiary
    val secondaryColor = MaterialTheme.colorScheme.surfaceVariant
    
    Card(
        onClick = onClick,
        modifier = modifier.height(100.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.8f),
                            secondaryColor.copy(alpha = 0.6f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Build,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "MAINTENANCE\nMETADATA",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    color = Color.White
                )
            }
        }
    }
}
