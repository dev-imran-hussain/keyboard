package com.fastkeyboard.intelligence

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google ML Kit On-Device Translation adapter.
 * Strictly requires offline models to be downloaded by the user beforehand;
 * never initiates silent background downloads during typing.
 */
class MlKitTranslationEngine : TranslationEngine {

    private val modelManager: RemoteModelManager by lazy {
        RemoteModelManager.getInstance()
    }

    private val supportedOptions = listOf(
        TranslateLanguage.ENGLISH to "English",
        TranslateLanguage.HINDI to "Hindi (हिन्दी)",
        TranslateLanguage.BENGALI to "Bengali (বাংলা)",
        TranslateLanguage.MARATHI to "Marathi (मराठी)",
        TranslateLanguage.TAMIL to "Tamil (தமிழ்)",
        TranslateLanguage.TELUGU to "Telugu (తెలుగు)",
        TranslateLanguage.GUJARATI to "Gujarati (ગુજરાતી)",
        TranslateLanguage.URDU to "Urdu (اردو)"
    )

    override suspend fun getSupportedLanguages(): List<TranslationLanguageOption> {
        return supportedOptions.map { (code, name) ->
            val downloaded = runCatching { isLanguageDownloaded(code) }.getOrDefault(false)
            TranslationLanguageOption(code = code, displayName = name, isDownloaded = downloaded)
        }
    }

    override suspend fun isPairDownloaded(sourceCode: String, targetCode: String): Boolean {
        val srcOk = isLanguageDownloaded(sourceCode)
        val tgtOk = isLanguageDownloaded(targetCode)
        return srcOk && tgtOk
    }

    override suspend fun downloadLanguage(languageCode: String, wifiOnly: Boolean): Result<Unit> {
        return runCatching {
            val model = TranslateRemoteModel.Builder(languageCode).build()
            val conditions = DownloadConditions.Builder().apply {
                if (wifiOnly) requireWifi()
            }.build()
            modelManager.download(model, conditions).awaitResult()
            Unit
        }
    }

    override suspend fun deleteLanguage(languageCode: String): Result<Unit> {
        return runCatching {
            val model = TranslateRemoteModel.Builder(languageCode).build()
            modelManager.deleteDownloadedModel(model).awaitResult()
            Unit
        }
    }

    override suspend fun translate(
        text: String,
        sourceCode: String,
        targetCode: String,
        enabled: Boolean,
        privacyAllowed: Boolean
    ): AiResult<String> {
        if (!enabled) return AiResult.Unavailable(UnavailabilityReason.FEATURE_DISABLED)
        if (!privacyAllowed) return AiResult.Unavailable(UnavailabilityReason.PRIVACY_RESTRICTED)
        if (text.isBlank()) return AiResult.Unavailable(UnavailabilityReason.EMPTY_INPUT)
        if (sourceCode == targetCode) return AiResult.Success(text, 0L)

        val pairReady = runCatching { isPairDownloaded(sourceCode, targetCode) }.getOrDefault(false)
        if (!pairReady) {
            return AiResult.Unavailable(
                reason = UnavailabilityReason.MODEL_NOT_INSTALLED,
                detail = "Download offline translation packs for $sourceCode -> $targetCode in Model Manager."
            )
        }

        val start = System.nanoTime() / 1_000_000L
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build()
        val translator = Translation.getClient(options)

        return try {
            val translated = translator.translate(text).awaitResult()
            val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
            AiResult.Success(translated, elapsed)
        } catch (ex: Exception) {
            AiResult.Error("Offline translation failed: ${ex.message}", ex)
        } finally {
            runCatching { translator.close() }
        }
    }

    private suspend fun isLanguageDownloaded(code: String): Boolean {
        val model = TranslateRemoteModel.Builder(code).build()
        return modelManager.isModelDownloaded(model).awaitResult()
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { ex ->
            if (cont.isActive) cont.resumeWithException(ex)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
