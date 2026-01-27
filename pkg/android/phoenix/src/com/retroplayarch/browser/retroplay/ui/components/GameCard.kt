package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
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

    // --- NEW: Scale Animation ---
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        label = "ScaleAnimation"
    )

    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .width(160.dp)
            .wrapContentHeight()
            .graphicsLayer(scaleX = scale, scaleY = scale),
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

                // --- NEW: Glassmorphism Title Overlay ---
                if (showTitle) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                                )
                            )
                    ) {
                        Text(
                            text = titleOverride ?: game.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
