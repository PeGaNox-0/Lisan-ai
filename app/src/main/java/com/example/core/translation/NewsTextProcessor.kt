package com.example.core.translation

import com.example.core.dictionary.TerminologyMatch
import com.example.core.dictionary.TerminologyRepository
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain

data class NewsTextAnalysis(
    val detectedTerms: List<TerminologyMatch>,
    val numericAnchors: List<String>,
    val uncertaintyMarkers: List<String>,
    val entityCandidates: List<String>,
    val guidanceNotes: List<String>
)

/**
 * Specialized processor for News, Journalism, Politics, Economics, Diplomacy, and Military reporting.
 * Preserves factual anchors, attribution, and uncertainty without imposing ideological framing.
 */
class NewsTextProcessor(
    private val terminologyRepository: TerminologyRepository
) {
    private val numberAnchorRegex = Regex("""(?:[$€£₺]\s?)?[\d٠-٩]+(?:[.,٫٬][\d٠-٩]+)*(?:\s?[%٪])?""")

    private val uncertaintyRegex = Regex(
        """(?i)\b(?:allegedly|reportedly|according to|unconfirmed|estimated|could|may|might|sources say|iddia edildi|bildirildi|göre|tahminen|olabilir)\b|""" +
            """(?:بحسب|وفقًا|وفق|يزعم|تزعم|من المحتمل|ربما|قد|أفادت مصادر|غير مؤكد)"""
    )

    // Conservative multi-word capitalized entity detection for Latin scripts (avoids protecting every single capitalized word).
    private val latinMultiWordEntityRegex = Regex("""\b[A-ZÇĞİÖŞÜ][a-zçğıöşü]+(?:\s+[A-ZÇĞİÖŞÜ][a-zçğıöşü]+){1,3}\b""")

    private val arabicInstitutionRegex = Regex(
        """(?:مجلس الأمن|الأمم المتحدة|وزارة الخارجية|وزارة الدفاع|الاتحاد الأوروبي|حلف شمال الأطلسي|البيت الأبيض|البنك الدولي|صندوق النقد الدولي)"""
    )

    fun analyze(
        text: String,
        direction: TranslationDirection,
        sessionOverrides: Map<String, String> = emptyMap()
    ): NewsTextAnalysis {
        val terms = terminologyRepository.matchTermsInText(
            text = text,
            direction = direction,
            domain = TranslationDomain.NEWS,
            sessionOverrides = sessionOverrides
        )
        val numbers = numberAnchorRegex.findAll(text).map { it.value }.distinct().toList()
        val uncertainty = uncertaintyRegex.findAll(text).map { it.value }.distinct().toList()

        val entities = buildSet {
            latinMultiWordEntityRegex.findAll(text).forEach { add(it.value.trim()) }
            arabicInstitutionRegex.findAll(text).forEach { add(it.value.trim()) }
        }.toList()

        val notes = buildList {
            add("Neutral journalistic fidelity mode — preserves facts, tone, and attribution without editorializing.")
            if (numbers.isNotEmpty()) {
                add("${numbers.size} numeric/statistical anchor(s) tracked for post-translation verification.")
            }
            if (uncertainty.isNotEmpty()) {
                add("Attribution/uncertainty phrasing detected: ${uncertainty.take(3).joinToString(", ")}.")
            }
            if (entities.isNotEmpty()) {
                add("${entities.size} named-entity candidate(s) identified for review.")
            }
        }

        return NewsTextAnalysis(
            detectedTerms = terms,
            numericAnchors = numbers,
            uncertaintyMarkers = uncertainty,
            entityCandidates = entities,
            guidanceNotes = notes
        )
    }
}
