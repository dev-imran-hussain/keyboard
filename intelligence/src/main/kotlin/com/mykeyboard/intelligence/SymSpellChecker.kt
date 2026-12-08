package com.mykeyboard.intelligence

import com.mykeyboard.core.model.LanguageId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Offline Symmetric-Delete spell checker for English with proper-noun,
 * numeric, and URL/email preservation so unknown names are not mangled.
 * Uses rolling 1D IntArray rows for low-GC Damerau-Levenshtein scoring.
 */
class SymSpellChecker : SpellChecker {

    private val dictionarySet: Set<String> by lazy {
        PredictionLexicons.englishWords.toHashSet()
    }

    // 1-char deletion index mapping deleted-form -> candidate dictionary words
    private val deleteIndex: Map<String, List<String>> by lazy {
        val index = HashMap<String, MutableList<String>>(PredictionLexicons.englishWords.size * 5)
        for (word in PredictionLexicons.englishWords) {
            if (word.length <= 2) continue
            for (i in word.indices) {
                val deleted = word.removeRange(i, i + 1)
                index.getOrPut(deleted) { ArrayList(2) }.add(word)
            }
        }
        index
    }

    override suspend fun checkSpelling(word: String, language: LanguageId): Boolean {
        if (language != LanguageId.ENGLISH) return true
        if (shouldSkipWord(word, isMidSentenceCapitalized = false)) return true
        return dictionarySet.contains(word.lowercase())
    }

    override fun getExactTypo(word: String, language: LanguageId): String? {
        if (language != LanguageId.ENGLISH || shouldSkipWord(word, isMidSentenceCapitalized = false)) {
            return null
        }
        val hit = PredictionLexicons.commonEnglishTypos[word.lowercase()] ?: return null
        return matchCase(word, hit)
    }

    override suspend fun getCorrections(
        word: String,
        language: LanguageId,
        isMidSentenceCapitalized: Boolean,
        maxResults: Int
    ): List<String> {
        if (language != LanguageId.ENGLISH || maxResults <= 0) return emptyList()
        if (shouldSkipWord(word, isMidSentenceCapitalized)) return emptyList()

        val lower = word.lowercase()
        if (dictionarySet.contains(lower)) return emptyList()

        currentCoroutineContext().ensureActive()

        // 1. Direct common typo hit
        PredictionLexicons.commonEnglishTypos[lower]?.let { hit ->
            return listOf(matchCase(word, hit))
        }

        // 2. Symmetric delete lookup (covers 1-delete, 1-insert, 1-sub, 1-transpose)
        val candidatePool = LinkedHashSet<String>()
        deleteIndex[lower]?.let { candidatePool.addAll(it) }
        for (i in lower.indices) {
            val del = lower.removeRange(i, i + 1)
            if (dictionarySet.contains(del)) {
                candidatePool.add(del)
            }
            deleteIndex[del]?.let { candidatePool.addAll(it) }
        }

        val scored = ArrayList<Triple<String, Int, Int>>(candidatePool.size)
        for (dictWord in candidatePool) {
            currentCoroutineContext().ensureActive()
            val dist = damerauLevenshtein(lower, dictWord, maxAllowed = 2)
            if (dist in 1..2) {
                val freqRank = PredictionLexicons.englishRankMap[dictWord] ?: Int.MAX_VALUE
                scored.add(Triple(dictWord, dist, freqRank))
            }
        }

        return scored
            .sortedWith(compareBy<Triple<String, Int, Int>> { it.second }.thenBy { it.third })
            .take(maxResults)
            .map { matchCase(word, it.first) }
    }

    private fun shouldSkipWord(word: String, isMidSentenceCapitalized: Boolean): Boolean {
        if (word.length <= 1) return true
        if (isMidSentenceCapitalized && word.first().isUpperCase()) return true
        for (ch in word) {
            if (ch.isDigit() || ch == '@' || ch == '/' || ch == '_' || ch == '.') {
                return true
            }
        }
        return false
    }

    private fun matchCase(original: String, suggestion: String): String {
        if (original.isEmpty() || suggestion.isEmpty()) return suggestion
        return when {
            original.all { it.isUpperCase() } -> suggestion.uppercase()
            original.first().isUpperCase() -> suggestion.replaceFirstChar { it.uppercase() }
            else -> suggestion
        }
    }

    private fun damerauLevenshtein(a: String, b: String, maxAllowed: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > maxAllowed) return maxAllowed + 1
        val n = a.length
        val m = b.length
        var prevPrev = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)

        for (i in 1..n) {
            curr[0] = i
            var rowMin = i
            val aPrev = a[i - 1]
            for (j in 1..m) {
                val cost = if (aPrev == b[j - 1]) 0 else 1
                var best = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + cost
                )
                if (i > 1 && j > 1 && aPrev == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, prevPrev[j - 2] + 1)
                }
                curr[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxAllowed) return maxAllowed + 1
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[m]
    }
}
