package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.DocumentEntity
import com.example.core.database.LisanDatabase
import com.example.core.database.ModelMetadataEntity
import com.example.core.database.RoomHistoryRepository
import com.example.core.database.RoomTerminologyRepository
import com.example.core.dictionary.BundledTerminologyDataset
import com.example.core.dictionary.TerminologyCategory
import com.example.core.dictionary.TerminologyEntry
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5DatabaseTest {

    private lateinit var db: LisanDatabase
    private lateinit var repoScope: CoroutineScope

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LisanDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()
        repoScope = CoroutineScope(SupervisorJob())
    }

    @After
    fun tearDown() {
        repoScope.cancel()
        db.close()
    }

    @Test
    fun `history repository saves, favorites, observes recent, exports json, and deletes`() = runBlocking {
        val repo = RoomHistoryRepository(db.historyDao())
        val direction = TranslationDirection(SupportedLanguage.ARABIC, SupportedLanguage.TURKISH)

        val firstId = repo.save(
            sourceText = "التوحيد أصل العقيدة",
            translatedText = "Tevhid inancın temelidir",
            direction = direction,
            domain = TranslationDomain.RELIGIOUS
        )
        val secondId = repo.save(
            sourceText = "عقد مجلس الأمن جلسة طارئة",
            translatedText = "Güvenlik Konseyi acil oturum düzenledi",
            direction = direction,
            domain = TranslationDomain.NEWS
        )

        val all = repo.allHistory.first()
        assertEquals(2, all.size)

        repo.toggleFavorite(firstId, currentlyFavorite = false)
        val favs = db.historyDao().observeFavorites().first()
        assertEquals(1, favs.size)
        assertEquals(firstId, favs.first().id)

        val recentOne = repo.observeRecent(limit = 1).first()
        assertEquals(1, recentOne.size)

        val json = repo.exportToJson(all)
        val array = JSONArray(json)
        assertEquals(2, array.length())

        repo.deleteById(secondId)
        assertEquals(1, repo.allHistory.first().size)

        repo.clearAll()
        assertTrue(repo.allHistory.first().isEmpty())
    }

    @Test
    fun `terminology repository seeds bundled dataset, persists custom terms, rejects duplicates, and edits`() = runBlocking {
        val repo = RoomTerminologyRepository(
            dictionaryDao = db.dictionaryDao(),
            glossaryDao = db.glossaryDao(),
            scope = repoScope
        )
        repo.seedIfEmpty()

        val seededCount = db.dictionaryDao().count()
        assertEquals(BundledTerminologyDataset.entries.size, seededCount)

        val custom = TerminologyEntry(
            id = "custom_test_1",
            originalTerm = "الاستصلاح",
            sourceLanguage = SupportedLanguage.ARABIC,
            targetLanguage = SupportedLanguage.ENGLISH,
            domain = TranslationDomain.RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "Juristic consideration of public interest",
            definition = "Classical legal reasoning method in Islamic jurisprudence.",
            isUserCustom = true
        )
        assertTrue(repo.upsertUserEntryPersist(custom))

        val duplicate = custom.copy(id = "custom_test_2")
        assertFalse(repo.upsertUserEntryPersist(duplicate))

        val updated = custom.copy(preferredTranslation = "Public interest (Istislah)")
        assertTrue(repo.upsertUserEntryPersist(updated))

        val persisted = db.dictionaryDao().getAllOnce().firstOrNull { it.id == "custom_test_1" }
        assertNotNull(persisted)
        assertEquals("Public interest (Istislah)", persisted?.preferredTranslation)
        assertTrue(persisted?.isUserCustom == true)

        assertTrue(repo.deleteUserEntryPersist("custom_test_1"))
        val afterDelete = db.dictionaryDao().getAllOnce().firstOrNull { it.id == "custom_test_1" }
        assertEquals(null, afterDelete)
    }

    @Test
    fun `terminology repository persists and clears glossary overrides`() = runBlocking {
        val repo = RoomTerminologyRepository(
            dictionaryDao = db.dictionaryDao(),
            glossaryDao = db.glossaryDao(),
            scope = repoScope
        )

        repo.saveOverride("rel_ar_en_tawhid", "Strict Monotheism")
        val afterSave = repo.overridesFlow.first()
        assertEquals("Strict Monotheism", afterSave["rel_ar_en_tawhid"])

        repo.clearOverride("rel_ar_en_tawhid")
        val afterClear = repo.overridesFlow.first()
        assertTrue(afterClear.isEmpty())
    }

    @Test
    fun `document and model metadata daos upsert, observe, and delete cleanly`() = runBlocking {
        val doc = DocumentEntity(
            id = "doc_1",
            fileName = "briefing.pdf",
            mimeType = "application/pdf",
            sourceLang = "ar",
            targetLang = "tr",
            domain = "news",
            status = "PENDING",
            totalChunks = 8,
            completedChunks = 0
        )
        db.documentDao().upsert(doc)
        assertEquals(1, db.documentDao().observeAll().first().size)
        db.documentDao().deleteById("doc_1")
        assertTrue(db.documentDao().observeAll().first().isEmpty())

        val meta = ModelMetadataEntity(
            id = "small100-int8",
            displayName = "SMaLL-100 INT8",
            version = "1.0.0",
            architecture = "m2m_100",
            license = "MIT",
            sha256Checksum = "abc123",
            isCommercialFriendly = true
        )
        db.modelMetadataDao().upsert(meta)
        val storedModels = db.modelMetadataDao().observeAll().first()
        assertEquals(1, storedModels.size)
        assertEquals("MIT", storedModels.first().license)
        db.modelMetadataDao().deleteById("small100-int8")
        assertTrue(db.modelMetadataDao().observeAll().first().isEmpty())
    }
}
