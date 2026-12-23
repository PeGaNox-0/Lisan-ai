package com.example.core.translation

import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.TranslationWarning
import com.example.core.domain.model.WarningCode
import com.example.core.domain.model.WarningSeverity

enum class ProtectedSpanKind(val tokenTag: String) {
    URL("URL"),
    EMAIL("EMAIL"),
    VERSION("VER"),
    DATE("DATE"),
    NUMBER("NUM"),
    RELIGIOUS_REF("REF"),
    QUOTATION("QTE")
}

data class ProtectedSpan(
    val placeholder: String,
    val originalText: String,
    val kind: ProtectedSpanKind,
    val startIndex: Int,
    val endIndex: Int
)

data class ProtectedTextResult(
    val maskedText: String,
    val spans: List<ProtectedSpan>
)

data class RestorationResult(
    val restoredText: String,
    val missingPlaceholders: List<ProtectedSpan>,
    val malformedPlaceholders: List<String>,
    val warnings: List<TranslationWarning>
)

/**
 * Reusable placeholder-based span protection and restoration processor.
 *
 * Uses compact ASCII sentinel tokens (`[[LSN_KIND_001]]`) designed to survive
 * multilingual segmentation and tokenizer encoding cleanly. Never blindly protects
 * every capitalized word or every Arabic quotation.
 */
object ProtectedSpanProcessor {

    val PLACEHOLDER_REGEX: Regex = Regex("""\[\[LSN_[A-Z]+_\d{3}]]""")
    private val LOOSE_MALFORMED_REGEX: Regex = Regex("""\[{1,2}\s*LSN[_\s-]*[A-Za-z]+[_\s-]*\d{1,4}\s*]{1,2}""")

