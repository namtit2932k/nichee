package com.namnh.nichee.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.namnh.nichee.data.scanner.PathNormalizer

@Database(
    entities = [
        TrackEntity::class,
        LyricsEntity::class,
        FolderAliasEntity::class,
        TrackOverrideEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        PlayHistoryEntity::class,
        FavoriteTrackEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
abstract class NicheeDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun metadataOverrideDao(): MetadataOverrideDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playHistoryDao(): PlayHistoryDao
    abstract fun favoriteDao(): FavoriteDao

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

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Add stableKey column to tracks and backfill in Kotlin so full Unicode
                //    lowercasing (e.g. Vietnamese / Japanese / accented characters) matches
                //    PathNormalizer.buildTrackStableKey() bit-for-bit (SQLite LOWER() is ASCII-only).
                db.execSQL("ALTER TABLE tracks ADD COLUMN stableKey TEXT NOT NULL DEFAULT ''")

                val idToStableKey = HashMap<Long, String>()
                db.query("SELECT id, relativeFolderPath, fileName FROM tracks").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val relPath = cursor.getString(1).orEmpty()
                        val fileName = cursor.getString(2).orEmpty()
                        idToStableKey[id] = PathNormalizer.buildTrackStableKey(relPath, fileName)
                    }
                }

                if (idToStableKey.isNotEmpty()) {
                    val updateTrackStmt = db.compileStatement("UPDATE tracks SET stableKey = ? WHERE id = ?")
                    try {
                        for ((id, stableKey) in idToStableKey) {
                            updateTrackStmt.bindString(1, stableKey)
                            updateTrackStmt.bindLong(2, id)
                            updateTrackStmt.executeUpdateDelete()
                            updateTrackStmt.clearBindings()
                        }
                    } finally {
                        updateTrackStmt.close()
                    }
                }
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_stableKey ON tracks(stableKey)")

                // 2. Migrate track_overrides primary key from volatile trackId -> stableKey.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS track_overrides_new (
                        stableKey TEXT NOT NULL PRIMARY KEY,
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
                val insertOverrideStmt = db.compileStatement(
                    """
                    INSERT OR REPLACE INTO track_overrides_new (
                        stableKey, title, artist, album, albumArtist, genre, year, trackNumber, updatedAtMs
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                )
                try {
                    db.query(
                        """
                        SELECT trackId, title, artist, album, albumArtist, genre, year, trackNumber, updatedAtMs
                        FROM track_overrides
                        ORDER BY updatedAtMs ASC
                        """.trimIndent(),
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val trackId = cursor.getLong(0)
                            val stableKey = idToStableKey[trackId] ?: continue
                            insertOverrideStmt.bindString(1, stableKey)
                            if (cursor.isNull(1)) {
                                insertOverrideStmt.bindNull(2)
                            } else {
                                insertOverrideStmt.bindString(2, cursor.getString(1))
                            }
                            if (cursor.isNull(2)) {
                                insertOverrideStmt.bindNull(3)
                            } else {
                                insertOverrideStmt.bindString(3, cursor.getString(2))
                            }
                            if (cursor.isNull(3)) {
                                insertOverrideStmt.bindNull(4)
                            } else {
                                insertOverrideStmt.bindString(4, cursor.getString(3))
                            }
                            if (cursor.isNull(4)) {
                                insertOverrideStmt.bindNull(5)
                            } else {
                                insertOverrideStmt.bindString(5, cursor.getString(4))
                            }
                            if (cursor.isNull(5)) {
                                insertOverrideStmt.bindNull(6)
                            } else {
                                insertOverrideStmt.bindString(6, cursor.getString(5))
                            }
                            if (cursor.isNull(6)) {
                                insertOverrideStmt.bindNull(7)
                            } else {
                                insertOverrideStmt.bindLong(7, cursor.getLong(6))
                            }
                            if (cursor.isNull(7)) {
                                insertOverrideStmt.bindNull(8)
                            } else {
                                insertOverrideStmt.bindLong(8, cursor.getLong(7))
                            }
                            insertOverrideStmt.bindLong(9, cursor.getLong(8))
                            insertOverrideStmt.executeInsert()
                            insertOverrideStmt.clearBindings()
                        }
                    }
                } finally {
                    insertOverrideStmt.close()
                }
                db.execSQL("DROP TABLE track_overrides")
                db.execSQL("ALTER TABLE track_overrides_new RENAME TO track_overrides")

                // 3. Migrate lyrics offline cache primary key from volatile trackId -> stableKey.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lyrics_new (
                        stableKey TEXT NOT NULL PRIMARY KEY,
                        rawContent TEXT NOT NULL,
                        format TEXT NOT NULL,
                        source TEXT NOT NULL,
                        fetchedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                val insertLyricsStmt = db.compileStatement(
                    """
                    INSERT OR REPLACE INTO lyrics_new (
                        stableKey, rawContent, format, source, fetchedAtMs
                    ) VALUES (?, ?, ?, ?, ?)
                    """.trimIndent(),
                )
                try {
                    db.query(
                        """
                        SELECT trackId, rawContent, format, source, fetchedAtMs
                        FROM lyrics
                        ORDER BY fetchedAtMs ASC
                        """.trimIndent(),
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val trackId = cursor.getLong(0)
                            val stableKey = idToStableKey[trackId] ?: continue
                            insertLyricsStmt.bindString(1, stableKey)
                            insertLyricsStmt.bindString(2, cursor.getString(1))
                            insertLyricsStmt.bindString(3, cursor.getString(2))
                            insertLyricsStmt.bindString(4, cursor.getString(3))
                            insertLyricsStmt.bindLong(5, cursor.getLong(4))
                            insertLyricsStmt.executeInsert()
                            insertLyricsStmt.clearBindings()
                        }
                    }
                } finally {
                    insertLyricsStmt.close()
                }
                db.execSQL("DROP TABLE lyrics")
                db.execSQL("ALTER TABLE lyrics_new RENAME TO lyrics")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlists (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_tracks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        playlistId INTEGER NOT NULL,
                        stableKey TEXT NOT NULL,
                        displayTitle TEXT NOT NULL,
                        displaySubtitle TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        addedAtMs INTEGER NOT NULL,
                        FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_playlist_tracks_playlistId_position
                    ON playlist_tracks(playlistId, position)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_playlist_tracks_stableKey
                    ON playlist_tracks(stableKey)
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN sourceMediaId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN clipStartMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN clipEndMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS play_history (
                        stableKey TEXT NOT NULL PRIMARY KEY,
                        playCount INTEGER NOT NULL,
                        lastPlayedAtMs INTEGER NOT NULL,
                        totalPlayedMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_play_history_lastPlayedAtMs
                    ON play_history(lastPlayedAtMs)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_play_history_playCount_lastPlayedAtMs
                    ON play_history(playCount, lastPlayedAtMs)
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN volumeName TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS favorite_tracks (
                        stableKey TEXT NOT NULL PRIMARY KEY,
                        addedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_favorite_tracks_addedAtMs
                    ON favorite_tracks(addedAtMs)
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): NicheeDatabase = Room.databaseBuilder(
            context.applicationContext,
            NicheeDatabase::class.java,
            DATABASE_NAME,
        )
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
            )
            .build()
    }
}
