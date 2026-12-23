package com.example

import com.example.core.dictionary.ArabicNormalizer
import com.example.core.dictionary.LocalTerminologyRepository
import com.example.core.dictionary.TerminologyCategory
import com.example.core.dictionary.TerminologyEntry
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationResult
import com.example.core.domain.model.WarningCode
import com.example.core.ml.TextSegmenter
import com.example.core.translation.DomainTranslationPipeline
import com.example.core.translation.NewsTextProcessor
import com.example.core.translation.ProtectedSpanProcessor
import com.example.core.translation.ReligiousTextProcessor
import com.example.core.translation.TranslationValidator
import com.example.core.translation.eval.TranslationMetrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4DomainPipelineTest {

    @Test
    fun `arabic normalizer folds diacritics and alif without mutating original source`() {
        val original = "الْإِجْتِهَادُ فِي الْفِقْهِ"
        val normalized = ArabicNormalizer.normalizeForLookup(original)

        assertTrue(ArabicNormalizer.containsArabicDiacritics(original))
        assertEquals("الاجتهاد في الفقه", normalized)
        assertEquals("الْإِجْتِهَادُ فِي الْفِقْهِ", original)
    }

    @Test
    fun `terminology repository matches multi-word terms, respects overrides, and detects duplicates`() {
        val repo = LocalTerminologyRepository()
        val direction = TranslationDirection(SupportedLanguage.ARABIC, SupportedLanguage.TURKISH)
        val matches = repo.matchTermsInText(
            text = "يُعد الْإِجْتِهَادُ ومَقَاصِدُ الشَّرِيعَةِ من أسس الفقه.",
            direction = direction,
            domain = TranslationDomain.RELIGIOUS,
            sessionOverrides = mapOf("rel_ar_tr_ijtihad" to "ictihad (özel)")
        )

        val ids = matches.map { it.entry.id }
        assertTrue(ids.contains("rel_ar_tr_ijtihad"))
        assertTrue(ids.contains("rel_ar_tr_maqasid"))
        assertTrue(ids.contains("rel_ar_tr_fiqh"))
        val ijtihadMatch = matches.first { it.entry.id == "rel_ar_tr_ijtihad" }
        assertTrue(ijtihadMatch.isOverridden)
        assertEquals("ictihad (özel)", ijtihadMatch.effectiveTranslation)

        val duplicate = TerminologyEntry(
            id = "custom_dup",
            originalTerm = "الاجتهاد",
            sourceLanguage = SupportedLanguage.ARABIC,
            targetLanguage = SupportedLanguage.TURKISH,
            domain = TranslationDomain.RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "içtihat"
        )
        assertTrue(repo.hasDuplicate(duplicate))
        assertFalse(repo.upsertUserEntry(duplicate))

        val exportedJson = repo.exportToJson()
        val importedRepo = LocalTerminologyRepository(emptyList())
        val importResult = importedRepo.importFromJson(exportedJson)
        assertTrue(importResult.isSuccess)
        assertTrue(importResult.getOrThrow() > 0)
    }

    @Test
    fun `protected span processor protects and restores urls, emails, dates, numbers, refs, and quotes`() {
        val source = "See (2:255) and «العدل أساس الملك» dated 2026-12-20, 42.5%, at https://example.org or info@lisanai.org."
        val protected = ProtectedSpanProcessor.protect(
            text = source,
            domain = TranslationDomain.RELIGIOUS,
            preserveQuotations = true
        )

        assertTrue(protected.spans.size >= 6)
        assertFalse(protected.maskedText.contains("https://example.org"))
        assertFalse(protected.maskedText.contains("info@lisanai.org"))
        assertFalse(protected.maskedText.contains("(2:255)"))
        assertFalse(protected.maskedText.contains("«العدل أساس الملك»"))

        val restored = ProtectedSpanProcessor.restore(protected.maskedText, protected.spans)
        assertEquals(source, restored.restoredText)
        assertTrue(restored.warnings.isEmpty())
    }

    @Test
    fun `protected span restore flags missing and malformed placeholders`() {
        val protected = ProtectedSpanProcessor.protect(
            text = "Budget rose 15% on 2026-12-20.",
            domain = TranslationDomain.NEWS
        )
        val brokenOutput = "Budget rose [LSN_NUM_001] on today."
        val restored = ProtectedSpanProcessor.restore(brokenOutput, protected.spans)

        val codes = restored.warnings.map { it.code }
        assertTrue(codes.contains(WarningCode.PLACEHOLDER_MISSING))
        assertTrue(codes.contains(WarningCode.PLACEHOLDER_MALFORMED))
    }

    @Test
    fun `religious and news processors extract domain signals accurately`() {
        val repo = LocalTerminologyRepository()
        val relAnalysis = ReligiousTextProcessor(repo).analyze(
            text = "قال تعالى في سورة البقرة: 255 «الله لا إله إلا هو» والحديث في صحيح البخاري 1 حول الإسناد.",
            direction = TranslationDirection(SupportedLanguage.ARABIC, SupportedLanguage.ENGLISH),
            preserveQuotations = true
        )
        assertTrue(relAnalysis.detectedReferences.isNotEmpty())
        assertEquals(1, relAnalysis.quotedPassageCount)
        assertTrue(relAnalysis.detectedTerms.any { it.entry.id == "rel_ar_en_isnad" })

        val newsAnalysis = NewsTextProcessor(repo).analyze(
            text = "According to the United Nations, the ceasefire could hold at 95% compliance.",
            direction = TranslationDirection(SupportedLanguage.ENGLISH, SupportedLanguage.TURKISH)
        )
        assertTrue(newsAnalysis.uncertaintyMarkers.isNotEmpty())
        assertTrue(newsAnalysis.numericAnchors.contains("95%"))
        assertTrue(newsAnalysis.entityCandidates.any { it.contains("United Nations") })
        assertTrue(newsAnalysis.detectedTerms.any { it.entry.id == "news_en_tr_ceasefire" })
    }

    @Test
    fun `context-aware segmentation never splits protected placeholder tokens`() {
        val source = "First sentence with [[LSN_REF_001]] stays intact. Second sentence follows here.\n\nNew paragraph."
        val paragraphs = TextSegmenter.segmentContextAware(
            text = source,
            maxTokensPerChunk = 12,
            tokenCounter = { chunk -> chunk.split(Regex("""\s+""")).size }
        )

        assertEquals(2, paragraphs.size)
        val allChunks = paragraphs.flatten().map { it.text }
        assertTrue(allChunks.any { it.contains("[[LSN_REF_001]]") })
        assertEquals(source, TextSegmenter.reconstruct(paragraphs.map { p -> p.map { it.text } }))
    }

    @Test
    fun `validator detects empty output, paragraph mismatch, missing numbers, refs, and punctuation drift`() {
        val emptyWarnings = TranslationValidator.validate("Hello world", "")
        assertTrue(emptyWarnings.any { it.code == WarningCode.EMPTY_TRANSLATION })

        val warnings = TranslationValidator.validate(
            sourceText = "First paragraph 2026.\n\nSecond paragraph 42%?",
            translatedText = "Single paragraph without digits.",
            expectedReferences = listOf("(2:255)")
        )
        val codes = warnings.map { it.code }
        assertTrue(codes.contains(WarningCode.PARAGRAPH_COUNT_MISMATCH))
        assertTrue(codes.contains(WarningCode.NUMBER_NOT_PRESERVED))
        assertTrue(codes.contains(WarningCode.REFERENCE_NOT_PRESERVED))
        assertTrue(codes.contains(WarningCode.PUNCTUATION_DRIFT))
    }

    @Test
    fun `pipeline integrates cleanly with TranslationEngine and respects cancellation`() = runTest {
        val repo = LocalTerminologyRepository()
        val pipeline = DomainTranslationPipeline(repo)
        val testOnlyEngine = object : TranslationEngine {
            override val status: StateFlow<ModelStatus> =
                MutableStateFlow(ModelStatus.Ready("TestStub", "1.0"))

            override fun isDirectionSupported(direction: TranslationDirection) = true
            override suspend fun initialize() = Result.success(Unit)
            override suspend fun release() {}
            override suspend fun translate(request: TranslationRequest): Result<TranslationResult> {
                delay(50)
                return Result.success(
                    TranslationResult(
                        sourceText = request.text,
                        translatedText = request.text,
                        direction = request.direction,
                        domain = request.domain,
                        latencyMs = 50,
                        modelVersion = "test-1.0"
                    )
                )
            }
        }

        val result = pipeline.translate(
            engine = testOnlyEngine,
            text = "UN Security Council discussed a ceasefire (2026-12-20).",
            direction = TranslationDirection(SupportedLanguage.ENGLISH, SupportedLanguage.TURKISH),
            domain = TranslationDomain.NEWS
        )
        assertTrue(result.isSuccess)
        val output = result.getOrThrow()
        assertTrue(output.translatedText.contains("2026-12-20"))
        assertTrue(output.latency.totalMs >= 0L)

        // Cancellation test
        var cancelled = false
        val slowJob = launch {
            try {
                pipeline.translate(
                    engine = object : TranslationEngine by testOnlyEngine {
                        override suspend fun translate(request: TranslationRequest): Result<TranslationResult> {
                            delay(5_000)
                            return testOnlyEngine.translate(request)
                        }
                    },
                    text = "Long text cancellation check",
                    direction = TranslationDirection(SupportedLanguage.ENGLISH, SupportedLanguage.ARABIC),
                    domain = TranslationDomain.GENERAL
                )
            } catch (_: CancellationException) {
                cancelled = true
            }
        }
        delay(20)
        slowJob.cancel()
        slowJob.join()
        assertTrue(cancelled)
    }

    @Test
    fun `chrF metric computes exact, disjoint, and partial scores honestly`() {
        assertEquals(1.0, TranslationMetrics.chrF("ateşkes yürürlükte", "ateşkes yürürlükte"), 1e-6)
        assertEquals(0.0, TranslationMetrics.chrF("abc", "xyz"), 1e-6)
        val partial = TranslationMetrics.chrF("Islamic jurisprudence", "Islamic law")
        assertTrue(partial > 0.0 && partial < 1.0)
    }
}
