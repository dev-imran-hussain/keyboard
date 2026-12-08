# High-Level Design (HLD) — FastKeyboard

## 1. System Context & Deployment Architecture

FastKeyboard runs as a single Android APK containing two primary runtime entry points sharing app-private data and repository singletons via a lightweight manual dependency container (`AppContainer`):

1. **IME Service (`KeyboardService : InputMethodService`)** — Bound by the Android System (`InputMethodManagerService`) whenever the user focuses a text field across any Android application. Hosts the pure `View`/`Canvas` keyboard surface.
2. **Companion Settings & Management App (`SettingsActivity : ComponentActivity`)** — Standard launcher activity built with Jetpack Compose for configuration, Theme Gallery, Clipboard Management, Snippets, AI/Model Management, and Privacy controls.
3. **Optional Background Tasks (`WorkManager`)** — Used exclusively for user-triggered, resumable HTTPS downloads & SHA-256 verification of optional offline AI models (never for typed text or telemetry).
4. **Helper Permission Activity (`PermissionProxyActivity`)** — Minimal transparent activity used strictly when the user taps Voice Typing inside the IME and `RECORD_AUDIO` permission has not yet been granted (since `Service` cannot directly invoke `requestPermissions`).

---

## 2. Six-Layer Logical Architecture

```text
+-----------------------------------------------------------------------+
|                       LAYER 1: PRESENTATION                           |
|  IME Surface (:ime: Custom View + Canvas) | Settings App (:ui: Compose)|
|  KeyboardView, KeyRenderer, Toolbar/Panels| Theme Gallery, Models, etc |
+------------------------------------+----------------------------------+
                                     |
          +--------------------------+--------------------------+
          v                                                     v
+-----------------------------------+   +-------------------------------+
|   LAYER 2: CORE KEYBOARD ENGINE   |   |    LAYER 6: PRIVACY LAYER     |
| (:core + :ime)                    |   | (:privacy)                    |
| KeyboardController, InputController|  | PrivacyController,            |
| TextEditor, CursorController,     |   | IncognitoManager,             |
| KeyboardState, LayoutManager      |   | SensitiveFieldDetector,       |
+-----------------+-----------------+   | DataRetentionManager          |
                  |                     +---------------+---------------+
                  v                                     |
+-----------------------------------+                   |
|     LAYER 3: LANGUAGE ENGINE      |<------------------+ (enforces incognito/
| (:language)                       |                      sensitive guards)
| EnglishEngine, HindiEngine,       |
| HinglishEngine, UnicodeComposer,  |
| TransliterationEngine, LangDetect |
+-----------------+-----------------+
                  |
                  v
+-----------------------------------+
|   LAYER 4: INTELLIGENCE ENGINE    |
| (:intelligence)                   |
| PredictionEngine, SpellChecker,   |
| GrammarEngine, SentenceCorrection,|
| Summarization, Translation, Voice,|
| ModelManager (LiteRT + ML Kit)    |
+-----------------+-----------------+
                  |
                  v
+-----------------------------------+
|       LAYER 5: DATA LAYER         |
| (:data)                           |
| Room DB (Clipboard, Snippets,     |
|   Themes, Profiles, ModelMeta)    |
| Jetpack DataStore (Settings)      |
| Private Storage (Images/GIFs/AI)  |
+-----------------------------------+
```

---

## 3. Gradle Module Dependency Graph (Strict Acyclic DAG)

```text
                    :app
                 /        \
               v            v
             :ime          :ui
            / |  \       /  |  \
           v  |   v     v   |   v
   :language  | :intelligence  |
        \     |   /     ^      |
         \    v  v      |      |
          \  :privacy   |     /
           \    |       |    /
            v   v       v   v
             :data
               |
               v
             :core
```

### Module Responsibilities & Dependency Rules
- **`:core`**: Zero Android UI dependencies. Contains immutable models (`KeySpec`, `KeyboardMode`, `ShiftState`, `SuggestionChip`, `ThemeConfig`, `AppSettings`, `LanguageId`), `DispatcherProvider`, and core interfaces (`InputController`, `TextEditor`, `CursorController`).
- **`:data`**: Depends only on `:core`. Owns Room `AppDatabase`, entities, DAOs, migrations, `SettingsDataStore`, private file managers (`ThemeAssetStorage`, `GifAssetStorage`, `ModelFileStorage`), and all Repository implementations.
- **`:privacy`**: Depends on `:core`, `:data`. Owns `SensitiveFieldDetector`, `IncognitoManager`, `PrivacyController`, `DataRetentionManager`, and `PermissionManager`.
- **`:language`**: Depends on `:core`. Owns `LanguageEngine`, `EnglishEngine`, `HindiEngine`, `HinglishEngine`, `UnicodeComposer`, `TransliterationEngine`, `LanguagePackRegistry`, and compact bundled lexicon assets.
- **`:intelligence`**: Depends on `:core`, `:data`. Owns `PredictionEngine`, `SpellChecker`, `GrammarEngine`, `SentenceCorrectionEngine`, `SummarizationEngine`, `TranslationEngine`, `VoiceRecognitionEngine`, `ModelManager`, LiteRT runtime wrapper, and ML Kit adapters.
- **`:ime`**: Depends on `:core`, `:language`, `:intelligence`, `:data`, `:privacy`. Owns `KeyboardService`, `KeyboardView`, `KeyRenderer`, `TouchHandler`, `KeyboardLayoutManager`, toolbar, emoji/kaomoji/symbol/clipboard/GIF/AI overlay views. **Never depends on `:ui`.**
- **`:ui`**: Depends on `:core`, `:data`, `:language`, `:intelligence`, `:privacy`. Owns all Jetpack Compose screens and ViewModels. **Never depends on `:ime`.**
- **`:app`**: Composition root (`FastKeyboardApplication` + `AppContainer`), `AndroidManifest.xml`, `method.xml`, `FileProvider` XML, backup exclusion XMLs, and `Benchmark` hooks.
- **`:benchmark`**: Separate Android test/benchmark module targeting `:app`.

