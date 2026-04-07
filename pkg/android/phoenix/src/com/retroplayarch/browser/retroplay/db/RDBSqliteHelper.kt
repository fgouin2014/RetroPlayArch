package com.retroplayarch.browser.retroplay.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * PHOENIX V8.0: Unified SQLite Backend for Libretro Database.
 * Replaces the memory-intensive MessagePack (.rdb) system.
 */
class RDBSqliteHelper(private val context: Context) {

    private var database: SQLiteDatabase? = null
    private val dbName = "libretrodb.sqlite"
    private val platformIdCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    init {
        ensureDatabaseFound()
    }

    private fun ensureDatabaseFound() {
        val internalDir = File(context.applicationInfo.dataDir, "database")
        if (!internalDir.exists()) internalDir.mkdirs()
        val dbFile = File(internalDir, dbName)

        // 1. Check if already exists in internal storage
        if (dbFile.exists()) {
            openDatabase(dbFile)
            return
        }

        // 2. Check external storage (fallback for bulk drops)
        val externalDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/database")
        val extFile = File(externalDir, dbName)
        if (extFile.exists()) {
            Log.i("RDBSqliteHelper", "Found SQLite in external storage: ${extFile.absolutePath}")
            openDatabase(extFile)
            return
        }

        // 3. Last Resort: Copy from Assets (Large file, may take time)
        // Note: For 100MB+ files, streaming is preferred.
        try {
            val assetExists = context.assets.list("database")?.contains(dbName) == true
            if (assetExists) {
                Log.i("RDBSqliteHelper", "Copying $dbName from assets to internal storage...")
                context.assets.open("database/$dbName").use { input ->
                    FileOutputStream(dbFile).use { output ->
                        input.copyTo(output)
                    }
                }
                openDatabase(dbFile)
            }
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "Failed to deploy database from assets", e)
        }
    }

    private fun openDatabase(file: File) {
        try {
            // PHOENIX V8.0: Open in READWRITE + NO_LOCALIZED_COLLATORS to support WAL
            // WAL allows multiple parallel readers, which is critical for smooth UI/Playlist loading.
            database = SQLiteDatabase.openDatabase(file.absolutePath, null, 
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
            database?.enableWriteAheadLogging()
            Log.i("RDBSqliteHelper", "Successfully opened Libretro SQLite with WAL: ${file.absolutePath}")
            
            // PHOENIX V8.1: Ensure critical indexes exist for performance
            ensureIndexes()
        } catch (e: SQLiteException) {
            Log.e("RDBSqliteHelper", "Failed to open SQLite database", e)
        }
    }

    private fun ensureIndexes() {
        val db = database ?: return
        try {
            val start = System.currentTimeMillis()
            // 1. ROMs: MD5 is the primary lookup for Phoenix 2026
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_roms_md5 ON roms (md5)")
            // 2. Games: Serial is used for Joins
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_games_serial ON games (serial_id)")
            // 3. Name Lookups: Used for official name resolution and fuzzy search
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_games_full_name ON games (full_name)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_games_display_name ON games (display_name)")
            // 4. Platforms: Used for resolving System names to internal IDs
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_platforms_name ON platforms (name)")
            
            val duration = System.currentTimeMillis() - start
            Log.i("RDBSqliteHelper", "SQLite Indexes verified/created successfully in ${duration}ms")
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "CRITICAL ERROR ensuring indexes: ${e.message}", e)
        }
    }

    fun findByMd5(md5: String): Map<String, Any>? {
        val db = database ?: return null
        val query = """
            SELECT g.*, 
                   r.name as rom_name, r.md5 as rom_md5,
                   p.name as platform_name,
                   d.name as developer_name,
                   pub.name as publisher_name,
                   reg.name as region_name,
                   gen.name as genre_name
            FROM roms r
            INNER JOIN games g ON r.id = g.id
            LEFT JOIN platforms p ON g.platform_id = p.id
            LEFT JOIN developers d ON g.developer_id = d.id
            LEFT JOIN publishers pub ON g.publisher_id = pub.id
            LEFT JOIN regions reg ON g.region_id = reg.id
            LEFT JOIN genres gen ON g.genre_id = gen.id
            WHERE r.md5 = ?
            LIMIT 1
        """.trimIndent()

        return try {
            db.rawQuery(query, arrayOf(md5.uppercase())).use { cursor ->
                if (cursor.moveToFirst()) {
                    mapCursorToMetadata(cursor)
                } else null
            }
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "Error querying by MD5", e)
            null
        }
    }

    fun findByName(system: String, name: String): List<Map<String, Any>> {
        return findByNameBulk(system, listOf(name))[name] ?: emptyList()
    }

    fun findByNameBulk(system: String, names: List<String>): Map<String, List<Map<String, Any>>> {
        val db = database ?: return names.associateWith { emptyList() }
        if (names.isEmpty()) return emptyMap()

        val platformId = getPlatformId(system) ?: return names.associateWith { emptyList() }

        val results = mutableMapOf<String, MutableList<Map<String, Any>>>()
        val queryNamesMapping = mutableMapOf<String, MutableList<String>>() 

        names.forEach { originalName ->
            results[originalName] = mutableListOf()
            val variants = mutableListOf(originalName)
            
            // PHOENIX: Clean name for No-Intro 2024 matching
            // "Super Mario Bros. (USA).nes" -> "Super Mario Bros."
            val cleanName = originalName
                .replace(Regex("\\s*\\([^)]*\\)"), "") // Strip (...)
                .replace(Regex("\\s*\\[[^]]*\\]"), "") // Strip [...]
                .trim()
            
            if (cleanName != originalName && cleanName.isNotEmpty()) {
                variants.add(cleanName)
            }
            queryNamesMapping[originalName] = variants
        }

        // Collect all variants for the SQL IN clause
        val allQueryVariants = queryNamesMapping.values.flatten().distinct()

        allQueryVariants.chunked(450).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val query = """
                SELECT g.*, 
                       r.name as rom_name, r.md5 as rom_md5,
                       p.name as platform_name,
                       d.name as developer_name,
                       pub.name as publisher_name,
                       reg.name as region_name,
                       gen.name as genre_name
                FROM games g
                LEFT JOIN roms r ON g.id = r.id
                LEFT JOIN platforms p ON g.platform_id = p.id
                LEFT JOIN developers d ON g.developer_id = d.id
                LEFT JOIN publishers pub ON g.publisher_id = pub.id
                LEFT JOIN regions reg ON g.region_id = reg.id
                LEFT JOIN genres gen ON g.genre_id = gen.id
                WHERE g.platform_id = ? AND (g.full_name IN ($placeholders) OR g.display_name IN ($placeholders))
            """.trimIndent()

            val args = (listOf(platformId.toString()) + chunk + chunk).toTypedArray()

            try {
                db.rawQuery(query, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        val meta = mapCursorToMetadata(cursor)
                        val fullName = meta["name"] as? String
                        val displayName = getStringSafe(cursor, "display_name")
                        
                        queryNamesMapping.forEach { (originalName, variants) ->
                            if (variants.any { v -> 
                                v.equals(fullName, ignoreCase = true) || 
                                v.equals(displayName, ignoreCase = true) 
                            }) {
                                results[originalName]?.add(meta)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("RDBSqliteHelper", "Error in findByNameBulk", e)
            }
        }
        return results
    }
    
    fun searchGames(system: String?, query: String): List<Map<String, Any>> {
        val db = database ?: return emptyList()
        val platformId = system?.let { getPlatformId(it) }
        
        val sql = StringBuilder("""
            SELECT g.*, 
                   p.name as platform_name,
                   reg.name as region_name,
                   d.name as developer_name,
                   pub.name as publisher_name,
                   gen.name as genre_name
            FROM games g
            LEFT JOIN platforms p ON g.platform_id = p.id
            LEFT JOIN regions reg ON g.region_id = reg.id
            LEFT JOIN developers d ON g.developer_id = d.id
            LEFT JOIN publishers pub ON g.publisher_id = pub.id
            LEFT JOIN genres gen ON g.genre_id = gen.id
            WHERE (g.full_name LIKE ? OR g.display_name LIKE ?)
        """.trimIndent())
        
        val args = if (query.length >= 3) {
            mutableListOf("$query%", "$query%")
        } else {
            mutableListOf("%$query%", "%$query%")
        }
        if (platformId != null) {
            sql.append(" AND g.platform_id = ?")
            args.add(platformId.toString())
        }
        sql.append(" LIMIT 50")

        val results = mutableListOf<Map<String, Any>>()
        try {
            db.rawQuery(sql.toString(), args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    results.add(mapCursorToMetadata(cursor))
                }
            }
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "Error searching games", e)
        }
        return results
    }

    fun getPlatformId(name: String): Int? {
        val db = database ?: return null
        val cached = platformIdCache[name]
        if (cached != null) return cached

        return try {
            // Priority 1: Exact Match
            var id = db.rawQuery("SELECT id FROM platforms WHERE name = ?", arrayOf(name)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else null
            }
            
            // Priority 2: Fuzzy Match (Fallback)
            if (id == null) {
                id = db.rawQuery("SELECT id FROM platforms WHERE name LIKE ?", arrayOf("%$name%")).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else null
                }
            }
            
            if (id != null) {
                platformIdCache[name] = id
            }
            id
        } catch (e: Exception) { null }
    }

    private fun getStringSafe(cursor: android.database.Cursor, col: String): String? {
        val idx = cursor.getColumnIndex(col)
        return if (idx >= 0) cursor.getString(idx) else null
    }

    private fun mapCursorToMetadata(cursor: android.database.Cursor): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        
        // Essential fields for RDBManager compatibility
        getStringSafe(cursor, "full_name")?.let { map["name"] = it }
        getStringSafe(cursor, "display_name")?.let { map["display_name"] = it }
        getStringSafe(cursor, "serial_id")?.let { map["serial"] = it }
        getStringSafe(cursor, "rom_name")?.let { map["rom_name"] = it }
        getStringSafe(cursor, "rom_md5")?.let { map["md5"] = it }
        getStringSafe(cursor, "users")?.let { map["users"] = it }
        
        // Metadata fields
        getStringSafe(cursor, "developer_name")?.let { map["developer"] = it }
        getStringSafe(cursor, "publisher_name")?.let { map["publisher"] = it }
        getStringSafe(cursor, "genre_name")?.let { map["genre"] = it }
        getStringSafe(cursor, "region_name")?.let { map["region"] = it }
        
        val yearIdx = cursor.getColumnIndex("release_year")
        if (yearIdx >= 0) {
            val year = cursor.getInt(yearIdx)
            if (year > 0) map["releaseyear"] = year.toString()
        }

        return map
    }

    fun close() {
        database?.close()
        database = null
    }
}
