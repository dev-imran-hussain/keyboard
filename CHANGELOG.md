# Changelog — Mykeyboard

All notable changes to this project will be documented in this file.

## [1.1.0-emoji-m3] — 2026-12-08
### Added & Redesigned
- **Complete Offline Unicode 16.0 Emoji Database (`unicode_emoji_db.json` + `UnicodeEmojiJsonParser` + `EmojiCatalog`):** Bundled all `1,906` base emojis and `3,781` fully-qualified Unicode 16.0 sequences (`323` uniform skin-tone sets, `404` mixed-skin-tone, keycap, regional flag, gender, and family ZWJ variations) enriched with CLDR English, CLDR Hindi, and Hinglish search keywords using an inverted token index.
- **Virtualized Canvas Emoji Grid & Long-Press Variations (`EmojiGridView` + `EmojiVariationPopup`):** Implemented zero-View-inflation virtualized scrolling with `OverScroller`, automatic two-way category scroll synchronization, separated Recently Used & Frequently Used collections (`Room` + `EmojiUsageRepository`), persistent Default Skin Tone selector (`DataStore`), and long-press drag-to-select variation popup.
- **Grapheme-Cluster Backspace (`GraphemeClusterHelper` + `AndroidInputController`):** Upgraded `deleteBeforeCursor` to delete complete multi-code-point emoji sequences (ZWJ chains, skin tones, keycaps, regional indicator flag pairs, tag flags) cleanly.
- **Material 3 Expressive UX/UI Redesign (`MykeyboardTheme`, `HomeScreen`, `AppearanceScreen`, `ProductivityManagersScreen`, `IntelligenceSettingsScreen`, `SettingsHubScreen`, `ProductivityPanelHost`, `KeyRenderer`):** Rebuilt the companion app with Blush Pink & Mauve M3 Expressive palettes, adaptive Window Size Classes (`NavigationBar` / `NavigationRail`, List-Detail, Supporting Pane), `ModalBottomSheet` editors, `>= 48 dp` touch targets, vector Canvas key/panel icons, `BuiltInThemes.BlushMauve`, and the updated `108 dp` Adaptive Launcher Icon.

## [1.0.0-rc2] — 2026-12-08
### Added & Upgraded
- **Stylish Unicode Fonts (`UnicodeFontStyler` + `StylishFontStyle`):** Added 12 typographic styles (`Default`, `Bold`, `Italic`, `Bold Italic`, `Gothic`, `Bold Gothic`, `Script`, `Typewriter`, `Outline`, `SmallCaps`, `Circled`, `Fullwidth`) that dynamically restyle both the keyboard key caps (`KeyRenderer`) and typed/committed English text (`KeyboardService`).
- **Customizable Dual Toolbar + Tap Gradient Wave:** Removed fixed AI rewrite/grammar pills and replaced the top bar (`ToolbarSuggestionView`) with a user-customizable horizontally-scrollable tool strip (`Fonts`, `Emoji`, `GIFs`, `Clipboard`, `Draw`, `Translate`, `Settings`, `Snippets`, `AI`, `NumPad`, `Modes`, `Themes`, `Voice`, `Incognito`) plus a left-to-right outward gradient ripple wave on tap and inline scrollable strips (`←` + items).
- **Recent Emoji Strip & Full Emoji Catalog:** Added a scrollable recent/popular Emoji strip directly above QWERTY with `•••` panel access and expanded `EmojiCatalog` across 9 categories (`Smileys`, `People`, `Animals & Nature`, `Food & Drink`, `Activities`, `Travel & Places`, `Objects`, `Symbols & Hearts`, `Flags`).
- **Offline Handwriting Draw Pad (`HandwritingRecognizer` + `HandwritingCanvasView`):** Added English & Hindi finger-drawing recognition (`PanelMode.HANDWRITING`) with live top candidate suggestion chips, `Clear`, `Space`, `⌫`, and `EN / हिन्दी` language switching.
- **Key Sizing, Swipe-Right Number Pad & Companion App Polish:** Expanded key size (`85%–150%`) and keyboard height (`80%–145%`) sliders, added horizontal swipe-right gesture (`TouchHandler`) to open the `0–9` Number Pad (swipe-left to return), and added `ToolbarAndFontSettingsScreen` plus Home quick-size & top-bar customization cards (`54` unit test cases passing across `16` suites).

