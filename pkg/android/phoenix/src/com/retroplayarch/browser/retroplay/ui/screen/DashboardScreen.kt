package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = viewModel(),
    onSettingsClick: () -> Unit = {},
    onSystemClick: (String) -> Unit = {},
    onGameClick: (com.retroplayarch.browser.retroplay.GameItem) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "🎮 RetroPlay",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    ) 
                },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(32.dp)
            ) {
                // Continue Playing Section
                item {
                    com.retroplayarch.browser.retroplay.ui.components.ContinuePlayingSection(
                        games = uiState.continuePlayingGames,
                        onGameClick = onGameClick
                    )
                }
                
                // Favorites Section
                item {
                    com.retroplayarch.browser.retroplay.ui.components.FavoritesSection(
                        games = uiState.favoriteGames,
                        onGameClick = onGameClick
                    )
                }
                
                // Systems Grid Section
                item {
                    com.retroplayarch.browser.retroplay.ui.components.SystemsGrid(
                        systems = uiState.systems,
                        onSystemClick = onSystemClick
                    )
                }
            }
        }
    }
}
