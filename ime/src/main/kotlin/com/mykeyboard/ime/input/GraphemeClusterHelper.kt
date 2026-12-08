package com.mykeyboard.ime.input

/**
 * Pure-Kotlin Unicode Extended Grapheme Cluster boundary helper for emoji-safe
 * Backspace deletion (handling surrogate pairs, skin tone modifiers, variation selectors,
 * keycap sequences, regional indicator flag pairs, tag sequences, and ZWJ sequences).
 */
object GraphemeClusterHelper {

    fun computeTrailingClusterUtf16Length(text: CharSequence, clusterCount: Int = 1): Int {
        if (text.isEmpty() || clusterCount <= 0) return 0
        var end = text.length
        var remaining = clusterCount
        while (remaining > 0 && end > 0) {
            end = previousClusterStart(text, end)
            remaining--
        }
        return text.length - end
    }

    internal fun previousClusterStart(text: CharSequence, endIndex: Int): Int {
        if (endIndex <= 0) return 0
        var idx = endIndex

        // CRLF
        if (idx >= 2 && text[idx - 1] == '\n' && text[idx - 2] == '\r') {
            return idx - 2
        }

        // Walk backward through one complete grapheme / emoji cluster
        var cp = Character.codePointBefore(text, idx)
        idx -= Character.charCount(cp)

        // 1. Tag flag terminator (CANCEL TAG U+E007F) + tag chars + base black flag U+1F3F4
        if (cp == 0xE007F) {
            while (idx > 0) {
                val prev = Character.codePointBefore(text, idx)
                idx -= Character.charCount(prev)
                if (prev !in 0xE0020..0xE007E) {
                    // prev should be the base flag (e.g. U+1F3F4)
                    return idx
                }
            }
            return 0
        }

        // 2. Regional Indicator pairs (count consecutive RIs before endIndex)
        if (isRegionalIndicator(cp)) {
            var scan = idx
            var riCount = 1
            while (scan > 0) {
                val prev = Character.codePointBefore(text, scan)
                if (!isRegionalIndicator(prev)) break
                scan -= Character.charCount(prev)
                riCount++
            }
            // If total RIs is even, delete 2 (one complete flag); if odd, delete 1 unpaired RI
            return if (riCount % 2 == 0 && idx > 0) {
                val partner = Character.codePointBefore(text, idx)
                idx - Character.charCount(partner)
            } else {
                idx
            }
        }

        // 3. Consume trailing modifiers, variation selectors, keycap combiner, skin tones, and ZWJ chains
        while (idx > 0) {
            if (isExtendOrModifier(cp)) {
                val prev = Character.codePointBefore(text, idx)
                idx -= Character.charCount(prev)
                cp = prev
                continue
            }

            // Check if the preceding code point is ZWJ (U+200D) linking another emoji component
            val beforeCp = Character.codePointBefore(text, idx)
            if (beforeCp == 0x200D) {
                idx -= Character.charCount(beforeCp) // consume ZWJ
                if (idx > 0) {
                    val linked = Character.codePointBefore(text, idx)
                    idx -= Character.charCount(linked)
                    cp = linked
                    continue
                }
            }
            break
        }

        return idx
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    private fun isExtendOrModifier(cp: Int): Boolean {
        return cp in 0x1F3FB..0x1F3FF || // Emoji skin tone modifiers
            cp in 0xFE00..0xFE0F ||     // Variation selectors (incl. FE0E, FE0F)
            cp == 0x20E3 ||             // Combining enclosing keycap
            cp in 0x0300..0x036F ||     // Combining diacritical marks
            cp in 0x1AB0..0x1AFF ||     // Combining diacritical marks extended
            cp in 0x1DC0..0x1DFF ||     // Combining diacritical marks supplement
            cp in 0x20D0..0x20FF ||     // Combining marks for symbols
            cp in 0xFE20..0xFE2F ||     // Combining half marks
            cp in 0xE0100..0xE01EF      // Variation selectors supplement
    }
}
