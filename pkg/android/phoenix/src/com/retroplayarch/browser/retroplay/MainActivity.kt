package com.retroplayarch.browser.retroplay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme
import com.retroplayarch.browser.retroplay.ui.screen.DashboardScreen

/**
 * MainActivity - The new entry point for RetroPlayArch (Phoenix UI).
 * 
 * This activity hosts the Jetpack Compose-based Home Dashboard, transitioning
 * the project away from the legacy Multi-Activity XML architecture.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            RetroPlayTheme {
                // A surface container using the 'background' color from the theme
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    DashboardScreen()
                }
            }
        }
    }
}
