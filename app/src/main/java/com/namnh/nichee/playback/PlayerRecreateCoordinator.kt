package com.namnh.nichee.playback

/**
 * Snapshot of playback queue and transport state preserved across ExoPlayer recreation.
 */
internal data class RecreatePlayerSnapshot<Item>(
    val items: List<Item>,
    val currentIndex: Int,
    val positionMs: Long,
    val playWhenReady: Boolean,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
    val shuffleOrderIndices: IntArray? = null,
)

/**
 * Minimal adapter over a player instance so deferred recreation, request coalescing,
 * and fallback recovery can be unit-tested on the JVM without Android MediaSessionService.
 */
internal interface RecreatablePlayerAdapter<P, Item> {
    fun captureSnapshot(player: P): RecreatePlayerSnapshot<Item>
    fun detachAndRelease(player: P)
    fun createPlayer(enableFloatOutput: Boolean): P
    fun restoreSnapshot(player: P, snapshot: RecreatePlayerSnapshot<Item>)
    fun attachToSession(player: P)
    fun onPlayerCleared()
    fun onRecreateFailed(error: Throwable)
    fun onIntegerModeFallbackToFloat(primaryError: Throwable) {}
}

/**
 * Coordinates safe ExoPlayer recreation off active [androidx.media3.common.Player.Listener] callbacks:
 * - Posts recreate onto the main looper so [oldPlayer.release] never runs re-entrantly inside a callback.
 * - Coalesces duplicate/burst recreate requests to the latest desired float mode.
 * - Releases the old player cleanly, clears active state, and retries once with default float output
 *   if creating an integer-PCM player fails, then latches float fallback until reset so subsequent
 *   output refreshes cannot loop recreation.
 */
internal class PlayerRecreateCoordinator<P, Item>(
    private val adapter: RecreatablePlayerAdapter<P, Item>,
    private val postToMain: (() -> Unit) -> Unit,
    initialFloatOutputEnabled: Boolean = true,
) {
    var activePlayer: P? = null
    var activeFloatOutputEnabled: Boolean = initialFloatOutputEnabled
        private set
    var integerOutputDisabledAfterFailure: Boolean = false
        private set
    var lastError: Throwable? = null
        private set

    private var pendingFloatOutput: Boolean = initialFloatOutputEnabled
    private var pendingForceRecreate: Boolean = false
    private var recreateScheduled: Boolean = false
    private var cancelled: Boolean = false

    fun resetIntegerOutputFallback() {
        integerOutputDisabledAfterFailure = false
    }

    fun scheduleRecreate(enableFloatOutput: Boolean, forceRecreate: Boolean = false) {
        if (cancelled) return
        val effectiveFloatOutput = if (!enableFloatOutput && integerOutputDisabledAfterFailure) {
            true
        } else {
            enableFloatOutput
        }
        if (!forceRecreate && !recreateScheduled && activeFloatOutputEnabled == effectiveFloatOutput) {
            return
        }
        pendingFloatOutput = effectiveFloatOutput
        pendingForceRecreate = pendingForceRecreate || forceRecreate
        if (recreateScheduled) return

        recreateScheduled = true
        postToMain {
            executePendingRecreate()
        }
    }

    fun cancel() {
        cancelled = true
        recreateScheduled = false
        pendingForceRecreate = false
    }

    private fun executePendingRecreate() {
        recreateScheduled = false
        if (cancelled) return
        val desiredFloat = if (!pendingFloatOutput && integerOutputDisabledAfterFailure) {
            true
        } else {
            pendingFloatOutput
        }
        val force = pendingForceRecreate
        pendingForceRecreate = false

        val oldPlayer = activePlayer ?: return
        if (!force && activeFloatOutputEnabled == desiredFloat) return

        val snapshot = adapter.captureSnapshot(oldPlayer)

        // Release oldPlayer and clear active reference BEFORE opening newPlayer so exclusive USB
        // audio ownership is freed first and a failed creation never leaves a dangling released player.
        activePlayer = null
        adapter.onPlayerCleared()
        adapter.detachAndRelease(oldPlayer)

        var integerFallbackError: Throwable? = null
        val (createdPlayer, appliedFloat) = try {
            adapter.createPlayer(enableFloatOutput = desiredFloat) to desiredFloat
        } catch (primaryError: Throwable) {
            if (!desiredFloat) {
                try {
                    integerFallbackError = primaryError
                    adapter.createPlayer(enableFloatOutput = true) to true
                } catch (fallbackError: Throwable) {
                    fallbackError.addSuppressed(primaryError)
                    lastError = fallbackError
                    adapter.onRecreateFailed(fallbackError)
                    return
                }
            } else {
                lastError = primaryError
                adapter.onRecreateFailed(primaryError)
                return
            }
        }

        lastError = null
        if (integerFallbackError != null) {
            integerOutputDisabledAfterFailure = true
        }
        activeFloatOutputEnabled = appliedFloat
        activePlayer = createdPlayer
        adapter.restoreSnapshot(createdPlayer, snapshot)
        adapter.attachToSession(createdPlayer)
        integerFallbackError?.let { adapter.onIntegerModeFallbackToFloat(it) }
    }
}
