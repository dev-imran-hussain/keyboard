package com.fastkeyboard.language

import java.text.Normalizer

/**
 * Offline hybrid Hinglish -> Devanagari transliteration engine combining:
 * 1) Fast frequency-ordered lexicon & prefix lookup
 * 2) Rule-based phonetic beam-search transducer for OOV words, names, and slang
 */
class OfflineTransliterationEngine : TransliterationEngine {

    private data class BeamState(
        val text: StringBuilder,
        val afterConsonant: Boolean,
        val score: Float
    )

    private data class PhoneticRule(
        val roman: String,
        val outputs: List<Pair<String, Float>>
    )

    override suspend fun transliterate(
        romanWord: String,
        maxCandidates: Int
    ): List<TransliterationCandidate> {
        val cleaned = romanWord.trim().lowercase().filter { it in 'a'..'z' }
        if (cleaned.isEmpty() || maxCandidates <= 0) return emptyList()

        val results = LinkedHashMap<String, Float>()

        // 1. Exact lexicon hits (highest confidence)
        HinglishLexicon.entries[cleaned]?.forEachIndexed { idx, devanagari ->
            val score = 100f - idx * 5f
            results[devanagari] = maxOf(results[devanagari] ?: Float.NEGATIVE_INFINITY, score)
        }

        // 2. Prefix lexicon hits when user is mid-word (>= 3 chars)
        if (cleaned.length >= 3 && results.size < maxCandidates) {
            for (key in HinglishLexicon.sortedKeys) {
                if (key.startsWith(cleaned) && key != cleaned) {
                    val primary = HinglishLexicon.entries[key]?.firstOrNull() ?: continue
                    val penalty = (key.length - cleaned.length) * 3f
                    val score = 70f - penalty
                    results[primary] = maxOf(results[primary] ?: Float.NEGATIVE_INFINITY, score)
                    if (results.size >= maxCandidates + 2) break
                }
            }
        }

        // 3. Phonetic beam-search transducer for OOV words and alternates
        val phonetic = runPhoneticBeamSearch(cleaned, beamWidth = 5)
        for (candidate in phonetic) {
            val existing = results[candidate.text]
            if (existing == null || candidate.score > existing) {
                results[candidate.text] = candidate.score
            }
        }

        return results.entries
            .sortedByDescending { it.value }
            .take(maxCandidates)
            .map { TransliterationCandidate(text = it.key, score = it.value) }
    }

    private fun runPhoneticBeamSearch(word: String, beamWidth: Int): List<TransliterationCandidate> {
        var beams = listOf(BeamState(StringBuilder(), afterConsonant = false, score = 50f))
        var index = 0

        while (index < word.length) {
            val nextBeams = ArrayList<BeamState>()
            val remaining = word.substring(index)

            // Try multi-char and single-char consonant rules first (longest match)
            val consonantMatch = CONSONANT_RULES.firstOrNull { remaining.startsWith(it.roman) }
            val vowelMatch = VOWEL_RULES.firstOrNull { remaining.startsWith(it.roman) }

            val matchedConsonant = consonantMatch != null &&
                (vowelMatch == null || consonantMatch.roman.length >= vowelMatch.roman.length)

            if (matchedConsonant && consonantMatch != null) {
                val isAtWordEnd = index + consonantMatch.roman.length == word.length
                for (beam in beams) {
                    for ((glyph, delta) in consonantMatch.outputs) {
                        val sb = StringBuilder(beam.text)
                        if (beam.afterConsonant) {
                            // Special nasalization option when 'n' or 'm' precedes a consonant
                            if ((consonantMatch.roman == "n" || consonantMatch.roman == "m") && !isAtWordEnd) {
                                // Emit anusvara directly on preceding syllable instead of virama cluster
                                val nasalSb = StringBuilder(beam.text).append('\u0902')
                                nextBeams.add(
                                    BeamState(nasalSb, afterConsonant = false, score = beam.score + delta + 1.5f)
                                )
                            }
                            sb.append('\u094D') // Virama for consonant cluster
                        }
                        if (isAtWordEnd && (consonantMatch.roman == "n" || consonantMatch.roman == "m") && !beam.afterConsonant) {
                            // Option for trailing nasalization when preceded by vowel (handled via afterConsonant=false)
                            nextBeams.add(
                                BeamState(StringBuilder(beam.text).append('\u0902'), afterConsonant = false, score = beam.score + delta - 1f)
                            )
                        }
                        sb.append(glyph)
                        nextBeams.add(BeamState(sb, afterConsonant = true, score = beam.score + delta))
                    }
                }
                index += consonantMatch.roman.length
            } else if (vowelMatch != null) {
                val isAtWordStart = index == 0
                val isAtWordEnd = index + vowelMatch.roman.length == word.length
                for (beam in beams) {
                    if (beam.afterConsonant) {
                        for ((matra, delta) in vowelMatch.matras(isAtWordEnd)) {
                            val sb = StringBuilder(beam.text).append(matra)
                            nextBeams.add(BeamState(sb, afterConsonant = false, score = beam.score + delta))
                        }
                    } else {
                        for ((indep, delta) in vowelMatch.independents(isAtWordStart)) {
                            val sb = StringBuilder(beam.text).append(indep)
                            nextBeams.add(BeamState(sb, afterConsonant = false, score = beam.score + delta))
                        }
                    }
                }
                index += vowelMatch.roman.length
            } else {
                // Unknown char passthrough
                val ch = word[index]
                for (beam in beams) {
                    nextBeams.add(
                        BeamState(StringBuilder(beam.text).append(ch), afterConsonant = false, score = beam.score - 5f)
                    )
                }
                index++
            }

            beams = nextBeams
                .distinctBy { it.text.toString() to it.afterConsonant }
                .sortedByDescending { it.score }
                .take(beamWidth)
        }

        return beams
            .map {
                val nfc = Normalizer.normalize(it.text.toString(), Normalizer.Form.NFC)
                TransliterationCandidate(text = nfc, score = it.score)
            }
            .distinctBy { it.text }
            .sortedByDescending { it.score }
    }

