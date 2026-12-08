# FastKeyboard — High-Performance Offline Android IME

**FastKeyboard** is a privacy-first, offline-first, native Android Input Method Editor (IME) and companion configuration application built in Kotlin. It prioritizes deterministic sub-16ms key responsiveness, minimal memory footprint, battery efficiency, and reliable **English**, **Hindi (Devanagari)**, and **Hinglish** typing—with optional, user-controlled on-device AI capabilities.

> **Project Status:** Pre-implementation Architecture & Design Phase (Phase 0 complete; awaiting architectural sign-off before Phase 1 coding begins).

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
├── app/            # Application entry, manual AppContainer DI, Manifest, FileProvider
├── core/           # Shared domain models, KeyboardState, InputController contracts, dispatchers
├── ime/            # KeyboardService, KeyboardView, KeyRenderer, TouchHandler, panels
├── language/       # LanguageEngine, English/Hindi/Hinglish engines, UnicodeComposer, Transliterator
├── intelligence/   # PredictionEngine, SpellChecker, Grammar, Summarization, Translation, Voice, ModelManager
├── data/           # Room database, DAOs, Migrations, DataStore, Repositories, private file storage
├── privacy/        # PrivacyController, IncognitoManager, SensitiveFieldDetector, DataRetentionManager
├── ui/             # Jetpack Compose settings screens, Theme Gallery, Clipboard/Model/Privacy UI
└── benchmark/      # Macrobenchmark & Microbenchmark suites (Phase 9/10)
```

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

## Environment Prerequisites (Verified Current State)

Before starting Phase 1 builds, the local development environment requires:
- **JDK 17** (not currently detected on `PATH`)
- **Android Studio / Android SDK** with API 35 platform & build-tools (`ANDROID_HOME` / `ANDROID_SDK_ROOT` not currently set on host)
- **Android device or emulator** (API 26–35) for real IME registration, WhatsApp/Chrome/Notes typing tests, and profiling.
