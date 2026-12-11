# Mykeyboard — API & Interface Design

> **Scope:** every public contract that crosses a module boundary or an Android system boundary: `:core` contracts, `:language` engines, `:intelligence` engines, `:data` repositories/DAOs, `:privacy`, `:ime` callbacks, and the Android integration surface (`InputMethodService`, `Intent` extras, `FileProvider`, `WorkManager`, SAF).
> **Derived from:** the Kotlin interfaces/classes in this repository (all existing `*.md` files ignored).
> **Rules that apply to every API here:** (1) `suspend` means "never call from the Fast Path"; (2) anything returning `Result<T>` or `AiResult<T>` **must** handle failure explicitly; (3) nothing may log editor content.

---

## 1. Interface Layers

```
Android system  ── IntentMethodService/InputConnection/ClipboardManager/SAF/WorkManager
                        ▲
                        │
  :ime  KeyboardService ─┴─ ProductivityPanelHost.Callbacks, TouchCallbacks, ImeDependencies
  :ui   SettingsActivity ─── SettingsDependencies, AppDestination routing
                        ▲
        ┌───────────────┼────────────────┬─────────────────┐
   :data repos     :intelligence      :language        :privacy
   (Result/suspend)  engines          engines          policy
        └───────────────┴────────────────┴─────────────────┘
                        ▲
                     :core  (pure interfaces: InputController, DispatcherProvider, models)
```

Dependency inversion: `:app` implements `ImeDependenciesProvider` / `SettingsDependenciesProvider`; `:ime` and `:ui` only see the interfaces, never `MykeyboardApplication`.

---

## 2. `:core` Contracts

### 2.1 `InputController` — the only way to write to the editor

```kotlin
package com.mykeyboard.core.input

interface InputController {
    fun commitText(text: CharSequence, newCursorPosition: Int = 1): Boolean
    fun setComposingText(text: CharSequence, newCursorPosition: Int = 1): Boolean
    fun finishComposingText(): Boolean
    fun deleteBeforeCursor(codePoints: Int = 1): Boolean
    fun getTextBeforeCursor(maxChars: Int): CharSequence
    fun getSelectedText(): CharSequence?
    fun replaceTextBeforeCursor(deleteChars: Int, replacement: CharSequence): Boolean
    fun performEditorAction(actionId: Int): Boolean
    fun sendEnterKey(): Boolean
    fun commitContentUri(uriString: String, mimeType: String, description: String): Boolean
}

interface CursorController {
    fun moveHorizontal(deltaSteps: Int): Boolean
}
```

**Contract notes**

| Member | Contract |
|---|---|
| All methods | Synchronous; return `false` on failure instead of throwing; implementations must swallow platform exceptions (`runCatching`) |
| `commitText` | Must be surrogate-pair safe (never split a `Char` pair) |
| `deleteBeforeCursor(codePoints)` | Deletes **code points**, not UTF-16 units; grapheme-level deletion is computed by the caller (`GraphemeClusterHelper`) |
| `getTextBeforeCursor(maxChars)` | Read-only, bounded; may return `""` for password fields (Android returns empty text for password inputs — the IME must not depend on content there) |
| `commitContentUri` | Rich content (GIF) via `InputConnectionCompat.commitContent`; only called when `EditorSnapshot.supportsGifContent` |
| `moveHorizontal(deltaSteps)` | Cursor gesture; uses `setSelection` when available, otherwise arrow key events |

Implementation: `ime/input/AndroidInputController.kt` (170 lines).
Test seam: `InMemory`/fake `InputController` implementations in unit tests.

### 2.2 `DispatcherProvider`

```kotlin
interface DispatcherProvider {
    val mainImmediate: CoroutineDispatcher
    val default: CoroutineDispatcher
    val io: CoroutineDispatcher
}
```

- `mainImmediate` — Fast Path + UI mutation.
- `default` — CPU-bound work (prediction, spell, tokenizing, bitmap decode).
- `io` — Room/DataStore/file/network.
- Prod implementation: `DefaultDispatcherProvider` in `:data` (`Dispatchers.Main.immediate` / `Default` / `IO`). Tests inject `UnconfinedTestDispatcher`.

### 2.3 Domain models referenced by APIs

