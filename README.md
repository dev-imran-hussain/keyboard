<div align="center">

&nbsp;

# ⌨️ Mykeyboard

**Privacy-first, offline-first Android IME & Material 3 Expressive Companion App**  
*Built for fast, deterministic typing in **English**, **Hindi (Devanagari)**, and **Hinglish** — with zero telemetry, zero cloud accounts, and zero compromises.*

[![Version](https://img.shields.io/badge/version-1.0.0--rc1-0E7470?style=for-the-badge)](http://DEVELOPMENT_ROADMAP.md) [![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org) [![Android](https://img.shields.io/badge/Android-API%2026%20–%2035-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com) [![Offline First](https://img.shields.io/badge/100%25-Offline%20Typing-1E293B?style=for-the-badge)](http://SECURITY_AND_PRIVACY.md) [![Zero Telemetry](https://img.shields.io/badge/Telemetry-Zero-8E4168?style=for-the-badge)](http://SECURITY_AND_PRIVACY.md)

[Features](#-key-features) • [Design & UX](#-design--ux-philosophy) • [Architecture](#-architecture) • [Privacy & Security](#-privacy--security) • [Getting Started](#-getting-started) • [Documentation](#-documentation)

</div>

&nbsp;

---

## ✨ Why Mykeyboard?

Modern keyboards often trade away responsiveness and privacy for cloud features. **Mykeyboard** is engineered around a strict **Dual-Path Execution** model:

- **⚡ Fast Path (Synchronous, Main Thread):** Keypresses, grapheme-safe deletion, cursor gestures, and zero-allocation `Canvas` rendering execute deterministically within a single frame (`≤ 16.7 ms`), never blocked by disk I/O or AI inference.  
- **🧠 Intelligence Path (Asynchronous, Cancellable):** Offline predictions, SymSpell corrections, transliteration, grammar suggestions, and on-device AI run off-thread and cancel immediately on new input.

---

## 🎨 Design & UX Philosophy

Mykeyboard features **two purpose-built surfaces** designed under strict accessibility and motion guardrails (see [`UI_UX_GUIDELINES.md`](http://UI_UX_GUIDELINES.md)):

### 1\. The IME Surface (`Canvas` @ 60–120 fps)

*Type first, chrome second.* Built as a custom `View` with pre-allocated `Paint`s and vector-drawn icons—avoiding ViewGroup bloat and Compose initialization overhead in the IME process.

```
┌───────────────────────────────────────────────────────┐
│ ToolbarSuggestionView                                 │
│  Row 1 (48 dp):  [⊞ hub] [ tool strip ─────────► ]    │
│  Row 1 alt:      [← back] [ suggestion chips ─────► ] │
│  Row 2 (paged):  [ recent emoji ◄ 1/2 ► ] [ 1 2 3 … ] │
├───────────────────────────────────────────────────────┤
│ ProductivityPanelHost (replaces KeyboardView)         │
│  Contextual header / inline search pill               │
│  Adaptive multi-column content                        │
│  48 dp bottom dock: [Emoji][Clip][AI][Modes][Draw]…   │
├───────────────────────────────────────────────────────┤
│ KeyboardView (Zero-Allocation Canvas)                 │
│  Row 1: 12345 67890 (digit hints)                     │
│  Rows 2–3: QWERTY / Devanagari                        │
│  Row 4: [⇧] Z X C V … [⌫]                             │
│  Row 5: [123/?] [,] [   space   ] [.] [↵/🔍/DONE]     │
└───────────────────────────────────────────────────────┘
```

- **WCAG AA Contrast Gate:** Every theme—including user-imported photos and gradients—enforces **≥ 4.5:1** text contrast and **≥ 3:1** icon/boundary contrast, with key alpha floored at `28/255`.  
- **7 Built-in Themes:** *Midnight Dark* (default), *Crisp Light*, *Blush & Mauve*, *Ocean Dusk*, *Amber Sunset*, *Cyber Neon*, and *RGB Gaming Animated* — plus a full **Color Studio** with custom photo backgrounds & `.ttf`/`.otf` font imports.  
- **5 Adaptive Form Factors:** Docked, One-Handed (Left / Right with expand & swap gutter), Floating (draggable with dock button), and Split (thumb-friendly split spacebar).

### 2\. The Companion App (Material 3 Expressive)

Built in Jetpack Compose with a calm **Blush Pink & Soft Mauve** tonal identity, responsive across 5 width tiers (`NavigationBar` on phones → `NavigationRail` \+ two-pane layouts on tablets/foldables) and a strict `12 sp` minimum legibility floor.

| Destination | Purpose |
| :---- | :---- |
| **🏠 Home** | Live IME setup wizard (enable → select) & quick shortcuts |
| **🎨 Studio** | Theme gallery, RGB/HSV Color Studio, photo/font import, 14-tool Toolbar customizer |
| **🧰 Tools** | Clipboard manager, snippets, shortcuts, quick contacts, local GIFs |
| **🧠 AI** | 8 offline AI toggles, Model Manager (SHA-256 verified), translation packs, voice locales |
| **⚙️ Settings** | Languages, Profiles & Modes, Haptics & Timing, Privacy & Retention |

---

## 🚀 Key Features

### 🌐 Trilingual Typing & Input

- **English, Hindi (Devanagari), & Hinglish:** Cycle enabled languages directly from the Spacebar or 🌐 key.  
- **Devanagari Unicode Composer:** Smart consonant \+ matra attachment, orphan-matra conversion, virama conjuncts, and NFC normalization.  
- **Offline Hinglish Transliteration:** Frequency-ordered lexicon \+ prefix lookup \+ phonetic beam search for out-of-vocabulary words and names.  
- **Power Gestures:** Multi-touch roll-over typing, long-press alternates with drag-to-select (250 ms default), spacebar cursor control, swipe-right for Number Pad, and offline glide typing.  
- **Grapheme-Safe Backspace:** Deletes complete extended grapheme clusters (ZWJ emojis, flags, skin tones, keycaps) cleanly in one tap.  
- **12 Stylish Unicode Fonts:** Bold, Italic, Gothic, Script, Typewriter, Double-Struck, Small-Caps, Circled, Fullwidth, and more (Devanagari passes through untouched).

### 🧰 Productivity Hub (9 Panel Modes)

- **Smart Clipboard:** SHA-256 deduplication, pinning, paged search, retention limits (count/size/age), and an at-limit notice instead of silent eviction.  
- **Unicode 16.0 Emoji Catalog:** 1,906 emojis across 9 categories with trilingual search (EN/HI/Hinglish), skin-tone variations, and recent/frequent history — with a **Recent | Most-Used** toggle for the second emoji bar (default Recent).  
- **Snippets, Shortcuts & Quick Contacts:** Reusable categorized snippets, single-word trigger expansions, 6 date/time format presets, and manually entered quick contacts.  
- **Local GIFs & Handwriting:** Import GIFs via SAF into app-private storage (sent via `commitContentUri`), plus a template-based English & Hindi handwriting pad.

### 🧠 100% On-Device Intelligence

- **In-Memory Prediction & Spell Check:** `< 1 ms` bucketed prefix completions with exact-match promotion, personal-word + bigram/trigram next-word prediction, and SymSpell correction that preserves URLs, emails, and proper nouns.  
- **Suggestion-Only AI:** Rule-based grammar & sentence polish, optional LiteRT summarization (with 256 MB RAM guard & 90 s idle unload), optional ML Kit offline translation packs, and voice typing with Devanagari → Hinglish conversion plus an offline-first fallback chain (selected locale → `en-US`).  
- **Graceful Degradation:** Missing models or packs surface clear `Unavailable` prompts (e.g., *"Open Model Manager"*) and never crash or download silently.

---

## 🔒 Privacy & Security

Mykeyboard is built on a **least-privilege, zero-telemetry** foundation:

- **Minimal Permissions (Only 4):** `VIBRATE` (haptics), `RECORD_AUDIO` (runtime, on mic tap only), `INTERNET` & `ACCESS_NETWORK_STATE` (strictly for explicit, user-initiated model/translation pack downloads). **No** contacts, SMS, location, or Accessibility Service.  
- **Automatic Sensitive Field Protection:** Password fields immediately disable suggestions, learning, clipboard capture, and heavy AI. Android 13+ `EXTRA_IS_SENSITIVE` clips are ignored.  
- **Incognito & Direct Boot:** Incognito mode blocks all learning, history, and clipboard capture. Direct-Boot aware service forces incognito until the device is unlocked.  
- **Zero Cloud Leakage:** `allowBackup="false"`, full cloud/device-transfer backup exclusions, `usesCleartextTraffic="false"`, and mandatory **SHA-256 verification** for downloaded models.

---

## 🏗️ Architecture

A clean, **8-module Gradle project** with manual dependency inversion (`MykeyboardApplication` composition root) and pure-JVM core/language modules for fast unit testing.

```
:app  (Composition Root, Manifest, R8, ABI Splits)
 ├── :ime          (KeyboardService, Canvas KeyboardView, TouchHandler, Panels)
 ├── :ui           (SettingsActivity, Jetpack Compose M3 Expressive Screens)
 ├── :intelligence (Prediction, SymSpell, Grammar, LiteRT, ML Kit, Voice)
 ├── :data         (Room v3 [9 tables], DataStore, Repositories, Emoji Catalog)
 ├── :language     (Pure JVM — EN/HI/Hinglish Engines, Composer, Handwriting)
 ├── :privacy      (SensitiveFieldDetector, PrivacyController, InputPrivacyPolicy)
 └── :core         (Pure JVM — Domain Models, StateMachine, InputController)
```

### ⚡ Performance Budgets

| Metric | Target |
| :---- | :---- |
| Touch → Press Visual | **≤ 1 frame** (16.7 ms @ 60 Hz) |
| Touch → Text Committed | **≤ 8 ms** typical |
| `KeyRenderer.draw()` Allocations | **0 objects / frame** |
| Suggestion Lookup | **\< 1 ms** |
| Model Idle Unload | **90 seconds** (or immediately on `onFinishInputView`) |

---

## 🛠️ Getting Started

### Prerequisites

- **JDK 17**  
- **Android Studio** (Ladybug or newer recommended)  
- **Android SDK 35** (`minSdk = 26`, `targetSdk = 35`)

### Build & Test

```sh
# Run all JVM unit tests (68 tests across 18 suites)
./gradlew test

# Build debug APKs (split by ABI: arm64-v8a, armeabi-v7a, x86_64)
./gradlew assembleDebug

# Build minified release APKs (R8 full mode + resource shrinking)
./gradlew assembleRelease
```

> **Release Signing:** Provide a keystore via `keystore.properties` or environment variables (`MYKEYBOARD_KEYSTORE_FILE`, `MYKEYBOARD_KEYSTORE_PASSWORD`, `MYKEYBOARD_KEY_ALIAS`, `MYKEYBOARD_KEY_PASSWORD`).

---

## 📚 Documentation

Every aspect of the codebase is documented in detail:

| Document | Description |
| :---- | :---- |
| [`PRD.md`](http://PRD.md) | Product vision, personas, and traceable functional/non-functional requirements |
| [`UI_UX_GUIDELINES.md`](http://UI_UX_GUIDELINES.md) | Canvas IME layout, M3 Expressive design system, typography, motion, and accessibility |
| [`HLD.md`](http://HLD.md) | High-level architecture, module graph, dual-path execution, and trade-offs |
| [`LLD.md`](http://LLD.md) | Class-level responsibilities, state machines, and cross-cutting pipelines |
| [`API_AND_INTERFACE_DESIGN.md`](http://API_AND_INTERFACE_DESIGN.md) | Public contracts across modules and Android system boundaries |
| [`DATABASE_SCHEMA.md`](http://DATABASE_SCHEMA.md) | Room v3 DDL (9 tables, 9 DAOs), migrations, DataStore keys, and filesystem layout |
| [`PERFORMANCE_GUIDELINES.md`](http://PERFORMANCE_GUIDELINES.md) | Frame budgets, zero-alloc rendering rules, memory guards, and profiling |
| [`SECURITY_AND_PRIVACY.md`](http://SECURITY_AND_PRIVACY.md) | Threat model, permissions, editor privacy gates, and build hardening |
| [`DEVELOPMENT_ROADMAP.md`](http://DEVELOPMENT_ROADMAP.md) | Current RC1 status, 1.0.0 GA blockers, and post-1.0 backlog |
| [`KNOWN_LIMITATIONS.md`](http://KNOWN_LIMITATIONS.md) | Honest inventory of current gaps, platform constraints, and non-goals |

---

## 🗺️ Roadmap Status

**Current Version:** `1.0.0-rc1` (`versionCode 10`)

- ✅ Core Canvas IME, Trilingual Engines, Offline Intelligence, Productivity Panels, Themes/Profiles, M3 Companion App, Privacy Gates.  
- ✅ **Post-RC refinements:** shared popup sizing, second-bar emoji order toggle, Number Pad Height slider, faster long-press popups (250 ms), personal-word suggestions, offline-first voice fallback.  
- 🚧 **Next for 1.0.0 GA:** On-device QA matrix (API 26–35), Room migration tests, release performance profiling, CI lint gate, and Play Store assets.