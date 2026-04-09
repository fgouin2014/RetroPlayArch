package com.retroplayarch.browser.retroplay.db

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object RDBManager {

    private var sqliteHelper: RDBSqliteHelper? = null
    private val mutex = Mutex()
    private val md5Cache = android.util.LruCache<String, Map<String, Any>>(500)
    private val nameCache = android.util.LruCache<String, Map<String, Any>>(1000)
    
    // PHOENIX V8.1: High-Performance Caching for Metadata Pipeline
    private val platformNameCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val officialNamesCache = android.util.LruCache<String, List<String>>(10000)

    private val ARTICLES = listOf("a", "an", "the")
    private val RE_NON_ALPHANUM = Regex("[^a-zA-Z0-9]")
    private val RE_SPACES = Regex("\\s+")

    /**
     * Resolves a shorthand or custom name to a canonical Libretro RDB name.
     */
    suspend fun resolveLibretroName(input: String): String {
        // Strip suffixes first to avoid double extensions and cache misses
        val clean = input.removeSuffix(".rdb").removeSuffix(".lpl").trim()
        val cached = platformNameCache[clean]
        if (cached != null) return cached

        val lower = clean.lowercase()
        
        // 1. Static Hardcoded Overrides (Fast)
        val resolved = when {
            lower == "nes" || lower == "famicom" || lower == "nintendo" || (lower.contains("nintendo") && lower.contains("nes")) -> "Nintendo Entertainment System"
            lower == "snes" || lower == "super famicom" || lower == "super nintendo" || (lower.contains("nintendo") && lower.contains("snes")) -> "Super Nintendo Entertainment System"
            lower == "gb" || lower == "gameboy" || lower == "nintendo game boy" -> "Game Boy"
            lower == "gbc" || lower == "gameboy color" -> "Game Boy Color"
            lower == "gba" || lower == "gameboy advance" -> "Game Boy Advance"
            lower == "n64" || lower == "nintendo 64" -> "Nintendo 64"
            lower == "genesis" || lower == "megadrive" || lower == "mega drive" || lower == "sega" -> "Mega Drive - Genesis"
            lower == "sms" || lower == "mastersystem" || lower == "master system" -> "Master System - Mark III"
            lower == "psx" || lower == "ps1" || lower == "playstation" || lower == "sony" -> "PlayStation"
            lower == "mame" || lower == "fbneo" || lower == "arcade" -> "Arcade"
            lower == "neogeo" || lower == "neo geo" -> "SNK Neo Geo"
            lower == "pce" || lower == "turbografx" || lower == "pc engine" -> "PC Engine - TurboGrafx 16"
            lower == "tg16" || lower == "turbografx 16" -> "PC Engine - TurboGrafx 16"
            lower == "cv" || lower == "colecovision" -> "ColecoVision"
            lower == "cpc" || lower == "amstrad" -> "Amstrad - CPC"
            lower == "msx" || lower == "msx2" -> "MSX"
            lower == "zx" || lower == "spectrum" -> "ZX Spectrum"
            else -> clean // Fallback to fuzzy DB matching in RDBSqliteHelper.getPlatformId
        }

        platformNameCache[clean] = resolved
        return resolved
    }

    suspend fun isSystemLoaded(): Boolean = mutex.withLock {
        return sqliteHelper != null
    }

    suspend fun unloadSystem() {
        // SQLite backend: No-op for individual systems as they are all in one DB
    }

    suspend fun unloadAll() = mutex.withLock {
        sqliteHelper?.close()
        sqliteHelper = null
        md5Cache.evictAll()
        nameCache.evictAll()
        platformNameCache.clear()
        officialNamesCache.evictAll()
        android.util.Log.i("RDBManager", "Closed SQLite RDB connection and cleared all performance caches")
    }

    suspend fun getMetadataBulk(context: Context, sysName: String, gameLabels: List<String>): Map<String, Map<String, Any>> {
        val helper = mutex.withLock { 
            if (sqliteHelper == null) loadSystem(context, sysName)
            sqliteHelper
        } ?: return emptyMap()

        val systemName = resolveLibretroName(sysName)
        val result = mutableMapOf<String, Map<String, Any>>()
        val missingNames = mutableListOf<String>()

        gameLabels.forEach { label ->
            val cacheKey = "${systemName}_$label"
            val cached = nameCache.get(cacheKey)
            if (cached != null) {
                result[label] = cached
            } else {
                missingNames.add(label)
            }
        }

        if (missingNames.isEmpty()) return result

        val bulkResults = helper.findByNameBulk(systemName, missingNames)
        
        missingNames.forEach { label ->
            val matches = bulkResults[label] ?: emptyList()
            if (matches.isNotEmpty()) {
                val best = findBestMatch(matches, label, null)
                nameCache.put("${systemName}_$label", best)
                result[label] = best
            } else {
                val searchResults = try { helper.searchGames(systemName, sanitizeName(label)) } catch(e: Exception) { emptyList() }
                if (searchResults.isNotEmpty()) {
                    val best = findBestMatch(searchResults, label, null)
                    nameCache.put("${systemName}_$label", best)
                    result[label] = best
                }
            }
        }
        return result
    }

    suspend fun getMetadata(context: Context, sysName: String, gameLabel: String, md5: String = "", hintPath: String? = null): Map<String, Any>? {
        val helper = mutex.withLock { 
            if (sqliteHelper == null) loadSystem(context, sysName)
            sqliteHelper
        } ?: return null

        val systemName = resolveLibretroName(sysName)
        
        // Priority 1: MD5 Match (Best)
        if (md5.isNotEmpty()) {
            val md5Key = "${systemName}_$md5"
            val cached = md5Cache.get(md5Key)
            if (cached != null) return cached

            val result = helper.findByMd5(md5, systemName)
            if (result != null) {
                md5Cache.put(md5Key, result)
                return result
            }
        }

        // Priority 2: Name Match
        val nameKey = "${systemName}_$gameLabel"
        val cachedName = nameCache.get(nameKey)
        if (cachedName != null) return cachedName

        val nameResults = helper.findByName(systemName, gameLabel)
        if (nameResults.isNotEmpty()) {
            val best = findBestMatch(nameResults, gameLabel, hintPath)
            nameCache.put(nameKey, best)
            return best
        }
        
        // Priority 3: Fuzzy Search for clean/super-clean logic
        val searchResults = helper.searchGames(systemName, sanitizeName(gameLabel))
        if (searchResults.isNotEmpty()) {
            android.util.Log.v("RDBManager", "Fuzzy search results found: ${searchResults.size}")
            val best = findBestMatch(searchResults, gameLabel, hintPath)
            if (best != null) nameCache.put(nameKey, best)
            return best
        }

        android.util.Log.v("RDBManager", "No SQLite match found for: $gameLabel (MD5: $md5)")
        return null
    }

    suspend fun getAllOfficialNames(sysName: String, gameName: String): List<String> {
        val helper = mutex.withLock { sqliteHelper } ?: return emptyList()
        val systemName = resolveLibretroName(sysName)
        
        val cacheKey = "${systemName}_${gameName}"
        val cached = officialNamesCache.get(cacheKey)
        if (cached != null) return cached

        // Broad search to find candidates for name expansion
        val candidates = helper.searchGames(systemName, sanitizeName(gameName))
        if (candidates.isEmpty()) {
            officialNamesCache.put(cacheKey, emptyList())
            return emptyList()
        }
        
        val official = candidates
            .asSequence()
            .map { entry ->
                val name = entry["name"] as? String ?: ""
                val region = (entry["region"] as? String)?.lowercase() ?: ""
                val isHack = name.contains("hack", ignoreCase = true) || name.contains("[h", ignoreCase = true)
                val isPseudo = name.contains("proto", ignoreCase = true) || name.contains("beta", ignoreCase = true)
                
                var score = 100
                if (region.contains("usa") || region.contains("world") || region.contains("europe")) score -= 50
                if (isHack || isPseudo) score += 200
                
                Triple(name, score, name.length)
            }
            .filter { it.first.isNotEmpty() }
            .sortedWith(compareBy<Triple<String, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
            .distinct()
            .take(12)
            .toList()
            
        officialNamesCache.put(cacheKey, official)
        return official
    }

    suspend fun findCandidates(sysName: String, query: String): List<Map<String, Any>> {
        val helper = mutex.withLock { sqliteHelper } ?: return emptyList()
        val systemName = resolveLibretroName(sysName)
        if (query.length < 2) return emptyList()

        val results = helper.searchGames(systemName, query)
        
        // Re-apply relevance scoring in Kotlin (better control than SQL LIKE)
        val cleanQuery = sanitizeName(query)
        return results.sortedByDescending { entry ->
            val name = (entry["name"] as? String) ?: ""
            var score = 0
            if (name.equals(query, ignoreCase = true)) score += 100
            else if (name.startsWith(query, ignoreCase = true)) score += 50
            else if (sanitizeName(name).equals(cleanQuery, ignoreCase = true)) score += 40
            score
        }.take(30)
    }

    private fun findBestMatch(candidates: List<Map<String, Any>>, originalLabel: String, hintPath: String?): Map<String, Any> {
        if (candidates.size == 1) return candidates[0]
        val best = candidates.maxByOrNull { entry ->
            val entryName = entry["name"] as? String ?: ""
            calculateScore(entry, entryName, originalLabel, hintPath)
        } ?: candidates[0]
        return best
    }

    private fun calculateScore(entry: Map<String, Any>, dbName: String, originalLabel: String, hintPath: String?): Int {
        var score = 0
        val dbRegion = entry["region"] as? String ?: detectRegion(dbName)
        val romRegion = detectRegion(originalLabel) ?: (hintPath?.let { detectRegion(it) })
        
        if (!hintPath.isNullOrEmpty()) {
            val fileName = File(hintPath).name
            val dbRomName = entry["rom_name"] as? String
            if (dbRomName != null && dbRomName.equals(fileName, ignoreCase = true)) score += 100
        }

        if (romRegion != null && dbRegion == romRegion) score += 50
        if (romRegion == null) {
            score += when (dbRegion) {
                "USA" -> 30
                "World" -> 25
                "Europe" -> 20
                else -> 0
            }
        }
        
        if (dbName.contains(originalLabel, ignoreCase = true)) score += 10
        if (entry.containsKey("genre")) score += 5
        if (entry.containsKey("releaseyear")) score += 5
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

    suspend fun loadSystem(context: Context, sysName: String, forceReload: Boolean = false) = mutex.withLock {
        if (sqliteHelper == null || forceReload) {
            sqliteHelper?.close()
            sqliteHelper = RDBSqliteHelper(context.applicationContext)
            android.util.Log.i("RDBManager", "Initialized SQLite RDB helper")
        }
    }
    
    // Legacy sanitization logic maintained for broad searches
    private fun superSanitizeName(name: String): String {
        var s = name.substringBefore("(").substringBefore("[").trim().lowercase()
        ARTICLES.forEach { art ->
            if (s.endsWith(", $art")) s = s.removeSuffix(", $art").trim()
            if (s.startsWith("$art ")) s = s.removePrefix("$art ").trim()
        }
        // PHOENIX: Removed Roman conversions
        s = s.replace("&", "and")
        s = s.replace(RE_NON_ALPHANUM, " ")
        return s.replace(RE_SPACES, " ").trim()
    }

    private fun sanitizeName(name: String): String {
        var clean = name.substringBefore("(").substringBefore("[").trim()
        ARTICLES.forEach { art ->
            val suffix = ", $art"
            if (clean.endsWith(suffix, ignoreCase = true)) clean = clean.removeSuffix(suffix).trim()
            if (clean.startsWith("$art ", ignoreCase = true)) clean = clean.removePrefix("$art ").trim()
        }
        return clean.removeSuffix(",").trim().lowercase()
    }
}
