# Mykeyboard — UI/UX Guidelines

> **Two surfaces, two rule sets:** the **IME surface** is drawn on `Canvas` at 60–120 fps and must be predictable, contrast-safe, and thumb-reachable; the **companion app** is Material 3 Expressive Compose and must be calm, adaptive, and explanatory.
> **Derived from:** `ime/render/KeyRenderer.kt`, `ime/view/*.kt`, `ui/design/MykeyboardTheme.kt`, `ui/design/DesignComponents.kt`, `ui/*Screen.kt`, `core/model/BuiltInThemes`, `PanelDrawables.kt`. Existing `*.md` files were ignored.

---

## 1. Design Principles

1. **Type first, chrome second.** The keyboard surface is dense; decoration never competes with the key glyph. Toolbar/panels are collapsible and the suggestion strip is a single 44–48 dp row.
2. **Deterministic motion.** Every animation is bounded and interruptible. No animation runs on the Fast Path; RGB/gradient animation can be disabled by gaming mode.
3. **Contrast is a hard gate, not a preference.** Key text ≥4.5:1, icons/boundaries ≥3:1, on any theme including user photos and gradients (`KeyRenderer` computes `onAccent`; `PanelPalette` derives a deterministic tonal ramp).
4. **Explain, don't surprise.** Intelligence never auto-rewrites committed text; suggestions are chips the user taps. AI results are previewed with Accept/Discard.
5. **Privacy is visible.** Password fields visibly lose the toolbar/suggestions; incognito is surfaced where it matters; clipboard-limit is announced instead of silently evicting.
6. **Reachability over symmetry.** One-handed offsets, split spacebar thumb keys, floating drag handle, and a 48 dp bottom dock sit inside natural thumb arcs.

---

## 2. IME Surface Layout

```
┌───────────────────────────────────────────────────────┐
│ ToolbarSuggestionView                                 │
│  Row 1 (48 dp):  [⊞ hub] [ tool strip ─────────► ]    │
│  Row 1 alt:      [← back] [ suggestion chips ─────► ] │
│  Row 2 (paged):  [ recent emoji ◄ 1/2 ► ] [ 1 2 3 … ] │
├───────────────────────────────────────────────────────┤
│ ProductivityPanelHost (optional, replaces KeyboardView)│
│  contextual header / inline search pill               │
│  adaptive multi-column content (tone-based hierarchy) │
│  48 dp bottom dock: [Emoji][Clip][AI][Modes][Draw]…   │
├───────────────────────────────────────────────────────┤
│ KeyboardView (Canvas)                                 │
│  Row 1: 12345 67890 (digit hints, no separate row)    │
│  Rows 2–3: QWERTY / Devanagari                        │
│  Row 4: [⇧] Z X C V … [⌫]                             │
│  Row 5: [123/?] [,] [   space   ] [.] [↵/🔍/DONE]     │
│ Spacebar long-drag = cursor; swipe-right on letters   │
│  = number pad; swipe across letters = glide word      │
└───────────────────────────────────────────────────────┘
```

### 2.1 Toolbar & suggestion strip (`ToolbarSuggestionView`, 1,528 lines)

- **Dual-strip model:** Row 1 shows *either* the tool strip *or* suggestions; the hub icon switches between them with a gradient-wave ripple + width/alpha crossfade. When a suggestion exists, the strip auto-switches to suggestions; tapping the hub (or clearing composing) returns to tools.
- **Default tools** (`ToolbarTool.DEFAULT_BAR`): Fonts · Emoji · GIFs · Clipboard · Draw · Translate · Settings. All 14 tools are selectable in Appearance → Toolbar.
- **Row 2** is a two-page swipeable strip: page 1 = recent **or most-used** emoji (`Second Bar Emoji Order` segmented toggle, default Recent), page 2 = number row; snapping via `snapRow2ToPage` (fling velocity clamped). Row 2 is **hidden while the number pad is active**.
- **Sizing:** `toolbarSizeScale` 0.95 default, `toolbarItemScale` 1.30, `suggestionSizeScale` 1.20; "second bar" scales independently so the emoji/number strip can be sized without changing row 1.
- **Highlight:** `shortcutHighlightColor` (default `0xFFFFB300`) sets shortcut-expansion chips.
- **Gradient:** optional horizontal gradient (`toolbarGradientEnabled`, start/end colors) with `toolbarBackgroundOpacity` 0.25–1.0; the gradient animates as a slow wave only when animations are enabled.
- **Voice Listening banner:** teal pill (`voiceBarColor`, optional `voiceBarGradient`, `voiceBarTextScale` — Appearance → Voice Input Bar) showing 🎤 + "Listening..." + an uppercase language chip, with a red stop control.

### 2.2 Keyboard grid (`KeyboardLayoutManager`)

