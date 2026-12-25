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
import com.google.ai.edge.litertlm.ThinkingConfig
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
    private val modelManager: LiteRtModelManager,
    private val modelSpec: LiteRtModelSpec = RemoteModelCatalog.GEMMA_4_E4B_IT
) : TranslationEngine {

    private val engineExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "lisan-litertlm-${modelSpec.id}").apply { isDaemon = true }
    }
    private val engineDispatcher = engineExecutor.asCoroutineDispatcher()
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var loadedModelPath: String? = null
    private var loadedBackendMode: LiteRtBackendMode? = null
    private var activeModelVersion: String = modelSpec.version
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
                    var gpuError: Throwable? = null
                    val gpuAttempt = try {
                        tryInitEngine(modelFile.absolutePath, cachePath, Backend.GPU())
                    } catch (err: Throwable) {
                        gpuError = err
                        null
                    }
                    if (gpuAttempt != null) {
                        gpuAttempt to "LiteRT-LM GPU (OpenCL)"
                    } else {
                        try {
                            val cpuEngine = tryInitEngine(modelFile.absolutePath, cachePath, Backend.CPU())
                            cpuEngine to "LiteRT-LM CPU (Fallback)"
                        } catch (cpuErr: Throwable) {
                            val detail = buildString {
                                append("GPU failed: ")
                                append(gpuError?.message?.lineSequence()?.lastOrNull()?.trim() ?: gpuError?.javaClass?.simpleName ?: "unknown")
                                append(" | CPU failed: ")
                                append(cpuErr.message?.trim() ?: cpuErr.javaClass.simpleName)
                            }
                            throw IllegalStateException(detail, cpuErr)
                        }
                    }
                } else {
                    val cpuEngine = tryInitEngine(modelFile.absolutePath, cachePath, Backend.CPU())
                    cpuEngine to "LiteRT-LM CPU"
                }

                val meta = modelManager.getActiveModelInfo()
                activeModelVersion = meta?.version ?: modelSpec.version
                val displayName = meta?.displayName ?: modelSpec.displayName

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
        executeTranslation(request = request, onPartialText = null)

    override suspend fun translateStreaming(
        request: TranslationRequest,
        onPartialText: (String) -> Unit
    ): Result<TranslationResult> = executeTranslation(request = request, onPartialText = onPartialText)

    private suspend fun executeTranslation(
        request: TranslationRequest,
        onPartialText: ((String) -> Unit)?
    ): Result<TranslationResult> =
        withContext(engineDispatcher) {
            mutex.withLock {
                val activeEngine = engine
                    ?: return@withLock Result.failure(
                        IllegalStateException("${modelSpec.displayName} is not initialized yet. Open Models to download or initialize it.")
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
                val dynamicMaxOutput = (request.text.length * 2 + 128).coerceIn(192, 1536)

                var conversation: Conversation? = null
                try {
                    val config = ConversationConfig(
                        systemInstruction = Contents.of(systemPrompt),
                        // Deterministic greedy decoding avoids top-K/top-P overhead during translation.
                        samplerConfig = SamplerConfig(
                            topK = 1,
                            topP = 1.0,
                            temperature = 0.0
                        ),
                        // Disable hidden reasoning/thought tokens for dramatically faster translation.
                        thinkingConfig = ThinkingConfig(
                            enableThinking = false,
                            thinkingTokenBudget = 0
                        ),
                        maxOutputToken = dynamicMaxOutput
                    )
                    conversation = activeEngine.createConversation(config)
                    val outputBuilder = StringBuilder()
                    var lastEmitMs = 0L

                    conversation.sendMessageAsync(userPrompt).collect { chunk ->
                        outputBuilder.append(chunk.toString())
                        if (onPartialText != null) {
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= STREAM_EMIT_INTERVAL_MS) {
                                lastEmitMs = now
                                val partial = GemmaTranslationPromptBuilder.cleanModelOutput(outputBuilder.toString())
                                if (partial.isNotEmpty()) {
                                    onPartialText(partial)
                                }
                            }
                        }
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
            maxNumTokens = DEFAULT_MAX_NUM_TOKENS,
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
        private const val DEFAULT_MAX_NUM_TOKENS = 2048
        private const val STREAM_EMIT_INTERVAL_MS = 60L
    }
}
