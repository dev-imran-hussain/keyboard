package com.mykeyboard.intelligence

import com.mykeyboard.core.model.LanguageId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Offline deterministic grammar & sentence-structure analyzer for English and
 * basic whitespace/punctuation hygiene across Hindi/Hinglish.
 * Preserves original meaning and always returns suggestions rather than auto-rewriting.
 */
class OfflineGrammarAndSentenceEngine : GrammarEngine, SentenceCorrectionEngine {

    override suspend fun checkGrammar(
        text: String,
        language: LanguageId,
        enabled: Boolean,
        privacyAllowed: Boolean
    ): AiResult<GrammarAnalysis> {
        if (!enabled) return AiResult.Unavailable(UnavailabilityReason.FEATURE_DISABLED)
        if (!privacyAllowed) return AiResult.Unavailable(UnavailabilityReason.PRIVACY_RESTRICTED)
        if (text.isBlank()) return AiResult.Unavailable(UnavailabilityReason.EMPTY_INPUT)

        val start = System.nanoTime() / 1_000_000L
        currentCoroutineContext().ensureActive()

        val issues = ArrayList<GrammarIssue>()
        var working = text

        // 1. Collapse repeated whitespace
        val multiSpaceRegex = Regex(" {2,}")
        if (multiSpaceRegex.containsMatchIn(working)) {
            val match = multiSpaceRegex.find(working)
            if (match != null) {
                issues.add(
                    GrammarIssue(
                        startIndex = match.range.first,
                        endIndex = match.range.last + 1,
                        message = "Extra consecutive spaces",
                        replacement = " "
                    )
                )
            }
            working = working.replace(multiSpaceRegex, " ").trim()
        }

        // 1b. Remove space before punctuation & add space after comma/period when needed
        val spaceBeforePunct = Regex("\\s+([,.!?;:])")
        if (spaceBeforePunct.containsMatchIn(working)) {
            working = working.replace(spaceBeforePunct, "$1")
            issues.add(
                GrammarIssue(
                    startIndex = 0,
                    endIndex = working.length,
                    message = "Removed extra space before punctuation",
                    replacement = working
                )
            )
        }
        val missingSpaceAfterPunct = Regex("([,;:])([A-Za-z])")
        if (missingSpaceAfterPunct.containsMatchIn(working)) {
            working = working.replace(missingSpaceAfterPunct, "$1 $2")
            issues.add(
                GrammarIssue(
                    startIndex = 0,
                    endIndex = working.length,
                    message = "Added space after punctuation",
                    replacement = working
                )
            )
        }

        if (language == LanguageId.ENGLISH || language == LanguageId.HINGLISH) {
            // 2. Repeated consecutive duplicate word ("the the" -> "the")
            val dupWordRegex = Regex("\\b([A-Za-z]+)\\s+\\1\\b", RegexOption.IGNORE_CASE)
            dupWordRegex.findAll(working).forEach { m ->
                issues.add(
                    GrammarIssue(
                        startIndex = m.range.first,
                        endIndex = m.range.last + 1,
                        message = "Repeated word \"${m.groupValues[1]}\"",
                        replacement = m.groupValues[1]
                    )
                )
            }
            working = working.replace(dupWordRegex) { it.groupValues[1] }

            // 3. Standalone lowercase pronoun "i" -> "I"
            val lowercaseIRegex = Regex("\\bi\\b")
            if (lowercaseIRegex.containsMatchIn(working)) {
                issues.add(
                    GrammarIssue(
                        startIndex = 0,
                        endIndex = working.length,
                        message = "Capitalize personal pronoun \"I\"",
                        replacement = "I"
                    )
                )
                working = working.replace(lowercaseIRegex, "I")
            }

            // 4. Common missing apostrophes in contractions
            for ((plain, contracted) in CONTRACTION_FIXES) {
                val regex = Regex("\\b$plain\\b", RegexOption.IGNORE_CASE)
                if (regex.containsMatchIn(working)) {
                    issues.add(
                        GrammarIssue(
                            startIndex = 0,
                            endIndex = working.length,
                            message = "Missing apostrophe in \"$plain\" -> \"$contracted\"",
                            replacement = contracted
                        )
                    )
                    working = working.replace(regex) { match ->
                        preserveLeadingCase(match.value, contracted)
                    }
                }
            }

            // 5. Common subject-verb agreement mistakes
            for ((wrong, right, explanation) in SUBJECT_VERB_FIXES) {
                val regex = Regex("\\b$wrong\\b", RegexOption.IGNORE_CASE)
                if (regex.containsMatchIn(working)) {
                    issues.add(
                        GrammarIssue(
                            startIndex = 0,
                            endIndex = working.length,
                            message = explanation,
                            replacement = right
                        )
                    )
                    working = working.replace(regex) { match ->
                        preserveLeadingCase(match.value, right)
                    }
                }
            }

            // 6. Article a/an before vowel-initial words
            val aBeforeVowel = Regex("\\ba\\s+([aeiou][a-z]*)\\b", RegexOption.IGNORE_CASE)
            aBeforeVowel.findAll(working).forEach { m ->
                val noun = m.groupValues[1]
                if (!VOWEL_A_EXCEPTIONS.any { noun.lowercase().startsWith(it) }) {
                    val fixed = if (m.value.first().isUpperCase()) "An $noun" else "an $noun"
                    issues.add(
                        GrammarIssue(
                            startIndex = m.range.first,
                            endIndex = m.range.last + 1,
                            message = "Use \"an\" before vowel sound \"$noun\"",
                            replacement = fixed
                        )
                    )
                }
            }
            working = working.replace(aBeforeVowel) { m ->
                val noun = m.groupValues[1]
                if (VOWEL_A_EXCEPTIONS.any { noun.lowercase().startsWith(it) }) {
                    m.value
                } else if (m.value.first().isUpperCase()) {
                    "An $noun"
                } else {
                    "an $noun"
                }
            }
        }

        // 7. Sentence-initial capitalization
        if (working.isNotEmpty() && working.first().isLowerCase()) {
            val capitalized = working.replaceFirstChar { it.uppercase() }
            issues.add(
                GrammarIssue(
                    startIndex = 0,
                    endIndex = 1,
                    message = "Capitalize start of sentence",
                    replacement = capitalized.take(1)
                )
            )
            working = capitalized
        }

        val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
        return AiResult.Success(
            value = GrammarAnalysis(original = text, corrected = working, issues = issues),
            latencyMs = elapsed
        )
    }