| Aspect | Rule |
|---|---|
| Key counts | 10 per letter row, 9 in home row with shift/backspace in the ends, 3–4 functional in bottom row |
| Sizing | `keySizeScale` 0.85–1.50 (default 1.10), `keyboardHeightScale` 0.50–1.45 (default 0.90), `keyGapScale` 1.00 |
| Labels | Primary + shifted label drawn on the key when shifted state differs; digit "hint" on the top letter row |
| Functional keys | Distinct vector icons (shift/backspace/enter/language/globe), never text glyphs |
| Spacebar | Pill shape; in **Split** form factor becomes `space_left` + `space_right` (each half weight) |
| Number pad | 4×3 grid (0–9, `.`, backspace) + operators + `ABC` return |
| Symbols | Page 1: common punctuation; page 2: math/currency/brackets; `&123`/`ABC` toggle in the corner |
| Action key | Label from `EditorActionType` (↵ ENTER, ✓ DONE, → NEXT, ‹ PREVIOUS, 🔍 SEARCH, ➤ GO, ✈ SEND) |

### 2.3 Form factors (`LayoutFormFactor`)

| Mode | Visual behavior | Gesture affordance |
|---|---|---|
| `DOCKED` | Full width, bottom-aligned | — |
| `ONE_HANDED_LEFT` / `RIGHT` | Width fraction 0.72–0.90 (default 0.80) anchored left/right, remaining space is a gutter | Gutter buttons: expand (restore 100%) and swap side |
| `FLOATING` | Draggable card with a handle bar; `onEvaluateFullscreenMode` returns false | Drag handle moves it; explicit dock button returns to `DOCKED` |
| `SPLIT` | Two halves with center gap 36–140 dp (default 64 dp); spacebar split into thumb keys | Gap is a dead zone (no accidental hits) |

---

## 3. Typography & Color

### 3.1 IME palette (`KeyboardThemeTokens`)

| Token | Meaning | Default (Midnight Dark) |
|---|---|---|
| `background` | Keyboard backdrop | `0xFF0E1116` |
| `keyBackground` / `keyPressed` | Key rest/pressed fill | `0xFF252A34` / accent-tinted |
| `keyText` | Key glyph | near-white |
| `accent` | Enter/active/active-pill | `0xFF0E7470` (teal) |
| `toolbarBackground` | Toolbar/panel base | tonal from background |

`ThemeConfig.toTokens()` clamps `transparency` to **0–0.88** and computes key alpha with a **floor of 28/255**, so a 100 % transparent-looking theme still renders legible keys over a photo.

### 3.2 Built-in themes (7)

| Theme | Character | Notes |
|---|---|---|
| Midnight Dark | Default, teal accent | `built_in_dark` |
| Crisp Light | High-contrast light | `built_in_light` |
| Blush & Mauve | Warm rose surfaces | `built_in_blush_mauve` |
| Ocean Dusk | Cool gradient | `transparency = 0.22` |
| Amber Sunset | Warm gradient | `transparency = 0.22` |
| Cyber Neon | Saturated dark + neon accent | `KeyStyle.SQUARE` |
| RGB Gaming Animated | Animated hue cycle | `isRgbAnimated`, `KeyStyle.SQUARE`; animation suppressed in gaming mode when `gamingDisableAnimations` |

All seven are unit-tested for ≥4.5:1 key-label contrast (`ThemeConfigTest`).

### 3.3 Companion typography (Material 3 Expressive)

| Style | Size / line-height / weight | Usage |
|---|---|---|
| `displaySmall` | 32 / 38 / SemiBold, −0.2 tracking | Hero titles |
| `headlineSmall` | 24 / 30 / SemiBold | Screen headers |
| `titleLarge` | 20 / 26 / SemiBold | Section headers |
| `titleMedium` | 16 / 22 / SemiBold, +0.1 | Card titles, list rows |
| `titleSmall` | 14 / 20 / SemiBold | Sub-sections |
| `bodyLarge` | 16 / 24 / Normal | Primary copy |
| `bodyMedium` | 14 / 20 / Normal | Descriptions |
| `bodySmall` | 12 / 16 / Normal | Captions |
| `labelLarge` | 14 / 20 / SemiBold | Buttons |
| `labelMedium` | 12 / 16 / Medium, +0.3 | Pills, badges |
| `labelSmall` | 12 / 16 / Medium | Metadata — **12 sp is the hard legibility floor** |

**Shapes:** extraSmall 6, small 10, medium 16, large 22, extraLarge 28 dp.

**Color:** brand Blush Pink / Soft Mauve tonal scheme (dark: primary `0xFFE8A8C6`, background `0xFF161014`; light: primary `0xFF8E4168`, background `0xFFFDF4F7`). Dynamic color is **off by default** (`dynamicColor = false`) so screenshots and brand identity stay stable; it can be enabled on Android 12+.

