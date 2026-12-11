# Mykeyboard — High-Level Design (HLD)

> **System:** Mykeyboard Android IME + companion app (`com.mykeyboard.app`, `1.0.0-rc1`, `versionCode 10`)
> **Stack:** Kotlin 2.0.21, AGP 8.7.3, `minSdk 26` / `targetSdk 35`, Java 17, Gradle 8.10.2
> **Source of truth:** Gradle module graph (`settings.gradle.kts`, `*/build.gradle.kts`), `MykeyboardApplication.kt` composition root, `KeyboardService.kt`, repository/DAO sources. All pre-existing `*.md` files were ignored.

---

## 1. Architecture at a Glance

Mykeyboard is a **single-APK, multi-module Android app** with two runtime surfaces sharing one process and one composition root:

1. **IME surface** — `KeyboardService` (`InputMethodService`) + custom Canvas views. Must be deterministic and allocation-light.
2. **Companion surface** — `SettingsActivity` + Jetpack Compose (Material 3 Expressive). Must be rich and adaptive.

Both surfaces share the same lazily-wired singletons from `MykeyboardApplication`, which implements `ImeDependenciesProvider` and `SettingsDependenciesProvider` so that `:ime` and `:ui` never depend on `:app` (dependency inversion; no reflection/DI framework).

```
┌─────────────────────────────────────────────────────────────────┐
│  :app  MykeyboardApplication (composition root, lazy singletons) │
│  StrictMode (debug only) · Direct-Boot hydration · retention    │
└──────┬──────────────┬──────────────┬──────────────┬─────────────┘
       │              │              │              │
       ▼              ▼              ▼              ▼
┌────────────┐ ┌────────────┐ ┌────────────┐ ┌────────────┐
│ :ime       │ │ :ui        │ │ :data      │ │ :intelligence│
│ Keyboard   │ │ Settings   │ │ Room +     │ │ Prediction │
│ Service +  │ │ Activity + │ │ DataStore +│ │ Spell/Gram │
│ Canvas     │ │ Compose    │ │ Repos      │ │ LiteRT/MLKit│
└─────┬──────┘ └─────┬──────┘ └─────┬──────┘ └─────┬──────┘
      │              │              │              │
      └──────┬───────┴──────┬───────┴──────────────┘
             ▼              ▼
      ┌────────────┐ ┌────────────┐
      │ :language  │ │ :privacy   │
      │ EN/HI/HING │ │ Sensitive  │
      │ Translit.  │ │ Detector + │
      │ Handwriting│ │ Controller │
      └────────────┘ └────────────┘
             ▲              ▲
             └──────┬───────┘
                    ▼
             ┌────────────┐
             │ :core      │  (pure JVM, no Android deps)
             │ Models ·   │
             │ StateMachine│
             │ InputContr.│
             └────────────┘
```

---

## 2. Module Map (8 Gradle modules)

| Module | Type | Namespace | Depends on | Responsibility |
|---|---|---|---|---|
| `:app` | `com.android.application` | `com.mykeyboard.app` | all 7 | Manifest, `MykeyboardApplication`, launcher icon, backup/network configs, R8/signing/ABI splits |
| `:core` | `kotlin-jvm` (pure JVM) | `com.mykeyboard.core.*` | coroutines only | Domain models (`KeyboardModels.kt`, 724 lines), `KeyboardStateMachine`, `InputController`/`CursorController`, `DispatcherProvider`, `UnicodeFontStyler` |
| `:ime` | `com.android.library` | `com.mykeyboard.ime` | `:core`, `:language`, `:intelligence`, `:data`, `:privacy` | `KeyboardService`, `KeyboardView`/`KeyRenderer`/`KeyboardLayoutManager`, `TouchHandler`, popups, `ToolbarSuggestionView`, `ProductivityPanelHost`, `ClipboardMonitor`, `FeedbackController` |
| `:language` | `kotlin-jvm` (pure JVM) | `com.mykeyboard.language` | `:core` | `LanguageEngine` + 3 engines, `OfflineTransliterationEngine`, `DevanagariUnicodeComposer`, `HandwritingRecognizer`, `HinglishLexicon`, `LanguageDetector` |
| `:intelligence` | `com.android.library` | `com.mykeyboard.intelligence` | `:core`, `:data`, WorkManager, LiteRT, ML Kit | `LocalPredictionEngine`, `SymSpellChecker`, `OfflineGrammarAndSentenceEngine`, `LiteRtSummarizationEngine`, `MlKitTranslationEngine`, `AndroidVoiceRecognitionEngine`, `LiteRtModelManager`, `ModelDownloadWorker` |
| `:data` | `com.android.library` (+KSP/Room) | `com.mykeyboard.data` | `:core`, Room, DataStore, coroutines | Room DB v3 (9 entities), DataStore settings, 7 repositories + `ThemeAssetStorage`, emoji catalogs, `DataRetentionManager` |
| `:privacy` | `com.android.library` | `com.mykeyboard.privacy` | `:core` | `SensitiveFieldDetector`, `PrivacyController` / `InputPrivacyPolicy` |
| `:ui` | `com.android.library` (+Compose) | `com.mykeyboard.ui` | `:core`, `:data`, `:language`, `:intelligence`, `:privacy` | `SettingsActivity`, `HomeScreen`, `AppearanceScreen`, `ProductivityManagersScreen`, `IntelligenceSettingsScreen`, `SettingsHubScreen`, design system |

