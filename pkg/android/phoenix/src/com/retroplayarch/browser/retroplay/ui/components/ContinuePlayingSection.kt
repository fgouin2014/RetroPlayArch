package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ui.components.GameCardVariant

/**
 * ContinuePlayingSection - A horizontally scrollable row of recently played games.
 */
@Composable
fun ContinuePlayingSection(
    games: List<GameItem>,
    onGameClick: (GameItem) -> Unit = {}
) {
    if (games.isEmpty()) return

    Column {
        SectionHeader(
            title = "🕒 Continuer",
            icon = Icons.Default.History,
            onHeaderClick = { /* Scroll to top? */ },
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        LazyRow(
            modifier = Modifier.height(280.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(horizontal = 0.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            items(games) { game ->
                // Format Total Runtime string
                val totalSec = game.runtimeTotalSeconds
                val hours = totalSec / 3600
                val minutes = (totalSec % 3600) / 60
                val seconds = totalSec % 60

                val runtimeText = if (hours > 0) {
                    "${hours}h ${minutes}m"
                } else if (minutes > 0) {
                    "${minutes}m"
                } else {
                    "${seconds}s"
                }

                GameCard(
                    game = game,
                    modifier = Modifier, // Let width adapt to content (Masonry)
                    titleOverride = "⏱ $runtimeText",
                    variant = GameCardVariant.Masonry,
                    onClick = { onGameClick(game) }
                )
            }
        }
    }
}