### 3.4 Motion tokens (`MykeyboardMotion`)

| Token | Spring | Use |
|---|---|---|
| `spatialFast` | damping 0.78, Medium stiffness | Press feedback, chip pop |
| `spatialDefault` | 0.76, MediumLow | Layout/bounds changes, panel expand |
| `spatialSlow` | 0.80, Low | Large surface transitions |
| `spatialIntSize` | 0.78, MediumLow | `animateContentSize` |
| `effectFast` / `effectDefault` | NoBouncy, High/Medium | Color, alpha, tonal fades |

Rule: **spatial springs may overshoot; effect springs never do.**

---

## 4. Interaction Model

### 4.1 Touch (IME)

| Gesture | Behavior | Threshold/timing |
|---|---|---|
| Tap | Commit key | Press visual immediate; commit on up |
| Roll-over | Slide finger across keys; each key commits once | Multi-touch tracked per pointer |
| Long-press | Open alternates popup (or caps-lock on shift) | 150–700 ms (default 250 ms) |
| Drag over alternates | Highlight moves with finger; release commits | Hysteresis from popup center |
| Backspace hold | Accelerating repeat | 25–120 ms (default 55 ms) |
| Spacebar drag | Cursor left/right | 24 px slop, 32 px per step × sensitivity 0.5–2.0 |
| Swipe right on letter | Open number pad | ≥80 px (default 160 px), 1.9× horizontal dominance |
| Glide across letters | Decode word | ~53 px movement, path downsampled and scored |
| Emoji long-press | Variation popup (skin tone/gender/family) | Same 250 ms (default) |
| Hardware bounce | Duplicate `DOWN` within 8 ms ignored | — |

### 4.2 Companion app navigation

- 5 destinations: **Home** (setup wizard) · **Studio** (Appearance) · **Tools** (Productivity) · **AI** (Intelligence) · **Settings** (hub).
- Compact width → `NavigationBar`; medium+ → `NavigationRail`; expanded+ → two-pane (list + detail).
- Transitions: `AnimatedContent` fade only (no slide) so deep-links don't feel like a stack push.
- Deep-link extra `extra_start_tab` maps to a destination **and** a section (`toolbar` → Fonts & Bar; `privacy` → Privacy; `modes` → Profiles & Modes).

### 4.3 Panels (`ProductivityPanelHost`)

| Panel | Content rules |
|---|---|
| Emoji | 9 categories, virtualized grid, search across EN/HI/Hinglish, tone selector, recent/frequent rows, long-press variations |
| Kaomoji & symbols | Grouped chips (emoticons, arrows, math, currency, stars) |
| Clipboard | Search pill, pinned-first list, pin/delete affordances, "load more", clear-unpinned/clear-all with confirmation, retention summary |
| Snippets | Category-grouped cards, tap to insert, long-press to edit/delete |
| GIF | Grid of imported animated thumbnails; disabled with an explanation when the editor doesn't accept GIFs |
| AI assistant | Action row (Grammar / Sentence / Summarize / Translate), result card with Accept/Discard, source-text preview, model-state messaging |
| Modes | Form factor picker, gaming toggle, cursor gesture toggle, incognito toggle, number-pad toggle |
| Handwriting | Drawing pad with baseline/x-height guides, language toggle, Clear, candidate chips |

Every panel has a **48 dp bottom dock** with an active pill and vector icons; the dock is the only way to switch panels, so muscle memory is consistent.

### 4.4 Feedback

- **Haptics:** `hapticIntensity` 0.05–1.0 (default 0.6) scales amplitude (`intensity × 255`) or falls back to a 6–28 ms duration on devices without amplitude control. Distinct effect for functional keys (backspace) vs character keys.
- **Sound:** optional (`soundEnabled` default **false**), `soundVolume` 0–1 (default 0.5).
- **Gaming mode** can suppress sound, haptics, and animations independently.

---

## 5. Accessibility

| Requirement | Implementation |
|---|---|
| Contrast | ≥4.5:1 text, ≥3:1 icons/outlines; automatically computed `onAccent` and tonal ramp; unit-tested for all built-ins |
| Target size | Keys sized by weight to fill rows; functional keys occupy full-height end slots; companion touch targets ≥48 dp; bottom dock is 48 dp |
| Type scale | 12 sp minimum label size in Compose; IME text scales with `keySizeScale` and `keyPopupSizeScale` |
| RTL | `supportsRtl="true"`; layout weights are direction-agnostic; icons mirrored where meaningful |
| Screen readers | IME exposes key content descriptions through `KeyboardView`/`ExploreByTouchHelper`-style semantics; Compose screens use standard M3 semantics, headings, and switch roles |
| Motion sensitivity | RGB/gradient animation toggleable; gaming mode can disable all animation; no essential information is conveyed by animation alone |
| Color independence | Pinned clipboard rows, active toolbar tool, and password-field suppression state all have icons/labels in addition to color |

