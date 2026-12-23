package com.example.core.domain.model

enum class SupportedLanguage(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val isRtl: Boolean
) {
    ARABIC(
        code = "ar",
        displayName = "Arabic",
        nativeName = "العربية",
        isRtl = true
    ),
    TURKISH(
        code = "tr",
        displayName = "Turkish",
        nativeName = "Türkçe",
        isRtl = false
    ),
    ENGLISH(
        code = "en",
        displayName = "English",
        nativeName = "English",
        isRtl = false
    );

    companion object {
        fun fromCode(code: String): SupportedLanguage? =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }
}

enum class TranslationDomain(val id: String) {
    GENERAL(id = "general"),
    RELIGIOUS(id = "religious"),
    NEWS(id = "news")
}

data class TranslationDirection(
    val source: SupportedLanguage,
    val target: SupportedLanguage
) {
    val label: String get() = "${source.code.uppercase()} → ${target.code.uppercase()}"

    companion object {
        val ALL_INITIAL_DIRECTIONS: List<TranslationDirection> = listOf(
            TranslationDirection(SupportedLanguage.ARABIC, SupportedLanguage.TURKISH),
            TranslationDirection(SupportedLanguage.ARABIC, SupportedLanguage.ENGLISH),
            TranslationDirection(SupportedLanguage.TURKISH, SupportedLanguage.ARABIC),
            TranslationDirection(SupportedLanguage.TURKISH, SupportedLanguage.ENGLISH),
            TranslationDirection(SupportedLanguage.ENGLISH, SupportedLanguage.ARABIC),
            TranslationDirection(SupportedLanguage.ENGLISH, SupportedLanguage.TURKISH)
        )
    }
}

data class TranslationRequest(
    val text: String,
    val direction: TranslationDirection,
    val domain: TranslationDomain,
    val terminologyHints: Map<String, String> = emptyMap()
)

data class TranslationResult(
    val sourceText: String,
    val translatedText: String,
    val direction: TranslationDirection,
    val domain: TranslationDomain,
    val latencyMs: Long,
    val modelVersion: String
)

enum class WarningSeverity {
    INFO,
    WARNING,
    ERROR
}

enum class WarningCode {
    PLACEHOLDER_MISSING,
    PLACEHOLDER_MALFORMED,
    PARAGRAPH_COUNT_MISMATCH,
    NUMBER_NOT_PRESERVED,
    REFERENCE_NOT_PRESERVED,
    PUNCTUATION_DRIFT,
    EMPTY_TRANSLATION,
    SOURCE_TEXT_LOSS,
    TERMINOLOGY_INCONSISTENCY,
    QUOTATION_PROTECTED_NOTICE
}

data class TranslationWarning(
    val code: WarningCode,
    val severity: WarningSeverity,
    val message: String,
    val detail: String? = null
)

data class PipelineLatencyBreakdown(
    val preprocessingMs: Long,
    val inferenceMs: Long,
    val postProcessingMs: Long
) {
    val totalMs: Long get() = preprocessingMs + inferenceMs + postProcessingMs
}

sealed interface ModelStatus {
    data object NotBundled : ModelStatus
    data object Initializing : ModelStatus
    data class Ready(val modelName: String, val version: String) : ModelStatus
    data class Error(val message: String) : ModelStatus
}

data class ModelMetadataInfo(
    val id: String,
    val displayName: String,
    val version: String,
    val architecture: String,
    val license: String,
    val sha256Checksum: String,
    val isCommercialFriendly: Boolean
)

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}
