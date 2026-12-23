package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TranslationHistoryEntity::class,
        DictionaryTermEntity::class,
        TranslationMemoryEntity::class,
        DocumentEntity::class,
        ModelMetadataEntity::class,
        UserGlossaryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LisanDatabase : RoomDatabase() {

    abstract fun historyDao(): TranslationHistoryDao
    abstract fun dictionaryDao(): DictionaryDao
    abstract fun glossaryDao(): UserGlossaryDao
    abstract fun documentDao(): DocumentDao
    abstract fun modelMetadataDao(): ModelMetadataDao

    companion object {
        private const val DB_NAME = "lisan_ai_local.db"

        @Volatile
        private var instance: LisanDatabase? = null

        fun getInstance(context: Context): LisanDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LisanDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
        }
    }
}