**Dependency rules (enforced by Gradle):**

- `:core` and `:language` are **pure JVM** (`kotlin-jvm`, no Android plugin) so they unit-test on the JVM without Robolectric. `:core` exposes `api(coroutines-core)`; `:language` exposes `api(:core)`.
- `:ime` is the only module that depends on **all** others — it is the integration point. `:ui` depends on everything except `:ime` (settings never needs the IME service class).
- `:intelligence` depends on `:data` (model metadata) but **not** on `:ime`/`:ui` — intelligence is usable headlessly.
- `:data` uses KSP (`room.schemaLocation = $projectDir/schemas`) and exposes `src/main/assets` to tests so `unicode_emoji_db.json` loads identically on JVM and device.
- No circular dependencies exist; the DAG is `core → {language, privacy, data} → {intelligence, ime, ui} → app`.

---

## 3. Dual-Path Execution (the central design decision)

`KeyboardService` explicitly separates two execution paths:

### 3.1 Fast Path (synchronous, main thread, never blocks)

- Touch → `TouchHandler` → `KeyboardService.onKeyCommit` → `AndroidInputController` → `InputConnection` → `KeyboardView.invalidate()` → `KeyRenderer.draw()`.
- State transitions via `KeyboardStateMachine` (`MutableStateFlow<KeyboardState>` + `AtomicLong` composing revision).
- Settings/themes are read from **cached `StateFlow`s** (`DataStoreSettingsRepository`, Room repositories) — the Fast Path never performs disk I/O. Hydration happens off-path in `ensureHydrated()` coroutines.
- Language character processing (`LanguageEngine.processCharacter`) is synchronous and allocation-light by contract.

### 3.2 Intelligence Path (asynchronous, cancellable, off main thread)

- Suggestions: `requestSuggestionsAsync()` launches a `Job` on `Dispatchers.Default`/`IO`, checks `ensureActive()` / revision, and posts results back. New keystrokes cancel the previous job (`suggestionJob`, `glideJob`, `aiAssistantJob`, `voiceJob`).
- Heavy work (LiteRT inference, ML Kit translation, voice recognition, emoji catalog load, bitmap decode, typeface load) runs on `Dispatchers.Default`/`IO` with `SupervisorJob` scopes.
- **Privacy gate:** every Intelligence Path entry checks `InputPrivacyPolicy` (`allowSuggestions`, `allowLearningAndHistory`, `allowHeavyAi`) before doing work. Password/incognito fields short-circuit to empty results.

---

## 4. Composition Root & Wiring

`MykeyboardApplication` (175 lines) is the **only** place that knows about concrete Room/DataStore/LiteRT/ML Kit classes:

- All singletons are `by lazy` — no annotation processing or reflection during IME cold start.
- `provideImeDependencies()` builds `ImeDependencies` (20 fields: dispatchers, 8 repositories, 7 intelligence engines, privacy controller, `onUserUnlocked` callback, language-engine map).
- `provideSettingsDependencies()` builds `SettingsDependencies` (13 fields) for the Compose app.
- `onUserUnlocked` callback: hydrates settings/themes/profiles/productivity/models, then enforces retention **once** (`AtomicBoolean retentionEnforcedOnce`) on an IO scope.
- `ImeDependencies.fallback()` / `SettingsActivity.fallbackDependencies()` provide `InMemory*` fakes so the IME/settings can run in previews/tests without Room.
- Debug-only `StrictMode`: thread policy (`detectNetwork`, `detectCustomSlowCalls`) + VM policy (`detectActivityLeaks`, `detectLeakedClosableObjects`, `detectLeakedSqlLiteObjects`), all `penaltyLog`.

