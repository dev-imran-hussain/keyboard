package com.fastkeyboard.data.models

import android.content.Context
import android.os.UserManager
import com.fastkeyboard.core.coroutines.DispatcherProvider
import com.fastkeyboard.core.model.ModelMetadataItem
import com.fastkeyboard.core.model.ModelType
import com.fastkeyboard.data.database.AppDatabase
import com.fastkeyboard.data.database.ModelMetadataEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface ModelRepository {
    val models: StateFlow<List<ModelMetadataItem>>
    suspend fun upsert(item: ModelMetadataItem)
    suspend fun delete(id: String)
}

object BundledLexiconMetadata {
    val defaults: List<ModelMetadataItem> = listOf(
        ModelMetadataItem(
            id = "lexicon_en_v1",
            modelName = "English Offline Lexicon & SymSpell",
            modelVersion = "1.0.0",
            modelType = ModelType.PREDICTION,
            localPath = "bundled://lexicon_en",
            fileSize = 64_000L,
            checksum = "bundled-in-apk",
            isInstalled = true
        ),
        ModelMetadataItem(
            id = "lexicon_hi_v1",
            modelName = "Hindi Devanagari Lexicon & Bigrams",
            modelVersion = "1.0.0",
            modelType = ModelType.PREDICTION,
            localPath = "bundled://lexicon_hi",
            fileSize = 24_000L,
            checksum = "bundled-in-apk",
            isInstalled = true
        ),
        ModelMetadataItem(
            id = "lexicon_hinglish_v1",
            modelName = "Hinglish Transliteration & Prediction Pack",
            modelVersion = "1.0.0",
            modelType = ModelType.PREDICTION,
            localPath = "bundled://lexicon_hinglish",
            fileSize = 48_000L,
            checksum = "bundled-in-apk",
            isInstalled = true
        )
    )
}

class InMemoryModelRepository(
    initial: List<ModelMetadataItem> = BundledLexiconMetadata.defaults
) : ModelRepository {
    private val _models = MutableStateFlow(initial)
    override val models: StateFlow<List<ModelMetadataItem>> = _models.asStateFlow()

    override suspend fun upsert(item: ModelMetadataItem) {
        _models.value = _models.value.filterNot { it.id == item.id } + item
    }

    override suspend fun delete(id: String) {
        _models.value = _models.value.filterNot { it.id == id }
    }
}

class RoomModelRepository(
    context: Context,
    private val databaseProvider: () -> AppDatabase,
    private val dispatchers: DispatcherProvider
) : ModelRepository {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _models = MutableStateFlow(BundledLexiconMetadata.defaults)
    override val models: StateFlow<List<ModelMetadataItem>> = _models.asStateFlow()

    @Volatile
    private var initialized = false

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
            val dao = databaseProvider().modelMetadataDao()
            val now = System.currentTimeMillis()
            dao.insertIgnore(BundledLexiconMetadata.defaults.map { it.copy(createdAt = now).toEntity() })
            dao.observeAll().collect { rows ->
                val mapped = rows.map { it.toModel() }
                _models.value = mapped.ifEmpty { BundledLexiconMetadata.defaults }
            }
        }
    }

    override suspend fun upsert(item: ModelMetadataItem) = withContext(dispatchers.io) {
        if (!isUserUnlocked()) return@withContext
        ensureHydrated()
        databaseProvider().modelMetadataDao().upsert(item.toEntity())
    }

    override suspend fun delete(id: String) = withContext(dispatchers.io) {
        if (!isUserUnlocked()) return@withContext
        databaseProvider().modelMetadataDao().deleteById(id)
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }
}

private fun ModelMetadataItem.toEntity(): ModelMetadataEntity = ModelMetadataEntity(
    id = id,
    modelName = modelName,
    modelVersion = modelVersion,
    modelType = modelType.name,
    localPath = localPath,
    fileSize = fileSize,
    checksum = checksum,
    isInstalled = isInstalled,
    createdAt = if (createdAt > 0L) createdAt else System.currentTimeMillis()
)

private fun ModelMetadataEntity.toModel(): ModelMetadataItem = ModelMetadataItem(
    id = id,
    modelName = modelName,
    modelVersion = modelVersion,
    modelType = runCatching { ModelType.valueOf(modelType) }.getOrDefault(ModelType.PREDICTION),
    localPath = localPath,
    fileSize = fileSize,
    checksum = checksum,
    isInstalled = isInstalled,
    createdAt = createdAt
)
