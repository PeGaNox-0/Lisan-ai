package com.example.feature.models

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.domain.model.ModelMetadataInfo
import com.example.core.domain.model.ModelStatus
import com.example.core.ml.EngineType
import com.example.core.ml.InferenceMetrics
import com.example.core.ml.LiteRtBackendMode
import com.example.core.ml.LiteRtGemmaEngine
import com.example.core.ml.LiteRtModelManager
import com.example.core.ml.LiteRtModelSpec
import com.example.core.ml.LiteRtTransferState
import com.example.core.ml.ModelDownloadState
import com.example.core.ml.ModelDownloader
import com.example.core.ml.ModelImportState
import com.example.core.ml.OnnxModelManager
import com.example.core.ml.OnnxTranslationEngine
import com.example.core.ml.RemoteModelCatalog
import com.example.core.ml.RemoteModelSpec
import com.example.core.ml.SwitchingTranslationEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ModelsUiState(
    val selectedEngine: EngineType = EngineType.GEMMA4_LITERT,
    val activeModel: ModelMetadataInfo? = null,
    val gemmaModel: ModelMetadataInfo? = null,
    val gemmaInstalledSizeBytes: Long = 0L,
    val gemmaTransferState: LiteRtTransferState = LiteRtTransferState.Idle,
    val gemmaE2bModel: ModelMetadataInfo? = null,
    val gemmaE2bInstalledSizeBytes: Long = 0L,
    val gemmaE2bTransferState: LiteRtTransferState = LiteRtTransferState.Idle,
    val gemmaBackendMode: LiteRtBackendMode = LiteRtBackendMode.AUTO_GPU_CPU,
    val status: ModelStatus = ModelStatus.NotBundled,
    val importState: ModelImportState = ModelImportState.Idle,
    val downloadState: ModelDownloadState = ModelDownloadState.Idle,
    val metrics: InferenceMetrics = InferenceMetrics(),
    val integrityResult: Boolean? = null,
    val message: String? = null
) {
    val activeLiteRtSpec: LiteRtModelSpec
        get() = if (selectedEngine == EngineType.GEMMA4_E2B_LITERT) {
            RemoteModelCatalog.GEMMA_4_E2B_IT
        } else {
            RemoteModelCatalog.GEMMA_4_E4B_IT
        }

    val activeLiteRtModel: ModelMetadataInfo?
        get() = if (selectedEngine == EngineType.GEMMA4_E2B_LITERT) gemmaE2bModel else gemmaModel

    val activeLiteRtInstalledSizeBytes: Long
        get() = if (selectedEngine == EngineType.GEMMA4_E2B_LITERT) {
            gemmaE2bInstalledSizeBytes
        } else {
            gemmaInstalledSizeBytes
        }

    val activeLiteRtTransferState: LiteRtTransferState
        get() = if (selectedEngine == EngineType.GEMMA4_E2B_LITERT) {
            gemmaE2bTransferState
        } else {
            gemmaTransferState
        }
}

