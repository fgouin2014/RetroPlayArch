package com.retroplayarch.browser.retroplay.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.browser.retroplay.scan.ScreenScraperEnrichmentViewModel
import com.retroplayarch.browser.retroplay.scan.ScanEnrichmentUiState

@Composable
fun ScreenScraperEnrichmentDialog(
    initialSystem: String? = null,
    onDismiss: () -> Unit,
    viewModel: ScreenScraperEnrichmentViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    
    // Load systems and set initial selection
    var selectedSystem by remember { mutableStateOf<String?>(initialSystem) }
    
    LaunchedEffect(Unit) {
        viewModel.loadSystems(context)
        if (initialSystem != null) {
            viewModel.setInitialSystem(initialSystem)
        }
    }

    var expanded by remember { mutableStateOf(false) }

    // Auto-scroll logs
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.logs) {
        if (uiState.logs.isNotEmpty()) {
            listState.animateScrollToItem(uiState.logs.lastIndex)
        }
    }

    AlertDialog(
        onDismissRequest = { 
            if (!uiState.isScanning) {
                viewModel.dismiss()
                onDismiss() 
            }
        },
        title = { Text("ScreenScraper (En Ligne)") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(400.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Enrichissement des synopsis et genres depuis ScreenScraper.fr (1 thread).")

                if (!uiState.isScanning && uiState.result == null) {
                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val displayName = when (selectedSystem) {
                                null -> "All"
                                "ALL_CONSOLES" -> "All Consoles"
                                "ALL_ARCADES" -> "All Arcade"
                                else -> uiState.systems.find { it.first == selectedSystem }?.second ?: selectedSystem
                            }
                            Text(displayName ?: "")
                        }
                        
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            val allSystems = uiState.systems
                            val consoles = allSystems.filter { (id, _) -> 
                                if (id == null) return@filter false
                                val info = com.retroplayarch.browser.retroplay.PlaylistManager.identifySystemFromPath(id)
                                info?.isArcade == false || (id == "Nintendo - Nintendo Entertainment System")
                            }
                            val arcades = allSystems.filter { (id, _) ->
                                if (id == null) return@filter false
                                val info = com.retroplayarch.browser.retroplay.PlaylistManager.identifySystemFromPath(id)
                                info?.isArcade == true
                            }

                            DropdownMenuItem(
                                text = { Text("All") },
                                onClick = {
                                    selectedSystem = null
                                    expanded = false
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("All Consoles") },
                                onClick = {
                                    selectedSystem = "ALL_CONSOLES"
                                    expanded = false
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("All Arcade") },
                                onClick = {
                                    selectedSystem = "ALL_ARCADES"
                                    expanded = false
                                }
                            )

                            // 2. Consoles Section
                            if (consoles.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    "CONSOLES", 
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                consoles.forEach { (id, name) ->
                                    DropdownMenuItem(
                                        text = { Text(name, fontWeight = if (id == selectedSystem) FontWeight.Bold else FontWeight.Normal) },
                                        onClick = {
                                            selectedSystem = id
                                            expanded = false
                                        }
                                    )
                                }
                            }

                            // 3. Arcade Section
                            if (arcades.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    "ARCADE", 
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                arcades.forEach { (id, name) ->
                                    DropdownMenuItem(
                                        text = { Text(name, fontWeight = if (id == selectedSystem) FontWeight.Bold else FontWeight.Normal) },
                                        onClick = {
                                            selectedSystem = id
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.toggleForceRefresh() }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = uiState.forceRefresh,
                            onCheckedChange = { viewModel.toggleForceRefresh() }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Rafraîchir tout", style = MaterialTheme.typography.bodyMedium)
                            Text("Ré-analyser les jeux déjà scrapés", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (uiState.isScanning) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { if (uiState.total > 0) uiState.progress.toFloat() / uiState.total else 0f },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                        )
                        Text("${uiState.progress} / ${uiState.total}", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = "Jeu: ${uiState.currentFile}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (uiState.isScanning || uiState.result != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.small),
                        color = Color.Black.copy(alpha = 0.05f)
                    ) {
                        LazyColumn(state = listState, contentPadding = PaddingValues(8.dp)) {
                            items(uiState.logs) { log ->
                                Text(
                                    text = log,
                                    fontSize = 10.sp,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    color = if (log.contains("OK")) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                uiState.result?.let { res ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Terminé !", fontWeight = FontWeight.Bold)
                            Text("Enrichis: ${res.enriched}")
                            Text("Échecs: ${res.failed}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (uiState.result == null && !uiState.isScanning) {
                Button(onClick = { viewModel.startScraping(context, selectedSystem) }) {
                    Text("Démarrer")
                }
            } else if (uiState.isScanning) {
                Button(
                    onClick = { com.retroplayarch.browser.retroplay.service.ScanService.stop(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Arrêter")
                }
            } else if (uiState.result != null) {
                Button(onClick = { 
                    viewModel.dismiss()
                    onDismiss() 
                }) {
                    Text("Fermer")
                }
            }
        },
        dismissButton = {
            if (!uiState.isScanning && uiState.result == null) {
                TextButton(onClick = { 
                    viewModel.dismiss()
                    onDismiss() 
                }) {
                    Text("Annuler")
                }
            }
        }
    )
}
