package com.fastkeyboard.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeConfigTest {

    @Test
    fun `builtInThemes contains dark, light, gradient, neon, and rgb themes`() {
        val types = BuiltInThemes.all.map { it.type }.toSet()
        assertTrue(ThemeType.DARK in types)
        assertTrue(ThemeType.LIGHT in types)
        assertTrue(ThemeType.GRADIENT in types)
        assertTrue(ThemeType.NEON in types)
        assertTrue(ThemeType.RGB in types)
        assertTrue(BuiltInThemes.RgbGaming.isRgbAnimated)
        assertFalse(BuiltInThemes.Dark.isRgbAnimated)
    }

    @Test
    fun `toTokens scales key alpha by transparency and respects keyStyle`() {
        val transparentSquare = BuiltInThemes.Dark.copy(
            keyStyle = KeyStyle.SQUARE,
            transparency = 0.5f,
            showKeyBorders = false
        )
        val tokens = transparentSquare.toTokens()

        assertEquals(KeyStyle.SQUARE.cornerRadiusDp, tokens.cornerRadiusDp, 0.001f)
        assertFalse(tokens.showKeyBorders)
        assertEquals(0.5f, tokens.keyTransparency, 0.001f)
        val expectedAlpha = (255 * 0.5f).toInt()
        val actualAlpha = (tokens.keyBackgroundColor ushr 24) and 0xFF
        assertEquals(expectedAlpha, actualAlpha)
    }
}
