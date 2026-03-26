package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.ui.components.CoreItemCard
import com.retroplayarch.browser.retroplay.CoreInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoreManagerScreen(
    viewModel: CoreManagerViewModel = viewModel(),
    onBackClick: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }

    val tabs = listOf(
        stringResource(R.string.tab_recommended),
        stringResource(R.string.tab_consoles),
        stringResource(R.string.tab_handhelds),
        stringResource(R.string.tab_arcade),
        stringResource(R.string.tab_engines),
        stringResource(R.string.tab_utilities)
    )

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        if (isSearchExpanded) {
                            TextField(
                                value = uiState.searchQuery,
                                onValueChange = { viewModel.setSearchQuery(it) },
                                placeholder = { Text(stringResource(R.string.search_cores_placeholder)) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = TextFieldDefaults.textFieldColors(
                                    containerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                singleLine = true
                            )
                        } else {
                            Column {
                                Text(stringResource(R.string.core_manager_title), fontWeight = FontWeight.Bold)
                                uiState.systemFilter?.let { filter ->
                                    if (filter.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                                                .clickable { viewModel.setSystemFilter(null) }
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.label_filter_active, filter),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.clear_filter),
                                                modifier = Modifier.size(12.dp),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        IconButton(onClick = { 
                            isSearchExpanded = !isSearchExpanded 
                            if (!isSearchExpanded) viewModel.setSearchQuery("")
                        }) {
                            Icon(if (isSearchExpanded) Icons.Default.Close else Icons.Default.Search, contentDescription = stringResource(R.string.search))
                        }
                        
                        IconButton(onClick = { showFilterMenu = true }) {
                            Icon(painter = painterResource(id = R.drawable.ic_list_24), contentDescription = stringResource(R.string.filter))
                            DropdownMenu(
                                expanded = showFilterMenu,
                                onDismissRequest = { showFilterMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_show_all)) },
                                    trailingIcon = { if (uiState.filterStatus == FilterStatus.ALL) Icon(Icons.Default.Check, contentDescription = stringResource(R.string.check)) else null },
                                    onClick = { viewModel.setFilterStatus(FilterStatus.ALL); showFilterMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_show_installed)) },
                                    trailingIcon = { if (uiState.filterStatus == FilterStatus.INSTALLED) Icon(Icons.Default.Check, contentDescription = stringResource(R.string.check)) else null },
                                    onClick = { viewModel.setFilterStatus(FilterStatus.INSTALLED); showFilterMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_show_not_installed)) },
                                    trailingIcon = { if (uiState.filterStatus == FilterStatus.NOT_INSTALLED) Icon(Icons.Default.Check, contentDescription = stringResource(R.string.check)) else null },
                                    onClick = { viewModel.setFilterStatus(FilterStatus.NOT_INSTALLED); showFilterMenu = false }
                                )
                                Divider()
                                DropdownMenuItem(
                                    text = { Text(if (uiState.showLegacy) stringResource(R.string.menu_hide_legacy) else stringResource(R.string.menu_show_legacy)) },
                                    trailingIcon = { 
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_visibility_24), 
                                            contentDescription = null,
                                            tint = if (uiState.showLegacy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        ) 
                                    },
                                    onClick = { viewModel.toggleLegacy(!uiState.showLegacy); showFilterMenu = false }
                                )
                            }
                        }
                    }
                )

                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    divider = {}
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val currentList = when (selectedTab) {
                    0 -> uiState.recommendedCores
                    1 -> uiState.consoleCores
                    2 -> uiState.handheldCores
                    3 -> uiState.arcadeCores
                    4 -> uiState.engineCores
                    5 -> uiState.utilityCores
                    else -> emptyList()
                }

                if (currentList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (uiState.searchQuery.isNotEmpty()) stringResource(R.string.msg_no_cores_match) else stringResource(R.string.msg_no_cores_category),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        if (uiState.systemFilter != null) {
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { viewModel.setSystemFilter(null) }) {
                                Text(stringResource(R.string.btn_show_all_cores))
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(currentList, key = { it.id }) { core ->
                            CoreItemCard(
                                core = core,
                                isSelected = uiState.selectedCoreId == core.id,
                                isInstalling = uiState.installingCoreId == core.id,
                                installMessage = uiState.installProgressMessage,
                                onClick = { viewModel.selectCore(core.id) },
                                onInstall = { viewModel.downloadCore(core) },
                                onDelete = { viewModel.deleteCore(core) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoreItemCard(
    core: CoreInfo,
    isSelected: Boolean,
    isInstalling: Boolean,
    installMessage: String,
    onClick: () -> Unit,
    onInstall: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) 
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon / Indicator
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (core.installed) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f),
                        RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = if (core.installed) R.drawable.ic_cpu_24 else R.drawable.ic_cloud_download_24),
                    contentDescription = null,
                    tint = if (core.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = core.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = if (isSelected) Modifier.basicMarquee() else Modifier,
                    overflow = if (!isSelected) TextOverflow.Ellipsis else TextOverflow.Clip
                )
                
                Text(
                    text = core.systemName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = if (isSelected) Modifier.basicMarquee() else Modifier,
                    overflow = if (!isSelected) TextOverflow.Ellipsis else TextOverflow.Clip
                )

                Text(
                    text = core.coreName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    modifier = if (isSelected) Modifier.basicMarquee() else Modifier,
                    overflow = if (!isSelected) TextOverflow.Ellipsis else TextOverflow.Clip
                )
                
                if (isInstalling) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = installMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (!isInstalling) {
                if (!core.installed) {
                    IconButton(onClick = onInstall) {
                        Icon(painter = painterResource(id = R.drawable.ic_download_24), contentDescription = stringResource(R.string.label_install), tint = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Row {
                        if (core.hasUpdate()) {
                            IconButton(onClick = onInstall) {
                                Icon(painter = painterResource(id = R.drawable.ic_save_24), contentDescription = stringResource(R.string.label_update), tint = Color(0xFFFFB74D))
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = Color(0xFFFF5252))
                        }
                    }
                }
            }
        }
    }
}
