package com.example.core.database

import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

interface HistoryRepository {
    val allHistory: Flow<List<TranslationHistoryEntity>>
    fun observeRecent(limit: Int = 3): Flow<List<TranslationHistoryEntity>>
    suspend fun save(
        sourceText: String,
        translatedText: String,
        direction: TranslationDirection,
        domain: TranslationDomain,
        documentId: String? = null
    ): Long

    suspend fun toggleFavorite(id: Long, currentlyFavorite: Boolean)
    suspend fun deleteById(id: Long)
    suspend fun clearAll()
    fun exportToJson(items: List<TranslationHistoryEntity>): String
}

class RoomHistoryRepository(
    private val historyDao: TranslationHistoryDao
) : HistoryRepository {

    override val allHistory: Flow<List<TranslationHistoryEntity>> = historyDao.observeAll()

    override fun observeRecent(limit: Int): Flow<List<TranslationHistoryEntity>> =
        historyDao.observeRecent(limit)

    override suspend fun save(
        sourceText: String,
        translatedText: String,
        direction: TranslationDirection,
        domain: TranslationDomain,
        documentId: String?
    ): Long {
        return historyDao.insert(
            TranslationHistoryEntity(
                sourceText = sourceText,
                translatedText = translatedText,
                sourceLang = direction.source.code,
                targetLang = direction.target.code,
                domain = domain.id,
                createdAt = System.currentTimeMillis(),
                isFavorite = false,
                documentId = documentId
            )
        )
    }

    override suspend fun toggleFavorite(id: Long, currentlyFavorite: Boolean) {
        historyDao.updateFavorite(id, !currentlyFavorite)
    }

    override suspend fun deleteById(id: Long) {
        historyDao.deleteById(id)
    }

    override suspend fun clearAll() {
        historyDao.clearAll()
    }

    override fun exportToJson(items: List<TranslationHistoryEntity>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("sourceText", item.sourceText)
                    put("translatedText", item.translatedText)
                    put("sourceLang", item.sourceLang)
                    put("targetLang", item.targetLang)
                    put("domain", item.domain)
                    put("createdAt", item.createdAt)
                    put("isFavorite", item.isFavorite)
                    item.documentId?.let { put("documentId", it) }
                }
            )
        }
        return array.toString(2)
    }
}
