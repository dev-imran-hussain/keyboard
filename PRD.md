# Product Requirements Document (PRD) — FastKeyboard

## 1. Product Vision & Objectives

**FastKeyboard** is a production-oriented, offline-first Android Input Method Editor (IME) paired with a Jetpack Compose configuration and customization application. It delivers ultra-low-latency typing, reliable multilingual input (**English**, **Hindi Devanagari**, and **Hinglish**), deep customization, productivity tools, strict privacy guarantees, and optional on-device AI enhancements.

### Non-Negotiable Priorities
1. Sub-16ms keystroke responsiveness (60 FPS target; Fast Path never waits on AI or I/O).
2. Lightweight architecture with low baseline RAM and near-zero idle CPU/battery usage.
3. 100% offline capability for all core typing and productivity features.
4. Zero telemetry, zero keystroke logging, and strict sensitive/password field protection.
5. Real system-level IME registration operable across third-party Android apps.

---

## 2. Target Users & Primary Use Cases

- **Bilingual Indian & Global Users:** Seamless switching and typing across English, Hindi (Devanagari), and Hinglish (Romanized Hindi transliterated offline to Devanagari).
- **Privacy-Conscious Users:** Users requiring offline-only typing, automatic password protection, Incognito mode, and explicit data deletion without cloud sync.
- **Power & Productivity Users:** Fast access to local clipboard history (with pinning & search), text snippets, custom expansion shortcuts, date/time insertion, emoji/kaomoji/symbol panels, and local GIFs.
- **Customization Enthusiasts & Mobile Gamers:** Custom backgrounds (SAF-imported photos), dark/light/gradient/neon/optional-RGB themes, key shapes/borders/transparency, profiles, one-handed/split/floating layouts, and low-overhead Gaming Mode.

---

## 3. Functional Requirements by Module

### Module 1: Basic Typing
| ID | Requirement | Acceptance Criteria |
| :--- | :--- | :--- |
| M1-01 | Standard QWERTY layout + dedicated 0–9 number row | Toggleable number row; accurate hit targets across portrait/landscape. |
| M1-02 | Lowercase, Uppercase, Shift, and Caps Lock | Single-tap Shift capitalizes next char; double-tap or long-press Shift locks Caps; visual state clearly distinct. |
| M1-03 | Backspace & continuous long-press deletion | Single tap deletes 1 logical unit (surrogate-pair safe, Devanagari codepoint-safe); hold repeats at configurable delay/interval, accelerating cleanly for long holds. |
| M1-04 | Spacebar & Enter key | Enter adapts icon & action to `EditorInfo.imeOptions` (`DONE`, `SEARCH`, `SEND`, `NEXT`, `GO`, newline). |
| M1-05 | Symbols & special characters + long-press alternates | Dedicated symbols layer (`?123`, `=\<`); long-press popup on keys reveals accented/alternate chars with drag-to-select. |
| M1-06 | Multitouch & accidental duplicate prevention | Supports fast roll-over typing (second finger `ACTION_POINTER_DOWN` commits/registers cleanly without dropping keys) and debounces hardware bounce. |
| M1-07 | Haptic feedback & keypress sound | Adjustable vibration toggle & intensity (amplitude scaling + duration fallback); adjustable sound toggle & volume via `SoundPool`. |
| M1-08 | Adjustable key size & keyboard height | Real-time layout scaling persisted via DataStore. |
| M1-09 | Sensitive & password field respect | Detects `TYPE_TEXT_VARIATION_PASSWORD`, `WEB_PASSWORD`, `VISIBLE_PASSWORD`, `NUMBER_VARIATION_PASSWORD`, and `IME_FLAG_NO_PERSONALIZED_LEARNING`. |

### Module 2: Hindi and Multilingual Typing
| ID | Requirement | Acceptance Criteria |
| :--- | :--- | :--- |
| M2-01 | English typing | Standard QWERTY + offline English dictionary suggestions/spell check. |
| M2-02 | Hindi typing (Devanagari) | Native Devanagari layout with consonants, independent vowels, matras, virama (`्`), anusvara, chandrabindu, nukta, and conjunct composition. |
| M2-03 | Hinglish typing & transliteration | Typing Romanized Hindi (e.g., `namaste`) yields offline Devanagari candidates (e.g., `नमस्ते`) in the suggestion strip without blocking keystrokes. |
| M2-04 | Bilingual Hindi-English typing | Supports mixed-script sentences and explicit candidate accept/reject without forced auto-conversion. |
| M2-05 | Language switching & persistence | Dedicated language switch key (and spacebar indicator); switches without clearing active editor text; remembers last selected language per profile/global setting. |
| M2-06 | Safe Unicode composition & cursor handling | Uses `Normalizer` (NFC) where appropriate, `BreakIterator` / codepoint-safe deletion, and handles cursor placement inside composed clusters cleanly. |
| M2-07 | Modular regional language architecture | Abstract `LanguagePack` + `LanguageEngine` contract allows adding future regional packs without modifying `:ime`. Only English, Hindi, and Hinglish are claimed supported until further packs ship with layouts, composers, and tests. |

