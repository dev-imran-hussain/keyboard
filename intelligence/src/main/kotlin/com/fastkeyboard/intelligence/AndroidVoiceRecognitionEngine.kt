package com.fastkeyboard.intelligence

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.fastkeyboard.core.coroutines.DispatcherProvider
import com.fastkeyboard.core.model.LanguageId
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/**
 * User-initiated offline-preferring speech recognition adapter.
 * Uses SpeechRecognizer.createOnDeviceSpeechRecognizer on Android 12+ (API 31+)
 * and clearly reports when an offline speech model is missing on the device.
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

    override fun startListening(language: LanguageId): Flow<VoiceState> = callbackFlow {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        ) {
            trySend(
                VoiceState.Unavailable(
                    "On-device offline speech model is not available on this device."
                )
            )
            close()
            return@callbackFlow
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            trySend(
                VoiceState.Unavailable("No speech recognition service available on this device.")
            )
            close()
            return@callbackFlow
        }

        val recognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
        } else {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }
        activeRecognizer = recognizer

        val localeTag = when (language) {
            LanguageId.HINDI -> "hi-IN"
            LanguageId.HINGLISH,
            LanguageId.ENGLISH -> "en-US"
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                trySend(VoiceState.Listening)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) {
                    trySend(VoiceState.Partial(text))
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) {
                    trySend(VoiceState.Final(text))
                } else {
                    trySend(VoiceState.Idle)
                }
                close()
            }

            override fun onError(error: Int) {
                when (error) {
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        trySend(
                            VoiceState.Unavailable(
                                "Offline speech pack unavailable for $localeTag on this device."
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

        awaitClose {
            runCatching { recognizer.stopListening() }
            runCatching { recognizer.destroy() }
            if (activeRecognizer === recognizer) {
                activeRecognizer = null
            }
        }
    }.flowOn(dispatchers.mainImmediate)

    override fun stopListening() {
        runCatching { activeRecognizer?.stopListening() }
    }
}
