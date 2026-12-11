# Mykeyboard — Database Schema

> **Engine:** Room `2.6.1` over SQLite (WAL journal mode)
> **Database file:** `mykeyboard_v1.db`
> **Database class:** `com.mykeyboard.data.database.AppDatabase`
> **Current version:** `3` — `exportSchema = true`, schemas committed at `data/schemas/com.mykeyboard.data.database.AppDatabase/`
> **Identity hashes:** v1 `f9af…`, v2 `9130…`, v3 `9555e28d50fde60f2efbdbcca0957d33`
> **Scope:** 9 tables, 9 DAOs, 2 explicit migrations. There is **no** `fallbackToDestructiveMigration`; a missing migration is a crash-on-upgrade by design.
> All markdown files in the repository were ignored when deriving this document; the DDL below is transcribed from `data/schemas/.../3.json` and the `@Entity`/`@Dao` sources.

---

## 1. Overview

| # | Table | Entity | DAO | Added in | Purpose |
|---|---|---|---|---|---|
| 1 | `themes` | `ThemeEntity` | `ThemeDao` | v1 | Built-in + custom keyboard themes (colors, background, font, key style, transparency) |
| 2 | `keyboard_profiles` | `KeyboardProfileEntity` | `ProfileDao` | v1 | Named keyboard profiles (theme + language + typing + form factor snapshot) |
| 3 | `clipboard_entries` | `ClipboardEntity` | `ClipboardDao` | v2 | Clipboard history with dedup hash, pinning, paging, pruning |
| 4 | `snippets` | `SnippetEntity` | `SnippetDao` | v2 | Reusable text snippets with category |
| 5 | `custom_shortcuts` | `CustomShortcutEntity` | `ShortcutDao` | v2 | Word → expansion shortcuts |
| 6 | `quick_contact_entries` | `QuickContactEntity` | `QuickContactDao` | v2 | Manually entered email/phone quick-insert entries |
| 7 | `local_gifs` | `LocalGifEntity` | `LocalGifDao` | v2 | Imported GIF files (app-private storage references) |
| 8 | `emoji_usage` | `EmojiUsageEntity` | `EmojiUsageDao` | v2 | Recent/frequent emoji history (primary key = emoji itself) |
| 9 | `model_metadata` | `ModelMetadataEntity` | `ModelMetadataDao` | v3 | Installed/bundled AI models and lexicons with checksum |

**Naming convention:** Kotlin `camelCase` fields map to SQLite `snake_case` columns (Room `@ColumnInfo(name = …)`). All timestamps are epoch milliseconds (`Long`). All booleans are `INTEGER` (0/1) via Room's built-in converter. Colors/configuration blobs are JSON `TEXT`.

---

## 2. `themes`

Colors and appearance live in `palette_json` (not as 11 columns), which keeps the table stable as the theme model grows.

```sql
CREATE TABLE IF NOT EXISTS `themes` (
  `id` TEXT NOT NULL,
  `name` TEXT NOT NULL,
  `type` TEXT NOT NULL,
  `background_path` TEXT,
  `font_name` TEXT,
  `custom_font_path` TEXT,
  `key_style` TEXT NOT NULL,
  `transparency` REAL NOT NULL,
  `show_key_borders` INTEGER NOT NULL,
  `is_rgb_animated` INTEGER NOT NULL,
  `is_built_in` INTEGER NOT NULL,
  `palette_json` TEXT NOT NULL,
  `created_at` INTEGER NOT NULL,
  PRIMARY KEY(`id`)
);
```

| Column | Type | Notes |
|---|---|---|
| `id` | TEXT PK | Built-ins use stable ids (`built_in_dark`, `built_in_light`, `built_in_blush_mauve`, `built_in_ocean_gradient`, `built_in_sunset_gradient`, `built_in_neon_cyber`, `built_in_rgb_gaming`); custom ids generated at creation |
| `name` | TEXT | Display name |
| `type` | TEXT | `ThemeType` name (`SOLID`, gradient, `PHOTO`, `RGB_ANIMATED`, …) |
| `background_path` | TEXT? | Photo theme background inside app-private storage (validated by `ThemeAssetStorage`) |
| `font_name`, `custom_font_path` | TEXT? | `FontOption` name and imported font file path (SFNT/OTTO/ttcf/true header-checked, ≤8 MB) |
| `key_style` | TEXT | `ROUNDED` (8 dp) / `SQUARE` (1.5 dp) |
| `transparency` | REAL | 0.0–0.88, clamped again by `ThemeConfig.toTokens()` |
| `show_key_borders` | INTEGER | Boolean |
| `is_rgb_animated` | INTEGER | Boolean; suppressed while gaming mode disables animations |
| `is_built_in` | INTEGER | Boolean; guards deletion |
| `palette_json` | TEXT | Serialized 11 color fields (`background`, `keyBackground`, `keyPressed`, `keyText`, `accent`, `toolbarBackground`, …) |
| `created_at` | INTEGER | Ordering key for the gallery |

