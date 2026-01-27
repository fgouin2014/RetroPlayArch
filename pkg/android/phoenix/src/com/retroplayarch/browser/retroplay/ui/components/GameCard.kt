package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.retroplayarch.browser.retroplay.GameItem

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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

    // Dynamic Color Extraction
    val initialColor = Color.Transparent
    var dynamicColor by remember { mutableStateOf(initialColor) }
    LaunchedEffect(model) {
        if (model != null) {
            val scheme = com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(model)
            if (scheme != null) {
                dynamicColor = Color(scheme.primary)
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "GameCardScale"
    )

    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .width(160.dp)
            .wrapContentHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (isPressed) 2f else 8f
                spotShadowColor = dynamicColor
                ambientShadowColor = dynamicColor
            },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.6.dp, dynamicColor.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 4.dp,
            pressedElevation = 1.dp
        )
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
                if (showTitle) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
                    ) {
                        Text(
                            text = titleOverride ?: game.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.2.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                
                // Save State Indicator (Badge Top-Right)
                if (game.hasSaveState) {
                    Surface(
                        color = Color(0xFF4CAF50).copy(alpha = 0.9f),
                        shape = RoundedCornerShape(bottomStart = 8.dp),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = "Has Save State",
                            tint = Color.White,
                            modifier = Modifier
                                .size(18.dp)
                                .padding(4.dp)
                        )
                    }
                }
            }
        }
    }
}
