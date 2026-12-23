package com.example.core.documents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline digital PDF extractor backed by Apache PDFBox-Android (Apache 2.0)
 * plus Android's built-in [PdfRenderer] for rendering scanned pages to bitmaps for local OCR.
 */
object PdfDocumentExtractor {

    private val pdfBoxInitialized = AtomicBoolean(false)
    private const val MIN_DIGITAL_CHARS_PER_PAGE = 12
    private const val MAX_RENDER_WIDTH_PX = 1600

    fun ensureInitialized(context: Context) {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    suspend fun extractDigitalText(context: Context, pdfFile: File): ExtractedDocument =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            PDDocument.load(pdfFile).use { document ->
                val pageCount = document.numberOfPages
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    paragraphStart = "\n\n"
                }
                val rawText = stripper.getText(document).orEmpty()
                val normalized = rawText
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .replace(Regex("""\n{3,}"""), "\n\n")
                    .trim()

                val likelyScanned = pageCount > 0 &&
                    normalized.length < pageCount * MIN_DIGITAL_CHARS_PER_PAGE

                val note = when {
                    pageCount == 0 -> "PDF contains no pages."
                    likelyScanned ->
                        "Little or no embedded text found across $pageCount page(s); treat as scanned PDF for local OCR."
                    else ->
                        "Extracted Unicode text from $pageCount page(s) using offline PDFBox."
                }
                ExtractedDocument(
                    text = normalized,
                    pageCount = pageCount,
                    isLikelyScanned = likelyScanned,
                    extractionNotes = note
                )
            }
        }

    /**
     * Renders a single PDF page to a white-backed ARGB_8888 Bitmap using Android's native
     * [PdfRenderer] so scanned PDF pages can be passed directly to [OcrEngine].
     */
    suspend fun renderPageToBitmap(
        pdfFile: File,
        pageIndex: Int,
        targetWidthPx: Int = MAX_RENDER_WIDTH_PX
    ): Bitmap = withContext(Dispatchers.IO) {
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                require(pageIndex in 0 until renderer.pageCount) {
                    "Page index $pageIndex out of bounds (${renderer.pageCount} pages)."
                }
                renderer.openPage(pageIndex).use { page ->
                    val safeWidth = targetWidthPx.coerceIn(400, 2400)
                    val scale = safeWidth.toFloat() / page.width.coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(safeWidth, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }

    suspend fun getPageCount(pdfFile: File): Int = withContext(Dispatchers.IO) {
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }
    }
}
