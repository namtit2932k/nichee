package com.namnh.nichee.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothAudioPolicyTest {

    @Test
    fun `selectPreferredCandidate prefers Bluetooth A2DP over SCO`() {
        val candidates = listOf(
            AudioRouteCandidate(index = 0, routeType = AudioRouteType.SPEAKER),
            AudioRouteCandidate(
                index = 1,
                routeType = AudioRouteType.BLUETOOTH,
                bluetoothTransport = BluetoothTransport.SCO,
            ),
            AudioRouteCandidate(
                index = 2,
                routeType = AudioRouteType.BLUETOOTH,
                bluetoothTransport = BluetoothTransport.A2DP,
            ),
        )
        val picked = BluetoothAudioPolicy.selectPreferredCandidate(candidates)
        assertEquals(2, picked?.index)
        assertEquals(BluetoothTransport.A2DP, picked?.bluetoothTransport)
    }

    @Test
    fun `selectPreferredCandidate prefers USB DAC and wired over Bluetooth`() {
        val candidates = listOf(
            AudioRouteCandidate(
                index = 0,
                routeType = AudioRouteType.BLUETOOTH,
                bluetoothTransport = BluetoothTransport.LE_AUDIO,
            ),
            AudioRouteCandidate(index = 1, routeType = AudioRouteType.WIRED_HEADSET),
            AudioRouteCandidate(index = 2, routeType = AudioRouteType.USB_DAC),
        )
        assertEquals(2, BluetoothAudioPolicy.selectPreferredCandidate(candidates)?.index)
        assertNull(BluetoothAudioPolicy.selectPreferredCandidate(emptyList()))
    }

    @Test
    fun `shouldPauseOnRouteChange pauses when Bluetooth disconnects to speaker while playing`() {
        assertTrue(
            BluetoothAudioPolicy.shouldPauseOnRouteChange(
                previousRoute = AudioRouteType.BLUETOOTH,
                currentRoute = AudioRouteType.SPEAKER,
                isPlaying = true,
            ),
        )
        assertFalse(
            BluetoothAudioPolicy.shouldPauseOnRouteChange(
                previousRoute = AudioRouteType.BLUETOOTH,
                currentRoute = AudioRouteType.SPEAKER,
                isPlaying = false,
            ),
        )
        assertFalse(
            BluetoothAudioPolicy.shouldPauseOnRouteChange(
                previousRoute = AudioRouteType.BLUETOOTH,
                currentRoute = AudioRouteType.USB_DAC,
                isPlaying = true,
            ),
        )
    }

    @Test
    fun `shouldAutoResumeOnRouteChange triggers only on fresh Bluetooth connection when enabled`() {
        // Fresh transition Speaker -> Bluetooth with opt-in enabled
        assertTrue(
            BluetoothAudioPolicy.shouldAutoResumeOnRouteChange(
                previousRoute = AudioRouteType.SPEAKER,
                currentRoute = AudioRouteType.BLUETOOTH,
                autoResumeEnabled = true,
                isPlaying = false,
            ),
        )
        // Disabled by default -> never auto-resume
        assertFalse(
            BluetoothAudioPolicy.shouldAutoResumeOnRouteChange(
                previousRoute = AudioRouteType.SPEAKER,
                currentRoute = AudioRouteType.BLUETOOTH,
                autoResumeEnabled = false,
                isPlaying = false,
            ),
        )
        // Initial service startup (previousRoute == null) -> never auto-resume
        assertFalse(
            BluetoothAudioPolicy.shouldAutoResumeOnRouteChange(
                previousRoute = null,
                currentRoute = AudioRouteType.BLUETOOTH,
                autoResumeEnabled = true,
                isPlaying = false,
            ),
        )
        // Already on Bluetooth (e.g. SCO profile toggled) -> never re-trigger
        assertFalse(
            BluetoothAudioPolicy.shouldAutoResumeOnRouteChange(
                previousRoute = AudioRouteType.BLUETOOTH,
                currentRoute = AudioRouteType.BLUETOOTH,
                autoResumeEnabled = true,
                isPlaying = false,
            ),
        )
    }
}
