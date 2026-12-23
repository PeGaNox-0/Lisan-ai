package com.example.core.documents

import android.graphics.Bitmap
import com.example.core.domain.model.SupportedLanguage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Bundled on-device Latin OCR engine (Google ML Kit Text Recognition v2).
 *
 * Works 100% offline with zero network downloads for Latin scripts (Turkish, English).
 * Honestly reports [SupportedLanguage.ARABIC] as unsupported because ML Kit v2 does not
 * ship an Arabic OCR model; Arabic scanned images require an external pack (e.g., Tesseract
 * `ara.traineddata` or an ONNX CRNN model).
 */
class MlKitLatinOcrEngine : OcrEngine {

    override val engineName: String = "ML Kit Latin OCR (Bundled Offline)"
    override val supportedLanguages: Set<SupportedLanguage> = setOf(
        SupportedLanguage.ENGLISH,
        SupportedLanguage.TURKISH
    )

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognizeBitmap(
        bitmap: Bitmap,
        language: SupportedLanguage
    ): Result<OcrResult> {
        if (!supportsLanguage(language)) {
            return Result.failure(
                UnsupportedOperationException(
                    "Bundled offline OCR supports Turkish and English (Latin script) only. " +
                        "Arabic image OCR requires an external Arabic OCR pack (such as Tesseract ara.traineddata)."
                )
            )
        }

        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val cleaned = visionText.text
                        .replace("\r\n", "\n")
                        .trim()
                    if (continuation.isActive) {
                        continuation.resume(
                            Result.success(
                                OcrResult(
                                    text = cleaned,
                                    blockCount = visionText.textBlocks.size,
                                    engineName = engineName
                                )
                            )
                        )
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(error))
                    }
                }
        }
    }

    fun close() {
        runCatching { recognizer.close() }
    }
}
