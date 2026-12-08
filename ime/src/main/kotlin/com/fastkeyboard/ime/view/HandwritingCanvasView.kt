package com.fastkeyboard.ime.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.language.StrokePoint
import kotlin.math.abs

/**
 * High-responsiveness dark finger-drawing canvas for English and Hindi handwriting input.
 */
@SuppressLint("ViewConstructor")
class HandwritingCanvasView(
    context: Context,
    private val onStrokesUpdated: (List<List<StrokePoint>>) -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private var theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 5f * density
        color = 0xFFF8FAFC.toInt()
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
        color = 0x33FFFFFF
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
        applyTheme(theme)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens) {
        theme = newTheme
        setBackgroundColor(newTheme.backgroundColor)
        strokePaint.color = newTheme.keyTextColor
        guidePaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x33 shl 24)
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
        if (width > 0 && height > 0) {
            val topGuide = height * 0.25f
            val baseGuide = height * 0.72f
            canvas.drawLine(12f * density, topGuide, width - 12f * density, topGuide, guidePaint)
            canvas.drawLine(12f * density, baseGuide, width - 12f * density, baseGuide, guidePaint)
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
