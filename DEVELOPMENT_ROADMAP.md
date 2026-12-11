# Mykeyboard — Development Roadmap

> **Current position:** `versionName = "1.0.0-rc1"`, `versionCode = 10`, 8 Gradle modules, ~29,600 lines of Kotlin, 68 JVM unit tests, PR-based history (PRs #1–#4) — i.e. the codebase is at **release-candidate for the first public build**, with device QA and hardening remaining.
> **Derived from:** the Gradle build files, module contents, tests, and CI workflow — not from any pre-existing roadmap markdown.

---

## 1. Where the Product Stands

| Area | Status in code |
|---|---|
| IME service & Canvas keyboard | **Complete** — dual-path service, 4 modes, 5 form factors, gestures |
| Languages (EN/HI/HINGLISH) | **Complete** — engines, composer, transliteration, registry |
| Prediction / spell / grammar | **Complete (offline, in-memory)** |
| Productivity panels | **Complete** — 9 panel modes, clipboard, snippets, shortcuts, contacts, GIFs, emoji, handwriting |
| Themes & profiles | **Complete** — 7 built-ins, photo/font import, RGB, profiles |
| Companion app | **Complete** — 5 destinations, adaptive M3 Expressive |
| Privacy | **Complete (v1 scope)** — field detection, incognito, retention, backup exclusion |
| On-device AI (summarize/translate/voice) | **Functional, model-dependent** — graceful `Unavailable` |
| Device QA, migration tests, UI tests | **Outstanding** |
| Distribution | **CI-ready** — signed release + APK tag publishing |

---

## 2. Phases

### Phase 0 — Foundation ✅ (done)

- [x] Multi-module Gradle project with version catalog and `FAIL_ON_PROJECT_REPOS`.
- [x] Pure-JVM `:core` + `:language` split for testability.
- [x] `KeyboardService` Fast Path / Intelligence Path split.
- [x] Room v1 (themes/profiles) + DataStore settings with `sanitize()`.
- [x] DI via composition root (`MykeyboardApplication`) + provider interfaces.
- [x] R8 full mode, ABI splits, manifest hardening, CI workflow.

### Phase 1 — Keyboard Core ✅ (done)

- [x] Canvas rendering (`KeyRenderer`, zero-alloc draw), 4 keyboard modes.
- [x] `TouchHandler`: roll-over, bounce dedup, long-press alternates, accelerating backspace.
- [x] Grapheme-safe deletion (ZWJ, flags, skin tones, keycaps).
- [x] Spacebar cursor gesture, swipe-right numbers, glide typing.
- [x] Haptics/sound with intensity + gaming suppression.
- [x] 5 form factors incl. floating drag/dock and split spacebar.
- [x] 12 stylish Unicode fonts with Devanagari pass-through.

### Phase 2 — Languages ✅ (done)

- [x] English/Hindi/Hinglish engines behind `LanguageEngine`.
- [x] Devanagari composer (matras, virama, nukta NFC, independent vowels).
- [x] Offline transliteration (lexicon + prefix + phonetic beam search).
- [x] Language detector (advisory only), registry-gated packs.
- [x] Handwriting recognizer (EN 29 + HI 21 templates) + drawing canvas.

### Phase 3 — Intelligence ✅ (done, model-optional)

- [x] Local prediction (personal bigram/trigram, buckets, glide decode).
- [x] SymSpell checker with proper-noun/URL preservation.
- [x] Grammar/sentence engines (suggestion-only).
- [x] LiteRT model manager (SHA-256, RAM guard, idle unload) + download worker.
- [x] ML Kit translation (explicit packs only) + voice engine + D→H converter.
- [x] `AiResult` degradation contract everywhere.

### Phase 4 — Productivity & Personalization ✅ (done)

- [x] Room v2 (clipboard/snippets/shortcuts/contacts/GIFs/emoji usage) + v3 (models).
- [x] Clipboard dedup, pinning, paging, retention, at-limit notice.
- [x] Emoji catalog (Unicode 16.0, 1,906 entries, trilingual search) + usage history.
- [x] 7 built-in themes + photo/font import + color studio + profiles.
- [x] Toolbar customization (14 tools, sizing, gradient, opacity).
- [x] Companion app: Home wizard, Studio, Tools, AI, Settings hub.

### Phase 5 — Release Candidate ✅ (current)

- [x] Privacy gates (password, `NO_PERSONALIZED_LEARNING`, incognito, locked device).
- [x] Backup/data-extraction exclusion, network security config, FileProvider scoping.
- [x] ProGuard keep/strip rules; signed ABI-split release; CI verify + publish.
- [x] 68 unit tests across 18 suites.

### Phase 5.5 — Post-RC UX & reliability refinements ✅

- [x] Shared **Key Popup Size** for number-bar, second-bar, emoji/kaomoji, and press popups (`showSimplePreview`).
- [x] Second bar hidden while the number pad is active; voice Listening bar restyled (teal pill, language chip, red stop) with color/gradient/text-size settings.
- [x] **Second Bar Emoji Order** segmented toggle `Recent | Most Used` (default Recent).
- [x] **Number Pad Height** slider (numpad-only, below Feature Hub Height).
- [x] Faster long-press popups (default 250 ms, floor 150 ms).
- [x] Personal frequent-word next-word stage + exact-match completion promotion (never ahead of learned words).
- [x] Offline-first 4-stage voice fallback chain (selected locale → `en-US`) with actionable error copy.
- [x] Numeric/phone field detection via official `InputType.TYPE_MASK_CLASS`; clipboard limit notice re-shown on keyboard reopen.
- [x] Removed: Default Emoji Skin Tone picker, Feature Hub Bottom Padding option, swipe-right toggle (feature kept).

---

## 3. Next: 1.0.0 GA (blocking work)

| # | Item | Why it blocks GA | Definition of done |
|---|---|---|---|
| 1 | **Device QA matrix** (API 26/28/31/33/35) | No instrumented tests exist; IME behavior is OS-version sensitive | `TESTING_STRATEGY.md` §6 executed and recorded per device |
| 2 | **Room migration tests** (1→2→3) | Silent data loss risk on upgrade from pre-release installs | Migration test in `:data` + green `./gradlew test` |
| 3 | **Release-build performance profile** | R8 full mode changes behavior; untested on device | Frame stats + cold start + memory numbers recorded; no jank on keypress |
| 4 | **Lint gate in CI** | Lint currently not part of the pipeline | `:app:lintRelease` with `abortOnError` + baseline for accepted warnings |
| 5 | **Clipboard/ThemeAsset tests** | Security-relevant paths untested | Fake-resolver tests for sensitive clip, traversal, oversize font/image |
| 6 | **Accessibility pass** | TalkBack + RTL + large font unverified | Audit notes + fixes; contrast tests stay green |
| 7 | **Play Store listing assets** | Distribution readiness | Icon (adaptive + monochrome already present), screenshots, privacy policy text |

---

## 4. Post-1.0 Backlog (prioritized)

### 4.1 High value, low risk

1. **Emoji skin-tone persistence per category** — already have `defaultEmojiSkinTone`; extend to per-category memory.
2. **Clipboard image support** — schema already stores `contentType`; add thumbnail + paste path.
3. **Snippet variables** (`{date}`, `{time}`, `{clipboard}`) — `DateFormatPreset` infrastructure exists.
4. **Search across all panels** — inline search pill exists; unify query state.
5. **Per-app layout memory** — `EditorSnapshot.packageName` is already captured; add a package→form-factor map.
6. **Typing statistics (local only)** — WPM/accuracy from committed words, never uploaded.

### 4.2 Medium effort

7. **Additional language packs** (Marathi, Bengali, Tamil, Telugu, Gujarati, Punjabi) — requires layout + composer + tests per `LanguageId` doc rule.
8. **Better handwriting recognition** — replace/extend templates with an on-device model behind `AiResult`.
9. **Cloud-free backup/export** — encrypted local export of snippets/themes/profiles (respecting `allowBackup=false`).
10. **Predictive emoji** — keyword → emoji ranking using the existing inverted index.
11. **Themes marketplace format** — a signed `.myktheme` bundle validated by `ThemeAssetStorage`.
12. **Cursor/selection handles** — extend `CursorController` with vertical movement and selection.

### 4.3 Larger bets

13. **On-device LLM drafting** (rewrite/tone) via LiteRT behind `allowHeavyAi` + explicit model install.
14. **Multi-word glide + language auto-mixing** — Hinglish-first decoding across English/Hindi vocab.
15. **Wear OS / tablet dock profile** — reuse adaptive metrics.
16. **Per-profile automation** (time/place triggers) — would require optional permissions; privacy review first.

---

## 5. Engineering Workstreams (continuous)

| Workstream | Ongoing tasks |
|---|---|
| Performance | Keep Fast Path allocation-free; add latency assertions for any new hot path; profile release builds each release |
| Testing | Migration tests, DataStore round-trip, Compose UI tests, screenshot/contrast goldens, `ClipboardMonitor`/`ModelDownloadWorker` tests |
| Security | Dependency review per release, ProGuard rule audit, SHA-256 mandatory for all model sources, no new permissions without justification |
| Data | Every schema change = new version + migration + exported JSON + test; retention policy review |
| Docs | Keep the 12 root documents in sync with code (this doc set replaces prior markdown) |
| Release | `versionCode` increment, `versionName` bump, CI green, manual matrix, APK tag publish, changelog entry |

---

## 6. Versioning & Release Process

1. **Bump** `versionCode` (monotonic int) and `versionName` (semver) in `app/build.gradle.kts`.
2. **Update** `CHANGELOG.md` under a new version heading.
3. **Verify** locally: `./gradlew test assembleRelease` (+ lint once enabled).
4. **Run** the manual device matrix rows affected by the change.
5. **Trigger** the `Build & Test APK` workflow (`workflow_dispatch`).
6. **Confirm** CI artifacts: unit tests pass, `apksigner verify` OK, no `debuggable`/`testOnly`, APKs published to the `apk-build` tag.
7. **Distribute** the per-ABI APKs (no universal APK exists by design).

**Signing:** production builds must use a persistent keystore supplied via `keystore.properties` or `MYKEYBOARD_KEYSTORE_*` env vars. CI's ephemeral keystore is for test artifacts only — Play Protect/Play Store uploads require a stable certificate.

---

## 7. Risks & Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| No instrumented/IME tests | Regressions reach users | Add the manual matrix as a release gate; introduce Compose + `InputMethodService` tests |
| Migration bug on upgrade | Data loss | Migration tests + no destructive fallback |
| On-device quality variance (haptics amplitude, GIF decoding API 26–27) | Inconsistent UX | Feature fallbacks already implemented; verify on oldest API |
| Model downloads failing/partial | AI features unavailable | Resumable `WorkManager` + SHA-256 verify + clear `Unavailable` messaging |
| Handwriting accuracy | User frustration | Candidates only, never auto-commit; roadmap item 8 |
| Battery from RGB animation | Drain complaints | Disableable; off in gaming mode; stops when detached |
| Store policy changes | Distribution risk | Minimal permissions, no telemetry, privacy policy aligned to code |
