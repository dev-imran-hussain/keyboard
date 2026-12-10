# Mykeyboard — Performance Guidelines

> **North star:** a key press must feel instantaneous on a low-end Android 8.0 device: visual feedback on `ACTION_DOWN`, text committed within the same frame budget, suggestions arriving later without ever blocking input.
> **Derived from:** `KeyboardService` (2,937 lines), `KeyRenderer`, `KeyboardView`, `TouchHandler`, `LocalPredictionEngine`, `SymSpellChecker`, `LiteRtModelManager`, `ThemeAssetStorage`, `AnimatedGifView`, plus the latency tests in `:ime`/`:intelligence`. Existing `*.md` files were ignored.

---

## 1. Budgets (release gates)

| Path | Budget | Enforcement / evidence |
|---|---|---|
| Touch → press visual | **≤ 1 frame (16.7 ms @60 Hz)** | No async work in `ACTION_DOWN`; key press state is a field flip + `invalidate()` |
| Touch → text committed | **≤ 8 ms** typical, ≤16 ms worst | `onKeyCommit` is synchronous: state machine → language engine → `InputController` |
| Layout computation (`buildRows` + `layoutKeys`) | **< 5 ms** per rebuild | `KeyboardLayoutManagerTest` computes layout **500 iterations** within budget |
| Suggestion lookup (`getCompletions`) | **< 1 ms** design target | Bucketed first-letter vocab + `ensureActive()` every 64 entries (`LocalPredictionEngine` doc) |
| Glide decode | **< 8 ms** | Downsampled path + subsequence prefilter + geometric scoring; `LocalIntelligenceTest` asserts latency |
| `KeyRenderer.draw()` allocations | **0 objects per frame** | Pre-allocated `Paint`s, static key cache, reused `RectF`/`Path` |
| Cold `onCreateInputView` | ≤ 120 ms to first draw | Static view tree; no Room/DataStore read on the Fast Path; heavy caches warmed off-path |
| Theme swap | ≤ 100 ms after decode (cached afterwards) | Path-keyed bitmap + font-keyed typeface caches; `lastAppliedThemeRenderKey` dedup |
| Model load | Only on explicit AI action | `getOrLoadInterpreter` with RAM guard; never during typing |
| Model idle unload | 90 s | `LiteRtModelManager` idle timer |
| Clipboard page | ≤ 50 rows per query | `LIMIT/OFFSET` paging, `CLIPBOARD_PAGE_SIZE` |

---

## 2. The Dual-Path Rule (mandatory)

**Fast Path** — synchronous, main thread, zero I/O:

```
ACTION_DOWN → TouchHandler state
ACTION_UP   → onKeyCommit → KeyboardStateMachine → LanguageEngine.processCharacter
            → (optional) UnicodeFontStyler.transformText
            → (optional) ShortcutRepository.findMatchingTrigger   ← in-memory map only
            → InputController.commitText/setComposingText
            → KeyboardView.invalidate()
```

Rules:

- ❌ No `suspend`, `runBlocking`, `Flow.first()`, Room, DataStore, file, or network access.
- ❌ No object allocation per key in steady state (build strings only when composing changes).
- ❌ No `Log.*` on the hot path (release strips `Log.v/d/i` anyway, but debug builds matter).
- ✅ Reads come from `StateFlow.value` snapshots already cached by collectors.

**Intelligence Path** — asynchronous, cancellable:

```
requestSuggestionsAsync() → cancel previous Job → capture composing revision
  → Dispatchers.Default/IO: engine calls
  → if revision unchanged && privacy allows && view attached → ToolbarSuggestionView
```

Rules:

- One in-flight `Job` per concern (`suggestionJob`, `glideJob`, `aiAssistantJob`, `voiceJob`, `clipboardLoadJob`, `themeLoadJob`); a new keystroke cancels the previous one.
- Every long loop calls `ensureActive()`; results are discarded when the revision changed (stale results never overwrite newer input).
- Heavy models are unloaded in `onFinishInputView` and on `onTrimMemory` — never kept warm "just in case".

---

## 3. Rendering Performance

### 3.1 Zero-allocation drawing

`KeyRenderer` contract: *"Zero object allocations inside draw()"*.

| Technique | Detail |
|---|---|
| Pre-allocated `Paint`s | One per role (key fill, border, primary text, shifted text, pressed overlay, icon stroke); mutated (`color`, `textSize`, `alpha`) instead of re-created |
| Static key cache | Rebuilt only when layout/theme/size changes, not per frame |
| Vector icons | Drawn with `Path`/`drawLine`/`drawArc` — no per-frame `Bitmap` decodes |
| Text metrics caching | Glyph baselines computed on layout pass, reused in draw |
| `onAccent` computed once | ≥4.5:1 contrast decision made at theme apply time, not per frame |
| Bitmap backgrounds | Drawn from a cached, downscaled `Bitmap` (≤1080×720) |

### 3.2 Invalidation discipline

- Only the affected view is invalidated (`KeyboardView` for keys, `ToolbarSuggestionView` for strip, `ProductivityPanelHost` for panels).
- RGB/gradient animation drives a **bounded** invalidate loop that stops when: animations disabled, gaming mode, view detached, or `onTrimMemory`.
- Emoji grid is virtualized (only visible rows are laid out/drawn); fling uses `Scroller` with clamped velocity rather than recomposing.
- GIF playback (`AnimatedGifView`) uses `ImageDecoder` (API 28+) / `Movie` (API 26–27) with downsampled frames and stops on detach.

