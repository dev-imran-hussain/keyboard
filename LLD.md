# Mykeyboard — Low-Level Design (LLD)

> **Scope:** class-level responsibilities, state machines, and pipelines for every production Kotlin file.
> **Source of truth:** the `*.kt` sources (29,607 lines total). All pre-existing `*.md` files were ignored.
> **Conventions:** `Fast Path` = synchronous main-thread commit/render; `Intelligence Path` = cancellable async work. All line counts are from the current checkout.

---

## 1. `:core` — Domain Core (pure JVM)

### 1.1 `core/model/KeyboardModels.kt` (724 lines) — the domain vocabulary

| Type | Kind | Key facts |
|---|---|---|
| `LanguageId` | enum | `ENGLISH("en","EN")`, `HINDI("hi","HI")`, `HINGLISH("hi-Latn","HI-EN")`. Comment: new packs require layout + composer + tests |
| `ShiftState` | enum | `LOWERCASE`, `SHIFTED_ONCE`, `CAPS_LOCK` |
| `KeyboardMode` | enum | `ALPHA`, `SYMBOLS_PAGE_1`, `SYMBOLS_PAGE_2`, `NUMBER_PAD` |
| `PanelMode` | enum | 9 values: `NONE`, `EMOJI`, `KAOMOJI_SYMBOLS`, `CLIPBOARD`, `SNIPPETS`, `GIF`, `AI_ASSISTANT`, `MODES`, `HANDWRITING` |
| `StylishFontStyle` | enum | 12 values with `id` + `displayLabel` (Default, Bold, Italic, Bold-Italic, Gothic, Bold-Gothic, Script, Typewriter, Double-Struck, Small-Caps, Circled, Fullwidth) |
| `ToolbarTool` | enum | 14 tools (`id`, `iconLabel`, `shortTitle`); `DEFAULT_BAR` = Fonts, Emoji, GIFs, Clipboard, Draw, Translate, Settings |
| `LayoutFormFactor` | enum | `DOCKED`, `ONE_HANDED_LEFT`, `ONE_HANDED_RIGHT`, `FLOATING`, `SPLIT` |
| `EditorActionType` | enum | `ENTER`, `DONE`, `GO`, `NEXT`, `PREVIOUS`, `SEARCH`, `SEND` |
| `EditorSnapshot` | data class | `packageName`, `inputType`, `imeOptions`, `actionType`, `isMultiLine`, `supportsGifContent` — Android-free view of `EditorInfo` |
| `KeyType` / `KeyCode` / `KeySpec` | enum/object/data | `KeyType` (7); `KeyCode` constants (`SHIFT=-1`, `BACKSPACE=-2`, `SPACE=32`, `ENTER=10`, `MODE_SYMBOLS=-3`, `MODE_ALPHA=-4`, `MODE_SYMBOLS_ALT=-5`, `LANGUAGE_SWITCH=-6`); `KeySpec(id, code, primaryLabel, shiftedLabel, hintLabel, type, weight, isFunctional, alternates, shiftedAlternates)` |
| `ThemeType` / `KeyStyle` / `FontOption` | enum | 6 theme types; `ROUNDED(8dp)` / `SQUARE(1.5dp)`; 5 font options incl. `CUSTOM` |
| `ThemeConfig` | data class | Persisted theme (11 color fields + `transparency`, `showKeyBorders`, `isRgbAnimated`, `isBuiltIn`). `toTokens()` clamps transparency to 0–0.88, scales key alpha with floor 28/255 |
| `KeyboardThemeTokens` | data class | Runtime theme; `DefaultDark` = Midnight Dark (`0xFF0E1116` bg, `0xFF252A34` keys, accent `0xFF0E7470`) |
| `BuiltInThemes` | object | 7 themes: Dark, Light, BlushMauve, OceanGradient (0.22 transparency), SunsetGradient (0.22), NeonCyber (Square), RgbGaming (Square, animated); `all` list |
| `KeyboardProfile` | data class | `id`, `name`, `themeId`, `language`, `typing`, `formFactor`, `gamingModeEnabled`, `isDefault`, timestamps |
| `LanguagePreferences` | data class | `activeLanguage=ENGLISH`, `enabledLanguages=[EN,HI,HINGLISH]`, `hinglishAutoConvertOnSpace=false` |
| `SuggestionChip` | data class | `text`, `sourceComposing`, flags: `isTransliteration`, `isPrimary`, `isShortcutExpansion`, `isSpellingCorrection`, `isNextWordPrediction` |
| `SuggestionLanguageMode` | enum | `AUTO_KEYBOARD` + custom modes (see `AiPreferences`) |
| `VoiceLanguageCatalog` | object | `CODE_AUTO="auto"`, `CODE_HINGLISH="hinglish"`; `defaultOptions` (Auto + EN/HI/Hinglish + regional/global); `additionalPresets` (18: Marathi, Urdu, Bengali, Tamil, Telugu, Gujarati, Punjabi, Kannada, Malayalam, Odia, Assamese, Nepali, Arabic, Spanish, French, German, Japanese, Korean); `parseAddedEntry` / `formatAddedEntry` (`"label|code"`) / `resolveSelection` (Auto → keyboard language; Hinglish → `hi-IN` + romanize) |
| `AiPreferences` | data class | 8 toggles (all default true) + `translationSourceCode="en"`, `translationTargetCode="hi"`, `suggestionLanguageMode=AUTO_KEYBOARD`, `customSuggestionLanguages=[EN,HINGLISH]`, `voiceLanguageCode="auto"`, `addedVoiceLanguages=[]` |
| `ModelType` / `ModelMetadataItem` | enum/data | 6 types (Prediction, Grammar, SentenceCorrection, Summarization, Translation, Speech) |
| `DateFormatPreset` | enum | 6 patterns: ISO `yyyy-MM-dd`, DMY `dd/MM/yyyy`, Medium `dd MMM yyyy`, 24h `HH:mm`, 12h `hh:mm a`, DateTime |
| `ClipboardPreferences` / `ClipboardItem` | data | `enabled=true`, `maxUnpinnedEntries=50`, `maxEntryBytes=65536`, `retentionDays=30` |
| `SnippetItem` / `CustomShortcutItem` / `QuickContactItem` / `LocalGifItem` | data | Productivity items (see `DATABASE_SCHEMA.md`) |
| `TypingPreferences` | data | `keySizeScale=1.10`, `keyboardHeightScale=0.90`, `numpadHeightScale=1.00` (NUMBER_PAD only), `keyGapScale=1.00`, `keyPopupSizeScale=1.00`, `keyboardBottomPaddingDp=5`, `featureHubHeightScale=1.00`, `featureHubBottomPaddingDp=5`, `hapticEnabled=true`, `hapticIntensity=0.6`, `soundEnabled=false`, `soundVolume=0.5`, `longPressDelayMs=250`, `backspaceRepeatIntervalMs=55`, `showKeyPreviewPopup=true`, `voiceBarColor=0xFF1B4D45`, `voiceBarGradient=false`, `voiceBarTextScale=1.0`, `swipeTypingEnabled=true`, `swipeRightForNumbers=true` (forced) |
| `EmojiSkinTone` | enum | 6 tones with Fitzpatrick modifiers (`\uD83C\uDFFB`–`\uD83C\uDFFF`) + swatch colors; used by the emoji variation popup (the Appearance settings picker was removed) |
| `ToolbarPreferences` | data | `topBarTools=DEFAULT_BAR`, `showEmojiStrip=true`, `secondBarEmojiFrequent=false` (Page 1 = Recent | Most Used), `activeFontStyle=STANDARD`, `defaultEmojiSkinTone=DEFAULT`, `emojiSizeScale=1.00`, `toolbarSizeScale=0.95`, `toolbarItemScale=1.30`, `suggestionSizeScale=1.20`, `toolbarGradientEnabled=true`, gradient colors nullable, `toolbarBackgroundOpacity=1.0`, `secondBar*Scale=1.0`, `shortcutHighlightColor=0xFFFFB300` |
| `AppearancePreferences` | data | `activeThemeId=built_in_dark`, `activeProfileId=1`, `rgbAnimationsEnabled=true`, font overrides nullable |
| `AdvancedModePreferences` | data | `formFactor=DOCKED`, `oneHandedWidthFraction=0.80`, `splitGapDp=64`, `cursorGestureEnabled=true`, `cursorGestureSensitivity=1.0`, `gamingModeEnabled=false`, `gamingDisableSound=true`, `gamingDisableHaptics=false`, `gamingDisableAnimations=true` |
| `KeyboardState` | data | 14 fields (language, shift, mode, panel, form factor, font, gaming, cursor gesture, editor action, password, incognito, GIF support, visibility, composing word); `isUppercaseActive` derived |