## [1.0.0-rc1-ui] — 2026-12-08
### Changed
- **AMOLED Dark UI & Feature Hub Redesign:**
  - Updated `BuiltInThemes.Dark` and `KeyboardThemeTokens.DefaultDark` to a deep AMOLED dark palette (`#0B0C0F` background, `#23262D` matte charcoal keys, `#191C22` functional keys, `#137E7A` teal accent, borderless keys with subtle depth shadow in `KeyRenderer`).
  - Upgraded `KeyPopupController` with a taller capsule key preview and clean rounded alternates bar.
  - Rebuilt `ToolbarSuggestionView` into a sleek two-tier Canvas strip: adaptive top strip (`✨ Rewrite`, `abc Grammar`, `📝 Summarize`, `文A Translate` pills, live suggestion candidates + `×` dismiss, or Incognito/Voice banner) over a clean minimalist bottom action row (4-dot Grid Hub, Mic, Emoji, Clipboard, AI Assistant, `123`, Language switcher, Themes/Gaming).
  - Restructured `ProductivityPanelHost` with a context-aware bottom footer bar (`⌨` back, active accent underline, `⌫` in Emoji/Symbols), category icon row + 7-column Emoji grid, elevated multi-line Clipboard cards, `+ Add Snippets` card, clean AI Assistant cards, and a 4-column **Feature Hub Grid** (`PanelMode.MODES`) grouping all 12 tools alongside the Layout Form Factor switcher and Privacy/Incognito toggles.
  - Applied matching AMOLED dark palette and `"privacy"`/`"modes"` deep-tab routing to `SettingsActivity`.

## [1.0.0-rc1] — 2026-12-08
### Added & Verified (Phase 10 — Final QA & Release Candidate)
- **Versioning & Release Signing:** Bumped application version to `versionCode = 10` (`versionName = "1.0.0-rc1"`) in `app/build.gradle.kts` with optional release keystore support via `keystore.properties` or `MYKEYBOARD_KEYSTORE_*` environment variables (and ignored `keystore.properties` in `.gitignore`).
- **Final Source & Lint Audit:** Verified zero references to excluded features (swipe typing, personal dictionary, custom key layout editor), zero forbidden permissions (`AccessibilityService`, `READ_CONTACTS`, `SYSTEM_ALERT_WINDOW`), and zero direct `android.util.Log` calls in Kotlin sources; annotated `KeyboardService.onTrimMemory` for API 26–35 compatibility.
- **Release Candidate Verification:** Verified `.\gradlew.bat assembleDebug :app:assembleRelease test :app:lintDebug --console=plain` (`app-debug.apk`, R8-minified & shrunk `app-release-unsigned.apk`, `mapping.txt`, `lintDebug` with `0` errors / `40` warnings, and `49` distinct unit test cases passing across `14` test suites).
- **Documentation Sync:** Updated `README.md`, `KNOWN_LIMITATIONS.md`, `DEVELOPMENT_ROADMAP.md`, and `CHANGELOG.md` for Release Candidate 1.

## [0.9.0-phase9] — 2026-12-08
### Added & Hardened
- **Phase 9 — Security Hardening & Performance Optimization:**
  - Fixed end-to-end Incognito synchronization between `SettingsRepository.incognitoMode`, `DefaultPrivacyController`, `KeyboardStateMachine`, `ClipboardMonitor`, `EmojiUsageRepository`, and AI Assistant in `KeyboardService`.
  - Added `DataRetentionManager` in `:data` (`enforceRetentionPolicies`, `clearUnpinnedClipboardHistory`, `wipeAllClipboardHistory`) and wired one-time background retention cleanup on user unlock in `MykeyboardApplication`.
  - Enabled debug-only `StrictMode` network, slow-call, and leak detection in `MykeyboardApplication` (`ApplicationInfo.FLAG_DEBUGGABLE`).
  - Hardened `app/proguard-rules.pro` with explicit keep rules (`KeyboardService`, `SettingsActivity`, `PermissionProxyActivity`, `MykeyboardApplication`, WorkManager, Room, LiteRT, ML Kit) alongside `android.util.Log.v/d/i` stripping.
  - Optimized Canvas rendering in `KeyRenderer` with offscreen static layer bitmap caching (eliminating full-grid redraws on key press/release while dynamically overlaying pressed/cursor-active keys) and `releaseCaches()` wired into `KeyboardView.onDetachedFromWindow()` and `KeyboardService.onFinishInputView`/`onTrimMemory(TRIM_MEMORY_UI_HIDDEN)`.
  - Added `PrivacySettingsScreen` (`More -> Privacy`) exposing Global Incognito Mode toggle, Clipboard Capture toggle, Prune Expired / Clear Unpinned / Wipe All Clipboard actions, and documented security guarantees.
  - Added Phase 9 privacy, retention, and latency unit tests (`SensitiveFieldDetectorTest`, `DataRetentionManagerTest`, `KeyboardLayoutManagerTest`, `LocalIntelligenceTest`); verified `.\gradlew.bat assembleDebug :app:assembleRelease test` (`49` distinct unit test cases passing, R8 release minification & resource shrinking succeeded).

