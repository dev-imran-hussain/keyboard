package com.fastkeyboard.ime.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.language.StrokePoint
import kotlin.math.abs

/**
 * M3 Expressive finger-drawing canvas for English and Hindi handwriting input:
 * - Tonal rounded surface container pad with crisp baseline/x-height guidelines
 * - Empty-state prompt watermark that vanishes as soon as strokes begin
 * - High-responsiveness quadratic-smoothed ink rendering
 */
@SuppressLint("ViewConstructor")
class HandwritingCanvasView(
    context: Context,
    private val onStrokesUpdated: (List<List<StrokePoint>>) -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private var theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark
    private var activeLanguage: LanguageId = LanguageId.ENGLISH

    private val padPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val padBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val padRect = RectF()

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 4.8f * density
        color = 0xFFF8FAFC.toInt()
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
        color = 0x33FFFFFF
    }
    private val hintTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 13f * density
    }

    private val finishedPaths = ArrayList<Path>()
    private val finishedStrokes = ArrayList<List<StrokePoint>>()
    private var activePath: Path? = null
    private var activeStroke: ArrayList<StrokePoint>? = null
    private var lastX = 0f
    private var lastY = 0f

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        contentDescription = "Handwriting drawing area"
        applyTheme(theme)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens) {
        theme = newTheme
        val palette = PanelPalette.from(newTheme)
        setBackgroundColor(palette.panelBg)
        padPaint.color = palette.containerLow
        padBorderPaint.color = palette.hairline
        strokePaint.color = palette.textPrimary
        guidePaint.color = (palette.textSecondary and 0x00FFFFFF) or (0x36 shl 24)
        hintTextPaint.color = (palette.textSecondary and 0x00FFFFFF) or (0x99 shl 24)
        invalidate()
    }

    fun setLanguage(language: LanguageId) {
        activeLanguage = language
        invalidate()
    }

    fun clear() {
        finishedPaths.clear()
        finishedStrokes.clear()
        activePath = null
        activeStroke = null
        onStrokesUpdated(emptyList())
        invalidate()
    }

    fun hasStrokes(): Boolean = finishedStrokes.isNotEmpty() || activeStroke != null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val padMarginH = 6f * density
        val padMarginV = 4f * density
        val radius = 16f * density
        padRect.set(padMarginH, padMarginV, width - padMarginH, height - padMarginV)
        canvas.drawRoundRect(padRect, radius, radius, padPaint)
        canvas.drawRoundRect(padRect, radius, radius, padBorderPaint)

        val topGuide = padRect.top + padRect.height() * 0.28f
        val baseGuide = padRect.top + padRect.height() * 0.74f
        canvas.drawLine(padRect.left + 14f * density, topGuide, padRect.right - 14f * density, topGuide, guidePaint)
        canvas.drawLine(padRect.left + 14f * density, baseGuide, padRect.right - 14f * density, baseGuide, guidePaint)

        if (!hasStrokes()) {
            val prompt = if (activeLanguage == LanguageId.HINDI) {
                "यहाँ हिन्दी अक्षर या शब्द लिखें (जैसे: न, क, म)"
            } else {
                "Write letters or short words here"
            }
            val baseline = -(hintTextPaint.ascent() + hintTextPaint.descent()) / 2f
            canvas.drawText(prompt, padRect.centerX(), padRect.centerY() + baseline, hintTextPaint)
        }

        for (i in finishedPaths.indices) {
            canvas.drawPath(finishedPaths[i], strokePaint)
        }
        activePath?.let { canvas.drawPath(it, strokePaint) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val p = Path().apply { moveTo(x, y) }
                activePath = p
                activeStroke = arrayListOf(StrokePoint(x, y))
                lastX = x
                lastY = y
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val p = activePath ?: return false
                val pts = activeStroke ?: return false
                if (abs(x - lastX) >= 2f || abs(y - lastY) >= 2f) {
                    p.quadTo(lastX, lastY, (x + lastX) / 2f, (y + lastY) / 2f)
                    pts.add(StrokePoint(x, y))
                    lastX = x
                    lastY = y
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val p = activePath
                val pts = activeStroke
                if (p != null && pts != null) {
                    p.lineTo(x, y)
                    pts.add(StrokePoint(x, y))
                    finishedPaths.add(p)
                    finishedStrokes.add(pts)
                }
                activePath = null
                activeStroke = null
                onStrokesUpdated(finishedStrokes.toList())
                invalidate()
                return true
            }
        }
        return false
    }
}
