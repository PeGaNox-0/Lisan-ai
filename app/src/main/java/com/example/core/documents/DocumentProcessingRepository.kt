package com.example.core.documents

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.database.DocumentDao
import com.example.core.database.DocumentEntity
import com.example.core.database.HistoryRepository
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import com.example.core.ml.TextSegmenter
import com.example.core.translation.DomainTranslationPipeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class DocumentPreview(
    val entity: DocumentEntity,
    val extractedText: String,
    val translatedText: String,
    val notes: String,
    val totalWarnings: Int,
    val chunkCount: Int,
    val completedChunks: Int
)

/**
 * Coordinates zero-permission SAF document import, offline extraction/OCR, chunked
 * domain-aware translation with Room-persisted progress, resume/cancel, and export.
 */
class DocumentProcessingRepository(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val storage: DocumentStorageManager,
    private val translationEngine: TranslationEngine,
    private val domainPipeline: DomainTranslationPipeline,
    private val ocrEngine: OcrEngine,
    private val historyRepository: HistoryRepository? = null
) {
    val documentsFlow: Flow<List<DocumentEntity>> = documentDao.observeAll()

    companion object {
        private const val MAX_IMPORT_BYTES = 40L * 1024L * 1024L // 40 MB safety cap
        private const val MAX_TOKENS_PER_DOC_CHUNK = 180
        private const val MAX_OCR_PAGES = 20

        /**
         * Conservative script-aware token estimator for chunk budgeting when a full tokenizer
         * isn't loaded into memory yet (Arabic morphologically rich words average more subwords).
         */
        fun estimateTokens(text: String, language: SupportedLanguage): Int {
            val words = text.trim().split(Regex("""\s+""")).count { it.isNotEmpty() }
            if (words == 0) return 0
            val multiplier = when (language) {
                SupportedLanguage.ARABIC -> 2.1f
                SupportedLanguage.TURKISH -> 1.8f
                SupportedLanguage.ENGLISH -> 1.35f
            }
            return (words * multiplier).toInt().coerceAtLeast(1)
        }
    }

    suspend fun importAndExtract(
        uri: Uri,
        sourceLanguage: SupportedLanguage,
        targetLanguage: SupportedLanguage,
        domain: TranslationDomain,
        explicitDisplayName: String? = null,
        explicitMimeType: String? = null
    ): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val resolvedName = explicitDisplayName ?: queryDisplayName(uri) ?: "document_${System.currentTimeMillis()}"
            val mimeType = explicitMimeType ?: resolver.getType(uri) ?: "application/octet-stream"
            val format = DocumentFormat.detect(resolvedName, mimeType)
            val ext = resolvedName.substringAfterLast('.', format.extensions.first()).lowercase()
            val docId = "doc_${UUID.randomUUID().toString().take(8)}"
            val now = System.currentTimeMillis()

            val initialEntity = DocumentEntity(
                id = docId,
                fileName = resolvedName,
                mimeType = mimeType,
                sourceLang = sourceLanguage.code,
                targetLang = targetLanguage.code,
                domain = domain.id,
                status = DocumentStatus.EXTRACTING.raw,
                totalChunks = 0,
                completedChunks = 0,
                createdAt = now,
                outputPath = null
            )
            documentDao.upsert(initialEntity)

            val localSource = storage.sourceFile(docId, ext)
            val copiedBytes = copyUriToFile(uri, localSource)
            if (copiedBytes <= 0L) {
                throw IllegalArgumentException("Selected file is empty or unreadable.")
            }

            processLocalSource(initialEntity, format, localSource, sourceLanguage)
        }
    }

    private suspend fun processLocalSource(
        baseEntity: DocumentEntity,
        format: DocumentFormat,
        localSource: File,
        sourceLanguage: SupportedLanguage
    ): DocumentEntity {
        val docId = baseEntity.id
        return try {
            when (format) {
                DocumentFormat.TXT -> {
                    val extracted = localSource.inputStream().use {
                        PlainTextDocumentExtractor.extract(it, isMarkdown = false)
                    }
                    finalizeExtraction(baseEntity, extracted, sourceLanguage)
                }

                DocumentFormat.MARKDOWN -> {
                    val extracted = localSource.inputStream().use {
                        PlainTextDocumentExtractor.extract(it, isMarkdown = true)
                    }
                    finalizeExtraction(baseEntity, extracted, sourceLanguage)
                }

                DocumentFormat.DOCX -> {
                    val extracted = localSource.inputStream().use {
                        DocxDocumentExtractor.extract(it)
                    }
                    finalizeExtraction(baseEntity, extracted, sourceLanguage)
                }

                DocumentFormat.PDF -> {
                    val extracted = PdfDocumentExtractor.extractDigitalText(context, localSource)
                    if (extracted.isLikelyScanned) {
                        storage.writeExtractedText(docId, extracted.text)
                        storage.writeNotes(
                            docId,
                            extracted.extractionNotes.orEmpty() +
                                if (!ocrEngine.supportsLanguage(sourceLanguage)) {
                                    "\nBundled offline OCR supports Turkish and English (Latin) only; Arabic OCR requires an external Arabic OCR pack."
                                } else {
                                    "\nTap Run Local OCR to extract text from scanned pages."
                                }
                        )
                        val updated = baseEntity.copy(
                            status = if (ocrEngine.supportsLanguage(sourceLanguage)) {
                                DocumentStatus.NEEDS_OCR.raw
                            } else {
                                DocumentStatus.OCR_UNSUPPORTED_SCRIPT.raw
                            }
                        )
                        documentDao.upsert(updated)
                        updated
                    } else {
                        finalizeExtraction(baseEntity, extracted, sourceLanguage)
                    }
                }

                DocumentFormat.IMAGE -> {
                    if (!ocrEngine.supportsLanguage(sourceLanguage)) {
                        storage.writeNotes(
                            docId,
                            "Bundled offline OCR supports Turkish and English (Latin script) only. " +
                                "Arabic image OCR requires an external Arabic OCR pack (such as Tesseract ara.traineddata)."
                        )
                        val updated = baseEntity.copy(status = DocumentStatus.OCR_UNSUPPORTED_SCRIPT.raw)
                        documentDao.upsert(updated)
                        updated
                    } else {
                        runOcrOnImageFile(baseEntity, localSource, sourceLanguage)
                    }
                }
            }
        } catch (error: Throwable) {
            storage.writeNotes(docId, error.message ?: "Failed to extract document text.")
            val failed = baseEntity.copy(status = DocumentStatus.FAILED.raw)
            documentDao.upsert(failed)
            failed
        }
    }

    suspend fun runOcrOnDocument(entity: DocumentEntity): Result<DocumentEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sourceLang = SupportedLanguage.fromCode(entity.sourceLang) ?: SupportedLanguage.ENGLISH
                if (!ocrEngine.supportsLanguage(sourceLang)) {
                    val updated = entity.copy(status = DocumentStatus.OCR_UNSUPPORTED_SCRIPT.raw)
                    storage.writeNotes(
                        entity.id,
                        "Bundled offline OCR supports Turkish and English (Latin script) only. " +
                            "Arabic scanned OCR requires an external Arabic OCR pack."
                    )
                    documentDao.upsert(updated)
                    return@runCatching updated
                }
                val sourceFile = storage.findSourceFile(entity.id)
                    ?: throw IllegalStateException("Local source copy not found.")
                val format = DocumentFormat.detect(entity.fileName, entity.mimeType)
                documentDao.upsert(entity.copy(status = DocumentStatus.EXTRACTING.raw))

                if (format == DocumentFormat.PDF) {
                    val totalPages = PdfDocumentExtractor.getPageCount(sourceFile).coerceAtMost(MAX_OCR_PAGES)
                    val pagesText = mutableListOf<String>()
                    var blocks = 0
                    for (pageIdx in 0 until totalPages) {
                        val bitmap = PdfDocumentExtractor.renderPageToBitmap(sourceFile, pageIdx)
                        try {
                            val ocrRes = ocrEngine.recognizeBitmap(bitmap, sourceLang).getOrThrow()
                            blocks += ocrRes.blockCount
                            if (ocrRes.text.isNotBlank()) pagesText.add(ocrRes.text)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                    val combined = pagesText.joinToString("\n\n")
                    val extracted = ExtractedDocument(
                        text = combined,
                        pageCount = totalPages,
                        isLikelyScanned = false,
                        extractionNotes = "Recognized $blocks text block(s) across $totalPages page(s) via ${ocrEngine.engineName}."
                    )
                    finalizeExtraction(entity, extracted, sourceLang)
                } else {
                    runOcrOnImageFile(entity, sourceFile, sourceLang)
                }
            }
        }

    private suspend fun runOcrOnImageFile(
        entity: DocumentEntity,
        imageFile: File,
        sourceLanguage: SupportedLanguage
    ): DocumentEntity {
        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
            ?: throw IllegalArgumentException("Unable to decode image bitmap.")
        return try {
            val ocrRes = ocrEngine.recognizeBitmap(bitmap, sourceLanguage).getOrThrow()
            val extracted = ExtractedDocument(
                text = ocrRes.text,
                pageCount = 1,
                isLikelyScanned = false,
                extractionNotes = "Recognized ${ocrRes.blockCount} text block(s) via ${ocrRes.engineName}."
            )
            finalizeExtraction(entity, extracted, sourceLanguage)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun finalizeExtraction(
        baseEntity: DocumentEntity,
        extracted: ExtractedDocument,
        sourceLanguage: SupportedLanguage
    ): DocumentEntity {
        val docId = baseEntity.id
        storage.writeExtractedText(docId, extracted.text)
        extracted.extractionNotes?.let { storage.writeNotes(docId, it) }

        val chunkRecords = buildChunkRecords(extracted.text, sourceLanguage)
        storage.writeChunks(docId, chunkRecords)

        val status = if (chunkRecords.isEmpty()) {
            DocumentStatus.FAILED.raw
        } else {
            DocumentStatus.READY_TO_TRANSLATE.raw
        }
        val updated = baseEntity.copy(
            status = status,
            totalChunks = chunkRecords.size,
            completedChunks = 0
        )
        documentDao.upsert(updated)
        return updated
    }

    internal fun buildChunkRecords(
        text: String,
        language: SupportedLanguage
    ): List<DocumentChunkRecord> {
        if (text.isBlank()) return emptyList()
        val paragraphs = TextSegmenter.segmentContextAware(
            text = text,
            maxTokensPerChunk = MAX_TOKENS_PER_DOC_CHUNK,
            tokenCounter = { estimateTokens(it, language) }
        )
        val flat = mutableListOf<DocumentChunkRecord>()
        paragraphs.forEachIndexed { pIdx, chunks ->
            chunks.forEach { chunk ->
                flat.add(
                    DocumentChunkRecord(
                        index = flat.size,
                        paragraphIndex = pIdx,
                        sourceText = chunk.text,
                        translatedText = null,
                        warningCount = 0
                    )
                )
            }
        }
        return flat
    }

    suspend fun translateDocument(
        entity: DocumentEntity,
        sessionOverrides: Map<String, String> = emptyMap(),
        preserveQuotations: Boolean = false
    ): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        val docId = entity.id
        val srcLang = SupportedLanguage.fromCode(entity.sourceLang) ?: SupportedLanguage.ARABIC
        val tgtLang = SupportedLanguage.fromCode(entity.targetLang) ?: SupportedLanguage.ENGLISH
        val domain = TranslationDomain.entries.firstOrNull {
            it.id.equals(entity.domain, ignoreCase = true)
        } ?: TranslationDomain.GENERAL
        val direction = TranslationDirection(srcLang, tgtLang)

        val chunks = storage.readChunks(docId).toMutableList()
        if (chunks.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No extracted chunks to translate."))
        }

        val initialDone = chunks.count { !it.translatedText.isNullOrBlank() }
        documentDao.upsert(
            entity.copy(
                status = DocumentStatus.TRANSLATING.raw,
                totalChunks = chunks.size,
                completedChunks = initialDone
            )
        )

        try {
            var completed = initialDone
            for (i in chunks.indices) {
                val chunk = chunks[i]
                if (!chunk.translatedText.isNullOrBlank()) continue

                val res = domainPipeline.translate(
                    engine = translationEngine,
                    text = chunk.sourceText,
                    direction = direction,
                    domain = domain,
                    sessionOverrides = sessionOverrides,
                    preserveQuotations = preserveQuotations
                ).getOrThrow()

                chunks[i] = chunk.copy(
                    translatedText = res.translatedText,
                    warningCount = res.warnings.size
                )
                completed++
                storage.writeChunks(docId, chunks)
                documentDao.upsert(
                    entity.copy(
                        status = DocumentStatus.TRANSLATING.raw,
                        totalChunks = chunks.size,
                        completedChunks = completed
                    )
                )
            }

            val reconstructed = reconstructDocument(chunks)
            storage.writeTranslatedText(docId, reconstructed)
            val finished = entity.copy(
                status = DocumentStatus.COMPLETED.raw,
                totalChunks = chunks.size,
                completedChunks = chunks.size,
                outputPath = storage.translatedOutputPath(docId)
            )
            documentDao.upsert(finished)

            historyRepository?.save(
                sourceText = storage.readExtractedText(docId).take(500),
                translatedText = reconstructed.take(500),
                direction = direction,
                domain = domain,
                documentId = docId
            )
            Result.success(finished)
        } catch (cancel: CancellationException) {
            val doneNow = chunks.count { !it.translatedText.isNullOrBlank() }
            documentDao.upsert(
                entity.copy(
                    status = DocumentStatus.PAUSED.raw,
                    totalChunks = chunks.size,
                    completedChunks = doneNow
                )
            )
            throw cancel
        } catch (error: Throwable) {
            val doneNow = chunks.count { !it.translatedText.isNullOrBlank() }
            storage.writeNotes(docId, error.message ?: "Translation failed.")
            documentDao.upsert(
                entity.copy(
                    status = DocumentStatus.FAILED.raw,
                    totalChunks = chunks.size,
                    completedChunks = doneNow
                )
            )
            Result.failure(error)
        }
    }

    internal fun reconstructDocument(chunks: List<DocumentChunkRecord>): String {
        val grouped = chunks
            .groupBy { it.paragraphIndex }
            .toSortedMap()
            .values
            .map { group ->
                group.sortedBy { it.index }.map { it.translatedText.orEmpty() }
            }
        return TextSegmenter.reconstruct(grouped)
    }

    suspend fun loadPreview(entity: DocumentEntity): DocumentPreview = withContext(Dispatchers.IO) {
        val chunks = storage.readChunks(entity.id)
        DocumentPreview(
            entity = entity,
            extractedText = storage.readExtractedText(entity.id),
            translatedText = storage.readTranslatedText(entity.id),
            notes = storage.readNotes(entity.id),
            totalWarnings = chunks.sumOf { it.warningCount },
            chunkCount = chunks.size,
            completedChunks = chunks.count { !it.translatedText.isNullOrBlank() }
        )
    }

    suspend fun exportToUri(entity: DocumentEntity, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val translated = storage.readTranslatedText(entity.id)
                val payload = translated.ifBlank { storage.readExtractedText(entity.id) }
                require(payload.isNotBlank()) { "Nothing to export yet." }
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Unable to open output stream.")
            }
        }

    suspend fun deleteDocument(docId: String) = withContext(Dispatchers.IO) {
        storage.deleteDocument(docId)
        documentDao.deleteById(docId)
    }

    private fun copyUriToFile(uri: Uri, destination: File): Long {
        val resolver = context.contentResolver
        var total = 0L
        resolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMPORT_BYTES) {
                        throw IllegalArgumentException("Document exceeds maximum size limit (40 MB).")
                    }
                    output.write(buffer, 0, read)
                }
            }
        } ?: throw IllegalArgumentException("Could not open selected document.")
        return total
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
