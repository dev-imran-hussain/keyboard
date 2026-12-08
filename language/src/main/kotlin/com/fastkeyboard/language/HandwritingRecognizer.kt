package com.fastkeyboard.language

import com.fastkeyboard.core.model.LanguageId
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class StrokePoint(
    val x: Float,
    val y: Float
)

/**
 * Lightweight 100% offline geometric multi-stroke handwriting recognizer for English and Hindi.
 * Supports single-character glyphs as well as horizontal multi-character stroke clusters.
 */
object HandwritingRecognizer {

    private const val RESAMPLE_N = 16

    private data class GlyphTemplate(
        val label: String,
        val strokesHint: IntRange,
        val closedLoopBias: Boolean = false,
        val topBarBias: Boolean = false,
        val points: List<StrokePoint>
    )

    fun recognizeCandidates(
        strokes: List<List<StrokePoint>>,
        language: LanguageId,
        maxResults: Int = 5
    ): List<String> {
        val nonEmpty = strokes.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return emptyList()

        val clusters = segmentHorizontalClusters(nonEmpty)
        if (clusters.size > 1) {
            val topCharsPerCluster = clusters.map { cluster ->
                scoreSingleGlyph(cluster, language).take(2).ifEmpty { listOf("?") }
            }
            val joinedPrimary = topCharsPerCluster.joinToString("") { it.first() }
            val variants = linkedSetOf(joinedPrimary)
            if (topCharsPerCluster.isNotEmpty()) {
                val lastOptions = topCharsPerCluster.last()
                val prefix = topCharsPerCluster.dropLast(1).joinToString("") { it.first() }
                for (alt in lastOptions) {
                    variants.add(prefix + alt)
                }
            }
            if (language == LanguageId.HINDI) {
                if (joinedPrimary.contains("न") && joinedPrimary.contains("ह")) {
                    variants.add("नही")
                    variants.add("नहीं")
                }
            }
            return variants.take(maxResults)
        }

        return scoreSingleGlyph(nonEmpty, language).take(maxResults)
    }

    private fun segmentHorizontalClusters(strokes: List<List<StrokePoint>>): List<List<List<StrokePoint>>> {
        if (strokes.size <= 1) return listOf(strokes)
        val boxes = strokes.map { s ->
            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            for (p in s) {
                if (p.x < minX) minX = p.x
                if (p.x > maxX) maxX = p.x
            }
            Triple(s, minX, maxX)
        }.sortedBy { it.second }

        val totalWidth = (boxes.maxOf { it.third } - boxes.minOf { it.second }).coerceAtLeast(1f)
        val avgStrokeWidth = boxes.map { (it.third - it.second).coerceAtLeast(12f) }.average().toFloat()
        val gapThreshold = max(avgStrokeWidth * 0.65f, totalWidth * 0.14f)

        val clusters = ArrayList<MutableList<List<StrokePoint>>>()
        var current = mutableListOf(boxes.first().first)
        var currentMaxX = boxes.first().third
        for (i in 1 until boxes.size) {
            val (stroke, minX, maxX) = boxes[i]
            if (minX - currentMaxX > gapThreshold) {
                clusters.add(current)
                current = mutableListOf(stroke)
                currentMaxX = maxX
            } else {
                current.add(stroke)
                currentMaxX = max(currentMaxX, maxX)
            }
        }
        clusters.add(current)
        return clusters
    }

    private fun scoreSingleGlyph(
        strokes: List<List<StrokePoint>>,
        language: LanguageId
    ): List<String> {
        val combined = strokes.flatten()
        if (combined.isEmpty()) return emptyList()

        val resampled = normalizeAndResample(combined)
        val strokeCount = strokes.size

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in combined) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val spanW = (maxX - minX).coerceAtLeast(1f)
        val spanH = (maxY - minY).coerceAtLeast(1f)
        val aspect = spanW / spanH

        val first = resampled.first()
        val last = resampled.last()
        val startEndDist = hypot(last.x - first.x, last.y - first.y)
        val isClosed = startEndDist < 0.30f

        val hasTopHorizontalBar = strokes.any { st ->
            if (st.size < 2) return@any false
            val stW = st.maxOf { it.x } - st.minOf { it.x }
            val stH = st.maxOf { it.y } - st.minOf { it.y }
            val avgY = st.map { it.y }.average().toFloat()
            stW > spanW * 0.42f && stH < spanH * 0.28f && (avgY - minY) < spanH * 0.34f
        }

