package com.example.core.dictionary

import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain

enum class TerminologyCategory {
    QURANIC,
    HADITH,
    TAFSIR,
    FIQH,
    AQEEDAH,
    ISLAMIC_HISTORY,
    POLITICS,
    MILITARY,
    ECONOMICS,
    DIPLOMACY,
    INSTITUTIONS,
    GENERAL_LINGUISTIC
}

data class TerminologyEntry(
    val id: String,
    val originalTerm: String,
    val sourceLanguage: SupportedLanguage,
    val targetLanguage: SupportedLanguage,
    val domain: TranslationDomain,
    val category: TerminologyCategory,
    val preferredTranslation: String,
    val alternativeTranslations: List<String> = emptyList(),
    val definition: String = "",
    val notes: String? = null,
    val sourceReference: String? = null,
    val isUserCustom: Boolean = false
) {
    val direction: TranslationDirection
        get() = TranslationDirection(sourceLanguage, targetLanguage)
}

data class TerminologyMatch(
    val entry: TerminologyEntry,
    val matchedSurface: String,
    val startIndex: Int,
    val endIndex: Int,
    val effectiveTranslation: String,
    val isOverridden: Boolean = false
)

/**
 * Abstraction for local terminology storage.
 * Phase 4 provides an in-memory + bundled-dataset implementation; Phase 5 will back this
 * same interface with Room persistence seamlessly.
 */
interface TerminologyRepository {
    fun getEntriesForDirection(
        direction: TranslationDirection,
        domain: TranslationDomain? = null
    ): List<TerminologyEntry>

    fun matchTermsInText(
        text: String,
        direction: TranslationDirection,
        domain: TranslationDomain,
        sessionOverrides: Map<String, String> = emptyMap()
    ): List<TerminologyMatch>

    fun upsertUserEntry(entry: TerminologyEntry): Boolean

    fun deleteUserEntry(entryId: String): Boolean

    fun hasDuplicate(entry: TerminologyEntry): Boolean

    fun exportToJson(): String

    fun importFromJson(jsonString: String): Result<Int>
}