`LanguageId`, `KeyboardState`, `EditorSnapshot`, `EditorActionType`, `KeyboardMode`, `PanelMode`, `LayoutFormFactor`, `SuggestionChip`, `ThemeConfig`, `KeyboardThemeTokens`, `TypingPreferences`, `AiPreferences`, `ClipboardPreferences`, `StylishFontStyle`, `ToolbarTool`, `VoiceLanguageCatalog` (see `LLD.md` §1.1 for fields).

**`EditorSnapshot` is the Android-free projection of `EditorInfo`** — no content, only flags:

```kotlin
data class EditorSnapshot(
    val packageName: String,
    val inputType: Int,
    val imeOptions: Int,
    val actionType: EditorActionType,
    val isMultiLine: Boolean,
    val supportsGifContent: Boolean
)
```

---

## 3. `:language` Contracts

```kotlin
interface LanguageEngine {
    val languageId: LanguageId
    fun getSupportedLanguages(): List<LanguagePackDescriptor>
    fun processCharacter(precedingChar: Char?, charSequence: CharSequence): LanguageInputResult
    fun processBackspace(currentComposing: String, precedingChar: Char?): LanguageInputResult
    suspend fun getSuggestions(prefix: String, maxResults: Int = 5): List<String>
    fun resetComposition()
}

interface TransliterationEngine {
    suspend fun transliterate(romanWord: String, maxCandidates: Int = 5): List<TransliterationCandidate>
}

interface UnicodeComposer {
    fun compose(preceding: Char?, incoming: CharSequence): String
    fun decomposeLastCodePoint(text: String): String
    fun normalizeNfc(text: String): String
    fun graphemeClusters(text: String): List<String>
}
```

| Type | Shape | Semantics |
|---|---|---|
| `LanguageInputResult` | `(commitText: String?, composingText: String?, isComposingActive: Boolean, handled: Boolean)` | `commitText` → `InputController.commitText`; `composingText` → `setComposingText`; `handled=false` → the service must not forward the raw char |
| `TransliterationCandidate` | `(text: String, score: Float)` | Higher score = better; deterministic ordering (exact 100−5·idx, prefix 70−3·lenDiff) |
| `LanguagePackDescriptor` | `(id, nativeName, englishName, isSupported)` | Registry returns only supported packs (`ENGLISH`, `HINDI`, `HINGLISH`) |

**Sync/async split is part of the API contract:** `processCharacter`/`processBackspace`/`resetComposition` are allocated to the Fast Path and must not block; `getSuggestions`/`transliterate` are Intelligence Path only.

Registry:

```kotlin
object LanguagePackRegistry {
    val descriptors: List<LanguagePackDescriptor>
    fun createEngine(id: LanguageId, autoConvertOnSpace: Boolean = false): LanguageEngine
}
```

---

## 4. `:intelligence` Contracts

### 4.1 Result envelope

```kotlin
sealed interface AiResult<out T> {
    data class Success<T>(val value: T) : AiResult<T>
    data class Unavailable(val reason: UnavailabilityReason) : AiResult<Nothing>
    data class Error(val message: String, val cause: Throwable? = null) : AiResult<Nothing>
}
```

`UnavailabilityReason` distinguishes **expected** absence (model not installed, language pack not downloaded, offline voice unavailable, privacy blocked) from genuine `Error`. UI must render `Unavailable` as an actionable prompt (e.g. "Open Model Manager"), never as a crash/toast.

### 4.2 Engines