### 1.2 `core/state/KeyboardStateMachine.kt` (190 lines)

- Holds `MutableStateFlow<KeyboardState>` + `AtomicLong` composing revision (used to discard stale async suggestion results).
- **Session:** `onStartSession(editorAction, isPasswordField, isIncognito, supportsGifContent)` resets to ALPHA/NONE/LOWERCASE, clears composing, sets visible; `onFinishSession()` hides, clears panel/cursor/composing, preserves CAPS_LOCK.
- **Shift:** `onShiftTap(nowMs, doubleTapWindowMs=350)` — LOWERCASE→SHIFTED_ONCE; SHIFTED_ONCE→CAPS_LOCK if within window else LOWERCASE; CAPS_LOCK→LOWERCASE. `onShiftLongPress()` toggles CAPS_LOCK. `onCharacterCommitted(isLetter)` bumps revision and resets SHIFTED_ONCE→LOWERCASE only for letters.
- **Modes:** `setKeyboardMode` (also clears panel), `setPanelMode`, `toggleNumberPad`, `toggleSymbolsMode` (ALPHA↔SYMBOLS_PAGE_1; from symbols/numpad→ALPHA), `toggleSymbolsAltPage` (PAGE_1↔PAGE_2).
- **Context:** `setLanguage` (resets mode/shift/composing, bumps revision), `setIncognito`, `setFormFactor`, `setGamingMode`, `setCursorGestureActive`, `setStylishFont`, `updateComposingWord`, `onBackspace` (revision bump only).

### 1.3 `core/text/UnicodeFontStyler.kt` (121 lines)

- `object UnicodeFontStyler`: `transformKeyLabel` (single-char only), `transformText`, `transformChar`. Maps Latin ASCII → Mathematical Alphanumeric blocks (Bold `U+1D400`, Italic `U+1D434` with `h→U+210E`, Bold-Italic `U+1D468`, Gothic `U+1D504`, Bold-Gothic `U+1D56C`, Script `U+1D49C`, Typewriter `U+1D670`, Double-Struck `U+1D538`) with Letterlike Symbols exceptions (Script B/E/F/H/I/L/M/R, Gothic C/H/I/R/Z, Double-Struck C/H/N/P/Q/R/Z). Small-Caps uses a 26-char phonetic map (`x` has no small-cap, preserved). Digits mapped only for Bold/Typewriter/Double-Struck. Non-ASCII (incl. Devanagari) passes through untouched.

### 1.4 `core/input/InputContracts.kt` (22 lines) + `core/coroutines/DispatcherProvider.kt` (13 lines)

- `InputController` (10 methods) + `CursorController.moveHorizontal` — Android-free seam for `InputConnection`.
- `DispatcherProvider` (`mainImmediate`, `default`, `io`) — keeps `:core` JVM-testable.

---

## 2. `:language` — Language Engines (pure JVM)

### 2.1 `language/LanguageEngine.kt` (60 lines)

- `LanguagePackDescriptor(id, nativeName, englishName, isSupported)`, `LanguageInputResult(commitText, composingText, isComposingActive, handled)`, `TransliterationCandidate(text, score)`.
- `LanguageEngine` contract: `languageId`, `getSupportedLanguages()`, synchronous `processCharacter` / `processBackspace`, async `getSuggestions`, `resetComposition`. Fast-Path methods must be sync + allocation-light.
- `TransliterationEngine.transliterate(romanWord, maxCandidates)` (suspend); `UnicodeComposer.compose / decomposeLastCodePoint / normalizeNfc / graphemeClusters`.

### 2.2 `language/LanguageEngines.kt` (198 lines)

- `EnglishBasicEngine`: commits `charSequence` directly, no composing; backspace/suggestions delegate to Fast Path.
- `HindiEngine`: delegates to `DevanagariUnicodeComposer.compose(precedingChar, charSequence)`; backspace is codepoint-safe at `InputConnection` level (matra/virama removable without losing base consonant).
- `HinglishEngine(autoConvertOnSpace)`: ASCII letters accumulate into `composingText` (active composing); non-letters flush `composing + incoming` as commit. `getSuggestions` returns raw chip + Devanagari chips (order depends on `autoConvertOnSpace`; primary flag follows the same rule).
- `LanguagePackRegistry`: 3 descriptors (English / हिन्दी / Hinglish, all supported); `createEngine(id, autoConvertOnSpace)`.

