package com.mykeyboard.intelligence

import com.mykeyboard.core.model.LanguageId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot

/**
 * High-speed, indexed offline word completion and n-gram (trigram + bigram + personal adaptive)
 * next-word prediction engine. Designed for < 1 ms fast-path lookup and full cancellation.
 */
class LocalPredictionEngine : PredictionEngine {

    private data class GlideVocabEntry(
        val word: String,
        val letters: String,
        val rank: Int
    )

    private val learnedWordFreq = ConcurrentHashMap<LanguageId, ConcurrentHashMap<String, Int>>()
    private val learnedBigrams = ConcurrentHashMap<LanguageId, ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>>()

    private val englishGlideVocab: List<GlideVocabEntry> by lazy {
        PredictionLexicons.englishWords.mapIndexedNotNull { rank, word ->
            val letters = normalizeAsciiLetters(word)
            if (letters.length >= 2) GlideVocabEntry(word, letters, rank) else null
        }
    }
    private val hinglishGlideVocab: List<GlideVocabEntry> by lazy {
        (PredictionLexicons.hinglishWords + PredictionLexicons.englishWords)
            .distinct()
            .mapIndexedNotNull { rank, word ->
                val letters = normalizeAsciiLetters(word)
                if (letters.length >= 2) GlideVocabEntry(word, letters, rank) else null
            }
    }

    private fun normalizeAsciiLetters(word: String): String {
        val sb = StringBuilder(word.length)
        for (i in word.indices) {
            val c = word[i].lowercaseChar()
            if (c in 'a'..'z') sb.append(c)
        }
        return sb.toString()
    }

    private val englishBuckets: Map<Char, List<String>> by lazy {
        (PredictionLexicons.englishWords + PredictionLexicons.hinglishWords)
            .distinct()
            .groupBy { it.first().lowercaseChar() }
    }
    private val hindiBuckets: Map<Char, List<String>> by lazy {
        PredictionLexicons.hindiWords.groupBy { it.first() }
    }
    private val hinglishBuckets: Map<Char, List<String>> by lazy {
        (PredictionLexicons.hinglishWords + PredictionLexicons.englishWords)
            .distinct()
            .groupBy { it.first().lowercaseChar() }
    }

