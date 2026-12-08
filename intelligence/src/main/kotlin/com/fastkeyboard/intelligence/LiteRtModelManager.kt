package com.fastkeyboard.intelligence

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.UserManager
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.fastkeyboard.core.coroutines.DispatcherProvider
import com.fastkeyboard.core.model.ModelMetadataItem
import com.fastkeyboard.core.model.ModelType
import com.fastkeyboard.data.models.ModelRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Manages optional local and user-downloaded LiteRT models:
 * - SHA-256 verification before registration or loading
 * - Available RAM guard (refuses heavy model loads on low-RAM devices)
 * - Lazy initialization off the main thread
 * - Automatic 90s idle unload + explicit unload on keyboard hide / trimMemory
 */
class LiteRtModelManager(
    context: Context,
    private val modelRepository: ModelRepository,
    private val dispatchers: DispatcherProvider
) : ModelManager {

    private val appContext = context.applicationContext
    private val modelsDir: File
        get() = File(appContext.filesDir, "models").apply { mkdirs() }

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val loadMutex = Mutex()
    private val loadedInterpreters = HashMap<String, Interpreter>()
    private val idleTimers = HashMap<String, Job>()

    private val _runtimeStates = MutableStateFlow<Map<String, ModelRuntimeState>>(emptyMap())
    override val runtimeStates: StateFlow<Map<String, ModelRuntimeState>> = _runtimeStates.asStateFlow()

    override fun observeModels(): StateFlow<List<ModelMetadataItem>> = modelRepository.models

    override suspend fun importLocalModel(
        sourceUri: Uri,
        modelId: String,
        modelName: String,
        modelType: ModelType,
        expectedSha256: String?
    ): Result<ModelMetadataItem> = withContext(dispatchers.io) {
        if (!isUserUnlocked()) {
            return@withContext Result.failure(IllegalStateException("Device is locked"))
        }
        runCatching {
            val destFile = File(modelsDir, "$modelId.tflite")
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L

            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16_384)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        totalBytes += read
                    }
                }
            } ?: error("Unable to open selected model file")

            if (totalBytes <= 0L) {
                destFile.delete()
                error("Selected model file is empty")
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!expectedSha256.isNullOrBlank() && !actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                destFile.delete()
                error("Model checksum mismatch (expected $expectedSha256)")
            }

            val metadata = ModelMetadataItem(
                id = modelId,
                modelName = modelName,
                modelVersion = "local-1.0",
                modelType = modelType,
                localPath = "models/$modelId.tflite",
                fileSize = totalBytes,
                checksum = actualHash,
                isInstalled = true,
                createdAt = System.currentTimeMillis()
            )
            modelRepository.upsert(metadata)
            setRuntimeState(modelId, ModelRuntimeState.READY_UNLOADED)
            metadata
        }
    }

    override fun scheduleHttpsDownload(
        modelId: String,
        modelName: String,
        modelType: ModelType,
        httpsUrl: String,
        expectedSha256: String
    ): Result<Unit> {
        val cleanUrl = httpsUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only HTTPS model URLs are permitted"))
        }
        if (expectedSha256.trim().length != 64) {
            return Result.failure(IllegalArgumentException("A valid 64-char SHA-256 checksum is required"))
        }
        return runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setConstraints(constraints)
                .setInputData(
                    workDataOf(
                        ModelDownloadWorker.KEY_MODEL_ID to modelId,
                        ModelDownloadWorker.KEY_MODEL_NAME to modelName,
                        ModelDownloadWorker.KEY_MODEL_TYPE to modelType.name,
                        ModelDownloadWorker.KEY_HTTPS_URL to cleanUrl,
                        ModelDownloadWorker.KEY_SHA256 to expectedSha256.trim().lowercase()
                    )
                )
                .build()
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                "model_dl_$modelId",
                ExistingWorkPolicy.KEEP,
                req
            )
            Unit
        }
    }

    override suspend fun verifyModel(modelId: String): Boolean = withContext(dispatchers.io) {
        val meta = modelRepository.models.value.firstOrNull { it.id == modelId } ?: return@withContext false
        if (!meta.isInstalled) return@withContext false
        if (meta.localPath.startsWith("bundled://")) return@withContext true

        setRuntimeState(modelId, ModelRuntimeState.VERIFYING)
        val file = File(appContext.filesDir, meta.localPath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            setRuntimeState(modelId, ModelRuntimeState.NOT_INSTALLED)
            return@withContext false
        }
        val actualHash = computeSha256(file)
        val ok = meta.checksum.isBlank() || actualHash.equals(meta.checksum, ignoreCase = true)
        setRuntimeState(modelId, if (ok) ModelRuntimeState.READY_UNLOADED else ModelRuntimeState.FAILED)
        ok
    }

    suspend fun getOrLoadInterpreter(modelId: String): Result<Interpreter> = withContext(dispatchers.default) {
        loadMutex.withLock {
            loadedInterpreters[modelId]?.let { existing ->
                resetIdleTimer(modelId)
                return@withContext Result.success(existing)
            }

            if (!hasSufficientMemory()) {
                setRuntimeState(modelId, ModelRuntimeState.INCOMPATIBLE_LOW_RAM)
                return@withContext Result.failure(IllegalStateException("Insufficient free device RAM for heavy model"))
            }

            val meta = modelRepository.models.value.firstOrNull { it.id == modelId }
                ?: return@withContext Result.failure(IllegalStateException("Model metadata not found"))
            val file = File(appContext.filesDir, meta.localPath)
            if (!file.exists() || file.length() <= 0L) {
                setRuntimeState(modelId, ModelRuntimeState.NOT_INSTALLED)
                return@withContext Result.failure(IllegalStateException("Model file missing"))
            }

            setRuntimeState(modelId, ModelRuntimeState.LOADING)
            if (!verifyModel(modelId)) {
                setRuntimeState(modelId, ModelRuntimeState.FAILED)
                return@withContext Result.failure(SecurityException("Model SHA-256 verification failed"))
            }

            return@withContext runCatching {
                val options = Interpreter.Options().apply {
                    setNumThreads(2)
                }
                val interpreter = Interpreter(file, options)
                loadedInterpreters[modelId] = interpreter
                setRuntimeState(modelId, ModelRuntimeState.LOADED)
                resetIdleTimer(modelId)
                interpreter
            }.onFailure {
                setRuntimeState(modelId, ModelRuntimeState.FAILED)
            }
        }
    }

    fun getInstalledModelForType(type: ModelType): ModelMetadataItem? {
        return modelRepository.models.value.firstOrNull {
            it.modelType == type && it.isInstalled && !it.localPath.startsWith("bundled://")
        }
    }

    override suspend fun unloadModel(modelId: String) {
        loadMutex.withLock {
            idleTimers.remove(modelId)?.cancel()
            loadedInterpreters.remove(modelId)?.let { interpreter ->
                runCatching { interpreter.close() }
            }
            if (modelRepository.models.value.any { it.id == modelId && it.isInstalled }) {
                setRuntimeState(modelId, ModelRuntimeState.READY_UNLOADED)
            }
        }
    }

    override suspend fun unloadAllHeavyModels() {
        loadMutex.withLock {
            idleTimers.values.forEach { it.cancel() }
            idleTimers.clear()
            val ids = loadedInterpreters.keys.toList()
            for (id in ids) {
                loadedInterpreters.remove(id)?.let { interpreter ->
                    runCatching { interpreter.close() }
                }
                setRuntimeState(id, ModelRuntimeState.READY_UNLOADED)
            }
        }
    }

    override suspend fun deleteModel(modelId: String): Result<Unit> = withContext(dispatchers.io) {
        unloadModel(modelId)
        runCatching {
            val meta = modelRepository.models.value.firstOrNull { it.id == modelId }
            if (meta != null && !meta.localPath.startsWith("bundled://")) {
                File(appContext.filesDir, meta.localPath).delete()
                modelRepository.delete(modelId)
            }
            setRuntimeState(modelId, ModelRuntimeState.NOT_INSTALLED)
            Unit
        }
    }

    private fun resetIdleTimer(modelId: String) {
        idleTimers[modelId]?.cancel()
        idleTimers[modelId] = scope.launch {
            delay(IDLE_UNLOAD_TIMEOUT_MS)
            unloadModel(modelId)
        }
    }

    private fun hasSufficientMemory(): Boolean {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return true
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return !memInfo.lowMemory && memInfo.availMem >= MIN_AVAILABLE_RAM_BYTES
    }

    private fun setRuntimeState(modelId: String, state: ModelRuntimeState) {
        _runtimeStates.update { it + (modelId to state) }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16_384)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }

    private companion object {
        const val IDLE_UNLOAD_TIMEOUT_MS = 90_000L
        const val MIN_AVAILABLE_RAM_BYTES = 256L * 1024L * 1024L
    }
}
