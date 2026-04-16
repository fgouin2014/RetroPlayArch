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

    fun getSystemsFlow(context: Context, skipDeepArcadeScan: Boolean = true): Flow<List<SystemItem>> {
        val database = GameDatabase.getDatabase(context)
        val gameDao = database.gameDao()
        
        // Trigger flow whenever database changes (summaries or configs)
        return combine(
            gameDao.getSystemSummary(),
            gameDao.getAllSystemConfigs()
        ) { _, _ -> 
            GameDataManager.loadFastSystems(context, skipDeepArcadeScan)
        }.flowOn(Dispatchers.IO)
    }

    suspend fun getSystems(context: Context, skipDeepArcadeScan: Boolean = false): List<SystemItem> = 
        GameDataManager.loadFastSystems(context, skipDeepArcadeScan)
}
