package com.example.core.ml

import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

enum class EngineType(val id: String, val displayName: String) {
    GEMMA4_LITERT("gemma4_litert", "Gemma 4 E4B-it"),
    GEMMA4_E2B_LITERT("gemma4_e2b_litert", "Gemma 4 E2B-it"),
    SMALL100_ONNX("small100_onnx", "SMaLL-100 INT8");

    companion object {
        fun fromId(id: String?): EngineType =
            entries.firstOrNull { it.id == id } ?: GEMMA4_LITERT
    }
}

/**
 * Facade [TranslationEngine] switching cleanly between Gemma 4 E4B-it (quality),
 * Gemma 4 E2B-it (fast LiteRT-LM), and SMaLL-100 INT8 (lightweight ONNX fallback),
 * exposing unified live [status] and [metrics] streams to all ViewModels.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SwitchingTranslationEngine(
    private val gemmaEngine: TranslationEngine,
    private val onnxEngine: TranslationEngine,
    private val gemmaMetrics: StateFlow<InferenceMetrics> = MutableStateFlow(InferenceMetrics()),
    private val onnxMetrics: StateFlow<InferenceMetrics> = MutableStateFlow(InferenceMetrics()),
    private val gemmaE2bEngine: TranslationEngine = gemmaEngine,
    private val gemmaE2bMetrics: StateFlow<InferenceMetrics> = gemmaMetrics,
    initialEngine: EngineType = EngineType.GEMMA4_LITERT,
    private val onPersistEngineType: (EngineType) -> Unit = {}
) : TranslationEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _selectedEngine = MutableStateFlow(initialEngine)
    val selectedEngine: StateFlow<EngineType> = _selectedEngine.asStateFlow()

    override val status: StateFlow<ModelStatus> = _selectedEngine
        .flatMapLatest { type -> engineFor(type).status }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = engineFor(initialEngine).status.value
        )

    val metrics: StateFlow<InferenceMetrics> = _selectedEngine
        .flatMapLatest { type -> metricsFor(type) }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = metricsFor(initialEngine).value
        )

    override fun isDirectionSupported(direction: TranslationDirection): Boolean =
        currentEngine().isDirectionSupported(direction)

    suspend fun selectEngine(type: EngineType, releasePrevious: Boolean = true) {
        val previous = _selectedEngine.value
        if (previous == type) return
        if (releasePrevious) {
            engineFor(previous).release()
        }
        _selectedEngine.value = type
        onPersistEngineType(type)
    }

    override suspend fun initialize(): Result<Unit> = currentEngine().initialize()

    override suspend fun translate(request: TranslationRequest): Result<TranslationResult> =
        currentEngine().translate(request)

    override suspend fun translateStreaming(
        request: TranslationRequest,
        onPartialText: (String) -> Unit
    ): Result<TranslationResult> = currentEngine().translateStreaming(request, onPartialText)

    override suspend fun release() {
        currentEngine().release()
    }

    private fun currentEngine(): TranslationEngine = engineFor(_selectedEngine.value)

    private fun engineFor(type: EngineType): TranslationEngine = when (type) {
        EngineType.GEMMA4_LITERT -> gemmaEngine
        EngineType.GEMMA4_E2B_LITERT -> gemmaE2bEngine
        EngineType.SMALL100_ONNX -> onnxEngine
    }

    private fun metricsFor(type: EngineType): StateFlow<InferenceMetrics> = when (type) {
        EngineType.GEMMA4_LITERT -> gemmaMetrics
        EngineType.GEMMA4_E2B_LITERT -> gemmaE2bMetrics
        EngineType.SMALL100_ONNX -> onnxMetrics
    }
}
