package com.fastkeyboard.language

import com.fastkeyboard.core.model.LanguageId
import org.junit.Assert.assertTrue
import org.junit.Test

class HandwritingRecognizerTest {

    @Test
    fun `recognizes closed loop English o and narrow vertical l or 1`() {
        val circle = listOf(
            listOf(
                StrokePoint(50f, 10f),
                StrokePoint(20f, 50f),
                StrokePoint(50f, 90f),
                StrokePoint(80f, 50f),
                StrokePoint(50f, 12f)
            )
        )
        val oCandidates = HandwritingRecognizer.recognizeCandidates(circle, LanguageId.ENGLISH)
        assertTrue("Expected 'o' in $oCandidates", oCandidates.contains("o"))

        val line = listOf(listOf(StrokePoint(50f, 10f), StrokePoint(50f, 95f)))
        val lCandidates = HandwritingRecognizer.recognizeCandidates(line, LanguageId.ENGLISH)
        assertTrue("Expected 'l' or '1' in $lCandidates", lCandidates.contains("l") || lCandidates.contains("1"))
    }

    @Test
    fun `returns non-empty Hindi candidates for drawn Devanagari strokes`() {
        val strokes = listOf(
            listOf(StrokePoint(20f, 55f), StrokePoint(75f, 55f), StrokePoint(75f, 15f), StrokePoint(75f, 95f)),
            listOf(StrokePoint(10f, 10f), StrokePoint(95f, 10f))
        )
        val hiCandidates = HandwritingRecognizer.recognizeCandidates(strokes, LanguageId.HINDI)
        assertTrue(hiCandidates.isNotEmpty())
        assertTrue("Expected Devanagari candidate in $hiCandidates", hiCandidates.any { it.any { ch -> ch in '\u0900'..'\u097F' } })
    }
}
