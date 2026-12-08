# Known Limitations & Platform Restrictions — FastKeyboard

This document transparently tracks Android OS restrictions, hardware/model constraints, and current environment prerequisites.

---

## 1. Android Platform Restrictions

1. **Clipboard Capture Limitations (Android 10+ / Android 13+):**
   - Android prevents apps from reading the clipboard silently in the background unless they are the active focused IME or currently have input focus.
   - FastKeyboard does **not** use `AccessibilityService` to work around this. Consequently, text copied while another keyboard is active or while FastKeyboard's IME service is inactive will not appear in FastKeyboard's clipboard history.
   - On Android 13+ (API 33+), items flagged `ClipDescription.EXTRA_IS_SENSITIVE = true` (passwords, OTPs) are intentionally ignored and never saved.
2. **GIF Insertion Compatibility (`InputConnectionCompat.commitContent`):**
   - Rich media insertion requires the target host application/field to declare `"image/gif"` in `EditorInfo.contentMimeTypes` (supported by apps like WhatsApp, Messages, Telegram, etc., but rejected by plain text fields, URL bars, and password inputs).
   - Because FastKeyboard is strictly offline-first, GIFs must be imported locally by the user via Storage Access Framework; no online GIF search API is integrated.
3. **Floating Keyboard Windowing:**
   - Implemented within the IME's own window using `TouchableInsets.REGION` rather than requesting `SYSTEM_ALERT_WINDOW`. Movement bounds remain constrained to the IME's display frame as permitted by the Android `WindowManager`.
4. **Offline Voice-to-Text Dependency on Device/OS Models:**
   - Android 12+ (API 31+) provides `SpeechRecognizer.createOnDeviceSpeechRecognizer()`, which depends on an offline speech pack being present on the device (OEM/Google Speech Services). On devices or API 26–30 builds lacking an installed offline speech model for the chosen language (`en` / `hi`), offline voice typing cannot run and will display an explicit unavailability message rather than silently routing audio to the cloud.
5. **Direct Boot (Pre-Unlock Lockscreen):**
   - Before the user unlocks the device after a reboot, Credential-Encrypted storage (Room DB, standard DataStore) is locked by Android FBE. During that brief window, FastKeyboard operates in Safe Basic Typing Mode (default QWERTY, no clipboard/DB/AI) until `ACTION_USER_UNLOCKED` is received.

---

## 2. On-Device AI & Multilingual Constraints

1. **Heavy AI Models on Low-RAM Devices:**
   - Optional LiteRT models (Grammar correction, Sentence correction, Summarization) require substantial RAM and CPU. On devices with limited available memory, `ModelManager` refuses heavy model loads to protect typing stability and IME process survival.
2. **ML Kit On-Device Translation Pack Downloads:**
   - ML Kit Translation runs offline once language models are cached, but initial model acquisition uses ML Kit's built-in HTTPS model downloader when triggered by the user.
3. **Regional Language Packs:**
   - Only **English**, **Hindi (Devanagari)**, and **Hinglish** are targeted in the initial roadmap. Additional regional Indian languages will not be marked supported until their dedicated layouts, Unicode composers, dictionaries, and tests are implemented.

---

## 3. Current Build & QA Environment Notes (Verified 2026-12-08, v1.0.0-rc1)

- **Android Studio & JDK:** Android Studio `2026.2.3.6` is installed at `C:\Program Files\Android\Android Studio` with bundled JBR `25.0.4.1`. Because Gradle `8.10.2` officially supports up to Java 23, `JAVA_HOME` is configured to `C:\Users\emuhu\.jdks\jbr-21.0.11` (OpenJDK `21.0.11`), and `:core`/`:language` target JVM 17 bytecode via `sourceCompatibility`/`jvmTarget` rather than requiring a standalone JDK 17 toolchain.
- **SDK CLI (`sdkmanager.bat`):** On this Windows host, `cmdline-tools\latest\bin\sdkmanager.bat` delegates to `android.exe`, which failed with Windows Application Control error `os error 4551` (`LoadLibraryExW failed`) when unpacking its embedded CLI. Android Gradle Plugin (`8.7.3`) successfully installed `platforms;android-35` and `build-tools;34.0.0` directly during builds.
- **Release Signing:** `app/build.gradle.kts` produces `app-release-unsigned.apk` with R8 minification & resource shrinking by default unless `keystore.properties` or `FASTKEYBOARD_KEYSTORE_*` environment variables are supplied for Play Store / production release signing.
- **Device & On-Device Benchmark Testing:** `adb devices` shows no attached physical device or running emulator in this environment. Real-device IME registration, WhatsApp/Chrome/Notes/password-field app-matrix verification, SAF background/GIF/model pickers, ML Kit language pack downloads, and AndroidX Macrobenchmark / JankStats profiling remain pending physical device/emulator attachment.
