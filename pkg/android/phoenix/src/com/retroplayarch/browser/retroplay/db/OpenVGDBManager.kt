package com.retroplayarch.browser.retroplay.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * OpenVGDBManager - Handles lookups in the pre-populated openvgdb.sqlite database.
 * Used for high-fidelity CRC-based matching.
 */
object OpenVGDBManager {

    private var database: SQLiteDatabase? = null
    private const val DB_NAME = "openvgdb.sqlite"
    private val columnCache = mutableMapOf<String, Int>()
    private var cachedNameColumn: String? = null
    private val nameCache = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
    private val missCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val loadMutex = Mutex()
    // PHOENIX: Throttle concurrent SQLite queries to prevent disk I/O thrashing
    private val querySemaphore = kotlinx.coroutines.sync.Semaphore(4)

    /**
     * Extracts the database from assets to internal storage if necessary and opens it.
     */
    suspend fun ensureLoaded(context: Context) = loadMutex.withLock {
        if (database != null) return@withLock
        
        withContext(Dispatchers.IO) {
            try {
                val dbFile = File(context.filesDir, "databases/$DB_NAME")
                if (!dbFile.exists()) {
                    dbFile.parentFile?.mkdirs()
                    context.assets.open("database/$DB_NAME").use { input ->
                        FileOutputStream(dbFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    android.util.Log.i("OpenVGDB", "Database extracted from assets")
                }
                
                // Open in READWRITE temporarily to create indexes if needed
                val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            
            // CRITICAL: Ensure indexes exist for speed.
            // romHashCRC is used for primary lookups. Name lookups are the second bottleneck.
            try {
                // Check if we need to upgrade indexes (e.g. for COLLATE NOCASE)
                val prefs = context.getSharedPreferences("openvgdb_prefs", Context.MODE_PRIVATE)
                val lastIndexVersion = prefs.getInt("index_version", 0)
                val CURRENT_INDEX_VERSION = 2
                
                if (lastIndexVersion < CURRENT_INDEX_VERSION) {
                    android.util.Log.i("OpenVGDB", "Upgrading indexes to version $CURRENT_INDEX_VERSION...")
                    db.execSQL("DROP INDEX IF EXISTS idx_roms_crc")
                    db.execSQL("DROP INDEX IF EXISTS idx_roms_name")
                    prefs.edit().putInt("index_version", CURRENT_INDEX_VERSION).apply()
                }

                db.execSQL("CREATE INDEX IF NOT EXISTS idx_roms_crc ON ROMS (romHashCRC)")
                
                // Detect name column for indexing
                val nameCol = try {
                    db.rawQuery("PRAGMA table_info(ROMS)", null).use { cursor ->
                        var found = "romFileName"
                        val nameIdx = cursor.getColumnIndex("name")
                        while (cursor.moveToNext()) {
                            val colName = if (nameIdx != -1) cursor.getString(nameIdx) else ""
                            if (colName == "name") { found = "name"; break }
                            if (colName == "romName") found = "romName"
                        }
                        found
                    }
                } catch (e: Exception) { "romFileName" }
                
                // Use COLLATE NOCASE to allow indexes to be used with LIKE 'prefix%' and case-insensitive matches
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_roms_name ON ROMS ($nameCol COLLATE NOCASE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_roms_filename ON ROMS (romFileName COLLATE NOCASE)")
                
                android.util.Log.i("OpenVGDB", "Indexes verified/created on ROMS ($nameCol, romFileName, romHashCRC) with NOCASE support")
            } catch (e: Exception) {
                android.util.Log.e("OpenVGDB", "Failed to create indexes: ${e.message}")
            }
            
            database = db
            android.util.Log.i("OpenVGDB", "Database opened successfully (RW mode for indexing)")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

    /**
     * Looks up metadata for a game by its CRC32.
     * Table: ROMS, Columns: romID, romHashCRC, name, releaseDate, genre, developer, etc.
     * Note: CRC in OpenVGDB is often stored as HEX string.
     */
    suspend fun getMetadataByCrc(crc: String, sanitize: Boolean = true, systemHint: String? = null): Map<String, String>? = querySemaphore.withPermit {
        val db = database ?: return@withPermit null
        if (crc.isEmpty()) return@withPermit null
        
        val startTime = System.currentTimeMillis()
        val cleanCrc = crc.trim().uppercase()
        val normalizedHint = normalizeSystemHint(systemHint ?: "")
        val query = if (systemHint != null) {
            "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE r.romHashCRC = ? AND rel.TEMPsystemName LIKE ? LIMIT 1"
        } else {
            "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE r.romHashCRC = ? LIMIT 1"
        }
        val args = if (systemHint != null) arrayOf(cleanCrc, "%$normalizedHint%") else arrayOf(cleanCrc)
        
        return try {
            val cursor = try {
                db.rawQuery(query, args)
            } catch (e: Exception) {
                // PHOENIX: Fallback if romSystemName is missing in this DB
                db.rawQuery("SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE r.romHashCRC = ? LIMIT 1", arrayOf(cleanCrc))
            }
            cursor.use { cursor ->
                if (cursor.moveToFirst()) {
                    val result = mutableMapOf<String, String>()
                    val keys = listOf("releaseDate", "romReleaseDate", "genre", "romGenre", "developer", "publisher", "description", "name", "users", "romUsers", "releaseTitleName", "TEMPsystemName")
                    
                    keys.forEach { key ->
                        val index = if (columnCache.containsKey(key)) {
                            columnCache[key]!!
                        } else {
                            val idx = cursor.getColumnIndex(key)
                            columnCache[key] = idx
                            idx
                        }

                        if (index != -1) {
                            var value = cursor.getString(index).orEmpty()
                            val targetKey = when (key) {
                                "romReleaseDate" -> "releaseDate"
                                "romGenre" -> "genre"
                                "romUsers" -> "users"
                                "releaseTitleName" -> "name"
                                "TEMPsystemName" -> "system"
                                else -> key
                            }

                            // PHOENIX: Clean up titles from OpenVGDB (remove (USA), [!], .zip, etc)
                            if ((targetKey == "name" || targetKey == "releaseTitleName") && sanitize) {
                                value = sanitizeName(value)
                            }

                            if (!result.containsKey(targetKey) || result[targetKey].isNullOrEmpty()) {
                                result[targetKey] = value
                            }
                        }
                    }
                    val duration = System.currentTimeMillis() - startTime
                    if (duration > 50) {
                        android.util.Log.w("OpenVGDB", "Slow query for CRC $cleanCrc: ${duration}ms")
                    }
                    result
                } else null
            }
        } catch (e: Exception) {
            android.util.Log.e("OpenVGDB", "Error querying metadata by CRC: ${e.message}")
            null
        }
    }

    /**
     * Looks up metadata for a game by its MD5 hash.
     * Fallback when CRC is unavailable (e.g. DETECT, 00000000).
     */
    suspend fun getMetadataByMd5(md5: String, sanitize: Boolean = true, systemHint: String? = null): Map<String, String>? = querySemaphore.withPermit {
        val db = database ?: return@withPermit null
        if (md5.isBlank()) return@withPermit null

        val startTime = System.currentTimeMillis()
        val cleanMd5 = md5.trim().uppercase()
        val normalizedHint = normalizeSystemHint(systemHint ?: "")
        val query = if (systemHint != null) {
            "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE r.romHashMD5 = ? AND rel.TEMPsystemName LIKE ? LIMIT 1"
        } else {
            "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE r.romHashMD5 = ? LIMIT 1"
        }
        val args = if (systemHint != null) arrayOf(cleanMd5, "%$normalizedHint%") else arrayOf(cleanMd5)
        
        return try {
            val cursor = try {
                db.rawQuery(query, args)
            } catch (e: Exception) {
                // PHOENIX: Fallback if romSystemName is missing in this DB
                db.rawQuery("SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE r.romHashMD5 = ? LIMIT 1", arrayOf(cleanMd5))
            }
            cursor.use { cursor ->
                if (cursor.moveToFirst()) {
                    val result = mutableMapOf<String, String>()
                    val keys = listOf("releaseDate", "romReleaseDate", "genre", "romGenre", "developer", "publisher", "description", "name", "users", "romUsers", "releaseTitleName", "TEMPsystemName")
                    
                    keys.forEach { key ->
                        val index = if (columnCache.containsKey(key)) {
                            columnCache[key]!!
                        } else {
                            val idx = cursor.getColumnIndex(key)
                            columnCache[key] = idx
                            idx
                        }

                        if (index != -1) {
                            var value = cursor.getString(index).orEmpty()
                            val targetKey = when (key) {
                                "romReleaseDate" -> "releaseDate"
                                "romGenre" -> "genre"
                                "romUsers" -> "users"
                                else -> key
                            }
                            if (targetKey == "name" && sanitize) value = sanitizeName(value)
                            if (!result.containsKey(targetKey) || result[targetKey].isNullOrEmpty()) {
                                result[targetKey] = value
                            }
                        }
                    }
                    val duration = System.currentTimeMillis() - startTime
                    if (duration > 50) {
                        android.util.Log.w("OpenVGDB", "Slow query for MD5 $cleanMd5: ${duration}ms")
                    }
                    result
                } else null
            }
        } catch (e: Exception) {
            android.util.Log.e("OpenVGDB", "Error querying metadata by MD5: ${e.message}")
            null
        }
    }

    /**
     * Fallback: Lookup by Name if CRC fails.
     * @param hintPath Optional path or filename used for region disambiguation (e.g. "USA", "Japan")
     */
    suspend fun getMetadataByName(name: String, hintPath: String? = null, strict: Boolean = false, bypassCache: Boolean = false, sanitize: Boolean = true, systemHint: String? = null): Map<String, String>? = querySemaphore.withPermit {
        val db = database ?: return@withPermit null
        // PHOENIX: Safety guard — an empty name would match everything via LIKE '%%', returning garbage
        if (name.isBlank()) return@withPermit null
        val startTime = System.currentTimeMillis()
        val cleanName = name.trim()


        // MEMORY CACHE: Quick return if we already matched this exact string in this session
        // (skip if bypassCache — user-initiated searches should always hit the DB)
        if (!bypassCache) {
            nameCache[name]?.let { return@withPermit it }
        }
        
        // MISS CACHE: Skip if explicitly bypassed (e.g. user clicked [AUTO] manually)
        if (!bypassCache && missCache.containsKey(name)) {
            return@withPermit null
        }


        // Detect the correct name column dynamically once to avoid crashes and redundant PRAGMA calls
        val nameColumn = cachedNameColumn ?: try {
            db.rawQuery("PRAGMA table_info(ROMS)", null).use { cursor ->
                var found = "romFileName"
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    val colName = if (nameIdx != -1) cursor.getString(nameIdx) else ""
                    if (colName == "name") { found = "name"; break }
                    if (colName == "romName") found = "romName"
                    if (colName == "releaseTitleName") found = "releaseTitleName"
                }
                cachedNameColumn = found
                found
            }
        } catch (e: Exception) {
            "romFileName"
        }

        // Fetch multiple results (LIMIT 15) to allow region disambiguation.
        // We check BOTH releaseTitleName and romFileName
        val nameCol = if (cachedNameColumn == "name") "releaseTitleName" else cachedNameColumn ?: "releaseTitleName"
        val normalizedHint = normalizeSystemHint(systemHint ?: "")
        val exactQuery = if (systemHint != null) {
            "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE (rel.releaseTitleName = ? OR r.romFileName = ?) AND rel.TEMPsystemName LIKE ? LIMIT 15"
        } else {
            "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE (rel.releaseTitleName = ? OR r.romFileName = ?) LIMIT 15"
        }
        val exactArgs = if (systemHint != null) arrayOf(cleanName, cleanName, "%$normalizedHint%") else arrayOf(cleanName, cleanName)
        
        android.util.Log.d("OpenVGDB", "Query (Name): '$exactQuery' with args: ${exactArgs.joinToString()}")
        
        fun queryDb(sql: String, args: Array<String>): List<Map<String, String>> {
            val results = mutableListOf<Map<String, String>>()
            val cursor = try {
                db.rawQuery(sql, args)
            } catch (e: Exception) {
                // Fallback to simple query if system-aware one fails
                db.rawQuery("SELECT * FROM ROMs WHERE romFileName = ? LIMIT 15", arrayOf(cleanName))
            }
            cursor.use { c ->
                while (c.moveToNext()) {
                    val result = mutableMapOf<String, String>()
                    val keys = listOf("releaseDate", "romReleaseDate", "genre", "romGenre", "developer", "publisher", "description", "releaseTitleName", "romName", "name", "romFileName", "users", "romUsers", "TEMPsystemName")
                    
                    keys.forEach { key ->
                        val index = if (columnCache.containsKey(key)) {
                            columnCache[key]!!
                        } else {
                            val idx = cursor.getColumnIndex(key)
                            columnCache[key] = idx
                            idx
                        }

                        if (index != -1) {
                            var value = cursor.getString(index).orEmpty()
                            val targetKey = when (key) {
                                "romReleaseDate" -> "releaseDate"
                                "romGenre" -> "genre"
                                "romUsers" -> "users"
                                "romName", "releaseTitleName", "romFileName" -> "name"
                                "TEMPsystemName" -> "system"
                                else -> key
                            }

                            // PHOENIX: Clean up titles
                            if (targetKey == "name" && sanitize) {
                                value = sanitizeName(value)
                            }

                            if (!result.containsKey(targetKey) || result[targetKey].isNullOrEmpty()) {
                                result[targetKey] = value
                            }
                        }
                    }
                    results.add(result)
                }
            }
            return results
        }

        fun findBestMatch(candidates: List<Map<String, String>>): Map<String, String>? {
            if (candidates.isEmpty()) return null
            if (candidates.size == 1 || hintPath == null) return candidates[0]

            val regions = listOf("USA", "Japan", "Europe", "World", "France", "Germany", "Italy", "Spain", "UK", "Australia")
            val targetRegions = regions.filter { hintPath.contains(it, ignoreCase = true) }
            
            if (targetRegions.isEmpty()) return candidates[0]

            return candidates.maxByOrNull { candidate ->
                var score = 0
                val candidateName = candidate["name"] ?: ""
                val candidateFile = candidate["romFileName"] ?: ""
                
                // 1. Region Scoring (+10 per matching region)
                targetRegions.forEach { region ->
                    if (candidateName.contains(region, ignoreCase = true) || 
                        candidateFile.contains(region, ignoreCase = true)) {
                        score += 10
                    }
                }
                
                // 2. Proximity Scoring: If hintPath contains candidateFile exactly (sans ext), massive boost
                val cleanFile = candidateFile.substringBeforeLast(".").trim()
                if (cleanFile.isNotEmpty() && hintPath.contains(cleanFile, ignoreCase = true)) {
                    score += 20
                }
                
                // 3. Negative scoring for mismatched regions if many targets detected
                if (targetRegions.contains("USA") && candidateName.contains("Japan")) score -= 5
                if (targetRegions.contains("Japan") && candidateName.contains("USA")) score -= 5
                
                score
            }
        }

        return try {
            // PHASE 1: Exact matches on Name or File
            var candidates = queryDb(exactQuery, exactArgs)
            var result = findBestMatch(candidates)
            if (result != null) {
                android.util.Log.d("OpenVGDB", "Match found for '$name' in PHASE 1 (Exact)")
                return@withPermit result
            }
            
            if (!strict) {
                // PHASE 2: Prefix match on both columns
                val prefixQuery = if (systemHint != null) {
                    "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE ($nameCol LIKE ? OR r.romFileName LIKE ?) AND rel.TEMPsystemName LIKE ? LIMIT 15"
                } else {
                    "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE ($nameCol LIKE ? OR r.romFileName LIKE ?) LIMIT 15"
                }
                val prefixArgs = if (systemHint != null) arrayOf("$name%", "$name%", "%$normalizedHint%") else arrayOf("$name%", "$name%")
                
                candidates = queryDb(prefixQuery, prefixArgs)
                result = findBestMatch(candidates)
                if (result != null) {
                    android.util.Log.d("OpenVGDB", "Match found for '$name' in PHASE 2 (Prefix)")
                    return@withPermit result
                }
                
                if (name.length >= 2) {
                    // PHASE 3: Fuzzy Match (Partial)
                    val fuzzyQuery = if (systemHint != null) {
                        "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE ($nameCol LIKE ? OR r.romFileName LIKE ?) AND rel.TEMPsystemName LIKE ? LIMIT 15"
                    } else {
                        "SELECT r.*, rel.* FROM ROMs r LEFT JOIN RELEASES rel ON r.romID = rel.romID WHERE ($nameCol LIKE ? OR r.romFileName LIKE ?) LIMIT 15"
                    }
                    val fuzzyArgs = if (systemHint != null) arrayOf("%$name%", "%$name%", "%$normalizedHint%") else arrayOf("%$name%", "%$name%")
                    
                    candidates = queryDb(fuzzyQuery, fuzzyArgs)
                    result = findBestMatch(candidates)
                    if (result != null) {
                        android.util.Log.d("OpenVGDB", "Match found for '$name' in PHASE 3 (Fuzzy/Partial)")
                        return@withPermit result
                    }
                }
            }
            
            val duration = System.currentTimeMillis() - startTime
            if (duration > 50 || result != null) {
                android.util.Log.v("OpenVGDB", "Query for Name $name: ${duration}ms ${if (result != null) "[OK]" else "[MISS]"}")
            } else if (!missCache.containsKey(name)) {
                android.util.Log.v("OpenVGDB", "Query for Name $name: ${duration}ms [MISS]")
            }

            if (result != null) {
                nameCache[name] = result
            } else {
                missCache[name] = true
            }

            if (result == null) {
                android.util.Log.d("OpenVGDB", "No match found for '$name' after all phases (strict=$strict)")
            }
            return@withPermit result
        } catch (e: Exception) {
            android.util.Log.e("OpenVGDB", "Error querying metadata by Name: ${e.message}")
            return@withPermit null
        }
    }

    /**
     * Bulk Lookup: Fetches metadata for a list of names/files in a single step.
     */
    suspend fun getMetadataBulk(names: List<String>, sanitize: Boolean = true): Map<String, Map<String, String>> = querySemaphore.withPermit {
        val db = database ?: return@withPermit emptyMap()
        val results = mutableMapOf<String, Map<String, String>>()
        val toQuery = names.filter { !nameCache.containsKey(it) && !missCache.containsKey(it) }.distinct()
        
        if (toQuery.isEmpty()) return@withPermit results
        
        // Split into chunks of 100 to avoid SQLite limits
        toQuery.chunked(100).forEach { chunk ->
            val placeholders = chunk.map { "?" }.joinToString(",")
            val nameCol = cachedNameColumn ?: "romFileName"
            val query = "SELECT * FROM ROMS WHERE $nameCol IN ($placeholders) OR romFileName IN ($placeholders)"
            val args = (chunk + chunk).toTypedArray()
            
            try {
                db.rawQuery(query, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        val result = mutableMapOf<String, String>()
                        val keys = listOf("releaseDate", "romReleaseDate", "genre", "romGenre", "developer", "publisher", "description", "name", "romName", "releaseTitleName", "romFileName", "users", "romUsers")
                        
                        keys.forEach { key ->
                            val index = cursor.getColumnIndex(key)
                            if (index != -1) {
                                var value = cursor.getString(index).orEmpty()
                                val targetKey = when (key) {
                                    "romReleaseDate" -> "releaseDate"
                                    "romGenre" -> "genre"
                                    "romUsers" -> "users"
                                    "romName", "releaseTitleName", "romFileName" -> "name"
                                    else -> key
                                }
                                if (targetKey == "name" && sanitize) value = sanitizeName(value)
                                if (!result.containsKey(targetKey) || result[targetKey].isNullOrEmpty()) {
                                    result[targetKey] = value
                                }
                            }
                        }
                        
                        val matchedName = result["name"]?.lowercase()?.trim() ?: ""
                        if (matchedName.isNotEmpty()) {
                            // Find which chunk name matched this result (approximation)
                            chunk.find { it.equals(matchedName, ignoreCase = true) }?.let { original ->
                                results[original] = result
                                nameCache[original] = result
                            }
                        }
                    }
                }
                
                // Mark misses for anything not found in this chunk
                chunk.forEach { name ->
                    if (!results.containsKey(name) && !nameCache.containsKey(name)) {
                        missCache[name] = true
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("OpenVGDB", "Bulk query error: ${e.message}")
            }
        }
        
        return results
    }

    /**
     * Search Metadata Local: Performs a fuzzy search (LIKE) in the local database.
     * Returns a list of matches with source tagged as LOCAL.
     */
    suspend fun searchMetadataLocal(query: String): List<Map<String, String>> = querySemaphore.withPermit {
        val db = database ?: return@withPermit emptyList()
        if (query.isBlank()) return@withPermit emptyList()

        val nameCol = cachedNameColumn ?: "romFileName"
        val sql = "SELECT * FROM ROMS WHERE $nameCol LIKE ? OR romFileName LIKE ? LIMIT 20"
        val likeQuery = "%$query%"
        
        return try {
            val results = mutableListOf<Map<String, String>>()
            db.rawQuery(sql, arrayOf(likeQuery, likeQuery)).use { cursor ->
                while (cursor.moveToNext()) {
                    val result = mutableMapOf<String, String>()
                    val keys = listOf("releaseDate", "romReleaseDate", "genre", "romGenre", "developer", "publisher", "description", "releaseTitleName", "romName", "name", "romFileName")
                    
                    keys.forEach { key ->
                        val index = cursor.getColumnIndex(key)
                        if (index != -1) {
                            var value = cursor.getString(index).orEmpty()
                            val targetKey = when (key) {
                                "romReleaseDate" -> "releaseDate"
                                "romGenre" -> "genre"
                                "romName", "releaseTitleName", "romFileName" -> "name"
                                else -> key
                            }
                            if (targetKey == "name") value = sanitizeName(value)
                            if (!result.containsKey(targetKey) || result[targetKey].isNullOrEmpty()) {
                                result[targetKey] = value
                            }
                        }
                    }
                    result["source"] = "LOCAL" // Tagging for UI
                    results.add(result)
                }
            }
            results
        } catch (e: Exception) {
            android.util.Log.e("OpenVGDB", "Local search error: ${e.message}")
            emptyList()
        }
    }

    fun sanitizeName(name: String): String {
        var clean = name
        
        // 1. Remove file extensions (e.g. .sfc, .zip)
        val lastDot = clean.lastIndexOf('.')
        if (lastDot > 0 && clean.length - lastDot <= 4) {
             clean = clean.substring(0, lastDot)
        }
        
        // 2. Remove tags in parentheses (e.g. (USA), (Japan), (En,Fr,Es))
        clean = clean.replace(Regex("\\s*\\([^)]*\\)"), "")
        
        // 3. Remove tags in brackets (e.g. [!], [u], [h1])
        clean = clean.replace(Regex("\\s*\\[[^]]*\\]"), "")
        
        // 4. Final trim
        return clean.trim()
    }

    /**
     * PHOENIX: Maps Phoenix system names (MAME, etc) to OpenVGDB names (Arcade, etc).
     */
    fun normalizeSystemHint(system: String): String {
        if (system.isEmpty()) return ""
        val s = system.uppercase()
        return when {
            // ARCADE
            s.contains("MAME") || s.contains("ARCADE") || s.contains("NEOGEO") || s.contains("FBA") || s.contains("CPS") || s.contains("CAPCOM") || s.contains("TAITO") || s.contains("KONAMI") || s.contains("NAMCO") || s.contains("SEGA") -> "Arcade"
            
            // PC ENGINE
            s.contains("PCE") || s.contains("ENGINE") || s.contains("TURBO") || s.contains("GRAFX") || s.contains("TG16") -> "NEC SuperGrafx"
            // NINTENDO
            s.contains("SNES") || s.contains("SUPER") || s.contains("NINTENDO") -> "Nintendo Super Nintendo Entertainment System"
            s.contains("NES") || s.contains("FAMICOM") -> "Nintendo Entertainment System"
            s.contains("GB") || s.contains("BOY") -> "Nintendo Game Boy"
            s.contains("GBA") || s.contains("ADVANCE") -> "Nintendo Game Boy Advance"
            else -> system
        }
    }
}
