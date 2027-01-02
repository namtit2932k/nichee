package com.namnh.nichee.playback

import android.content.Context
import android.media.AudioFormat
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/**
 * Builds the ExoPlayer instance. Float PCM output is enabled by default so 24-bit FLAC
 * is not downsampled to 16-bit by DefaultAudioSink; when an Android 14+ USB DAC negotiates
 * an integer PCM bit-perfect mixer attribute, float output is disabled to match the DAC format.
 */
object PlayerFactory {

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        enableFloatOutput: Boolean = true,
        equalizerController: EqualizerSinkController? = null,
        onAudioTrackInitialized: (ActualOutputFormat) -> Unit,
    ): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink {
                val baseSink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .build()
                return if (equalizerController != null) {
                    EqualizerAudioSink(delegate = baseSink, controller = equalizerController)
                } else {
                    baseSink
                }
            }
        }.setEnableAudioFloatOutput(enableFloatOutput)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                addAnalyticsListener(
                    object : AnalyticsListener {
                        override fun onAudioTrackInitialized(
                            eventTime: AnalyticsListener.EventTime,
                            audioTrackConfig: AudioSink.AudioTrackConfig,
                        ) {
                            val encoding = audioTrackConfig.encoding
                            val channels = Integer.bitCount(audioTrackConfig.channelConfig)
                            val encodingLabel = AudioOutputInspector.formatEncodingLabel(encoding)
                            Log.i(
                                TAG,
                                "AudioTrackConfig initialized: encoding=$encodingLabel(#$encoding) " +
                                    "rate=${audioTrackConfig.sampleRate}Hz ch=$channels floatEnabled=$enableFloatOutput",
                            )
                            onAudioTrackInitialized(
                                ActualOutputFormat(
                                    encodingLabel = encodingLabel,
                                    sampleRateHz = audioTrackConfig.sampleRate,
                                    channelCount = channels,
                                    isFloatPcm = encoding == AudioFormat.ENCODING_PCM_FLOAT,
                                ),
                            )
                        }
                    },
                )
            }
    }

    /**
     * Lightweight secondary ExoPlayer for the short 1-8s crossfade tail.
     * Deliberately disables audio-focus handling so it never interrupts the primary MediaSession player,
     * while sharing the same [EqualizerSinkController] so EQ/Balance/Mono stay seamlessly matched.
     */
    @OptIn(UnstableApi::class)
    fun createFadeOutPlayer(context: Context, equalizerController: EqualizerSinkController? = null): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink {
                val baseSink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .build()
                return if (equalizerController != null) {
                    EqualizerAudioSink(delegate = baseSink, controller = equalizerController)
                } else {
                    baseSink
                }
            }
        }.setEnableAudioFloatOutput(true)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(false)
            .build()
    }

    private const val TAG = "PlayerFactory"
}
