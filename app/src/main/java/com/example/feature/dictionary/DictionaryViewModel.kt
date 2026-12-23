package com.example.feature.dictionary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.RoomTerminologyRepository
import com.example.core.dictionary.ArabicNormalizer
import com.example.core.dictionary.TerminologyCategory
import com.example.core.dictionary.TerminologyEntry
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class DictionaryFilterState(
    val query: String = "",
    val selectedDomain: TranslationDomain? = null,
    val selectedDirection: TranslationDirection? = null,
    val showEditor: Boolean = false,
    val editingEntry: TerminologyEntry? = null,
    val editorError: String? = null
)

data class DictionaryUiState(
    val entries: List<TerminologyEntry> = emptyList(),
    val query: String = "",
    val selectedDomain: TranslationDomain? = null,
    val selectedDirection: TranslationDirection? = null,
    val showEditor: Boolean = false,
    val editingEntry: TerminologyEntry? = null,
    val editorError: String? = null
)

class DictionaryViewModel(
    private val repository: RoomTerminologyRepository
) : ViewModel() {

    private val filters = MutableStateFlow(DictionaryFilterState())

    val uiState: StateFlow<DictionaryUiState> = combine(
        repository.allEntriesFlow,
        filters
    ) { allEntries, filter ->
        val normalizedQuery = ArabicNormalizer.normalizeForLookup(filter.query)
        val filtered = allEntries.filter { entry ->
            val domainOk = filter.selectedDomain == null || entry.domain == filter.selectedDomain
            val directionOk = filter.selectedDirection == null || entry.direction == filter.selectedDirection
            val queryOk = if (normalizedQuery.isBlank()) {
                true
            } else {
                ArabicNormalizer.normalizeForLookup(entry.originalTerm).contains(normalizedQuery, ignoreCase = true) ||
                    entry.preferredTranslation.contains(filter.query.trim(), ignoreCase = true) ||
                    entry.definition.contains(filter.query.trim(), ignoreCase = true)
            }
            domainOk && directionOk && queryOk
        }

        DictionaryUiState(
            entries = filtered,
            query = filter.query,
            selectedDomain = filter.selectedDomain,
            selectedDirection = filter.selectedDirection,
            showEditor = filter.showEditor,
            editingEntry = filter.editingEntry,
            editorError = filter.editorError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DictionaryUiState()
    )

    fun updateQuery(query: String) {
        filters.update { it.copy(query = query) }
    }

    fun selectDomain(domain: TranslationDomain?) {
        filters.update { it.copy(selectedDomain = domain) }
    }

    fun selectDirection(direction: TranslationDirection?) {
        filters.update { it.copy(selectedDirection = direction) }
    }

    fun openAddEditor() {
        filters.update { it.copy(showEditor = true, editingEntry = null, editorError = null) }
    }

    fun openEditEditor(entry: TerminologyEntry) {
        filters.update { it.copy(showEditor = true, editingEntry = entry, editorError = null) }
    }

    fun dismissEditor() {
        filters.update { it.copy(showEditor = false, editingEntry = null, editorError = null) }
    }

    fun saveCustomTerm(
        originalTerm: String,
        preferredTranslation: String,
        definition: String,
        sourceLanguage: SupportedLanguage,
        targetLanguage: SupportedLanguage,
        domain: TranslationDomain,
        category: TerminologyCategory,
        onSaved: () -> Unit
    ) {
        val editing = filters.value.editingEntry
        val entry = TerminologyEntry(
            id = editing?.id ?: "custom_${UUID.randomUUID().toString().take(8)}",
            originalTerm = originalTerm.trim(),
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            domain = domain,
            category = category,
            preferredTranslation = preferredTranslation.trim(),
            definition = definition.trim(),
            isUserCustom = true
        )

        viewModelScope.launch {
            val saved = repository.upsertUserEntryPersist(entry)
            if (saved) {
                filters.update { it.copy(showEditor = false, editingEntry = null, editorError = null) }
                onSaved()
            } else {
                filters.update { it.copy(editorError = "DUPLICATE") }
            }
        }
    }

    fun deleteCustomTerm(entryId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            if (repository.deleteUserEntryPersist(entryId)) {
                onDeleted()
            }
        }
    }

    fun exportGlossaryJson(): String = repository.exportToJson()
}
