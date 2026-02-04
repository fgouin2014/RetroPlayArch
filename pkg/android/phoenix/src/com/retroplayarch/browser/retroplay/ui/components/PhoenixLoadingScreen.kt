package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retroplayarch.R

@Composable
fun PhoenixLoadingScreen(
    message: String = "Refreshing Library...",
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "LoadingAnimation")
    
    // 1. Background Gradient Animation (Slow shifting)
    val colorShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ColorShift"
    )

    // 2. Pulse Animation for the Logo
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseScale"
    )

    // 3. Shimmer Effect for Text
    val shimmerAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ShimmerAlpha"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val bgStart = Color(0xFF080212)
    val bgEnd = Color(0xFF1A0A33)
    
    // Interpolated background color for subtle shift
    val currentBgEnd = Color(
        red = bgEnd.red * colorShift + bgStart.red * (1 - colorShift),
        green = bgEnd.green * colorShift + bgStart.green * (1 - colorShift),
        blue = bgEnd.blue * colorShift + bgStart.blue * (1 - colorShift),
        alpha = 1f
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(currentBgEnd, bgStart),
                    radius = 2000f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Hero Icon (Pulsating)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.scale(pulseScale)
            ) {
                // Glow effect behind icon
                Surface(
                    modifier = Modifier.size(140.dp),
                    shape = CircleShape,
                    color = primaryColor.copy(alpha = 0.1f)
                ) {}
                
                Icon(
                    painter = painterResource(id = R.drawable.ic_gamepad_24),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = primaryColor
                )
            }

            Spacer(modifier = Modifier.height(56.dp))

            // Brand Text
            Text(
                text = "PHOENIX",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 12.sp,
                    fontSize = 24.sp
                ),
                color = Color.White.copy(alpha = shimmerAlpha)
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // Loading context message
            Text(
                text = message.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = primaryColor.copy(alpha = 0.6f)
            )

            Spacer(modifier = Modifier.height(48.dp))

            // Thin, sleek progress indicator
            LinearProgressIndicator(
                modifier = Modifier
                    .width(120.dp)
                    .height(1.dp),
                color = primaryColor,
                trackColor = primaryColor.copy(alpha = 0.1f)
            )
        }
    }
}