    private val urlRegex = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""")
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val versionRegex = Regex("""\bv?\d+\.\d+(?:\.\d+)+(?:-[A-Za-z0-9.-]+)?\b""")

    // Quranic/Hadith citation patterns (Arabic, Turkish, English) without fabricating sources
    private val religiousRefRegex = Regex(
        """(?:\(\s*(?:\d{1,3}:\d{1,3}(?:-\d{1,3})?)\s*\))|""" +
            """(?:\b(?:Surah|Sura|Sure|Quran|Qur'an)\s+[A-Za-z'’-]+[\s,]+\d{1,3}:\d{1,3}(?:-\d{1,3})?)|""" +
            """(?:سورة\s+[\u0600-\u06FF]+(?:\s*[:،]\s*(?:آية\s*)?[\d٠-٩]+(?:-[\d٠-٩]+)?)?)|""" +
            """(?:\b(?:Sahih\s+al-Bukhari|Sahih\s+Muslim|Sunan\s+Abi\s+Dawud|Jami'?\s+at-Tirmidhi|Buhârî|Müslim)\s*,?\s*(?:No\.?|Hadith|#)?\s*\d+\b)|""" +
            """(?:صحيح\s+(?:البخاري|مسلم)\s*[,،]?\s*(?:رقم\s*)?[\d٠-٩]+)"""
    )

    // Dates: ISO (2026-12-20), slash/dot dates (20/12/2026, 20.12.2026)
    private val dateRegex = Regex("""\b\d{4}-\d{2}-\d{2}\b|\b\d{1,2}[./]\d{1,2}[./]\d{2,4}\b""")

    // Numbers with optional separators, percentages, or currency symbols (Western & Arabic-Indic digits)
    private val numberRegex = Regex(
        """(?:[$€£₺]\s?)?[\d٠-٩]+(?:[.,٫٬][\d٠-٩]+)*(?:\s?[%٪])?"""
    )

    // Explicit quotations delimited by guillemets, curly quotes, or double quotes
    private val quotationRegex = Regex("""«[^»\n]{3,280}»|“[^”\n]{3,280}”|"[^"\n]{3,280}"""")

    fun protect(
        text: String,
        domain: TranslationDomain,
        preserveQuotations: Boolean = false,
        userProtectedPhrases: List<String> = emptyList()
    ): ProtectedTextResult {
        if (text.isEmpty()) return ProtectedTextResult(maskedText = text, spans = emptyList())

        val candidates = mutableListOf<Triple<IntRange, ProtectedSpanKind, String>>()

        fun collect(regex: Regex, kind: ProtectedSpanKind) {
            regex.findAll(text).forEach { match ->
                candidates.add(Triple(match.range, kind, match.value))
            }
        }

        // Order determines priority when ranges overlap (more specific patterns first).
        collect(urlRegex, ProtectedSpanKind.URL)
        collect(emailRegex, ProtectedSpanKind.EMAIL)
        if (domain == TranslationDomain.RELIGIOUS) {
            collect(religiousRefRegex, ProtectedSpanKind.RELIGIOUS_REF)
        }
        if (preserveQuotations) {
            collect(quotationRegex, ProtectedSpanKind.QUOTATION)
        }
        collect(versionRegex, ProtectedSpanKind.VERSION)
        collect(dateRegex, ProtectedSpanKind.DATE)
        if (domain == TranslationDomain.NEWS || domain == TranslationDomain.RELIGIOUS) {
            collect(numberRegex, ProtectedSpanKind.NUMBER)
        }

        for (phrase in userProtectedPhrases.filter { it.isNotBlank() }) {
            var from = 0
            while (from < text.length) {
                val idx = text.indexOf(phrase, startIndex = from)
                if (idx < 0) break
                candidates.add(
                    Triple(idx until (idx + phrase.length), ProtectedSpanKind.QUOTATION, phrase)
                )
                from = idx + phrase.length
            }
        }

        // Select non-overlapping spans, preferring earlier start then longer match.
        val accepted = mutableListOf<Triple<IntRange, ProtectedSpanKind, String>>()
        val sorted = candidates.sortedWith(
            compareBy<Triple<IntRange, ProtectedSpanKind, String>> { it.first.first }
                .thenByDescending { it.first.last - it.first.first }
        )

        for (candidate in sorted) {
            val range = candidate.first
            val overlaps = accepted.any { existing ->
                range.first <= existing.first.last && range.last >= existing.first.first
            }
            if (!overlaps) {
                accepted.add(candidate)
            }
        }

        if (accepted.isEmpty()) {
            return ProtectedTextResult(maskedText = text, spans = emptyList())
        }

        val spans = mutableListOf<ProtectedSpan>()
        val builder = StringBuilder(text.length + accepted.size * 16)
        var cursor = 0
        accepted.forEachIndexed { index, (range, kind, original) ->
            if (range.first > cursor) {
                builder.append(text, cursor, range.first)
            }
            val placeholder = "[[LSN_${kind.tokenTag}_${(index + 1).toString().padStart(3, '0')}]]"
            spans.add(
                ProtectedSpan(
                    placeholder = placeholder,
                    originalText = original,
                    kind = kind,
                    startIndex = range.first,
                    endIndex = range.last + 1
                )
            )
            builder.append(placeholder)
            cursor = range.last + 1
        }
        if (cursor < text.length) {
            builder.append(text, cursor, text.length)
        }

        return ProtectedTextResult(maskedText = builder.toString(), spans = spans)
    }

    fun restore(
        translatedText: String,
        spans: List<ProtectedSpan>
    ): RestorationResult {
        if (spans.isEmpty()) {
            val strayMalformed = LOOSE_MALFORMED_REGEX.findAll(translatedText).map { it.value }.toList()
            val warnings = if (strayMalformed.isNotEmpty()) {
                listOf(
                    TranslationWarning(
                        code = WarningCode.PLACEHOLDER_MALFORMED,
                        severity = WarningSeverity.WARNING,
                        message = "Unexpected placeholder-like token found in output.",
                        detail = strayMalformed.joinToString(", ")
                    )
                )
            } else {
                emptyList()
            }
            return RestorationResult(translatedText, emptyList(), strayMalformed, warnings)
        }

        var working = translatedText
        val missing = mutableListOf<ProtectedSpan>()
        val warnings = mutableListOf<TranslationWarning>()

        for (span in spans) {
            if (working.contains(span.placeholder)) {
                working = working.replace(span.placeholder, span.originalText)
            } else {
                missing.add(span)
            }
        }

        val malformed = LOOSE_MALFORMED_REGEX.findAll(working)
            .map { it.value }
            .distinct()
            .toList()

        if (missing.isNotEmpty()) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.PLACEHOLDER_MISSING,
                    severity = WarningSeverity.ERROR,
                    message = "${missing.size} protected span(s) were not preserved by the model.",
                    detail = missing.joinToString(" | ") { "${it.kind.name}: ${it.originalText}" }
                )
            )
        }

        if (malformed.isNotEmpty()) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.PLACEHOLDER_MALFORMED,
                    severity = WarningSeverity.WARNING,
                    message = "Malformed placeholder token remained in translated output.",
                    detail = malformed.joinToString(", ")
                )
            )
        }

        return RestorationResult(
            restoredText = working,
            missingPlaceholders = missing,
            malformedPlaceholders = malformed,
            warnings = warnings
        )
    }
}
