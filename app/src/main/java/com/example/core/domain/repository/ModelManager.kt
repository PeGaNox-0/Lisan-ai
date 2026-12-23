package com.example.core.domain.repository

import com.example.core.domain.model.ModelMetadataInfo

/**
 * Contract for discovering, validating (SHA-256), extracting, and tracking local model packages.
 * Concrete implementation will be introduced in Phase 3 once candidate model artifacts are verified.
 */
interface ModelManager {
    suspend fun discoverBundledModels(): List<ModelMetadataInfo>

    suspend fun verifyIntegrity(modelId: String): Result<Boolean>

    suspend fun getActiveModel(): ModelMetadataInfo?

    suspend fun releaseResources()
}
