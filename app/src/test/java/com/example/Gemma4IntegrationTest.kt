package com.example

import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationResult
import com.example.core.ml.EngineType
import com.example.core.ml.GemmaTranslationPromptBuilder
import com.example.core.ml.InferenceMetrics
import com.example.core.ml.LiteRtModelManager
import com.example.core.ml.RemoteModelCatalog
import com.example.core.ml.SwitchingTranslationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Gemma4IntegrationTest {

    @Test
    fun `remote catalog defines verified Gemma 4 E4B-it litertlm bundle`() {
        val spec = RemoteModelCatalog.GEMMA_4_E4B_IT
        assertEquals("gemma-4-e4b-it", spec.id)
        assertEquals("Apache-2.0", spec.license)
        assertTrue(spec.isCommercialFriendly)
        assertTrue(spec.fileName.endsWith(".litertlm"))
        assertEquals(
            "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
            spec.downloadUrl
        )
        assertTrue(spec.approxSizeBytes > 3_000_000_000L)

        val e2b = RemoteModelCatalog.GEMMA_4_E2B_IT
        assertEquals("gemma-4-e2b-it", e2b.id)
        assertEquals("Apache-2.0", e2b.license)
        assertTrue(e2b.isCommercialFriendly)
        assertEquals("gemma-4-E2B-it.litertlm", e2b.fileName)
        assertEquals(
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            e2b.downloadUrl
        )
        assertTrue(e2b.approxSizeBytes in 2_000_000_000L..3_000_000_000L)
    }

    @Test
    fun `prompt builder includes domain rules and terminology hints`() {
        val dir = TranslationDirection(SupportedLanguage.ARABIC, SupportedLanguage.TURKISH)
        val system = GemmaTranslationPromptBuilder.buildSystemInstruction(
            domain = TranslationDomain.RELIGIOUS,
            source = dir.source,
            target = dir.target
        )
        assertTrue(system.contains("Religious & Islamic texts"))
        assertTrue(system.contains("fatwas"))
        assertTrue(system.contains("Output ONLY"))

        val user = GemmaTranslationPromptBuilder.buildUserPrompt(
            TranslationRequest(
                text = "إن الزكاة ركن من أركان الإسلام",
                direction = dir,
                domain = TranslationDomain.RELIGIOUS,
                terminologyHints = mapOf("الزكاة" to "zekât")
            )
        )
        assertTrue(user.contains("Preferred terminology:"))
        assertTrue(user.contains("الزكاة => zekât"))
        assertTrue(user.contains("إن الزكاة ركن من أركان الإسلام"))
    }

    @Test
    fun `prompt builder news mode keeps neutral journalistic instruction`() {
        val system = GemmaTranslationPromptBuilder.buildSystemInstruction(
            domain = TranslationDomain.NEWS,
            source = SupportedLanguage.ENGLISH,
            target = SupportedLanguage.ARABIC
        )
        assertTrue(system.contains("News & Journalism"))
        assertTrue(system.contains("attribution"))
        assertTrue(system.contains("Modern Standard Arabic"))
    }

    @Test
    fun `cleanModelOutput strips thought channels think tags and markdown fences`() {
        val gemmaThought = "<|channel>thought\nLet's translate carefully.<channel|>Merhaba dünya"
        assertEquals("Merhaba dünya", GemmaTranslationPromptBuilder.cleanModelOutput(gemmaThought))

        val genericThink = "<think>Drafting</think>\nمرحبا بالعالم"
        assertEquals("مرحبا بالعالم", GemmaTranslationPromptBuilder.cleanModelOutput(genericThink))

        val fenced = "```text\nPeace be upon you.\n```"
        assertEquals("Peace be upon you.", GemmaTranslationPromptBuilder.cleanModelOutput(fenced))
    }

    @Test
    fun `litert metadata json round trips cleanly and validates bundle size`() {
        val spec = RemoteModelCatalog.GEMMA_4_E4B_IT
        val jsonStr = LiteRtModelManager.buildMetadataJson(
            spec = spec,
            actualSizeBytes = 3_650_123_456L,
            sourceTag = "huggingface"
        )
        val info = LiteRtModelManager.metadataFromJson(JSONObject(jsonStr))
        assertEquals(spec.id, info.id)
        assertEquals(spec.displayName, info.displayName)
        assertEquals(spec.license, info.license)
        assertEquals("size:3650123456", info.sha256Checksum)

        LiteRtModelManager.validateBundleSize(spec.minValidSizeBytes, spec)
        var failed = false
        try {
            LiteRtModelManager.validateBundleSize(1024L, spec)
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun `switching engine delegates status translate and releases previous engine`() = runTest {
        val gemma = FakeEngine("Gemma 4 E4B", "gemma-e4b-out")
        val gemmaE2b = FakeEngine("Gemma 4 E2B", "gemma-e2b-out")
        val onnx = FakeEngine("SMaLL-100", "onnx-out")
        var persisted: EngineType? = null

        val switcher = SwitchingTranslationEngine(
            gemmaEngine = gemma,
            onnxEngine = onnx,
            gemmaMetrics = MutableStateFlow(InferenceMetrics(activeProvider = "LiteRT-LM GPU")),
            onnxMetrics = MutableStateFlow(InferenceMetrics(activeProvider = "CPU + XNNPACK")),
            gemmaE2bEngine = gemmaE2b,
            gemmaE2bMetrics = MutableStateFlow(InferenceMetrics(activeProvider = "LiteRT-LM GPU (E2B)")),
            initialEngine = EngineType.GEMMA4_LITERT,
            onPersistEngineType = { persisted = it }
        )

        val request = TranslationRequest(
            text = "Hello",
            direction = TranslationDirection(SupportedLanguage.ENGLISH, SupportedLanguage.ARABIC),
            domain = TranslationDomain.GENERAL
        )

        switcher.initialize()
        assertTrue(gemma.initialized)
        assertFalse(gemmaE2b.initialized)
        assertFalse(onnx.initialized)
        assertEquals("gemma-e4b-out", switcher.translate(request).getOrThrow().translatedText)

        switcher.selectEngine(EngineType.GEMMA4_E2B_LITERT, releasePrevious = true)
        assertEquals(EngineType.GEMMA4_E2B_LITERT, persisted)
        assertTrue(gemma.released)

        switcher.initialize()
        assertTrue(gemmaE2b.initialized)
        assertEquals("gemma-e2b-out", switcher.translate(request).getOrThrow().translatedText)

        switcher.selectEngine(EngineType.SMALL100_ONNX, releasePrevious = true)
        assertEquals(EngineType.SMALL100_ONNX, persisted)
        assertTrue(gemmaE2b.released)

        switcher.initialize()
        assertTrue(onnx.initialized)
        assertEquals("onnx-out", switcher.translate(request).getOrThrow().translatedText)
    }

    private class FakeEngine(
        private val name: String,
        private val output: String
    ) : TranslationEngine {
        var initialized = false
        var released = false
        private val _status = MutableStateFlow<ModelStatus>(ModelStatus.NotBundled)
        override val status: StateFlow<ModelStatus> = _status.asStateFlow()

        override fun isDirectionSupported(direction: TranslationDirection): Boolean = true

        override suspend fun initialize(): Result<Unit> {
            initialized = true
            _status.value = ModelStatus.Ready(name, "1.0")
            return Result.success(Unit)
        }

        override suspend fun translate(request: TranslationRequest): Result<TranslationResult> =
            Result.success(
                TranslationResult(
                    sourceText = request.text,
                    translatedText = output,
                    direction = request.direction,
                    domain = request.domain,
                    latencyMs = 42L,
                    modelVersion = "1.0"
                )
            )

        override suspend fun release() {
            released = true
            _status.value = ModelStatus.NotBundled
        }
    }
}
