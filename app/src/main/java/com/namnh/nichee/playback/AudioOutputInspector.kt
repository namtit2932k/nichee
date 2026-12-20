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
    val usbMixerMode: UsbMixerMode = UsbMixerMode.SYSTEM_DEFAULT,
    val appliedUsbSampleRateHz: Int = 0,
    val requiresIntegerPcmForUsb: Boolean = false,
    val supportedUsbMixerFormats: List<SupportedMixerFormat> = emptyList(),
) {
    /**
     * Single source of truth for whether USB Original-quality mode actively bypasses EQ DSP
     * and ReplayGain volume scaling (active on both BIT_PERFECT and HIFI_NATIVE_RATE USB routes).
     */
    fun isOriginalQualityBypassActive(settingEnabled: Boolean): Boolean =
        settingEnabled &&
            routeType == AudioRouteType.USB_DAC &&
            usbMixerMode != UsbMixerMode.SYSTEM_DEFAULT
}

/**
 * Inspects active Android audio output routing and manages Android 14+ (API 34+)
 * USB DAC mixer attributes (true MIXER_BEHAVIOR_BIT_PERFECT when supported by HAL,
 * or native sample-rate hi-res USB mixer fallback when HAL exposes hifi_playback with mixerBehaviors=0).
 */
class AudioOutputInspector(
    context: Context,
) {
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var lastPreferredDeviceId: Int = -1
    private var lastPreferredAttrKey: String? = null

    private val mediaAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    fun inspect(
        actualOutput: ActualOutputFormat,
        bitPerfectRequested: Boolean,
        targetSampleRateHz: Int = 0,
        targetBitDepth: Int = 0,
        allowBitPerfect: Boolean = true,
    ): AudioOutputInfo {
        val activeDevice = resolveActiveMediaOutputDevice()
        val routeType = activeDevice?.let { classifyDevice(it) } ?: AudioRouteType.SPEAKER
        val deviceName = activeDevice?.productName?.toString().orEmpty()

        val apiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        var supportedFormats = emptyList<SupportedMixerFormat>()
        var bitPerfectDeviceSupported = false
        var bitPerfectActive = false
        var usbMixerMode = UsbMixerMode.SYSTEM_DEFAULT
        var appliedUsbSampleRateHz = 0
        var requiresIntegerPcm = false

        if (apiSupported && activeDevice != null && routeType == AudioRouteType.USB_DAC) {
            val result = inspectAndConfigureUsbMixer(
                device = activeDevice,
                requested = bitPerfectRequested,
                targetSampleRateHz = targetSampleRateHz,
                targetBitDepth = targetBitDepth,
                allowBitPerfect = allowBitPerfect,
            )
            supportedFormats = result.supportedFormats
            bitPerfectDeviceSupported = result.hasBitPerfectOption
            bitPerfectActive = result.appliedMode == UsbMixerMode.BIT_PERFECT
            usbMixerMode = result.appliedMode
            appliedUsbSampleRateHz = result.appliedSampleRateHz
            requiresIntegerPcm = result.requiresIntegerPcm
        }

        return AudioOutputInfo(
            routeType = routeType,
            deviceName = deviceName,
            actualOutput = actualOutput,
            bitPerfectApiSupported = apiSupported,
            bitPerfectSupportedByDevice = bitPerfectDeviceSupported,
            bitPerfectActive = bitPerfectActive,
            usbMixerMode = usbMixerMode,
            appliedUsbSampleRateHz = appliedUsbSampleRateHz,
            requiresIntegerPcmForUsb = requiresIntegerPcm,
            supportedUsbMixerFormats = supportedFormats,
        )
    }

    private fun resolveActiveMediaOutputDevice(): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val routed = try {
                audioManager.getAudioDevicesForAttributes(mediaAudioAttributes)
            } catch (_: Exception) {
                emptyList()
            }
            if (routed.isNotEmpty()) {
                return selectPrimaryOutputDevice(routed)
            }
        }
        return selectPrimaryOutputDevice(audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList())
    }

    private fun selectPrimaryOutputDevice(devices: List<AudioDeviceInfo>): AudioDeviceInfo? {
        val candidates = devices.mapIndexed { index, device ->
            AudioRouteCandidate(
                index = index,
                routeType = classifyDevice(device),
                bluetoothTransport = classifyBluetoothTransport(device),
            )
        }
        val preferred = BluetoothAudioPolicy.selectPreferredCandidate(candidates) ?: return devices.firstOrNull()
        return devices.getOrNull(preferred.index)
    }

    private fun classifyBluetoothTransport(device: AudioDeviceInfo): BluetoothTransport = when (device.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> BluetoothTransport.A2DP
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        -> BluetoothTransport.LE_AUDIO

        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> BluetoothTransport.SCO
        else -> BluetoothTransport.NONE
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

    private data class UsbMixerResult(
        val supportedFormats: List<SupportedMixerFormat>,
        val hasBitPerfectOption: Boolean,
        val appliedMode: UsbMixerMode,
        val appliedSampleRateHz: Int,
        val requiresIntegerPcm: Boolean,
    )

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun inspectAndConfigureUsbMixer(
        device: AudioDeviceInfo,
        requested: Boolean,
        targetSampleRateHz: Int,
        targetBitDepth: Int,
        allowBitPerfect: Boolean,
    ): UsbMixerResult {
        return try {
            val attrsList = audioManager.getSupportedMixerAttributes(device)
            // Prefer standard channel position mask (e.g. CHANNEL_OUT_STEREO) over channel index mask
            // and deduplicate identical (encoding, sampleRate, behavior) pairs reported by Android HAL.
            val seenKeys = LinkedHashSet<Triple<Int, Int, Boolean>>()
            val orderedIndices = attrsList.indices.sortedByDescending { idx ->
                attrsList[idx].format.channelMask != 0
            }
            val candidates = buildList {
                for (idx in orderedIndices) {
                    val attr = attrsList[idx]
                    val enc = attr.format.encoding
                    val rate = attr.format.sampleRate
                    val isBp = attr.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
                    if (seenKeys.add(Triple(enc, rate, isBp))) {
                        add(
                            UsbMixerCandidate(
                                index = idx,
                                encodingId = enc,
                                encodingLabel = formatEncodingLabel(enc),
                                sampleRateHz = rate,
                                isBitPerfect = isBp,
                                isFloatPcm = enc == AudioFormat.ENCODING_PCM_FLOAT,
                            ),
                        )
                    }
                }
            }
            val formats = candidates.map {
                SupportedMixerFormat(
                    encodingLabel = it.encodingLabel,
                    sampleRateHz = it.sampleRateHz,
                    isBitPerfect = it.isBitPerfect,
                )
            }
            Log.i(
                TAG,
                "USB DAC '${device.productName}' mixer formats (${formats.size} unique / ${attrsList.size} raw): " +
                    formats.joinToString { "${it.encodingLabel}@${it.sampleRateHz}Hz(bitPerfect=${it.isBitPerfect})" },
            )

            val hasBitPerfect = candidates.any { it.isBitPerfect }
            if (!requested) {
                if (lastPreferredDeviceId == device.id && lastPreferredAttrKey != null) {
                    audioManager.clearPreferredMixerAttributes(mediaAudioAttributes, device)
                    lastPreferredAttrKey = null
                }
                return UsbMixerResult(
                    supportedFormats = formats,
                    hasBitPerfectOption = hasBitPerfect,
                    appliedMode = UsbMixerMode.SYSTEM_DEFAULT,
                    appliedSampleRateHz = 0,
                    requiresIntegerPcm = false,
                )
            }

            val selection = UsbMixerFormatSelector.selectBest(
                candidates = candidates,
                targetSampleRateHz = targetSampleRateHz,
                targetBitDepth = targetBitDepth,
                allowBitPerfect = allowBitPerfect,
            )
            if (selection == null) {
                if (lastPreferredDeviceId == device.id && lastPreferredAttrKey != null) {
                    audioManager.clearPreferredMixerAttributes(mediaAudioAttributes, device)
                    lastPreferredAttrKey = null
                }
                return UsbMixerResult(
                    supportedFormats = formats,
                    hasBitPerfectOption = hasBitPerfect,
                    appliedMode = UsbMixerMode.SYSTEM_DEFAULT,
                    appliedSampleRateHz = 0,
                    requiresIntegerPcm = false,
                )
            }

            val chosenAttr = attrsList[selection.candidate.index]
            val attrKey = "${selection.candidate.encodingId}:${selection.candidate.sampleRateHz}:${selection.candidate.isBitPerfect}"
            val applied = if (lastPreferredDeviceId == device.id && lastPreferredAttrKey == attrKey) {
                true
            } else {
                audioManager.setPreferredMixerAttributes(mediaAudioAttributes, device, chosenAttr).also { ok ->
                    if (ok) {
                        lastPreferredDeviceId = device.id
                        lastPreferredAttrKey = attrKey
                    }
                }
            }
            Log.i(
                TAG,
                "setPreferredMixerAttributes(${selection.mode}, ${selection.candidate.encodingLabel}@${selection.candidate.sampleRateHz}Hz) -> $applied",
            )
            UsbMixerResult(
                supportedFormats = formats,
                hasBitPerfectOption = hasBitPerfect,
                appliedMode = if (applied) selection.mode else UsbMixerMode.SYSTEM_DEFAULT,
                appliedSampleRateHz = if (applied) selection.candidate.sampleRateHz else 0,
                requiresIntegerPcm = applied && selection.requiresIntegerPcm,
            )
        } catch (e: Exception) {
            Log.w(TAG, "USB mixer attributes inspection failed", e)
            UsbMixerResult(
                supportedFormats = emptyList(),
                hasBitPerfectOption = false,
                appliedMode = UsbMixerMode.SYSTEM_DEFAULT,
                appliedSampleRateHz = 0,
                requiresIntegerPcm = false,
            )
        }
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
