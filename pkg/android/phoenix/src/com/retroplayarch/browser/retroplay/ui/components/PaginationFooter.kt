package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min

@Composable
fun PaginationFooter(
    currentPage: Int,
    totalPages: Int,
    onPageSelected: (Int) -> Unit
) {
    if (totalPages <= 1) return

    // Calculate a window of pages to display (e.g., current +/- 2)
    // To make it feel "infinite" or rich, we can just show ALL pages but use standard LazyRow
    // For 1000s of pages, LazyRow handles this efficiently.
    val pages = (0 until totalPages).toList()
    val listState = rememberLazyListState()

    // Auto-scroll to center the elected page
    LaunchedEffect(currentPage) {
        val visibleItems = 5 // Approximation
        val centerOffset = (currentPage - (visibleItems / 2)).coerceAtLeast(0)
        listState.animateScrollToItem(centerOffset)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.wrapContentWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // First Page (|<)
                IconButton(
                    onClick = { onPageSelected(0) },
                    enabled = currentPage > 0
                ) {
                    Icon(
                        Icons.Default.FirstPage, 
                        contentDescription = "Première page",
                        tint = if (currentPage > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }
                
                // Prev Page (<) -- Restored
                IconButton(
                    onClick = { if (currentPage > 0) onPageSelected(currentPage - 1) },
                    enabled = currentPage > 0
                ) {
                    Icon(
                        Icons.Default.ChevronLeft, 
                        contentDescription = "Précédent",
                        tint = if (currentPage > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }

                Spacer(Modifier.width(4.dp))

                // Number Ribbon (Fixed Width to prevent overflow)
                Box(
                    modifier = Modifier
                        .width(150.dp) // Fits approx 3-4 items, allows buttons to stay on screen
                        .height(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LazyRow(
                        state = listState,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        contentPadding = PaddingValues(horizontal = 2.dp) // Fade illusion spacing
                    ) {
                        items(pages) { page ->
                            val isSelected = page == currentPage
                            val isNear = kotlin.math.abs(page - currentPage) <= 1
                            
                            Box(
                                modifier = Modifier
                                    .size(if (isSelected) 40.dp else 32.dp)
                                    .clip(if (isSelected) RoundedCornerShape(12.dp) else CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary 
                                        else Color.Transparent
                                    )
                                    .clickable { onPageSelected(page) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (page + 1).toString(),
                                    style = if (isSelected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary 
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = if(isNear) 1f else 0.6f)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))
                
                // Next Page (>) -- Restored
                IconButton(
                    onClick = { if (currentPage < totalPages - 1) onPageSelected(currentPage + 1) },
                    enabled = currentPage < totalPages - 1
                ) {
                    Icon(
                        Icons.Default.ChevronRight, 
                        contentDescription = "Suivant",
                        tint = if (currentPage < totalPages - 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }

                // Last Page (>|)
                IconButton(
                    onClick = { onPageSelected(totalPages - 1) },
                    enabled = currentPage < totalPages - 1
                ) {
                    Icon(
                        Icons.Default.LastPage, 
                        contentDescription = "Dernière page",
                        tint = if (currentPage < totalPages - 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }
            }
        }
    }
}
