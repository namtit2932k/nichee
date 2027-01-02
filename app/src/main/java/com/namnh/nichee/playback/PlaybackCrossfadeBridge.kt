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
 * Pre-rolled incoming player holding the next track at 0:00 (digital silence via audio-thread
 * [CrossfadeRampController]) before crossfade starts.
 */
internal interface IncomingCrossfadeDeckHandle {
    fun isReady(): Boolean
    fun hasFailed(): Boolean = false
    fun release()
}

/**
 * Previously active player continuing ONLY the outgoing track uninterrupted from its exact buffer
 * while fading out sample-by-sample on the audio thread, then releasing cleanly after tail drain.
 */
internal interface OutgoingCrossfadeDeckHandle {
    fun release(abortedEarly: Boolean)
}

/**
 * Coordinates true dual-deck sample-accurate crossfade:
 * 1. Pre-rolls the next track from 0:00 in digital silence ~1.2s before overlap.
 * 2. At exact trigger (`duration - crossfadeMs`), promotes the incoming player to MediaSession
 *    ownership while pausing the outgoing player cleanly at the end of its current track and
 *    starting sample-accurate 64-bit audio-thread fade ramps on BOTH [EqualizerAudioSink]
 *    instances (`44.1-192 kHz`, zero Main-thread jitter).
 * 3. Keeps audio focus untouched during the blend and transfers it cleanly only when the outgoing
 *    track has silently faded out, eliminating Android AudioPolicy focus dips at transition start.
 * 4. Handles real-world edge cases cleanly:
 *    - Manual seek into the final crossfade window suppresses crossfade for that tail so the user
 *      can listen to the song's ending without getting skipped to the next track; seeking back
 *      earlier re-arms crossfade automatically.
 *    - Live finger scrubbing (`isUserScrubbing`) holds off promotion so the track never changes
 *      out from under the user's finger.
 *    - Manual seek, pause, track skip, Repeat One, End-of-Track sleep timer, or USB DAC bit-perfect
 *      bypass aborts cleanly and snaps the live ramp back to unity gain.
 *    - Short incoming tracks cap or bypass crossfade so interludes are never swallowed.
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
    private val prepareIncomingDeck: suspend () -> IncomingCrossfadeDeckHandle?,
    private val promoteIncomingDeck: (IncomingCrossfadeDeckHandle, Long) -> OutgoingCrossfadeDeckHandle?,
    private val onResetIncomingRamp: () -> Unit,
    private val nextDurationMs: () -> Long = { 0L },
    private val isUserScrubbing: () -> Boolean = { false },
) {
    @Volatile
    var configuredSeconds: Int = 0
        private set

    private var scheduleJob: Job? = null
    private var preparedIncomingDeck: IncomingCrossfadeDeckHandle? = null
    private var activeOutgoingDeck: OutgoingCrossfadeDeckHandle? = null
    private var isCrossfadeTransitionInProgress: Boolean = false
    private var tailSuppressedAfterManualSeek: Boolean = false

    fun updateConfiguredSeconds(seconds: Int) {
        val clamped = CrossfadeEngine.clampSeconds(seconds)
        if (configuredSeconds == clamped) return
        configuredSeconds = clamped
        tailSuppressedAfterManualSeek = false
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

    fun onEndOfTrackSleepTimerChanged(active: Boolean) {
        if (active) {
            if (!isCrossfadeTransitionInProgress) {
                cancelPendingScheduleOnly()
            }
        } else {
            rescheduleIfEligible()
        }
    }

    fun onUserScrubbingChanged(scrubbing: Boolean) {
        if (scrubbing) {
            // Do not cancel an already-running audio blend just because the user touched the bar;
            // only hold off promoting a pending pre-roll until they finish or cancel dragging.
            if (!isCrossfadeTransitionInProgress) {
                cancelPendingScheduleOnly()
            }
        } else if (!isCrossfadeTransitionInProgress) {
            rescheduleIfEligible()
        }
    }

    fun onPlaybackResumed() {
        if (!isCrossfadeTransitionInProgress) {
            rescheduleIfEligible()
        }
    }

    fun onPlaybackPaused() {
        if (isCrossfadeTransitionInProgress && isPlayWhenReady()) return
        cancelActiveCrossfade()
    }

    fun onTrackTransition() {
        tailSuppressedAfterManualSeek = false
        cancelActiveCrossfade()
        rescheduleIfEligible()
    }

    fun onManualSeek() {
        cancelActiveCrossfade()
        val sec = configuredSeconds
        val durationMs = currentDurationMs()
        val crossfadeMs = CrossfadeEngine.effectiveCrossfadeMs(sec, durationMs, nextDurationMs())
        val posMs = currentPositionMs().coerceAtLeast(0L)
        val remainingMs = (durationMs - posMs).coerceAtLeast(0L)
        if (crossfadeMs > 0L && remainingMs <= crossfadeMs) {
            // User intentionally sought into the track's final crossfade window (e.g. listening to
            // the outro). Do not hijack playback immediately — let this tail finish gaplessly.
            tailSuppressedAfterManualSeek = true
            return
        }
        tailSuppressedAfterManualSeek = false
        rescheduleIfEligible(initialDebounceMs = MANUAL_SEEK_DEBOUNCE_MS)
    }

    fun release() {
        tailSuppressedAfterManualSeek = false
        cancelActiveCrossfade()
    }

    fun cancelActiveCrossfade() {
        scheduleJob?.cancel()
        scheduleJob = null
        val wasInProgress = isCrossfadeTransitionInProgress
        isCrossfadeTransitionInProgress = false
        releasePreparedIncomingDeck()
        releaseActiveOutgoingDeck(abortedEarly = true)
        if (wasInProgress) {
            onResetIncomingRamp()
        }
    }

    private fun cancelPendingScheduleOnly() {
        scheduleJob?.cancel()
        scheduleJob = null
        releasePreparedIncomingDeck()
    }

    fun rescheduleIfEligible(initialDebounceMs: Long = 0L) {
        if (isCrossfadeTransitionInProgress) return
        scheduleJob?.cancel()
        scheduleJob = null
        releasePreparedIncomingDeck()

        val sec = configuredSeconds
        if (sec <= 0 ||
            tailSuppressedAfterManualSeek ||
            isUserScrubbing() ||
            isOriginalQualityBypassActive() ||
            isEndOfTrackSleepTimerActive() ||
            !isPlaying() ||
            !hasNextTrack() ||
            isRepeatOne()
        ) {
            return
        }

        val durationMs = currentDurationMs()
        val crossfadeMs = CrossfadeEngine.effectiveCrossfadeMs(sec, durationMs, nextDurationMs())
        if (crossfadeMs <= 0L) return

        val posMs = currentPositionMs().coerceAtLeast(0L)
        val delayMs = CrossfadeEngine.computeDelayUntilPrepareMs(
            positionMs = posMs,
            durationMs = durationMs,
            crossfadeMs = crossfadeMs,
        ) ?: return

        val effectiveDelayMs = maxOf(delayMs, initialDebounceMs)
        scheduleJob = scope.launch {
            if (effectiveDelayMs > 0L) {
                delay(effectiveDelayMs)
            }
            if (!isActive || !canStartNow()) return@launch
            executeCrossfade(crossfadeMs = crossfadeMs, expectedDurationMs = durationMs)
        }
    }

    private fun canStartNow(): Boolean = configuredSeconds > 0 &&
        !tailSuppressedAfterManualSeek &&
        !isUserScrubbing() &&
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

        var waitedMs = 0L
        try {
            while (isActive && waitedMs < MAX_PREPARE_WAIT_MS) {
                if (incomingDeck.hasFailed() || isUserScrubbing()) {
                    releasePreparedIncomingDeck()
                    return
                }
                val curPos = currentPositionMs()
                if (incomingDeck.isReady() && curPos >= targetTriggerPos) break
                delay(PREPARE_POLL_MS)
                waitedMs += PREPARE_POLL_MS
            }
        } catch (e: CancellationException) {
            releasePreparedIncomingDeck()
            throw e
        }

        if (!isActive || !canStartNow() || incomingDeck.hasFailed() || !incomingDeck.isReady()) {
            releasePreparedIncomingDeck()
            return
        }

        val remainingMs = (expectedDurationMs - currentPositionMs().coerceAtLeast(0L)).coerceAtLeast(0L)
        if (remainingMs < MIN_FADE_MS) {
            releasePreparedIncomingDeck()
            return
        }
        val actualFadeMs = remainingMs.coerceIn(MIN_FADE_MS, crossfadeMs)

        preparedIncomingDeck = null
        isCrossfadeTransitionInProgress = true

        val outgoingDeck = try {
            promoteIncomingDeck(incomingDeck, actualFadeMs)
        } catch (e: CancellationException) {
            isCrossfadeTransitionInProgress = false
            incomingDeck.release()
            onResetIncomingRamp()
            throw e
        } catch (e: Exception) {
            logWarn("Failed to promote incoming crossfade deck", e)
            DiagnosticsLogBuffer.record("CROSSFADE_PROMOTE", "err=${e.javaClass.simpleName}")
            isCrossfadeTransitionInProgress = false
            incomingDeck.release()
            onResetIncomingRamp()
            return
        }

        if (outgoingDeck == null) {
            isCrossfadeTransitionInProgress = false
            incomingDeck.release()
            onResetIncomingRamp()
            return
        }

        activeOutgoingDeck = outgoingDeck
        val fadeStartElapsed = nowElapsedMs()
        val totalKeepAliveMs = actualFadeMs + AUDIO_TRACK_DRAIN_MARGIN_MS
        var abortedEarly = false

        try {
            // Audio-thread EqualizerAudioSink drives the sample-accurate 64-bit fade;
            // this lightweight monitor only watches for pause/bypass and cleans up after tail drain.
            while (isActive) {
                delay(MONITOR_POLL_MS)
                if (!isActive || isOriginalQualityBypassActive() || !isPlayWhenReady()) {
                    abortedEarly = true
                    break
                }
                val elapsed = (nowElapsedMs() - fadeStartElapsed).coerceAtLeast(0L)
                if (elapsed >= totalKeepAliveMs) {
                    break
                }
            }
        } finally {
            isCrossfadeTransitionInProgress = false
            releaseActiveOutgoingDeck(abortedEarly = abortedEarly)
            if (abortedEarly) {
                onResetIncomingRamp()
            }
        }

        if (!abortedEarly) {
            rescheduleIfEligible()
        }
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

    private fun releaseActiveOutgoingDeck(abortedEarly: Boolean) {
        val deck = activeOutgoingDeck
        activeOutgoingDeck = null
        if (deck != null) {
            try {
                deck.release(abortedEarly = abortedEarly)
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
        private const val MONITOR_POLL_MS = 50L
        private const val PREPARE_POLL_MS = 20L
        private const val MAX_PREPARE_WAIT_MS = 2_000L
        private const val MIN_FADE_MS = 400L
        internal const val MANUAL_SEEK_DEBOUNCE_MS = 350L
        internal const val AUDIO_TRACK_DRAIN_MARGIN_MS = 320L
    }
}