**DAO — `ThemeDao`**

| Method | Query |
|---|---|
| `observeAll(): Flow<List<ThemeEntity>>` | `SELECT * FROM themes ORDER BY is_built_in DESC, created_at ASC` |
| `getById(id)` | `SELECT * FROM themes WHERE id = :id LIMIT 1` |
| `upsert(entity)` / `upsertAll(list)` | `@Insert(REPLACE)` |
| `insertAllIgnore(list)` | `@Insert(IGNORE)` — used to seed built-ins idempotently |
| `deleteCustom(id)` | `DELETE FROM themes WHERE id = :id AND is_built_in = 0` |

Built-in protection is enforced **in SQL**, not only in Kotlin, so a bug in the repository cannot delete a shipped theme.

---

## 3. `keyboard_profiles`

```sql
CREATE TABLE IF NOT EXISTS `keyboard_profiles` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `name` TEXT NOT NULL,
  `theme_id` TEXT,
  `language` TEXT NOT NULL,
  `settings_json` TEXT NOT NULL,
  `is_default` INTEGER NOT NULL,
  `created_at` INTEGER NOT NULL,
  `updated_at` INTEGER NOT NULL,
  FOREIGN KEY(`theme_id`) REFERENCES `themes`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
);
CREATE INDEX IF NOT EXISTS `idx_profile_theme_id` ON `keyboard_profiles` (`theme_id`);
CREATE UNIQUE INDEX IF NOT EXISTS `idx_profile_name` ON `keyboard_profiles` (`name`);
```

| Column | Type | Notes |
|---|---|---|
| `id` | INTEGER PK autoincrement | ID `1` is the immutable Default profile |
| `name` | TEXT, **unique** | Duplicate names fail with `SQLiteConstraintException` (`OnConflictStrategy.ABORT`); the repository surfaces this as a failure |
| `theme_id` | TEXT?, FK → `themes.id` | `ON DELETE SET NULL` — deleting a custom theme never deletes the profile |
| `language` | TEXT | `LanguageId` name of the profile's language |
| `settings_json` | TEXT | `TypingPreferences` (13 fields) + `formFactor` + `gamingModeEnabled`, serialized with `org.json.JSONObject` |
| `is_default` | INTEGER | Exactly one row; deletion guarded |
| `created_at`, `updated_at` | INTEGER | |

**DAO — `ProfileDao`**

| Method | Query |
|---|---|
| `observeAll()` | `SELECT * FROM keyboard_profiles ORDER BY is_default DESC, id ASC` |
| `getById(id)` | `SELECT * FROM keyboard_profiles WHERE id = :id LIMIT 1` |
| `count()` | `SELECT COUNT(*) FROM keyboard_profiles` |
| `insert(entity)` | `@Insert(ABORT)` |
| `update(entity)` | `@Update` |
| `deleteNonDefault(id)` | `DELETE FROM keyboard_profiles WHERE id = :id AND is_default = 0` |

---

## 4. `clipboard_entries`

```sql
CREATE TABLE IF NOT EXISTS `clipboard_entries` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `content` TEXT NOT NULL,
  `content_type` TEXT NOT NULL,
  `created_at` INTEGER NOT NULL,
  `updated_at` INTEGER NOT NULL,
  `is_pinned` INTEGER NOT NULL,
  `content_hash` TEXT NOT NULL,
  `size_bytes` INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS `idx_clipboard_pinned_updated` ON `clipboard_entries` (`is_pinned`, `updated_at`);
CREATE INDEX IF NOT EXISTS `idx_clipboard_created_at` ON `clipboard_entries` (`created_at`);
CREATE UNIQUE INDEX IF NOT EXISTS `idx_clipboard_content_hash` ON `clipboard_entries` (`content_hash`);
```

