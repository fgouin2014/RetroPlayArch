package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType
import com.retroplayarch.R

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.browser.retroplay.ui.components.SettingsCard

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
                title = { Text(stringResource(R.string.updater_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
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
                    SettingsCard(
                        title = stringResource(R.string.updater_core_list),
                        description = stringResource(R.string.updater_core_list_desc),
                        iconRes = R.drawable.ic_cloud_download_24,
                        onClick = { viewModel.updateCoreList() }
                    )
                }
                
                item { Divider(modifier = Modifier.padding(vertical = 8.dp)) }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_core_info),
                        description = stringResource(R.string.updater_core_info_desc),
                        iconRes = R.drawable.ic_info_24,
                        onClick = { viewModel.downloadInfoFiles() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_databases_online),
                        description = stringResource(R.string.updater_databases_online_desc),
                        iconRes = R.drawable.ic_cloud_download_24,
                        onClick = { viewModel.downloadDatabases() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_databases_local),
                        description = stringResource(R.string.updater_databases_local_desc),
                        iconRes = R.drawable.ic_save_24,
                        onClick = { viewModel.installBundledDatabases() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_thumbnails),
                        description = stringResource(R.string.updater_thumbnails_desc),
                        iconRes = R.drawable.ic_image_24,
                        onClick = { 
                            viewModel.loadPlaylistsForThumbnails()
                            showThumbnailDialog = true 
                        }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_assets),
                        description = stringResource(R.string.updater_assets_desc),
                        iconRes = R.drawable.ic_palette_24,
                        onClick = { viewModel.downloadAssets() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_cheats),
                        description = stringResource(R.string.updater_cheats_desc),
                        iconRes = R.drawable.ic_build_24,
                        onClick = { viewModel.downloadCheats() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_overlays),
                        description = stringResource(R.string.updater_overlays_desc),
                        iconRes = R.drawable.ic_gallery,
                        onClick = { viewModel.downloadOverlays() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_shaders_glsl),
                        description = stringResource(R.string.updater_shaders_glsl_desc),
                        iconRes = R.drawable.ic_movie_24,
                        onClick = { viewModel.downloadShaders() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_shaders_slang),
                        description = stringResource(R.string.updater_shaders_slang_desc),
                        iconRes = R.drawable.ic_movie_24,
                        onClick = { viewModel.downloadSlangShaders() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_audio_filters),
                        description = stringResource(R.string.updater_audio_filters_desc),
                        iconRes = R.drawable.ic_volume_up_24,
                        onClick = { viewModel.downloadAudioFilters() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_video_filters),
                        description = stringResource(R.string.updater_video_filters_desc),
                        iconRes = R.drawable.ic_movie_24,
                        onClick = { viewModel.downloadVideoFilters() }
                    )
                }

                item {
                    SettingsCard(
                        title = stringResource(R.string.updater_autoconfig),
                        description = stringResource(R.string.updater_autoconfig_desc),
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
                                Text(uiState.activeTask ?: stringResource(R.string.updater_updating), fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
            title = { Text(stringResource(R.string.dialog_thumbnails_title)) },
            text = {
                if (uiState.isLoadingPlaylists) {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (uiState.playlists.isEmpty()) {
                    Text(stringResource(R.string.msg_no_playlists))
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        // 1. Surgical Selection (Phase 96/98)
                        Text(stringResource(R.string.label_surgical_options), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Checkbox(checked = uiState.skipExisting, onCheckedChange = { viewModel.setSkipExisting(it) })
                            Text(
                                stringResource(R.string.label_only_missing), 
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Divider(Modifier.padding(vertical = 4.dp))

                        // 2. Media Types
                        Text(stringResource(R.string.label_media_types), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(checked = downloadBoxarts, onCheckedChange = { downloadBoxarts = it })
                            Text(stringResource(R.string.label_boxarts), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(4.dp))
                            Checkbox(checked = downloadScreenshots, onCheckedChange = { downloadScreenshots = it })
                            Text(stringResource(R.string.label_snaps), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(4.dp))
                            Checkbox(checked = downloadTitles, onCheckedChange = { downloadTitles = it })
                            Text(stringResource(R.string.label_titles), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }

                        // 3. Arcade Section (Phase 98)
                        if (uiState.arcadePlaylists.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(stringResource(R.string.label_arcades), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                TextButton(onClick = {
                                    val arcadeNames = uiState.arcadePlaylists.map { it.name }.toSet()
                                    selectedPlaylists = if (arcadeNames.all { selectedPlaylists.contains(it) }) {
                                        selectedPlaylists - arcadeNames
                                    } else {
                                        selectedPlaylists + arcadeNames
                                    }
                                }) {
                                    val arcadeNames = uiState.arcadePlaylists.map { it.name }.toSet()
                                    Text(if (arcadeNames.all { selectedPlaylists.contains(it) }) stringResource(R.string.btn_none) else stringResource(R.string.btn_all), style = MaterialTheme.typography.bodySmall)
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
                                    Text(stringResource(R.string.label_filter_hardware), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    Box(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().clickable { manufacturerExpanded = true },
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = uiState.selectedManufacturer ?: stringResource(R.string.label_all_manufacturers),
                                                modifier = Modifier.padding(8.dp),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = manufacturerExpanded,
                                            onDismissRequest = { manufacturerExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.label_all_manufacturers)) },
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
                                Text(stringResource(R.string.label_consoles), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                TextButton(onClick = {
                                    val consoleNames = uiState.consolePlaylists.map { it.name }.toSet()
                                    selectedPlaylists = if (consoleNames.all { selectedPlaylists.contains(it) }) {
                                        selectedPlaylists - consoleNames
                                    } else {
                                        selectedPlaylists + consoleNames
                                    }
                                }) {
                                    val consoleNames = uiState.consolePlaylists.map { it.name }.toSet()
                                    Text(if (consoleNames.all { selectedPlaylists.contains(it) }) stringResource(R.string.btn_none) else stringResource(R.string.btn_all), style = MaterialTheme.typography.bodySmall)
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
                ) { Text(stringResource(R.string.btn_start)) }
            },
            dismissButton = {
                TextButton(onClick = { showThumbnailDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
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
                }) { Text(stringResource(R.string.btn_ok)) }
            }
        )
    }

    // --- Error Dialog ---
    if (uiState.error != null) {
        AlertDialog(
            onDismissRequest = { viewModel.clearResult() },
            title = { Text(stringResource(R.string.error_title)) },
            text = { Text(uiState.error!!) },
            confirmButton = {
                Button(onClick = { viewModel.clearResult() }) { Text(stringResource(R.string.btn_ok)) }
            },
            icon = { Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
        )
    }
}

