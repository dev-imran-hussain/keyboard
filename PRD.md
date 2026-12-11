# Mykeyboard — Product Requirements Document (PRD)

> **Product:** Mykeyboard — privacy-first, offline-first Android Input Method Editor (IME) + companion settings app
> **Package / Application ID:** `com.mykeyboard.app`
> **Version in code:** `versionName = "1.0.0-rc1"`, `versionCode = 10` (`app/build.gradle.kts`)
> **Platform:** Android `minSdk = 26` (Android 8.0), `compileSdk = 35`, `targetSdk = 35`, Java/Kotlin JVM target `17`
> **Language:** Kotlin (`kotlin = "2.0.21"`, AGP `8.7.3`, Gradle Wrapper `8.10.2`)
> **Source of truth for this document:** the Kotlin/Gradle/XML/JSON sources in this repository (all `*.md` files were ignored when deriving this PRD). Every requirement below traces to a concrete class, enum, preference key, DAO query, or manifest entry named in the text.

---

## 1. Vision & Positioning

Mykeyboard is a **high-performance, offline-first keyboard** for users who type in **English, Hindi (Devanagari), and Hinglish (Roman → Devanagari)** and who want deterministic responsiveness, strong privacy, and rich productivity tools **without an account, backend, or telemetry**.

Core product principles, as implemented in code:

1. **Speed above everything — dual-path execution.** Keystroke handling, character insertion, backspace, cursor control, and Canvas rendering run on a deterministic **Fast Path** that never waits for AI inference, database I/O, or disk access (`KeyboardService` class comment; `KeyboardStateMachine` — "Deterministic Fast-Path state machine"; `LocalPredictionEngine` — "Designed for < 1 ms fast-path lookup").
2. **Offline-first & zero telemetry.** All core typing, transliteration, spell checking, prediction, clipboard history, snippets, themes, and shortcuts operate 100% offline. No typed text is ever transmitted off-device. There is no backend, user account, or analytics SDK anywhere in the Gradle dependency graph (`gradle/libs.versions.toml`).
3. **Custom View + Canvas IME surface.** The primary keyboard uses a custom `android.view.View` rendered directly via `Canvas` with pre-allocated `Paint` objects (`KeyboardView`, `KeyRenderer` — "Zero object allocations inside draw()"), avoiding ViewGroup bloat or Jetpack Compose initialization overhead in the IME process.
4. **Jetpack Compose companion app.** Configuration, Theme Gallery, Clipboard Manager, Snippet Manager, Model Manager, and Privacy controls are built with Jetpack Compose + Material 3 (`:ui` module, `SettingsActivity`).
5. **Least-privilege privacy.** No Accessibility Service, no Contact/SMS/Location access, automatic sensitive/password field protection, and explicit Incognito mode (`:privacy` module, `AndroidManifest.xml` permissions).

---

## 2. Target Users & Primary Personas

| Persona | Needs | How Mykeyboard serves them (code evidence) |
|---|---|---|
| **Bilingual Hindi/English typist** | Fast switching between English QWERTY, Devanagari, and Hinglish without losing composing state | `LanguageId` enum (`ENGLISH "en"`, `HINDI "hi"`, `HINGLISH "hi-Latn"`); `LanguagePackRegistry` with 3 supported packs; language cycle from Spacebar/🌐 key (`SettingsHubScreen.LanguagesDetailSection`); `method.xml` declares `en_US` + `hi_IN` subtypes |
| **Privacy-conscious user** | No cloud typing, no learning from passwords, no backup leakage | `PrivacyController` / `InputPrivacyPolicy`; `SensitiveFieldDetector`; `allowBackup="false"` + full backup/data-extraction exclusions; `usesCleartextTraffic="false"`; ProGuard strips `Log.v/d/i` |
| **Power user / gamer** | One-handed, floating, split layouts; gaming mode; cursor gestures; swipe typing | `LayoutFormFactor` (5 values); `AdvancedModePreferences`; `TouchHandler` glide/cursor/swipe gestures; `KeyboardView` supports all form factors |
| **Productivity user** | Clipboard history, snippets, shortcuts, quick contacts, GIFs, emoji | `ClipboardRepository`, `SnippetRepository`, `ShortcutRepository`, `QuickContactRepository`, `LocalGifRepository`, `EmojiUsageRepository`; `ProductivityPanelHost` (9 `PanelMode` values) |
| **Creator / stylist** | Themes, custom photos/fonts, stylish Unicode fonts, RGB animation | 7 built-in themes (`BuiltInThemes.all`); `ThemeAssetStorage` (photo/font import); `StylishFontStyle` (12 styles); `UnicodeFontStyler` |
| **Voice / AI user** | Offline voice typing, grammar, translation, summarization — all on-device, opt-in | `AndroidVoiceRecognitionEngine`, `MlKitTranslationEngine`, `LiteRtSummarizationEngine`, `OfflineGrammarAndSentenceEngine`; all gated by `AiPreferences` toggles + `InputPrivacyPolicy.allowHeavyAi` |

