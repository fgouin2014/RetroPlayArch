package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import com.retroplayarch.browser.retroplay.ui.common.MediaStatus
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.retroplayarch.browser.retroplay.GameItem

/**
 * HeroGameBanner - A cinematic header for the Phoenix Dashboard.
 * Showcases the last played game with immersive visuals.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeroGameBanner(
    game: GameItem?,
    isRefreshing: Boolean = false,
    onClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onManualSync: () -> Unit = {},
    onToggleFavorite: (GameItem) -> Unit = {},
    onEdit: (GameItem) -> Unit = {},
    onAssignCore: (GameItem) -> Unit = {},
    onManageMedia: (GameItem) -> Unit = {},
    onRemoveFromHistory: (GameItem) -> Unit = {},
    onRepairMetadata: (GameItem) -> Unit = {},
    isFavorite: Boolean = false,
    refreshTrigger: Long = 0L,
    mediaStatuses: Map<com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType, MediaStatus> = emptyMap()
) {
    if (game == null) return

    val context = androidx.compose.ui.platform.LocalContext.current
    val thumbDir = remember(context) { com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context) }
    val sysDirs = remember(game.system) { listOfNotNull(game.mediaSystemRel, game.system).distinct() }
    val extensions = listOf(".png", ".webp", ".jpg", ".jpeg")

    val backgroundPath = remember(game.path, refreshTrigger) {
        val initial = game.saveStateThumbnailPath ?: listOf(game.screenshotPath, game.imagePath, game.titleScreenPath).firstOrNull { it.isNotEmpty() }
        if (initial != null && initial.isNotEmpty() && initial != com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK) {
            initial
        } else {
            // Try to find a screenshot as background if nothing resolved
            var found: String? = null
            game.screenshotCandidates.forEach { name ->
                sysDirs.forEach { sys ->
                    extensions.forEach { ext ->
                        val f = java.io.File(thumbDir, "$sys/Named_Snaps/$name$ext")
                        if (f.exists()) {
                            found = f.absolutePath
                            return@forEach
                        }
                    }
                }
            }
            found ?: com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK
        }
    }
    
    var menuExpanded by remember { mutableStateOf(false) }
    var mediaManagerGame by remember { mutableStateOf<GameItem?>(null) }

    Box {
        com.retroplayarch.browser.retroplay.ui.components.GameContextMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            game = game,
            isFavorite = isFavorite,
            onPlay = onClick,
            onToggleFavorite = { onToggleFavorite(game) },
            onEdit = { onEdit(game) },
            onAssignCore = { onAssignCore(game) },
            onManageMedia = { menuExpanded = false; mediaManagerGame = game },
            onRemoveFromHistory = { onRemoveFromHistory(game) },
            onRepairMetadata = { onRepairMetadata(game) }
        )

        if (mediaManagerGame != null) {
            MediaManagerDialog(
                game = mediaManagerGame!!,
                mediaStatuses = mediaStatuses,
                refreshTrigger = refreshTrigger,
                onDismiss = { mediaManagerGame = null },
                onDownloadSpecific = { _ ->
                    onManageMedia(mediaManagerGame!!)
                }
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuExpanded = true }
                ),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Black)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                
                // 1. Background Artwork (Optimized: No blur for performance)
                if (backgroundPath.isNotEmpty()) {
                    AsyncImage(
                        model = run {
                            val finalTrigger = maxOf(refreshTrigger, game.mediaRefreshTrigger)
                            val coilModel = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.toCoilModel(backgroundPath)
                            coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                .data(coilModel)
                                .apply {
                                    if (finalTrigger > 0L) {
                                        memoryCacheKey("${backgroundPath}_$finalTrigger")
                                        diskCacheKey("${backgroundPath}_$finalTrigger")
                                    }
                                }
                                .build()
                        },
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alpha = 0.5f // Dimmed for readability
                    )
                }

                // 2. Cinematic Gradient Overlay (Darker at top and bottom for controls)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.6f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.9f)
                                )
                            )
                        )
                )
 
                // 2.1 Top Controls (Integrated Header)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Branding Logo (Replaces TopAppBar Title)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onManualSync() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Text(
                                "🔥",
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        Text(
                            "PHOENIX",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        )
                        if (!isRefreshing) {
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
 
                    // Settings Icon (Replaces TopAppBar Action)
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.3f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Paramètres",
                            tint = Color.White
                        )
                    }
                }

                // 3. Content Layout
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Game Cover / Thumbnail (Small & Sharp)
                    var boxartIndex by remember(game.path) { mutableStateOf(0) }
                    Surface(
                        modifier = Modifier
                            .size(100.dp, 140.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        color = Color.DarkGray
                    ) {
                        AsyncImage(
                            model = run {
                                val resolvedCandidates = mutableListOf<String>()
                                val initial = listOfNotNull(game.imagePath, game.screenshotPath, game.titleScreenPath)
                                    .filter { it.isNotEmpty() && it != com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK }
                                
                                // Named Boxarts
                                game.thumbnailCandidates.forEach { name ->
                                    sysDirs.forEach { sys ->
                                        extensions.forEach { ext ->
                                            val f = java.io.File(thumbDir, "$sys/Named_Boxarts/$name$ext")
                                            if (f.exists()) resolvedCandidates.add(f.absolutePath)
                                        }
                                    }
                                }

                                val candidates = (initial + resolvedCandidates + listOf(com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK))
                                    .distinct()
                                    .filter { it.isNotEmpty() }

                                val base = if (boxartIndex < candidates.size) candidates[boxartIndex] else com.retroplayarch.browser.retroplay.GameDataManager.ASSET_FALLBACK
                                
                                val finalTrigger = maxOf(refreshTrigger, game.mediaRefreshTrigger)
                                val coilModel = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.toCoilModel(base)
                                coil.request.ImageRequest.Builder(context)
                                    .data(coilModel)
                                    .apply {
                                        if (finalTrigger > 0L) {
                                            memoryCacheKey("${base}_$finalTrigger")
                                            diskCacheKey("${base}_$finalTrigger")
                                        }
                                    }
                                    .build()
                            },
                            contentDescription = game.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            onError = {
                                // We don't have an easy way to know the candidates size here without re-calculating, 
                                // but we can safely increment if it's not fallback yet.
                                boxartIndex++
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Text Information
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (game.saveStateThumbnailPath != null) "DERNIÈRE PARTIE" else "CONTINUER",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 2.sp
                        )
                        
                        Text(
                            text = game.displayTitle,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = Color.White,
                            maxLines = 2
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = game.system.replace("Nintendo - ", "").replace("Sega - ", ""),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }

                    // Play FAB
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        tonalElevation = 8.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Reprendre",
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fallback Banner for Empty States.
 * Crucial for providing access to Settings/Scan when the library is empty.
 */
@Composable
fun EmptyStateBanner(
    onSettingsClick: () -> Unit,
    onManualSync: () -> Unit,
    onRequestPermissions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Background branding/gradient
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.8f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            )
                        )
                    )
            )

            // Header Row (Branding + Settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Branding
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onManualSync() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔥", modifier = Modifier.padding(end = 4.dp))
                    Text(
                        "PHOENIX",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                // Settings Button
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.3f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Paramètres",
                        tint = Color.White
                    )
                }
            }

            // Central Message
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Dashboard, 
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Bibliothèque Vide",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = "Ouvrez les paramètres pour scanner vos jeux",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
                
                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AUTORISER L'ACCÈS")
                }
            }
        }
    }
}
