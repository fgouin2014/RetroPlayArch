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
    private var nameToEntryMap: Map<String, ArcadeEntry>? = null
    // Cache for fuzzy lookups, including "MISSES" (mapped to null)
    private val fuzzyCache = java.util.concurrent.ConcurrentHashMap<String, ArcadeEntry?>()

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
                val map: Map<String, ArcadeEntry> = Gson().fromJson(reader, type)
                arcadeMap = map
                
                // PHOENIX V8.6: Pre-index by Name for O(1) title lookups
                val nameMap = mutableMapOf<String, ArcadeEntry>()
                map.values.forEach { entry ->
                    entry.name?.let { name ->
                        val cleanName = name.lowercase().trim()
                        if (cleanName.isNotEmpty() && !nameMap.containsKey(cleanName)) {
                            nameMap[cleanName] = entry
                        }
                    }
                }
                nameToEntryMap = nameMap
                
                android.util.Log.i("ArcadeMapping", "Loaded ${map.size} arcade mappings and ${nameMap.size} name indexes")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            arcadeMap = emptyMap()
        }
    }

    /**
     * Performs a lookup for a specific ROM name.
     * Handles both short names (1941) and potential paths.
     */
    fun getEntry(romNameOrLabel: String): ArcadeEntry? {
        val map = arcadeMap ?: return null
        
        // 1. Precise Lookup
        val clean = romNameOrLabel.lowercase().trim()
            .substringAfterLast("/")
            .substringAfterLast("\\")
            .substringBeforeLast(".")
        
        var entry = map[clean]
        
        // 2. Clone/Parent Fallback (Heuristic Enhancement - Phase 79.1)
        // If the entry is found but lacks manufacturer, or if not found at all,
        // try stripping suffixes to find a parent entry.
        if (entry == null || entry.manufacturer.isNullOrEmpty()) {
            val originalEntry = entry
            var parentEntry: ArcadeEntry? = null
            
            // Try progressively stripping characters from the end
            // Arcade clones usually follow patterns like:
            // "1945kiii" (set 1), "1945k" (parent), "1941r1" (revision 1)
            if (clean.length >= 3) {
                for (i in 1..3) {
                    if (clean.length > i) {
                        val guess = clean.substring(0, clean.length - i)
                        val candidate = map[guess]
                        if (candidate != null && !candidate.manufacturer.isNullOrEmpty()) {
                            parentEntry = candidate
                            // android.util.Log.d("ArcadeMapping", "Found parent candidate for $clean: $guess")
                            break
                        }
                    }
                }
            }
            
            if (parentEntry != null) {
                entry = if (originalEntry != null) {
                    originalEntry.copy(
                        manufacturer = parentEntry.manufacturer,
                        year = originalEntry.year.takeIf { !it.isNullOrEmpty() } ?: parentEntry.year,
                        orientation = originalEntry.orientation.takeIf { !it.isNullOrEmpty() } ?: parentEntry.orientation,
                        name = originalEntry.name.takeIf { !it.isNullOrEmpty() } ?: parentEntry.name
                    )
                } else {
                    // Create a synthetic entry based on parent but with local ROM name if missing
                    parentEntry.copy(name = parentEntry.name ?: clean)
                }
            }
        }
        
        if (entry != null) return entry

        // 3. Precise Name/Label Lookup (O(1))
        val cleanLabel = romNameOrLabel.lowercase().trim()
        nameToEntryMap?.get(cleanLabel)?.let { return it }

        // 4. Fuzzy / Label Lookup (Remove parenthesis etc)
        if (romNameOrLabel.contains("(") || romNameOrLabel.contains("[")) {
            // PHOENIX: Deep cleaning of tags for matching
            val fuzzy = romNameOrLabel.replace(Regex("\\s*[\u0028\u005B][^\u005D\u0029]*[\u0029\u005D]"), "").trim().lowercase()
            
            if (fuzzy.length >= 2) {
                // Check cache (covers both hits and MISSES)
                if (fuzzyCache.containsKey(fuzzy)) {
                    return fuzzyCache[fuzzy]
                }

                // First try exact name match with the fuzzy string (O(1))
                nameToEntryMap?.get(fuzzy)?.let {
                    fuzzyCache[fuzzy] = it
                    return it
                }

                // Last Resort: Linear scan (O(N)). Only do this ONCE per string due to cache.
                val found = map.values.find { it.name?.lowercase()?.contains(fuzzy) == true }
                if (found != null) {
                    fuzzyCache[fuzzy] = found
                }
                return found
            }
        }
        
        return null
    }
    
    fun getParentRomName(romName: String): String? {
        val clean = romName.lowercase().trim()
            .substringAfterLast("/")
            .substringAfterLast("\\")
            .substringBeforeLast(".")
            
        // If we have an exact match, check if it's considered a clone or has a parent in name logic
        // But the mapping itself doesn't explicitly have a 'parent' field. 
        // We use the stripping heuristic from getEntry.
        if (clean.length < 4) return null
        
        val map = arcadeMap ?: return null
        
        // Try stripping 1, 2, or 3 chars
        for (i in 1..3) {
            val guess = clean.substring(0, clean.length - i)
            if (map.containsKey(guess)) {
                return guess
            }
        }
        return null
    }

    fun clearCache() {
        fuzzyCache.clear()
    }
}