| Interface | Methods | Notes |
|---|---|---|
| `PredictionEngine` | `suspend fun getCompletions(prefix, language, maxResults=5): List<SuggestionCandidate>`; `suspend fun predictNextWords(previousWord, previousPreviousWord, language, maxResults=3): List<String>`; `suspend fun predictGlideWords(path: List<PointF>, language, maxResults=3): List<String>` *(default: empty)*; `fun recordCommittedWord(word, language)` *(default: no-op)*; `fun clearLearnedHistory()`; `fun cancelPendingPrediction()` | `recordCommittedWord` is **sync** so it can be called from the Fast Path after a commit; learning is privacy-gated by the caller |
| `SpellChecker` | `suspend fun checkSpelling(word, language): String?`; `suspend fun getCorrections(word, language, maxResults=3): List<String>`; `suspend fun getExactTypo(word, language): String?` *(default null)* | Must not "correct" proper nouns, numbers, URLs, emails |
| `GrammarEngine` | `suspend fun analyze(text, language): AiResult<GrammarAnalysis>` | Suggestion-only |
| `SentenceCorrectionEngine` | `suspend fun correctSentence(text, language): AiResult<SentenceCorrection>` | Suggestion-only; never auto-rewrites |
| `SummarizationEngine` | `suspend fun summarize(text, maxSentences=3): AiResult<String>` | Requires verified LiteRT model |
| `TranslationEngine` | `suspend fun getSupportedLanguages(): AiResult<List<TranslationLanguageOption>>`; `suspend fun isPairDownloaded(source, target): Boolean`; `suspend fun downloadLanguage(tag): AiResult<Unit>`; `suspend fun deleteLanguage(tag): AiResult<Unit>`; `suspend fun translate(text, source, target): AiResult<String>` | `downloadLanguage` only from explicit user action |
| `VoiceRecognitionEngine` | `fun isOfflineVoiceAvailable(): Boolean`; `fun startListening(language): Flow<VoiceState>`; `fun startListening(language, localeTag: String?, convertToHinglish: Boolean): Flow<VoiceState>`; `fun stopListening()` | `Flow<VoiceState>` emits `Listening → Partial* → Final` or `Unavailable`/`Error`; each session runs an offline-first 4-stage fallback chain (on-device/system × selected locale → `en-US`) before failing |
| `ModelManager` | `fun observeModels(): Flow<List<ModelMetadataItem>>`; `suspend fun importLocalModel(...): AiResult<ModelMetadataItem>`; `suspend fun scheduleHttpsDownload(...): AiResult<Unit>`; `suspend fun verifyModel(id): AiResult<Unit>`; `suspend fun getOrLoadInterpreter(id): AiResult<Interpreter>`; `suspend fun unloadAllHeavyModels()`; `suspend fun deleteModel(id)`; `fun observeRuntimeState(id): StateFlow<ModelRuntimeState>` | SHA-256 mandatory for HTTPS; 256 MB RAM guard; 90 s idle unload |

`SuggestionCandidate(text: String, score: Float)` is the currency between engines and the UI; `KeyboardService` maps it to `SuggestionChip` by tagging its source (`isNextWordPrediction`, `isSpellingCorrection`, `isTransliteration`, `isPrimary`).

### 4.3 Threading & cancellation contract

- All `suspend` engine methods are **cancellation-cooperative**: long loops call `ensureActive()` (prediction buckets every 64 entries, trigram scans, delete-generation loops).
- Callers pass a `Job` they own and must cancel it on new input (`KeyboardService.requestSuggestionsAsync` captures the composing revision and discards stale results).
- No engine may hold a reference to an `Activity`, `View`, or `InputConnection`.

---

## 5. `:data` Repository APIs

### 5.1 Common pattern

Every repository is an `interface` (testable) plus:

1. an `InMemory*` implementation (defaults `StateFlow`s, no Android I/O) — used by `ImeDependencies.fallback()`, previews, and unit tests;
2. a `Room*`/`DataStore*` implementation with `ensureHydrated()` (Direct-Boot gate), `isUserUnlocked()` guards, `changesSignal`/`StateFlow` observability, and `withContext(dispatchers.io)` writes.

Locked-device convention: write methods return `Result.failure(IllegalStateException("Device locked"))`; reads serve the last hydrated snapshot (or defaults).

### 5.2 `SettingsRepository`

```kotlin
interface SettingsRepository {
    val settings: StateFlow<BasicKeyboardSettings>
    fun update(transform: (BasicKeyboardSettings) -> BasicKeyboardSettings)
}
```

- `update {}` is **synchronous and lock-free for callers** (CAS loop then async persist + `sanitize()`).
- `BasicKeyboardSettings` exposes grouped preferences plus convenience getters (`activeLanguage`, `keySizeScale`, `numpadHeightScale`, `hapticIntensity`, `soundVolume`, `longPressDelayMs` (default 250, clamped 150–700), `backspaceRepeatIntervalMs`, `showKeyPreviewPopup`, `voiceBarTextScale`, `activeThemeId`, `activeProfileId`, `rgbAnimationsEnabled`, …).
- `DataStoreSettingsRepository` adds `ensureHydrated()`, `suspend fun hydrate()`, and `isUserUnlocked()`.

