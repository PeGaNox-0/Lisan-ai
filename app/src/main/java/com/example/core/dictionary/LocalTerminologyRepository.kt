package com.example.core.dictionary

import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Thread-safe local terminology repository backed by the bundled dataset plus user overrides.
 *
 * Pre-compiles normalized lookup keys so matching stays fast on mid-range devices.
 * Never performs blind global replacement: returns [TerminologyMatch] spans for guidance,
 * inspection, and post-translation consistency validation.
 */
class LocalTerminologyRepository(
    initialEntries: List<TerminologyEntry> = BundledTerminologyDataset.entries
) : TerminologyRepository {

    private data class CompiledEntry(
        val entry: TerminologyEntry,
        val normalizedKey: String,
        val isArabic: Boolean
    )

    private val entriesStore = CopyOnWriteArrayList(initialEntries)

    @Volatile
    private var compiledIndex: Map<TranslationDirection, List<CompiledEntry>> = rebuildIndex(initialEntries)

    override fun getEntriesForDirection(
        direction: TranslationDirection,
        domain: TranslationDomain?
    ): List<TerminologyEntry> {
        return entriesStore.filter { entry ->
            entry.direction == direction &&
                (domain == null || domain == TranslationDomain.GENERAL || entry.domain == domain)
        }
    }

    override fun matchTermsInText(
        text: String,
        direction: TranslationDirection,
        domain: TranslationDomain,
        sessionOverrides: Map<String, String>
    ): List<TerminologyMatch> {
        if (text.isBlank()) return emptyList()

        val candidates = compiledIndex[direction].orEmpty()
            .filter { domain == TranslationDomain.GENERAL || it.entry.domain == domain }

        if (candidates.isEmpty()) return emptyList()

        val isSourceArabic = direction.source == SupportedLanguage.ARABIC
        val normalizedTextWithMap = buildNormalizedTextWithOffsets(text, isSourceArabic)
        val occupiedRanges = mutableListOf<IntRange>()
        val matches = mutableListOf<TerminologyMatch>()

        // Index is pre-sorted longest-first so multi-word expressions win over single-word sub-terms.
        for (compiled in candidates) {
            val key = compiled.normalizedKey
            if (key.isEmpty()) continue

            var searchFrom = 0
            while (searchFrom < normalizedTextWithMap.text.length) {
                val idx = normalizedTextWithMap.text.indexOf(key, startIndex = searchFrom)
                if (idx < 0) break

                val endIdx = idx + key.length
                val boundaryOk = isWordBoundary(
                    text = normalizedTextWithMap.text,
                    start = idx,
                    endExclusive = endIdx,
                    isArabic = compiled.isArabic
                )
                if (boundaryOk) {
                    val origStart = normalizedTextWithMap.origStartOffsets[idx]
                    val origEnd = normalizedTextWithMap.origEndOffsets[endIdx - 1]
                    val range = origStart..origEnd
                    val overlaps = occupiedRanges.any { existing ->
                        range.first <= existing.last && range.last >= existing.first
                    }
                    if (!overlaps) {
                        occupiedRanges.add(range)
                        val override = sessionOverrides[compiled.entry.id]
                        matches.add(
                            TerminologyMatch(
                                entry = compiled.entry,
                                matchedSurface = text.substring(origStart, origEnd + 1),
                                startIndex = origStart,
                                endIndex = origEnd + 1,
                                effectiveTranslation = override ?: compiled.entry.preferredTranslation,
                                isOverridden = override != null
                            )
                        )
                    }
                }
                searchFrom = idx + key.length.coerceAtLeast(1)
            }
        }

        return matches.sortedBy { it.startIndex }
    }

    override fun upsertUserEntry(entry: TerminologyEntry): Boolean {
        val customEntry = entry.copy(isUserCustom = true)
        val existingIdx = entriesStore.indexOfFirst { it.id == customEntry.id }
        if (existingIdx >= 0) {
            entriesStore[existingIdx] = customEntry
        } else {
            if (hasDuplicate(customEntry)) return false
            entriesStore.add(customEntry)
        }
        compiledIndex = rebuildIndex(entriesStore)
        return true
    }

    override fun deleteUserEntry(entryId: String): Boolean {
        val removed = entriesStore.removeAll { it.id == entryId && it.isUserCustom }
        if (removed) {
            compiledIndex = rebuildIndex(entriesStore)
        }
        return removed
    }

    override fun hasDuplicate(entry: TerminologyEntry): Boolean {
        val candidateKey = normalizeKey(entry.originalTerm, entry.sourceLanguage)
        return entriesStore.any { existing ->
            existing.id != entry.id &&
                existing.direction == entry.direction &&
                existing.domain == entry.domain &&
                normalizeKey(existing.originalTerm, existing.sourceLanguage) == candidateKey
        }
    }

    override fun exportToJson(): String {
        val array = JSONArray()
        for (entry in entriesStore) {
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("originalTerm", entry.originalTerm)
                put("sourceLanguage", entry.sourceLanguage.code)
                put("targetLanguage", entry.targetLanguage.code)
                put("domain", entry.domain.id)
                put("category", entry.category.name)
                put("preferredTranslation", entry.preferredTranslation)
                put("alternativeTranslations", JSONArray(entry.alternativeTranslations))
                put("definition", entry.definition)
                entry.notes?.let { put("notes", it) }
                entry.sourceReference?.let { put("sourceReference", it) }
                put("isUserCustom", entry.isUserCustom)
            }
            array.put(obj)
        }
        return array.toString(2)
    }

    override fun importFromJson(jsonString: String): Result<Int> = runCatching {
        val array = JSONArray(jsonString)
        var importedCount = 0
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val src = SupportedLanguage.fromCode(obj.getString("sourceLanguage")) ?: continue
            val tgt = SupportedLanguage.fromCode(obj.getString("targetLanguage")) ?: continue
            val domain = TranslationDomain.entries.firstOrNull {
                it.id.equals(obj.optString("domain"), ignoreCase = true)
            } ?: TranslationDomain.GENERAL
            val category = runCatching {
                TerminologyCategory.valueOf(obj.optString("category", TerminologyCategory.GENERAL_LINGUISTIC.name))
            }.getOrDefault(TerminologyCategory.GENERAL_LINGUISTIC)

            val altArray = obj.optJSONArray("alternativeTranslations")
            val alternatives = buildList {
                if (altArray != null) {
                    for (j in 0 until altArray.length()) {
                        add(altArray.getString(j))
                    }
                }
            }

            val entry = TerminologyEntry(
                id = obj.getString("id"),
                originalTerm = obj.getString("originalTerm"),
                sourceLanguage = src,
                targetLanguage = tgt,
                domain = domain,
                category = category,
                preferredTranslation = obj.getString("preferredTranslation"),
                alternativeTranslations = alternatives,
                definition = obj.optString("definition", ""),
                notes = obj.optString("notes").takeIf { it.isNotBlank() },
                sourceReference = obj.optString("sourceReference").takeIf { it.isNotBlank() },
                isUserCustom = obj.optBoolean("isUserCustom", true)
            )
            if (upsertUserEntry(entry)) {
                importedCount++
            }
        }
        importedCount
    }

    private fun rebuildIndex(entries: List<TerminologyEntry>): Map<TranslationDirection, List<CompiledEntry>> {
        return entries
            .map { entry ->
                CompiledEntry(
                    entry = entry,
                    normalizedKey = normalizeKey(entry.originalTerm, entry.sourceLanguage),
                    isArabic = entry.sourceLanguage == SupportedLanguage.ARABIC
                )
            }
            .groupBy { it.entry.direction }
            .mapValues { (_, list) -> list.sortedByDescending { it.normalizedKey.length } }
    }

    private fun normalizeKey(term: String, language: SupportedLanguage): String {
        return if (language == SupportedLanguage.ARABIC) {
            ArabicNormalizer.normalizeForLookup(term)
        } else {
            val locale = if (language == SupportedLanguage.TURKISH) Locale.forLanguageTag("tr") else Locale.ROOT
            term.lowercase(locale).replace(Regex("""\s+"""), " ").trim()
        }
    }

    private data class NormalizedTextMap(
        val text: String,
        val origStartOffsets: IntArray,
        val origEndOffsets: IntArray
    )

    private fun buildNormalizedTextWithOffsets(raw: String, isArabic: Boolean): NormalizedTextMap {
        val sb = StringBuilder(raw.length)
        val starts = ArrayList<Int>(raw.length)
        val ends = ArrayList<Int>(raw.length)

        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (isArabic && (ch in '\u064B'..'\u065F' || ch == '\u0670' || ch in '\u06D6'..'\u06ED' || ch == '\u0640')) {
                if (ends.isNotEmpty()) {
                    ends[ends.lastIndex] = i
                }
                i++
                continue
            }

            val mapped = when {
                isArabic && (ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ') -> 'ا'
                isArabic && ch == 'ى' -> 'ي'
                !isArabic -> ch.lowercaseChar()
                else -> ch
            }

            if (mapped.isWhitespace()) {
                if (sb.isNotEmpty() && sb.last() != ' ') {
                    sb.append(' ')
                    starts.add(i)
                    ends.add(i)
                } else if (ends.isNotEmpty()) {
                    ends[ends.lastIndex] = i
                }
            } else {
                sb.append(mapped)
                starts.add(i)
                ends.add(i)
            }
            i++
        }

        return NormalizedTextMap(
            text = sb.toString(),
            origStartOffsets = starts.toIntArray(),
            origEndOffsets = ends.toIntArray()
        )
    }

    private fun isWordBoundary(
        text: String,
        start: Int,
        endExclusive: Int,
        isArabic: Boolean
    ): Boolean {
        val leftOk = when {
            start == 0 -> true
            !text[start - 1].isLetterOrDigit() -> true
            isArabic && text[start - 1] in ARABIC_PROCLITICS -> {
                start - 1 == 0 || !text[start - 2].isLetterOrDigit()
            }
            else -> false
        }
        val rightOk = endExclusive >= text.length || !text[endExclusive].isLetterOrDigit()
        return leftOk && rightOk
    }

    companion object {
        private val ARABIC_PROCLITICS = setOf('و', 'ف', 'ب', 'ل', 'ك')
    }
}
