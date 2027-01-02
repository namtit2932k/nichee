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

    val MEDIA_AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        enableFloatOutput: Boolean = true,
        equalizerController: EqualizerSinkController? = null,
        crossfadeRampController: CrossfadeRampController? = null,
        handleAudioFocus: Boolean = true,
        handleAudioBecomingNoisy: Boolean = true,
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
                    EqualizerAudioSink(
                        delegate = baseSink,
                        controller = equalizerController,
                        crossfadeRampController = crossfadeRampController,
                    )
                } else {
                    baseSink
                }
            }
        }.setEnableAudioFloatOutput(enableFloatOutput)

        return ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(MEDIA_AUDIO_ATTRIBUTES, handleAudioFocus)
            .setHandleAudioBecomingNoisy(handleAudioBecomingNoisy)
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

    private const val TAG = "PlayerFactory"
}
