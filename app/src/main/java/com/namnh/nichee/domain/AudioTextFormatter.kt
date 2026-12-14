package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import java.util.Locale

object AudioTextFormatter {

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return buildString(8) {
            if (hours > 0L) {
                append(hours).append(':')
                if (minutes < 10L) append('0')
                append(minutes).append(':')
            } else {
                append(minutes).append(':')
            }
            if (seconds < 10L) append('0')
            append(seconds)
        }
    }

    fun formatSampleRateKhz(sampleRateHz: Int): String {
        if (sampleRateHz <= 0) return ""
        val khz = sampleRateHz / 1000.0
        return if (sampleRateHz % 1000 == 0) {
            "${sampleRateHz / 1000} kHz"
        } else {
            String.format(Locale.US, "%.1f kHz", khz)
        }
    }

    /**
     * Formats the Now Playing technical line: e.g. "FLAC · 24 bit · 96 kHz · 2840 kbps"
     */
    fun formatTechnicalLine(track: Track): String {
        val parts = ArrayList<String>(4)
        if (track.formatLabel.isNotBlank()) parts.add(track.formatLabel)
        if (track.bitDepth > 0) parts.add("${track.bitDepth} bit")
        if (track.sampleRateHz > 0) parts.add(formatSampleRateKhz(track.sampleRateHz))
        if (track.bitrateKbps > 0) parts.add("${track.bitrateKbps} kbps")
        return parts.joinToString(" · ")
    }

    /**
     * Formats a compact row format badge (e.g. "FLAC · 24 bit" or "MP3").
     */
    fun formatTrackFormatBadge(track: Track): String = buildString {
        append(track.formatLabel)
        if (track.bitDepth > 0) append(" · ${track.bitDepth} bit")
    }

    /**
     * Joins artist and album consistently across Library, Search, and Now Playing.
     */
    fun formatTrackSubtitle(
        track: Track,
        unknownArtist: String,
        separator: String = " - ",
    ): String {
        val artist = track.effectiveArtist
        val album = track.album
        val hasArtist = artist.isNotBlank()
        val hasAlbum = album.isNotBlank()
        return when {
            hasArtist && hasAlbum -> "$artist$separator$album"
            hasArtist -> artist
            hasAlbum -> album
            else -> unknownArtist
        }
    }
}
