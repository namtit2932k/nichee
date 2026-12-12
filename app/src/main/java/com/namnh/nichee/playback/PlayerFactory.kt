package com.namnh.nichee.playback

import android.content.Context
import android.media.AudioFormat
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
 * Builds the single ExoPlayer instance with float PCM output enabled so 24-bit FLAC
 * is not downsampled to 16-bit by DefaultAudioSink.
 */
object PlayerFactory {

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        onAudioTrackInitialized: (ActualOutputFormat) -> Unit,
    ): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(true)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                .build()
        }.setEnableAudioFloatOutput(true)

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
                            onAudioTrackInitialized(
                                ActualOutputFormat(
                                    encodingLabel = AudioOutputInspector.formatEncodingLabel(encoding),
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
}
