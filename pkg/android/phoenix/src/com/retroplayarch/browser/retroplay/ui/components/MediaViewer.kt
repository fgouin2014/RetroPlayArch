package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage

/**
 * Fullscreen Immersive Media Viewer
 * Features:
 * - Horizontal Swipe (Pager)
 * - Pinch-to-Zoom & Pan (Canvas)
 * - Safe Gesture Handling (Swipe disabled when zoomed)
 * - Controls: Close (Top-Right), Reset Zoom (Bottom-Right)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaViewer(
    images: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    // Standard Fullscreen Dialog Properties
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false, // Fullscreen
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val pagerState = rememberPagerState(initialPage = initialIndex) { images.size }
            val scope = rememberCoroutineScope()
            
            // PAGER (Swipe Disabled, Programmatic Only)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = false // Disabled per user request
            ) { page ->
                ZoomableImage(
                    imageUrl = images[page],
                    modifier = Modifier.fillMaxSize()
                )
            }

            // CONTROLS OVERLAY
            
            // 1. Navigation Chevrons (Left / Right)
            if (images.size > 1) {
                // Previous
                if (pagerState.currentPage > 0) {
                     IconButton(
                        onClick = { 
                            scope.launch { 
                                pagerState.animateScrollToPage(pagerState.currentPage - 1) 
                            } 
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(16.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                     ) {
                         Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Prev", tint = Color.White)
                     }
                }
                
                // Next
                if (pagerState.currentPage < images.size - 1) {
                     IconButton(
                        onClick = { 
                            scope.launch { 
                                pagerState.animateScrollToPage(pagerState.currentPage + 1) 
                            } 
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(16.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                     ) {
                         Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next", tint = Color.White)
                     }
                }
            }

            // 2. Close Button (Top-Right)
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .statusBarsPadding()
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close",
                    tint = Color.White
                )
            }
            
            // Page Indicator (Bottom Center)
            if (images.size > 1) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp)
                        .navigationBarsPadding()
                )
            }
        }
    }
}

@Composable
fun ZoomableImage(
    imageUrl: String,
    modifier: Modifier = Modifier
) {
    // Zoom State
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    
    // Bounds Logic
    val maxScale = 3f
    val minScale = 1f
    
    Box(modifier = modifier) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(minScale, maxScale)
                        
                        // Only Pan if zoomed in (Prevent panning away the image when fit)
                        if (scale > 1f) {
                            val newOffset = offset + pan
                            // Simple bounds check could go here, but free pan is often better for inspection
                            offset = newOffset
                        } else {
                            offset = androidx.compose.ui.geometry.Offset.Zero
                        }
                    }
                }
        )
        
        // RESET ZOOM BUTTON (Bottom-Right)
        // Only visible when zoomed in
        AnimatedVisibility(
            visible = scale > 1.1f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .navigationBarsPadding()
        ) {
            FloatingActionButton(
                onClick = {
                    scale = 1f
                    offset = androidx.compose.ui.geometry.Offset.Zero
                },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(56.dp) // Standard FAB Size
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Reset Zoom")
            }
        }
    }
}