### Module 3: AI-Powered Features (Independent Controls & Non-Blocking)
| ID | Feature | Requirements |
| :--- | :--- | :--- |
| M3-01 | AI Sentence Correction | Suggests structural fixes preserving meaning; never auto-replaces without user acceptance; independent ON/OFF toggle; optional LiteRT model. |
| M3-02 | Grammar Correction | Identifies common grammatical errors in offline-supported languages; displays explanation/suggestion on user request; independent ON/OFF toggle. |
| M3-03 | Automatic Spelling Correction | Local dictionary correction; avoids mangling unknown proper nouns; user can revert/accept; independent ON/OFF toggle. |
| M3-04 | Smart Word Suggestions | Context-aware, frequency-aware, language-aware suggestions; independent ON/OFF toggle. |
| M3-05 | Next-Word Prediction | Predicts multiple next words using local context asynchronously; never delays key insertion; independent ON/OFF toggle. |
| M3-06 | Text Summarization | Summarizes explicitly selected or submitted text via optional offline LiteRT model; zero network transmission. |
| M3-07 | Text Translation | Translates explicitly selected or submitted text using offline language packs (ML Kit On-Device Translation / optional LiteRT); displays model availability and download status. |
| M3-08 | Voice-to-Text | User-initiated mic button; clear recording/listening state & explicit Stop control; handles `RECORD_AUDIO` permission denial; uses on-device speech recognition (`SpeechRecognizer.createOnDeviceSpeechRecognizer` on API 31+ / offline fallback); clearly communicates if offline speech model is missing; never records in background. |

### Module 4: Customization & Themes
- Dark mode, Light mode, Gradient themes, Neon theme, optional RGB gaming theme (explicitly flagged for battery/CPU impact).
- Custom keyboard background & user-selected photo via Android Storage Access Framework (SAF), stored in app-private storage, pre-scaled/cached off the UI thread.
- Custom fonts (bundled safe open-license typefaces + user-selectable font styles).
- Key border toggle/style, key transparency slider, keyboard height adjustment, Rounded vs Square key shapes.
- Dedicated Theme Gallery with live previews, instant apply, local persistence, readable contrast safeguards, and guaranteed fallback to default theme on corrupt/missing assets.

### Module 5: Productivity Features
- **Clipboard History:** Room-backed with pagination, FTS/indexed search, configurable max entry count & text-size cap, pin/unpin, individual delete, clear all, intelligent duplicate deduplication (updates timestamp / moves to top without duplicating), respects `EXTRA_IS_SENSITIVE` (API 33+) and Android OS background clipboard restrictions.
- **Text Snippets:** CRUD for frequently used messages with optional category/tag organization and one-tap insertion.
- **Custom Shortcuts:** User-defined trigger->expansion pairs (e.g., `mymail` -> `user@example.com`), explicit suggestion chip or space-confirm behavior to avoid unintended expansion.
- **Number Panel:** Dedicated 3x4 numpad + math/currency quick keys with fast toggle back to alphabet.
- **Date & Time Insertion:** Configurable date/time format presets inserted via one-tap utility chip or panel.
- **Email & Phone Shortcuts:** User-configured personal email/phone quick-insert entries (editable/deletable; **never** read from system Contacts).
- **Emoji Search & Picker:** Offline categorized emoji dataset, keyword/name search, recently used & frequently used sections.
- **GIF Support:** Offline-only local GIF library imported by the user via SAF; inserted via `InputConnectionCompat.commitContent` when the host app declares `image/gif` MIME support; clear messaging when an app/field rejects GIFs.
- **Kaomoji & Symbols:** Categorized kaomoji, mathematical symbols, currency symbols, and common special characters.

### Module 6: Advanced Features
- **Gesture-Based Cursor Control:** Horizontal spacebar drag moves cursor precisely with visual feedback and clear tap-vs-drag threshold.
- **One-Handed Mode:** Left-docked or right-docked compact keyboard with adjustable width and one-tap restore.
- **Floating Keyboard:** Draggable floating card inside the IME window using `TouchableInsets.REGION` without requesting `SYSTEM_ALERT_WINDOW`, with one-tap restore to docked mode.
- **Split Keyboard:** Ergonomic left/right split layout for wide screens/landscape with adjustable center gap and restore button.
- **Gaming Mode:** Disables non-essential animations, RGB effects, optional sound/haptics, and heavy AI inference for deterministic low-latency input.
- **Multiple Keyboard Profiles:** Save/switch named profiles (e.g., Default, Work, Hindi, Gaming) binding theme, language, and typing preferences locally.
- **Offline Word Prediction:** Lightweight compact trie/n-gram engine with graceful fallback.

### Module 7: Privacy & Security
- Offline typing mode, zero telemetry, zero keystroke logging, no password storage.
- Automatic detection of password/sensitive fields and `IME_FLAG_NO_PERSONALIZED_LEARNING`.
- User-toggleable Incognito Mode with persistent visual indicator on the keyboard toolbar; disables prediction learning, clipboard capture, and AI history retention.
- Least-privilege permissions, backup exclusions (`allowBackup="false"` / explicit extraction rules), complete data deletion controls, and transparent in-app Privacy Policy.

---

## 4. Explicitly Excluded Features (Out of Scope)

Per project specification, the following **must NOT be implemented**:
1. **Swipe / Gesture-glide typing** (sliding across letters to form words). Note: horizontal spacebar cursor gesture *is* required and distinct from swipe typing.
2. **Custom key layout editor** (drag-and-drop key remapping).
3. **Personal dictionary** (custom user vocabulary learning/editing table). Note: Snippets and Custom Shortcuts are distinct productivity features and *are* in scope.

---

## 5. Non-Functional Requirements & Engineering Budgets

| Metric | Initial Target (to be verified via Benchmark on real devices) |
| :--- | :--- |
| Keypress to `commitText` latency | < 16 ms (p95) |
| Rendering Frame Rate | 60 FPS (frame time < 16.6 ms; zero dropped frames during rapid typing) |
| Cold-start `onCreateInputView` | < 80 ms on mid-range hardware |
| Warm-start `onStartInputView` | < 20 ms |
| Idle Baseline RAM (no large AI loaded) | < 40 MB |
| Idle CPU (keyboard hidden) | ~0% (all timers, animations, listeners paused) |
| Supported Android Versions | Android 8.0 (API 26) through Android 15 (API 35) |
