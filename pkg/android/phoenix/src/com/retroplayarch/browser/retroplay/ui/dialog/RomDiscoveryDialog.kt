package com.retroplayarch.browser.retroplay.ui.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.scan.RomDiscoveryScanner
import kotlinx.coroutines.launch

/**
 * ROM Discovery Dialog
 * 
 * Allows user to scan directories for ROM files and insert them into the database
 * with DISCOVERED status.
 * 
 * Part of LPL Decoupling - Phase 43.3
 */
@Composable
fun RomDiscoveryDialog(
    onDismiss: () -> Unit,
    rootPath: String = "/storage/emulated/0/ROMs"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var isScanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }
    var currentFile by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<RomDiscoveryScanner.DiscoveryResult?>(null) }
    var selectedSystem by remember { mutableStateOf<String?>(null) }
    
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
        onDismissRequest = { if (!isScanning) onDismiss() },
        title = { Text("Discover ROMs") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Scan directory: $rootPath")
                
                // System filter dropdown
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isScanning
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
                
                if (isScanning) {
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
                            text = currentFile,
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
                                "Scan Complete!",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text("Discovered: ${res.discovered}")
                            Text("Skipped: ${res.skipped}")
                            Text("Duration: ${res.duration / 1000}s")
                            
                            if (res.errors.isNotEmpty()) {
                                Text(
                                    "Errors: ${res.errors.size}",
                                    color = MaterialTheme.colorScheme.error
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
                        isScanning = true
                        scope.launch {
                            val scanResult = RomDiscoveryScanner.scanDirectory(
                                context = context,
                                rootPath = rootPath,
                                systemFilter = selectedSystem,
                                progressCallback = { current, totalFiles, file ->
                                    progress = current
                                    total = totalFiles
                                    currentFile = file
                                }
                            )
                            result = scanResult
                            isScanning = false
                        }
                    },
                    enabled = !isScanning
                ) {
                    Text("Start Scan")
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
                    enabled = !isScanning
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
