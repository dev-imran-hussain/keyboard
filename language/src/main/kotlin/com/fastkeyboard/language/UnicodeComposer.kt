package com.fastkeyboard.language

import java.text.BreakIterator
import java.text.Normalizer

/**
 * Devanagari-aware Unicode composer supporting consonant+matra attachment,
 * orphan-matra -> independent vowel conversion, virama conjuncts, and NFC normalization.
 */
class DevanagariUnicodeComposer : UnicodeComposer {

    override fun compose(precedingChar: Char?, incoming: CharSequence): String {
        val raw = incoming.toString()
        if (raw.isEmpty()) return ""

        if (raw.length == 1) {
            val ch = raw[0]
            val independent = MATRA_TO_INDEPENDENT[ch]
            if (independent != null && !canAttachMatraTo(precedingChar)) {
                return independent.toString()
            }
        }
        return normalizeNfc(raw)
    }

    override fun decomposeLastCodePoint(text: String): String {
        if (text.isEmpty()) return ""
        val lastCodePointBefore = Character.codePointBefore(text, text.length)
        val charCount = Character.charCount(lastCodePointBefore)
        return text.substring(0, (text.length - charCount).coerceAtLeast(0))
    }

    override fun normalizeNfc(input: String): String {
        if (input.isEmpty()) return input
        return if (Normalizer.isNormalized(input, Normalizer.Form.NFC)) {
            input
        } else {
            Normalizer.normalize(input, Normalizer.Form.NFC)
        }
    }

    override fun graphemeClusters(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text)
        val result = ArrayList<String>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            result.add(text.substring(start, end))
            start = end
            end = iterator.next()
        }
        return result
    }

    fun isDevanagari(ch: Char): Boolean = ch in '\u0900'..'\u097F'

    private fun canAttachMatraTo(precedingChar: Char?): Boolean {
        if (precedingChar == null) return false
        return precedingChar in '\u0915'..'\u0939' ||
            precedingChar in '\u0958'..'\u095F' ||
            precedingChar == '\u093C' // Nukta attached to a consonant
    }

    companion object {
        private val MATRA_TO_INDEPENDENT = mapOf(
            '\u093E' to '\u0906', // ा -> आ
            '\u093F' to '\u0907', // ि -> इ
            '\u0940' to '\u0908', // ी -> ई
            '\u0941' to '\u0909', // ु -> उ
            '\u0942' to '\u090A', // ू -> ऊ
            '\u0943' to '\u090B', // ृ -> ऋ
            '\u0947' to '\u090F', // े -> ए
            '\u0948' to '\u0910', // ै -> ऐ
            '\u094B' to '\u0913', // ो -> ओ
            '\u094C' to '\u0914', // ौ -> औ
            '\u0949' to '\u0911', // ॉ -> ऑ
            '\u0945' to '\u090D'  // ॅ -> ऍ
        )
    }
}
