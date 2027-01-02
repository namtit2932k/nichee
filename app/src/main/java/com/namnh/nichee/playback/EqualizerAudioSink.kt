package com.namnh.nichee.playback

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.namnh.nichee.domain.CrossfadeEngine
import com.namnh.nichee.domain.EqualizerConfig
import com.namnh.nichee.domain.EqualizerDspBank
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Shared thread-safe holder bridging UI/DataStore EQ updates and PlaybackService bit-perfect status
 * to the live [EqualizerAudioSink] without ever rebuilding ExoPlayer.
 */
class EqualizerSinkController {
    data class Snapshot(
        val config: EqualizerConfig = EqualizerConfig(),
        val bypassedByOriginalQuality: Boolean = false,
        val version: Long = 0L,
        val isEffectivelyFlat: Boolean = config.isEffectivelyFlat(),
        val configInitialized: Boolean = false,
    )

    private val snapshotRef = AtomicReference(Snapshot())

    val snapshot: Snapshot
        get() = snapshotRef.get()

    fun update(config: EqualizerConfig, bypassedByOriginalQuality: Boolean) {
        snapshotRef.updateAndGet { prev ->
            if (
                prev.configInitialized &&
                prev.config == config &&
                prev.bypassedByOriginalQuality == bypassedByOriginalQuality
            ) {
                prev
            } else {
                Snapshot(
                    config = config,
                    bypassedByOriginalQuality = bypassedByOriginalQuality,
                    version = prev.version + 1L,
                    isEffectivelyFlat = config.isEffectivelyFlat(),
                    configInitialized = true,
                )
            }
        }
    }

    fun updateConfig(config: EqualizerConfig) {
        snapshotRef.updateAndGet { prev ->
            if (prev.configInitialized && prev.config == config) {
                prev
            } else {
                Snapshot(
                    config = config,
                    bypassedByOriginalQuality = prev.bypassedByOriginalQuality,
                    version = prev.version + 1L,
                    isEffectivelyFlat = config.isEffectivelyFlat(),
                    configInitialized = true,
                )
            }
        }
    }

    /**
     * Applies persisted startup EQ only if UI has not already pushed a live config.
     * Deliberately ignores [updateOriginalQualityBypass] version bumps so plugging in a USB DAC
     * during cold start never drops the user's saved EQ profile.
     */
    fun updateConfigIfUninitialized(config: EqualizerConfig) {
        snapshotRef.updateAndGet { prev ->
            if (prev.configInitialized) {
                prev
            } else {
                Snapshot(
                    config = config,
                    bypassedByOriginalQuality = prev.bypassedByOriginalQuality,
                    version = prev.version + 1L,
                    isEffectivelyFlat = config.isEffectivelyFlat(),
                    configInitialized = true,
                )
            }
        }
    }

    fun updateOriginalQualityBypass(bypassedByOriginalQuality: Boolean) {
        snapshotRef.updateAndGet { prev ->
            if (prev.bypassedByOriginalQuality == bypassedByOriginalQuality) {
                prev
            } else {
                Snapshot(
                    config = prev.config,
                    bypassedByOriginalQuality = bypassedByOriginalQuality,
                    version = prev.version + 1L,
                    isEffectivelyFlat = prev.isEffectivelyFlat,
                    configInitialized = prev.configInitialized,
                )
            }
        }
    }
}

enum class CrossfadeRampMode {
    NONE,
    HOLD_SILENCE,
    FADE_IN,
    FADE_OUT,
}

/**
 * Lock-free per-player crossfade gain controller consumed sample-by-sample inside
 * [EqualizerAudioSink] on the real-time audio thread (44.1-192 kHz, 64-bit double precision).
 * Completely immune to Main-thread UI animations, GC, or Binder IPC jitter.
 */
class CrossfadeRampController {
    data class Spec(
        val mode: CrossfadeRampMode = CrossfadeRampMode.NONE,
        val durationMs: Long = 0L,
        val version: Long = 0L,
    )

    private val specRef = AtomicReference(Spec())

    val spec: Spec
        get() = specRef.get()

    fun holdSilence() {
        specRef.updateAndGet { prev ->
            Spec(mode = CrossfadeRampMode.HOLD_SILENCE, durationMs = 0L, version = prev.version + 1L)
        }
    }