## [0.8.0-phase8] — 2026-12-08
### Added
- **Phase 8 — Advanced Keyboard Modes:**
  - Added `PanelMode.MODES` and `AdvancedModePreferences` (`formFactor`, `oneHandedWidthFraction`, `splitGapDp`, `cursorGestureEnabled`, `cursorGestureSensitivity`, `gamingModeEnabled`, `gamingDisableSound`, `gamingDisableHaptics`, `gamingDisableAnimations`) across `:core`, `:data`, `:ime`, and `:ui`.
  - Implemented Spacebar horizontal cursor control in `TouchHandler` (`cursorActivationSlopPx`, `cursorStepPx` scaled by sensitivity, Space tap suppression after drag), `KeyRenderer` (`"◀ Cursor ▶"` active feedback), and `KeyboardService` (`inputController.moveHorizontal(deltaSteps)` + light haptic ticks).
  - Implemented One-Handed mode (`ONE_HANDED_LEFT`, `ONE_HANDED_RIGHT`, adjustable width `72%–90%`) with side gutter (`Expand` to `DOCKED` & `Swap` side controls).
  - Implemented Floating keyboard (`LayoutFormFactor.FLOATING`) inside the IME window (no `SYSTEM_ALERT_WINDOW`) using draggable top bar (`"☰ Drag Floating"` + `"Dock"`), scaled floating height, `onEvaluateFullscreenMode()`, and `onComputeInsets` (`TOUCHABLE_INSETS_REGION`) so touches outside the card pass through to the host app.
  - Implemented Split keyboard (`LayoutFormFactor.SPLIT`) in `KeyboardLayoutManager` dividing rows into left/right halves with adjustable center gap (`36–140 dp`) and split left/right thumb Space keys (`space_left`, `space_right`).
  - Implemented dedicated Gaming Mode (`isGamingMode`) suppressing key preview popups, RGB animations, background AI/spell suggestions, and optional sound/haptics.
  - Linked `formFactor` and `gamingModeEnabled` to `KeyboardProfile` (`RoomProfileRepository`) and added `PanelMode.MODES` (`🎛` / `🎮` toolbar button) + **Advanced Keyboard Modes & Gaming** settings in `ProfilesAndTypingScreen`.
  - Added Phase 8 unit tests across `:core` (`KeyboardStateMachineTest`), `:data` (`SettingsRepositoryTest`), and `:ime` (`KeyboardLayoutManagerTest` with pure JVM `KeyBox` geometry); verified `.\gradlew.bat assembleDebug test` (`45` distinct unit test cases passing).

## [0.7.0-phase7] — 2026-12-08
### Added
- **Phase 7 — Optional Advanced AI & Voice Typing:**
  - Added `OfflineGrammarAndSentenceEngine` (`GrammarEngine` & `SentenceCorrectionEngine`) with issue explanations, meaning-preserving fixes, and strict enable/privacy gating.
  - Integrated LiteRT (`com.google.ai.edge.litert:litert:1.0.1`) and `LiteRtModelManager` with SAF `.tflite` import, SHA-256 verification, 256 MB free-RAM guard, lazy loading, 90s idle auto-unload, and `onFinishInputView`/`onTrimMemory` cleanup.
  - Added `ModelDownloadWorker` (`androidx.work:work-runtime-ktx:2.10.0`) for optional user-initiated HTTPS model downloads with `Range` resume and SHA-256 verification (no Retrofit/OkHttp added).
  - Implemented `LiteRtSummarizationEngine` (honestly reports `MODEL_NOT_INSTALLED` unless an optional summarization model is imported/verified).
  - Integrated ML Kit On-Device Translation (`com.google.mlkit:translate:17.0.3`) via `MlKitTranslationEngine` supporting explicit pack downloads/deletions and strictly offline translation once downloaded.
  - Implemented `AndroidVoiceRecognitionEngine` (`createOnDeviceSpeechRecognizer` on API 31+ / offline preference fallback) + `PermissionProxyActivity` for user-initiated `RECORD_AUDIO` permission handling.
  - Added `PanelMode.AI_ASSISTANT` (`✨`) and `🎙` Voice button to `ToolbarSuggestionView`, `ProductivityPanelHost`, and `KeyboardService` (with explicit Accept & Replace / Discard preview—never auto-replacing text).
  - Upgraded `IntelligenceSettingsScreen` with all 8 independent AI toggles and **Model Manager** (LiteRT import/HTTPS download/delete, ML Kit translation packs, Voice readiness).
  - Added `OfflineGrammarAndSentenceEngineTest`; verified `.\gradlew.bat assembleDebug test` (`42` distinct unit test cases / `66` variant executions passing).

