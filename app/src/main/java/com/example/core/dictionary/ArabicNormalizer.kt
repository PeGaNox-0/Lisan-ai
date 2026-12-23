package com.example.core.dictionary

/**
 * Arabic normalization utilities for terminology lookup and matching ONLY.
 *
 * IMPORTANT: Never overwrite the user's original source text with normalized output —
 * normalization intentionally folds diacritics (tashkeel), tatweel, and orthographic alif/ya
 * variants strictly to construct lookup keys while preserving meaningful distinctions
 * (like hamza-bearing religious/lexical terms) when displaying or translating text.
 */
object ArabicNormalizer {

    // Arabic tashkeel (harakat) + superscript alif + small high marks
    private val diacriticsRegex = Regex("""[\u064B-\u065F\u0670\u06D6-\u06ED]""")
    private const val TATWEEL = '\u0640'

    /**
     * Generates a lenient matching key for dictionary lookup while keeping original text intact.
     */
    fun normalizeForLookup(input: String, foldTaMarbuta: Boolean = false): String {
        val noDiacritics = diacriticsRegex.replace(input, "")
        val out = StringBuilder(noDiacritics.length)
        for (ch in noDiacritics) {
            when (ch) {
                TATWEEL -> continue
                'أ', 'إ', 'آ', 'ٱ' -> out.append('ا')
                'ى' -> out.append('ي')
                'ة' -> out.append(if (foldTaMarbuta) 'ه' else 'ة')
                else -> out.append(ch)
            }
        }
        return out.toString()
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Strips tashkeel only, preserving hamza and ta-marbuta distinctions for high-precision checks.
     */
    fun stripDiacriticsOnly(input: String): String =
        diacriticsRegex.replace(input, "").replace(TATWEEL.toString(), "").trim()

    fun containsArabicDiacritics(input: String): Boolean = diacriticsRegex.containsMatchIn(input)

    fun containsArabicScript(input: String): Boolean =
        input.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }
}
