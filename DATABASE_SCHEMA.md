# Database Schema Design — FastKeyboard

## 1. Storage Split Strategy

| Storage Mechanism | Data Stored | Rationale |
| :--- | :--- | :--- |
| **Room (`fastkeyboard.db`)** | `ClipboardEntry`, `Snippet`, `Theme`, `KeyboardProfile`, `ModelMetadata`, `CustomShortcut`, `ContactQuickEntry`, `LocalGifMetadata`, `EmojiUsage` | Relational, indexed, searchable, paginated structured records. |
| **Jetpack DataStore (Preferences)** | Typing toggles, vibration/sound levels, key size/height, active language, AI feature toggles, clipboard retention policy, incognito state, active profile ID | Lightweight typed key-value preferences with reactive `Flow` updates without SQLite overhead. |
| **App-Private Files (`filesDir`)** | `themes/backgrounds/*.webp`, `themes/fonts/*.ttf`, `gifs/*.gif`, `models/*` | Avoids storing multi-MB blobs in SQLite CursorWindows (2 MB IPC limit). |

---

## 2. Room Database Configuration

- **Database Name:** `fastkeyboard_v1.db`
- **Journal Mode:** `WRITE_AHEAD_LOGGING` (WAL) for concurrent non-blocking reads from `:ime` while `:data` cleans up or writes.
- **Migrations:** Strict explicit `Migration(from, to)` classes. `fallbackToDestructiveMigration()` is **forbidden** in production builds.
- **Schema Export:** `exportSchema = true` into `data/schemas/` for migration verification tests.

---

## 3. Entity Specifications

### 3.1 `clipboard_entries`
Stores locally captured or pasted clipboard items.

| Column | Kotlin Type | SQLite Type | Constraints / Notes |
| :--- | :--- | :--- | :--- |
| `id` | `Long` | `INTEGER` | Primary Key, `autoGenerate = true` |
| `content` | `String` | `TEXT` | `NOT NULL` (truncated/capped at configurable `maxEntryBytes`, default 64 KB) |
| `content_type` | `String` | `TEXT` | `NOT NULL` (`"TEXT"`, `"HTML_TEXT"`, `"URI_TEXT"`) |
| `created_at` | `Long` | `INTEGER` | `NOT NULL` (epoch millis) |
| `updated_at` | `Long` | `INTEGER` | `NOT NULL` (updated on duplicate recopy) |
| `is_pinned` | `Boolean` | `INTEGER` | `NOT NULL DEFAULT 0` |
| `content_hash` | `String` | `TEXT` | `NOT NULL` (SHA-256 hex digest for deduplication) |
| `size_bytes` | `Long` | `INTEGER` | `NOT NULL` |

**Indexes:**
- `idx_clipboard_pinned_updated`: `(is_pinned DESC, updated_at DESC)` — fast paged listing (`PagingSource`).
- `idx_clipboard_created_at`: `(created_at ASC)` — efficient age-based retention pruning.
- `idx_clipboard_content_hash`: `UNIQUE(content_hash)` — O(log N) duplicate detection & upsert.

> **Pagination & Search:** Uses Jetpack Paging 3 (`PagingSource<Int, ClipboardEntry>`) with `pageSize = 20` so large histories never load entirely into RAM. Optional `clipboard_entries_fts` (`@Fts4(contentEntity = ClipboardEntry::class)`) provides sub-10ms full-text search.

---

### 3.2 `snippets`
User-saved reusable message templates.

| Column | Kotlin Type | SQLite Type | Constraints / Notes |
| :--- | :--- | :--- | :--- |
| `id` | `Long` | `INTEGER` | Primary Key, `autoGenerate = true` |
| `title` | `String` | `TEXT` | `NOT NULL` |
| `content` | `String` | `TEXT` | `NOT NULL` |
| `category` | `String` | `TEXT` | `NOT NULL DEFAULT 'General'` |
| `created_at` | `Long` | `INTEGER` | `NOT NULL` |
| `updated_at` | `Long` | `INTEGER` | `NOT NULL` |

**Indexes:** `idx_snippets_category_updated` on `(category, updated_at DESC)`.

---

### 3.3 `custom_shortcuts`
User-defined trigger -> expansion rules (e.g., `mymail` -> `name@domain.com`).

| Column | Kotlin Type | SQLite Type | Constraints / Notes |
| :--- | :--- | :--- | :--- |
| `id` | `Long` | `INTEGER` | Primary Key, `autoGenerate = true` |
| `trigger` | `String` | `TEXT` | `NOT NULL`, `UNIQUE` (case-normalized trigger token, no whitespace) |
| `expansion` | `String` | `TEXT` | `NOT NULL` |
| `require_confirm` | `Boolean` | `INTEGER` | `NOT NULL DEFAULT 1` |
| `created_at` | `Long` | `INTEGER` | `NOT NULL` |
| `updated_at` | `Long` | `INTEGER` | `NOT NULL` |

**Indexes:** `UNIQUE idx_shortcut_trigger (trigger)`.

---

### 3.4 `themes`
Built-in and user-customized theme definitions.

