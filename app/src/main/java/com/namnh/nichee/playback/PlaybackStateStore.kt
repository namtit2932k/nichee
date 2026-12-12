package com.namnh.nichee.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process bridge exposing live AudioTrack / AudioManager diagnostics from PlaybackService to UI.
 */
object PlaybackDiagnosticsStore {
    private val _audioOutputInfo = MutableStateFlow(AudioOutputInfo())
    val audioOutputInfo: StateFlow<AudioOutputInfo> = _audioOutputInfo.asStateFlow()

    fun update(info: AudioOutputInfo) {
        _audioOutputInfo.value = info
    }
}
