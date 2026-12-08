package com.mykeyboard.intelligence

import com.mykeyboard.core.model.LanguageId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

/**
 * High-speed, indexed offline word completion and n-gram (trigram + bigram + personal adaptive)
 * next-word prediction engine. Designed for < 1 ms fast-path lookup and full cancellation.
 */
class LocalPredictionEngine : PredictionEngine {

    private val learnedWordFreq = ConcurrentHashMap<LanguageId, ConcurrentHashMap<String, Int>>()
    private val learnedBigrams = ConcurrentHashMap<LanguageId, ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>>()

    private val englishBuckets: Map<Char, List<String>> by lazy {
        PredictionLexicons.englishWords.groupBy { it.first().lowercaseChar() }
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

        // 4. Sentence starters / top frequent fallback
        if (merged.size < maxResults && lastWord.isEmpty()) {
            val starters = when (language) {
                LanguageId.ENGLISH -> PredictionLexicons.englishStarters
                LanguageId.HINDI -> PredictionLexicons.hindiStarters
                LanguageId.HINGLISH -> PredictionLexicons.hinglishStarters
            }
            starters.forEach { if (merged.size < maxResults) merged.add(it) }
        }

        // 5. Frequent fallback even after unknown previous words so bar stays helpful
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
        for (i in bucket.indices) {
            if (i % 64 == 0) currentCoroutineContext().ensureActive()
            val candidate = bucket[i]
            if (candidate.startsWith(targetPrefix)) {
                val formatted = formatMatch(candidate)
                if (seen.add(formatted)) {
                    matches.add(SuggestionCandidate(text = formatted, score = 95f - matches.size * 5f))
                    if (matches.size >= maxResults) break
                }
            }
        }
        return matches
    }

    override fun recordCommittedWord(
        previousWord: String?,
        committedWord: String,
        language: LanguageId
    ) {
        val cleanWord = normalizeToken(committedWord, language)
        if (cleanWord.length < 2 || cleanWord.length > 28) return
        if (cleanWord.any { it.isDigit() || it == '@' || it == '/' || it == ':' }) return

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
    }
}
