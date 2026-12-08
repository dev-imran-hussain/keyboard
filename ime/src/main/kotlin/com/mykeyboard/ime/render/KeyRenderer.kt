package com.mykeyboard.ime.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.mykeyboard.core.model.EditorActionType
import com.mykeyboard.core.model.KeyType
import com.mykeyboard.core.model.KeyboardMode
import com.mykeyboard.core.model.KeyboardState
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.ShiftState
import com.mykeyboard.core.model.StylishFontStyle
import com.mykeyboard.core.model.ThemeType
import com.mykeyboard.core.text.UnicodeFontStyler
import com.mykeyboard.ime.layout.PositionedKey
import kotlin.math.min

/**
 * High-speed Canvas keyboard renderer aligned with Material Design 3 Expressive:
 * - Zero object allocations inside draw()
 * - Vector-drawn Canvas icons for Shift, Backspace, Enter/Search/Send/Done, and Globe
 * - Automatic high-contrast onAccent color computation (>= 4.5:1)
 * - Pill-shaped Spacebar & Enter in Rounded style for expressive shape contrast
 */
class KeyRenderer(
    private var theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark,
    private val density: Float
) {
    private val bgGradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bgBitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bgScrimPaint = Paint().apply { style = Paint.Style.FILL }

    private val keyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val keyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x36000000
    }
    private val shadowRectScratch = RectF()
    private val functionalKeyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedKeyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val accentKeyBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val shiftIndicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.5f * density
    }
    private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.9f * density
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val iconPath = Path()
    private val iconRectScratch = RectF()

    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
        textSize = 21.5f * density
    }
    private val functionalLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14f * density
    }
    private val accentLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14f * density
    }
    private val hintPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.DEFAULT
        textSize = 10f * density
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
    private var onAccentColor: Int = 0xFFFFFFFF.toInt()

    private var staticCacheBitmap: Bitmap? = null
    private var staticCacheCanvas: Canvas? = null
    private var staticCacheDirty: Boolean = true
    private var cachedRowsRef: List<List<PositionedKey>>? = null
    private var cachedShiftState: ShiftState? = null
    private var cachedKeyboardMode: KeyboardMode? = null
    private var cachedLanguage: LanguageId? = null
    private var cachedIncognito: Boolean = false
    private var cachedFormFactor: LayoutFormFactor? = null
    private var cachedFontStyle: StylishFontStyle? = null
    private var cachedEditorAction: EditorActionType? = null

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

        onAccentColor = computeContrastForeground(newTheme.accentColor)
        keyBgPaint.color = newTheme.keyBackgroundColor
        functionalKeyBgPaint.color = newTheme.functionalKeyBackgroundColor
        pressedKeyBgPaint.color = newTheme.keyPressedColor
        accentKeyBgPaint.color = newTheme.accentColor
        shiftIndicatorPaint.color = newTheme.accentColor
        borderPaint.color = newTheme.keyBorderColor
        labelPaint.color = newTheme.keyTextColor
        functionalLabelPaint.color = newTheme.functionalKeyTextColor
        accentLabelPaint.color = onAccentColor
        hintPaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0xB3 shl 24)
        bgScrimPaint.color = if (isColorDark(newTheme.keyTextColor)) 0x26FFFFFF else 0x42000000

        // Ensure legible labels over transparent photo backgrounds
        if (newTheme.type == ThemeType.CUSTOM_PHOTO && newTheme.keyTransparency > 0.30f) {
            val shadowColor = if (isColorDark(newTheme.keyTextColor)) 0x99FFFFFF.toInt() else 0xAA000000.toInt()
            labelPaint.setShadowLayer(2.5f * density, 0f, 1f * density, shadowColor)
            functionalLabelPaint.setShadowLayer(2f * density, 0f, 1f * density, shadowColor)
        } else {
            labelPaint.clearShadowLayer()
            functionalLabelPaint.clearShadowLayer()
        }

        val resolvedTypeface = customTypeface ?: Typeface.DEFAULT
        labelPaint.typeface = resolvedTypeface
        functionalLabelPaint.typeface = Typeface.create(resolvedTypeface, Typeface.BOLD)
        accentLabelPaint.typeface = Typeface.create(resolvedTypeface, Typeface.BOLD)
        hintPaint.typeface = resolvedTypeface

        cornerRadiusPx = newTheme.cornerRadiusDp * density
        if (!newTheme.isRgbAnimated) {
            rgbHue = -1f
        }
        staticCacheDirty = true
        rebuildGradientIfNeeded()
    }

    fun updateSurfaceSize(width: Int, height: Int) {
        if (surfaceWidth == width && surfaceHeight == height) return
        surfaceWidth = width
        surfaceHeight = height
        dstBitmapRect.set(0f, 0f, width.toFloat(), height.toFloat())
        staticCacheDirty = true
        rebuildGradientIfNeeded()
    }

    fun releaseCaches() {
        staticCacheCanvas = null
        val old = staticCacheBitmap
        staticCacheBitmap = null
        if (old != null && !old.isRecycled) {
            old.recycle()
        }
        staticCacheDirty = true
    }

    fun updateRgbHue(hue: Float) {
        rgbHue = hue
        hsvScratch[0] = hue
        val rgbColor = Color.HSVToColor(hsvScratch)
        val borderColor = (rgbColor and 0x00FFFFFF) or (0xCC shl 24)
        borderPaint.color = borderColor
        accentKeyBgPaint.color = rgbColor
        shiftIndicatorPaint.color = rgbColor
        onAccentColor = computeContrastForeground(rgbColor)
        accentLabelPaint.color = onAccentColor
    }

    fun applyKeySizeScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.50f)
        if (clamped == currentKeySizeScale) return
        currentKeySizeScale = clamped
        labelPaint.textSize = 21.5f * density * clamped
        functionalLabelPaint.textSize = 14f * density * clamped
        accentLabelPaint.textSize = 14f * density * clamped
        hintPaint.textSize = 10f * density * clamped
        staticCacheDirty = true
    }

    fun draw(
        canvas: Canvas,
        rows: List<List<PositionedKey>>,
        state: KeyboardState,
        pressedKeyIds: Set<String>
    ) {
        val charBaselineOffset = -(labelPaint.ascent() + labelPaint.descent()) / 2f
        val funcBaselineOffset = -(functionalLabelPaint.ascent() + functionalLabelPaint.descent()) / 2f

        val canUseStaticLayer = surfaceWidth > 0 &&
            surfaceHeight > 0 &&
            !(theme.isRgbAnimated && rgbHue >= 0f)

        if (!canUseStaticLayer) {
            drawBackground(canvas)
            drawRows(canvas, rows, state, pressedKeyIds, charBaselineOffset, funcBaselineOffset)
            return
        }

        val cacheValid = !staticCacheDirty &&
            staticCacheBitmap != null &&
            staticCacheBitmap?.isRecycled == false &&
            staticCacheBitmap?.width == surfaceWidth &&
            staticCacheBitmap?.height == surfaceHeight &&
            cachedRowsRef === rows &&
            cachedShiftState == state.shiftState &&
            cachedKeyboardMode == state.keyboardMode &&
            cachedLanguage == state.activeLanguage &&
            cachedIncognito == state.isIncognito &&
            cachedFormFactor == state.formFactor &&
            cachedFontStyle == state.activeFontStyle &&
            cachedEditorAction == state.editorAction

        if (!cacheValid) {
            rebuildStaticLayer(rows, state, charBaselineOffset, funcBaselineOffset)
        }

        val layerBmp = staticCacheBitmap
        if (layerBmp != null && !layerBmp.isRecycled) {
            canvas.drawBitmap(layerBmp, 0f, 0f, null)
            for (r in rows.indices) {
                val row = rows[r]
                for (k in row.indices) {
                    val key = row[k]
                    val isPressed = pressedKeyIds.contains(key.spec.id)
                    val isCursorHighlight = key.spec.type == KeyType.SPACE && state.isCursorGestureActive
                    if (isPressed || isCursorHighlight) {
                        drawSingleKey(canvas, key, state, isPressed, charBaselineOffset, funcBaselineOffset)
                    }
                }
            }
        } else {
            drawBackground(canvas)
            drawRows(canvas, rows, state, pressedKeyIds, charBaselineOffset, funcBaselineOffset)
        }
    }

    private fun rebuildStaticLayer(
        rows: List<List<PositionedKey>>,
        state: KeyboardState,
        charBaselineOffset: Float,
        funcBaselineOffset: Float
    ) {
        val existing = staticCacheBitmap
        val targetBitmap = if (
            existing != null &&
            !existing.isRecycled &&
            existing.width == surfaceWidth &&
            existing.height == surfaceHeight
        ) {
            existing.eraseColor(Color.TRANSPARENT)
            existing
        } else {
            if (existing != null && !existing.isRecycled) {
                existing.recycle()
            }
            Bitmap.createBitmap(surfaceWidth, surfaceHeight, Bitmap.Config.ARGB_8888)
        }
        val cacheCanvas = staticCacheCanvas?.apply { setBitmap(targetBitmap) } ?: Canvas(targetBitmap)
        staticCacheBitmap = targetBitmap
        staticCacheCanvas = cacheCanvas

        drawBackground(cacheCanvas)
        drawRows(cacheCanvas, rows, state, emptySet(), charBaselineOffset, funcBaselineOffset, suppressCursorHighlight = true)

        cachedRowsRef = rows
        cachedShiftState = state.shiftState
        cachedKeyboardMode = state.keyboardMode
        cachedLanguage = state.activeLanguage
        cachedIncognito = state.isIncognito
        cachedFormFactor = state.formFactor
        cachedFontStyle = state.activeFontStyle
        cachedEditorAction = state.editorAction
        staticCacheDirty = false
    }

    private fun drawRows(
        canvas: Canvas,
        rows: List<List<PositionedKey>>,
        state: KeyboardState,
        pressedKeyIds: Set<String>,
        charBaselineOffset: Float,
        funcBaselineOffset: Float,
        suppressCursorHighlight: Boolean = false
    ) {
        for (r in rows.indices) {
            val row = rows[r]
            for (k in row.indices) {
                val key = row[k]
                val isPressed = pressedKeyIds.contains(key.spec.id)
                drawSingleKey(
                    canvas = canvas,
                    key = key,
                    state = state,
                    isPressed = isPressed,
                    charBaselineOffset = charBaselineOffset,
                    funcBaselineOffset = funcBaselineOffset,
                    suppressCursorHighlight = suppressCursorHighlight
                )
            }
        }
    }

    private fun drawSingleKey(
        canvas: Canvas,
        key: PositionedKey,
        state: KeyboardState,
        isPressed: Boolean,
        charBaselineOffset: Float,
        funcBaselineOffset: Float,
        suppressCursorHighlight: Boolean = false
    ) {
        val spec = key.spec
        val rect = key.rect

        val isCursorActive = !suppressCursorHighlight && spec.type == KeyType.SPACE && state.isCursorGestureActive
        val isAccentFill = !isPressed && (
            isCursorActive ||
                spec.type == KeyType.ENTER ||
                (spec.type == KeyType.SHIFT && state.shiftState == ShiftState.CAPS_LOCK)
            )

        val bgPaint = when {
            isCursorActive -> accentKeyBgPaint
            isPressed -> pressedKeyBgPaint
            isAccentFill -> accentKeyBgPaint
            spec.isFunctional -> functionalKeyBgPaint
            else -> keyBgPaint
        }

        // Expressive M3 shape contrast: pill silhouette for Spacebar & Enter when Rounded theme is active
        val radius = if (
            cornerRadiusPx >= 5f * density &&
            (spec.type == KeyType.SPACE || spec.type == KeyType.ENTER)
        ) {
            min(rect.height() * 0.48f, 22f * density)
        } else {
            cornerRadiusPx
        }

        if (!isPressed && !theme.showKeyBorders && theme.keyTransparency < 0.35f) {
            shadowRectScratch.set(rect.left, rect.top + 1.2f * density, rect.right, rect.bottom + 1.4f * density)
            canvas.drawRoundRect(shadowRectScratch, radius, radius, keyShadowPaint)
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        if (theme.showKeyBorders || (theme.isRgbAnimated && rgbHue >= 0f)) {
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
        }

        val hint = spec.hintLabel
        if (hint != null) {
            val hintTop = rect.top + min(11.5f * density, rect.height() * 0.34f)
            canvas.drawText(
                hint,
                rect.right - 5f * density,
                hintTop,
                hintPaint
            )
        }

        val fgColor = when {
            isAccentFill -> onAccentColor
            spec.isFunctional -> theme.functionalKeyTextColor
            else -> theme.keyTextColor
        }

        when (spec.type) {
            KeyType.SHIFT -> drawShiftIcon(canvas, rect, state.shiftState, fgColor)
            KeyType.BACKSPACE -> drawBackspaceIcon(canvas, rect, fgColor)
            KeyType.ENTER -> drawEnterIcon(canvas, rect, state.editorAction, fgColor)
            KeyType.LANGUAGE_SWITCH -> drawGlobeIcon(canvas, rect, fgColor)
            else -> {
                val label = resolveLabel(key, state, suppressCursorHighlight)
                val useFuncPaint = spec.isFunctional || spec.type == KeyType.SPACE || label.length > 2
                val textPaint = when {
                    isAccentFill -> accentLabelPaint
                    useFuncPaint -> functionalLabelPaint
                    else -> labelPaint
                }
                val baselineOffset = if (useFuncPaint) funcBaselineOffset else charBaselineOffset
                canvas.drawText(label, rect.centerX(), rect.centerY() + baselineOffset, textPaint)
            }
        }
    }

    private fun drawShiftIcon(canvas: Canvas, rect: RectF, shiftState: ShiftState, fgColor: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = min(rect.width(), rect.height()) * 0.24f * currentKeySizeScale.coerceAtMost(1.22f)

        iconPath.reset()
        iconPath.moveTo(cx, cy - s)
        iconPath.lineTo(cx + s * 0.95f, cy + s * 0.05f)
        iconPath.lineTo(cx + s * 0.42f, cy + s * 0.05f)
        iconPath.lineTo(cx + s * 0.42f, cy + s * 0.78f)
        iconPath.lineTo(cx - s * 0.42f, cy + s * 0.78f)
        iconPath.lineTo(cx - s * 0.42f, cy + s * 0.05f)
        iconPath.lineTo(cx - s * 0.95f, cy + s * 0.05f)
        iconPath.close()

        when (shiftState) {
            ShiftState.LOWERCASE -> {
                iconStrokePaint.color = fgColor
                canvas.drawPath(iconPath, iconStrokePaint)
            }
            ShiftState.SHIFTED_ONCE -> {
                iconFillPaint.color = theme.accentColor
                canvas.drawPath(iconPath, iconFillPaint)
                val barY = cy + s * 1.08f
                shiftIndicatorPaint.color = theme.accentColor
                canvas.drawLine(cx - s * 0.55f, barY, cx + s * 0.55f, barY, shiftIndicatorPaint)
            }
            ShiftState.CAPS_LOCK -> {
                iconFillPaint.color = fgColor
                canvas.drawPath(iconPath, iconFillPaint)
                val barY = cy + s * 1.12f
                shiftIndicatorPaint.color = fgColor
                canvas.drawLine(cx - s * 0.62f, barY, cx + s * 0.62f, barY, shiftIndicatorPaint)
            }
        }
    }

    private fun drawBackspaceIcon(canvas: Canvas, rect: RectF, fgColor: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val w = min(rect.width(), rect.height()) * 0.28f * currentKeySizeScale.coerceAtMost(1.2f)
        val h = w * 0.72f

        iconStrokePaint.color = fgColor
        iconPath.reset()
        iconPath.moveTo(cx - w, cy)
        iconPath.lineTo(cx - w * 0.42f, cy - h)
        iconPath.lineTo(cx + w * 0.92f, cy - h)
        iconPath.lineTo(cx + w * 0.92f, cy + h)
        iconPath.lineTo(cx - w * 0.42f, cy + h)
        iconPath.close()
        canvas.drawPath(iconPath, iconStrokePaint)

        val xSize = h * 0.44f
        val xCx = cx + w * 0.24f
        canvas.drawLine(xCx - xSize, cy - xSize, xCx + xSize, cy + xSize, iconStrokePaint)
        canvas.drawLine(xCx + xSize, cy - xSize, xCx - xSize, cy + xSize, iconStrokePaint)
    }

    private fun drawEnterIcon(canvas: Canvas, rect: RectF, action: EditorActionType, fgColor: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = min(rect.width(), rect.height()) * 0.24f * currentKeySizeScale.coerceAtMost(1.2f)
        iconStrokePaint.color = fgColor

        when (action) {
            EditorActionType.SEARCH -> {
                val r = s * 0.62f
                canvas.drawCircle(cx - s * 0.18f, cy - s * 0.18f, r, iconStrokePaint)
                canvas.drawLine(cx + s * 0.26f, cy + s * 0.26f, cx + s * 0.85f, cy + s * 0.85f, iconStrokePaint)
            }
            EditorActionType.DONE -> {
                iconPath.reset()
                iconPath.moveTo(cx - s * 0.78f, cy + s * 0.05f)
                iconPath.lineTo(cx - s * 0.22f, cy + s * 0.62f)
                iconPath.lineTo(cx + s * 0.82f, cy - s * 0.56f)
                canvas.drawPath(iconPath, iconStrokePaint)
            }
            EditorActionType.SEND -> {
                iconPath.reset()
                iconPath.moveTo(cx - s * 0.85f, cy - s * 0.72f)
                iconPath.lineTo(cx + s * 0.88f, cy)
                iconPath.lineTo(cx - s * 0.85f, cy + s * 0.72f)
                iconPath.lineTo(cx - s * 0.48f, cy)
                iconPath.close()
                canvas.drawPath(iconPath, iconStrokePaint)
            }
            EditorActionType.GO,
            EditorActionType.NEXT -> {
                canvas.drawLine(cx - s * 0.75f, cy, cx + s * 0.75f, cy, iconStrokePaint)
                iconPath.reset()
                iconPath.moveTo(cx + s * 0.22f, cy - s * 0.54f)
                iconPath.lineTo(cx + s * 0.78f, cy)
                iconPath.lineTo(cx + s * 0.22f, cy + s * 0.54f)
                canvas.drawPath(iconPath, iconStrokePaint)
            }
            EditorActionType.ENTER,
            EditorActionType.PREVIOUS -> {
                iconPath.reset()
                iconPath.moveTo(cx + s * 0.72f, cy - s * 0.55f)
                iconPath.lineTo(cx + s * 0.72f, cy + s * 0.20f)
                iconPath.lineTo(cx - s * 0.72f, cy + s * 0.20f)
                canvas.drawPath(iconPath, iconStrokePaint)

                iconPath.reset()
                iconPath.moveTo(cx - s * 0.26f, cy - s * 0.26f)
                iconPath.lineTo(cx - s * 0.76f, cy + s * 0.20f)
                iconPath.lineTo(cx - s * 0.26f, cy + s * 0.66f)
                canvas.drawPath(iconPath, iconStrokePaint)
            }
        }
    }

    private fun drawGlobeIcon(canvas: Canvas, rect: RectF, fgColor: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = min(rect.width(), rect.height()) * 0.24f * currentKeySizeScale.coerceAtMost(1.2f)
        iconStrokePaint.color = fgColor

        canvas.drawCircle(cx, cy, r, iconStrokePaint)
        iconRectScratch.set(cx - r * 0.48f, cy - r, cx + r * 0.48f, cy + r)
        canvas.drawOval(iconRectScratch, iconStrokePaint)
        canvas.drawLine(cx - r * 0.94f, cy, cx + r * 0.94f, cy, iconStrokePaint)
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

    private fun computeContrastForeground(bgArgb: Int): Int {
        val r = ((bgArgb ushr 16) and 0xFF) / 255.0
        val g = ((bgArgb ushr 8) and 0xFF) / 255.0
        val b = (bgArgb and 0xFF) / 255.0
        val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return if (luma > 0.56) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
    }

    private fun resolveLabel(
        key: PositionedKey,
        state: KeyboardState,
        suppressCursorHighlight: Boolean = false
    ): String {
        val spec = key.spec
        return when (spec.type) {
            KeyType.SPACE -> when {
                state.keyboardMode == KeyboardMode.NUMBER_PAD -> "Space"
                !suppressCursorHighlight && state.isCursorGestureActive -> "◀ Cursor ▶"
                state.isIncognito -> "Incognito"
                state.activeLanguage == LanguageId.HINDI -> "हिन्दी"
                state.activeLanguage == LanguageId.HINGLISH -> "En / Hi"
                else -> "English"
            }
            KeyType.CHARACTER -> {
                val base = if (state.isUppercaseActive) spec.shiftedLabel else spec.primaryLabel
                if (state.activeLanguage == LanguageId.ENGLISH || state.activeLanguage == LanguageId.HINGLISH) {
                    UnicodeFontStyler.transformKeyLabel(base, state.activeFontStyle)
                } else {
                    base
                }
            }
            else -> spec.primaryLabel
        }
    }
}