    override suspend fun predictNextWords(
        previousWords: List<String>,
        language: LanguageId,
        maxResults: Int
    ): List<SuggestionCandidate> {
        if (maxResults <= 0) return emptyList()
        currentCoroutineContext().ensureActive()

        val cleanedPrev = previousWords
            .map { normalizeToken(it, language) }
            .filter { it.isNotEmpty() }
            .takeLast(2)

        val lastWord = cleanedPrev.lastOrNull().orEmpty()
        val twoWordKey = if (cleanedPrev.size == 2) "${cleanedPrev[0]} ${cleanedPrev[1]}" else ""

        val merged = LinkedHashSet<String>(maxResults * 2)

        // 1. Personal learned bigram from user's typing history (privacy-gated at commit time)
        if (lastWord.isNotEmpty()) {
            val personalNext = learnedBigrams[language]?.get(lastWord)
            if (!personalNext.isNullOrEmpty()) {
                personalNext.entries
                    .sortedByDescending { it.value }
                    .take(maxResults)
                    .forEach { merged.add(it.key) }
            }
        }

        // 2. Built-in 2-word trigram context match
        if (merged.size < maxResults && twoWordKey.isNotEmpty()) {
            val trigramHits = when (language) {
                LanguageId.ENGLISH -> PredictionLexicons.englishTrigrams[twoWordKey]
                LanguageId.HINDI -> PredictionLexicons.hindiTrigrams[twoWordKey]
                LanguageId.HINGLISH ->
                    PredictionLexicons.hinglishTrigrams[twoWordKey]
                        ?: PredictionLexicons.englishTrigrams[twoWordKey]
            }
            trigramHits?.forEach { if (merged.size < maxResults) merged.add(it) }
        }

        // 3. Built-in bigram fallback
        if (merged.size < maxResults && lastWord.isNotEmpty()) {
            val bigramHits = when (language) {
                LanguageId.ENGLISH -> PredictionLexicons.englishBigrams[lastWord]
                LanguageId.HINDI -> PredictionLexicons.hindiBigrams[lastWord]
                LanguageId.HINGLISH ->
                    PredictionLexicons.hinglishBigrams[lastWord]
                        ?: PredictionLexicons.englishBigrams[lastWord]
            }
            bigramHits?.forEach { if (merged.size < maxResults) merged.add(it) }
        }

        // 4. Personal frequently-used words keep the bar relevant even when the
        // built-in context is silent (names, terms, and phrases you type often).
        if (merged.size < maxResults) {
            val personalTop = learnedWordFreq[language]?.entries
                ?.sortedByDescending { it.value }
                ?.map { it.key }
                .orEmpty()
            for (word in personalTop) {
                if (merged.size >= maxResults) break
                merged.add(word)
            }
        }

        // 5. Sentence starters / top frequent fallback
        if (merged.size < maxResults && lastWord.isEmpty()) {
            val starters = when (language) {
                LanguageId.ENGLISH -> PredictionLexicons.englishStarters
                LanguageId.HINDI -> PredictionLexicons.hindiStarters
                LanguageId.HINGLISH -> PredictionLexicons.hinglishStarters
            }
            starters.forEach { if (merged.size < maxResults) merged.add(it) }
        }

        // 6. Frequent fallback even after unknown previous words so bar stays helpful
        if (merged.size < maxResults) {
            val fallback = when (language) {
                LanguageId.ENGLISH -> PredictionLexicons.englishStarters
                LanguageId.HINDI -> PredictionLexicons.hindiStarters
                LanguageId.HINGLISH -> PredictionLexicons.hinglishStarters
            }
            fallback.forEach { if (merged.size < maxResults) merged.add(it) }
        }

        return merged.take(maxResults).mapIndexed { idx, word ->
            SuggestionCandidate(text = word, score = 110f - idx * 10f)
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
        val firstCh = trimmed.first()
        val preserveAllCaps = trimmed.length >= 2 && trimmed.all { it.isUpperCase() }
        val preserveTitleCase = !preserveAllCaps && firstCh.isUpperCase()

        fun formatMatch(candidate: String): String {
            if (language == LanguageId.HINDI) return candidate
            return when {
                preserveAllCaps -> candidate.uppercase()
                preserveTitleCase -> candidate.replaceFirstChar { it.uppercase() }
                else -> candidate
            }
        }

        val matches = ArrayList<SuggestionCandidate>(maxResults)
        val seen = HashSet<String>(maxResults * 2)
        var personalCount = 0

        // 1. Personal learned words matching prefix (highest relevance for user vocabulary)
        val personalMap = learnedWordFreq[language]
        if (!personalMap.isNullOrEmpty()) {
            val personalHits = personalMap.entries
                .asSequence()
                .filter { (w, _) ->
                    val target = if (language == LanguageId.HINDI) trimmed else lower
                    w.startsWith(target) && w.length >= target.length
                }
                .sortedByDescending { it.value }
                .take(maxResults)
            for ((word, freq) in personalHits) {
                val formatted = formatMatch(word)
                if (seen.add(formatted)) {
                    matches.add(SuggestionCandidate(text = formatted, score = 120f + freq.coerceAtMost(30)))
                    personalCount++
                    if (matches.size >= maxResults) return matches
                }
            }
        }

        // 2. O(bucket) indexed built-in lexicon scan
        val bucket = when (language) {
            LanguageId.ENGLISH -> englishBuckets[firstCh.lowercaseChar()].orEmpty()
            LanguageId.HINDI -> hindiBuckets[firstCh].orEmpty()
            LanguageId.HINGLISH -> hinglishBuckets[firstCh.lowercaseChar()].orEmpty()
        }

        val targetPrefix = if (language == LanguageId.HINDI) trimmed else lower
        var firstLongExtra: String? = null
        for (i in bucket.indices) {
            if (i % 64 == 0) currentCoroutineContext().ensureActive()
            val candidate = bucket[i]
            if (candidate.startsWith(targetPrefix)) {
                val formatted = formatMatch(candidate)
                if (matches.size < maxResults) {
                    if (seen.add(formatted)) {
                        matches.add(SuggestionCandidate(text = formatted, score = 95f - matches.size * 5f))
                    }
                } else if (
                    targetPrefix.length >= 2 &&
                    firstLongExtra == null &&
                    candidate.length >= 7 &&
                    matches.none { it.text.length >= 7 } &&
                    !seen.contains(formatted)
                ) {
                    firstLongExtra = formatted
                    break
                } else if (targetPrefix.length < 2 || matches.any { it.text.length >= 7 }) {
                    break
                }
            }
        }
        // Promote a lexicon exact match (the user already typed the full word),
        // but never ahead of personal learned words.
        val exactIdx = matches.indexOfFirst {
            it.text.equals(targetPrefix, ignoreCase = language != LanguageId.HINDI)
        }
        if (exactIdx >= personalCount) {
            val exact = matches.removeAt(exactIdx)
            matches.add(personalCount, exact.copy(score = exact.score + 200f))
        }
        // Surface at least one long word alongside short completions when prefix >= 2
        if (firstLongExtra != null && matches.size >= 3) {
            val lastIdx = matches.lastIndex
            matches[lastIdx] = SuggestionCandidate(text = firstLongExtra, score = matches[lastIdx].score - 1f)
        }
        return matches
    }

    override suspend fun predictGlideWords(
        swipedChars: String,
        keyPath: List<Pair<Float, Float>>,
        keyCenters: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float,
        language: LanguageId,
        maxResults: Int
    ): List<SuggestionCandidate> {
        if (maxResults <= 0 || keyPath.isEmpty() || keyCenters.isEmpty() || language == LanguageId.HINDI) {
            return emptyList()
        }
        currentCoroutineContext().ensureActive()

        val sampledPath = downsamplePath(keyPath, MAX_GLIDE_PATH_POINTS)
        val unitPx = keyWidthPx.coerceAtLeast(16f)
        val startPt = sampledPath.first()
        val endPt = sampledPath.last()
        val cleanSwiped = swipedChars.lowercase().filter { it in 'a'..'z' }
        val firstSwiped = cleanSwiped.firstOrNull()
        val lastSwiped = cleanSwiped.lastOrNull()

        val baseEntries: List<GlideVocabEntry> = when (language) {
            LanguageId.ENGLISH -> englishGlideVocab
            LanguageId.HINGLISH -> hinglishGlideVocab
            LanguageId.HINDI -> emptyList()
        }
        val learned = learnedWordFreq[language]

        data class ScoredWord(val word: String, val cost: Float)
        val scored = ArrayList<ScoredWord>(24)
        val seenLearned = if (learned.isNullOrEmpty()) null else HashSet<String>(learned.size * 2)

        fun scoreEntry(word: String, letters: String, rank: Int) {
            val firstCenter = keyCenters[letters[0]] ?: return
            val lastCenter = keyCenters[letters[letters.lastIndex]] ?: return
            val startDist = hypot(startPt.first - firstCenter.first, startPt.second - firstCenter.second) / unitPx
            val endDist = hypot(endPt.first - lastCenter.first, endPt.second - lastCenter.second) / unitPx
            if (startDist > 1.75f || endDist > 1.75f) return

            // Monotonic character-to-path alignment
            var pIdx = 0
            var sumDist = 0f
            var prevChar = '\u0000'
            var alignedOk = true
            for (i in letters.indices) {
                val c = letters[i]
                val center = keyCenters[c]
                if (center == null) {
                    alignedOk = false
                    break
                }
                if (c == prevChar) {
                    val samePt = sampledPath[pIdx.coerceAtMost(sampledPath.lastIndex)]
                    val d = hypot(samePt.first - center.first, samePt.second - center.second) / unitPx
                    sumDist += d * 0.65f
                    continue
                }
                prevChar = c
                var bestJ = pIdx
                var bestScore = Float.MAX_VALUE
                for (j in pIdx until sampledPath.size) {
                    val pt = sampledPath[j]
                    val d = hypot(pt.first - center.first, pt.second - center.second) / unitPx
                    val stepCost = d + (j - pIdx) * 0.025f
                    if (stepCost < bestScore) {
                        bestScore = stepCost
                        bestJ = j
                    }
                }
                val bestPt = sampledPath[bestJ]
                val rawD = hypot(bestPt.first - center.first, bestPt.second - center.second) / unitPx
                if (rawD > 2.25f) {
                    alignedOk = false
                    break
                }
                sumDist += rawD
                pIdx = bestJ
            }
            if (!alignedOk) return

            val avgSpatial = sumDist / letters.length
            if (avgSpatial > 1.35f) return

            // Ensure interior trajectory waypoints aren't wildly outside the candidate's letters
            var waypointPenalty = 0f
            if (sampledPath.size >= 4) {
                val q1 = sampledPath.size / 4
                val q2 = sampledPath.size / 2
                val q3 = (sampledPath.size * 3) / 4
                for (pass in 0..2) {
                    val pt = sampledPath[when (pass) { 0 -> q1; 1 -> q2; else -> q3 }]
                    var minLetterDist = Float.MAX_VALUE
                    for (i in letters.indices) {
                        val kc = keyCenters[letters[i]] ?: continue
                        val d = hypot(pt.first - kc.first, pt.second - kc.second) / unitPx
                        if (d < minLetterDist) minLetterDist = d
                    }
                    if (minLetterDist > 1.65f) {
                        waypointPenalty += (minLetterDist - 1.65f) * 0.55f
                    }
                }
            }

            val anchorBonus =
                (if (firstSwiped != null && letters[0] == firstSwiped) 0.28f else 0f) +
                    (if (lastSwiped != null && letters[letters.lastIndex] == lastSwiped) 0.28f else 0f)
            val subseqBonus = if (cleanSwiped.isNotEmpty() && isCharSubsequence(letters, cleanSwiped)) 0.24f else 0f
            val learnedCount = learned?.get(word) ?: 0
            val freqBonus = (0.36f / (1f + rank * 0.025f)) + (learnedCount * 0.05f).coerceAtMost(0.30f)

            val totalCost = avgSpatial +
                startDist * 0.42f +
                endDist * 0.42f +
                waypointPenalty -
                anchorBonus -
                subseqBonus -
                freqBonus

            scored.add(ScoredWord(word, totalCost))
        }

        if (!learned.isNullOrEmpty() && seenLearned != null) {
            learned.entries.sortedByDescending { it.value }.forEachIndexed { idx, (word, _) ->
                val letters = normalizeAsciiLetters(word)
                if (letters.length >= 2 && seenLearned.add(word)) {
                    scoreEntry(word, letters, idx)
                }
            }
        }
        for (i in baseEntries.indices) {
            val entry = baseEntries[i]
            if (seenLearned == null || seenLearned.add(entry.word)) {
                scoreEntry(entry.word, entry.letters, entry.rank + (seenLearned?.size ?: 0))
            }
        }

        if (scored.isEmpty()) return emptyList()
        scored.sortBy { it.cost }
        val result = ArrayList<SuggestionCandidate>(maxResults)
        for (i in 0 until minOf(maxResults, scored.size)) {
            val item = scored[i]
            val confidence = (1f / (1f + item.cost.coerceAtLeast(0f))).coerceIn(0.15f, 0.99f)
            result.add(SuggestionCandidate(item.word, confidence))
        }
        return result
    }

    private fun downsamplePath(points: List<Pair<Float, Float>>, maxPts: Int): List<Pair<Float, Float>> {
        if (points.size <= maxPts) return points
        val out = ArrayList<Pair<Float, Float>>(maxPts)
        val lastIdx = points.lastIndex
        for (i in 0 until maxPts) {
            val idx = ((i.toFloat() / (maxPts - 1)) * lastIdx).toInt().coerceIn(0, lastIdx)
            out.add(points[idx])
        }
        return out
    }

    private fun isCharSubsequence(word: String, swiped: String): Boolean {
        var wi = 0
        var si = 0
        while (wi < word.length && si < swiped.length) {
            if (word[wi] == swiped[si]) wi++
            si++
        }
        return wi == word.length
    }

    override fun recordCommittedWord(
        previousWord: String?,
        committedWord: String,
        language: LanguageId
    ) {
        val cleanWord = normalizeToken(committedWord, language)
        if (cleanWord.length < 2 || cleanWord.length > 28) return
        if (cleanWord.any { it.isDigit() || it == '@' || it == '/' || it == ':' }) return
        val hasDevanagari = cleanWord.any { it in '\u0900'..'\u097F' }
        if (language == LanguageId.HINDI && !hasDevanagari) return
        if (language != LanguageId.HINDI && hasDevanagari) return

        val freqMap = learnedWordFreq.getOrPut(language) { ConcurrentHashMap() }
        if (freqMap.size >= MAX_LEARNED_WORDS && !freqMap.containsKey(cleanWord)) {
            pruneSmallestEntry(freqMap)
        }
        freqMap.merge(cleanWord, 1) { old, inc -> (old + inc).coerceAtMost(10_000) }

        val cleanPrev = previousWord?.let { normalizeToken(it, language) }.orEmpty()
        if (cleanPrev.length >= 2 && cleanPrev.length <= 28) {
            val langBigrams = learnedBigrams.getOrPut(language) { ConcurrentHashMap() }
            if (langBigrams.size >= MAX_LEARNED_BIGRAMS && !langBigrams.containsKey(cleanPrev)) {
                langBigrams.keys.firstOrNull()?.let { langBigrams.remove(it) }
            }
            val nextMap = langBigrams.getOrPut(cleanPrev) { ConcurrentHashMap() }
            if (nextMap.size >= MAX_NEXT_PER_WORD && !nextMap.containsKey(cleanWord)) {
                pruneSmallestEntry(nextMap)
            }
            nextMap.merge(cleanWord, 1) { old, inc -> (old + inc).coerceAtMost(10_000) }
        }
    }

    override fun clearLearnedHistory() {
        learnedWordFreq.clear()
        learnedBigrams.clear()
    }

    override fun cancelPendingPrediction() = Unit

    private fun normalizeToken(raw: String, language: LanguageId): String {
        val trimmed = raw.trim().trim('.', ',', '!', '?', ':', ';', '"', '(', ')', '[', ']')
        return if (language == LanguageId.HINDI) trimmed else trimmed.lowercase()
    }

    private fun pruneSmallestEntry(map: ConcurrentHashMap<String, Int>) {
        var minKey: String? = null
        var minVal = Int.MAX_VALUE
        for ((k, v) in map) {
            if (v < minVal) {
                minVal = v
                minKey = k
            }
        }
        if (minKey != null) {
            map.remove(minKey)
        }
    }

    private companion object {
        const val MAX_LEARNED_WORDS = 300
        const val MAX_LEARNED_BIGRAMS = 400
        const val MAX_NEXT_PER_WORD = 8
        const val MAX_GLIDE_PATH_POINTS = 36
    }
}
