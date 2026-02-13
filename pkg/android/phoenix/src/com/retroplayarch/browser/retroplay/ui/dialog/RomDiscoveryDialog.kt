package com.retroplayarch.browser.retroplay.ui.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.scan.RomDiscoveryScanner
import com.retroplayarch.browser.retroplay.GameDataManager
import kotlinx.coroutines.launch

/**
 * ROM Discovery Dialog
 * 
 * Scans the configured ROM directory for new files.
 * Uses path from SharedPreferences "last_scan_path".
 * 
 * Part of LPL Decoupling - Phase 43.3
 */
@Composable
fun RomDiscoveryDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    // Always use the root ROM directory for ROM Discovery
    // (last_scan_path is only for the old scanners that use subdirectories)
    val basePath = "/storage/emulated/0/retroplayarch/roms"
    
    var isScanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }
    var currentFile by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<RomDiscoveryScanner.DiscoveryResult?>(null) }
    var selectedSystem by remember { mutableStateOf<String?>("ALL_CONSOLES") }
    
    val systems = listOf(
        "ALL_CONSOLES" to "All Consoles",
        "Nintendo - Nintendo Entertainment System" to "NES",
        "Nintendo - Super Nintendo Entertainment System" to "SNES",
        "Nintendo - Game Boy" to "Game Boy",
        "Nintendo - Game Boy Color" to "Game Boy Color",
        "Nintendo - Game Boy Advance" to "Game Boy Advance",
        "Nintendo - Nintendo 64" to "Nintendo 64",
        "Nintendo - Nintendo DS" to "Nintendo DS",
        "Sega - Mega Drive - Genesis" to "Genesis/Mega Drive",
        "Sega - Master System - Mark III" to "Master System",
        "Sony - PlayStation" to "PlayStation",
        
        "ALL_ARCADES" to "All Arcade",
        "MAME" to "MAME",
        "FBNeo - Arcade Games" to "FBNeo Arcade"
    )
    
    // Calculate scan path based on selected system
    val scanPath = remember(selectedSystem) {
        when (selectedSystem) {
            "ALL_CONSOLES", "ALL_ARCADES", null -> basePath
            else -> "$basePath/$selectedSystem"
        }
    }
    
    AlertDialog(
        onDismissRequest = { if (!isScanning) onDismiss() },
        title = { Text("Discover ROMs") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Show scan path
                Text(
                    text = "Scan directory:\n$scanPath",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                // System filter dropdown
                Text("Filter by system:", style = MaterialTheme.typography.labelMedium)
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isScanning
                    ) {
                        Text(systems.find { it.first == selectedSystem }?.second ?: "All Consoles")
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
                                    result = null // Reset result when changing system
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
                            containerColor = if (res.discovered > 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            }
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
                                    "Errors:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                res.errors.take(3).forEach { error ->
                                    Text(
                                        "• $error",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (res.errors.size > 3) {
                                    Text(
                                        "... and ${res.errors.size - 3} more",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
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
                                rootPath = scanPath,
                                systemFilter = selectedSystem,
                                progressCallback = { current, totalFiles, file ->
                                    progress = current
                                    total = totalFiles
                                    currentFile = file
                                }
                            )
                            result = scanResult
                            // Trigger UI Refresh via Flow
                            GameDataManager.refreshUiData(context)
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