### 2.3 `language/TransliterationEngine.kt` (223 lines) — `OfflineTransliterationEngine`

Three-stage scoring into a `LinkedHashMap<String, Float>` (dedup, best score wins):

1. **Exact lexicon** (`HinglishLexicon.entries[cleaned]`): score `100 − 5·idx`.
2. **Prefix lexicon** (input ≥3 chars, `sortedKeys` scan): score `70 − 3·(keyLen − inputLen)`.
3. **Phonetic beam search** (`runPhoneticBeamSearch`): `PhoneticRule(roman, outputs)` + `VowelRule` + independent vowels/matras; `BeamState(text, afterConsonant, score)`; handles OOV, names, slang. Input normalized: trim, lowercase, `[a-z]` only.

### 2.4 `language/UnicodeComposer.kt` (82 lines) — `DevanagariUnicodeComposer`

- `compose(preceding, incoming)`: attaches dependent matras to consonants; orphan matra at word start/after space → independent vowel; virama conjuncts; `normalizeNfc` (nukta → canonical NFC via `java.text.Normalizer`).
- `decomposeLastCodePoint`, `graphemeClusters` (splits conjuncts correctly), `isDevanagari`, `canAttachMatraTo`.

### 2.5 `language/HandwritingRecognizer.kt` (302 lines)

- `StrokePoint(x, y)`, `GlyphTemplate(label, strokesHint, closedLoopBias, topBarBias, points)`.
- `recognizeCandidates(strokes, language, maxResults)`: segments horizontal clusters (`segmentHorizontalClusters`), scores single glyphs (`scoreSingleGlyph`) via `cloudDistance` (forward vs reverse, reverse penalized ×1.12), normalizes + resamples to `RESAMPLE_N` points (`normalizeAndResample`), applies closed-loop/top-bar biases (Hindi top-bar bias +0.14 when stroke lacks top bar).
- Templates: 29 English (a–z minus q, plus 2/3/5/7/8) + 21 Hindi (अ आ इ उ क ख ग च ज त न प ब म य र ल व स ह + "नही" word template), each hand-authored as normalized coordinate lists.

### 2.6 `language/HinglishLexicon.kt` (381 lines) + `LanguageDetector.kt` (35 lines)

- `HinglishLexicon`: compact frequency-ordered map of conversational/greeting/pronoun/verb/daily-use words → Devanagari variants; `sortedKeys` for prefix scans.
- `LanguageDetector.detectAdvisoryLanguage`: script + Hinglish-intent detection used **only** to rank bilingual suggestions; never switches layout.

---

## 3. `:privacy` — Privacy Gate

### 3.1 `privacy/SensitiveFieldDetector.kt` (64 lines)

- `isPasswordField(inputType)`: `TYPE_CLASS_TEXT` + password/web-password/visible-password variations; `TYPE_CLASS_NUMBER` + number-password variation.
- `isNoPersonalizedLearning(imeOptions)`: `IME_FLAG_NO_PERSONALIZED_LEARNING` bit.
- `toEditorSnapshot(info)`: maps `IME_MASK_ACTION` → `EditorActionType` (NO_ENTER_ACTION → ENTER), detects multiline, detects GIF support via `EditorInfoCompat.getContentMimeTypes` (`image/gif` / `image/*` / `*/*`). **Never retains or logs input content.**

### 3.2 `privacy/PrivacyController.kt` (53 lines)

- `InputPrivacyPolicy(isPasswordOrSensitive, noPersonalizedLearning, isIncognitoEnabled, isOfflineModeForced=true)` with derived gates:
  - `allowSuggestions = !isPasswordOrSensitive`
  - `allowLearningAndHistory = !password && !noLearning && !incognito`
  - `allowClipboardCapture = !password && !incognito`
  - `allowHeavyAi = !password && !incognito`
- `DefaultPrivacyController`: `StateFlow<InputPrivacyPolicy>`, `evaluateEditor(snapshot)` (stores last editor, recomputes), `setIncognito(enabled)` (recomputes against last editor). Pure logic, no Android deps beyond `:core`.

---

## 4. `:data` — Persistence

### 4.1 `data/database/AppDatabase.kt` (171 lines)

- `@Database` v3, 9 entities, `exportSchema=true`, DB name `mykeyboard_v1.db`, WAL journal mode.
- `MIGRATION_1_2`: creates 6 productivity tables + 5 indices (see `DATABASE_SCHEMA.md`). `MIGRATION_2_3`: creates `model_metadata`. `create(context)` wires both migrations.

### 4.2 Entities & DAOs (see `DATABASE_SCHEMA.md` for full DDL)

- `ThemeAndProfileEntities.kt` (110 lines): `ThemeEntity`, `KeyboardProfileEntity` (FK → themes `SET_NULL`, unique `name`), `ThemeDao` (observeAll ordered built-in-first, `deleteCustom` guards `is_built_in=0`), `ProfileDao` (`deleteNonDefault` guards `is_default=0`).
- `ProductivityEntities.kt` (251 lines): 6 entities + 6 DAOs. Notable queries: clipboard paged search (`LIKE` + pinned-first + LIMIT/OFFSET), `pruneExcessUnpinned` (NOT IN subquery), `pruneExpiredUnpinned` (cutoff), emoji recent/frequent (limit 24).
- `ModelMetadataEntity.kt` (49 lines): `ModelMetadataEntity` + `ModelMetadataDao` (`insertIgnore`, `upsert`, `deleteById`).

### 4.3 `data/preferences/SettingsRepository.kt` (540 lines)

- `BasicKeyboardSettings`: 11 groups (language, typing, appearance, clipboard, AI, advanced, toolbar, date/time presets, incognito, customize-prompt flag) with convenience getters.
- `SettingsRepository` interface: `settings: StateFlow` + `update(transform)`.
- `InMemorySettingsRepository`: `MutableStateFlow` + `sanitize()` on every update (test fake).
- `DataStoreSettingsRepository`: `preferencesDataStore("mykeyboard_settings")`; `ensureHydrated()` (double-checked locking + `isUserUnlocked` gate, IOException → `emptyPreferences`); `update()` via CAS loop (`updateAndGetValidated`) then async `edit {}` writing ~60 keys; `isUserUnlocked()` via `UserManager`.
- `sanitize()` (file-private): enforces every bound in `PRD.md` (e.g. keySize 0.85–1.50, keyboard/numpad/hub height 0.50–1.45, long-press 150–700 ms, clipboard 10–200 / 8 KB–256 KB / 0–365 days, one-hand width 0.72–0.90, split gap 36–140 dp), forces `swipeRightForNumbers=true`, guarantees non-empty enabled languages/tools, valid active language/theme, trimmed voice languages.

