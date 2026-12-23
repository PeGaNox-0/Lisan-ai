package com.example.core.documents

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Safe UTF-8 plain text and Markdown extractor with BOM stripping and size cap.
 */
object PlainTextDocumentExtractor {

    const val MAX_TEXT_BYTES: Int = 10 * 1024 * 1024 // 10 MB cap

    fun extract(inputStream: InputStream, isMarkdown: Boolean = false): ExtractedDocument {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_TEXT_BYTES) {
                throw IllegalArgumentException("Document exceeds maximum supported text size (10 MB).")
            }
            output.write(buffer, 0, read)
        }
        val raw = output.toByteArray().toString(StandardCharsets.UTF_8)
        val cleaned = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()

        val notes = if (isMarkdown) {
            "Markdown loaded locally with UTF-8 encoding and preserved paragraph breaks."
        } else {
            "Plain text loaded locally with UTF-8 encoding."
        }
        return ExtractedDocument(
            text = cleaned,
            pageCount = 1,
            isLikelyScanned = false,
            extractionNotes = notes
        )
    }
}
