package com.retroplayarch.browser.retroplay.ui.common

import android.content.Context
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.GameDatabase
import java.io.File

object SystemProvider {

    suspend fun getSystems(context: Context): List<SystemItem> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        // 1. Fetch group summaries via optimized SQL query
        val summaries = gameDao.getSystemSummary()
        val configs = gameDao.getAllSystemConfigs().associateBy { it.systemName }
        
        val result = mutableListOf<SystemItem>()
        
        // --- GLOBAL VIRTUALS ---
        val favCount = gameDao.countFavorites()
        val historyCount = gameDao.countRecent()
        
        result.add(SystemItem("Favorites", logoHint = "favorites", logo = GameDataManager.resolveConsoleLogo(context, "favorites", "Favorites"), isArcade = false, gameCount = favCount))
        result.add(SystemItem("History", logoHint = "history", logo = GameDataManager.resolveConsoleLogo(context, "history", "History"), isArcade = false, gameCount = historyCount))

        // --- CONSOLE CATEGORY ---
        result.add(SystemItem("Consoles", type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, null, "console"), isArcade = false))
        
        summaries.filter { it.systemCategory == "CONSOLE" }
            .sortedBy { it.system }
            .forEach { summary ->
                val sys = summary.system
                if (sys.isNotBlank()) {
                    val config = configs[sys]
                    result.add(SystemItem(sys, logo = GameDataManager.resolveConsoleLogo(context, config?.customLogoPath, sys), isArcade = false, gameCount = summary.count))
                }
            }

        // --- ARCADE CATEGORY ---
        // For Arcade, we still need grouping by manufacturer. 
        // We'll only fetch the arcade games to reduce memory footprint.
        val arcadeSummaries = summaries.filter { it.systemCategory.startsWith("ARCADE") }
        
        if (arcadeSummaries.any { it.systemCategory.startsWith("ARCADE_MAME") }) {
            val mameGames = gameDao.getGamesByCategoryPrefix("ARCADE_MAME")
            processArcadeCategory(context, "MAME Arcade", "MAME", mameGames, configs, result)
        }
        
        if (arcadeSummaries.any { it.systemCategory.startsWith("ARCADE_FBNEO") }) {
            val fbneoGames = gameDao.getGamesByCategoryPrefix("ARCADE_FBNEO")
            processArcadeCategory(context, "FBNeo Arcade", "Final Burn Neo", fbneoGames, configs, result)
        }

        val hackSummaries = arcadeSummaries.filter { it.systemCategory == "ARCADE_HACKS" }
        if (hackSummaries.isNotEmpty()) {
            val hackCount = hackSummaries.sumOf { it.count }
            result.add(SystemItem("Arcade Hacks & Prototypes", type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, null, "hacks"), isArcade = true))
            result.add(SystemItem("Arcade Hacks", logo = GameDataManager.resolveConsoleLogo(context, null, "hacks"), parentSystem = "Arcade Hacks & Prototypes", gameCount = hackCount, isArcade = true))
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
        
        val manufacturerCounts = games.groupingBy { 
            GameDataManager.getNormalizedManufacturer(it.developer.ifEmpty { it.publisher })
        }.eachCount()

        groupedGames.forEach { (manufacturer, gamesInGroup) ->
            if (manufacturer.isEmpty()) return@forEach
            if (manufacturer in GameDataManager.MAJOR_BRANDS || (manufacturerCounts[manufacturer] ?: 0) >= GameDataManager.ARCADE_THRESHOLD) {
                val config = configs[manufacturer]
                sectionItems.add(SystemItem(manufacturer, logo = GameDataManager.resolveConsoleLogo(context, config?.customLogoPath, manufacturer), parentSystem = headerName, filterValue = manufacturer, gameCount = gamesInGroup.size, isArcade = true))
            }
        }
        
        val orphanCount = games.count { 
            val man = GameDataManager.getNormalizedManufacturer(it.developer.ifEmpty { it.publisher })
            man.isEmpty() || (man !in GameDataManager.MAJOR_BRANDS && (manufacturerCounts[man] ?: 0) < GameDataManager.ARCADE_THRESHOLD)
        }
        
        if (orphanCount > 0) {
            sectionItems.add(SystemItem("Autres / Divers", logo = GameDataManager.resolveConsoleLogo(context, null, "autre"), parentSystem = headerName, filterValue = "OTHERS_GROUPED", gameCount = orphanCount, isArcade = true))
        }

        result.addAll(sectionItems.sortedBy { it.name.lowercase() })
    }
}