### 4.4 Repositories (all follow the same pattern)

Pattern: `interface` + `InMemory*` fake + `Room*` implementation with `MutableStateFlow` cache, `ensureHydrated()` (Direct-Boot gate), IO-dispatcher writes, `isUserUnlocked()` guard returning `Result.failure(IllegalStateException("Device locked"))` when locked.

| Repository | File | Highlights |
|---|---|---|
| `ClipboardRepository` | `clipboard/ClipboardRepository.kt` (269) | `changesSignal: Flow<Long>` (latest `updated_at`); `loadPage(query, limit, offset)`; `saveEntry` (SHA-256 `content_hash` dedup, refresh-on-duplicate); `canAcceptWithoutEvicting` (duplicate OR unpinned < limit); `setPinned/delete/clearUnpinned/clearAll/pruneBySettings` (count + expiry) |
| `ThemeRepository` | `themes/ThemeRepository.kt` (282) | `getThemeOrDefault` (fallback to Midnight Dark); `createCustomPhotoTheme` / `saveCustomTheme` / `importCustomFont` / `deleteCustomFont` / `deleteCustomTheme` (built-ins protected); `resolveBackgroundPath` / `resolveFontPath`; seeds built-ins via `insertAllIgnore` |
| `ThemeAssetStorage` | `themes/ThemeAssetStorage.kt` (276) | `importBackgroundFromUri` (inSampleSize downscale to 1080×720, light/dark estimation via 12×8 luminance sampling, threshold 0.55); `importFontFromUri` (8 MB cap, SFNT/OTTO/ttcf/true header check); `listCustomFonts`; `resolveAssetFile` / `deleteAsset` via `resolveContainedFile` (canonical-path containment) |
| `ProfileRepository` | `profiles/ProfileRepository.kt` (249) | Default profile id 1; `switchProfile` (applies theme/language/typing/formFactor/gaming to settings, ensures language enabled); `createProfile` (non-empty name, ABORT on duplicate name); `updateCurrentProfileFromSettings` (writes settings back); `deleteProfile` (default protected, active→default fallback); `settings_json` via `JSONObject` (11 typing fields + formFactor + gaming) |
| `ProductivityRepositories` | `productivity/ProductivityRepositories.kt` (466) | `SnippetRepository`, `ShortcutRepository` (single-word lowercase trigger validation, `findMatchingTrigger` case-insensitive, `@Volatile shortcutLookup` map for Fast-Path hits), `QuickContactRepository`, `LocalGifRepository` (`importGif` via SAF `OpenableColumns`, `files/gifs/`, `resolveGifFile`), `EmojiUsageRepository` (recent/frequent, monotonic `lastRecordedTs+1`); `RoomProductivityBundle` bundles all five Room impls |
| `ModelRepository` | `models/ModelRepository.kt` (147) | `BundledLexiconMetadata.defaults` (3 lexicons, `bundled://` paths, `bundled-in-apk` checksum); `RoomModelRepository` seeds via `insertIgnore` |
| `DataRetentionManager` | `privacy/DataRetentionManager.kt` (26) | `enforceRetentionPolicies()` (prune by settings), `clearUnpinnedClipboardHistory()`, `wipeAllClipboardHistory()` — IO only |

### 4.5 Emoji system

- `productivity/EmojiAndSymbolCatalogs.kt` (304 lines): `EmojiCategory` (9), `EmojiEntry` (`resolveForSkinTone`, `allPopupVariations`), `EmojiCatalog` (in-memory inverted token index, `ensureLoaded` on IO, `byCategory`, `findByGlyph`, trilingual `search`), `KaomojiAndSymbolsCatalog` (`SymbolGroup`).
- `productivity/UnicodeEmojiJsonParser.kt` (215 lines): zero-dependency streaming parser (`CursorReader`, `skipWs/consume/expect/readInt/readStringArray/readString/skipValue`) so the same code runs on Android and pure-JVM tests without `org.json` stubs.
- `productivity/AnimatedGifView.kt` (165 lines): `ImageDecoder` + `AnimatedImageDrawable` (API 28+), `Movie` fallback (API 26–27), bounded downsampling, scope lifecycle (`onAttached/Detached`, `stopAnimation`).
- Asset: `unicode_emoji_db.json` — Unicode 16.0, 9 categories, 1,906 emojis; fields `g` (glyph), `cp`, `n` (name), `c` (category idx), `sc` (subcategory), `v` (version), `kw` (EN+HI+Hinglish keywords).

---

## 5. `:intelligence` — Offline Intelligence

### 5.1 `intelligence/IntelligenceContracts.kt` (196 lines)

- `UnavailabilityReason` (incl. `MODEL_NOT_INSTALLED`), `AiResult<T>` sealed (`Success`, `Unavailable`, `Error`), `SuggestionCandidate(text, score)`, `GrammarIssue`, `GrammarAnalysis`, `SentenceCorrection`, `TranslationLanguageOption`, `VoiceState` sealed (`Idle`, `Listening`, `Partial`, `Final`, `Unavailable`, `Error`), `ModelRuntimeState` (incl. `READY_UNLOADED`, `LOADING`, `LOADED`, `VERIFYING`, `FAILED`, `NOT_INSTALLED`, `INCOMPATIBLE_LOW_RAM`).
- Interfaces: `PredictionEngine` (5 methods incl. default `predictGlideWords`, no-op `recordCommittedWord`/`clearLearnedHistory`/`cancelPendingPrediction`), `SpellChecker` (default `getExactTypo=null`), `GrammarEngine`, `SentenceCorrectionEngine`, `SummarizationEngine`, `TranslationEngine`, `VoiceRecognitionEngine` (overloaded `startListening` with locale + romanize flag), `ModelManager`.

### 5.2 `intelligence/LocalPredictionEngine.kt` (482 lines)

