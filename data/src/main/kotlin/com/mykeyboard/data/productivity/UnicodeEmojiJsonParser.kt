package com.mykeyboard.data.productivity

import java.io.InputStream
import java.io.InputStreamReader

/**
 * Zero-dependency streaming JSON parser for `unicode_emoji_db.json`.
 * Works identically on Android runtime and pure JVM unit tests without `org.json` stubs.
 */
internal object UnicodeEmojiJsonParser {

    fun parse(stream: InputStream): List<EmojiEntry> {
        val text = InputStreamReader(stream, Charsets.UTF_8).use { it.readText() }
        val reader = CursorReader(text)
        val categories = EmojiCategory.entries
        val results = ArrayList<EmojiEntry>(2000)

        reader.skipWs()
        if (!reader.consume('{')) return emptyList()

        while (true) {
            reader.skipWs()
            if (reader.consume('}')) break
            val key = reader.readString()
            reader.skipWs()
            reader.expect(':')
            reader.skipWs()
            if (key == "emojis") {
                reader.expect('[')
                while (true) {
                    reader.skipWs()
                    if (reader.consume(']')) break
                    parseEmojiObject(reader, categories)?.let { results.add(it) }
                    reader.skipWs()
                    reader.consume(',')
                }
            } else {
                reader.skipValue()
            }
            reader.skipWs()
            reader.consume(',')
        }
        return results
    }

    private fun parseEmojiObject(reader: CursorReader, categories: List<EmojiCategory>): EmojiEntry? {
        reader.skipWs()
        if (!reader.consume('{')) {
            reader.skipValue()
            return null
        }

        var glyph = ""
        var codePoints = ""
        var name = ""
        var categoryIdx = 0
        var subcategory = ""
        var version = ""
        var keywords = ""
        var skinTones: List<String> = emptyList()
        var extraVars: List<String> = emptyList()

        while (true) {
            reader.skipWs()
            if (reader.consume('}')) break
            val k = reader.readString()
            reader.skipWs()
            reader.expect(':')
            reader.skipWs()
            when (k) {
                "g" -> glyph = reader.readString()
                "cp" -> codePoints = reader.readString()
                "n" -> name = reader.readString()
                "c" -> categoryIdx = reader.readInt()
                "sc" -> subcategory = reader.readString()
                "v" -> version = reader.readString()
                "kw" -> keywords = reader.readString()
                "tv" -> skinTones = reader.readStringArray()
                "ev" -> extraVars = reader.readStringArray()
                else -> reader.skipValue()
            }
            reader.skipWs()
            reader.consume(',')
        }

        if (glyph.isEmpty()) return null
        val category = categories.getOrElse(categoryIdx) { EmojiCategory.SMILEYS }
        return EmojiEntry(
            glyph = glyph,
            keywords = keywords,
            category = category,
            codePoints = codePoints,
            name = name,
            subcategory = subcategory,
            unicodeVersion = version,
            skinToneVariants = skinTones,
            extraVariations = extraVars
        )
    }

    private class CursorReader(private val s: String) {
        private var i = 0
        private val n = s.length

        fun skipWs() {
            while (i < n && s[i].isWhitespace()) i++
        }

        fun consume(ch: Char): Boolean {
            if (i < n && s[i] == ch) {
                i++
                return true
            }
            return false
        }

        fun expect(ch: Char) {
            if (i >= n || s[i] != ch) {
                error("Expected '$ch' at $i")
            }
            i++
        }

        fun readInt(): Int {
            skipWs()
            val start = i
            if (i < n && s[i] == '-') i++
            while (i < n && s[i].isDigit()) i++
            return s.substring(start, i).toIntOrNull() ?: 0
        }

        fun readStringArray(): List<String> {
            expect('[')
            val out = ArrayList<String>(6)
            while (true) {
                skipWs()
                if (consume(']')) break
                out.add(readString())
                skipWs()
                consume(',')
            }
            return out
        }

        fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (i < n) {
                val ch = s[i++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= n) break
                        when (val esc = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 <= n) {
                                    val code = s.substring(i, i + 4).toInt(16)
                                    sb.append(code.toChar())
                                    i += 4
                                }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun skipValue() {
            skipWs()
            if (i >= n) return
            when (s[i]) {
                '"' -> readString()
                '{' -> {
                    i++
                    while (true) {
                        skipWs()
                        if (consume('}')) break
                        readString()
                        skipWs()
                        expect(':')
                        skipValue()
                        skipWs()
                        consume(',')
                    }
                }
                '[' -> {
                    i++
                    while (true) {
                        skipWs()
                        if (consume(']')) break
                        skipValue()
                        skipWs()
                        consume(',')
                    }
                }
                else -> {
                    while (i < n && s[i] != ',' && s[i] != '}' && s[i] != ']' && !s[i].isWhitespace()) {
                        i++
                    }
                }
            }
        }
    }
}
