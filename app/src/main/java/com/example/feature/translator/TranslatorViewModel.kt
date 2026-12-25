package com.example.feature.translator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.HistoryRepository
import com.example.core.database.RoomTerminologyRepository
import com.example.core.dictionary.LocalTerminologyRepository
import com.example.core.dictionary.TerminologyRepository
import com.example.core.domain.engine.TranslationEngine
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.PipelineLatencyBreakdown
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.TranslationWarning
import com.example.core.translation.DomainAnalysisSummary
import com.example.core.translation.DomainTranslationPipeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LanguagePickerTarget {
    NONE,
    SOURCE,
    TARGET
}

data class TranslatorUiState(
    val sourceLanguage: SupportedLanguage = SupportedLanguage.ARABIC,
    val targetLanguage: SupportedLanguage = SupportedLanguage.TURKISH,
    val domain: TranslationDomain = TranslationDomain.RELIGIOUS,
    val inputText: String = "",
    val outputText: String = "",
    val modelStatus: ModelStatus = ModelStatus.NotBundled,
    val isTranslating: Boolean = false,
    val errorMessage: String? = null,
    val lastLatencyMs: Long? = null,
    val lastLatencyBreakdown: PipelineLatencyBreakdown? = null,
    val lastModelVersion: String? = null,
    val hasAttemptedTranslate: Boolean = false,
    val pickerTarget: LanguagePickerTarget = LanguagePickerTarget.NONE,
    val preserveQuotations: Boolean = true,
    val sessionOverrides: Map<String, String> = emptyMap(),
    val analysis: DomainAnalysisSummary? = null,
    val warnings: List<TranslationWarning> = emptyList(),
    val showTerminologySheet: Boolean = false
) {
    val direction: TranslationDirection
        get() = TranslationDirection(sourceLanguage, targetLanguage)

    val characterCount: Int
        get() = inputText.length

    val wordCount: Int
        get() = inputText.trim().takeIf { it.isNotEmpty() }?.split(Regex("\\s+"))?.size ?: 0
}

