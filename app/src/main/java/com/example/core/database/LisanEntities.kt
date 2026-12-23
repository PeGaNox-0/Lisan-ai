package com.example.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.dictionary.ArabicNormalizer
import com.example.core.dictionary.TerminologyCategory
import com.example.core.dictionary.TerminologyEntry
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import org.json.JSONArray
import java.util.Locale

@Entity(
    tableName = "translation_history",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["domain"]),
        Index(value = ["isFavorite"])
    ]
)
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceText: String,
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val domain: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val documentId: String? = null
)

@Entity(
    tableName = "dictionary_terms",
    indices = [
        Index(value = ["sourceLang", "targetLang", "domain"]),
        Index(value = ["normalizedTerm"])
    ]
)
data class DictionaryTermEntity(
    @PrimaryKey val id: String,
    val originalTerm: String,
    val normalizedTerm: String,
    val sourceLang: String,
    val targetLang: String,
    val domain: String,
    val category: String,
    val preferredTranslation: String,
    val alternativeTranslationsJson: String,
    val definition: String,
    val notes: String?,
    val sourceReference: String?,
    val isUserCustom: Boolean
) {
    fun toDomain(): TerminologyEntry {
        val src = SupportedLanguage.fromCode(sourceLang) ?: SupportedLanguage.ARABIC
        val tgt = SupportedLanguage.fromCode(targetLang) ?: SupportedLanguage.ENGLISH
        val dom = TranslationDomain.entries.firstOrNull {
            it.id.equals(domain, ignoreCase = true)
        } ?: TranslationDomain.GENERAL
        val cat = runCatching { TerminologyCategory.valueOf(category) }
            .getOrDefault(TerminologyCategory.GENERAL_LINGUISTIC)
        val alts = runCatching {
            val arr = JSONArray(alternativeTranslationsJson)
            buildList {
                for (i in 0 until arr.length()) add(arr.getString(i))
            }
        }.getOrDefault(emptyList())

        return TerminologyEntry(
            id = id,
            originalTerm = originalTerm,
            sourceLanguage = src,
            targetLanguage = tgt,
            domain = dom,
            category = cat,
            preferredTranslation = preferredTranslation,
            alternativeTranslations = alts,
            definition = definition,
            notes = notes,
            sourceReference = sourceReference,
            isUserCustom = isUserCustom
        )
    }

    companion object {
        fun fromDomain(entry: TerminologyEntry): DictionaryTermEntity {
            val normalized = if (entry.sourceLanguage == SupportedLanguage.ARABIC) {
                ArabicNormalizer.normalizeForLookup(entry.originalTerm)
            } else {
                val locale = if (entry.sourceLanguage == SupportedLanguage.TURKISH) {
                    Locale.forLanguageTag("tr")
                } else {
                    Locale.ROOT
                }
                entry.originalTerm.lowercase(locale).replace(Regex("""\s+"""), " ").trim()
            }
            return DictionaryTermEntity(
                id = entry.id,
                originalTerm = entry.originalTerm,
                normalizedTerm = normalized,
                sourceLang = entry.sourceLanguage.code,
                targetLang = entry.targetLanguage.code,
                domain = entry.domain.id,
                category = entry.category.name,
                preferredTranslation = entry.preferredTranslation,
                alternativeTranslationsJson = JSONArray(entry.alternativeTranslations).toString(),
                definition = entry.definition,
                notes = entry.notes,
                sourceReference = entry.sourceReference,
                isUserCustom = entry.isUserCustom
            )
        }
    }
}

@Entity(
    tableName = "translation_memory",
    indices = [Index(value = ["sourceLang", "targetLang", "domain"])]
)
data class TranslationMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceText: String,
    val targetText: String,
    val sourceLang: String,
    val targetLang: String,
    val domain: String,
    val usageCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "documents",
    indices = [Index(value = ["createdAt"])]
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val mimeType: String,
    val sourceLang: String,
    val targetLang: String,
    val domain: String,
    val status: String,
    val totalChunks: Int,
    val completedChunks: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val outputPath: String? = null
)

@Entity(tableName = "model_metadata")
data class ModelMetadataEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val version: String,
    val architecture: String,
    val license: String,
    val sha256Checksum: String,
    val isCommercialFriendly: Boolean,
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_glossary")
data class UserGlossaryEntity(
    @PrimaryKey val termId: String,
    val overrideTranslation: String,
    val updatedAt: Long = System.currentTimeMillis()
)
