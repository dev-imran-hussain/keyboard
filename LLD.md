# Low-Level Design (LLD) — FastKeyboard

## 1. IME Module (`:ime`)

### 1.1 `KeyboardService : InputMethodService`
- **Responsibilities:**
  - Implements `onCreate()`, `onCreateInputView()`, `onStartInput(attribute, restarting)`, `onStartInputView(info, restarting)`, `onUpdateSelection(...)`, `onFinishInputView(finishingInput)`, `onComputeInsets(outInsets)`, `onConfigurationChanged(newConfig)`, `onTrimMemory(level)`, `onDestroy()`.
  - Creates a `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` tied to service lifecycle; session scope cancelled on `onFinishInputView`.
  - Instantiates `ImeRootContainer` (FrameLayout hosting `SuggestionStripView` / Toolbar, `KeyboardView`, and lazy-inflated contextual panel host for Emoji, Clipboard, Snippets, GIFs, Number Pad, and AI Assistant).
  - Applies `onComputeInsets` dynamically for Normal, One-Handed, Split, and Floating modes:
    - **Docked:** `contentTopInsets` and `visibleTopInsets` equal keyboard top; `touchableInsets = TOUCHABLE_INSETS_FRAME`.
    - **Floating:** `contentTopInsets = rootHeight`, `visibleTopInsets = rootHeight` (host app does not resize/pan), `touchableInsets = TOUCHABLE_INSETS_REGION` matching exact floating card `Rect`.

### 1.2 `KeyboardView : View`
- **Responsibilities:**
  - Owns `KeyRenderer` and `TouchHandler`.
  - Measures exact keyboard height from `KeyboardPreferences.heightPercent`, key size multiplier, and number-row visibility.
  - Triggers `KeyboardLayoutManager.layoutKeys(width, height, mode, state)` **only** when dimensions, mode, or orientation change (cached `List<PositionedKey>`).
  - Draws background layer (cached pre-scaled `Bitmap`, gradient `Shader`, or solid color) -> optional RGB border/glow layer (animated only when visible + RGB enabled + Gaming Mode off) -> keys via `KeyRenderer` -> floating key-preview popup or long-press alternate popup.
  - Exposes `invalidateKey(keyId)` for dirty-rect partial invalidation when feasible.

### 1.3 `KeyRenderer`
- **Pre-allocated Objects (zero allocation in `onDraw`):**
  - `keyBgPaint: Paint`, `keyPressedPaint: Paint`, `keyBorderPaint: Paint`, `labelPaint: TextPaint`, `subLabelPaint: TextPaint`, `popupPaint: Paint`, `tempRectF: RectF`, `tempPath: Path`.
- **Rendering Logic:**
  - Applies `ThemeConfig`: rounded (`cornerRadiusPx`) vs square (`0f` or `2dp` micro-chamfer), key transparency (`alpha`), border width/color, custom `Typeface`.
  - Contrast Guard: Computes relative luminance of effective key/background color and adjusts label color or subtle key-backing scrim alpha if contrast drops below WCAG AA (4.5:1) for user-uploaded photo backgrounds.

### 1.4 `TouchHandler`
- **State Machine per Active Pointer (`SparseArray<PointerState>`):**
  - Supports up to 5 simultaneous pointers for rapid roll-over typing (`ACTION_DOWN`, `ACTION_POINTER_DOWN`, `ACTION_MOVE`, `ACTION_UP`, `ACTION_POINTER_UP`, `ACTION_CANCEL`).
  - **Key Hit-Testing:** Spatial row-bucket lookup (O(1) row index calculation + O(keys_in_row) check, ~10 keys max) with slight hitbox expansion for edge keys.
  - **Long-Press Handling:** Schedules runnable via `Handler(Looper.getMainLooper())` with configurable `longPressTimeoutMs` (default 350 ms, range 200–700 ms).
    - On **Backspace**: enters repeat-delete loop (`repeatIntervalMs`, accelerating after 10 deletions).
    - On **Letter/Symbol key**: opens `AlternateCharsPopup`; subsequent `ACTION_MOVE` selects alternate char; `ACTION_UP` commits selected alternate.
    - On **Shift**: toggles Caps Lock directly if configured.
  - **Spacebar Cursor Gesture:**
    - On `ACTION_DOWN` over `KeyCode.SPACE`, tracks `startX`.
    - Once `|dx| > touchSlop * 1.5f`, transitions pointer into `CURSOR_DRAG` state (suppresses space insertion on `ACTION_UP`).
    - Every `cursorStepPx` (configurable sensitivity) horizontal delta dispatches `CursorController.moveHorizontal(steps)` + subtle haptic tick.
  - **Floating Window Drag:** Drag handle bar in floating header captures touch deltas and updates `(floatingX, floatingY)` clamped to screen bounds, calling `KeyboardService.requestUpdateInsets()`.

