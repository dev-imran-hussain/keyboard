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

    @Test
    fun `english includes hinglish completions while hindi stays strictly devanagari`() = runTest {
        val enHinglish = predictionEngine.getCompletions("dhanya", LanguageId.ENGLISH, maxResults = 3)
        assertTrue(enHinglish.any { it.text == "dhanyawad" })

        val hiStrictLatin = predictionEngine.getCompletions("morn", LanguageId.HINDI, maxResults = 3)
        assertTrue(hiStrictLatin.isEmpty())

        val hiDevanagari = predictionEngine.getCompletions("नम", LanguageId.HINDI, maxResults = 3)
        assertTrue(hiDevanagari.isNotEmpty() && hiDevanagari.all { cand -> cand.text.any { it in '\u0900'..'\u097F' } })
    }

    @Test
    fun `predictGlideWords decodes offline qwerty swipe traces accurately`() = runTest {
        val row1 = "qwertyuiop"
        val row2 = "asdfghjkl"
        val row3 = "zxcvbnm"
        val keyWidth = 100f
        val centers = buildMap<Char, Pair<Float, Float>> {
            row1.forEachIndexed { i, c -> put(c, (i + 0.5f) * keyWidth to 50f) }
            row2.forEachIndexed { i, c -> put(c, (i + 1.0f) * keyWidth to 150f) }
            row3.forEachIndexed { i, c -> put(c, (i + 2.0f) * keyWidth to 250f) }
        }

        // Simulate noisy swipe path h -> e -> u -> l -> o ("hello")
        val h = centers.getValue('h')
        val e = centers.getValue('e')
        val l = centers.getValue('l')
        val o = centers.getValue('o')
        val traceHello = listOf(
            h,
            (h.first + e.first) / 2f to (h.second + e.second) / 2f,
            e,
            (e.first + l.first) / 2f to (e.second + l.second) / 2f,
            l,
            (l.first + o.first) / 2f to (l.second + o.second) / 2f,
            o
        )
        val helloResults = predictionEngine.predictGlideWords(
            swipedChars = "hejko",
            keyPath = traceHello,
            keyCenters = centers,
            keyWidthPx = keyWidth,
            language = LanguageId.ENGLISH,
            maxResults = 4
        )
        assertTrue("Expected 'hello' in glide results: ${helloResults.map { it.text }}", helloResults.any { it.text == "hello" })
        assertEquals("hello", helloResults.first().text)

        // Hindi glide stays disabled (empty) as Devanagari syllables aren't single QWERTY paths
        val hindiResults = predictionEngine.predictGlideWords(
            swipedChars = "hello",
            keyPath = traceHello,
            keyCenters = centers,
            keyWidthPx = keyWidth,
            language = LanguageId.HINDI,
            maxResults = 4
        )
        assertTrue(hindiResults.isEmpty())
    }

    @Test
    fun `offline grammar and sentence rewrite polish punctuation and shorthand accurately`() = runTest {
        val grammar = OfflineGrammarAndSentenceEngine()
        val gRes = grammar.checkGrammar(
            text = "im going to office ,pls wait!!",
            language = LanguageId.ENGLISH,
            enabled = true,
            privacyAllowed = true
        )
        assertTrue(gRes is AiResult.Success)
        val gSuccess = gRes as AiResult.Success
        assertTrue(gSuccess.value.corrected.startsWith("I'm going to office,"))

        val rewriteRes = grammar.correctSentence(
            text = "u pls send msg bcz im late",
            language = LanguageId.ENGLISH,
            enabled = true,
            privacyAllowed = true
        )
        assertTrue(rewriteRes is AiResult.Success)
        val rSuccess = rewriteRes as AiResult.Success
        assertTrue(rSuccess.value.corrected.contains("You please send message because I'm late."))
    }

    @Test
    fun `advanced short and long word completions and spell corrections work offline`() = runTest {
        // Long word multi-edit spell corrections
        val env = spellChecker.getCorrections("enviornment", LanguageId.ENGLISH)
        assertTrue("Expected environment, got $env", env.contains("environment"))

        val cong = spellChecker.getCorrections("congradulatons", LanguageId.ENGLISH)
        assertTrue("Expected congratulations, got $cong", cong.contains("congratulations"))

        val rest = spellChecker.getCorrections("restaraunt", LanguageId.ENGLISH)
        assertTrue("Expected restaurant, got $rest", rest.contains("restaurant"))

        // Prefix completion surfaces both high-frequency short and long words
        val comCompletions = predictionEngine.getCompletions("com", LanguageId.ENGLISH, maxResults = 3)
        assertTrue("Expected long completion in ${comCompletions.map { it.text }}", comCompletions.any { it.text.length >= 7 })
    }

    @Test
    fun `devanagari to hinglish voice converter transliterates hindi while preserving english`() {
        val converted = DevanagariToHinglishConverter.convert("नमस्ते भाई office में काम है")
        assertEquals("namaste bhai office mein kaam hai", converted)

        val oov = DevanagariToHinglishConverter.convert("नमस्कार प्रिया")
        assertTrue(oov.startsWith("namaskar "))
        assertFalse(oov.any { it in '\u0900'..'\u097F' })
    }
}
