package com.mykeyboard.data.clipboard

import android.content.Context
import android.os.UserManager
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.ClipboardItem
import com.mykeyboard.data.database.AppDatabase
import com.mykeyboard.data.database.ClipboardEntity
import com.mykeyboard.data.preferences.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.security.MessageDigest

interface ClipboardRepository {
    val changesSignal: Flow<Long>
    suspend fun loadPage(query: String, limit: Int, offset: Int): List<ClipboardItem>
    suspend fun saveEntry(content: String, contentType: String = "TEXT"): Boolean
    /**
     * True when [content] can be stored without evicting an old clip: either it is a
     * duplicate (refresh only) or the unpinned count is still below the user's
     * clipboard limit. False means saving it would push out an older entry.
     */
    suspend fun canAcceptWithoutEvicting(content: String): Boolean
    suspend fun setPinned(id: Long, pinned: Boolean)
    suspend fun deleteEntry(id: Long)
    suspend fun clearUnpinned()
    suspend fun clearAll()
    suspend fun pruneBySettings()
}

class InMemoryClipboardRepository(
    private val settingsRepository: SettingsRepository
) : ClipboardRepository {
    private var nextId = 1L
    private val entries = ArrayList<ClipboardEntity>()
    private val _changes = MutableStateFlow(0L)
    override val changesSignal: Flow<Long> = _changes

    override suspend fun loadPage(query: String, limit: Int, offset: Int): List<ClipboardItem> {
        val trimmed = query.trim()
        val filtered = entries
            .filter { trimmed.isEmpty() || it.content.contains(trimmed, ignoreCase = true) }
            .sortedWith(compareByDescending<ClipboardEntity> { it.isPinned }.thenByDescending { it.updatedAt })
        if (offset >= filtered.size) return emptyList()
        return filtered.subList(offset, (offset + limit).coerceAtMost(filtered.size)).map { it.toModel() }
    }

    override suspend fun saveEntry(content: String, contentType: String): Boolean {
        val policy = settingsRepository.settings.value.clipboard
        if (!policy.enabled || content.isBlank()) return false
        val normalized = truncateToMaxUtf8Bytes(content, policy.maxEntryBytes)
        val hash = sha256Hex(normalized)
        val now = System.currentTimeMillis()
        val existingIdx = entries.indexOfFirst { it.contentHash == hash }
        if (existingIdx >= 0) {
            val existing = entries[existingIdx]
            entries[existingIdx] = existing.copy(updatedAt = now)
        } else {
            entries.add(
                ClipboardEntity(
                    id = nextId++,
                    content = normalized,
                    contentType = contentType,
                    createdAt = now,
                    updatedAt = now,
                    isPinned = false,
                    contentHash = hash,
                    sizeBytes = normalized.toByteArray(Charsets.UTF_8).size.toLong()
                )
            )
            pruneInternal(policy.maxUnpinnedEntries, policy.retentionDays, now)
        }
        _changes.value++
        return true
    }

    override suspend fun canAcceptWithoutEvicting(content: String): Boolean {
        val policy = settingsRepository.settings.value.clipboard
        if (!policy.enabled || content.isBlank()) return true
        val normalized = truncateToMaxUtf8Bytes(content, policy.maxEntryBytes)
        val hash = sha256Hex(normalized)
        if (entries.any { it.contentHash == hash }) return true
        return entries.count { !it.isPinned } < policy.maxUnpinnedEntries
    }

    override suspend fun setPinned(id: Long, pinned: Boolean) {
        val idx = entries.indexOfFirst { it.id == id }
        if (idx >= 0) {
            entries[idx] = entries[idx].copy(isPinned = pinned, updatedAt = System.currentTimeMillis())
            _changes.value++
        }
    }

    override suspend fun deleteEntry(id: Long) {
        if (entries.removeAll { it.id == id }) _changes.value++
    }

    override suspend fun clearUnpinned() {
        entries.removeAll { !it.isPinned }
        _changes.value++
    }

    override suspend fun clearAll() {
        entries.clear()
        _changes.value++
    }

    override suspend fun pruneBySettings() {
        val policy = settingsRepository.settings.value.clipboard
        pruneInternal(policy.maxUnpinnedEntries, policy.retentionDays, System.currentTimeMillis())
        _changes.value++
    }

    private fun pruneInternal(maxUnpinned: Int, retentionDays: Int, nowMs: Long) {
        if (retentionDays > 0) {
            val cutoff = nowMs - retentionDays * 86_400_000L
            entries.removeAll { !it.isPinned && it.updatedAt < cutoff }
        }
        val unpinned = entries.filter { !it.isPinned }.sortedByDescending { it.updatedAt }
        if (unpinned.size > maxUnpinned) {
            val dropIds = unpinned.drop(maxUnpinned).map { it.id }.toSet()
            entries.removeAll { it.id in dropIds }
        }
    }
}

