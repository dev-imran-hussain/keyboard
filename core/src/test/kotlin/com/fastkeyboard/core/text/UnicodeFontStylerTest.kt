package com.fastkeyboard.core.text

import com.fastkeyboard.core.model.StylishFontStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class UnicodeFontStylerTest {

    @Test
    fun `transforms latin letters across stylish Unicode fonts cleanly`() {
        assertEquals("Fast", UnicodeFontStyler.transformText("Fast", StylishFontStyle.STANDARD))

        val bold = UnicodeFontStyler.transformText("Fast", StylishFontStyle.BOLD)
        assertNotEquals("Fast", bold)
        assertEquals("𝐅𝐚𝐬𝐭", bold)

        val gothic = UnicodeFontStyler.transformText("q", StylishFontStyle.GOTHIC)
        assertEquals("𝔮", gothic)

        val circled = UnicodeFontStyler.transformText("ab", StylishFontStyle.CIRCLED)
        assertEquals("ⓐⓑ", circled)

        val wide = UnicodeFontStyler.transformText("Hi", StylishFontStyle.FULLWIDTH)
        assertEquals("Ｈｉ", wide)
    }

    @Test
    fun `preserves Devanagari Hindi text unmodified`() {
        val hindi = "नमस्ते"
        assertEquals(hindi, UnicodeFontStyler.transformText(hindi, StylishFontStyle.BOLD))
        assertEquals(hindi, UnicodeFontStyler.transformText(hindi, StylishFontStyle.GOTHIC))
    }
}
