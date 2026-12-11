# Mykeyboard — Known Limitations

> Honest inventory of what the current `1.0.0-rc1` (`versionCode 10`) build **does not** do, does only partially, or does with constraints.
> Every item is grounded in the code in this repository (absence of tests, caps/clamps, template sizes, API-guarded fallbacks, explicit `Unavailable` states). Existing `*.md` files were ignored.

---

## 1. Verification & Quality Gaps

| # | Limitation | Evidence | Impact | Mitigation / plan |
|---|---|---|---|---|
| 1.1 | **No instrumented (on-device) tests** | No `src/androidTest` directory in any module; only `testImplementation` JUnit 4 | IME/service/`InputConnection`/SAF behavior is verified only manually | Execute the device matrix in `TESTING_STRATEGY.md` §6 per release; add `InputMethodService` + Compose tests |
| 1.2 | **No Room migration tests** | `MIGRATION_1_2`/`MIGRATION_2_3` exist, schemas exported, but no `MigrationTestHelper` test | Silent data-loss risk if a future migration is wrong | Add migration tests before GA |
| 1.3 | **No DataStore persistence test** | Only `InMemorySettingsRepository` update paths are covered | Hydration/round-trip regressions could escape | Add DataStore round-trip test |
| 1.4 | **No UI/Compose or screenshot tests** | No Paparazzi/Roborazzi/Compose test deps | Visual/contrast regressions only caught by `ThemeConfigTest` math | Add goldens for 7 themes |
| 1.5 | **No lint gate in CI** | Workflow runs `test` + `assemble` only | Lint issues are not blocking | Add `lintRelease` with `abortOnError` |
| 1.6 | **Early history is squashed** | Pre-PR history derives from a single merge commit; later work lands as PRs (#1–#4) with CI-built APKs | Provenance of the earliest changes is unavailable; changelog is reconstructed from code + PR summaries | Rely on exported schemas, PRs, and this doc set going forward |

---

## 2. Language & Text Engine Limits

| # | Limitation | Evidence | Impact |
|---|---|---|---|
| 2.1 | **Only 3 languages** (English, Hindi, Hinglish) | `LanguageId` has exactly 3 entries; `LanguagePackRegistry` returns 3 | No Marathi/Bengali/Tamil/Telugu/Gujarati/Punjabi yet — each needs a layout + composer + tests |
| 2.2 | **Vocabulary is finite and bundled** | `PredictionLexicons.kt` (786 lines) is a static ranked vocabulary; no dictionary download | Rare/technical words are not predicted; they rely on SymSpell deletes and phonetic beam search |
| 2.3 | **Adaptive learning is in-memory only** | `LocalPredictionEngine` learned maps are `ConcurrentHashMap`s, never persisted | Learned words/bigrams are lost on process death |
| 2.4 | **Hindi suggestions are Devanagari-only** | `LocalPredictionEngine` uses a Devanagari-only bucket for `HINDI` | No romanized Hindi hints while the Hindi layout is active (by design, but a limitation for new users) |
| 2.5 | **Transliteration is single-word** | `TransliterationEngine.transliterate(romanWord, …)` operates on one token | No phrase-level or context-aware Hinglish→Devanagari conversion |
| 2.6 | **Language detector is advisory** | `LanguageDetector` "never forces layout switches" | Users must switch languages manually (spacebar/🌐) |
| 2.7 | **Handwriting is template-based** | `HandwritingRecognizer`: 29 English + 21 Hindi hand-authored templates | Cursive, connected script, unusual handwriting, and non-template characters (e.g. many conjuncts, digits) are unrecognized; candidates are ranked, never auto-committed |
| 2.8 | **Handwriting has no personal adaptation** | No training/persistence of user strokes | Accuracy stays flat for a given user |
| 2.9 | **Stylish fonts are Latin-only** | `UnicodeFontStyler` maps ASCII; Devanagari passes through | No stylish Devanagari (Unicode has no such block) |

---

## 3. AI & Voice Limitations

| # | Limitation | Evidence | Impact |
|---|---|---|---|
| 3.1 | **Summarization requires a user-installed model** | `LiteRtSummarizationEngine` → `Unavailable(MODEL_NOT_INSTALLED)` without a verified model; there is no bundled model | Out-of-the-box summarization is unavailable |
| 3.2 | **Extractive fallback quality** | `extractiveKeywordSummary` is sentence-scoring, not generative | Summaries are selections, not rewrites |
| 3.3 | **Translation requires ML Kit packs** | `MlKitTranslationEngine` never downloads silently; `isPairDownloaded` gate | Translation is unavailable until the user downloads each pair |
| 3.4 | **Half of ML Kit languages are not downloaded by default** | Pack-per-language design | First use of a new language needs a download step |
| 3.5 | **Voice may be online** | `AndroidVoiceRecognitionEngine` uses the device's configured recognizer via `RecognizerIntent` | Privacy depends on the system recognizer; the app cannot guarantee offline recognition |
| 3.6 | **Voice depends on Google/OS speech service availability** | `isOfflineVoiceAvailable()` reports device capability; sessions fall back through on-device/system × (selected locale → `en-US`) stages, and only total stage failure yields `Unavailable` | No voice typing on devices with no recognizer at all; locales without packs/system service degrade to `en-US` recognition |
| 3.7 | **Grammar/sentence engines are rule-based** | `OfflineGrammarAndSentenceEngine` uses deterministic rules | No semantic/contextual rewriting; rule coverage is finite (subject-verb, pronouns, contractions, duplicates, `a`/`an`, punctuation) |
| 3.8 | **No generative drafting** | No LLM feature in code | No rewrite/tone/summarize-from-prompt capabilities |
| 3.9 | **Model RAM ceiling** | `hasSufficientMemory` refuses load below 256 MB available or in low-memory state | Large models cannot load on constrained devices (`INCOMPATIBLE_LOW_RAM`) |
| 3.10 | **90 s idle unload adds cold-load latency** | `LiteRtModelManager` idle timer | The first AI action after a pause pays interpreter load time |
| 3.11 | **HTTPS downloads need a 64-char SHA-256** | `scheduleHttpsDownload` requires it | No convenience "install by URL" without a checksum (intentional) |
| 3.12 | **No model update channel** | Models are imported/downloaded per id; no remote catalog | Users manage models manually |

---

## 4. Storage & Data Limits

| # | Limitation | Evidence | Impact |
|---|---|---|---|
| 4.1 | **Database is not encrypted at rest** | Plain Room/SQLite in app-private storage; no SQLCipher dependency | Protection relies on OS file-based encryption and app sandboxing; rooted/backup-extracted devices could read it |
| 4.2 | **Clipboard is text-only** | `ClipboardRepository` stores `content` + `contentType`; no image/URI pipeline | Images/rich clips are not stored |
| 4.3 | **Clipboard entry cap** | `maxEntryBytes` 8 KB–256 KB; content truncated beyond that | Very large copied documents are truncated |
| 4.4 | **Clipboard retention scope** | Only **unpinned** entries are pruned | Pinned entries accumulate indefinitely until manually deleted |
| 4.5 | **No cross-device sync** | `allowBackup=false`; no cloud | Switching devices loses clipboard/snippets/themes unless manually recreated |
| 4.6 | **No backup/export** | Backup excluded for database/sharedpref/file | Users cannot export settings/profiles before uninstall |
| 4.7 | **Emoji history is capped** | `observeRecent(24)` / `observeFrequent(24)` | History is short by design |
| 4.8 | **GIFs are local-only** | `LocalGifRepository` imports from SAF into `files/gifs/` | No GIF search/marketplace; storage grows with imports (no auto-cleanup) |
| 4.9 | **No theme/profile import-export** | No serialization entry point beyond the DB | Sharing themes requires manual recreation |
| 4.10 | **DB grows with snippets/contacts/GIFs without a global cap** | No retention policy for those tables | Power users can grow storage unbounded (only clipboard is capped) |

---

## 5. UI / UX Limitations

| # | Limitation | Evidence | Impact |
|---|---|---|---|
| 5.1 | **Two locales only** | `resourceConfigurations += listOf("en", "hi")`; `strings.xml` has EN/HI | Other locales fall back to English |
| 5.2 | **Keyboard surface is not Compose** | Custom `View` + `Canvas` | No Compose semantics/animations/tooling in the IME; theme/styling work is manual |
| 5.3 | **No keyboard resize handle** | Height is a settings slider (`keyboardHeightScale`) | Users cannot drag-resize on the fly |
| 5.4 | **Floating keyboard has no remembered position/size** | Drag moves it; no persisted geometry | Position resets per session |
| 5.5 | **One-handed offset is a width fraction only** | `oneHandedWidthFraction` 0.72–0.90 | No vertical/edge-offset tuning |
| 5.6 | **No haptic waveform customization** | `FeedbackController` uses amplitude/duration scaling | Only intensity/volume are adjustable |
| 5.7 | **No clipboard preview thumbnails / rich previews** | Text rows only | Long clips are hard to distinguish |
| 5.8 | **Emoji grid is not fully searchable by category browsing filters and has no recent-search history** | Search exists; no saved queries | Repeated searches must be retyped |
| 5.9 | **No dynamic color in the companion app by default** | `dynamicColor = false` default | Brand palette is fixed; users can't opt in from UI (code-level flag only) |
| 5.10 | **No tablet/foldable-specific keyboard layout beyond form factors** | Same key grid scaled | Very wide screens get stretched keys rather than a redesigned grid |
| 5.11 | **Toolbar has a fixed 14-tool catalog** | `ToolbarTool` enum | No plugin/custom tools |
| 5.12 | **No split-keyboard for landscape phones specifically** | Split exists but isn't auto-applied by orientation (only `onConfigurationChanged` re-layout) | Users must pick the form factor manually |

---

## 6. Platform / API Constraints

| # | Limitation | Evidence |
|---|---|---|
| 6.1 | **`minSdk 26`** — no Android 5–7 support | `minSdk = 26` |
| 6.2 | **GIF animation differs by API** | API 28+ `ImageDecoder`/`AnimatedImageDrawable`; API 26–27 `Movie` fallback (limited decoding) |
| 6.3 | **Haptics vary by device** | `hasAmplitudeControl()` check; duration fallback on older/limited devices |
| 6.4 | **Sensitive-clip detection is API 33+** | `EXTRA_IS_SENSITIVE` read under `Build.VERSION_CODES.TIRAMISU` | On older APIs, flagged clips are treated as normal text |
| 6.5 | **No universal APK** | `isUniversalApk = false`; only `arm64-v8a`, `armeabi-v7a`, `x86_64` | `x86` (32-bit) devices and other ABIs are unsupported |
| 6.6 | **`RECORD_AUDIO` is a runtime permission** | Denial disables voice typing until granted | Voice is opt-in |
| 6.7 | **Direct Boot serves defaults before unlock** | Repositories gate on `isUserUnlocked` | Settings/clipboard changes before unlock are not persisted; incognito forced |
| 6.8 | **Fullscreen/extract mode disabled for floating** | `onEvaluateFullscreenMode` returns false for `FLOATING` | Landscape floating doesn't use extract UI |
| 6.9 | **No `FLAG_SECURE` on settings/AI screens** | Not set in manifest/activities | Screenshots/recent-app previews can capture AI input text |
| 6.10 | **No accessibility service / gestures** | Not declared | Requires an external accessibility tool for advanced automation |
| 6.11 | **Only `com.mykeyboard.app.fileprovider` is exposed to other apps** | `file_paths.xml` | Cannot share themes/models via content URIs |
| 6.12 | **Clipboard capture requires the IME to be active and unlocked** | `ClipboardMonitor` listener lifecycle + `isUserUnlocked()` | Background copies aren't captured |

---

## 7. Build / Release Constraints

| # | Limitation | Evidence |
|---|---|---|
| 7.1 | **CI uses an ephemeral keystore** | Workflow generates a random RSA key per run | CI APKs are not upgrade-compatible with production installs and cannot be uploaded to Play as-is |
| 7.2 | **Release builds are unsigned if no keystore is configured** | `signingConfigs.findByName("release")?.let { … }` | Local `assembleRelease` may produce an unsigned APK |
| 7.3 | **Release minification requires keep-rule maintenance** | Reflection-based `CoroutineWorker` and SDK classes need rules | New reflective code risks R8 breakage only caught on a release build |
| 7.4 | **CI workflow is manual-only** | `on: workflow_dispatch` | No automatic build/test on push or PR |
| 7.5 | **APK delivery is via a movable tag on an orphan branch** | `git tag -f apk-build` + force push | Not a Play Store/App Bundle pipeline; no `.aab` output |
| 7.6 | **No baseline profiles / startup profile** | Not configured | Cold-start optimization is manual |
| 7.7 | **No dependency vulnerability scanning** | Not in workflow | Supply-chain review is manual |
| 7.8 | **Build requires JDK 17** | `sourceCompatibility 17`, CI Temurin 17 | Older JDKs fail |

---

## 8. Explicit Non-Goals (intentional, not defects)

- No cloud inference, accounts, analytics, ads, or crash-report upload.
- No Accessibility Service, contacts/SMS/location access, or `QUERY_ALL_PACKAGES`.
- No silent model/translation downloads — every network fetch is user-initiated.
- No automatic rewriting of committed text by grammar/AI.
- No forced layout switching by the language detector.
- No settings/clipboard sync off-device (backup is deliberately disabled).
- No universal APK; per-ABI artifacts only.

---

## 9. Prioritized Remediation List

| Priority | Item | Reference |
|---|---|---|
| P0 | Device QA matrix execution (API 26/28/31/33/35) | §1.1 |
| P0 | Room migration tests + CI lint gate | §1.2, §1.5 |
| P1 | Persistent adaptive learning (opt-in, privacy-gated) | §2.3 |
| P1 | DataStore round-trip + `ThemeAssetStorage` security tests | §1.3, §1.2 |
| P1 | `FLAG_SECURE` review for AI/settings surfaces | §6.9 |
| P1 | Play-ready signing (persistent keystore) + `.aab` pipeline | §7.1, §7.5 |
| P2 | Encrypted-at-rest option for the database | §4.1 |
| P2 | Clipboard images + snippet variables + export/import | §4.2, §4.6, §4.9 |
| P2 | Additional language packs (each with composer + tests) | §2.1 |
| P3 | Model-based handwriting recognition | §2.7 |
| P3 | Generative on-device drafting behind `allowHeavyAi` | §3.8 |
