package com.mykeyboard.ime.input

import org.junit.Assert.assertEquals
import org.junit.Test

class GraphemeClusterHelperTest {

    @Test
    fun `deletes single codepoint, surrogate pair, skin tone, keycap, flag, and ZWJ clusters cleanly`() {
        assertEquals(1, GraphemeClusterHelper.computeTrailingClusterUtf16Length("abc", 1))
        assertEquals(2, GraphemeClusterHelper.computeTrailingClusterUtf16Length("a😀", 1))
        assertEquals(4, GraphemeClusterHelper.computeTrailingClusterUtf16Length("hi👍🏽", 1))
        assertEquals(3, GraphemeClusterHelper.computeTrailingClusterUtf16Length("num1️⃣", 1))
        assertEquals(4, GraphemeClusterHelper.computeTrailingClusterUtf16Length("🇮🇳🇺🇸", 1))
        assertEquals(11, GraphemeClusterHelper.computeTrailingClusterUtf16Length("x👨‍👩‍👧‍👦", 1))
        assertEquals(9, GraphemeClusterHelper.computeTrailingClusterUtf16Length("ok🫱🏻‍🫲🏼", 1))
        assertEquals(14, GraphemeClusterHelper.computeTrailingClusterUtf16Length("flag🏴󠁧󠁢󠁥󠁮󠁧󠁿", 1))
    }

    @Test
    fun `deletes multiple emoji clusters sequentially without splitting sequences`() {
        val sample = "🇮🇳👍🏽"
        val deleteOne = GraphemeClusterHelper.computeTrailingClusterUtf16Length(sample, 1)
        assertEquals(4, deleteOne)
        val remaining = sample.dropLast(deleteOne)
        assertEquals("🇮🇳", remaining)

        val deleteTwo = GraphemeClusterHelper.computeTrailingClusterUtf16Length(sample, 2)
        assertEquals(sample.length, deleteTwo)
    }
}
