package com.retroplayarch.browser.retroplay.db

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader

/**
 * ArcadeMappingManager - Handles parsing and lookup for arcade game button mappings.
 * Sourced from arcade_mapping.json in assets.
 */
object ArcadeMappingManager {

    private var arcadeMap: Map<String, ArcadeEntry>? = null

    data class ArcadeEntry(
        val count: Int,
        val players: Int,
        val buttons: Map<String, String>,
        val name: String?,
        val year: String? = null,
        val manufacturer: String? = null,
        val orientation: String? = null,
        val resolution: String? = null,
        val control_type: List<String>? = null
    ) {
        /**
         * Returns the count from the JSON, or calculates it from the buttons map
         * if the JSON value is 0 but buttons are present.
         */
        val effectiveCount: Int
            get() = if (count > 0) count else buttons.keys.filter { it.all { c -> c.isDigit() } }.size
    }

    /**
     * Loads the arcade mapping JSON from assets if not already loaded.
     */
    suspend fun ensureLoaded(context: Context) = withContext(Dispatchers.IO) {
        if (arcadeMap != null) return@withContext
        
        try {
            context.assets.open("database/arcade_mapping.json").use { inputStream ->
                val reader = InputStreamReader(inputStream)
                val type = object : TypeToken<Map<String, ArcadeEntry>>() {}.type
                arcadeMap = Gson().fromJson(reader, type)
                android.util.Log.i("ArcadeMapping", "Loaded ${arcadeMap?.size} arcade mappings")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            arcadeMap = emptyMap()
        }
    }

    /**
     * Performs a lookup for a specific ROM name.
     * Expects the ROM name without extension (e.g., "1941").
     */
    fun getEntry(romName: String): ArcadeEntry? {
        val cleanName = romName.lowercase().trim().removeSuffix(".zip").removeSuffix(".7z")
        return arcadeMap?.get(cleanName)
    }
}
