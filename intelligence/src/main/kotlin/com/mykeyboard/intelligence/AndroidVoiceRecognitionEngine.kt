package com.mykeyboard.intelligence

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.LanguageId
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/**
 * Multi-language speech recognition adapter with offline-first priority and seamless system
 * fallback when an on-device pack is missing for Hindi, Hinglish, or regional/global languages.
 */
class AndroidVoiceRecognitionEngine(
    context: Context,
    private val dispatchers: DispatcherProvider
) : VoiceRecognitionEngine {

    private val appContext = context.applicationContext
    private var activeRecognizer: SpeechRecognizer? = null

    override suspend fun isOfflineVoiceAvailable(language: LanguageId): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        } else {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        }
    }

    override fun startListening(language: LanguageId): Flow<VoiceState> {
        return startListening(language, voiceLocaleTag = null, convertToHinglish = false)
    }

    override fun startListening(
        language: LanguageId,
        voiceLocaleTag: String?,
        convertToHinglish: Boolean
    ): Flow<VoiceState> = callbackFlow {
        val resolvedLocale = resolveLocaleTag(language, voiceLocaleTag)
        val shouldConvertHinglish = convertToHinglish ||
            voiceLocaleTag.equals("hinglish", ignoreCase = true) ||
            ((voiceLocaleTag.isNullOrBlank() || voiceLocaleTag.equals("auto", ignoreCase = true)) && language == LanguageId.HINGLISH)

        fun formatRecognized(raw: String): String {
            return if (shouldConvertHinglish) DevanagariToHinglishConverter.convert(raw) else raw
        }

        var currentRecognizer: SpeechRecognizer? = null
        var receivedAnySpeech = false
        var stageIndex = 0

        // Offline-first fallback chain: on-device (selected locale) → system
        // (selected locale) → on-device en-US → system en-US. Voice keeps working
        // (in English as a last resort) instead of erroring when the selected
        // language has no offline pack and there is no network.
        val onDeviceCapable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        val systemAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)
        val stages = ArrayList<Pair<Boolean, String>>(4)
        if (onDeviceCapable) stages.add(true to resolvedLocale)
        if (systemAvailable) stages.add(false to resolvedLocale)
        if (resolvedLocale != "en-US") {
            if (onDeviceCapable) stages.add(true to "en-US")
            if (systemAvailable) stages.add(false to "en-US")
        }
        if (stages.isEmpty()) {
            trySend(VoiceState.Unavailable("No speech recognition service available on this device."))
            close()
            return@callbackFlow
        }

        fun launchRecognizer() {
            val (useOnDeviceOnly, stageLocale) = stages[stageIndex]
            val recognizer = if (useOnDeviceOnly) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
            currentRecognizer = recognizer
            activeRecognizer = recognizer

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, stageLocale)
                putExtra("android.speech.extra.LANGUAGE_PREFERENCE", stageLocale)
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, stageLocale)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, useOnDeviceOnly)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    trySend(VoiceState.Listening)
                }

                override fun onBeginningOfSpeech() {
                    receivedAnySpeech = true
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val raw = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (raw.isNotBlank()) {
                        receivedAnySpeech = true
                        trySend(VoiceState.Partial(formatRecognized(raw)))
                    }
                }

                override fun onResults(results: Bundle?) {
                    val raw = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (raw.isNotBlank()) {
                        trySend(VoiceState.Final(formatRecognized(raw)))
                    } else {
                        trySend(VoiceState.Idle)
                    }
                    close()
                }

                override fun onError(error: Int) {
                    val languageOrNetworkError =
                        error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                            error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_CLIENT ||
                            error == SpeechRecognizer.ERROR_SERVER
                    val canAdvanceStage = !receivedAnySpeech &&
                        languageOrNetworkError &&
                        stageIndex < stages.lastIndex

                    if (canAdvanceStage) {
                        runCatching { recognizer.destroy() }
                        if (activeRecognizer === recognizer) {
                            activeRecognizer = null
                        }
                        stageIndex++
                        launchRecognizer()
                        return
                    }

                    when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                            trySend(
                                VoiceState.Unavailable(
                                    "Speech pack unavailable for $resolvedLocale on this device."
                                )
                            )
                        }
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            trySend(
                                VoiceState.Unavailable(
                                    "Voice input unavailable — check network or install the offline speech pack for $resolvedLocale."
                                )
                            )
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            trySend(VoiceState.Error("Microphone permission denied."))
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            trySend(VoiceState.Idle)
                        }
                        else -> {
                            trySend(VoiceState.Error("Voice recognition stopped (code $error)."))
                        }
                    }
                    close()
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            trySend(VoiceState.Listening)
            recognizer.startListening(intent)
        }

        launchRecognizer()

        awaitClose {
            val rec = currentRecognizer
            if (rec != null) {
                runCatching { rec.stopListening() }
                runCatching { rec.destroy() }
                if (activeRecognizer === rec) {
                    activeRecognizer = null
                }
            }
        }
    }.flowOn(dispatchers.mainImmediate)

    private fun resolveLocaleTag(language: LanguageId, voiceLocaleTag: String?): String {
        val raw = voiceLocaleTag?.trim().orEmpty()
        return when {
            raw.isEmpty() || raw.equals("auto", ignoreCase = true) -> when (language) {
                LanguageId.HINDI, LanguageId.HINGLISH -> "hi-IN"
                LanguageId.ENGLISH -> "en-US"
            }
            raw.equals("hinglish", ignoreCase = true) -> "hi-IN"
            else -> raw
        }
    }

    override fun stopListening() {
        runCatching { activeRecognizer?.stopListening() }
    }
}
