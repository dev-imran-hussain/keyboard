# Mykeyboard — Security & Privacy

> **Position:** an offline-first IME with no account, no backend, no telemetry, and no cloud inference. Privacy controls are enforced at **four** layers: manifest/permissions, runtime editor policy, storage/retention, and build-time hardening.
> **Derived from:** `app/src/main/AndroidManifest.xml`, `res/xml/{backup_rules,data_extraction_rules,network_security_config,file_paths}.xml`, `proguard-rules.pro`, `:privacy` module, `ClipboardMonitor`, `ThemeAssetStorage`, `LiteRtModelManager`, `ModelDownloadWorker`, `SettingsRepository`. Existing `*.md` files were **ignored**.

---

## 1. Threat Model

| # | Threat | Asset at risk | Mitigation in code |
|---|---|---|---|
| T1 | Keystroke capture / keylogging by the keyboard itself | Everything the user types | Architecture has no network path from typing; no analytics dependency; ProGuard strips `Log.v/d/i`; `StrictMode` (debug) flags network on main thread |
| T2 | Password/OTP exfiltration via history or suggestions | Credentials | `SensitiveFieldDetector.isPasswordField` + `InputPrivacyPolicy` block suggestions, learning, clipboard, heavy AI |
| T3 | Clipboard harvesting of sensitive data (e.g. password managers) | Secrets copied to clipboard | `ClipboardMonitor` skips Android 13+ `ClipDescription.EXTRA_IS_SENSITIVE`; respects incognito/password/locked state |
| T4 | Backup/cloud extraction of typed data | Clipboard, snippets, profiles, themes | `allowBackup="false"` **and** `fullBackupContent` + `dataExtractionRules` exclude `database`, `sharedpref`, `file` for cloud **and** device transfer |
| T5 | Cleartext network interception during model/pack download | Model integrity | `usesCleartextTraffic="false"` + `network_security_config` (`cleartextTrafficPermitted=false`, system trust anchors only) + HTTPS-only URLs + mandatory SHA-256 |
| T6 | Malicious/corrupt model file | Code/data execution surface | SHA-256 (64 hex) required for HTTPS; verification before activation; local import restricted to user-picked URI and copied into app-private storage |
| T7 | Path traversal via theme/GIF/font paths | Arbitrary file read | `ThemeAssetStorage.resolveContainedFile` canonical-path containment; GIFs only from `filesDir/gifs/`; `FileProvider` exposes only that directory |
| T8 | Decompilation exposing secrets/logic | IP + user data | R8 full mode + optimized shrinking; no embedded keys or endpoints; release builds strip verbose logs |
| T9 | Sensitive data in screenshots/recent apps | Clipboard/AI content | Permission and prompt activities are `noHistory`/`excludeFromRecents`; no `FLAG_SECURE` requirement is set (documented limitation) |
| T10 | Privilege escalation via exported components | App internals | Only `SettingsActivity` (launcher) and `KeyboardService` (guarded by `BIND_INPUT_METHOD`) are exported; all others `exported="false"`; `allowCrossUidActivitySwitchFromBelow="false"` |
| T11 | Unauthorized content URIs leaking app files | App-private files | `FileProvider exported="false"` + `grantUriPermissions="true"` with one-shot URI grants |
| T12 | Direct-Boot data exposure before unlock | Credential-encrypted data | Service is `directBootAware` but every repository gates on `UserManager.isUserUnlocked`; locked device forces incognito |

---

## 2. Permissions (all 4 are minimal and justified)

| Permission | Why | Where enforced |
|---|---|---|
| `VIBRATE` | Configurable key haptics | `FeedbackController` only; no other vibration use |
| `RECORD_AUDIO` | Voice typing | Requested **at runtime, only** when the user taps the mic; `PermissionProxyActivity`; never recorded without an active session |
| `INTERNET` | User-initiated optional model / translation pack downloads | `ModelDownloadWorker`, `MlKitTranslationEngine.downloadLanguage` |
| `ACCESS_NETWORK_STATE` | Respect `CONNECTED` constraint for WorkManager | `ModelDownloadWorker` constraints |

**Deliberately absent:** `READ_CONTACTS`, `READ_SMS`, `ACCESS_FINE_LOCATION`, `BIND_ACCESSIBILITY_SERVICE`, `SYSTEM_ALERT_WINDOW`, `QUERY_ALL_PACKAGES`, `POST_NOTIFICATIONS`, `READ_EXTERNAL_STORAGE`/`MANAGE_EXTERNAL_STORAGE` (imports use SAF), `WRITE_EXTERNAL_STORAGE`, `FOREGROUND_SERVICE`.

Quick contacts are entered manually — the app never reads the contact provider.

---

## 3. Editor-Level Privacy Enforcement

### 3.1 Detection (`SensitiveFieldDetector`)

