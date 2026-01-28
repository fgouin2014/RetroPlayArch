package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import com.retroplayarch.browser.retroplay.ui.components.PaginationFooter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    systemName: String,
    viewModel: LibraryViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    onSystemSelected: (String) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onGameClick: (GameItem) -> Unit = {},
    onCoresClick: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var showOverlayDialog by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var actionsExpanded by remember { mutableStateOf(false) }
    var showCoreDialog by remember { mutableStateOf(false) }

    LaunchedEffect(systemName) {
        viewModel.loadPlaylist(context, systemName)
    }

    val theme = (uiState as? LibraryUiState.Success)?.dynamicTheme

    com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme(dynamicColorScheme = theme) {
        val primaryColor = MaterialTheme.colorScheme.primary
        val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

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
                                        val logo = GameDataManager.resolveConsoleLogo(context, currentSystem.logoHint, currentSystem.name)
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
                                                val logo = GameDataManager.resolveConsoleLogo(context, system.logoHint, system.name)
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
                                                onSystemSelected(system.name)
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
                        IconButton(onClick = { actionsExpanded = !actionsExpanded }) {
                            Icon(
                                if (actionsExpanded) Icons.Default.ChevronRight else Icons.Default.ChevronLeft,
                                contentDescription = "Actions",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = actionsExpanded,
                            enter = androidx.compose.animation.expandHorizontally(),
                            exit = androidx.compose.animation.shrinkHorizontally()
                        ) {
                            Row {
                                // Alphabet Toggle
                                if (uiState is LibraryUiState.Success) {
                                    val state = uiState as LibraryUiState.Success
                                    IconButton(onClick = { 
                                        viewModel.toggleAlphabet()
                                        actionsExpanded = false
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.SortByAlpha, 
                                            contentDescription = "Index Alphabetique",
                                            tint = if (state.alphabetOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                if (showOverlayDialog) {
                                    OverlaySelectorDialog(onDismiss = { showOverlayDialog = false })
                                }

                                // Category Explorer
                                IconButton(onClick = { 
                                    viewModel.toggleCategoryExplorer() 
                                    actionsExpanded = false
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Explore, 
                                        contentDescription = "Explorer les Catégories",
                                        tint = if (uiState is LibraryUiState.Success && (uiState as LibraryUiState.Success).showCategoryExplorer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                // Search
                                IconButton(onClick = { 
                                    viewModel.toggleSearch() 
                                    actionsExpanded = false
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Search, 
                                        contentDescription = "Rechercher",
                                        tint = if (uiState is LibraryUiState.Success && (uiState as LibraryUiState.Success).searchOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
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
                                            actionsExpanded = false
                                            showCoreDialog = true
                                        }
                                    )
                                    Divider()
                                    DropdownMenuItem(
                                        text = { Text("Sélecteur d'Overlay") },
                                        leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                                        onClick = {
                                            showSettingsMenu = false
                                            actionsExpanded = false
                                            showOverlayDialog = true
                                        }
                                    )
                                DropdownMenuItem(
                                    text = { Text("Paramètres Phoenix") },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = {
                                        showSettingsMenu = false
                                        actionsExpanded = false
                                        onSettingsClick()
                                    }
                                )
                            }
                        }
                    }
                )

                // Modular Search & Filter Shade
                if (uiState is LibraryUiState.Success) {
                    val state = uiState as LibraryUiState.Success
                    LibraryFilterShade(state, viewModel)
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
                        Icon(Icons.Default.Shuffle, contentDescription = "Jeu Aléatoire")
                    }

                    // Small FAB for Alphabet Banner
                    SmallFloatingActionButton(
                        onClick = { viewModel.toggleAlphabet() },
                        containerColor = if (state.alphabetOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (state.alphabetOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    ) {
                        Icon(Icons.Default.SortByAlpha, contentDescription = "Index Alphabetique")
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
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = primaryColor)
                }
            }
            is LibraryUiState.Success -> {
                if (state.displayGames.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Aucun jeu trouvé", style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(160.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(state.displayGames) { game ->
                            LibraryGameCard(
                                game = game,
                                showSystemBadge = state.globalSearchEnabled,
                                onClick = { 
                                    onGameClick(game) 
                                }
                            )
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

        if (showCoreDialog && uiState is LibraryUiState.Success) {
            val state = uiState as LibraryUiState.Success
            CoreSelectorDialog(
                compatibleCores = state.compatibleCores,
                currentCore = state.currentDefaultCorePath,
                onDismiss = { showCoreDialog = false },
                onCoreSelected = { corePath, _ -> 
                    viewModel.setDefaultCore(context, corePath)
                    showCoreDialog = false
                },
                onInstallCoreClick = {
                    showCoreDialog = false
                    onCoresClick(systemName)
                },
                showApplyToPlaylist = false // Already implied in Library
            )
        }
    }
}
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
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { viewModel.search(it) },
                        placeholder = { Text("Rechercher...") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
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

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Global Search Toggle
                        Surface(
                            onClick = { viewModel.toggleGlobalSearch() },
                            shape = RoundedCornerShape(8.dp),
                            color = if (state.globalSearchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                            border = if (!state.globalSearchEnabled) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (state.globalSearchEnabled) Icons.Default.Public else Icons.Default.Home,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (state.globalSearchEnabled) "Global" else "Local",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Genre Filter
                        var genreExpanded by remember { mutableStateOf(false) }
                        Box {
                            FilterChip(
                                selected = state.selectedGenre.isNotEmpty(),
                                onClick = { genreExpanded = true },
                                label = { Text(state.selectedGenre.ifEmpty { "Genre" }) },
                                leadingIcon = { Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            DropdownMenu(expanded = genreExpanded, onDismissRequest = { genreExpanded = false }) {
                                DropdownMenuItem(text = { Text("Tous les genres") }, onClick = { viewModel.filterByGenre(""); genreExpanded = false })
                                state.availableGenres.sorted().forEach { genre ->
                                    DropdownMenuItem(text = { Text(genre) }, onClick = { viewModel.filterByGenre(genre); genreExpanded = false })
                                }
                            }
                        }

                        // Year Filter
                        var yearExpanded by remember { mutableStateOf(false) }
                        Box {
                            FilterChip(
                                selected = state.selectedYear.isNotEmpty(),
                                onClick = { yearExpanded = true },
                                label = { Text(state.selectedYear.ifEmpty { "Année" }) },
                                leadingIcon = { Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            DropdownMenu(expanded = yearExpanded, onDismissRequest = { yearExpanded = false }) {
                                DropdownMenuItem(text = { Text("Toutes les années") }, onClick = { viewModel.filterByYear(""); yearExpanded = false })
                                state.availableYears.sortedDescending().forEach { year ->
                                    DropdownMenuItem(text = { Text(year) }, onClick = { viewModel.filterByYear(year); yearExpanded = false })
                                }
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
    }
}

@Composable
fun CategoryExplorer(state: LibraryUiState.Success, viewModel: LibraryViewModel) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            CategoryRow("PAR GENRE", state.availableGenres.sorted(), state.selectedGenre) { viewModel.filterByGenre(it) }
            Spacer(Modifier.height(12.dp))
            CategoryRow("PAR ÉPOQUE", state.availableYears.sortedDescending(), state.selectedYear) { viewModel.filterByYear(it) }
            Spacer(Modifier.height(12.dp))
            CategoryRow("PAR JOUEURS", state.availablePlayers.sorted(), state.selectedPlayerCount) { viewModel.filterByPlayers(it) }
        }
    }
}

@Composable
fun CategoryRow(title: String, items: List<String>, selectedItem: String, onItemSelected: (String) -> Unit) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            color = MaterialTheme.colorScheme.primary
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items) { item ->
                val isSelected = item == selectedItem
                Card(
                    onClick = { onItemSelected(item) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                    ),
                    border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .width(140.dp)
                        .height(80.dp),
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = if (isSelected) 8.dp else 2.dp
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.ifEmpty { "N/A" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryGameCard(
    game: GameItem,
    showSystemBadge: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.width(160.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(Color.Black)
            ) {
                AsyncImage(
                    model = game.imagePath,
                    contentDescription = game.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    placeholder = painterResource(id = R.drawable.ic_gamepad_24),
                    error = painterResource(id = R.drawable.ic_gamepad_24)
                )

                if (showSystemBadge) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = game.system.uppercase(),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
                
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_play_arrow_24),
                        contentDescription = "Play",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.heightIn(min = 40.dp)
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (game.genre.isNotEmpty()) game.genre else "Inconnu",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    
                    if (game.released.isNotEmpty()) {
                        Text(
                            text = game.released,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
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
