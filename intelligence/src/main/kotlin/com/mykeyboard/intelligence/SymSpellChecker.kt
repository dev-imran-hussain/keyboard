package com.mykeyboard.intelligence

import com.mykeyboard.core.model.LanguageId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Offline Symmetric-Delete + phonetic-skeleton spell checker for English with proper-noun,
 * numeric, and URL/email preservation so unknown names are not mangled.
 * Supports fast short-word AND multi-edit long-word corrections using rolling 1D Damerau-Levenshtein.
 */
class SymSpellChecker : SpellChecker {

    private val dictionarySet: Set<String> by lazy {
        PredictionLexicons.englishWords.toHashSet()
    }

    // 1-char deletion index mapping deleted-form -> candidate dictionary words
    private val deleteIndex: Map<String, List<String>> by lazy {
        val index = HashMap<String, MutableList<String>>(PredictionLexicons.englishWords.size * 6)
        for (word in PredictionLexicons.englishWords) {
            if (word.length <= 2) continue
            for (i in word.indices) {
                val deleted = word.removeRange(i, i + 1)
                index.getOrPut(deleted) { ArrayList(2) }.add(word)
            }
        }
        index
    }

    // Consonant + first-letter phonetic skeleton index for multi-edit long-word spell correction
    private val skeletonIndex: Map<String, List<String>> by lazy {
        val index = HashMap<String, MutableList<String>>(PredictionLexicons.englishWords.size)
        for (word in PredictionLexicons.englishWords) {
            if (word.length < 5) continue
            val skel = consonantSkeleton(word)
            if (skel.length >= 2) {
                index.getOrPut(skel) { ArrayList(2) }.add(word)
            }
        }
        index
    }

    // 2-char prefix buckets for rapid bounded long-word recovery (e.g. dropped vowels/suffixes)
    private val longPrefixBuckets: Map<String, List<String>> by lazy {
        PredictionLexicons.englishWords
            .filter { it.length >= 6 }
            .groupBy { it.substring(0, 2) }
    }

    private val qwertyNeighbors: Map<Char, String> = mapOf(
        'q' to "wa", 'w' to "qase", 'e' to "wsdr", 'r' to "edft", 't' to "rfgy",
        'y' to "tghu", 'u' to "yhji", 'i' to "ujko", 'o' to "iklp", 'p' to "ol",
        'a' to "qwsz", 's' to "qwedxza", 'd' to "wersfcx", 'f' to "ertdgvc", 'g' to "rtyfhvb",
        'h' to "tyugjbn", 'j' to "yuihknm", 'k' to "uiojlm", 'l' to "iopk",
        'z' to "asx", 'x' to "zsdc", 'c' to "xdfv", 'v' to "cfgb", 'b' to "vghn", 'n' to "bhjm", 'm' to "njk"
    )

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

        val exactHit = PredictionLexicons.commonEnglishTypos[lower]
        val results = LinkedHashSet<String>(maxResults)
        if (exactHit != null) {
            results.add(matchCase(word, exactHit))
            if (results.size >= maxResults) return results.toList()
        }

        // 2. Symmetric delete lookup (covers 1-delete, 1-insert, 1-sub, 1-transpose)
        val candidatePool = LinkedHashSet<String>(48)
        deleteIndex[lower]?.let { candidatePool.addAll(it) }
        for (i in lower.indices) {
            val del = lower.removeRange(i, i + 1)
            if (dictionarySet.contains(del)) {
                candidatePool.add(del)
            }
            deleteIndex[del]?.let { candidatePool.addAll(it) }
        }

        // 3. Phonetic skeleton + 2-char prefix long-word lookup when words are >= 5 chars
        val maxAllowed = if (lower.length >= 8) 3 else 2
        if (lower.length >= 5) {
            val skel = consonantSkeleton(lower)
            if (skel.length >= 2) {
                skeletonIndex[skel]?.let { candidatePool.addAll(it) }
                for (i in skel.indices) {
                    skeletonIndex[skel.removeRange(i, i + 1)]?.let { candidatePool.addAll(it) }
                }
            }
            if (lower.length >= 6) {
                val p2 = lower.substring(0, 2)
                longPrefixBuckets[p2]?.forEach { bucketWord ->
                    if (kotlin.math.abs(bucketWord.length - lower.length) <= maxAllowed) {
                        candidatePool.add(bucketWord)
                    }
                }
            }
        }

        data class ScoredCandidate(val word: String, val dist: Int, val proximityScore: Int, val freqRank: Int)
        val scored = ArrayList<ScoredCandidate>(candidatePool.size)
        for (dictWord in candidatePool) {
            if (dictWord == exactHit) continue
            currentCoroutineContext().ensureActive()
            val dist = damerauLevenshtein(lower, dictWord, maxAllowed = maxAllowed)
            if (dist in 1..maxAllowed) {
                val prox = computeProximityBias(lower, dictWord)
                val freqRank = PredictionLexicons.englishRankMap[dictWord] ?: Int.MAX_VALUE
                scored.add(ScoredCandidate(dictWord, dist, prox, freqRank))
            }
        }

        scored
            .sortedWith(
                compareBy<ScoredCandidate> { it.dist }
                    .thenBy { it.proximityScore }
                    .thenBy { it.freqRank }
            )
            .forEach { cand ->
                if (results.size < maxResults) {
                    results.add(matchCase(word, cand.word))
                }
            }

        return results.toList()
    }

    private fun consonantSkeleton(w: String): String {
        if (w.isEmpty()) return ""
        val sb = StringBuilder(w.length)
        var prev = '\u0000'
        for (i in w.indices) {
            val ch = w[i]
            if (ch !in 'a'..'z') continue
            if (i == 0 || (ch != 'a' && ch != 'e' && ch != 'i' && ch != 'o' && ch != 'u')) {
                if (ch != prev) {
                    sb.append(ch)
                    prev = ch
                }
            }
        }
        return sb.toString()
    }

    private fun computeProximityBias(typed: String, dict: String): Int {
        var bonus = 0
        if (typed.isNotEmpty() && dict.isNotEmpty()) {
            if (typed[0] == dict[0]) bonus -= 3
            if (typed.last() == dict.last()) bonus -= 2
        }
        val minLen = minOf(typed.length, dict.length)
        for (i in 0 until minLen) {
            val a = typed[i]
            val b = dict[i]
            if (a != b && qwertyNeighbors[a]?.contains(b) == true) {
                bonus -= 1
            }
        }
        return bonus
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
