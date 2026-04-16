package com.retroplayarch.browser.retroplay.ui.screen

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.OverlayManager
import com.retroplayarch.browser.retroplay.AssetsDownloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class OverlayTarget { GLOBAL, SYSTEM, GAME }

data class OverlayUiState(
    val categorizedOverlays: Map<String, List<File>> = emptyMap(),
    val currentOverlayPath: String? = null,
    val selectedTab: Int = 0,
    val isLoading: Boolean = true,
    val target: OverlayTarget = OverlayTarget.GLOBAL,
    val coreName: String? = null,
    val systemName: String? = null,
    val romPath: String? = null,
    val searchQuery: String = "",
    val recommendedOverlayFile: File? = null,
    val error: String? = null
)

class OverlayViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(OverlayUiState())
    val uiState: StateFlow<OverlayUiState> = _uiState.asStateFlow()

    fun initialize(
        context: Context,
        target: OverlayTarget = OverlayTarget.GLOBAL,
        coreName: String? = null,
        systemName: String? = null,
        romPath: String? = null
    ) {
        _uiState.update { it.copy(
            isLoading = true,
            target = target,
            coreName = coreName,
            systemName = systemName,
            romPath = romPath
        ) }
        
        viewModelScope.launch {
            try {
                // 1. List Categorized Overlays
                val categorized = OverlayManager.listCategorizedOverlays(context)
                
                // 2. Resolve Current Overlay
                var current: String? = null
                val coreKey = com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, coreName)
                
                // Try targeted overrides first
                if (coreKey != "Unknown") {
                    val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
                    val resolvedSystem = OverlayManager.resolveRealSystemName(romPath, systemName ?: "")

                    // Check Game Override first
                    if (romPath != null) {
                        val romName = com.retroplayarch.browser.retroplay.ConfigFileHelper.getRetroArchGameName(romPath)
                        val gameOverride = File("$externalRoot/retroplayarch/config/$coreKey/$romName.cfg")
                        if (gameOverride.exists()) {
                            current = extractOverlayPath(gameOverride)
                        }
                    }
                    
                    // Check System Override
                    if (current == null && resolvedSystem.isNotEmpty()) {
                        val systemOverride = File("$externalRoot/retroplayarch/config/$coreKey/$resolvedSystem.cfg")
                        if (systemOverride.exists()) {
                            current = extractOverlayPath(systemOverride)
                        }
                    }
                }

                // Fallback to Global config
                if (current == null) {
                    val globalConfig = File(com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(context))
                    if (globalConfig.exists()) {
                        current = extractOverlayPath(globalConfig)
                    }
                }

                // 3. DETECT RECOMMENDED OVERLAY
                var recommended: File? = null
                val overlaysDir = AssetsDownloader.getOverlaysPath(context)
                val gamepadsDir = File(overlaysDir, "gamepads")

                if (romPath != null) {
                    val resolvedSystem = OverlayManager.resolveRealSystemName(romPath, systemName ?: "")
                    val isArcade = resolvedSystem.contains("MAME", ignoreCase = true) || 
                                 resolvedSystem.contains("Arcade", ignoreCase = true) || 
                                 resolvedSystem.contains("FinalBurn", ignoreCase = true) ||
                                 resolvedSystem.contains("FBNeo", ignoreCase = true) ||
                                 resolvedSystem.contains("Capcom", ignoreCase = true) ||
                                 resolvedSystem.contains("Neo Geo", ignoreCase = true)

                    if (isArcade) {
                        // ARCADE INTELLIGENCE (PHOENIX V8.7)
                        com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)
                        val entry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romPath)
                        
                        val arcadeRoot = File(gamepadsDir, "arcade-retroplay")
                        if (arcadeRoot.exists()) {
                            if (entry != null) {
                                val buttonCount = entry.effectiveCount
                                val specificCfg = File(arcadeRoot, "retroplay-$buttonCount.cfg")
                                if (specificCfg.exists()) {
                                    recommended = specificCfg
                                }
                            }
                            
                            // Fallback to Master if specific not found or count unknown
                            if (recommended == null) {
                                val masterCfg = File(arcadeRoot, "arcade-retroplay.cfg")
                                if (masterCfg.exists()) recommended = masterCfg
                            }
                        }
                    } else {
                        // CONSOLE INTELLIGENCE (PHOENIX V8.7)
                        val slug = com.retroplayarch.browser.retroplay.CoreMapping.normalizeSystemName(resolvedSystem)
                            .replace(" ", "") // Remove any remaining spaces for folder matching
                        
                        val consoleOverrideDir = File(gamepadsDir, slug)
                        if (consoleOverrideDir.exists()) {
                            val consoleCfg = File(consoleOverrideDir, "$slug.cfg")
                            if (consoleCfg.exists()) recommended = consoleCfg
                        }
                    }
                }

                _uiState.update { 
                    it.copy(
                        categorizedOverlays = categorized,
                        currentOverlayPath = current,
                        recommendedOverlayFile = recommended,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    private fun extractOverlayPath(file: File): String? {
        return file.readLines().findLast { it.trim().startsWith("input_overlay =") }
            ?.substringAfter("=")?.trim()?.replace("\"", "")
    }

    fun setSelectedTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun getFilteredOverlays(): Map<String, List<File>> {
        val state = uiState.value
        if (state.searchQuery.isEmpty()) return state.categorizedOverlays

        return state.categorizedOverlays.mapValues { (_, files) ->
            files.filter { it.nameWithoutExtension.contains(state.searchQuery, ignoreCase = true) }
        }.filterValues { it.isNotEmpty() }
    }

    fun applyOverlay(context: Context, file: File) {
        val state = uiState.value
        viewModelScope.launch {
            val success = when (state.target) {
                OverlayTarget.GAME -> {
                    if (state.coreName != null && state.romPath != null) {
                        OverlayManager.setGameOverlay(context, file, state.coreName, state.romPath)
                    } else false
                }
                OverlayTarget.SYSTEM -> {
                    if (state.coreName != null && state.systemName != null) {
                        OverlayManager.setSystemOverlay(context, file, state.coreName, state.systemName, state.romPath)
                    } else false
                }
                else -> OverlayManager.setOverlay(context, file)
            }
            
            if (success) {
                _uiState.update { it.copy(currentOverlayPath = file.absolutePath) }
            } else {
                _uiState.update { it.copy(error = "Impossible d'appliquer l'overlay") }
            }
        }
    }
    
    fun resetToDefault(context: Context) {
        val defaultFile = OverlayManager.getDefaultOverlayPath(context)
        applyOverlay(context, defaultFile)
    }
}
