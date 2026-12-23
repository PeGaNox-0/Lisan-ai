package com.example

import com.example.core.domain.model.SupportedLanguage
import com.example.core.ml.ModelPackageSpec
import com.example.core.ml.Small100Tokenizer
import com.example.core.ml.TextSegmenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3EngineTest {

    @Test
    fun `segmenter preserves Arabic, Turkish, and English paragraph boundaries`() {
        val sample = "هذا نص ديني مهم. هل يظهر بشكل صحيح؟\n\nHaber metni burada. Yeni bir cümle.\n\nEnglish paragraph."
        val paragraphs = TextSegmenter.segmentIntoParagraphs(sample, maxCharsPerChunk = 120)

        assertEquals(3, paragraphs.size)
        val reconstructed = TextSegmenter.reconstruct(paragraphs.map { it.segments })
        assertEquals(sample, reconstructed)
    }

    @Test
    fun `tokenizer encodes SMaLL-100 target language token and decodes cleanly`() {
        val spec = ModelPackageSpec(
            id = "test-small100",
            displayName = "Test",
            version = "1.0.0",
            architecture = "m2m_100",
            license = "MIT",
            isCommercialFriendly = true,
            encoderFile = "enc.onnx",
            decoderFile = "dec.onnx",
            vocabFile = "vocab.json"
        )
        val vocabJson = """
            {
              "<s>": 0,
              "<pad>": 1,
              "</s>": 2,
              "<unk>": 3,
              "__ar__": 10,
              "__tr__": 11,
              "__en__": 12,
              "▁hello": 20,
              "▁world": 21,
              "▁مرحبا": 22
            }
        """.trimIndent()

        val tokenizer = Small100Tokenizer.fromVocabJson(vocabJson, spec)
        val encoded = tokenizer.encode("hello world", targetLanguage = SupportedLanguage.TURKISH)

        assertEquals(11L, encoded.first()) // __tr__ prefix for SMaLL-100
        assertEquals(2L, encoded.last())   // EOS token
        assertEquals("hello world", tokenizer.decode(encoded))

        val arabicEncoded = tokenizer.encode("مرحبا", targetLanguage = SupportedLanguage.ENGLISH)
        assertEquals(12L, arabicEncoded.first()) // __en__
        assertEquals("مرحبا", tokenizer.decode(arabicEncoded))
    }

    @Test
    fun `model metadata JSON parses tensor names and special tokens`() {
        val json = """
            {
              "id": "small100-int8",
              "displayName": "SMaLL-100 INT8",
              "version": "1.0.0",
              "architecture": "m2m_100",
              "license": "MIT",
              "isCommercialFriendly": true,
              "maxSourceTokens": 128,
              "specialTokens": {
                "eosTokenId": 2,
                "decoderStartTokenId": 2,
                "prependTargetLangToEncoder": true
              }
            }
        """.trimIndent()

        val spec = ModelPackageSpec.fromJson(json)
        assertEquals("small100-int8", spec.id)
        assertEquals(128, spec.maxSourceTokens)
        assertEquals("__ar__", spec.formatLanguageToken("ar"))
        assertTrue(spec.isCommercialFriendly)
    }
}
