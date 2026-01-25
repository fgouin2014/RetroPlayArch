package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onSystemClick: (String) -> Unit = {}
) {
    Column {
        Text(
            text = "🎮 Systems",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        // Horizontal scrollable row for systems if we want 1 row, 
        // or a fixed height grid. Let's start with a simple flow-like row or grid.
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Chunked systems for 2 per row
            systems.chunked(3).forEach { rowSystems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowSystems.forEach { system ->
                        SystemCard(
                            system = system,
                            modifier = Modifier.weight(1f),
                            onClick = { onSystemClick(system.name) }
                        )
                    }
                    
                    // Fill empty spots with invisible boxes if row not full
                    repeat(3 - rowSystems.size) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun SystemCard(
    system: SystemItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val logoFile = GameDataManager.resolveConsoleLogo(context, system.logoHint, system.name)
    var useTextFallback by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(logoFile == null) }

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(80.dp)
            .clip(RoundedCornerShape(12.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            if (logoFile != null && !useTextFallback) {
                AsyncImage(
                    model = logoFile,
                    contentDescription = system.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    onError = {
                        useTextFallback = true
                    }
                )
            } else {
                Text(
                    text = system.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
