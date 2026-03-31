package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.ui.components.SectionHeader
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * SystemsGrid - A grid display of available gaming systems.
 */
@Composable
fun SystemsGrid(
    systems: List<SystemItem>,
    onSystemClick: (SystemItem) -> Unit = {},
    onSystemLongClick: (SystemItem) -> Unit = {},
    showSectionHeaders: Boolean = true,
    showSectionTitle: Boolean = true,
    showExploreBadge: Boolean = true
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Group systems by their occurrence after headers
        val sections = remember(systems) {
            val result = mutableListOf<Pair<SystemItem?, List<SystemItem>>>()
            var currentHeader: SystemItem? = null
            var currentItems = mutableListOf<SystemItem>()
            
            systems.forEach { system ->
                if (system.type == com.retroplayarch.browser.retroplay.ui.common.SystemType.HEADER) {
                    if (currentHeader != null || currentItems.isNotEmpty()) {
                        result.add(currentHeader to currentItems)
                    }
                    currentHeader = system
                    currentItems = mutableListOf()
                } else {
                    currentItems.add(system)
                }
            }
            if (currentHeader != null || currentItems.isNotEmpty()) {
                result.add(currentHeader to currentItems)
            }
            result
        }

        sections.forEach { (header, items) ->
            SystemSection(
                header = header,
                items = items,
                onSystemClick = onSystemClick,
                onSystemLongClick = onSystemLongClick,
                showSectionHeader = showSectionHeaders && header != null,
                showSectionTitle = showSectionTitle,
                showExploreBadge = showExploreBadge
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SystemSection(
    header: SystemItem?,
    items: List<SystemItem>,
    onSystemClick: (SystemItem) -> Unit,
    onSystemLongClick: (SystemItem) -> Unit,
    showSectionHeader: Boolean,
    showSectionTitle: Boolean,
    showExploreBadge: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // HEADER HERO
        if (showSectionHeader && header != null) {
            val isLargeBanner = header.name == "MAME Arcade" || 
                              header.name == "FBNeo Arcade" || 
                              header.name == "Arcade Hacks & Prototypes"

            if (isLargeBanner) {
                 LargeSystemHeader(
                    logo = header.logo,
                    onHeaderClick = { onSystemClick(header) },
                    onHeaderLongClick = { onSystemLongClick(header) },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            } else {
                SectionHeader(
                    title = header.name,
                    logo = header.logo,
                    onHeaderClick = { onSystemClick(header) },
                    onHeaderLongClick = { onSystemLongClick(header) },
                    showExploreBadge = showExploreBadge,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
        }

        // ITEMS GRID (SPLIT 2/3 COLUMNS)
        val boards = items.filter { it.isBoard }
        val others = items.filter { !it.isBoard }

        // 1. BOARDS SECTION (2-Column Large Layout)
        if (boards.isNotEmpty()) {
             if (showSectionTitle && header?.isArcade == true) {
                Text(
                    text = "MATÉRIEL / BOARDS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2
            ) {
                boards.forEach { system ->
                    val widthFraction = 0.485f
                    val cardHeight = 95.dp // Slightly taller for larger feel
                    
                    SystemCard(
                        system = system,
                        modifier = Modifier
                            .fillMaxWidth(widthFraction)
                            .height(cardHeight),
                        onClick = { onSystemClick(system) },
                        onLongClick = { onSystemLongClick(system) }
                    )
                }
            }
        }

        // 2. OTHERS SECTION (3-Column Dense Layout)
        if (others.isNotEmpty()) {
            if (showSectionTitle && header?.isArcade == true && boards.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "CONSTRUCTEURS / AUTRES",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 3
            ) {
                others.forEach { system ->
                    val widthFraction = 0.315f
                    val cardHeight = 85.dp
                    
                    SystemCard(
                        system = system,
                        modifier = Modifier
                            .fillMaxWidth(widthFraction)
                            .height(cardHeight),
                        onClick = { onSystemClick(system) },
                        onLongClick = { onSystemLongClick(system) }
                    )
                }
            }
        }
    }
}

// PHOENIX: Removed local SystemCard as it is now in its own file in this package