| Column | Type | Notes |
|---|---|---|
| `content` | TEXT | Clip text; rejected at capture if blank or larger than `maxEntryBytes` |
| `content_type` | TEXT | `text/plain` style MIME classification |
| `created_at` / `updated_at` | INTEGER | `updated_at` is refreshed on duplicate copy and pin toggles, and drives ordering |
| `is_pinned` | INTEGER | Pinned entries are never auto-evicted and are preserved by "clear unpinned" |
| `content_hash` | TEXT, **unique** | SHA-256 of content — dedup at the storage layer, so races cannot create duplicates |
| `size_bytes` | INTEGER | Used for byte-based retention |

**DAO — `ClipboardDao`**

| Method | Query |
|---|---|
| `getPaged(query, limit, offset)` | `SELECT * … WHERE (:query = '' OR content LIKE '%'\|\|:query\|\|'%') ORDER BY is_pinned DESC, updated_at DESC LIMIT :limit OFFSET :offset` |
| `observeTotalCount()` | `SELECT COUNT(*) FROM clipboard_entries` |
| `countUnpinned()` | `SELECT COUNT(*) FROM clipboard_entries WHERE is_pinned = 0` |
| `observeLatestUpdate()` | `SELECT COALESCE(MAX(updated_at), 0) FROM clipboard_entries` — powers `changesSignal` |
| `getByHash(hash)` | `SELECT * FROM clipboard_entries WHERE content_hash = :hash LIMIT 1` |
| `upsert(entity)` | `@Insert(REPLACE)` |
| `setPinned(id, pinned, updatedAt)` | `UPDATE … SET is_pinned = :pinned, updated_at = :updatedAt WHERE id = :id` |
| `deleteById(id)` | `DELETE … WHERE id = :id` |
| `clearUnpinned()` | `DELETE FROM clipboard_entries WHERE is_pinned = 0` |
| `clearAll()` | `DELETE FROM clipboard_entries` |
| `pruneExcessUnpinned(maxUnpinned)` | `DELETE … WHERE is_pinned = 0 AND id NOT IN (SELECT id … WHERE is_pinned = 0 ORDER BY updated_at DESC LIMIT :maxUnpinned)` |
| `pruneExpiredUnpinned(cutoffMs)` | `DELETE … WHERE is_pinned = 0 AND updated_at < :cutoffMs` |

Retention policy (settings-driven): `maxUnpinnedEntries` 10–200 (default 50), `maxEntryBytes` 8 KB–256 KB (default 64 KB), `retentionDays` 0–365 (default 30; `0` = no age pruning).

---

## 5. `snippets`

```sql
CREATE TABLE IF NOT EXISTS `snippets` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `title` TEXT NOT NULL,
  `content` TEXT NOT NULL,
  `category` TEXT NOT NULL,
  `created_at` INTEGER NOT NULL,
  `updated_at` INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS `idx_snippets_category_updated` ON `snippets` (`category`, `updated_at`);
```

- Title + content are trimmed and required non-blank by `SnippetRepository`.
- Category defaults to `"General"` when blank.
- DAO: `observeAll()` → `ORDER BY category ASC, updated_at DESC`; `upsert`; `deleteById`.

---

## 6. `custom_shortcuts`

```sql
CREATE TABLE IF NOT EXISTS `custom_shortcuts` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `trigger` TEXT NOT NULL,
  `expansion` TEXT NOT NULL,
  `require_confirm` INTEGER NOT NULL,
  `created_at` INTEGER NOT NULL,
  `updated_at` INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS `idx_shortcut_trigger` ON `custom_shortcuts` (`trigger`);
```

- `trigger` must be a **single word, lowercase, no whitespace** (validated in `ShortcutRepository`); uniqueness enforced by the index.
- `require_confirm` = 1 shows a confirmation chip instead of silently expanding.
- DAO: `observeAll()` → `ORDER BY trigger ASC`; `findByTrigger(trigger)`; `upsert`; `deleteById`.
- Fast-Path performance: the repository maintains a `@Volatile` in-memory lookup map so shortcut matching during typing never queries SQLite.

---

## 7. `quick_contact_entries`

```sql
CREATE TABLE IF NOT EXISTS `quick_contact_entries` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `label` TEXT NOT NULL,
  `value` TEXT NOT NULL,
  `entry_type` TEXT NOT NULL,
  `created_at` INTEGER NOT NULL,
  `updated_at` INTEGER NOT NULL
);
```

