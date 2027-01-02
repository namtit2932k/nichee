package com.namnh.nichee.data.db

import android.content.ContentResolver
import android.content.ContentValues
import android.database.CharArrayBuffer
import android.database.ContentObserver
import android.database.Cursor
import android.database.DataSetObserver
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.SupportSQLiteStatement
import com.namnh.nichee.data.scanner.PathNormalizer
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackStableKeyAndMigrationTest {

    @Test
    fun `buildTrackStableKey normalizes slashes case and full Unicode consistently`() {
        val a = PathNormalizer.buildTrackStableKey("Music\\V-Pop\\Đen Vâu/", "01 - Bài Này Chill Phết.FLAC")
        val b = PathNormalizer.buildTrackStableKey("/music/v-pop/đen vâu", "01 - bài này chill phết.flac")
        assertEquals("music/v-pop/đen vâu/01 - bài này chill phết.flac", a)
        assertEquals(a, b)

        assertEquals("track.flac", PathNormalizer.buildTrackStableKey("", "Track.FLAC"))
    }

    @Test
    fun `MIGRATION_4_5 backfills Unicode stableKey and migrates overrides and lyrics without data loss`() {
        val fakeDb = InMemoryV4MigrationDb(
            v4Tracks = listOf(
                V4TrackRow(10L, "Music/V-Pop/Đen Vâu", "01 - Bài Này.flac"),
                V4TrackRow(20L, "Music/Classic/Queen", "Bohemian Rhapsody.flac"),
            ),
            v4Overrides = listOf(
                V4OverrideRow(
                    trackId = 10L,
                    title = "Edited Unicode Title",
                    artist = "Đen",
                    album = null,
                    albumArtist = "Đen",
                    genre = "Hip-Hop",
                    year = 2020,
                    trackNumber = 1,
                    updatedAtMs = 5000L,
                ),
                V4OverrideRow(
                    trackId = 999L, // Orphan row pointing to deleted track must be skipped safely
                    title = "Orphan",
                    artist = null,
                    album = null,
                    albumArtist = null,
                    genre = null,
                    year = null,
                    trackNumber = null,
                    updatedAtMs = 1000L,
                ),
            ),
            v4Lyrics = listOf(
                V4LyricsRow(
                    trackId = 20L,
                    rawContent = "[00:01.00]Is this the real life?",
                    format = "LINE_SYNCED",
                    source = "LRCLIB",
                    fetchedAtMs = 9000L,
                ),
                V4LyricsRow(
                    trackId = 888L, // Orphan lyrics row skipped safely
                    rawContent = "Orphan lyric",
                    format = "PLAIN",
                    source = "LRCLIB",
                    fetchedAtMs = 1000L,
                ),
            ),
        )

        NicheeDatabase.MIGRATION_4_5.migrate(fakeDb)

        // 1. Verify tracks.stableKey backfill uses full Unicode lowercasing
        assertEquals("music/v-pop/đen vâu/01 - bài này.flac", fakeDb.updatedTrackStableKeys[10L])
        assertEquals("music/classic/queen/bohemian rhapsody.flac", fakeDb.updatedTrackStableKeys[20L])

        // 2. Verify track_overrides migrated by stableKey (preserving nullable fields, skipping orphans)
        assertEquals(1, fakeDb.migratedOverrides.size)
        val migratedOv = fakeDb.migratedOverrides["music/v-pop/đen vâu/01 - bài này.flac"]!!
        assertEquals("Edited Unicode Title", migratedOv.title)
        assertEquals("Đen", migratedOv.artist)
        assertNull(migratedOv.album)
        assertEquals(2020, migratedOv.year)
        assertEquals(1, migratedOv.trackNumber)
        assertEquals(5000L, migratedOv.updatedAtMs)

        // 3. Verify lyrics migrated by stableKey (skipping orphans)
        assertEquals(1, fakeDb.migratedLyrics.size)
        val migratedLyr = fakeDb.migratedLyrics["music/classic/queen/bohemian rhapsody.flac"]!!
        assertEquals("[00:01.00]Is this the real life?", migratedLyr.rawContent)
        assertEquals("LINE_SYNCED", migratedLyr.format)
        assertEquals("LRCLIB", migratedLyr.source)
        assertEquals(9000L, migratedLyr.fetchedAtMs)

        // 4. Verify required DDL statements executed in order
        assertTrue(
            fakeDb.executedSql.any {
                it.contains("ALTER TABLE tracks ADD COLUMN stableKey TEXT NOT NULL DEFAULT ''")
            },
        )
        assertTrue(
            fakeDb.executedSql.any {
                it.contains("CREATE INDEX IF NOT EXISTS index_tracks_stableKey ON tracks(stableKey)")
            },
        )
        assertTrue(fakeDb.executedSql.any { it.contains("DROP TABLE track_overrides") })
        assertTrue(fakeDb.executedSql.any { it.contains("ALTER TABLE track_overrides_new RENAME TO track_overrides") })
        assertTrue(fakeDb.executedSql.any { it.contains("DROP TABLE lyrics") })
        assertTrue(fakeDb.executedSql.any { it.contains("ALTER TABLE lyrics_new RENAME TO lyrics") })
    }

    @Test
    fun `exported Room v5 schema json matches stableKey primary keys and tracks index`() {
        val schemaFile = locateSchemaFile("schemas/com.namnh.nichee.data.db.NicheeDatabase/5.json")
        assertTrue("Expected exported Room schema at ${schemaFile.absolutePath}", schemaFile.isFile)
        val json = schemaFile.readText()
        assertTrue(json.contains("\"version\": 5"))
        assertTrue(json.contains("\"columnName\": \"stableKey\""))
        assertTrue(json.contains("\"name\": \"index_tracks_stableKey\""))
        assertFalse(
            "track_overrides and lyrics should no longer have trackId column in v5 schema",
            json.contains("\"columnName\": \"trackId\""),
        )
    }

    @Test
    fun `buildTrackStableKey distinguishes internal storage from removable SD volumes without breaking primary keys`() {
        val internalBlank = PathNormalizer.buildTrackStableKey("Music/Prog/Album", "01.flac", "")
        val internalPrimary = PathNormalizer.buildTrackStableKey("Music/Prog/Album", "01.flac", "external_primary")
        val internalPrimaryUpper = PathNormalizer.buildTrackStableKey("Music/Prog/Album", "01.flac", "EXTERNAL_PRIMARY")
        val sdCard = PathNormalizer.buildTrackStableKey("Music/Prog/Album", "01.flac", "1234-5678")
        val sdCardUpper = PathNormalizer.buildTrackStableKey("Music/Prog/Album", "01.flac", "ABCD-EF01")

        // Primary storage MUST keep the exact legacy key format so existing data never orphans.
        assertEquals("music/prog/album/01.flac", internalBlank)
        assertEquals(internalBlank, internalPrimary)
        assertEquals(internalBlank, internalPrimaryUpper)

        // Removable SD volumes get deterministic volume-scoped keys that never collide with primary storage.
        assertEquals("vol:1234-5678://music/prog/album/01.flac", sdCard)
        assertEquals("vol:abcd-ef01://music/prog/album/01.flac", sdCardUpper)
        assertTrue(internalBlank != sdCard)
        assertTrue(sdCard != sdCardUpper)

        // CUE virtual tracks inherit the same volume scope.
        assertEquals(
            "music/prog/album/disc.flac#cue:03",
            PathNormalizer.buildCueTrackStableKey("Music/Prog/Album", "Disc.flac", 3, "external_primary"),
        )
        assertEquals(
            "vol:1234-5678://music/prog/album/disc.flac#cue:03",
            PathNormalizer.buildCueTrackStableKey("Music/Prog/Album", "Disc.flac", 3, "1234-5678"),
        )
    }

    @Test
    fun `extractLegacyVolumeId identifies primary vs removable SD card paths on API 24-28`() {
        assertEquals("", PathNormalizer.extractLegacyVolumeId("/storage/emulated/0/Music/Album/01.flac"))
        assertEquals("", PathNormalizer.extractLegacyVolumeId("/storage/emulated/10/Music/Album/01.flac"))
        assertEquals("", PathNormalizer.extractLegacyVolumeId("/sdcard/Music/Album/01.flac"))
        assertEquals("", PathNormalizer.extractLegacyVolumeId("/mnt/sdcard/Music/Album/01.flac"))
        assertEquals("abcd-1234", PathNormalizer.extractLegacyVolumeId("/storage/ABCD-1234/Music/Album/01.flac"))
        assertEquals("", PathNormalizer.extractLegacyVolumeId(null))
    }

    @Test
    fun `MIGRATION_8_9 adds tracks volumeName column and favorite_tracks table with addedAtMs index`() {
        val fakeDb = InMemoryV4MigrationDb(
            v4Tracks = emptyList(),
            v4Overrides = emptyList(),
            v4Lyrics = emptyList(),
        )
        fakeDb.version = 8

        NicheeDatabase.MIGRATION_8_9.migrate(fakeDb)

        assertTrue(
            fakeDb.executedSql.any {
                it.contains("ALTER TABLE tracks ADD COLUMN volumeName TEXT NOT NULL DEFAULT ''")
            },
        )
        assertTrue(
            fakeDb.executedSql.any {
                it.contains("CREATE TABLE IF NOT EXISTS favorite_tracks") &&
                    it.contains("stableKey TEXT NOT NULL PRIMARY KEY") &&
                    it.contains("addedAtMs INTEGER NOT NULL")
            },
        )
        assertTrue(
            fakeDb.executedSql.any {
                it.contains("CREATE INDEX IF NOT EXISTS index_favorite_tracks_addedAtMs") &&
                    it.contains("ON favorite_tracks(addedAtMs)")
            },
        )
    }

    @Test
    fun `exported Room v9 schema json contains volumeName and favorite_tracks table with index`() {
        val schemaFile = locateSchemaFile("schemas/com.namnh.nichee.data.db.NicheeDatabase/9.json")
        assertTrue("Expected exported Room v9 schema at ${schemaFile.absolutePath}", schemaFile.isFile)
        val json = schemaFile.readText()
        assertTrue(json.contains("\"version\": 9"))
        assertTrue(json.contains("\"columnName\": \"volumeName\""))
        assertTrue(json.contains("\"tableName\": \"favorite_tracks\""))
        assertTrue(json.contains("\"name\": \"index_favorite_tracks_addedAtMs\""))
    }

    private fun locateSchemaFile(relativeToAppModule: String): File {
        val direct = File(relativeToAppModule)
        if (direct.isFile) return direct
        return File("app", relativeToAppModule)
    }

    private data class V4TrackRow(val id: Long, val relPath: String, val fileName: String)
    private data class V4OverrideRow(
        val trackId: Long,
        val title: String?,
        val artist: String?,
        val album: String?,
        val albumArtist: String?,
        val genre: String?,
        val year: Int?,
        val trackNumber: Int?,
        val updatedAtMs: Long,
    )
    private data class V4LyricsRow(
        val trackId: Long,
        val rawContent: String,
        val format: String,
        val source: String,
        val fetchedAtMs: Long,
    )

    /**
     * Minimal JVM-only SupportSQLiteDatabase harness exercising the exact cursors,
     * compiled statements, and DDL calls of [NicheeDatabase.MIGRATION_4_5].
     */
    private class InMemoryV4MigrationDb(
        private val v4Tracks: List<V4TrackRow>,
        private val v4Overrides: List<V4OverrideRow>,
        private val v4Lyrics: List<V4LyricsRow>,
    ) : SupportSQLiteDatabase {
        val executedSql = ArrayList<String>()
        val updatedTrackStableKeys = LinkedHashMap<Long, String>()
        val migratedOverrides = LinkedHashMap<String, TrackOverrideEntity>()
        val migratedLyrics = LinkedHashMap<String, LyricsEntity>()

        override fun execSQL(sql: String) {
            executedSql.add(sql.trim())
        }

        override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
            executedSql.add(sql.trim())
        }

        override fun query(query: String): Cursor {
            val normalized = query.replace(Regex("\\s+"), " ").trim()
            return when {
                normalized.startsWith("SELECT id, relativeFolderPath, fileName FROM tracks") ->
                    RowsCursor(
                        arrayOf("id", "relativeFolderPath", "fileName"),
                        v4Tracks.map { arrayOf<Any?>(it.id, it.relPath, it.fileName) },
                    )
                normalized.contains("FROM track_overrides") ->
                    RowsCursor(
                        arrayOf(
                            "trackId",
                            "title",
                            "artist",
                            "album",
                            "albumArtist",
                            "genre",
                            "year",
                            "trackNumber",
                            "updatedAtMs",
                        ),
                        v4Overrides.sortedBy { it.updatedAtMs }.map {
                            arrayOf<Any?>(
                                it.trackId,
                                it.title,
                                it.artist,
                                it.album,
                                it.albumArtist,
                                it.genre,
                                it.year,
                                it.trackNumber,
                                it.updatedAtMs,
                            )
                        },
                    )
                normalized.contains("FROM lyrics") ->
                    RowsCursor(
                        arrayOf("trackId", "rawContent", "format", "source", "fetchedAtMs"),
                        v4Lyrics.sortedBy { it.fetchedAtMs }.map {
                            arrayOf<Any?>(it.trackId, it.rawContent, it.format, it.source, it.fetchedAtMs)
                        },
                    )
                else -> error("Unexpected migration query: $normalized")
            }
        }

        override fun compileStatement(sql: String): SupportSQLiteStatement {
            val normalized = sql.replace(Regex("\\s+"), " ").trim()
            return object : SupportSQLiteStatement {
                private val bindings = HashMap<Int, Any?>()
                override fun bindNull(index: Int) {
                    bindings[index] = null
                }
                override fun bindLong(index: Int, value: Long) {
                    bindings[index] = value
                }
                override fun bindDouble(index: Int, value: Double) {
                    bindings[index] = value
                }
                override fun bindString(index: Int, value: String) {
                    bindings[index] = value
                }
                override fun bindBlob(index: Int, value: ByteArray) {
                    bindings[index] = value
                }
                override fun clearBindings() {
                    bindings.clear()
                }
                override fun close() {}
                override fun execute() {}
                override fun executeUpdateDelete(): Int {
                    if (normalized.startsWith("UPDATE tracks SET stableKey")) {
                        val key = bindings[1] as String
                        val id = bindings[2] as Long
                        updatedTrackStableKeys[id] = key
                        return 1
                    }
                    return 0
                }
                override fun executeInsert(): Long {
                    when {
                        normalized.contains("INTO track_overrides_new") -> {
                            val key = bindings[1] as String
                            migratedOverrides[key] = TrackOverrideEntity(
                                stableKey = key,
                                title = bindings[2] as String?,
                                artist = bindings[3] as String?,
                                album = bindings[4] as String?,
                                albumArtist = bindings[5] as String?,
                                genre = bindings[6] as String?,
                                year = (bindings[7] as Long?)?.toInt(),
                                trackNumber = (bindings[8] as Long?)?.toInt(),
                                updatedAtMs = bindings[9] as Long,
                            )
                        }
                        normalized.contains("INTO lyrics_new") -> {
                            val key = bindings[1] as String
                            migratedLyrics[key] = LyricsEntity(
                                stableKey = key,
                                rawContent = bindings[2] as String,
                                format = bindings[3] as String,
                                source = bindings[4] as String,
                                fetchedAtMs = bindings[5] as Long,
                            )
                        }
                    }
                    return 1L
                }
                override fun simpleQueryForLong(): Long = 0L
                override fun simpleQueryForString(): String? = null
            }
        }

        // Unused SupportSQLiteDatabase methods
        override fun beginTransaction() {}
        override fun beginTransactionNonExclusive() {}
        override fun beginTransactionWithListener(
            transactionListener: android.database.sqlite.SQLiteTransactionListener,
        ) {}
        override fun beginTransactionWithListenerNonExclusive(
            transactionListener: android.database.sqlite.SQLiteTransactionListener,
        ) {}
        override fun endTransaction() {}
        override fun setTransactionSuccessful() {}
        override fun inTransaction(): Boolean = false
        override val isDbLockedByCurrentThread: Boolean = false
        override fun yieldIfContendedSafely(): Boolean = false
        override fun yieldIfContendedSafely(sleepAfterYieldDelayMillis: Long): Boolean = false
        override var version: Int = 4
        override val maximumSize: Long = 0L
        override fun setMaximumSize(numBytes: Long): Long = numBytes
        override var pageSize: Long = 4096L
        override fun query(query: String, bindArgs: Array<out Any?>): Cursor = query(query)
        override fun query(query: SupportSQLiteQuery): Cursor = query(query.sql)
        override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor =
            query(query.sql)
        override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues): Long = 0L
        override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?): Int = 0
        override fun update(
            table: String,
            conflictAlgorithm: Int,
            values: ContentValues,
            whereClause: String?,
            whereArgs: Array<out Any?>?,
        ): Int = 0
        override val isReadOnly: Boolean = false
        override val isOpen: Boolean = true
        override fun needUpgrade(newVersion: Int): Boolean = false
        override val path: String = ":memory:"
        override fun setLocale(locale: Locale) {}
        override fun setMaxSqlCacheSize(cacheSize: Int) {}
        override fun setForeignKeyConstraintsEnabled(enabled: Boolean) {}
        override fun enableWriteAheadLogging(): Boolean = false
        override fun disableWriteAheadLogging() {}
        override val isWriteAheadLoggingEnabled: Boolean = false
        override val attachedDbs: List<android.util.Pair<String, String>>? = null
        override val isDatabaseIntegrityOk: Boolean = true
        override fun close() {}
    }

    private class RowsCursor(private val cols: Array<String>, private val rows: List<Array<Any?>>) : Cursor {
        private var pos: Int = -1
        private var closed: Boolean = false

        override fun getCount(): Int = rows.size
        override fun getPosition(): Int = pos
        override fun move(offset: Int): Boolean = moveToPosition(pos + offset)
        override fun moveToPosition(position: Int): Boolean {
            if (position < -1 || position > rows.size) return false
            pos = position
            return pos in rows.indices
        }
        override fun moveToFirst(): Boolean = moveToPosition(0)
        override fun moveToLast(): Boolean = moveToPosition(rows.lastIndex)
        override fun moveToNext(): Boolean = moveToPosition(pos + 1)
        override fun moveToPrevious(): Boolean = moveToPosition(pos - 1)
        override fun isFirst(): Boolean = pos == 0 && rows.isNotEmpty()
        override fun isLast(): Boolean = pos == rows.lastIndex && rows.isNotEmpty()
        override fun isBeforeFirst(): Boolean = pos < 0
        override fun isAfterLast(): Boolean = pos >= rows.size
        override fun getColumnIndex(columnName: String?): Int = cols.indexOf(columnName)
        override fun getColumnIndexOrThrow(columnName: String?): Int =
            getColumnIndex(columnName).also { require(it >= 0) { "Column $columnName not found" } }
        override fun getColumnName(columnIndex: Int): String = cols[columnIndex]
        override fun getColumnNames(): Array<String> = cols
        override fun getColumnCount(): Int = cols.size
        override fun getBlob(columnIndex: Int): ByteArray = rows[pos][columnIndex] as ByteArray
        override fun getString(columnIndex: Int): String? = rows[pos][columnIndex]?.toString()
        override fun copyStringToBuffer(columnIndex: Int, buffer: CharArrayBuffer?) {}
        override fun getShort(columnIndex: Int): Short = (rows[pos][columnIndex] as Number).toShort()
        override fun getInt(columnIndex: Int): Int = (rows[pos][columnIndex] as Number).toInt()
        override fun getLong(columnIndex: Int): Long = (rows[pos][columnIndex] as Number).toLong()
        override fun getFloat(columnIndex: Int): Float = (rows[pos][columnIndex] as Number).toFloat()
        override fun getDouble(columnIndex: Int): Double = (rows[pos][columnIndex] as Number).toDouble()
        override fun getType(columnIndex: Int): Int = Cursor.FIELD_TYPE_STRING
        override fun isNull(columnIndex: Int): Boolean = rows[pos][columnIndex] == null

        @Suppress("DEPRECATION")
        override fun deactivate() {}

        @Suppress("DEPRECATION")
        override fun requery(): Boolean = false
        override fun close() {
            closed = true
        }
        override fun isClosed(): Boolean = closed
        override fun registerContentObserver(observer: ContentObserver?) {}
        override fun unregisterContentObserver(observer: ContentObserver?) {}
        override fun registerDataSetObserver(observer: DataSetObserver?) {}
        override fun unregisterDataSetObserver(observer: DataSetObserver?) {}
        override fun setNotificationUri(cr: ContentResolver?, uri: Uri?) {}
        override fun getNotificationUri(): Uri? = null
        override fun getWantsAllOnMoveCalls(): Boolean = false
        override fun setExtras(extras: Bundle?) {}
        override fun getExtras(): Bundle = Bundle.EMPTY
        override fun respond(extras: Bundle?): Bundle = Bundle.EMPTY
    }
}
