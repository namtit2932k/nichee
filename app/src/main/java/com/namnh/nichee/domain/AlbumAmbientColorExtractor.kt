package com.namnh.nichee.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shaped two-tone atmospheric glow palette derived from an album cover.
 * Both colors are full-opacity ARGB ints tuned for contrast safety on either dark or light surfaces;
 * the UI applies radial/vertical alpha stops on top.
 */
data class AlbumAmbientPalette(val primaryGlowArgb: Int, val secondaryGlowArgb: Int)

/**
 * Pure-Kotlin vibrant dominant color extractor for album artwork (zero Android/Palette dependency).
 *
 * Uses a 24-bin hue histogram weighted by saturation and luminance so colorful covers yield a
 * rich, musical hue instead of a muddy RGB average, while monochrome/grayscale covers return
 * `null` so the active theme's native glow takes over cleanly.
 */
object AlbumAmbientColorExtractor {

    private const val HUE_BINS = 24
    private const val MIN_COLORFUL_PIXEL_RATIO = 0.035f

    /**
     * Extracts a representative vibrant ARGB color (`0xFFRRGGBB`) from [argbPixels], or `null`
     * when the image is predominantly grayscale, too dark, or empty.
     */
    fun extractDominantAccentArgb(argbPixels: IntArray): Int? {
        if (argbPixels.isEmpty()) return null

        val binWeight = DoubleArray(HUE_BINS)
        val binR = DoubleArray(HUE_BINS)
        val binG = DoubleArray(HUE_BINS)
        val binB = DoubleArray(HUE_BINS)
        var opaqueCount = 0
        var colorfulCount = 0

        for (px in argbPixels) {
            val a = (px ushr 24) and 0xFF
            if (a < 128) continue
            opaqueCount++

            val r = ((px ushr 16) and 0xFF) / 255.0
            val g = ((px ushr 8) and 0xFF) / 255.0
            val b = (px and 0xFF) / 255.0

            val cMax = max(r, max(g, b))
            val cMin = min(r, min(g, b))
            val delta = cMax - cMin
            val v = cMax
            val s = if (cMax <= 1e-6) 0.0 else delta / cMax

            // Skip near-black, pure white highlights, and desaturated grays
            if (v < 0.13 || (v > 0.96 && s < 0.10) || s < 0.14 || delta <= 1e-5) continue
            colorfulCount++

            val rawHue = when (cMax) {
                r -> 60.0 * (((g - b) / delta) % 6.0)
                g -> 60.0 * (((b - r) / delta) + 2.0)
                else -> 60.0 * (((r - g) / delta) + 4.0)
            }
            val hue = if (rawHue < 0.0) rawHue + 360.0 else rawHue
            val bin = ((hue / 360.0) * HUE_BINS).toInt().coerceIn(0, HUE_BINS - 1)

            // Favor vivid mid-bright tones over dark mud or blown-out pastels
            val midBrightnessBonus = 1.0 - abs(v - 0.62) * 0.65
            val weight = (0.30 + s * s) * midBrightnessBonus.coerceAtLeast(0.25)

            binWeight[bin] += weight
            binR[bin] += r * weight
            binG[bin] += g * weight
            binB[bin] += b * weight
        }

        if (opaqueCount == 0) return null
        if (colorfulCount.toFloat() / opaqueCount.toFloat() < MIN_COLORFUL_PIXEL_RATIO) return null

        var bestBin = -1
        var bestScore = 0.0
        for (i in 0 until HUE_BINS) {
            // Slight neighborhood blend keeps adjacent hues cohesive without muddying opposite hues
            val prev = (i + HUE_BINS - 1) % HUE_BINS
            val next = (i + 1) % HUE_BINS
            val score = binWeight[i] + 0.25 * (binWeight[prev] + binWeight[next])
            if (score > bestScore && binWeight[i] > 0.0) {
                bestScore = score
                bestBin = i
            }
        }
        if (bestBin < 0 || binWeight[bestBin] <= 0.0) return null

        val w = binWeight[bestBin]
        val avgR = (binR[bestBin] / w * 255.0).roundToInt().coerceIn(0, 255)
        val avgG = (binG[bestBin] / w * 255.0).roundToInt().coerceIn(0, 255)
        val avgB = (binB[bestBin] / w * 255.0).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
    }

    /**
     * Shapes a raw extracted ARGB color into a contrast-safe atmospheric palette for
     * Now Playing & Lyrics backgrounds in either Dark or Light themes.
     */
    fun shapeForTheme(accentArgb: Int, isDarkTheme: Boolean): AlbumAmbientPalette {
        val (h, s, v) = rgbToHsv(accentArgb)
        return if (isDarkTheme) {
            val primaryS = s.coerceIn(0.42, 0.76)
            val primaryV = v.coerceIn(0.34, 0.50)
            val secondaryS = (primaryS * 0.88).coerceIn(0.30, 0.68)
            val secondaryV = (primaryV * 0.62).coerceIn(0.18, 0.32)
            AlbumAmbientPalette(
                primaryGlowArgb = hsvToArgb(h, primaryS, primaryV),
                secondaryGlowArgb = hsvToArgb(h, secondaryS, secondaryV),
            )
        } else {
            val primaryS = s.coerceIn(0.18, 0.38)
            val primaryV = 0.94
            val secondaryS = (primaryS * 0.65).coerceIn(0.12, 0.28)
            val secondaryV = 0.97
            AlbumAmbientPalette(
                primaryGlowArgb = hsvToArgb(h, primaryS, primaryV),
                secondaryGlowArgb = hsvToArgb(h, secondaryS, secondaryV),
            )
        }
    }

    internal fun rgbToHsv(argb: Int): Triple<Double, Double, Double> {
        val r = ((argb ushr 16) and 0xFF) / 255.0
        val g = ((argb ushr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin
        val h = when {
            delta <= 1e-6 -> 0.0
            cMax == r -> 60.0 * (((g - b) / delta) % 6.0)
            cMax == g -> 60.0 * (((b - r) / delta) + 2.0)
            else -> 60.0 * (((r - g) / delta) + 4.0)
        }.let { if (it < 0.0) it + 360.0 else it }
        val s = if (cMax <= 1e-6) 0.0 else delta / cMax
        return Triple(h, s, cMax)
    }

    internal fun hsvToArgb(hue: Double, sat: Double, value: Double): Int {
        val h = ((hue % 360.0) + 360.0) % 360.0
        val s = sat.coerceIn(0.0, 1.0)
        val v = value.coerceIn(0.0, 1.0)
        val c = v * s
        val x = c * (1.0 - abs(((h / 60.0) % 2.0) - 1.0))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60.0 -> Triple(c, x, 0.0)
            h < 120.0 -> Triple(x, c, 0.0)
            h < 180.0 -> Triple(0.0, c, x)
            h < 240.0 -> Triple(0.0, x, c)
            h < 300.0 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val r = ((r1 + m) * 255.0).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255.0).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255.0).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