| Column | Kotlin Type | SQLite Type | Constraints / Notes |
| :--- | :--- | :--- | :--- |
| `id` | `String` | `TEXT` | Primary Key (e.g., `"built_in_dark"`, UUID for custom) |
| `name` | `String` | `TEXT` | `NOT NULL` |
| `type` | `String` | `TEXT` | `NOT NULL` (`"DARK"`, `"LIGHT"`, `"GRADIENT"`, `"NEON"`, `"RGB"`, `"CUSTOM_PHOTO"`) |
| `background_path` | `String?` | `TEXT` | Relative path inside `filesDir/themes/backgrounds/` or `NULL` |
| `font_name` | `String?` | `TEXT` | Bundled font ID or `NULL` for system default |
| `key_style` | `String` | `TEXT` | `NOT NULL` (`"ROUNDED"`, `"SQUARE"`) |
| `transparency` | `Float` | `REAL` | `NOT NULL` (`0.0f..1.0f`) |
| `show_key_borders` | `Boolean` | `INTEGER` | `NOT NULL DEFAULT 1` |
| `palette_json` | `String` | `TEXT` | `NOT NULL` (serialized color tokens: bg, keyBg, keyPressed, text, accent) |
| `is_built_in` | `Boolean` | `INTEGER` | `NOT NULL DEFAULT 0` |
| `created_at` | `Long` | `INTEGER` | `NOT NULL` |

---

### 3.5 `keyboard_profiles`
Named user configuration profiles linking theme, language, and per-profile preferences.

| Column | Kotlin Type | SQLite Type | Constraints / Notes |
| :--- | :--- | :--- | :--- |
| `id` | `Long` | `INTEGER` | Primary Key, `autoGenerate = true` |
| `name` | `String` | `TEXT` | `NOT NULL`, `UNIQUE` |
| `theme_id` | `String?` | `TEXT` | Foreign Key -> `themes(id)` `ON DELETE SET NULL` |
| `language` | `String` | `TEXT` | `NOT NULL` (`"en"`, `"hi"`, `"hi-Latn"`) |
| `settings_json` | `String` | `TEXT` | `NOT NULL` (versioned JSON: height, keySize, gamingMode, haptics, sound, formFactor) |
| `is_default` | `Boolean` | `INTEGER` | `NOT NULL DEFAULT 0` |
| `created_at` | `Long` | `INTEGER` | `NOT NULL` |
| `updated_at` | `Long` | `INTEGER` | `NOT NULL` |

**Indexes:** `idx_profile_theme_id` on `(theme_id)`, `UNIQUE idx_profile_name (name)`.

---

### 3.6 `model_metadata`
Tracks optional offline AI models (LiteRT & ML Kit pack metadata).

| Column | Kotlin Type | SQLite Type | Constraints / Notes |
| :--- | :--- | :--- | :--- |
| `id` | `String` | `TEXT` | Primary Key (e.g., `"litert_grammar_en_v1"`, `"mlkit_trans_en_hi"`) |
| `model_name` | `String` | `TEXT` | `NOT NULL` |
| `model_version` | `String` | `TEXT` | `NOT NULL` |
| `model_type` | `String` | `TEXT` | `NOT NULL` (`"PREDICTION"`, `"GRAMMAR"`, `"SENTENCE_CORRECTION"`, `"SUMMARIZATION"`, `"TRANSLATION"`, `"SPEECH"`) |
| `local_path` | `String` | `TEXT` | `NOT NULL` (relative path inside `filesDir/models/` or `"mlkit_managed"`) |
| `file_size` | `Long` | `INTEGER` | `NOT NULL` |
| `checksum` | `String` | `TEXT` | `NOT NULL` (expected SHA-256 hex) |
| `is_installed` | `Boolean` | `INTEGER` | `NOT NULL DEFAULT 0` |
| `created_at` | `Long` | `INTEGER` | `NOT NULL` |

---

### 3.7 Supporting Productivity Tables (Normalized)
- **`quick_contact_entries`** (`id`, `label`, `value`, `entry_type` [`"EMAIL"` | `"PHONE"`], `created_at`, `updated_at`) — Strictly user-entered; never synced from Android Contacts.
- **`local_gifs`** (`id`, `display_name`, `file_path`, `size_bytes`, `mime_type`, `created_at`) — User-imported offline GIFs stored in `filesDir/gifs/`.
- **`emoji_usage`** (`emoji` PK, `use_count`, `last_used_at` indexed `DESC`) — Drives Recent & Frequent emoji tabs offline.

---

## 4. Retention & Cleanup Rules

1. **Clipboard Auto-Prune (Transaction):**
   - Triggered after every non-duplicate clipboard insert.
   - `DELETE FROM clipboard_entries WHERE is_pinned = 0 AND id NOT IN (SELECT id FROM clipboard_entries WHERE is_pinned = 0 ORDER BY updated_at DESC LIMIT :maxUnpinned)`
   - Also deletes unpinned entries older than `retentionDays` when configured (`retentionDays > 0`).
   - Pinned entries are **never** auto-pruned unless the user explicitly selects "Clear All (including pinned)" or unpins/deletes them.
2. **Storage Limits:**
   - Default max unpinned entries: `50` (configurable `10..200`).
   - Default max entry size: `65,536` bytes (configurable `8 KB..256 KB`); oversized copies are truncated with indicator or skipped per setting.
3. **Complete Data Wipe:**
   - `DataRetentionManager.wipeAllUserData()` clears all Room tables (except re-seeding built-in themes and Default profile), resets DataStore, and deletes imported photos, GIFs, and optional AI models.
