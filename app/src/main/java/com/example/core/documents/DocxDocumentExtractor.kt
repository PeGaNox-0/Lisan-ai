package com.example.core.documents

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Pure-Kotlin OOXML (.docx) extractor.
 * Parses `word/document.xml` from the ZIP package with strict entry-size caps and
 * DTD/entity resolution disabled to prevent zip-bomb and XXE issues.
 */
object DocxDocumentExtractor {

    private const val MAX_DOCUMENT_XML_BYTES = 20 * 1024 * 1024 // 20 MB uncompressed cap
    private const val DOCUMENT_XML_PATH = "word/document.xml"

    fun extract(inputStream: InputStream): ExtractedDocument {
        var documentXmlBytes: ByteArray? = null
        var hasImages = false

        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalizedName = entry.name.replace('\\', '/')
                    if (normalizedName == DOCUMENT_XML_PATH) {
                        documentXmlBytes = readBounded(zip, MAX_DOCUMENT_XML_BYTES)
                    } else if (normalizedName.startsWith("word/media/")) {
                        hasImages = true
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val xmlBytes = documentXmlBytes
            ?: throw IllegalArgumentException("Invalid DOCX archive: missing word/document.xml")

        val extracted = parseWordDocumentXml(xmlBytes)
        val note = when {
            extracted.isBlank() && hasImages ->
                "DOCX contains embedded images with no selectable text."
            hasImages ->
                "Extracted selectable text from DOCX (embedded images skipped)."
            else ->
                "Extracted paragraphs cleanly from DOCX word/document.xml."
        }
        return ExtractedDocument(
            text = extracted,
            pageCount = 1,
            isLikelyScanned = extracted.isBlank() && hasImages,
            extractionNotes = note
        )
    }

    internal fun parseWordDocumentXml(xmlBytes: ByteArray): String {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
        }
        runCatching {
            factory.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false)
        }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val paragraphs = mutableListOf<String>()
        val currentParagraph = StringBuilder()
        var inTextElement = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val localName = parser.name
            when (eventType) {
                XmlPullParser.START_TAG -> when (localName) {
                    "t" -> inTextElement = true
                    "tab" -> currentParagraph.append('\t')
                    "br", "cr" -> currentParagraph.append('\n')
                }

                XmlPullParser.TEXT -> {
                    if (inTextElement) {
                        currentParagraph.append(parser.text.orEmpty())
                    }
                }

                XmlPullParser.END_TAG -> when (localName) {
                    "t" -> inTextElement = false
                    "p" -> {
                        val line = currentParagraph.toString().trim()
                        if (line.isNotEmpty()) {
                            paragraphs.add(line)
                        }
                        currentParagraph.clear()
                    }
                }
            }
            eventType = parser.next()
        }

        val trailing = currentParagraph.toString().trim()
        if (trailing.isNotEmpty()) {
            paragraphs.add(trailing)
        }

        return paragraphs.joinToString(separator = "\n\n")
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("DOCX XML exceeds safe memory limit (20 MB).")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