### 5.3 Clipboard

```kotlin
interface ClipboardRepository {
    val changesSignal: Flow<Long>
    suspend fun loadPage(query: String, limit: Int, offset: Int): List<ClipboardItem>
    suspend fun saveEntry(content: String, contentType: String = "TEXT"): Boolean
    suspend fun canAcceptWithoutEvicting(content: String): Boolean
    suspend fun setPinned(id: Long, pinned: Boolean)
    suspend fun deleteEntry(id: Long)
    suspend fun clearUnpinned()
    suspend fun clearAll()
    suspend fun pruneBySettings()
}
```

**Behavioral contract**

| Call | Guarantee |
|---|---|
| `saveEntry` | Returns `false` for blank/oversized content or duplicate-hash refresh failure; content ≤ `maxEntryBytes` (UTF-8); hash = SHA-256 hex |
| `canAcceptWithoutEvicting` | `true` if content already exists **or** unpinned count < limit — i.e. saving will not silently evict a user's clip |
| `loadPage` | Pinned-first, then `updated_at DESC`, `LIMIT/OFFSET`; searches with `LIKE '%q%'` |
| `pruneBySettings` | Applies count limit then age cutoff to **unpinned only**; pinned entries are immutable to retention |
| `changesSignal` | Emits `MAX(updated_at)` (0 when empty) — a coalescable invalidation token, not the row list |

### 5.4 Themes

```kotlin
interface ThemeRepository {
    val themes: StateFlow<List<ThemeConfig>>
    val customFonts: StateFlow<List<ImportedFontItem>>
    fun getThemeOrDefault(themeId: String): ThemeConfig
    suspend fun createCustomPhotoTheme(name, sourceUri, baseThemeId?, colors…): Result<ThemeConfig>
    suspend fun saveCustomTheme(theme: ThemeConfig): Result<ThemeConfig>
    suspend fun importCustomFont(sourceUri: Uri): Result<String>     // returns relative path
    suspend fun deleteCustomFont(relativePath: String)
    suspend fun deleteCustomTheme(themeId: String)
    fun resolveBackgroundPath(relativePath: String?): String?
    fun resolveFontPath(relativePath: String?): String?
}
```

`getThemeOrDefault` is deliberately **non-suspending and never fails**: a missing/corrupt `activeThemeId` falls back to Midnight Dark so the IME can always render.

### 5.5 Profiles

```kotlin
interface ProfileRepository {
    val profiles: StateFlow<List<KeyboardProfile>>
    suspend fun switchProfile(profileId: Long): Result<KeyboardProfile>
    suspend fun createProfile(name: String, themeId: String?, language: LanguageId): Result<KeyboardProfile>
    suspend fun updateCurrentProfileFromSettings(): Result<Unit>
    suspend fun deleteProfile(profileId: Long)
}
```

- `switchProfile` atomically applies theme + language (ensuring it is enabled) + typing + form factor + gaming to `SettingsRepository`, then persists `activeProfileId`.
- `createProfile` rejects blank names and duplicate names (`ABORT` constraint), returning `Result.failure`.
- `deleteProfile` no-ops for the Default profile; deleting the active profile switches to Default first.

### 5.6 Productivity repositories

```kotlin
interface SnippetRepository      { val snippets: StateFlow<List<SnippetItem>>; suspend fun upsert(item): Result<Long>; suspend fun delete(id: Long) }
interface ShortcutRepository     { val shortcuts: StateFlow<List<CustomShortcutItem>>; fun findMatchingTrigger(triggerToken: String): CustomShortcutItem?; suspend fun upsert(item): Result<Long>; suspend fun delete(id: Long) }
interface QuickContactRepository { val contacts: StateFlow<List<QuickContactItem>>; suspend fun upsert(item): Result<Long>; suspend fun delete(id: Long) }
interface LocalGifRepository     { val gifs: StateFlow<List<LocalGifItem>>; suspend fun importGif(sourceUri: Uri, customName: String? = null): Result<LocalGifItem>; suspend fun deleteGif(id: Long); fun resolveGifFile(relativePath: String): File? }
interface EmojiUsageRepository   { fun observeRecentEmojis(limit: Int = 24): Flow<List<String>>; fun observeFrequentEmojis(limit: Int = 24): Flow<List<String>>; suspend fun recordUsage(emoji: String); suspend fun clearHistory() }
```

