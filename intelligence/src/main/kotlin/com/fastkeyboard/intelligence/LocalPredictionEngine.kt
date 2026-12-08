package com.fastkeyboard.intelligence

import com.fastkeyboard.core.model.LanguageId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Lightweight offline word completion and bigram next-word prediction engine.
 * Designed for < 5 ms latency off the main thread and full coroutine cancellation.
 */
class LocalPredictionEngine : PredictionEngine {

    override suspend fun predictNextWords(
        previousWords: List<String>,
        language: LanguageId,
        maxResults: Int
    ): List<SuggestionCandidate> {
        if (maxResults <= 0) return emptyList()
        currentCoroutineContext().ensureActive()

        val lastWord = previousWords.lastOrNull()?.trim()
        val candidates = when (language) {
            LanguageId.ENGLISH -> {
                val normalized = lastWord?.lowercase().orEmpty()
                PredictionLexicons.englishBigrams[normalized]
                    ?: PredictionLexicons.englishStarters
            }
            LanguageId.HINDI -> {
                PredictionLexicons.hindiBigrams[lastWord.orEmpty()]
                    ?: PredictionLexicons.hindiStarters
            }
            LanguageId.HINGLISH -> {
                val normalized = lastWord?.lowercase().orEmpty()
                PredictionLexicons.hinglishBigrams[normalized]
                    ?: PredictionLexicons.englishBigrams[normalized]
                    ?: PredictionLexicons.hinglishStarters
            }
        }

        return candidates.take(maxResults).mapIndexed { idx, word ->
            SuggestionCandidate(text = word, score = 100f - idx * 10f)
        }
    }

    override suspend fun getCompletions(
        prefix: String,
        language: LanguageId,
        maxResults: Int
    ): List<SuggestionCandidate> {
        if (prefix.isBlank() || maxResults <= 0) return emptyList()
        currentCoroutineContext().ensureActive()

        val trimmed = prefix.trim()
        val lower = trimmed.lowercase()
        val preserveTitleCase = trimmed.first().isUpperCase()

        val vocab = when (language) {
            LanguageId.ENGLISH -> PredictionLexicons.englishWords
            LanguageId.HINDI -> PredictionLexicons.hindiWords
            LanguageId.HINGLISH -> PredictionLexicons.hinglishWords + PredictionLexicons.englishWords
        }

        val matches = ArrayList<SuggestionCandidate>(maxResults)
        for (i in vocab.indices) {
            if (i % 64 == 0) currentCoroutineContext().ensureActive()
            val candidate = vocab[i]
            val matchesPrefix = if (language == LanguageId.HINDI) {
                candidate.startsWith(trimmed)
            } else {
                candidate.startsWith(lower)
            }
            if (matchesPrefix) {
                val formatted = if (preserveTitleCase && language != LanguageId.HINDI) {
                    candidate.replaceFirstChar { it.uppercase() }
                } else {
                    candidate
                }
                if (matches.none { it.text == formatted }) {
                    matches.add(SuggestionCandidate(text = formatted, score = 90f - matches.size * 5f))
                    if (matches.size >= maxResults) break
                }
            }
        }
        return matches
    }

    override fun cancelPendingPrediction() = Unit
}
