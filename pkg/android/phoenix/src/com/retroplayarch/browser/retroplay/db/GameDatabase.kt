package com.retroplayarch.browser.retroplay.db

import android.content.Context
import androidx.room.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class Converters {
    @TypeConverter
    fun fromString(value: String): List<String> {
        val listType = object : TypeToken<List<String>>() {}.type
        return Gson().fromJson(value, listType)
    }

    @TypeConverter
    fun fromList(list: List<String>): String {
        val gson = Gson()
        return gson.toJson(list)
    }
}

@Database(entities = [GameEntity::class, PlaylistEntity::class, PlaylistSync::class, SystemConfigEntity::class], version = 15, exportSchema = false)
@TypeConverters(Converters::class)
abstract class GameDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun playlistSyncDao(): PlaylistSyncDao

    companion object {
        const val VERSION = 15

        @Volatile
        private var INSTANCE: GameDatabase? = null

        val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 1. Create the new table with the optimized schema
                db.execSQL("""
                    CREATE TABLE games_new (
                        path TEXT NOT NULL,
                        title TEXT NOT NULL,
                        system TEXT NOT NULL,
                        playlistName TEXT NOT NULL,
                        corePath TEXT NOT NULL,
                        coreName TEXT NOT NULL,
                        crc32 TEXT NOT NULL,
                        dbName TEXT NOT NULL,
                        developer TEXT NOT NULL DEFAULT '',
                        publisher TEXT NOT NULL DEFAULT '',
                        genre TEXT NOT NULL DEFAULT '',
                        released TEXT NOT NULL DEFAULT '',
                        players TEXT NOT NULL DEFAULT '',
                        description TEXT NOT NULL DEFAULT '',
                        playCount INTEGER NOT NULL DEFAULT 0,
                        runtimeTotalSeconds INTEGER NOT NULL DEFAULT 0,
                        lastPlayed TEXT NOT NULL DEFAULT '',
                        arcadeButtons INTEGER NOT NULL DEFAULT 0,
                        orientation TEXT NOT NULL DEFAULT '',
                        resolution TEXT NOT NULL DEFAULT '',
                        preferredOverlay TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(path, playlistName)
                    )
                """.trimIndent())

                // 2. Copy data from the old table to the new one, consolidating runtime stats
                db.execSQL("""
                    INSERT INTO games_new (
                        path, title, system, playlistName, corePath, coreName, crc32, dbName,
                        developer, publisher, genre, released, players, description,
                        playCount, runtimeTotalSeconds, lastPlayed, arcadeButtons,
                        orientation, resolution, preferredOverlay
                    )
                    SELECT 
                        path, title, system, playlistName, corePath, coreName, crc32, dbName,
                        developer, publisher, genre, released, players, description,
                        playCount, (runtimeHours * 3600 + runtimeMinutes * 60 + runtimeSeconds), lastPlayed, arcadeButtons,
                        orientation, resolution, preferredOverlay
                    FROM games
                """.trimIndent())

                // 3. Remove the old table and rename the new one
                db.execSQL("DROP TABLE games")
                db.execSQL("ALTER TABLE games_new RENAME TO games")
            }
        }

        val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN isUserModified INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS playlist_sync (playlistName TEXT NOT NULL, lastSyncTimestamp INTEGER NOT NULL, PRIMARY KEY(playlistName))")
            }
        }

        val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN systemCategory TEXT NOT NULL DEFAULT 'CONSOLE'")
                db.execSQL("ALTER TABLE playlist_sync ADD COLUMN contentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS system_configs (systemName TEXT NOT NULL, customLogoPath TEXT, customCategory TEXT, PRIMARY KEY(systemName))")
            }
        }

        val MIGRATION_12_13 = object : androidx.room.migration.Migration(12, 13) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN label TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_13_14 = object : androidx.room.migration.Migration(13, 14) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // LPL Decoupling - Phase 43: Add scan tracking fields
                db.execSQL("ALTER TABLE games ADD COLUMN scanStatus TEXT NOT NULL DEFAULT 'ENRICHED'")
                db.execSQL("ALTER TABLE games ADD COLUMN discoveredAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE games ADD COLUMN enrichedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_14_15 = object : androidx.room.migration.Migration(14, 15) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // Empty migration to force Room to rebuild instance
                // This ensures all previous migrations (12->13->14) are applied
            }
        }

        fun getDatabase(context: Context): GameDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GameDatabase::class.java,
                    "game_database_v15"
                )
                .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15) // Add migrations
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