## [0.6.0-phase6] — 2026-12-08
### Added
- **Phase 6 — Offline Intelligence (Lightweight Tier):**
  - Added `AiPreferences`, `ModelType`, and `ModelMetadataItem` in `:core` and persisted independent intelligence toggles (`smartWordSuggestionsEnabled`, `nextWordPredictionEnabled`, `autoSpellCorrectionEnabled`) in `DataStoreSettingsRepository`.
  - Upgraded Room `AppDatabase` to `version = 3` with explicit `MIGRATION_2_3`, `ModelMetadataEntity`, `ModelMetadataDao`, `RoomModelRepository`, and exported schema `3.json`.
  - Implemented offline frequency-ranked vocabularies and language-aware bigram tables (`PredictionLexicons`) for English, Hindi (Devanagari), and Hinglish in `:intelligence`.
  - Implemented `LocalPredictionEngine` (cancellable prefix completion + next-word prediction) and `SymSpellChecker` (Symmetric-Delete + Damerau-Levenshtein correction with mid-sentence proper-noun, numeric, and email/URL preservation).
  - Wired non-blocking Intelligence Path into `KeyboardService` and `ToolbarSuggestionView` (including 1-tap `×` dismiss for suggestion strip and zero suggestions in password fields).
  - Added `IntelligenceSettingsScreen` (`AI` tab) and reorganized 5-tab navigation in `SettingsActivity`.
  - Added Phase 6 unit tests (`LocalIntelligenceTest`, `ModelRepositoryTest`); verified `.\gradlew.bat assembleDebug test` (`38` distinct unit test cases / `58` variant executions passing).

## [0.5.0-phase5] — 2026-12-08
### Added
- **Phase 5 — Productivity Suite:**
  - Upgraded Room `AppDatabase` to `version = 2` with explicit non-destructive `MIGRATION_1_2` and exported schema `2.json`, adding `clipboard_entries`, `snippets`, `custom_shortcuts`, `quick_contact_entries`, `local_gifs`, and `emoji_usage`.
  - Implemented `RoomClipboardRepository` & `ClipboardMonitor` (indexed pagination, SHA-256 deduplication, pin/unpin, search, retention & byte limits, Android 13+ `EXTRA_IS_SENSITIVE` filtering, Incognito/password pause, and transparent OS restriction notes).
  - Implemented isolated `SnippetRepository`, `ShortcutRepository` (exact-boundary trigger matching with confirmation chip or optional Spacebar expansion), `QuickContactRepository` (user-entered email/phone only; zero Contacts permission), `LocalGifRepository` (SAF `.gif` import + header validation + 8 MB cap), and `EmojiUsageRepository`.
  - Added dedicated `KeyboardMode.NUMBER_PAD` (`3x4` digits + operators + `ABC`), offline `EmojiCatalog` (search + categories), and `KaomojiAndSymbolsCatalog` (`Kaomoji`, `Math`, `Currency`, `Arrows & Special`).
  - Added `ProductivityPanelHost` in `:ime` (with inline Emoji & Clipboard search mode using `KeyboardView` without losing host editor focus), `DateFormatPreset` insertion, and `FileProvider` + `InputConnectionCompat.commitContent` GIF insertion with `EditorInfoCompat.getContentMimeTypes` checks.
  - Added `ProductivityManagersScreen` in `:ui` (Clipboard Manager, Snippets & Shortcuts Manager, Contacts & Date/Time Formats, Local GIFs Manager).
  - Added Phase 5 unit tests (`ProductivityRepositoriesTest`, Number Pad test in `KeyboardLayoutManagerTest`); verified `.\gradlew.bat assembleDebug test` (`34` distinct unit test cases / `50` variant executions passing).

