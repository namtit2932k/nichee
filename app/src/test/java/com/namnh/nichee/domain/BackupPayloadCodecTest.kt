package com.namnh.nichee.domain

import com.namnh.nichee.data.db.FavoriteTrackEntity
import com.namnh.nichee.data.db.FolderAliasEntity
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.data.db.TrackOverrideEntity
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.ReplayGainMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPayloadCodecTest {

    @Test
    fun `round trips full backup payload with Unicode, CUE stableKeys, EQ presets, and zero device info`() {
        val original = NicheeBackupPayload(
            schemaVersion = 1,
            exportedAtMs = 1_766_200_000_000L,
            settings = BackupSettings(
                rootFolder = "Music",
                excludedFolders = setOf("Music/Voice", "Music/Ringtones"),
                replayGainMode = ReplayGainMode.ALBUM,
                crossfadeSeconds = 5,
                bitPerfectEnabled = true,
                bluetoothAutoResumeEnabled = true,
                onlineLyricsEnabled = true,
                neteaseLyricsEnabled = false,
                themeMode = AppThemeMode.MIDNIGHT_BLUE,
                dynamicAmbientColorEnabled = false,
                groupSubfoldersAsAlbums = false,
                hapticFeedbackEnabled = true,
                sortModesByScope = mapOf(
                    LibrarySortScope.ALBUMS to LibrarySortMode.YEAR_DESC,
                    LibrarySortScope.ALL_TRACKS to LibrarySortMode.DURATION_DESC,
                ),
            ),
            equalizer = BackupEqualizer(
                config = EqualizerConfig(
                    enabled = true,
                    mode = EqualizerMode.PARAMETRIC,
                    preampDb = -2.5f,
                    bandGainsDb = listOf(1.5f, 1.0f, 0.5f, 0f, -0.5f, 0f, 0.5f, 1.0f, 1.5f, 2.0f),
                    activePresetId = "custom_warm",
                    parametricProfileName = "Reference \"Neutral\" Profile",
                    parametricPreampDb = -4.2f,
                    parametricBands = listOf(
                        EqualizerBand(105.0, 2.5f, 0.71, BiquadFilterType.LOW_SHELF),
                        EqualizerBand(3200.0, -1.8f, 2.4, BiquadFilterType.PEAKING),
                    ),
                    balance = -0.25f,
                    monoEnabled = true,
                ),
                customPresets = listOf(
                    EqualizerPreset(
                        id = "custom_warm",
                        name = "Đêm khuya / 深夜",
                        isBuiltIn = false,
                        mode = EqualizerMode.GRAPHIC_10_BAND,
                        preampDb = -1.2f,
                        bandGainsDb = listOf(2f, 1.5f, 1f, 0f, 0f, 0f, -0.5f, -1f, -1f, -1.5f),
                    ),
                ),
            ),
            folderAliases = listOf(
                FolderAliasEntity("Music/Game OST", "Nhạc Game Tuyển Chọn", 1_766_100_000_000L),
            ),
            trackOverrides = listOf(
                TrackOverrideEntity(
                    stableKey = "music/ost/album.flac#cue:02",
                    title = "Bài hát \"Đặc biệt\"\nLine 2",
                    artist = "Nghệ sĩ Việt",
                    album = "Album Nhật 音楽",
                    albumArtist = "Composer",
                    genre = "Soundtrack",
                    year = 2024,
                    trackNumber = 2,
                    updatedAtMs = 1_766_100_000_000L,
                ),
            ),
            playlists = listOf(
                BackupPlaylist(
                    name = "Favorites",
                    createdAtMs = 1000L,
                    updatedAtMs = 2000L,
                    tracks = listOf(
                        BackupPlaylistTrack(
                            stableKey = "music/ost/album.flac#cue:02",
                            displayTitle = "Track 02",
                            displaySubtitle = "Composer",
                            position = 0,
                            addedAtMs = 1500L,
                        ),
                    ),
                ),
            ),
            playHistory = listOf(
                PlayHistoryEntity(
                    stableKey = "music/ost/album.flac#cue:02",
                    playCount = 14,
                    lastPlayedAtMs = 1_766_150_000_000L,
                    totalPlayedMs = 2_800_000L,
                ),
            ),
            favorites = listOf(
                FavoriteTrackEntity(
                    stableKey = "music/ost/album.flac#cue:02",
                    addedAtMs = 1_766_160_000_000L,
                ),
                FavoriteTrackEntity(
                    stableKey = "vol:1234-5678://music/prog/01.flac",
                    addedAtMs = 1_766_170_000_000L,
                ),
            ),
        )

        val encoded = BackupPayloadCodec.encode(original)
        assertFalse("Default backup JSON must be compact to minimize file size", encoded.contains("\n  "))

        // Strictly no device-identifying keys in exported JSON
        val lower = encoded.lowercase()
        assertFalse(lower.contains("\"device\""))
        assertFalse(lower.contains("\"model\""))
        assertFalse(lower.contains("\"serial\""))
        assertFalse(lower.contains("\"androidid\""))
        assertFalse(lower.contains("\"manufacturer\""))

        val decoded = BackupPayloadCodec.decode(encoded).getOrThrow()
        assertEquals(original.schemaVersion, decoded.schemaVersion)
        assertEquals(original.exportedAtMs, decoded.exportedAtMs)
        assertEquals(original.settings, decoded.settings)
        assertEquals(original.equalizer.config.enabled, decoded.equalizer.config.enabled)
        assertEquals(original.equalizer.config.mode, decoded.equalizer.config.mode)
        assertEquals(original.equalizer.config.preampDb, decoded.equalizer.config.preampDb, 0.01f)
        assertEquals(original.equalizer.config.parametricProfileName, decoded.equalizer.config.parametricProfileName)
        assertEquals(original.equalizer.config.parametricBands.size, decoded.equalizer.config.parametricBands.size)
        assertEquals(original.equalizer.config.balance, decoded.equalizer.config.balance, 0.01f)
        assertEquals(original.equalizer.config.monoEnabled, decoded.equalizer.config.monoEnabled)
        assertEquals(original.equalizer.customPresets, decoded.equalizer.customPresets)
        assertEquals(original.folderAliases, decoded.folderAliases)
        assertEquals(original.trackOverrides, decoded.trackOverrides)
        assertEquals(original.playlists, decoded.playlists)
        assertEquals(original.playHistory, decoded.playHistory)
        assertEquals(original.favorites, decoded.favorites)
        assertEquals(2, decoded.summarize().favoriteCount)
    }

    @Test
    fun `ignores unknown forward-compatible fields and gracefully falls back on unknown enums`() {
        val futureLikeJson = """
            {
              "app": "nichee",
              "schemaVersion": 1,
              "exportedAtMs": 12345,
              "unknownTopLevel": {"nested": [1, 2, true]},
              "settings": {
                "rootFolder": "Music",
                "themeMode": "FUTURE_NEON_THEME",
                "replayGainMode": "ALBUM",
                "futureToggle": true,
                "sortModesByScope": {
                  "ALBUMS": "YEAR_ASC",
                  "FUTURE_SCOPE": "NAME_ASC",
                  "FOLDERS": "FUTURE_SORT"
                }
              },
              "playlists": [
                {
                  "name": "Chill",
                  "futurePlaylistTag": "abc",
                  "tracks": [
                    {"stableKey": "music/a.flac", "displayTitle": "A", "futureField": 99}
                  ]
                }
              ]
            }
        """.trimIndent()

        val decoded = BackupPayloadCodec.decode(futureLikeJson).getOrThrow()
        assertEquals(AppThemeMode.ORANGE_DARK, decoded.settings.themeMode)
        assertEquals(ReplayGainMode.ALBUM, decoded.settings.replayGainMode)
        assertEquals(0, decoded.settings.crossfadeSeconds)
        assertEquals(mapOf(LibrarySortScope.ALBUMS to LibrarySortMode.YEAR_ASC), decoded.settings.sortModesByScope)
        assertEquals(1, decoded.playlists.size)
        assertEquals("music/a.flac", decoded.playlists.single().tracks.single().stableKey)
        assertTrue("Older v1 backups without favorites field must decode to empty list", decoded.favorites.isEmpty())
    }

    @Test
    fun `rejects invalid json, bad schemaVersion, missing or wrong app signature, and int overflow`() {
        assertTrue(BackupPayloadCodec.decode("").isFailure)
        assertTrue(BackupPayloadCodec.decode("{broken").isFailure)
        assertTrue(BackupPayloadCodec.decode("[]").isFailure)
        assertTrue(BackupPayloadCodec.decode("""{"schemaVersion":1}""").isFailure)
        assertTrue(BackupPayloadCodec.decode("""{"app":null,"schemaVersion":1}""").isFailure)
        assertTrue(BackupPayloadCodec.decode("""{"app":"nichee"}""").isFailure)
        assertTrue(BackupPayloadCodec.decode("""{"app":"nichee","schemaVersion":0}""").isFailure)
        assertTrue(BackupPayloadCodec.decode("""{"app":"nichee","schemaVersion":99}""").isFailure)
        assertTrue(BackupPayloadCodec.decode("""{"app":"nichee","schemaVersion":4294967297}""").isFailure)
        assertTrue(BackupPayloadCodec.decode("""{"app":"other_app","schemaVersion":1}""").isFailure)
    }

    @Test
    fun `preserves AutoEQ extreme preamp and 10Hz to 24kHz bands and normalizes backup paths`() {
        val original = NicheeBackupPayload(
            settings = BackupSettings(
                rootFolder = "Music\\Lossless/",
                excludedFolders = setOf("Music/Voice/", "Music\\Ringtones\\"),
            ),
            equalizer = BackupEqualizer(
                config = EqualizerConfig(
                    enabled = true,
                    mode = EqualizerMode.PARAMETRIC,
                    parametricProfileName = "Wide Range",
                    parametricPreampDb = -19.5f,
                    parametricBands = listOf(
                        EqualizerBand(frequencyHz = 15.0, gainDb = 6.0f, q = 0.71, type = BiquadFilterType.LOW_SHELF),
                        EqualizerBand(
                            frequencyHz = 21_500.0,
                            gainDb = -2.5f,
                            q = 1.2,
                            type = BiquadFilterType.HIGH_SHELF,
                        ),
                    ),
                ),
            ),
            folderAliases = listOf(
                FolderAliasEntity(folderPath = "Music\\Jazz/", displayName = "Jazz Vault", updatedAtMs = 100L),
            ),
        )
        val decoded = BackupPayloadCodec.decode(BackupPayloadCodec.encode(original)).getOrThrow()
        assertEquals("Music/Lossless", decoded.settings.rootFolder)
        assertEquals(setOf("Music/Voice", "Music/Ringtones"), decoded.settings.excludedFolders)
        assertEquals("Music/Jazz", decoded.folderAliases.single().folderPath)
        assertEquals(-19.5f, decoded.equalizer.config.parametricPreampDb, 0.01f)
        assertEquals(2, decoded.equalizer.config.parametricBands.size)
        assertEquals(15.0, decoded.equalizer.config.parametricBands[0].frequencyHz, 0.01)
        assertEquals(21_500.0, decoded.equalizer.config.parametricBands[1].frequencyHz, 0.01)
    }
}
