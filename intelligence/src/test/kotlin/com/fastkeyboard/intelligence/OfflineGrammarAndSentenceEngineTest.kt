package com.fastkeyboard.intelligence

import com.fastkeyboard.core.model.LanguageId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineGrammarAndSentenceEngineTest {

    private val engine = OfflineGrammarAndSentenceEngine()

    @Test
    fun `grammar engine fixes pronoun, contractions, duplicates, and a vs an`() = runTest {
        val result = engine.checkGrammar(
            text = "i  dont  eat a apple from the the basket",
            language = LanguageId.ENGLISH,
            enabled = true,
            privacyAllowed = true
        )

        assertTrue(result is AiResult.Success)
        val analysis = (result as AiResult.Success).value
        assertEquals("I don't eat an apple from the basket", analysis.corrected)
        assertTrue(analysis.issues.isNotEmpty())
    }

    @Test
    fun `grammar engine fixes common subject verb mismatches`() = runTest {
        val result = engine.checkGrammar(
            text = "he don't know they is ready",
            language = LanguageId.ENGLISH,
            enabled = true,
            privacyAllowed = true
        )

        assertTrue(result is AiResult.Success)
        val analysis = (result as AiResult.Success).value
        assertEquals("He doesn't know they are ready", analysis.corrected)
    }

    @Test
    fun `sentence correction capitalizes and adds terminal punctuation`() = runTest {
        val result = engine.correctSentence(
            text = "we are going to the meeting. please send updates",
            language = LanguageId.ENGLISH,
            enabled = true,
            privacyAllowed = true
        )

        assertTrue(result is AiResult.Success)
        val correction = (result as AiResult.Success).value
        assertEquals("We are going to the meeting. Please send updates.", correction.corrected)
    }

    @Test
    fun `respects disabled toggle, privacy restriction, and empty text`() = runTest {
        val disabled = engine.checkGrammar("hello", LanguageId.ENGLISH, enabled = false, privacyAllowed = true)
        assertEquals(UnavailabilityReason.FEATURE_DISABLED, (disabled as AiResult.Unavailable).reason)

        val privateField = engine.correctSentence("hello", LanguageId.ENGLISH, enabled = true, privacyAllowed = false)
        assertEquals(UnavailabilityReason.PRIVACY_RESTRICTED, (privateField as AiResult.Unavailable).reason)

        val empty = engine.checkGrammar("   ", LanguageId.ENGLISH, enabled = true, privacyAllowed = true)
        assertEquals(UnavailabilityReason.EMPTY_INPUT, (empty as AiResult.Unavailable).reason)
    }
}
