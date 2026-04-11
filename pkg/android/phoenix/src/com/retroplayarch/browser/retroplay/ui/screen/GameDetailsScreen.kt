package com.retroplayarch.browser.retroplay.ui.screen

import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import coil.compose.AsyncImage
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ui.components.CoreSelectorDialog
import com.retroplayarch.browser.retroplay.ui.components.MetadataBadge
import com.retroplayarch.browser.retroplay.ui.components.SaveStateCard
import com.retroplayarch.browser.retroplay.ui.components.EnrichmentDialog
import com.retroplayarch.browser.retroplay.ui.components.EnrichmentSelectionDialog
import com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme
import com.retroplayarch.browser.retroplay.util.ArcadeHardwareResolver
import com.retroplayarch.browser.retroplay.util.HardwareProvider

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GameDetailsScreen(
    game: GameItem,
    viewModel: GameDetailsViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    onLaunchGame: (GameItem, String?) -> Unit = { _, _ -> },
    onInstallCoreClick: () -> Unit = {},
    onManageCheatsClick: (GameItem) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onConfigEditorClick: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var isQuickLoadExpanded by remember { mutableStateOf(false) }
    var showCoreDialog by remember { mutableStateOf(false) }
    var showOverlayDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showEnrichmentSelectionDialog by remember { mutableStateOf(false) }
    var selectedEnrichmentCandidate by remember { mutableStateOf<Map<String, Any>?>(null) }
    var showMediaManager by remember { mutableStateOf(false) }
    var showMissingDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel.uiEvents) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is com.retroplayarch.browser.retroplay.ui.common.UiEvent.ShowSnackbar -> {
                    val message = event.message ?: event.messageRes?.let { context.getString(it) } ?: ""
                    if (message.isNotEmpty()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(message)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(uiState.isFileMissing) {
        if (uiState.isFileMissing) {
            showMissingDialog = true
        }
    }

    LaunchedEffect(game) {
        viewModel.loadGame(context, game)
    }

    val theme = uiState.dynamicTheme
    
    // Clear selection on back navigation (System Back)
    BackHandler {
        onBackClick()
    }

    RetroPlayTheme(dynamicColorScheme = theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            val primaryColor = MaterialTheme.colorScheme.primary
            val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

            Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 8.dp
            ) {
                Box(
                    modifier = Modifier
                        .padding(16.dp)
                        .navigationBarsPadding()
                ) {
                    Button(
                        onClick = { 
                            val currentGame = uiState.game ?: game
                            val finalCorePath = if (uiState.selectedCorePath.isNotEmpty()) uiState.selectedCorePath else currentGame.corePath
                            onLaunchGame(currentGame.copy(corePath = finalCorePath, coreName = uiState.selectedCoreName), null) 
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .graphicsLayer {
                                shadowElevation = 12f
                                spotShadowColor = primaryColor
                                ambientShadowColor = primaryColor
                            },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryColor,
                            contentColor = onPrimaryColor
                        ),
                        shape = RoundedCornerShape(16.dp),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.btn_play), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    ) { padding ->
        // Viewer State
        var showMediaViewer by remember { mutableStateOf(false) }
        var initialViewerIndex by remember { mutableStateOf(0) }
        
        // Build Image List for Viewer & Display
        val viewerImages = remember(game, uiState.refreshTrigger, uiState.thumbnailsDir) {
            val thumbDir = uiState.thumbnailsDir
            if (thumbDir.isEmpty()) return@remember emptyList<String>()

            val sysDirs = listOfNotNull(game.mediaSystemRel, game.system).distinct()
            val extensions = listOf(".png", ".webp", ".jpg", ".jpeg")
            
            // 1. Resolve Screenshots (Prioritized for Gallery)
            val screenshots = game.screenshotCandidates.mapNotNull { candidate ->
                sysDirs.firstNotNullOfOrNull { sys ->
                    extensions.firstNotNullOfOrNull { ext ->
                        val f = File(thumbDir, "$sys/Named_Snaps/$candidate$ext")
                        if (f.exists()) f.absolutePath else null
                    }
                }
            }

            // 2. Resolve Title Screens
            val titles = game.titleScreenCandidates.mapNotNull { candidate ->
                sysDirs.firstNotNullOfOrNull { sys ->
                    extensions.firstNotNullOfOrNull { ext ->
                        val f = File(thumbDir, "$sys/Named_Titles/$candidate$ext")
                        if (f.exists()) f.absolutePath else null
                    }
                }
            }

            // 3. Resolve Boxarts
            val boxarts = game.thumbnailCandidates.mapNotNull { candidate ->
                sysDirs.firstNotNullOfOrNull { sys ->
                    extensions.firstNotNullOfOrNull { ext ->
                        val f = File(thumbDir, "$sys/Named_Boxarts/$candidate$ext")
                        if (f.exists()) f.absolutePath else null
                    }
                }
            }

            // Combine and Dedup (Screenshots -> Titles -> Boxarts layout order)
            (screenshots + titles + boxarts).distinct()
        }

        // Display State for Header (Screenshots)
        var screenshotIndex by remember(game.path, uiState.refreshTrigger) { mutableIntStateOf(0) }
        val screenshotCandidates = game.screenshotCandidates.filter { it.isNotEmpty() }.distinct()
        val currentScreenshot = if (screenshotIndex < screenshotCandidates.size) {
            screenshotCandidates[screenshotIndex]
        } else {
            // Screen fallback: Screenshot -> TitleScreen -> Boxart (first found)
            listOf(game.screenshotPath, game.titleScreenPath, game.imagePath).firstOrNull { it.isNotEmpty() } ?: ""
        }

        // Display State for Card (Boxart)
        var boxartIndex by remember(game.path, uiState.refreshTrigger) { mutableIntStateOf(0) }
        val boxartCandidates = game.thumbnailCandidates.filter { it.isNotEmpty() }.distinct()
        val currentBoxart = if (boxartIndex < boxartCandidates.size) {
            boxartCandidates[boxartIndex] 
        } else {
            // Boxart fallback: Boxart -> TitleScreen -> Screenshot (first found)
            listOf(game.imagePath, game.titleScreenPath, game.screenshotPath).firstOrNull { it.isNotEmpty() } ?: ""
        }

        if (showMediaViewer && viewerImages.isNotEmpty()) {
            com.retroplayarch.browser.retroplay.ui.components.MediaViewer(
                images = viewerImages,
                initialIndex = initialViewerIndex,
                onDismiss = { showMediaViewer = false }
            )
        }

        // PARALLAX IMPLEMENTATION
        val scrollState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val headerHeight = 420.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background) // Base color for over-scroll
        ) {
            // LAYER 1: SCREENSHOT (Background, moves slower)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .graphicsLayer {
                        translationY = -scrollState.firstVisibleItemScrollOffset * 0.5f 
                        alpha = 1f - (scrollState.firstVisibleItemScrollOffset / (headerHeight.toPx() * 1.5f)).coerceIn(0f, 1f)
                    }
                    // No padding on top, fill the whole area behind title
            ) {
                 // SCREENSHOT
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                                    // PHOENIX: Directly resolve current path for viewer lookup
                                    val thumbDir = uiState.thumbnailsDir
                                    val sysDirs = listOfNotNull(game.mediaSystemRel, game.system).distinct()
                                    val extensions = listOf(".png", ".webp", ".jpg", ".jpeg")
                                    
                                    val resolvedScreenshot = if (currentScreenshot.startsWith("/")) currentScreenshot else {
                                        sysDirs.firstNotNullOfOrNull { sys ->
                                            extensions.firstNotNullOfOrNull { ext ->
                                                val f = File(thumbDir, "$sys/Named_Snaps/$currentScreenshot$ext")
                                                if (f.exists()) f.absolutePath else null
                                            }
                                        } ?: ""
                                    }

                                    val idx = if (resolvedScreenshot.isNotEmpty()) viewerImages.indexOf(resolvedScreenshot) else -1
                                    if (idx >= 0) {
                                        initialViewerIndex = idx
                                        showMediaViewer = true
                                    }
                        }
                ) {
                   AsyncImage(
                        model = if (currentScreenshot.isNotEmpty()) {
                                                        val coilModel = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.toCoilModel(currentScreenshot)
                            coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                .data(coilModel)
                                .apply {
                                    if (uiState.refreshTrigger > 0L) {
                                        memoryCacheKey("${currentScreenshot}_${uiState.refreshTrigger}")
                                        diskCacheKey("${currentScreenshot}_${uiState.refreshTrigger}")
                                    }
                                }
                                .build()
                        } else currentScreenshot,
                        contentDescription = stringResource(R.string.label_diag_thumbnails),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Transparent),
                        contentScale = ContentScale.Crop, // Full Bleed
                        error = painterResource(id = R.drawable.ic_image_24),
                        onError = {
                            if (screenshotIndex < screenshotCandidates.size) {
                                screenshotIndex++
                            }
                        }
                    )

                    // Gradient Scrim for text readability
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.3f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.6f) // Darker at bottom for potential future text
                                    )
                                )
                            )
                    )

                     if (currentBoxart.isEmpty() || (boxartCandidates.isEmpty() && game.imagePath.isEmpty())) {
                          Button(
                              onClick = { showMediaManager = true },
                              modifier = Modifier.align(Alignment.Center),
                              colors = ButtonDefaults.buttonColors(containerColor = primaryColor.copy(alpha = 0.8f))
                          ) {
                              Icon(Icons.Default.Download, contentDescription = null)
                              Spacer(Modifier.width(8.dp))
                              Text(stringResource(R.string.btn_media))
                          }
                      }
                }
            }

            // LAYER 3: TITLE (Parallax "Descending" Effect)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .graphicsLayer {
                        // Moves UP faster than the background (0.75f vs 0.5f), 
                        // creating a "climbing" effect where it rises towards the center.
                        translationY = -scrollState.firstVisibleItemScrollOffset * 0.75f 
                        alpha = 1f - (scrollState.firstVisibleItemScrollOffset / (headerHeight.toPx() * 0.8f)).coerceIn(0f, 1f)
                    }
            ) {
                Text(
                    text = game.displayTitle,
                    style = MaterialTheme.typography.headlineLarge.merge(
                        androidx.compose.ui.text.TextStyle(
                            fontWeight = FontWeight.Black,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            color = Color.White,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 1f),
                                offset = Offset(4f, 4f),
                                blurRadius = 8f
                            )
                        )
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 24.dp, vertical = 24.dp)
                        .fillMaxWidth(0.9f)
                )
            }

            // 2. SCROLLABLE BODY
            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                // 1. HEADER SPACER (Integrated into Scroll)
                item { Spacer(modifier = Modifier.height(headerHeight)) }

                // Main Content (Opaque Surface)
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxWidth(),
                        // Add shadow or rounded top corners for visual separation
                        shadowElevation = 0.dp
                    ) {
                        Column {
                            // 3. BADGES
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                maxItemsInEachRow = 3
                            ) {
                                val genreText = if (game.genre.isNotEmpty()) game.genre.split(",").first().trim() else stringResource(R.string.btn_none)
                                DetailBadge(icon = Icons.Default.Category, text = genreText, color = primaryColor)

                                // Franchise (Phoenix V39)
                                if (game.franchise.isNotEmpty()) {
                                    DetailBadge(icon = Icons.Default.AutoStories, text = game.franchise, color = Color(0xFFFF9800))
                                }

                                // Bootleg / Clone (Phoenix V39)
                                if (game.isBootleg) {
                                    DetailBadge(icon = Icons.Default.Warning, text = stringResource(R.string.label_bootleg), color = MaterialTheme.colorScheme.error)
                                }


                                // Players
                                val usersText = if (game.users.isNotEmpty()) {
                                     val count = game.users.filter { it.isDigit() || it == '-' }
                                     if (count.isNotEmpty()) "${count}P" else "N/A"
                                } else "N/A"
                                DetailBadge(icon = Icons.Default.Person, label = stringResource(R.string.label_players), text = usersText, color = primaryColor)

                                // Released
                                val yearText = if (game.releaseyear > 0) game.releaseyear.toString() else "N/A"
                                DetailBadge(icon = Icons.Default.CalendarToday, label = stringResource(R.string.label_released), text = yearText, color = primaryColor)

                                // Arcade Buttons
                                if (game.arcadeButtons > 0) {
                                    DetailBadge(icon = Icons.Default.VideogameAsset, text = "${game.arcadeButtons} ${stringResource(R.string.label_btns_suffix)}", color = Color(0xFFAA00FF))
                                }

                                 // Orientation
                                 if (game.orientation.isNotEmpty()) {
                                      DetailBadge(
                                          icon = if (game.orientation.contains("Vertical", ignoreCase = true)) Icons.Default.StayCurrentPortrait else Icons.Default.StayCurrentLandscape,
                                          text = game.orientation.uppercase(),
                                          color = Color(0xFF00C853)
                                      )
                                 }

                                // Resolution
                                if (game.resolution.isNotEmpty() && game.resolution != "Unknown") {
                                    DetailBadge(icon = Icons.Default.AspectRatio, text = game.resolution, color = Color(0xFF00B0FF))
                                }
                            }

                            // 3.5 HARDWARE INSIGHTS (IF AVAILABLE)
                            val isArcadeGame = game.systemCategory.startsWith("ARCADE") ||
                                game.system.contains("Arcade", ignoreCase = true) ||
                                game.system.contains("MAME", ignoreCase = true) ||
                                game.system.contains("FBNeo", ignoreCase = true) ||
                                game.system.contains("FinalBurn", ignoreCase = true)

                            // Extract just "sf2ce" from "/storage/.../mame/sf2ce.zip"
                            val romBaseName = game.path
                                .substringAfterLast("/")
                                .substringAfterLast("\\")
                                .substringBeforeLast(".")

                            val resolvedBoard = if (isArcadeGame) {
                                ArcadeHardwareResolver.resolve(romBaseName, game.developer, game.name, game.genre)
                            } else null

                            val specs = HardwareProvider.getSpecsForBoard(resolvedBoard) ?: HardwareProvider.getSpecsForSystem(game.system)

                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.5f))

                            // 4. MEDIA CARD
                             OutlinedCard(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                        .fillMaxWidth(),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(12.dp)
                                            .height(IntrinsicSize.Min),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        // Boxart
                                        Card(
                                            modifier = Modifier
                                                .width(100.dp)
                                                .aspectRatio(0.7f)
                                                .clickable {
                                                    // PHOENIX: Directly resolve current path for viewer lookup
                                                    val thumbDir = uiState.thumbnailsDir
                                                    val sysDirs = listOfNotNull(game.mediaSystemRel, game.system).distinct()
                                                    val extensions = listOf(".png", ".webp", ".jpg", ".jpeg")
                                                    
                                                    val resolvedBoxart = if (currentBoxart.startsWith("/")) currentBoxart else {
                                                        sysDirs.firstNotNullOfOrNull { sys ->
                                                            extensions.firstNotNullOfOrNull { ext ->
                                                                val f = File(thumbDir, "$sys/Named_Boxarts/$currentBoxart$ext")
                                                                if (f.exists()) f.absolutePath else null
                                                            }
                                                        } ?: ""
                                                    }

                                                    val idx = if (resolvedBoxart.isNotEmpty()) viewerImages.indexOf(resolvedBoxart) else -1
                                                    if (idx >= 0) {
                                                        initialViewerIndex = idx
                                                        showMediaViewer = true
                                                    }
                                                },
                                            shape = RoundedCornerShape(8.dp),
                                            elevation = CardDefaults.cardElevation(4.dp)
                                        ) {
                                            AsyncImage(
                                                model = if (currentBoxart.isNotEmpty()) {
                                                    val coilModel = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.toCoilModel(currentBoxart)
                                                    coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                                        .data(coilModel)
                                                        .apply {
                                                            if (uiState.refreshTrigger > 0L) {
                                                                memoryCacheKey("${currentBoxart}_${uiState.refreshTrigger}")
                                                                diskCacheKey("${currentBoxart}_${uiState.refreshTrigger}")
                                                            }
                                                        }
                                                        .build()
                                                } else currentBoxart,
                                                contentDescription = "Boxart",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.FillBounds,
                                                error = painterResource(id = R.drawable.ic_gamepad_24),
                                                onError = {
                                                    if (boxartIndex < boxartCandidates.size) {
                                                        boxartIndex++
                                                    }
                                                }
                                            )
                                        }
                                        
                                        // Description
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stringResource(R.string.label_synopsis), style = MaterialTheme.typography.labelMedium, color = primaryColor)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = game.description.ifEmpty { stringResource(R.string.msg_no_description) },
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                    lineHeight = 16.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 8,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            
                            // 5. METADATA ROW (Consolidated)
                            val displayCompany = if (game.developer == game.publisher || game.publisher.isEmpty()) {
                                game.developer
                            } else if (game.developer.isEmpty()) {
                                game.publisher
                            } else {
                                "${game.developer} • ${game.publisher}"
                            }

                            if (displayCompany.isNotEmpty()) {
                                 Surface(
                                    modifier = Modifier
                                         .fillMaxWidth()
                                         .padding(horizontal = 24.dp, vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(8.dp)
                                 ) {
                                     Row(
                                         modifier = Modifier.padding(8.dp),
                                         horizontalArrangement = Arrangement.Center,
                                         verticalAlignment = Alignment.CenterVertically
                                     ) {
                                         Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                                         Spacer(Modifier.width(12.dp))
                                         Text(
                                             text = displayCompany,
                                             style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                             color = MaterialTheme.colorScheme.onSurface,
                                             textAlign = TextAlign.Center
                                         )
                                     }
                                 }
                             }

                            // 6. HARDWARE INSIGHTS
                            if (specs != null) {
                                Spacer(Modifier.height(8.dp))
                                HardwareInsightsCard(specs = specs, primaryColor = primaryColor)
                                Spacer(Modifier.height(8.dp))
                            }

                            // 7. CORE SELECTOR
                             Surface(
                                onClick = { 
                                    viewModel.refreshCompatibleCores(context)
                                    showCoreDialog = true 
                                },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp)
                                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.5f)), RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                     Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Memory, contentDescription = null, tint = primaryColor)
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(stringResource(R.string.label_emulation_core), style = MaterialTheme.typography.labelSmall, color = primaryColor)
                                            Text(
                                                text = uiState.selectedCoreName.ifEmpty { stringResource(R.string.label_default_auto) },
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                            )
                                        }
                                    }
                                    
                                    // Check if Core Exists
                                    val coreFile = File(uiState.selectedCorePath)
                                    val isCoreMissing = uiState.selectedCorePath.isNotEmpty() && !coreFile.exists()

                                    if (isCoreMissing) {
                                        TextButton(
                                            onClick = { onInstallCoreClick() },
                                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier.height(24.dp)
                                        ) {
                                            Text(stringResource(R.string.btn_install), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            // 7. GAME OPTIONS (Overrides)
                             Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 0.dp)
                                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.5f)), RoundedCornerShape(12.dp))
                            ) {
                                Column {
                                    // 7a. Auto-Save Toggle
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.Save, contentDescription = null, tint = primaryColor)
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(stringResource(R.string.label_game_overrides), style = MaterialTheme.typography.labelSmall, color = primaryColor)
                                                Text(
                                                    text = stringResource(R.string.label_auto_save),
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                                )
                                                Text(
                                                    text = stringResource(R.string.desc_auto_save),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = uiState.isAutoSaveEnabled,
                                            onCheckedChange = { viewModel.toggleAutoSave(context) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = primaryColor,
                                                checkedTrackColor = primaryColor.copy(alpha = 0.5f)
                                            )
                                        )
                                    }

                                    // 7b. Auto-Load Toggle (Conditional)
                                    AnimatedVisibility(
                                        visible = uiState.isAutoSaveEnabled,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Column {
                                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                            Row(
                                                modifier = Modifier.padding(16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Default.SettingsBackupRestore, contentDescription = null, tint = primaryColor)
                                                    Spacer(Modifier.width(12.dp))
                                                    Column {
                                                        Text(
                                                            text = stringResource(R.string.label_auto_load),
                                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                                        )
                                                        Text(
                                                            text = stringResource(R.string.desc_auto_load),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Switch(
                                                    checked = uiState.isAutoLoadEnabled,
                                                    onCheckedChange = { viewModel.toggleAutoLoad(context) },
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = primaryColor,
                                                        checkedTrackColor = primaryColor.copy(alpha = 0.5f)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 8. QUICK LOAD (Was 7)
                            if (uiState.saveStates.isNotEmpty()) {
                                ElevatedCard(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                        .fillMaxWidth(),
                                     colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                     Column {
                                         Row(
                                             modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { isQuickLoadExpanded = !isQuickLoadExpanded }
                                                .padding(16.dp),
                                             verticalAlignment = Alignment.CenterVertically,
                                             horizontalArrangement = Arrangement.SpaceBetween
                                         ) {
                                             Row(verticalAlignment = Alignment.CenterVertically) {
                                                 Icon(Icons.Default.Save, contentDescription = null, tint = primaryColor)
                                                 Spacer(Modifier.width(8.dp))
                                                 Text(stringResource(R.string.label_quick_load), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                                 Spacer(Modifier.width(8.dp))
                                                 Badge(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                                    Text(uiState.saveStates.size.toString())
                                                 }
                                             }
                                             Icon(
                                                 imageVector = if (isQuickLoadExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                 contentDescription = null
                                             )
                                         }
                                         
                                         if (isQuickLoadExpanded) {
                                             HorizontalDivider()
                                             Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                                 uiState.saveStates.forEach { state ->
                                                     SaveStateCard(
                                                         saveState = state,
                                                         modifier = Modifier.padding(vertical = 4.dp),
                                                         onClick = { onLaunchGame(game, state.path) }
                                                     )
                                                 }
                                             }
                                         }
                                     }
                                }
                            }

                            // 8. ACTIONS CARD
                            var showGallery by remember { mutableStateOf(false) }
                            // showCheatDialog removed (Phase 53)
                            var showSaveDialog by remember { mutableStateOf(false) }

                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                     FilledTonalButton(
                                        onClick = { 
                                            // PHOENIX: Scroll to the inline gallery instead of just a dialog
                                            scope.launch {
                                                // Find the index of the "GALLERY" key
                                                scrollState.animateScrollToItem(index = 2) // Rough fallback for "8.5" item
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                                            Text(stringResource(R.string.btn_gallery), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    
                                     FilledTonalButton(
                                        onClick = { onManageCheatsClick(game) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Default.Build, contentDescription = null)
                                            Text(stringResource(R.string.btn_cheats), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    
                                     FilledTonalButton(
                                        onClick = { showSaveDialog = true },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                                            Text(stringResource(R.string.btn_saves), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                            }
                                if (showGallery) {
                                    GalleryDialog(
                                        screenshots = viewerImages,
                                        onDismiss = { showGallery = false }
                                    )
                                }

                                if (showSaveDialog) {
                                     SaveBrowserDialog(
                                        gamePath = game.path,
                                        gameTitle = game.displayTitle,
                                        coreFileName = uiState.selectedCoreName,
                                        onDismiss = { showSaveDialog = false }
                                    )
                                }
                            } // End Column (306)
                        } // End Surface (300)
                    } // End item (299)
                    
                    // 8.5 INLINE GALLERY (Restored)
                    if (viewerImages.size > 1) {
                        item(key = "GALLERY_SECTION") {
                            GalleryRow(
                                images = viewerImages,
                                onImageClick = { idx ->
                                    initialViewerIndex = idx
                                    showMediaViewer = true
                                },
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                            
                    // 9. DIAGNOSTICS
                    item {
                        var showDiagnostics by remember { mutableStateOf(false) }
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            TextButton(
                                onClick = { showDiagnostics = !showDiagnostics },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = if (showDiagnostics) "[-] MASQUER LES DIAGNOSTICS" else "[+] AFFICHER LES DIAGNOSTICS", 
                                    style = MaterialTheme.typography.labelSmall, 
                                    color = primaryColor
                                )
                            }
                            
                            AnimatedVisibility(
                                visible = showDiagnostics,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha=0.3f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("DIAGNOSTICS DU JEU", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = primaryColor)
                                        Text("SYSTÈME: ${game.system}", style = MaterialTheme.typography.labelSmall)
                                        Text("CHEMIN: ${game.path}", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                                        Text("MD5: ${game.md5}", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                                        Spacer(Modifier.height(8.dp))
                                        Text("CANDIDATS THUMBNAILS:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        game.thumbnailCandidates.forEach { candidate ->
                                            val exists = if (uiState.thumbnailsDir.isEmpty()) false else {
                                                val sysDirs = listOfNotNull(game.mediaSystemRel, game.system).distinct()
                                                sysDirs.any { sys ->
                                                    listOf("Named_Boxarts", "Named_Snaps", "Named_Titles").any { sub ->
                                                        listOf(".png", ".webp", ".jpg", ".jpeg").any { ext ->
                                                            java.io.File(uiState.thumbnailsDir, "$sys/$sub/$candidate$ext").exists()
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                text = (if (exists) "[OK] " else "[KO] ") + candidate, 
                                                style = MaterialTheme.typography.bodySmall, 
                                                fontSize = 10.sp,
                                                color = if (exists) Color.Green else Color.Red
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } // End Diagnostics item
                    
                    item {
                        Spacer(modifier = Modifier.height(100.dp))
                    }
                } // End LazyColumn

            // Z-INDEX FIX: Overlay Buttons (Top of everything)
            // Back & Actions Row (Top Aligned, Floating)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 0.dp)
                    .statusBarsPadding()
                    .align(Alignment.TopCenter), // Explicit alignment in Root Box
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = Color.White, modifier = Modifier.shadow(8.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.toggleFavorite(context) }) {
                        Icon(
                            if (uiState.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = stringResource(R.string.favorites),
                            tint = if (uiState.isFavorite) Color.Red else Color.White,
                            modifier = Modifier.shadow(8.dp)
                        )
                    }
                    
                    var showSettingsMenu by remember { mutableStateOf(false) }
                    
                    Box {
                        IconButton(onClick = { showSettingsMenu = true }) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings), tint = Color.White, modifier = Modifier.shadow(8.dp))
                        }
                        DropdownMenu(
                            expanded = showSettingsMenu,
                            onDismissRequest = { showSettingsMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Sélecteur d'Overlay") },
                                leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                                onClick = {
                                    showSettingsMenu = false
                                    showOverlayDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Éditer Métadonnées") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    showSettingsMenu = false
                                    showEditDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Gérer les Médias") },
                                leadingIcon = { Icon(Icons.Default.PermMedia, contentDescription = null) },
                                onClick = {
                                    showSettingsMenu = false
                                    showMediaManager = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Éditeur de Configuration") },
                                leadingIcon = { Icon(Icons.Default.Build, contentDescription = null) },
                                onClick = {
                                    showSettingsMenu = false
                                    // RA uses the ROM filename without extension for overrides
                                    val coreId = com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, uiState.selectedCoreName.ifEmpty { game.coreName })
                                    val romFile = java.io.File(game.path)
                                    val configName = romFile.nameWithoutExtension
                                    val configPath = android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch/config/$coreId/$configName.cfg"
                                    onConfigEditorClick(configPath)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Paramètres Phoenix") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    showSettingsMenu = false
                                    onSettingsClick()
                                }
                            )
                        }
                    }
                }
            }
            
            if (showEnrichmentSelectionDialog && selectedEnrichmentCandidate != null) {
                EnrichmentSelectionDialog(
                    currentGame = game,
                    candidate = selectedEnrichmentCandidate!!,
                    onConfirm = { selectedFields ->
                        viewModel.applyEnrichment(context, selectedEnrichmentCandidate!!, selectedFields)
                        showEnrichmentSelectionDialog = false
                        selectedEnrichmentCandidate = null
                    },
                    onDismiss = { 
                        showEnrichmentSelectionDialog = false 
                        selectedEnrichmentCandidate = null
                    }
                )
            }
        } // End Box (183)
    } // End Scaffold (95)

        // PHOENIX: Overlays outside Scaffold to cover Bars
        if (showCoreDialog) {
            CoreSelectorDialog(
                compatibleCores = uiState.compatibleCores,
                currentCore = uiState.selectedCorePath,
                onDismiss = { showCoreDialog = false },
                onCoreSelected = { corePath, coreName, _ ->
                    viewModel.setCore(context, corePath, coreName, false)
                    showCoreDialog = false
                },
                onInstallCoreClick = {
                    showCoreDialog = false
                    onInstallCoreClick()
                },
            )
        }

        if (showOverlayDialog) {
            com.retroplayarch.browser.retroplay.ui.screen.OverlaySelectorDialog(
                onDismiss = { showOverlayDialog = false },
                target = com.retroplayarch.browser.retroplay.ui.screen.OverlayTarget.GAME,
                coreName = uiState.selectedCorePath.ifEmpty { game.corePath },
                systemName = game.system,
                romPath = game.path
            )
        }

        if (showEditDialog) {
            com.retroplayarch.browser.retroplay.ui.components.MetadataEditOverlay(
                game = game, 
                onDismiss = { showEditDialog = false },
                onConfirm = { updatedGame ->
                    viewModel.updateMetadata(context, updatedGame)
                    showEditDialog = false
                },
                onSearch = { q, s, f, sid, m, c -> viewModel.searchMetadataOnline(q, s, f, sid, m, c) },

                onAuto = { query -> viewModel.scrapeMetadata(context, game, query) }
            )
        }
        if (showMediaManager) {
            com.retroplayarch.browser.retroplay.ui.components.MediaManagerDialog(
                game = uiState.game ?: game,
                mediaStatuses = uiState.mediaStatuses,
                refreshTrigger = uiState.refreshTrigger,
                onDismiss = { showMediaManager = false },
                onDownloadSpecific = { types ->
                    viewModel.downloadSpecificMedia(context, types)
                },
                onSelectLocal = { type ->
                    viewModel.openMediaPicker(uiState.game ?: game, type)
                },
                onClearLocal = { type ->
                    viewModel.clearMedia(context, uiState.game ?: game, type)
                }
            )
        }

        uiState.pickerState?.let { picker ->
            com.retroplayarch.browser.retroplay.ui.components.ThumbnailPicker(
                systemName = picker.game.system,
                thumbnailType = picker.type,
                onDismiss = { viewModel.closeMediaPicker() },
                onFileSelected = { path ->
                    viewModel.updateMediaFromPicker(context, path)
                }
            )
        }

        if (showMissingDialog) {
            AlertDialog(
                onDismissRequest = { showMissingDialog = false },
                icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                title = { Text(stringResource(R.string.dialog_missing_title)) },
                text = { 
                    Text(stringResource(R.string.dialog_missing_message)) 
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteGameEntry(context)
                            showMissingDialog = false
                            onBackClick() // Close screen after deletion
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(stringResource(R.string.btn_delete_phoenix))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showMissingDialog = false }) {
                        Text(stringResource(R.string.btn_keep_entry))
                    }
                }
            )
        }
    } // End root Box
} // End RetroPlayTheme
} // End GameDetailsScreen

@Composable
private fun DetailBadge(
    icon: ImageVector,
    text: String,
    label: String? = null,
    color: Color
) {
    Surface(
        color = color.copy(alpha = 0.95f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)) // Defined border
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary, // Force readable icon
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            if (label != null) {
                Text(
                    text = label.uppercase() + " : ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp, 
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.2f),
                        offset = Offset(1f, 1f),
                        blurRadius = 2f
                    )
                ),
                color = MaterialTheme.colorScheme.onPrimary, // Force readable text
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GalleryRow(
    images: List<String>,
    onImageClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.label_gallery_title, images.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        )
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(images.size) { index ->
                Card(
                    modifier = Modifier
                        .width(200.dp)
                        .aspectRatio(1.33f) // 4:3 default
                        .clickable { onImageClick(index) },
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    AsyncImage(
                        model = images[index], // Already absolute paths now
                        contentDescription = "Screenshot $index",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
    }
}

@Composable
fun HardwareInsightsCard(specs: HardwareProvider.HardwareSpecs, primaryColor: Color) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.DeveloperBoard, 
                    contentDescription = null, 
                    tint = primaryColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "HARDWARE INSIGHTS",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    ),
                    color = primaryColor
                )
            }
            
            Spacer(Modifier.height(12.dp))
            
            Text(
                text = specs.boardName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(Modifier.height(8.dp))
            
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HardwareSpecRow(label = "CPU", value = specs.cpu)
                if (specs.gpu != "N/A") HardwareSpecRow(label = "GPU", value = specs.gpu)
                if (specs.ram != "N/A") HardwareSpecRow(label = "RAM", value = specs.ram)
                if (specs.sound != "N/A") HardwareSpecRow(label = "AUDIO", value = specs.sound)
                if (specs.resolution != "N/A") HardwareSpecRow(label = "RES", value = specs.resolution)
            }
        }
    }
}

@Composable
fun HardwareSpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
