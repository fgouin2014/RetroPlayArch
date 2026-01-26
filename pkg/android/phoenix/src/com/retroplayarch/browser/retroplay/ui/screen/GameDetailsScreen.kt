package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
    
    RetroPlayTheme(dynamicColorScheme = theme) {
        val primaryColor = MaterialTheme.colorScheme.primary
        val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

        Scaffold(
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .padding(16.dp)
                            .navigationBarsPadding(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { 
                                val finalCorePath = if (uiState.selectedCorePath.isNotEmpty()) uiState.selectedCorePath else game.corePath
                                onLaunchGame(game.copy(corePath = finalCorePath, coreName = uiState.selectedCoreName), null) 
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryColor,
                                contentColor = onPrimaryColor
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("PLAY", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        ) { padding ->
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

                        Row(
                            modifier = Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MetadataBadge(game.genre, primaryColor)
                            MetadataBadge(game.players, primaryColor)
                            MetadataBadge(game.released, primaryColor)
                        }
                    }
                }

                // Boxart & Description
                item {
                    Row(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            modifier = Modifier
                                .width(120.dp)
                                .height(180.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, primaryColor)
                        ) {
                            AsyncImage(
                                model = game.imagePath,
                                contentDescription = "Boxart",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }

                        Text(
                            text = game.description.ifEmpty { "No data available." },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Core Selector Badge (Repositioned)
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                        Surface(
                            onClick = { showCoreDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = primaryColor.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, primaryColor),
                            modifier = Modifier.align(Alignment.CenterStart)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = uiState.selectedCoreName.removeSuffix("_libretro_android.so").removeSuffix(".so"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = primaryColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Quick Load / Save States section (Expandable)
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

                // Quick Actions (Cheats & Save Management)
                item {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                    var showCheatDialog by remember { mutableStateOf(false) }

                    OutlinedButton(
                        onClick = { showCheatDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f))
                    ) {
                        Text("🛡️ CHEATS", color = primaryColor, style = MaterialTheme.typography.labelLarge)
                    }

                    if (showCheatDialog) {
                        CheatDialog(
                            systemName = game.system,
                            gameName = game.title,
                            gamePath = game.path,
                            onDismiss = { showCheatDialog = false }
                        )
                    }

                    var showSaveDialog by remember { mutableStateOf(false) }

                    OutlinedButton(
                        onClick = { showSaveDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f))
                    ) {
                        Text("📂 SAVES", color = primaryColor, style = MaterialTheme.typography.labelLarge)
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
            }

                item { Spacer(modifier = Modifier.height(100.dp)) }
            }
        }
    }

    if (showCoreDialog) {
        CoreSelectorDialog(
            cores = uiState.compatibleCores,
            onCoreSelected = { corePath, persistent, applyToPlaylist -> 
                if (persistent) {
                    viewModel.setCore(context, corePath, applyToPlaylist)
                } else {
                    viewModel.applyCore(context, corePath)
                }
                showCoreDialog = false
            },
            onInstallCoreClick = {
                showCoreDialog = false
                onInstallCoreClick()
            },
            onDismiss = { showCoreDialog = false }
        )
    }
}

@Composable
fun CoreSelectorDialog(
    cores: List<String>,
    onCoreSelected: (String, Boolean, Boolean) -> Unit,
    onInstallCoreClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedCoreId by remember { mutableStateOf<String?>(null) }
    var applyToPlaylist by remember { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { 
            Text(
                "SÉLECTION DU CORE", 
                fontWeight = FontWeight.Bold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = primaryColor
            ) 
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (cores.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Info, 
                            contentDescription = null, 
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Aucun cœur installé trouvé pour ce système.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { 
                                // Direct Link to Core Manager
                                val intent = android.content.Intent(context, com.retroplayarch.browser.retroplay.CoreManagerActivity::class.java)
                                context.startActivity(intent)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                        ) {
                            Text("TÉLÉCHARGER DES CŒURS")
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        items(cores) { coreId ->
                            val displayName = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(coreId)
                            val isSelected = coreId == selectedCoreId
                            
                            Surface(
                                onClick = { selectedCoreId = coreId },
                                color = if (isSelected) primaryColor else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                ListItem(
                                    headlineContent = { 
                                        Text(
                                            displayName, 
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) onPrimaryColor else MaterialTheme.colorScheme.onSurface
                                        ) 
                                    },
                                    supportingContent = { 
                                        Text(
                                            coreId,
                                            fontSize = 12.sp,
                                            color = if (isSelected) onPrimaryColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        ) 
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // --- NEW: Install Core Button in the list ---
                    OutlinedButton(
                        onClick = onInstallCoreClick,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryColor),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("INSTALLER UN CŒUR", style = MaterialTheme.typography.labelLarge)
                    }

                    HorizontalDivider(color = primaryColor.copy(alpha = 0.2f))
                    Spacer(modifier = Modifier.height(16.dp))

                    // --- NEW: Custom Integrated Footer ---
                    Surface(
                        color = primaryColor.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            // Integrated Checkbox
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { applyToPlaylist = !applyToPlaylist }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = applyToPlaylist,
                                    onCheckedChange = { applyToPlaylist = it },
                                    colors = CheckboxDefaults.colors(checkedColor = primaryColor)
                                )
                                Text(
                                    "Appliquer à toute la playlist",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = primaryColor,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )
                            }
                            
                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                                ) {
                                    Text("ANNULER", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Button(
                                    onClick = { 
                                        selectedCoreId?.let { id ->
                                            val path = "${com.retroplayarch.browser.retroplay.CoreDownloader.getCoresPath(context)}/${id}_libretro_android.so"
                                            onCoreSelected(path, applyToPlaylist, applyToPlaylist) 
                                        }
                                    },
                                    enabled = selectedCoreId != null,
                                    modifier = Modifier.weight(1.5f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                                ) {
                                    Text("VALIDER", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}

@Composable
fun MetadataBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.2f),
        contentColor = color,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
        )
    }
}
