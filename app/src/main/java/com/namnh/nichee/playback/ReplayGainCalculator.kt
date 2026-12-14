package com.namnh.nichee.playback

import com.namnh.nichee.data.library.ReplayGainMode
import kotlin.math.pow

/**
 * Computes ExoPlayer linear volume for ReplayGain v1.
 * Float audio output bypasses AudioProcessor, so ReplayGain attenuates via player.volume
 * (positive gain is clamped to 1.0f; bit-perfect mode always bypasses ReplayGain).
 */
object ReplayGainCalculator {

    private const val MIN_VOLUME = 0.05f
    private const val MAX_VOLUME = 1.0f

    fun computeVolumeForOutput(
        mode: ReplayGainMode,
        originalQualitySettingEnabled: Boolean,
        outputInfo: AudioOutputInfo?,
        trackGainDb: Float?,
        albumGainDb: Float?,
        trackPeak: Float?,
        albumPeak: Float?,
    ): Float {
        val bypassed = outputInfo?.isOriginalQualityBypassActive(originalQualitySettingEnabled) == true
        return computeVolume(
            mode = mode,
            bypassedByOriginalQuality = bypassed,
            trackGainDb = trackGainDb,
            albumGainDb = albumGainDb,
            trackPeak = trackPeak,
            albumPeak = albumPeak,
        )
    }

    fun computeVolume(
        mode: ReplayGainMode,
        bypassedByOriginalQuality: Boolean,
        trackGainDb: Float?,
        albumGainDb: Float?,
        trackPeak: Float?,
        albumPeak: Float?,
    ): Float {
        if (bypassedByOriginalQuality || mode == ReplayGainMode.OFF) return MAX_VOLUME

        val gainDb = when (mode) {
            ReplayGainMode.OFF -> return MAX_VOLUME
            ReplayGainMode.TRACK -> trackGainDb ?: albumGainDb
            ReplayGainMode.ALBUM -> albumGainDb ?: trackGainDb
        } ?: return MAX_VOLUME

        val peak = when (mode) {
            ReplayGainMode.OFF -> null
            ReplayGainMode.TRACK -> trackPeak ?: albumPeak
            ReplayGainMode.ALBUM -> albumPeak ?: trackPeak
        }

        // Only attenuate; positive ReplayGain stays at unity gain (1.0f).
        var linear = if (gainDb >= 0f) {
            MAX_VOLUME
        } else {
            10.0.pow(gainDb / 20.0).toFloat()
        }

        if (peak != null && peak > 0f && linear * peak > MAX_VOLUME) {
            linear = MAX_VOLUME / peak
        }

        return linear.coerceIn(MIN_VOLUME, MAX_VOLUME)
    }
}
