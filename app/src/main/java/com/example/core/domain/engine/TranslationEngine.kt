package com.example.core.domain.engine

import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationRequest
import com.example.core.domain.model.TranslationResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Core offline translation engine contract.
 * Implementations (e.g., ONNX Runtime Seq2Seq runner) will be provided in Phase 3
 * so the presentation and domain layers never depend on a specific model format.
 */
interface TranslationEngine {
    val status: StateFlow<ModelStatus>

    fun isDirectionSupported(direction: TranslationDirection): Boolean

    suspend fun initialize(): Result<Unit>

    suspend fun translate(request: TranslationRequest): Result<TranslationResult>

    /**
     * Optional streaming entry point emitting progressive partial text while preserving
     * compatibility with non-streaming engines (which simply invoke [translate]).
     */
    suspend fun translateStreaming(
        request: TranslationRequest,
        onPartialText: (String) -> Unit
    ): Result<TranslationResult> = translate(request)

    suspend fun release()
}
