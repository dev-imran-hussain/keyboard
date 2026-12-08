package com.mykeyboard.intelligence

import com.mykeyboard.core.model.LanguageId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalIntelligenceTest {

    private val predictionEngine = LocalPredictionEngine()
    private val spellChecker = SymSpellChecker()

    @Test
    fun `prediction engine completes prefixes across English, Hindi, and Hinglish`() = runTest {
        val en = predictionEngine.getCompletions("morn", LanguageId.ENGLISH, maxResults = 3)
        assertTrue(en.any { it.text == "morning" })

        val enTitle = predictionEngine.getCompletions("Morn", LanguageId.ENGLISH, maxResults = 3)
        assertTrue(enTitle.any { it.text == "Morning" })

        val hi = predictionEngine.getCompletions("नम", LanguageId.HINDI, maxResults = 3)
        assertTrue(hi.any { it.text == "नमस्ते" })

        val hinglish = predictionEngine.getCompletions("dhanya", LanguageId.HINGLISH, maxResults = 3)
        assertTrue(hinglish.any { it.text == "dhanyawad" })
    }

    @Test
    fun `prediction engine predicts next words using language-aware bigrams`() = runTest {
        val enNext = predictionEngine.predictNextWords(listOf("good"), LanguageId.ENGLISH, maxResults = 3)
        assertEquals(listOf("morning", "night", "luck"), enNext.map { it.text })

        val hiNext = predictionEngine.predictNextWords(listOf("आप"), LanguageId.HINDI, maxResults = 3)
        assertEquals("कैसे", hiNext.first().text)

        val hinglishNext = predictionEngine.predictNextWords(listOf("kaise"), LanguageId.HINGLISH, maxResults = 3)
        assertEquals("ho", hinglishNext.first().text)
    }

    @Test
    fun `symspell corrects misspellings while preserving proper nouns and special tokens`() = runTest {
        assertTrue(spellChecker.checkSpelling("morning", LanguageId.ENGLISH))
        assertFalse(spellChecker.checkSpelling("mroning", LanguageId.ENGLISH))

        val teh = spellChecker.getCorrections("teh", LanguageId.ENGLISH)
        assertEquals("the", teh.first())

        val recieve = spellChecker.getCorrections("recieve", LanguageId.ENGLISH)
        assertEquals("receive", recieve.first())

        val symSpellEdit = spellChecker.getCorrections("keybord", LanguageId.ENGLISH)
        assertTrue(symSpellEdit.contains("keyboard"))

        // Unknown mid-sentence capitalized proper noun must NOT be corrected
        val properNoun = spellChecker.getCorrections("Rahul", LanguageId.ENGLISH, isMidSentenceCapitalized = true)
        assertTrue(properNoun.isEmpty())

        // Numeric/email tokens skipped
        assertTrue(spellChecker.getCorrections("v2", LanguageId.ENGLISH).isEmpty())
        assertTrue(spellChecker.getCorrections("a@b.com", LanguageId.ENGLISH).isEmpty())
    }

    @Test
    fun `offline prediction and spell-check sustain fast-path latency budget`() = runTest {
        // Warm up lexicons
        predictionEngine.getCompletions("morn", LanguageId.ENGLISH, 3)
        spellChecker.getCorrections("teh", LanguageId.ENGLISH)

        val startNs = System.nanoTime()
        repeat(200) {
            predictionEngine.getCompletions("hel", LanguageId.ENGLISH, 3)
            predictionEngine.predictNextWords(listOf("good"), LanguageId.ENGLISH, 3)
            spellChecker.getCorrections("keybord", LanguageId.ENGLISH)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgPerBatchMs = elapsedMs / 200.0
        assertTrue("Average offline intelligence batch took ${avgPerBatchMs}ms (expected < 10ms)", avgPerBatchMs < 10.0)
    }

    @Test
    fun `trigram context, adaptive user learning, and punctuation trimming work accurately`() = runTest {
        val tri = predictionEngine.predictNextWords(listOf("how", "are"), LanguageId.ENGLISH, maxResults = 3)
        assertEquals("you", tri.first().text)

        val hiTri = predictionEngine.predictNextWords(listOf("मैं", "ठीक"), LanguageId.HINDI, maxResults = 3)
        assertEquals("हूँ", hiTri.first().text)

        // Adaptive learner boosts user phrases & custom words, then clears cleanly
        predictionEngine.recordCommittedWord("customprev", "superfast", LanguageId.ENGLISH)
        predictionEngine.recordCommittedWord("customprev", "superfast", LanguageId.ENGLISH)
        val learnedComp = predictionEngine.getCompletions("super", LanguageId.ENGLISH, maxResults = 3)
        assertEquals("superfast", learnedComp.first().text)
        val learnedNext = predictionEngine.predictNextWords(listOf("customprev!"), LanguageId.ENGLISH, maxResults = 3)
        assertEquals("superfast", learnedNext.first().text)

        predictionEngine.clearLearnedHistory()
        val afterClear = predictionEngine.getCompletions("superfast", LanguageId.ENGLISH, maxResults = 3)
        assertTrue(afterClear.none { it.text == "superfast" })
    }
}
