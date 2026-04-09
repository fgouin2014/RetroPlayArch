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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Search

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
    // Always use the root ROM directory for ROM Discovery
    val basePath = "/storage/emulated/0/retroplayarch/roms"
    
    val folders = remember {
        val root = java.io.File(basePath)
        if (root.exists() && root.isDirectory) {
            root.listFiles { file -> file.isDirectory }?.map { it.name }?.sortedWith(String.CASE_INSENSITIVE_ORDER) ?: emptyList()
        } else {
            emptyList()
        }
    }
    
    val allOptions = remember {
        listOf(
            null to "All",
            "ALL_CONSOLES" to "All Consoles", 
            "ALL_ARCADES" to "All Arcade"
        )
    }

    val consoleFolders = remember(folders) {
        folders.filter { !isArcadeFolder(it) }
    }

    val arcadeFolders = remember(folders) {
        folders.filter { isArcadeFolder(it) }
    }

    // Folders are automatically categorized by isArcadeFolder
    
    var isScanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }
    var currentFile by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<RomDiscoveryScanner.DiscoveryResult?>(null) }
    var selectedSystem by remember { mutableStateOf<String?>(null) }
    var showEnrichmentDialog by remember { mutableStateOf(false) }
    // PHOENIX: Safe scan mode — checked by default to protect existing metadata
    var newRomsOnly by remember { mutableStateOf(true) }
    
    // Calculate scan path based on selected system
    val scanPath = remember(selectedSystem) {
        when (selectedSystem) {
            "ALL_CONSOLES", "ALL_ARCADES", null -> basePath
            else -> "$basePath/$selectedSystem"
        }
    }
    
    if (showEnrichmentDialog) {
        ScanEnrichmentDialog(
            initialSystem = if (selectedSystem == "ALL_CONSOLES" || selectedSystem == "ALL_ARCADES") null else selectedSystem,
            onDismiss = { 
                showEnrichmentDialog = false
                onDismiss() 
            }
        )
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
                        val currentDisplayName = when(selectedSystem) {
                            null -> "All"
                            "ALL_CONSOLES" -> "All Consoles"
                            "ALL_ARCADES" -> "All Arcade"
                            else -> selectedSystem ?: "All"
                        }
                        Text(currentDisplayName)
                    }
                    
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        // 1. All Options
                        allOptions.forEach { (id, name) ->
                            DropdownMenuItem(
                                text = { 
                                    Text(
                                        text = name,
                                        fontWeight = if (id == selectedSystem) FontWeight.Bold else FontWeight.Normal,
                                        color = if (id == selectedSystem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    ) 
                                },
                                onClick = {
                                    selectedSystem = id
                                    result = null
                                    expanded = false
                                }
                            )
                        }

                        // 2. Consoles Section
                        if (consoleFolders.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            consoleFolders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { 
                                        Text(
                                            text = folder,
                                            fontWeight = if (folder == selectedSystem) FontWeight.Bold else FontWeight.Normal,
                                            color = if (folder == selectedSystem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        ) 
                                    },
                                    onClick = {
                                        selectedSystem = folder
                                        result = null
                                        expanded = false
                                    }
                                )
                            }
                        }

                        // 3. Arcade Section
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "ARCADE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        
                        // Arcade Folders
                        arcadeFolders.forEach { folder ->
                            DropdownMenuItem(
                                text = { 
                                    Text(
                                        text = folder,
                                        fontWeight = if (folder == selectedSystem) FontWeight.Bold else FontWeight.Normal,
                                        color = if (folder == selectedSystem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    ) 
                                },
                                onClick = {
                                    selectedSystem = folder
                                    result = null
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                // PHOENIX: New ROMs Only checkbox
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = newRomsOnly,
                        onCheckedChange = { newRomsOnly = it },
                        enabled = !isScanning,
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                    )
                    Column {
                        Text(
                            text = "Nouvelles ROMs seulement",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (newRomsOnly)
                                "Les métadonnées existantes seront préservées."
                            else
                                "⚠ Rescan complet — les métadonnées seront réécrites.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (newRomsOnly)
                                MaterialTheme.colorScheme.onSurfaceVariant
                            else
                                MaterialTheme.colorScheme.error
                        )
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
                            
                            if (res.discovered > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { showEnrichmentDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("ENRICHIR LES JEUX")
                                }
                            }
                            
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
                                newRomsOnly = newRomsOnly,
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

private fun isArcadeFolder(name: String): Boolean {
    val arcadeKeywords = listOf("MAME", "FBNeo", "FB Alpha", "FBA", "Arcade", "Neo Geo", "CP System", "CPS", "PlaySystem", "Atomiswave", "Naomi", "Model 2", "Model 3")
    return arcadeKeywords.any { name.contains(it, ignoreCase = true) }
}
