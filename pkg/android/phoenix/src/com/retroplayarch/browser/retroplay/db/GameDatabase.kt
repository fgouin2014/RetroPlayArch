package com.retroplayarch.browser.retroplay.db

import android.content.Context
import androidx.room.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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

@Database(entities = [GameEntity::class, PlaylistEntity::class, PlaylistSync::class, SystemConfigEntity::class, RomMetadataEntity::class], version = 18, exportSchema = false)
@TypeConverters(Converters::class)
abstract class GameDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun playlistSyncDao(): PlaylistSyncDao

    companion object {
        @Volatile
        private var INSTANCE: GameDatabase? = null

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN region TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE games ADD COLUMN rating REAL")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN regions TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN isBootleg INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Recover missing Playlist columns
                db.execSQL("ALTER TABLE playlists ADD COLUMN defaultCorePath TEXT")
                db.execSQL("ALTER TABLE playlists ADD COLUMN defaultCoreName TEXT")
                
                // Recover missing Indexes
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_games_playlistName` ON `games` (`playlistName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_games_releaseyear` ON `games` (`releaseyear`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_games_developer` ON `games` (`developer`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_games_name` ON `games` (`name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_games_genre` ON `games` (`genre`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_games_publisher` ON `games` (`publisher`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_games_lastPlayed` ON `games` (`lastPlayed`)")
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rom_metadata ADD COLUMN joueurs TEXT")
            }
        }

        fun getDatabase(context: Context): GameDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GameDatabase::class.java,
                    "PhoenixLibrary"
                )
                .addMigrations(MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18)
                .fallbackToDestructiveMigrationOnDowngrade()
                .enableMultiInstanceInvalidation()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

