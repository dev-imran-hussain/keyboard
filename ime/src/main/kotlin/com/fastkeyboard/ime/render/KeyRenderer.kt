package com.fastkeyboard.ime.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.fastkeyboard.core.model.KeyType
import com.fastkeyboard.core.model.KeyboardState
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.core.model.ShiftState
import com.fastkeyboard.core.model.ThemeType
import com.fastkeyboard.ime.layout.PositionedKey

/**
 * Draws keyboard background (solid, gradient, or cached photo bitmap) and key caps
 * directly onto a Canvas using pre-allocated Paint/Rect/Shader objects.
 * Performs zero object allocations inside draw().
 */
class KeyRenderer(
    private var theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark,
    private val density: Float
) {
    private val bgGradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bgBitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bgScrimPaint = Paint().apply { style = Paint.Style.FILL }

    private val keyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val functionalKeyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedKeyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val accentKeyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val shiftIndicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
        textSize = 20f * density
    }
    private val functionalLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14f * density
    }
    private val hintPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.DEFAULT
        textSize = 9.5f * density
    }

    private val srcBitmapRect = Rect()
    private val dstBitmapRect = RectF()
    private val hsvScratch = FloatArray(3).apply {
        this[1] = 0.88f
        this[2] = 0.98f
    }

    private var cornerRadiusPx: Float = theme.cornerRadiusDp * density
    private var currentKeySizeScale: Float = 1.0f
    private var backgroundBitmap: Bitmap? = null
    private var gradientShader: LinearGradient? = null
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var rgbHue: Float = -1f

    init {
        applyTheme(theme, backgroundBitmap = null, customTypeface = null)
    }

    fun applyTheme(
        newTheme: KeyboardThemeTokens,
        backgroundBitmap: Bitmap?,
        customTypeface: Typeface?
    ) {
        theme = newTheme
        this.backgroundBitmap = backgroundBitmap
        if (backgroundBitmap != null && !backgroundBitmap.isRecycled) {
            srcBitmapRect.set(0, 0, backgroundBitmap.width, backgroundBitmap.height)
        }

        keyBgPaint.color = newTheme.keyBackgroundColor
        functionalKeyBgPaint.color = newTheme.functionalKeyBackgroundColor
        pressedKeyBgPaint.color = newTheme.keyPressedColor
        accentKeyBgPaint.color = newTheme.accentColor
        shiftIndicatorPaint.color = newTheme.accentColor
        borderPaint.color = newTheme.keyBorderColor
        labelPaint.color = newTheme.keyTextColor
        functionalLabelPaint.color = newTheme.functionalKeyTextColor
        hintPaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x99 shl 24)
        bgScrimPaint.color = if (isColorDark(newTheme.keyTextColor)) 0x22FFFFFF else 0x33000000

        val resolvedTypeface = customTypeface ?: Typeface.DEFAULT
        labelPaint.typeface = resolvedTypeface
        functionalLabelPaint.typeface = Typeface.create(resolvedTypeface, Typeface.BOLD)
        hintPaint.typeface = resolvedTypeface

        cornerRadiusPx = newTheme.cornerRadiusDp * density
        if (!newTheme.isRgbAnimated) {
            rgbHue = -1f
        }
        rebuildGradientIfNeeded()
    }

    fun updateSurfaceSize(width: Int, height: Int) {
        if (surfaceWidth == width && surfaceHeight == height) return
        surfaceWidth = width
        surfaceHeight = height
        dstBitmapRect.set(0f, 0f, width.toFloat(), height.toFloat())
        rebuildGradientIfNeeded()
    }

    fun updateRgbHue(hue: Float) {
        rgbHue = hue
        hsvScratch[0] = hue
        val rgbColor = Color.HSVToColor(hsvScratch)
        val borderColor = (rgbColor and 0x00FFFFFF) or (0xCC shl 24)
        borderPaint.color = borderColor
        accentKeyBgPaint.color = rgbColor
        shiftIndicatorPaint.color = rgbColor
    }

    fun applyKeySizeScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.15f)
        if (clamped == currentKeySizeScale) return
        currentKeySizeScale = clamped
        labelPaint.textSize = 20f * density * clamped
        functionalLabelPaint.textSize = 14f * density * clamped
        hintPaint.textSize = 9.5f * density * clamped
    }

    fun draw(
        canvas: Canvas,
        rows: List<List<PositionedKey>>,
        state: KeyboardState,
        pressedKeyIds: Set<String>
    ) {
        drawBackground(canvas)

        val charBaselineOffset = -(labelPaint.ascent() + labelPaint.descent()) / 2f
        val funcBaselineOffset = -(functionalLabelPaint.ascent() + functionalLabelPaint.descent()) / 2f

        for (r in rows.indices) {
            val row = rows[r]
            for (k in row.indices) {
                val key = row[k]
                val spec = key.spec
                val rect = key.rect
                val isPressed = pressedKeyIds.contains(spec.id)

                val bgPaint = when {
                    spec.type == KeyType.SPACE && state.isCursorGestureActive -> accentKeyBgPaint
                    isPressed -> pressedKeyBgPaint
                    spec.type == KeyType.ENTER -> accentKeyBgPaint
                    spec.type == KeyType.SHIFT && state.shiftState == ShiftState.CAPS_LOCK -> accentKeyBgPaint
                    spec.isFunctional -> functionalKeyBgPaint
                    else -> keyBgPaint
                }

                canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, bgPaint)

                if (theme.showKeyBorders || (theme.isRgbAnimated && rgbHue >= 0f)) {
                    canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, borderPaint)
                }

                if (spec.type == KeyType.SHIFT && state.shiftState == ShiftState.SHIFTED_ONCE) {
                    val indicatorWidth = rect.width() * 0.32f
                    val indicatorY = rect.bottom - 5f * density
                    canvas.drawLine(
                        rect.centerX() - indicatorWidth / 2f,
                        indicatorY,
                        rect.centerX() + indicatorWidth / 2f,
                        indicatorY,
                        shiftIndicatorPaint
                    )
                }

                val hint = spec.hintLabel
                if (hint != null) {
                    canvas.drawText(
                        hint,
                        rect.right - 4.5f * density,
                        rect.top + 11f * density,
                        hintPaint
                    )
                }

                val label = resolveLabel(key, state)
                val useFuncPaint = spec.isFunctional || spec.type == KeyType.SPACE || label.length > 2
                val textPaint = if (useFuncPaint) functionalLabelPaint else labelPaint
                val baselineOffset = if (useFuncPaint) funcBaselineOffset else charBaselineOffset

                val centerX = rect.centerX()
                val centerY = rect.centerY() + baselineOffset
                canvas.drawText(label, centerX, centerY, textPaint)
            }
        }
    }

    private fun drawBackground(canvas: Canvas) {
        val bmp = backgroundBitmap
        if (theme.type == ThemeType.CUSTOM_PHOTO && bmp != null && !bmp.isRecycled && surfaceWidth > 0) {
            updateAspectCropRect(bmp.width, bmp.height, surfaceWidth, surfaceHeight)
            canvas.drawBitmap(bmp, srcBitmapRect, dstBitmapRect, bgBitmapPaint)
            canvas.drawRect(dstBitmapRect, bgScrimPaint)
            return
        }
        val shader = gradientShader
        if (theme.type == ThemeType.GRADIENT && shader != null && surfaceWidth > 0) {
            bgGradientPaint.shader = shader
            canvas.drawRect(dstBitmapRect, bgGradientPaint)
            return
        }
        canvas.drawColor(theme.backgroundColor)
    }

    private fun updateAspectCropRect(bmpW: Int, bmpH: Int, viewW: Int, viewH: Int) {
        if (bmpW <= 0 || bmpH <= 0 || viewW <= 0 || viewH <= 0) return
        val bmpAspect = bmpW.toFloat() / bmpH
        val viewAspect = viewW.toFloat() / viewH
        if (bmpAspect > viewAspect) {
            val cropW = (bmpH * viewAspect).toInt().coerceIn(1, bmpW)
            val left = (bmpW - cropW) / 2
            srcBitmapRect.set(left, 0, left + cropW, bmpH)
        } else {
            val cropH = (bmpW / viewAspect).toInt().coerceIn(1, bmpH)
            val top = (bmpH - cropH) / 2
            srcBitmapRect.set(0, top, bmpW, top + cropH)
        }
    }

    private fun rebuildGradientIfNeeded() {
        if (theme.type != ThemeType.GRADIENT || surfaceWidth <= 0 || surfaceHeight <= 0) {
            gradientShader = null
            return
        }
        gradientShader = LinearGradient(
            0f,
            0f,
            surfaceWidth.toFloat(),
            surfaceHeight.toFloat(),
            theme.backgroundColor,
            theme.backgroundSecondaryColor,
            Shader.TileMode.CLAMP
        )
    }

    private fun isColorDark(argb: Int): Boolean {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return luma < 128.0
    }

    private fun resolveLabel(key: PositionedKey, state: KeyboardState): String {
        val spec = key.spec
        return when (spec.type) {
            KeyType.SHIFT -> when (state.shiftState) {
                ShiftState.LOWERCASE -> "⇧"
                ShiftState.SHIFTED_ONCE -> "⬆"
                ShiftState.CAPS_LOCK -> "⇪"
            }
            KeyType.LANGUAGE_SWITCH -> state.activeLanguage.displayLabel
            KeyType.SPACE -> when {
                state.isCursorGestureActive -> "◀ Cursor ▶"
                state.isIncognito -> "Incognito"
                state.activeLanguage == com.fastkeyboard.core.model.LanguageId.HINDI -> "हिन्दी"
                state.activeLanguage == com.fastkeyboard.core.model.LanguageId.HINGLISH -> "Hinglish"
                else -> "English"
            }
            KeyType.CHARACTER -> if (state.isUppercaseActive) spec.shiftedLabel else spec.primaryLabel
            else -> spec.primaryLabel
        }
    }
}