        // Handle ultra-narrow vertical strokes (l, i, 1, ।)
        if (aspect < 0.22f && strokeCount == 1) {
            return if (language == LanguageId.HINDI) {
                listOf("।", "र", "त", "न", "१")
            } else {
                listOf("l", "i", "1", "I", "|")
            }
        }
        if (aspect > 3.2f && strokeCount == 1) {
            return listOf("-", "_", "—", "ल", "न")
        }

        val templates = if (language == LanguageId.HINDI) HINDI_TEMPLATES else ENGLISH_TEMPLATES
        val ranked = templates.map { tmpl ->
            var score = cloudDistance(resampled, tmpl.points)
            if (strokeCount !in tmpl.strokesHint) score += 0.16f
            if (tmpl.closedLoopBias != isClosed) score += 0.10f
            if (language == LanguageId.HINDI && tmpl.topBarBias && !hasTopHorizontalBar) score += 0.14f
            tmpl.label to score
        }.sortedBy { it.second }

        return ranked.map { it.first }.distinct()
    }

    private fun cloudDistance(a: List<StrokePoint>, b: List<StrokePoint>): Float {
        val n = min(a.size, b.size)
        if (n == 0) return Float.MAX_VALUE
        var fwd = 0f
        var rev = 0f
        for (i in 0 until n) {
            fwd += hypot(a[i].x - b[i].x, a[i].y - b[i].y)
            rev += hypot(a[i].x - b[n - 1 - i].x, a[i].y - b[n - 1 - i].y)
        }
        return min(fwd, rev * 1.12f) / n
    }

    private fun normalizeAndResample(points: List<StrokePoint>): List<StrokePoint> {
        if (points.size == 1) {
            return List(RESAMPLE_N) { StrokePoint(0.5f, 0.5f) }
        }
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in points) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val scale = max(maxX - minX, maxY - minY).coerceAtLeast(1f)
        val norm = points.map {
            StrokePoint((it.x - minX) / scale, (it.y - minY) / scale)
        }

        var totalLen = 0f
        for (i in 1 until norm.size) {
            totalLen += hypot(norm[i].x - norm[i - 1].x, norm[i].y - norm[i - 1].y)
        }
        if (totalLen < 1e-4f) return List(RESAMPLE_N) { norm.first() }

        val step = totalLen / (RESAMPLE_N - 1)
        val out = ArrayList<StrokePoint>(RESAMPLE_N)
        out.add(norm.first())
        var acc = 0f
        var prev = norm.first()
        var idx = 1
        while (idx < norm.size && out.size < RESAMPLE_N) {
            val cur = norm[idx]
            val d = hypot(cur.x - prev.x, cur.y - prev.y)
            if (acc + d >= step) {
                val t = ((step - acc) / d).coerceIn(0f, 1f)
                val nx = prev.x + t * (cur.x - prev.x)
                val ny = prev.y + t * (cur.y - prev.y)
                val np = StrokePoint(nx, ny)
                out.add(np)
                prev = np
                acc = 0f
            } else {
                acc += d
                prev = cur
                idx++
            }
        }
        while (out.size < RESAMPLE_N) {
            out.add(norm.last())
        }
        return out
    }

    private fun tmpl(
        label: String,
        strokes: IntRange,
        closed: Boolean = false,
        topBar: Boolean = false,
        vararg coords: Float
    ): GlyphTemplate {
        val raw = ArrayList<StrokePoint>(coords.size / 2)
        var i = 0
        while (i + 1 < coords.size) {
            raw.add(StrokePoint(coords[i], coords[i + 1]))
            i += 2
        }
        return GlyphTemplate(
            label = label,
            strokesHint = strokes,
            closedLoopBias = closed,
            topBarBias = topBar,
            points = normalizeAndResample(raw)
        )
    }

    private val ENGLISH_TEMPLATES = listOf(
        tmpl("a", 1..2, true, false, 0.8f, 0.25f, 0.25f, 0.25f, 0.1f, 0.6f, 0.4f, 0.9f, 0.8f, 0.6f, 0.85f, 0.9f),
        tmpl("b", 1..2, true, false, 0.2f, 0.05f, 0.2f, 0.95f, 0.2f, 0.55f, 0.75f, 0.55f, 0.8f, 0.85f, 0.2f, 0.95f),
        tmpl("c", 1..1, false, false, 0.85f, 0.2f, 0.35f, 0.15f, 0.15f, 0.5f, 0.35f, 0.85f, 0.85f, 0.8f),
        tmpl("d", 1..2, true, false, 0.8f, 0.5f, 0.25f, 0.5f, 0.2f, 0.85f, 0.8f, 0.9f, 0.8f, 0.05f, 0.8f, 0.95f),
        tmpl("e", 1..1, false, false, 0.2f, 0.55f, 0.85f, 0.5f, 0.7f, 0.2f, 0.25f, 0.2f, 0.15f, 0.6f, 0.4f, 0.9f, 0.85f, 0.85f),
        tmpl("f", 2..2, false, false, 0.75f, 0.1f, 0.45f, 0.15f, 0.45f, 0.95f, 0.2f, 0.45f, 0.75f, 0.45f),
        tmpl("g", 1..2, true, false, 0.8f, 0.2f, 0.25f, 0.2f, 0.2f, 0.55f, 0.8f, 0.5f, 0.8f, 0.9f, 0.3f, 0.95f),
        tmpl("h", 1..2, false, false, 0.2f, 0.05f, 0.2f, 0.95f, 0.2f, 0.5f, 0.75f, 0.45f, 0.8f, 0.95f),
        tmpl("i", 2..2, false, false, 0.5f, 0.35f, 0.5f, 0.95f, 0.5f, 0.12f, 0.52f, 0.15f),
        tmpl("j", 1..2, false, false, 0.65f, 0.2f, 0.65f, 0.85f, 0.3f, 0.95f, 0.15f, 0.8f),
        tmpl("k", 2..3, false, false, 0.25f, 0.05f, 0.25f, 0.95f, 0.75f, 0.35f, 0.3f, 0.6f, 0.8f, 0.95f),
        tmpl("m", 1..3, false, false, 0.1f, 0.9f, 0.15f, 0.25f, 0.5f, 0.75f, 0.85f, 0.25f, 0.9f, 0.9f),
        tmpl("n", 1..2, false, false, 0.2f, 0.9f, 0.2f, 0.25f, 0.75f, 0.25f, 0.8f, 0.9f),
        tmpl("o", 1..1, true, false, 0.5f, 0.1f, 0.15f, 0.5f, 0.5f, 0.9f, 0.85f, 0.5f, 0.5f, 0.1f),
        tmpl("p", 1..2, true, false, 0.2f, 0.95f, 0.2f, 0.15f, 0.8f, 0.2f, 0.8f, 0.55f, 0.2f, 0.55f),
        tmpl("r", 1..2, false, false, 0.25f, 0.9f, 0.25f, 0.25f, 0.5f, 0.2f, 0.85f, 0.25f),
        tmpl("s", 1..1, false, false, 0.8f, 0.18f, 0.25f, 0.2f, 0.25f, 0.45f, 0.8f, 0.58f, 0.78f, 0.88f, 0.2f, 0.88f),
        tmpl("t", 2..2, false, false, 0.5f, 0.08f, 0.5f, 0.9f, 0.75f, 0.9f, 0.2f, 0.35f, 0.8f, 0.35f),
        tmpl("u", 1..1, false, false, 0.2f, 0.2f, 0.22f, 0.85f, 0.78f, 0.85f, 0.8f, 0.2f),
        tmpl("v", 1..1, false, false, 0.15f, 0.2f, 0.5f, 0.9f, 0.85f, 0.2f),
        tmpl("w", 1..2, false, false, 0.1f, 0.2f, 0.3f, 0.9f, 0.5f, 0.4f, 0.7f, 0.9f, 0.9f, 0.2f),
        tmpl("x", 2..2, false, false, 0.15f, 0.15f, 0.85f, 0.85f, 0.85f, 0.15f, 0.15f, 0.85f),
        tmpl("y", 1..2, false, false, 0.2f, 0.15f, 0.5f, 0.55f, 0.8f, 0.15f, 0.35f, 0.95f),
        tmpl("z", 1..1, false, false, 0.15f, 0.2f, 0.85f, 0.2f, 0.15f, 0.85f, 0.85f, 0.85f),
        tmpl("2", 1..1, false, false, 0.2f, 0.25f, 0.55f, 0.1f, 0.85f, 0.3f, 0.2f, 0.9f, 0.85f, 0.9f),
        tmpl("3", 1..1, false, false, 0.2f, 0.15f, 0.8f, 0.25f, 0.4f, 0.5f, 0.85f, 0.72f, 0.2f, 0.9f),
        tmpl("5", 1..2, false, false, 0.8f, 0.15f, 0.2f, 0.15f, 0.2f, 0.48f, 0.8f, 0.55f, 0.75f, 0.9f, 0.2f, 0.88f),
        tmpl("7", 1..2, false, false, 0.15f, 0.15f, 0.85f, 0.15f, 0.35f, 0.92f),
        tmpl("8", 1..1, true, false, 0.5f, 0.1f, 0.2f, 0.3f, 0.8f, 0.7f, 0.5f, 0.9f, 0.2f, 0.7f, 0.8f, 0.3f, 0.5f, 0.1f)
    )

    private val HINDI_TEMPLATES = listOf(
        tmpl("अ", 2..5, false, true, 0.2f, 0.2f, 0.6f, 0.3f, 0.3f, 0.5f, 0.6f, 0.75f, 0.2f, 0.8f, 0.8f, 0.15f, 0.8f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("आ", 3..6, false, true, 0.15f, 0.2f, 0.5f, 0.35f, 0.25f, 0.55f, 0.5f, 0.8f, 0.7f, 0.15f, 0.7f, 0.95f, 0.9f, 0.15f, 0.9f, 0.95f, 0.05f, 0.1f, 0.95f, 0.1f),
        tmpl("इ", 2..3, false, true, 0.7f, 0.15f, 0.3f, 0.25f, 0.7f, 0.55f, 0.3f, 0.75f, 0.75f, 0.95f, 0.1f, 0.1f, 0.9f, 0.1f),
        tmpl("उ", 2..3, false, true, 0.2f, 0.2f, 0.75f, 0.25f, 0.35f, 0.5f, 0.78f, 0.72f, 0.2f, 0.88f, 0.1f, 0.1f, 0.9f, 0.1f),
        tmpl("क", 2..4, false, true, 0.5f, 0.1f, 0.5f, 0.95f, 0.2f, 0.45f, 0.85f, 0.5f, 0.85f, 0.8f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("ख", 2..4, false, true, 0.2f, 0.2f, 0.35f, 0.5f, 0.2f, 0.8f, 0.8f, 0.8f, 0.8f, 0.1f, 0.8f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("ग", 2..4, false, true, 0.35f, 0.15f, 0.35f, 0.7f, 0.2f, 0.65f, 0.78f, 0.15f, 0.78f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("च", 2..4, false, true, 0.2f, 0.5f, 0.5f, 0.5f, 0.4f, 0.8f, 0.8f, 0.75f, 0.8f, 0.15f, 0.8f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("ज", 2..4, false, true, 0.2f, 0.5f, 0.4f, 0.8f, 0.2f, 0.7f, 0.5f, 0.5f, 0.8f, 0.5f, 0.8f, 0.15f, 0.8f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("त", 2..3, false, true, 0.25f, 0.9f, 0.25f, 0.5f, 0.75f, 0.5f, 0.75f, 0.15f, 0.75f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("न", 2..4, false, true, 0.25f, 0.55f, 0.75f, 0.55f, 0.75f, 0.15f, 0.75f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("प", 2..3, false, true, 0.25f, 0.15f, 0.25f, 0.7f, 0.78f, 0.7f, 0.78f, 0.15f, 0.78f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("ब", 2..4, false, true, 0.75f, 0.45f, 0.25f, 0.5f, 0.25f, 0.8f, 0.75f, 0.8f, 0.75f, 0.15f, 0.75f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("म", 2..4, false, true, 0.3f, 0.15f, 0.3f, 0.7f, 0.78f, 0.55f, 0.78f, 0.15f, 0.78f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("य", 2..3, false, true, 0.25f, 0.2f, 0.45f, 0.45f, 0.25f, 0.7f, 0.78f, 0.7f, 0.78f, 0.15f, 0.78f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("र", 2..2, false, true, 0.25f, 0.15f, 0.65f, 0.4f, 0.25f, 0.58f, 0.72f, 0.92f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("ल", 2..4, false, true, 0.2f, 0.85f, 0.25f, 0.45f, 0.5f, 0.65f, 0.8f, 0.45f, 0.8f, 0.15f, 0.8f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("व", 2..3, false, true, 0.75f, 0.45f, 0.25f, 0.55f, 0.75f, 0.78f, 0.75f, 0.15f, 0.75f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("स", 2..4, false, true, 0.25f, 0.2f, 0.5f, 0.5f, 0.25f, 0.6f, 0.55f, 0.9f, 0.78f, 0.15f, 0.78f, 0.95f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("ह", 2..3, false, true, 0.55f, 0.15f, 0.55f, 0.32f, 0.25f, 0.45f, 0.65f, 0.6f, 0.35f, 0.85f, 0.75f, 0.9f, 0.1f, 0.1f, 0.95f, 0.1f),
        tmpl("नही", 3..7, false, true, 0.2f, 0.5f, 0.45f, 0.5f, 0.45f, 0.2f, 0.45f, 0.9f, 0.7f, 0.4f, 0.65f, 0.7f, 0.9f, 0.9f, 0.1f, 0.1f, 0.95f, 0.1f)
    )
}
