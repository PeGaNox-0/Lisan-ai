package com.example.core.translation

import com.example.core.dictionary.ArabicNormalizer
import com.example.core.dictionary.TerminologyMatch
import com.example.core.dictionary.TerminologyRepository
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain

data class ReligiousTextAnalysis(
    val detectedTerms: List<TerminologyMatch>,
    val detectedReferences: List<String>,
    val hasArabicDiacritics: Boolean,
    val quotedPassageCount: Int,
    val guidanceNotes: List<String>
)

/**
 * Specialized processor for Religious & Islamic texts (Quranic studies, Hadith, Tafsir,
 * Fiqh, Aqeedah, Islamic history, and scholarly commentary).
 *
 * Explicitly separates translation output from terminology/transliteration notes.
 * Never invents verses, Hadith references, or religious rulings (fatwas).
 */
class ReligiousTextProcessor(
    private val terminologyRepository: TerminologyRepository
) {
    private val refDetectionRegex = Regex(
        """(?:\(\s*\d{1,3}:\d{1,3}(?:-\d{1,3})?\s*\))|""" +
            """(?:\b(?:Surah|Sura|Sure|Quran|Qur'an)\s+[A-Za-z'’-]+[\s,]+\d{1,3}:\d{1,3}(?:-\d{1,3})?)|""" +
            """(?:سورة\s+[\u0600-\u06FF]+(?:\s*[:،]\s*(?:آية\s*)?[\d٠-٩]+(?:-[\d٠-٩]+)?)?)|""" +
            """(?:\b(?:Sahih\s+al-Bukhari|Sahih\s+Muslim|Buhârî|Müslim)\s*,?\s*(?:No\.?|Hadith|#)?\s*\d+\b)|""" +
            """(?:صحيح\s+(?:البخاري|مسلم)\s*[,،]?\s*(?:رقم\s*)?[\d٠-٩]+)"""
    )
    private val quoteDetectionRegex = Regex("""«[^»\n]{3,280}»|“[^”\n]{3,280}”|"[^"\n]{3,280}"""")

    fun analyze(
        text: String,
        direction: TranslationDirection,
        sessionOverrides: Map<String, String> = emptyMap(),
        preserveQuotations: Boolean = false
    ): ReligiousTextAnalysis {
        val terms = terminologyRepository.matchTermsInText(
            text = text,
            direction = direction,
            domain = TranslationDomain.RELIGIOUS,
            sessionOverrides = sessionOverrides
        )
        val references = refDetectionRegex.findAll(text).map { it.value.trim() }.distinct().toList()
        val hasDiacritics = ArabicNormalizer.containsArabicDiacritics(text)
        val quotesCount = quoteDetectionRegex.findAll(text).count()

        val notes = buildList {
            add("Machine translation aid only — not an authoritative religious interpretation or fatwa.")
            if (hasDiacritics) {
                add("Arabic diacritics detected; preserved untouched in source while normalized only for term lookup.")
            }
            if (references.isNotEmpty()) {
                add("${references.size} citation/reference marker(s) protected from alteration.")
            }
            if (quotesCount > 0) {
                if (preserveQuotations) {
                    add("$quotesCount quoted passage(s) locked verbatim and distinguished from commentary.")
                } else {
                    add("$quotesCount quoted passage(s) detected. Enable 'Preserve Quotations' to keep verbatim.")
                }
            }
        }

        return ReligiousTextAnalysis(
            detectedTerms = terms,
            detectedReferences = references,
            hasArabicDiacritics = hasDiacritics,
            quotedPassageCount = quotesCount,
            guidanceNotes = notes
        )
    }
}
