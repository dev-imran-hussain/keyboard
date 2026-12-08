# Performance Guidelines & Benchmarks — FastKeyboard

## 1. Engineering Targets (Initial Budgets)

> All targets below are engineering goals to be validated via Android Studio Profiler, Macrobenchmark, and Microbenchmark on real low-end, mid-range, and high-end devices once Phase 1+ builds exist.

| Metric | Target Budget | Measurement Method |
| :--- | :--- | :--- |
| Key touch (`ACTION_DOWN`) to `InputConnection.commitText` | **< 16 ms** (p95 < 12 ms) | `Trace.beginSection("FastPath_Key")` + Microbenchmark |
| Keyboard rendering frame time | **< 16.6 ms (60 FPS)**; 0% jank frames during fast typing | `JankStats` + `FrameTimingMetric` (Macrobenchmark) |
| IME Cold Start (`onCreateInputView`) | **< 80 ms** (mid-range) | Macrobenchmark `StartupTimingMetric` |
| IME Warm Start (`onStartInputView`) | **< 20 ms** | Systrace / Perfetto |
| Baseline IME RAM (PSS, no optional AI loaded) | **< 40 MB** | `Debug.MemoryInfo` / Android Profiler |
| Idle CPU when keyboard hidden | **~0%** | Battery Historian / CPU Profiler |
| Light Word Prediction / Hinglish Transliteration | **< 5 ms** (async on `Dispatchers.Default`) | Microbenchmark |
| Room Paged Clipboard Query (20 items) | **< 8 ms** | Microbenchmark + SQLite EXPLAIN QUERY PLAN |

---

## 2. Rendering & Touch Performance Rules

1. **Zero Allocations in `onDraw(Canvas)`:**
   - Pre-allocate `Paint`, `TextPaint`, `RectF`, `Path`, and `LinearGradient` shaders whenever layout or theme changes—never inside `onDraw()`.
   - Cache key label `StaticLayout` / measured baseline offsets on layout pass, not per frame.
2. **Pre-Processed Background Bitmap Cache:**
   - When a user selects a high-res photo (e.g., 4000x3000) via SAF, decode with `inSampleSize` and scale/blur once on `Dispatchers.IO` into exact keyboard dimensions (`ARGB_8888` or `RGB_565` if opaque), saving the processed copy to app-private cache.
   - Hold at most **1 active background `Bitmap`** in memory; `recycle()` or release on `onFinishInputView` / `onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` if needed.
3. **Partial Invalidation:**
   - Pressing/releasing a single key invalidates only the key's bounding box (plus popup area) rather than triggering full `requestLayout()` or redrawing static background layers when unchanged.
   - Optional: Cache static keyboard grid layer into an offscreen `Bitmap` / `RenderNode` (API 29+) during static typing, redrawing only pressed key highlight—especially valuable for devices with slower GPUs.
4. **Optional RGB Animation Throttling:**
   - When RGB theme is active and Gaming Mode is off, cap frame updates cleanly using `Choreographer` / `ValueAnimator` only while `isInputViewShown == true`. Stop immediately in `onFinishInputView()`.

---

## 3. Main Thread Hygiene

The Main Thread (`Dispatchers.Main.immediate`) is strictly reserved for:
- Touch dispatch (`TouchHandler`)
- `Canvas` drawing (`KeyboardView`)
- `InputConnection` commit/delete/cursor calls (`InputController`)
- Lightweight in-memory state updates (`KeyboardState`)

**Strictly Forbidden on Main Thread:**
- Room / SQLite queries or writes
- DataStore synchronous reads (`runBlocking` on UI thread is banned; use async `StateFlow` hydrated into memory snapshot)
- File I/O (reading GIFs, theme images, dictionary assets, AI models)
- Hinglish beam search, SymSpell edit-distance loops, LiteRT inference, ML Kit calls.

---

## 4. Memory & Battery Management

1. **Compact Language Assets:**
   - Store English/Hinglish lexicons as compact binary tries or memory-mapped (`FileChannel.MapMode.READ_ONLY`) files rather than huge `HashMap<String, List<String>>` Java objects, cutting heap usage and GC pauses dramatically.
2. **Lazy AI Model Loading & Auto-Unload:**
   - Optional LiteRT models are **never** loaded during `Application.onCreate()` or `KeyboardService.onCreateInputView()`.
   - Load only on explicit user trigger (AI Assistant action).
   - Start a `90s` idle unload timer after inference completes; also unload immediately on `onTrimMemory(TRIM_MEMORY_RUNNING_LOW)` or `TRIM_MEMORY_COMPLETE`.
   - Query `ActivityManager.getMemoryInfo()` before loading heavy models; refuse gracefully with `UnavailabilityReason.LOW_MEMORY_DEVICE` if available RAM is below safety threshold.
3. **Lifecycle-Aware Listeners:**
   - Unregister `ClipboardManager.OnPrimaryClipChangedListener` or pause processing when device is locked or keyboard is disabled.
   - Stop `VoiceRecognitionEngine` immediately on `onFinishInputView()`.
4. **No Background Polling:**
   - Zero timer loops or background services running when the keyboard is hidden.
