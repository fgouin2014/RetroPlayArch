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
                    shadowElevation = 8.dp 
                ) {
                    Box(
                        modifier = Modifier
                            .padding(16.dp)
                            .navigationBarsPadding()
                    ) {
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
            // Viewer State
            var showMediaViewer by remember { mutableStateOf(false) }
            var initialViewerIndex by remember { mutableStateOf(0) }
            
            // Build Image List for Viewer
            val viewerImages = remember(game) {
                val list = mutableListOf<String>()
                if (game.imagePath.isNotEmpty()) list.add(game.imagePath) // Boxart
                if (game.screenshotPath.isNotEmpty()) list.add(game.screenshotPath) // Screenshot
                list.addAll(game.screenshotCandidates.filter { it.isNotEmpty() && it != game.screenshotPath })
                list
            }

            if (showMediaViewer && viewerImages.isNotEmpty()) {
                com.retroplayarch.browser.retroplay.ui.components.MediaViewer(
                    images = viewerImages,
                    initialIndex = initialViewerIndex,
                    onDismiss = { showMediaViewer = false }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                // Parallax Header (Clickable -> Opens Viewer at Screenshot index)
                item {
                    Box(modifier = Modifier.height(300.dp)) {
                        AsyncImage(
                            model = game.screenshotPath,
                            contentDescription = "Game Screenshot",
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable {
                                    val idx = viewerImages.indexOf(game.screenshotPath)
                                    if (idx >= 0) {
                                        initialViewerIndex = idx
                                        showMediaViewer = true
                                    }
                                },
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

                // 1. HEADER CARD (Title & Badges)
                item {
                    ElevatedCard(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(top = 0.dp) // Pull up slightly over gradient? No, keep clean.
                            .fillMaxWidth(),
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = game.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetadataBadge(text = game.genre, color = primaryColor)
                                MetadataBadge(text = game.players, color = primaryColor)
                                MetadataBadge(text = game.released, color = primaryColor)
                            }
                        }
                    }
                }

                // 2. MEDIA CARD (Boxart Left | Desc Right)
                item {
                    OutlinedCard(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .height(IntrinsicSize.Min), // Match height
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Boxart (Clickable -> Viewer)
                            Card(
                                modifier = Modifier
                                    .width(100.dp)
                                    .aspectRatio(0.7f) // Standard Box Art aspect
                                    .clickable {
                                        val idx = viewerImages.indexOf(game.imagePath)
                                        if (idx >= 0) {
                                            initialViewerIndex = idx
                                            showMediaViewer = true
                                        }
                                    },
                                shape = RoundedCornerShape(8.dp),
                                elevation = CardDefaults.cardElevation(4.dp)
                            ) {
                                AsyncImage(
                                    model = game.imagePath,
                                    contentDescription = "Boxart",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds,
                                    error = painterResource(id = R.drawable.ic_gamepad_24)
                                )
                            }
                            
                            // Description
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SYNOPSIS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = game.description.ifEmpty { "No description available." },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        lineHeight = 16.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 8, // Limit height
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 3. TECH CARD (Core & Dev)
                item {
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Developer / Publisher Row
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${game.developer} / ${game.publisher}".replace(" / ", " • "),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            
                            Divider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            
                            // Core Selector (Clickable Row)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showCoreDialog = true }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("EMULATION CORE", style = MaterialTheme.typography.labelSmall, color = primaryColor)
                                        Text(
                                            text = uiState.selectedCoreName.ifEmpty { "DEFAULT (Auto)" },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = primaryColor)
                            }
                        }
                    }
                }
                
                // 4. SAVE STATES (Accordion style, but cleaner)
                if (uiState.saveStates.isNotEmpty()) {
                    item {
                        ElevatedCard(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                             colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                             Column {
                                 // Header (Toggle)
                                 Row(
                                     modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { isQuickLoadExpanded = !isQuickLoadExpanded }
                                        .padding(16.dp),
                                     verticalAlignment = Alignment.CenterVertically,
                                     horizontalArrangement = Arrangement.SpaceBetween
                                 ) {
                                     Row(verticalAlignment = Alignment.CenterVertically) {
                                         Icon(Icons.Default.Save, contentDescription = null, tint = primaryColor)
                                         Spacer(Modifier.width(8.dp))
                                         Text("QUICK LOAD", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                         Spacer(Modifier.width(8.dp))
                                         Badge(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                            Text(uiState.saveStates.size.toString())
                                         }
                                     }
                                     Icon(
                                         imageVector = if (isQuickLoadExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                         contentDescription = null
                                     )
                                 }
                                 
                                 // Content
                                 if (isQuickLoadExpanded) {
                                     Divider()
                                     Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                         uiState.saveStates.forEach { state ->
                                             SaveStateCard(
                                                 saveState = state,
                                                 modifier = Modifier.padding(vertical = 4.dp),
                                                 onClick = { onLaunchGame(game, state.path) }
                                             )
                                         }
                                     }
                                 }
                             }
                        }
                    }
                }

                // 5. ACTIONS CARD (Bottom Tools)
                item {
                    var showGallery by remember { mutableStateOf(false) }
                    var showCheatDialog by remember { mutableStateOf(false) }
                    var showSaveDialog by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Gallery
                         FilledTonalButton(
                            onClick = { showGallery = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                                Text("GALLERY", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        
                        // Cheats
                         FilledTonalButton(
                            onClick = { showCheatDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Build, contentDescription = null)
                                Text("CHEATS", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        
                        // Saves
                         FilledTonalButton(
                            onClick = { showSaveDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                                Text("SAVES", style = MaterialTheme.typography.labelSmall)
                            }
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
