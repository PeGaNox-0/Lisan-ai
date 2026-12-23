package com.example.core.ml

import android.content.Context
import com.example.core.common.AppConstants
import com.example.core.domain.model.ModelMetadataInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data class Downloading(
        val fileName: String,
        val fileIndex: Int,
        val totalFiles: Int,
        val downloadedBytes: Long,
        val totalExpectedBytes: Long
    ) : ModelDownloadState {
        val progress: Float
            get() = if (totalExpectedBytes > 0L) {
                (downloadedBytes.toFloat() / totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Preparing(val stepLabel: String) : ModelDownloadState
    data class Completed(val modelName: String) : ModelDownloadState
    data class Failed(val reason: String) : ModelDownloadState
    data object Cancelled : ModelDownloadState
}

/**
 * Optional, user-initiated model downloader backed by standard [HttpURLConnection].
 *
 * Downloads the quantized ONNX package directly from Hugging Face into app-private storage,
 * converts `tokenizer.json` to Lisan AI's `vocab.json`, computes SHA-256 checksums, writes
 * `model_metadata.json` / `SHA256SUMS.txt` / `LICENSE.txt`, and promotes the package atomically
 * to the active directory ready for [OnnxTranslationEngine].
 */
class ModelDownloader(
    private val context: Context,
    private val modelManager: OnnxModelManager
) {
    private val _downloadState = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    val downloadState: StateFlow<ModelDownloadState> = _downloadState.asStateFlow()

    private val activeModelDir: File
        get() = File(context.filesDir, "${AppConstants.MODEL_ASSETS_DIR}/active")

    private val stagingDir: File
        get() = File(context.filesDir, "${AppConstants.MODEL_ASSETS_DIR}/download_staging")

    suspend fun downloadAndInstall(
        spec: RemoteModelSpec = RemoteModelCatalog.DEFAULT_MODEL
    ): Result<ModelMetadataInfo> = withContext(Dispatchers.IO) {
        val stage = stagingDir
        try {
            // Require at least ~150 MB extra headroom above the model size for safe unpacking/vocab write.
            val requiredSpace = spec.totalApproxBytes + 150L * 1024L * 1024L
            val usable = context.filesDir.usableSpace
            if (usable in 1 until requiredSpace) {
                val freeMb = usable / (1024 * 1024)
                val reqMb = requiredSpace / (1024 * 1024)
                throw IllegalStateException(
                    "Not enough free storage space ($freeMb MB available, ~$reqMb MB recommended)."
                )
            }

            if (stage.exists()) stage.deleteRecursively()
            stage.mkdirs()

            var completedBytesPriorFiles = 0L
            val totalExpected = spec.files.sumOf { it.approxSizeBytes }

            spec.files.forEachIndexed { index, remoteFile ->
                currentCoroutineContext().ensureActive()
                val destination = File(stage, remoteFile.localFileName)
                val downloaded = downloadFileWithRedirects(
                    urlString = remoteFile.downloadUrl,
                    destination = destination,
                    onProgress = { fileBytes ->
                        _downloadState.value = ModelDownloadState.Downloading(
                            fileName = remoteFile.localFileName,
                            fileIndex = index + 1,
                            totalFiles = spec.files.size,
                            downloadedBytes = (completedBytesPriorFiles + fileBytes).coerceAtMost(totalExpected),
                            totalExpectedBytes = totalExpected
                        )
                    }
                )
                completedBytesPriorFiles += maxOf(downloaded, remoteFile.approxSizeBytes)
            }

            currentCoroutineContext().ensureActive()
            _downloadState.value = ModelDownloadState.Preparing("Converting tokenizer vocabulary…")
            val tokenizerFile = File(stage, spec.tokenizerJsonFile)
            val vocabFile = File(stage, spec.vocabFile)
            convertHfTokenizerJsonToVocabJson(tokenizerFile, vocabFile)

            currentCoroutineContext().ensureActive()
            _downloadState.value = ModelDownloadState.Preparing("Computing SHA-256 checksums…")
            val encoderFile = File(stage, spec.encoderFile)
            val decoderFile = File(stage, spec.decoderFile)
            val checksums = linkedMapOf(
                spec.encoderFile to modelManager.computeSha256(encoderFile),
                spec.decoderFile to modelManager.computeSha256(decoderFile),
                spec.vocabFile to modelManager.computeSha256(vocabFile)
            )

            val metadataJson = buildMetadataJson(spec, checksums)
            File(stage, ModelPackageSpec.METADATA_FILE_NAME).writeText(metadataJson, Charsets.UTF_8)

            val sumsText = checksums.entries.joinToString("\n") { (name, sha) -> "$sha  $name" } + "\n"
            File(stage, ModelPackageSpec.CHECKSUMS_FILE_NAME).writeText(sumsText, Charsets.UTF_8)

            File(stage, "LICENSE.txt").writeText(
                "Model: ${spec.sourceRepo}\n" +
                    "Base model: alirezamsh/small100\n" +
                    "License: ${spec.license}\n" +
                    "Source: ${spec.sourceUrl}\n",
                Charsets.UTF_8
            )

            // Remove the large raw tokenizer.json after vocab.json is built to save device space.
            tokenizerFile.delete()

            currentCoroutineContext().ensureActive()
            _downloadState.value = ModelDownloadState.Preparing("Activating model package…")
            val target = activeModelDir
            if (target.exists()) target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!stage.renameTo(target)) {
                stage.copyRecursively(target, overwrite = true)
                stage.deleteRecursively()
            }

            val resolvedSpec = ModelPackageSpec.fromJson(metadataJson)
            val metadataInfo = resolvedSpec.toMetadataInfo(checksums[spec.encoderFile].orEmpty())
            _downloadState.value = ModelDownloadState.Completed(spec.displayName)
            Result.success(metadataInfo)
        } catch (cancel: CancellationException) {
            if (stage.exists()) stage.deleteRecursively()
            _downloadState.value = ModelDownloadState.Cancelled
            throw cancel
        } catch (error: Throwable) {
            if (stage.exists()) stage.deleteRecursively()
            val message = error.message?.takeIf { it.isNotBlank() }
                ?: "Failed to download model package."
            _downloadState.value = ModelDownloadState.Failed(message)
            Result.failure(error)
        }
    }

    fun resetState() {
        _downloadState.value = ModelDownloadState.Idle
    }

    private suspend fun downloadFileWithRedirects(
        urlString: String,
        destination: File,
        onProgress: (Long) -> Unit
    ): Long {
        var currentUrl = urlString
        var redirects = 0
        while (redirects < MAX_REDIRECTS) {
            currentCoroutineContext().ensureActive()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LisanAI-Android/${AppConstants.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect missing Location header.")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Server returned HTTP $code for ${destination.name}")
                }

                var totalRead = 0L
                var lastReport = 0L
                val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                conn.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            totalRead += read
                            if (totalRead - lastReport >= PROGRESS_INTERVAL_BYTES) {
                                onProgress(totalRead)
                                lastReport = totalRead
                            }
                        }
                    }
                }
                onProgress(totalRead)
                return totalRead
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects while downloading ${destination.name}")
    }

    companion object {
        private const val MAX_REDIRECTS = 8
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
        private const val PROGRESS_INTERVAL_BYTES = 256L * 1024L

        /**
         * Converts a Hugging Face `tokenizer.json` into the flat `token -> id` `vocab.json`
         * format consumed by [Small100Tokenizer].
         * Supports both object-mapped `model.vocab` (`{token: id}`) and array-mapped Unigram
         * `model.vocab` (`[[token, score], ...]`), and overlays `added_tokens`.
         */
        fun convertHfTokenizerJsonToVocabJson(tokenizerFile: File, vocabOutFile: File): Int {
            val raw = tokenizerFile.readText(Charsets.UTF_8)
            val converted = convertHfTokenizerJsonString(raw)
            vocabOutFile.writeText(converted.first, Charsets.UTF_8)
            return converted.second
        }

        internal fun convertHfTokenizerJsonString(rawJson: String): Pair<String, Int> {
            val root = JSONObject(rawJson)
            val outVocab = JSONObject()
            var count = 0

            val modelObj = root.optJSONObject("model")
            val rawVocab = modelObj?.opt("vocab")
            when (rawVocab) {
                is JSONObject -> {
                    val keys = rawVocab.keys()
                    while (keys.hasNext()) {
                        val token = keys.next()
                        outVocab.put(token, rawVocab.getInt(token))
                        count++
                    }
                }

                is JSONArray -> {
                    for (i in 0 until rawVocab.length()) {
                        val entry = rawVocab.optJSONArray(i) ?: continue
                        if (entry.length() >= 1) {
                            val token = entry.getString(0)
                            outVocab.put(token, i)
                            count++
                        }
                    }
                }
            }

            val added = root.optJSONArray("added_tokens")
            if (added != null) {
                for (i in 0 until added.length()) {
                    val obj = added.optJSONObject(i) ?: continue
                    val content = obj.optString("content", "")
                    val id = obj.optInt("id", -1)
                    if (content.isNotEmpty() && id >= 0) {
                        if (!outVocab.has(content)) count++
                        outVocab.put(content, id)
                    }
                }
            }

            require(count > 0) { "Tokenizer JSON contains no vocabulary entries." }
            return outVocab.toString() to count
        }

        internal fun buildMetadataJson(
            spec: RemoteModelSpec,
            checksums: Map<String, String>
        ): String {
            val checksumsObj = JSONObject().apply {
                checksums.forEach { (k, v) -> put(k, v) }
            }
            val tensorsObj = JSONObject().apply {
                put("encoderInputIds", "input_ids")
                put("encoderAttentionMask", "attention_mask")
                put("encoderOutput", "last_hidden_state")
                put("decoderInputIds", "input_ids")
                put("decoderEncoderHiddenStates", "encoder_hidden_states")
                put("decoderEncoderAttentionMask", "encoder_attention_mask")
                put("decoderLogits", "logits")
            }
            val specialTokensObj = JSONObject().apply {
                put("bosTokenId", 0)
                put("padTokenId", 1)
                put("eosTokenId", 2)
                put("unkTokenId", 3)
                put("decoderStartTokenId", 2)
                put("langTokenPrefix", "__")
                put("langTokenSuffix", "__")
                put("prependTargetLangToEncoder", true)
                put("prependTargetLangToDecoder", false)
            }
            return JSONObject().apply {
                put("id", spec.id)
                put("displayName", spec.displayName)
                put("version", spec.version)
                put("architecture", spec.architecture)
                put("license", spec.license)
                put("isCommercialFriendly", spec.isCommercialFriendly)
                put("encoderFile", spec.encoderFile)
                put("decoderFile", spec.decoderFile)
                put("vocabFile", spec.vocabFile)
                put("maxSourceTokens", 256)
                put("maxTargetTokens", 256)
                put("tensors", tensorsObj)
                put("specialTokens", specialTokensObj)
                put("checksums", checksumsObj)
            }.toString(2)
        }
    }
}
