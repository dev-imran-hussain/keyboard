package com.fastkeyboard.language

import com.fastkeyboard.core.model.LanguageId

/**
 * Lightweight advisory script & Hinglish intent detector.
 * Used only to rank bilingual suggestions; never forces unexpected layout switches.
 */
object LanguageDetector {

    fun detectAdvisoryLanguage(sample: String): LanguageId {
        if (sample.isBlank()) return LanguageId.ENGLISH
        var devanagariCount = 0
        var latinCount = 0
        for (ch in sample) {
            when {
                ch in '\u0900'..'\u097F' -> devanagariCount++
                ch in 'a'..'z' || ch in 'A'..'Z' -> latinCount++
            }
        }
        if (devanagariCount > 0 && devanagariCount >= latinCount) {
            return LanguageId.HINDI
        }
        val tokens = sample.lowercase()
            .split(Regex("[^a-z]+"))
            .filter { it.isNotEmpty() }
        if (tokens.isNotEmpty()) {
            val hinglishHits = tokens.count { HinglishLexicon.entries.containsKey(it) }
            if (hinglishHits > 0 && hinglishHits * 2 >= tokens.size) {
                return LanguageId.HINGLISH
            }
        }
        return LanguageId.ENGLISH
    }
}