### 3.3 View hierarchy

`rootFrame → dockedOuterRow → keyboardCardWrapper → (gutter | handle bar) + ToolbarSuggestionView + ProductivityPanelHost + KeyboardView`. Depth is fixed and small (no dynamic inflation per key), and panel content is added/removed on switch rather than kept mounted.

---

## 4. Startup Performance

| Phase | Work | Rule |
|---|---|---|
| `Application.onCreate` | Lazy singletons only; StrictMode in debug | No DB open, no DataStore read, no asset parse |
| `KeyboardService.onCreate` | Dependency resolution (fast: provider or fallback), `serviceScope` | No I/O |
| `onCreateInputView` | Build view tree, apply cached settings/theme, start collectors | Target ≤120 ms to first draw |
| Hydration | `ensureHydrated()` on repositories after unlock | Runs once; guarded by `AtomicBoolean`/double-checked lock |
| Pre-warm | Emoji catalog (IO), prediction/spell lexicons (Default) | Off-Path, cancellable, never blocks first draw |
| Settings app | `reportFullyDrawn` on first composed frame | Cold-start measurement hook |

**Cold-start anti-patterns (forbidden):** reading DataStore in `onCreateInputView`, parsing `unicode_emoji_db.json` synchronously, decoding theme bitmaps on main, opening Room on main.

---

## 5. Memory Guidelines

| Concern | Rule |
|---|---|
| LiteRT load guard | Refuse if `ActivityManager.isLowMemory` **or** `availMem < 256 MB` → `INCOMPATIBLE_LOW_RAM` |
| Model unload | 90 s idle, plus immediate unload in `onFinishInputView` / `onTrimMemory` |
| Bitmap cache | Keyed by path + downscale; released in `onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` and `onTrimMemory(RUNNING_LOW)` |
| Typeface cache | Keyed by font path; cleared with the bitmap cache |
| Emoji catalog | Single parsed instance (1,906 entries) + inverted keyword index; no per-category duplication |
| Prediction vocab | `ConcurrentHashMap` learned maps with `pruneSmallestEntry` bounding; lazy first-letter buckets built once |
| GIF playback | One active `AnimatedImageDrawable`/`Movie`; frames downsampled; released on detach |
| Clipboard | Paged queries (`LIMIT/OFFSET`), never "load all"; retention prunes to ≤200 entries / ≤256 KB each |
| Image import | Background downscaled to ≤1080×720 with `inSampleSize`; fonts capped at 8 MB |

**Leak checks in debug:** `StrictMode` VM policy detects activity leaks, leaked `Closeable`s, and leaked SQLite objects.

---

## 6. Storage & I/O Rules

- All Room/DataStore/file work on `Dispatchers.IO`; all parsing/scoring on `Dispatchers.Default`.
- Repositories expose `StateFlow`/`Flow` so the UI reads cached values instead of re-querying.
- Clipboard writes are deduplicated by unique `content_hash` — repeated copies of the same text do not grow the DB.
- Retention runs **once** per unlock on IO (`DataRetentionManager`), never during typing.
- Model downloads use `WorkManager` with `CONNECTED` constraint, Range resume, 16 KB hashing buffer, and SHA-256 verification **before** activating the file.
- WAL journal mode keeps reads non-blocking while writes happen.

---

## 7. Network Rules

Typing is 100 % offline. Network is used only for:

1. explicit HTTPS model downloads (`ModelDownloadWorker`, HTTPS-only + mandatory SHA-256),
2. explicit ML Kit translation pack downloads (`TranslationEngine.downloadLanguage`).

Never: silent downloads, telemetry, analytics, crash-report uploads, remote config, ad SDKs.

---

## 8. Regression Testing & Profiling

| Check | How |
|---|---|
| Layout latency | `KeyboardLayoutManagerTest` (500 iterations) |
| Prediction/glide latency | `LocalIntelligenceTest` latency assertions |
| Grapheme deletion correctness+speed | `GraphemeClusterHelperTest` |
| Contrast (no runtime cost regressions from color math) | `ThemeConfigTest` |
| Jank | On-device `adb shell dumpsys gfxinfo com.mykeyboard.app framestats`; target <1 % janky frames on keypress |
| Cold start | `adb shell am start -W` for `SettingsActivity`; `reportFullyDrawn` log |
| Memory | `adb shell dumpsys meminfo com.mykeyboard.app` before/after model load and after `onFinishInputView` |
| Release fidelity | Always profile the **release** build: R8 full mode changes inlining/class layout |

**Definition of "fast enough":** typing 60 wpm on a `minSdk 26` device with prediction, spell check, and glide enabled produces no visible input lag and no frame drops attributable to the IME.

---

## 9. Performance Checklist (PR review)

- [ ] New work is explicitly assigned to Fast Path or Intelligence Path.
- [ ] No `suspend`/I/O/allocation added inside `onKeyCommit`, `TouchHandler` callbacks, or `KeyRenderer.draw`.
- [ ] New loops over vocab/data call `ensureActive()` and respect a new/updated `Job` cancellation point.
- [ ] New caches are keyed, bounded, and released in `onTrimMemory`.
- [ ] New bitmaps/models/typefaces have a size cap and an off-main-thread load.
- [ ] Any new animation is disableable and stops when detached.
- [ ] Added indexes cover new query shapes (paging/ordering).
- [ ] A JVM test or latency assertion accompanies any hot-path algorithm change.