    fun startFadeIn(durationMs: Long) {
        val safeMs = durationMs.coerceAtLeast(1L)
        specRef.updateAndGet { prev ->
            Spec(mode = CrossfadeRampMode.FADE_IN, durationMs = safeMs, version = prev.version + 1L)
        }
    }

    fun startFadeOut(durationMs: Long) {
        val safeMs = durationMs.coerceAtLeast(1L)
        specRef.updateAndGet { prev ->
            Spec(mode = CrossfadeRampMode.FADE_OUT, durationMs = safeMs, version = prev.version + 1L)
        }
    }

    fun reset() {
        specRef.updateAndGet { prev ->
            if (prev.mode == CrossfadeRampMode.NONE) prev else Spec(version = prev.version + 1L)
        }
    }
}

/**
 * High-precision ForwardingAudioSink wrapping Media3 DefaultAudioSink.
 *
 * Media3's DefaultAudioSink skips AudioProcessorChain whenever float output is active (24-bit/float FLAC),
 * so placing our 64-bit-internal biquad EQ here guarantees full-precision filtering across 16-bit, 24-bit,
 * 32-bit, and float PCM at 44.1-192 kHz while keeping 100% bit-exact zero-overhead pass-through when
 * disabled or when USB-C DAC original-quality mode is active.
 */