---

## 3. Product Scope

### 3.1 In scope (implemented in this codebase)

- **IME service** (`KeyboardService`, 2,963 lines) — `InputMethodService` entry point, `directBootAware`, `BIND_INPUT_METHOD` permission, `method.xml` metadata.
- **Keyboard surface** — custom Canvas rendering (`KeyboardView` + `KeyRenderer` + `KeyboardLayoutManager`), 4 `KeyboardMode` values (`ALPHA`, `SYMBOLS_PAGE_1`, `SYMBOLS_PAGE_2`, `NUMBER_PAD`), 5 `LayoutFormFactor` values.
- **Languages** — English, Hindi (Devanagari composer), Hinglish (lexicon + phonetic beam-search transliteration). Registry pattern (`LanguagePackRegistry`) allows future packs only after layout + composer + tests exist.
- **Touch** — multi-touch `TouchHandler`: roll-over typing, long-press alternates with drag-to-select, accelerating backspace repeat, spacebar cursor gesture, swipe-right-to-numbers, swipe/glide typing.
- **Suggestions & intelligence (offline)** — prefix completions with exact-match promotion, trigram/bigram/personal-word next-word prediction, personal adaptive learning, SymSpell-style spell checking, glide-word decoding, grammar/sentence correction, LiteRT summarization (optional model), ML Kit on-device translation (optional pack), voice recognition with Devanagari→Hinglish conversion and an offline-first locale fallback chain.
- **Productivity panels** — emoji (Unicode 16.0, 1,906 entries), kaomoji/symbols, clipboard, snippets, GIF (local files), AI assistant, modes, handwriting. 9 `PanelMode` values.
- **Handwriting** — `HandwritingCanvasView` + `HandwritingRecognizer` (template-based, English + Hindi, multi-stroke clusters).
- **Themes & profiles** — 7 built-in themes, custom photo themes, custom fonts, RGB animation, keyboard profiles (default + user-created).
- **Companion app** — 5 destinations (`HOME`, `APPEARANCE`, `TOOLS`, `AI`, `SETTINGS`), adaptive M3 Expressive UI, IME setup wizard, permission proxy, first-run customize prompt.
- **Privacy & retention** — password/incognito gating, clipboard retention/pruning, Direct-Boot safety, backup exclusion, SHA-256 model verification.
- **Build & release** — ABI splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`, no universal APK), R8 minify + resource shrinking, V1/V2/V3 signing, CI workflow (`.github/workflows/build-apk.yml`).

### 3.2 Out of scope / non-goals

| Non-goal | Rationale (code evidence) |
|---|---|
| Cloud sync, accounts, analytics, ads | No such dependency, permission, or network call exists; `INTERNET` is declared **solely** for user-initiated optional model/translation downloads (manifest comment) |
| Accessibility Service | Not declared; least-privilege design. No `BIND_ACCESSIBILITY_SERVICE` |
| Contact/SMS/Location access | Not declared in manifest; quick contacts are **manually entered** (`QuickContactRepository`), never read from device contacts |
| Silent background downloads during typing | `MlKitTranslationEngine` "never initiates silent background downloads"; model downloads require explicit user action via `ModelDownloadWorker` |
| Auto-rewriting user text with AI | `OfflineGrammarAndSentenceEngine` "always returns suggestions rather than auto-rewriting" |
| Forced language/layout switching by detector | `LanguageDetector` is "advisory … never forces unexpected layout switches" |
| Additional regional language packs | `LanguageId` comment: "Additional regional packs are registered only once their layout, composer, and test suite are implemented." Only EN/HI/HINGLISH exist |
| Universal APK | `splits.abi.isUniversalApk = false` — per-ABI APKs only |

---

## 4. Functional Requirements

Requirement IDs are stable for traceability to code and tests. **Priority:** P0 = Fast-Path typing; P1 = productivity/privacy; P2 = optional AI.

### 4.1 Core typing (P0)

| ID | Requirement | Code trace |
|---|---|---|
| FR-T01 | Commit characters via `InputConnection` with surrogate-pair safety; support `commitText`, `setComposingText`, `finishComposingText`, `deleteBeforeCursor`, `replaceTextBeforeCursor`, `performEditorAction`, `sendEnterKey`, `commitContentUri` (GIF rich content) | `core/input/InputContracts.kt` (`InputController`, `CursorController`); `ime/input/AndroidInputController.kt` |
| FR-T02 | Shift semantics: single tap = shift-once, double-tap (≤350 ms) = caps lock, long-press toggles caps lock; shift-once resets after a letter commit but survives non-letter commits; caps lock persists across sessions | `core/state/KeyboardStateMachine.kt` (`onShiftTap`, `onShiftLongPress`, `onCharacterCommitted`); `KeyboardStateMachineTest` (4 shift tests) |
| FR-T03 | Mode switching: ALPHA ↔ SYMBOLS_PAGE_1 ↔ SYMBOLS_PAGE_2 ↔ NUMBER_PAD; switching keyboard mode clears panel mode; number pad toggles independently | `KeyboardStateMachine` (`setKeyboardMode`, `toggleNumberPad`, `toggleSymbolsMode`, `toggleSymbolsAltPage`) |
| FR-T04 | Editor action label (ENTER/DONE/GO/NEXT/PREVIOUS/SEARCH/SEND) derived from `EditorInfo.imeOptions`, with `IME_FLAG_NO_ENTER_ACTION` forcing ENTER | `privacy/SensitiveFieldDetector.toEditorSnapshot`; `core/model/EditorActionType` (7 values); `AndroidInputController.editorActionLabel` |
| FR-T05 | Backspace deletes one **extended grapheme cluster** (surrogate pairs, skin tones, variation selectors, keycaps, flags, ZWJ chains, tag sequences) — never splits an emoji | `ime/input/GraphemeClusterHelper.kt`; `GraphemeClusterHelperTest` |
| FR-T06 | Multi-touch: roll-over typing, 8 ms hardware-bounce deduplication, long-press delay 150–700 ms (default 250 ms), backspace repeat 25–120 ms (default 55 ms) | `ime/touch/TouchHandler.kt` (`updateTiming` clamps); `SettingsRepository.sanitize()` (150–700 floor/ceiling) |
| FR-T07 | Long-press alternates popup with drag-to-select; key preview popup (toggleable); emoji variation popup (skin tone/gender/family); shared **Key Popup Size** (`keyPopupSizeScale`) scales the key preview, alternates, number-bar, second-bar, emoji/kaomoji, and press popups via `KeyPopupController.showSimplePreview()` | `ime/popup/KeyPopupController.kt`, `EmojiVariationPopup.kt`; `TypingPreferences.showKeyPreviewPopup`, `keyPopupSizeScale` |
| FR-T08 | Spacebar horizontal drag = cursor positioning (activation slop 24 px, step 32 px × sensitivity 0.5–2.0) | `TouchHandler` cursor gesture; `AdvancedModePreferences.cursorGesture*`; `CursorController.moveHorizontal` |
| FR-T09 | Swipe-right on a letter key opens number pad (permanent feature, no toggle); swipe/glide typing decodes a word from the touch path | `TouchHandler` (`swipeNumbersThresholdPx` ≥80 px, default 160 px); `LocalPredictionEngine.predictGlideWords`; `TypingPreferences.swipeTypingEnabled` (default true), `swipeRightForNumbers` forced true in `sanitize()` |
| FR-T10 | Haptic feedback with adjustable intensity (amplitude scaling, duration fallback) and key sounds with volume; gaming mode can suppress each independently | `ime/feedback/FeedbackController.kt`; `TypingPreferences.hapticIntensity` (0.05–1.0, default 0.6), `soundVolume` (0–1, default 0.5); `AdvancedModePreferences.gamingDisable*` |
| FR-T11 | Stylish Unicode fonts (12 styles: Bold, Italic, Bold-Italic, Gothic, Bold-Gothic, Script, Typewriter, Double-Struck, Small-Caps, Circled, Fullwidth + Default) applied to Latin text only; Devanagari preserved untouched | `core/model/StylishFontStyle`; `core/text/UnicodeFontStyler.kt`; `UnicodeFontStylerTest` |

### 4.2 Languages (P0/P1)

| ID | Requirement | Code trace |
|---|---|---|
| FR-L01 | English engine commits characters directly (no composing buffer) | `language/LanguageEngines.kt` (`EnglishBasicEngine`) |
| FR-L02 | Hindi engine composes Devanagari via Unicode composer: consonant+matra attachment, orphan-matra → independent vowel, virama conjuncts, NFC normalization (nukta) | `language/UnicodeComposer.kt` (`DevanagariUnicodeComposer`); `DevanagariUnicodeComposerTest` (5 tests) |
| FR-L03 | Hinglish engine maintains a live Roman composing token; offers Devanagari transliteration chips; `autoConvertOnSpace` reorders chips (Devanagari primary) | `HinglishEngine`; `LanguagePreferences.hinglishAutoConvertOnSpace` (default false) |
| FR-L04 | Transliteration = frequency-ordered lexicon + prefix lookup (≥3 chars) + phonetic beam search for OOV/names/slang; deterministic scoring (exact 100−5·idx, prefix 70−3·lenDiff) | `language/TransliterationEngine.kt` (`OfflineTransliterationEngine`); `HinglishLexicon.kt` |
| FR-L05 | At least one language must stay enabled; disabling the active language falls back to the first enabled language; switching profile ensures its language is enabled | `SettingsRepository.sanitize()`; `SettingsHubScreen.LanguagesDetailSection`; `ProfileRepository.switchProfile` |
| FR-L06 | Language cycle via Spacebar/🌐 key cycles enabled languages only | `KeyboardService.cycleLanguage()`; `SettingsHubScreen` subtitle "Cycle enabled languages directly from the Spacebar or 🌐 key" |

### 4.3 Suggestions & offline intelligence (P1/P2)

| ID | Requirement | Code trace |
|---|---|---|
| FR-I01 | Prefix completions per language (English includes Hinglish completions; Hindi stays strictly Devanagari); case preservation (ALL-CAPS / Title-case); an exact match of the typed word is promoted to the front but never ahead of personal learned words | `intelligence/LocalPredictionEngine.getCompletions`; `LocalIntelligenceTest` |
| FR-I02 | Next-word prediction: personal bigram → trigram → bigram → personal frequent words → sentence starters → frequent fallback; personal learning is privacy-gated at commit time | `LocalPredictionEngine.predictNextWords`; `PredictionLexicons` (bigrams/trigrams/starters per language); `learnedWordFreq` maps |
| FR-I03 | Spell checking (Symmetric-Delete + phonetic skeleton + Damerau-Levenshtein) preserves proper nouns, numbers, URLs/emails; mid-sentence capitalization respected | `intelligence/SymSpellChecker.kt` |
| FR-I04 | Grammar & sentence correction are suggestion-only, respect enabled toggle + privacy gate, handle empty text | `OfflineGrammarAndSentenceEngine`; `OfflineGrammarAndSentenceEngineTest` |
| FR-I05 | Summarization requires an installed, SHA-256-verified LiteRT model; otherwise reports `Unavailable(MODEL_NOT_INSTALLED)`; never transmits text | `LiteRtSummarizationEngine`; `LiteRtModelManager` |
| FR-I06 | Translation via ML Kit on-device packs only; user must download packs beforehand; no silent downloads | `MlKitTranslationEngine` |
| FR-I07 | Voice typing: offline-first with a **4-stage fallback chain** — on-device (selected locale) → system (selected locale) → on-device `en-US` → system `en-US` — per-language locale (Auto → keyboard language; Hinglish → `hi-IN` + romanization), Devanagari→Hinglish conversion preserving English/numbers/emoji/punctuation; `RECORD_AUDIO` requested at runtime only on user tap | `AndroidVoiceRecognitionEngine` (stage chain in `startListening`); `DevanagariToHinglishConverter`; `VoiceLanguageCatalog` (defaults + 18 additional presets); `PermissionProxyActivity` |
| FR-I08 | All AI features individually toggleable (`AiPreferences`: 8 toggles + source/target codes + suggestion language mode + voice language) and blocked in password/incognito fields | `core/model/AiPreferences`; `InputPrivacyPolicy.allowHeavyAi` |

### 4.4 Productivity (P1)

| ID | Requirement | Code trace |
|---|---|---|
| FR-P01 | Clipboard history: paged load (search + pinned-first ordering), SHA-256 dedup by `content_hash`, pin/unpin, delete, clear-unpinned, clear-all, prune by count (10–200, default 50) / bytes (8 KB–256 KB, default 64 KB) / retention days (0–365, default 30) | `data/clipboard/ClipboardRepository.kt`; `ClipboardDao`; `ClipboardPreferences` |
| FR-P02 | Clipboard capture only while IME active + unlocked + privacy allows; Android 13+ `EXTRA_IS_SENSITIVE` clips ignored; at-limit clips trigger a user notice (increase limit / clear old) instead of silent eviction | `ime/clipboard/ClipboardMonitor.kt`; `KeyboardService.showClipboardLimitNotice` |
| FR-P03 | Snippets (title/content/category) and custom shortcuts (single-word lowercase trigger, optional confirm) with expansion on word commit | `ProductivityRepositories.kt`; `ShortcutRepository.findMatchingTrigger`; `KeyboardService.tryExpandShortcut` |
| FR-P04 | Quick contacts (email/phone, manual entry only) + date/time insertion with 6 format presets | `QuickContactRepository`; `DateFormatPreset` (ISO, DMY, Medium, 24h, 12h, DateTime) |
| FR-P05 | Emoji: Unicode 16.0 catalog (1,906 entries, 9 categories), trilingual search (EN/HI/Hinglish keywords), skin-tone application, recent (24) + frequent (24) history, long-press variations | `data/productivity/EmojiAndSymbolCatalogs.kt`; `unicode_emoji_db.json`; `EmojiUsageRepository` |
| FR-P06 | Local GIFs: import via Storage Access Framework into app-private `files/gifs/`, send via `commitContentUri` only when editor supports GIF (`image/gif`, `image/*`, `*/*`), animated playback via `ImageDecoder` (API 28+) with `Movie` fallback (API 26–27) | `LocalGifRepository`; `AnimatedGifView`; `SensitiveFieldDetector` GIF detection; `file_paths.xml` (`files-path gifs/`) |
| FR-P07 | Handwriting: finger-drawing canvas with guidelines + empty-state prompt (localized EN/HI), quadratic-smoothed ink, template recognizer returning ranked candidates for English + Hindi | `HandwritingCanvasView`; `HandwritingRecognizer` (29 English + 21 Hindi templates) |

### 4.5 Appearance, layouts & profiles (P1)

| ID | Requirement | Code trace |
|---|---|---|
| FR-A01 | 7 built-in themes (Midnight Dark, Crisp Light, Blush & Mauve, Ocean Dusk, Amber Sunset, Cyber Neon, RGB Gaming Animated) + custom photo themes + custom fonts; transparency 0–0.88 (key alpha floor 28/255); key style Rounded (8 dp) / Square (1.5 dp) | `BuiltInThemes.all`; `ThemeConfig.toTokens()`; `ThemeAssetStorage` (1080×720 downscale, 8 MB font cap, font-header validation) |
| FR-A02 | 5 form factors: Docked, One-Hand L/R (width fraction 0.72–0.90, default 0.80), Floating (draggable, dock button), Split (center gap 36–140 dp, default 64 dp; spacebar split into two thumb keys) | `LayoutFormFactor`; `AdvancedModePreferences`; `KeyboardLayoutManager.buildRows` split logic; `KeyboardService.applyFormFactorLayout` |
| FR-A03 | Gaming mode: suppress sound/haptics/animations independently; RGB animation disabled while gaming | `AdvancedModePreferences.gaming*`; `KeyboardService` theme application (`rgbAnimationsEnabled && !gamingModeEnabled`) |
| FR-A04 | Keyboard profiles: immutable Default profile (id 1, "Default", Midnight Dark, English); create/switch/delete (non-default only); switching applies theme + language + typing + form factor + gaming; current settings can be written back to the active profile | `ProfileRepository`; `KeyboardProfileEntity` (`settings_json`); `ProfileDao.deleteNonDefault` |
| FR-A05 | Toolbar customization: 14 tools, default bar = Fonts, Emoji, GIFs, Clipboard, Draw, Translate, Settings; per-tool sizing, gradient, opacity (0.25–1.0), text colors, second-bar scales, shortcut highlight color; second-bar emoji order `Recent | Most Used` toggle (default Recent) | `ToolbarTool` + `DEFAULT_BAR`; `ToolbarPreferences` (`secondBarEmojiFrequent`); `ToolbarSuggestionView` |
| FR-A06 | Sizing sliders in Appearance → Keys/Popups & Board Geometry: keyboard height, bottom padding, Feature Hub height, and **Number Pad Height** (all 0.50–1.45, numpad-only via `numpadHeightScale`), ordered with Number Pad Height directly below Feature Hub Height | `TypingPreferences` (`keyboardHeightScale`, `keyboardBottomPaddingDp`, `featureHubHeightScale`, `numpadHeightScale`); `AppearanceScreen` `ExpressiveSliderRow`s; `KeyboardView.onMeasure` numpad scale |

### 4.6 Companion app (P1)

| ID | Requirement | Code trace |
|---|---|---|
| FR-C01 | 5 destinations: Home (IME setup wizard), Studio (Appearance), Tools (Productivity), AI (Offline Intelligence), Settings (Settings & Privacy); deep-link via `extra_start_tab` (`themes`, `toolbar`, `productivity`, `ai`, `privacy`, `modes`, `settings`) | `SettingsActivity.AppDestination`; `resolveRoute()`; `KeyboardService.EXTRA_START_TAB` |
| FR-C02 | IME setup card queries real IME status (enabled + selected) and guides the user through enable → select steps | `HomeScreen.ImeSetupCard`, `queryImeStatus()` |
| FR-C03 | First-run customize prompt shown once (`customizePromptShown`), with Customize (open settings) / Later (dismiss) | `CustomizePromptActivity`; `KeyboardService.maybeShowCustomizePrompt()` |
| FR-C04 | Voice permission proxy: translucent, no-history activity that requests `RECORD_AUDIO` only when voice is tapped without permission | `PermissionProxyActivity` |
| FR-C05 | Adaptive M3 Expressive UI: 5 width tiers × 3 height tiers, NavigationBar (compact) → NavigationRail (expanded), two-pane content on wide windows | `design/MykeyboardTheme.kt` (`AdaptiveWindowMetrics`); `SettingsActivity.MykeyboardCompanionApp` |

### 4.7 Privacy & retention (P0/P1)

| ID | Requirement | Code trace |
|---|---|---|
| FR-S01 | Password fields (text/number password variations incl. web/visible) disable suggestions, learning/history, clipboard capture, and heavy AI | `SensitiveFieldDetector.isPasswordField`; `InputPrivacyPolicy` getters |
| FR-S02 | `IME_FLAG_NO_PERSONALIZED_LEARNING` disables learning/history (suggestions still allowed) | `SensitiveFieldDetector.isNoPersonalizedLearning`; `InputPrivacyPolicy.allowLearningAndHistory` |
| FR-S03 | Incognito (global toggle or locked device) disables learning, clipboard, and heavy AI; basic suggestions remain; offline mode is always forced (`isOfflineModeForced = true`) | `PrivacyController`; `SettingsRepository.incognitoMode`; `KeyboardService` locked-device handling |
| FR-S04 | Retention enforcement runs once after unlock on IO dispatcher: prune expired/excess unpinned clipboard; explicit wipe operations (clear unpinned preserving pins; wipe all) | `data/privacy/DataRetentionManager.kt`; `MykeyboardApplication.onUserUnlocked` + `retentionEnforcedOnce` |
| FR-S05 | No backup: `allowBackup=false`, cloud-backup + device-transfer exclusions for database/sharedpref/file; Direct-Boot-aware service with `ensureHydrated()` gating on `UserManager.isUserUnlocked` | `AndroidManifest.xml`; `backup_rules.xml`; `data_extraction_rules.xml`; all Room/DataStore repositories |

---

## 5. Non-Functional Requirements

| ID | Requirement | Target (from code) |
|---|---|---|
| NFR-01 | Key responsiveness | Deterministic Fast Path; layout computation tested for 500 iterations within budget (`KeyboardLayoutManagerTest`); prediction designed for <1 ms lookup |
| NFR-02 | Zero-allocation rendering | `KeyRenderer`: "Zero object allocations inside draw()"; pre-allocated `Paint`s; static key cache |
| NFR-03 | Memory safety for heavy models | Refuse LiteRT load if `lowMemory` or `availMem < 256 MB`; 90 s idle unload; `onTrimMemory` unloads models + releases bitmaps |
| NFR-04 | Contrast / accessibility | WCAG AA ≥4.5:1 for key labels/accents (tested in `ThemeConfigTest`); ≥3:1 for icon/boundary (`PanelDrawables`); RTL supported (`supportsRtl=true`) |
| NFR-05 | Offline guarantee | No network dependency for typing; `INTERNET` only for explicit model/translation downloads; `networkSecurityConfig` forbids cleartext |
| NFR-06 | Direct Boot | Service `directBootAware=true`; repositories serve defaults until `ensureHydrated()` after unlock; locked device forces incognito |
| NFR-07 | Release hygiene | R8 full mode + optimized resource shrinking; `Log.v/d/i` stripped; ABI splits; V1/V2/V3 signing; `debuggable`/`testOnly` verified absent in CI |
| NFR-08 | Testability | Pure-JVM modules (`:core`, `:language`) with no Android deps; `InMemory*` repository fakes; `DispatcherProvider` abstraction; 68 unit tests across 18 suites |

---

## 6. Acceptance Criteria (release gates)

1. **Build:** `./gradlew assembleDebug assembleRelease test :app:lintDebug` succeeds; lint 0 errors; release APK signed (V1/V2/V3), not debuggable, not testOnly (CI `apksigner verify` + manifest grep).
2. **Unit tests:** all 68 tests in 18 suites pass (`./gradlew test`).
3. **Typing:** EN/HI/HINGLISH commit, shift/caps, symbols/number-pad, backspace grapheme safety, long-press alternates, cursor gesture, swipe-to-numbers, glide typing — verified by unit tests + on-device matrix (see `TESTING_STRATEGY.md`).
4. **Privacy:** password field blocks suggestions/clipboard/AI; incognito blocks learning/clipboard/AI; backup rules exclude all data; no network calls during typing.
5. **Offline AI:** prediction/spell/grammar work with networking disabled; summarization/translation report `Unavailable` (not crash) when models/packs are absent.
6. **Themes:** all 7 built-ins meet ≥4.5:1 contrast (unit-tested); custom photo/font import validates size/header and stays inside app-private storage.

---

## 7. Dependencies, Assumptions & Risks

| Item | Detail |
|---|---|
| **Android APIs** | `InputMethodService`, `InputConnection`, `ClipboardManager` (+ Android 13 sensitive-clip flag), `VibratorManager` (API 31+) with `Vibrator` fallback, `ImageDecoder` (API 28+) with `Movie` fallback, `WorkManager`, ML Kit, LiteRT |
| **Assumption** | User enables Mykeyboard in system IME settings and selects it as default; companion app guides this (`HomeScreen.ImeSetupCard`) |
| **Assumption** | Optional AI models/translation packs are user-downloaded; bundled lexicons (EN 64 KB, HI 24 KB, Hinglish 48 KB metadata) are always present |
| **Risk** | On-device QA pending device attachment (emulator/physical, API 26–35) for IME activation, SAF pickers, ML Kit live download, profiling — tracked in `KNOWN_LIMITATIONS.md` |
| **Risk** | Handwriting recognizer is template-based (29 EN + 21 HI templates) — accuracy is bounded; candidates are ranked, never auto-committed silently |

---

## 8. Traceability

- Every FR above names its implementing class/file. Module responsibilities are detailed in `HLD.md` / `LLD.md`; interfaces in `API_AND_INTERFACE_DESIGN.md`; storage in `DATABASE_SCHEMA.md`; UI rules in `UI_UX_GUIDELINES.md`; budgets in `PERFORMANCE_GUIDELINES.md`; threats in `SECURITY_AND_PRIVACY.md`; verification in `TESTING_STRATEGY.md`.
- Glossary: **Fast Path** = synchronous key commit/render path; **Intelligence Path** = cancellable async suggestions/AI; **Feature Hub** = productivity panel host; **Direct Boot** = pre-unlock operation before user credential entry.