## [0.4.0-phase4] — 2026-12-08
### Added
- **Phase 4 — Settings App, Themes & Profiles:**
  - Configured Room `2.6.1` + KSP `2.0.21-1.0.28` in `:data` with schema export (`data/schemas/com.mykeyboard.data.database.AppDatabase/1.json`), `ThemeEntity`, `KeyboardProfileEntity`, `ThemeDao`, and `ProfileDao` (WAL mode, Direct-Boot safe).
  - Implemented built-in themes (`Dark`, `Light`, `Ocean Dusk` gradient, `Amber Sunset` gradient, `Cyber Neon`, and optional animated `RGB Gaming`), `KeyStyle` (`ROUNDED` vs `SQUARE`), key transparency, key borders, and font selection (`Default`, `Clean Medium`, `Serif`, `Monospace`, and SAF-imported `.ttf`/`.otf` fonts).
  - Implemented `ThemeAssetStorage` and `RoomThemeRepository` for SAF photo & font import into app-private storage, off-thread downsampling/WebP caching, luminance-based palette selection, and guaranteed fallback to `BuiltInThemes.Dark` on missing/corrupt assets.
  - Implemented `RoomProfileRepository` for creating, updating, switching, and deleting keyboard profiles (binding theme, language, and typing preferences).
  - Upgraded `KeyRenderer`, `KeyboardView`, `ToolbarSuggestionView`, `KeyPopupController`, and `KeyboardService` to support gradients, pre-scaled photo backgrounds with contrast scrim, custom fonts, transparency, lifecycle-aware throttled RGB border animations (`onFinishInputView` / `onTrimMemory`), and a toolbar `Themes` shortcut.
  - Rebuilt `:ui` (`SettingsActivity`, `ThemeGalleryScreen`, `ProfilesAndTypingScreen`) into a 4-tab Material 3 Compose app (Home + Live Keyboard Preview, Theme Gallery + Customizer, Languages, Profiles & Typing).
  - Added Phase 4 unit tests (`ThemeConfigTest`, `ThemeRepositoryTest`); verified `.\gradlew.bat assembleDebug test` (`30` distinct unit tests / `44` variant executions passing).

## [0.3.0-phase3] — 2026-12-08
### Added
- **Phase 3 — Language Engine (English, Hindi Devanagari, Hinglish):**
  - Implemented `DevanagariUnicodeComposer` in `:language` for consonant+matra attachment, orphan matra -> independent vowel conversion, virama conjuncts, codepoint-safe decomposition, grapheme cluster splitting, and canonical Unicode NFC normalization.
  - Implemented `OfflineTransliterationEngine` + `HinglishLexicon` combining a compact offline lexicon with a phonetic beam-search transducer for OOV Romanized Hindi words (`< 5 ms` off main thread).
  - Implemented `HindiEngine`, `HinglishEngine`, `LanguageDetector` (advisory only), and modular `LanguagePackRegistry` in `:language`.
  - Added Devanagari InScript-mobile layout (with Devanagari digit hints/alternates, conjuncts, nukta, chandrabindu, visarga, danda) and `LanguageId.HINDI`/`HINGLISH` switching to `KeyboardLayoutManager`, `KeyRenderer`, and `method.xml` (`hi_IN` subtype).
  - Added Canvas-rendered `ToolbarSuggestionView` with up to 3 cancellable suggestion/transliteration chips, language switch pill, and password/incognito status indicator.
  - Wired Dual-Path async Hinglish suggestion pipeline + `onUpdateSelection` cursor safety in `KeyboardService` (never blocks keystroke insertion; never clears committed text on language switch).
  - Persisted active language, enabled language packs, and `hinglishAutoConvertOnSpace` in `DataStoreSettingsRepository` and added Compose controls in `SettingsActivity`.
  - Added Phase 3 unit tests across `:language`, `:ime`, and `:data`; verified `.\gradlew.bat assembleDebug test` (`26` distinct unit test cases / `36` variant executions passing).

