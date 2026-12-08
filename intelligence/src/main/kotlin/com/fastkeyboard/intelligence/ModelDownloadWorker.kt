package com.fastkeyboard.intelligence

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fastkeyboard.core.model.ModelMetadataItem
import com.fastkeyboard.core.model.ModelType
import com.fastkeyboard.data.coroutines.DefaultDispatcherProvider
import com.fastkeyboard.data.database.AppDatabase
import com.fastkeyboard.data.models.RoomModelRepository
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Deferrable WorkManager worker for optional user-initiated HTTPS model downloads.
 * Supports interrupted download recovery via HTTP Range headers and verifies SHA-256
 * checksums before activating the model file. Never transmits user text.
 */
class ModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(DefaultDispatcherProvider().io) {
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return@withContext Result.failure()
        val modelName = inputData.getString(KEY_MODEL_NAME) ?: modelId
        val modelTypeName = inputData.getString(KEY_MODEL_TYPE) ?: ModelType.SUMMARIZATION.name
        val httpsUrl = inputData.getString(KEY_HTTPS_URL) ?: return@withContext Result.failure()
        val expectedSha256 = inputData.getString(KEY_SHA256) ?: return@withContext Result.failure()

        if (!httpsUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure()
        }

        val modelsDir = File(applicationContext.filesDir, "models").apply { mkdirs() }
        val partFile = File(modelsDir, "$modelId.tflite.part")
        val finalFile = File(modelsDir, "$modelId.tflite")

        var connection: HttpURLConnection? = null
        try {
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            connection = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = "GET"
                if (existingBytes > 0L) {
                    setRequestProperty("Range", "bytes=$existingBytes-")
                }
            }
            val code = connection.responseCode
            val append = code == HttpURLConnection.HTTP_PARTIAL
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                return@withContext if (code in 500..599) Result.retry() else Result.failure()
            }

            connection.inputStream.use { input ->
                FileOutputStream(partFile, append).use { output ->
                    val buffer = ByteArray(16_384)
                    while (true) {
                        if (isStopped) return@withContext Result.retry()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                }
            }

            val actualHash = sha256Hex(partFile)
            if (!actualHash.equals(expectedSha256, ignoreCase = true)) {
                partFile.delete()
                return@withContext Result.failure()
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val dispatchers = DefaultDispatcherProvider()
            val db = AppDatabase.create(applicationContext)
            val repo = RoomModelRepository(applicationContext, { db }, dispatchers)
            repo.upsert(
                ModelMetadataItem(
                    id = modelId,
                    modelName = modelName,
                    modelVersion = "1.0",
                    modelType = runCatching { ModelType.valueOf(modelTypeName) }.getOrDefault(ModelType.SUMMARIZATION),
                    localPath = "models/$modelId.tflite",
                    fileSize = finalFile.length(),
                    checksum = actualHash,
                    isInstalled = true,
                    createdAt = System.currentTimeMillis()
                )
            )
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            connection?.disconnect()
        }
    }

    private fun sha256Hex(file: File): String {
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

    companion object {
        const val KEY_MODEL_ID = "model_id"
        const val KEY_MODEL_NAME = "model_name"
        const val KEY_MODEL_TYPE = "model_type"
        const val KEY_HTTPS_URL = "https_url"
        const val KEY_SHA256 = "sha256"
    }
}
