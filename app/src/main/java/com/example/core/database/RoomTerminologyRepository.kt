package com.example.core.database

import com.example.core.dictionary.BundledTerminologyDataset
import com.example.core.dictionary.LocalTerminologyRepository
import com.example.core.dictionary.TerminologyEntry
import com.example.core.dictionary.TerminologyMatch
import com.example.core.dictionary.TerminologyRepository
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Room-backed implementation of Phase 4's [TerminologyRepository].
 *
 * Seeds bundled terminology once into SQLite, keeps an in-memory compiled [LocalTerminologyRepository]
 * synchronized via Room `Flow` for fast non-blocking matching, and persists custom glossary entries
 * and terminology overrides across app restarts.
 */
class RoomTerminologyRepository(
    private val dictionaryDao: DictionaryDao,
    private val glossaryDao: UserGlossaryDao,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : TerminologyRepository {

    private val delegate = LocalTerminologyRepository(BundledTerminologyDataset.entries)

    val allEntriesFlow: Flow<List<TerminologyEntry>> = dictionaryDao.observeAll().map { rows ->
        if (rows.isEmpty()) {
            BundledTerminologyDataset.entries
        } else {
            rows.map { it.toDomain() }
        }
    }

    val overridesFlow: Flow<Map<String, String>> = glossaryDao.observeAll().map { rows ->
        rows.associate { it.termId to it.overrideTranslation }
    }

    init {
        scope.launch {
            seedIfEmpty()
            dictionaryDao.observeAll().collect { rows ->
                if (rows.isNotEmpty()) {
                    syncDelegate(rows.map { it.toDomain() })
                }
            }
        }
    }

    suspend fun seedIfEmpty() {
        val seedEntities = BundledTerminologyDataset.entries.map { DictionaryTermEntity.fromDomain(it) }
        dictionaryDao.insertAllIgnore(seedEntities)
    }

    override fun getEntriesForDirection(
        direction: TranslationDirection,
        domain: TranslationDomain?
    ): List<TerminologyEntry> = delegate.getEntriesForDirection(direction, domain)

    override fun matchTermsInText(
        text: String,
        direction: TranslationDirection,
        domain: TranslationDomain,
        sessionOverrides: Map<String, String>
    ): List<TerminologyMatch> = delegate.matchTermsInText(text, direction, domain, sessionOverrides)

    override fun upsertUserEntry(entry: TerminologyEntry): Boolean {
        val ok = delegate.upsertUserEntry(entry)
        if (ok) {
            val custom = entry.copy(isUserCustom = true)
            scope.launch {
                dictionaryDao.upsert(DictionaryTermEntity.fromDomain(custom))
            }
        }
        return ok
    }

    suspend fun upsertUserEntryPersist(entry: TerminologyEntry): Boolean {
        val custom = entry.copy(isUserCustom = true)
        if (delegate.hasDuplicate(custom)) return false
        delegate.upsertUserEntry(custom)
        dictionaryDao.upsert(DictionaryTermEntity.fromDomain(custom))
        return true
    }

    override fun deleteUserEntry(entryId: String): Boolean {
        val removed = delegate.deleteUserEntry(entryId)
        if (removed) {
            scope.launch {
                dictionaryDao.deleteUserCustomById(entryId)
            }
        }
        return removed
    }

    suspend fun deleteUserEntryPersist(entryId: String): Boolean {
        delegate.deleteUserEntry(entryId)
        return dictionaryDao.deleteUserCustomById(entryId) > 0
    }

    suspend fun saveOverride(termId: String, overrideTranslation: String) {
        glossaryDao.upsert(
            UserGlossaryEntity(
                termId = termId,
                overrideTranslation = overrideTranslation.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearOverride(termId: String) {
        glossaryDao.deleteByTermId(termId)
    }

    override fun hasDuplicate(entry: TerminologyEntry): Boolean = delegate.hasDuplicate(entry)

    override fun exportToJson(): String = delegate.exportToJson()

    override fun importFromJson(jsonString: String): Result<Int> {
        val result = delegate.importFromJson(jsonString)
        result.onSuccess {
            scope.launch {
                val all = TranslationDirection.ALL_INITIAL_DIRECTIONS
                    .flatMap { dir -> delegate.getEntriesForDirection(dir, null) }
                    .distinctBy { it.id }
                    .map { DictionaryTermEntity.fromDomain(it) }
                dictionaryDao.insertAllIgnore(all)
            }
        }
        return result
    }

    private fun syncDelegate(entries: List<TerminologyEntry>) {
        // Replace compiled matching entries cleanly using the freshly observed Room snapshot.
        val existingIds = entries.map { it.id }.toSet()
        for (entry in entries) {
            if (entry.isUserCustom) {
                delegate.upsertUserEntry(entry)
            }
        }
        // Keep delegate in sync when custom items were deleted externally.
        val currentIds = TranslationDirection.ALL_INITIAL_DIRECTIONS
            .flatMap { delegate.getEntriesForDirection(it, null) }
            .filter { it.isUserCustom && it.id !in existingIds }
            .map { it.id }
        currentIds.forEach { delegate.deleteUserEntry(it) }
    }
}
