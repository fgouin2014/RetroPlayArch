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
        android.util.Log.d("SystemProvider", "TOTAL GAMES IN DB: ${allGames.size}")

        val coreGames = allGames.filter { 
            !it.playlistName.startsWith("content_") && 
            it.playlistName != "Favorites" && 
            it.playlistName != "History" 
        }
        val systemGroups = coreGames.groupBy { it.system }
        
        android.util.Log.d("SystemProvider", "getSystems: all=${allGames.size}, core=${coreGames.size}")
        
        // 2. Get Custom Configs
        val configs = gameDao.getAllSystemConfigs().associateBy { it.systemName }
        
        val result = mutableListOf<SystemItem>()
        
        // --- LIBRARY SECTION ---
        result.add(SystemItem(
            name = "Bibliothèque",
            type = SystemType.HEADER,
            logo = GameDataManager.resolveConsoleLogo(context, null, "library")
        ))
        
        // Specials
        result.add(SystemItem("Favorites", "favorites", GameDataManager.resolveConsoleLogo(context, "favorites", "Favorites")))
        result.add(SystemItem("History", "history", GameDataManager.resolveConsoleLogo(context, "history", "History")))

        // --- CONSOLES SECTION ---
        result.add(SystemItem(
            name = "Consoles",
            type = SystemType.HEADER,
            logo = GameDataManager.resolveConsoleLogo(context, null, "console")
        ))

        // Group by Category
        val consoles = coreGames.filter { it.systemCategory == "CONSOLE" }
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
        val mameGames = coreGames.filter { it.systemCategory == "ARCADE_MAME" }
        if (mameGames.isNotEmpty()) {
            processArcadeCategory(context, "MAME Arcade", "MAME", mameGames, configs, result)
        }
        
        val fbneoGames = coreGames.filter { it.systemCategory == "ARCADE_FBNEO" }
        if (fbneoGames.isNotEmpty()) {
            processArcadeCategory(context, "FBNeo Arcade", "Final Burn Neo", fbneoGames, configs, result)
        }

        // --- HACKS & PROTOTYPES SECTION (Phase 89) ---
        val hackGames = coreGames.filter { it.systemCategory == "ARCADE_HACKS" }
        if (hackGames.isNotEmpty()) {
            result.add(SystemItem(
                name = "Arcade Hacks & Prototypes",
                type = SystemType.HEADER,
                logo = GameDataManager.resolveConsoleLogo(context, null, "hacks")
            ))
            result.add(SystemItem(
                name = "Arcade Hacks",
                logo = GameDataManager.resolveConsoleLogo(context, null, "hacks"),
                parentSystem = "Arcade Hacks & Prototypes",
                gameCount = hackGames.size
            ))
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
                    parentSystem = headerName, // Use Friendly Header Name (e.g. "FBNeo Arcade")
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
                name = "Autres / Divers",
                logo = GameDataManager.resolveConsoleLogo(context, null, "arcade"),
                parentSystem = headerName,
                filterValue = "OTHERS_GROUPED",
                gameCount = orphanCount
            ))
        }

        result.addAll(sectionItems.sortedBy { it.name.lowercase() })
    }
}
