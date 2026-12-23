package com.example.core.documents

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class DocumentChunkRecord(
    val index: Int,
    val paragraphIndex: Int,
    val sourceText: String,
    val translatedText: String? = null,
    val warningCount: Int = 0
)

/**
 * Private app-storage file manager for imported documents, extracted text,
 * resumable chunk checkpoints, and reconstructed translated output.
 */
class DocumentStorageManager(private val rootDir: File) {

    init {
        if (!rootDir.exists()) rootDir.mkdirs()
    }

    fun docDir(docId: String): File {
        val safeId = docId.replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
        return File(rootDir, safeId).apply { if (!exists()) mkdirs() }
    }

    fun sourceFile(docId: String, extension: String): File {
        val safeExt = extension.lowercase().replace(Regex("""[^a-z0-9]"""), "").ifEmpty { "bin" }
        return File(docDir(docId), "source.$safeExt")
    }

    fun findSourceFile(docId: String): File? {
        return docDir(docId).listFiles()?.firstOrNull { it.name.startsWith("source.") }
    }

    fun writeExtractedText(docId: String, text: String) {
        File(docDir(docId), "extracted.txt").writeText(text, Charsets.UTF_8)
    }

    fun readExtractedText(docId: String): String {
        val file = File(docDir(docId), "extracted.txt")
        return if (file.exists()) file.readText(Charsets.UTF_8) else ""
    }

    fun writeTranslatedText(docId: String, text: String) {
        File(docDir(docId), "translated.txt").writeText(text, Charsets.UTF_8)
    }

    fun readTranslatedText(docId: String): String {
        val file = File(docDir(docId), "translated.txt")
        return if (file.exists()) file.readText(Charsets.UTF_8) else ""
    }

    fun writeNotes(docId: String, notes: String) {
        File(docDir(docId), "notes.txt").writeText(notes, Charsets.UTF_8)
    }

    fun readNotes(docId: String): String {
        val file = File(docDir(docId), "notes.txt")
        return if (file.exists()) file.readText(Charsets.UTF_8) else ""
    }

    fun writeChunks(docId: String, chunks: List<DocumentChunkRecord>) {
        val array = JSONArray()
        chunks.forEach { chunk ->
            array.put(
                JSONObject().apply {
                    put("index", chunk.index)
                    put("paragraphIndex", chunk.paragraphIndex)
                    put("sourceText", chunk.sourceText)
                    chunk.translatedText?.let { put("translatedText", it) }
                    put("warningCount", chunk.warningCount)
                }
            )
        }
        File(docDir(docId), "chunks.json").writeText(array.toString(), Charsets.UTF_8)
    }

    fun readChunks(docId: String): List<DocumentChunkRecord> {
        val file = File(docDir(docId), "chunks.json")
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        DocumentChunkRecord(
                            index = obj.getInt("index"),
                            paragraphIndex = obj.getInt("paragraphIndex"),
                            sourceText = obj.getString("sourceText"),
                            translatedText = if (obj.has("translatedText") && !obj.isNull("translatedText")) {
                                obj.getString("translatedText")
                            } else {
                                null
                            },
                            warningCount = obj.optInt("warningCount", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun translatedOutputPath(docId: String): String =
        File(docDir(docId), "translated.txt").absolutePath

    fun deleteDocument(docId: String) {
        val dir = docDir(docId)
        if (dir.exists()) dir.deleteRecursively()
    }
}
