# Mykeyboard — Testing Strategy

> **Current suite:** **68 unit tests in 18 suites**, all **JVM-only** (`testImplementation`, JUnit 4.13.2), zero instrumented tests.
> **Derived from:** the Gradle test dependencies, `*/src/test/kotlin/**/*Test.kt`, the pure-JVM module split, and the CI workflow. Existing `*.md` files were ignored.

---

## 1. Testing Philosophy

1. **Push logic out of Android.** `:core` and `:language` are `kotlin-jvm` modules with no Android classes, so the hardest logic (state machine, Unicode, transliteration, handwriting, fonts) is tested in milliseconds without Robolectric/emulators.
2. **Test the Fast Path deterministically.** The IME's performance-critical algorithms (layout, grapheme deletion, prediction, spell) are pure functions with explicit latency assertions.
3. **Interfaces everywhere = fakes everywhere.** `InputController`, `DispatcherProvider`, `SettingsRepository`, and all repositories have `InMemory*` implementations used directly as test doubles.
4. **Failures are data.** `AiResult.Unavailable`, `Result.failure`, and locked-device behavior are asserted, not thrown-and-ignored.
5. **No flaky timing.** Latency assertions are generous budgets ("completes 500 iterations within budget"), not exact nanosecond thresholds.

---

## 2. Test Infrastructure

| Item | Configuration |
|---|---|
| Framework | JUnit 4.13.2 (`testImplementation`) |
| Test source sets | `core/src/test`, `language/src/test`, `data/src/test`, `ime/src/test`, `intelligence/src/test`, `privacy/src/test` |
| Android modules | Android libraries compile tests against `android.jar` stubs; tests are run on the **JVM** (`./gradlew test`) — Android-framework code paths are kept behind thin adapters |
| Assets | `:data` adds `src/main/assets` to test resources, so `UnicodeEmojiJsonParser`/`EmojiCatalog` are tested against the real 482 KB catalog |
| Fake dispatchers | `DispatcherProvider` injected; tests use immediate/unconfined dispatchers to keep `suspend` code deterministic |
| Fakes | `InMemorySettingsRepository`, `InMemoryThemeRepository`, `InMemoryClipboardRepository`, `InMemorySnippetRepository`, `InMemoryShortcutRepository`, `InMemoryQuickContactRepository`, `InMemoryEmojiUsageRepository`, no-op GIF repo (`ImeDependencies.fallback`) |
| CI | `.github/workflows/build-apk.yml` runs `./gradlew test` before assembling APKs |

Run locally:

```bash
./gradlew test                                   # all modules
./gradlew :core:test                             # pure-JVM domain tests
./gradlew :language:test                         # Unicode/transliteration/handwriting
./gradlew :data:test :intelligence:test :ime:test :privacy:test
./gradlew test --tests "com.mykeyboard.core.state.*"   # single package
```

Reports: `<module>/build/reports/tests/test/index.html`.

---

## 3. Current Coverage (18 suites / 68 tests)

### 3.1 `:core` — 12 tests

| Suite | Tests | What is locked down |
|---|---|---|
| `ThemeConfigTest` (3) | `builtInThemes contains dark, light, gradient, neon, and rgb themes` · `builtInThemes meet WCAG AA 4_5 contrast ratio for key labels and accents` · `toTokens scales key alpha by transparency and respects keyStyle` | Theme catalog completeness, WCAG AA ≥4.5:1, transparency→alpha math (floor 28/255), rounded/square radius |
| `KeyboardStateMachineTest` (7) | session start (password/incognito/editor action) · single shift tap + reset after letters · double tap caps lock persistence · long-press shift caps · non-letter commit preserves shift · symbols ↔ alpha toggling · advanced mode transitions (form factor, gaming, cursor reset on finish) | Entire Fast-Path state contract |
| `UnicodeFontStylerTest` (2) | Latin letters across all stylish fonts · Devanagari preserved unmodified | Stylish font mapping + non-Latin pass-through |

### 3.2 `:language` — 12 tests

| Suite | Tests | Focus |
|---|---|---|
| `DevanagariUnicodeComposerTest` (5) | matra after consonant · orphan matra → independent vowel · virama conjunct grapheme splitting · nukta NFC normalization · last-code-point decomposition | Unicode correctness |
| `EnglishBasicEngineTest` (1) | direct character commit | No composing buffer |
| `OfflineTransliterationAndHinglishTest` (4) | `namaste` + lexicon words · OOV phonetic beam search · Hinglish composing buffer + `autoConvertOnSpace` · advisory language detector | Transliteration scoring & engine contract |
| `HandwritingRecognizerTest` (2) | closed-loop English `o` vs narrow `l/1` · non-empty Hindi candidates for Devanagari strokes | Template scoring & per-language candidates |

### 3.3 `:data` — 17 tests

