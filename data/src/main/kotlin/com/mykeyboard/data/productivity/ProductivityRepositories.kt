package com.mykeyboard.data.productivity

import android.content.Context
import android.net.Uri
import android.os.UserManager
import android.provider.OpenableColumns
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.CustomShortcutItem
import com.mykeyboard.core.model.LocalGifItem
import com.mykeyboard.core.model.QuickContactItem
import com.mykeyboard.core.model.QuickContactType
import com.mykeyboard.core.model.SnippetItem
import com.mykeyboard.data.database.AppDatabase
import com.mykeyboard.data.database.CustomShortcutEntity
import com.mykeyboard.data.database.EmojiUsageEntity
import com.mykeyboard.data.database.LocalGifEntity
import com.mykeyboard.data.database.QuickContactEntity
import com.mykeyboard.data.database.SnippetEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

interface SnippetRepository {
    val snippets: StateFlow<List<SnippetItem>>
    suspend fun upsert(item: SnippetItem): Result<Long>
    suspend fun delete(id: Long)
}

interface ShortcutRepository {
    val shortcuts: StateFlow<List<CustomShortcutItem>>
    fun findMatchingTrigger(triggerToken: String): CustomShortcutItem?
    suspend fun upsert(item: CustomShortcutItem): Result<Long>
    suspend fun delete(id: Long)
}

interface QuickContactRepository {
    val contacts: StateFlow<List<QuickContactItem>>
    suspend fun upsert(item: QuickContactItem): Result<Long>
    suspend fun delete(id: Long)
}

interface LocalGifRepository {
    val gifs: StateFlow<List<LocalGifItem>>
    suspend fun importGif(sourceUri: Uri, customName: String? = null): Result<LocalGifItem>
    suspend fun deleteGif(id: Long)
    suspend fun clearAll() = Unit
    fun resolveGifFile(relativePath: String): File?
}

interface EmojiUsageRepository {
    fun observeRecentEmojis(limit: Int = 24): Flow<List<String>>
    fun observeFrequentEmojis(limit: Int = 24): Flow<List<String>>
    suspend fun recordUsage(emoji: String)
    suspend fun clearHistory()
}

class InMemorySnippetRepository : SnippetRepository {
    private var nextId = 1L
    private val _snippets = MutableStateFlow<List<SnippetItem>>(emptyList())
    override val snippets: StateFlow<List<SnippetItem>> = _snippets.asStateFlow()

    override suspend fun upsert(item: SnippetItem): Result<Long> {
        val id = if (item.id == 0L) nextId++ else item.id
        val now = System.currentTimeMillis()
        val saved = item.copy(id = id, createdAt = if (item.createdAt == 0L) now else item.createdAt, updatedAt = now)
        _snippets.value = _snippets.value.filterNot { it.id == id } + saved
        return Result.success(id)
    }

    override suspend fun delete(id: Long) {
        _snippets.value = _snippets.value.filterNot { it.id == id }
    }
}

class InMemoryShortcutRepository : ShortcutRepository {
    private var nextId = 1L
    private val _shortcuts = MutableStateFlow<List<CustomShortcutItem>>(emptyList())
    override val shortcuts: StateFlow<List<CustomShortcutItem>> = _shortcuts.asStateFlow()

    override fun findMatchingTrigger(triggerToken: String): CustomShortcutItem? {
        val clean = triggerToken.trim().lowercase()
        if (clean.isEmpty()) return null
        return _shortcuts.value.firstOrNull { it.trigger == clean }
    }

    override suspend fun upsert(item: CustomShortcutItem): Result<Long> {
        val normalized = item.trigger.trim().lowercase()
        if (normalized.isEmpty() || normalized.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("Shortcut trigger must be a single non-empty word"))
        }
        val id = if (item.id == 0L) nextId++ else item.id
        val now = System.currentTimeMillis()
        val saved = item.copy(
            id = id,
            trigger = normalized,
            createdAt = if (item.createdAt == 0L) now else item.createdAt,
            updatedAt = now
        )
        _shortcuts.value = _shortcuts.value.filterNot { it.id == id || it.trigger == normalized } + saved
        return Result.success(id)
    }

    override suspend fun delete(id: Long) {
        _shortcuts.value = _shortcuts.value.filterNot { it.id == id }
    }
}

