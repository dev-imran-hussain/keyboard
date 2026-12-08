package com.fastkeyboard.language

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DevanagariUnicodeComposerTest {

    private val composer = DevanagariUnicodeComposer()

    @Test
    fun `attaches dependent matra after consonant`() {
        val composed = composer.compose(precedingChar = 'क', incoming = "ि")
        assertEquals("ि", composed)
        assertEquals("कि", "क" + composed)
    }

    @Test
    fun `converts orphan matra at word start or after space to independent vowel`() {
        assertEquals("आ", composer.compose(precedingChar = null, incoming = "ा"))
        assertEquals("इ", composer.compose(precedingChar = ' ', incoming = "ि"))
        assertEquals("औ", composer.compose(precedingChar = 'अ', incoming = "ौ"))
    }

    @Test
    fun `normalizes nukta sequence to canonical NFC`() {
        // Unicode NFC canonicalizes both precomposed क़ (U+0958) and decomposed क + ़ to क + ़,
        // and composes न + ़ to ऩ (U+0929), ensuring consistent dictionary/comparison forms.
        assertEquals(composer.normalizeNfc("\u0958"), composer.normalizeNfc("\u0915\u093C"))
        assertEquals("\u0929", composer.normalizeNfc("\u0928\u093C"))
    }

    @Test
    fun `decomposes last codepoint cleanly inside Devanagari syllable`() {
        assertEquals("क", composer.decomposeLastCodePoint("कि"))
        assertEquals("क्", composer.decomposeLastCodePoint("क्ष"))
    }

    @Test
    fun `splits grapheme clusters accurately for conjuncts`() {
        val clusters = composer.graphemeClusters("नमस्ते")
        assertTrue(clusters.isNotEmpty())
        assertEquals("नमस्ते", clusters.joinToString(""))
    }
}