class RoomClipboardRepository(
    context: Context,
    private val databaseProvider: () -> AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val dispatchers: DispatcherProvider
) : ClipboardRepository {

    private val appContext = context.applicationContext

    override val changesSignal: Flow<Long>
        get() {
            if (!isUserUnlocked()) return flowOf(0L)
            val dao = databaseProvider().clipboardDao()
            return combine(dao.observeTotalCount(), dao.observeLatestUpdate()) { count, latest ->
                latest + count.toLong()
            }
        }

    override suspend fun loadPage(query: String, limit: Int, offset: Int): List<ClipboardItem> =
        withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext emptyList()
            databaseProvider().clipboardDao()
                .getPaged(query.trim(), limit.coerceIn(1, 50), offset.coerceAtLeast(0))
                .map { it.toModel() }
        }

    override suspend fun saveEntry(content: String, contentType: String): Boolean =
        withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext false
            val policy = settingsRepository.settings.value.clipboard
            if (!policy.enabled || content.isBlank()) return@withContext false

            val normalized = truncateToMaxUtf8Bytes(content, policy.maxEntryBytes)
            val hash = sha256Hex(normalized)
            val now = System.currentTimeMillis()
            val dao = databaseProvider().clipboardDao()

            val existing = dao.getByHash(hash)
            if (existing != null) {
                dao.upsert(existing.copy(updatedAt = now))
            } else {
                val bytes = normalized.toByteArray(Charsets.UTF_8).size.toLong()
                dao.upsert(
                    ClipboardEntity(
                        content = normalized,
                        contentType = contentType,
                        createdAt = now,
                        updatedAt = now,
                        isPinned = false,
                        contentHash = hash,
                        sizeBytes = bytes
                    )
                )
                pruneInternal(policy.maxUnpinnedEntries, policy.retentionDays, now)
            }
            true
        }

    override suspend fun canAcceptWithoutEvicting(content: String): Boolean =
        withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext true
            val policy = settingsRepository.settings.value.clipboard
            if (!policy.enabled || content.isBlank()) return@withContext true
            val normalized = truncateToMaxUtf8Bytes(content, policy.maxEntryBytes)
            val hash = sha256Hex(normalized)
            val dao = databaseProvider().clipboardDao()
            if (dao.getByHash(hash) != null) return@withContext true
            dao.countUnpinned() < policy.maxUnpinnedEntries
        }

    override suspend fun setPinned(id: Long, pinned: Boolean) = withContext(dispatchers.io) {
        if (!isUserUnlocked()) return@withContext
        databaseProvider().clipboardDao().setPinned(id, pinned, System.currentTimeMillis())
    }

    override suspend fun deleteEntry(id: Long) = withContext(dispatchers.io) {
        if (!isUserUnlocked()) return@withContext
        databaseProvider().clipboardDao().deleteById(id)
    }

    override suspend fun clearUnpinned() = withContext(dispatchers.io) {
        if (!isUserUnlocked()) return@withContext
        databaseProvider().clipboardDao().clearUnpinned()
    }

    override suspend fun clearAll() = withContext(dispatchers.io) {
        if (!isUserUnlocked()) return@withContext
        databaseProvider().clipboardDao().clearAll()
    }

    override suspend fun pruneBySettings() = withContext(dispatchers.io) {
        if (!isUserUnlocked()) return@withContext
        val policy = settingsRepository.settings.value.clipboard
        pruneInternal(policy.maxUnpinnedEntries, policy.retentionDays, System.currentTimeMillis())
    }

    private suspend fun pruneInternal(maxUnpinned: Int, retentionDays: Int, nowMs: Long) {
        val dao = databaseProvider().clipboardDao()
        if (retentionDays > 0) {
            val cutoff = nowMs - retentionDays * 86_400_000L
            dao.pruneExpiredUnpinned(cutoff)
        }
        dao.pruneExcessUnpinned(maxUnpinned)
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }
}

internal fun ClipboardEntity.toModel(): ClipboardItem = ClipboardItem(
    id = id,
    content = content,
    contentType = contentType,
    createdAt = createdAt,
    updatedAt = updatedAt,
    isPinned = isPinned,
    contentHash = contentHash,
    sizeBytes = sizeBytes
)

internal fun sha256Hex(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    return buildString(digest.size * 2) {
        for (b in digest) {
            append(String.format("%02x", b))
        }
    }
}

internal fun truncateToMaxUtf8Bytes(text: String, maxBytes: Int): String {
    val bytes = text.toByteArray(Charsets.UTF_8)
    if (bytes.size <= maxBytes) return text
    var end = text.length
    while (end > 0 && text.substring(0, end).toByteArray(Charsets.UTF_8).size > maxBytes) {
        end = (end * 0.9).toInt().coerceAtMost(end - 1)
    }
    return text.substring(0, end)
}
