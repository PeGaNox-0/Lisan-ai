package com.example.core.ml

/**
 * Paragraph- and sentence-aware text segmenter for Arabic, Turkish, and English.
 * Preserves paragraph boundaries so translated output reconstructs document structure
 * without slicing blindly mid-sentence or mid-word.
 */
object TextSegmenter {

    data class TextParagraph(
        val segments: List<String>
    )

    data class ContextChunk(
        val paragraphIndex: Int,
        val segmentIndex: Int,
        val text: String,
        val previousContext: String?
    )

    private val sentenceBoundaryRegex = Regex("""(?<=[.!?؟؛۔…]["”»)]?)\s+""")

    fun segmentIntoParagraphs(text: String, maxCharsPerChunk: Int = 420): List<TextParagraph> {
        if (text.isBlank()) return emptyList()

        val rawParagraphs = text.replace("\r\n", "\n").split(Regex("""\n{2,}"""))
        return rawParagraphs.mapNotNull { paragraph ->
            val trimmed = paragraph.trim()
            if (trimmed.isEmpty()) return@mapNotNull null

            val sentences = trimmed.split(sentenceBoundaryRegex)
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val chunks = mutableListOf<String>()
            val buffer = StringBuilder()

            for (sentence in sentences) {
                if (sentence.length > maxCharsPerChunk) {
                    if (buffer.isNotEmpty()) {
                        chunks.add(buffer.toString())
                        buffer.clear()
                    }
                    chunks.addAll(splitByWhitespace(sentence, maxCharsPerChunk))
                } else if (buffer.isEmpty()) {
                    buffer.append(sentence)
                } else if (buffer.length + 1 + sentence.length <= maxCharsPerChunk) {
                    buffer.append(' ').append(sentence)
                } else {
                    chunks.add(buffer.toString())
                    buffer.clear()
                    buffer.append(sentence)
                }
            }
            if (buffer.isNotEmpty()) {
                chunks.add(buffer.toString())
            }
            TextParagraph(segments = chunks)
        }
    }

    /**
     * Token-budget and protected-span-aware segmentation for specialized & long documents.
     * Never assumes fixed character counts equal fixed token counts: callers supply a real
     * [tokenCounter] (e.g., backed by [Small100Tokenizer] or a script-aware estimator when no
     * tokenizer is loaded yet).
     */
    fun segmentContextAware(
        text: String,
        maxTokensPerChunk: Int,
        tokenCounter: (String) -> Int,
        protectedSpanPattern: Regex = Regex("""\[\[LSN_[A-Z]+_\d{3}]]""")
    ): List<List<ContextChunk>> {
        if (text.isBlank()) return emptyList()
        val safeMaxTokens = maxTokensPerChunk.coerceAtLeast(16)

        val rawParagraphs = text.replace("\r\n", "\n").split(Regex("""\n{2,}"""))
        val result = mutableListOf<List<ContextChunk>>()
        var globalPreviousTail: String? = null

        rawParagraphs.forEachIndexed { rawIdx, rawParagraph ->
            val trimmed = rawParagraph.trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            val sentences = splitSentencesPreservingSpans(trimmed, protectedSpanPattern)
            val paragraphChunks = mutableListOf<ContextChunk>()
            val buffer = StringBuilder()

            fun flushBuffer() {
                if (buffer.isNotEmpty()) {
                    val chunkText = buffer.toString()
                    paragraphChunks.add(
                        ContextChunk(
                            paragraphIndex = rawIdx,
                            segmentIndex = paragraphChunks.size,
                            text = chunkText,
                            previousContext = globalPreviousTail
                        )
                    )
                    globalPreviousTail = extractTrailingContext(chunkText)
                    buffer.clear()
                }
            }

            for (sentence in sentences) {
                val sentenceTokens = tokenCounter(sentence)
                if (sentenceTokens > safeMaxTokens) {
                    flushBuffer()
                    val subChunks = splitByAtomicUnits(
                        text = sentence,
                        maxTokens = safeMaxTokens,
                        tokenCounter = tokenCounter,
                        protectedSpanPattern = protectedSpanPattern
                    )
                    for (sub in subChunks) {
                        paragraphChunks.add(
                            ContextChunk(
                                paragraphIndex = rawIdx,
                                segmentIndex = paragraphChunks.size,
                                text = sub,
                                previousContext = globalPreviousTail
                            )
                        )
                        globalPreviousTail = extractTrailingContext(sub)
                    }
                } else if (buffer.isEmpty()) {
                    buffer.append(sentence)
                } else {
                    val candidate = "$buffer $sentence"
                    if (tokenCounter(candidate) <= safeMaxTokens) {
                        buffer.append(' ').append(sentence)
                    } else {
                        flushBuffer()
                        buffer.append(sentence)
                    }
                }
            }
            flushBuffer()
            if (paragraphChunks.isNotEmpty()) {
                result.add(paragraphChunks)
            }
        }
        return result
    }

