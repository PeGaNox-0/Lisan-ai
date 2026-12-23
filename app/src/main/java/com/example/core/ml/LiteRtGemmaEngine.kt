package com.example.core.ml

import android.content.Context
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationResult
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * On-device Gemma 4 E4B-it translation engine backed by Google AI Edge LiteRT-LM (`.litertlm`).
 *
 * Strictly follows LiteRT-LM Android lifecycle guidelines:
 * - All native `Engine` / `Conversation` calls execute on a dedicated single-thread executor.
 * - Uses `cacheDir` so compiled GPU/runtime programs persist across launches.
 * - Falls back cleanly from `Backend.GPU()` to `Backend.CPU()` without closing failed engines.
 * - Creates a fresh `Conversation` per translation so history never leaks across requests.
 */
class LiteRtGemmaEngine(
    private val context: Context,
    private val modelManager: LiteRtModelManager
) : TranslationEngine {

    private val engineExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "lisan-litertlm-engine").apply { isDaemon = true }
    }
    private val engineDispatcher = engineExecutor.asCoroutineDispatcher()
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var loadedModelPath: String? = null
    private var loadedBackendMode: LiteRtBackendMode? = null
    private var activeModelVersion: String = RemoteModelCatalog.GEMMA_4_E4B_IT.version
    private var activeBackendLabel: String = "Unloaded"

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _backendMode = MutableStateFlow(
        LiteRtBackendMode.fromId(prefs.getString(KEY_BACKEND_MODE, LiteRtBackendMode.AUTO_GPU_CPU.id))
    )
    val backendMode: StateFlow<LiteRtBackendMode> = _backendMode.asStateFlow()

    private val _status = MutableStateFlow<ModelStatus>(ModelStatus.NotBundled)
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    private val _metrics = MutableStateFlow(InferenceMetrics(activeProvider = "LiteRT-LM (Unloaded)"))
    val metrics: StateFlow<InferenceMetrics> = _metrics.asStateFlow()

    override fun isDirectionSupported(direction: TranslationDirection): Boolean =
        direction in TranslationDirection.ALL_INITIAL_DIRECTIONS

    fun setBackendMode(mode: LiteRtBackendMode) {
        _backendMode.value = mode
        prefs.edit().putString(KEY_BACKEND_MODE, mode.id).apply()
    }

    override suspend fun initialize(): Result<Unit> = withContext(engineDispatcher) {
        mutex.withLock {
            runCatching {
                val modelFile = modelManager.resolveActiveModelFile()
                if (modelFile == null) {
                    releaseLocked()
                    _status.value = ModelStatus.NotBundled
                    _metrics.value = _metrics.value.copy(activeProvider = "LiteRT-LM (Not Downloaded)")
                    return@runCatching
                }

                val requestedMode = _backendMode.value
                if (engine != null &&
                    loadedModelPath == modelFile.absolutePath &&
                    loadedBackendMode == requestedMode
                ) {
                    return@runCatching
                }

                releaseLocked()
                _status.value = ModelStatus.Initializing
                val startMs = System.currentTimeMillis()
                val cachePath = context.cacheDir.path

                val (initializedEngine, providerLabel) = if (requestedMode == LiteRtBackendMode.AUTO_GPU_CPU) {
                    try {
                        val gpuEngine = tryInitEngine(modelFile.absolutePath, cachePath, Backend.GPU())
                        gpuEngine to "LiteRT-LM GPU (OpenCL)"
                    } catch (_: Throwable) {
                        val cpuEngine = tryInitEngine(modelFile.absolutePath, cachePath, Backend.CPU())
                        cpuEngine to "LiteRT-LM CPU (Fallback)"
                    }
                } else {
                    val cpuEngine = tryInitEngine(modelFile.absolutePath, cachePath, Backend.CPU())
                    cpuEngine to "LiteRT-LM CPU"
                }

                val meta = modelManager.getActiveModelInfo()
                activeModelVersion = meta?.version ?: RemoteModelCatalog.GEMMA_4_E4B_IT.version
                val displayName = meta?.displayName ?: RemoteModelCatalog.GEMMA_4_E4B_IT.displayName

                engine = initializedEngine
                loadedModelPath = modelFile.absolutePath
                loadedBackendMode = requestedMode
                activeBackendLabel = providerLabel

                val initMs = System.currentTimeMillis() - startMs
                _metrics.value = _metrics.value.copy(
                    initTimeMs = initMs,
                    activeProvider = providerLabel
                )
                _status.value = ModelStatus.Ready(
                    modelName = displayName,
                    version = activeModelVersion
                )
            }.onFailure { error ->
                releaseLocked()
                val message = error.message?.takeIf { it.isNotBlank() }
                    ?: "Failed to initialize LiteRT-LM Gemma 4 engine."
                _status.value = ModelStatus.Error(message)
                _metrics.value = _metrics.value.copy(activeProvider = "LiteRT-LM (Error)")
            }
        }
    }

    override suspend fun translate(request: TranslationRequest): Result<TranslationResult> =
        withContext(engineDispatcher) {
            mutex.withLock {
                val activeEngine = engine
                    ?: return@withLock Result.failure(
                        IllegalStateException("Gemma 4 E4B-it is not initialized yet. Open Models to download or initialize it.")
                    )

                if (!isDirectionSupported(request.direction)) {
                    return@withLock Result.failure(
                        IllegalArgumentException("Unsupported language direction: ${request.direction.label}")
                    )
                }

                val startMs = System.currentTimeMillis()
                val systemPrompt = GemmaTranslationPromptBuilder.buildSystemInstruction(
                    domain = request.domain,
                    source = request.direction.source,
                    target = request.direction.target
                )
                val userPrompt = GemmaTranslationPromptBuilder.buildUserPrompt(request)

                var conversation: Conversation? = null
                try {
                    val config = ConversationConfig(
                        systemInstruction = Contents.of(systemPrompt),
                        samplerConfig = SamplerConfig(
                            topK = 10,
                            topP = 0.9,
                            temperature = 0.2
                        )
                    )
                    conversation = activeEngine.createConversation(config)
                    val outputBuilder = StringBuilder()

                    conversation.sendMessageAsync(userPrompt).collect { chunk ->
                        outputBuilder.append(chunk.toString())
                    }

                    val cleaned = GemmaTranslationPromptBuilder.cleanModelOutput(outputBuilder.toString())
                    val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    val approxTokens = estimateTokenCount(cleaned)

                    _metrics.value = _metrics.value.copy(
                        lastLatencyMs = elapsedMs,
                        lastTokensGenerated = approxTokens,
                        lastChunksProcessed = 1,
                        activeProvider = activeBackendLabel
                    )

                    Result.success(
                        TranslationResult(
                            sourceText = request.text,
                            translatedText = cleaned,
                            direction = request.direction,
                            domain = request.domain,
                            latencyMs = elapsedMs,
                            modelVersion = activeModelVersion
                        )
                    )
                } catch (cancel: CancellationException) {
                    withContext(NonCancellable) {
                        runCatching { conversation?.cancelProcess() }
                    }
                    throw cancel
                } catch (error: Throwable) {
                    Result.failure(error)
                } finally {
                    withContext(NonCancellable) {
                        runCatching { conversation?.close() }
                        conversation = null
                    }
                }
            }
        }

    override suspend fun release() = withContext(engineDispatcher) {
        mutex.withLock {
            releaseLocked()
            _status.value = ModelStatus.NotBundled
            _metrics.value = _metrics.value.copy(activeProvider = "LiteRT-LM (Unloaded)")
        }
    }

    private fun tryInitEngine(modelPath: String, cachePath: String, backend: Backend): Engine {
        val config = EngineConfig(
            modelPath = modelPath,
            backend = backend,
            cacheDir = cachePath
        )
        val candidate = Engine(config)
        // Store / return only after initialize() succeeds; never close an engine whose initialize() threw.
        candidate.initialize()
        return candidate
    }

    private fun releaseLocked() {
        val toClose = engine
        engine = null
        loadedModelPath = null
        loadedBackendMode = null
        if (toClose != null) {
            runCatching { toClose.close() }
        }
    }

    private fun estimateTokenCount(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        // Rough approximation for multilingual tokens/second telemetry display.
        return maxOf(1, (trimmed.length / 3.5).toInt())
    }

    companion object {
        private const val PREFS_NAME = "lisan_engine_prefs"
        private const val KEY_BACKEND_MODE = "litert_backend_mode"
    }
}
