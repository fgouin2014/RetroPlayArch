package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun CoreSelectorDialog(
    compatibleCores: List<String>,
    currentCore: String = "",
    systemName: String = "",
    onCoreSelected: (String, Boolean) -> Unit,
    onInstallCoreClick: () -> Unit,
    onDismiss: () -> Unit,
    showApplyToPlaylist: Boolean = true,
    checkboxLabel: String = "Appliquer à toute la playlist"
) {
    val context = LocalContext.current
    var selectedCoreId by remember { 
        mutableStateOf(currentCore.substringAfterLast("/").replace("_libretro_android.so", "").replace(".so", "").takeIf { it.isNotEmpty() }) 
    }
    var applyToPlaylist by remember { mutableStateOf(!showApplyToPlaylist) } // Default to true if not shown
    // If we are showing the checkbox (showApplyToPlaylist=true), default to FALSE (require user action).
    // If we are NOT showing it (implied), default to TRUE (or whatever the call site expects, but usually hidden means implied or handled elsewhere).
    // However, for the "Force Override" case, we want it unchecked by default.
    // Let's refine: 
    // - Library: Hidden -> Implied Context -> applyToPlaylist is irrelevant for the Library call? No, Library uses it for... actually Library doesn't use CoreSelectorDialog for setting defaults in the code I saw, it uses it for overrides? 
    // Wait, LibraryScreen uses it for `setDefaultCore` with `showApplyToPlaylist = false`.
    // DashboardScreen uses it for `setDefaultCore` with `showApplyToPlaylist = true` (now).
    
    // logic fix: 
    // if showApplyToPlaylist is TRUE, we default to FALSE (let user opt-in to specific behavior like Force).
    // if showApplyToPlaylist is FALSE, we default to FALSE (no-op) or TRUE?
    // In the previous code: `var applyToPlaylist by remember { mutableStateOf(!showApplyToPlaylist) }`
    // If hidden (false), it was true.
    // If shown (true), it was false.
    // This seems correct for the "Apply to Playlist" context in GameDetails (overriding a single game -> option to apply to all).
    
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { 
            Text(
                "SÉLECTION DU CORE", 
                fontWeight = FontWeight.Bold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = primaryColor
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // State to track if we should show all cores
                var showAllInstalled by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                var allLocalCores by remember { mutableStateOf<List<com.retroplayarch.browser.retroplay.CoreInfo>>(emptyList()) }
                var isLoadingAll by remember { mutableStateOf(false) }

                // Initial Empty State OR Standard List
                if (compatibleCores.isEmpty() && !showAllInstalled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Aucun cœur compatible détecté.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(24.dp))

                        // Show All Button
                        FilledTonalButton(
                           onClick = {
                                isLoadingAll = true
                                scope.launch {
                                    allLocalCores = com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(context)
                                    showAllInstalled = true
                                    isLoadingAll = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoadingAll) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("AFFICHER TOUS LES CŒURS")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        TextButton(
                            onClick = {
                                onInstallCoreClick()
                                onDismiss()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = primaryColor)
                        ) {
                            Text("TÉLÉCHARGER DES CŒURS")
                        }
                    }
                } else {
                    // List View (Compatible OR All)

                    val consoleNameForMapping = systemName.ifEmpty {
                        com.retroplayarch.browser.retroplay.CoreMapping.getConsoleNames().find {
                            it.contains(currentCore.substringAfterLast("/").substringBefore("_libretro"), ignoreCase = true)
                        } ?: ""
                    }

                    // Split compatibleCores into Recommended and Others if we can
                    val recommendedList = compatibleCores.filter { id ->
                        com.retroplayarch.browser.retroplay.CoreMapping.getCoresForConsole(consoleNameForMapping).contains(id)
                    }
                    val otherCompatible = compatibleCores.filter { !recommendedList.contains(it) }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f) // Use weight to allow the list to scroll while keeping footer visible
                    ) {
                        if (!showAllInstalled) {
                            // 1. RECOMMANDÉS
                            if (recommendedList.isNotEmpty()) {
                                item {
                                    SectionHeader("RECOMMANDÉS (STRICT)")
                                }
                                items(recommendedList) { coreId ->
                                    CoreItem(coreId, selectedCoreId == coreId) { selectedCoreId = it }
                                }
                            }

                            // 2. AUTRES COMPATIBLES
                            if (otherCompatible.isNotEmpty()) {
                                item {
                                    SectionHeader("COMPATIBLES (DÉTECTÉS)")
                                }
                                items(otherCompatible) { coreId ->
                                    CoreItem(coreId, selectedCoreId == coreId) { selectedCoreId = it }
                                }
                            }

                            // 3. SHOW ALL BUTTON (Footer of Compatible List)
                            item {
                                TextButton(
                                    onClick = {
                                        isLoadingAll = true
                                        scope.launch {
                                            allLocalCores = com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(context)
                                            showAllInstalled = true
                                            isLoadingAll = false
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    enabled = !isLoadingAll
                                ) {
                                     if (isLoadingAll) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("AFFICHER TOUS LES CŒURS INSTALLÉS", fontSize = 11.sp)
                                    }
                                }
                            }
                        } else {
                            // SHOWING ALL CORES (Separated)
                            val arcadeCores = allLocalCores.filter { it.type == com.retroplayarch.browser.retroplay.CoreType.ARCADE }
                            val consoleCores = allLocalCores.filter { it.type != com.retroplayarch.browser.retroplay.CoreType.ARCADE }

                            // 1. CONSOLES
                            if (consoleCores.isNotEmpty()) {
                                item { SectionHeader("CONSOLES") }
                                items(consoleCores) { core ->
                                    CoreItem(core.id, selectedCoreId == core.id) { selectedCoreId = it }
                                }
                            }

                            // 2. ARCADES
                            if (arcadeCores.isNotEmpty()) {
                                item { SectionHeader("ARCADES") }
                                items(arcadeCores) { core ->
                                    CoreItem(core.id, selectedCoreId == core.id) { selectedCoreId = it }
                                }
                            }
                        }

                        // INSTALL BUTTON (Always at bottom)
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = onInstallCoreClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryColor),
                                border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f))
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("TÉLÉCHARGER DES CŒURS")
                            }
                        }
                    }

                    // Sticky Footer Area
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp)
                    ) {
                        HorizontalDivider(color = primaryColor.copy(alpha = 0.2f))
                        Spacer(modifier = Modifier.height(16.dp))

                        Surface(
                            color = primaryColor.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (showApplyToPlaylist) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { applyToPlaylist = !applyToPlaylist }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = applyToPlaylist,
                                            onCheckedChange = { applyToPlaylist = it },
                                            colors = CheckboxDefaults.colors(checkedColor = primaryColor)
                                        )
                                        Text(
                                            checkboxLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = primaryColor,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                                    ) {
                                        Text("ANNULER", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    }

                                    Button(
                                        onClick = { 
                                            selectedCoreId?.let { id ->
                                                val path = "${com.retroplayarch.browser.retroplay.CoreDownloader.getCoresPath(context)}/${id}_libretro_android.so"
                                                onCoreSelected(path, applyToPlaylist) 
                                            }
                                        },
                                        enabled = selectedCoreId != null,
                                        modifier = Modifier.weight(1.5f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                                    ) {
                                        Text("VALIDER", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 8.dp)
    )
}

@Composable
private fun CoreItem(coreId: String, isSelected: Boolean, onSelect: (String) -> Unit) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val displayName = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(coreId)

    Surface(
        onClick = { onSelect(coreId) },
        color = if (isSelected) primaryColor else Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        ListItem(
            headlineContent = { 
                Text(
                    displayName, 
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) onPrimaryColor else MaterialTheme.colorScheme.onSurface
                ) 
            },
            supportingContent = { 
                Text(
                    coreId,
                    fontSize = 11.sp,
                    color = if (isSelected) onPrimaryColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                ) 
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable
fun MetadataBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    if (text.isEmpty()) return
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        color = color.copy(alpha = 0.05f),
        contentColor = color,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.5f)),
        modifier = modifier.padding(end = 6.dp, bottom = 4.dp)
    ) {
        Text(
            text = text.uppercase(),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        )
    }
}
