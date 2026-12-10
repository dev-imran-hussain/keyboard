package com.mykeyboard.ime.layout

import com.mykeyboard.core.model.EditorActionType
import com.mykeyboard.core.model.KeyCode
import com.mykeyboard.core.model.KeyboardMode
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutManagerTest {

    private val layoutManager = KeyboardLayoutManager()

    @Test
    fun `alpha layout has 4 rows and digit hints on top qwerty row`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.DONE
        )

        assertEquals(4, rows.size)
        assertEquals("qwertyuiop", rows[0].joinToString("") { it.primaryLabel })
        assertEquals("1", rows[0][0].hintLabel)
        assertEquals("0", rows[0][9].hintLabel)
        assertEquals("1", rows[0][0].alternates.first())
        assertEquals("Done", rows[3].last().primaryLabel)
        // Dedicated number row must never be rendered above QWERTY
        assertTrue(rows.none { row -> row.joinToString("") { it.primaryLabel } == "1234567890" })
    }

    @Test
    fun `symbols page 1 and page 2 expose distinct symbols and action labels`() {
        val page1 = layoutManager.buildRows(
            mode = KeyboardMode.SYMBOLS_PAGE_1,
            editorAction = EditorActionType.SEARCH
        )
        val page2 = layoutManager.buildRows(
            mode = KeyboardMode.SYMBOLS_PAGE_2,
            editorAction = EditorActionType.SEND
        )

        assertEquals(4, page1.size)
        assertEquals(4, page2.size)
        assertEquals("=\\<", page1[2].first().primaryLabel)
        assertEquals("?123", page2[2].first().primaryLabel)
        assertEquals(KeyCode.MODE_SYMBOLS_ALT, page1[2].first().code)
        assertEquals("Search", page1[3].last().primaryLabel)
        assertEquals("Send", page2[3].last().primaryLabel)
        assertTrue(page2[0].any { it.primaryLabel == "π" })
    }

    @Test
    fun `letter keys expose lowercase and uppercase alternates`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.ENTER
        )

        val keyA = rows[1].first { it.primaryLabel == "a" }
        assertTrue(keyA.alternates.contains("@"))
        assertTrue(keyA.alternates.contains("á"))
        assertTrue(keyA.shiftedAlternates.contains("Á"))
    }

    @Test
    fun `hindi devanagari layout provides matras, consonants, virama, and language switch`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.SEND,
            activeLanguage = LanguageId.HINDI
        )

        assertEquals(4, rows.size)
        val allLabels = rows.flatten().flatMap { listOf(it.primaryLabel, it.shiftedLabel) + it.alternates }
        assertTrue(allLabels.contains("क"))
        assertTrue(allLabels.contains("्"))
        assertTrue(allLabels.contains("क्ष"))
        assertTrue(allLabels.contains("ज्ञ"))
        assertTrue(allLabels.contains("।"))
        assertEquals("हिन्दी", rows[3].first { it.code == KeyCode.SPACE }.primaryLabel)
        assertTrue(rows[3].any { it.code == KeyCode.LANGUAGE_SWITCH })
    }

    @Test
    fun `number pad layout provides digits 0 to 9, operators, and ABC return key`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.NUMBER_PAD,
            editorAction = EditorActionType.DONE
        )

        assertEquals(4, rows.size)
        val labels = rows.flatten().map { it.primaryLabel }
        for (digit in '0'..'9') {
            assertTrue("Missing digit $digit", labels.contains(digit.toString()))
        }
        assertTrue(labels.contains("ABC"))
        assertTrue(labels.contains("Done"))
        assertTrue(labels.contains("+"))
    }

    @Test
    fun `split form factor splits spacebar and separates left and right halves by center gap`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.ENTER,
            formFactor = LayoutFormFactor.SPLIT
        )

        val spaceKeys = rows.last().filter { it.code == KeyCode.SPACE }
        assertEquals(2, spaceKeys.size)
        assertEquals("space_left", spaceKeys[0].id)
        assertEquals("space_right", spaceKeys[1].id)

        val positionedRows = layoutManager.layoutKeyBoxes(
            viewWidthPx = 1080,
            viewHeightPx = 600,
            horizontalGapPx = 6f,
            verticalGapPx = 8f,
            outerPaddingPx = 10f,
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.ENTER,
            formFactor = LayoutFormFactor.SPLIT,
            splitGapPx = 90f
        )

        val firstRowKeys = positionedRows.first()
        assertEquals(10, firstRowKeys.size)
        val leftMaxRight = firstRowKeys.take(5).maxOf { it.right }
        val rightMinLeft = firstRowKeys.drop(5).minOf { it.left }
        assertTrue("Expected split gap >= 90f, got ${rightMinLeft - leftMaxRight}", (rightMinLeft - leftMaxRight) >= 89.5f)
    }

    @Test
    fun `layout computation completes 500 iterations within latency budget`() {
        repeat(10) {
            layoutManager.layoutKeyBoxes(1080, 640, 6f, 8f, 8f, KeyboardMode.ALPHA, EditorActionType.ENTER)
        }
        val startNs = System.nanoTime()
        repeat(500) { iter ->
            val factor = if (iter % 2 == 0) LayoutFormFactor.DOCKED else LayoutFormFactor.SPLIT
            val lang = if (iter % 3 == 0) LanguageId.HINDI else LanguageId.ENGLISH
            layoutManager.layoutKeyBoxes(
                viewWidthPx = 1080,
                viewHeightPx = 640,
                horizontalGapPx = 6f,
                verticalGapPx = 8f,
                outerPaddingPx = 8f,
                mode = KeyboardMode.ALPHA,
                editorAction = EditorActionType.ENTER,
                activeLanguage = lang,
                formFactor = factor,
                splitGapPx = 80f
            )
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        assertTrue("500 layout passes took ${elapsedMs}ms (expected < 2500ms)", elapsedMs < 2500.0)
    }
}