## [0.2.0-phase2] — 2026-12-07
### Added
- **Phase 2 — Core Keyboard Engine:**
  - Added toggleable dedicated `0–9` number row in `KeyboardLayoutManager` (with automatic `1..0` digit hints and alternates on the top QWERTY row when disabled).
  - Added full Symbols Page 1 (`?123`) and Symbols Page 2 (`=\<`) layouts with math, currency, and typographic symbols.
  - Added `KeyPopupController` (non-touchable reusable `PopupWindow`) for key press previews (auto-suppressed in password fields) and drag-to-select long-press alternate characters.
  - Upgraded `TouchHandler` with configurable `longPressDelayMs`, configurable & accelerating `backspaceRepeatIntervalMs`, and sub-8ms hardware bounce deduplication.
  - Upgraded `FeedbackController` with intensity-scaled haptics (`hasAmplitudeControl()` amplitude scaling + duration fallback) and volume-scaled keypress audio (`AudioManager.playSoundEffect(effectType, volume)`).
  - Added `DataStoreSettingsRepository` in `:data` (`androidx.datastore:datastore-preferences:1.1.1`) with Direct Boot safety and reactive `StateFlow`.
  - Added live Compose controls in `SettingsActivity` for Number Row, Key Preview Popup, Key Size, Keyboard Height, Vibration Intensity, Sound Volume, Long-Press Delay, Backspace Repeat Speed, plus Search and Password sandbox fields.
  - Added unit tests in `:ime` (`KeyboardLayoutManagerTest`) and `:data` (`SettingsRepositoryTest`); verified `.\gradlew.bat assembleDebug test` (`15` distinct unit tests / `23` variant executions passing, `app-debug.apk` built).

## [0.1.0-phase1] — 2026-12-07
### Added
- **Phase 1 — Project Foundation:**
  - Configured multi-module Gradle Kotlin DSL project (`:app`, `:core`, `:ime`, `:language`, `:intelligence`, `:data`, `:privacy`, `:ui`) with version catalog (`gradle/libs.versions.toml`) and Gradle wrapper properties (`8.10.2`).
  - Implemented `:core` domain models, `InputController`/`CursorController` contracts, and `KeyboardStateMachine` (Shift, Caps Lock, symbol layers, editor actions, composing revision tracking).
  - Implemented `:privacy` (`SensitiveFieldDetector`, `DefaultPrivacyController`) for password variation detection, `IME_FLAG_NO_PERSONALIZED_LEARNING`, and Incognito policy evaluation.
  - Implemented `:ime` (`KeyboardService`, `KeyboardView`, `KeyRenderer`, `TouchHandler`, `KeyboardLayoutManager`, `AndroidInputController`, `FeedbackController`) with Canvas-based QWERTY + basic symbols rendering, multi-touch rollover typing, long-press backspace repeat, and Direct Boot safety.
  - Implemented `:ui` (`SettingsActivity`) in Jetpack Compose with live IME enable/default status check, haptic/sound toggles, and typing test field.
  - Registered `KeyboardService`, `method.xml`, backup exclusion rules, and `MykeyboardApplication` in `:app`.
  - Added unit tests in `:core`, `:language`, and `:privacy`.
  - Verified Windows Android Studio (`2026.2.3.6`), JDK (`jbr-21.0.11` + Studio bundled `jbr` `25.0.4.1`), Android SDK (`android-35`, `android-37.0`, `build-tools` `34.0.0`/`36.0.0`), ADB (`37.0.3`), Gradle Wrapper (`8.10.2` + `gradle-wrapper.jar`), `assembleDebug` (`app-debug.apk`), and all JVM unit tests (`10` distinct test cases across `:core`, `:language`, `:privacy` — `13` total variant executions including debug/release).
  - Updated `:core` and `:language` `build.gradle.kts` from `jvmToolchain(17)` to Java/Kotlin 17 target compatibility so Gradle compiles cleanly with installed JDK 21 without requiring a separate JDK 17 install.

## [0.0.1-arch] — 2026-12-07
### Added
- Completed Phase 0 architecture, requirements analysis, and technical specification suite:
  - `README.md`, `PRD.md`, `HLD.md`, `LLD.md`
  - `DATABASE_SCHEMA.md`, `API_AND_INTERFACE_DESIGN.md`
  - `UI_UX_GUIDELINES.md`, `PERFORMANCE_GUIDELINES.md`, `SECURITY_AND_PRIVACY.md`
  - `TESTING_STRATEGY.md`, `DEVELOPMENT_ROADMAP.md`, `KNOWN_LIMITATIONS.md`
- Defined strict 9-module acyclic Gradle architecture (`:app`, `:core`, `:ime`, `:language`, `:intelligence`, `:data`, `:privacy`, `:ui`, `:benchmark`).
- Explicitly scoped out excluded features (swipe typing, custom key layout editor, personal dictionary).
