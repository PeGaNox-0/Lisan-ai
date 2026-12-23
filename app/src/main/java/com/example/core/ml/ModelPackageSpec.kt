package com.example.core.ml

import com.example.core.domain.model.ModelMetadataInfo
import org.json.JSONObject
import java.io.File

/**
 * Metadata contract read from `model_metadata.json` inside a local ONNX model package.
 * Keeps tensor names, special token IDs, and language prefixes configurable per model
 * instead of hardcoding assumptions for a single export.
 */
data class ModelPackageSpec(
    val id: String,
    val displayName: String,
    val version: String,
    val architecture: String,
    val license: String,
    val isCommercialFriendly: Boolean,
    val encoderFile: String,
    val decoderFile: String,
    val vocabFile: String,
    val encoderInputIdsName: String = "input_ids",
    val encoderAttentionMaskName: String = "attention_mask",
    val encoderOutputName: String = "last_hidden_state",
    val decoderInputIdsName: String = "input_ids",
    val decoderEncoderHiddenStatesName: String = "encoder_hidden_states",
    val decoderEncoderAttentionMaskName: String = "encoder_attention_mask",
    val decoderLogitsName: String = "logits",
    val bosTokenId: Int = 0,
    val padTokenId: Int = 1,
    val eosTokenId: Int = 2,
    val unkTokenId: Int = 3,
    val decoderStartTokenId: Int = 2,
    val langTokenPrefix: String = "__",
    val langTokenSuffix: String = "__",
    val prependTargetLangToEncoder: Boolean = true,
    val prependTargetLangToDecoder: Boolean = !prependTargetLangToEncoder,
    val maxSourceTokens: Int = 256,
    val maxTargetTokens: Int = 256,
    val checksums: Map<String, String> = emptyMap()
) {
    fun formatLanguageToken(languageCode: String): String =
        "$langTokenPrefix${languageCode.lowercase()}$langTokenSuffix"

    fun toMetadataInfo(primaryChecksum: String): ModelMetadataInfo = ModelMetadataInfo(
        id = id,
        displayName = displayName,
        version = version,
        architecture = architecture,
        license = license,
        sha256Checksum = primaryChecksum,
        isCommercialFriendly = isCommercialFriendly
    )

    companion object {
        const val METADATA_FILE_NAME = "model_metadata.json"
        const val CHECKSUMS_FILE_NAME = "SHA256SUMS.txt"

        fun fromJson(jsonString: String): ModelPackageSpec {
            val json = JSONObject(jsonString)
            val tensorObj = json.optJSONObject("tensors")
            val tokensObj = json.optJSONObject("specialTokens")
            val checksumsObj = json.optJSONObject("checksums")

            val checksumMap = buildMap {
                if (checksumsObj != null) {
                    val keys = checksumsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        put(key, checksumsObj.getString(key).lowercase())
                    }
                }
            }

            return ModelPackageSpec(
                id = json.getString("id"),
                displayName = json.optString("displayName", json.getString("id")),
                version = json.optString("version", "1.0.0"),
                architecture = json.optString("architecture", "m2m_100"),
                license = json.optString("license", "UNKNOWN"),
                isCommercialFriendly = json.optBoolean("isCommercialFriendly", false),
                encoderFile = json.optString("encoderFile", "encoder_model_quantized.onnx"),
                decoderFile = json.optString("decoderFile", "decoder_model_quantized.onnx"),
                vocabFile = json.optString("vocabFile", "vocab.json"),
                encoderInputIdsName = tensorObj?.optString("encoderInputIds", "input_ids") ?: "input_ids",
                encoderAttentionMaskName = tensorObj?.optString("encoderAttentionMask", "attention_mask") ?: "attention_mask",
                encoderOutputName = tensorObj?.optString("encoderOutput", "last_hidden_state") ?: "last_hidden_state",
                decoderInputIdsName = tensorObj?.optString("decoderInputIds", "input_ids") ?: "input_ids",
                decoderEncoderHiddenStatesName = tensorObj?.optString("decoderEncoderHiddenStates", "encoder_hidden_states") ?: "encoder_hidden_states",
                decoderEncoderAttentionMaskName = tensorObj?.optString("decoderEncoderAttentionMask", "encoder_attention_mask") ?: "encoder_attention_mask",
                decoderLogitsName = tensorObj?.optString("decoderLogits", "logits") ?: "logits",
                bosTokenId = tokensObj?.optInt("bosTokenId", 0) ?: 0,
                padTokenId = tokensObj?.optInt("padTokenId", 1) ?: 1,
                eosTokenId = tokensObj?.optInt("eosTokenId", 2) ?: 2,
                unkTokenId = tokensObj?.optInt("unkTokenId", 3) ?: 3,
                decoderStartTokenId = tokensObj?.optInt("decoderStartTokenId", 2) ?: 2,
                langTokenPrefix = tokensObj?.optString("langTokenPrefix", "__") ?: "__",
                langTokenSuffix = tokensObj?.optString("langTokenSuffix", "__") ?: "__",
                prependTargetLangToEncoder = tokensObj?.optBoolean("prependTargetLangToEncoder", true) ?: true,
                prependTargetLangToDecoder = tokensObj?.optBoolean(
                    "prependTargetLangToDecoder",
                    !(tokensObj.optBoolean("prependTargetLangToEncoder", true))
                ) ?: false,
                maxSourceTokens = json.optInt("maxSourceTokens", 256),
                maxTargetTokens = json.optInt("maxTargetTokens", 256),
                checksums = checksumMap
            )
        }

        fun loadFromDirectory(directory: File): ModelPackageSpec? {
            val file = File(directory, METADATA_FILE_NAME)
            if (!file.exists() || !file.isFile) return null
            return runCatching { fromJson(file.readText(Charsets.UTF_8)) }.getOrNull()
        }
    }
}

data class ResolvedModelPackage(
    val spec: ModelPackageSpec,
    val directory: File,
    val encoderFile: File,
    val decoderFile: File,
    val vocabFile: File,
    val checksumMap: Map<String, String>
)

data class InferenceMetrics(
    val initTimeMs: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val lastTokensGenerated: Int = 0,
    val lastChunksProcessed: Int = 0,
    val activeProvider: String = "CPU"
) {
    val tokensPerSecond: Double
        get() = if (lastLatencyMs > 0L) (lastTokensGenerated * 1000.0) / lastLatencyMs else 0.0
}
