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

    @Test
    fun `builtInThemes meet WCAG AA 4_5 contrast ratio for key labels and accents`() {
        BuiltInThemes.all.forEach { theme ->
            val keyContrast = contrastRatio(theme.keyTextColor, theme.keyBackgroundColor)
            assertTrue(
                "Expected >= 4.5:1 key contrast for ${theme.name}, got $keyContrast",
                keyContrast >= 4.5
            )
            val funcContrast = contrastRatio(theme.functionalKeyTextColor, theme.functionalKeyBackgroundColor)
            assertTrue(
                "Expected >= 4.5:1 functional key contrast for ${theme.name}, got $funcContrast",
                funcContrast >= 4.5
            )
            val onAccent = if (relativeLuminance(theme.accentColor) > 0.56) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
            val accentContrast = contrastRatio(onAccent, theme.accentColor)
            assertTrue(
                "Expected >= 4.5:1 accent contrast for ${theme.name}, got $accentContrast",
                accentContrast >= 4.5
            )
        }
    }

    private fun contrastRatio(fg: Int, bg: Int): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(argb: Int): Double {
        fun channel(c: Int): Double {
            val v = (c and 0xFF) / 255.0
            return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        val r = channel(argb ushr 16)
        val g = channel(argb ushr 8)
        val b = channel(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
