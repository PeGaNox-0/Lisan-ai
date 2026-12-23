package com.example

import com.example.core.domain.model.SupportedLanguage
import com.example.core.ml.ModelDownloader
import com.example.core.ml.ModelPackageSpec
import com.example.core.ml.RemoteModelCatalog
import com.example.core.ml.Small100Tokenizer
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ModelDownloaderTest {

    @Test
    fun `default remote catalog points to verified Apache-2 HTTPS endpoints`() {
        val spec = RemoteModelCatalog.DEFAULT_MODEL
        assertEquals("PEWTER/small100-onnx-int8", spec.sourceRepo)
        assertEquals("Apache-2.0", spec.license)
        assertTrue(spec.isCommercialFriendly)
        assertEquals(3, spec.files.size)
        spec.files.forEach { file ->
            assertTrue(file.downloadUrl.startsWith("https://huggingface.co/"))
        }
    }

    @Test
    fun `converts HF dict tokenizer json preserving special and language tokens`() {
        val sampleTokenizer = """
            {
              "version": "1.0",
              "model": {
                "vocab": {
                  "<s>": 0,
                  "<pad>": 1,
                  "</s>": 2,
                  "<unk>": 3,
                  "▁مرحبا": 100,
                  "▁hello": 101
                }
              },
              "added_tokens": [
                { "id": 128006, "content": "__ar__", "special": true },
                { "id": 128022, "content": "__en__", "special": true },
                { "id": 128093, "content": "__tr__", "special": true }
              ]
            }
        """.trimIndent()

        val (vocabJson, count) = ModelDownloader.convertHfTokenizerJsonString(sampleTokenizer)
        assertEquals(9, count)
        val parsed = JSONObject(vocabJson)
        assertEquals(0, parsed.getInt("<s>"))
        assertEquals(2, parsed.getInt("</s>"))
        assertEquals(100, parsed.getInt("▁مرحبا"))
        assertEquals(128006, parsed.getInt("__ar__"))
        assertEquals(128022, parsed.getInt("__en__"))
        assertEquals(128093, parsed.getInt("__tr__"))
    }

    @Test
    fun `converts HF array tokenizer json cleanly`() {
        val sampleTokenizer = """
            {
              "model": {
                "vocab": [
                  ["<s>", 0.0],
                  ["<pad>", 0.0],
                  ["</s>", 0.0],
                  ["▁test", -1.2]
                ]
              },
              "added_tokens": [
                { "id": 128006, "content": "__ar__", "special": true }
              ]
            }
        """.trimIndent()

        val (vocabJson, count) = ModelDownloader.convertHfTokenizerJsonString(sampleTokenizer)
        assertEquals(5, count)
        val parsed = JSONObject(vocabJson)
        assertEquals(3, parsed.getInt("▁test"))
        assertEquals(128006, parsed.getInt("__ar__"))
    }

    @Test
    fun `generated metadata json parses cleanly with prependTargetLangToDecoder false`() {
        val spec = RemoteModelCatalog.DEFAULT_MODEL
        val checksums = mapOf(
            spec.encoderFile to "a".repeat(64),
            spec.decoderFile to "b".repeat(64),
            spec.vocabFile to "c".repeat(64)
        )
        val json = ModelDownloader.buildMetadataJson(spec, checksums)
        val parsed = ModelPackageSpec.fromJson(json)
        assertEquals("small100-int8", parsed.id)
        assertEquals("encoder.onnx", parsed.encoderFile)
        assertEquals("decoder.onnx", parsed.decoderFile)
        assertEquals("vocab.json", parsed.vocabFile)
        assertEquals(2, parsed.eosTokenId)
        assertEquals(2, parsed.decoderStartTokenId)
        assertTrue(parsed.prependTargetLangToEncoder)
        assertFalse(parsed.prependTargetLangToDecoder)
        assertEquals("a".repeat(64), parsed.checksums[spec.encoderFile])
    }

    @Test
    fun `legacy metadata without prependTargetLangToDecoder defaults false for SMaLL-100`() {
        val legacyJson = """
            {
              "id": "small100-int8",
              "specialTokens": {
                "prependTargetLangToEncoder": true,
                "decoderStartTokenId": 2,
                "eosTokenId": 2
              }
            }
        """.trimIndent()
        val parsed = ModelPackageSpec.fromJson(legacyJson)
        assertTrue(parsed.prependTargetLangToEncoder)
        assertFalse(parsed.prependTargetLangToDecoder)
    }

    @Test
    fun `tokenizer strips Arabic diacritics and prevents UNK on smart quotes`() {
        val spec = ModelPackageSpec(
            id = "small100-int8",
            displayName = "SMaLL-100",
            version = "1.0.0",
            architecture = "m2m_100",
            license = "Apache-2.0",
            isCommercialFriendly = true,
            encoderFile = "encoder.onnx",
            decoderFile = "decoder.onnx",
            vocabFile = "vocab.json"
        )
        val vocabJson = """
            {
              "<s>": 0,
              "<pad>": 1,
              "</s>": 2,
              "<unk>": 3,
              "__ar__": 128006,
              "__tr__": 128093,
              "▁السلام": 20017,
              "▁عليكم": 20018
            }
        """.trimIndent()

        val tokenizer = Small100Tokenizer.fromVocabJson(vocabJson, spec)
        val encoded = tokenizer.encode("السَّلَامُ عَلَيْكُمْ", targetLanguage = SupportedLanguage.TURKISH)
        assertArrayEquals(longArrayOf(128093L, 20017L, 20018L, 2L), encoded)
        assertTrue(tokenizer.languageTokenIds.contains(128006))
        assertTrue(tokenizer.languageTokenIds.contains(128093))
    }
}
