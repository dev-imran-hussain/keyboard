# FastKeyboard — High-Performance Offline Android IME

**FastKeyboard** is a privacy-first, offline-first, native Android Input Method Editor (IME) and companion configuration application built in Kotlin. It prioritizes deterministic sub-16ms key responsiveness, minimal memory footprint, battery efficiency, and reliable **English**, **Hindi (Devanagari)**, and **Hinglish** typing—with optional, user-controlled on-device AI capabilities.

> **Project Status:** **Release Candidate 1 (`v1.0.0-rc1`)** — Phases 1–10 implemented, built (Debug + R8-minified Release), linted (`0` errors), and unit-tested (`49` unit test cases across `14` test suites); on-device app-matrix & benchmark QA pending device attachment.

---

## Core Engineering Principles

1. **Speed Above Everything (Dual-Path Execution):** Keystroke handling, character insertion, backspace, cursor control, and rendering run on a deterministic **Fast Path** that never waits for AI inference, database I/O, or disk access.
2. **Offline-First & Zero Telemetry:** All core typing, transliteration, spell checking, prediction, clipboard history, snippets, themes, and shortcuts operate 100% offline. No typed text is ever transmitted off-device. No backend, user account, or analytics SDK exists.
3. **Custom View + Canvas IME Surface:** The primary keyboard surface uses a custom `android.view.View` rendered directly via `Canvas` with pre-allocated `Paint` objects—avoiding ViewGroup bloat or Jetpack Compose initialization overhead in the IME process.
4. **Jetpack Compose Companion Settings App:** Configuration, Theme Gallery, Clipboard Manager, Snippet Manager, Model Manager, and Privacy controls are built with Jetpack Compose and Material 3.
5. **Least-Privilege Privacy:** No Accessibility Service, no Contact/SMS/Location access, automatic sensitive/password field protection, and explicit Incognito mode.

---

## Technology Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| Build System | Gradle Kotlin DSL + Android Gradle Plugin (AGP) |
| Target SDKs | `minSdk = 26` (Android 8.0), `compileSdk = 35`, `targetSdk = 35` |
| IME Surface | `InputMethodService` + Custom `View` & `Canvas` |
| Settings App UI | Jetpack Compose (Material 3) |
| Concurrency | Kotlin Coroutines (`Dispatchers.Main.immediate`, `Default`, `IO`) |
| Persistence | Room (structured data) + Jetpack DataStore (preferences) + App-private files (themes, GIFs, models) |
| Background Tasks | `WorkManager` (optional, user-initiated model download/verification only) |
| On-Device ML | LiteRT (quantized optional models), ML Kit Language ID & On-Device Translation, custom offline Hinglish FST/trie engine, SymSpell/trie prediction & spell checking |

---

## Proposed Gradle Module Structure

```text
FastKeyboard/
├── app/            # Application entry, lazy wiring, StrictMode (debug), Manifest, FileProvider, ProGuard/R8
├── core/           # Shared domain models, KeyboardState, KeyboardStateMachine, InputController, dispatchers
├── ime/            # KeyboardService, KeyboardView, KeyRenderer (static cache), TouchHandler, productivity/mode panels
├── language/       # LanguageEngine, English/Hindi/Hinglish engines, UnicodeComposer, Transliterator
├── intelligence/   # PredictionEngine, SpellChecker, Grammar, Summarization, Translation, Voice, LiteRT ModelManager
├── data/           # Room DB (v3 + 1->2->3 migrations), DataStore, Repositories, DataRetentionManager, file storage
├── privacy/        # PrivacyController, SensitiveFieldDetector, InputPrivacyPolicy
└── ui/             # Jetpack Compose settings screens (Home, Themes, Tools, AI & Model Manager, Languages/Profiles/Privacy)
```

---

## Build & Verification (Windows)

```powershell
$env:ANDROID_HOME = "C:\Users\emuhu\AppData\Local\Android\Sdk"
$env:JAVA_HOME = "C:\Users\emuhu\.jdks\jbr-21.0.11"
.\gradlew.bat assembleDebug :app:assembleRelease test :app:lintDebug --console=plain
```

- **Optional Release Signing:** Place `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) at repo root or set `FASTKEYBOARD_KEYSTORE_*` environment variables before running `:app:assembleRelease`.

---

## Documentation Index

| Document | Purpose |
| :--- | :--- |
| [PRD.md](file:///c:/Users/emuhu/Desktop/keyboard/PRD.md) | Product Requirements Document, feature scope, non-goals, and acceptance criteria |
| [HLD.md](file:///c:/Users/emuhu/Desktop/keyboard/HLD.md) | High-Level Design, 6-layer architecture, module dependency DAG, dual-path execution |
| [LLD.md](file:///c:/Users/emuhu/Desktop/keyboard/LLD.md) | Low-Level Design, class responsibilities, state machines, touch/render/transliteration pipelines |
| [DATABASE_SCHEMA.md](file:///c:/Users/emuhu/Desktop/keyboard/DATABASE_SCHEMA.md) | Normalized Room schema, indexes, pagination, FTS/search, retention & migration rules |
| [API_AND_INTERFACE_DESIGN.md](file:///c:/Users/emuhu/Desktop/keyboard/API_AND_INTERFACE_DESIGN.md) | Kotlin interfaces across `:core`, `:ime`, `:language`, `:intelligence`, `:data`, and `:privacy` |
| [UI_UX_GUIDELINES.md](file:///c:/Users/emuhu/Desktop/keyboard/UI_UX_GUIDELINES.md) | Keyboard ergonomics, theme contrast rules, toolbar/panel layout, Settings IA, empty/error states |
| [PERFORMANCE_GUIDELINES.md](file:///c:/Users/emuhu/Desktop/keyboard/PERFORMANCE_GUIDELINES.md) | Latency/RAM/CPU budgets, Canvas pooling, memory trimming, JankStats & Macrobenchmark plan |
| [SECURITY_AND_PRIVACY.md](file:///c:/Users/emuhu/Desktop/keyboard/SECURITY_AND_PRIVACY.md) | Threat model, password/incognito rules, permission justification, backup exclusions |
| [TESTING_STRATEGY.md](file:///c:/Users/emuhu/Desktop/keyboard/TESTING_STRATEGY.md) | Unit, integration, UI, device matrix, and performance benchmark test plans |
| [DEVELOPMENT_ROADMAP.md](file:///c:/Users/emuhu/Desktop/keyboard/DEVELOPMENT_ROADMAP.md) | 10-phase incremental implementation plan and feature-to-module traceability matrix |
| [CHANGELOG.md](file:///c:/Users/emuhu/Desktop/keyboard/CHANGELOG.md) | Versioned change log |
| [KNOWN_LIMITATIONS.md](file:///c:/Users/emuhu/Desktop/keyboard/KNOWN_LIMITATIONS.md) | Android OS restrictions, hardware constraints, and environment prerequisites |

---

## Verified Environment & Remaining Hardware Step

- **Toolchain Verified (`2026-12-08`):** Windows + Android Studio `2026.2.3.6`, Gradle Wrapper `8.10.2`, `JAVA_HOME=jbr-21.0.11`, Android SDK `platforms;android-35` & `build-tools;34.0.0`.
- **Pending Device Attach:** Physical Android device or emulator (`API 26–35`) via `adb` for on-device IME activation, WhatsApp/Chrome/Notes interactive QA, SAF media pickers, ML Kit live translation download, and on-device profiling.
