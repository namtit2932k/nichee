package com.namnh.nichee.playback

import com.namnh.nichee.data.library.ReplayGainMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayGainCalculatorTest {

    @Test
    fun offMode_alwaysReturnsUnityGain() {
        val vol = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.OFF,
            bypassedByOriginalQuality = false,
            trackGainDb = -8.0f,
            albumGainDb = -6.0f,
            trackPeak = 1.0f,
            albumPeak = 1.0f,
        )
        assertEquals(1.0f, vol, 0.0001f)
    }

    @Test
    fun bitPerfectEnabled_bypassesReplayGain() {
        val vol = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.TRACK,
            bypassedByOriginalQuality = true,
            trackGainDb = -10.0f,
            albumGainDb = -9.0f,
            trackPeak = 1.0f,
            albumPeak = 1.0f,
        )
        assertEquals(1.0f, vol, 0.0001f)
    }

    @Test
    fun negativeTrackGain_attenuatesCorrectlyInLinearScale() {
        // -6.0206 dB ~= 0.5 linear amplitude
        val vol = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.TRACK,
            bypassedByOriginalQuality = false,
            trackGainDb = -6.0206f,
            albumGainDb = -2.0f,
            trackPeak = 0.95f,
            albumPeak = 0.99f,
        )
        assertEquals(0.5f, vol, 0.005f)
    }

    @Test
    fun albumMode_prefersAlbumGainAndFallsBackToTrackGain() {
        val albumVol = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.ALBUM,
            bypassedByOriginalQuality = false,
            trackGainDb = -12.0f,
            albumGainDb = -6.0206f,
            trackPeak = null,
            albumPeak = null,
        )
        assertEquals(0.5f, albumVol, 0.005f)

        val fallbackVol = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.ALBUM,
            bypassedByOriginalQuality = false,
            trackGainDb = -6.0206f,
            albumGainDb = null,
            trackPeak = null,
            albumPeak = null,
        )
        assertEquals(0.5f, fallbackVol, 0.005f)
    }

    @Test
    fun positiveGain_isClampedToUnityWithoutClipping() {
        val vol = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.TRACK,
            bypassedByOriginalQuality = false,
            trackGainDb = +4.5f,
            albumGainDb = null,
            trackPeak = 0.8f,
            albumPeak = null,
        )
        assertEquals(1.0f, vol, 0.0001f)

        // If peak > 1.0 (inter-sample peak), attenuate to avoid clipping.
        val peakClamped = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.TRACK,
            bypassedByOriginalQuality = false,
            trackGainDb = +2.0f,
            albumGainDb = null,
            trackPeak = 1.25f,
            albumPeak = null,
        )
        assertEquals(0.8f, peakClamped, 0.001f)
    }

    @Test
    fun extremeNegativeGain_clampsToMinimumAudibleFloor() {
        val vol = ReplayGainCalculator.computeVolume(
            mode = ReplayGainMode.TRACK,
            bypassedByOriginalQuality = false,
            trackGainDb = -40.0f,
            albumGainDb = null,
            trackPeak = null,
            albumPeak = null,
        )
        assertTrue(vol >= 0.05f)
        assertEquals(0.05f, vol, 0.0001f)
    }

    @Test
    fun originalQualitySettingEnabled_stillAppliesReplayGainOnSpeakerAndBluetooth() {
        val speakerInfo = AudioOutputInfo(
            routeType = AudioRouteType.SPEAKER,
            usbMixerMode = UsbMixerMode.SYSTEM_DEFAULT,
        )
        val bluetoothInfo = AudioOutputInfo(
            routeType = AudioRouteType.BLUETOOTH,
            usbMixerMode = UsbMixerMode.SYSTEM_DEFAULT,
        )

        val speakerVol = ReplayGainCalculator.computeVolumeForOutput(
            mode = ReplayGainMode.TRACK,
            originalQualitySettingEnabled = true,
            outputInfo = speakerInfo,
            trackGainDb = -6.0206f,
            albumGainDb = null,
            trackPeak = 0.95f,
            albumPeak = null,
        )
        val bluetoothVol = ReplayGainCalculator.computeVolumeForOutput(
            mode = ReplayGainMode.TRACK,
            originalQualitySettingEnabled = true,
            outputInfo = bluetoothInfo,
            trackGainDb = -6.0206f,
            albumGainDb = null,
            trackPeak = 0.95f,
            albumPeak = null,
        )

        assertEquals(0.5f, speakerVol, 0.005f)
        assertEquals(0.5f, bluetoothVol, 0.005f)
    }

    @Test
    fun usbOriginalQualityModesBypassReplayGainAndUnpluggingDacRestoresGain() {
        val usbBitPerfect = AudioOutputInfo(
            routeType = AudioRouteType.USB_DAC,
            usbMixerMode = UsbMixerMode.BIT_PERFECT,
        )
        val usbHifiNative = AudioOutputInfo(
            routeType = AudioRouteType.USB_DAC,
            usbMixerMode = UsbMixerMode.HIFI_NATIVE_RATE,
        )
        val usbSystemDefault = AudioOutputInfo(
            routeType = AudioRouteType.USB_DAC,
            usbMixerMode = UsbMixerMode.SYSTEM_DEFAULT,
        )
        val unpluggedSpeaker = AudioOutputInfo(
            routeType = AudioRouteType.SPEAKER,
            usbMixerMode = UsbMixerMode.SYSTEM_DEFAULT,
        )

        // Both USB original-quality modes bypass ReplayGain to unity 1.0f
        assertEquals(
            1.0f,
            ReplayGainCalculator.computeVolumeForOutput(
                mode = ReplayGainMode.TRACK,
                originalQualitySettingEnabled = true,
                outputInfo = usbBitPerfect,
                trackGainDb = -6.0206f,
                albumGainDb = null,
                trackPeak = 0.95f,
                albumPeak = null,
            ),
            0.0001f,
        )
        assertEquals(
            1.0f,
            ReplayGainCalculator.computeVolumeForOutput(
                mode = ReplayGainMode.TRACK,
                originalQualitySettingEnabled = true,
                outputInfo = usbHifiNative,
                trackGainDb = -6.0206f,
                albumGainDb = null,
                trackPeak = 0.95f,
                albumPeak = null,
            ),
            0.0001f,
        )

        // USB on SYSTEM_DEFAULT and unplugged Speaker both re-apply ReplayGain immediately
        assertEquals(
            0.5f,
            ReplayGainCalculator.computeVolumeForOutput(
                mode = ReplayGainMode.TRACK,
                originalQualitySettingEnabled = true,
                outputInfo = usbSystemDefault,
                trackGainDb = -6.0206f,
                albumGainDb = null,
                trackPeak = 0.95f,
                albumPeak = null,
            ),
            0.005f,
        )
        assertEquals(
            0.5f,
            ReplayGainCalculator.computeVolumeForOutput(
                mode = ReplayGainMode.TRACK,
                originalQualitySettingEnabled = true,
                outputInfo = unpluggedSpeaker,
                trackGainDb = -6.0206f,
                albumGainDb = null,
                trackPeak = 0.95f,
                albumPeak = null,
            ),
            0.005f,
        )
    }
}
