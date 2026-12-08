package com.fastkeyboard.core.text

import com.fastkeyboard.core.model.StylishFontStyle

/**
 * Maps standard Latin ASCII characters into styled Unicode Mathematical / Typographic alphabets.
 * Preserves Hindi/Devanagari and non-ASCII characters untouched.
 */
object UnicodeFontStyler {

    private val SMALL_CAPS_MAP = charArrayOf(
        'ᴀ', 'ʙ', 'ᴄ', 'ᴅ', 'ᴇ', 'ꜰ', 'ɢ', 'ʜ', 'ɪ', 'ᴊ',
        'ᴋ', 'ʟ', 'ᴍ', 'ɴ', 'ᴏ', 'ᴘ', 'ǫ', 'ʀ', 'ꜱ', 'ᴛ',
        'ᴜ', 'ᴠ', 'ᴡ', 'x', 'ʏ', 'ᴢ'
    )

    private val SCRIPT_UPPER_EXCEPTIONS = mapOf(
        'B' to 0x212C,
        'E' to 0x2130,
        'F' to 0x2131,
        'H' to 0x210B,
        'I' to 0x2110,
        'L' to 0x2112,
        'M' to 0x2133,
        'R' to 0x211B
    )
    private val SCRIPT_LOWER_EXCEPTIONS = mapOf(
        'e' to 0x212F,
        'g' to 0x210A,
        'o' to 0x2134
    )

    private val GOTHIC_UPPER_EXCEPTIONS = mapOf(
        'C' to 0x212D,
        'H' to 0x210C,
        'I' to 0x2111,
        'R' to 0x211C,
        'Z' to 0x2128
    )

    private val DOUBLE_STRUCK_UPPER_EXCEPTIONS = mapOf(
        'C' to 0x2102,
        'H' to 0x210D,
        'N' to 0x2115,
        'P' to 0x2119,
        'Q' to 0x211A,
        'R' to 0x211D,
        'Z' to 0x2124
    )

    private val ITALIC_LOWER_H = 0x210E

    fun transformKeyLabel(label: String, style: StylishFontStyle): String {
        if (style == StylishFontStyle.STANDARD || label.length != 1) return label
        return transformChar(label[0], style)
    }

    fun transformText(text: String, style: StylishFontStyle): String {
        if (style == StylishFontStyle.STANDARD || text.isEmpty()) return text
        val sb = StringBuilder(text.length * 2)
        for (ch in text) {
            sb.append(transformChar(ch, style))
        }
        return sb.toString()
    }

    fun transformChar(ch: Char, style: StylishFontStyle): String {
        if (style == StylishFontStyle.STANDARD) return ch.toString()
        return when (style) {
            StylishFontStyle.STANDARD -> ch.toString()
            StylishFontStyle.BOLD -> mapMath(ch, upperBase = 0x1D400, lowerBase = 0x1D41A, digitBase = 0x1D7CE)
            StylishFontStyle.ITALIC -> {
                if (ch == 'h') String(Character.toChars(ITALIC_LOWER_H))
                else mapMath(ch, upperBase = 0x1D434, lowerBase = 0x1D44E, digitBase = null)
            }
            StylishFontStyle.BOLD_ITALIC -> mapMath(ch, upperBase = 0x1D468, lowerBase = 0x1D482, digitBase = null)
            StylishFontStyle.GOTHIC -> {
                val exc = GOTHIC_UPPER_EXCEPTIONS[ch]
                if (exc != null) String(Character.toChars(exc))
                else mapMath(ch, upperBase = 0x1D504, lowerBase = 0x1D51E, digitBase = null)
            }
            StylishFontStyle.BOLD_GOTHIC -> mapMath(ch, upperBase = 0x1D56C, lowerBase = 0x1D586, digitBase = null)
            StylishFontStyle.SCRIPT -> {
                val exc = SCRIPT_UPPER_EXCEPTIONS[ch] ?: SCRIPT_LOWER_EXCEPTIONS[ch]
                if (exc != null) String(Character.toChars(exc))
                else mapMath(ch, upperBase = 0x1D49C, lowerBase = 0x1D4B6, digitBase = null)
            }
            StylishFontStyle.TYPEWRITER -> mapMath(ch, upperBase = 0x1D670, lowerBase = 0x1D68A, digitBase = 0x1D7F6)
            StylishFontStyle.DOUBLE_STRUCK -> {
                val exc = DOUBLE_STRUCK_UPPER_EXCEPTIONS[ch]
                if (exc != null) String(Character.toChars(exc))
                else mapMath(ch, upperBase = 0x1D538, lowerBase = 0x1D552, digitBase = 0x1D7D8)
            }
            StylishFontStyle.SMALL_CAPS -> when (ch) {
                in 'a'..'z' -> SMALL_CAPS_MAP[ch - 'a'].toString()
                in 'A'..'Z' -> ch.toString()
                else -> ch.toString()
            }
            StylishFontStyle.CIRCLED -> when (ch) {
                in 'A'..'Z' -> String(Character.toChars(0x24B6 + (ch - 'A')))
                in 'a'..'z' -> String(Character.toChars(0x24D0 + (ch - 'a')))
                '0' -> "\u24EA"
                in '1'..'9' -> String(Character.toChars(0x2460 + (ch - '1')))
                else -> ch.toString()
            }
            StylishFontStyle.FULLWIDTH -> when (ch) {
                in '!'..'~' -> String(Character.toChars(0xFF01 + (ch - '!')))
                else -> ch.toString()
            }
        }
    }

    private fun mapMath(ch: Char, upperBase: Int, lowerBase: Int, digitBase: Int?): String {
        return when (ch) {
            in 'A'..'Z' -> String(Character.toChars(upperBase + (ch - 'A')))
            in 'a'..'z' -> String(Character.toChars(lowerBase + (ch - 'a')))
            in '0'..'9' -> if (digitBase != null) String(Character.toChars(digitBase + (ch - '0'))) else ch.toString()
            else -> ch.toString()
        }
    }
}