- `entry_type` is `EMAIL` or `PHONE` (`QuickContactEntryType`).
- Values are **manually typed by the user**; the app never reads the device contact provider (no `READ_CONTACTS` permission).
- DAO: `observeAll()` → `ORDER BY entry_type ASC, label ASC`; `upsert`; `deleteById`.

---

## 8. `local_gifs`

```sql
CREATE TABLE IF NOT EXISTS `local_gifs` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `display_name` TEXT NOT NULL,
  `file_path` TEXT NOT NULL,
  `size_bytes` INTEGER NOT NULL,
  `mime_type` TEXT NOT NULL,
  `created_at` INTEGER NOT NULL
);
```

- `file_path` is always inside `filesDir/gifs/` (imported via SAF in `LocalGifRepository.importGif`, name resolved from `OpenableColumns.DISPLAY_NAME`).
- Only this directory is exposed through the `FileProvider` (`file_paths.xml`: `files-path name="gifs" path="gifs/"`).
- DAO: `observeAll()` → `ORDER BY created_at DESC`; `getById`; `upsert`; `deleteById`; `clearAll`.

---

## 9. `emoji_usage`

```sql
CREATE TABLE IF NOT EXISTS `emoji_usage` (
  `emoji` TEXT NOT NULL,
  `use_count` INTEGER NOT NULL,
  `last_used_at` INTEGER NOT NULL,
  PRIMARY KEY(`emoji`)
);
CREATE INDEX IF NOT EXISTS `idx_emoji_last_used` ON `emoji_usage` (`last_used_at`);
```

- Primary key is the emoji sequence itself (no surrogate id) — one row per distinct emoji (including skin-tone variants).
- `last_used_at` is written **monotonically increasing** (`max(now, previous + 1)`) so recent ordering is stable even within the same millisecond.
- DAO: `observeRecent(limit = 24)` → `ORDER BY last_used_at DESC LIMIT :limit`; `observeFrequent(limit = 24)` → `ORDER BY use_count DESC, last_used_at DESC LIMIT :limit`; `getByEmoji`; `upsert`; `clearAll` (settings "clear emoji history").
- The 1,906-entry Unicode 16.0 catalog itself is **not** in SQLite; it is parsed from `assets/unicode_emoji_db.json` (482,197 bytes) at runtime.

---

## 10. `model_metadata`

```sql
CREATE TABLE IF NOT EXISTS `model_metadata` (
  `id` TEXT NOT NULL,
  `model_name` TEXT NOT NULL,
  `model_version` TEXT NOT NULL,
  `model_type` TEXT NOT NULL,
  `local_path` TEXT NOT NULL,
  `file_size` INTEGER NOT NULL,
  `checksum` TEXT NOT NULL,
  `is_installed` INTEGER NOT NULL,
  `created_at` INTEGER NOT NULL,
  PRIMARY KEY(`id`)
);
```

| Column | Notes |
|---|---|
| `id` | Stable id, e.g. `lexicon_en_v1`, `model_sentence_correction` |
| `model_type` | `ModelType` name: `PREDICTION`, `GRAMMAR`, `SENTENCE_CORRECTION`, `SUMMARIZATION`, `TRANSLATION`, `SPEECH` |
| `local_path` | `bundled://…` for in-APK lexicons, otherwise a path inside `filesDir/models/` |
| `checksum` | SHA-256 (64 hex chars) for downloaded models; `bundled-in-apk` sentinel for bundled lexicons |
| `is_installed` | 0/1; drives `NOT_INSTALLED` vs `READY_UNLOADED` runtime state |

**DAO — `ModelMetadataDao`:** `observeAll()` → `ORDER BY is_installed DESC, model_name ASC`; `getById`; `insertIgnore`; `upsert`; `deleteById`.

**Bundled seeds** (`BundledLexiconMetadata.defaults`, inserted with IGNORE on every app start): `lexicon_en_v1` (64 KB), `lexicon_hi_v1` (24 KB), `lexicon_hinglish_v1` (48 KB), all `model_version = "1.0.0"`, `model_type = PREDICTION`, `checksum = "bundled-in-apk"`.

---

## 11. Migrations

### 11.1 `MIGRATION_1_2` (v1 → v2 — "productivity expansion")

