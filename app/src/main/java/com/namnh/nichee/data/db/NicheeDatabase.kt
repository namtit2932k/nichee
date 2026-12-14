package com.namnh.nichee.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class,
        LyricsEntity::class,
        FolderAliasEntity::class,
        TrackOverrideEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class NicheeDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun metadataOverrideDao(): MetadataOverrideDao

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

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS folder_aliases (
                        folderPath TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS track_overrides (
                        trackId INTEGER NOT NULL PRIMARY KEY,
                        title TEXT,
                        artist TEXT,
                        album TEXT,
                        albumArtist TEXT,
                        genre TEXT,
                        year INTEGER,
                        trackNumber INTEGER,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_tracks_title")
                db.execSQL("DROP INDEX IF EXISTS index_tracks_relativeFolderPath")
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                        index_tracks_relativeFolderPath_discNumber_trackNumber_fileName
                    ON tracks(relativeFolderPath, discNumber, trackNumber, fileName)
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
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
