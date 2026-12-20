package com.namnh.nichee.playback

/**
 * Pure-Kotlin caller authorization policy for [PlaybackService] (`MediaLibraryService`).
 *
 * Keeps basic playback transport controls working for system/OEM controllers while ensuring
 * untrusted third-party apps cannot read the user's library/history (`S-02`), invoke internal
 * widget commands, or inject arbitrary external URIs into ExoPlayer.
 */
enum class MediaCallerTrust {
    SELF,
    TRUSTED_SYSTEM_OR_AUTO,
    UNTRUSTED,
}

object MediaCallerAccessPolicy {
    const val ANDROID_SYSTEM_UID: Int = 1000

    fun classifyCaller(
        callerUid: Int,
        myUid: Int,
        isMediaNotificationController: Boolean,
        isAutomotiveController: Boolean,
        isAutoCompanionController: Boolean,
        isPlatformTrusted: Boolean,
    ): MediaCallerTrust = when {
        callerUid == myUid -> MediaCallerTrust.SELF
        isMediaNotificationController ||
            isAutomotiveController ||
            isAutoCompanionController ||
            isPlatformTrusted ||
            callerUid == ANDROID_SYSTEM_UID -> MediaCallerTrust.TRUSTED_SYSTEM_OR_AUTO
        else -> MediaCallerTrust.UNTRUSTED
    }

    fun canBrowseLibrary(trust: MediaCallerTrust): Boolean =
        trust == MediaCallerTrust.SELF || trust == MediaCallerTrust.TRUSTED_SYSTEM_OR_AUTO

    fun canUseInternalWidgetCommands(trust: MediaCallerTrust): Boolean =
        trust == MediaCallerTrust.SELF

    fun canPassDirectMediaUris(trust: MediaCallerTrust): Boolean =
        trust == MediaCallerTrust.SELF
}
