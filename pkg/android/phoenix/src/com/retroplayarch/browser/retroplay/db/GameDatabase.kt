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

@Database(entities = [GameEntity::class, PlaylistEntity::class, PlaylistSync::class, SystemConfigEntity::class, RomMetadataEntity::class], version = 15, exportSchema = false)
@TypeConverters(Converters::class)
abstract class GameDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun playlistSyncDao(): PlaylistSyncDao

    companion object {
        @Volatile
        private var INSTANCE: GameDatabase? = null

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // PHOENIX V34: Adding metadata fields
                db.execSQL("ALTER TABLE games ADD COLUMN region TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE games ADD COLUMN rating REAL")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // PHOENIX V35: Multi-Region Support
                db.execSQL("ALTER TABLE games ADD COLUMN regions TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getDatabase(context: Context): GameDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GameDatabase::class.java,
                    "PhoenixLibrary"
                )
                .addMigrations(MIGRATION_13_14, MIGRATION_14_15)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

