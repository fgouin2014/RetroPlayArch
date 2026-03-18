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
        val byCleanName: Map<String, List<Map<String, Any>>>,
        val bySuperCleanName: Map<String, List<Map<String, Any>>>,
        val byRomName: Map<String, Map<String, Any>>
    )

    // PHOENIX: Pre-compiled Regex for performance
    private val RE_TAGS = Regex("[\\(\\[].*?[\\)\\]]")
    private val RE_NON_ALPHANUM = Regex("[^a-z0-9\\s]")
    private val RE_SPACES = Regex("\\s+")
    private val ARTICLES = listOf("the", "a", "an")
    private val ALLOWED_KEYS = setOf("name", "crc", "serial", "rom_name", "genre", "releaseyear", "developer", "description", "publisher")
    private val HEX_CHARS = "0123456789ABCDEF".toCharArray()

    // PHOENIX: LRU Cache for RDB Indices (Max 4 concurrent systems)
    // LinkedHashMap with accessOrder = true and removeEldestEntry
    private val systemCache = object : LinkedHashMap<String, SystemIndex>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SystemIndex>?): Boolean {
            val shouldEvict = size > 4
            if (shouldEvict && eldest != null) {
                android.util.Log.i("RDBManager", "Evicting RDB cache for: ${eldest.key} (LRU)")
            }
            return shouldEvict
        }
    }

    // loadingSystems can be just a private set now, guarding with mutex is enough for the check-then-act
    private val loadingSystems = HashSet<String>() 
    private val mutex = Mutex()

    /**
     * Resolves a shorthand or custom name to a canonical Libretro RDB name.
     */
    fun resolveLibretroName(input: String): String {
        // Strip suffixes first to avoid double extensions and cache misses
        val clean = input.removeSuffix(".rdb").removeSuffix(".lpl").trim()
        val lower = clean.lowercase()
        
        // 1. Nintendo
        if (lower == "nes" || lower == "famicom" || lower == "nintendo" || (lower.contains("nintendo") && lower.contains("nes"))) {
            return "Nintendo - Nintendo Entertainment System"
        }
        if (lower == "snes" || lower == "super famicom" || lower == "super nintendo" || (lower.contains("nintendo") && lower.contains("snes"))) {
            return "Nintendo - Super Nintendo Entertainment System"
        }
        if (lower == "gb" || lower == "gameboy") return "Nintendo - Game Boy"
        if (lower == "gbc" || lower == "gameboy color") return "Nintendo - Game Boy Color"
        if (lower == "gba" || lower == "gameboy advance") return "Nintendo - Game Boy Advance"
        if (lower == "n64" || lower == "nintendo 64") return "Nintendo - Nintendo 64"
        
        // 2. Sega
        if (lower == "genesis" || lower == "megadrive" || lower == "mega drive" || lower == "sega") {
            // "sega" is generic but usually maps to Mega Drive in many playlists
            return "Sega - Mega Drive - Genesis"
        }
        if (lower == "mastersystem" || lower == "master system") return "Sega - Master System - Mark III"
        
        // 3. Sony
        if (lower == "psx" || lower == "ps1" || lower == "playstation" || lower == "sony") {
             return "Sony - PlayStation"
        }
        
        return clean
    }

    suspend fun isSystemLoaded(systemName: String): Boolean = mutex.withLock {
        return systemCache.containsKey(systemName)
    }

    suspend fun unloadSystem(systemName: String) = mutex.withLock {
        systemCache.remove(systemName)
        android.util.Log.i("RDBManager", "Unloaded $systemName from memory")
    }

    suspend fun unloadAll() = mutex.withLock {
        systemCache.clear()
        android.util.Log.i("RDBManager", "Cleared all RDB cache")
    }

    suspend fun getMetadata(sysName: String, gameLabel: String, crc: String? = null, hintPath: String? = null): Map<String, Any>? {
        val systemName = resolveLibretroName(sysName)
        if (systemName != sysName) android.util.Log.d("RDBManager", "Resolved system name: $sysName -> $systemName")
        
        val index = mutex.withLock { systemCache[systemName] } ?: return null
        
        // Priority 1: CRC Match (Exact & Fastest)
        if (!crc.isNullOrEmpty() && crc != "DETECT" && crc != "00000000") {
             val cleanCrc = crc.trim().uppercase()
             val entry = index.byCrc[cleanCrc]
             if (entry != null) {
                 android.util.Log.v("RDBManager", "Match SUCCESS by CRC: $cleanCrc")
                 return entry
             }
        }
        
        // Priority 2: RomName Match (Matches filename)
        if (!hintPath.isNullOrEmpty()) {
            val fileName = File(hintPath).name
            val nameWithoutExt = File(hintPath).nameWithoutExtension
            
            val entry = index.byRomName[fileName] ?: index.byRomName[nameWithoutExt]
            if (entry != null) {
                android.util.Log.v("RDBManager", "Match SUCCESS by RomName: $fileName")
                return entry
            }
        }
        
        // Priority 3: Exact Name Match
        val exactCandidates = index.byName[gameLabel.trim()]
        if (!exactCandidates.isNullOrEmpty()) {
            android.util.Log.v("RDBManager", "Exact name matches found: ${exactCandidates.size} for $gameLabel")
            return findBestMatch(exactCandidates, gameLabel, hintPath)
        }
        
        // Priority 4: Fuzzy / Clean Name Match
        val cleanLabel = sanitizeName(gameLabel)
        val cleanCandidates = index.byCleanName[cleanLabel]
        if (!cleanCandidates.isNullOrEmpty()) {
            android.util.Log.v("RDBManager", "Clean name matches found: ${cleanCandidates.size} for $cleanLabel")
            return findBestMatch(cleanCandidates, gameLabel, hintPath)
        }
        
        // Priority 5: PHOENIX Super-Clean Match (Deep symbol alignment for 709 retail set)
        // Bridges gaps like "Battletoads & Double Dragon" vs "Battletoads-Double Dragon"
        val superCleanLabel = superSanitizeName(gameLabel)
        val superCandidates = index.bySuperCleanName[superCleanLabel]
        if (!superCandidates.isNullOrEmpty()) {
            android.util.Log.v("RDBManager", "Super-Clean match SUCCESS: $superCleanLabel")
            return findBestMatch(superCandidates, gameLabel, hintPath)
        }
        
        android.util.Log.w("RDBManager", "No RDB match found for: $gameLabel (CRC: $crc)")
        return null
    }

    /**
     * PHOENIX: Finds all "official" names in the RDB that match the super-sanitized version 
     * of the provided name. This allows finding tagged names (USA, Europe) even if 
     * the provided name is short.
     */
    suspend fun getAllOfficialNames(sysName: String, gameName: String): List<String> {
        val systemName = resolveLibretroName(sysName)
        val index = mutex.withLock { systemCache[systemName] } ?: return emptyList()
        
        val superClean = superSanitizeName(gameName)
        val candidates = index.bySuperCleanName[superClean] ?: return emptyList()
        
        // PHOENIX V7.9.4: Prioritize and cap candidates to avoid "Candidate Explosion"
        // (e.g. 100+ hacks/translations for Final Fantasy VI)
        val prioritizedNames = candidates
            .asSequence()
            .map { entry ->
                val name = entry["name"] as? String ?: ""
                val region = (entry["region"] as? String)?.lowercase() ?: ""
                val isHack = name.contains("hack", ignoreCase = true) || name.contains("[h", ignoreCase = true)
                val isPseudo = name.contains("proto", ignoreCase = true) || name.contains("beta", ignoreCase = true)
                
                // Weighting system: lower score = higher priority
                var score = 100
                if (region.contains("usa") || region.contains("world") || region.contains("europe")) score -= 50
                if (isHack || isPseudo) score += 200
                
                Triple(name, score, name.length)
            }
            .filter { it.first.isNotEmpty() }
            .sortedWith(compareBy<Triple<String, Int, Int>> { it.second }.thenBy { it.third }) // Priority then shortest name
            .map { it.first }
            .distinct()
            .take(12) // Hard cap to prevent "Centaine de fois" loops
            .toList()

        android.util.Log.i("RDBManager", "Found ${prioritizedNames.size} prioritized official names for '$gameName' (key: '$superClean')")
        return prioritizedNames
    }

    /**
     * Searches for games matching the query string (fuzzy/partial match).
     * Returns a list of candidates sorted by relevance.
     */
    suspend fun findCandidates(sysName: String, query: String): List<Map<String, Any>> {
        val systemName = resolveLibretroName(sysName)
        val index = mutex.withLock { systemCache[systemName] }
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
        val queryRomRegion = detectRegion(lowerQuery)
        val cleanQuery = sanitizeName(query)
        
        val finalResults = results.sortedByDescending { entry ->
            val name = (entry["name"] as? String) ?: ""
            var score = 0
            
            if (name.equals(query, ignoreCase = true)) score += 100
            else if (name.startsWith(query, ignoreCase = true)) score += 50
            else if (sanitizeName(name).equals(cleanQuery, ignoreCase = true)) score += 40
            
            // Region preference (Europe/World/USA)
            val region = entry["_region"] as? String ?: detectRegion(name)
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
        val best = candidates.maxByOrNull { entry ->
            val entryName = entry["name"] as? String ?: ""
            calculateScore(entry, entryName, originalLabel, hintPath)
        } ?: candidates[0]
        
         val bestName = best["name"] as? String
        android.util.Log.v("RDBManager", "findBestMatch selected: $bestName")
        return best
    }

    private fun calculateScore(entry: Map<String, Any>, dbName: String, originalLabel: String, hintPath: String?): Int {
        var score = 0
        val dbRegion = entry["_region"] as? String ?: detectRegion(dbName)
        val romRegion = detectRegion(originalLabel) ?: (hintPath?.let { detectRegion(it) })
        val dbRomName = entry["rom_name"] as? String
        
        // 1. Exact RomName (Filename) Match (+100) - HIGHEST PRIORITY
        if (!hintPath.isNullOrEmpty()) {
            val file = File(hintPath)
            val fileName = file.name
            val baseName = file.nameWithoutExtension
            
            if (dbRomName != null) {
                if (dbRomName.equals(fileName, ignoreCase = true) || 
                    dbRomName.equals(baseName, ignoreCase = true) ||
                    dbRomName.substringBeforeLast('.').equals(baseName, ignoreCase = true)) {
                    score += 100
                }
            }
        }

        // 2. Matching Region (+50)
        if (romRegion != null && dbRegion == romRegion) {
            score += 50
        }
        
        // 3. Default Priority if ROM region is unknown
        if (romRegion == null) {
            score += when (dbRegion) {
                "USA" -> 30
                "World" -> 25
                "Europe" -> 20
                else -> 0
            }
        }
        
        // 4. Exact String match in RDB name (+10)
        if (dbName.contains(originalLabel, ignoreCase = true)) score += 10
        
        // 5. PHOENIX: Metadata Richness (+5 each for critical fields)
        // Helps distinguish between minimalist and rich duplicate entries in RDB
        if (entry.containsKey("genre")) score += 5
        if (entry.containsKey("releaseyear")) score += 5
        if (entry.containsKey("developer")) score += 5
        if (entry.containsKey("description") && (entry["description"] as? String)?.length ?: 0 > dbName.length) score += 5
        
        return score
    }

    private fun detectRegion(text: String): String? {
        val t = text.uppercase()
        return when {
            t.contains(" (USA)") || t.contains(" (CANADA)") || t.contains(" (U)") -> "USA"
            t.contains(" (JAPAN)") || t.contains(" (J)") -> "Japan"
            t.contains(" (WORLD)") -> "World"
            t.contains(" (EUROPE)") || t.contains(" (FRANCE)") || t.contains(" (GERMANY)") || 
            t.contains(" (SPAIN)") || t.contains(" (ITALY)") || t.contains(" (UK)") || t.contains(" (E)") -> "Europe"
            t.contains(" (ASIA)") || t.contains(" (CHINA)") || t.contains(" (KOREA)") -> "Asia"
            t.contains(" (BRAZIL)") -> "Brazil"
            else -> null
        }
    }

    suspend fun loadSystem(context: Context, sysName: String, forceReload: Boolean = false) {
        val systemName = resolveLibretroName(sysName)
        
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
                    
                    var rdbMsgPack: RMsgPack? = null
                    
                    if (rdbFile.exists()) {
                        android.util.Log.i("RDBManager", "Loading RDB for $systemName from ${rdbFile.absolutePath}")
                        rdbMsgPack = RMsgPack(rdbFile)
                    } else {
                        // FALLBACK: Load from assets/rdb/ (Bundled with APK)
                        try {
                            val assetPath = "rdb/$systemName.rdb"
                            val assetStream = context.assets.open(assetPath)
                            android.util.Log.i("RDBManager", "Loading RDB for $systemName from APK Assets: $assetPath")
                            rdbMsgPack = RMsgPack(assetStream)
                        } catch (e: Exception) {
                            android.util.Log.w("RDBManager", "RDB not found in assets: $systemName.rdb")
                        }
                    }
                    
                    if (rdbMsgPack != null) {
                        val mapName = HashMap<String, MutableList<Map<String, Any>>>()
                        val mapCrc = HashMap<String, Map<String, Any>>()
                        val mapClean = HashMap<String, MutableList<Map<String, Any>>>()
                        val mapSuperClean = HashMap<String, MutableList<Map<String, Any>>>() // PHOENIX
                        val mapRomName = HashMap<String, Map<String, Any>>() // PHOENIX: Added
                        
                        var entryCount = 0
                        rdbMsgPack.processEntries(keyFilter = { it in ALLOWED_KEYS }) { rawEntry ->
                            entryCount++
                            // PHOENIX: Convert to mutable and pre-detect region to avoid repeated costly string scans during search
                            val entry = rawEntry.toMutableMap()
                            val name = entry["name"] as? String
                            if (name != null) {
                                val region = detectRegion(name)
                                if (region != null) entry["_region"] = region
                                
                                mapName.getOrPut(name) { mutableListOf() }.add(entry)
                                
                                // Index by Clean Name
                                val clean = sanitizeName(name)
                                if (clean.isNotEmpty()) {
                                    mapClean.getOrPut(clean) { mutableListOf() }.add(entry)
                                }
                                
                                // Index by Super-Clean Name (Deep symbol alignment)
                                val superClean = superSanitizeName(name)
                                if (superClean.isNotEmpty()) {
                                    mapSuperClean.getOrPut(superClean) { mutableListOf() }.add(entry)
                                }
                            }
                            
                            // Index by CRC
                            val crcField = entry["crc"] ?: entry["crc32"]
                            if (crcField is ByteArray) {
                                val hexChars = CharArray(crcField.size * 2)
                                for (j in crcField.indices) {
                                    val v = crcField[j].toInt() and 0xFF
                                    hexChars[j * 2] = HEX_CHARS[v ushr 4]
                                    hexChars[j * 2 + 1] = HEX_CHARS[v and 0x0F]
                                }
                                val crcString = String(hexChars)
                                mapCrc[crcString] = entry
                            } else if (crcField is Number) {
                                val crcString = "%08X".format(crcField.toLong() and 0xFFFFFFFFL)
                                mapCrc[crcString] = entry
                            } else if (crcField is String) {
                                mapCrc[crcField.uppercase()] = entry
                            }
                            
                            // Serial? (For PSX etc)
                            val serial = entry["serial"] as? String
                            if (serial != null) {
                                 mapCrc[serial.trim().uppercase()] = entry
                            }

                            // Index by RomName (Filename)
                            val romName = entry["rom_name"] as? String
                            if (romName != null) {
                                mapRomName[romName] = entry
                                
                                val baseName = romName.substringBeforeLast('.', romName)
                                if (baseName != romName) {
                                    mapRomName[baseName] = entry
                                }
                            }
                        }
                        
                        systemCache[systemName] = SystemIndex(mapName, mapCrc, mapClean, mapSuperClean, mapRomName)
                        android.util.Log.i("RDBManager", "Loaded $entryCount entries for $systemName")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("RDBManager", "Failed to load system: $systemName", e)
            } finally {
                loadingSystems.remove(systemName)
            }
        }
    }
    
    
    /**
     * PHOENIX: Ultra-robust sanitization that aligns with Libretro Scrapping Nomenclature.
     * Replaces symbols (& -> and), ignores non-alphanumeric, and normalizes spacing.
     * This fixes matching for the 709 retail ROM set where filenames vary slightly from RDB.
     */
    private fun superSanitizeName(name: String): String {
        // 1. Initial cleanup (Remove tags)
        var s = name.substringBefore("(").substringBefore("[").trim().lowercase()
        
        // 2. Libretro Article Inversion
        ARTICLES.forEach { art ->
            if (s.endsWith(", $art")) s = s.removeSuffix(", $art").trim()
            if (s.startsWith("$art ")) s = s.removePrefix("$art ").trim()
        }
        
        // 3. PHOENIX: Normalization (Numerals, Symbols)
        s = com.retroplayarch.browser.retroplay.util.RomanNumeralUtils.replaceRomanWithArabic(s)
        s = s.replace("&", "and")
        
        // 4. Strip ALL non-alphanumeric characters (Extreme fuzziness)
        s = s.replace(RE_NON_ALPHANUM, " ")
        
        // 5. Collapse spaces and trim
        return s.replace(RE_SPACES, " ").trim()
    }

    private fun sanitizeName(name: String): String {
        // 1. Remove brackets and parentheses
        var clean = name.substringBefore("(").substringBefore("[").trim()
        
        // 2. Handle NES-specific article inversions
        ARTICLES.forEach { art ->
            val suffix = ", $art"
            if (clean.endsWith(suffix, ignoreCase = true)) {
                clean = clean.removeSuffix(suffix).trim()
            }
            if (clean.startsWith("$art ", ignoreCase = true)) {
                clean = clean.removePrefix("$art ").trim()
            }
        }
        
        // 3. Cleanup trailing commas and extra spaces
        return clean.removeSuffix(",").trim().lowercase()
    }
}
