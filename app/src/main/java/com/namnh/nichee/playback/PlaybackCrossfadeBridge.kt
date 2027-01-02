package com.namnh.nichee.playback

import android.util.Log
import androidx.media3.common.MediaItem
import com.namnh.nichee.domain.CrossfadeEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight handle to a short-lived secondary fade-out player used ONLY during the 1-8s
 * overlap window, leaving MediaSession's primary ExoPlayer untouched (zero MediaSession swap,
 * zero Bluetooth/AVRCP/Widget glitch, zero extra RAM when idle).
 */
internal interface CrossfadeDeckHandle {
    fun prepareAt(item: MediaItem, positionMs: Long, initialVolume: Float)
    fun isReady(): Boolean
    fun play()
    fun setVolume(volume: Float)
    fun release()
}

/**
 * Coordinates one-shot wakeups, pre-rolled tail-deck fade-out, equal-power incoming volume ramp,
 * and automatic bypass when USB-C DAC original quality is active.
 */
internal class PlaybackCrossfadeBridge(
    private val scope: CoroutineScope,
    private val isOriginalQualityBypassActive: () -> Boolean,
    private val isEndOfTrackSleepTimerActive: () -> Boolean,
    private val isPlaying: () -> Boolean,
    private val hasNextTrack: () -> Boolean,
    private val isRepeatOne: () -> Boolean,
    private val currentMediaItem: () -> MediaItem?,
    private val currentPositionMs: () -> Long,
    private val currentDurationMs: () -> Long,
    private val currentBaseVolume: () -> Float,
    private val onAdvanceToNextTrack: () -> Unit,
    private val onIncomingMultiplierChanged: () -> Unit,
    private val createFadeOutDeck: () -> CrossfadeDeckHandle?,
) {
    @Volatile
    var configuredSeconds: Int = 0
        private set

    @Volatile
    var incomingFadeMultiplier: Float = 1f
        private set

    private var scheduleJob: Job? = null
    private var activeDeck: CrossfadeDeckHandle? = null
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

    fun onPlaybackStateOrPositionChanged() {
        if (isCrossfadeTransitionInProgress) return
        if (!isPlaying()) {
            cancelActiveCrossfade()
        } else {
            rescheduleIfEligible()
        }
    }

    fun onTrackTransition(isInitiatedByCrossfade: Boolean = isCrossfadeTransitionInProgress) {
        if (isInitiatedByCrossfade) return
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
        releaseActiveDeck()
        if (incomingFadeMultiplier != 1f) {
            incomingFadeMultiplier = 1f
            onIncomingMultiplierChanged()
        }
    }

    fun rescheduleIfEligible() {
        if (isCrossfadeTransitionInProgress) return
        scheduleJob?.cancel()
        scheduleJob = null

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
            if (!isActive || !canExecuteNow()) return@launch
            executeCrossfade(crossfadeMs = crossfadeMs, expectedDurationMs = durationMs)
        }
    }

    private fun canExecuteNow(): Boolean = configuredSeconds > 0 &&
        !isOriginalQualityBypassActive() &&
        !isEndOfTrackSleepTimerActive() &&
        isPlaying() &&
        hasNextTrack() &&
        !isRepeatOne()

    private suspend fun CoroutineScope.executeCrossfade(crossfadeMs: Long, expectedDurationMs: Long) {
        val outgoingItem = currentMediaItem() ?: return
        val outgoingBaseVol = currentBaseVolume().coerceIn(0f, 1f)
        val targetTriggerPos = (expectedDurationMs - crossfadeMs).coerceAtLeast(0L)
        val preRollPos = maxOf(targetTriggerPos, currentPositionMs().coerceAtLeast(0L))

        val deck = runCatching { createFadeOutDeck() }.getOrNull()
        if (deck != null) {
            activeDeck = deck
            try {
                deck.prepareAt(outgoingItem, preRollPos, outgoingBaseVol)
                // Wait up to PRE_ROLL_MS for both deck readiness and exact crossfade trigger moment.
                var waited = 0L
                while (isActive && waited < MAX_PREPARE_WAIT_MS) {
                    val curPos = currentPositionMs()
                    if (deck.isReady() && curPos >= targetTriggerPos) break
                    delay(PREPARE_POLL_MS)
                    waited += PREPARE_POLL_MS
                }
                if (!isActive || !canExecuteNow()) {
                    cancelActiveCrossfade()
                    return
                }
                if (!deck.isReady()) {
                    releaseActiveDeck()
                }
            } catch (e: CancellationException) {
                releaseActiveDeck()
                throw e
            } catch (e: Exception) {
                logWarn("Fade-out deck prepare failed; falling back to clean transition", e)
                releaseActiveDeck()
            }
        }

        if (!isActive || !canExecuteNow()) {
            cancelActiveCrossfade()
            return
        }

        // Start overlapping equal-power crossfade!
        val actualDurationRemaining = (expectedDurationMs - currentPositionMs().coerceAtLeast(0L))
            .coerceIn(MIN_FADE_MS, crossfadeMs)
        isCrossfadeTransitionInProgress = true
        try {
            incomingFadeMultiplier = 0.01f
            onIncomingMultiplierChanged()
            activeDeck?.play()
            onAdvanceToNextTrack()

            val steps = (actualDurationRemaining / FADE_STEP_MS).toInt().coerceAtLeast(1)
            for (step in 1..steps) {
                delay(FADE_STEP_MS)
                if (!isActive || isOriginalQualityBypassActive() || !isPlaying()) {
                    break
                }
                val progress = step.toFloat() / steps.toFloat()
                val (outGain, inGain) = CrossfadeEngine.equalPowerGains(progress)
                activeDeck?.setVolume(outgoingBaseVol * outGain)
                incomingFadeMultiplier = inGain
                onIncomingMultiplierChanged()
            }
        } finally {
            isCrossfadeTransitionInProgress = false
            releaseActiveDeck()
            incomingFadeMultiplier = 1f
            onIncomingMultiplierChanged()
        }
        // Schedule next crossfade for the newly active track.
        rescheduleIfEligible()
    }

    private fun releaseActiveDeck() {
        val deck = activeDeck
        activeDeck = null
        if (deck != null) {
            try {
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
        private const val FADE_STEP_MS = 50L
        private const val PREPARE_POLL_MS = 25L
        private const val MAX_PREPARE_WAIT_MS = 650L
        private const val MIN_FADE_MS = 400L
    }
}
