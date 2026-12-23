package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.LisanDatabase
import com.example.core.database.RoomHistoryRepository
import com.example.core.dictionary.LocalTerminologyRepository
import com.example.core.documents.DocumentChunkRecord
import com.example.core.documents.DocumentFormat
import com.example.core.documents.DocumentProcessingRepository
import com.example.core.documents.DocumentStatus
import com.example.core.documents.DocumentStorageManager
import com.example.core.documents.DocxDocumentExtractor
import com.example.core.documents.MlKitLatinOcrEngine
import com.example.core.documents.OcrEngine
import com.example.core.documents.OcrResult
import com.example.core.documents.PlainTextDocumentExtractor
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationResult
import com.example.core.translation.DomainTranslationPipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6DocumentProcessingTest {

    private lateinit var context: Context
    private lateinit var db: LisanDatabase
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, LisanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "phase6_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun `plain text extractor strips BOM and preserves multilingual paragraphs`() {
        val raw = "\uFEFFالتوحيد أصل العقيدة.\r\n\r\nGüvenlik Konseyi toplandı.\r\n\r\nEnglish summary."
        val extracted = PlainTextDocumentExtractor.extract(
            ByteArrayInputStream(raw.toByteArray(StandardCharsets.UTF_8)),
            isMarkdown = false
        )

        assertFalse(extracted.text.startsWith("\uFEFF"))
        assertTrue(extracted.text.contains("التوحيد أصل العقيدة.\n\nGüvenlik Konseyi toplandı.\n\nEnglish summary."))
        assertEquals(1, extracted.pageCount)
    }

    @Test
    fun `docx extractor parses real zipped OOXML preserving paragraphs and breaks`() {
        val wordXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>مقاصد الشريعة</w:t></w:r></w:p>
                <w:p><w:r><w:t>Diplomatik</w:t></w:r><w:r><w:tab/><w:t>açıklama</w:t></w:r></w:p>
                <w:p><w:r><w:t>First line</w:t><w:br/><w:t>Second line</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val zipBytes = ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write(wordXml.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            out.toByteArray()
        }

        val extracted = DocxDocumentExtractor.extract(ByteArrayInputStream(zipBytes))
        val paragraphs = extracted.text.split("\n\n")
        assertEquals(3, paragraphs.size)
        assertEquals("مقاصد الشريعة", paragraphs[0])
        assertEquals("Diplomatik\taçıklama", paragraphs[1])
        assertEquals("First line\nSecond line", paragraphs[2])
    }

    @Test
    fun `document format detection handles all supported types`() {
        assertEquals(DocumentFormat.PDF, DocumentFormat.detect("report.pdf", null))
        assertEquals(DocumentFormat.DOCX, DocumentFormat.detect("brief.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        assertEquals(DocumentFormat.MARKDOWN, DocumentFormat.detect("notes.md", "text/markdown"))
        assertEquals(DocumentFormat.TXT, DocumentFormat.detect("draft.txt", "text/plain"))
        assertEquals(DocumentFormat.IMAGE, DocumentFormat.detect("scan.png", "image/png"))
    }

    @Test
    fun `ml kit latin ocr honestly reports script support`() = runBlocking {
        val ocr = MlKitLatinOcrEngine()
        assertTrue(ocr.supportsLanguage(SupportedLanguage.ENGLISH))
        assertTrue(ocr.supportsLanguage(SupportedLanguage.TURKISH))
        assertFalse(ocr.supportsLanguage(SupportedLanguage.ARABIC))

        val dummyBitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val result = ocr.recognizeBitmap(dummyBitmap, SupportedLanguage.ARABIC)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is UnsupportedOperationException)
        dummyBitmap.recycle()
        ocr.close()
    }

    @Test
    fun `document storage manager saves checkpoints and deletes cleanly`() {
        val storage = DocumentStorageManager(File(tempDir, "docs"))
        val chunks = listOf(
            DocumentChunkRecord(0, 0, "Hello world.", "Merhaba dünya.", warningCount = 0),
            DocumentChunkRecord(1, 1, "Second paragraph.", null, warningCount = 1)
        )
        storage.writeChunks("doc_abc", chunks)
        storage.writeExtractedText("doc_abc", "Hello world.\n\nSecond paragraph.")

        val loaded = storage.readChunks("doc_abc")
        assertEquals(2, loaded.size)
        assertEquals("Merhaba dünya.", loaded[0].translatedText)
        assertEquals(null, loaded[1].translatedText)
        assertEquals(1, loaded[1].warningCount)

        storage.deleteDocument("doc_abc")
        assertTrue(storage.readChunks("doc_abc").isEmpty())
    }

    @Test
    fun `document processing repository imports, chunks, translates, reconstructs, and logs history`() = runBlocking {
        val sourceFile = File(tempDir, "article.txt").apply {
            writeText("First paragraph 2026.\n\nSecond paragraph 42%.", Charsets.UTF_8)
        }
        val storage = DocumentStorageManager(File(tempDir, "repo_docs"))
        val historyRepo = RoomHistoryRepository(db.historyDao())
        val terminologyRepo = LocalTerminologyRepository()
        val pipeline = DomainTranslationPipeline(terminologyRepo)

        val testEngine = object : TranslationEngine {
            override val status: StateFlow<ModelStatus> =
                MutableStateFlow(ModelStatus.Ready("test-model", "1.0.0"))
            override fun isDirectionSupported(direction: TranslationDirection): Boolean = true
            override suspend fun initialize(): Result<Unit> = Result.success(Unit)
            override suspend fun translate(request: TranslationRequest): Result<TranslationResult> {
                return Result.success(
                    TranslationResult(
                        sourceText = request.text,
                        translatedText = "TR[${request.text}]",
                        direction = request.direction,
                        domain = request.domain,
                        latencyMs = 1L,
                        modelVersion = "1.0.0"
                    )
                )
            }
            override suspend fun release() {}
        }

        val noOpOcr = object : OcrEngine {
            override val engineName: String = "Test OCR"
            override val supportedLanguages: Set<SupportedLanguage> = setOf(SupportedLanguage.ENGLISH)
            override suspend fun recognizeBitmap(bitmap: Bitmap, language: SupportedLanguage): Result<OcrResult> =
                Result.success(OcrResult("OCR", 1, engineName))
        }

        val repo = DocumentProcessingRepository(
            context = context,
            documentDao = db.documentDao(),
            storage = storage,
            translationEngine = testEngine,
            domainPipeline = pipeline,
            ocrEngine = noOpOcr,
            historyRepository = historyRepo
        )

        val imported = repo.importAndExtract(
            uri = Uri.fromFile(sourceFile),
            sourceLanguage = SupportedLanguage.ENGLISH,
            targetLanguage = SupportedLanguage.TURKISH,
            domain = TranslationDomain.NEWS,
            explicitDisplayName = "article.txt",
            explicitMimeType = "text/plain"
        ).getOrThrow()

        assertEquals(DocumentStatus.READY_TO_TRANSLATE.raw, imported.status)
        assertEquals(2, imported.totalChunks)

        val finished = repo.translateDocument(imported).getOrThrow()
        assertEquals(DocumentStatus.COMPLETED.raw, finished.status)
        assertEquals(2, finished.completedChunks)

        val preview = repo.loadPreview(finished)
        assertTrue(preview.translatedText.contains("2026"))
        assertTrue(preview.translatedText.contains("42%"))
        assertTrue(preview.translatedText.contains("\n\n"))

        val history = historyRepo.allHistory.first()
        assertEquals(1, history.size)
        assertEquals(finished.id, history.first().documentId)

        repo.deleteDocument(finished.id)
        assertTrue(repo.documentsFlow.first().isEmpty())
    }
}