    fun reconstruct(translatedParagraphs: List<List<String>>): String {
        return translatedParagraphs.joinToString(separator = "\n\n") { segments ->
            segments.joinToString(separator = " ")
        }
    }

    private fun splitSentencesPreservingSpans(
        paragraph: String,
        protectedSpanPattern: Regex
    ): List<String> {
        val protectedRanges = protectedSpanPattern.findAll(paragraph).map { it.range }.toList()
        if (protectedRanges.isEmpty()) {
            return paragraph.split(sentenceBoundaryRegex).map { it.trim() }.filter { it.isNotEmpty() }
        }

        val sentences = mutableListOf<String>()
        var lastStart = 0
        for (match in sentenceBoundaryRegex.findAll(paragraph)) {
            val insideProtected = protectedRanges.any { match.range.first in it || match.range.last in it }
            if (!insideProtected) {
                val slice = paragraph.substring(lastStart, match.range.first).trim()
                if (slice.isNotEmpty()) sentences.add(slice)
                lastStart = match.range.last + 1
            }
        }
        val tail = paragraph.substring(lastStart).trim()
        if (tail.isNotEmpty()) sentences.add(tail)
        return sentences
    }

    /**
     * Splits an oversized sentence on whitespace while treating each protected placeholder token
     * as an indivisible unit.
     */
    private fun splitByAtomicUnits(
        text: String,
        maxTokens: Int,
        tokenCounter: (String) -> Int,
        protectedSpanPattern: Regex
    ): List<String> {
        val units = mutableListOf<String>()
        var cursor = 0
        for (match in protectedSpanPattern.findAll(text)) {
            if (match.range.first > cursor) {
                val before = text.substring(cursor, match.range.first)
                units.addAll(before.split(Regex("""\s+""")).filter { it.isNotEmpty() })
            }
            units.add(match.value)
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            units.addAll(text.substring(cursor).split(Regex("""\s+""")).filter { it.isNotEmpty() })
        }

        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (unit in units) {
            if (current.isEmpty()) {
                current.append(unit)
            } else {
                val candidate = "$current $unit"
                if (tokenCounter(candidate) <= maxTokens) {
                    current.append(' ').append(unit)
                } else {
                    chunks.add(current.toString())
                    current.clear()
                    current.append(unit)
                }
            }
        }
        if (current.isNotEmpty()) chunks.add(current.toString())
        return chunks
    }

    private fun extractTrailingContext(text: String, maxChars: Int = 80): String {
        val trimmed = text.trim()
        return if (trimmed.length <= maxChars) trimmed else trimmed.takeLast(maxChars)
    }

    private fun splitByWhitespace(text: String, maxChars: Int): List<String> {
        val words = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        val current = StringBuilder()
        for (word in words) {
            if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= maxChars) {
                current.append(' ').append(word)
            } else {
                result.add(current.toString())
                current.clear()
                current.append(word)
            }
        }
        if (current.isNotEmpty()) {
            result.add(current.toString())
        }
        return result
    }
}