    private data class VowelRule(
        val roman: String,
        private val initialForms: List<Pair<String, Float>>,
        private val matraForms: List<Pair<String, Float>>,
        private val endMatraForms: List<Pair<String, Float>> = matraForms
    ) {
        fun independents(isStart: Boolean): List<Pair<String, Float>> = initialForms
        fun matras(isEnd: Boolean): List<Pair<String, Float>> = if (isEnd) endMatraForms else matraForms
    }

    private companion object {
        // Ordered longest-match first
        val CONSONANT_RULES = listOf(
            PhoneticRule("ksh", listOf("क्ष" to 2f)),
            PhoneticRule("gya", listOf("ज्ञा" to 1.5f)),
            PhoneticRule("gy", listOf("ज्ञ" to 1.5f)),
            PhoneticRule("shr", listOf("श्र" to 1.5f)),
            PhoneticRule("chh", listOf("छ" to 1.5f)),
            PhoneticRule("kh", listOf("ख" to 1.5f, "ख़" to 0.5f)),
            PhoneticRule("gh", listOf("घ" to 1.5f)),
            PhoneticRule("ch", listOf("च" to 1.5f)),
            PhoneticRule("jh", listOf("झ" to 1.5f)),
            PhoneticRule("th", listOf("थ" to 1.5f, "ठ" to 1.0f)),
            PhoneticRule("dh", listOf("ध" to 1.5f, "ढ" to 1.0f)),
            PhoneticRule("ph", listOf("फ" to 1.5f, "फ़" to 0.8f)),
            PhoneticRule("bh", listOf("भ" to 1.5f)),
            PhoneticRule("sh", listOf("श" to 1.5f, "ष" to 0.8f)),
            PhoneticRule("k", listOf("क" to 1.2f)),
            PhoneticRule("q", listOf("क" to 1.0f, "क़" to 0.8f)),
            PhoneticRule("g", listOf("ग" to 1.2f)),
            PhoneticRule("j", listOf("ज" to 1.2f, "ज़" to 0.6f)),
            PhoneticRule("z", listOf("ज़" to 1.3f, "ज" to 0.7f)),
            PhoneticRule("t", listOf("त" to 1.2f, "ट" to 0.9f)),
            PhoneticRule("d", listOf("द" to 1.2f, "ड" to 0.9f)),
            PhoneticRule("n", listOf("न" to 1.2f, "ण" to 0.4f)),
            PhoneticRule("p", listOf("प" to 1.2f)),
            PhoneticRule("f", listOf("फ़" to 1.2f, "फ" to 0.9f)),
            PhoneticRule("b", listOf("ब" to 1.2f)),
            PhoneticRule("m", listOf("म" to 1.2f)),
            PhoneticRule("y", listOf("य" to 1.2f)),
            PhoneticRule("r", listOf("र" to 1.2f)),
            PhoneticRule("l", listOf("ल" to 1.2f)),
            PhoneticRule("v", listOf("व" to 1.2f)),
            PhoneticRule("w", listOf("व" to 1.2f)),
            PhoneticRule("s", listOf("स" to 1.2f)),
            PhoneticRule("h", listOf("ह" to 1.2f)),
            PhoneticRule("c", listOf("क" to 0.8f, "स" to 0.6f)),
            PhoneticRule("x", listOf("क्स" to 0.9f))
        )

        val VOWEL_RULES = listOf(
            VowelRule("aa", listOf("आ" to 1.5f), listOf("ा" to 1.6f)),
            VowelRule("ee", listOf("ई" to 1.5f), listOf("ी" to 1.6f)),
            VowelRule("ii", listOf("ई" to 1.4f), listOf("ी" to 1.5f)),
            VowelRule("oo", listOf("ऊ" to 1.5f), listOf("ू" to 1.6f)),
            VowelRule("uu", listOf("ऊ" to 1.4f), listOf("ू" to 1.5f)),
            VowelRule("ai", listOf("ऐ" to 1.5f), listOf("ै" to 1.6f)),
            VowelRule("au", listOf("औ" to 1.5f), listOf("ौ" to 1.6f)),
            VowelRule("ou", listOf("औ" to 1.3f), listOf("ौ" to 1.4f)),
            VowelRule("ri", listOf("ऋ" to 1.2f, "रि" to 1.0f), listOf("ृ" to 1.1f, "रि" to 1.0f)),
            VowelRule(
                roman = "a",
                initialForms = listOf("अ" to 1.2f, "आ" to 0.7f),
                matraForms = listOf("" to 1.4f, "ा" to 0.9f),
                endMatraForms = listOf("ा" to 1.3f, "" to 1.0f)
            ),
            VowelRule("i", listOf("इ" to 1.2f, "ई" to 0.7f), listOf("ि" to 1.3f, "ी" to 0.9f)),
            VowelRule("u", listOf("उ" to 1.2f, "ऊ" to 0.7f), listOf("ु" to 1.3f, "ू" to 0.9f)),
            VowelRule("e", listOf("ए" to 1.3f), listOf("े" to 1.4f)),
            VowelRule("o", listOf("ओ" to 1.3f), listOf("ो" to 1.4f))
        )
    }
}
