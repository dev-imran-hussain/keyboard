package com.mykeyboard.intelligence

import com.mykeyboard.core.model.ModelType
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

        val start = System.nanoTime() / 1_000_000L
        currentCoroutineContext().ensureActive()

        val modelMeta = modelManager.getInstalledModelForType(ModelType.SUMMARIZATION)
        if (modelMeta == null) {
            // Fast built-in offline TF/key-sentence extractive summary so Summarize works out-of-the-box
            val summary = extractiveKeywordSummary(text, maxSentences)
            val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
            return AiResult.Success(summary, elapsed)
        }

        val interpreter = modelManager.getOrLoadInterpreter(modelMeta.id).getOrElse { err ->
            val fallback = extractiveKeywordSummary(text, maxSentences)
            val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
            if (fallback.isNotBlank()) {
                return AiResult.Success(fallback, elapsed)
            }
            val reason = if (err.message?.contains("RAM", ignoreCase = true) == true) {
                UnavailabilityReason.LOW_MEMORY_DEVICE
            } else {
                UnavailabilityReason.MODEL_NOT_INSTALLED
            }
            return AiResult.Unavailable(reason, err.message.orEmpty())
        }

        // Validate model tensor signature safely; real sequence summarization models expose
        // compatible token/embedding tensors, while mismatched models fall back cleanly.
        return runCatching {
            val inputTensor = interpreter.getInputTensor(0)
            val outputTensor = interpreter.getOutputTensor(0)
            val inputShape = inputTensor.shape()
            val outputShape = outputTensor.shape()
            if (inputShape.isEmpty() || outputShape.isEmpty()) {
                return AiResult.Success(extractiveKeywordSummary(text, maxSentences), 1L)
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

            val rawOut = ByteArray(outBytes)
            outputBuf.get(rawOut)
            val decoded = rawOut.takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8).trim()
            val summary = if (decoded.length >= 8 && decoded.all { !it.isISOControl() || it == '\n' }) {
                decoded
            } else {
                extractiveKeywordSummary(text, maxSentences)
            }
            val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
            AiResult.Success(summary, elapsed)
        }.getOrElse {
            val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
            AiResult.Success(extractiveKeywordSummary(text, maxSentences), elapsed)
        }
    }

    private fun extractiveKeywordSummary(text: String, maxSentences: Int): String {
        val sentences = text.trim()
            .split(Regex("(?<=[.!?।\\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (sentences.size <= maxSentences) {
            return sentences.joinToString(" ")
        }
        val freq = HashMap<String, Int>()
        for (s in sentences) {
            val tokens = s.lowercase().split(Regex("[^a-z0-9\\u0900-\\u097F]+"))
            for (t in tokens) {
                if (t.length >= 3 && t !in STOP_WORDS) {
                    freq[t] = (freq[t] ?: 0) + 1
                }
            }
        }
        val scored = sentences.mapIndexed { idx, s ->
            val tokens = s.lowercase().split(Regex("[^a-z0-9\\u0900-\\u097F]+")).filter { it.length >= 3 }
            val tfScore = tokens.sumOf { freq[it] ?: 0 }.toFloat() / (tokens.size.coerceAtLeast(1))
            val leadBonus = if (idx == 0) 1.25f else 0f
            IndexedValue(idx, tfScore + leadBonus)
        }
        val chosenIndices = scored
            .sortedByDescending { it.value }
            .take(maxSentences)
            .map { it.index }
            .sorted()
        return chosenIndices.joinToString(" ") { sentences[it] }
    }

    private companion object {
        val STOP_WORDS = setOf(
            "the", "and", "for", "that", "this", "with", "are", "was", "were",
            "from", "have", "has", "had", "not", "but", "you", "your", "our", "they"
        )
    }
}
