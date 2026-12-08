# Testing Strategy & Verification Plan — FastKeyboard

## 1. Testing Pyramid & Coverage Scope

### 1.1 Unit Tests (`test/` — JVM, Fast CI Execution)
Run on every commit across `:core`, `:language`, `:intelligence`, `:data`, `:privacy`:

| Area | Test Cases |
| :--- | :--- |
| **Keyboard State & Input (`:core`)** | Shift state transitions (`LOWERCASE -> SHIFTED_ONCE -> LOWERCASE`, double-tap `CAPS_LOCK`, long-press `CAPS_LOCK`), Backspace surrogate-pair protection (emojis), symbol layer switching, repeated backspace timing logic. |
| **Hindi Unicode (`:language`)** | Consonant + matra composition (`क + ि -> कि`), virama conjuncts (`क + ् + ष -> क्ष`), nukta NFC normalization, codepoint-safe deletion of composed syllables, empty/boundary cursor cases. |
| **Hinglish Transliteration (`:language`)** | Exact lexicon matches (`namaste -> नमस्ते`, `hai -> है / हैं`), OOV phonetic beam-search (`dost -> दोस्त`, `khabar -> खबर`), bilingual mixed input, candidate accept/reject without forced replacement. |
| **Intelligence (`:intelligence`)** | SymSpell edit-distance corrections, proper-noun skip rules, n-gram next-word ranking, cancellation when newer revision token arrives, `ModelManager` checksum pass/fail, low-RAM guard, graceful unavailability states. |
| **Data & Clipboard (`:data`)** | Duplicate `contentHash` deduplication (`updatedAt` refresh), retention pruning keeping pinned entries intact, oversized clip truncation, custom shortcut exact-boundary matching, profile persistence. |
| **Privacy (`:privacy`)** | `SensitiveFieldDetector` across all password & `IME_FLAG_NO_PERSONALIZED_LEARNING` flags, `EXTRA_IS_SENSITIVE` clip rejection, Incognito mode blocking clipboard/learning/AI history. |

### 1.2 Integration Tests (`androidTest/` — Instrumented on Device/Emulator)
- **Room Database & Migrations:** In-memory + real schema migration tests (`MigrationTestHelper`) verifying index queries, FTS search, and non-destructive upgrade paths.
- **DataStore & Live Reload:** Updating settings in `:data` emits reactive updates observed by `KeyboardController` without restarting the IME process.
- **`InputMethodService` + `InputConnection` Harness:** Simulated `EditorInfo` inputs (Password, Email, Search, Send, Multiline, Numeric, `contentMimeTypes` with and without `image/gif`) validating `commitText`, `setComposingText`, `performEditorAction`, and `commitContent`.
- **SAF Theme & GIF Storage:** Importing valid/corrupt image & GIF streams, verifying private file caching and fallback to default theme on missing/corrupt files.
- **Model Lifecycle:** Loading, verifying SHA-256, inference, idle timeout unloading, and deletion of test model files.

### 1.3 UI Tests (Compose UI Test & Espresso)
- Settings screens (`Home`, `ThemeGallery`, `ClipboardManager`, `SnippetManager`, `AiSettings`, `ModelManager`, `PrivacySettings`, `LanguageSettings`, `About`).
- Verify empty states, loading states, error states, permission rationale flow (`RECORD_AUDIO` granted & denied).
- Verify no dead/placeholder buttons exist in any completed phase.

### 1.4 Real-Device & App Compatibility Matrix
Before declaring Release Readiness (Phase 10), test APK on:
- **Hardware Tiers:** Low-end (2–3 GB RAM, e.g., Android 10/11 Go/budget), Mid-range (4–6 GB RAM, Android 12/13), High-end (8+ GB RAM, Android 14/15).
- **Form Factors:** Compact phone, large phone, tablet/foldable (Split mode), Portrait & Landscape.
- **Target Apps:**
  - **WhatsApp** (normal chat, Hindi/Hinglish typing, Enter/Send behavior, local GIF `commitContent`)
  - **Chrome** (address bar URI/Search action, web password fields, multiline forms)
  - **Notes / Keep** (long-form text, cursor gesture, snippets, AI summarization/grammar)
  - **System Lockscreen / Banking / Password Manager** (Direct Boot safety, password field hiding suggestions & skipping clipboard capture)
  - **Airplane / Offline Mode** (confirming zero errors on core typing, transliteration, clipboard, snippets, and clear offline status for un-downloaded translation/voice models).

---

## 2. Performance Benchmark Plan (`:benchmark`)

| Benchmark | Tool | Acceptance Gate |
| :--- | :--- | :--- |
| IME Cold & Warm Startup | Jetpack Macrobenchmark (`StartupTimingMetric`) | Cold < 80 ms, Warm < 20 ms (mid-range target) |
| Frame Timing & Jank during 10-WPM/60-WPM simulated typing | Macrobenchmark (`FrameTimingMetric`) + `JankStats` | P95 frame duration < 16.6 ms; 0 severe jank frames |
| Keypress Fast-Path Latency | Jetpack Microbenchmark + Perfetto `Trace` | < 16 ms end-to-end |
| Hinglish & Prediction Lookup | Jetpack Microbenchmark | < 5 ms per word |
| Memory Footprint | Android Studio Profiler + `dumpsys meminfo` | Baseline PSS < 40 MB; zero bitmap leaks after 20 theme switches |
| Idle CPU & Battery | Perfetto / Battery Historian (keyboard hidden for 5 min) | ~0% CPU wakeups |

> **Reporting Rule:** Performance numbers are never estimated or fabricated; every benchmark result recorded in `CHANGELOG.md` / release reports must cite the exact device model, Android version, build variant (`release` / non-debuggable), and tool output.
