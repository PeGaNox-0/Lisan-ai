package com.example.core.ml

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class LiteRtBackendMode(val id: String, val label: String) {
    AUTO_GPU_CPU("auto", "Auto (GPU → CPU)"),
    CPU_ONLY("cpu", "CPU Only");

    companion object {
        fun fromId(id: String?): LiteRtBackendMode =
            entries.firstOrNull { it.id == id } ?: AUTO_GPU_CPU
    }
}

sealed interface LiteRtTransferState {
    data object Idle : LiteRtTransferState
    data class Downloading(
        val fileName: String,
        val downloadedBytes: Long,
        val totalExpectedBytes: Long
    ) : LiteRtTransferState {
        val progress: Float
            get() = if (totalExpectedBytes > 0L) {
                (downloadedBytes.toFloat() / totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Importing(
        val fileName: String,
        val copiedBytes: Long,
        val totalExpectedBytes: Long
    ) : LiteRtTransferState {
        val progress: Float
            get() = if (totalExpectedBytes > 0L) {
                (copiedBytes.toFloat() / totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Preparing(val stepLabel: String) : LiteRtTransferState
    data class Completed(val modelName: String) : LiteRtTransferState
    data class Failed(val reason: String) : LiteRtTransferState
    data object Cancelled : LiteRtTransferState
}

/**
 * Manages the on-device `.litertlm` bundle for Gemma 4 E4B-it inside app-private `filesDir`.
 *
 * - Never stores model bundles in `assets/` or inside the APK.
 * - Supports both direct user-initiated download from Hugging Face and offline SAF file import.
 * - Validates file size and writes `litert_metadata.json` atomically before activating.
 */
class LiteRtModelManager(
    private val context: Context,
    private val defaultSpec: LiteRtModelSpec = RemoteModelCatalog.GEMMA_4_E4B_IT,
    private val storageSubDir: String = "active"
) {
    private val _transferState = MutableStateFlow<LiteRtTransferState>(LiteRtTransferState.Idle)
    val transferState: StateFlow<LiteRtTransferState> = _transferState.asStateFlow()

    private val baseDir: File
        get() = File(context.filesDir, "models/litertlm")

    private val activeDir: File
        get() = File(baseDir, storageSubDir)

    private val stagingDir: File
        get() = File(baseDir, "${storageSubDir}_staging")

    private val metadataFile: File
        get() = File(activeDir, METADATA_FILE_NAME)

    fun resolveActiveModelFile(spec: LiteRtModelSpec = defaultSpec): File? {
        val meta = readMetadata(metadataFile)
        val fileName = meta?.optString("fileName", spec.fileName)?.takeIf { it.isNotBlank() }
            ?: spec.fileName
        val candidate = File(activeDir, fileName)
        return if (candidate.exists() && candidate.isFile && candidate.length() >= MIN_ACCEPTABLE_BYTES) {
            candidate
        } else {
            null
        }
    }

    fun getActiveModelInfo(): ModelMetadataInfo? {
        val modelFile = resolveActiveModelFile() ?: return null
        val meta = readMetadata(metadataFile)
        return if (meta != null) {
            metadataFromJson(meta)
        } else {
            val spec = defaultSpec
            ModelMetadataInfo(
                id = spec.id,
                displayName = spec.displayName,
                version = spec.version,
                architecture = spec.architecture,
                license = spec.license,
                sha256Checksum = "size:${modelFile.length()}",
                isCommercialFriendly = spec.isCommercialFriendly
            )
        }
    }

    fun getInstalledSizeBytes(): Long = resolveActiveModelFile()?.length() ?: 0L

    suspend fun downloadAndInstall(
        spec: LiteRtModelSpec = defaultSpec
    ): Result<ModelMetadataInfo> = withContext(Dispatchers.IO) {
        val stage = stagingDir
        try {
            val requiredSpace = spec.approxSizeBytes + EXTRA_HEADROOM_BYTES
            val usable = context.filesDir.usableSpace
            if (usable in 1 until requiredSpace) {
                val freeGb = usable / (1024.0 * 1024.0 * 1024.0)
                val reqGb = requiredSpace / (1024.0 * 1024.0 * 1024.0)
                throw IllegalStateException(
                    String.format(
                        java.util.Locale.US,
                        "Not enough free storage space (%.2f GB available, ~%.2f GB recommended for %s).",
                        freeGb,
                        reqGb,
                        spec.displayName
                    )
                )
            }

            if (stage.exists()) stage.deleteRecursively()
            stage.mkdirs()

            val targetStageFile = File(stage, spec.fileName)
            val downloadedBytes = downloadFileWithRedirects(
                urlString = spec.downloadUrl,
                destination = targetStageFile,
                expectedBytesHint = spec.approxSizeBytes,
                onProgress = { bytes, total ->
                    _transferState.value = LiteRtTransferState.Downloading(
                        fileName = spec.fileName,
                        downloadedBytes = bytes,
                        totalExpectedBytes = total
                    )
                }
            )

            validateBundleSize(downloadedBytes, spec)

            currentCoroutineContext().ensureActive()
            _transferState.value = LiteRtTransferState.Preparing("Activating ${spec.displayName}…")
            val metadataInfo = promoteStageToActive(stage, spec, downloadedBytes, sourceTag = "huggingface")
            _transferState.value = LiteRtTransferState.Completed(spec.displayName)
            Result.success(metadataInfo)
        } catch (cancel: CancellationException) {
            if (stage.exists()) stage.deleteRecursively()
            _transferState.value = LiteRtTransferState.Cancelled
            throw cancel
        } catch (error: Throwable) {
            if (stage.exists()) stage.deleteRecursively()
            val message = error.message?.takeIf { it.isNotBlank() }
                ?: "Failed to download ${spec.displayName}."
            _transferState.value = LiteRtTransferState.Failed(message)
            Result.failure(error)
        }
    }

    suspend fun importModelFromFileUri(
        uri: Uri,
        spec: LiteRtModelSpec = defaultSpec
    ): Result<ModelMetadataInfo> = withContext(Dispatchers.IO) {
        val stage = stagingDir
        try {
            val (displayFileName, reportedSize) = queryDisplayNameAndSize(uri)
            require(displayFileName.endsWith(".litertlm", ignoreCase = true)) {
                "Please select a valid .litertlm model file (selected: $displayFileName)."
            }

            val requiredSpace = maxOf(reportedSize, spec.minValidSizeBytes) + EXTRA_HEADROOM_BYTES
            val usable = context.filesDir.usableSpace
            if (usable in 1 until requiredSpace) {
                val freeGb = usable / (1024.0 * 1024.0 * 1024.0)
                val reqGb = requiredSpace / (1024.0 * 1024.0 * 1024.0)
                throw IllegalStateException(
                    String.format(
                        java.util.Locale.US,
                        "Not enough free storage space (%.2f GB available, ~%.2f GB needed).",
                        freeGb,
                        reqGb
                    )
                )
            }

            if (stage.exists()) stage.deleteRecursively()
            stage.mkdirs()

            val targetStageFile = File(stage, spec.fileName)
            val expectedTotal = if (reportedSize > 0L) reportedSize else spec.approxSizeBytes
            var copiedBytes = 0L
            var lastReport = 0L
            val buffer = ByteArray(COPY_BUFFER_BYTES)

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open selected .litertlm file.")
            inputStream.use { input ->
                targetStageFile.outputStream().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                        if (copiedBytes - lastReport >= PROGRESS_INTERVAL_BYTES) {
                            _transferState.value = LiteRtTransferState.Importing(
                                fileName = displayFileName,
                                copiedBytes = copiedBytes,
                                totalExpectedBytes = maxOf(expectedTotal, copiedBytes)
                            )
                            lastReport = copiedBytes
                        }
                    }
                }
            }

            _transferState.value = LiteRtTransferState.Importing(
                fileName = displayFileName,
                copiedBytes = copiedBytes,
                totalExpectedBytes = copiedBytes
            )

            validateBundleSize(copiedBytes, spec)

            currentCoroutineContext().ensureActive()
            _transferState.value = LiteRtTransferState.Preparing("Activating ${spec.displayName}…")
            val metadataInfo = promoteStageToActive(stage, spec, copiedBytes, sourceTag = "local_import")
            _transferState.value = LiteRtTransferState.Completed(spec.displayName)
            Result.success(metadataInfo)
        } catch (cancel: CancellationException) {
            if (stage.exists()) stage.deleteRecursively()
            _transferState.value = LiteRtTransferState.Cancelled
            throw cancel
        } catch (error: Throwable) {
            if (stage.exists()) stage.deleteRecursively()
            val message = error.message?.takeIf { it.isNotBlank() }
                ?: "Failed to import .litertlm model file."
            _transferState.value = LiteRtTransferState.Failed(message)
            Result.failure(error)
        }
    }

    suspend fun deleteActiveModel(): Boolean = withContext(Dispatchers.IO) {
        val deleted = if (activeDir.exists()) activeDir.deleteRecursively() else true
        _transferState.value = LiteRtTransferState.Idle
        deleted
    }

    fun resetState() {
        _transferState.value = LiteRtTransferState.Idle
    }

    private fun promoteStageToActive(
        stage: File,
        spec: LiteRtModelSpec,
        actualSizeBytes: Long,
        sourceTag: String
    ): ModelMetadataInfo {
        val metaJson = buildMetadataJson(spec, actualSizeBytes, sourceTag)
        File(stage, METADATA_FILE_NAME).writeText(metaJson, Charsets.UTF_8)
        File(stage, "LICENSE.txt").writeText(
            "Model: ${spec.sourceRepo}\n" +
                "File: ${spec.fileName}\n" +
                "License: ${spec.license}\n" +
                "Source: ${spec.sourceUrl}\n",
            Charsets.UTF_8
        )

        val target = activeDir
        if (target.exists()) target.deleteRecursively()
        target.parentFile?.mkdirs()
        if (!stage.renameTo(target)) {
            stage.copyRecursively(target, overwrite = true)
            stage.deleteRecursively()
        }
        return metadataFromJson(JSONObject(metaJson))
    }

    private suspend fun downloadFileWithRedirects(
        urlString: String,
        destination: File,
        expectedBytesHint: Long,
        onProgress: (Long, Long) -> Unit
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
                if (code == 401 || code == 403) {
                    throw IllegalStateException(
                        "Hugging Face returned HTTP $code. Download ${destination.name} manually in your browser after accepting any terms, then tap Import .litertlm File."
                    )
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Server returned HTTP $code for ${destination.name}")
                }

                val contentLength = conn.contentLengthLong
                val totalExpected = if (contentLength > 0L) contentLength else expectedBytesHint
                var totalRead = 0L
                var lastReport = 0L
                val buffer = ByteArray(COPY_BUFFER_BYTES)

                conn.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            totalRead += read
                            if (totalRead - lastReport >= PROGRESS_INTERVAL_BYTES) {
                                onProgress(totalRead, maxOf(totalExpected, totalRead))
                                lastReport = totalRead
                            }
                        }
                    }
                }
                onProgress(totalRead, totalRead)
                return totalRead
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects while downloading ${destination.name}")
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "model.litertlm"
        var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    name = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
        return name to size
    }

    private fun readMetadata(file: File): JSONObject? {
        if (!file.exists() || !file.isFile) return null
        return runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrNull()
    }

    companion object {
        const val METADATA_FILE_NAME = "litert_metadata.json"
        private const val MAX_REDIRECTS = 8
        private const val CONNECT_TIMEOUT_MS = 25_000
        private const val READ_TIMEOUT_MS = 120_000
        private const val COPY_BUFFER_BYTES = 128 * 1024
        private const val PROGRESS_INTERVAL_BYTES = 2L * 1024L * 1024L
        private const val EXTRA_HEADROOM_BYTES = 256L * 1024L * 1024L
        private const val MIN_ACCEPTABLE_BYTES = 50L * 1024L * 1024L

        internal fun validateBundleSize(actualBytes: Long, spec: LiteRtModelSpec) {
            if (actualBytes < spec.minValidSizeBytes) {
                val actualMb = actualBytes / (1024 * 1024)
                val minMb = spec.minValidSizeBytes / (1024 * 1024)
                throw IllegalStateException(
                    "Downloaded/imported file is too small ($actualMb MB; expected at least $minMb MB for ${spec.displayName})."
                )
            }
        }

        internal fun buildMetadataJson(
            spec: LiteRtModelSpec,
            actualSizeBytes: Long,
            sourceTag: String
        ): String = JSONObject().apply {
            put("id", spec.id)
            put("displayName", spec.displayName)
            put("version", spec.version)
            put("architecture", spec.architecture)
            put("license", spec.license)
            put("isCommercialFriendly", spec.isCommercialFriendly)
            put("fileName", spec.fileName)
            put("sourceRepo", spec.sourceRepo)
            put("sizeBytes", actualSizeBytes)
            put("sourceTag", sourceTag)
        }.toString(2)

        internal fun metadataFromJson(json: JSONObject): ModelMetadataInfo {
            val sizeBytes = json.optLong("sizeBytes", 0L)
            return ModelMetadataInfo(
                id = json.getString("id"),
                displayName = json.optString("displayName", json.getString("id")),
                version = json.optString("version", "4.0"),
                architecture = json.optString("architecture", "gemma4_litertlm"),
                license = json.optString("license", "Apache-2.0"),
                sha256Checksum = if (sizeBytes > 0L) "size:${sizeBytes}" else "local",
                isCommercialFriendly = json.optBoolean("isCommercialFriendly", true)
            )
        }
    }
}
