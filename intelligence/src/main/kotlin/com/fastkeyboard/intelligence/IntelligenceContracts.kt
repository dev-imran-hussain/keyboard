package com.fastkeyboard.intelligence

import com.fastkeyboard.core.model.LanguageId

enum class UnavailabilityReason {
    FEATURE_DISABLED,
    PRIVACY_RESTRICTED,
    MODEL_NOT_INSTALLED,
    LOW_MEMORY_DEVICE,
    OFFLINE_VOICE_MODEL_MISSING,
    EMPTY_INPUT
}

sealed interface AiResult<out T> {
    data class Success<T>(val value: T, val latencyMs: Long) : AiResult<T>
    data class Unavailable(val reason: UnavailabilityReason) : AiResult<Nothing>
    data class Error(val message: String, val cause: Throwable? = null) : AiResult<Nothing>
}

data class SuggestionCandidate(
    val text: String,
    val score: Float = 0f,
    val isTransliteration: Boolean = false,
    val isCorrection: Boolean = false
)

interface PredictionEngine {
    suspend fun predictNextWords(
        previousWords: List<String>,
        language: LanguageId,
        maxResults: Int = 3
    ): List<SuggestionCandidate>

    suspend fun getCompletions(
        prefix: String,
        language: LanguageId,
        maxResults: Int = 3
    ): List<SuggestionCandidate>

    fun cancelPendingPrediction()
}

interface SpellChecker {
    suspend fun checkSpelling(word: String, language: LanguageId): Boolean
    suspend fun getCorrections(
        word: String,
        language: LanguageId,
        isMidSentenceCapitalized: Boolean = false,
        maxResults: Int = 3
    ): List<String>
}