```kotlin
TYPE_CLASS_TEXT  + TYPE_TEXT_VARIATION_PASSWORD          → password
TYPE_CLASS_TEXT  + TYPE_TEXT_VARIATION_WEB_PASSWORD      → password
TYPE_CLASS_TEXT  + TYPE_TEXT_VARIATION_VISIBLE_PASSWORD  → password
TYPE_CLASS_NUMBER+ TYPE_NUMBER_VARIATION_PASSWORD        → password
IME_FLAG_NO_PERSONALIZED_LEARNING                        → no learning/history
```

`toEditorSnapshot(info)` extracts **only** `packageName`, `inputType`, `imeOptions`, `actionType`, `isMultiLine`, `supportsGifContent`. It never reads, copies, or logs editor text.

### 3.2 Policy gates (`InputPrivacyPolicy`)

| Gate | Password field | `NO_PERSONALIZED_LEARNING` | Incognito | Locked device |
|---|---|---|---|---|
| `allowSuggestions` | ❌ | ✅ | ✅ | ✅ |
| `allowLearningAndHistory` | ❌ | ❌ | ❌ | ❌ |
| `allowClipboardCapture` | ❌ | ✅ | ❌ | ❌ |
| `allowHeavyAi` | ❌ | ✅ | ❌ | ❌ |
| `isOfflineModeForced` | ✅ (always true) | ✅ | ✅ | ✅ |

Practical effect in a password field: no suggestion chips, no spell/grammar, no transliteration chips, no clipboard writes, no AI panel actions, no typing-history learning. In incognito: typing and basic suggestions still work, but nothing is remembered and nothing is captured.

### 3.3 State changes

- `PrivacyController.evaluateEditor(snapshot)` is called in `onStartInput`/`onStartInputView`; `setIncognito()` re-evaluates against the last editor snapshot so toggling incognito takes effect immediately.
- Locked device (`!isUserUnlocked`) forces incognito regardless of the user preference.

---

## 4. Clipboard Privacy

| Control | Behavior |
|---|---|
| Capture window | Only while `KeyboardService` is active **and** device unlocked **and** `allowClipboardCapture` |
| Sensitive clips | Android 13+ clips flagged `ClipDescription.EXTRA_IS_SENSITIVE` are ignored entirely (never read into memory longer than the listener call) |
| Blank/empty | Ignored |
| HTML clips | Stored with `contentType = "HTML_TEXT"`, plain text used for content |
| Duplicate clips | Refreshed by unique `content_hash` (SHA-256) — no duplicate rows, no unbounded growth |
| At limit | `canAcceptWithoutEvicting` false → `onClipboardAtLimit` → user is told to raise the limit or clear clips. **No silent eviction.** |
| Size cap | Truncated to `maxEntryBytes` (8 KB–256 KB, default 64 KB) UTF-8 |
| Retention | Unpinned only: count limit (10–200), age limit (0–365 days); pinned entries are never auto-deleted |
| Deletion | Per-item delete, clear-unpinned (pins survive), clear-all, `DataRetentionManager.wipeAllClipboardHistory()` |
| Locked device | Capture and writes disabled; `changesSignal` emits `0` |

---

## 5. AI & Network Privacy

