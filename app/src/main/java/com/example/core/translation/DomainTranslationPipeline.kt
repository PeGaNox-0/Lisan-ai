package com.example.core.translation

import com.example.core.dictionary.TerminologyMatch
import com.example.core.dictionary.TerminologyRepository
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.PipelineLatencyBreakdown
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationWarning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DomainAnalysisSummary(
    val domain: TranslationDomain,
    val matchedTerms: List<TerminologyMatch>,
    val protectedSpans: List<ProtectedSpan>,
    val references: List<String>,
    val entityCandidates: List<String>,
    val uncertaintyMarkers: List<String>,
    val guidanceNotes: List<String>,
    val hasArabicDiacritics: Boolean
)

data class PipelineTranslationResult(
    val sourceText: String,
    val translatedText: String,
    val direction: TranslationDirection,
    val domain: TranslationDomain,
    val modelVersion: String,
    val latency: PipelineLatencyBreakdown,
    val analysis: DomainAnalysisSummary,
    val warnings: List<TranslationWarning>
)

/**
 * Domain-aware translation pipeline wrapping the existing ONNX [TranslationEngine] without
 * coupling NLP preprocessing or validation logic to ONNX Runtime internals.
 */
class DomainTranslationPipeline(
    private val terminologyRepository: TerminologyRepository,
    private val religiousProcessor: ReligiousTextProcessor = ReligiousTextProcessor(terminologyRepository),
    private val newsProcessor: NewsTextProcessor = NewsTextProcessor(terminologyRepository)
) {

    suspend fun analyzeOnly(
        text: String,
        direction: TranslationDirection,
        domain: TranslationDomain,
        sessionOverrides: Map<String, String> = emptyMap(),
        preserveQuotations: Boolean = false
    ): DomainAnalysisSummary = withContext(Dispatchers.Default) {
        val protected = ProtectedSpanProcessor.protect(
            text = text,
            domain = domain,
            preserveQuotations = preserveQuotations
        )

        when (domain) {
            TranslationDomain.RELIGIOUS -> {
                val rel = religiousProcessor.analyze(
                    text = text,
                    direction = direction,
                    sessionOverrides = sessionOverrides,
                    preserveQuotations = preserveQuotations
                )
                DomainAnalysisSummary(
                    domain = domain,
                    matchedTerms = rel.detectedTerms,
                    protectedSpans = protected.spans,
                    references = rel.detectedReferences,
                    entityCandidates = emptyList(),
                    uncertaintyMarkers = emptyList(),
                    guidanceNotes = rel.guidanceNotes,
                    hasArabicDiacritics = rel.hasArabicDiacritics
                )
            }

            TranslationDomain.NEWS -> {
                val news = newsProcessor.analyze(
                    text = text,
                    direction = direction,
                    sessionOverrides = sessionOverrides
                )
                DomainAnalysisSummary(
                    domain = domain,
                    matchedTerms = news.detectedTerms,
                    protectedSpans = protected.spans,
                    references = emptyList(),
                    entityCandidates = news.entityCandidates,
                    uncertaintyMarkers = news.uncertaintyMarkers,
                    guidanceNotes = news.guidanceNotes,
                    hasArabicDiacritics = false
                )
            }

            TranslationDomain.GENERAL -> {
                val generalTerms = terminologyRepository.matchTermsInText(
                    text = text,
                    direction = direction,
                    domain = TranslationDomain.GENERAL,
                    sessionOverrides = sessionOverrides
                )
                DomainAnalysisSummary(
                    domain = domain,
                    matchedTerms = generalTerms,
                    protectedSpans = protected.spans,
                    references = emptyList(),
                    entityCandidates = emptyList(),
                    uncertaintyMarkers = emptyList(),
                    guidanceNotes = listOf("General-purpose offline translation with structural span protection."),
                    hasArabicDiacritics = false
                )
            }
        }
    }

    suspend fun translate(
        engine: TranslationEngine,
        text: String,
        direction: TranslationDirection,
        domain: TranslationDomain,
        sessionOverrides: Map<String, String> = emptyMap(),
        preserveQuotations: Boolean = false,
        usePlaceholderMasking: Boolean = false,
        onPartialText: ((String) -> Unit)? = null
    ): Result<PipelineTranslationResult> = withContext(Dispatchers.Default) {
        try {
            val prepStart = System.currentTimeMillis()
            val protected = ProtectedSpanProcessor.protect(
                text = text,
                domain = domain,
                preserveQuotations = preserveQuotations
            )
            val analysis = analyzeOnly(
                text = text,
                direction = direction,
                domain = domain,
                sessionOverrides = sessionOverrides,
                preserveQuotations = preserveQuotations
            )
            val hints = analysis.matchedTerms.associate {
                it.matchedSurface to it.effectiveTranslation
            }
            val modelInputText = if (usePlaceholderMasking) protected.maskedText else text
            val prepMs = (System.currentTimeMillis() - prepStart).coerceAtLeast(0L)

            val inferStart = System.currentTimeMillis()
            val request = TranslationRequest(
                text = modelInputText,
                direction = direction,
                domain = domain,
                terminologyHints = hints
            )
            val engineResult = if (onPartialText != null && !usePlaceholderMasking) {
                engine.translateStreaming(request, onPartialText).getOrThrow()
            } else {
                engine.translate(request).getOrThrow()
            }
            val inferMs = (System.currentTimeMillis() - inferStart).coerceAtLeast(0L)

            val postStart = System.currentTimeMillis()
            val finalText: String
            val restorationWarnings: List<TranslationWarning>
            if (usePlaceholderMasking) {
                val restored = ProtectedSpanProcessor.restore(
                    translatedText = engineResult.translatedText,
                    spans = protected.spans
                )
                finalText = restored.restoredText
                restorationWarnings = restored.warnings
            } else {
                finalText = engineResult.translatedText
                restorationWarnings = emptyList()
            }
            val warnings = TranslationValidator.validate(
                sourceText = text,
                translatedText = finalText,
                restorationWarnings = restorationWarnings,
                matchedTerms = analysis.matchedTerms,
                expectedReferences = analysis.references
            )
            val postMs = (System.currentTimeMillis() - postStart).coerceAtLeast(0L)

            Result.success(
                PipelineTranslationResult(
                    sourceText = text,
                    translatedText = finalText,
                    direction = direction,
                    domain = domain,
                    modelVersion = engineResult.modelVersion,
                    latency = PipelineLatencyBreakdown(
                        preprocessingMs = prepMs,
                        inferenceMs = inferMs,
                        postProcessingMs = postMs
                    ),
                    analysis = analysis,
                    warnings = warnings
                )
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }
}
