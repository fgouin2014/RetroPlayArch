package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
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
    
    // Granular Selection
    var downloadBoxarts by remember { mutableStateOf(true) }
    var downloadScreenshots by remember { mutableStateOf(true) }
    var downloadTitles by remember { mutableStateOf(false) }
    var manufacturerExpanded by remember { mutableStateOf(false) }
    var selectedPlaylists by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Initialize selectedPlaylists when playlists are loaded
    LaunchedEffect(uiState.playlists) {
        if (selectedPlaylists.isEmpty() && uiState.playlists.isNotEmpty()) {
            selectedPlaylists = uiState.playlists.map { it.name }.toSet()
        }
    }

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
                        title = "Bases de données (En Ligne)",
                        description = "Télécharger les officiels (Sans metadata custom)",
                        iconRes = R.drawable.ic_cloud_download_24,
                        onClick = { viewModel.downloadDatabases() }
                    )
                }

                item {
                    UpdaterCard(
                        title = "Bases de données (Locales)",
                        description = "Installer vos RDBs compilés (MaxUsers, etc.)",
                        iconRes = R.drawable.ic_save_24,
                        onClick = { viewModel.installBundledDatabases() }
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

    // --- Multi-Select Playlist & Media Dialog ---
    if (showThumbnailDialog) {
        AlertDialog(
            onDismissRequest = { showThumbnailDialog = false },
            title = { Text("Mise à jour des Miniatures") },
            text = {
                if (uiState.isLoadingPlaylists) {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (uiState.playlists.isEmpty()) {
                    Text("Aucune playlist trouvée. Scannez vos jeux d'abord.")
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        // 1. Surgical Selection (Phase 96/98)
                        Text("Options Chirurgicales", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Checkbox(checked = uiState.skipExisting, onCheckedChange = { viewModel.setSkipExisting(it) })
                            Text(
                                "Uniquement les manquants", 
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Divider(Modifier.padding(vertical = 4.dp))

                        // 2. Media Types
                        Text("Types de Médias", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(checked = downloadBoxarts, onCheckedChange = { downloadBoxarts = it })
                            Text("Boxarts", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(4.dp))
                            Checkbox(checked = downloadScreenshots, onCheckedChange = { downloadScreenshots = it })
                            Text("Snaps", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(4.dp))
                            Checkbox(checked = downloadTitles, onCheckedChange = { downloadTitles = it })
                            Text("Titres", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }

                        // 3. Arcade Section (Phase 98)
                        if (uiState.arcadePlaylists.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Arcades", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                TextButton(onClick = {
                                    val arcadeNames = uiState.arcadePlaylists.map { it.name }.toSet()
                                    selectedPlaylists = if (arcadeNames.all { selectedPlaylists.contains(it) }) {
                                        selectedPlaylists - arcadeNames
                                    } else {
                                        selectedPlaylists + arcadeNames
                                    }
                                }) {
                                    val arcadeNames = uiState.arcadePlaylists.map { it.name }.toSet()
                                    Text(if (arcadeNames.all { selectedPlaylists.contains(it) }) "Aucun" else "Tous", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            uiState.arcadePlaylists.forEach { playlist ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        selectedPlaylists = if (selectedPlaylists.contains(playlist.name)) selectedPlaylists - playlist.name else selectedPlaylists + playlist.name
                                    }
                                ) {
                                    Checkbox(
                                        checked = selectedPlaylists.contains(playlist.name),
                                        onCheckedChange = { isChecked ->
                                            selectedPlaylists = if (isChecked) selectedPlaylists + playlist.name else selectedPlaylists - playlist.name
                                        }
                                    )
                                    Text(playlist.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                            }

                            // Hardware Filter (Moved here for better context)
                            val hasArcadeSelected = uiState.arcadePlaylists.any { selectedPlaylists.contains(it.name) }
                            if (hasArcadeSelected) {
                                Column(modifier = Modifier.padding(start = 32.dp, top = 4.dp, bottom = 8.dp)) {
                                    Text("Filtrer par Hardware", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    Box(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().clickable { manufacturerExpanded = true },
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = uiState.selectedManufacturer ?: "Tous les Manufacturers",
                                                modifier = Modifier.padding(8.dp),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = manufacturerExpanded,
                                            onDismissRequest = { manufacturerExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Tous les Manufacturers") },
                                                onClick = {
                                                    viewModel.setSelectedManufacturer(null)
                                                    manufacturerExpanded = false
                                                }
                                            )
                                            uiState.availableManufacturers.forEach { manufacturer ->
                                                DropdownMenuItem(
                                                    text = { Text(manufacturer) },
                                                    onClick = {
                                                        viewModel.setSelectedManufacturer(manufacturer)
                                                        manufacturerExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Console Section (Phase 98)
                        if (uiState.consolePlaylists.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Consoles", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                TextButton(onClick = {
                                    val consoleNames = uiState.consolePlaylists.map { it.name }.toSet()
                                    selectedPlaylists = if (consoleNames.all { selectedPlaylists.contains(it) }) {
                                        selectedPlaylists - consoleNames
                                    } else {
                                        selectedPlaylists + consoleNames
                                    }
                                }) {
                                    val consoleNames = uiState.consolePlaylists.map { it.name }.toSet()
                                    Text(if (consoleNames.all { selectedPlaylists.contains(it) }) "Aucun" else "Tous", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            uiState.consolePlaylists.forEach { playlist ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        selectedPlaylists = if (selectedPlaylists.contains(playlist.name)) selectedPlaylists - playlist.name else selectedPlaylists + playlist.name
                                    }
                                ) {
                                    Checkbox(
                                        checked = selectedPlaylists.contains(playlist.name),
                                        onCheckedChange = { isChecked ->
                                            selectedPlaylists = if (isChecked) selectedPlaylists + playlist.name else selectedPlaylists - playlist.name
                                        }
                                    )
                                    Text(playlist.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        
                        // Final spacing to prevent cut-off at the bottom of the scrollable area
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedPlaylists.isNotEmpty() && (downloadBoxarts || downloadScreenshots || downloadTitles),
                    onClick = {
                        val types = mutableSetOf<ThumbnailType>()
                        if (downloadBoxarts) types.add(ThumbnailType.BOXART)
                        if (downloadScreenshots) types.add(ThumbnailType.SCREENSHOT)
                        if (downloadTitles) types.add(ThumbnailType.TITLE)
                        
                        val targetPlaylists = uiState.playlists.filter { selectedPlaylists.contains(it.name) }
                        viewModel.startThumbnailDownload(targetPlaylists, types)
                        showThumbnailDialog = false
                    }
                ) { Text("Démarrer") }
            },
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

    // --- Error Dialog ---
    if (uiState.error != null) {
        AlertDialog(
            onDismissRequest = { viewModel.clearResult() },
            title = { Text("Erreur") },
            text = { Text(uiState.error!!) },
            confirmButton = {
                Button(onClick = { viewModel.clearResult() }) { Text("OK") }
            },
            icon = { Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
        )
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
