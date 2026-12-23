package com.example.core.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Real offline ONNX Runtime encoder-decoder translation engine for SMaLL-100 / M2M-100 models.
 *
 * - Runs completely locally on CPU (with optional XNNPACK execution provider when supported).
 * - Enforces single concurrent inference via [sessionMutex] to prevent OOM on mid-range devices.
 * - Closes all native tensors and sessions deterministically.
 */
class OnnxTranslationEngine(
    private val modelManager: OnnxModelManager
) : TranslationEngine {

    private val sessionMutex = Mutex()
    private var ortEnv: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null
    private var tokenizer: Small100Tokenizer? = null
    private var activeSpec: ModelPackageSpec? = null

    private val _status = MutableStateFlow<ModelStatus>(ModelStatus.NotBundled)
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    private val _metrics = MutableStateFlow(InferenceMetrics())
    val metrics: StateFlow<InferenceMetrics> = _metrics.asStateFlow()

    override fun isDirectionSupported(direction: TranslationDirection): Boolean =
        direction in TranslationDirection.ALL_INITIAL_DIRECTIONS

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            runCatching {
                val startMs = System.currentTimeMillis()
                _status.value = ModelStatus.Initializing

                val pkg = modelManager.resolveActivePackage()
                if (pkg == null) {
                    _status.value = ModelStatus.NotBundled
                    return@runCatching
                }

                releaseLocked()

                val loadedTokenizer = Small100Tokenizer.loadFromFile(pkg.vocabFile, pkg.spec)
                val env = OrtEnvironment.getEnvironment()
                var activeProvider = "CPU"

                val options = OrtSession.SessionOptions().apply {
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    val threadCount = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
                    setIntraOpNumThreads(threadCount)
                    try {
                        addXnnpack(mapOf("intra_op_num_threads" to threadCount.toString()))
                        activeProvider = "CPU + XNNPACK"
                    } catch (_: Throwable) {
                        activeProvider = "CPU"
                    }
                }

                val encSession = options.use { sessionOptions ->
                    env.createSession(pkg.encoderFile.absolutePath, sessionOptions)
                }

                val decOptions = OrtSession.SessionOptions().apply {
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    val threadCount = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
                    setIntraOpNumThreads(threadCount)
                    try {
                        addXnnpack(mapOf("intra_op_num_threads" to threadCount.toString()))
                    } catch (_: Throwable) {
                        // Fall back cleanly to CPU execution provider.
                    }
                }

                val decSession = try {
                    decOptions.use { sessionOptions ->
                        env.createSession(pkg.decoderFile.absolutePath, sessionOptions)
                    }
                } catch (e: Throwable) {
                    encSession.close()
                    throw e
                }

                ortEnv = env
                encoderSession = encSession
                decoderSession = decSession
                tokenizer = loadedTokenizer
                activeSpec = pkg.spec

                val initMs = System.currentTimeMillis() - startMs
                _metrics.value = _metrics.value.copy(
                    initTimeMs = initMs,
                    activeProvider = activeProvider
                )
                _status.value = ModelStatus.Ready(
                    modelName = pkg.spec.displayName,
                    version = pkg.spec.version
                )
            }.onFailure { error ->
                releaseLocked()
                _status.value = ModelStatus.Error(
                    error.message ?: "Failed to initialize ONNX Runtime session"
                )
            }
        }
    }

    override suspend fun translate(request: TranslationRequest): Result<TranslationResult> =
        withContext(Dispatchers.Default) {
            sessionMutex.withLock {
                runCatching {
                    val env = ortEnv
                    val encSession = encoderSession
                    val decSession = decoderSession
                    val tok = tokenizer
                    val spec = activeSpec

                    if (env == null || encSession == null || decSession == null || tok == null || spec == null) {
                        throw IllegalStateException("Translation model is not initialized.")
                    }
                    require(isDirectionSupported(request.direction)) {
                        "Unsupported language direction: ${request.direction.label}"
                    }

                    val startMs = System.currentTimeMillis()
                    val paragraphs = TextSegmenter.segmentIntoParagraphs(request.text)
                    var totalGeneratedTokens = 0
                    var totalChunks = 0

                    val translatedParagraphs = paragraphs.map { paragraph ->
                        paragraph.segments.map { segment ->
                            currentCoroutineContext().ensureActive()
                            totalChunks++
                            val (decodedText, generatedCount) = runChunkInference(
                                env = env,
                                encSession = encSession,
                                decSession = decSession,
                                tok = tok,
                                spec = spec,
                                segment = segment,
                                sourceLang = request.direction.source,
                                targetLang = request.direction.target
                            )
                            totalGeneratedTokens += generatedCount
                            decodedText
                        }
                    }

                    val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    _metrics.value = _metrics.value.copy(
                        lastLatencyMs = elapsedMs,
                        lastTokensGenerated = totalGeneratedTokens,
                        lastChunksProcessed = totalChunks
                    )

                    TranslationResult(
                        sourceText = request.text,
                        translatedText = TextSegmenter.reconstruct(translatedParagraphs),
                        direction = request.direction,
                        domain = request.domain,
                        latencyMs = elapsedMs,
                        modelVersion = spec.version
                    )
                }
            }
        }

    override suspend fun release() = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            releaseLocked()
            val hasPackage = modelManager.getActiveModel() != null
            _status.value = if (hasPackage) ModelStatus.NotBundled else ModelStatus.NotBundled
        }
    }

    private fun releaseLocked() {
        runCatching { decoderSession?.close() }
        runCatching { encoderSession?.close() }
        decoderSession = null
        encoderSession = null
        tokenizer = null
        activeSpec = null
    }

    private suspend fun runChunkInference(
        env: OrtEnvironment,
        encSession: OrtSession,
        decSession: OrtSession,
        tok: Small100Tokenizer,
        spec: ModelPackageSpec,
        segment: String,
        sourceLang: SupportedLanguage,
        targetLang: SupportedLanguage
    ): Pair<String, Int> {
        val inputIds = tok.encode(
            text = segment,
            targetLanguage = targetLang,
            sourceLanguage = sourceLang
        )
        val seqLen = inputIds.size.toLong()
        val attentionMask = LongArray(inputIds.size) { 1L }

        val inputIdsTensor = OnnxTensor.createTensor(
            env,
            LongBuffer.wrap(inputIds),
            longArrayOf(1L, seqLen)
        )
        val attentionMaskTensor = OnnxTensor.createTensor(
            env,
            LongBuffer.wrap(attentionMask),
            longArrayOf(1L, seqLen)
        )

        val encoderInputs = mapOf(
            spec.encoderInputIdsName to inputIdsTensor,
            spec.encoderAttentionMaskName to attentionMaskTensor
        )

        inputIdsTensor.use {
            attentionMaskTensor.use { maskTensor ->
                encSession.run(encoderInputs).use { encoderResult ->
                    val hiddenValue = encoderResult.get(spec.encoderOutputName).orElse(encoderResult[0])
                        as OnnxTensor
                    val hiddenShape = hiddenValue.info.shape
                    val hiddenData = flattenFloatTensor(hiddenValue.floatBuffer)

                    val decoderIds = mutableListOf<Long>()
                    decoderIds.add(spec.decoderStartTokenId.toLong())
                    // SMaLL-100 expects target language token ONLY in the encoder input and starts
                    // the decoder solely with [eos=2] (no forced_bos_token_id). Only prepend target
                    // lang to the decoder for classic M2M-100 models that explicitly request it.
                    if (spec.prependTargetLangToDecoder) {
                        val targetLangId = tok.getLanguageTokenId(targetLang).toLong()
                        if (targetLangId != spec.decoderStartTokenId.toLong()) {
                            decoderIds.add(targetLangId)
                        }
                    }
                    val promptSize = decoderIds.size

                    val generatedTokenIds = mutableListOf<Long>()
                    val maxSteps = minOf(
                        spec.maxTargetTokens.coerceAtLeast(1),
                        (inputIds.size * 3).coerceAtLeast(32)
                    )
                    val suppressedIds = buildSet {
                        add(spec.padTokenId)
                        add(spec.bosTokenId)
                        add(spec.unkTokenId)
                        addAll(tok.languageTokenIds)
                    }

                    for (step in 0 until maxSteps) {
                        currentCoroutineContext().ensureActive()
                        val decInputArray = decoderIds.toLongArray()
                        val decIdsTensor = OnnxTensor.createTensor(
                            env,
                            LongBuffer.wrap(decInputArray),
                            longArrayOf(1L, decInputArray.size.toLong())
                        )
                        val hiddenCopyTensor = OnnxTensor.createTensor(
                            env,
                            FloatBuffer.wrap(hiddenData),
                            hiddenShape
                        )
                        val decoderInputs = mutableMapOf<String, OnnxTensor>(
                            spec.decoderInputIdsName to decIdsTensor,
                            spec.decoderEncoderHiddenStatesName to hiddenCopyTensor
                        )
                        if (decSession.inputNames.contains(spec.decoderEncoderAttentionMaskName)) {
                            decoderInputs[spec.decoderEncoderAttentionMaskName] = maskTensor
                        }

                        val nextTokenId = decIdsTensor.use {
                            hiddenCopyTensor.use {
                                decSession.run(decoderInputs).use { decoderResult ->
                                    val logitsTensor = decoderResult.get(spec.decoderLogitsName)
                                        .orElse(decoderResult[0]) as OnnxTensor
                                    selectNextToken(
                                        logitsTensor = logitsTensor,
                                        generatedTokens = generatedTokenIds,
                                        suppressedIds = suppressedIds,
                                        eosTokenId = spec.eosTokenId,
                                        allowEos = generatedTokenIds.isNotEmpty() || step > 0
                                    )
                                }
                            }
                        }

                        if (nextTokenId == spec.eosTokenId) break
                        decoderIds.add(nextTokenId.toLong())
                        generatedTokenIds.add(nextTokenId.toLong())
                    }

                    val outputTokens = if (decoderIds.size > promptSize) {
                        decoderIds.subList(promptSize, decoderIds.size).toLongArray()
                    } else {
                        LongArray(0)
                    }
                    return tok.decode(outputTokens, skipSpecialTokens = true) to generatedTokenIds.size
                }
            }
        }
    }

    private fun flattenFloatTensor(buffer: FloatBuffer): FloatArray {
        val duplicate = buffer.duplicate()
        duplicate.rewind()
        val array = FloatArray(duplicate.remaining())
        duplicate.get(array)
        return array
    }

    private fun selectNextToken(
        logitsTensor: OnnxTensor,
        generatedTokens: List<Long>,
        suppressedIds: Set<Int>,
        eosTokenId: Int,
        allowEos: Boolean,
        repetitionPenalty: Float = 1.15f,
        noRepeatNgramSize: Int = 3
    ): Int {
        val shape = logitsTensor.info.shape
        require(shape.size == 3) {
            "Expected decoder logits rank 3 [batch, seq, vocab], got ${shape.contentToString()}"
        }
        val seqLen = shape[1].toInt()
        val vocabSize = shape[2].toInt()
        val offset = (seqLen - 1) * vocabSize

        val seenCounts = HashSet<Int>(generatedTokens.size)
        for (tokId in generatedTokens) {
            seenCounts.add(tokId.toInt())
        }

        val bannedByNgram = computeNoRepeatNgramBans(generatedTokens, noRepeatNgramSize)

        val buffer = logitsTensor.floatBuffer.duplicate()
        var bestId = eosTokenId
        var bestValue = Float.NEGATIVE_INFINITY
        for (i in 0 until vocabSize) {
            if (i in suppressedIds) continue
            if (i == eosTokenId && !allowEos) continue
            if (i in bannedByNgram && i != eosTokenId) continue

            var score = buffer.get(offset + i)
            if (i in seenCounts && i != eosTokenId) {
                score = if (score > 0f) score / repetitionPenalty else score * repetitionPenalty
            }
            if (score > bestValue) {
                bestValue = score
                bestId = i
            }
        }
        return bestId
    }

    private fun computeNoRepeatNgramBans(generated: List<Long>, n: Int): Set<Int> {
        if (n < 2 || generated.size < n - 1) return emptySet()
        val prefixStart = generated.size - (n - 1)
        val banned = HashSet<Int>()
        for (i in 0..(generated.size - n)) {
            var match = true
            for (j in 0 until n - 1) {
                if (generated[i + j] != generated[prefixStart + j]) {
                    match = false
                    break
                }
            }
            if (match) {
                banned.add(generated[i + n - 1].toInt())
            }
        }
        return banned
    }
}
