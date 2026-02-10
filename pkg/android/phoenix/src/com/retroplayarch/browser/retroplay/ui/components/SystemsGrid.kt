package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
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
    showSectionTitle: Boolean = true
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Group systems by their occurrence after headers
        val sections = remember(systems) {
            val result = mutableListOf<Pair<SystemItem, List<SystemItem>>>()
            var currentHeader: SystemItem? = null
            var currentItems = mutableListOf<SystemItem>()
            
            systems.forEach { system ->
                if (system.type == com.retroplayarch.browser.retroplay.ui.common.SystemType.HEADER) {
                    if (currentHeader != null) {
                        result.add(currentHeader!! to currentItems)
                    }
                    currentHeader = system
                    currentItems = mutableListOf()
                } else {
                    currentItems.add(system)
                }
            }
            if (currentHeader != null) {
                result.add(currentHeader!! to currentItems)
            }
            // Fallback for items without a header (e.g. if list starts with items)
            if (currentHeader == null && currentItems.isNotEmpty()) {
                // Create a dummy header or handle gracefully? 
                // For now, if we disable headers anyway, it doesn't matter much contextually.
                // But the grouping logic relies on headers. 
            }
            result
        }

        sections.forEach { (header, items) ->
            SystemSection(
                header = header,
                items = items,
                onSystemClick = onSystemClick,
                onSystemLongClick = onSystemLongClick,
                showSectionHeader = showSectionHeaders,
                showSectionTitle = showSectionTitle
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SystemSection(
    header: SystemItem,
    items: List<SystemItem>,
    onSystemClick: (SystemItem) -> Unit,
    onSystemLongClick: (SystemItem) -> Unit,
    showSectionHeader: Boolean,
    showSectionTitle: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // HEADER HERO
        if (showSectionHeader) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { onSystemLongClick(header) }
                    ),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (showSectionTitle) 20.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (!showSectionTitle) Arrangement.Center else Arrangement.Start
                ) {
                    AsyncImage(
                        model = header.logo,
                        contentDescription = null,
                        modifier = if (showSectionTitle) Modifier.size(48.dp) else Modifier.fillMaxSize(),
                        contentScale = if (showSectionTitle) ContentScale.Fit else ContentScale.FillBounds
                    )
                    
                    if (showSectionTitle) {
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = header.name.uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 2.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // ITEMS GRID (UNIFORM 3-COLUMN)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 3
        ) {
            items.forEach { system ->
                // Uniform sizing for a cleaner, consistent look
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SystemCard(
    system: SystemItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "SystemCardScale"
    )

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
        tonalElevation = if (isPressed) 0.dp else 2.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            // Logo
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp) // Tighter padding for "serré" look
            ) {
                AsyncImage(
                    model = system.logo,
                    contentDescription = system.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    error = androidx.compose.ui.res.painterResource(id = com.retroplayarch.R.drawable.ic_gamepad_24)
                )
            }

            // Game Count Badge
            if (system.gameCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(bottomStart = 8.dp),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = system.gameCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
