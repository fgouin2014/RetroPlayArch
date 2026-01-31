package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.PlaylistManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineUpdaterScreen(
    viewModel: OnlineUpdaterViewModel = viewModel(),
    onBackClick: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var showThumbnailDialog by remember { mutableStateOf(false) }
    var showResultDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.lastResult) {
        if (uiState.lastResult != null) {
            showResultDialog = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mise à Jour en Ligne", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    UpdaterCard(
                        title = "Liste des Cœurs",
                        description = "Récupérer l'index le plus récent du buildbot",
                        iconRes = R.drawable.ic_cloud_download_24,
                        onClick = { viewModel.updateCoreList() }
                    )
                }
                
                item { Divider(modifier = Modifier.padding(vertical = 8.dp)) }

                item {
                    UpdaterCard(
                        title = "Fichiers Info des Cœurs",
                        description = "Mettre à jour les métadonnées Libretro",
                        iconRes = R.drawable.ic_info_24,
                        onClick = { viewModel.downloadInfoFiles() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Bases de données",
                        description = "Fichiers RDB pour le scan des jeux",
                        iconRes = R.drawable.ic_cloud_download_24,
                        onClick = { viewModel.downloadDatabases() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Miniatures (Thumbnails)",
                        description = "Télécharger les jaquettes et captures d'écran",
                        iconRes = R.drawable.ic_image_24,
                        onClick = { 
                            viewModel.loadPlaylistsForThumbnails()
                            showThumbnailDialog = true 
                        }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Assets",
                        description = "Icônes et polices de l'interface",
                        iconRes = R.drawable.ic_palette_24,
                        onClick = { viewModel.downloadAssets() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Cheats",
                        description = "Télécharger la base de codes de triche",
                        iconRes = R.drawable.ic_build_24,
                        onClick = { viewModel.downloadCheats() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Overlays",
                        description = "Surveils d'écran et cadres",
                        iconRes = R.drawable.ic_gallery,
                        onClick = { viewModel.downloadOverlays() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Shaders (GLSL)",
                        description = "Filtres vidéo pour OpenGL",
                        iconRes = R.drawable.ic_movie_24,
                        onClick = { viewModel.downloadShaders() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Shaders (Slang)",
                        description = "Filtres vidéo modernes (Vulkan/Vulkan)",
                        iconRes = R.drawable.ic_movie_24,
                        onClick = { viewModel.downloadSlangShaders() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Filtres Audio",
                        description = "Améliorations sonores",
                        iconRes = R.drawable.ic_volume_up_24,
                        onClick = { viewModel.downloadAudioFilters() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Filtres Vidéo",
                        description = "Améliorations visuelles CPU",
                        iconRes = R.drawable.ic_movie_24,
                        onClick = { viewModel.downloadVideoFilters() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Configuration Manettes",
                        description = "Profils Autoconfig Libretro",
                        iconRes = R.drawable.ic_gamepad_24,
                        onClick = { viewModel.downloadAutoconfig() }
                    )
                }
            }

            // --- Loading Overlay ---
            if (uiState.isBusy) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.padding(32.dp).fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(uiState.activeTask ?: "Mise à jour...", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Spacer(modifier = Modifier.height(16.dp))
                                LinearProgressIndicator(
                                    progress = uiState.progress / 100f,
                                    modifier = Modifier.fillMaxWidth().height(8.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(uiState.statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Playlist Selection Dialog for Thumbnails ---
    if (showThumbnailDialog) {
        AlertDialog(
            onDismissRequest = { showThumbnailDialog = false },
            title = { Text("Télécharger les Miniatures") },
            text = {
                if (uiState.isLoadingPlaylists) {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (uiState.playlists.isEmpty()) {
                    Text("Aucune playlist trouvée. Scannez vos jeux d'abord.")
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = uiState.skipExisting,
                                onCheckedChange = { viewModel.setSkipExisting(it) }
                            )
                            Text(
                                "Ignorer les miniatures existantes",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }

                        Divider(modifier = Modifier.padding(bottom = 8.dp))
                        
                        DropdownMenuItem(
                            text = { Text("Toutes les Playlists") },
                            onClick = {
                                viewModel.startThumbnailDownload(uiState.playlists)
                                showThumbnailDialog = false
                            }
                        )
                        uiState.playlists.forEach { playlist ->
                            DropdownMenuItem(
                                text = { Text(playlist.name) },
                                onClick = {
                                    viewModel.startThumbnailDownload(listOf(playlist))
                                    showThumbnailDialog = false
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showThumbnailDialog = false }) { Text("Annuler") }
            }
        )
    }

    // --- Result Dialog ---
    if (showResultDialog && uiState.lastResult != null) {
        val result = uiState.lastResult!!
        AlertDialog(
            onDismissRequest = { 
                showResultDialog = false
                viewModel.clearResult()
            },
            title = { Text(result.title) },
            text = {
                Column {
                    Text(result.message)
                    if (result.details != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .height(200.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            LazyColumn {
                                items(result.details.size) { index ->
                                    Text(result.details[index], style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { 
                    showResultDialog = false
                    viewModel.clearResult()
                }) { Text("OK") }
            }
        )
    }

    // --- Error Toast / Snackbar ---
    uiState.error?.let { err ->
        LaunchedEffect(err) {
            // In a real app we'd use SnackbarHostState, but for brevity:
            // Toast.makeText(...) could be used or a simple error dialog
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdaterCard(
    title: String,
    description: String,
    iconRes: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
