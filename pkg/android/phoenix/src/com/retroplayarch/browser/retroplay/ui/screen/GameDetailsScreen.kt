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
    onLaunchGame: (GameItem, String?) -> Unit = { _, _ -> }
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
                            onClick = { onLaunchGame(game, null) },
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

                        // Core Selector Badge
                        Surface(
                            onClick = { showCoreDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = primaryColor.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, primaryColor),
                            modifier = Modifier.padding(top = 16.dp)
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
            onCoreSelected = { corePath -> 
                viewModel.setCore(context, corePath)
                showCoreDialog = false
            },
            onDismiss = { showCoreDialog = false }
        )
    }
}

@Composable
fun CoreSelectorDialog(
    cores: List<String>,
    onCoreSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sélecteur de Cœur", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(cores) { coreId ->
                    val displayName = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(coreId)
                    ListItem(
                        headlineContent = { Text(displayName) },
                        supportingContent = { Text(coreId) },
                        modifier = Modifier.clickable { 
                            onCoreSelected("${com.retroplayarch.browser.retroplay.CoreDownloader.getCoresPath(context)}/${coreId}_libretro_android.so")
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ANNULER") }
        }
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
