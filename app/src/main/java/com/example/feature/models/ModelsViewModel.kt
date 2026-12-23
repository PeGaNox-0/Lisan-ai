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
    val gemmaBackendMode: LiteRtBackendMode = LiteRtBackendMode.AUTO_GPU_CPU,
    val gemmaTransferState: LiteRtTransferState = LiteRtTransferState.Idle,
    val status: ModelStatus = ModelStatus.NotBundled,
    val importState: ModelImportState = ModelImportState.Idle,
    val downloadState: ModelDownloadState = ModelDownloadState.Idle,
    val metrics: InferenceMetrics = InferenceMetrics(),
    val integrityResult: Boolean? = null,
    val message: String? = null
)

class ModelsViewModel(
    private val modelManager: OnnxModelManager,
    private val onnxEngine: OnnxTranslationEngine,
    private val modelDownloader: ModelDownloader? = null,
    private val liteRtModelManager: LiteRtModelManager? = null,
    private val liteRtGemmaEngine: LiteRtGemmaEngine? = null,
    private val switchingEngine: SwitchingTranslationEngine? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ModelsUiState())
    val uiState: StateFlow<ModelsUiState> = _uiState.asStateFlow()

    private var onnxDownloadJob: Job? = null
    private var gemmaTransferJob: Job? = null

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
            val activeOnnx = modelManager.getActiveModel()
            val activeGemma = liteRtModelManager?.getActiveModelInfo()
            val gemmaSize = liteRtModelManager?.getInstalledSizeBytes() ?: 0L
            _uiState.update {
                it.copy(
                    activeModel = activeOnnx,
                    gemmaModel = activeGemma,
                    gemmaInstalledSizeBytes = gemmaSize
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
        val engine = liteRtGemmaEngine ?: return
        if (_uiState.value.gemmaBackendMode == mode) return
        engine.setBackendMode(mode)
        if (_uiState.value.status is ModelStatus.Ready &&
            _uiState.value.selectedEngine == EngineType.GEMMA4_LITERT
        ) {
            viewModelScope.launch {
                engine.initialize()
            }
        }
    }

    fun downloadAndActivateGemma4() {
        val manager = liteRtModelManager ?: return
        val engine = liteRtGemmaEngine ?: return
        if (gemmaTransferJob?.isActive == true) return
        gemmaTransferJob = viewModelScope.launch {
            _uiState.update { it.copy(integrityResult = null, message = null) }
            val result = manager.downloadAndInstall(RemoteModelCatalog.GEMMA_4_E4B_IT)
            result.fold(
                onSuccess = { metadata ->
                    _uiState.update {
                        it.copy(
                            gemmaModel = metadata,
                            gemmaInstalledSizeBytes = manager.getInstalledSizeBytes(),
                            message = "Installed ${metadata.displayName}"
                        )
                    }
                    switchingEngine?.selectEngine(EngineType.GEMMA4_LITERT, releasePrevious = true)
                    engine.initialize()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(message = error.message ?: "Failed to download Gemma 4 E4B-it")
                    }
                }
            )
        }
    }

    fun importGemma4FromFileUri(uri: Uri) {
        val manager = liteRtModelManager ?: return
        val engine = liteRtGemmaEngine ?: return
        if (gemmaTransferJob?.isActive == true) return
        gemmaTransferJob = viewModelScope.launch {
            _uiState.update { it.copy(integrityResult = null, message = null) }
            val result = manager.importModelFromFileUri(uri, RemoteModelCatalog.GEMMA_4_E4B_IT)
            result.fold(
                onSuccess = { metadata ->
                    _uiState.update {
                        it.copy(
                            gemmaModel = metadata,
                            gemmaInstalledSizeBytes = manager.getInstalledSizeBytes(),
                            message = "Imported ${metadata.displayName}"
                        )
                    }
                    switchingEngine?.selectEngine(EngineType.GEMMA4_LITERT, releasePrevious = true)
                    engine.initialize()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(message = error.message ?: "Failed to import .litertlm file")
                    }
                }
            )
        }
    }

    fun cancelGemmaTransfer() {
        gemmaTransferJob?.cancel()
        gemmaTransferJob = null
    }

    fun deleteGemma4Model() {
        val manager = liteRtModelManager ?: return
        val engine = liteRtGemmaEngine ?: return
        viewModelScope.launch {
            engine.release()
            manager.deleteActiveModel()
            _uiState.update {
                it.copy(
                    gemmaModel = null,
                    gemmaInstalledSizeBytes = 0L,
                    message = "Removed Gemma 4 E4B-it model file."
                )
            }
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
            when (_uiState.value.selectedEngine) {
                EngineType.GEMMA4_LITERT -> (liteRtGemmaEngine ?: onnxEngine).initialize()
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
            when (_uiState.value.selectedEngine) {
                EngineType.GEMMA4_LITERT -> (liteRtGemmaEngine ?: onnxEngine).release()
                EngineType.SMALL100_ONNX -> onnxEngine.release()
            }
        }
    }
}