- `findMatchingTrigger` is the **only** repository call permitted on the Fast Path: it reads a `@Volatile` in-memory map, never SQLite, and is case-insensitive.
- `LocalGifRepository.resolveGifFile` returns a `File` **only** inside `filesDir/gifs/` (used to build the `FileProvider` URI).
- `emojiUsage.recordUsage` is fire-and-forget from the IME's service scope; ordering is made stable by a monotonic timestamp.

### 5.7 Models

```kotlin
interface ModelRepository {
    val models: StateFlow<List<ModelMetadataItem>>
    suspend fun refresh()
    suspend fun upsert(item: ModelMetadataItem)
    suspend fun delete(id: String)
    suspend fun getInstalledModelForType(type: ModelType): ModelMetadataItem?
}
```

Bundled lexicons (`lexicon_en_v1`, `lexicon_hi_v1`, `lexicon_hinglish_v1`) are seeded with `insertIgnore`, so a user-supplied newer row is never overwritten.

### 5.8 Retention

```kotlin
class DataRetentionManager(clipboardRepository, settingsRepository) {
    suspend fun enforceRetentionPolicies()      // IO only; called once after unlock
    suspend fun clearUnpinnedClipboardHistory()
    suspend fun wipeAllClipboardHistory()
}
```

---

## 6. `:privacy` Contracts

```kotlin
data class InputPrivacyPolicy(
    val isPasswordOrSensitive: Boolean,
    val noPersonalizedLearning: Boolean,
    val isIncognitoEnabled: Boolean,
    val isOfflineModeForced: Boolean = true
) {
    val allowSuggestions: Boolean
    val allowLearningAndHistory: Boolean
    val allowClipboardCapture: Boolean
    val allowHeavyAi: Boolean
}

interface PrivacyController {
    val policy: StateFlow<InputPrivacyPolicy>
    fun evaluateEditor(snapshot: EditorSnapshot)
    fun setIncognito(enabled: Boolean)
}
```

| Gate | Allows | Blocks |
|---|---|---|
| `allowSuggestions` | Prefix completions, next-word, spell `?` | Everything in password fields (including spelling suggestions, to avoid leaking content via chips) |
| `allowLearningAndHistory` | `recordCommittedWord`, clipboard save, emoji history, translation history | Incognito, `IME_FLAG_NO_PERSONALIZED_LEARNING`, password fields |
| `allowClipboardCapture` | `ClipboardMonitor` save | Password fields, incognito, locked device |
| `allowHeavyAi` | Summarize, translate, grammar/sentence, voice | Password fields, incognito |

`isOfflineModeForced` is always `true` — there is no cloud mode to switch to.

`SensitiveFieldDetector` (stateless object):

```kotlin
object SensitiveFieldDetector {
    fun isPasswordField(inputType: Int): Boolean
    fun isNoPersonalizedLearning(imeOptions: Int): Boolean
    fun toEditorSnapshot(info: EditorInfo): EditorSnapshot
}
```

---

## 7. `:ime` Interfaces

### 7.1 Dependency injection points

```kotlin
interface ImeDependenciesProvider { fun provideImeDependencies(): ImeDependencies }

data class ImeDependencies(
    val dispatchers: DispatcherProvider,
    val settingsRepository: SettingsRepository,
    val themeRepository: ThemeRepository = InMemoryThemeRepository(),
    val clipboardRepository: ClipboardRepository = InMemoryClipboardRepository(settingsRepository),
    val snippetRepository: SnippetRepository,
    val shortcutRepository: ShortcutRepository,
    val quickContactRepository: QuickContactRepository,
    val localGifRepository: LocalGifRepository,
    val emojiUsageRepository: EmojiUsageRepository,
    val predictionEngine: PredictionEngine = LocalPredictionEngine(),
    val spellChecker: SpellChecker = SymSpellChecker(),
    val grammarEngine: GrammarEngine = OfflineGrammarAndSentenceEngine(),
    val sentenceCorrectionEngine: SentenceCorrectionEngine = OfflineGrammarAndSentenceEngine(),
    val summarizationEngine: SummarizationEngine? = null,
    val translationEngine: TranslationEngine = MlKitTranslationEngine(),
    val voiceRecognitionEngine: VoiceRecognitionEngine? = null,
    val modelManager: ModelManager? = null,
    val privacyController: PrivacyController,
    val onUserUnlocked: () -> Unit = {},
    val languageEngines: Map<LanguageId, LanguageEngine> = LanguageId.entries.associateWith { LanguagePackRegistry.createEngine(it) }
) {
    companion object {
        fun fallback(dispatchers: DispatcherProvider, settingsRepository: SettingsRepository, privacyController: PrivacyController): ImeDependencies
    }
}
```