Creates `clipboard_entries`, `snippets`, `custom_shortcuts`, `quick_contact_entries`, `local_gifs`, `emoji_usage` plus five indices:

- `idx_clipboard_pinned_updated` (`is_pinned`, `updated_at`)
- `idx_clipboard_created_at` (`created_at`)
- `idx_clipboard_content_hash` (`content_hash`, **unique**)
- `idx_snippets_category_updated` (`category`, `updated_at`)
- `idx_shortcut_trigger` (`trigger`, **unique**)
- `idx_emoji_last_used` (`last_used_at`)

No existing table is altered, so user themes and profiles survive the upgrade untouched.

### 11.2 `MIGRATION_2_3` (v2 → v3 — "model manager")

Creates only `model_metadata` (no indices, no data backfill). Existing clipboard/snippet/theme data is preserved.

### 11.3 Rules for future migrations

1. Never edit an exported schema JSON — add a new version + `MIGRATION_n_m`.
2. Never use `fallbackToDestructiveMigration` (user clipboard/themes would be lost).
3. New tables that store user content must be added to `backup_rules.xml` / `data_extraction_rules.xml` exclusions (currently all domains are excluded).
4. Tests: `data/src/test/...` includes schema/retention tests; add a migration test for every new version.

---

## 12. DataStore (not Room)

Settings are **not** stored in SQLite. `DataStoreSettingsRepository` uses `preferencesDataStore("mykeyboard_settings")` with ~60 typed keys grouped into 11 preference objects:

| Preference group | Example keys |
|---|---|
| `LanguagePreferences` | `active_language`, `enabled_languages` (CSV), `hinglish_auto_convert_on_space` |
| `TypingPreferences` | `key_size_scale`, `keyboard_height_scale`, `numpad_height_scale`, `key_gap_scale`, `key_popup_size_scale`, `keyboard_bottom_padding_dp`, `feature_hub_height_scale`, `feature_hub_bottom_padding_dp`, `haptic_enabled`, `haptic_intensity`, `sound_enabled`, `sound_volume`, `long_press_delay_ms` (default 250, floor 150), `backspace_repeat_interval_ms`, `show_key_preview_popup`, `voice_bar_color`, `voice_bar_gradient`, `voice_bar_text_scale`, `swipe_typing_enabled`, `swipe_right_for_numbers` |
| `AppearancePreferences` | `active_theme_id`, `active_profile_id`, `rgb_animations_enabled`, `custom_font_name`, `custom_font_path` |
| `ClipboardPreferences` | `clipboard_enabled`, `max_unpinned_entries`, `max_entry_bytes`, `retention_days` |
| `AiPreferences` | 8 feature toggles, `translation_source_code`, `translation_target_code`, `suggestion_language_mode`, `custom_suggestion_languages`, `voice_language_code`, `added_voice_languages` |
| `AdvancedModePreferences` | `form_factor`, `one_handed_width_fraction`, `split_gap_dp`, `cursor_gesture_enabled`, `cursor_gesture_sensitivity`, `gaming_mode_enabled`, `gaming_disable_sound`, `gaming_disable_haptics`, `gaming_disable_animations` |
| `ToolbarPreferences` | `top_bar_tools`, `show_emoji_strip`, `toolbar_second_bar_emoji_frequent` (Recent ↔ Most Used, default false), `active_font_style`, `default_emoji_skin_tone`, 4 size scales, gradient flags/colors, `toolbar_background_opacity`, `shortcut_highlight_color` |
| Misc | `incognito_mode`, `customize_prompt_shown` |

Every write goes through `sanitize()`, so an out-of-range value can never reach DataStore regardless of caller.

---

## 13. Filesystem Layout (app-private)

```
/data/data/com.mykeyboard.app/
├── databases/mykeyboard_v1.db (+ -wal, -shm)
├── datastore/mykeyboard_settings.preferences_pb
└── files/
    ├── gifs/<imported>.gif            (FileProvider-exposed, read-only)
    ├── themes/backgrounds/<id>.webp   (≤1080×720)
    ├── themes/fonts/<name>.ttf|otf    (≤8 MB, header-validated)
    └── models/<id>.tflite             (SHA-256 verified)
```

All paths are resolved through `ThemeAssetStorage.resolveContainedFile` (canonical-path containment), so a crafted relative path cannot escape `filesDir`.
