package com.namnh.nichee.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [TrackEntity::class, LyricsEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class NicheeDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun lyricsDao(): LyricsDao

    companion object {
        private const val DATABASE_NAME = "nichee_library.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN genre TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lyrics (
                        trackId INTEGER NOT NULL PRIMARY KEY,
                        rawContent TEXT NOT NULL,
                        format TEXT NOT NULL,
                        source TEXT NOT NULL,
                        fetchedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): NicheeDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                NicheeDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