class InMemoryQuickContactRepository : QuickContactRepository {
    private var nextId = 1L
    private val _contacts = MutableStateFlow<List<QuickContactItem>>(emptyList())
    override val contacts: StateFlow<List<QuickContactItem>> = _contacts.asStateFlow()

    override suspend fun upsert(item: QuickContactItem): Result<Long> {
        val id = if (item.id == 0L) nextId++ else item.id
        val now = System.currentTimeMillis()
        val saved = item.copy(id = id, createdAt = if (item.createdAt == 0L) now else item.createdAt, updatedAt = now)
        _contacts.value = _contacts.value.filterNot { it.id == id } + saved
        return Result.success(id)
    }

    override suspend fun delete(id: Long) {
        _contacts.value = _contacts.value.filterNot { it.id == id }
    }
}

class InMemoryEmojiUsageRepository : EmojiUsageRepository {
    private val _emojiUsage = MutableStateFlow<List<EmojiUsageEntity>>(emptyList())
    private var lastRecordedTs = 0L

    override fun observeRecentEmojis(limit: Int): Flow<List<String>> =
        _emojiUsage.map { list -> list.sortedByDescending { it.lastUsedAt }.take(limit).map { it.emoji } }

    override fun observeFrequentEmojis(limit: Int): Flow<List<String>> =
        _emojiUsage.map { list ->
            list.filter { it.useCount > 0 }
                .sortedWith(compareByDescending<EmojiUsageEntity> { it.useCount }.thenByDescending { it.lastUsedAt })
                .take(limit)
                .map { it.emoji }
        }

    override suspend fun recordUsage(emoji: String) {
        val now = maxOf(System.currentTimeMillis(), lastRecordedTs + 1L)
        lastRecordedTs = now
        val existing = _emojiUsage.value.firstOrNull { it.emoji == emoji }
        val updated = existing?.copy(useCount = existing.useCount + 1, lastUsedAt = now)
            ?: EmojiUsageEntity(emoji = emoji, useCount = 1, lastUsedAt = now)
        _emojiUsage.value = _emojiUsage.value.filterNot { it.emoji == emoji } + updated
    }

    override suspend fun clearHistory() {
        _emojiUsage.value = emptyList()
    }
}