- `ConcurrentHashMap` learned frequencies + bigrams per `LanguageId`; lazy first-letter buckets (`englishBuckets` = EN+Hinglish, `hindiBuckets` = Devanagari-only, `hinglishBuckets` = Hinglish+EN); lazy glide vocabs.
- `predictNextWords`: personal bigram → trigram (2-word key) → bigram → **personal frequent words** (`learnedWordFreq`, sorted by frequency) → starters → frequent fallback; scores `110 − 10·idx`; `ensureActive()` cancellation.
- `getCompletions`: personal prefix hits (score `120 + min(freq,30)`) → bucket scan (score `95 − 5·idx`, `ensureActive()` every 64 entries) → **exact-match promotion** (typed word moved to the front with `+200` score, never ahead of personal hits) → case formatting (ALL-CAPS/Title). Hindi returns candidates verbatim.
- `predictGlideWords`: downsamples path (`downsamplePath`), subsequence check (`isCharSubsequence`), geometric scoring against key centers; `recordCommittedWord` updates learned maps with `pruneSmallestEntry` bounding; `normalizeToken` trims punctuation.

### 5.3 `intelligence/SymSpellChecker.kt` (240 lines)

- Symmetric-Delete index over `PredictionLexicons` + consonant skeletons (`consonantSkeleton`); `checkSpelling` (skip proper nouns/numbers/URLs via `shouldSkipWord`); `getCorrections` (short-word deletes + long-word rolling 1D Damerau-Levenshtein, `computeProximityBias` for QWERTY-adjacent keys); `getExactTypo`; `matchCase` preserves capitalization.

### 5.4 `intelligence/OfflineGrammarAndSentenceEngine.kt` (314 lines)

- Deterministic rules: pronoun/contraction/duplicate-word/`a` vs `an`, subject-verb mismatches; sentence polish (capitalization, terminal punctuation, shorthand). `preserveLeadingCase`; respects `enabled` + `privacyAllowed`; empty text → `Unavailable`/empty. Implements both `GrammarEngine` and `SentenceCorrectionEngine`.

### 5.5 `intelligence/LiteRtModelManager.kt` (300 lines) + `LiteRtSummarizationEngine.kt` (130 lines) + `ModelDownloadWorker.kt` (128 lines)

- `LiteRtModelManager`: `observeModels`, `importLocalModel` (stream copy to `models/<id>.tflite`, SHA-256 verify, `local-1.0` version), `scheduleHttpsDownload` (HTTPS-only + 64-char SHA-256 required, `WorkManager` unique work `model_dl_<id>`, `KEEP` policy, `CONNECTED` constraint), `verifyModel` (file exists + hash match; `bundled://` auto-true), `getOrLoadInterpreter` (Mutex, RAM guard, `Interpreter.Options` 2 threads, `LOADING→LOADED`), `getInstalledModelForType`, `unloadModel`/`unloadAllHeavyModels` (close + `READY_UNLOADED`), `deleteModel`, `resetIdleTimer` (90 s), `hasSufficientMemory` (`!lowMemory && availMem ≥ 256 MB`), `computeSha256` (16 KB buffer).
- `LiteRtSummarizationEngine`: `summarize` → `Unavailable(MODEL_NOT_INSTALLED)` without a verified model; `extractiveKeywordSummary` fallback path; never transmits text.
- `ModelDownloadWorker`: `CoroutineWorker`, HTTP Range resume, SHA-256 verify before activation, keys `KEY_MODEL_ID/NAME/TYPE/HTTPS_URL/SHA256`.

### 5.6 `intelligence/MlKitTranslationEngine.kt` (122 lines) + `AndroidVoiceRecognitionEngine.kt` (224 lines) + `DevanagariToHinglishConverter.kt` (222 lines)

- ML Kit: `getSupportedLanguages`, `isPairDownloaded`, `downloadLanguage` (explicit only), `deleteLanguage`, `translate` (gated by enabled + privacy), `isLanguageDownloaded`.
- Voice: `isOfflineVoiceAvailable`, `startListening(language)` / `startListening(language, localeTag, convertToHinglish)` returning `Flow<VoiceState>`; **offline-first 4-stage fallback chain** built per session — on-device (resolved locale) → system (resolved locale) → on-device `en-US` → system `en-US` (duplicate stages skipped); language/network/timeout errors advance the stage only while no speech was received; final failure emits `Unavailable` with actionable copy ("check network or install the offline speech pack"); `RecognizerIntent` callbacks (`onReadyForSpeech` … `onResults`/`onError`); `resolveLocaleTag` via `VoiceLanguageCatalog`; `stopListening`; `formatRecognized`.
- Converter: `convert` (Devanagari → Roman Hinglish, preserves embedded English/numbers/emoji/punctuation), `transliterateWord`, `consumeFollowingVowelOrHalant`, `isDevanagariLetterOrSign`.

### 5.7 `intelligence/PredictionLexicons.kt` (786 lines)

- Frequency-ranked vocabularies + bigram/trigram transition tables + typo maps + sentence starters for EN/HI/Hinglish. Zero network dependency; the data backbone for prediction, spell checking, and glide decoding.

---

## 6. `:ime` — IME Surface

### 6.1 `ime/ImeDependencies.kt` (102 lines)

- `ImeDependenciesProvider` interface + `ImeDependencies` data class (20 fields, defaults: `InMemoryThemeRepository`, `InMemoryClipboardRepository`, `LocalPredictionEngine`, `SymSpellChecker`, `OfflineGrammarAndSentenceEngine` ×2, `MlKitTranslationEngine`, language-engine map via `LanguagePackRegistry`). `fallback()` builds all-`InMemory` deps with a no-op GIF repo.

### 6.2 `ime/KeyboardService.kt` (2,963 lines) — the orchestrator

**Lifecycle & view construction (`onCreateInputView`):** builds `rootFrame` → `dockedOuterRow` → `keyboardCardWrapper` (+ one-handed gutter with expand/swap buttons, floating handle bar with drag-to-dock) → `ToolbarSuggestionView` + `ProductivityPanelHost` + `KeyboardView` + clip-limit banner. Applies initial settings, starts `serviceScope` collectors: state→views, settings+themes→layout/theme/incognito/panels, emoji recent+frequent→panel+toolbar, clipboard changes→panel refresh (when open), snippets+contacts→panel, GIFs→panel. Pre-warms `EmojiCatalog` (IO) and prediction/spell lexicons (Default).

