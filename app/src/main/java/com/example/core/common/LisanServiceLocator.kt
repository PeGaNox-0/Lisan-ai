package com.example.core.common

import android.content.Context
import com.example.core.database.HistoryRepository
import com.example.core.database.LisanDatabase
import com.example.core.database.RoomHistoryRepository
import com.example.core.database.RoomTerminologyRepository
import com.example.core.dictionary.TerminologyRepository
import com.example.core.documents.DocumentProcessingRepository
import com.example.core.documents.DocumentStorageManager
import com.example.core.documents.MlKitLatinOcrEngine
import com.example.core.ml.EngineType
import com.example.core.ml.LiteRtGemmaEngine
import com.example.core.ml.LiteRtModelManager
import com.example.core.ml.ModelDownloader
import com.example.core.ml.OnnxModelManager
import com.example.core.ml.OnnxTranslationEngine
import com.example.core.ml.RemoteModelCatalog
import com.example.core.ml.SwitchingTranslationEngine
import com.example.core.translation.DomainTranslationPipeline
import java.io.File

/**
 * Lightweight dependency container using constructor injection.
 * Wires local Room persistence, offline document/OCR processing, LiteRT-LM (Gemma 4 E4B-it & E2B-it),
 * ONNX Runtime (SMaLL-100 fallback), and optional user-initiated model downloading.
 */
class LisanServiceLocator private constructor(appContext: Context) {

    private val enginePrefs = appContext.getSharedPreferences(ENGINE_PREFS_NAME, Context.MODE_PRIVATE)

    val database: LisanDatabase = LisanDatabase.getInstance(appContext)
    val modelManager: OnnxModelManager = OnnxModelManager(appContext)
    val modelDownloader: ModelDownloader = ModelDownloader(appContext, modelManager)
    val onnxTranslationEngine: OnnxTranslationEngine = OnnxTranslationEngine(modelManager)

    // E4B-it keeps "active" storage slot so existing user downloads stay untouched.
    val liteRtModelManager: LiteRtModelManager = LiteRtModelManager(
        context = appContext,
        defaultSpec = RemoteModelCatalog.GEMMA_4_E4B_IT,
        storageSubDir = "active"
    )
    val liteRtGemmaEngine: LiteRtGemmaEngine = LiteRtGemmaEngine(
        context = appContext,
        modelManager = liteRtModelManager,
        modelSpec = RemoteModelCatalog.GEMMA_4_E4B_IT
    )

    // E2B-it uses a separate storage slot so both Gemma 4 models can be installed side-by-side.
    val liteRtE2bModelManager: LiteRtModelManager = LiteRtModelManager(
        context = appContext,
        defaultSpec = RemoteModelCatalog.GEMMA_4_E2B_IT,
        storageSubDir = "gemma-4-e2b-it"
    )
    val liteRtE2bEngine: LiteRtGemmaEngine = LiteRtGemmaEngine(
        context = appContext,
        modelManager = liteRtE2bModelManager,
        modelSpec = RemoteModelCatalog.GEMMA_4_E2B_IT
    )

    val translationEngine: SwitchingTranslationEngine = SwitchingTranslationEngine(
        gemmaEngine = liteRtGemmaEngine,
        onnxEngine = onnxTranslationEngine,
        gemmaMetrics = liteRtGemmaEngine.metrics,
        onnxMetrics = onnxTranslationEngine.metrics,
        gemmaE2bEngine = liteRtE2bEngine,
        gemmaE2bMetrics = liteRtE2bEngine.metrics,
        initialEngine = EngineType.fromId(
            enginePrefs.getString(KEY_SELECTED_ENGINE, EngineType.GEMMA4_LITERT.id)
        ),
        onPersistEngineType = { type ->
            enginePrefs.edit().putString(KEY_SELECTED_ENGINE, type.id).apply()
        }
    )

    val historyRepository: HistoryRepository = RoomHistoryRepository(database.historyDao())
    val roomTerminologyRepository: RoomTerminologyRepository = RoomTerminologyRepository(
        dictionaryDao = database.dictionaryDao(),
        glossaryDao = database.glossaryDao()
    )
    val terminologyRepository: TerminologyRepository = roomTerminologyRepository
    val domainPipeline: DomainTranslationPipeline = DomainTranslationPipeline(terminologyRepository)
    val documentStorage: DocumentStorageManager = DocumentStorageManager(
        File(appContext.filesDir, "documents")
    )
    val ocrEngine: MlKitLatinOcrEngine = MlKitLatinOcrEngine()
    val documentRepository: DocumentProcessingRepository = DocumentProcessingRepository(
        context = appContext,
        documentDao = database.documentDao(),
        storage = documentStorage,
        translationEngine = translationEngine,
        domainPipeline = domainPipeline,
        ocrEngine = ocrEngine,
        historyRepository = historyRepository
    )

    companion object {
        private const val ENGINE_PREFS_NAME = "lisan_engine_prefs"
        private const val KEY_SELECTED_ENGINE = "selected_engine_type"

        @Volatile
        private var instance: LisanServiceLocator? = null

        fun getInstance(context: Context): LisanServiceLocator {
            return instance ?: synchronized(this) {
                instance ?: LisanServiceLocator(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
