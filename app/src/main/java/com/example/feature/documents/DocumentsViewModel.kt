package com.example.feature.documents

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.DocumentEntity
import com.example.core.documents.DocumentPreview
import com.example.core.documents.DocumentProcessingRepository
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DocumentsUiState(
    val documents: List<DocumentEntity> = emptyList(),
    val sourceLanguage: SupportedLanguage = SupportedLanguage.ARABIC,
    val targetLanguage: SupportedLanguage = SupportedLanguage.TURKISH,
    val domain: TranslationDomain = TranslationDomain.RELIGIOUS,
    val preserveQuotations: Boolean = true,
    val isImporting: Boolean = false,
    val activeJobDocId: String? = null,
    val isEngineReady: Boolean = false,
    val preview: DocumentPreview? = null,
    val statusMessage: String? = null,
    val pendingExportDoc: DocumentEntity? = null
)

private data class DocumentsControlState(
    val sourceLanguage: SupportedLanguage = SupportedLanguage.ARABIC,
    val targetLanguage: SupportedLanguage = SupportedLanguage.TURKISH,
    val domain: TranslationDomain = TranslationDomain.RELIGIOUS,
    val preserveQuotations: Boolean = true,
    val isImporting: Boolean = false,
    val activeJobDocId: String? = null,
    val preview: DocumentPreview? = null,
    val statusMessage: String? = null,
    val pendingExportDoc: DocumentEntity? = null
)

class DocumentsViewModel(
    private val documentRepository: DocumentProcessingRepository,
    private val translationEngine: TranslationEngine,
    private val overridesProvider: () -> Map<String, String> = { emptyMap() }
) : ViewModel() {

    private val controls = MutableStateFlow(DocumentsControlState())
    private var activeTranslationJob: Job? = null

    val uiState: StateFlow<DocumentsUiState> = combine(
        documentRepository.documentsFlow,
        translationEngine.status,
        controls
    ) { docs, engineStatus, ctrl ->
        DocumentsUiState(
            documents = docs,
            sourceLanguage = ctrl.sourceLanguage,
            targetLanguage = ctrl.targetLanguage,
            domain = ctrl.domain,
            preserveQuotations = ctrl.preserveQuotations,
            isImporting = ctrl.isImporting,
            activeJobDocId = ctrl.activeJobDocId,
            isEngineReady = engineStatus is ModelStatus.Ready,
            preview = ctrl.preview,
            statusMessage = ctrl.statusMessage,
            pendingExportDoc = ctrl.pendingExportDoc
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DocumentsUiState()
    )

    fun setSourceLanguage(language: SupportedLanguage) {
        controls.update { current ->
            val newTarget = if (current.targetLanguage == language) current.sourceLanguage else current.targetLanguage
            current.copy(sourceLanguage = language, targetLanguage = newTarget)
        }
    }

    fun setTargetLanguage(language: SupportedLanguage) {
        controls.update { current ->
            val newSource = if (current.sourceLanguage == language) current.targetLanguage else current.sourceLanguage
            current.copy(sourceLanguage = newSource, targetLanguage = language)
        }
    }

    fun swapLanguages() {
        controls.update { current ->
            current.copy(
                sourceLanguage = current.targetLanguage,
                targetLanguage = current.sourceLanguage
            )
        }
    }

    fun setDomain(domain: TranslationDomain) {
        controls.update { it.copy(domain = domain) }
    }

    fun togglePreserveQuotations() {
        controls.update { it.copy(preserveQuotations = !it.preserveQuotations) }
    }

    fun importDocument(uri: Uri) {
        val snapshot = controls.value
        controls.update { it.copy(isImporting = true, statusMessage = null) }
        viewModelScope.launch {
            val result = documentRepository.importAndExtract(
                uri = uri,
                sourceLanguage = snapshot.sourceLanguage,
                targetLanguage = snapshot.targetLanguage,
                domain = snapshot.domain
            )
            controls.update {
                it.copy(
                    isImporting = false,
                    statusMessage = result.fold(
                        onSuccess = { doc -> "Imported ${doc.fileName} (${doc.status})" },
                        onFailure = { err -> err.message ?: "Failed to import document." }
                    )
                )
            }
        }
    }

    fun runLocalOcr(doc: DocumentEntity) {
        controls.update { it.copy(activeJobDocId = doc.id, statusMessage = null) }
        viewModelScope.launch {
            val result = documentRepository.runOcrOnDocument(doc)
            controls.update {
                it.copy(
                    activeJobDocId = null,
                    statusMessage = result.fold(
                        onSuccess = { updated -> "OCR status: ${updated.status} (${updated.totalChunks} chunks)" },
                        onFailure = { err -> err.message ?: "OCR failed." }
                    )
                )
            }
        }
    }

    fun startOrResumeTranslation(doc: DocumentEntity) {
        if (translationEngine.status.value !is ModelStatus.Ready) {
            controls.update {
                it.copy(statusMessage = "Load a verified ONNX model in Models before translating document chunks.")
            }
            return
        }
        activeTranslationJob?.cancel()
        controls.update { it.copy(activeJobDocId = doc.id, statusMessage = null) }
        activeTranslationJob = viewModelScope.launch {
            val result = documentRepository.translateDocument(
                entity = doc,
                sessionOverrides = overridesProvider(),
                preserveQuotations = controls.value.preserveQuotations
            )
            controls.update {
                it.copy(
                    activeJobDocId = null,
                    statusMessage = result.fold(
                        onSuccess = { "Completed translation of ${it.fileName}" },
                        onFailure = { err -> err.message ?: "Translation failed." }
                    )
                )
            }
        }
    }

    fun cancelActiveTranslation() {
        activeTranslationJob?.cancel()
        activeTranslationJob = null
        controls.update { it.copy(activeJobDocId = null, statusMessage = "Translation paused. Completed chunks are saved.") }
    }

    fun openPreview(doc: DocumentEntity) {
        viewModelScope.launch {
            val preview = documentRepository.loadPreview(doc)
            controls.update { it.copy(preview = preview) }
        }
    }

    fun dismissPreview() {
        controls.update { it.copy(preview = null) }
    }

    fun prepareExport(doc: DocumentEntity) {
        controls.update { it.copy(pendingExportDoc = doc) }
    }

    fun clearPendingExport() {
        controls.update { it.copy(pendingExportDoc = null) }
    }

    fun exportToUri(doc: DocumentEntity, uri: Uri) {
        viewModelScope.launch {
            val result = documentRepository.exportToUri(doc, uri)
            controls.update {
                it.copy(
                    pendingExportDoc = null,
                    statusMessage = result.fold(
                        onSuccess = { "Exported ${doc.fileName} output locally." },
                        onFailure = { err -> err.message ?: "Export failed." }
                    )
                )
            }
        }
    }

    fun deleteDocument(doc: DocumentEntity) {
        if (controls.value.activeJobDocId == doc.id) {
            cancelActiveTranslation()
        }
        viewModelScope.launch {
            documentRepository.deleteDocument(doc.id)
            controls.update {
                it.copy(
                    preview = if (it.preview?.entity?.id == doc.id) null else it.preview,
                    statusMessage = "Deleted ${doc.fileName}"
                )
            }
        }
    }

    fun consumeMessage() {
        controls.update { it.copy(statusMessage = null) }
    }
}
