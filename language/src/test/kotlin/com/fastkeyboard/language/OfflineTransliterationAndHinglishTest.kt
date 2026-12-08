package com.fastkeyboard.language

import com.fastkeyboard.core.model.LanguageId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineTransliterationAndHinglishTest {

    private val transliterator = OfflineTransliterationEngine()

    @Test
    fun `transliterates namaste and common Hinglish lexicon words`() = runTest {
        val namaste = transliterator.transliterate("namaste", maxCandidates = 3)
        assertEquals("नमस्ते", namaste.first().text)

        val hai = transliterator.transliterate("hai", maxCandidates = 3)
        assertTrue(hai.any { it.text == "है" })
        assertTrue(hai.any { it.text == "हैं" })

        val dhanyawad = transliterator.transliterate("dhanyawad", maxCandidates = 3)
        assertEquals("धन्यवाद", dhanyawad.first().text)
    }

    @Test
    fun `transliterates OOV words via phonetic beam search`() = runTest {
        val kavita = transliterator.transliterate("kavita", maxCandidates = 3)
        assertTrue(kavita.any { it.text == "कविता" })

        val kshama = transliterator.transliterate("kshama", maxCandidates = 3)
        assertTrue(kshama.any { it.text == "क्षमा" || it.text == "क्षम" })
    }

    @Test
    fun `hinglish engine manages composing buffer and respects autoConvertOnSpace flag`() = runTest {
        val manualEngine = HinglishEngine(transliterator, autoConvertOnSpace = false)
        val r1 = manualEngine.processCharacter("n", "")
        assertTrue(r1.isComposingActive)
        assertEquals("n", r1.composingText)

        val suggestionsManual = manualEngine.getSuggestions("namaste", maxResults = 3)
        assertEquals("namaste", suggestionsManual.first().text)
        assertFalse(suggestionsManual.first().isTransliteration)
        assertTrue(suggestionsManual.any { it.text == "नमस्ते" && it.isTransliteration })

        val autoEngine = HinglishEngine(transliterator, autoConvertOnSpace = true)
        val suggestionsAuto = autoEngine.getSuggestions("namaste", maxResults = 3)
        assertEquals("नमस्ते", suggestionsAuto.first().text)
        assertTrue(suggestionsAuto.first().isTransliteration)
        assertTrue(suggestionsAuto.first().isPrimary)

        val back = manualEngine.processBackspace("nam")
        assertEquals("na", back.composingText)
        assertTrue(back.isComposingActive)
    }

    @Test
    fun `advisory language detector distinguishes script and hinglish`() {
        assertEquals(LanguageId.HINDI, LanguageDetector.detectAdvisoryLanguage("नमस्ते भारत"))
        assertEquals(LanguageId.HINGLISH, LanguageDetector.detectAdvisoryLanguage("namaste kaise ho"))
        assertEquals(LanguageId.ENGLISH, LanguageDetector.detectAdvisoryLanguage("hello world meeting"))
    }
}
