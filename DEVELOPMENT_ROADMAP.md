# Development Roadmap & Traceability Matrix — FastKeyboard

## 1. Feature-to-Module Traceability Matrix

| Feature Area | Module(s) | Primary Components | Target Phase |
| :--- | :--- | :--- | :--- |
| **M1: Basic Typing** (QWERTY, number row, Shift/Caps, Backspace + repeat, Enter actions, symbols, long-press, vibration, sound, key size, sensitive fields) | `:app`, `:core`, `:ime`, `:privacy` | `KeyboardService`, `KeyboardView`, `KeyRenderer`, `TouchHandler`, `InputController`, `KeyboardLayoutManager`, `FeedbackController`, `SensitiveFieldDetector` | Phase 1–2 |
| **M2: Hindi & Multilingual** (English, Hindi Devanagari, Hinglish transliteration, bilingual, language switch, Unicode composition, modular packs) | `:core`, `:language`, `:ime` | `LanguageEngine`, `EnglishEngine`, `HindiEngine`, `HinglishEngine`, `UnicodeComposer`, `TransliterationEngine`, `LanguageDetector`, `LanguagePackRegistry` | Phase 3 |
| **M3A–E: Core Offline Intelligence** (Smart suggestions, next-word prediction, auto spell-check, grammar, sentence correction) | `:intelligence`, `:data`, `:ime` | `PredictionEngine`, `SpellChecker`, `GrammarEngine`, `SentenceCorrectionEngine`, `ModelManager` | Phase 6–7 |
| **M3F–H: Optional AI & Voice** (Summarization, offline Translation, Voice-to-Text) | `:intelligence`, `:data`, `:ime`, `:ui` | `SummarizationEngine`, `TranslationEngine`, `VoiceRecognitionEngine`, `ModelManager`, `PermissionProxyActivity` | Phase 7 |
| **M4: Customization & Themes** (Dark/Light, SAF photo bg, RGB/Neon/Gradient, fonts, borders, transparency, height, rounded/square, Theme Gallery) | `:data`, `:ime`, `:ui` | `ThemeRepository`, `ThemeAssetStorage`, `KeyRenderer`, `ThemeGalleryScreen` | Phase 4 |
| **M5: Productivity** (Clipboard history/pin/search/retention, Snippets, Shortcuts, Number panel, Date/Time, Email/Phone quick entries, Emoji search, Local GIFs, Kaomoji/Symbols) | `:data`, `:ime`, `:ui` | `ClipboardRepository`, `SnippetRepository`, `ShortcutRepository`, `QuickContactRepository`, `LocalGifRepository`, `EmojiSearchIndex`, `ImePanels`, `ClipboardManagerScreen` | Phase 5 |
| **M6: Advanced Modes** (Cursor gesture, One-handed, Floating, Split, Gaming mode, Multiple profiles, Offline prediction) | `:core`, `:ime`, `:data`, `:ui` | `TouchHandler`, `CursorController`, `KeyboardService` (`onComputeInsets`), `KeyboardLayoutManager`, `ProfileRepository`, `AdvancedSettingsScreen` | Phase 4 & 8 |
| **M7: Privacy & Security** (Offline mode, no logging/passwords, Incognito, permissions, retention, backup exclusion, privacy policy) | `:privacy`, `:data`, `:app`, `:ui` | `PrivacyController`, `IncognitoManager`, `SensitiveFieldDetector`, `DataRetentionManager`, `PermissionManager`, `PrivacySettingsScreen` | Phase 2, 7, 9 |
| **Excluded Features** (Swipe typing, Custom key layout editor, Personal dictionary) | **NONE** | Explicitly out of scope; verified absent in audits | N/A |

---

## 2. Realistic 10-Phase Development Plan

### Phase 1 — Project Foundation (Installable Working Skeleton) — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** Root Gradle Kotlin DSL setup (`:app`, `:core`, `:ime`, `:data`, `:language`, `:intelligence`, `:privacy`, `:ui`), `AndroidManifest.xml` with `KeyboardService` + `method.xml` + `SettingsActivity`, `KeyboardView` + `KeyRenderer` + `TouchHandler` + `InputController`, basic activation guide screen in Compose.
- **Status:** Gradle Wrapper (`8.10.2`), `assembleDebug` (`app/build/outputs/apk/debug/app-debug.apk`), and JVM unit tests (`:core`, `:language`, `:privacy`) executed and passed on Windows. On-device/emulator installation (`adb devices` currently empty) remains pending device attachment.
- **Exit Gate:** `./gradlew assembleDebug` succeeds; APK installs; FastKeyboard can be enabled in Android Settings and types basic lowercase/uppercase letters into Notes/Chrome.

