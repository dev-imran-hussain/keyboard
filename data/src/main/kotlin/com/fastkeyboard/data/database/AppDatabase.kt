package com.fastkeyboard.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ThemeEntity::class,
        KeyboardProfileEntity::class,
        ClipboardEntity::class,
        SnippetEntity::class,
        CustomShortcutEntity::class,
        QuickContactEntity::class,
        LocalGifEntity::class,
        EmojiUsageEntity::class,
        ModelMetadataEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun themeDao(): ThemeDao
    abstract fun profileDao(): ProfileDao
    abstract fun clipboardDao(): ClipboardDao
    abstract fun snippetDao(): SnippetDao
    abstract fun shortcutDao(): ShortcutDao
    abstract fun quickContactDao(): QuickContactDao
    abstract fun localGifDao(): LocalGifDao
    abstract fun emojiUsageDao(): EmojiUsageDao
    abstract fun modelMetadataDao(): ModelMetadataDao

    companion object {
        private const val DB_NAME = "fastkeyboard_v1.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clipboard_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `content` TEXT NOT NULL,
                        `content_type` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `is_pinned` INTEGER NOT NULL,
                        `content_hash` TEXT NOT NULL,
                        `size_bytes` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_clipboard_pinned_updated` ON `clipboard_entries` (`is_pinned`, `updated_at`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_clipboard_created_at` ON `clipboard_entries` (`created_at`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `idx_clipboard_content_hash` ON `clipboard_entries` (`content_hash`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `snippets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_snippets_category_updated` ON `snippets` (`category`, `updated_at`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_shortcuts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `trigger` TEXT NOT NULL,
                        `expansion` TEXT NOT NULL,
                        `require_confirm` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `idx_shortcut_trigger` ON `custom_shortcuts` (`trigger`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quick_contact_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `value` TEXT NOT NULL,
                        `entry_type` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_gifs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `file_path` TEXT NOT NULL,
                        `size_bytes` INTEGER NOT NULL,
                        `mime_type` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `emoji_usage` (
                        `emoji` TEXT NOT NULL,
                        `use_count` INTEGER NOT NULL,
                        `last_used_at` INTEGER NOT NULL,
                        PRIMARY KEY(`emoji`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_emoji_last_used` ON `emoji_usage` (`last_used_at`)"
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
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
                    )
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
        }
    }
}