---

## 5. Data Flow & State Ownership

```
Editor (WhatsApp/Chrome/Notes/…)
   │  EditorInfo / InputConnection
   ▼
KeyboardService ──► SensitiveFieldDetector ──► PrivacyController ──► InputPrivacyPolicy
   │                                                                      │
   ├─► KeyboardStateMachine (StateFlow<KeyboardState>) ◄── Settings (DataStore StateFlow)
   ├─► LanguageEngine (per LanguageId) ──► InputController ──► Editor
   ├─► TouchHandler ──► KeyboardView/KeyRenderer (Canvas, zero-alloc draw)
   ├─► Intelligence Path (Prediction/Spell/Grammar/Translate/Voice) ──► ToolbarSuggestionView
   ├─► ClipboardMonitor ──► ClipboardRepository (Room) ──► ProductivityPanelHost
   └─► ProductivityPanelHost (emoji/snippets/GIF/AI/modes/handwriting panels)
```

- **Single source of truth per concern:** settings → `DataStoreSettingsRepository.settings: StateFlow<BasicKeyboardSettings>`; themes → `ThemeRepository.themes`; clipboard → `ClipboardRepository.changesSignal`; keyboard UI state → `KeyboardStateMachine.state`.
- **Direct Boot:** service is `directBootAware`; repositories start with in-memory defaults and call `ensureHydrated()` only when `UserManager.isUserUnlocked`. Locked device forces incognito (`KeyboardService` settings collector).
- **Retention:** `DataRetentionManager.enforceRetentionPolicies()` runs once after unlock (IO dispatcher), never on the Fast Path.

---

## 6. Persistence Architecture

| Store | Technology | Contents | Access pattern |
|---|---|---|---|
| Room `mykeyboard_v1.db` v3, WAL | `AppDatabase` (9 entities, 9 DAOs) | Themes, profiles, clipboard, snippets, shortcuts, contacts, GIFs, emoji usage, model metadata | `Flow` for observation, `suspend` for writes, all on IO dispatcher |
| DataStore `mykeyboard_settings` | `DataStoreSettingsRepository` | ~60 preference keys (typing, toolbar, appearance, clipboard, AI, advanced, incognito) | Cached `StateFlow` + validated `update {}` (CAS loop + `sanitize()`) |
| App-private files | `ThemeAssetStorage`, `files/gifs/`, `files/models/` | Theme backgrounds/fonts, GIFs, LiteRT models | Canonical-path containment check; downscale/validate off main thread |
| Bundled assets | `unicode_emoji_db.json` (482 KB, Unicode 16.0, 1,906 emojis) | Emoji catalog | Streaming parse on IO/Default, in-memory inverted index |

Migrations are explicit (`MIGRATION_1_2`, `MIGRATION_2_3`); schemas are exported to `data/schemas/` (identity hashes `f9af…`, `9130…`, `9555…`). No destructive migration, no `fallbackToDestructiveMigration`.

---

## 7. Rendering Architecture

- **IME:** `KeyboardView` (custom `View`) + `KeyRenderer` (static cache, pre-allocated `Paint`s, vector-drawn icons, ≥4.5:1 onAccent computation) + `PanelDrawables` (M3 tonal ramp from `KeyboardThemeTokens`). `ToolbarSuggestionView` (1,528 lines) draws the dual-strip toolbar + suggestion chips on Canvas (Row 2 emoji page = recent/most-used, hidden on the number pad; teal voice Listening pill). `ProductivityPanelHost` (1,927 lines) hosts panels with a 48 dp bottom dock.
- **Settings:** Jetpack Compose + Material 3 Expressive (`MykeyboardTheme`, `DesignComponents`, `AppIcons` — bundled vectors instead of `material-icons-extended` for ~25 MB DEX savings). Adaptive: `NavigationBar` ↔ `NavigationRail`, two-pane on wide windows.
- **Theme pipeline:** `ThemeConfig` (persisted) → `toTokens()` (transparency → key alpha, floor 28/255) → `KeyboardThemeTokens` (runtime) → `PanelPalette.from(tokens)` (panels) + `KeyRenderer` (keys). Bitmap/typeface loads are cached by path/key and released on `onTrimMemory`.

