package com.retroplayarch.browser.retroplay.db

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object RDBManager {

    // Data Holder for System Cache
    private data class SystemIndex(
        val byName: Map<String, List<Map<String, Any>>>,
        val byCrc: Map<String, Map<String, Any>>,
        val byCleanName: Map<String, List<Map<String, Any>>>
    )

    private val systemCache = ConcurrentHashMap<String, SystemIndex>()
    // loadingSystems can be just a private set now, guarding with mutex is enough for the check-then-act
    private val loadingSystems = ConcurrentHashMap.newKeySet<String>() 
    private val mutex = Mutex()

    fun isSystemLoaded(systemName: String): Boolean {
        return systemCache.containsKey(systemName)
    }

    fun unloadSystem(systemName: String) {
        systemCache.remove(systemName)
        android.util.Log.i("RDBManager", "Unloaded $systemName from memory")
    }

    fun unloadAll() {
        systemCache.clear()
        android.util.Log.i("RDBManager", "Cleared all RDB cache")
    }

    fun getMetadata(systemName: String, gameLabel: String, crc: String? = null, hintPath: String? = null): Map<String, Any>? {
        val index = systemCache[systemName] ?: return null
        
        // Priority 1: CRC Match (Exact & Fastest)
        if (!crc.isNullOrEmpty() && crc != "DETECT" && crc != "00000000") {
             val cleanCrc = crc.trim().uppercase()
             val entry = index.byCrc[cleanCrc]
             if (entry != null) return entry
        }
        
        // Priority 2: Exact Name Match (with Region Disambiguation)
        val exactCandidates = index.byName[gameLabel]
        if (!exactCandidates.isNullOrEmpty()) {
            return findBestMatch(exactCandidates, gameLabel, hintPath)
        }
        
        // Priority 3: Fuzzy / Clean Name Match
        val cleanLabel = sanitizeName(gameLabel)
        val cleanCandidates = index.byCleanName[cleanLabel]
        if (!cleanCandidates.isNullOrEmpty()) {
            return findBestMatch(cleanCandidates, gameLabel, hintPath)
        }
        
        return null
    }

    /**
     * Searches for games matching the query string (fuzzy/partial match).
     * Returns a list of candidates sorted by relevance.
     */
    fun findCandidates(systemName: String, query: String): List<Map<String, Any>> {
        val index = systemCache[systemName]
        if (index == null) {
            android.util.Log.e("RDBManager", "System not loaded: $systemName")
            return emptyList()
        }
        if (query.length < 2) return emptyList()

        val results = mutableListOf<Map<String, Any>>()
        val seenNames = HashSet<String>()
        val lowerQuery = query.lowercase().trim()

        // 1. Search in byName (Keys are game names)
        index.byName.keys.forEach { name ->
            if (name.contains(lowerQuery, ignoreCase = true)) {
                index.byName[name]?.forEach { entry ->
                    val entryName = entry["name"] as? String
                    if (entryName != null && seenNames.add(entryName)) {
                        results.add(entry)
                    }
                }
            }
        }

        // 2. Sort by Relevance
        // - Starts with Query (High priority)
        // - Exact Clean Match
        // - Contains Query
        val finalResults = results.sortedByDescending { entry ->
            val name = (entry["name"] as? String) ?: ""
            var score = 0
            
            if (name.equals(query, ignoreCase = true)) score += 100
            else if (name.startsWith(query, ignoreCase = true)) score += 50
            else if (sanitizeName(name).equals(sanitizeName(query), ignoreCase = true)) score += 40
            
            // Region preference (Europe/World/USA)
            val region = detectRegion(name)
            if (region == "Europe") score += 5
            if (region == "World") score += 4
            if (region == "USA") score += 3

            score
        }.take(30)
        
        android.util.Log.d("RDBManager", "Search '$query' in $systemName found ${finalResults.size} candidates")
        return finalResults
    }

    private fun findBestMatch(candidates: List<Map<String, Any>>, originalLabel: String, hintPath: String?): Map<String, Any> {
        if (candidates.size == 1) return candidates[0]
        
        // Score based on region found in label or path
        return candidates.maxByOrNull { entry ->
            val entryName = entry["name"] as? String ?: ""
            calculateScore(entryName, originalLabel, hintPath)
        } ?: candidates[0]
    }

    private fun calculateScore(dbName: String, originalLabel: String, hintPath: String?): Int {
        var score = 0
        val dbRegion = detectRegion(dbName)
        val romRegion = detectRegion(originalLabel) ?: (hintPath?.let { detectRegion(it) })
        
        // 1. Matching Region (+50)
        if (romRegion != null && dbRegion == romRegion) {
            score += 50
        }
        
        // 2. Default Priority if ROM region is unknown
        if (romRegion == null) {
            score += when (dbRegion) {
                "USA" -> 30
                "World" -> 25
                "Europe" -> 20
                else -> 0
            }
        }
        
        // 3. Exact String match in RDB name (+10)
        if (dbName.contains(originalLabel, ignoreCase = true)) score += 10
        
        return score
    }

    private fun detectRegion(text: String): String? {
        val t = text.uppercase()
        return when {
            t.contains(" (USA)") || t.contains(" (CANADA)") -> "USA"
            t.contains(" (JAPAN)") -> "Japan"
            t.contains(" (WORLD)") -> "World"
            t.contains(" (EUROPE)") || t.contains(" (FRANCE)") || t.contains(" (GERMANY)") || 
            t.contains(" (SPAIN)") || t.contains(" (ITALY)") || t.contains(" (UK)") -> "Europe"
            t.contains(" (ASIA)") || t.contains(" (CHINA)") || t.contains(" (KOREA)") -> "Asia"
            t.contains(" (BRAZIL)") -> "Brazil"
            else -> null
        }
    }

    suspend fun loadSystem(context: Context, systemName: String, forceReload: Boolean = false) {
        // Double-check optimization (fast path without lock)
        if (!forceReload && systemCache.containsKey(systemName)) return

        mutex.withLock {
            // Re-check state inside lock
            if (!forceReload && (systemCache.containsKey(systemName) || loadingSystems.contains(systemName))) return
            
            loadingSystems.add(systemName)
            
            try {
                withContext(Dispatchers.IO) {
                    val internalDir = File(context.applicationInfo.dataDir, "database/rdb")
                    var rdbFile = File(internalDir, "$systemName.rdb")
                    
                    // Fallback to external storage if internal RDB is missing
                    if (!rdbFile.exists()) {
                        val externalDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/database/rdb")
                        val altFile = File(externalDir, "$systemName.rdb")
                        if (altFile.exists()) {
                            rdbFile = altFile
                        }
                    }
                    
                    if (rdbFile.exists()) {
                        android.util.Log.i("RDBManager", "Loading RDB for $systemName from ${rdbFile.name}")
                        val entries = RMsgPack(rdbFile).readAllEntries()
                        
                        val mapName = HashMap<String, MutableList<Map<String, Any>>>()
                        val mapCrc = HashMap<String, Map<String, Any>>()
                        val mapClean = HashMap<String, MutableList<Map<String, Any>>>()
                        
                        entries.forEach { entry ->
                            // Index by Name
                            val name = entry["name"] as? String
                            if (name != null) {
                                mapName.getOrPut(name) { mutableListOf() }.add(entry)
                                
                                // Index by Clean Name
                                val clean = sanitizeName(name)
                                if (clean.isNotEmpty()) {
                                    mapClean.getOrPut(clean) { mutableListOf() }.add(entry)
                                }
                            }
                            
                            // Index by CRC
                            val crc = entry["crc"] as? ByteArray
                            if (crc != null) {
                                 val crcString = crc.joinToString("") { "%02X".format(it) }
                                 mapCrc[crcString] = entry
                            } else {
                                 val crcStr = entry["crc"] as? String
                                 if (crcStr != null) {
                                     mapCrc[crcStr.uppercase()] = entry
                                 }
                            }
                            
                            // Serial? (For PSX etc)
                            val serial = entry["serial"] as? String
                            if (serial != null) {
                                 mapCrc[serial.trim().uppercase()] = entry
                            }
                        }
                        
                        systemCache[systemName] = SystemIndex(mapName, mapCrc, mapClean)
                        android.util.Log.i("RDBManager", "Loaded ${entries.size} entries for $systemName")
                    } else {
                        android.util.Log.w("RDBManager", "RDB file not found for system: $systemName (Checked: $rdbFile)")
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                loadingSystems.remove(systemName)
            }
        }
    }
    
    private fun sanitizeName(name: String): String {
        // Remove content in parenthesis () and brackets []
        // Regex: \s*[\(\[].*?[\)\]] matches " (USA)" or " [!]"
        // But we want to handle nested or multiple? usually they are sequential.
        // "Game (USA) (Rev 1)" -> "Game"
        
        // Simple approach: Take part before first ( or [
        var clean = name.substringBefore("(").substringBefore("[").trim()
        
        // Also remove "The " prefix? strict vs loose?
        // RetroArch usually sorts ignores "The", but display name includes it.
        // Let's stick to Region removal for now.
        
        return clean
    }
}