---

## 4. Dual-Path Execution Model (Fast Path vs. Intelligence Path)

To guarantee that AI or database latency never stalls typing:

### Fast Path (Synchronous / Main-Thread Immediate, < 16 ms budget)
1. `TouchHandler` classifies `ACTION_DOWN` / `ACTION_POINTER_DOWN` / `ACTION_UP`.
2. `KeyRenderer` updates pressed key state and invalidates only the affected key rect (`invalidate(dirtyRect)`).
3. `FeedbackController` triggers pre-loaded `SoundPool` audio and pre-configured `VibrationEffect`.
4. `InputController` immediately commits character / performs safe backspace / moves cursor on `InputConnection`.
5. `KeyboardController` updates `KeyboardState` (Shift auto-reset, active composing buffer snapshot) and posts a **non-blocking, conflated/cancellable** token to the Intelligence Path.

### Intelligence Path (Asynchronous Coroutine Pipeline, Cancellable)
1. Runs on `DispatcherProvider.default` (CPU-bound inference) or `DispatcherProvider.io` (asset/DB reads) inside a `SupervisorJob` scoped to the active input session.
2. Each new keystroke cancels the previous pending prediction/transliteration job (`collectLatest` / `Job.cancel()`).
3. `PrivacyController` gates every request: if `isSensitiveField` or `isIncognito`, AI learning, history recording, and optional heavy models are bypassed; only static dictionary/layout operations (or zero suggestions in password fields) execute.
4. Results (`List<SuggestionChip>`) are pushed via `StateFlow` to the suggestion strip. If a newer keystroke has already changed the composing revision ID, stale results are discarded before rendering.
5. Heavy LiteRT models (Grammar rewrite, Summarization) are **never** invoked per-keystroke; they load lazily only upon explicit user button tap in the AI Assistant panel and unload automatically after idle timeout or `onFinishInputView()`.

---

## 5. Direct Boot & Process Lifecycle Strategy

- **Direct Boot Safety:** On encrypted Android devices before first unlock (`!UserManager.isUserUnlocked`), Credential-Encrypted (CE) storage (Room DB, standard DataStore) throws `IllegalStateException`. `KeyboardService` checks `userUnlocked` at `onCreateInputView()`:
  - If locked: operates in **Safe Basic Typing Mode** (in-memory default QWERTY, default theme, no DB/DataStore reads, no clipboard, no AI).
  - Once `ACTION_USER_UNLOCKED` broadcast is received: hydrates DataStore settings, active profile, and language engines asynchronously.
- **Visibility Lifecycle:**
  - `onStartInputView`: Reads `EditorInfo`, runs `SensitiveFieldDetector`, updates Enter action & layout mode, resumes clipboard listener (if allowed & unlocked), restores active theme.
  - `onFinishInputView`: Cancels all pending Intelligence jobs, stops any active voice recording, pauses RGB animation ticks, schedules idle unload timer for large AI models.
  - `onTrimMemory(level)`: Immediately unloads cached optional AI models and trims non-essential bitmap caches on `TRIM_MEMORY_RUNNING_LOW` / `TRIM_MEMORY_UI_HIDDEN`.

---

## 6. Key Architectural Decisions & Rationale

| Decision | Chosen Approach | Rejected Alternative | Rationale |
| :--- | :--- | :--- | :--- |
| Dependency Injection | Manual `AppContainer` with `lazy` factories | Hilt / Dagger | Zero annotation-processing build overhead, zero reflection/startup penalty in IME cold start, explicit lifecycle control. |
| Primary Keyboard Surface | Single custom `View` + `Canvas` | ComposeView / Grid of `Button`s | Eliminates dozens of View measure/layout passes and Compose Recomposer startup latency inside `InputMethodService`. |
| Word Prediction Baseline | Compact FST/Trie + SymSpell (< 5 MB) | Large Neural LM always in RAM | Keeps baseline RAM < 40 MB and prediction < 5 ms on low-end devices. |
| Floating Keyboard Window | IME window full-width transparent + `TouchableInsets.REGION` | `SYSTEM_ALERT_WINDOW` overlay | Avoids dangerous overlay permission while conforming to Android IME windowing rules. |
| Optional Model Downloads | User-triggered `WorkManager` + HTTPS + SHA-256 | Bundling 200+ MB models in APK | Keeps base APK lean (< 25 MB) and avoids mandatory internet permissions for offline-only users. |