class RoomProductivityBundle(
    context: Context,
    private val databaseProvider: () -> AppDatabase,
    private val dispatchers: DispatcherProvider
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val gifsDir: File
        get() = File(appContext.filesDir, "gifs").apply { mkdirs() }

    private val _snippets = MutableStateFlow<List<SnippetItem>>(emptyList())
    private val _shortcuts = MutableStateFlow<List<CustomShortcutItem>>(emptyList())

    @Volatile
    private var shortcutLookup: Map<String, CustomShortcutItem> = emptyMap()
    private val _contacts = MutableStateFlow<List<QuickContactItem>>(emptyList())
    private val _gifs = MutableStateFlow<List<LocalGifItem>>(emptyList())

    @Volatile
    private var initialized = false

    val snippetRepository: SnippetRepository = object : SnippetRepository {
        override val snippets: StateFlow<List<SnippetItem>> = _snippets.asStateFlow()
        override suspend fun upsert(item: SnippetItem): Result<Long> = withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext Result.failure(IllegalStateException("Device locked"))
            ensureHydrated()
            runCatching {
                val now = System.currentTimeMillis()
                databaseProvider().snippetDao().upsert(
                    SnippetEntity(
                        id = item.id,
                        title = item.title.trim().ifEmpty { "Snippet" },
                        content = item.content,
                        category = item.category.trim().ifEmpty { "General" },
                        createdAt = if (item.createdAt > 0L) item.createdAt else now,
                        updatedAt = now
                    )
                )
            }
        }

        override suspend fun delete(id: Long) = withContext(dispatchers.io) {
            if (isUserUnlocked()) databaseProvider().snippetDao().deleteById(id)
        }
    }

    val shortcutRepository: ShortcutRepository = object : ShortcutRepository {
        override val shortcuts: StateFlow<List<CustomShortcutItem>> = _shortcuts.asStateFlow()
        override fun findMatchingTrigger(triggerToken: String): CustomShortcutItem? {
            if (triggerToken.isEmpty()) return null
            return shortcutLookup[triggerToken.lowercase()]
        }

        override suspend fun upsert(item: CustomShortcutItem): Result<Long> = withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext Result.failure(IllegalStateException("Device locked"))
            ensureHydrated()
            val triggerClean = item.trigger.trim().lowercase()
            if (triggerClean.isEmpty() || triggerClean.any { it.isWhitespace() }) {
                return@withContext Result.failure(IllegalArgumentException("Trigger must be a single word"))
            }
            if (item.expansion.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Expansion text cannot be empty"))
            }
            runCatching {
                val now = System.currentTimeMillis()
                databaseProvider().shortcutDao().upsert(
                    CustomShortcutEntity(
                        id = item.id,
                        trigger = triggerClean,
                        expansion = item.expansion,
                        requireConfirm = item.requireConfirm,
                        createdAt = if (item.createdAt > 0L) item.createdAt else now,
                        updatedAt = now
                    )
                )
            }
        }

        override suspend fun delete(id: Long) = withContext(dispatchers.io) {
            if (isUserUnlocked()) databaseProvider().shortcutDao().deleteById(id)
        }
    }

    val quickContactRepository: QuickContactRepository = object : QuickContactRepository {
        override val contacts: StateFlow<List<QuickContactItem>> = _contacts.asStateFlow()
        override suspend fun upsert(item: QuickContactItem): Result<Long> = withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext Result.failure(IllegalStateException("Device locked"))
            ensureHydrated()
            if (item.value.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Value cannot be empty"))
            }
            runCatching {
                val now = System.currentTimeMillis()
                databaseProvider().quickContactDao().upsert(
                    QuickContactEntity(
                        id = item.id,
                        label = item.label.trim().ifEmpty { item.entryType.name },
                        value = item.value.trim(),
                        entryType = item.entryType.name,
                        createdAt = if (item.createdAt > 0L) item.createdAt else now,
                        updatedAt = now
                    )
                )
            }
        }

        override suspend fun delete(id: Long) = withContext(dispatchers.io) {
            if (isUserUnlocked()) databaseProvider().quickContactDao().deleteById(id)
        }
    }

    val localGifRepository: LocalGifRepository = object : LocalGifRepository {
        override val gifs: StateFlow<List<LocalGifItem>> = _gifs.asStateFlow()
        override suspend fun importGif(sourceUri: Uri, customName: String?): Result<LocalGifItem> =
            withContext(dispatchers.io) {
                if (!isUserUnlocked()) return@withContext Result.failure(IllegalStateException("Device locked"))
                ensureHydrated()
                runCatching {
                    val resolver = appContext.contentResolver
                    val fileName = "${UUID.randomUUID()}.gif"
                    val destFile = File(gifsDir, fileName)

                    val copiedBytes = try {
                        resolver.openInputStream(sourceUri)?.use { input ->
                            FileOutputStream(destFile).use { output ->
                                val buffer = ByteArray(8192)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    total += read
                                    if (total > MAX_GIF_BYTES) {
                                        error("GIF exceeds 8 MB offline limit")
                                    }
                                    output.write(buffer, 0, read)
                                }
                                total
                            }
                        } ?: error("Unable to open selected GIF")
                    } catch (t: Throwable) {
                        runCatching { destFile.delete() }
                        throw t
                    }

                    if (!isValidGifHeader(destFile)) {
                        destFile.delete()
                        error("Selected file is not a valid GIF image")
                    }

                    val display = customName?.trim()?.takeIf { it.isNotEmpty() }
                        ?: queryDisplayName(sourceUri)
                        ?: "Imported GIF"
                    val relPath = "gifs/$fileName"
                    val now = System.currentTimeMillis()
                    val id = databaseProvider().localGifDao().insert(
                        LocalGifEntity(
                            displayName = display,
                            filePath = relPath,
                            sizeBytes = copiedBytes,
                            mimeType = "image/gif",
                            createdAt = now
                        )
                    )
                    LocalGifItem(id, display, relPath, copiedBytes, "image/gif", now)
                }
            }

        override suspend fun deleteGif(id: Long) = withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext
            val dao = databaseProvider().localGifDao()
            val existing = dao.getById(id) ?: return@withContext
            dao.deleteById(id)
            resolveGifFile(existing.filePath)?.let { file -> runCatching { file.delete() } }
            Unit
        }

        override suspend fun clearAll() = withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext
            databaseProvider().localGifDao().clearAll()
            gifsDir.listFiles()?.forEach { file ->
                if (file.isFile) runCatching { file.delete() }
            }
            Unit
        }

        override fun resolveGifFile(relativePath: String): File? {
            if (relativePath.isBlank()) return null
            val file = runCatching {
                val gifsRoot = gifsDir.canonicalFile
                val candidate = File(appContext.filesDir, relativePath).canonicalFile
                val prefix = gifsRoot.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
                if (candidate.path.startsWith(prefix)) candidate else null
            }.getOrNull() ?: return null
            return if (file.exists() && file.isFile && file.length() > 0L) file else null
        }
    }

    val emojiUsageRepository: EmojiUsageRepository = object : EmojiUsageRepository {
        override fun observeRecentEmojis(limit: Int): Flow<List<String>> {
            if (!isUserUnlocked()) return flowOf(emptyList())
            return databaseProvider().emojiUsageDao().observeRecent(limit).map { rows -> rows.map { it.emoji } }
        }

        override fun observeFrequentEmojis(limit: Int): Flow<List<String>> {
            if (!isUserUnlocked()) return flowOf(emptyList())
            return databaseProvider().emojiUsageDao().observeFrequent(limit).map { rows -> rows.map { it.emoji } }
        }

        override suspend fun recordUsage(emoji: String) = withContext(dispatchers.io) {
            if (!isUserUnlocked() || emoji.isBlank()) return@withContext
            val dao = databaseProvider().emojiUsageDao()
            val now = System.currentTimeMillis()
            val existing = dao.getByEmoji(emoji)
            dao.upsert(
                EmojiUsageEntity(
                    emoji = emoji,
                    useCount = (existing?.useCount ?: 0) + 1,
                    lastUsedAt = now
                )
            )
        }

        override suspend fun clearHistory() = withContext(dispatchers.io) {
            if (!isUserUnlocked()) return@withContext
            databaseProvider().emojiUsageDao().clearAll()
        }
    }

    init {
        ensureHydrated()
    }

    fun ensureHydrated() {
        if (initialized || !isUserUnlocked()) return
        synchronized(this) {
            if (initialized || !isUserUnlocked()) return
            initialized = true
        }
        scope.launch {
            EmojiCatalog.ensureLoaded(appContext)
        }
        val db = databaseProvider()
        scope.launch {
            db.snippetDao().observeAll().collect { list ->
                _snippets.value = list.map {
                    SnippetItem(it.id, it.title, it.content, it.category, it.createdAt, it.updatedAt)
                }
            }
        }
        scope.launch {
            db.shortcutDao().observeAll().collect { list ->
                val mapped = list.map {
                    CustomShortcutItem(it.id, it.trigger, it.expansion, it.requireConfirm, it.createdAt, it.updatedAt)
                }
                _shortcuts.value = mapped
                shortcutLookup = mapped.associateBy { it.trigger }
            }
        }
        scope.launch {
            db.quickContactDao().observeAll().collect { list ->
                _contacts.value = list.map {
                    val type = runCatching { QuickContactType.valueOf(it.entryType) }
                        .getOrDefault(QuickContactType.EMAIL)
                    QuickContactItem(it.id, it.label, it.value, type, it.createdAt, it.updatedAt)
                }
            }
        }
        scope.launch {
            db.localGifDao().observeAll().collect { list ->
                _gifs.value = list.map {
                    LocalGifItem(it.id, it.displayName, it.filePath, it.sizeBytes, it.mimeType, it.createdAt)
                }
            }
        }
    }

    private fun isValidGifHeader(file: File): Boolean {
        if (file.length() < 6) return false
        val header = ByteArray(6)
        file.inputStream().use { it.read(header) }
        val sig = String(header, Charsets.US_ASCII)
        return sig == "GIF87a" || sig == "GIF89a"
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }

    private companion object {
        const val MAX_GIF_BYTES = 8L * 1024L * 1024L
    }
}