| Feature | Offline? | Requires user action? | Data leaves device? |
|---|---|---|---|
| Prediction / completions | ✅ in-memory vocab | — | Never |
| Spell check | ✅ SymSpell + lexicons | — | Never |
| Glide typing | ✅ geometric + vocab | — | Never |
| Grammar / sentence correction | ✅ rule-based | — | Never |
| Handwriting | ✅ template matching | — | Never |
| Transliteration | ✅ lexicon + beam search | — | Never |
| Summarization | ✅ LiteRT on-device | Model install | Never |
| Translation | ✅ ML Kit on-device model | Pack download | Never |
| Voice | OS recognizer (may use the device's configured recognizer, possibly online); **offline-first**: each session tries on-device (selected locale) → system (selected locale) → on-device `en-US` → system `en-US` before failing | Mic tap + runtime permission | Offline stages preferred; privacy still depends on the system recognizer when the chain reaches an online stage — **documented limitation** |

- **No silent downloads.** `MlKitTranslationEngine` "never initiates silent background downloads"; `ModelDownloadWorker` is scheduled only from explicit UI actions with user-supplied HTTPS URL + SHA-256.
- **Integrity:** downloaded models are verified with SHA-256 (16 KB streaming buffer) before being registered; mismatches delete the partial file and surface an error.
- **Memory guard:** models refuse to load under low-memory or <256 MB available RAM (`INCOMPATIBLE_LOW_RAM`).
- **Lifecycle:** models unload after 90 s idle, and immediately on `onFinishInputView`/`onTrimMemory`.
- **No prompt/response logging** anywhere; `AiResult.Error` carries a message and cause but never the analyzed text.

---

## 6. Storage Security

| Store | Protection |
|---|---|
| Room `mykeyboard_v1.db` | App-private sandbox; excluded from backup; WAL. (Not encrypted at rest beyond OS FBE — see `KNOWN_LIMITATIONS.md`.) |
| DataStore `mykeyboard_settings` | App-private; excluded from backup; can contain no secrets by design (only preferences) |
| Theme backgrounds/fonts | Imported via SAF → copied into `filesDir/themes/**`; size-capped (1080×720 / 8 MB); font header validated before use; canonical-path containment on resolution |
| GIFs | `filesDir/gifs/`; only directory exposed by `FileProvider`; one-shot read grant |
| Models | `filesDir/models/`; SHA-256 verified before load |
| Key material | **None in the app** — release signing uses `keystore.properties` or `MYKEYBOARD_KEYSTORE_*` env vars supplied by the builder/CI, never committed |

**Path containment:** `resolveContainedFile` compares `canonicalPath` against the canonical base directory, so `..%2F` style traversal or symlinked names cannot escape.

---

## 7. Component & IPC Hardening

| Component | Exported | Guard |
|---|---|---|
| `com.mykeyboard.ui.SettingsActivity` | ✅ (launcher) | `singleTop`; only reads the `extra_start_tab` string and maps a fixed allow-list of values |
| `com.mykeyboard.ime.KeyboardService` | ✅ | `android:permission="android.permission.BIND_INPUT_METHOD"` — only the system can bind |
| `PermissionProxyActivity` | ❌ | `noHistory`, `excludeFromRecents`, translucent |
| `CustomizePromptActivity` | ❌ | `noHistory`, `excludeFromRecents`, translucent |
| `FileProvider` | ❌ | `grantUriPermissions=true`, single `files-path` |

- `android:allowCrossUidActivitySwitchFromBelow="false"` blocks task-hijack style activity switching from lower UIDs.
- No `ContentProvider` other than `FileProvider`; no `BroadcastReceiver` that accepts external input; no AIDL.
- Input method metadata (`method.xml`) declares only `en_US` and `hi_IN` subtypes and `supportsSwitchingToNextInputMethod="true"`.

---

## 8. Build & Release Hardening

| Control | Configuration |
|---|---|
| Minification | `isMinifyEnabled = true`, R8 **full mode**, `isShrinkResources = true`, `proguard-android-optimize.txt` + project rules |
| Log stripping | `-assumenosideeffects class android.util.Log { v, d, i }` |
| Keep rules (minimum necessary) | `KeyboardService`, `SettingsActivity`, `PermissionProxyActivity`, `MykeyboardApplication`, `CoroutineWorker` constructor (reflection), `RoomDatabase` subclasses, LiteRT + ML Kit classes |
| ABI splits | `arm64-v8a`, `armeabi-v7a`, `x86_64`; `isUniversalApk = false` |
| Signing | V1 + V2 + V3; release keystore from `keystore.properties` or env (`MYKEYBOARD_KEYSTORE_FILE/PASSWORD/KEY_ALIAS/KEY_PASSWORD`); unsigned release builds are allowed locally but CI requires signing |
| CI verification | `apksigner verify` on both APKs; manifest check that release is **not** `debuggable` and **not** `testOnly`; ephemeral per-run RSA keystore for CI artifacts |
| Network | `cleartextTrafficPermitted="false"`, system trust anchors only (no user CA trust) |
| Backup | Disabled at manifest level **and** at rules level for cloud + device transfer |

---

## 9. Data Retention & Deletion (user-facing)

| Data | Default retention | User control |
|---|---|---|
| Clipboard | 50 unpinned / 64 KB each / 30 days | Limits, clear unpinned, clear all, per-item delete, pin to exempt |
| Emoji history | 24 recent + 24 frequent rows | "Clear emoji history" |
| Learned words/bigrams | Session (in-memory `ConcurrentHashMap`) | `clearLearnedHistory()`; cleared on process death; never persisted |
| Snippets / shortcuts / contacts / GIFs | Until deleted | Full CRUD |
| Themes / profiles | Until deleted | Built-ins protected in SQL |
| AI models | Until deleted | Model Manager delete |
| Settings | Until app data cleared | Uninstall or system settings |

Retention enforcement runs **once after unlock** on the IO dispatcher (`DataRetentionManager`), never during typing.

---

## 10. Privacy Checklist for New Features

- [ ] Does it require a new permission? If yes, is it runtime-requested on explicit user action only?
- [ ] Does it read editor text? If yes, is it gated by `allowSuggestions` / `allowHeavyAi`?
- [ ] Does it persist user content? If yes, add it to retention + deletion UI + backup exclusions.
- [ ] Does it touch the network? If yes, HTTPS-only, explicit user action, integrity check, and no telemetry.
- [ ] Does it log? Never log content, package names with content, or prompts.
- [ ] Does it write files? Use `resolveContainedFile` and a size cap.
- [ ] Does it add an exported component? Prefer `exported=false`; document the guard if export is required.
- [ ] Does it need a ProGuard keep rule (reflection, worker, service)? Add and verify release APK.
