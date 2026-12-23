package com.example.core.translation

import com.example.core.dictionary.TerminologyMatch
import com.example.core.domain.model.TranslationWarning
import com.example.core.domain.model.WarningCode
import com.example.core.domain.model.WarningSeverity
import java.util.Locale

/**
 * Post-processing validator inspecting translated output for fidelity issues.
 *
 * Reports structured warnings rather than silently modifying text when the pipeline
 * cannot guarantee a safe automatic correction.
 */
object TranslationValidator {

    private val numericRegex = Regex("""[\d٠-٩]+(?:[.,٫٬][\d٠-٩]+)*""")

    fun validate(
        sourceText: String,
        translatedText: String,
        restorationWarnings: List<TranslationWarning> = emptyList(),
        matchedTerms: List<TerminologyMatch> = emptyList(),
        expectedReferences: List<String> = emptyList()
    ): List<TranslationWarning> {
        val warnings = mutableListOf<TranslationWarning>()
        warnings.addAll(restorationWarnings)

        val trimmedSource = sourceText.trim()
        val trimmedOutput = translatedText.trim()

        if (trimmedSource.isNotEmpty() && trimmedOutput.isEmpty()) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.EMPTY_TRANSLATION,
                    severity = WarningSeverity.ERROR,
                    message = "Translated output is empty for non-empty source text."
                )
            )
            return warnings
        }

        // Paragraph count preservation check
        val srcParagraphs = countParagraphs(trimmedSource)
        val outParagraphs = countParagraphs(trimmedOutput)
        if (srcParagraphs > 1 && outParagraphs != srcParagraphs) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.PARAGRAPH_COUNT_MISMATCH,
                    severity = WarningSeverity.WARNING,
                    message = "Paragraph count changed ($srcParagraphs source → $outParagraphs translated)."
                )
            )
        }

        // Numeric preservation check
        val srcNumbers = normalizeNumbers(numericRegex.findAll(trimmedSource).map { it.value }.toList())
        val outNumbers = normalizeNumbers(numericRegex.findAll(trimmedOutput).map { it.value }.toList())
        val missingNumbers = srcNumbers.filterNot { it in outNumbers }.distinct()
        if (missingNumbers.isNotEmpty()) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.NUMBER_NOT_PRESERVED,
                    severity = WarningSeverity.WARNING,
                    message = "Some numeric value(s) from the source were not found in output.",
                    detail = missingNumbers.joinToString(", ")
                )
            )
        }

        // Religious reference preservation check
        val missingRefs = expectedReferences.filterNot { ref ->
            trimmedOutput.contains(ref, ignoreCase = true)
        }
        if (missingRefs.isNotEmpty()) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.REFERENCE_NOT_PRESERVED,
                    severity = WarningSeverity.ERROR,
                    message = "Reference citation(s) missing from translated output.",
                    detail = missingRefs.joinToString(" | ")
                )
            )
        }

        // Significant unexpected length loss check
        if (trimmedSource.length >= 80 && trimmedOutput.length < trimmedSource.length * 0.25) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.SOURCE_TEXT_LOSS,
                    severity = WarningSeverity.WARNING,
                    message = "Translated output is unusually short compared to source text."
                )
            )
        }

        // Sentence-terminal punctuation check
        val srcEndsQuestion = trimmedSource.endsWith("?") || trimmedSource.endsWith("؟")
        val outEndsQuestion = trimmedOutput.endsWith("?") || trimmedOutput.endsWith("؟")
        if (srcEndsQuestion && !outEndsQuestion) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.PUNCTUATION_DRIFT,
                    severity = WarningSeverity.INFO,
                    message = "Source ends with a question mark, but output does not."
                )
            )
        }

        // Terminology consistency guidance check (reports warning; never replaces blindly)
        val missingPreferredTerms = matchedTerms.filter { match ->
            val preferred = match.effectiveTranslation.lowercase(Locale.ROOT)
            val altMatches = match.entry.alternativeTranslations.any {
                trimmedOutput.contains(it, ignoreCase = true)
            }
            !trimmedOutput.lowercase(Locale.ROOT).contains(preferred) && !altMatches
        }.distinctBy { it.entry.id }

        if (missingPreferredTerms.isNotEmpty()) {
            warnings.add(
                TranslationWarning(
                    code = WarningCode.TERMINOLOGY_INCONSISTENCY,
                    severity = WarningSeverity.INFO,
                    message = "${missingPreferredTerms.size} glossary term(s) may differ from preferred translation.",
                    detail = missingPreferredTerms.joinToString("; ") {
                        "${it.matchedSurface} → ${it.effectiveTranslation}"
                    }
                )
            )
        }

        return warnings
    }

    private fun countParagraphs(text: String): Int {
        if (text.isBlank()) return 0
        return text.replace("\r\n", "\n")
            .split(Regex("""\n{2,}"""))
            .count { it.isNotBlank() }
    }

    private fun normalizeNumbers(values: List<String>): Set<String> {
        return values.map { raw ->
            raw.map { ch ->
                when (ch) {
                    in '٠'..'٩' -> ('0' + (ch - '٠'))
                    '٫' -> '.'
                    '٬' -> ','
                    else -> ch
                }
            }.joinToString("")
        }.toSet()
    }
}
