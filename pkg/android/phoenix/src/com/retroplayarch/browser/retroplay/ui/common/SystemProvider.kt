package com.retroplayarch.browser.retroplay.ui.common

import android.content.Context
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.GameDatabase
import java.io.File

object SystemProvider {

    suspend fun getSystems(context: Context): List<SystemItem> {
        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        // 1. Get all unique system names from DB with their categories
        val allGames = gameDao.getAllGamesList() 
        val systemGroups = allGames.groupBy { it.system }
        
        // 2. Get Custom Configs
        val configs = gameDao.getAllSystemConfigs().associateBy { it.systemName }
        
        val result = mutableListOf<SystemItem>()
        
        // --- CONSOLES SECTION ---
        result.add(SystemItem(
            name = "Consoles",
            type = SystemType.HEADER,
            logo = GameDataManager.resolveConsoleLogo(context, null, "console")
        ))
        
        // Specials
        result.add(SystemItem("Favorites", "favorites", GameDataManager.resolveConsoleLogo(context, "favorites", "Favorites")))
        result.add(SystemItem("History", "history", GameDataManager.resolveConsoleLogo(context, "history", "History")))

        // Group by Category
        val consoles = allGames.filter { it.systemCategory == "CONSOLE" && !it.system.startsWith("content_") }
            .map { it.system }.distinct().sorted()
            
        consoles.forEach { sys ->
            val count = systemGroups[sys]?.size ?: 0
            val config = configs[sys]
            result.add(SystemItem(
                name = sys,
                logo = GameDataManager.resolveConsoleLogo(context, config?.customLogoPath, sys),
                gameCount = count
            ))
        }

        // --- ARCADE SECTION ---
        val mameGames = allGames.filter { it.systemCategory == "ARCADE_MAME" }
        if (mameGames.isNotEmpty()) {
            processArcadeCategory(context, "MAME Arcade", "MAME", mameGames, configs, result)
        }
        
        val fbneoGames = allGames.filter { it.systemCategory == "ARCADE_FBNEO" }
        if (fbneoGames.isNotEmpty()) {
            processArcadeCategory(context, "FBNeo Arcade", "Final Burn Neo", fbneoGames, configs, result)
        }
        
        return result
    }

    private suspend fun processArcadeCategory(
        context: Context,
        headerName: String,
        logoHint: String,
        games: List<com.retroplayarch.browser.retroplay.db.GameEntity>,
        configs: Map<String, com.retroplayarch.browser.retroplay.db.SystemConfigEntity>,
        result: MutableList<SystemItem>
    ) {
        val headerConfig = configs[headerName]
        result.add(SystemItem(
            name = headerName,
            type = SystemType.HEADER,
            logo = GameDataManager.resolveConsoleLogo(context, headerConfig?.customLogoPath, logoHint)
        ))
        
        val sectionItems = mutableListOf<SystemItem>()
        val groupedGames = games.groupBy { GameDataManager.getNormalizedManufacturer(it.developer.ifEmpty { it.publisher }) }
        
        groupedGames.forEach { (manufacturer, gamesInGroup) ->
            if (manufacturer.isEmpty()) return@forEach
            
            // Only add if it's a MAJOR BRAND or exceeds threshold
            if (manufacturer in GameDataManager.MAJOR_BRANDS || gamesInGroup.size >= GameDataManager.ARCADE_THRESHOLD) {
                val config = configs[manufacturer]
                sectionItems.add(SystemItem(
                    name = manufacturer,
                    logo = GameDataManager.resolveConsoleLogo(context, config?.customLogoPath, manufacturer),
                    parentSystem = gamesInGroup.first().playlistName, // Root playlist for this manufacturer
                    filterValue = manufacturer,
                    gameCount = gamesInGroup.size
                ))
            }
        }
        
        // Others/Unknowns
        val orphanCount = games.filter { 
            val man = GameDataManager.getNormalizedManufacturer(it.developer.ifEmpty { it.publisher })
            man.isEmpty() || (man !in GameDataManager.MAJOR_BRANDS && games.count { g -> GameDataManager.getNormalizedManufacturer(g.developer.ifEmpty { g.publisher }) == man } < GameDataManager.ARCADE_THRESHOLD)
        }.size
        
        if (orphanCount > 0) {
            sectionItems.add(SystemItem(
                name = "Autres Arcade",
                logo = GameDataManager.resolveConsoleLogo(context, null, "unknown"),
                parentSystem = games.first().playlistName,
                filterValue = "OTHERS_GROUPED",
                gameCount = orphanCount
            ))
        }

        result.addAll(sectionItems.sortedBy { it.name.lowercase() })
    }
}
