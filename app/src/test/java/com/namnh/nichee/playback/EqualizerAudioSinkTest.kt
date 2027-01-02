package com.namnh.nichee.playback

import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import com.namnh.nichee.domain.AutoEqParser
import com.namnh.nichee.domain.EqualizerConfig
import com.namnh.nichee.domain.EqualizerDefaults
import com.namnh.nichee.domain.EqualizerMode
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end PCM verification of [EqualizerAudioSink]:
 * feeds real stereo sine waves in 16-bit, 24-bit packed, 32-bit int, and 32-bit float PCM
 * through the actual ForwardingAudioSink and measures exact RMS gain in dB + bit-exact bypass.
 */
@OptIn(UnstableApi::class)
class EqualizerAudioSinkTest {

    @Test
    fun `disabled EQ and USB bit-perfect bypass are 100 percent bit-exact`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 96_000)

        val input = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 96_000, frames = 2048, amplitude = 0.25)
        val expectedBytes = input.toByteArrayCopy()

        // Case 1: EQ disabled
        controller.update(
            config = EqualizerConfig(enabled = false, preampDb = 6f, bandGainsDb = List(10) { 8f }),
            bypassedByOriginalQuality = false,
        )
        assertTrue(eqSink.handleBuffer(input.duplicate(), 0L, 1))
        assertArrayEquals(expectedBytes, fakeSink.lastWrittenBytes)

        // Case 2: EQ enabled with extreme boost, but USB DAC bit-perfect bypass is active
        controller.update(
            config = EqualizerConfig(enabled = true, preampDb = 6f, bandGainsDb = List(10) { 10f }),
            bypassedByOriginalQuality = true,
        )
        assertTrue(eqSink.handleBuffer(input.duplicate(), 0L, 1))
        assertArrayEquals(expectedBytes, fakeSink.lastWrittenBytes)
    }

    @Test
    fun `preamp and band boosts measure exact dB across 16-bit, 24-bit, 32-bit, and float PCM`() {
        val encodings = listOf(
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT,
        )
        val sampleRate = 48_000
        val frames = 12_000 // 250ms so 62 Hz steady-state settles cleanly

        for (encoding in encodings) {
            val fakeSink = RecordingAudioSink()
            val controller = EqualizerSinkController()
            val eqSink = EqualizerAudioSink(fakeSink, controller)
            configureSink(eqSink, encoding, sampleRate)

            // 1. Test +9 dB boost at 62 Hz (band index 1) on a 62 Hz sine wave
            val boostBands = EqualizerDefaults.FLAT_BANDS.toMutableList().apply { this[1] = 9.0f }
            controller.update(
                config = EqualizerConfig(enabled = true, preampDb = 0f, bandGainsDb = boostBands),
                bypassedByOriginalQuality = false,
            )
            val src62 =
                encodeStereoSine(encoding, freqHz = 62.0, sampleRate = sampleRate, frames = frames, amplitude = 0.15)
            val inRms = measureStereoRms(src62.duplicate(), encoding, skipFrames = 4000)
            assertTrue(eqSink.handleBuffer(src62, 0L, 1))
            val outRms = measureStereoRms(
                ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
                encoding,
                skipFrames = 4000,
            )
            val measuredDb = 20.0 * log10(outRms / inRms)
            assertEquals("Encoding=$encoding 62Hz +9dB boost mismatch", 9.0, measuredDb, 0.45)

            // 2. Test -8 dB cut at 4 kHz (band index 7) on a 4 kHz sine wave
            eqSink.flush()
            val cutBands = EqualizerDefaults.FLAT_BANDS.toMutableList().apply { this[7] = -8.0f }
            controller.update(
                config = EqualizerConfig(enabled = true, preampDb = 0f, bandGainsDb = cutBands),
                bypassedByOriginalQuality = false,
            )
            val src4k =
                encodeStereoSine(encoding, freqHz = 4_000.0, sampleRate = sampleRate, frames = frames, amplitude = 0.30)
            val inRms4k = measureStereoRms(src4k.duplicate(), encoding, skipFrames = 4000)
            assertTrue(eqSink.handleBuffer(src4k, 0L, 1))
            val outRms4k = measureStereoRms(
                ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
                encoding,
                skipFrames = 4000,
            )
            val measuredCutDb = 20.0 * log10(outRms4k / inRms4k)
            assertEquals("Encoding=$encoding 4kHz -8dB cut mismatch", -8.0, measuredCutDb, 0.45)

            // 3. Test -6 dB Preamp with flat bands
            eqSink.flush()
            controller.update(
                config = EqualizerConfig(enabled = true, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
                bypassedByOriginalQuality = false,
            )
            val src1k =
                encodeStereoSine(encoding, freqHz = 1_000.0, sampleRate = sampleRate, frames = frames, amplitude = 0.30)
            val inRms1k = measureStereoRms(src1k.duplicate(), encoding, skipFrames = 1000)
            assertTrue(eqSink.handleBuffer(src1k, 0L, 1))
            val outRms1k = measureStereoRms(
                ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
                encoding,
                skipFrames = 1000,
            )
            val measuredPreampDb = 20.0 * log10(outRms1k / inRms1k)
            assertEquals("Encoding=$encoding -6dB preamp mismatch", -6.0, measuredPreampDb, 0.15)
        }
    }

    @Test
    fun `downstream backpressure retry never double-filters the same audio buffer`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        controller.update(
            config = EqualizerConfig(enabled = true, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        val src = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 4096, amplitude = 0.4)
        val inRms = measureStereoRms(src.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 500)

        // Simulate AudioTrack full on first call, then ready on second call with exact same buffer
        fakeSink.rejectNextWrite = true
        assertFalse(eqSink.handleBuffer(src, 0L, 1))
        fakeSink.rejectNextWrite = false
        assertTrue(eqSink.handleBuffer(src, 0L, 1))

        val outRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 500,
        )
        // Must be -6 dB (NOT -12 dB from double filtering!)
        assertEquals(-6.0, 20.0 * log10(outRms / inRms), 0.15)
    }

    @Test
    fun `imported AutoEQ parametric profile produces exact expected gain on 96 kHz Hi-Res float audio`() {
        val autoEqText = """
            Preamp: -4.0 dB
            Filter 1: ON PK Fc 1000 Hz Gain +7.0 dB Q 1.41
        """.trimIndent()
        val parsed = AutoEqParser.parse(autoEqText, "Studio Test.txt")!!

        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 96_000)

        controller.update(
            config = EqualizerConfig(
                enabled = true,
                mode = EqualizerMode.PARAMETRIC,
                parametricProfileName = parsed.name,
                parametricPreampDb = parsed.preampDb,
                parametricBands = parsed.bands,
            ),
            bypassedByOriginalQuality = false,
        )

        val src = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 96_000, frames = 16_000, amplitude = 0.2)
        val inRms = measureStereoRms(src.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 4000)
        assertTrue(eqSink.handleBuffer(src, 0L, 1))
        val outRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 4000,
        )
        // Net gain at 1 kHz = -4.0 dB preamp + 7.0 dB peaking = +3.0 dB
        assertEquals(3.0, 20.0 * log10(outRms / inRms), 0.25)
    }

    @Test
    fun `live toggle ON to OFF to ON switches cleanly to bit-exact original PCM and back`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        val src = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 4096, amplitude = 0.35)
        val originalBytes = src.toByteArrayCopy()
        val inRms = measureStereoRms(src.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 500)

        // 1. Toggle ON (-12 dB preamp) -> output is genuinely attenuated by -12 dB
        val heavyConfig = EqualizerConfig(
            enabled = true,
            preampDb = -12.0f,
            bandGainsDb = EqualizerDefaults.FLAT_BANDS,
        )
        controller.updateConfig(heavyConfig)
        assertTrue(eqSink.handleBuffer(src.duplicate(), 0L, 1))
        val onRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 500,
        )
        assertEquals(-12.0, 20.0 * log10(onRms / inRms), 0.15)

        // 2. Toggle OFF mid-stream -> first buffer completes short ~5ms fade-out ramp,
        //    then subsequent buffers are 100% bit-exact untouched original PCM
        controller.updateConfig(heavyConfig.copy(enabled = false))
        assertTrue(eqSink.handleBuffer(src.duplicate(), 100_000L, 1))
        assertTrue(eqSink.handleBuffer(src.duplicate(), 185_000L, 1))
        assertArrayEquals(originalBytes, fakeSink.lastWrittenBytes)

        // 3. Toggle back ON mid-stream -> cleanly resumes -12 dB attenuation with reset filter state
        controller.updateConfig(heavyConfig.copy(enabled = true))
        assertTrue(eqSink.handleBuffer(src.duplicate(), 200_000L, 1))
        val onAgainRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 500,
        )
        assertEquals(-12.0, 20.0 * log10(onAgainRms / inRms), 0.15)
    }

    @Test
    fun `updateConfigIfUninitialized still loads saved EQ after USB DAC original-quality bypass runs first`() {
        val controller = EqualizerSinkController()
        // USB DAC bit-perfect bypass fires first on cold start (bumping version from 0 -> 1)
        controller.updateOriginalQualityBypass(true)
        assertEquals(1L, controller.snapshot.version)
        assertFalse(controller.snapshot.configInitialized)

        val savedEq = EqualizerConfig(enabled = true, preampDb = -4.5f, bandGainsDb = EqualizerDefaults.FLAT_BANDS)
        controller.updateConfigIfUninitialized(savedEq)
        assertEquals(savedEq, controller.snapshot.config)
        assertTrue(controller.snapshot.configInitialized)
        assertTrue(controller.snapshot.bypassedByOriginalQuality)

        // Subsequent late call must NOT overwrite an already-initialized live UI config
        val liveUiEq = EqualizerConfig(enabled = true, preampDb = 2.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS)
        controller.updateConfig(liveUiEq)
        controller.updateConfigIfUninitialized(savedEq)
        assertEquals(liveUiEq, controller.snapshot.config)
    }

    @Test
    fun `audio-thread crossfade ramp scales per-sample with EQ off and bypasses on USB DAC`() {
        val fakeSink = RecordingAudioSink()
        val eqController = EqualizerSinkController()
        val cfController = CrossfadeRampController()
        val eqSink = EqualizerAudioSink(fakeSink, eqController, cfController)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        // EQ is OFF, but crossfade fade-out is armed for 100 ms (4800 frames)
        val src = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 4_800, amplitude = 0.5)
        val originalBytes = src.toByteArrayCopy()
        cfController.startFadeOut(durationMs = 100L)
        assertTrue(eqSink.handleBuffer(src.duplicate(), 0L, 1))

        val fadedBuf = ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN)
        val firstQuarterRms = measureStereoRms(fadedBuf.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 0)
        assertTrue("Faded buffer should be quieter than full-scale sine", firstQuarterRms < 0.32)

        // After 100ms fade-out completes, sink holds pure 0.0 digital silence on subsequent buffers
        assertTrue(eqSink.handleBuffer(src.duplicate(), 100_000L, 1))
        val tailRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 0,
        )
        assertEquals(0.0, tailRms, 0.0001)

        // When USB DAC original quality bypass engages, crossfade ramp is bypassed 100% bit-exact
        eqController.updateOriginalQualityBypass(true)
        assertTrue(eqSink.handleBuffer(src.duplicate(), 200_000L, 1))
        assertArrayEquals(originalBytes, fakeSink.lastWrittenBytes)
    }

    @Test
    fun `bypass partial write retry succeeds when EQ is enabled mid-retry and applies EQ on next buffer`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        controller.update(
            config = EqualizerConfig(enabled = false, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        val firstBuf = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 2048, amplitude = 0.4)
        val firstExpected = firstBuf.toByteArrayCopy()

        // Partial write during bypass: DefaultAudioSink retains firstBuf as its pending inputBuffer
        fakeSink.maxBytesPerWrite = firstExpected.size / 2
        assertFalse(eqSink.handleBuffer(firstBuf, 0L, 1))

        // User enables EQ before the next retry of firstBuf
        controller.update(
            config = EqualizerConfig(enabled = true, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        fakeSink.maxBytesPerWrite = Int.MAX_VALUE
        assertTrue(eqSink.handleBuffer(firstBuf, 0L, 1))
        assertArrayEquals(firstExpected, fakeSink.lastWrittenBytes)

        // Next fresh buffer must now receive the new -6 dB EQ setting
        val secondBuf = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 2048, amplitude = 0.4)
        val inRms = measureStereoRms(secondBuf.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 300)
        assertTrue(eqSink.handleBuffer(secondBuf, 50_000L, 1))
        val outRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 300,
        )
        assertEquals(-6.0, 20.0 * log10(outRms / inRms), 0.15)
    }

    @Test
    fun `bypass partial write retry succeeds when original quality bypass turns off mid-retry`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        controller.update(
            config = EqualizerConfig(enabled = true, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = true,
        )
        val src = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 1024, amplitude = 0.4)
        val expected = src.toByteArrayCopy()

        fakeSink.rejectNextWrite = true
        assertFalse(eqSink.handleBuffer(src, 0L, 1))

        // Original quality bypass turns off while src is still pending in delegate sink
        controller.updateOriginalQualityBypass(false)
        fakeSink.rejectNextWrite = false
        assertTrue(eqSink.handleBuffer(src, 0L, 1))
        assertArrayEquals(expected, fakeSink.lastWrittenBytes)
    }

    @Test
    fun `EQ active partial write finishes draining cleanly without double filtering when EQ turns off mid-retry`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        controller.update(
            config = EqualizerConfig(enabled = true, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        val src = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 2048, amplitude = 0.4)
        val inRms = measureStereoRms(src.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 300)

        // Delegate accepts half of processed scratchBuffer, retains scratchBuffer as pending
        fakeSink.maxBytesPerWrite = src.remaining() / 2
        assertFalse(eqSink.handleBuffer(src, 0L, 1))

        // User disables EQ before retry
        controller.update(
            config = EqualizerConfig(enabled = false, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        fakeSink.maxBytesPerWrite = Int.MAX_VALUE
        assertTrue(eqSink.handleBuffer(src, 0L, 1))

        val outRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 300,
        )
        assertEquals(-6.0, 20.0 * log10(outRms / inRms), 0.15)
    }

    @Test
    fun `discontinuity between partial write retries preserves pending delegate buffer identity`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        // Case A: EQ active partial write -> handleDiscontinuity -> retry
        controller.update(
            config = EqualizerConfig(enabled = true, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        val srcActive = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 1024, amplitude = 0.4)
        val inRms = measureStereoRms(srcActive.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 200)
        fakeSink.maxBytesPerWrite = srcActive.remaining() / 2
        assertFalse(eqSink.handleBuffer(srcActive, 0L, 1))
        eqSink.handleDiscontinuity()
        fakeSink.maxBytesPerWrite = Int.MAX_VALUE
        assertTrue(eqSink.handleBuffer(srcActive, 0L, 1))
        val outRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 200,
        )
        assertEquals(-6.0, 20.0 * log10(outRms / inRms), 0.15)

        // Case B: Bypass partial write -> handleDiscontinuity -> EQ enabled -> retry
        controller.update(
            config = EqualizerConfig(enabled = false, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        val srcBypass = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 1024, amplitude = 0.4)
        val expectedBypass = srcBypass.toByteArrayCopy()
        fakeSink.maxBytesPerWrite = expectedBypass.size / 2
        assertFalse(eqSink.handleBuffer(srcBypass, 50_000L, 1))
        eqSink.handleDiscontinuity()
        controller.update(
            config = EqualizerConfig(enabled = true, preampDb = -6.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
            bypassedByOriginalQuality = false,
        )
        fakeSink.maxBytesPerWrite = Int.MAX_VALUE
        assertTrue(eqSink.handleBuffer(srcBypass, 50_000L, 1))
        assertArrayEquals(expectedBypass, fakeSink.lastWrittenBytes)
    }

    @Test
    fun `toggling EQ off and on or pulling last band to 0 dB has no boundary click even near full scale`() {
        val sampleRate = 48_000
        val freqHz = 100.0
        val framesPerBuf = 1020 // Lands near a sine peak (1020/480 = 2.125 cycles -> sin(2.125*2pi) = +0.707)

        // Scenario 1: Toggle EQ OFF (-9 dB preamp -> bypass) & back ON at normal level
        run {
            val fakeSink = RecordingAudioSink()
            val controller = EqualizerSinkController()
            val eqSink = EqualizerAudioSink(fakeSink, controller)
            configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate)

            val cfg = EqualizerConfig(enabled = true, preampDb = -9.0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS)
            controller.update(cfg, bypassedByOriginalQuality = false)

            val b0 = encodeStereoSinePhase(freqHz, sampleRate, startFrame = 0, frames = framesPerBuf, amplitude = 0.65)
            assertTrue(eqSink.handleBuffer(b0, 0L, 1))
            val last0 = lastLeftFloat(fakeSink.lastWrittenBytes)

            // Disable EQ mid-stream -> smooth ramp to dry, then subsequent buffer is 100% bit-exact
            controller.update(cfg.copy(enabled = false), bypassedByOriginalQuality = false)
            val b1 = encodeStereoSinePhase(
                freqHz,
                sampleRate,
                startFrame = framesPerBuf,
                frames = framesPerBuf,
                amplitude = 0.65,
            )
            assertTrue(eqSink.handleBuffer(b1, 21_250L, 1))
            val jumpOff = maxBoundaryJumpLeft(last0, fakeSink.lastWrittenBytes)
            assertTrue(
                "Click on EQ OFF transition: boundary jump=$jumpOff exceeds 0.03",
                jumpOff <= 0.03,
            )

            // After ramp finishes, next buffer must be 100% bit-exact passthrough
            val b2 = encodeStereoSinePhase(
                freqHz,
                sampleRate,
                startFrame = framesPerBuf * 2,
                frames = framesPerBuf,
                amplitude = 0.65,
            )
            val b2Expected = b2.toByteArrayCopy()
            assertTrue(eqSink.handleBuffer(b2, 42_500L, 1))
            assertArrayEquals(b2Expected, fakeSink.lastWrittenBytes)
            val last2 = lastLeftFloat(fakeSink.lastWrittenBytes)

            // Re-enable EQ mid-stream -> smooth ramp back into wet
            controller.update(cfg.copy(enabled = true), bypassedByOriginalQuality = false)
            val b3 = encodeStereoSinePhase(
                freqHz,
                sampleRate,
                startFrame = framesPerBuf * 3,
                frames = framesPerBuf,
                amplitude = 0.65,
            )
            assertTrue(eqSink.handleBuffer(b3, 63_750L, 1))
            val jumpOn = maxBoundaryJumpLeft(last2, fakeSink.lastWrittenBytes)
            assertTrue(
                "Click on EQ ON transition: boundary jump=$jumpOn exceeds 0.03",
                jumpOn <= 0.03,
            )
        }

        // Scenario 2: Near-full-scale (0.998) where soft-knee limiter runs when DSP is active,
        // pulling the last band from +1.5 dB to 0.0 dB (entering isEffectivelyFlat bypass) & back up
        run {
            val fakeSink = RecordingAudioSink()
            val controller = EqualizerSinkController()
            val eqSink = EqualizerAudioSink(fakeSink, controller)
            configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate)

            val oneBandBoost = EqualizerDefaults.FLAT_BANDS.toMutableList().apply { this[1] = 1.5f }
            controller.update(
                EqualizerConfig(enabled = true, preampDb = 0f, bandGainsDb = oneBandBoost),
                bypassedByOriginalQuality = false,
            )

            // 120 frames = 0.25 cycle of 100 Hz -> ends right at +0.998 peak!
            val peakFrames = 1_080 // 2.25 cycles -> sin = +1.0
            val b0 = encodeStereoSinePhase(freqHz, sampleRate, startFrame = 0, frames = peakFrames, amplitude = 0.998)
            assertTrue(eqSink.handleBuffer(b0, 0L, 1))
            val last0 = lastLeftFloat(fakeSink.lastWrittenBytes)

            // Pull last band to 0 dB -> enters isEffectivelyFlat passthrough
            controller.update(
                EqualizerConfig(enabled = true, preampDb = 0f, bandGainsDb = EqualizerDefaults.FLAT_BANDS),
                bypassedByOriginalQuality = false,
            )
            val b1 = encodeStereoSinePhase(
                freqHz,
                sampleRate,
                startFrame = peakFrames,
                frames = peakFrames,
                amplitude = 0.998,
            )
            assertTrue(eqSink.handleBuffer(b1, 22_500L, 1))
            val jumpToFlat = maxBoundaryJumpLeft(last0, fakeSink.lastWrittenBytes)
            assertTrue(
                "Click when last band pulled to 0 dB near full scale: jump=$jumpToFlat exceeds 0.03",
                jumpToFlat <= 0.03,
            )

            // Next buffer after ramp completes must be 100% bit-exact passthrough
            val b2 = encodeStereoSinePhase(
                freqHz,
                sampleRate,
                startFrame = peakFrames * 2,
                frames = peakFrames,
                amplitude = 0.998,
            )
            val b2Expected = b2.toByteArrayCopy()
            assertTrue(eqSink.handleBuffer(b2, 45_000L, 1))
            assertArrayEquals(b2Expected, fakeSink.lastWrittenBytes)
        }
    }

    @Test
    fun `gapless handleDiscontinuity preserves EQ filter state without boundary click`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        val sampleRate = 48_000
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = sampleRate)

        controller.updateConfig(
            EqualizerConfig(
                enabled = true,
                preampDb = -3.0f,
                bandGainsDb = listOf(6.0f, 4.0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            ),
        )

        val freqHz = 220.0
        val frames = 1024
        val b0 = encodeStereoSinePhase(freqHz, sampleRate, startFrame = 0, frames = frames, amplitude = 0.5)
        assertTrue(eqSink.handleBuffer(b0, 0L, 1))
        val lastBeforeGapless = lastLeftFloat(fakeSink.lastWrittenBytes)

        // Simulate ExoPlayer gapless transition between two same-format FLAC tracks
        eqSink.handleDiscontinuity()

        val b1 = encodeStereoSinePhase(freqHz, sampleRate, startFrame = frames, frames = frames, amplitude = 0.5)
        assertTrue(eqSink.handleBuffer(b1, 21_333L, 1))
        val jump = maxBoundaryJumpLeft(lastBeforeGapless, fakeSink.lastWrittenBytes)
        assertTrue("Gapless handleDiscontinuity caused EQ click: jump=$jump exceeds 0.04", jump <= 0.04)
    }

    @Test
    fun `live preamp jump while EQ is active ramps smoothly without step click`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val eqSink = EqualizerAudioSink(fakeSink, controller)
        val sampleRate = 48_000
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = sampleRate)

        val bandBoost = listOf(0f, 0f, 0f, 0f, 0f, 3.0f, 0f, 0f, 0f, 0f)
        controller.updateConfig(EqualizerConfig(enabled = true, preampDb = 0.0f, bandGainsDb = bandBoost))

        val freqHz = 220.0
        val frames = 2048
        val b0 = encodeStereoSinePhase(freqHz, sampleRate, startFrame = 0, frames = frames, amplitude = 0.6)
        assertTrue(eqSink.handleBuffer(b0, 0L, 1))
        val lastBeforeSwitch = lastLeftFloat(fakeSink.lastWrittenBytes)

        // Abrupt preset/preamp change from 0 dB to -12 dB while audio is near peak
        controller.updateConfig(EqualizerConfig(enabled = true, preampDb = -12.0f, bandGainsDb = bandBoost))
        val b1 = encodeStereoSinePhase(freqHz, sampleRate, startFrame = frames, frames = frames, amplitude = 0.6)
        val inRms = measureStereoRms(b1.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 600)
        assertTrue(eqSink.handleBuffer(b1, 42_666L, 1))

        val jump = maxBoundaryJumpLeft(lastBeforeSwitch, fakeSink.lastWrittenBytes)
        assertTrue("Live preamp switch caused step click: jump=$jump exceeds 0.04", jump <= 0.04)

        val outRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 600,
        )
        // Steady-state after 5ms ramp should reflect the -12 dB preamp (~0 dB band gain at 220 Hz)
        assertEquals(-12.0, 20.0 * log10(outRms / inRms), 0.35)
    }

    @Test
    fun `LR balance and mono downmix work with EQ off and bypass bit-exact on USB DAC original quality`() {
        val sampleRate = 48_000
        val frames = 2048

        // Build stereo float buffer with 1 kHz sine ONLY in Left channel (Right = 0.0)
        fun buildLeftOnlyStereo(): ByteBuffer {
            val buf = ByteBuffer.allocateDirect(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val s = (0.4 * sin(2.0 * PI * 1_000.0 * i / sampleRate.toDouble())).toFloat()
                buf.putFloat(s)
                buf.putFloat(0f)
            }
            buf.flip()
            return buf
        }

        fun channelRms(bytes: ByteArray, channel: Int): Double {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var sumSq = 0.0
            val skip = 256
            var count = 0
            for (f in skip until frames) {
                val v = bb.getFloat(f * 8 + channel * 4).toDouble()
                sumSq += v * v
                count++
            }
            return sqrt(sumSq / count.coerceAtLeast(1))
        }

        // 1. Mono downmix (with 10-band EQ OFF): L and R become equal at 0.5 * inputL (-6 dB)
        run {
            val fakeSink = RecordingAudioSink()
            val controller = EqualizerSinkController()
            val eqSink = EqualizerAudioSink(fakeSink, controller)
            configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate)
            controller.update(
                config = EqualizerConfig(enabled = false, monoEnabled = true),
                bypassedByOriginalQuality = false,
            )
            val src = buildLeftOnlyStereo()
            val inLeftRms = channelRms(src.toByteArrayCopy(), 0)
            assertTrue(eqSink.handleBuffer(src, 0L, 1))
            val outL = channelRms(fakeSink.lastWrittenBytes, 0)
            val outR = channelRms(fakeSink.lastWrittenBytes, 1)
            assertEquals("Mono must output equal L and R energy", outL, outR, 1e-4)
            assertEquals("Mono unity sum should be 0.5x of single active channel", inLeftRms * 0.5, outL, 1e-3)
        }

        // 2. L/R Balance shifted -50% Left (with 10-band EQ OFF): Left stays 0 dB, Right drops -6 dB
        run {
            val fakeSink = RecordingAudioSink()
            val controller = EqualizerSinkController()
            val eqSink = EqualizerAudioSink(fakeSink, controller)
            configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate)
            controller.update(
                config = EqualizerConfig(enabled = false, balance = -0.5f),
                bypassedByOriginalQuality = false,
            )
            val src = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = sampleRate, frames = frames, amplitude = 0.4)
            val inRms = channelRms(src.toByteArrayCopy(), 0)
            assertTrue(eqSink.handleBuffer(src, 0L, 1))
            val outL = channelRms(fakeSink.lastWrittenBytes, 0)
            val outR = channelRms(fakeSink.lastWrittenBytes, 1)
            assertEquals("Left channel stays unity at -50% balance", inRms, outL, 1e-3)
            assertEquals("Right channel attenuates to 50% (-6 dB)", inRms * 0.5, outR, 1e-3)
        }

        // 3. USB-C DAC original quality bypasses both Balance and Mono 100% bit-exact
        run {
            val fakeSink = RecordingAudioSink()
            val controller = EqualizerSinkController()
            val eqSink = EqualizerAudioSink(fakeSink, controller)
            configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate)
            controller.update(
                config = EqualizerConfig(enabled = false, balance = 0.8f, monoEnabled = true),
                bypassedByOriginalQuality = true,
            )
            val src = buildLeftOnlyStereo()
            val expected = src.toByteArrayCopy()
            assertTrue(eqSink.handleBuffer(src, 0L, 1))
            assertArrayEquals(expected, fakeSink.lastWrittenBytes)
        }
    }

    @Test
    fun `crossfade fade-in rescales proportionally across sample rate change and snaps to unity on flush`() {
        val fakeSink = RecordingAudioSink()
        val controller = EqualizerSinkController()
        val rampController = CrossfadeRampController()
        val eqSink = EqualizerAudioSink(fakeSink, controller, rampController)
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 48_000)

        // Start a 1,000 ms fade-in (48,000 frames at 48 kHz) and consume 50% (24,000 frames)
        rampController.startFadeIn(1_000L)
        val firstHalf = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 48_000, frames = 24_000, amplitude = 0.5)
        assertTrue(eqSink.handleBuffer(firstHalf, 0L, 1))

        // Reconfigure to 96 kHz mid-fade: remaining 50% must now take 48,000 frames at 96 kHz
        configureSink(eqSink, C.ENCODING_PCM_FLOAT, sampleRate = 96_000)
        val quarterAt96k = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 96_000, frames = 24_000, amplitude = 0.5)
        val inRms = measureStereoRms(quarterAt96k.duplicate(), C.ENCODING_PCM_FLOAT, skipFrames = 1_000)
        assertTrue(eqSink.handleBuffer(quarterAt96k, 500_000L, 1))
        val midOutRms = measureStereoRms(
            ByteBuffer.wrap(fakeSink.lastWrittenBytes).order(ByteOrder.LITTLE_ENDIAN),
            C.ENCODING_PCM_FLOAT,
            skipFrames = 1_000,
        )
        // Progress goes 0.50 -> 0.75 (still strictly attenuated below unity)
        assertTrue("Expected rescaled fade-in to stay below unity: out=$midOutRms in=$inRms", midOutRms < inRms * 0.90)

        // Manual seek triggers flush(): FADE_IN must immediately snap to unity (1.0) so seek is never muted
        eqSink.flush()
        val afterSeek = buildStereoSineFloat(freqHz = 1_000.0, sampleRate = 96_000, frames = 4_096, amplitude = 0.5)
        val expectedBytes = afterSeek.toByteArrayCopy()
        assertTrue(eqSink.handleBuffer(afterSeek, 1_000_000L, 1))
        assertArrayEquals(expectedBytes, fakeSink.lastWrittenBytes)
    }

    private fun encodeStereoSinePhase(
        freqHz: Double,
        sampleRate: Int,
        startFrame: Int,
        frames: Int,
        amplitude: Double,
    ): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (amplitude * sin(2.0 * PI * freqHz * (startFrame + i) / sampleRate.toDouble())).toFloat()
            buf.putFloat(s)
            buf.putFloat(s)
        }
        buf.flip()
        return buf
    }

    private fun lastLeftFloat(bytes: ByteArray): Double {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val lastFrameOffset = bytes.size - 8
        return bb.getFloat(lastFrameOffset).toDouble()
    }

    private fun maxBoundaryJumpLeft(prevLastSample: Double, nextBytes: ByteArray): Double {
        val bb = ByteBuffer.wrap(nextBytes).order(ByteOrder.LITTLE_ENDIAN)
        var prev = prevLastSample
        var maxJump = 0.0
        val framesToInspect = minOf(nextBytes.size / 8, 256)
        for (f in 0 until framesToInspect) {
            val cur = bb.getFloat(f * 8).toDouble()
            maxJump = maxOf(maxJump, abs(cur - prev))
            prev = cur
        }
        return maxJump
    }

    @Suppress("DEPRECATION")
    private fun configureSink(sink: EqualizerAudioSink, pcmEncoding: Int, sampleRate: Int) {
        val format = Format.Builder()
            .setPcmEncoding(pcmEncoding)
            .setSampleRate(sampleRate)
            .setChannelCount(2)
            .build()
        sink.configure(format, 0, null)
    }

    private fun buildStereoSineFloat(freqHz: Double, sampleRate: Int, frames: Int, amplitude: Double): ByteBuffer =
        encodeStereoSine(C.ENCODING_PCM_FLOAT, freqHz, sampleRate, frames, amplitude)

    private fun encodeStereoSine(
        encoding: Int,
        freqHz: Double,
        sampleRate: Int,
        frames: Int,
        amplitude: Double,
    ): ByteBuffer {
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> error("Unsupported")
        }
        val buf = ByteBuffer.allocateDirect(frames * 2 * bytesPerSample).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = amplitude * sin(2.0 * PI * freqHz * i / sampleRate.toDouble())
            repeat(2) {
                when (encoding) {
                    C.ENCODING_PCM_FLOAT -> buf.putFloat(s.toFloat())
                    C.ENCODING_PCM_16BIT -> buf.putShort((s * 32_767.0).roundToInt().toShort())
                    C.ENCODING_PCM_24BIT -> {
                        val v = (s * 8_388_607.0).roundToInt()
                        buf.put((v and 0xFF).toByte())
                        buf.put(((v ushr 8) and 0xFF).toByte())
                        buf.put(((v ushr 16) and 0xFF).toByte())
                    }

                    C.ENCODING_PCM_32BIT -> buf.putInt((s * 2_147_483_647.0).toLong().toInt())
                }
            }
        }
        buf.flip()
        return buf
    }

    private fun measureStereoRms(buf: ByteBuffer, encoding: Int, skipFrames: Int): Double {
        val le = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> error("Unsupported")
        }
        val startOffset = skipFrames * 2 * bytesPerSample
        var pos = startOffset
        var sumSq = 0.0
        var count = 0
        while (pos + bytesPerSample <= le.limit()) {
            val sample = when (encoding) {
                C.ENCODING_PCM_FLOAT -> le.getFloat(pos).toDouble()
                C.ENCODING_PCM_16BIT -> le.getShort(pos).toDouble() / 32_768.0
                C.ENCODING_PCM_24BIT -> {
                    val b0 = le.get(pos).toInt() and 0xFF
                    val b1 = le.get(pos + 1).toInt() and 0xFF
                    val b2 = le.get(pos + 2).toInt()
                    ((b2 shl 16) or (b1 shl 8) or b0).toDouble() / 8_388_608.0
                }

                C.ENCODING_PCM_32BIT -> le.getInt(pos).toDouble() / 2_147_483_648.0
                else -> 0.0
            }
            sumSq += sample * sample
            count++
            pos += bytesPerSample
        }
        return sqrt(sumSq / count.coerceAtLeast(1))
    }

    private fun ByteBuffer.toByteArrayCopy(): ByteArray {
        val dup = duplicate()
        val arr = ByteArray(dup.remaining())
        dup.get(arr)
        return arr
    }

    /**
     * Simulates Media3 DefaultAudioSink's buffer identity contract:
     * - retains [pendingInputBuffer] whenever a call returns false (0-byte reject or partial write)
     * - throws [IllegalArgumentException] if retried with a different ByteBuffer instance
     * - clears [pendingInputBuffer] on full drain, configure(), flush(), and reset() — NOT handleDiscontinuity().
     */
    private class RecordingAudioSink : AudioSink {
        var rejectNextWrite = false
        var maxBytesPerWrite: Int = Int.MAX_VALUE
        var lastWrittenBytes: ByteArray = ByteArray(0)

        private var pendingInputBuffer: ByteBuffer? = null
        private val inFlightBytes = ByteArrayOutputStream()

        override fun setListener(listener: AudioSink.Listener) {}
        override fun supportsFormat(format: Format): Boolean = true
        override fun getFormatSupport(format: Format): Int = AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = 0L

        @Suppress("OVERRIDE_DEPRECATION")
        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
            pendingInputBuffer = null
            inFlightBytes.reset()
        }

        override fun play() {}
        override fun handleDiscontinuity() {
            // DefaultAudioSink.handleDiscontinuity() does NOT clear inputBuffer.
        }

        override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
            require(pendingInputBuffer == null || buffer === pendingInputBuffer) {
                "DefaultAudioSink contract violation: retried with a different ByteBuffer instance"
            }
            if (pendingInputBuffer == null) {
                pendingInputBuffer = buffer
                inFlightBytes.reset()
            }
            if (rejectNextWrite) return false

            val toRead = minOf(buffer.remaining(), maxBytesPerWrite)
            if (toRead > 0) {
                val chunk = ByteArray(toRead)
                buffer.get(chunk)
                inFlightBytes.write(chunk)
            }
            if (buffer.hasRemaining()) {
                return false
            }
            lastWrittenBytes = inFlightBytes.toByteArray()
            pendingInputBuffer = null
            inFlightBytes.reset()
            return true
        }

        override fun playToEndOfStream() {}
        override fun isEnded(): Boolean = false
        override fun hasPendingData(): Boolean = pendingInputBuffer != null
        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {}
        override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT
        override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {}
        override fun getSkipSilenceEnabled(): Boolean = false
        override fun setAudioAttributes(audioAttributes: AudioAttributes) {}
        override fun getAudioAttributes(): AudioAttributes? = null
        override fun setAudioSessionId(audioSessionId: Int) {}
        override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) {}
        override fun enableTunnelingV21() {}
        override fun disableTunneling() {}
        override fun setVolume(volume: Float) {}
        override fun pause() {}
        override fun flush() {
            pendingInputBuffer = null
            inFlightBytes.reset()
        }

        override fun reset() {
            pendingInputBuffer = null
            inFlightBytes.reset()
        }

        override fun getAudioCapabilities(): AudioCapabilities? = null
        override fun getAudioTrackBufferSizeUs(): Long = 0L
    }
}
