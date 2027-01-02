package com.namnh.nichee.playback

import android.util.Log
import com.namnh.nichee.domain.CrossfadeEngine
import com.namnh.nichee.domain.DiagnosticsLogBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pre-rolled incoming player holding the next track at 0:00 (volume 0f) before crossfade starts.
 */
internal interface IncomingCrossfadeDeckHandle {
    fun isReady(): Boolean
    fun release()
}

/**
 * Previously active player continuing the outgoing track uninterrupted from its exact buffer
 * while fading out to 0f, then immediately released so idle RAM overhead is zero.
 */
internal interface OutgoingCrossfadeDeckHandle {
    fun setVolume(volume: Float)
    fun release()
}

/**
 * Coordinates true dual-deck promote-on-crossfade transitions:
 * 1. Pre-rolls the next track from 0:00 at volume 0f ~900 ms before overlap.
 * 2. At exact trigger (`duration - crossfadeMs`), promotes the pre-rolled incoming player to
 *    active MediaSession ownership while the previous player continues uninterrupted as the
 *    fading-out deck (zero seek, zero AudioTrack handoff, zero stutter on either track).
 * 3. Steps both decks at 50 Hz (20 ms) using a monotonic clock and cubic smoothstep equal-power
 *    gain curves (`out^2 + in^2 = 1`), then releases the outgoing deck immediately on completion.
 * 4. Auto-bypasses when USB-C DAC original quality, Repeat One, or End-of-Track Sleep Timer is active.
 */
