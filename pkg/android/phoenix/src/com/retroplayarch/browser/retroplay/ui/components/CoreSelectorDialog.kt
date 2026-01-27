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

@Composable
fun CoreSelectorDialog(
    compatibleCores: List<String>,
    currentCore: String = "",
    onCoreSelected: (String, Boolean) -> Unit,
    onInstallCoreClick: () -> Unit,
    onDismiss: () -> Unit,
    showApplyToPlaylist: Boolean = true
) {
    val context = LocalContext.current
    var selectedCoreId by remember { 
        mutableStateOf(currentCore.substringAfterLast("/").replace("_libretro_android.so", "").replace(".so", "").takeIf { it.isNotEmpty() }) 
    }
    var applyToPlaylist by remember { mutableStateOf(!showApplyToPlaylist) } // Default to true if not shown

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
                if (compatibleCores.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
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
                            "Aucun cœur installé trouvé pour ce système.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { 
                                onInstallCoreClick()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                        ) {
                            Text("TÉLÉCHARGER DES CŒURS")
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        items(compatibleCores) { coreId ->
                            val displayName = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(coreId)
                            val isSelected = coreId == selectedCoreId
                            
                            Surface(
                                onClick = { selectedCoreId = coreId },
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
                                            fontSize = 12.sp,
                                            color = if (isSelected) onPrimaryColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        ) 
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedButton(
                        onClick = onInstallCoreClick,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryColor),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("INSTALLER UN CŒUR", style = MaterialTheme.typography.labelLarge)
                    }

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
                                        "Appliquer à toute la playlist",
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
                                    Text("ANNULER", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text("VALIDER", fontWeight = FontWeight.Bold)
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
