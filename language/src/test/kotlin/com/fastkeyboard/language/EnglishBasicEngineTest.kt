package com.fastkeyboard.language

import com.fastkeyboard.core.model.LanguageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishBasicEngineTest {

    @Test
    fun `processCharacter commits direct character in phase 1`() {
        val engine = EnglishBasicEngine()
        val result = engine.processCharacter("a", "")
        assertEquals("a", result.commitText)
        assertTrue(result.handled)
        assertEquals(LanguageId.ENGLISH, engine.languageId)
    }
}
