# API and Interface Design — FastKeyboard

All cross-module boundaries communicate exclusively via Kotlin interfaces in `:core` or module-level public contracts. No concrete Room DAOs, `InputConnection`, or LiteRT `Interpreter` types leak across layer boundaries.

---

## 1. Core Keyboard Contracts (`:core`)

```kotlin
package com.fastkeyboard.core.input

interface InputController {
    fun commitText(text: CharSequence, newCursorPosition: Int = 1): Boolean
    fun setComposingText(text: CharSequence, newCursorPosition: Int = 1): Boolean
    fun finishComposingText(): Boolean
    fun deleteBeforeCursor(codePoints: Int = 1): Boolean
    fun deleteSelectionOrBeforeCursor(): Boolean
    fun getTextBeforeCursor(maxChars: Int): CharSequence
    fun getTextAfterCursor(maxChars: Int): CharSequence
    fun getSelectedText(): CharSequence?
    fun replaceComposingOrWordBeforeCursor(replacement: CharSequence): Boolean
    fun performEditorAction(actionId: Int): Boolean
    fun sendEnterKey(): Boolean
    fun commitContentUri(uriString: String, mimeType: String, description: String): Boolean
}

interface CursorController {
    fun moveHorizontal(deltaSteps: Int): Boolean
    fun selectWordBeforeCursor(): Boolean
}
```

---

## 2. Language Engine Contracts (`:language`)

```kotlin
package com.fastkeyboard.language

enum class LanguageId(val bcp47: String) {
    ENGLISH("en"),
    HINDI("hi"),
    HINGLISH("hi-Latn")
}

data class LanguageInputResult(
    val commitText: String? = null,
    val composingText: String? = null,
    val suggestionQuery: String = "",
    val handled: Boolean = true
)

interface LanguageEngine {
    val languageId: LanguageId
    fun getSupportedLanguages(): List<LanguagePackDescriptor>
    fun processInput(charSequence: CharSequence, currentComposing: String): LanguageInputResult
    fun processBackspace(currentComposing: String): LanguageInputResult
    suspend fun getSuggestions(composingWord: String, maxResults: Int = 3): List<SuggestionCandidate>
    fun resetComposition()
}

interface TransliterationEngine {
    suspend fun transliterate(
        romanWord: String,
        maxCandidates: Int = 3
    ): List<TransliterationCandidate>
}

interface UnicodeComposer {
    fun compose(existing: String, incoming: CharSequence): String
    fun decomposeLastUnit(existing: String): String
    fun normalizeNfc(input: String): String
}
```

---

## 3. Intelligence Engine Contracts (`:intelligence`)

All intelligence APIs are `suspend` or return `Flow` and **must support coroutine cancellation** cleanly without corrupting native model state.

```kotlin
package com.fastkeyboard.intelligence

sealed interface AiResult<out T> {
    data class Success<T>(val value: T, val latencyMs: Long) : AiResult<T>
    data class Unavailable(val reason: UnavailabilityReason) : AiResult<Nothing>
    data class Error(val message: String, val cause: Throwable? = null) : AiResult<Nothing>
}

enum class UnavailabilityReason {
    FEATURE_DISABLED,
    PRIVACY_RESTRICTED, // Incognito or Sensitive/Password field
    MODEL_NOT_INSTALLED,
    LOW_MEMORY_DEVICE,
    OFFLINE_VOICE_MODEL_MISSING,
    EMPTY_INPUT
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

    fun cancelPendingPrediction()
}

interface SpellChecker {
    suspend fun checkSpelling(word: String, language: LanguageId): Boolean
    suspend fun getCorrections(word: String, language: LanguageId, maxResults: Int = 3): List<String>
}

interface GrammarEngine {
    suspend fun checkGrammar(text: String, language: LanguageId): AiResult<List<GrammarIssue>>
    suspend fun suggestCorrections(text: String, language: LanguageId): AiResult<String>
}

interface SentenceCorrectionEngine {
    suspend fun correctSentence(text: String, language: LanguageId): AiResult<SentenceCorrection>
}

interface SummarizationEngine {
    suspend fun summarize(text: String, maxSentences: Int = 2): AiResult<String>
}

interface TranslationEngine {
    suspend fun translate(
        text: String,
        source: LanguageId,
        target: LanguageId
    ): AiResult<String>
    suspend fun getAvailableLanguagePairs(): List<TranslationPairStatus>
}

interface VoiceRecognitionEngine {
    fun startListening(language: LanguageId): Flow<VoiceState>
    fun stopListening()
    suspend fun isOfflineVoiceAvailable(language: LanguageId): Boolean
}

interface ModelManager {
    fun observeModels(): Flow<List<ModelStatusInfo>>
    suspend fun getModelStatus(modelId: String): ModelState
    suspend fun loadModel(modelId: String): Result<Unit>
    suspend fun unloadModel(modelId: String)
    suspend fun unloadAllHeavyModels()
    suspend fun verifyModel(modelId: String): Boolean
    suspend fun deleteModel(modelId: String): Result<Unit>
}
```