### 1.5 `InputController` & `TextEditor` & `CursorController`
- **`InputController`** wraps `InputConnection` safely (all calls guarded against `null` `InputConnection` or dead binder exceptions):
  - `commitText(text, newCursorPosition = 1)`
  - `setComposingText(text, newCursorPosition = 1)`
  - `finishComposingText()`
  - `deleteBeforeCursor(logicalUnits)`: Uses `getTextBeforeCursor(4, 0)` to detect UTF-16 surrogate pairs (emojis) so a single backspace never leaves an orphaned half-surrogate; in Devanagari mode, deletes 1 Unicode code point (removing a mistyped matra cleanly) unless configured for whole-cluster delete.
  - `performEditorAction(imeOptions)`: Executes `EditorInfo.imeAction` (`DONE`, `SEARCH`, `SEND`, `NEXT`, `GO`) or sends `KEYCODE_ENTER` when `IME_FLAG_NO_ENTER_ACTION` or multi-line edit text.

---

## 2. Core State Machine (`:core`)

```text
ShiftState:
  LOWERCASE  --(tap Shift)--> SHIFTED_ONCE --(letter typed)--> LOWERCASE
  SHIFTED_ONCE --(tap Shift within doubleTapMs OR long-press)--> CAPS_LOCK
  CAPS_LOCK --(tap Shift)--> LOWERCASE

KeyboardMode:
  ALPHA | SYMBOLS_PAGE_1 | SYMBOLS_PAGE_2 | NUMBER_PAD

PanelMode:
  NONE | EMOJI | CLIPBOARD | SNIPPETS | GIF | KAOMOJI_SYMBOLS | AI_ASSISTANT | PROFILE_SWITCHER

LayoutFormFactor:
  DOCKED | ONE_HANDED_LEFT | ONE_HANDED_RIGHT | FLOATING | SPLIT
```

- `KeyboardState` is an immutable data class emitted via `StateFlow<KeyboardState>` from `KeyboardController`.
- `composingRevision: AtomicLong` increments on every key/delete/cursor event to prevent out-of-order async AI/transliteration updates from overwriting newer text.

---

## 3. Language Module (`:language`)

### 3.1 `EnglishEngine`
- Passes direct ASCII/Latin characters to `TextEditor`.
- Maintains current word token buffer (`[a-zA-Z']+`) up to cursor for fast prefix lookup in `PredictionEngine` and `SpellChecker`.

### 3.2 `HindiEngine` & `UnicodeComposer`
- **Layout:** Layered Devanagari layout (Consonants + common matras on main layer; Shift layer for aspirated consonants, full independent vowels, rare conjunct symbols, nukta `़`, chandrabindu `ँ`, visarga `ः`).
- **Composition Rules (`UnicodeComposer`):**
  - Tracks current syllable state:
    - Typing Consonant + Vowel Matra -> attaches matra directly (`क` + `ि` -> `कि`).
    - Typing Vowel Matra on empty/non-consonant context -> optionally inserts independent vowel or standalone matra per user setting.
    - Typing Virama (`्`) + Consonant -> forms conjunct (`क` + `्` + `ष` -> `क्ष`).
    - Normalizes combined sequences (e.g., `क` + `़` -> `क़` NFC vs NFD consistency) using `java.text.Normalizer.Form.NFC`.
  - **Cursor Safety:** Inspects surrounding text via `InputConnection.getExtractedText` / `getTextBeforeCursor` when user taps elsewhere (`onUpdateSelection`) and resets composing buffer cleanly without corrupting already-committed syllables.

### 3.3 `HinglishEngine` & `TransliterationEngine`
- **Two-Stage Offline Pipeline (runs on `Dispatchers.Default`):**
  1. **Exact/Prefix Lexicon Lookup (Trie / Hash Map, < 1 ms):**
     - Normalized lowercase Roman key -> ranked list of `(devanagari, logFreq)` pairs (e.g., `"namaste"` -> `[("नमस्ते", -2.1)]`, `"hai"` -> `[("है", -0.8), ("हैं", -1.4)]`).
     - Handles common spelling variations (`"kya"`/`"kyaa"`, `"nahi"`/`"nahin"`, `"acha"`/`"achha"`).
  2. **Rule-Based Phonetic Beam-Search Transducer (Fallback for OOV):**
     - Tokenizes Roman input greedily with top-k beam width (`K = 4`) across consonant digraphs (`ksh`, `gya`, `kh`, `gh`, `chh`, `jh`, `th`, `dh`, `ph`, `bh`, `sh`) and vowel lengths (`a`, `aa`, `i`, `ee`, `u`, `oo`, `e`, `ai`, `o`, `au`, `ri`).
     - Applies word-initial vs word-medial vowel rules (`a` at start -> `अ`, after consonant -> inherent schwa or `ा` for `aa`).
  3. **Candidate Presentation:**
     - Emits top 3 candidates in suggestion strip: `[Raw Roman | Top Devanagari | Alt Devanagari]` (or `[Top Devanagari | Raw Roman | Alt Devanagari]` based on user Hinglish preference).
     - User taps a Devanagari chip to replace the composing Roman word, or taps Space to commit either Roman or auto-selected top Devanagari (user-configurable; default: explicit tap or configurable space-commit, with instant undo on Backspace!).

