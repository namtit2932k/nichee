package com.namnh.nichee.domain

data class ParsedAutoEqProfile(
    val name: String,
    val preampDb: Float,
    val bands: List<EqualizerBand>,
)

/**
 * Pure Kotlin parser for standard AutoEQ / EqualizerAPO ParametricEQ `.txt` profiles:
 *   Preamp: -6.2 dB
 *   Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70
 *   Filter 2: ON PK Fc 195 Hz Gain -2.1 dB Q 1.40
 *   Filter 3: ON HSC Fc 10000 Hz Gain -1.8 dB Q 0.70
 */
object AutoEqParser {

    private val preampRegex = Regex("""(?i)^\s*Preamp\s*:\s*([+-]?\d+(?:\.\d+)?)\s*dB""")
    private val filterRegex = Regex(
        """(?i)^\s*Filter\s+\d+\s*:\s*(ON|OFF)\s+(PK|LSC|LS|HSC|HS)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+([+-]?\d+(?:\.\d+)?)\s*dB(?:\s+Q\s+(\d+(?:\.\d+)?))?""",
    )

    fun parse(rawText: String, fallbackName: String = "AutoEQ"): ParsedAutoEqProfile? {
        if (rawText.isBlank()) return null
        var preampDb = 0f
        val bands = ArrayList<EqualizerBand>()

        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach

            preampRegex.find(line)?.let { match ->
                val value = match.groupValues[1].toFloatOrNull()
                if (value != null) {
                    preampDb = value.coerceIn(-20f, 12f)
                }
                return@forEach
            }

            filterRegex.find(line)?.let { match ->
                val state = match.groupValues[1]
                if (!state.equals("ON", ignoreCase = true)) return@forEach

                val typeToken = match.groupValues[2].uppercase()
                val type = when (typeToken) {
                    "LSC", "LS" -> BiquadFilterType.LOW_SHELF
                    "HSC", "HS" -> BiquadFilterType.HIGH_SHELF
                    else -> BiquadFilterType.PEAKING
                }
                val freq = match.groupValues[3].toDoubleOrNull()?.coerceIn(10.0, 24_000.0) ?: return@forEach
                val gain = match.groupValues[4].toFloatOrNull()?.coerceIn(-20f, 20f) ?: return@forEach
                val defaultQ = if (type == BiquadFilterType.PEAKING) {
                    EqualizerDefaults.GRAPHIC_Q
                } else {
                    EqualizerDefaults.SHELF_Q
                }
                val q = match.groupValues[5].toDoubleOrNull()?.coerceIn(0.1, 18.0) ?: defaultQ

                bands.add(
                    EqualizerBand(
                        frequencyHz = freq,
                        gainDb = gain,
                        q = q,
                        type = type,
                    ),
                )
            }
        }

        if (bands.isEmpty()) return null
        val cleanName = fallbackName
            .substringBeforeLast('.')
            .replace("ParametricEQ", "", ignoreCase = true)
            .trim(' ', '-', '_')
            .ifBlank { "AutoEQ" }

        return ParsedAutoEqProfile(
            name = cleanName,
            preampDb = preampDb,
            bands = bands,
        )
    }
}
