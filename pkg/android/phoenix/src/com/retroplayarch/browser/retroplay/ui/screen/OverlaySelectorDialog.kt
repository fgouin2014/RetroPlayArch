package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.retroplayarch.R
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlaySelectorDialog(
    onDismiss: () -> Unit,
    target: OverlayTarget = OverlayTarget.GLOBAL,
    coreName: String? = null,
    systemName: String? = null,
    romPath: String? = null,
    viewModel: OverlayViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.initialize(context, target, coreName, systemName, romPath)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_finish)) }
        },
        title = {
            Text(stringResource(R.string.dialog_overlay_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp)) {
                Text(
                    stringResource(R.string.msg_overlay_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                if (uiState.isLoading) {
                    Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    // SEARCH BAR
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        placeholder = { Text(stringResource(R.string.search_overlay_placeholder)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = null)
                                }
                            }
                        } else null,
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))

                    // RECOMMENDED SECTION
                    if (uiState.recommendedOverlayFile != null && uiState.searchQuery.isEmpty()) {
                        val recFile = uiState.recommendedOverlayFile!!
                        Text(
                            stringResource(R.string.label_recommended_overlay),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        OverlayItemRow(
                            name = stringResource(R.string.label_arcade_auto),
                            isSelected = uiState.currentOverlayPath == recFile.absolutePath,
                            icon = Icons.Default.AutoAwesome,
                            onClick = { viewModel.applyOverlay(context, recFile) }
                        )
                        Spacer(Modifier.height(16.dp))
                    }

                    // TAB NAVIGATION
                    TabRow(
                        selectedTabIndex = uiState.selectedTab,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        divider = {}
                    ) {
                        Tab(
                            selected = uiState.selectedTab == 0,
                            onClick = { viewModel.setSelectedTab(0) },
                            text = { Text(stringResource(R.string.tab_flat)) }
                        )
                        Tab(
                            selected = uiState.selectedTab == 1,
                            onClick = { viewModel.setSelectedTab(1) },
                            text = { Text(stringResource(R.string.tab_others)) }
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    val filteredCategories = viewModel.getFilteredOverlays()
                    
                    @OptIn(ExperimentalFoundationApi::class)
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (uiState.selectedTab == 0) {
                            // FLAT TAB
                            val flatList = filteredCategories["Flat"] ?: emptyList()
                            
                            item {
                                OverlayItemRow(
                                    name = stringResource(R.string.label_default_retropad),
                                    isSelected = uiState.currentOverlayPath?.contains("neo-retropad") == true,
                                    icon = Icons.Default.SettingsBackupRestore,
                                    onClick = { viewModel.resetToDefault(context) }
                                )
                            }
                            
                            items(flatList) { file ->
                                OverlayItemRow(
                                    name = file.nameWithoutExtension,
                                    isSelected = uiState.currentOverlayPath == file.absolutePath,
                                    icon = Icons.Default.Gamepad,
                                    onClick = { viewModel.applyOverlay(context, file) }
                                )
                            }
                        } else {
                            // OTHERS TAB (Categorized)
                            val otherCategories = filteredCategories.filterKeys { it != "Flat" }
                                .toSortedMap()

                            otherCategories.forEach { (category, files) ->
                                stickyHeader {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = category.uppercase(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                                
                                items(files) { file ->
                                    OverlayItemRow(
                                        name = file.nameWithoutExtension,
                                        isSelected = uiState.currentOverlayPath == file.absolutePath,
                                        icon = Icons.Default.SportsEsports,
                                        onClick = { viewModel.applyOverlay(context, file) }
                                    )
                                }
                            }
                        }
                        
                        if (filteredCategories.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.msg_no_results_for, uiState.searchQuery), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun OverlayItemRow(
    name: String,
    isSelected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer 
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            
            if (isSelected) {
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