Nullable engines (`summarizationEngine`, `voiceRecognitionEngine`, `modelManager`) are the AI degradation seam: the UI hides or disables the entry point when `null`.

### 7.2 `TouchCallbacks` — view → service

`TouchHandler(callbacks: TouchCallbacks, ...)` with 13 members (4 having default no-op implementations):

| Method | When |
|---|---|
| `onKeyDownVisual(spec: KeySpec)` | Pointer down on a key (visual press, no commit) |
| `onKeyCommit(spec: KeySpec, viaRollover: Boolean)` | Key released (or rolled-over) — the single commit entry point |
| `onKeyLongPress(spec: KeySpec)` | Long-press timer fired (alternates popup) |
| `onAlternateDrag(alternateIndex: Int)` / `onAlternateCommit(alternate: String)` | Drag over alternates / release on one |
| `onPopupDismiss()` | Popup should close |
| `onBackspaceRepeat()` | Backspace repeat tick |
| `onCursorGestureStateChanged(active: Boolean)` / `onCursorStep(deltaSteps: Int)` | Spacebar cursor gesture |
| `onPressedKeysChanged(pressedIds: Set<Int>)` | Multi-touch visual state |
| `onSwipeHorizontalToNumbers()` | Swipe-right threshold crossed |
| `onSwipeGlideStart/Move/End(points)` | Glide typing path |

All callbacks are main-thread and synchronous; any async work is the service's responsibility.

### 7.3 `ProductivityPanelHost.Callbacks` — panel → service (30+ members)

Grouped by concern:

| Group | Methods |
|---|---|
| Panels | `onSwitchPanel(mode: PanelMode)`, `onClosePanel()`, `onToggleInlineSearch()`, `onClearInlineSearch()` |
| Text insertion | `onInsertText(text: String)`, `onInsertEmoji(emoji: String)`, `onBackspaceKey()` |
| Emoji | `onEmojiSkinToneChanged(tone)`, `onClearEmojiHistory()` |
| Clipboard | `onPasteClipboard(item)`, `onPinClipboard(id, pinned)`, `onDeleteClipboard(id)`, `onClearUnpinnedClipboard()`, `onClearAllClipboard()`, `onLoadMoreClipboard()` |
| GIF | `onSendGif(item: LocalGifItem)` |
| AI | `onRunAiGrammar()`, `onRunAiSentenceCorrection()`, `onRunAiSummarize()`, `onRunAiTranslate()`, `onSwapTranslationLanguages()`, `onAcceptAiSuggestion(text)`, `onDiscardAiSuggestion()`, `onOpenModelManager()` |
| Voice | `onTriggerVoice()` |
| Modes | `onSetFormFactor(f)`, `onToggleNumberPad()`, `onToggleGamingMode()`, `onToggleCursorGesture()`, `onToggleIncognitoMode()` |
| Handwriting | `onHandwritingStrokesChanged(strokes)`, `onCommitHandwritingCandidate(text)` |
| Navigation | `onOpenSettings(tab: String?)` |

### 7.4 `KeyboardService` Android callbacks (framework contract)

