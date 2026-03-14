package com.retroplayarch.browser.retroplay.ui.common

import android.content.Context
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.GameDatabase
import java.io.File

object SystemProvider {

    suspend fun getSystems(context: Context): List<SystemItem> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        val allGamesRaw = gameDao.getAllGamesList()
        val prefs = context.getSharedPreferences("RetroPlayPrefs", android.content.Context.MODE_PRIVATE)
        val showFailures = prefs.getBoolean("show_failed_enrichments", true)
        
        val allGames = if (showFailures) allGamesRaw 
                       else allGamesRaw.filter { it.localStatus != com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED.name }

        val coreGames = allGames.filter { 
            !it.playlistName.startsWith("content_") && 
            it.playlistName != "Favorites" && 
            it.playlistName != "History" 
        }
        val systemGroups = coreGames.groupBy { it.system }
        val configs = gameDao.getAllSystemConfigs().associateBy { it.systemName }
        
        val result = mutableListOf<SystemItem>()
        
        // --- GLOBAL VIRTUALS ---
        val favCount = gameDao.countFavorites()
        val historyCount = gameDao.countRecent()
        
        result.add(SystemItem("Favorites", logoHint = "favorites", logo = GameDataManager.resolveConsoleLogo(context, "favorites", "Favorites"), isArcade = false, gameCount = favCount))
        result.add(SystemItem("History", logoHint = "history", logo = GameDataManager.resolveConsoleLogo(context, "history", "History"), isArcade = false, gameCount = historyCount))

        // --- CONSOLE CATEGORY ---
        result.add(SystemItem("Consoles", type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, null, "console"), isArcade = false))
        val consoles = coreGames.filter { it.systemCategory == "CONSOLE" }
            .map { it.system }.filter { it.isNotBlank() && it != "CONSOLE" }.distinct().sorted()
            
        consoles.forEach { sys ->
            val count = systemGroups[sys]?.size ?: 0
            val config = configs[sys]
            result.add(SystemItem(sys, logo = GameDataManager.resolveConsoleLogo(context, config?.customLogoPath, sys), isArcade = false, gameCount = count))
        }

        // --- ARCADE CATEGORY ---
        val mameGames = coreGames.filter { it.systemCategory == "ARCADE_MAME" }
        if (mameGames.isNotEmpty()) {
            processArcadeCategory(context, "MAME Arcade", "MAME", mameGames, configs, result)
        }
        
        val fbneoGames = coreGames.filter { it.systemCategory == "ARCADE_FBNEO" }
        if (fbneoGames.isNotEmpty()) {
            processArcadeCategory(context, "FBNeo Arcade", "Final Burn Neo", fbneoGames, configs, result)
        }

        val hackGames = coreGames.filter { it.systemCategory == "ARCADE_HACKS" }
        if (hackGames.isNotEmpty()) {
            result.add(SystemItem("Arcade Hacks & Prototypes", type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, null, "hacks"), isArcade = true))
            result.add(SystemItem("Arcade Hacks", logo = GameDataManager.resolveConsoleLogo(context, null, "hacks"), parentSystem = "Arcade Hacks & Prototypes", gameCount = hackGames.size, isArcade = true))
        }
        
        result
    }

    private suspend fun processArcadeCategory(
        context: Context, headerName: String, logoHint: String,
        games: List<com.retroplayarch.browser.retroplay.db.GameEntity>,
        configs: Map<String, com.retroplayarch.browser.retroplay.db.SystemConfigEntity>,
        result: MutableList<SystemItem>
    ) {
        val headerConfig = configs[headerName]
        result.add(SystemItem(headerName, type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, headerConfig?.customLogoPath, logoHint), isArcade = true))
        
        val sectionItems = mutableListOf<SystemItem>()
        val groupedGames = games.groupBy { GameDataManager.getNormalizedManufacturer(it.developer.ifEmpty { it.publisher }) }
        
        groupedGames.forEach { (manufacturer, gamesInGroup) ->
            if (manufacturer.isEmpty()) return@forEach
            if (manufacturer in GameDataManager.MAJOR_BRANDS || gamesInGroup.size >= GameDataManager.ARCADE_THRESHOLD) {
                val config = configs[manufacturer]
                sectionItems.add(SystemItem(manufacturer, logo = GameDataManager.resolveConsoleLogo(context, config?.customLogoPath, manufacturer), parentSystem = headerName, filterValue = manufacturer, gameCount = gamesInGroup.size, isArcade = true))
            }
        }
        
        val orphanCount = games.filter { 
            val man = GameDataManager.getNormalizedManufacturer(it.developer.ifEmpty { it.publisher })
            man.isEmpty() || (man !in GameDataManager.MAJOR_BRANDS && games.count { g -> GameDataManager.getNormalizedManufacturer(g.developer.ifEmpty { g.publisher }) == man } < GameDataManager.ARCADE_THRESHOLD)
        }.size
        
        if (orphanCount > 0) {
            sectionItems.add(SystemItem("Autres / Divers", logo = GameDataManager.resolveConsoleLogo(context, null, "autre"), parentSystem = headerName, filterValue = "OTHERS_GROUPED", gameCount = orphanCount, isArcade = true))
        }

        result.addAll(sectionItems.sortedBy { it.name.lowercase() })
    }
}
