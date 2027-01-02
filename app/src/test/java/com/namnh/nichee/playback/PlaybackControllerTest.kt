package com.namnh.nichee.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.LastPlaybackSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackControllerTest {

    @Test
    fun `playQueue called before controller connects runs automatically once connected`() {
        val gate = CompletableDeferred<PlaybackTransport>()
        val fake = FakePlaybackTransport()
        val controller = newController { gate.await() }

        val tracks = listOf(fakeTrack(10L), fakeTrack(20L))
        controller.playQueue(tracks, startIndex = 1, shuffle = false)

        // Controller connects after user tapped play
        gate.complete(fake)

        assertEquals(listOf("10", "20"), fake.items.map { it.mediaId })
        assertEquals(1, fake.currentMediaItemIndex)
        assertTrue(fake.isPlaying)
        assertTrue(fake.playCalledCount >= 1)
    }

    @Test
    fun `two consecutive playQueue calls before connect keep only the latest request`() {
        val gate = CompletableDeferred<PlaybackTransport>()
        val fake = FakePlaybackTransport()
        val controller = newController { gate.await() }

        controller.playQueue(listOf(fakeTrack(1L), fakeTrack(2L)), startIndex = 0, shuffle = false)
        controller.playQueue(listOf(fakeTrack(30L), fakeTrack(40L), fakeTrack(50L)), startIndex = 2, shuffle = false)

        gate.complete(fake)

        assertEquals(1, fake.setMediaItemsCallCount)
        assertEquals(listOf("30", "40", "50"), fake.items.map { it.mediaId })
        assertEquals(2, fake.currentMediaItemIndex)
        assertTrue(fake.isPlaying)
    }

    @Test
    fun `pending playQueue takes priority over restoreLastSessionIfEmpty`() {
        val gate = CompletableDeferred<PlaybackTransport>()
        val fake = FakePlaybackTransport()
        val controller = newController { gate.await() }

        val restoredCatalog = listOf(fakeTrack(1L), fakeTrack(2L), fakeTrack(99L))
        val snapshot = LastPlaybackSnapshot(
            queueTrackIds = listOf(1L, 2L),
            currentIndex = 0,
            positionMs = 45_000L,
            shuffleEnabled = false,
            repeatMode = Player.REPEAT_MODE_OFF,
        )

        // Both restore and user tap occur before connection completes
        controller.restoreLastSessionIfEmpty(snapshot, restoredCatalog)
        controller.playQueue(listOf(fakeTrack(99L)), startIndex = 0, shuffle = false)

        gate.complete(fake)

        // Even if UI calls restoreLastSessionIfEmpty again right after connect, user's playQueue must win
        controller.restoreLastSessionIfEmpty(snapshot, restoredCatalog)

        assertEquals(listOf("99"), fake.items.map { it.mediaId })
        assertTrue(fake.isPlaying)
        assertEquals(0L, fake.currentPosition)
    }

    @Test
    fun `failed connection drops pending playQueue and allows later reconnect cleanly`() {
        val firstGate = CompletableDeferred<PlaybackTransport>()
        val secondFake = FakePlaybackTransport()
        var attempts = 0
        val controller = newController {
            attempts++
            if (attempts == 1) firstGate.await() else secondFake
        }

        controller.playQueue(listOf(fakeTrack(7L)), startIndex = 0, shuffle = false)
        firstGate.completeExceptionally(IllegalStateException("Bind failed"))

        // Trigger a subsequent reconnect without calling playQueue again: old dropped request must NOT replay!
        controller.togglePlayPause()

        assertTrue(secondFake.items.isEmpty())
        assertFalse(secondFake.isPlaying)
    }

    @Test
    fun `adding track to currently playing playlist appends seamlessly to live queue`() {
        val fake = FakePlaybackTransport()
        val controller = newController { fake }

        controller.playQueue(
            tracks = listOf(fakeTrack(1L)),
            startIndex = 0,
            shuffle = false,
            sourcePlaylistId = 42L,
        )
        assertEquals(listOf("1"), fake.items.map { it.mediaId })
        assertEquals(0, fake.currentMediaItemIndex)
        assertFalse(fake.hasNextMediaItem())

        // Add track 2 to the exact active playlist -> live queue updates without restarting track 1
        controller.appendTracksIfPlayingPlaylist(playlistId = 42L, addedTracks = listOf(fakeTrack(2L)))

        assertEquals(1, fake.setMediaItemsCallCount)
        assertEquals(listOf("1", "2"), fake.items.map { it.mediaId })
        assertEquals(0, fake.currentMediaItemIndex)
        assertTrue(fake.hasNextMediaItem())

        // Pressing Next moves straight to newly added track 2
        controller.skipNext()
        assertEquals(1, fake.currentMediaItemIndex)
    }

    @Test
    fun `adding track to another playlist does not modify current queue`() {
        val fake = FakePlaybackTransport()
        val controller = newController { fake }

        controller.playQueue(
            tracks = listOf(fakeTrack(1L)),
            startIndex = 0,
            shuffle = false,
            sourcePlaylistId = 42L,
        )
        controller.appendTracksIfPlayingPlaylist(playlistId = 99L, addedTracks = listOf(fakeTrack(2L)))
        assertEquals(listOf("1"), fake.items.map { it.mediaId })

        // Playing a normal album clears sourcePlaylistId so playlist edits don't pollute album playback
        controller.playQueue(tracks = listOf(fakeTrack(10L)), startIndex = 0, shuffle = false)
        controller.appendTracksIfPlayingPlaylist(playlistId = 42L, addedTracks = listOf(fakeTrack(3L)))
        assertEquals(listOf("10"), fake.items.map { it.mediaId })
    }

    @Test
    fun `disconnect clears controller state and allows clean reconnect on next action`() {
        val firstFake = FakePlaybackTransport()
        val secondFake = FakePlaybackTransport()
        var disconnectCallback: (() -> Unit)? = null
        var attempts = 0
        val controller = PlaybackController(
            transportConnector = { onDisconnected ->
                attempts++
                disconnectCallback = onDisconnected
                if (attempts == 1) firstFake else secondFake
            },
            mainDispatcher = Dispatchers.Unconfined,
            defaultDispatcher = Dispatchers.Unconfined,
            elapsedRealtimeMs = { 1_000L },
            mediaItemMapper = { track -> MediaItem.Builder().setMediaId(track.id.toString()).build() },
            backgroundUnbindDelayMs = 0L,
        )

        assertTrue(controller.state.value.isConnected)
        disconnectCallback?.invoke()
        assertFalse(controller.state.value.isConnected)
        assertFalse(controller.state.value.isPlaying)

        controller.playQueue(listOf(fakeTrack(55L)), startIndex = 0, shuffle = false)
        assertEquals(2, attempts)
        assertTrue(controller.state.value.isConnected)
        assertEquals(listOf("55"), secondFake.items.map { it.mediaId })
    }

    @Test
    fun `backgrounding while paused releases idle MediaController and foregrounding reconnects`() {
        val firstFake = FakePlaybackTransport()
        val secondFake = FakePlaybackTransport()
        var attempts = 0
        val controller = PlaybackController(
            transportConnector = { _ ->
                attempts++
                if (attempts == 1) firstFake else secondFake
            },
            mainDispatcher = Dispatchers.Unconfined,
            defaultDispatcher = Dispatchers.Unconfined,
            elapsedRealtimeMs = { 1_000L },
            mediaItemMapper = { track -> MediaItem.Builder().setMediaId(track.id.toString()).build() },
            backgroundUnbindDelayMs = 0L,
        )

        assertTrue(controller.state.value.isConnected)
        controller.onAppForegroundChanged(false)
        assertEquals(1, firstFake.releaseCalledCount)
        assertFalse(controller.state.value.isConnected)

        controller.onAppForegroundChanged(true)
        assertEquals(2, attempts)
        assertTrue(controller.state.value.isConnected)
    }

    @Test
    fun `enqueuePlayNext inserts right after current track without interrupting playback`() {
        val fake = FakePlaybackTransport()
        val controller = newController { fake }

        controller.playQueue(
            tracks = listOf(fakeTrack(1L), fakeTrack(2L), fakeTrack(3L)),
            startIndex = 0,
            shuffle = false,
        )
        assertEquals(listOf("1", "2", "3"), fake.items.map { it.mediaId })
        assertEquals(0, fake.currentMediaItemIndex)

        controller.enqueuePlayNext(listOf(fakeTrack(90L), fakeTrack(91L)))

        assertEquals(1, fake.setMediaItemsCallCount)
        assertEquals(listOf("1", "90", "91", "2", "3"), fake.items.map { it.mediaId })
        assertEquals(0, fake.currentMediaItemIndex)

        controller.skipNext()
        assertEquals(1, fake.currentMediaItemIndex)
        assertEquals("90", fake.currentMediaItem?.mediaId)
    }

    @Test
    fun `enqueueAtEnd appends to tail and starts playback immediately when queue is empty`() {
        val fake = FakePlaybackTransport()
        val controller = newController { fake }

        // Empty queue -> starts playback right away
        controller.enqueueAtEnd(listOf(fakeTrack(10L), fakeTrack(11L)))
        assertEquals(listOf("10", "11"), fake.items.map { it.mediaId })
        assertEquals(0, fake.currentMediaItemIndex)
        assertTrue(fake.isPlaying)

        // Non-empty queue -> appends at tail without restarting current song
        controller.enqueueAtEnd(listOf(fakeTrack(20L)))
        assertEquals(1, fake.setMediaItemsCallCount)
        assertEquals(listOf("10", "11", "20"), fake.items.map { it.mediaId })
        assertEquals(0, fake.currentMediaItemIndex)
    }

    @Test
    fun `transport action tapped while disconnected executes immediately after reconnect`() {
        val gate = CompletableDeferred<PlaybackTransport>()
        val fake = FakePlaybackTransport().apply {
            setMediaItems(
                listOf(
                    MediaItem.Builder().setMediaId("1").build(),
                    MediaItem.Builder().setMediaId("2").build(),
                ),
                0,
                0L,
            )
            playbackState = Player.STATE_READY
        }
        val controller = newController { gate.await() }

        // User taps Next while MediaController is still reconnecting
        controller.skipNext()
        assertEquals(0, fake.currentMediaItemIndex)

        gate.complete(fake)
        assertEquals(1, fake.currentMediaItemIndex)
    }

    @Test
    fun `track switch in STATE_READY zeroes stale previous-track tail position and tags trackId`() {
        val fake = FakePlaybackTransport()
        val controller = newController { fake }
        controller.playQueue(listOf(fakeTrack(1L), fakeTrack(2L)), startIndex = 0, shuffle = false)

        // Simulate Track 1 near end (179_500ms), then ExoPlayer advances index to Track 2 while
        // currentPosition still momentarily reports Track 1's tail in STATE_READY
        fake.currentPosition = 179_500L
        fake.playbackState = Player.STATE_READY
        controller.syncForTest(checkQueueItems = true)
        assertEquals(1L, controller.positionState.value.trackId)

        fake.currentMediaItemIndex = 1
        fake.currentPosition = 179_500L
        controller.syncForTest(checkQueueItems = false)

        assertEquals(2L, controller.state.value.currentTrack?.id)
        assertEquals(2L, controller.positionState.value.trackId)
        assertEquals(0L, controller.positionState.value.positionMs)
    }

    @Test
    fun `seekTo increments seekNonce so waveform clock distinguishes explicit seeks from AudioTrack lag`() {
        val fake = FakePlaybackTransport()
        val controller = newController { fake }
        controller.playQueue(listOf(fakeTrack(1L)), startIndex = 0, shuffle = false)

        val initialNonce = controller.positionState.value.seekNonce
        controller.seekTo(45_000L)
        assertEquals(45_000L, controller.positionState.value.positionMs)
        assertTrue(controller.positionState.value.seekNonce > initialNonce)
    }

    private fun newController(connector: suspend () -> PlaybackTransport): PlaybackController = PlaybackController(
        transportConnector = connector,
        mainDispatcher = Dispatchers.Unconfined,
        defaultDispatcher = Dispatchers.Unconfined,
        elapsedRealtimeMs = { 1_000L },
        mediaItemMapper = { track -> MediaItem.Builder().setMediaId(track.id.toString()).build() },
    )

    private fun fakeTrack(id: Long): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        albumArtist = "Artist",
        trackNumber = id.toInt(),
        discNumber = 1,
        year = 2024,
        durationMs = 180_000L,
        sizeBytes = 10_000_000L,
        dateModifiedSec = 0L,
        relativeFolderPath = "Music/Test",
        fileName = "$id.flac",
        mimeType = "audio/flac",
        formatLabel = "FLAC",
        sampleRateHz = 44_100,
        bitDepth = 16,
        bitrateKbps = 900,
        channels = 2,
        replayGainTrackDb = null,
        replayGainAlbumDb = null,
        replayGainTrackPeak = null,
        replayGainAlbumPeak = null,
    )

    private class FakePlaybackTransport : PlaybackTransport {
        val items = ArrayList<MediaItem>()
        private val listeners = ArrayList<Player.Listener>()
        var setMediaItemsCallCount = 0
        var playCalledCount = 0
        var pauseCalledCount = 0
        var releaseCalledCount = 0

        override val mediaItemCount: Int get() = items.size
        override val currentMediaItem: MediaItem? get() = items.getOrNull(currentMediaItemIndex)
        override var currentMediaItemIndex: Int = 0
        override var currentPosition: Long = 0L
        override var duration: Long = 180_000L
        override var isPlaying: Boolean = false
        override var playWhenReady: Boolean = false
        override var playbackState: Int = Player.STATE_IDLE
        override var shuffleModeEnabled: Boolean = false
        override var repeatMode: Int = Player.REPEAT_MODE_OFF

        override fun addListener(listener: Player.Listener) {
            listeners.add(listener)
        }

        fun notifyMediaItemTransition() {
            listeners.forEach {
                it.onMediaItemTransition(currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            }
        }
        override fun getMediaItemAt(index: Int): MediaItem = items[index]

        override fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
            setMediaItemsCallCount++
            items.clear()
            items.addAll(mediaItems)
            currentMediaItemIndex = startIndex
            currentPosition = startPositionMs
        }

        override fun addMediaItems(mediaItems: List<MediaItem>) {
            items.addAll(mediaItems)
        }

        override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) {
            items.addAll(index.coerceIn(0, items.size), mediaItems)
        }

        override fun prepare() {
            playbackState = Player.STATE_READY
        }

        override fun play() {
            playCalledCount++
            playWhenReady = true
            isPlaying = true
        }

        override fun pause() {
            pauseCalledCount++
            playWhenReady = false
            isPlaying = false
        }

        override fun seekTo(positionMs: Long) {
            currentPosition = positionMs
        }

        override fun hasNextMediaItem(): Boolean = currentMediaItemIndex < items.lastIndex
        override fun seekToNextMediaItem() {
            if (hasNextMediaItem()) currentMediaItemIndex++
        }
        override fun hasPreviousMediaItem(): Boolean = currentMediaItemIndex > 0
        override fun seekToPreviousMediaItem() {
            if (hasPreviousMediaItem()) currentMediaItemIndex--
        }
        override fun seekToDefaultPosition(mediaItemIndex: Int) {
            currentMediaItemIndex = mediaItemIndex
            currentPosition = 0L
        }
        override fun removeMediaItem(index: Int) {
            items.removeAt(index)
        }
        override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
            val item = items.removeAt(currentIndex)
            items.add(newIndex, item)
        }
        override fun release() {
            releaseCalledCount++
        }
    }
}