**Fast-Path commits (`onKeyCommit`, ~230 lines):** resolves key type → shift handling → language engine → stylish-font transform → shortcut expansion (`tryExpandShortcut`) → Hinglish delimiter flush (`commitPendingHinglishBeforeDelimiter`) → `InputController` commit → composing/suggestion refresh → learning record (privacy-gated). Also: `onKeyDownVisual` (→ `showKeyPreview` for CHARACTER keys — synchronous, no delay), `onKeyLongPress` (alternates), `onAlternateDrag/Commit`, `onPopupDismiss`, `onBackspaceRepeat`, `handleBackspace` (grapheme-safe), `onCursorGestureStateChanged`/`onCursorStep`, `onPressedKeysChanged`, `onSwipeHorizontalToNumbers`, glide handlers (`onSwipeGlideStart/Move/End`, `applyGlideShift`).

**Intelligence Path:** `evaluateIntelligenceForCursor` (token extraction, `resolveSuggestionLanguages`, spell/prediction/transliteration merge into `SuggestionChip`s), `requestSuggestionsAsync` (revision-checked, cancellable), `pushWordToTrackedHistory` (prev-word tracking), `applySuggestionChip`, `runAiTask` (grammar/sentence/summarize/translate with `AiResult` handling), `refreshAiPanelSource`, `toggleVoiceTyping`/`stopVoiceListening` (permission check → `PermissionProxyActivity` if needed).

**Panels & callbacks (`ProductivityPanelHost.Callbacks`):** `onSwitchPanel`, `onBackspaceKey`, inline search (`onToggleInlineSearch`, `onClearInlineSearch`, `handleInlineSearchKey`, `refreshActivePanelSearch`), `onInsertText/Emoji`, skin tone, emoji history clear, clipboard paste/pin/delete/clear/load-more, `onSendGif` (FileProvider URI + `commitContentUri`), settings deep-links (`openSettingsTab` with `EXTRA_START_TAB`), AI actions (`onRunAiGrammar/SentenceCorrection/Summarize/Translate`, `onSwapTranslationLanguages`, `onAccept/DiscardAiSuggestion`, `onOpenModelManager`), `onTriggerVoice`, `onToggleNumberPad`, `onSetFormFactor`, `onToggleGamingMode/CursorGesture/IncognitoMode`, handwriting (`onHandwritingStrokesChanged` → recognizer → candidates; `onCommitHandwritingCandidate`).

**System:** `onStartInput`/`onStartInputView` (apply editor policy via `SensitiveFieldDetector` + `PrivacyController` — auto-switches ALPHA ↔ NUMBER_PAD for `TYPE_CLASS_NUMBER`/`TYPE_CLASS_PHONE` using the official `InputType.TYPE_MASK_CLASS`, force-shows the clipboard limit notice once after reopen, `maybeShowCustomizePrompt` once), `onUpdateSelection` (cursor tracking), `onFinishInputView` (cancel jobs, unload heavy models, reset state), `onConfigurationChanged`, `onTrimMemory` (unload models, release bitmap), `onDestroy` (cancel scope, stop clipboard monitor), `onEvaluateFullscreenMode` (false when FLOATING), `onComputeInsets`, theme application (`applyThemeAsync` with bitmap/typeface caches keyed by path, `applyModeContainerTheme`, `applyBottomPadding`), form-factor layout (`applyFormFactorLayout`), `cycleLanguage`, `updateToolbarNow` (rebuilds second-bar emoji sequence — recent vs most-used per `secondBarEmojiFrequent`), `resolveDependencies` (Application provider or fallback), `isUserUnlockedSafe`.

Constants: `CLIPBOARD_PAGE_SIZE` (paging), `EXTRA_START_TAB="extra_start_tab"`.

### 6.3 Layout, touch, render, input

- `ime/layout/KeyboardLayoutManager.kt` (676 lines): `buildRows(mode, editorAction, language, formFactor)` — QWERTY (digit hints on top row, lowercase+uppercase alternates), Hindi Devanagari (matras/consonants/virama/language-switch), Symbols P1/P2 (distinct symbols + action labels), Number Pad (0–9, operators, ABC return); Split form factor splits the spacebar into `space_left`/`space_right` (half weight, min 1.5). `layoutKeys`/`layoutKeyBoxes` compute weighted `RectF` rows with gaps/padding/split gap. `PositionedKey(spec, rect, rowIndex)`, internal `KeyBox`.
- `ime/touch/TouchHandler.kt` (388 lines): `TouchCallbacks` (13 methods, 4 with defaults). `SparseArray<PointerEntry>` per-pointer state (key, origin, down pos, committed, long-press, alternates, cursor-drag, glide-drag, swipe). `updateTiming` (clamps 150–700 / 25–120), `updateCursorGesture` (step ≥10 px), `updateSwipeForNumbers` (threshold ≥80 px), `updateSwipeTyping`. `onTouchEvent`: DOWN (bounce dedup <8 ms, roll-over commit on POINTER_DOWN), MOVE (alternates drag → cursor drag at 24 px slop → glide at ~53 px or new key → swipe-to-numbers at 160 px + 1.9× horizontal dominance → hover retarget + long-press reschedule), UP (commit / alternate commit / glide end), CANCEL. Backspace repeat + long-press via `Handler` runnables.
- `ime/render/KeyRenderer.kt` (637 lines): zero-alloc `draw()`; vector icons (Shift, Backspace, Enter/Search/Send/Done, Globe); pill spacebar; automatic `onAccent` ≥4.5:1; static cache; RGB animation support.
- `ime/input/AndroidInputController.kt` (170 lines): `InputController` + `CursorController` over `InputConnection`; surrogate-pair-safe deletes; `commitContentUri` for GIFs; resilient `runCatching` error handling; `editorActionLabel`.
- `ime/input/GraphemeClusterHelper.kt` (105 lines): `computeTrailingClusterUtf16Length`, `previousClusterStart`; handles surrogate pairs, Regional Indicators (flag pairs: even→delete 2, odd→delete 1), skin tones (`U+1F3FB–U+1F3FF`), variation selectors (`U+FE00–U+FE0F`, `U+E0100–U+E01EF`), keycap (`U+20E3`), combining marks (`U+0300–U+036F`, `U+1AB0–U+1AFF`, `U+1DC0–U+1DFF`, `U+20D0–U+20FF`, `U+FE20–U+FE2F`), ZWJ chains (`U+200D`).
- `ime/clipboard/ClipboardMonitor.kt` (97 lines): `OnPrimaryClipChangedListener` → `captureCurrentClip()` (unlocked + privacy gate + sensitive-clip check + blank check → `canAcceptWithoutEvicting` ? save : `onClipboardAtLimit` callback). `start/stop/destroy`.
- `ime/feedback/FeedbackController.kt` (72 lines): `VibratorManager` (API 31+) / `Vibrator` fallback; amplitude scaling (`intensity×255`) or duration fallback (6–28 ms); `AudioManager.playSoundEffect` (`FX_KEYPRESS_DELETE` for functional, `FX_KEYPRESS_STANDARD` otherwise).

