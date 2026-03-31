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
import com.retroplayarch.browser.retroplay.scan.ScanEnrichmentViewModel
import com.retroplayarch.browser.retroplay.scan.ScanEnrichmentUiState
import androidx.compose.foundation.text.selection.SelectionContainer

@Composable
fun ScanEnrichmentDialog(
    initialSystem: String? = null,
    onDismiss: () -> Unit,
    viewModel: ScanEnrichmentViewModel = viewModel()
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
            // Always allow dismiss for better UX (Background service remains active)
            onDismiss() 
        },
        title = { Text("Enrichir les Métadonnées") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(400.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!uiState.isScanning && uiState.result == null) {
                    Text("Ceci mettra à jour les titres et les infos (Joueurs, Genre) depuis la base interne (RDB).")
                }

                // System Filter
                if (!uiState.isScanning && uiState.result == null) {
                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val displayName = when (selectedSystem) {
                                null -> "Tout (All Systems)"
                                "ALL_CONSOLES" -> "Toutes Consoles"
                                "ALL_ARCADES" -> "Toutes Arcades"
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
                                info?.isArcade == false || (id == "Nintendo - Nintendo Entertainment System") // Force NES out of arcade
                            }
                            val arcades = allSystems.filter { (id, _) ->
                                if (id == null) return@filter false
                                val info = com.retroplayarch.browser.retroplay.PlaylistManager.identifySystemFromPath(id)
                                info?.isArcade == true
                            }

                            DropdownMenuItem(
                                text = { Text("Tout (All Systems)") },
                                onClick = {
                                    selectedSystem = null
                                    expanded = false
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Toutes Consoles") },
                                onClick = {
                                    selectedSystem = "ALL_CONSOLES"
                                    expanded = false
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Toutes Arcades") },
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

                    // Force Refresh Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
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
                            Text(
                                "Ré-analyser même les jeux déjà enrichis",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Progress UI
                if (uiState.isScanning) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { if (uiState.total > 0) uiState.progress.toFloat() / uiState.total else 0f },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${uiState.progress} / ${uiState.total}", style = MaterialTheme.typography.labelSmall)
                            Text("${((uiState.progress.toFloat() / uiState.total.coerceAtLeast(1)) * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        }
                        
                        Text(
                            text = "Fichier: ${uiState.currentFile}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Logs Window (Always visible if scanning or finished)
                if (uiState.isScanning || uiState.result != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f) // Fill remaining height
                            .clip(MaterialTheme.shapes.small),
                        color = Color.Black.copy(alpha = 0.05f)
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.logs) { log ->
                                val color = when {
                                    log.startsWith("[OK]") -> Color(0xFF4CAF50) // Green
                                    log.contains("[FAIL]") || log.contains("[ERROR]") -> Color(0xFFF44336) // Red
                                    log.startsWith("[SKIP]") -> Color.Gray
                                    log.contains("[CACHE]") -> Color(0xFF2196F3) // Blue
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Text(
                                    text = log,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    color = color
                                )
                            }
                        }
                    }
                }

                // Result Summary
                uiState.result?.let { res ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Terminé !", fontWeight = FontWeight.Bold)
                            Text("Enrichis: ${res.enriched}")
                            Text("Échecs: ${res.failed}")
                            if (res.errors.isNotEmpty()) {
                                Text("Erreurs: ${res.errors.size}", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (uiState.result == null && !uiState.isScanning) {
                Button(
                    onClick = { viewModel.startEnrichment(context, selectedSystem) }
                ) {
                    Text("Démarrer")
                }
            } else if (uiState.isScanning) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onDismiss() }) {
                        Text("Masquer")
                    }
                    Button(
                        onClick = { 
                            com.retroplayarch.browser.retroplay.service.ScanService.stop(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Arrêter")
                    }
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
