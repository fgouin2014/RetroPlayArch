package com.retroplayarch.browser.retroplay.ui.common

import android.content.Context
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.GameDatabase
import com.retroplayarch.browser.retroplay.db.SystemConfigEntity
import com.retroplayarch.browser.retroplay.db.SystemSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

object SystemProvider {

    fun getSystemsFlow(context: Context): Flow<List<SystemItem>> {
        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        return combine(
            gameDao.getSystemSummary(),
            gameDao.getAllSystemConfigs(),
            gameDao.countFavorites(),
            gameDao.countRecent()
        ) { summaries: List<SystemSummary>, configs: List<SystemConfigEntity>, favCount: Int, historyCount: Int ->
            SystemDataBundle(summaries, configs.associateBy { config: SystemConfigEntity -> config.systemName }, favCount, historyCount)
        }.map { bundle ->
            generateSystemList(context, bundle.summaries, bundle.configs, bundle.favCount, bundle.historyCount)
        }.flowOn(Dispatchers.IO)
    }

    private data class SystemDataBundle(
        val summaries: List<SystemSummary>,
        val configs: Map<String, SystemConfigEntity>,
        val favCount: Int,
        val historyCount: Int
    )

    suspend fun getSystems(context: Context): List<SystemItem> = withContext(Dispatchers.IO) {
        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        val summaries = gameDao.getSystemSummary().first()
        val configs = gameDao.getAllSystemConfigs().first().associateBy { config: SystemConfigEntity -> config.systemName }
        val favCount = gameDao.countFavorites().first()
        val historyCount = gameDao.countRecent().first()
        
        generateSystemList(context, summaries, configs, favCount, historyCount)
    }

    private suspend fun generateSystemList(
        context: Context,
        summaries: List<SystemSummary>,
        configs: Map<String, SystemConfigEntity>,
        favCount: Int,
        historyCount: Int
    ): List<SystemItem> {
        val result = mutableListOf<SystemItem>()
        
        // --- GLOBAL VIRTUALS ---
        result.add(SystemItem("Favorites", logoHint = "favorites", logo = GameDataManager.resolveConsoleLogo(context, "favorites", "Favorites"), isArcade = false, gameCount = favCount))
        result.add(SystemItem("History", logoHint = "history", logo = GameDataManager.resolveConsoleLogo(context, "history", "History"), isArcade = false, gameCount = historyCount))

        // --- CONSOLE CATEGORY ---
        result.add(SystemItem("Consoles", type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, null, "console"), isArcade = false))
        
        val consoles = summaries.filter { it.systemCategory == "CONSOLE" }.sortedBy { it.system }
        for (sum in consoles) {
            val config = configs[sum.system]
            result.add(SystemItem(
                name = sum.system,
                logoHint = sum.system,
                logo = GameDataManager.resolveConsoleLogo(context, config?.customLogoPath, sum.system),
                isArcade = false,
                gameCount = sum.count
            ))
        }

        // --- ARCADE CATEGORY ---
        result.add(SystemItem("Arcade", type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, null, "arcade"), isArcade = true))
        
        val arcadeSystems = summaries.filter { it.systemCategory.startsWith("ARCADE") }.sortedBy { it.systemCategory }
        
        val hackSummaries = arcadeSystems.filter { it.systemCategory == "ARCADE_HACKS" }
        if (hackSummaries.isNotEmpty()) {
            val hackCount = hackSummaries.sumOf { it.count }
            result.add(SystemItem("Arcade Hacks & Prototypes", type = SystemType.HEADER, logo = GameDataManager.resolveConsoleLogo(context, null, "hacks"), isArcade = true))
            result.add(SystemItem("Arcade Hacks", logo = GameDataManager.resolveConsoleLogo(context, null, "hacks"), parentSystem = "Arcade Hacks & Prototypes", gameCount = hackCount, isArcade = true))
        }

        for (sum in arcadeSystems) {
            val name = when (sum.systemCategory) {
                "ARCADE_MAME" -> "MAME Arcade"
                "ARCADE_FBNEO" -> "FBNeo Arcade"
                "ARCADE_HACKS" -> "Arcade Hacks"
                else -> sum.systemCategory
            }
            if (sum.systemCategory != "ARCADE_HACKS") {
                result.add(SystemItem(
                    name = name,
                    logoHint = sum.systemCategory,
                    logo = GameDataManager.resolveConsoleLogo(context, null, name),
                    isArcade = true,
                    gameCount = sum.count
                ))
            }
        }

        return result
    }
}