### 6.4 Popups & views

- `ime/popup/KeyPopupController.kt` (234 lines): non-touchable `PopupWindow` for key preview OR alternates bar; touch ownership stays in `KeyboardView` for drag-to-select. Shared `showSimplePreview(anchor, rect, label)` path scales number-bar, second-bar, emoji/kaomoji, and press popups with `keyPopupSizeScale`.
- `ime/popup/EmojiVariationPopup.kt` (219 lines): skin-tone/mixed/gender/family variations above long-pressed cell; touch ownership in `EmojiGridView`.
- `ime/view/KeyboardView.kt` (392 lines): Canvas surface; `updateState`, `updatePreferences`; delegates touch to `TouchHandler`, drawing to `KeyRenderer`; supports all 5 form factors + cursor gestures + gaming mode. Applies `numpadHeightScale` in `onMeasure` while `NUMBER_PAD` is active (`numpadHeightActiveChanged` → `requestLayout()`), so the numpad resizes independently of the alpha keyboard.
- `ime/view/ToolbarSuggestionView.kt` (1,528 lines): dual-strip Canvas toolbar. Row 1: hub icon (⊞/←) + scrollable Tool Strip / Suggestions / expanded strip with strip-switch animation + gradient-wave ripple. Row 2: 2-page swipeable Emoji + Number Row — Page 1 = recent **or most-used** emoji (`secondBarEmojiFrequent`, default recent), Page 2 = number row; **Row 2 hides while the number pad is active** (`isNumberPadActive`). Voice Listening banner: teal pill (`voiceBarColor`, optional `voiceBarGradient`, `voiceBarTextScale`) with 🎤 + "Listening..." + uppercase language chip + red stop. `QuickAiAction`, `StripItem`, `applyTheme`, `releaseCaches`, `updateToolbar`, `updateTypingPrefs`, `computeStripModeKey`, `checkAndAnimateModeChange`, `drawToolbarBackground` (gradient wave), `drawRow1/Row2PagedStrip`, vector icons (4-dot hub, back, close, mic, gear), `snapRow2ToPage`, recent-emoji sequence refresh.
- `ime/view/ProductivityPanelHost.kt` (1,927 lines): M3 Expressive panel architecture — contextual header / inline search pill, adaptive multi-column scrollable content (tone-based hierarchy), 48 dp bottom dock with active pill + vector icons. `Callbacks` interface (30+ methods covering panels, clipboard, GIF, AI, voice, modes, handwriting). `AiPanelState`; `updatePreviewPrefs(enabled, scale)` feeds the shared popup preview to second-bar/emoji/kaomoji/press popups.
- `ime/view/EmojiGridView.kt` (654 lines): virtualized emoji grid (logical sections, `VirtualRow.EmojiRow`, `CellData`), fling scrolling (`Scroller`, min/max fling velocity), long-press variations, drag-to-select.
- `ime/view/HandwritingCanvasView.kt` (180 lines): rounded pad (16 dp radius), baseline/x-height dashed guides, localized empty-state prompt, quadratic-smoothed ink (4.8 dp stroke, round caps), `applyTheme` via `PanelPalette`, `setLanguage`, `clear`, `hasStrokes`.
- `ime/view/PanelDrawables.kt` (447 lines): `PanelPalette.from(tokens)` — deterministic M3 tonal ramp; ≥4.5:1 text, ≥3:1 icon/boundary across Dark/Light/Gradient/Neon/Photo themes.

---

## 7. `:ui` — Companion App (Compose)

### 7.1 `ui/SettingsActivity.kt` (411 lines)

- `SettingsDependenciesProvider` + `SettingsDependencies` (13 fields); `AppDestination` (5: HOME/Home, APPEARANCE/Studio, TOOLS/Tools, AI/AI, SETTINGS/Settings); `RouteRequest`/`ResolvedRoute`; `routeFlow: MutableStateFlow` for deep-links; `onCreate` (edge-to-edge, `BoxWithConstraints` → `AdaptiveWindowMetrics` → `MykeyboardTheme` → `MykeyboardCompanionApp`); `onNewIntent` (re-route); `resolveRoute` (`themes`/`toolbar`→APPEARANCE, `productivity`→TOOLS, `ai`→AI, `privacy`/`modes`/`settings`→SETTINGS, else HOME; `toolbar`→FONTS_AND_BAR section; `privacy`→PRIVACY category; `modes`→PROFILES_AND_MODES); `fallbackDependencies()` (all-`InMemory`); `MykeyboardCompanionApp` (Scaffold + TopAppBar + NavigationBar/Rail + SnackbarHost, `AnimatedContent` fade transitions, `reportFullyDrawn` on first frame).

### 7.2 Screens

| File | Lines | Composables & responsibilities |
|---|---|---|
| `HomeScreen.kt` | 537 | `HomeScreen`, `ImeSetupCard`, `SetupStepRow`, `ImeRegistrationStatus`, `queryImeStatus()` — IME enable/select wizard with real status query |
| `AppearanceScreen.kt` | 2,458 | `AppearanceScreen`, `AppearanceSection` (THEMES, FONTS_AND_BAR, …), `ThemeGalleryCard`, `KeyboardColorStudioCard`, `RgbChannelSliderRow`, `seedDraftFromActiveTheme`, `updateEditingChannel`, `emitRgb/emitHsv`, `blendColorsArgb`, `withAlpha` — theme gallery + color studio (RGB/HSV sliders, photo/font import via SAF); sizing sliders (Keyboard Height, Bottom Padding, Feature Hub Height, **Number Pad Height** — numpad-only, ordered below Feature Hub Height); **Second Bar Emoji Order** segmented toggle (`Recent | Most Used`, default Recent); Voice Input Bar color/gradient/text-size settings; key popup sizing |
| `ProductivityManagersScreen.kt` | 1,395 | `ProductivityManagersScreen`, `ProductivityTab`, `ClipboardManagerSection` (search, pin, delete, clear, retention), `SnippetsAndShortcutsSection`, `ContactsAndDateSection`, `LocalGifManagerSection` (SAF import) |
| `IntelligenceSettingsScreen.kt` | 1,014 | `IntelligenceSettingsScreen`, `AiScreenSubTab`, `AiFeatureTogglesSection` (8 toggles + language modes), `ModelManagerSection` (import/download/verify/delete, runtime states, translation packs, voice languages) |
| `SettingsHubScreen.kt` | 1,036 | `SettingsHubScreen`, `SettingsCategory` (5: LANGUAGES, PROFILES_AND_MODES, HAPTICS_AND_TIMING, PRIVACY, ABOUT), `SettingsCategoryListItem`, `SettingsCategoryDetailContent`, `LanguagesDetailSection` (active + enabled packs, ≥1 enforced), `ProfilesAndModesDetailSection` (create/switch/delete profiles, form factor, gaming), `HapticsAndTimingDetailSection` (intensity/volume/delays incl. long-press 150–700 ms slider/scales), `PrivacyDetailSection` (incognito, clipboard limits, emoji history clear), `AboutDetailSection` |
| `CustomizePromptActivity.kt` | 140 | First-run popup (translucent, no-history): Customize → open settings; Later → dismiss; `markPromptShown`, `openSettingsTab`, `CustomizePromptUi` |
| `PermissionProxyActivity.kt` | 63 | Translucent no-history proxy requesting `RECORD_AUDIO` on voice tap without permission |

