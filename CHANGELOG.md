# Changelog

All notable changes to **Mykeyboard** (`com.mykeyboard.app`).

Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow [Semantic Versioning](https://semver.org/).

> **Basis:** this file is generated from the repository's build metadata and source artifacts (Gradle files, Room schema versions `1`–`3`, feature sets present in code, test suites, CI workflow). The repository history at derivation time contains a single merge commit, so entries below are reconstructed from **observable code capabilities and schema versions**, not from commit messages. Only the current version string (`1.0.0-rc1`, `versionCode 10`) is authoritative.

---

## [Unreleased]

### Added
- **Second-bar emoji order** — `Recent | Most Used` segmented toggle (default **Recent**) in Appearance under the Second Emoji bar; drives the second bar's Page 1 set (`ToolbarPreferences.secondBarEmojiFrequent`).
- **Number Pad Height** slider (50–145 %, `numpadHeightScale`) in Keys/Popups & Board Geometry directly below Feature Hub Height; applies only while the number pad is active.
- **Key Popup Size reaches every popup** — shared `KeyPopupController.showSimplePreview()` scales number-bar, second-bar, emoji/kaomoji, and press popups with `keyPopupSizeScale`.
- **Voice Listening bar restyle** — teal pill with 🎤 + "Listening..." + uppercase language chip + red stop; color/gradient/text-size settings under Appearance → Voice Input Bar (`voiceBarColor`, `voiceBarGradient`, `voiceBarTextScale`).
- **Offline-first voice fallback chain** — on-device (selected locale) → system (selected locale) → on-device `en-US` → system `en-US`, with actionable error copy when every stage fails.

### Changed
- Long-press alternates popup default **350 → 250 ms**; slider and `sanitize()` floor **200 → 150 ms** (`TouchHandler.updateTiming`, `SettingsRepository`).
- Next-word suggestions surface personal frequent words after the context stages; completions promote exact matches without ever outranking personal learned words.
- Second bar hides while the number pad is active.

### Fixed
- Numeric/phone field detection uses the official `InputType.TYPE_MASK_CLASS` / `TYPE_MASK_VARIATION` constants — ALPHA ↔ NUMBER_PAD auto-switch works (`69155b6`).
- Clipboard at-limit notice re-shows when the keyboard reopens (force-show on `onStartInputView`).
- Non-English voice locales no longer die with a raw "network / offline pack unavailable" error when an `en-US` stage can serve the session.

### Removed
- "Default Emoji Skin Tone" picker from Appearance (`bfa6083`); the emoji variation long-press popup still offers tones.
- Feature Hub Bottom Padding setting from the UI (preference key retained, ignored).
- Swipe-right-to-numbers settings toggle (the feature itself remains permanently enabled).

### Planned
- Room migration tests (v1 → v2 → v3) and a CI lint gate.
- Compose UI tests and screenshot/contrast goldens for all 7 built-in themes.
- Instrumented IME tests plus the full device matrix (API 26–35).
- Clipboard image clips, snippet variables (`{date}`, `{time}`, `{clipboard}`), per-app layout memory.

---

## [1.0.0-rc1] — 2025 · `versionCode 10`

First release candidate: complete offline IME, companion app, productivity suite, and privacy model.

### Added — Keyboard core
- `KeyboardService` (2,963 lines) with an explicit **Fast Path** (synchronous key commit/render) and **Intelligence Path** (cancellable async suggestions/AI).
- Custom Canvas keyboard: `KeyboardView`, `KeyRenderer` (zero-allocation `draw()`, vector icons, automatic ≥4.5:1 on-accent), `KeyboardLayoutManager` (QWERTY, Devanagari, symbols ×2, number pad).
- `TouchHandler`: roll-over typing, 8 ms hardware-bounce dedup, long-press alternates with drag-to-select, accelerating backspace repeat (25–120 ms), spacebar cursor gesture, swipe-right-to-numbers, glide typing.
- `GraphemeClusterHelper`: emoji-safe backspace for surrogate pairs, skin tones, variation selectors, keycaps, regional-indicator flags, and ZWJ sequences.
- 5 layout form factors: docked, one-handed left/right (0.72–0.90 width), floating (drag + dock), split (36–140 dp gap, split spacebar).
- Gaming mode with independent suppression of sound, haptics, and animations.
- Haptics (amplitude scaling with duration fallback) and optional key sounds.
- 12 stylish Unicode font styles applied to Latin text only; Devanagari preserved.
- 14 toolbar tools with a 7-tool default bar, dual-strip (tools ↔ suggestions) behavior, paged recent-emoji/number row, gradient/opacity/size customization.

### Added — Languages
- `LanguageId` → `ENGLISH (en)`, `HINDI (hi)`, `HINGLISH (hi-Latn)` with a registry that admits a pack only when layout + composer + tests exist.
- `EnglishBasicEngine`, `HindiEngine` (Devanagari composer: matras, independent vowels, virama conjuncts, nukta NFC), `HinglishEngine` (live Roman composing + Devanagari chips, optional auto-convert on space).
- `OfflineTransliterationEngine`: frequency-ordered lexicon + prefix lookup + phonetic beam search for OOV words, deterministic scoring.
- `HinglishLexicon`, advisory `LanguageDetector`, `DevanagariUnicodeComposer` grapheme splitting.
- Handwriting: finger-drawing canvas with guidelines and `HandwritingRecognizer` (29 English + 21 Hindi templates, cloud-distance scoring with closed-loop/top-bar biases).

### Added — Offline intelligence
- `LocalPredictionEngine`: prefix completions (personal-first, bucketed, case-preserving, exact-match promotion), next-word prediction (personal bigram → trigram → bigram → personal frequent words → starters → frequent), Glide decoding, bounded adaptive learning with `clearLearnedHistory()`.
- `SymSpellChecker`: symmetric-delete index + phonetic skeletons + Damerau-Levenshtein, preserving proper nouns, numbers, URLs/emails, and capitalization.
- `OfflineGrammarAndSentenceEngine`: subject-verb, pronoun, contraction, duplicate-word, `a`/`an` rules plus sentence polish — **suggestions only**.
- `LiteRtModelManager` + `LiteRtSummarizationEngine`: SHA-256 verification, 256 MB RAM guard, 90 s idle unload, `ModelDownloadWorker` with Range-resume and post-download hash check.
- `MlKitTranslationEngine`: on-device packs, explicit download/delete only, no silent downloads.
- `AndroidVoiceRecognitionEngine` (offline-first 4-stage locale fallback chain) + `DevanagariToHinglishConverter` + `VoiceLanguageCatalog` (Auto + 18 additional presets).
- Uniform `AiResult` (`Success`/`Unavailable`/`Error`) degradation contract.

### Added — Productivity
- Room v2 productivity tables: clipboard, snippets, custom shortcuts, quick contacts, local GIFs, emoji usage; Room v3 adds `model_metadata`.
- Clipboard history: SHA-256 dedup, pinning, paged search, count/byte/age retention, **at-limit notice instead of silent eviction**, and Android 13+ sensitive-clip skipping.
- Snippets and single-word shortcuts with optional confirmation and case-insensitive Fast-Path matching.
- Quick contacts (manual entry; no contacts permission) and 6 date/time presets.
- Emoji: Unicode 16.0 catalog (1,906 entries, 9 categories) with EN/HI/Hinglish search, skin tones, recent/frequent history, long-press variations, plus kaomoji/symbol groups.
- Local GIF import via SAF and sending through `FileProvider` + `commitContentUri` (API 28+ `ImageDecoder`, API 26–27 `Movie` fallback).
- `ProductivityPanelHost`: 9 panels with contextual headers, inline search, adaptive columns, and a 48 dp bottom dock.

### Added — Appearance & profiles
- 7 built-in themes (Midnight Dark, Crisp Light, Blush & Mauve, Ocean Dusk, Amber Sunset, Cyber Neon, RGB Gaming Animated), all unit-tested for WCAG AA contrast.
- Custom photo themes (downscaled to ≤1080×720 with light/dark estimation) and custom fonts (≤8 MB, header-validated), stored app-privately with canonical-path containment.
- Color studio, transparency clamping (0–0.88, key-alpha floor 28/255), rounded/square key styles.
- Keyboard profiles: immutable Default, create/switch/delete, settings write-back, unique names, default deletion guard.

### Added — Companion app
- `SettingsActivity` with 5 destinations (Home, Studio, Tools, AI, Settings), `singleTop` re-routing, and deep links through `extra_start_tab`.
- IME setup wizard with real enabled/selected status, translucent `PermissionProxyActivity` for mic permission, and a one-time `CustomizePromptActivity`.
- Material 3 Expressive design system: 5 width × 3 height window tiers, `NavigationBar` ↔ `NavigationRail` ↔ two-pane, spring motion tokens, bundled vector icons (no `material-icons-extended`).
- Screens: theme gallery/color studio, clipboard/snippet/shortcut/contact/GIF managers, 8 AI toggles + model manager, languages/profiles/haptics/privacy/about hub.

### Added — Privacy & security
- `SensitiveFieldDetector` (all password input variations + `IME_FLAG_NO_PERSONALIZED_LEARNING`) and `PrivacyController` / `InputPrivacyPolicy` gates.
- Incognito mode (learning, clipboard, and heavy AI off; suggestions on; offline forced) and locked-device incognito.
- `DataRetentionManager` enforcing clipboard retention once after unlock; explicit unpinned/all wipes.
- Manifest hardening: `allowBackup=false`, full backup/data-extraction exclusions, `usesCleartextTraffic=false`, system-only trust anchors, `allowCrossUidActivitySwitchFromBelow=false`, `FileProvider` limited to `files/gifs/`.
- Direct-Boot-aware service with `ensureHydrated()` gating on `UserManager.isUserUnlocked`.

### Added — Build & release
- 8-module Gradle build (`:app :core :ime :language :intelligence :data :privacy :ui`), version catalog, parallel/caching builds, `FAIL_ON_PROJECT_REPOS`.
- ABI splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`; no universal APK), resource configs limited to `en`/`hi`.
- R8 full mode + optimized resource shrinking; ProGuard strips `Log.v/d/i` and keeps IME/activities/`CoroutineWorker`/Room/LiteRT/ML Kit.
- Conditional release signing (V1/V2/V3) from `keystore.properties` or `MYKEYBOARD_KEYSTORE_*` env.
- CI workflow: unit tests → ephemeral keystore → `assembleDebug` + `assembleRelease` → `apksigner verify` + no `debuggable`/`testOnly` → APK publish to the movable `apk-build` tag.
- 68 JVM unit tests across 18 suites (core, language, data, ime, intelligence, privacy).

### Notes
- App version: `versionCode 10`, `versionName 1.0.0-rc1`; `minSdk 26`, `targetSdk/compileSdk 35`, Java/Kotlin target 17, Kotlin 2.0.21, AGP 8.7.3, Gradle 8.10.2.
- Room schema v3 identity hash `9555e28d50fde60f2efbdbcca0957d33`; migrations `1→2` (productivity) and `2→3` (model metadata) are explicit — no destructive fallback.

---

## Earlier milestones (reconstructed from schema versions and module layout)

### [0.3.x] — Room v2 "Productivity expansion"
- Added `clipboard_entries`, `snippets`, `custom_shortcuts`, `quick_contact_entries`, `local_gifs`, `emoji_usage` (+ 6 indices, 2 unique).
- Introduced the panel host, emoji catalog pipeline (JSON parser + search index), and clipboard retention controls.

### [0.2.x] — Room v1 baseline + Intelligence
- Added themes and profiles persistence, DataStore settings with `sanitize()`, local prediction, spell checking, grammar engine.
- Established the Fast Path / Intelligence Path split and the Jetpack Compose settings shell.

### [0.1.x] — Initial keyboard prototype
- Single-module Canvas keyboard, English-only QWERTY, shift/caps, backspace, haptics.
- First drafts of `KeyboardState`/`KeyboardStateMachine` and `InputController` abstractions.

---

## Versioning rules used by this project

| Change type | Version bump | Examples |
|---|---|---|
| New language pack, new panel, new AI capability | MINOR | `1.1.0` |
| Behavior fix, contrast fix, performance fix, copy change | PATCH | `1.0.1` |
| Room schema change | PATCH/MINOR **with a migration** | new entity + `MIGRATION_n_m` |
| New permission, component export change, signing change | MINOR + security review | — |
| Breaking profile/theme format change | MAJOR | `2.0.0` |

`versionCode` increases by 1 for every distributed build, regardless of semver component.
