package com.example.core.ml

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.core.common.AppConstants
import com.example.core.domain.model.ModelMetadataInfo
import com.example.core.domain.repository.ModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed interface ModelImportState {
    data object Idle : ModelImportState
    data class Importing(val fileName: String, val copiedBytes: Long) : ModelImportState
    data class Completed(val modelName: String) : ModelImportState
    data class Failed(val reason: String) : ModelImportState
}

/**
 * Offline-first model package manager.
 *
 * Discovers real model packages from app-private storage (`filesDir/models/translation/active`)
 * or bundled APK assets (`assets/models/translation`), imports user-selected model folders via
 * Android Storage Access Framework, and validates SHA-256 checksums using streaming I/O.
 */
class OnnxModelManager(
    private val context: Context
) : ModelManager {

    private val activeModelDir: File
        get() = File(context.filesDir, "${AppConstants.MODEL_ASSETS_DIR}/active")

    private val _importState = MutableStateFlow<ModelImportState>(ModelImportState.Idle)
    val importState: StateFlow<ModelImportState> = _importState.asStateFlow()

    override suspend fun discoverBundledModels(): List<ModelMetadataInfo> = withContext(Dispatchers.IO) {
        val models = mutableListOf<ModelMetadataInfo>()
        resolveActivePackage()?.let { pkg ->
            val primaryHash = pkg.checksumMap[pkg.spec.encoderFile].orEmpty()
            models.add(pkg.spec.toMetadataInfo(primaryHash))
        }
        models
    }

    override suspend fun verifyIntegrity(modelId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val pkg = resolveActivePackage()
                ?: throw IllegalStateException("No local model package found")
            require(pkg.spec.id == modelId) {
                "Model ID mismatch: expected $modelId, found ${pkg.spec.id}"
            }
            if (pkg.checksumMap.isEmpty()) {
                return@runCatching pkg.encoderFile.exists() &&
                    pkg.decoderFile.exists() &&
                    pkg.vocabFile.exists()
            }
            for ((fileName, expectedSha) in pkg.checksumMap) {
                currentCoroutineContext().ensureActive()
                val target = File(pkg.directory, fileName)
                if (!target.exists() || !target.isFile) return@runCatching false
                val actualSha = computeSha256(target)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    return@runCatching false
                }
            }
            true
        }
    }

    override suspend fun getActiveModel(): ModelMetadataInfo? = withContext(Dispatchers.IO) {
        resolveActivePackage()?.let { pkg ->
            val primaryHash = pkg.checksumMap[pkg.spec.encoderFile].orEmpty()
            pkg.spec.toMetadataInfo(primaryHash)
        }
    }

    override suspend fun releaseResources() {
        _importState.value = ModelImportState.Idle
    }

    suspend fun resolveActivePackage(): ResolvedModelPackage? = withContext(Dispatchers.IO) {
        extractBundledAssetsIfPresent()
        val dir = activeModelDir
        if (!dir.exists() || !dir.isDirectory) return@withContext null

        val spec = ModelPackageSpec.loadFromDirectory(dir) ?: return@withContext null
        val encoder = File(dir, spec.encoderFile)
        val decoder = File(dir, spec.decoderFile)
        val vocab = File(dir, spec.vocabFile)
        if (!encoder.exists() || !decoder.exists() || !vocab.exists()) {
            return@withContext null
        }

        val fileChecksums = parseChecksumsFile(File(dir, ModelPackageSpec.CHECKSUMS_FILE_NAME))
        val mergedChecksums = spec.checksums + fileChecksums

        ResolvedModelPackage(
            spec = spec,
            directory = dir,
            encoderFile = encoder,
            decoderFile = decoder,
            vocabFile = vocab,
            checksumMap = mergedChecksums
        )
    }

    /**
     * Imports a user-selected local model directory via Storage Access Framework (`OpenDocumentTree`).
     * Never accesses broad storage permissions.
     */
    suspend fun importModelFromTreeUri(treeUri: Uri): Result<ModelMetadataInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val stagingDir = File(context.filesDir, "${AppConstants.MODEL_ASSETS_DIR}/staging")
                if (stagingDir.exists()) stagingDir.deleteRecursively()
                stagingDir.mkdirs()

                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                )

                var copiedAny = false
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                    while (cursor.moveToNext()) {
                        currentCoroutineContext().ensureActive()
                        val childId = cursor.getString(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val mime = cursor.getString(mimeCol)
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                        if (!isAllowedModelFile(name)) continue

                        val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        val dest = File(stagingDir, name)
                        copyUriToFile(childUri, dest, name)
                        copiedAny = true
                    }
                }

                if (!copiedAny) {
                    stagingDir.deleteRecursively()
                    throw IllegalArgumentException("Selected folder contains no supported model files.")
                }

                val spec = ModelPackageSpec.loadFromDirectory(stagingDir)
                    ?: run {
                        stagingDir.deleteRecursively()
                        throw IllegalArgumentException("Missing valid ${ModelPackageSpec.METADATA_FILE_NAME} in selected folder.")
                    }

                val encoder = File(stagingDir, spec.encoderFile)
                val decoder = File(stagingDir, spec.decoderFile)
                val vocab = File(stagingDir, spec.vocabFile)
                if (!encoder.exists() || !decoder.exists() || !vocab.exists()) {
                    stagingDir.deleteRecursively()
                    throw IllegalArgumentException(
                        "Package incomplete. Required: ${spec.encoderFile}, ${spec.decoderFile}, ${spec.vocabFile}."
                    )
                }

                val checksumFile = File(stagingDir, ModelPackageSpec.CHECKSUMS_FILE_NAME)
                val checksums = spec.checksums + parseChecksumsFile(checksumFile)
                for ((fileName, expectedSha) in checksums) {
                    currentCoroutineContext().ensureActive()
                    val target = File(stagingDir, fileName)
                    if (target.exists() && target.isFile) {
                        val actual = computeSha256(target)
                        if (!actual.equals(expectedSha, ignoreCase = true)) {
                            stagingDir.deleteRecursively()
                            throw SecurityException("SHA-256 verification failed for $fileName.")
                        }
                    }
                }

                val targetDir = activeModelDir
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.parentFile?.mkdirs()
                if (!stagingDir.renameTo(targetDir)) {
                    stagingDir.copyRecursively(targetDir, overwrite = true)
                    stagingDir.deleteRecursively()
                }

                _importState.value = ModelImportState.Completed(spec.displayName)
                spec.toMetadataInfo(checksums[spec.encoderFile].orEmpty())
            }.onFailure { error ->
                _importState.value = ModelImportState.Failed(error.message ?: "Model import failed")
            }
        }

    fun clearImportState() {
        _importState.value = ModelImportState.Idle
    }

    private suspend fun copyUriToFile(uri: Uri, destination: File, displayName: String) {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    total += read
                    _importState.value = ModelImportState.Importing(displayName, total)
                }
            }
        } ?: throw IllegalStateException("Unable to read selected file: $displayName")
    }

    private fun extractBundledAssetsIfPresent() {
        val assetEntries = runCatching {
            context.assets.list(AppConstants.MODEL_ASSETS_DIR)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        if (!assetEntries.contains(ModelPackageSpec.METADATA_FILE_NAME)) return
        val destDir = activeModelDir
        if (File(destDir, ModelPackageSpec.METADATA_FILE_NAME).exists()) return

        destDir.mkdirs()
        for (entry in assetEntries) {
            if (!isAllowedModelFile(entry)) continue
            val dest = File(destDir, entry)
            runCatching {
                context.assets.open("${AppConstants.MODEL_ASSETS_DIR}/$entry").use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output, bufferSize = COPY_BUFFER_BYTES)
                    }
                }
            }
        }
    }

    private fun isAllowedModelFile(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".onnx") ||
            lower.endsWith(".json") ||
            lower.endsWith(".model") ||
            lower.endsWith(".txt")
    }

    private fun parseChecksumsFile(file: File): Map<String, String> {
        if (!file.exists() || !file.isFile) return emptyMap()
        return buildMap {
            file.forEachLine(Charsets.UTF_8) { line ->
                val parts = line.trim().split(Regex("""\s+"""))
                if (parts.size >= 2) {
                    val hash = parts[0].lowercase()
                    val name = parts[1].removePrefix("*").substringAfterLast('/')
                    if (hash.length == 64 && name.isNotBlank()) {
                        put(name, hash)
                    }
                }
            }
        }
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val COPY_BUFFER_BYTES = 64 * 1024
    }
}
