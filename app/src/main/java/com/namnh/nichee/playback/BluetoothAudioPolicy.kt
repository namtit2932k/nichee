package com.namnh.nichee.playback

enum class BluetoothTransport {
    NONE,
    A2DP,
    LE_AUDIO,
    SCO,
}

data class AudioRouteCandidate(
    val index: Int,
    val routeType: AudioRouteType,
    val bluetoothTransport: BluetoothTransport = BluetoothTransport.NONE,
)

/**
 * Pure Kotlin routing and playback policy for Bluetooth and external audio outputs.
 * Kept free of Android framework types so every transition rule is unit-tested directly.
 */
object BluetoothAudioPolicy {

    /**
     * Picks the best active media output candidate when Android does not report a single
     * preferred device (API 24-32 fallback). Prefers Bluetooth A2DP / LE Audio over SCO.
     */
    fun selectPreferredCandidate(candidates: List<AudioRouteCandidate>): AudioRouteCandidate? {
        if (candidates.isEmpty()) return null
        return candidates.minByOrNull { priorityRank(it) }
    }

    private fun priorityRank(candidate: AudioRouteCandidate): Int = when (candidate.routeType) {
        AudioRouteType.USB_DAC -> 0
        AudioRouteType.WIRED_HEADSET -> 1
        AudioRouteType.BLUETOOTH -> when (candidate.bluetoothTransport) {
            BluetoothTransport.A2DP,
            BluetoothTransport.LE_AUDIO,
            -> 2

            BluetoothTransport.SCO -> 3
            BluetoothTransport.NONE -> 3
        }

        AudioRouteType.SPEAKER -> 4
        AudioRouteType.OTHER -> 5
    }

    /**
     * Immediately pauses playback if an external output (Bluetooth, USB DAC, or wired headphones)
     * disconnects and falls back to the built-in speaker/other route.
     */
    fun shouldPauseOnRouteChange(
        previousRoute: AudioRouteType?,
        currentRoute: AudioRouteType,
        isPlaying: Boolean,
    ): Boolean {
        if (!isPlaying || previousRoute == null) return false
        val wasExternal = previousRoute == AudioRouteType.BLUETOOTH ||
            previousRoute == AudioRouteType.USB_DAC ||
            previousRoute == AudioRouteType.WIRED_HEADSET
        val fellBackToInternal = currentRoute == AudioRouteType.SPEAKER ||
            currentRoute == AudioRouteType.OTHER
        return wasExternal && fellBackToInternal
    }

    /**
     * Resumes playback only on a fresh transition into Bluetooth audio when the user explicitly
     * opted in. Never auto-starts on initial app launch when Bluetooth was already connected.
     */
    fun shouldAutoResumeOnRouteChange(
        previousRoute: AudioRouteType?,
        currentRoute: AudioRouteType,
        autoResumeEnabled: Boolean,
        isPlaying: Boolean,
    ): Boolean {
        if (!autoResumeEnabled || isPlaying) return false
        return previousRoute != null &&
            previousRoute != AudioRouteType.BLUETOOTH &&
            currentRoute == AudioRouteType.BLUETOOTH
    }
}
