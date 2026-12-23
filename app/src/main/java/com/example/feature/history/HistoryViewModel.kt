package com.example.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.HistoryRepository
import com.example.core.database.TranslationHistoryEntity
import com.example.core.domain.model.TranslationDomain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryFilterMode {
    ALL,
    FAVORITES
}

data class HistoryFilterState(
    val query: String = "",
    val mode: HistoryFilterMode = HistoryFilterMode.ALL,
    val selectedDomain: TranslationDomain? = null
)

data class HistoryUiState(
    val items: List<TranslationHistoryEntity> = emptyList(),
    val query: String = "",
    val mode: HistoryFilterMode = HistoryFilterMode.ALL,
    val selectedDomain: TranslationDomain? = null
)

class HistoryViewModel(
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val filters = MutableStateFlow(HistoryFilterState())

    val uiState: StateFlow<HistoryUiState> = combine(
        historyRepository.allHistory,
        filters
    ) { allItems, filter ->
        val trimmedQuery = filter.query.trim()
        val filtered = allItems.filter { item ->
            val favOk = filter.mode == HistoryFilterMode.ALL || item.isFavorite
            val domainOk = filter.selectedDomain == null || item.domain.equals(filter.selectedDomain.id, ignoreCase = true)
            val queryOk = trimmedQuery.isEmpty() ||
                item.sourceText.contains(trimmedQuery, ignoreCase = true) ||
                item.translatedText.contains(trimmedQuery, ignoreCase = true)
            favOk && domainOk && queryOk
        }
        HistoryUiState(
            items = filtered,
            query = filter.query,
            mode = filter.mode,
            selectedDomain = filter.selectedDomain
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState()
    )

    fun updateQuery(query: String) {
        filters.update { it.copy(query = query) }
    }

    fun selectMode(mode: HistoryFilterMode) {
        filters.update { it.copy(mode = mode) }
    }

    fun selectDomain(domain: TranslationDomain?) {
        filters.update { it.copy(selectedDomain = domain) }
    }

    fun toggleFavorite(item: TranslationHistoryEntity) {
        viewModelScope.launch {
            historyRepository.toggleFavorite(item.id, item.isFavorite)
        }
    }

    fun deleteItem(id: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            historyRepository.deleteById(id)
            onDeleted()
        }
    }

    fun exportHistoryJson(): String = historyRepository.exportToJson(uiState.value.items)
}