class ModelsViewModel(
    private val modelManager: OnnxModelManager,
    private val onnxEngine: OnnxTranslationEngine,
    private val modelDownloader: ModelDownloader? = null,
    private val liteRtModelManager: LiteRtModelManager? = null,
    private val liteRtGemmaEngine: LiteRtGemmaEngine? = null,
    private val liteRtE2bModelManager: LiteRtModelManager? = null,
    private val liteRtE2bEngine: LiteRtGemmaEngine? = null,
    private val switchingEngine: SwitchingTranslationEngine? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ModelsUiState())
    val uiState: StateFlow<ModelsUiState> = _uiState.asStateFlow()

    private var onnxDownloadJob: Job? = null
    private var gemmaTransferJob: Job? = null
    private var gemmaE2bTransferJob: Job? = null

    init {
        val statusSource = switchingEngine?.status ?: onnxEngine.status
        val metricsSource = switchingEngine?.metrics ?: onnxEngine.metrics

        viewModelScope.launch {
            statusSource.collect { status ->
                _uiState.update { it.copy(status = status) }
            }
        }
        viewModelScope.launch {
            metricsSource.collect { metrics ->
                _uiState.update { it.copy(metrics = metrics) }
            }
        }
        if (switchingEngine != null) {
            viewModelScope.launch {
                switchingEngine.selectedEngine.collect { engineType ->
                    _uiState.update { it.copy(selectedEngine = engineType, integrityResult = null, message = null) }
                }
            }
        }
        viewModelScope.launch {
            modelManager.importState.collect { importState ->
                _uiState.update { it.copy(importState = importState) }
            }
        }
        if (modelDownloader != null) {
            viewModelScope.launch {
                modelDownloader.downloadState.collect { downloadState ->
                    _uiState.update { it.copy(downloadState = downloadState) }
                }
            }
        }
        if (liteRtModelManager != null) {
            viewModelScope.launch {
                liteRtModelManager.transferState.collect { transferState ->
                    _uiState.update { it.copy(gemmaTransferState = transferState) }
                }
            }
        }
        if (liteRtE2bModelManager != null) {
            viewModelScope.launch {
                liteRtE2bModelManager.transferState.collect { transferState ->
                    _uiState.update { it.copy(gemmaE2bTransferState = transferState) }
                }
            }
        }
        if (liteRtGemmaEngine != null) {
            viewModelScope.launch {
                liteRtGemmaEngine.backendMode.collect { mode ->
                    _uiState.update { it.copy(gemmaBackendMode = mode) }
                }
            }
        }
        refreshModels()
    }

    fun refreshModels() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    activeModel = modelManager.getActiveModel(),
                    gemmaModel = liteRtModelManager?.getActiveModelInfo(),
                    gemmaInstalledSizeBytes = liteRtModelManager?.getInstalledSizeBytes() ?: 0L,
                    gemmaE2bModel = liteRtE2bModelManager?.getActiveModelInfo(),
                    gemmaE2bInstalledSizeBytes = liteRtE2bModelManager?.getInstalledSizeBytes() ?: 0L
                )
            }
        }
    }

    fun selectEngine(type: EngineType) {
        val switcher = switchingEngine ?: return
        if (_uiState.value.selectedEngine == type) return
        viewModelScope.launch {
            _uiState.update { it.copy(integrityResult = null, message = null) }
            switcher.selectEngine(type, releasePrevious = true)
            refreshModels()
        }
    }

    fun setGemmaBackendMode(mode: LiteRtBackendMode) {
        if (_uiState.value.gemmaBackendMode == mode) return
        liteRtGemmaEngine?.setBackendMode(mode)
        liteRtE2bEngine?.setBackendMode(mode)
        val activeSelected = _uiState.value.selectedEngine
        if (_uiState.value.status is ModelStatus.Ready &&
            (activeSelected == EngineType.GEMMA4_LITERT || activeSelected == EngineType.GEMMA4_E2B_LITERT)
        ) {
            viewModelScope.launch {
                engineForLiteRt(activeSelected)?.initialize()
            }
        }
    }

    fun downloadAndActivateActiveLiteRt() {
        val selected = _uiState.value.selectedEngine
        val isE2b = selected == EngineType.GEMMA4_E2B_LITERT
        val manager = (if (isE2b) liteRtE2bModelManager else liteRtModelManager) ?: return
        val engine = (if (isE2b) liteRtE2bEngine else liteRtGemmaEngine) ?: return
        val spec = if (isE2b) RemoteModelCatalog.GEMMA_4_E2B_IT else RemoteModelCatalog.GEMMA_4_E4B_IT
        val currentJob = if (isE2b) gemmaE2bTransferJob else gemmaTransferJob
        if (currentJob?.isActive == true) return

        val job = viewModelScope.launch {
            _uiState.update { it.copy(integrityResult = null, message = null) }
            val result = manager.downloadAndInstall(spec)
            result.fold(
                onSuccess = { metadata ->
                    updateLiteRtState(isE2b, metadata, manager.getInstalledSizeBytes(), "Installed ${metadata.displayName}")
                    switchingEngine?.selectEngine(selected, releasePrevious = true)
                    engine.initialize()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(message = error.message ?: "Failed to download ${spec.displayName}")
                    }
                }
            )
        }
        if (isE2b) gemmaE2bTransferJob = job else gemmaTransferJob = job
    }

    fun importActiveLiteRtFromFileUri(uri: Uri) {
        val selected = _uiState.value.selectedEngine
        val isE2b = selected == EngineType.GEMMA4_E2B_LITERT
        val manager = (if (isE2b) liteRtE2bModelManager else liteRtModelManager) ?: return
        val engine = (if (isE2b) liteRtE2bEngine else liteRtGemmaEngine) ?: return
        val spec = if (isE2b) RemoteModelCatalog.GEMMA_4_E2B_IT else RemoteModelCatalog.GEMMA_4_E4B_IT
        val currentJob = if (isE2b) gemmaE2bTransferJob else gemmaTransferJob
        if (currentJob?.isActive == true) return

        val job = viewModelScope.launch {
            _uiState.update { it.copy(integrityResult = null, message = null) }
            val result = manager.importModelFromFileUri(uri, spec)
            result.fold(
                onSuccess = { metadata ->
                    updateLiteRtState(isE2b, metadata, manager.getInstalledSizeBytes(), "Imported ${metadata.displayName}")
                    switchingEngine?.selectEngine(selected, releasePrevious = true)
                    engine.initialize()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(message = error.message ?: "Failed to import .litertlm file")
                    }
                }
            )
        }
        if (isE2b) gemmaE2bTransferJob = job else gemmaTransferJob = job
    }

    fun cancelActiveLiteRtTransfer() {
        if (_uiState.value.selectedEngine == EngineType.GEMMA4_E2B_LITERT) {
            gemmaE2bTransferJob?.cancel()
            gemmaE2bTransferJob = null
        } else {
            gemmaTransferJob?.cancel()
            gemmaTransferJob = null
        }
    }

    fun deleteActiveLiteRtModel() {
        val isE2b = _uiState.value.selectedEngine == EngineType.GEMMA4_E2B_LITERT
        val manager = (if (isE2b) liteRtE2bModelManager else liteRtModelManager) ?: return
        val engine = (if (isE2b) liteRtE2bEngine else liteRtGemmaEngine) ?: return
        val spec = if (isE2b) RemoteModelCatalog.GEMMA_4_E2B_IT else RemoteModelCatalog.GEMMA_4_E4B_IT
        viewModelScope.launch {
            engine.release()
            manager.deleteActiveModel()
            updateLiteRtState(isE2b, null, 0L, "Removed ${spec.displayName} model file.")
        }
    }

    fun downloadAndActivateModel(spec: RemoteModelSpec = RemoteModelCatalog.DEFAULT_MODEL) {
        val downloader = modelDownloader ?: return
        if (onnxDownloadJob?.isActive == true) return
        onnxDownloadJob = viewModelScope.launch {
            _uiState.update { it.copy(integrityResult = null, message = null) }
            val result = downloader.downloadAndInstall(spec)
            result.fold(
                onSuccess = { metadata ->
                    _uiState.update {
                        it.copy(
                            activeModel = metadata,
                            integrityResult = true,
                            message = "Installed ${metadata.displayName} v${metadata.version}"
                        )
                    }
                    switchingEngine?.selectEngine(EngineType.SMALL100_ONNX, releasePrevious = true)
                    onnxEngine.initialize()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            integrityResult = false,
                            message = error.message ?: "Model download failed"
                        )
                    }
                }
            )
        }
    }

    fun cancelDownload() {
        onnxDownloadJob?.cancel()
        onnxDownloadJob = null
    }

    fun importFromTreeUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(integrityResult = null, message = null) }
            val result = modelManager.importModelFromTreeUri(uri)
            result.fold(
                onSuccess = { metadata ->
                    _uiState.update {
                        it.copy(
                            activeModel = metadata,
                            integrityResult = true,
                            message = "Imported ${metadata.displayName} v${metadata.version}"
                        )
                    }
                    switchingEngine?.selectEngine(EngineType.SMALL100_ONNX, releasePrevious = true)
                    onnxEngine.initialize()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            integrityResult = false,
                            message = error.message ?: "Model import failed"
                        )
                    }
                }
            )
        }
    }

    fun initializeRuntime() {
        viewModelScope.launch {
            when (val selected = _uiState.value.selectedEngine) {
                EngineType.GEMMA4_LITERT,
                EngineType.GEMMA4_E2B_LITERT -> (engineForLiteRt(selected) ?: onnxEngine).initialize()
                EngineType.SMALL100_ONNX -> onnxEngine.initialize()
            }
        }
    }

    fun verifyActiveIntegrity() {
        val modelId = _uiState.value.activeModel?.id ?: return
        viewModelScope.launch {
            val ok = modelManager.verifyIntegrity(modelId).getOrDefault(false)
            _uiState.update { it.copy(integrityResult = ok) }
        }
    }

    fun releaseRuntime() {
        viewModelScope.launch {
            when (val selected = _uiState.value.selectedEngine) {
                EngineType.GEMMA4_LITERT,
                EngineType.GEMMA4_E2B_LITERT -> (engineForLiteRt(selected) ?: onnxEngine).release()
                EngineType.SMALL100_ONNX -> onnxEngine.release()
            }
        }
    }

    private fun engineForLiteRt(type: EngineType): LiteRtGemmaEngine? =
        if (type == EngineType.GEMMA4_E2B_LITERT) liteRtE2bEngine else liteRtGemmaEngine

    private fun updateLiteRtState(
        isE2b: Boolean,
        metadata: ModelMetadataInfo?,
        sizeBytes: Long,
        message: String
    ) {
        _uiState.update { state ->
            if (isE2b) {
                state.copy(
                    gemmaE2bModel = metadata,
                    gemmaE2bInstalledSizeBytes = sizeBytes,
                    message = message
                )
            } else {
                state.copy(
                    gemmaModel = metadata,
                    gemmaInstalledSizeBytes = sizeBytes,
                    message = message
                )
            }
        }
    }
}
