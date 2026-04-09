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
    private val dbName = "libretrodb_v2.sqlite"
    private val platformIdCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    init {
        ensureDatabaseFound()
    }

    private fun ensureDatabaseFound() {
        val prefs = context.getSharedPreferences("phoenix_db_prefs", Context.MODE_PRIVATE)
        val TARGET_DB_VERSION = 2 // Increment to force overwrite of cached DB

        // PHOENIX V8.2: Use standardized database path
        val dbFile = context.getDatabasePath(dbName)
        val dbDir = dbFile.parentFile
        if (dbDir != null && !dbDir.exists()) dbDir.mkdirs()

        // 1. Check if already exists in standard internal storage with correct version
        if (dbFile.exists() && dbFile.length() > 0) {
            val installedVersion = prefs.getInt("libretrodb_v2_version", 0)
            if (installedVersion == TARGET_DB_VERSION) {
                openDatabase(dbFile)
                return
            } else {
                Log.i("RDBSqliteHelper", "Updating database from v$installedVersion to v$TARGET_DB_VERSION")
                dbFile.delete() // Force removal to extract the new one
            }
        }

        // 2. Fallback: Check legacy internal directory
        val legacyFile = File(context.applicationInfo.dataDir, "database/$dbName")
        if (legacyFile.exists() && legacyFile.length() > 0) {
            val installedVersion = prefs.getInt("libretrodb_v2_version", 0)
            if (installedVersion == TARGET_DB_VERSION) {
                Log.i("RDBSqliteHelper", "Migrating database from legacy path: ${legacyFile.absolutePath}")
                legacyFile.renameTo(dbFile)
                openDatabase(dbFile)
                return
            } else {
                legacyFile.delete()
            }
        }

        // 3. Extract from Assets
        try {
            val assetPath = "database/$dbName"
            Log.i("RDBSqliteHelper", "Deploying database from assets: $assetPath")
            context.assets.open(assetPath).use { input ->
                FileOutputStream(dbFile).use { output ->
                    input.copyTo(output)
                }
            }
            prefs.edit().putInt("libretrodb_v2_version", TARGET_DB_VERSION).apply()
            openDatabase(dbFile)
            return
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "Failed to deploy database from assets", e)
        }
        
        // Final fallback: External storage (useful for dev/sideloading)
        val externalFile = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/database/$dbName")
        if (externalFile.exists()) {
            openDatabase(externalFile)
        }
    }

    private fun openDatabase(file: File) {
        try {
            database = SQLiteDatabase.openDatabase(file.absolutePath, null, 
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
            database?.enableWriteAheadLogging()
            Log.i("RDBSqliteHelper", "Successfully opened Libretro SQLite: ${file.absolutePath}")
            ensureIndexes()
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "Failed to open database: ${file.absolutePath}", e)
        }
    }

    private fun ensureIndexes() {
        val db = database ?: return
        try {
            val start = System.currentTimeMillis()
            // PHOENIX V2.0: Single table index
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_v2_md5 ON games_v2 (md5)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_v2_name ON games_v2 (name)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_v2_platform ON games_v2 (platform_id)")
            
            val duration = System.currentTimeMillis() - start
            Log.i("RDBSqliteHelper", "V2.0 Indexes verified in ${duration}ms")
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "Index creation error", e)
        }
    }

    fun findByMd5(md5: String, system: String? = null): Map<String, Any>? {
        val db = database ?: return null
        val platformId = system?.let { getPlatformId(it) }

        // PHOENIX V2.0: High-Performance Flattened Query
        var query = "SELECT * FROM games_v2 WHERE (md5 = ? OR md5 = ?)"
        val args = mutableListOf(md5.uppercase(), md5.lowercase())

        if (platformId != null) {
            query += " AND platform_id = ?"
            args.add(platformId.toString())
        }
        query += " LIMIT 1"

        return try {
            db.rawQuery(query, args.toTypedArray()).use { cursor ->
                if (cursor.moveToFirst()) {
                    mapCursorToMetadata(cursor)
                } else null
            }
        } catch (e: Exception) {
            Log.e("RDBSqliteHelper", "MD5 lookup failed", e)
            null
        }
    }

    fun findByName(system: String, name: String): List<Map<String, Any>> {
        val results = findByNameBulk(system, listOf(name))
        return results[name] ?: emptyList()
    }

    fun findByNameBulk(system: String, names: List<String>): Map<String, List<Map<String, Any>>> {
        val db = database ?: return names.associateWith { emptyList() }
        if (names.isEmpty()) return emptyMap()

        val platformId = getPlatformId(system) ?: return names.associateWith { emptyList() }
        val results = mutableMapOf<String, MutableList<Map<String, Any>>>()
        val queryNamesMapping = mutableMapOf<String, MutableList<String>>() 

        names.forEach { originalName ->
            results[originalName] = mutableListOf()
            val clean = originalName.replace(Regex("\\s*\\([^)]*\\)"), "").replace(Regex("\\s*\\[[^]]*\\]"), "").trim()
            queryNamesMapping[originalName] = if (clean != originalName) mutableListOf(originalName, clean) else mutableListOf(originalName)
        }

        queryNamesMapping.values.flatten().distinct().chunked(400).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val query = """
                SELECT * FROM games_v2 
                WHERE platform_id = ? 
                AND (name IN ($placeholders) OR display_name IN ($placeholders))
            """.trimIndent()

            val args = (listOf(platformId.toString()) + chunk + chunk).toTypedArray()
            try {
                db.rawQuery(query, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        val meta = mapCursorToMetadata(cursor)
                        val fullName = meta["name"] as? String
                        val displayName = getStringSafe(cursor, "display_name")
                        queryNamesMapping.forEach { (originalName, variants) ->
                            if (variants.any { it.equals(fullName, ignoreCase = true) || it.equals(displayName, ignoreCase = true) }) {
                                results[originalName]?.add(meta)
                            }
                        }
                    }
                }
            } catch (e: Exception) { Log.e("RDBSqliteHelper", "Bulk lookup error", e) }
        }
        return results
    }

    fun searchGames(system: String?, query: String): List<Map<String, Any>> {
        val db = database ?: return emptyList()
        val platformId = system?.let { getPlatformId(it) }
        
        val sql = StringBuilder("""
            SELECT * FROM games_v2 
            WHERE (name LIKE ? OR display_name LIKE ?)
        """.trimIndent())
        
        val like = "%$query%"
        val args = mutableListOf(like, like)
        if (platformId != null) {
            sql.append(" AND platform_id = ?")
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
        } catch (e: Exception) { Log.e("RDBSqliteHelper", "Search error", e) }
        return results
    }

    fun getPlatformId(name: String): Int? {
        val db = database ?: return null
        val cached = platformIdCache[name]
        if (cached != null) return cached

        return try {
            // Priority 1: Exact Match (Case-Insensitive via SQLite)
            var id = db.rawQuery("SELECT id FROM platforms WHERE name = ? COLLATE NOCASE", arrayOf(name)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else null
            }
            
            // Priority 2: Fuzzy Match (Remove common prefixes and search)
            if (id == null) {
                val clean = name.replace("Nintendo - ", "").replace("Sega - ", "").trim()
                id = db.rawQuery("SELECT id FROM platforms WHERE name LIKE ? COLLATE NOCASE", arrayOf("%$clean%")).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else null
                }
            }
            
            if (id != null) platformIdCache[name] = id
            id
        } catch (e: Exception) { null }
    }

    private fun getStringSafe(cursor: android.database.Cursor, col: String): String? {
        val idx = cursor.getColumnIndex(col)
        return if (idx >= 0) cursor.getString(idx) else null
    }

    private fun mapCursorToMetadata(cursor: android.database.Cursor): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        
        // PHOENIX V8.2: Data Safety Mapper
        // Only put values into the map if they are NOT NULL in the database!
        
        fun putString(key: String, col: String) {
            val idx = cursor.getColumnIndex(col)
            if (idx >= 0 && !cursor.isNull(idx)) {
                val value = cursor.getString(idx)
                if (!value.isNullOrEmpty()) map[key] = value
            }
        }
        
        fun putInt(key: String, col: String) {
            val idx = cursor.getColumnIndex(col)
            if (idx >= 0 && !cursor.isNull(idx)) {
                val value = cursor.getInt(idx)
                if (value > 0) map[key] = value.toString()
            }
        }

        putString("name", "display_name")
        putString("display_name", "display_name")
        putString("rom_name", "name")
        putString("md5", "md5")
        putString("serial", "serial_id")
        
        putString("Year", "release_year")
        putString("year", "release_year")
        putString("releaseyear", "release_year")
        putString("releaseDate", "release_year")
        
        putString("Manufacturer", "manufacturer")
        putString("manufacturer", "manufacturer")
        putString("Developer", "developer")
        putString("Publisher", "publisher")

        putString("players", "players")
        putString("users", "players")
        
        putString("developer", "developer")
        putString("publisher", "publisher")
        putString("region", "region")
        putString("genre", "genre")
        putString("Genre", "genre")
        putString("description", "description")
        putString("Description", "description")
        putString("platform", "platform_name")

        return map
    }

    fun close() {
        database?.close()
        database = null
    }
}