---

## 4. Data Repository Contracts (`:data`)

```kotlin
package com.fastkeyboard.data.repository

interface ClipboardRepository {
    fun observePagedEntries(query: String): Flow<PagingData<ClipboardEntry>>
    suspend fun saveEntry(content: String, contentType: String): SaveResult
    suspend fun setPinned(id: Long, pinned: Boolean)
    suspend fun deleteEntry(id: Long)
    suspend fun clearUnpinned()
    suspend fun clearAll()
    suspend fun pruneExpired()
}

interface SnippetRepository {
    fun observeAll(): Flow<List<Snippet>>
    suspend fun upsert(snippet: Snippet): Long
    suspend fun delete(id: Long)
}

interface ShortcutRepository {
    fun observeAll(): Flow<List<CustomShortcut>>
    suspend fun findByTrigger(trigger: String): CustomShortcut?
    suspend fun upsert(shortcut: CustomShortcut): Long
    suspend fun delete(id: Long)
}

interface ThemeRepository {
    fun observeThemes(): Flow<List<ThemeConfig>>
    suspend fun getThemeOrDefault(themeId: String): ThemeConfig
    suspend fun importBackgroundImage(sourceUri: String, themeName: String): Result<ThemeConfig>
    suspend fun saveTheme(theme: ThemeConfig)
    suspend fun deleteCustomTheme(themeId: String)
}

interface ProfileRepository {
    fun observeProfiles(): Flow<List<KeyboardProfile>>
    suspend fun getActiveProfile(): KeyboardProfile
    suspend fun switchProfile(profileId: Long)
    suspend fun saveProfile(profile: KeyboardProfile): Long
    suspend fun deleteProfile(profileId: Long)
}

interface SettingsRepository {
    val settingsFlow: Flow<AppSettings>
    suspend fun updateTypingSettings(transform: (TypingSettings) -> TypingSettings)
    suspend fun updateLanguageSettings(transform: (LanguageSettings) -> LanguageSettings)
    suspend fun updateAiSettings(transform: (AiSettings) -> AiSettings)
    suspend fun updatePrivacySettings(transform: (PrivacySettings) -> PrivacySettings)
    suspend fun updateAppearanceSettings(transform: (AppearanceSettings) -> AppearanceSettings)
    suspend fun updateClipboardSettings(transform: (ClipboardSettings) -> ClipboardSettings)
}
```

---

## 5. Privacy Contracts (`:privacy`)

```kotlin
package com.fastkeyboard.privacy

data class InputPrivacyPolicy(
    val isPasswordOrSensitive: Boolean,
    val noPersonalizedLearning: Boolean,
    val isIncognitoEnabled: Boolean,
    val isOfflineModeForced: Boolean
) {
    val allowSuggestions: Boolean get() = !isPasswordOrSensitive
    val allowLearningAndHistory: Boolean get() = !isPasswordOrSensitive && !noPersonalizedLearning && !isIncognitoEnabled
    val allowClipboardCapture: Boolean get() = !isPasswordOrSensitive && !isIncognitoEnabled
    val allowHeavyAi: Boolean get() = !isPasswordOrSensitive && !isIncognitoEnabled
}

interface PrivacyController {
    val activePolicy: StateFlow<InputPrivacyPolicy>
    fun evaluateEditor(editorInfo: EditorSnapshot): InputPrivacyPolicy
    fun setIncognito(enabled: Boolean)
    fun isClipboardClipSensitive(isSensitiveFlag: Boolean): Boolean
}
```