### Phase 2 — Core Keyboard Engine — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** QWERTY, toggleable 0–9 number row, Shift/Caps Lock, codepoint/surrogate-safe Backspace + configurable continuous repeat, Symbols Page 1 & 2, long-press alternate character popups, intensity-scaled vibration, volume-scaled sound, adjustable key size/height, and DataStore persistence.
- **Status:** Implemented across `:core`, `:data`, `:ime`, `:ui`, and `:app`; `.\gradlew.bat assembleDebug test` verified (`app-debug.apk` + `15` distinct unit test cases passing). Real-device IME interactive testing remains pending device/emulator attachment.
- **Exit Gate:** Fully functional basic keyboard verified on device across text, search, and password fields.

### Phase 3 — Language Engine (English, Hindi, Hinglish) — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** `LanguageEngine` contract & `LanguagePackRegistry`; `EnglishEngine`; `HindiEngine` + `UnicodeComposer` (Devanagari consonants, matras, virama conjuncts, NFC normalization, safe cursor handling); `HinglishEngine` + offline `TransliterationEngine` (lexicon + phonetic beam-search fallback); suggestion strip chips with non-blocking async pipeline; non-disruptive `LanguageDetector`; persistent language switch key.
- **Status:** Implemented across `:core`, `:data`, `:language`, `:ime`, `:ui`, and `:app`; `.\gradlew.bat assembleDebug test` verified (`app-debug.apk` + `26` distinct unit test cases passing). Real-device bilingual typing verification remains pending device/emulator attachment.
- **Exit Gate:** Comprehensive unit tests for Devanagari composition, deletion, and Hinglish transliteration pass; bilingual typing works smoothly without UI stalls.

### Phase 4 — Settings App, Themes & Profiles — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** DataStore reactive settings pipeline, Room `Theme` & `KeyboardProfile` tables, Theme Gallery in Compose, SAF custom photo background import & pre-scaled cache, built-in Dark/Light/Gradient/Neon/optional-RGB themes, custom/imported fonts, key borders/transparency/rounded-vs-square/height controls, Live Keyboard Preview screen, multi-profile switching.
- **Status:** Implemented across `:core`, `:data`, `:ime`, `:ui`, and `:app` with exported Room schema `1.json`; `.\gradlew.bat assembleDebug test` verified (`app-debug.apk` + `30` distinct unit test cases passing). Real-device SAF photo/font picking & RGB visual checks remain pending device/emulator attachment.
- **Exit Gate:** Theme & profile switches apply immediately to the active keyboard without restart; contrast safeguards tested on bright/dark photos; corrupt image fallback verified.

### Phase 5 — Productivity Suite — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** Room `ClipboardEntry` (indexed, paginated, search, SHA-256 deduplication, pin/unpin, retention cleanup, `EXTRA_IS_SENSITIVE` guard), Snippets CRUD, Custom Shortcuts (`mymail`), quick Email/Phone entries (no Contacts access), Date/Time format insertion, dedicated Number panel, offline Emoji search & Recent/Frequent tracking, Kaomoji/Math/Currency symbols panel, local SAF-imported GIFs via `FileProvider` + `commitContent`.
- **Status:** Implemented across `:core`, `:data`, `:privacy`, `:ime`, `:ui`, and `:app` with Room `MIGRATION_1_2` & schema `2.json`; `.\gradlew.bat assembleDebug test` verified (`app-debug.apk` + `34` distinct unit test cases passing). Instrumented Room migration & real-app `commitContent` GIF tests remain pending device/emulator attachment.
- **Exit Gate:** Integration tests for Room pagination, deduplication, and `commitContent` MIME checks pass; all panels functional inside IME.

### Phase 6 — Offline Intelligence (Lightweight Tier) — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** Compact offline lexicon/bigram `PredictionEngine` (English, Hindi, Hinglish), SymSpell `SpellChecker` with proper-noun preservation, independent AI settings toggles, `ModelMetadata` Room v3 tracking for bundled/local assets.
- **Status:** Implemented across `:core`, `:data`, `:intelligence`, `:ime`, `:ui`, and `:app` with Room `MIGRATION_2_3` & schema `3.json`; `.\gradlew.bat assembleDebug test` verified (`app-debug.apk` + `38` distinct unit test cases passing). Real-device prediction/latency profiling remains pending device attachment.
- **Exit Gate:** Predictions return in `< 5 ms` off main thread; cancellation prevents stale chips; password/incognito fields suppress all suggestions/learning.