---

## 6. Content & Microcopy

| Context | Copy rule | Example |
|---|---|---|
| Setup wizard | Imperative + one action per step | "Enable Mykeyboard in system settings" → "Select Mykeyboard as your keyboard" |
| Empty states | Say what will appear, then the action | Handwriting pad prompt (localized EN/HI); empty clipboard "Copied text will appear here" |
| AI unavailable | Name the missing artifact and the fix | "Summarization needs a model. Open Model Manager →" |
| Privacy | Plain, non-alarming | "Suggestions are off in password fields." |
| Destructive | Explain scope + what survives | "Clear unpinned — pinned clips stay." |
| Clipboard limit | Explain both options | "Clipboard is full. Increase the limit or clear old clips." |
| Voice listening | State + language, stop is explicit | Pill: 🎤 "Listening..." · `HI` chip → red stop |
| Localization | All strings `en` + `hi`; `resourceConfigurations = [en, hi]` | Subtype labels: English / हिन्दी |

**Tone:** neutral, concise, second person, no exclamation marks, no marketing language inside the keyboard.

---

## 7. Screen Inventory (companion app)

| Screen | Purpose | Key components |
|---|---|---|
| `HomeScreen` | First-run + ongoing setup | `ImeSetupCard` with real enable/select status, step rows, keyboard preview, shortcuts to Studio/Tools |
| `AppearanceScreen` | Theme gallery + color studio | `ThemeGalleryCard` grid (7 built-ins + customs), `KeyboardColorStudioCard` (RGB/HSV sliders, key style, transparency), photo import, font import, toolbar customization (14 tools, sizes, gradient, opacity), sizing sliders (Keyboard Height → Bottom Padding → Feature Hub Height → **Number Pad Height**), **Second Bar Emoji Order** segmented toggle (`Recent | Most Used`, default Recent), Voice Input Bar styling, live `InteractiveKeyboardPreview` |
| `ProductivityManagersScreen` | Clipboard / snippets / shortcuts / contacts / GIFs | Tabs with search, pin/delete, retention controls, SAF import |
| `IntelligenceSettingsScreen` | 8 AI toggles + model manager | Feature switches with explanations, suggestion language mode, translation source/target, voice language list, model cards (runtime state, verified checksum, delete) |
| `SettingsHubScreen` | Languages, profiles/modes, haptics/timing, privacy, about | `SettingsCategoryListItem` list → detail content; ≥1 language enforced with inline explanation; profile create/switch/delete; clipboard retention; incognito; emoji history clear |

**Design-system components** (`DesignComponents.kt`): `ExpressiveSectionCard`, `SectionHeader`, `ExpressiveSwitchRow`, `ExpressiveSliderRow`, `ExpressiveChoiceCard`, `StatePlaceholderCard`, `StatusPillBadge`, `AdaptiveCenteredColumn`, `AdaptiveTwoPaneContent`, `PrimaryActionPill`, `InteractiveKeyboardPreview`. Icons come from bundled `AppIcons.kt` vectors (no `material-icons-extended`) to keep the settings APK lean.

---

## 8. Adaptive Layout Rules (`AdaptiveWindowMetrics`)

| Width tier | Range | Navigation | Margins | Max content |
|---|---|---|---|---|
| COMPACT | <600 dp | Bottom `NavigationBar` | 16 dp | 600 dp |
| MEDIUM | 600–839 dp | `NavigationRail` | 24 dp | 720 dp |
| EXPANDED | 840–1199 dp | Rail + two-pane | 28 dp | 1080 dp |
| LARGE | 1200–1599 dp | Rail + two-pane | 28 dp | 1240 dp |
| EXTRA_LARGE | ≥1600 dp | Rail + two-pane | 28 dp | 1360 dp |

Height tiers (COMPACT <480, MEDIUM 480–899, EXPANDED ≥900) collapse secondary copy and switch to denser rows; `AdaptiveCenteredColumn` keeps single-column forms readable on tablets instead of stretching them.

---

## 9. UX Guardrails (do / don't)

| Do | Don't |
|---|---|
| Keep the Fast Path visually instant — press the key on `ACTION_DOWN` | Wait for prediction before rendering a key |
| Show AI as a preview with Accept/Discard | Rewrite committed text automatically |
| Announce clipboard-limit instead of evicting | Silently delete the user's oldest clip |
| Keep the toolbar hub icon in the same place in both strips | Move controls between tool/suggestion states |
| Respect reduced-motion via gaming mode/animations toggle | Animate the RGB cycle unconditionally |
| Keep 12 sp as the smallest label | Shrink metadata below 12 sp to fit |
| Fall back to Midnight Dark when a theme is missing | Render with an undefined palette |
| Localize EN + HI everywhere | Ship English-only strings in Hindi flows |
