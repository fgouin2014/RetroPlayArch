package com.retroplayarch.browser.retroplay.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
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

    /**
     * Extracts the database from assets to internal storage if necessary and opens it.
     */
    suspend fun ensureLoaded(context: Context) = withContext(Dispatchers.IO) {
        if (database != null) return@withContext
        
        try {
            val dbFile = File(context.filesContext(), "databases/$DB_NAME")
            if (!dbFile.exists()) {
                dbFile.parentFile?.mkdirs()
                context.assets.open("database/$DB_NAME").use { input ->
                    FileOutputStream(dbFile).use { output ->
                        input.copyTo(output)
                    }
                }
                android.util.Log.i("OpenVGDB", "Database extracted from assets")
            }
            
            database = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            android.util.Log.i("OpenVGDB", "Database opened successfully")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun Context.filesContext(): File = filesDir

    /**
     * Looks up metadata for a game by its CRC32.
     * Table: ROMS, Columns: romID, romHashCRC, name, releaseDate, genre, developer, etc.
     * Note: CRC in OpenVGDB is often stored as HEX string.
     */
    fun getMetadataByCrc(crc: String): Map<String, String>? {
        val db = database ?: return null
        if (crc.isEmpty()) return null
        
        val startTime = System.currentTimeMillis()
        val cleanCrc = crc.trim().uppercase()
        val query = "SELECT * FROM ROMS WHERE romHashCRC = ? LIMIT 1"
        
        return try {
            db.rawQuery(query, arrayOf(cleanCrc)).use { cursor ->
                if (cursor.moveToFirst()) {
                    val result = mutableMapOf<String, String>()
                    val keys = listOf("releaseDate", "romReleaseDate", "genre", "romGenre", "developer", "publisher", "description", "name")
                    
                    keys.forEach { key ->
                        val index = if (columnCache.containsKey(key)) {
                            columnCache[key]!!
                        } else {
                            val idx = cursor.getColumnIndex(key)
                            columnCache[key] = idx
                            idx
                        }

                        if (index != -1) {
                            val value = cursor.getString(index).orEmpty()
                            val targetKey = when (key) {
                                "romReleaseDate" -> "releaseDate"
                                "romGenre" -> "genre"
                                else -> key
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
     * Fallback: Lookup by Name if CRC fails.
     */
    fun getMetadataByName(name: String): Map<String, String>? {
        val db = database ?: return null
        val startTime = System.currentTimeMillis()
        val query = "SELECT * FROM ROMS WHERE name LIKE ? LIMIT 1"
        
        return try {
            db.rawQuery(query, arrayOf("%$name%")).use { cursor ->
                if (cursor.moveToFirst()) {
                    val result = mutableMapOf<String, String>()
                    val keys = listOf("releaseDate", "romReleaseDate", "genre", "romGenre", "developer", "publisher", "description", "name")
                    
                    keys.forEach { key ->
                        val index = if (columnCache.containsKey(key)) {
                            columnCache[key]!!
                        } else {
                            val idx = cursor.getColumnIndex(key)
                            columnCache[key] = idx
                            idx
                        }

                        if (index != -1) {
                            val value = cursor.getString(index).orEmpty()
                            val targetKey = when (key) {
                                "romReleaseDate" -> "releaseDate"
                                "romGenre" -> "genre"
                                else -> key
                            }
                            if (!result.containsKey(targetKey) || result[targetKey].isNullOrEmpty()) {
                                result[targetKey] = value
                            }
                        }
                    }
                    val duration = System.currentTimeMillis() - startTime
                    if (duration > 100) {
                        android.util.Log.w("OpenVGDB", "Slow query for Name $name: ${duration}ms")
                    }
                    result
                } else null
            }
        } catch (e: Exception) {
            android.util.Log.e("OpenVGDB", "Error querying metadata by Name: ${e.message}")
            null
        }
    }
}
