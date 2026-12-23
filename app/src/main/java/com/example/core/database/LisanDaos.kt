package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationHistoryDao {
    @Query("SELECT * FROM translation_history ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TranslationHistoryEntity>>

    @Query("SELECT * FROM translation_history ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TranslationHistoryEntity>>

    @Query("SELECT * FROM translation_history WHERE isFavorite = 1 ORDER BY createdAt DESC")
    fun observeFavorites(): Flow<List<TranslationHistoryEntity>>

    @Query("SELECT * FROM translation_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TranslationHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TranslationHistoryEntity): Long

    @Query("UPDATE translation_history SET isFavorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clearAll()
}

@Dao
interface DictionaryDao {
    @Query("SELECT * FROM dictionary_terms ORDER BY isUserCustom DESC, originalTerm ASC")
    fun observeAll(): Flow<List<DictionaryTermEntity>>

    @Query("SELECT * FROM dictionary_terms ORDER BY isUserCustom DESC, originalTerm ASC")
    suspend fun getAllOnce(): List<DictionaryTermEntity>

    @Query("SELECT COUNT(*) FROM dictionary_terms")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DictionaryTermEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<DictionaryTermEntity>)

    @Query("DELETE FROM dictionary_terms WHERE id = :id AND isUserCustom = 1")
    suspend fun deleteUserCustomById(id: String): Int
}

@Dao
interface UserGlossaryDao {
    @Query("SELECT * FROM user_glossary ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<UserGlossaryEntity>>

    @Query("SELECT * FROM user_glossary")
    suspend fun getAllOnce(): List<UserGlossaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserGlossaryEntity)

    @Query("DELETE FROM user_glossary WHERE termId = :termId")
    suspend fun deleteByTermId(termId: String)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ModelMetadataDao {
    @Query("SELECT * FROM model_metadata ORDER BY installedAt DESC")
    fun observeAll(): Flow<List<ModelMetadataEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ModelMetadataEntity)

    @Query("DELETE FROM model_metadata WHERE id = :id")
    suspend fun deleteById(id: String)
}
