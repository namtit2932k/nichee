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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    private val persistMutex = Mutex()
    private val pendingWriteCount = AtomicInteger(0)
    private var dragPersistJob: Job? = null

    @Volatile
    private var latestSuppressedDataStorePair: Pair<EqualizerConfig, List<EqualizerPreset>>? = null

    init {
        viewModelScope.launch {
            combine(
                libraryPreferences.equalizerConfig,
                libraryPreferences.customEqualizerPresets,
            ) { config, customPresets ->
                config to customPresets
            }.collect { pair ->
                if (pendingWriteCount.get() > 0) {
                    latestSuppressedDataStorePair = pair
                    return@collect
                }
                latestSuppressedDataStorePair = null
                applyPersistedPair(pair)
            }
        }
    }

    private fun applyPersistedPair(pair: Pair<EqualizerConfig, List<EqualizerPreset>>) {
        val (persistedConfig, persistedPresets) = pair
        sinkController.updateConfig(persistedConfig)
        _uiState.value = EqualizerUiState(
            config = persistedConfig,
            builtInPresets = EqualizerPresets.builtIn,
            customPresets = persistedPresets,
        )
    }

    private fun finishPendingWrite() {
        if (pendingWriteCount.decrementAndGet() == 0) {
            val suppressed = latestSuppressedDataStorePair
            latestSuppressedDataStorePair = null
            if (suppressed != null &&
                (suppressed.first != _uiState.value.config || suppressed.second != _uiState.value.customPresets)
            ) {
                applyPersistedPair(suppressed)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        updateConfig(immediatePersist = true) { it.copy(enabled = enabled) }
    }

    fun setMode(mode: EqualizerMode) {
        updateConfig(immediatePersist = true) { it.copy(mode = mode) }
    }

    fun setBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        val snapped = if (kotlin.math.abs(clamped) < 0.03f) {
            0f
        } else {
            (clamped * 20f).roundToInt() / 20f // Crisp 5% increments (-100%..+100%)
        }
        updateConfig(immediatePersist = false) { current ->
            if (current.balance == snapped) return@updateConfig current
            current.copy(balance = snapped)
        }
    }

    fun setMonoEnabled(enabled: Boolean) {
        updateConfig(immediatePersist = true) { current ->
            if (current.monoEnabled == enabled) return@updateConfig current
            current.copy(monoEnabled = enabled)
        }
    }

    fun setPreampDb(preampDb: Float) {
        updateConfig(immediatePersist = false) { current ->
            if (current.mode == EqualizerMode.PARAMETRIC) {
                val rounded = roundTenthDb(preampDb, minDb = EqualizerDefaults.PARAMETRIC_MIN_PREAMP_DB)
                if (rounded == current.parametricPreampDb) return@updateConfig current
                current.copy(parametricPreampDb = rounded)
            } else {
                val rounded = roundTenthDb(preampDb)
                if (rounded == current.preampDb) return@updateConfig current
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
            val existing = current.bandGainsDb.getOrElse(bandIndex) { 0f }
            if (existing == rounded) return@updateConfig current
            val mutable = current.bandGainsDb.toMutableList()
            while (mutable.size < EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.size) mutable.add(0f)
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
        // Preset CRUD is serialized through persistMutex and NEVER cancelled by subsequent slider drags.
        enqueueCriticalPersist {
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
        enqueueCriticalPersist {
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
                parametricPreampDb = roundTenthDb(parsed.preampDb, minDb = EqualizerDefaults.PARAMETRIC_MIN_PREAMP_DB),
                parametricBands = parsed.bands,
            )
        }
        return true
    }

    private fun updateConfig(immediatePersist: Boolean, transform: (EqualizerConfig) -> EqualizerConfig) {
        val prev = _uiState.value.config
        val next = transform(prev)
        if (next == prev) return
        _uiState.value = _uiState.value.copy(config = next)
        sinkController.updateConfig(next)
        if (immediatePersist) {
            dragPersistJob?.cancel()
            enqueueCriticalPersist {
                libraryPreferences.setEqualizerConfig(next)
            }
        } else {
            scheduleDebouncedConfigPersist(next)
        }
    }

    private fun scheduleDebouncedConfigPersist(config: EqualizerConfig) {
        dragPersistJob?.cancel()
        dragPersistJob = viewModelScope.launch {
            pendingWriteCount.incrementAndGet()
            try {
                delay(DRAG_PERSIST_DEBOUNCE_MS)
                persistMutex.withLock {
                    libraryPreferences.setEqualizerConfig(config)
                }
                delay(60L)
            } finally {
                finishPendingWrite()
            }
        }
    }

    private fun enqueueCriticalPersist(block: suspend () -> Unit) {
        viewModelScope.launch {
            pendingWriteCount.incrementAndGet()
            try {
                persistMutex.withLock {
                    block()
                }
                delay(60L)
            } finally {
                finishPendingWrite()
            }
        }
    }

    private fun roundTenthDb(
        value: Float,
        minDb: Float = EqualizerDefaults.MIN_GAIN_DB,
        maxDb: Float = EqualizerDefaults.MAX_GAIN_DB,
    ): Float {
        val clamped = value.coerceIn(minDb, maxDb)
        return (clamped * 10f).roundToInt() / 10f
    }

    companion object {
        private const val DRAG_PERSIST_DEBOUNCE_MS = 220L
    }
}
