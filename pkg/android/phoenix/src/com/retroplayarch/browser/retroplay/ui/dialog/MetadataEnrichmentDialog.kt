package com.retroplayarch.browser.retroplay.ui.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.scan.ConsoleMetadataScraper
import kotlinx.coroutines.launch

/**
 * Metadata Enrichment Dialog
 * 
 * Allows user to enrich DISCOVERED ROMs with metadata from RDB and OpenVGDB.
 * Updates scan status to ENRICHED or FAILED.
 * 
 * Part of LPL Decoupling - Phase 43.3
 */
@Composable
fun MetadataEnrichmentDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var isEnriching by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }
    var currentGame by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ConsoleMetadataScraper.EnrichmentResult?>(null) }
    var selectedSystem by remember { mutableStateOf<String?>(null) }
    var retryFailed by remember { mutableStateOf(false) }
    
    val systems = listOf(
        null to "All Systems",
        "Nintendo - Nintendo Entertainment System" to "NES",
        "Nintendo - Super Nintendo Entertainment System" to "SNES",
        "Nintendo - Game Boy" to "Game Boy",
        "Nintendo - Game Boy Color" to "Game Boy Color",
        "Nintendo - Game Boy Advance" to "Game Boy Advance",
        "Nintendo - Nintendo 64" to "Nintendo 64",
        "Sega - Mega Drive - Genesis" to "Genesis/Mega Drive",
        "Sega - Master System - Mark III" to "Master System",
        "Sony - PlayStation" to "PlayStation"
    )
    
    AlertDialog(
        onDismissRequest = { if (!isEnriching) onDismiss() },
        title = { Text("Enrich Metadata") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Enrich discovered ROMs with metadata from RDB and OpenVGDB databases.")
                
                // System filter dropdown
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isEnriching
                    ) {
                        Text(systems.find { it.first == selectedSystem }?.second ?: "All Systems")
                    }
                    
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        systems.forEach { (systemId, displayName) ->
                            DropdownMenuItem(
                                text = { Text(displayName) },
                                onClick = {
                                    selectedSystem = systemId
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                
                // Retry failed checkbox
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = retryFailed,
                        onCheckedChange = { retryFailed = it },
                        enabled = !isEnriching
                    )
                    Text("Retry previously failed games")
                }
                
                if (isEnriching) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { if (total > 0) progress.toFloat() / total else 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "$progress / $total",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = currentGame,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1
                        )
                    }
                }
                
                result?.let { res ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Enrichment Complete!",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text("Enriched: ${res.enriched}")
                            Text("Failed: ${res.failed}")
                            Text("Duration: ${res.duration / 1000}s")
                            
                            if (res.errors.isNotEmpty()) {
                                Text(
                                    "Errors: ${res.errors.take(5).joinToString(", ")}",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (result == null) {
                Button(
                    onClick = {
                        isEnriching = true
                        scope.launch {
                            val enrichResult = if (retryFailed) {
                                ConsoleMetadataScraper.retryFailedGames(
                                    context = context,
                                    systemFilter = selectedSystem,
                                    progressCallback = { current, totalGames, game ->
                                        progress = current
                                        total = totalGames
                                        currentGame = game
                                    }
                                )
                            } else {
                                ConsoleMetadataScraper.enrichGames(
                                    context = context,
                                    systemFilter = selectedSystem,
                                    progressCallback = { current, totalGames, game ->
                                        progress = current
                                        total = totalGames
                                        currentGame = game
                                    }
                                )
                            }
                            result = enrichResult
                            isEnriching = false
                        }
                    },
                    enabled = !isEnriching
                ) {
                    Text(if (retryFailed) "Retry Failed" else "Start Enrichment")
                }
            } else {
                Button(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
        dismissButton = {
            if (result == null) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isEnriching
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