internal class PlaybackCrossfadeBridge(
    private val scope: CoroutineScope,
    private val nowElapsedMs: () -> Long,
    private val isOriginalQualityBypassActive: () -> Boolean,
    private val isEndOfTrackSleepTimerActive: () -> Boolean,
    private val isPlaying: () -> Boolean,
    private val isPlayWhenReady: () -> Boolean,
    private val hasNextTrack: () -> Boolean,
    private val isRepeatOne: () -> Boolean,
    private val currentPositionMs: () -> Long,
    private val currentDurationMs: () -> Long,
    private val currentBaseVolume: () -> Float,
    private val prepareIncomingDeck: () -> IncomingCrossfadeDeckHandle?,
    private val promoteIncomingDeck: (IncomingCrossfadeDeckHandle) -> OutgoingCrossfadeDeckHandle?,
    private val onIncomingMultiplierChanged: () -> Unit,
) {
    @Volatile
    var configuredSeconds: Int = 0
        private set

    @Volatile
    var incomingFadeMultiplier: Float = 1f
        private set

    private var scheduleJob: Job? = null
    private var preparedIncomingDeck: IncomingCrossfadeDeckHandle? = null
    private var activeOutgoingDeck: OutgoingCrossfadeDeckHandle? = null
    private var isCrossfadeTransitionInProgress: Boolean = false

    fun updateConfiguredSeconds(seconds: Int) {
        val clamped = CrossfadeEngine.clampSeconds(seconds)
        if (configuredSeconds == clamped) return
        configuredSeconds = clamped
        if (clamped == 0) {
            cancelActiveCrossfade()
        } else {
            rescheduleIfEligible()
        }
    }

    fun onOriginalQualityBypassChanged(bypassed: Boolean) {
        if (bypassed) {
            cancelActiveCrossfade()
        } else {
            rescheduleIfEligible()
        }
    }

    fun onPlaybackResumed() {
        if (!isCrossfadeTransitionInProgress) {
            rescheduleIfEligible()
        }
    }

    fun onPlaybackPaused() {
        // Only abort an in-progress crossfade if playback was genuinely paused (playWhenReady = false),
        // ignoring the transient ~10ms AudioTrack startup moment immediately after deck promotion.
        if (isCrossfadeTransitionInProgress && isPlayWhenReady()) return
        cancelActiveCrossfade()
    }

    fun onTrackTransition() {
        cancelActiveCrossfade()
        rescheduleIfEligible()
    }

    fun onManualSeek() {
        cancelActiveCrossfade()
        rescheduleIfEligible()
    }

    fun release() {
        cancelActiveCrossfade()
    }

    fun cancelActiveCrossfade() {
        scheduleJob?.cancel()
        scheduleJob = null
        isCrossfadeTransitionInProgress = false
        releasePreparedIncomingDeck()
        releaseActiveOutgoingDeck()
        if (incomingFadeMultiplier != 1f) {
            incomingFadeMultiplier = 1f
            onIncomingMultiplierChanged()
        }
    }

    fun rescheduleIfEligible() {
        if (isCrossfadeTransitionInProgress) return
        scheduleJob?.cancel()
        scheduleJob = null
        releasePreparedIncomingDeck()

        val sec = configuredSeconds
        if (sec <= 0 ||
            isOriginalQualityBypassActive() ||
            isEndOfTrackSleepTimerActive() ||
            !isPlaying() ||
            !hasNextTrack() ||
            isRepeatOne()
        ) {
            return
        }

        val durationMs = currentDurationMs()
        val crossfadeMs = CrossfadeEngine.effectiveCrossfadeMs(sec, durationMs)
        if (crossfadeMs <= 0L) return

        val posMs = currentPositionMs().coerceAtLeast(0L)
        val delayMs = CrossfadeEngine.computeDelayUntilPrepareMs(
            positionMs = posMs,
            durationMs = durationMs,
            crossfadeMs = crossfadeMs,
        ) ?: return

        scheduleJob = scope.launch {
            if (delayMs > 0L) {
                delay(delayMs)
            }
            if (!isActive || !canStartNow()) return@launch
            executeCrossfade(crossfadeMs = crossfadeMs, expectedDurationMs = durationMs)
        }
    }

    private fun canStartNow(): Boolean = configuredSeconds > 0 &&
        !isOriginalQualityBypassActive() &&
        !isEndOfTrackSleepTimerActive() &&
        isPlaying() &&
        hasNextTrack() &&
        !isRepeatOne()

    private suspend fun CoroutineScope.executeCrossfade(crossfadeMs: Long, expectedDurationMs: Long) {
        val targetTriggerPos = (expectedDurationMs - crossfadeMs).coerceAtLeast(0L)
        val incomingDeck = try {
            prepareIncomingDeck()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarn("Failed to pre-roll incoming crossfade deck", e)
            DiagnosticsLogBuffer.record("CROSSFADE_PREPARE", "err=${e.javaClass.simpleName}")
            null
        } ?: return

        preparedIncomingDeck = incomingDeck

        // Wait until the incoming deck has buffered to STATE_READY AND the outgoing track reaches
        // the exact crossfade trigger position (duration - crossfadeMs).
        var waitedMs = 0L
        try {
            while (isActive && waitedMs < MAX_PREPARE_WAIT_MS) {
                val curPos = currentPositionMs()
                if (incomingDeck.isReady() && curPos >= targetTriggerPos) break
                delay(PREPARE_POLL_MS)
                waitedMs += PREPARE_POLL_MS
            }
        } catch (e: CancellationException) {
            releasePreparedIncomingDeck()
            throw e
        }

        if (!isActive || !canStartNow() || !incomingDeck.isReady()) {
            releasePreparedIncomingDeck()
            return
        }

        val outgoingBaseVol = currentBaseVolume().coerceIn(0f, 1f)
        val actualFadeMs = (expectedDurationMs - currentPositionMs().coerceAtLeast(0L))
            .coerceIn(MIN_FADE_MS, crossfadeMs)

        // Promote incomingDeck -> active MediaSession player; outgoingPlayer continues untouched as outgoingDeck!
        preparedIncomingDeck = null
        incomingFadeMultiplier = 0f
        isCrossfadeTransitionInProgress = true

        val outgoingDeck = try {
            promoteIncomingDeck(incomingDeck)
        } catch (e: CancellationException) {
            isCrossfadeTransitionInProgress = false
            incomingDeck.release()
            incomingFadeMultiplier = 1f
            onIncomingMultiplierChanged()
            throw e
        } catch (e: Exception) {
            logWarn("Failed to promote incoming crossfade deck", e)
            DiagnosticsLogBuffer.record("CROSSFADE_PROMOTE", "err=${e.javaClass.simpleName}")
            isCrossfadeTransitionInProgress = false
            incomingDeck.release()
            incomingFadeMultiplier = 1f
            onIncomingMultiplierChanged()
            return
        }

        if (outgoingDeck == null) {
            isCrossfadeTransitionInProgress = false
            incomingDeck.release()
            incomingFadeMultiplier = 1f
            onIncomingMultiplierChanged()
            return
        }

        activeOutgoingDeck = outgoingDeck
        val fadeStartElapsed = nowElapsedMs()

        try {
            onIncomingMultiplierChanged()
            while (isActive) {
                delay(FADE_STEP_MS)
                if (!isActive || isOriginalQualityBypassActive() || !isPlayWhenReady()) {
                    break
                }
                val elapsed = (nowElapsedMs() - fadeStartElapsed).coerceAtLeast(0L)
                val progress = (elapsed.toFloat() / actualFadeMs.toFloat()).coerceIn(0f, 1f)
                val (outGain, inGain) = CrossfadeEngine.equalPowerGains(progress)
                outgoingDeck.setVolume(outgoingBaseVol * outGain)
                incomingFadeMultiplier = inGain
                onIncomingMultiplierChanged()
                if (progress >= 1f) {
                    break
                }
            }
        } finally {
            isCrossfadeTransitionInProgress = false
            releaseActiveOutgoingDeck()
            incomingFadeMultiplier = 1f
            onIncomingMultiplierChanged()
        }

        // Schedule next crossfade for the newly promoted track.
        rescheduleIfEligible()
    }

    private fun releasePreparedIncomingDeck() {
        val deck = preparedIncomingDeck
        preparedIncomingDeck = null
        if (deck != null) {
            try {
                deck.release()
            } catch (_: Exception) {
                // Best-effort cleanup
            }
        }
    }

    private fun releaseActiveOutgoingDeck() {
        val deck = activeOutgoingDeck
        activeOutgoingDeck = null
        if (deck != null) {
            try {
                deck.setVolume(0f)
                deck.release()
            } catch (_: Exception) {
                // Best-effort cleanup
            }
        }
    }

    private fun logWarn(msg: String, err: Throwable) {
        try {
            Log.w(TAG, msg, err)
        } catch (_: RuntimeException) {
            // Pure-JVM unit tests without Android Log stub
        }
    }

    companion object {
        private const val TAG = "PlaybackCrossfadeBridge"
        private const val FADE_STEP_MS = 20L
        private const val PREPARE_POLL_MS = 20L
        private const val MAX_PREPARE_WAIT_MS = 1_600L
        private const val MIN_FADE_MS = 400L
    }
}