---

## 8. Concurrency Architecture

- `DispatcherProvider` (`mainImmediate`, `default`, `io`) abstracts dispatchers so `:core`/`:language` stay JVM-testable; `DefaultDispatcherProvider` (in `:data`) provides the real dispatchers.
- Each repository owns a `CoroutineScope(SupervisorJob() + dispatchers.io)` for hydration/observation; `KeyboardService` owns a `serviceScope` (mainImmediate) plus per-task `Job`s (`suggestionJob`, `themeLoadJob`, `clipboardLoadJob`, `aiAssistantJob`, `voiceJob`, `glideJob`) that are cancelled on new input / `onFinishInputView` / `onDestroy`.
- `LiteRtModelManager` serializes interpreter loads with a `Mutex`, tracks per-model `ModelRuntimeState`, and auto-unloads after 90 s idle.
- `ModelDownloadWorker` (`CoroutineWorker`) handles resumable HTTPS downloads with SHA-256 verification; never runs during typing.

---

## 9. Security Architecture (summary; detail in `SECURITY_AND_PRIVACY.md`)

- Permissions: `VIBRATE` (haptics), `RECORD_AUDIO` (runtime, voice only), `INTERNET` + `ACCESS_NETWORK_STATE` (explicit model/translation downloads only). No contacts/SMS/location/accessibility.
- `allowBackup=false` + full exclusions; `usesCleartextTraffic=false` + system-only trust anchors; `FileProvider` scoped to `files/gifs/`; `allowCrossUidActivitySwitchFromBelow=false`.
- Model integrity: SHA-256 required (64 hex chars) for HTTPS downloads; verified before registration/loading; path-traversal-safe asset resolution; font-header validation; R8 strips `Log.v/d/i`.

---

## 10. Build & Release Architecture

- **Gradle:** Kotlin DSL, version catalog (`libs.versions.toml`), `FAIL_ON_PROJECT_REPOS`, parallel + caching enabled, R8 full mode + optimized resource shrinking.
- **APK:** ABI splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`; `isUniversalApk=false`), `resourceConfigurations` limited to `en`/`hi`, legacy JNI packaging, resource excludes (`META-INF/*`, `*.kotlin_metadata`, `*.proto`, …).
- **Signing:** `keystore.properties` or `MYKEYBOARD_KEYSTORE_*` env vars; V1/V2/V3 enabled; release minified with `proguard-android-optimize.txt` + `proguard-rules.pro` (keeps IME service, activities, `CoroutineWorker`, Room, LiteRT, ML Kit).
- **CI:** `.github/workflows/build-apk.yml` (manual `workflow_dispatch`): unit tests → ephemeral release keystore → `assembleDebug` + `assembleRelease` → `apksigner verify` + debuggable/testOnly grep → publish APKs to movable `apk-build` tag (orphan branch, force-updated).

---

## 11. Key Design Decisions & Trade-offs

| Decision | Why | Trade-off accepted |
|---|---|---|
| Custom Canvas IME instead of Compose/ViewGroup | Deterministic sub-16 ms commits, zero-alloc draw, no Compose init in IME process | More manual layout/render code (`KeyboardLayoutManager`, `KeyRenderer`) |
| Pure-JVM `:core`/`:language` | Fast JVM unit tests without Robolectric; enforces Fast-Path purity | Android APIs (e.g. `EditorInfo`) must be abstracted (`EditorSnapshot`, `InputController`) |
| `StateFlow` caching + `ensureHydrated()` | Fast Path never does disk I/O; Direct-Boot safe | Brief window where defaults are served before hydration (mitigated by locked-device incognito) |
| In-memory lexicons + n-grams instead of ML models for prediction/spell | <1 ms, offline, no download, predictable memory | Bounded vocabulary; OOV handled by phonetic beam search / SymSpell deletes |
| Optional LiteRT/ML Kit behind `AiResult.Unavailable` | Graceful degradation when models/packs absent; no crashes | Summarization/translation unavailable until user downloads (by design) |
| Manual DI via composition root | No reflection overhead at cold start; explicit wiring | More boilerplate than Hilt/Koin (acceptable at this scale) |