### 7.3 Design system

- `design/MykeyboardTheme.kt` (316 lines): `WindowWidthTier` (5) / `WindowHeightTier` (3), `AdaptiveWindowMetrics.from(width, height)`, `MykeyboardMotion` (`spatialIntSize`), `MykeyboardTheme` (M3 color scheme from window metrics).
- `design/DesignComponents.kt` (871 lines): `ExpressiveSectionCard`, `SectionHeader`, `ExpressiveSwitchRow`, `ExpressiveSliderRow`, `ExpressiveChoiceCard`, `StatePlaceholderCard`, `StatusPillBadge`, `AdaptiveCenteredColumn`, `AdaptiveTwoPaneContent`, `InteractiveKeyboardPreview` (+ `MiniKey`), `PrimaryActionPill`.
- `design/AppIcons.kt` (280 lines): bundled `ImageVector`s replacing `material-icons-extended` (~25 MB DEX savings).

---

## 8. `:app` — Composition Root

`app/MykeyboardApplication.kt` (175 lines): lazy singletons (dispatchers, database, theme assets, settings, theme/profile/clipboard/productivity/model repos, LiteRT manager, prediction/spell/grammar/summarization/translation/voice engines, privacy controller, retention manager, `appScope` IO, `retentionEnforcedOnce`, language-engine map). `onCreate` enables `StrictMode` when debuggable. `provideImeDependencies()` / `provideSettingsDependencies()` assemble the two dependency graphs. `onUserUnlocked` hydrates all repos + enforces retention once.

**Manifest (`app/src/main/AndroidManifest.xml`):** 4 permissions (see `SECURITY_AND_PRIVACY.md`); `SettingsActivity` (LAUNCHER, `singleTop`, `adjustResize`); `PermissionProxyActivity` + `CustomizePromptActivity` (translucent, no-history, non-exported); `KeyboardService` (`directBootAware`, `BIND_INPUT_METHOD`, `method.xml`); `FileProvider` (`${applicationId}.fileprovider`, `file_paths.xml`); `allowBackup=false`, `usesCleartextTraffic=false`, `supportsRtl=true`, `Theme.Mykeyboard` (`DeviceDefault.NoActionBar`).

**Resources:** `strings.xml` (app/IME name + 2 subtype labels), `method.xml` (`en_US` ASCII-capable + `hi_IN`, `supportsSwitchingToNextInputMethod=true`), `backup_rules.xml` + `data_extraction_rules.xml` (exclude database/sharedpref/file for cloud + transfer), `file_paths.xml` (`files-path gifs/`), `network_security_config.xml` (cleartext false, system trust only), adaptive-icon drawables (`ic_launcher_keyboard` + background/foreground/monochrome).

**Build (`app/build.gradle.kts`):** `namespace/applicationId com.mykeyboard.app`, `versionCode 10`, `versionName 1.0.0-rc1`, `resourceConfigurations [en, hi]`, ABI splits, packaging excludes, conditional release signing (V1/V2/V3), minify + shrink resources, Java 17.

---

## 9. Cross-Cutting Pipelines (sequence summaries)

### 9.1 Key commit (Fast Path)

```
TouchHandler (pointer down/move/up)
  → KeyboardService.onKeyCommit(key)
    → KeyboardStateMachine (shift/mode update, revision++)
    → LanguageEngine.processCharacter (sync)
    → UnicodeFontStyler.transformText (if stylish font)
    → ShortcutRepository.findMatchingTrigger (if word boundary)
    → AndroidInputController.commitText/setComposingText
    → requestSuggestionsAsync (Intelligence Path, cancellable)
    → KeyboardView.invalidate() → KeyRenderer.draw()
```

### 9.2 Suggestion refresh (Intelligence Path)

```
requestSuggestionsAsync(composing)
  → cancel previous Job; capture revision
  → Default/IO: LanguageEngine.getSuggestions + PredictionEngine.getCompletions
                + SpellChecker.getCorrections + transliteration (Hinglish)
  → if revision unchanged && privacy allows → ToolbarSuggestionView.updateToolbar(chips)
```

### 9.3 Clipboard capture

```
ClipboardManager.OnPrimaryClipChangedListener
  → ClipboardMonitor.captureCurrentClip (unlocked? privacy? sensitive? blank?)
  → ClipboardRepository.canAcceptWithoutEvicting? saveEntry : onClipboardAtLimit → banner
  → changesSignal → KeyboardService refresh (if panel open) + Settings UI
```

### 9.4 Theme application

```
Settings + Themes flows (combine)
  → KeyboardService.applyThemeAsync(theme, rgbEnabled && !gaming)
    → loadCachedBitmap (path-keyed) + loadCachedTypeface (font-keyed) on IO/Default
    → ThemeConfig.toTokens() → KeyboardView/Toolbar/PanelHost.applyTheme
    → lastAppliedThemeRenderKey dedup
```

### 9.5 Model lifecycle

```
User imports/downloads model (Settings AI tab)
  → LiteRtModelManager.importLocalModel / scheduleHttpsDownload → ModelDownloadWorker
  → SHA-256 verify → ModelRepository.upsert → runtime READY_UNLOADED
  → getOrLoadInterpreter (RAM guard, Mutex, 2 threads) → LOADED → 90 s idle → unload
  → onFinishInputView / onTrimMemory → unloadAllHeavyModels
```
