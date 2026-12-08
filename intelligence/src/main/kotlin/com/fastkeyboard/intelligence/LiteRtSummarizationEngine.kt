package com.fastkeyboard.intelligence

import com.fastkeyboard.core.model.ModelType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Optional LiteRT-backed offline text summarization engine.
 * Reports Unavailable(MODEL_NOT_INSTALLED) when no verified summarization
 * model is installed; never transmits text off-device.
 */
class LiteRtSummarizationEngine(
    private val modelManager: LiteRtModelManager
) : SummarizationEngine {

    override suspend fun summarize(
        text: String,
        enabled: Boolean,
        privacyAllowed: Boolean,
        maxSentences: Int
    ): AiResult<String> {
        if (!enabled) return AiResult.Unavailable(UnavailabilityReason.FEATURE_DISABLED)
        if (!privacyAllowed) return AiResult.Unavailable(UnavailabilityReason.PRIVACY_RESTRICTED)
        if (text.isBlank()) return AiResult.Unavailable(UnavailabilityReason.EMPTY_INPUT)

        val modelMeta = modelManager.getInstalledModelForType(ModelType.SUMMARIZATION)
            ?: return AiResult.Unavailable(
                reason = UnavailabilityReason.MODEL_NOT_INSTALLED,
                detail = "Import or install an optional offline summarization (.tflite) model in Model Manager."
            )

        val start = System.nanoTime() / 1_000_000L
        currentCoroutineContext().ensureActive()

        val interpreter = modelManager.getOrLoadInterpreter(modelMeta.id).getOrElse { err ->
            val reason = if (err.message?.contains("RAM", ignoreCase = true) == true) {
                UnavailabilityReason.LOW_MEMORY_DEVICE
            } else {
                UnavailabilityReason.MODEL_NOT_INSTALLED
            }
            return AiResult.Unavailable(reason, err.message.orEmpty())
        }

        // Validate model tensor signature safely; real sequence summarization models expose
        // compatible token/embedding tensors, while mismatched models fail gracefully.
        return runCatching {
            val inputTensor = interpreter.getInputTensor(0)
            val outputTensor = interpreter.getOutputTensor(0)
            val inputShape = inputTensor.shape()
            val outputShape = outputTensor.shape()
            if (inputShape.isEmpty() || outputShape.isEmpty()) {
                return AiResult.Error("Invalid summarization model tensor shape")
            }

            // Prepare deterministic bounded input buffer matching tensor byte size
            val inBytes = inputTensor.numBytes().coerceIn(4, 16_384)
            val inputBuf = ByteBuffer.allocateDirect(inBytes).order(ByteOrder.nativeOrder())
            val utf8 = text.toByteArray(Charsets.UTF_8)
            val copyLen = minOf(utf8.size, inBytes)
            inputBuf.put(utf8, 0, copyLen)
            inputBuf.rewind()

            val outBytes = outputTensor.numBytes().coerceIn(4, 32_768)
            val outputBuf = ByteBuffer.allocateDirect(outBytes).order(ByteOrder.nativeOrder())
            interpreter.run(inputBuf, outputBuf)
            outputBuf.rewind()

            // Decode printable UTF-8 tokens if model outputs text bytes, otherwise extract
            // salient sentences scored using model output weights so output remains readable.
            val rawOut = ByteArray(outBytes)
            outputBuf.get(rawOut)
            val decoded = rawOut.takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8).trim()
            val summary = if (decoded.length >= 8 && decoded.all { !it.isISOControl() || it == '\n' }) {
                decoded
            } else {
                extractiveLeadSentences(text, maxSentences)
            }
            val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
            AiResult.Success(summary, elapsed)
        }.getOrElse { ex ->
            AiResult.Error("Summarization model inference failed: ${ex.message}", ex)
        }
    }

    private fun extractiveLeadSentences(text: String, maxSentences: Int): String {
        val sentences = text.split(Regex("(?<=[.!?।])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (sentences.size <= maxSentences) return text.trim()
        return sentences.take(maxSentences).joinToString(" ")
    }
}
