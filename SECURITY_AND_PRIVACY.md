# Security and Privacy Architecture — FastKeyboard

## 1. Privacy Guarantees

FastKeyboard is designed under a **Zero-Knowledge Local Typing** guarantee:
1. **No Keystroke Logging:** Typed characters are never written to logs (`Log.d`/`Log.e`), crash reporters, analytics, or persistent history files.
2. **No Cloud / No Telemetry:** No user account, no analytics SDK, no crash upload SDK, and zero network transmission of typed content, clipboard items, snippets, or voice audio.
3. **Offline-First Operation:** All typing, transliteration, spell checking, predictions, snippets, shortcuts, themes, and clipboard management run 100% offline.

---

## 2. Sensitive Field & Password Protection

`SensitiveFieldDetector` inspects `EditorInfo` on every `onStartInput()` and `onStartInputView()`:

| Signal in `EditorInfo` | Enforcement |
| :--- | :--- |
| `TYPE_TEXT_VARIATION_PASSWORD`, `WEB_PASSWORD`, `VISIBLE_PASSWORD`, `NUMBER_VARIATION_PASSWORD` | **Strict Password Mode:** Disables suggestions, predictions, spell check, key preview popups, clipboard auto-capture, and all AI features. Enforces standard character input only. |
| `IME_FLAG_NO_PERSONALIZED_LEARNING` (API 26+) | Disables frequency adaptation/learning, clipboard history capture, and AI context retention for the session. |
| `TYPE_TEXT_VARIATION_EMAIL_ADDRESS`, `URI`, `PHONE` (non-secret) | Adjusts helpful symbols (`@`, `.com`, numeric) without disabling basic typing; never uploads or logs input. |

---

## 3. Incognito Mode

- **Activation:** Single tap from keyboard toolbar or Settings -> Privacy.
- **Visual Indicator:** Clear persistent incognito icon + tinted toolbar header so the user always knows Incognito is active.
- **Behavior While Active:**
  - Disables clipboard history capture.
  - Disables emoji frequency updates (`emoji_usage` writes skipped).
  - Disables all optional AI context retention / heavy AI suggestions.
  - Keeps in-memory composing buffer strictly transient and clears it immediately on `onFinishInputView()`.

---

## 4. Clipboard Privacy & Android OS Restrictions

1. **Sensitive Clip Filtering (API 33+):**
   - Inspects `primaryClipDescription.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true`.
   - Sensitive clips (passwords/OTPs copied from password managers or secure apps) are **never** persisted to Room.
2. **No Accessibility Service:**
   - FastKeyboard explicitly refuses to use `AccessibilityService` to spy on other apps' screens or bypass Android 10+ background clipboard restrictions.
3. **Android Clipboard Limitations:**
   - Clips copied while another IME is active or while FastKeyboard's IME process is not active/focused cannot be captured by Android OS policy; this is documented transparently in UI and `KNOWN_LIMITATIONS.md`.
4. **Retention & Deletion:**
   - Configurable entry count limit, max byte size per entry, auto-expiry, and one-tap "Clear Unpinned" / "Clear All" / "Wipe All App Data".

---

## 5. Least-Privilege Permissions Matrix

| Permission | Required? | Justification & Scope |
| :--- | :--- | :--- |
| `RECORD_AUDIO` | **Optional (Runtime)** | Requested *only* when user taps Voice Typing mic button. Never used in background. |
| `INTERNET` | **Optional / Conditional** | Included *only* if optional user-initiated model download module is enabled; never used for typed text, telemetry, or ads. Verified strictly via HTTPS + SHA-256. |
| `ACCESS_NETWORK_STATE` | **Optional / Conditional** | Used solely by `WorkManager` constraints (`NetworkType.UNMETERED` / `CONNECTED`) during user-initiated model downloads. |
| `VIBRATE` | **Standard (Normal)** | Required for haptic keypress feedback. |
| `READ_CONTACTS`, `READ_SMS`, `ACCESS_FINE_LOCATION`, `SYSTEM_ALERT_WINDOW`, `BIND_ACCESSIBILITY_SERVICE`, `READ_EXTERNAL_STORAGE` | **FORBIDDEN** | Explicitly excluded. Photos & GIFs use Android Storage Access Framework (`ACTION_OPEN_DOCUMENT`) requiring zero storage permissions! |

---

## 6. Storage, Backup & Binary Hardening

1. **App-Private Storage Only:** Room DB, DataStore, imported theme backgrounds, imported GIFs, and AI models live strictly under `context.filesDir` / `context.noBackupFilesDir`.
2. **Backup Exclusions:**
   - `android:allowBackup="false"` in `AndroidManifest.xml` AND explicit `data_extraction_rules.xml` / `full_backup_content.xml` excluding databases, DataStore preferences, and media directories so sensitive clipboard/snippet data never leaks to cloud backups or `adb backup`.
3. **Release Build Hardening:**
   - R8/ProGuard enabled in release builds with log stripping (`-assumenosideeffects class android.util.Log { ... }`).
   - Strict `FileProvider` scoped exclusively to `filesDir/gifs/` with `grantUriPermissions="true"` and `exported="false"`.
   - All downloaded models verified against pinned SHA-256 digests before moving from staging temp dir to active `models/` directory.
