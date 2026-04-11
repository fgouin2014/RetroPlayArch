package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.GameItem

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun GameCard(
    game: GameItem,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    showSystemBadge: Boolean = true,
    variant: GameCardVariant = GameCardVariant.Unlocked, // Default: Waterfall
    titleOverride: String? = null,
    refreshTrigger: Long = 0L,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {}
) {
    // State to track which candidate we are currently trying
    var candidateIndex by remember(game.path, game.imagePath, game.screenshotPath, game.titleScreenPath) { mutableIntStateOf(0) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val candidates = remember(game.path, game.imagePath, game.screenshotPath, game.titleScreenPath, refreshTrigger) {
        val thumbDir = com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context)
        val sysDirs = listOfNotNull(game.mediaSystemRel, game.system).distinct()
        val extensions = listOf(".png", ".webp", ".jpg", ".jpeg")

        // 1. Start with already resolved paths
        val initial = listOfNotNull(game.saveStateThumbnailPath, game.imagePath, game.screenshotPath, game.titleScreenPath)
            .filter { it.isNotEmpty() && it != com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK }

        // 2. Resolve candidates (filenames -> absolute paths)
        val resolvedCandidates = mutableListOf<String>()
        
        // Named Boxarts (Priority)
        game.thumbnailCandidates.forEach { name ->
            sysDirs.forEach { sys ->
                extensions.forEach { ext ->
                    val f = java.io.File(thumbDir, "$sys/Named_Boxarts/$name$ext")
                    if (f.exists()) resolvedCandidates.add(f.absolutePath)
                }
            }
        }

        // Named Snaps
        game.screenshotCandidates.forEach { name ->
            sysDirs.forEach { sys ->
                extensions.forEach { ext ->
                    val f = java.io.File(thumbDir, "$sys/Named_Snaps/$name$ext")
                    if (f.exists()) resolvedCandidates.add(f.absolutePath)
                }
            }
        }

        // Named Titles
        game.titleScreenCandidates.forEach { name ->
            sysDirs.forEach { sys ->
                extensions.forEach { ext ->
                    val f = java.io.File(thumbDir, "$sys/Named_Titles/$name$ext")
                    if (f.exists()) resolvedCandidates.add(f.absolutePath)
                }
            }
        }

        (initial + resolvedCandidates + listOf(com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK))
            .distinct()
            .filter { it.isNotEmpty() }
    }
    val model = if (candidateIndex < candidates.size) candidates[candidateIndex] else null

    // Dynamic Color Extraction
    val initialColor = MaterialTheme.colorScheme.surfaceVariant
    var dynamicColor by remember { mutableStateOf(initialColor) }
    LaunchedEffect(model) {
        if (model != null) {
            val scheme = com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(model.toString())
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

    // Layout Logic based on Variant
    val sizeModifier = when (variant) {
        GameCardVariant.Fixed -> Modifier.aspectRatio(0.8f) // Retro Style (Dashboard - Fixed)
        GameCardVariant.Masonry -> Modifier.fillMaxHeight().wrapContentWidth() // Dashboard - Variable Width
        else -> Modifier.wrapContentHeight() // Waterfall Style (Library)
    }

    val contentAlignment = if (variant == GameCardVariant.Fixed) Alignment.Center else Alignment.TopCenter
    val contentScale = when (variant) {
        GameCardVariant.Fixed -> ContentScale.Crop // Crop to fill 0.8 aspect ratio
        GameCardVariant.Masonry -> ContentScale.FillHeight // Scale by height, let width adjust
        else -> ContentScale.FillWidth // Waterfall
    }

    Card(
        modifier = modifier
            .then(if (variant != GameCardVariant.Masonry) Modifier.fillMaxWidth() else Modifier) // Only fill width if NOT masonry
            .then(sizeModifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (isPressed) 4f else 12f
                spotShadowColor = dynamicColor
                ambientShadowColor = dynamicColor
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material.ripple.rememberRipple(),
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = dynamicColor.copy(alpha = 0.15f) // Subtle tint of game color
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, dynamicColor.copy(alpha = 0.3f)),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 8.dp,
            pressedElevation = 2.dp
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            
            // 1. Dynamic Background Fill (Gradient)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                dynamicColor.copy(alpha = 0.3f),
                                Color.Black
                            )
                        )
                    )
            )

            // 2. Main Artwork

            AsyncImage(
                model = model?.let { path ->
                    val finalTrigger = maxOf(refreshTrigger, game.mediaRefreshTrigger)
                    val coilModel = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.toCoilModel(path.toString())
                    
                    coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                        .data(coilModel)
                        .apply {
                            if (finalTrigger > 0L) {
                                memoryCacheKey("${path}_$finalTrigger")
                                diskCacheKey("${path}_$finalTrigger")
                            }
                        }
                        .build()
                },
                contentDescription = game.displayTitle,
                modifier = Modifier
                    .then(if (variant == GameCardVariant.Unlocked) Modifier.fillMaxWidth().wrapContentHeight() else Modifier.fillMaxHeight()) // Unlocked = Waterfall
                    .padding(bottom = if (showTitle) 48.dp else 0.dp), // Space for text
                contentScale = contentScale,
                alignment = contentAlignment,
                placeholder = painterResource(id = R.drawable.ic_gamepad_24),
                error = painterResource(id = R.drawable.ic_gamepad_24),
                onError = {
                    if (candidateIndex < candidates.size - 1) {
                        candidateIndex++
                    }
                }
            )

            // 3. Information Overlay (Glassmorphism Gradient)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.6f),
                                Color.Black.copy(alpha = 0.9f)
                            )
                        )
                    )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    // Metadata Row (Badges) - NOW USES FLOWROW
                    FlowRow(
                        modifier = Modifier.padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Players Badge
                        val playersText = if (game.users.isNotEmpty()) {
                            // Clean up players text (e.g. "1-2" -> "1-2P")
                            val count = game.users.filter { it.isDigit() || it == '-' }
                            if (count.isNotEmpty()) "${count}P" else "N/A"
                        } else {
                            "N/A"
                        }
                        
                        MetadataBadge(
                            icon = Icons.Default.Person,
                            text = playersText,
                            color = MaterialTheme.colorScheme.error
                        )

                        // Year Badge
                        val yearText = if (game.releaseyear > 0) {
                            game.releaseyear.toString()
                        } else {
                            "N/A"
                        }
                        MetadataBadge(
                            icon = Icons.Default.CalendarToday,
                            text = yearText,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        
                        // Genre Badge (Shortened)
                        val genreText = if (game.genre.isNotEmpty()) {
                             game.genre.split(",").first().trim()
                        } else {
                            "N/A"
                        }
                        MetadataBadge(
                            icon = Icons.Default.Category,
                            text = genreText,
                            color = MaterialTheme.colorScheme.secondary
                        )

                        // Playtime Badge
                        if (game.runtimeTotalSeconds > 0 || game.playCount > 0) {
                            val hours = game.runtimeTotalSeconds / 3600
                            val minutes = (game.runtimeTotalSeconds % 3600) / 60
                            val timeText = if (hours > 0) "${hours}h" else "${minutes}m"
                            MetadataBadge(
                                icon = Icons.Default.Schedule,
                                text = timeText,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Arcade Content Badge (NEW)
                        if (game.arcadeButtons > 0) {
                            val orientationIcon = if (game.orientation.lowercase() == "vertical") "↕️" else "↔️"
                            Surface(
                                color = Color(0xFFFFA000).copy(alpha = 0.9f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$orientationIcon ${game.arcadeButtons}B",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp, 
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.Black,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Bootleg Badge (PHOENIX V38)
                        if (game.isBootleg) {
                            MetadataBadge(
                                icon = Icons.Default.Warning,
                                text = "BOOTLEG",
                                color = Color(0xFFD32F2F) // Material Red 700
                            )
                        }
                    }

                    // Title
                    if (showTitle) {
                        Text(
                            text = titleOverride ?: game.displayTitle,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    blurRadius = 4f
                                )
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White
                        )
                    }
                }
            }

            // 4. System Badge (Top Left - Floating)
            if (showSystemBadge) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(bottomEnd = 12.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = game.system.replace("Nintendo - ", "").replace("Sega - ", ""),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // 5. Save State Indicator (Top Right - Floating)
            if (game.hasSaveState) {
                Surface(
                    color = Color(0xFF4CAF50).copy(alpha = 0.9f),
                    shape = RoundedCornerShape(bottomStart = 12.dp),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = "Has Save State",
                        tint = Color.White,
                        modifier = Modifier
                            .size(24.dp)
                            .padding(6.dp)
                    )
                }
            }

            // 6. Favorite Indicator (Top Left - Floating Heart)
            if (game.isFavorite) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = "Favorite",
                    tint = Color(0xFFFF4081), // Vivid pink/red
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(24.dp)
                        .graphicsLayer {
                            // Subtle shadow for the heart
                            shadowElevation = 8f
                        }
                )
            }
        }
    }
}

enum class GameCardVariant { Unlocked, Fixed, Masonry }

@Composable
private fun MetadataBadge(
    icon: ImageVector,
    text: String,
    color: Color
) {
    Surface(
        color = color.copy(alpha = 0.9f), // High visibility background
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)) // Crisp border
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary, // Force readable icon
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp, 
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onPrimary, // Force readable text
                maxLines = 1
            )
        }
    }
}
