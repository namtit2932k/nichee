package com.namnh.nichee.playback

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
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
    )

    private val snapshotRef = AtomicReference(Snapshot())

    val snapshot: Snapshot
        get() = snapshotRef.get()

    fun update(config: EqualizerConfig, bypassedByOriginalQuality: Boolean) {
        snapshotRef.updateAndGet { prev ->
            if (prev.config == config && prev.bypassedByOriginalQuality == bypassedByOriginalQuality) {
                prev
            } else {
                Snapshot(
                    config = config,
                    bypassedByOriginalQuality = bypassedByOriginalQuality,
                    version = prev.version + 1L,
                    isEffectivelyFlat = config.isEffectivelyFlat(),
                )
            }
        }
    }

    fun updateConfig(config: EqualizerConfig) {
        snapshotRef.updateAndGet { prev ->
            if (prev.config == config) {
                prev
            } else {
                Snapshot(
                    config = config,
                    bypassedByOriginalQuality = prev.bypassedByOriginalQuality,
                    version = prev.version + 1L,
                    isEffectivelyFlat = config.isEffectivelyFlat(),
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
                )
            }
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
) : ForwardingAudioSink(delegate) {

    private val dspBank = EqualizerDspBank()
    private var sampleRateHz: Int = 48_000
    private var channelCount: Int = 2
    private var pcmEncoding: Int = C.ENCODING_INVALID
    private var appliedVersion: Long = -1L
    private var wasBypassed: Boolean = true

    private var scratchBuffer: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)
    private var pendingSourceBuffer: ByteBuffer? = null
    private var pendingDelegateBuffer: ByteBuffer? = null

    override fun configure(config: AudioSink.AudioSinkConfig) {
        clearPendingBuffer()
        val format = config.format
        sampleRateHz = format.sampleRate.takeIf { it > 0 } ?: 48_000
        channelCount = format.channelCount.takeIf { it > 0 } ?: 2
        pcmEncoding = format.pcmEncoding
        appliedVersion = -1L
        wasBypassed = true
        dspBank.resetState()
        super.configure(config)
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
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
        if (snap.bypassedByOriginalQuality ||
            snap.isEffectivelyFlat ||
            !isSupportedPcmEncoding(pcmEncoding)
        ) {
            if (!wasBypassed || appliedVersion != snap.version) {
                wasBypassed = true
                appliedVersion = snap.version
                dspBank.resetState()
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
            val handled = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (!handled) {
                pendingSourceBuffer = buffer
                pendingDelegateBuffer = buffer
            }
            return handled
        }

        if (wasBypassed || appliedVersion != snap.version) {
            dspBank.configure(
                sampleRateHz = sampleRateHz,
                channelCount = channelCount,
                config = snap.config,
                resetStates = wasBypassed,
            )
            wasBypassed = false
            appliedVersion = snap.version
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
        )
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
        // Do NOT clear pending buffers: Media3 DefaultAudioSink.handleDiscontinuity() retains inputBuffer.
        dspBank.resetState()
        super.handleDiscontinuity()
    }

    override fun flush() {
        clearPendingBuffer()
        dspBank.resetState()
        super.flush()
    }

    override fun reset() {
        clearPendingBuffer()
        dspBank.resetState()
        super.reset()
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
    ) {
        val leSrc = if (src.order() == ByteOrder.LITTLE_ENDIAN) {
            src
        } else {
            src.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        }
        val start = leSrc.position()
        val limit = leSrc.limit()
        var pos = start
        var ch = 0

        when (encoding) {
            C.ENCODING_PCM_FLOAT -> {
                while (pos + 4 <= limit) {
                    val sample = leSrc.getFloat(pos).toDouble()
                    val filtered = dspBank.processSample(sample, ch)
                    dst.putFloat(filtered.toFloat())
                    pos += 4
                    ch++
                    if (ch >= channels) ch = 0
                }
            }

            C.ENCODING_PCM_16BIT -> {
                while (pos + 2 <= limit) {
                    val raw = leSrc.getShort(pos).toInt()
                    val normalized = raw / INT16_SCALE
                    val filtered = dspBank.processSample(normalized, ch)
                    val outInt = (filtered * INT16_MAX).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    dst.putShort(outInt.toShort())
                    pos += 2
                    ch++
                    if (ch >= channels) ch = 0
                }
            }

            C.ENCODING_PCM_24BIT -> {
                while (pos + 3 <= limit) {
                    val b0 = leSrc.get(pos).toInt() and 0xFF
                    val b1 = leSrc.get(pos + 1).toInt() and 0xFF
                    val b2 = leSrc.get(pos + 2).toInt() // sign-extended MSB
                    val raw = (b2 shl 16) or (b1 shl 8) or b0
                    val normalized = raw / INT24_SCALE
                    val filtered = dspBank.processSample(normalized, ch)
                    val outInt = (filtered * INT24_MAX).roundToInt().coerceIn(-8_388_608, 8_388_607)
                    dst.put((outInt and 0xFF).toByte())
                    dst.put(((outInt ushr 8) and 0xFF).toByte())
                    dst.put(((outInt ushr 16) and 0xFF).toByte())
                    pos += 3
                    ch++
                    if (ch >= channels) ch = 0
                }
            }

            C.ENCODING_PCM_32BIT -> {
                while (pos + 4 <= limit) {
                    val raw = leSrc.getInt(pos)
                    val normalized = raw / INT32_SCALE
                    val filtered = dspBank.processSample(normalized, ch)
                    val outInt = (filtered * INT32_MAX).toLong()
                        .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                        .toInt()
                    dst.putInt(outInt)
                    pos += 4
                    ch++
                    if (ch >= channels) ch = 0
                }
            }
        }
        // Copy any trailing partial bytes unmodified if present
        while (pos < limit) {
            dst.put(leSrc.get(pos))
            pos++
        }
    }

    companion object {
        private const val TAG = "EqualizerAudioSink"
        private const val INT16_SCALE = 32_768.0
        private const val INT16_MAX = 32_767.0
        private const val INT24_SCALE = 8_388_608.0
        private const val INT24_MAX = 8_388_607.0
        private const val INT32_SCALE = 2_147_483_648.0
        private const val INT32_MAX = 2_147_483_647.0
    }
}