    override suspend fun correctSentence(
        text: String,
        language: LanguageId,
        enabled: Boolean,
        privacyAllowed: Boolean
    ): AiResult<SentenceCorrection> {
        if (!enabled) return AiResult.Unavailable(UnavailabilityReason.FEATURE_DISABLED)
        if (!privacyAllowed) return AiResult.Unavailable(UnavailabilityReason.PRIVACY_RESTRICTED)
        if (text.isBlank()) return AiResult.Unavailable(UnavailabilityReason.EMPTY_INPUT)

        val start = System.nanoTime() / 1_000_000L
        val grammarRes = checkGrammar(
            text = text,
            language = language,
            enabled = true,
            privacyAllowed = true
        )
        return when (grammarRes) {
            is AiResult.Unavailable -> grammarRes
            is AiResult.Error -> grammarRes
            is AiResult.Success -> {
                var refined = grammarRes.value.corrected.trim()
                val notes = grammarRes.value.issues.map { it.message }.toMutableList()

                // Polish common chat shorthand into clean formal phrasing
                for ((shorthand, formal) in CHAT_POLISH_REPLACEMENTS) {
                    val regex = Regex("\\b$shorthand\\b", RegexOption.IGNORE_CASE)
                    if (regex.containsMatchIn(refined)) {
                        refined = refined.replace(regex) { m -> preserveLeadingCase(m.value, formal) }
                        notes.add("Expanded shorthand \"$shorthand\" → \"$formal\"")
                    }
                }

                // Collapse repeated punctuation like ".." or "!!" -> "." / "!"
                val dupPunct = Regex("([,.!?;:])\\1+")
                if (dupPunct.containsMatchIn(refined)) {
                    refined = refined.replace(dupPunct, "$1")
                }

                // Capitalize after terminal punctuation (. ! ?)
                val afterPunct = Regex("([.!?]\\s+)([a-z])")
                if (afterPunct.containsMatchIn(refined)) {
                    refined = refined.replace(afterPunct) { m ->
                        m.groupValues[1] + m.groupValues[2].uppercase()
                    }
                    notes.add("Capitalized sentence after punctuation")
                }

                // Append terminal punctuation for multi-word sentences lacking it
                val wordCount = refined.split(Regex("\\s+")).count { it.isNotBlank() }
                val lastChar = refined.lastOrNull()
                if (wordCount >= 3 && (lastChar == null || lastChar !in charArrayOf('.', '!', '?', '।'))) {
                    val punct = if (language == LanguageId.HINDI) "।" else "."
                    refined += punct
                    notes.add("Added sentence-ending punctuation")
                }

                val elapsed = ((System.nanoTime() / 1_000_000L) - start).coerceAtLeast(0L)
                AiResult.Success(
                    value = SentenceCorrection(
                        original = text,
                        corrected = refined,
                        notes = notes.distinct()
                    ),
                    latencyMs = elapsed
                )
            }
        }
    }

    private fun preserveLeadingCase(original: String, target: String): String {
        if (original.isEmpty() || target.isEmpty()) return target
        return if (original.first().isUpperCase()) {
            target.replaceFirstChar { it.uppercase() }
        } else {
            target
        }
    }

    private companion object {
        val CONTRACTION_FIXES = listOf(
            "im" to "I'm",
            "ive" to "I've",
            "youre" to "you're",
            "theyre" to "they're",
            "thats" to "that's",
            "whats" to "what's",
            "dont" to "don't",
            "cant" to "can't",
            "wont" to "won't",
            "didnt" to "didn't",
            "isnt" to "isn't",
            "arent" to "aren't",
            "wasnt" to "wasn't",
            "werent" to "weren't",
            "havent" to "haven't",
            "hasnt" to "hasn't",
            "doesnt" to "doesn't",
            "shouldnt" to "shouldn't",
            "couldnt" to "couldn't",
            "wouldnt" to "wouldn't"
        )

        val CHAT_POLISH_REPLACEMENTS = listOf(
            "u" to "you",
            "ur" to "your",
            "pls" to "please",
            "plz" to "please",
            "thx" to "thanks",
            "ty" to "thank you",
            "bcz" to "because",
            "cuz" to "because",
            "msg" to "message"
        )

        val SUBJECT_VERB_FIXES = listOf(
            Triple("he don't", "he doesn't", "Use \"doesn't\" with singular subject \"he\""),
            Triple("she don't", "she doesn't", "Use \"doesn't\" with singular subject \"she\""),
            Triple("it don't", "it doesn't", "Use \"doesn't\" with singular subject \"it\""),
            Triple("they is", "they are", "Use \"are\" with plural subject \"they\""),
            Triple("we is", "we are", "Use \"are\" with plural subject \"we\""),
            Triple("you was", "you were", "Use \"were\" with \"you\""),
            Triple("i has", "I have", "Use \"have\" with \"I\"")
        )

        val VOWEL_A_EXCEPTIONS = listOf("uni", "use", "eur", "one", "once")
    }
}