| Suite | Tests | Focus |
|---|---|---|
| `SettingsRepositoryTest` (6) | default baseline · 50 % min height/gap/popup sanitization · advanced-mode bounds + persistence · toolbar/font/key-size sanitization · empty `enabledLanguages`/invalid active language · in-memory update propagation | `sanitize()` is the invariant shield for all UI input |
| `ThemeRepositoryTest` (2) | fallback to dark when id missing · save + delete custom while protecting built-ins | Theme lifecycle |
| `ProductivityRepositoriesTest` (3) | clipboard dedup/paging/prune (unpinned only) · shortcut single-word validation + case-insensitive match · snippet/contact behavior | Productivity repos |
| `UnicodeEmojiSystemTest` (4) | full multi-category catalog loads with sequences · offline multi-language search (EN/HI/Hinglish) · skin-tone compatibility + mixed variations · recent/frequent separation + dedup | Emoji pipeline incl. real asset |
| `ModelRepositoryTest` (1) | bundled lexicons (EN/HI/Hinglish) marked installed | Model seeding |
| `DataRetentionManagerTest` (1) | prune, clear-unpinned preserving pins, wipe all | Retention |

### 3.4 `:intelligence` — 14 tests

| Suite | Tests | Focus |
|---|---|---|
| `LocalIntelligenceTest` (10) | short/long completions + spell offline (incl. exact-match promotion ahead of lexicon, never ahead of learned words) · EN includes Hinglish while Hindi stays Devanagari · next-word bigrams · trigram context + learning + punctuation trimming · glide decode · **fast-path latency budget** · D→H voice converter preserving English | Prediction/spell/glide correctness + budget |
| `OfflineGrammarAndSentenceEngineTest` (4) | subject-verb mismatches · pronouns/contractions/duplicates/a-vs-an · sentence polish (punctuation/shorthand) · respects disabled toggle, privacy restriction, empty text | Grammar rules + gating |

### 3.5 `:ime` — 9 tests

| Suite | Tests | Focus |
|---|---|---|
| `GraphemeClusterHelperTest` (2) | single codepoint/surrogate/skin tone/keycap/flag/ZWJ deletion · sequential multi-cluster deletion | Emoji-safe backspace |
| `KeyboardLayoutManagerTest` (7) | alpha 4 rows + digit hints · Hindi matras/consonants/virama/switch · symbols P1 vs P2 · number pad + ABC · lowercase/uppercase alternates · split spacebar + center gap · **500-iteration latency budget** | Layout correctness & performance |

### 3.6 `:privacy` — 4 tests

| Suite | Tests | Focus |
|---|---|---|
| `SensitiveFieldDetectorTest` (4) | all password input variations · privacy controller blocks suggestions/clipboard in password fields · incognito disables learning/clipboard/heavy AI but keeps suggestions · incognito survives editor transitions and forces offline mode | The privacy contract |

---

## 4. Gaps & Planned Additions

| Gap | Why it matters | Proposed test |
|---|---|---|
| No Room **migration** test (1→2→3) | Data loss risk on upgrade | `MigrationTestHelper` or plain SQLite assertions creating v1 schema, running `MIGRATION_1_2`, `MIGRATION_2_3`, validating identity hash + row preservation |
| No `DataStoreSettingsRepository` persistence round-trip | Only `InMemory` update path is tested | Robolectric/temporary-file DataStore test asserting hydrate → update → re-hydrate equality |
| No `ThemeAssetStorage` validation tests | Security-relevant (path containment, font header, image cap) | Fake `ContentResolver`/temp-dir tests for traversal attempts, >8 MB fonts, non-font files, oversized images |
| No `ModelDownloadWorker`/`LiteRtModelManager` tests | SHA-256 verification + resume logic | `TestListenableWorkerBuilder` with a local test server or fake stream; hash mismatch must reject |
| No `ClipboardMonitor` tests | Sensitive-clip gating | Fake `ClipboardManager` + `PrivacyController` state matrix |
| No Compose UI tests | Settings flows unverified on-device | `createAndroidComposeRule` for Home setup, theme apply, profile switch, clipboard manager |
| No IME end-to-end test | Real `InputConnection` behavior | Instrumented `InputMethodService` test + manual matrix (see §6) |
| No screenshot/contrast snapshots | Visual regressions | Paparazzi or golden images for the 7 themes |

---

## 5. Test Conventions

```kotlin
class FeatureTest {
    @Test
    fun `behavior under test is described in plain language`() {
        // Arrange — build the smallest possible subject
        // Act
        // Assert — one logical assertion per test where practical
    }
}
```

