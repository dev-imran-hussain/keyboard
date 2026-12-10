package com.mykeyboard.data.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "clipboard_entries",
    indices = [
        Index(value = ["is_pinned", "updated_at"], name = "idx_clipboard_pinned_updated"),
        Index(value = ["created_at"], name = "idx_clipboard_created_at"),
        Index(value = ["content_hash"], unique = true, name = "idx_clipboard_content_hash")
    ]
)
data class ClipboardEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val content: String,
    @ColumnInfo(name = "content_type")
    val contentType: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean,
    @ColumnInfo(name = "content_hash")
    val contentHash: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long
)

@Entity(
    tableName = "snippets",
    indices = [
        Index(value = ["category", "updated_at"], name = "idx_snippets_category_updated")
    ]
)
data class SnippetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val content: String,
    val category: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

@Entity(
    tableName = "custom_shortcuts",
    indices = [
        Index(value = ["trigger"], unique = true, name = "idx_shortcut_trigger")
    ]
)
data class CustomShortcutEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val trigger: String,
    val expansion: String,
    @ColumnInfo(name = "require_confirm")
    val requireConfirm: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

@Entity(tableName = "quick_contact_entries")
data class QuickContactEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val label: String,
    val value: String,
    @ColumnInfo(name = "entry_type")
    val entryType: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

@Entity(tableName = "local_gifs")
data class LocalGifEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)

@Entity(
    tableName = "emoji_usage",
    indices = [
        Index(value = ["last_used_at"], name = "idx_emoji_last_used")
    ]
)
data class EmojiUsageEntity(
    @PrimaryKey
    val emoji: String,
    @ColumnInfo(name = "use_count")
    val useCount: Int,
    @ColumnInfo(name = "last_used_at")
    val lastUsedAt: Long
)

@Dao
interface ClipboardDao {
    @Query(
        """
        SELECT * FROM clipboard_entries
        WHERE (:query = '' OR content LIKE '%' || :query || '%')
        ORDER BY is_pinned DESC, updated_at DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getPaged(query: String, limit: Int, offset: Int): List<ClipboardEntity>

    @Query("SELECT COUNT(*) FROM clipboard_entries")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM clipboard_entries WHERE is_pinned = 0")
    suspend fun countUnpinned(): Int

    @Query("SELECT COALESCE(MAX(updated_at), 0) FROM clipboard_entries")
    fun observeLatestUpdate(): Flow<Long>

    @Query("SELECT * FROM clipboard_entries WHERE content_hash = :hash LIMIT 1")
    suspend fun getByHash(hash: String): ClipboardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ClipboardEntity): Long

    @Query("UPDATE clipboard_entries SET is_pinned = :pinned, updated_at = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM clipboard_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM clipboard_entries WHERE is_pinned = 0")
    suspend fun clearUnpinned()

    @Query("DELETE FROM clipboard_entries")
    suspend fun clearAll()

    @Query(
        """
        DELETE FROM clipboard_entries
        WHERE is_pinned = 0
          AND id NOT IN (
            SELECT id FROM clipboard_entries
            WHERE is_pinned = 0
            ORDER BY updated_at DESC
            LIMIT :maxUnpinned
          )
        """
    )
    suspend fun pruneExcessUnpinned(maxUnpinned: Int)

    @Query("DELETE FROM clipboard_entries WHERE is_pinned = 0 AND updated_at < :cutoffMs")
    suspend fun pruneExpiredUnpinned(cutoffMs: Long)
}

@Dao
interface SnippetDao {
    @Query("SELECT * FROM snippets ORDER BY category ASC, updated_at DESC")
    fun observeAll(): Flow<List<SnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SnippetEntity): Long

    @Query("DELETE FROM snippets WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ShortcutDao {
    @Query("SELECT * FROM custom_shortcuts ORDER BY trigger ASC")
    fun observeAll(): Flow<List<CustomShortcutEntity>>

    @Query("SELECT * FROM custom_shortcuts WHERE trigger = :trigger LIMIT 1")
    suspend fun findByTrigger(trigger: String): CustomShortcutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomShortcutEntity): Long

    @Query("DELETE FROM custom_shortcuts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface QuickContactDao {
    @Query("SELECT * FROM quick_contact_entries ORDER BY entry_type ASC, label ASC")
    fun observeAll(): Flow<List<QuickContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: QuickContactEntity): Long

    @Query("DELETE FROM quick_contact_entries WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface LocalGifDao {
    @Query("SELECT * FROM local_gifs ORDER BY created_at DESC")
    fun observeAll(): Flow<List<LocalGifEntity>>

    @Query("SELECT * FROM local_gifs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LocalGifEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LocalGifEntity): Long

    @Query("DELETE FROM local_gifs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM local_gifs")
    suspend fun clearAll()
}

@Dao
interface EmojiUsageDao {
    @Query("SELECT * FROM emoji_usage ORDER BY last_used_at DESC LIMIT :limit")
    fun observeRecent(limit: Int = 24): Flow<List<EmojiUsageEntity>>

    @Query("SELECT * FROM emoji_usage ORDER BY use_count DESC, last_used_at DESC LIMIT :limit")
    fun observeFrequent(limit: Int = 24): Flow<List<EmojiUsageEntity>>

    @Query("SELECT * FROM emoji_usage WHERE emoji = :emoji LIMIT 1")
    suspend fun getByEmoji(emoji: String): EmojiUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EmojiUsageEntity)

    @Query("DELETE FROM emoji_usage")
    suspend fun clearAll()
}
