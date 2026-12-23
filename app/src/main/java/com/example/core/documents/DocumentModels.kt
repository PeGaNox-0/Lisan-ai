package com.example.core.documents

import android.graphics.Bitmap
import com.example.core.domain.model.SupportedLanguage

enum class DocumentFormat(val label: String, val extensions: Set<String>) {
    PDF("PDF", setOf("pdf")),
    DOCX("DOCX", setOf("docx")),
    TXT("TXT", setOf("txt")),
    MARKDOWN("MD", setOf("md", "markdown")),
    IMAGE("IMG", setOf("png", "jpg", "jpeg", "webp"));

    companion object {
        fun detect(fileName: String, mimeType: String?): DocumentFormat {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                mimeType == "application/pdf" || ext == "pdf" -> PDF
                mimeType == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" || ext == "docx" -> DOCX
                mimeType == "text/markdown" || ext == "md" || ext == "markdown" -> MARKDOWN
                mimeType?.startsWith("image/") == true || ext in IMAGE.extensions -> IMAGE
                else -> TXT
            }
        }
    }
}

enum class DocumentStatus(val raw: String) {
    IMPORTED("IMPORTED"),
    EXTRACTING("EXTRACTING"),
    READY_TO_TRANSLATE("READY_TO_TRANSLATE"),
    NEEDS_OCR("NEEDS_OCR"),
    OCR_UNSUPPORTED_SCRIPT("OCR_UNSUPPORTED_SCRIPT"),
    TRANSLATING("TRANSLATING"),
    PAUSED("PAUSED"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED");

    companion object {
        fun fromRaw(raw: String): DocumentStatus =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: IMPORTED
    }
}

data class ExtractedDocument(
    val text: String,
    val pageCount: Int,
    val isLikelyScanned: Boolean = false,
    val extractionNotes: String? = null
)

data class OcrResult(
    val text: String,
    val blockCount: Int,
    val engineName: String
)

/**
 * Abstraction for offline OCR engines so Turkish/English Latin OCR (bundled ML Kit)
 * can coexist cleanly with future external Arabic OCR packs (e.g., Tesseract ara.traineddata
 * or ONNX CRNN) without coupling the UI or document pipeline to one engine.
 */
interface OcrEngine {
    val engineName: String
    val supportedLanguages: Set<SupportedLanguage>

    fun supportsLanguage(language: SupportedLanguage): Boolean =
        language in supportedLanguages

    suspend fun recognizeBitmap(bitmap: Bitmap, language: SupportedLanguage): Result<OcrResult>
}