- **Naming:** backticked sentences describing behavior and constraints (already the project style: `` `builtInThemes meet WCAG AA 4_5 contrast ratio for key labels and accents` ``).
- **No Android imports** in `:core`/`:language` tests; if a test needs `InputType`, it belongs in `:privacy`.
- **No sleeps.** Coroutine tests use `runTest` with injected test dispatchers.
- **Latency tests** assert a coarse budget with a loop count high enough to catch O(n²) regressions (500 layout iterations).
- **Fixtures:** use real production data (emoji JSON, lexicons, built-in themes) instead of toy stubs where the data *is* the behavior.

---

## 6. Manual / Device Test Matrix (required before release)

| Area | Steps | Expected |
|---|---|---|
| IME registration | Install → Settings → Home wizard → enable → select | `ImeSetupCard` shows both steps complete; keyboard appears in all apps |
| Typing correctness | Type in WhatsApp/Chrome/Notes/Gmail | No lag; commit exact characters; enter label matches the app's action |
| Shift/caps | Tap, double-tap, long-press shift | Shift once → caps lock → off; caps persists across app switches until toggled |
| Emoji backspace | Type 👨‍👩‍👧‍👦, 🇮🇳, 1️⃣, 👍🏽 then backspace | Whole cluster removed at once, never a broken surrogate |
| Languages | Cycle EN → HI → HINGLISH via 🌐/space | Layout and composing change; Devanagari commits correct conjuncts |
| Hinglish | Type "namaste" → space | Transliteration chips; `autoConvertOnSpace` behavior verified both settings |
| Long-press | Long-press `e`, `a`, shift | Alternates popup with drag-select; caps lock on shift |
| Cursor gesture | Drag on spacebar | Cursor moves smoothly; no accidental space commit |
| Swipe numbers | Swipe right from a letter | Number pad opens |
| Glide | Swipe across letters | A plausible word is offered (not auto-committed) |
| Clipboard | Copy text in another app, open clipboard panel | Entry appears; duplicate copy refreshes instead of duplicating; pin survives clear-unpinned; limit shows the notice instead of evicting |
| Password field | Focus a password input | No suggestions, no history, no AI, no clipboard writes |
| Incognito | Enable incognito → type → copy | Typing works; nothing learned/captured |
| Theme | Apply each built-in + a photo theme + a custom font | Immediate apply; legible contrast; photo theme downscaled; font validated |
| Form factors | Switch all 5 | One-hand gutter buttons work; floating drags and docks; split gap dead zone |
| GIF | Import + send in a supporting app | Animated send via content URI; disabled with explanation elsewhere |
| Handwriting | Draw letters EN + HI | Candidates ranked; commit inserts chosen text |
| AI unavailable | No models installed → AI tab | `Unavailable` messages with Model Manager CTA; no crash |
| Model install | Import a `.tflite` (and a corrupt one) | Valid model verifies + loads; corrupt rejected with error |
| Voice | Tap mic first time | Runtime permission proxy → recognition → converted text (Hinglish preserved English) |
| Voice fallback | Non-English locale without offline pack; then airplane mode | Session falls back to en-US stages instead of erroring; clear message only when every stage fails |
| Second-bar emoji order | Toggle Recent ↔ Most Used | Page 1 swaps recent vs most-used set; default is Recent; persists across restart |
| Number Pad Height | Move the slider (50–145 %) | Only the number pad resizes; alpha keyboard height unchanged; layout re-measures on mode switch |
| Direct Boot | Reboot, type before first unlock | Keyboard appears and types; incognito forced; no clipboard capture |
| Accessibility | TalkBack + large font + RTL | Keys announced; 12 sp floor respected; mirrored layout sensible |
| API matrix | API 26, 28, 31, 33, 35 | API 26–27 GIF fallback; API 31+ amplitude haptics; API 33 sensitive-clip skipping |

---

## 7. CI Integration

`.github/workflows/build-apk.yml` (manual `workflow_dispatch`):

1. Checkout, JDK 17 (Temurin), Gradle cache.
2. `./gradlew test` — **all 68 tests must pass**; a failure aborts the build before APK assembly.
3. Generate ephemeral release keystore; sign release via `MYKEYBOARD_KEYSTORE_*` env vars.
4. `./gradlew assembleDebug assembleRelease`.
5. `apksigner verify` both APKs; assert release manifest is not `debuggable`/`testOnly`.
6. Publish APKs to the movable `apk-build` tag.

**Recommended additions:** `:app:lintDebug` with `abortOnError`, migration tests in the gate, and a `./gradlew check` step covering all modules.

---

## 8. Definition of Done (for any change)

- [ ] Behavior change has a failing-then-passing JVM test in the owning module.
- [ ] Hot-path change has a latency assertion (layout/prediction/glide/grapheme).
- [ ] Schema change ships a migration + migration test + updated exported JSON.
- [ ] Privacy-relevant change extends the `SensitiveFieldDetectorTest` / policy matrix.
- [ ] `./gradlew test` green; manual matrix rows affected by the change re-run on a device.
- [ ] New dependency justified against the "no telemetry/no analytics" rule.
