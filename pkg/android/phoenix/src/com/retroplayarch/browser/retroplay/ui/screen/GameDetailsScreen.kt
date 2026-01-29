package com.retroplayarch.browser.retroplay.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
        containerColor = MaterialTheme.colorScheme.background,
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
    ) { padding ->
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
            // 1. TOP BAR & TITLE
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .statusBarsPadding()
                ) {
                    // Back & Actions Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.toggleFavorite(context) }) {
                                Icon(
                                    if (uiState.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (uiState.isFavorite) Color.Red else MaterialTheme.colorScheme.onBackground
                                )
                            }
                            
                            var showSettingsMenu by remember { mutableStateOf(false) }
                                    var showOverlayDialog by remember { mutableStateOf(false) }

                                    if (showOverlayDialog) {
                                        com.retroplayarch.browser.retroplay.ui.screen.OverlaySelectorDialog(onDismiss = { showOverlayDialog = false })
                                    }

                                    Box {
                                        IconButton(onClick = { showSettingsMenu = true }) {
                                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onBackground)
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
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // TITLE (Large, Centered/Left)
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Black,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 2. SCREENSHOT (Large Display)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp) // Large visual area
                        .padding(vertical = 8.dp)
                        .clickable {
                                    val idx = viewerImages.indexOf(game.screenshotPath)
                                    if (idx >= 0) {
                                        initialViewerIndex = idx
                                        showMediaViewer = true
                                    }
                        }
                ) {
                   AsyncImage(
                        model = game.screenshotPath,
                        contentDescription = "Gamplay Screenshot",
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black), // Letterbox background
                        contentScale = ContentScale.Fit, // Fit to show full screenshot
                        error = painterResource(id = R.drawable.ic_image_24)
                    )
                    
                     // Missing Media Helper
                        if (game.imagePath.isEmpty()) {
                            Button(
                                onClick = { viewModel.downloadThumbnails(context) },
                                modifier = Modifier.align(Alignment.Center),
                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor.copy(alpha = 0.8f))
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("TÉLÉCHARGER MÉDIAS")
                            }
                        }
                }
            }

            // 3. BADGES BAR (Genre | Players | Date)

            item {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetadataBadge(text = game.genre, color = primaryColor)
                    MetadataBadge(text = game.players, color = primaryColor)
                    MetadataBadge(text = game.released, color = primaryColor)
                }
                Divider(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.5f))
            }

            // 4. MEDIA CARD (Boxart Left | Description Right)
            item {
                 OutlinedCard(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Boxart (Clickable -> Viewer)
                            Card(
                                modifier = Modifier
                                    .width(100.dp)
                                    .aspectRatio(0.7f)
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
                                    color = primaryColor
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = game.description.ifEmpty { "No description available." },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        lineHeight = 16.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 8,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
            }

            // 5. METADATA ROW (Dev / Pub)
            item {
                Row(
                   modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                   horizontalArrangement = Arrangement.Center,
                   verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${game.developer} / ${game.publisher}".replace(" / ", " • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 6. CORE SELECTOR (Separated)
            item {
                 Surface(
                    onClick = { showCoreDialog = true },
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.5f)), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                         Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = primaryColor)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("EMULATION CORE", style = MaterialTheme.typography.labelSmall, color = primaryColor)
                                Text(
                                    text = uiState.selectedCoreName.ifEmpty { "DEFAULT (Auto)" },
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                        Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // 7. QUICK LOAD (Existing)
            if (uiState.saveStates.isNotEmpty()) {
                    item {
                        ElevatedCard(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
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

            // 8. ACTIONS CARD (Buttons)
            item {
                var showGallery by remember { mutableStateOf(false) }
                var showCheatDialog by remember { mutableStateOf(false) }
                var showSaveDialog by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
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
}
