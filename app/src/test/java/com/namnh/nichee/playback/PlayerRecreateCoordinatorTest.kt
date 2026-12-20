package com.namnh.nichee.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRecreateCoordinatorTest {

    @Test
    fun `scheduleRecreate defers off callback and coalesces burst requests to latest float mode`() {
        val posted = ArrayDeque<() -> Unit>()
        val adapter = FakeRecreateAdapter()
        val initial = FakePlayer(id = 1, floatMode = true).apply {
            items = listOf("a", "b", "c")
            currentIndex = 1
            positionMs = 42_000L
            playWhenReady = true
            shuffleEnabled = true
            repeatMode = 2
        }
        val coordinator = PlayerRecreateCoordinator(
            adapter = adapter,
            postToMain = { posted.addLast(it) },
            initialFloatOutputEnabled = true,
        ).apply {
            activePlayer = initial
        }

        // Simulate burst calls during onMediaItemTransition
        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = true)
        coordinator.scheduleRecreate(enableFloatOutput = true, forceRecreate = true)

        // Must NOT release synchronously inside callback!
        assertFalse(initial.released)
        assertEquals(1, posted.size)

        // Flush main-looper runnable -> executes exactly ONCE with latest desired mode (true)
        posted.removeFirst().invoke()

        assertTrue(initial.released)
        assertEquals(listOf(true), adapter.createdFloatModes)
        val rebuilt = coordinator.activePlayer
        assertNotNull(rebuilt)
        rebuilt!!
        assertSame(rebuilt, adapter.attachedSessionPlayer)
        assertEquals(listOf("a", "b", "c"), rebuilt.items)
        assertEquals(1, rebuilt.currentIndex)
        assertEquals(42_000L, rebuilt.positionMs)
        assertTrue(rebuilt.playWhenReady)
        assertTrue(rebuilt.shuffleEnabled)
        assertEquals(2, rebuilt.repeatMode)
    }

    @Test
    fun `when integer mode creation throws, retries once with default float output and preserves full state`() {
        val posted = ArrayDeque<() -> Unit>()
        val adapter = FakeRecreateAdapter(failOnFloatMode = false)
        val initial = FakePlayer(id = 1, floatMode = true).apply {
            items = listOf("track-1", "track-2")
            currentIndex = 0
            positionMs = 15_500L
            playWhenReady = true
            shuffleEnabled = true
            repeatMode = 1
        }
        val coordinator = PlayerRecreateCoordinator(
            adapter = adapter,
            postToMain = { posted.addLast(it) },
            initialFloatOutputEnabled = true,
        ).apply {
            activePlayer = initial
        }

        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        posted.removeFirst().invoke()

        assertTrue(initial.released)
        assertEquals(listOf(false, true), adapter.createdFloatModes)
        assertNull(adapter.failedError)
        assertTrue(coordinator.activeFloatOutputEnabled)
        assertTrue(coordinator.integerOutputDisabledAfterFailure)
        assertNotNull(adapter.integerFallbackError)
        val rebuilt = coordinator.activePlayer!!
        assertTrue(rebuilt.floatMode)
        assertEquals(listOf("track-1", "track-2"), rebuilt.items)
        assertEquals(0, rebuilt.currentIndex)
        assertEquals(15_500L, rebuilt.positionMs)
        assertTrue(rebuilt.playWhenReady)
        assertTrue(rebuilt.shuffleEnabled)
        assertEquals(1, rebuilt.repeatMode)
    }

    @Test
    fun `after integer creation fails once, repeated integer requests do not loop recreation until reset`() {
        val posted = ArrayDeque<() -> Unit>()
        val adapter = FakeRecreateAdapter(failOnFloatMode = false)
        val initial = FakePlayer(id = 1, floatMode = true)
        val coordinator = PlayerRecreateCoordinator(
            adapter = adapter,
            postToMain = { posted.addLast(it) },
            initialFloatOutputEnabled = true,
        ).apply {
            activePlayer = initial
        }

        // First request fails integer creation and falls back to float once.
        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        posted.removeFirst().invoke()
        assertEquals(listOf(false, true), adapter.createdFloatModes)
        assertEquals(1, adapter.integerFallbackCount)
        assertTrue(coordinator.integerOutputDisabledAfterFailure)

        // Subsequent refreshes requesting integer mode must be no-ops (no recreate loop).
        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        assertTrue(posted.isEmpty())
        assertEquals(listOf(false, true), adapter.createdFloatModes)
        assertEquals(1, adapter.integerFallbackCount)

        // After reset (e.g. DAC unplugged or toggle reset), integer mode can be attempted again.
        coordinator.resetIntegerOutputFallback()
        assertFalse(coordinator.integerOutputDisabledAfterFailure)
        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        assertEquals(1, posted.size)
        posted.removeFirst().invoke()
        assertEquals(listOf(false, true, false, true), adapter.createdFloatModes)
        assertEquals(2, adapter.integerFallbackCount)
    }

    @Test
    fun `when both primary and fallback creation fail, clears active player and reports failure cleanly`() {
        val posted = ArrayDeque<() -> Unit>()
        val adapter = FakeRecreateAdapter(failAll = true)
        val initial = FakePlayer(id = 1, floatMode = true).apply {
            items = listOf("track-1")
        }
        val coordinator = PlayerRecreateCoordinator(
            adapter = adapter,
            postToMain = { posted.addLast(it) },
            initialFloatOutputEnabled = true,
        ).apply {
            activePlayer = initial
        }

        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        posted.removeFirst().invoke()

        assertTrue(initial.released)
        assertEquals(listOf(false, true), adapter.createdFloatModes)
        assertNull(coordinator.activePlayer)
        assertTrue(adapter.clearedCalled)
        assertNotNull(adapter.failedError)
        assertNotNull(coordinator.lastError)
    }

    @Test
    fun `cancel before main runnable executes prevents recreation after service destroy`() {
        val posted = ArrayDeque<() -> Unit>()
        val adapter = FakeRecreateAdapter()
        val initial = FakePlayer(id = 1, floatMode = true)
        val coordinator = PlayerRecreateCoordinator(
            adapter = adapter,
            postToMain = { posted.addLast(it) },
            initialFloatOutputEnabled = true,
        ).apply {
            activePlayer = initial
        }

        coordinator.scheduleRecreate(enableFloatOutput = false, forceRecreate = false)
        coordinator.cancel()
        posted.removeFirst().invoke()

        assertFalse(initial.released)
        assertTrue(adapter.createdFloatModes.isEmpty())
    }

    private class FakePlayer(
        val id: Int,
        val floatMode: Boolean,
    ) {
        var items: List<String> = emptyList()
        var currentIndex: Int = 0
        var positionMs: Long = 0L
        var playWhenReady: Boolean = false
        var shuffleEnabled: Boolean = false
        var repeatMode: Int = 0
        var released: Boolean = false
    }

    private class FakeRecreateAdapter(
        private val failOnFloatMode: Boolean? = null,
        private val failAll: Boolean = false,
    ) : RecreatablePlayerAdapter<FakePlayer, String> {
        private var nextId = 2
        val createdFloatModes = ArrayList<Boolean>()
        var attachedSessionPlayer: FakePlayer? = null
        var clearedCalled: Boolean = false
        var failedError: Throwable? = null
        var integerFallbackError: Throwable? = null
        var integerFallbackCount: Int = 0

        override fun captureSnapshot(player: FakePlayer): RecreatePlayerSnapshot<String> =
            RecreatePlayerSnapshot(
                items = player.items,
                currentIndex = player.currentIndex,
                positionMs = player.positionMs,
                playWhenReady = player.playWhenReady,
                shuffleEnabled = player.shuffleEnabled,
                repeatMode = player.repeatMode,
            )

        override fun detachAndRelease(player: FakePlayer) {
            player.released = true
        }

        override fun createPlayer(enableFloatOutput: Boolean): FakePlayer {
            createdFloatModes.add(enableFloatOutput)
            if (failAll || failOnFloatMode == enableFloatOutput) {
                throw IllegalStateException("AudioSink init failed (float=$enableFloatOutput)")
            }
            return FakePlayer(id = nextId++, floatMode = enableFloatOutput)
        }

        override fun restoreSnapshot(player: FakePlayer, snapshot: RecreatePlayerSnapshot<String>) {
            player.items = snapshot.items
            player.currentIndex = snapshot.currentIndex
            player.positionMs = snapshot.positionMs
            player.playWhenReady = snapshot.playWhenReady
            player.shuffleEnabled = snapshot.shuffleEnabled
            player.repeatMode = snapshot.repeatMode
        }

        override fun attachToSession(player: FakePlayer) {
            attachedSessionPlayer = player
        }

        override fun onPlayerCleared() {
            clearedCalled = true
        }

        override fun onRecreateFailed(error: Throwable) {
            failedError = error
        }

        override fun onIntegerModeFallbackToFloat(primaryError: Throwable) {
            integerFallbackError = primaryError
            integerFallbackCount++
        }
    }
}
