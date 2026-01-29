package com.retroplayarch.browser.retroplay.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ui.components.CoreSelectorDialog
import com.retroplayarch.browser.retroplay.ui.components.MetadataBadge
import com.retroplayarch.browser.retroplay.ui.components.SaveStateCard
import com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailsScreen(
    game: GameItem,
    viewModel: GameDetailsViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    onLaunchGame: (GameItem, String?) -> Unit = { _, _ -> },
    onInstallCoreClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var isQuickLoadExpanded by remember { mutableStateOf(false) }
    var showCoreDialog by remember { mutableStateOf(false) }

    LaunchedEffect(game) {
        viewModel.initialize(context, game)
    }

    val theme = uiState.dynamicTheme
    
    // Clear selection on back navigation (System Back)
    BackHandler {
        onBackClick()
    }

    RetroPlayTheme(dynamicColorScheme = theme) {
        val primaryColor = MaterialTheme.colorScheme.primary
        val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

        Scaffold(
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp // Added for premium feel
                ) {
                    Box(
                        modifier = Modifier
                            .padding(16.dp)
                            .navigationBarsPadding()
                    ) {
                        // Play Button (Full Width)
                        Button(
                            onClick = { 
                                val finalCorePath = if (uiState.selectedCorePath.isNotEmpty()) uiState.selectedCorePath else game.corePath
                                onLaunchGame(game.copy(corePath = finalCorePath, coreName = uiState.selectedCoreName), null) 
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .graphicsLayer {
                                    shadowElevation = 12f
                                    spotShadowColor = primaryColor
                                    ambientShadowColor = primaryColor
                                },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryColor,
                                contentColor = onPrimaryColor
                            ),
                            shape = RoundedCornerShape(16.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("PLAY", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        )
 { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Parallax Header
                item {
                    Box(modifier = Modifier.height(300.dp)) {
                        AsyncImage(
                            model = game.screenshotPath,
                            contentDescription = "Game Screenshot",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            error = painterResource(id = R.drawable.ic_image_24)
                        )
                        // Gradient Overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, MaterialTheme.colorScheme.background)
                                    )
                                )
                        )

                        // Missing Media Helper
                        if (game.imagePath.isEmpty()) {
                            Button(
                                onClick = { viewModel.downloadThumbnails(context) },
                                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("TÉLÉCHARGER MÉDIAS")
                            }
                        }

                        // Back & Favorite Buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .statusBarsPadding(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SmallFloatingActionButton(
                                onClick = onBackClick,
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                contentColor = Color.White
                            ) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                            }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SmallFloatingActionButton(
                                        onClick = { viewModel.toggleFavorite(context) },
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                        contentColor = if (uiState.isFavorite) Color.Red else Color.White
                                    ) {
                                        Icon(
                                            if (uiState.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = "Favorite"
                                        )
                                    }

                                    var showSettingsMenu by remember { mutableStateOf(false) }
                                    var showOverlayDialog by remember { mutableStateOf(false) }

                                    if (showOverlayDialog) {
                                        com.retroplayarch.browser.retroplay.ui.screen.OverlaySelectorDialog(onDismiss = { showOverlayDialog = false })
                                    }

                                    Box {
                                        SmallFloatingActionButton(
                                            onClick = { showSettingsMenu = true },
                                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                            contentColor = Color.White
                                        ) {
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
                        }
                    }
                }

                // Info Card
                @OptIn(ExperimentalLayoutApi::class)
                item {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = game.title,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = primaryColor,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Standard Badges (Genre, Players, Year)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MetadataBadge(text = game.genre, color = primaryColor)
                            MetadataBadge(text = game.players, color = primaryColor)
                            MetadataBadge(text = game.released, color = primaryColor)
                        }
                    }
                }

                // Boxart & Description
                item {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            modifier = Modifier
                                .width(120.dp)
                                .wrapContentHeight(), // Restored: Natural Aspect Ratio
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, primaryColor.copy(alpha = 0.5f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            AsyncImage(
                                model = game.imagePath,
                                contentDescription = "Boxart",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.FillWidth, // Restored: No Crop
                                error = painterResource(id = R.drawable.ic_gamepad_24)
                            )
                        }
                        Text(
                            text = game.description.ifEmpty { "No data available." },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                lineHeight = 20.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Unified Technical Metadata Section (Badges)
                @OptIn(ExperimentalLayoutApi::class)
                item {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth()
                    ) {
                        val manufacturer = game.system.split(" - ").firstOrNull() ?: "Unknown"
                        
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Manufacturer Badge
                            MetadataBadge(
                                text = manufacturer,
                                color = primaryColor
                            )
                            
                            // Developer Badge
                            if (game.developer.isNotEmpty()) {
                                MetadataBadge(
                                    text = "Dev: ${game.developer}",
                                    color = primaryColor
                                )
                            }
                            
                            // Publisher Badge
                            if (game.publisher.isNotEmpty()) {
                                MetadataBadge(
                                    text = "Pub: ${game.publisher}",
                                    color = primaryColor
                                )
                            }
                            
                            // INTERACTIVE CORE BADGE (Enlarged with Chevron)
                            Surface(
                                onClick = { showCoreDialog = true },
                                color = primaryColor.copy(alpha = 0.1f),
                                contentColor = primaryColor,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.6f)),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "CORE: ${uiState.selectedCoreName.ifEmpty { "DEFAULT" }}".uppercase(),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 1.sp
                                        )
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
                if (uiState.saveStates.isNotEmpty()) {
                    item {
                        Surface(
                            onClick = { isQuickLoadExpanded = !isQuickLoadExpanded },
                            modifier = Modifier
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = primaryColor.copy(alpha = 0.05f)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "💾 Quick Load",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                        ),
                                        color = primaryColor
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Badge(containerColor = primaryColor, contentColor = onPrimaryColor) {
                                        Text(uiState.saveStates.size.toString())
                                    }
                                }
                                Icon(
                                    imageVector = if (isQuickLoadExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = primaryColor
                                )
                            }
                        }
                    }

                    if (isQuickLoadExpanded) {
                        items(uiState.saveStates) { state ->
                            SaveStateCard(
                                saveState = state,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                                onClick = { onLaunchGame(game, state.path) }
                            )
                        }
                    }
                }

                // Quick Actions (Gallery, Cheats & Save Management)
                item {
                    var showGallery by remember { mutableStateOf(false) }
                    var showCheatDialog by remember { mutableStateOf(false) }
                    var showSaveDialog by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Gallery Button
                        OutlinedButton(
                            onClick = { showGallery = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, primaryColor.copy(alpha = 0.5f))
                        ) {
                            Text("🖼️ GALLERY", color = primaryColor, style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = { showCheatDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, primaryColor.copy(alpha = 0.5f))
                        ) {
                            Text("🛡️ CHEATS", color = primaryColor, style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = { showSaveDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, primaryColor.copy(alpha = 0.5f))
                        ) {
                            Text("📂 SAVES", color = primaryColor, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (showGallery) {
                        GalleryDialog(
                            screenshots = (listOf(game.screenshotPath) + game.screenshotCandidates).filter { it.isNotEmpty() }.distinct(),
                            onDismiss = { showGallery = false }
                        )
                    }

                    if (showCheatDialog) {
                        CheatDialog(
                            systemName = game.system,
                            gameName = game.title,
                            gamePath = game.path,
                            onDismiss = { showCheatDialog = false }
                        )
                    }

                    if (showSaveDialog) {
                        SaveBrowserDialog(
                            gamePath = game.path,
                            gameTitle = game.title,
                            coreFileName = uiState.selectedCoreName,
                            onDismiss = { showSaveDialog = false }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(100.dp)) }
            }
        }
    }

        if (showCoreDialog) {
            CoreSelectorDialog(
                compatibleCores = uiState.compatibleCores,
                currentCore = uiState.selectedCorePath,
                onDismiss = { showCoreDialog = false },
                onCoreSelected = { corePath, applyToPlaylist ->
                    viewModel.setCore(context, corePath, applyToPlaylist)
                    showCoreDialog = false
                },
                onInstallCoreClick = {
                    showCoreDialog = false
                    onInstallCoreClick()
                },
                showApplyToPlaylist = true
            )
        }
    }
