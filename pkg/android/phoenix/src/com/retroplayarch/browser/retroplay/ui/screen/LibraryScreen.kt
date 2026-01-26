package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    systemName: String,
    viewModel: LibraryViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    onSystemSelected: (String) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onGameClick: (GameItem) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var isSearchExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(systemName) {
        viewModel.loadPlaylist(context, systemName)
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        if (isSearchExpanded && uiState is LibraryUiState.Success) {
                            val state = uiState as LibraryUiState.Success
                            TextField(
                                value = state.searchQuery,
                                onValueChange = { 
                                    viewModel.search(it)
                                },
                                placeholder = { Text("Rechercher dans $systemName...") },
                                modifier = Modifier.fillMaxWidth(),
                                colors = TextFieldDefaults.textFieldColors(
                                    containerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                singleLine = true
                            )
                        } else {
                            // --- NEW: Console Switcher with Logo-First logic ---
                            if (uiState is LibraryUiState.Success) {
                                val state = uiState as LibraryUiState.Success
                                var expanded by remember { mutableStateOf(false) }
                                val currentSystem = state.availableSystems.find { it.name == systemName }
                                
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
                                            Text(systemName, fontWeight = FontWeight.Bold)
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
                                Text(systemName, fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Retour")
                        }
                    },
                    actions = {
                        // Alphabet Toggle
                        if (uiState is LibraryUiState.Success) {
                            val state = uiState as LibraryUiState.Success
                            IconButton(onClick = { viewModel.toggleAlphabet() }) {
                                Icon(
                                    imageVector = Icons.Default.Info, 
                                    contentDescription = "Index Alphabetique",
                                    tint = if (state.alphabetOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        var showOverlayDialog by remember { mutableStateOf(false) }
                        var showSettingsMenu by remember { mutableStateOf(false) }

                        if (showOverlayDialog) {
                            OverlaySelectorDialog(onDismiss = { showOverlayDialog = false })
                        }

                        // Search
                        IconButton(onClick = { 
                            isSearchExpanded = !isSearchExpanded 
                            if (!isSearchExpanded) {
                                viewModel.search("")
                            }
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Rechercher")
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

                // Retractable Alphabet Banner
                if (uiState is LibraryUiState.Success) {
                    val state = uiState as LibraryUiState.Success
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
        }
    ) { padding ->
        when (val state = uiState) {
            is LibraryUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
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
                                onClick = { 
                                    viewModel.search("") // Clear search on game selection
                                    isSearchExpanded = false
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
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        maxItemsInEachRow = 13 // Roughly half the alphabet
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

@Composable
fun PaginationFooter(
    currentPage: Int,
    totalPages: Int,
    onPageSelected: (Int) -> Unit
) {
    Surface(
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .navigationBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { onPageSelected(currentPage - 1) },
                enabled = currentPage > 0
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Précédent")
            }

            Text(
                text = "Page ${currentPage + 1} / ${maxOf(1, totalPages)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = { onPageSelected(currentPage + 1) },
                enabled = currentPage < totalPages - 1
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowBack, 
                    contentDescription = "Suivant",
                    modifier = Modifier.graphicsLayer(scaleX = -1f)
                )
            }
        }
    }
}

@Composable
fun LibraryGameCard(
    game: GameItem,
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (game.players.isNotEmpty()) {
                        Text(
                            text = "👥 ${game.players}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    
                    if (game.released.isNotEmpty()) {
                        val year = game.released.take(4)
                        Text(
                            text = "📅 $year",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (game.genre.isNotEmpty()) {
                    Text(
                        text = "🏷️ ${game.genre}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