### Phase 7 — Optional Advanced AI & Voice Typing — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** `ModelManager` (SHA-256 verification, RAM guard, lazy load, 90s idle unload, WorkManager optional HTTPS download/SAF local import/delete UI in Model Manager), offline `GrammarEngine` & `SentenceCorrectionEngine`, LiteRT `SummarizationEngine`, ML Kit On-Device `TranslationEngine`, `VoiceRecognitionEngine` (`createOnDeviceSpeechRecognizer` on API 31+ / offline check + `PermissionProxyActivity` for `RECORD_AUDIO`).
- **Status:** Implemented across `:core`, `:data`, `:intelligence`, `:ime`, `:ui`, and `:app`; `.\gradlew.bat assembleDebug test` verified (`app-debug.apk` + `42` distinct unit test cases passing). Real-device ML Kit translation downloads, LiteRT `.tflite` inference, and on-device speech recognition tests remain pending device attachment.
- **Exit Gate:** All AI features cleanly report `Unavailable` when models are absent or RAM is low; offline mode works with zero crashes; voice stops cleanly on `onFinishInputView`.

### Phase 8 — Advanced Keyboard Modes — **BUILD & UNIT TESTS VERIFIED**
- **Scope:** Spacebar horizontal cursor gesture with visual feedback, One-Handed mode (Left/Right + adjustable width & Expand/Swap gutter), Floating keyboard (`onComputeInsets` `TOUCHABLE_INSETS_REGION` + drag handle), Split keyboard for wide/landscape screens (`splitGapDp` & split thumb Space keys), Gaming mode (minimal animations/popups/AI inference/sound/haptic options), profile-linked layouts.
- **Status:** Implemented across `:core`, `:data`, `:ime`, and `:ui`; `.\gradlew.bat assembleDebug test` verified (`app-debug.apk` + `45` distinct unit test cases passing). Real-device floating window `onComputeInsets` pass-through & interactive gesture checks remain pending device/emulator attachment.
- **Exit Gate:** All 4 form factors transition cleanly and restore to Docked mode without breaking host app resizing or touch targets.

### Phase 9 — Security Hardening & Performance Optimization — **BUILD, R8 RELEASE & UNIT TESTS VERIFIED**
- **Scope:** Full privacy audit (backup exclusions, log stripping, Direct Boot safety), Incognito mode end-to-end verification, `DataRetentionManager`, debug `StrictMode`, `onTrimMemory`/static Canvas offscreen layer caching, JVM latency & retention stress tests, ProGuard/R8 release verification.
- **Status:** Implemented across `:privacy`, `:data`, `:ime`, `:ui`, and `:app`; `.\gradlew.bat assembleDebug :app:assembleRelease test` verified (`app-debug.apk`, R8-minified `app-release-unsigned.apk`, `mapping.txt`, and `49` distinct unit test cases passing). On-device Macrobenchmark/JankStats profiling and physical device StrictMode/memory stress remain pending device/emulator attachment.
- **Exit Gate:** Benchmark targets measured and documented; zero critical memory leaks or main-thread I/O violations in StrictMode.

### Phase 10 — Final QA & Release Candidate — **BUILD, LINT, R8 & UNIT TESTS VERIFIED (v1.0.0-rc1)**
- **Scope:** Full unit + lint + security/scope audit + R8 release mapping verification, optional release signing configuration (`keystore.properties` / env vars), `versionCode = 10` / `versionName = "1.0.0-rc1"`, updated `README.md`, `CHANGELOG.md`, and `KNOWN_LIMITATIONS.md`.
- **Status:** Verified `.\gradlew.bat assembleDebug :app:assembleRelease test :app:lintDebug --console=plain` (`app-debug.apk`, R8-minified `app-release-unsigned.apk`, `mapping.txt`, `lintDebug` `0` errors, `49` unit test cases passing across `14` suites; all 3 exported Room schemas `1.json`–`3.json` present). Real-device app matrix (WhatsApp, Chrome, Notes, password fields), instrumented/Macrobenchmark suites, and physical-device offline mode remain pending device/emulator attachment.
- **Exit Gate:** Signed release APK verified end-to-end against every item in Section 19 (Definition of Done).
