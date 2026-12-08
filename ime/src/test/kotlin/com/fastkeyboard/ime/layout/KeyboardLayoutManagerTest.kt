package com.fastkeyboard.ime.layout

import com.fastkeyboard.core.model.EditorActionType
import com.fastkeyboard.core.model.KeyCode
import com.fastkeyboard.core.model.KeyboardMode
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LayoutFormFactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutManagerTest {

    private val layoutManager = KeyboardLayoutManager()

    @Test
    fun `alpha with number row enabled has 5 rows starting with 1 to 0`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.ENTER,
            showNumberRow = true
        )

        assertEquals(5, rows.size)
        assertEquals("1234567890", rows[0].joinToString("") { it.primaryLabel })
        // When dedicated number row is visible, QWERTY top row omits digit hints
        assertNull(rows[1][0].hintLabel)
    }

    @Test
    fun `alpha with number row disabled has 4 rows and digit hints on top qwerty row`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.DONE,
            showNumberRow = false
        )

        assertEquals(4, rows.size)
        assertEquals("qwertyuiop", rows[0].joinToString("") { it.primaryLabel })
        assertEquals("1", rows[0][0].hintLabel)
        assertEquals("0", rows[0][9].hintLabel)
        assertEquals("1", rows[0][0].alternates.first())
        assertEquals("Done", rows[3].last().primaryLabel)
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
            editorAction = EditorActionType.ENTER,
            showNumberRow = true
        )

        val keyA = rows[2].first { it.primaryLabel == "a" }
        assertTrue(keyA.alternates.contains("@"))
        assertTrue(keyA.alternates.contains("á"))
        assertTrue(keyA.shiftedAlternates.contains("Á"))
    }

    @Test
    fun `hindi devanagari layout provides matras, consonants, virama, and language switch`() {
        val rows = layoutManager.buildRows(
            mode = KeyboardMode.ALPHA,
            editorAction = EditorActionType.SEND,
            showNumberRow = true,
            activeLanguage = LanguageId.HINDI
        )

        assertEquals(5, rows.size)
        val allLabels = rows.flatten().flatMap { listOf(it.primaryLabel, it.shiftedLabel) + it.alternates }
        assertTrue(allLabels.contains("क"))
        assertTrue(allLabels.contains("्"))
        assertTrue(allLabels.contains("क्ष"))
        assertTrue(allLabels.contains("ज्ञ"))
        assertTrue(allLabels.contains("।"))
        assertEquals("हिन्दी", rows[4].first { it.code == KeyCode.SPACE }.primaryLabel)
        assertTrue(rows[4].any { it.code == KeyCode.LANGUAGE_SWITCH })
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
            showNumberRow = false,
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
            showNumberRow = false,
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
                showNumberRow = true,
                activeLanguage = lang,
                formFactor = factor,
                splitGapPx = 80f
            )
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        assertTrue("500 layout passes took ${elapsedMs}ms (expected < 2500ms)", elapsedMs < 2500.0)
    }
}
