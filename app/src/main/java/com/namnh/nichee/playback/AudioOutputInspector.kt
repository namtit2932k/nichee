package com.namnh.nichee.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi

enum class AudioRouteType {
    USB_DAC,
    WIRED_HEADSET,
    BLUETOOTH,
    SPEAKER,
    OTHER,
}

data class ActualOutputFormat(
    val encodingLabel: String = "",
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val isFloatPcm: Boolean = false,
)

data class SupportedMixerFormat(
    val encodingLabel: String,
    val sampleRateHz: Int,
    val isBitPerfect: Boolean,
)

data class AudioOutputInfo(
    val routeType: AudioRouteType = AudioRouteType.SPEAKER,
    val deviceName: String = "",
    val actualOutput: ActualOutputFormat = ActualOutputFormat(),
    val bitPerfectApiSupported: Boolean = false,
    val bitPerfectSupportedByDevice: Boolean = false,
    val bitPerfectActive: Boolean = false,
    val supportedUsbMixerFormats: List<SupportedMixerFormat> = emptyList(),
)

/**
 * Inspects active Android audio output routing and manages Android 14+ (API 34+)
 * USB DAC bit-perfect mixer attributes when supported by hardware and enabled by the user.
 */
class AudioOutputInspector(
    private val context: Context,
) {
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val mediaAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    fun inspect(
        actualOutput: ActualOutputFormat,
        bitPerfectRequested: Boolean,
        targetSampleRateHz: Int = 0,
        targetBitDepth: Int = 0,
    ): AudioOutputInfo {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val activeDevice = selectPrimaryOutputDevice(outputs)
        val routeType = activeDevice?.let { classifyDevice(it) } ?: AudioRouteType.SPEAKER
        val deviceName = activeDevice?.productName?.toString().orEmpty()

        val apiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        var supportedFormats = emptyList<SupportedMixerFormat>()
        var bitPerfectDeviceSupported = false
        var bitPerfectActive = false

        if (apiSupported && activeDevice != null && routeType == AudioRouteType.USB_DAC) {
            val result = inspectAndConfigureUsbBitPerfect(
                device = activeDevice,
                requested = bitPerfectRequested,
                targetSampleRateHz = targetSampleRateHz,
                targetBitDepth = targetBitDepth,
            )
            supportedFormats = result.supportedFormats
            bitPerfectDeviceSupported = result.hasBitPerfectOption
            bitPerfectActive = result.isBitPerfectApplied
        }

        return AudioOutputInfo(
            routeType = routeType,
            deviceName = deviceName,
            actualOutput = actualOutput,
            bitPerfectApiSupported = apiSupported,
            bitPerfectSupportedByDevice = bitPerfectDeviceSupported,
            bitPerfectActive = bitPerfectActive,
            supportedUsbMixerFormats = supportedFormats,
        )
    }

    private fun selectPrimaryOutputDevice(devices: Array<AudioDeviceInfo>): AudioDeviceInfo? {
        val priority = listOf(
            AudioRouteType.USB_DAC,
            AudioRouteType.WIRED_HEADSET,
            AudioRouteType.BLUETOOTH,
            AudioRouteType.SPEAKER,
            AudioRouteType.OTHER,
        )
        for (target in priority) {
            val match = devices.firstOrNull { classifyDevice(it) == target }
            if (match != null) return match
        }
        return devices.firstOrNull()
    }

    private fun classifyDevice(device: AudioDeviceInfo): AudioRouteType = when (device.type) {
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        -> AudioRouteType.USB_DAC

        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        -> AudioRouteType.WIRED_HEADSET

        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        -> AudioRouteType.BLUETOOTH

        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
        -> AudioRouteType.SPEAKER

        else -> AudioRouteType.OTHER
    }

    private data class UsbBitPerfectResult(
        val supportedFormats: List<SupportedMixerFormat>,
        val hasBitPerfectOption: Boolean,
        val isBitPerfectApplied: Boolean,
    )

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun inspectAndConfigureUsbBitPerfect(
        device: AudioDeviceInfo,
        requested: Boolean,
        targetSampleRateHz: Int,
        targetBitDepth: Int,
    ): UsbBitPerfectResult {
        return try {
            val attrsList = audioManager.getSupportedMixerAttributes(device)
            val formats = attrsList.map { attr ->
                SupportedMixerFormat(
                    encodingLabel = formatEncodingLabel(attr.format.encoding),
                    sampleRateHz = attr.format.sampleRate,
                    isBitPerfect = attr.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT,
                )
            }
            Log.i(
                TAG,
                "USB DAC '${device.productName}' mixer formats (${formats.size}): " +
                    formats.joinToString { "${it.encodingLabel}@${it.sampleRateHz}Hz(bitPerfect=${it.isBitPerfect})" },
            )
            val bitPerfectAttrs = attrsList.filter {
                it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            }
            if (bitPerfectAttrs.isEmpty()) {
                return UsbBitPerfectResult(formats, hasBitPerfectOption = false, isBitPerfectApplied = false)
            }

            if (!requested) {
                audioManager.clearPreferredMixerAttributes(mediaAudioAttributes, device)
                return UsbBitPerfectResult(formats, hasBitPerfectOption = true, isBitPerfectApplied = false)
            }

            val best = pickBestBitPerfectAttribute(bitPerfectAttrs, targetSampleRateHz, targetBitDepth)
            val applied = if (best != null) {
                audioManager.setPreferredMixerAttributes(mediaAudioAttributes, device, best)
            } else {
                false
            }
            UsbBitPerfectResult(formats, hasBitPerfectOption = true, isBitPerfectApplied = applied)
        } catch (e: Exception) {
            Log.w(TAG, "USB mixer attributes inspection failed", e)
            UsbBitPerfectResult(emptyList(), hasBitPerfectOption = false, isBitPerfectApplied = false)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun pickBestBitPerfectAttribute(
        candidates: List<AudioMixerAttributes>,
        targetSampleRateHz: Int,
        targetBitDepth: Int,
    ): AudioMixerAttributes? {
        if (candidates.isEmpty()) return null
        val preferredEncodings = when (targetBitDepth) {
            24 -> listOf(AudioFormat.ENCODING_PCM_24BIT_PACKED, AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT)
            32 -> listOf(AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_24BIT_PACKED)
            else -> listOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_24BIT_PACKED, AudioFormat.ENCODING_PCM_32BIT)
        }
        val rateMatched = if (targetSampleRateHz > 0) {
            candidates.filter { it.format.sampleRate == targetSampleRateHz }.ifEmpty { candidates }
        } else {
            candidates
        }
        for (enc in preferredEncodings) {
            val match = rateMatched.firstOrNull { it.format.encoding == enc }
            if (match != null) return match
        }
        return rateMatched.firstOrNull()
    }

    companion object {
        private const val TAG = "AudioOutputInspector"

        fun formatEncodingLabel(encoding: Int): String = when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> "PCM 16-bit"
            AudioFormat.ENCODING_PCM_FLOAT -> "PCM 32-bit float"
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM 24-bit"
            AudioFormat.ENCODING_PCM_32BIT -> "PCM 32-bit"
            AudioFormat.ENCODING_PCM_8BIT -> "PCM 8-bit"
            else -> "PCM (#$encoding)"
        }
    }
}
