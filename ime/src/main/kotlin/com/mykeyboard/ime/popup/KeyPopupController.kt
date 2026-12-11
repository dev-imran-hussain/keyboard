package com.mykeyboard.ime.popup

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.view.Gravity
import android.view.View
import android.widget.PopupWindow
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.ime.layout.PositionedKey
import kotlin.math.roundToInt

/**
 * Lightweight reusable non-touchable PopupWindow rendering either a single key-press
 * preview or a multi-option long-press alternates bar above the pressed key.
 * Keeps touch ownership in KeyboardView so drag-to-select works smoothly.
 */
class KeyPopupController(
    context: Context,
    theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark
) {
    private val density = context.resources.displayMetrics.density
    private val popupView = KeyPopupView(context, density, theme)
    private val popupWindow = PopupWindow(popupView, 1, 1, false).apply {
        isTouchable = false
        isFocusable = false
        isClippingEnabled = false
        animationStyle = 0
    }

    private val anchorLocation = IntArray(2)
    private var currentAnchorLeftX: Float = 0f
    private var currentCellWidthPx: Float = 44f * density
    private var currentCount: Int = 0
    private var popupScale: Float = 1.15f

    fun applyTheme(theme: KeyboardThemeTokens, customTypeface: Typeface? = null) {
        popupView.applyTheme(theme, customTypeface)
    }

    fun setScale(scale: Float) {
        popupScale = scale.coerceIn(0.80f, 2.00f)
    }

    fun showKeyPreview(anchor: View, key: PositionedKey, label: String) {
        showSimplePreview(anchor, key.rect, label)
    }

    /**
     * Press preview for arbitrary cells (second-bar emoji/number chips, emoji grid
     * cells, kaomoji/symbol tiles). [rect] is the cell bounds in [anchor] coords.
     */
    fun showSimplePreview(anchor: View, rect: RectF, label: String) {
        if (!anchor.isAttachedToWindow) return
        val cellWidth = (rect.width() * 1.15f * popupScale).coerceAtLeast(42f * density * popupScale)
        val cellHeight = (rect.height() * 1.22f * popupScale).coerceAtLeast(52f * density * popupScale)
        showPopup(
            anchor = anchor,
            rect = rect,
            items = listOf(label),
            selectedIndex = -1,
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            textScale = popupScale
        )
    }

    fun showAlternates(anchor: View, key: PositionedKey, items: List<String>, selectedIndex: Int) {
        if (items.isEmpty() || !anchor.isAttachedToWindow) return
        val altScale = (0.85f + 0.15f * popupScale).coerceIn(0.85f, 1.35f)
        val cellWidth = (key.rect.width().coerceAtLeast(38f * density) * altScale).coerceAtMost(62f * density)
        val cellHeight = (key.rect.height() * 1.05f * altScale).coerceAtLeast(44f * density * altScale)
        showPopup(
            anchor = anchor,
            rect = key.rect,
            items = items,
            selectedIndex = selectedIndex.coerceIn(0, items.lastIndex),
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            textScale = altScale
        )
    }

    fun updateAlternatesSelectionFromRawX(rawXInWindow: Float): Int {
        if (currentCount <= 0) return 0
        val relativeX = rawXInWindow - currentAnchorLeftX
        val idx = (relativeX / currentCellWidthPx).toInt().coerceIn(0, currentCount - 1)
        popupView.setSelectedIndex(idx)
        return idx
    }

    fun dismiss() {
        currentCount = 0
        if (popupWindow.isShowing) {
            runCatching { popupWindow.dismiss() }
        }
    }

    private fun showPopup(
        anchor: View,
        rect: RectF,
        items: List<String>,
        selectedIndex: Int,
        cellWidth: Float,
        cellHeight: Float,
        textScale: Float
    ) {
        anchor.getLocationInWindow(anchorLocation)
        val totalWidth = (cellWidth * items.size).roundToInt().coerceAtLeast(1)
        val totalHeight = cellHeight.roundToInt().coerceAtLeast(1)

        val desiredLeftInView = rect.centerX() - totalWidth / 2f
        val maxLeftInView = (anchor.width - totalWidth).toFloat().coerceAtLeast(0f)
        val clampedLeftInView = desiredLeftInView.coerceIn(0f, maxLeftInView)

        val xInWindow = (anchorLocation[0] + clampedLeftInView).roundToInt()
        val gapAboveKey = 6f * density
        val yInWindow = (anchorLocation[1] + rect.top - totalHeight - gapAboveKey).roundToInt()

        currentAnchorLeftX = clampedLeftInView
        currentCellWidthPx = cellWidth
        currentCount = items.size

        popupView.configure(items, selectedIndex, cellWidth, cellHeight, textScale)

        if (popupWindow.isShowing) {
            popupWindow.update(xInWindow, yInWindow, totalWidth, totalHeight)
        } else {
            popupWindow.width = totalWidth
            popupWindow.height = totalHeight
            runCatching {
                popupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, xInWindow, yInWindow)
            }
        }
    }

    @SuppressLint("ViewConstructor")
    private class KeyPopupView(
        context: Context,
        private val density: Float,
        theme: KeyboardThemeTokens
    ) : View(context) {

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = 21f * density
        }

        private val bgRect = RectF()
        private val cellRect = RectF()
        private var items: List<String> = emptyList()
        private var selectedIndex: Int = -1
        private var cellWidth: Float = 0f
        private var cellHeight: Float = 0f
        private var cornerRadius: Float = 14f * density
        private var normalTextColor: Int = 0xFFFFFFFF.toInt()
        private var selectedTextColor: Int = 0xFFFFFFFF.toInt()

        init {
            applyTheme(theme)
        }

        fun applyTheme(theme: KeyboardThemeTokens, customTypeface: Typeface? = null) {
            bgPaint.color = theme.keyPressedColor
            highlightPaint.color = theme.accentColor
            borderPaint.color = if (theme.showKeyBorders) theme.keyBorderColor else 0x33FFFFFF
            normalTextColor = theme.keyTextColor
            val r = ((theme.accentColor ushr 16) and 0xFF) / 255.0
            val g = ((theme.accentColor ushr 8) and 0xFF) / 255.0
            val b = (theme.accentColor and 0xFF) / 255.0
            val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
            selectedTextColor = if (luma > 0.56) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
            textPaint.color = normalTextColor
            textPaint.typeface = Typeface.create(customTypeface ?: Typeface.DEFAULT, Typeface.BOLD)
            cornerRadius = (theme.cornerRadiusDp + 6f).coerceAtLeast(12f) * density
            invalidate()
        }

        fun configure(
            newItems: List<String>,
            newSelectedIndex: Int,
            newCellWidth: Float,
            newCellHeight: Float,
            textScale: Float
        ) {
            items = newItems
            selectedIndex = newSelectedIndex
            cellWidth = newCellWidth
            cellHeight = newCellHeight
            textPaint.textSize = (21f * density * textScale.coerceIn(0.80f, 2.00f))
            invalidate()
        }

        fun setSelectedIndex(idx: Int) {
            if (selectedIndex == idx) return
            selectedIndex = idx
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            if (items.isEmpty()) return
            bgRect.set(1f, 1f, width - 1f, height - 1f)
            canvas.drawRoundRect(bgRect, cornerRadius, cornerRadius, bgPaint)
            canvas.drawRoundRect(bgRect, cornerRadius, cornerRadius, borderPaint)

            val baselineOffset = -(textPaint.ascent() + textPaint.descent()) / 2f
            for (i in items.indices) {
                val left = i * cellWidth
                val right = left + cellWidth
                if (i == selectedIndex) {
                    cellRect.set(left + 3f * density, 3f * density, right - 3f * density, height - 3f * density)
                    canvas.drawRoundRect(cellRect, cornerRadius * 0.75f, cornerRadius * 0.75f, highlightPaint)
                    textPaint.color = selectedTextColor
                } else {
                    textPaint.color = normalTextColor
                }
                val cx = (left + right) / 2f
                val cy = height / 2f + baselineOffset
                canvas.drawText(items[i], cx, cy, textPaint)
            }
        }
    }
}
