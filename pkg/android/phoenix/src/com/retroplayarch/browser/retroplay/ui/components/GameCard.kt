package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.retroplayarch.browser.retroplay.GameItem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.retroplayarch.R

/**
 * GameCard - A standardized card representing a game in a grid or list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameCard(
    game: GameItem,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    titleOverride: String? = null,
    onClick: () -> Unit = {}
) {
    // State to track which candidate we are currently trying
    var candidateIndex by remember { mutableIntStateOf(0) }
    val candidates = (game.thumbnailCandidates + game.screenshotCandidates).distinct()
    val model = if (candidateIndex < candidates.size) candidates[candidateIndex] else null

    Card(
        onClick = onClick,
        modifier = modifier
            .width(160.dp)
            .wrapContentHeight(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column {
            // Game Artwork - Fixed width, dynamic height based on aspect ratio
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .background(Color.Black)
            ) {
                AsyncImage(
                    model = model,
                    contentDescription = game.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    contentScale = ContentScale.FillWidth,
                    placeholder = painterResource(id = R.drawable.ic_gamepad_24),
                    error = painterResource(id = R.drawable.ic_gamepad_24),
                    onError = {
                        if (candidateIndex < candidates.size - 1) {
                            candidateIndex++
                        }
                    }
                )
                
                // System Badge
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = game.system.replace("Nintendo - ", "").replace("Sega - ", ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (showTitle) {
                // Title Area with FIXED HEIGHT to prevent layout jumps
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp) // Room for exactly 2 lines (Compact)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = titleOverride ?: game.title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
