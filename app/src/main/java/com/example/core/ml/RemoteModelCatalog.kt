package com.example.core.ml

data class RemoteModelFile(
    val remoteFileName: String,
    val localFileName: String,
    val downloadUrl: String,
    val approxSizeBytes: Long
)

data class RemoteModelSpec(
    val id: String,
    val displayName: String,
    val version: String,
    val architecture: String,
    val license: String,
    val isCommercialFriendly: Boolean,
    val sourceRepo: String,
    val sourceUrl: String,
    val encoderFile: String,
    val decoderFile: String,
    val tokenizerJsonFile: String,
    val vocabFile: String,
    val totalApproxBytes: Long,
    val files: List<RemoteModelFile>
)

/**
 * Verified remote catalog for optional user-initiated one-tap model downloads.
 * Translation, OCR, history, glossary, and documents always run 100% locally after download.
 */
object RemoteModelCatalog {

    val SMALL100_INT8 = RemoteModelSpec(
        id = "small100-int8",
        displayName = "SMaLL-100 INT8",
        version = "1.0.0",
        architecture = "m2m_100",
        license = "Apache-2.0",
        isCommercialFriendly = true,
        sourceRepo = "PEWTER/small100-onnx-int8",
        sourceUrl = "https://huggingface.co/PEWTER/small100-onnx-int8",
        encoderFile = "encoder.onnx",
        decoderFile = "decoder.onnx",
        tokenizerJsonFile = "tokenizer.json",
        vocabFile = "vocab.json",
        totalApproxBytes = 615_000_000L,
        files = listOf(
            RemoteModelFile(
                remoteFileName = "encoder.onnx",
                localFileName = "encoder.onnx",
                downloadUrl = "https://huggingface.co/PEWTER/small100-onnx-int8/resolve/main/encoder.onnx",
                approxSizeBytes = 287_359_609L
            ),
            RemoteModelFile(
                remoteFileName = "decoder.onnx",
                localFileName = "decoder.onnx",
                downloadUrl = "https://huggingface.co/PEWTER/small100-onnx-int8/resolve/main/decoder.onnx",
                approxSizeBytes = 317_356_857L
            ),
            RemoteModelFile(
                remoteFileName = "tokenizer.json",
                localFileName = "tokenizer.json",
                downloadUrl = "https://huggingface.co/PEWTER/small100-onnx-int8/resolve/main/tokenizer.json",
                approxSizeBytes = 10_000_000L
            )
        )
    )

    val DEFAULT_MODEL: RemoteModelSpec = SMALL100_INT8

    val GEMMA_4_E4B_IT = LiteRtModelSpec(
        id = "gemma-4-e4b-it",
        displayName = "Gemma 4 E4B-it",
        version = "4.0-e4b",
        architecture = "gemma4_litertlm",
        license = "Apache-2.0",
        isCommercialFriendly = true,
        sourceRepo = "litert-community/gemma-4-E4B-it-litert-lm",
        sourceUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm",
        fileName = "gemma-4-E4B-it.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        approxSizeBytes = 3_650_000_000L,
        minValidSizeBytes = 500_000_000L,
        recommendedRamGb = 8
    )

    val GEMMA_4_E2B_IT = LiteRtModelSpec(
        id = "gemma-4-e2b-it",
        displayName = "Gemma 4 E2B-it",
        version = "4.0-e2b",
        architecture = "gemma4_litertlm",
        license = "Apache-2.0",
        isCommercialFriendly = true,
        sourceRepo = "litert-community/gemma-4-E2B-it-litert-lm",
        sourceUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm",
        fileName = "gemma-4-E2B-it.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        approxSizeBytes = 2_580_000_000L,
        minValidSizeBytes = 500_000_000L,
        recommendedRamGb = 6
    )
}

data class LiteRtModelSpec(
    val id: String,
    val displayName: String,
    val version: String,
    val architecture: String,
    val license: String,
    val isCommercialFriendly: Boolean,
    val sourceRepo: String,
    val sourceUrl: String,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeBytes: Long,
    val minValidSizeBytes: Long,
    val recommendedRamGb: Int
)