### 3.4 `LanguageDetector`
- **Strict Non-Disruptive Rule:** Language detection is **advisory only** (used to rank English vs Hinglish suggestions in Bilingual mode). It **never** silently switches the active keyboard layout out from under the user.
- Combines lightweight character-script check (`\u0900..\u097F` -> Hindi) + Hinglish bigram/lexicon heuristic + optional ML Kit `LanguageIdentification` for longer multi-word sentences.

---

## 4. Intelligence Module (`:intelligence`)

### 4.1 `PredictionEngine` & `SpellChecker` (Always-Available Lightweight Tier)
- **Data Structure:** Memory-mapped or compact compressed Double-Array Trie / DAWG loaded asynchronously once per enabled language (`~1–4 MB` per language).
- **Next-Word Prediction:** Bigram/trigram lookup table `(prevWord2, prevWord1) -> top 3 candidates`. Returns in `< 3 ms`.
- **Spell Checking:** SymSpell (Symmetric Delete algorithm, edit distance <= 2) on local vocabulary. Skips capitalized mid-sentence proper nouns and tokens containing digits/URLs/emails so unknown names are not aggressively overwritten.

### 4.2 Optional Heavy AI (`GrammarEngine`, `SentenceCorrectionEngine`, `SummarizationEngine`, `TranslationEngine`)
- **Model Lifecycle (`ModelManager`):**
  - States: `NOT_INSTALLED`, `DOWNLOADING(progress)`, `VERIFYING`, `READY_UNLOADED`, `LOADING`, `LOADED`, `FAILED(reason)`, `INCOMPATIBLE_LOW_RAM`.
  - Verifies SHA-256 checksum on disk before marking `READY_UNLOADED` or initializing LiteRT `Interpreter`.
  - Enforces single active heavy LiteRT model at a time on devices with `< 4 GB` RAM to prevent OOM.
  - Idle timeout (`90s`) or `onFinishInputView()` triggers `unloadModel()` (`interpreter.close()`).
- **Translation (`TranslationEngine`):**
  - Wraps ML Kit `Translator` with `TranslateLanguage.ENGLISH` <-> `TranslateLanguage.HINDI` (and additional offline packs listed by ML Kit).
  - Explicitly checks `RemoteModelManager.isModelDownloaded` before offering offline translation; shows download prompt in Model Manager if missing.
- **Voice Typing (`VoiceRecognitionEngine`):**
  - On API 31+, checks `SpeechRecognizer.isOnDeviceRecognitionAvailable(context)` and creates `SpeechRecognizer.createOnDeviceSpeechRecognizer(context)`.
  - On API 26–30, checks availability and uses `RecognizerIntent.EXTRA_PREFER_OFFLINE = true`; catches `ERROR_NETWORK` / `ERROR_LANGUAGE_NOT_SUPPORTED` / `ERROR_RECOGNIZER_BUSY` and surfaces a clear message ("Offline voice model unavailable for selected language on this device").
  - Streams partial results cleanly into `composingText` and commits final result on `onResults`, always providing an explicit Stop Mic button.

---

## 5. Productivity Subsystems (`:ime` + `:data`)

- **Clipboard Deduplication:** Computes `SHA-256` of normalized content (`contentHash`). If an identical unpinned/pinned entry exists, updates `updatedAt = now` (and moves it to top of query order) rather than inserting duplicate rows.
- **Retention Cleanup:** Triggered asynchronously after insert via DAO transaction: deletes oldest unpinned rows exceeding `maxUnpinnedCount` or `maxAgeDays`. Pinned entries are exempt from auto-pruning.
- **Custom Shortcuts Expansion:** Maintained in an in-memory `Map<String, String>` synchronized from Room/DataStore. Matches only exact word boundaries before cursor when user taps Space or taps the shortcut chip (with optional confirmation chip mode to prevent accidental expansions).
- **GIF Insertion:** Reads local GIF file URI via `FastKeyboardFileProvider`, queries `EditorInfoCompat.getContentMimeTypes(editorInfo)` for `"image/gif"`, grants temporary URI permission, and invokes `InputConnectionCompat.commitContent`. If unsupported by target app, displays an inline non-blocking toast/banner explaining target field does not accept GIFs.
