package com.mykeyboard.intelligence

import android.net.Uri
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.ModelMetadataItem
import com.mykeyboard.core.model.ModelType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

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
    data class Unavailable(val reason: UnavailabilityReason, val detail: String = "") : AiResult<Nothing>
    data class Error(val message: String, val cause: Throwable? = null) : AiResult<Nothing>
}

data class SuggestionCandidate(
    val text: String,
    val score: Float = 0f,
    val isTransliteration: Boolean = false,
    val isCorrection: Boolean = false
)

data class GrammarIssue(
    val startIndex: Int,
    val endIndex: Int,
    val message: String,
    val replacement: String
)

data class GrammarAnalysis(
    val original: String,
    val corrected: String,
    val issues: List<GrammarIssue>
)

data class SentenceCorrection(
    val original: String,
    val corrected: String,
    val notes: List<String>
)

data class TranslationLanguageOption(
    val code: String,
    val displayName: String,
    val isDownloaded: Boolean = false
)

sealed interface VoiceState {
    data object Idle : VoiceState
    data object Listening : VoiceState
    data class Partial(val text: String) : VoiceState
    data class Final(val text: String) : VoiceState
    data class Unavailable(val reason: String) : VoiceState
    data class Error(val message: String) : VoiceState
}

enum class ModelRuntimeState {
    NOT_INSTALLED,
    VERIFYING,
    READY_UNLOADED,
    LOADING,
    LOADED,
    FAILED,
    INCOMPATIBLE_LOW_RAM
}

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

    suspend fun predictGlideWords(
        swipedChars: String,
        keyPath: List<Pair<Float, Float>>,
        keyCenters: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float,
        language: LanguageId,
        maxResults: Int = 4
    ): List<SuggestionCandidate> = emptyList()

    fun recordCommittedWord(
        previousWord: String?,
        committedWord: String,
        language: LanguageId
    ) = Unit

    fun clearLearnedHistory() = Unit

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

    fun getExactTypo(word: String, language: LanguageId): String? = null
}

interface GrammarEngine {
    suspend fun checkGrammar(
        text: String,
        language: LanguageId,
        enabled: Boolean,
        privacyAllowed: Boolean
    ): AiResult<GrammarAnalysis>
}

interface SentenceCorrectionEngine {
    suspend fun correctSentence(
        text: String,
        language: LanguageId,
        enabled: Boolean,
        privacyAllowed: Boolean
    ): AiResult<SentenceCorrection>
}

interface SummarizationEngine {
    suspend fun summarize(
        text: String,
        enabled: Boolean,
        privacyAllowed: Boolean,
        maxSentences: Int = 2
    ): AiResult<String>
}

interface TranslationEngine {
    suspend fun getSupportedLanguages(): List<TranslationLanguageOption>
    suspend fun isPairDownloaded(sourceCode: String, targetCode: String): Boolean
    suspend fun downloadLanguage(languageCode: String, wifiOnly: Boolean): Result<Unit>
    suspend fun deleteLanguage(languageCode: String): Result<Unit>
    suspend fun translate(
        text: String,
        sourceCode: String,
        targetCode: String,
        enabled: Boolean,
        privacyAllowed: Boolean
    ): AiResult<String>
}

interface VoiceRecognitionEngine {
    suspend fun isOfflineVoiceAvailable(language: LanguageId): Boolean
    fun startListening(language: LanguageId): Flow<VoiceState>
    fun startListening(
        language: LanguageId,
        voiceLocaleTag: String?,
        convertToHinglish: Boolean
    ): Flow<VoiceState> = startListening(language)
    fun stopListening()
}

interface ModelManager {
    val runtimeStates: StateFlow<Map<String, ModelRuntimeState>>
    fun observeModels(): StateFlow<List<ModelMetadataItem>>
    suspend fun importLocalModel(
        sourceUri: Uri,
        modelId: String,
        modelName: String,
        modelType: ModelType,
        expectedSha256: String? = null
    ): Result<ModelMetadataItem>

    fun scheduleHttpsDownload(
        modelId: String,
        modelName: String,
        modelType: ModelType,
        httpsUrl: String,
        expectedSha256: String
    ): Result<Unit>

    suspend fun verifyModel(modelId: String): Boolean
    suspend fun unloadModel(modelId: String)
    suspend fun unloadAllHeavyModels()
    suspend fun deleteModel(modelId: String): Result<Unit>
}