| Override | Responsibility |
|---|---|
| `onCreateInputView()` | Build the view tree once; start collectors; pre-warm caches |
| `onStartInput(attribute, restarting)` / `onStartInputView(info, restarting)` | Evaluate privacy policy, apply editor action/GIF support, reset session, show first-run prompt once |
| `onUpdateSelection(...)` | Track cursor for suggestions/cursor gesture |
| `onFinishInputView(finishingInput)` | Cancel jobs, unload heavy models, close panels, reset state |
| `onEvaluateFullscreenMode()` | `false` in floating form factor |
| `onComputeInsets(outInsets)` | Declare keyboard touchable region |
| `onConfigurationChanged` / `onTrimMemory` / `onDestroy` | Re-layout / release bitmaps & models / cancel scope, stop clipboard monitor |

### 7.5 Intent contracts

| Extra | Constant | Consumer | Values |
|---|---|---|---|
| `extra_start_tab` | `KeyboardService.EXTRA_START_TAB` (also read by `SettingsActivity`) | `SettingsActivity` | `themes`, `toolbar`, `productivity`, `ai`, `privacy`, `modes`, `settings` (unknown → Home) |

Launch contract: `Intent(context, SettingsActivity::class.java).putExtra(EXTRA_START_TAB, "themes")` — `singleTop`, so `onNewIntent` re-routes an already-running instance instead of stacking activities.

### 7.6 `FileProvider` contract

| Property | Value |
|---|---|
| Authority | `${applicationId}.fileprovider` (`com.mykeyboard.app.fileprovider`) |
| Paths | `file_paths.xml` → `<files-path name="gifs" path="gifs/" />` |
| Exposed content | Imported GIFs only (read-only), as a one-shot `content://` URI passed to `InputConnectionCompat.commitContent` |
| Not exposed | Databases, DataStore, theme backgrounds/fonts, models |

---

## 8. `:ui` Contracts

```kotlin
interface SettingsDependenciesProvider { fun provideSettingsDependencies(): SettingsDependencies }

data class SettingsDependencies(
    val dispatchers: DispatcherProvider,
    val settingsRepository: SettingsRepository,
    val themeRepository: ThemeRepository,
    val profileRepository: ProfileRepository,
    val clipboardRepository: ClipboardRepository,
    val snippetRepository: SnippetRepository,
    val shortcutRepository: ShortcutRepository,
    val quickContactRepository: QuickContactRepository,
    val localGifRepository: LocalGifRepository,
    val emojiUsageRepository: EmojiUsageRepository,
    val modelRepository: ModelRepository,
    val modelManager: ModelManager?,
    val translationEngine: TranslationEngine,
    val privacyController: PrivacyController,
    val dataRetentionManager: DataRetentionManager
)
```

- `SettingsActivity.fallbackDependencies()` returns all-`InMemory` deps so `@Preview` and tooling never touch Room.
- Navigation contract: `AppDestination` (`HOME`, `APPEARANCE`, `TOOLS`, `AI`, `SETTINGS`) + section requests (`RouteRequest` → `ResolvedRoute`), driven by a `MutableStateFlow` so the IME can deep-link into any section.
- UI never mutates repositories directly outside `suspend` calls launched in `rememberCoroutineScope()`.

---

## 9. Error-Handling & Compatibility Matrix

| Situation | API behavior | User-visible behavior |
|---|---|---|
| Device locked (Direct Boot) | Repos serve defaults; writes return `Result.failure("Device locked")` | Keyboard fully types; clipboard/settings persistence deferred; incognito forced |
| Editor is a password field | `InputPrivacyPolicy` blocks suggestions/learning/clipboard/AI | No chips, no history, no AI buttons |
| `InputConnection` returns null | `InputController` returns `false` | Key press silently no-ops (never crashes the IME) |
| Model/pack missing | `AiResult.Unavailable(MODEL_NOT_INSTALLED)` | "Open Model Manager" / "Download pack" call to action |
| Download SHA-256 mismatch | `AiResult.Error`; model not activated | Error message in Model Manager; partial file discarded |
| Room migration missing | App crash on upgrade (intentional) | Prevented by migration tests + exported schemas |
| SAF picker cancelled | `Result.failure(IllegalArgumentException)` from import | No state change |
| Voice permission denied | `Flow` emits `Unavailable` and `PermissionProxyActivity` was already shown | Non-blocking; typing continues |

**Version compatibility:** interfaces are internal to the app (no AIDL/exported services beyond the IME binding). The `FileProvider` authority and `KeyboardService` component name are the only externally observable contracts, and they are stable for the `1.0.x` line.
