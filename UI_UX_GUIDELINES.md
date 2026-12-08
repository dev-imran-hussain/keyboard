# UI / UX Guidelines — Mykeyboard

## 1. Keyboard Surface Ergonomics & Visual Hierarchy

### 1.1 Layout Proportions
- **Toolbar / Suggestion Strip (Top Row, 42dp–48dp):**
  - Default idle state: Quick-access icons (Language Switch, Emoji, Clipboard, Snippets/AI, Theme/Settings, Voice Mic) on left/right, expanding smoothly into **3 Suggestion / Transliteration Chips** as soon as composing text begins.
  - Persistent **Incognito Badge** (shield/mask tint + subtle banner accent) replaces or tints the toolbar header whenever Incognito Mode or a Password Field is active.
- **Main Key Grid:**
  - Minimum touch target width: ~`32dp–36dp` on standard phones; height configurable (`42dp–56dp` per row).
  - Consistent horizontal gap (`4dp–6dp`) and vertical row gap (`6dp–8dp`), with outer edge padding hitting edge-to-edge cleanly so edge keys (`Q`, `P`, `Shift`, `Backspace`) never miss taps near screen bezels.
  - **Key Preview Popup:** Compact elevated callout above pressed letter keys (auto-disabled in Gaming Mode or Password fields for privacy/speed).
  - **Long-Press Alternates Overlay:** Appears cleanly anchored above the pressed key, highlighted by sliding finger without lifting.

### 1.2 Theme Readability & Contrast Rules
- **Minimum Contrast Ratio:** Key labels must maintain >= `4.5:1` contrast against the effective key cap color (WCAG AA).
- **Custom Photo Backgrounds:**
  - Users can adjust **Key Transparency (`0%–90%`)** and **Key Border** visibility.
  - Even at high key transparency over bright/busy photos, apply a dynamic adaptive label color + subtle text shadow or minimum scrim tint so labels never become illegible.
- **RGB Gaming Theme:**
  - **Explicitly marked optional** with a battery/CPU notice in Theme Gallery.
  - Automatically paused when keyboard is hidden or Gaming Mode ("Minimal Animations") is active.
- **Key Shapes:**
  - **Rounded:** `6dp–10dp` corner radius.
  - **Square:** `0dp–2dp` subtle radius.

---

## 2. Contextual Keyboard Panels (Zero Overcrowding)

All secondary tools open inside a dedicated **Panel Overlay** replacing the key grid (with a persistent "Back to Keys" / `ABC` bar at top/bottom):
1. **Emoji Panel:** Top contextual header with inline search bar (`Clear` / `Done` without leaving host app), Default Skin Tone swatch selector, Clear History button, two-way synced Category navigation (`Recent`, `Frequently Used`, and all 9 Unicode 16.0 categories), virtualized Canvas `EmojiGridView` (`1,906` base emojis / `3,781` valid Unicode sequences), and long-press `EmojiVariationPopup` for skin tones, mixed-skin-tone pairs, and family variations, paired with grapheme-cluster Backspace handling.
2. **Kaomoji & Symbols Panel:** Sub-tabs for Kaomoji, Math (`∑ √ ∞ ≈ ≠`), Currency (`₹ $ € £ ¥`), Arrows & Typography.
3. **Clipboard Panel:** Search bar, Pinned section at top, paged recent items, one-tap paste, swipe/button to Pin or Delete, clear notice if Clipboard is paused (Incognito) or OS-restricted.
4. **Snippets & Quick Contacts Panel:** Saved snippets + user-configured Email/Phone quick-insert buttons + Date/Time preset chips.
5. **GIF Panel:** Local user-imported GIF thumbnails + "Import GIF" button (launches SAF picker) + graceful empty/unsupported-app notice when host `EditorInfo` does not accept `image/gif`.
6. **Number Panel:** Dedicated `3x4` large-target numeric pad with arithmetic operators (`+ - * / % =`) and `ABC` toggle.
7. **AI Assistant Panel:** Explicit on-demand actions for selected/draft text: **Fix Grammar**, **Improve Sentence**, **Summarize**, **Translate** (source/target picker). Displays clear diff/preview with **Accept** / **Discard** buttons—never silently replaces text.

---

## 3. Adaptive Keyboard Modes

- **One-Handed Mode:** Shrinks keyboard width (`75%–88%`), docks Left or Right, reserves opposite gutter with two large buttons: **Expand to Full Width** and **Swap Side**.
- **Floating Mode:** Compact draggable card with top drag handle (`===`) and **Dock** button to return to standard mode.
- **Split Mode:** Splits QWERTY into ergonomic left/right halves on tablets or landscape (`>= 600dp` width) with adjustable center gap (`48dp–160dp`) and **Merge** button.
- **Gaming Mode:** Compact visual state, zero key popups, zero RGB/ripple animations, optional silence/no-haptic toggle, and minimal suggestion strip overhead.

---

## 4. Companion Settings Application (Jetpack Compose, Material 3)

### Navigation Architecture (11 Required Screens)
1. **Home Dashboard:** IME activation status banner ("1. Enable in System Settings" -> "2. Select Mykeyboard"), active profile card, quick toggles (Incognito, Gaming Mode, Offline Status), and quick links.
2. **Live Keyboard Preview:** Interactive sandbox text field inside Settings to test themes, sounds, haptics, key sizes, and Hinglish immediately.
3. **Language Settings:** Enable/disable English, Hindi, Hinglish; set default language; Hinglish space-commit behavior; modular Language Packs list (with honest "Installed" vs "Planned/Unavailable" badges).
4. **Theme Gallery:** Built-in themes (Light, Dark, Gradients, Neon, RGB), "Create Custom Theme" (SAF Photo picker, key shape, borders, transparency, font selector, live preview).
5. **Clipboard Manager:** Full searchable/paginated clipboard list, Pin/Unpin, Delete, Clear All, retention count & max-size sliders.
6. **Snippet & Shortcut Manager:** Tabs for Snippets, Custom Shortcuts (`mymail`), and Quick Email/Phone entries + Date/Time format config.
7. **AI Settings:** Independent switches for AI Sentence Correction, Grammar Correction, Auto Spelling Correction, Smart Word Suggestions, Next-Word Prediction, and Voice Typing preferences.
8. **Model Manager:** Lists local & optional models (Prediction dictionaries, LiteRT Grammar/Summarization, ML Kit Translation packs, On-Device Voice check). Shows exact file size, SHA-256 verification state, Download / Import Local Model (SAF) / Delete controls, and device RAM compatibility notice.
9. **Privacy Settings:** Incognito toggle, Offline-only enforcement toggle, Sensitive field policy summary, Permission manager with plain-language justifications, and "Delete All Local Data" action.
10. **Advanced Settings:** Key size, keyboard height, long-press timing, repeat rate, number row toggle, spacebar cursor gesture sensitivity, One-Handed/Split/Floating defaults, Profile manager, and Gaming Mode options.
11. **About & Privacy Policy:** Version info, offline-first architecture guarantee, transparent local storage breakdown, and open-source licenses.

### Required UI States
Every data-driven or async screen MUST implement:
- **Loading state** (skeleton/progress indicator)
- **Empty state** (clear explanation + primary action, e.g., "No local GIFs imported yet — Tap + to import from device")
- **Error state** (actionable retry or clear failure reason, e.g., corrupt image/checksum mismatch)
- **Permission explanation** (in-context rationale before system prompt, plus Settings deep-link if permanently denied).