class TranslatorViewModel(
    private val translationEngine: TranslationEngine? = null,
    private val terminologyRepository: TerminologyRepository = LocalTerminologyRepository(),
    private val domainPipeline: DomainTranslationPipeline = DomainTranslationPipeline(terminologyRepository),
    private val historyRepository: HistoryRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(TranslatorUiState())
    val uiState: StateFlow<TranslatorUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var analysisJob: Job? = null

    init {
        translationEngine?.let { engine ->
            viewModelScope.launch {
                engine.status.collect { status ->
                    _uiState.update { it.copy(modelStatus = status) }
                }
            }
        }
        if (terminologyRepository is RoomTerminologyRepository) {
            viewModelScope.launch {
                terminologyRepository.overridesFlow.collect { savedOverrides ->
                    _uiState.update { it.copy(sessionOverrides = savedOverrides) }
                }
            }
        }
    }

    fun selectSourceLanguage(language: SupportedLanguage) {
        _uiState.update { state ->
            val nextTarget = if (language == state.targetLanguage) state.sourceLanguage else state.targetLanguage
            state.copy(
                sourceLanguage = language,
                targetLanguage = nextTarget,
                pickerTarget = LanguagePickerTarget.NONE,
                hasAttemptedTranslate = false,
                errorMessage = null,
                warnings = emptyList()
            )
        }
        refreshAnalysis()
    }

    fun selectTargetLanguage(language: SupportedLanguage) {
        _uiState.update { state ->
            val nextSource = if (language == state.sourceLanguage) state.targetLanguage else state.sourceLanguage
            state.copy(
                sourceLanguage = nextSource,
                targetLanguage = language,
                pickerTarget = LanguagePickerTarget.NONE,
                hasAttemptedTranslate = false,
                errorMessage = null,
                warnings = emptyList()
            )
        }
        refreshAnalysis()
    }

    fun swapLanguages() {
        _uiState.update { state ->
            state.copy(
                sourceLanguage = state.targetLanguage,
                targetLanguage = state.sourceLanguage,
                inputText = state.outputText.ifBlank { state.inputText },
                outputText = "",
                lastLatencyMs = null,
                lastLatencyBreakdown = null,
                hasAttemptedTranslate = false,
                errorMessage = null,
                warnings = emptyList()
            )
        }
        refreshAnalysis()
    }

    fun selectDomain(domain: TranslationDomain) {
        _uiState.update { it.copy(domain = domain, warnings = emptyList()) }
        refreshAnalysis()
    }

    fun togglePreserveQuotations() {
        _uiState.update { it.copy(preserveQuotations = !it.preserveQuotations) }
        refreshAnalysis()
    }

    fun openTerminologySheet() {
        _uiState.update { it.copy(showTerminologySheet = true) }
        refreshAnalysis()
    }

    fun dismissTerminologySheet() {
        _uiState.update { it.copy(showTerminologySheet = false) }
    }

    fun saveTerminologyOverride(entryId: String, preferredOverride: String) {
        val trimmed = preferredOverride.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            val updated = state.sessionOverrides + (entryId to trimmed)
            state.copy(sessionOverrides = updated)
        }
        if (terminologyRepository is RoomTerminologyRepository) {
            viewModelScope.launch {
                terminologyRepository.saveOverride(entryId, trimmed)
            }
        }
        refreshAnalysis()
    }

    fun clearTerminologyOverride(entryId: String) {
        _uiState.update { state ->
            state.copy(sessionOverrides = state.sessionOverrides - entryId)
        }
        if (terminologyRepository is RoomTerminologyRepository) {
            viewModelScope.launch {
                terminologyRepository.clearOverride(entryId)
            }
        }
        refreshAnalysis()
    }

    fun saveCurrentToHistory(onSaved: () -> Unit) {
        val repo = historyRepository ?: return
        val snapshot = _uiState.value
        if (snapshot.inputText.isBlank() || snapshot.outputText.isBlank()) return
        viewModelScope.launch {
            repo.save(
                sourceText = snapshot.inputText,
                translatedText = snapshot.outputText,
                direction = snapshot.direction,
                domain = snapshot.domain
            )
            onSaved()
        }
    }

    fun reopenFromHistory(
        sourceText: String,
        translatedText: String,
        sourceLangCode: String,
        targetLangCode: String,
        domainId: String
    ) {
        val src = SupportedLanguage.fromCode(sourceLangCode) ?: SupportedLanguage.ARABIC
        val tgt = SupportedLanguage.fromCode(targetLangCode) ?: SupportedLanguage.TURKISH
        val dom = TranslationDomain.entries.firstOrNull {
            it.id.equals(domainId, ignoreCase = true)
        } ?: TranslationDomain.GENERAL
        _uiState.update {
            it.copy(
                sourceLanguage = src,
                targetLanguage = tgt,
                domain = dom,
                inputText = sourceText,
                outputText = translatedText,
                hasAttemptedTranslate = false,
                errorMessage = null,
                warnings = emptyList()
            )
        }
        refreshAnalysis()
    }

    fun applyQuickPreset(
        source: SupportedLanguage,
        target: SupportedLanguage,
        domain: TranslationDomain
    ) {
        _uiState.update {
            it.copy(
                sourceLanguage = source,
                targetLanguage = target,
                domain = domain,
                hasAttemptedTranslate = false,
                errorMessage = null,
                warnings = emptyList()
            )
        }
        refreshAnalysis()
    }

    fun updateInputText(text: String) {
        _uiState.update {
            it.copy(
                inputText = text,
                hasAttemptedTranslate = if (text.isBlank()) false else it.hasAttemptedTranslate,
                errorMessage = null,
                warnings = if (text.isBlank()) emptyList() else it.warnings
            )
        }
        refreshAnalysis()
    }

    fun clearInput() {
        activeJob?.cancel()
        analysisJob?.cancel()
        _uiState.update {
            it.copy(
                inputText = "",
                outputText = "",
                isTranslating = false,
                lastLatencyMs = null,
                lastLatencyBreakdown = null,
                lastModelVersion = null,
                hasAttemptedTranslate = false,
                errorMessage = null,
                analysis = null,
                warnings = emptyList()
            )
        }
    }

    fun openPicker(target: LanguagePickerTarget) {
        _uiState.update { it.copy(pickerTarget = target) }
    }

    fun dismissPicker() {
        _uiState.update { it.copy(pickerTarget = LanguagePickerTarget.NONE) }
    }

    fun cancelTranslation() {
        activeJob?.cancel()
        _uiState.update { it.copy(isTranslating = false) }
    }

    /**
     * Runs the domain-aware translation pipeline around the real ONNX [TranslationEngine].
     * Never emits simulated/mock translations when the model is not yet imported.
     */
    fun onTranslateRequested() {
        val snapshot = _uiState.value
        if (snapshot.inputText.isBlank()) return

        refreshAnalysis()

        val engine = translationEngine
        if (engine == null || snapshot.modelStatus !is ModelStatus.Ready) {
            _uiState.update {
                it.copy(
                    hasAttemptedTranslate = true,
                    outputText = "",
                    lastLatencyMs = null,
                    lastLatencyBreakdown = null,
                    errorMessage = null
                )
            }
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTranslating = true,
                    hasAttemptedTranslate = true,
                    outputText = "",
                    errorMessage = null,
                    lastLatencyMs = null,
                    lastLatencyBreakdown = null,
                    warnings = emptyList()
                )
            }

            val result = try {
                domainPipeline.translate(
                    engine = engine,
                    text = snapshot.inputText,
                    direction = snapshot.direction,
                    domain = snapshot.domain,
                    sessionOverrides = snapshot.sessionOverrides,
                    preserveQuotations = snapshot.preserveQuotations,
                    onPartialText = { partial ->
                        _uiState.update { current ->
                            if (current.isTranslating) current.copy(outputText = partial) else current
                        }
                    }
                )
            } catch (cancel: CancellationException) {
                throw cancel
            }

            result.fold(
                onSuccess = { pipelineResult ->
                    _uiState.update {
                        it.copy(
                            isTranslating = false,
                            outputText = pipelineResult.translatedText,
                            lastLatencyMs = pipelineResult.latency.totalMs,
                            lastLatencyBreakdown = pipelineResult.latency,
                            lastModelVersion = pipelineResult.modelVersion,
                            analysis = pipelineResult.analysis,
                            warnings = pipelineResult.warnings,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isTranslating = false,
                            errorMessage = error.message ?: "Local inference failed"
                        )
                    }
                }
            )
        }
    }

    private fun refreshAnalysis() {
        val snapshot = _uiState.value
        if (snapshot.inputText.isBlank()) {
            _uiState.update { it.copy(analysis = null) }
            return
        }
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            val summary = domainPipeline.analyzeOnly(
                text = snapshot.inputText,
                direction = snapshot.direction,
                domain = snapshot.domain,
                sessionOverrides = snapshot.sessionOverrides,
                preserveQuotations = snapshot.preserveQuotations
            )
            _uiState.update { it.copy(analysis = summary) }
        }
    }
}
