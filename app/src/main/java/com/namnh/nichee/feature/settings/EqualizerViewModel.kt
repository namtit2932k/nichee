package com.namnh.nichee.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.domain.AutoEqParser
import com.namnh.nichee.domain.EqualizerConfig
import com.namnh.nichee.domain.EqualizerDefaults
import com.namnh.nichee.domain.EqualizerMode
import com.namnh.nichee.domain.EqualizerPreset
import com.namnh.nichee.domain.EqualizerPresets
import com.namnh.nichee.playback.EqualizerSinkController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class EqualizerUiState(
    val config: EqualizerConfig = EqualizerConfig(),
    val builtInPresets: List<EqualizerPreset> = EqualizerPresets.builtIn,
    val customPresets: List<EqualizerPreset> = emptyList(),
)

class EqualizerViewModel(
    private val libraryPreferences: LibraryPreferences,
    private val sinkController: EqualizerSinkController = EqualizerSinkController(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(EqualizerUiState())
    val uiState: StateFlow<EqualizerUiState> = _uiState.asStateFlow()

    private var persistJob: Job? = null
    @Volatile
    private var localWriteInFlight: Boolean = false

    init {
        viewModelScope.launch {
            combine(
                libraryPreferences.equalizerConfig,
                libraryPreferences.customEqualizerPresets,
            ) { config, customPresets ->
                config to customPresets
            }.collect { (persistedConfig, persistedPresets) ->
                if (localWriteInFlight) return@collect
                sinkController.updateConfig(persistedConfig)
                _uiState.value = EqualizerUiState(
                    config = persistedConfig,
                    builtInPresets = EqualizerPresets.builtIn,
                    customPresets = persistedPresets,
                )
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        updateConfig(immediatePersist = true) { it.copy(enabled = enabled) }
    }

    fun setMode(mode: EqualizerMode) {
        updateConfig(immediatePersist = true) { it.copy(mode = mode) }
    }

    fun setPreampDb(preampDb: Float) {
        val rounded = roundTenthDb(preampDb)
        updateConfig(immediatePersist = false) { current ->
            if (current.mode == EqualizerMode.PARAMETRIC) {
                current.copy(parametricPreampDb = rounded)
            } else {
                current.copy(
                    preampDb = rounded,
                    activePresetId = EqualizerPresets.CUSTOM_ID,
                )
            }
        }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        val rounded = roundTenthDb(gainDb)
        updateConfig(immediatePersist = false) { current ->
            if (bandIndex !in EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.indices) return@updateConfig current
            val mutable = current.bandGainsDb.toMutableList()
            while (mutable.size < EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.size) mutable.add(0f)
            if (mutable[bandIndex] == rounded && current.activePresetId == EqualizerPresets.CUSTOM_ID) {
                return@updateConfig current
            }
            mutable[bandIndex] = rounded
            current.copy(
                mode = EqualizerMode.GRAPHIC_10_BAND,
                bandGainsDb = mutable,
                activePresetId = EqualizerPresets.CUSTOM_ID,
            )
        }
    }

    fun applyPreset(preset: EqualizerPreset) {
        updateConfig(immediatePersist = true) { current ->
            if (!current.enabled) return@updateConfig current
            current.copy(
                mode = EqualizerMode.GRAPHIC_10_BAND,
                preampDb = preset.preampDb,
                bandGainsDb = preset.bandGainsDb,
                activePresetId = preset.id,
            )
        }
    }

    fun resetFlat() {
        updateConfig(immediatePersist = true) { current ->
            if (current.mode == EqualizerMode.PARAMETRIC) {
                current.copy(
                    parametricPreampDb = 0f,
                    parametricBands = emptyList(),
                    parametricProfileName = "",
                    mode = EqualizerMode.GRAPHIC_10_BAND,
                )
            } else {
                current.copy(
                    preampDb = 0f,
                    bandGainsDb = EqualizerDefaults.FLAT_BANDS,
                    activePresetId = EqualizerPresets.FLAT_ID,
                )
            }
        }
    }

    fun saveCustomPreset(name: String): Boolean {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return false
        val current = _uiState.value.config
        val id = "custom_${System.currentTimeMillis()}"
        val preset = EqualizerPreset(
            id = id,
            name = cleanName,
            isBuiltIn = false,
            mode = EqualizerMode.GRAPHIC_10_BAND,
            preampDb = current.preampDb,
            bandGainsDb = current.bandGainsDb,
        )
        val updatedConfig = current.copy(activePresetId = id)
        val updatedList = listOf(preset) + _uiState.value.customPresets.filterNot { it.id == id }
        _uiState.value = _uiState.value.copy(
            config = updatedConfig,
            customPresets = updatedList,
        )
        sinkController.updateConfig(updatedConfig)
        runAtomicPersist {
            libraryPreferences.saveCustomEqualizerPreset(preset, activateConfig = updatedConfig)
        }
        return true
    }

    fun deleteCustomPreset(presetId: String) {
        val current = _uiState.value.config
        val nextConfig = if (current.activePresetId == presetId) {
            current.copy(activePresetId = EqualizerPresets.CUSTOM_ID)
        } else {
            current
        }
        _uiState.value = _uiState.value.copy(
            config = nextConfig,
            customPresets = _uiState.value.customPresets.filterNot { it.id == presetId },
        )
        if (nextConfig != current) {
            sinkController.updateConfig(nextConfig)
        }
        runAtomicPersist {
            libraryPreferences.deleteCustomEqualizerPreset(
                presetId = presetId,
                updatedConfig = if (nextConfig != current) nextConfig else null,
            )
        }
    }

    fun importAutoEqText(rawText: String, fileName: String): Boolean {
        val parsed = AutoEqParser.parse(rawText = rawText, fallbackName = fileName) ?: return false
        updateConfig(immediatePersist = true) { current ->
            current.copy(
                enabled = true,
                mode = EqualizerMode.PARAMETRIC,
                parametricProfileName = parsed.name,
                parametricPreampDb = roundTenthDb(parsed.preampDb),
                parametricBands = parsed.bands,
            )
        }
        return true
    }

    private fun updateConfig(
        immediatePersist: Boolean,
        transform: (EqualizerConfig) -> EqualizerConfig,
    ) {
        val prev = _uiState.value.config
        val next = transform(prev)
        if (next == prev) return
        _uiState.value = _uiState.value.copy(config = next)
        sinkController.updateConfig(next)
        val delayMs = if (immediatePersist) 0L else DRAG_PERSIST_DEBOUNCE_MS
        runAtomicPersist(delayMs = delayMs) {
            libraryPreferences.setEqualizerConfig(next)
        }
    }

    private fun runAtomicPersist(delayMs: Long = 0L, block: suspend () -> Unit) {
        localWriteInFlight = true
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            block()
            delay(80L)
            localWriteInFlight = false
        }
    }

    private fun roundTenthDb(value: Float): Float {
        val clamped = value.coerceIn(EqualizerDefaults.MIN_GAIN_DB, EqualizerDefaults.MAX_GAIN_DB)
        return (clamped * 10f).roundToInt() / 10f
    }

    companion object {
        private const val DRAG_PERSIST_DEBOUNCE_MS = 220L
    }
}