@OptIn(UnstableApi::class)
class EqualizerAudioSink(
    delegate: AudioSink,
    private val controller: EqualizerSinkController,
    private val crossfadeRampController: CrossfadeRampController? = null,
) : ForwardingAudioSink(delegate) {

    private val dspBank = EqualizerDspBank()
    private val stereoOut = DoubleArray(2)
    private var sampleRateHz: Int = 48_000
    private var channelCount: Int = 2
    private var pcmEncoding: Int = C.ENCODING_INVALID
    private var appliedVersion: Long = -1L
    private var wasBypassed: Boolean = true
    private var hasProcessedAnyBuffer: Boolean = false
    private var rampFramesTotal: Int = 0
    private var rampFramesRemaining: Int = 0
    private var rampingToBypass: Boolean = false
    private var cfAppliedVersion: Long = -1L
    private var cfMode: CrossfadeRampMode = CrossfadeRampMode.NONE
    private var cfTotalFrames: Long = 0L
    private var cfProcessedFrames: Long = 0L

    private var scratchBuffer: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)
    private var pendingSourceBuffer: ByteBuffer? = null
    private var pendingDelegateBuffer: ByteBuffer? = null

    override fun configure(config: AudioSink.AudioSinkConfig) {
        clearPendingBuffer()
        val format = config.format
        val prevRate = sampleRateHz
        val nextRate = format.sampleRate.takeIf { it > 0 } ?: 48_000
        sampleRateHz = nextRate
        channelCount = format.channelCount.takeIf { it > 0 } ?: 2
        pcmEncoding = format.pcmEncoding
        // Rescale active crossfade frame counters proportionally if sample rate changes mid-ramp.
        if (nextRate != prevRate &&
            cfTotalFrames > 0L &&
            (cfMode == CrossfadeRampMode.FADE_IN || cfMode == CrossfadeRampMode.FADE_OUT)
        ) {
            val progress = (cfProcessedFrames.toDouble() / cfTotalFrames.toDouble()).coerceIn(0.0, 1.0)
            val newTotal = ((cfTotalFrames.toDouble() * nextRate) / prevRate.coerceAtLeast(8_000)).toLong()
                .coerceAtLeast(1L)
            cfTotalFrames = newTotal
            cfProcessedFrames = (progress * newTotal).toLong().coerceIn(0L, newTotal)
        }
        appliedVersion = -1L
        wasBypassed = true
        hasProcessedAnyBuffer = false
        clearRampState()
        dspBank.resetState()
        super.configure(config)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        val pendingDelegate = pendingDelegateBuffer
        if (pendingDelegate != null && pendingSourceBuffer === buffer) {
            val handled = super.handleBuffer(pendingDelegate, presentationTimeUs, encodedAccessUnitCount)
            if (handled) {
                if (pendingDelegate !== buffer) {
                    buffer.position(buffer.limit())
                }
                clearPendingBuffer()
            }
            return handled
        }
        clearPendingBuffer()

        val snap = controller.snapshot
        val encodingSupported = isSupportedPcmEncoding(pcmEncoding)
        syncCrossfadeSpec()
        val cfActive = encodingSupported && !snap.bypassedByOriginalQuality && cfMode != CrossfadeRampMode.NONE
        val wantBypass = snap.bypassedByOriginalQuality ||
            snap.isEffectivelyFlat ||
            !encodingSupported

        if (wantBypass) {
            val needRampOut = encodingSupported &&
                hasProcessedAnyBuffer &&
                (!wasBypassed || (rampFramesRemaining > 0 && !rampingToBypass))
            if (needRampOut) {
                // Smoothly fade active DSP -> dry PCM over ~5 ms before entering bit-exact passthrough
                startRamp(toBypass = true)
                wasBypassed = true
                appliedVersion = snap.version
                logBypassTransition(snap)
            } else if (!wasBypassed || appliedVersion != snap.version) {
                wasBypassed = true
                appliedVersion = snap.version
                if (rampFramesRemaining == 0) {
                    dspBank.resetState()
                }
                logBypassTransition(snap)
            }

            // Once any fade-out ramp has finished and no crossfade gain is active, pass straight through bit-exact.
            if (rampFramesRemaining == 0 && !cfActive) {
                hasProcessedAnyBuffer = true
                val handled = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
                if (!handled) {
                    pendingSourceBuffer = buffer
                    pendingDelegateBuffer = buffer
                }
                return handled
            }
        } else {
            if (wasBypassed) {
                val shouldRampIn = hasProcessedAnyBuffer
                dspBank.configure(
                    sampleRateHz = sampleRateHz,
                    channelCount = channelCount,
                    config = snap.config,
                    resetStates = true,
                )
                if (shouldRampIn) {
                    startRamp(toBypass = false)
                } else {
                    clearRampState()
                }
                wasBypassed = false
                appliedVersion = snap.version
                logActiveTransition(snap)
            } else if (appliedVersion != snap.version) {
                dspBank.configure(
                    sampleRateHz = sampleRateHz,
                    channelCount = channelCount,
                    config = snap.config,
                    resetStates = false,
                )
                appliedVersion = snap.version
                logActiveTransition(snap)
            }
        }

        val remaining = buffer.remaining()
        if (remaining <= 0) {
            val handled = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (!handled) {
                pendingSourceBuffer = buffer
                pendingDelegateBuffer = buffer
            }
            return handled
        }

        val out = ensureScratchBuffer(remaining)
        processPcmBuffer(
            src = buffer,
            dst = out,
            encoding = pcmEncoding,
            channels = channelCount,
            applyCrossfade = cfActive,
        )
        if (wasBypassed && rampFramesRemaining == 0) {
            dspBank.resetState()
        }
        hasProcessedAnyBuffer = true
        out.flip()

        val handled = super.handleBuffer(out, presentationTimeUs, encodedAccessUnitCount)
        if (handled) {
            buffer.position(buffer.limit())
        } else {
            pendingSourceBuffer = buffer
            pendingDelegateBuffer = out
        }
        return handled
    }

    override fun handleDiscontinuity() {
        // Do NOT clear pending buffers (Media3 DefaultAudioSink retains inputBuffer) and do NOT reset
        // biquad z1/z2 states so gapless same-format track transitions stay phase-continuous under EQ.
        clearRampState()
        hasProcessedAnyBuffer = false
        super.handleDiscontinuity()
    }

    override fun flush() {
        clearPendingBuffer()
        clearRampState()
        hasProcessedAnyBuffer = false
        dspBank.resetState()
        // If user seeks manually mid-crossfade, flush runs on the playback thread ahead of Main's
        // onPositionDiscontinuity -> reset(), so snap FADE_IN back to unity immediately to avoid a muted dip.
        if (cfMode == CrossfadeRampMode.FADE_IN) {
            cfMode = CrossfadeRampMode.NONE
            cfTotalFrames = 0L
            cfProcessedFrames = 0L
        }
        super.flush()
    }

    override fun reset() {
        clearPendingBuffer()
        clearRampState()
        hasProcessedAnyBuffer = false
        dspBank.resetState()
        super.reset()
    }

    private fun startRamp(toBypass: Boolean) {
        val frames = (sampleRateHz / RAMP_DURATION_DIVISOR).coerceIn(MIN_RAMP_FRAMES, MAX_RAMP_FRAMES)
        rampFramesTotal = frames
        rampFramesRemaining = frames
        rampingToBypass = toBypass
    }

    private fun clearRampState() {
        rampFramesTotal = 0
        rampFramesRemaining = 0
        rampingToBypass = false
    }

    private fun logBypassTransition(snap: EqualizerSinkController.Snapshot) {
        try {
            val reason = when {
                snap.bypassedByOriginalQuality -> "usb_original_quality"
                !snap.config.enabled -> "disabled"
                else -> "flat"
            }
            Log.i(TAG, "EQ DSP bypassed ($reason) -> 100% bit-exact original PCM")
        } catch (_: RuntimeException) {
            // Unit test JVM without Android Log stub
        }
    }

    private fun logActiveTransition(snap: EqualizerSinkController.Snapshot) {
        try {
            Log.i(
                TAG,
                "EQ DSP active: mode=${snap.config.mode} preamp=${snap.config.activePreampDb}dB " +
                    "encoding=$pcmEncoding rate=${sampleRateHz}Hz ch=$channelCount",
            )
        } catch (_: RuntimeException) {
            // Unit test JVM without Android Log stub
        }
    }

    private fun clearPendingBuffer() {
        pendingSourceBuffer = null
        pendingDelegateBuffer = null
    }

    private fun ensureScratchBuffer(requiredBytes: Int): ByteBuffer {
        if (scratchBuffer.capacity() < requiredBytes) {
            scratchBuffer = ByteBuffer.allocateDirect(requiredBytes).order(ByteOrder.LITTLE_ENDIAN)
        }
        scratchBuffer.clear()
        return scratchBuffer
    }

    private fun isSupportedPcmEncoding(encoding: Int): Boolean = when (encoding) {
        C.ENCODING_PCM_16BIT,
        C.ENCODING_PCM_24BIT,
        C.ENCODING_PCM_32BIT,
        C.ENCODING_PCM_FLOAT,
        -> true

        else -> false
    }

    private fun processPcmBuffer(
        src: ByteBuffer,
        dst: ByteBuffer,
        encoding: Int,
        channels: Int,
        applyCrossfade: Boolean,
    ) {
        val leSrc = if (src.order() == ByteOrder.LITTLE_ENDIAN) {
            src
        } else {
            src.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        }
        if (channels == 2) {
            processStereoPcmBuffer(leSrc, dst, encoding, applyCrossfade)
            return
        }
        val start = leSrc.position()
        val limit = leSrc.limit()
        var pos = start
        var ch = 0
        var frameWetMix = currentFrameWetMix()
        var frameCfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0

        when (encoding) {
            C.ENCODING_PCM_FLOAT -> {
                while (pos + 4 <= limit) {
                    if (ch == 0) {
                        frameWetMix = currentFrameWetMix()
                        frameCfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    }
                    val dry = leSrc.getFloat(pos).toDouble()
                    val outSample = applyDspWithMix(dry, ch, frameWetMix) * frameCfGain
                    dst.putFloat(outSample.toFloat())
                    pos += 4
                    ch++
                    if (ch >= channels) {
                        ch = 0
                        advanceRampFrame()
                        if (applyCrossfade) advanceCrossfadeFrame()
                    }
                }
            }

            C.ENCODING_PCM_16BIT -> {
                while (pos + 2 <= limit) {
                    if (ch == 0) {
                        frameWetMix = currentFrameWetMix()
                        frameCfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    }
                    val raw = leSrc.getShort(pos).toInt()
                    val outShort = if (frameWetMix <= 0.0 && frameCfGain == 1.0) {
                        raw.toShort()
                    } else {
                        val dry = raw / INT16_SCALE
                        val outSample = applyDspWithMix(dry, ch, frameWetMix) * frameCfGain
                        (outSample * INT16_MAX).roundToInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    }
                    dst.putShort(outShort)
                    pos += 2
                    ch++
                    if (ch >= channels) {
                        ch = 0
                        advanceRampFrame()
                        if (applyCrossfade) advanceCrossfadeFrame()
                    }
                }
            }

            C.ENCODING_PCM_24BIT -> {
                while (pos + 3 <= limit) {
                    if (ch == 0) {
                        frameWetMix = currentFrameWetMix()
                        frameCfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    }
                    val b0 = leSrc.get(pos).toInt() and 0xFF
                    val b1 = leSrc.get(pos + 1).toInt() and 0xFF
                    val b2 = leSrc.get(pos + 2).toInt() // sign-extended MSB
                    if (frameWetMix <= 0.0 && frameCfGain == 1.0) {
                        dst.put(b0.toByte())
                        dst.put(b1.toByte())
                        dst.put(b2.toByte())
                    } else {
                        val raw = (b2 shl 16) or (b1 shl 8) or b0
                        val dry = raw / INT24_SCALE
                        val outSample = applyDspWithMix(dry, ch, frameWetMix) * frameCfGain
                        val outInt = (outSample * INT24_MAX).roundToInt().coerceIn(-8_388_608, 8_388_607)
                        dst.put((outInt and 0xFF).toByte())
                        dst.put(((outInt ushr 8) and 0xFF).toByte())
                        dst.put(((outInt ushr 16) and 0xFF).toByte())
                    }
                    pos += 3
                    ch++
                    if (ch >= channels) {
                        ch = 0
                        advanceRampFrame()
                        if (applyCrossfade) advanceCrossfadeFrame()
                    }
                }
            }

            C.ENCODING_PCM_32BIT -> {
                while (pos + 4 <= limit) {
                    if (ch == 0) {
                        frameWetMix = currentFrameWetMix()
                        frameCfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    }
                    val raw = leSrc.getInt(pos)
                    val outInt = if (frameWetMix <= 0.0 && frameCfGain == 1.0) {
                        raw
                    } else {
                        val dry = raw / INT32_SCALE
                        val outSample = applyDspWithMix(dry, ch, frameWetMix) * frameCfGain
                        (outSample * INT32_MAX).toLong()
                            .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                            .toInt()
                    }
                    dst.putInt(outInt)
                    pos += 4
                    ch++
                    if (ch >= channels) {
                        ch = 0
                        advanceRampFrame()
                        if (applyCrossfade) advanceCrossfadeFrame()
                    }
                }
            }
        }
        // Copy any trailing partial bytes unmodified if present
        while (pos < limit) {
            dst.put(leSrc.get(pos))
            pos++
        }
    }

    /**
     * Stereo fast-path supporting 64-bit biquads, unity-gain Mono downmix, L/R Balance, and
     * sample-accurate 64-bit crossfade gain ramps across 16/24/32-bit integer and 32-bit float PCM.
     */
    private fun processStereoPcmBuffer(leSrc: ByteBuffer, dst: ByteBuffer, encoding: Int, applyCrossfade: Boolean) {
        val limit = leSrc.limit()
        var pos = leSrc.position()
        val pair = stereoOut

        when (encoding) {
            C.ENCODING_PCM_FLOAT -> {
                while (pos + 8 <= limit) {
                    val wetMix = currentFrameWetMix()
                    val cfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    val dryL = leSrc.getFloat(pos).toDouble()
                    val dryR = leSrc.getFloat(pos + 4).toDouble()
                    val outL: Double
                    val outR: Double
                    if (wetMix <= 0.0) {
                        outL = dryL * cfGain
                        outR = dryR * cfGain
                    } else {
                        dspBank.processStereoFrame(dryL, dryR, pair)
                        val mixedL = if (wetMix >= 1.0) pair[0] else dryL + (pair[0] - dryL) * wetMix
                        val mixedR = if (wetMix >= 1.0) pair[1] else dryR + (pair[1] - dryR) * wetMix
                        outL = mixedL * cfGain
                        outR = mixedR * cfGain
                    }
                    dst.putFloat(outL.toFloat())
                    dst.putFloat(outR.toFloat())
                    pos += 8
                    advanceRampFrame()
                    if (applyCrossfade) advanceCrossfadeFrame()
                }
            }

            C.ENCODING_PCM_16BIT -> {
                while (pos + 4 <= limit) {
                    val wetMix = currentFrameWetMix()
                    val cfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    val rawL = leSrc.getShort(pos).toInt()
                    val rawR = leSrc.getShort(pos + 2).toInt()
                    if (wetMix <= 0.0 && cfGain == 1.0) {
                        dst.putShort(rawL.toShort())
                        dst.putShort(rawR.toShort())
                    } else {
                        val dryL = rawL / INT16_SCALE
                        val dryR = rawR / INT16_SCALE
                        val outL: Double
                        val outR: Double
                        if (wetMix <= 0.0) {
                            outL = dryL * cfGain
                            outR = dryR * cfGain
                        } else {
                            dspBank.processStereoFrame(dryL, dryR, pair)
                            val mixedL = if (wetMix >= 1.0) pair[0] else dryL + (pair[0] - dryL) * wetMix
                            val mixedR = if (wetMix >= 1.0) pair[1] else dryR + (pair[1] - dryR) * wetMix
                            outL = mixedL * cfGain
                            outR = mixedR * cfGain
                        }
                        dst.putShort(
                            (outL * INT16_MAX).roundToInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort(),
                        )
                        dst.putShort(
                            (outR * INT16_MAX).roundToInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort(),
                        )
                    }
                    pos += 4
                    advanceRampFrame()
                    if (applyCrossfade) advanceCrossfadeFrame()
                }
            }

            C.ENCODING_PCM_24BIT -> {
                while (pos + 6 <= limit) {
                    val wetMix = currentFrameWetMix()
                    val cfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    val l0 = leSrc.get(pos).toInt() and 0xFF
                    val l1 = leSrc.get(pos + 1).toInt() and 0xFF
                    val l2 = leSrc.get(pos + 2).toInt()
                    val r0 = leSrc.get(pos + 3).toInt() and 0xFF
                    val r1 = leSrc.get(pos + 4).toInt() and 0xFF
                    val r2 = leSrc.get(pos + 5).toInt()
                    if (wetMix <= 0.0 && cfGain == 1.0) {
                        dst.put(l0.toByte())
                        dst.put(l1.toByte())
                        dst.put(l2.toByte())
                        dst.put(r0.toByte())
                        dst.put(r1.toByte())
                        dst.put(r2.toByte())
                    } else {
                        val dryL = ((l2 shl 16) or (l1 shl 8) or l0) / INT24_SCALE
                        val dryR = ((r2 shl 16) or (r1 shl 8) or r0) / INT24_SCALE
                        val outL: Double
                        val outR: Double
                        if (wetMix <= 0.0) {
                            outL = dryL * cfGain
                            outR = dryR * cfGain
                        } else {
                            dspBank.processStereoFrame(dryL, dryR, pair)
                            val mixedL = if (wetMix >= 1.0) pair[0] else dryL + (pair[0] - dryL) * wetMix
                            val mixedR = if (wetMix >= 1.0) pair[1] else dryR + (pair[1] - dryR) * wetMix
                            outL = mixedL * cfGain
                            outR = mixedR * cfGain
                        }
                        val intL = (outL * INT24_MAX).roundToInt().coerceIn(-8_388_608, 8_388_607)
                        val intR = (outR * INT24_MAX).roundToInt().coerceIn(-8_388_608, 8_388_607)
                        dst.put((intL and 0xFF).toByte())
                        dst.put(((intL ushr 8) and 0xFF).toByte())
                        dst.put(((intL ushr 16) and 0xFF).toByte())
                        dst.put((intR and 0xFF).toByte())
                        dst.put(((intR ushr 8) and 0xFF).toByte())
                        dst.put(((intR ushr 16) and 0xFF).toByte())
                    }
                    pos += 6
                    advanceRampFrame()
                    if (applyCrossfade) advanceCrossfadeFrame()
                }
            }

            C.ENCODING_PCM_32BIT -> {
                while (pos + 8 <= limit) {
                    val wetMix = currentFrameWetMix()
                    val cfGain = if (applyCrossfade) currentCrossfadeGain() else 1.0
                    val rawL = leSrc.getInt(pos)
                    val rawR = leSrc.getInt(pos + 4)
                    if (wetMix <= 0.0 && cfGain == 1.0) {
                        dst.putInt(rawL)
                        dst.putInt(rawR)
                    } else {
                        val dryL = rawL / INT32_SCALE
                        val dryR = rawR / INT32_SCALE
                        val outL: Double
                        val outR: Double
                        if (wetMix <= 0.0) {
                            outL = dryL * cfGain
                            outR = dryR * cfGain
                        } else {
                            dspBank.processStereoFrame(dryL, dryR, pair)
                            val mixedL = if (wetMix >= 1.0) pair[0] else dryL + (pair[0] - dryL) * wetMix
                            val mixedR = if (wetMix >= 1.0) pair[1] else dryR + (pair[1] - dryR) * wetMix
                            outL = mixedL * cfGain
                            outR = mixedR * cfGain
                        }
                        dst.putInt(
                            (outL * INT32_MAX).toLong()
                                .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                                .toInt(),
                        )
                        dst.putInt(
                            (outR * INT32_MAX).toLong()
                                .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                                .toInt(),
                        )
                    }
                    pos += 8
                    advanceRampFrame()
                    if (applyCrossfade) advanceCrossfadeFrame()
                }
            }
        }
        while (pos < limit) {
            dst.put(leSrc.get(pos))
            pos++
        }
    }

    private fun syncCrossfadeSpec() {
        val cfCtrl = crossfadeRampController ?: return
        val spec = cfCtrl.spec
        if (spec.version == cfAppliedVersion) return
        cfAppliedVersion = spec.version
        cfMode = spec.mode
        cfProcessedFrames = 0L
        cfTotalFrames = if (spec.mode == CrossfadeRampMode.FADE_IN || spec.mode == CrossfadeRampMode.FADE_OUT) {
            ((spec.durationMs * sampleRateHz.coerceAtLeast(8_000).toLong()) / 1_000L).coerceAtLeast(1L)
        } else {
            0L
        }
    }

    private fun currentCrossfadeGain(): Double = when (cfMode) {
        CrossfadeRampMode.NONE -> 1.0
        CrossfadeRampMode.HOLD_SILENCE -> 0.0
        CrossfadeRampMode.FADE_IN -> {
            val total = cfTotalFrames.coerceAtLeast(1L)
            CrossfadeEngine.fadeInGain(cfProcessedFrames.toDouble() / total.toDouble())
        }

        CrossfadeRampMode.FADE_OUT -> {
            val total = cfTotalFrames.coerceAtLeast(1L)
            CrossfadeEngine.fadeOutGain(cfProcessedFrames.toDouble() / total.toDouble())
        }
    }

    private fun advanceCrossfadeFrame() {
        when (cfMode) {
            CrossfadeRampMode.FADE_IN -> {
                cfProcessedFrames++
                if (cfProcessedFrames >= cfTotalFrames) {
                    cfMode = CrossfadeRampMode.NONE
                }
            }

            CrossfadeRampMode.FADE_OUT -> {
                cfProcessedFrames++
                if (cfProcessedFrames >= cfTotalFrames) {
                    cfMode = CrossfadeRampMode.HOLD_SILENCE
                }
            }

            else -> Unit
        }
    }

    private fun currentFrameWetMix(): Double {
        val rem = rampFramesRemaining
        if (rem <= 0) return if (wasBypassed) 0.0 else 1.0
        val total = rampFramesTotal.coerceAtLeast(1)
        val progress = (total - rem + 1).toDouble() / total.toDouble()
        return if (rampingToBypass) (1.0 - progress) else progress
    }

    private fun advanceRampFrame() {
        if (rampFramesRemaining > 0) {
            rampFramesRemaining--
        }
    }

    private fun applyDspWithMix(dry: Double, channel: Int, wetMix: Double): Double {
        if (wetMix <= 0.0) return dry
        val wet = dspBank.processSample(dry, channel)
        return if (wetMix >= 1.0) wet else dry + (wet - dry) * wetMix
    }

    companion object {
        private const val TAG = "EqualizerAudioSink"
        private const val RAMP_DURATION_DIVISOR = 200 // ~5 ms crossfade at any sample rate
        private const val MIN_RAMP_FRAMES = 64
        private const val MAX_RAMP_FRAMES = 512
        private const val INT16_SCALE = 32_768.0
        private const val INT16_MAX = 32_767.0
        private const val INT24_SCALE = 8_388_608.0
        private const val INT24_MAX = 8_388_607.0
        private const val INT32_SCALE = 2_147_483_648.0
        private const val INT32_MAX = 2_147_483_647.0
    }
}
