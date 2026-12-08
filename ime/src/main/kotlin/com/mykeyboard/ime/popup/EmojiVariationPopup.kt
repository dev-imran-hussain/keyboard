package com.mykeyboard.ime.popup

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.view.Gravity
import android.view.View
import android.widget.PopupWindow
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.ime.view.PanelPalette
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Reusable non-touchable PopupWindow displaying skin-tone, mixed-skin-tone,
 * gender, and family Unicode emoji variations above a long-pressed emoji cell.
 * Keeps touch ownership in EmojiGridView for fluid drag-to-select.
 */
class EmojiVariationPopup(
    context: Context,
    theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark
) {
    private val density = context.resources.displayMetrics.density
    private val popupView = VariationPopupView(context, density, theme)
    private val popupWindow = PopupWindow(popupView, 1, 1, false).apply {
        isTouchable = false
        isFocusable = false
        isClippingEnabled = false
        animationStyle = 0
    }

    private val anchorLocation = IntArray(2)
    private var anchorLeftInAnchor = 0f
    private var anchorTopInAnchor = 0f
    private var cellW = 46f * density
    private var cellH = 48f * density
    private var cols = 1
    private var variations: List<String> = emptyList()
    private var selectedIndex = 0

    fun applyTheme(theme: KeyboardThemeTokens) {
        popupView.applyTheme(theme)
    }

    fun setEmojiSizeScale(scale: Float) {
        popupView.setEmojiSizeScale(scale)
    }

    fun isShowing(): Boolean = popupWindow.isShowing

    fun show(
        anchor: View,
        cellRectInAnchor: RectF,
        items: List<String>,
        initialSelectedIndex: Int = 0
    ) {
        if (items.isEmpty() || !anchor.isAttachedToWindow) return
        variations = items
        selectedIndex = initialSelectedIndex.coerceIn(0, items.lastIndex)

        val maxCols = when {
            items.size <= 6 -> items.size
            items.size <= 12 -> 6
            else -> 5
        }
        cols = maxCols
        val rows = ceil(items.size / cols.toFloat()).toInt().coerceAtLeast(1)

        val screenWidth = anchor.resources.displayMetrics.widthPixels
        val pad = 8f * density
        cellW = min(46f * density, ((screenWidth - pad * 2f) / cols).coerceAtLeast(36f * density))
        cellH = 46f * density

        val totalW = (cellW * cols + pad * 2f).roundToInt()
        val totalH = (cellH * rows + pad * 2f).roundToInt()

        anchor.getLocationInWindow(anchorLocation)
        val desiredLeft = anchorLocation[0] + cellRectInAnchor.centerX() - totalW / 2f
        val maxLeft = (screenWidth - totalW - 4f * density).coerceAtLeast(0f)
        val xInWindow = desiredLeft.coerceIn(4f * density, maxLeft).roundToInt()

        val gap = 8f * density
        val desiredTop = anchorLocation[1] + cellRectInAnchor.top - totalH - gap
        val yInWindow = desiredTop.coerceAtLeast(8f * density).roundToInt()

        anchorLeftInAnchor = (xInWindow - anchorLocation[0]) + pad
        anchorTopInAnchor = (yInWindow - anchorLocation[1]) + pad

        popupView.configure(items, selectedIndex, cols, cellW, cellH, pad)

        if (popupWindow.isShowing) {
            popupWindow.update(xInWindow, yInWindow, totalW, totalH)
        } else {
            popupWindow.width = totalW
            popupWindow.height = totalH
            runCatching {
                popupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, xInWindow, yInWindow)
            }
        }
    }

    fun updateSelectionFromAnchorPoint(xInAnchor: Float, yInAnchor: Float): Int {
        if (variations.isEmpty()) return 0
        val col = ((xInAnchor - anchorLeftInAnchor) / cellW).toInt().coerceIn(0, cols - 1)
        val rows = ceil(variations.size / cols.toFloat()).toInt().coerceAtLeast(1)
        val row = if (rows == 1) {
            0
        } else {
            ((yInAnchor - anchorTopInAnchor) / cellH).toInt().coerceIn(0, rows - 1)
        }
        val idx = (row * cols + col).coerceIn(0, variations.lastIndex)
        if (idx != selectedIndex) {
            selectedIndex = idx
            popupView.setSelectedIndex(idx)
        }
        return idx
    }

    fun selectedVariation(): String? = variations.getOrNull(selectedIndex)

    fun dismiss() {
        variations = emptyList()
        if (popupWindow.isShowing) {
            runCatching { popupWindow.dismiss() }
        }
    }

    @SuppressLint("ViewConstructor")
    private class VariationPopupView(
        context: Context,
        private val density: Float,
        theme: KeyboardThemeTokens
    ) : View(context) {

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }
        private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val emojiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 26f * density
        }
        private val bgRect = RectF()
        private val cellRect = RectF()

        private var items: List<String> = emptyList()
        private var selectedIndex = 0
        private var cols = 1
        private var cellW = 46f * density
        private var cellH = 46f * density
        private var pad = 8f * density

        init {
            applyTheme(theme)
        }

        fun setEmojiSizeScale(scale: Float) {
            emojiPaint.textSize = 26f * density * scale.coerceIn(0.90f, 1.35f)
            invalidate()
        }

        fun applyTheme(theme: KeyboardThemeTokens) {
            val p = PanelPalette.from(theme)
            bgPaint.color = p.containerHighest
            borderPaint.color = p.hairline
            highlightPaint.color = p.accentContainer
            invalidate()
        }

        fun configure(
            newItems: List<String>,
            newSelected: Int,
            newCols: Int,
            newCellW: Float,
            newCellH: Float,
            newPad: Float
        ) {
            items = newItems
            selectedIndex = newSelected
            cols = newCols
            cellW = newCellW
            cellH = newCellH
            pad = newPad
            invalidate()
        }

        fun setSelectedIndex(idx: Int) {
            selectedIndex = idx
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            if (items.isEmpty()) return
            val radius = 18f * density
            bgRect.set(1f, 1f, width - 1f, height - 1f)
            canvas.drawRoundRect(bgRect, radius, radius, bgPaint)
            canvas.drawRoundRect(bgRect, radius, radius, borderPaint)

            val baseline = -(emojiPaint.ascent() + emojiPaint.descent()) / 2f
            for (i in items.indices) {
                val r = i / cols
                val c = i % cols
                val left = pad + c * cellW
                val top = pad + r * cellH
                if (i == selectedIndex) {
                    cellRect.set(left + 2f * density, top + 2f * density, left + cellW - 2f * density, top + cellH - 2f * density)
                    canvas.drawRoundRect(cellRect, 12f * density, 12f * density, highlightPaint)
                }
                canvas.drawText(items[i], left + cellW / 2f, top + cellH / 2f + baseline, emojiPaint)
            }
        }
    }
}
