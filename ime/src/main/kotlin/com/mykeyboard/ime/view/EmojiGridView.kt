package com.mykeyboard.ime.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.mykeyboard.core.model.EmojiSkinTone
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.data.productivity.EmojiCatalog
import com.mykeyboard.data.productivity.EmojiCategory
import com.mykeyboard.data.productivity.EmojiEntry
import com.mykeyboard.ime.popup.EmojiVariationPopup
import com.mykeyboard.ime.popup.KeyPopupController
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Logical sections displayed inside the virtualized Emoji picker grid.
 */
sealed interface EmojiGridSection {
    val label: String

    data object Recent : EmojiGridSection {
        override val label: String = "Recent"
    }

    data object Frequent : EmojiGridSection {
        override val label: String = "Frequently Used"
    }

    data class Category(val category: EmojiCategory) : EmojiGridSection {
        override val label: String = category.label
    }

    data class Search(val query: String) : EmojiGridSection {
        override val label: String = "Search Results"
    }
}

/**
 * High-performance virtualized Canvas emoji grid:
 * - Zero per-cell View allocation (renders only visible rows in onDraw)
 * - Smooth OverScroller fling & automatic category scroll synchronization
 * - Long-press variation popup with drag-to-select across skin tones, couples & families
 */
@SuppressLint("ViewConstructor")
class EmojiGridView(
    context: Context,
    private val onEmojiSelected: (emojiGlyph: String, baseEntry: EmojiEntry?) -> Unit,
    private val onActiveSectionChanged: (EmojiGridSection) -> Unit
) : View(context) {

    private sealed class VirtualRow(val topPx: Float, val heightPx: Float) {
        class Header(
            val section: EmojiGridSection,
            val title: String,
            topPx: Float,
            heightPx: Float
        ) : VirtualRow(topPx, heightPx)

        class EmojiRow(
            val section: EmojiGridSection,
            val cells: List<CellData>,
            topPx: Float,
            heightPx: Float
        ) : VirtualRow(topPx, heightPx)
    }

    private data class CellData(
        val displayGlyph: String,
        val entry: EmojiEntry?,
        val hasVariations: Boolean
    )

    private val density = resources.displayMetrics.density
    private val viewConfig = ViewConfiguration.get(context)
    private val touchSlop = viewConfig.scaledTouchSlop.toFloat()
    private val minFlingVelocity = viewConfig.scaledMinimumFlingVelocity
    private val maxFlingVelocity = viewConfig.scaledMaximumFlingVelocity

    private val scroller = OverScroller(context)
    private var velocityTracker: VelocityTracker? = null
    private val variationPopup = EmojiVariationPopup(context)
    // Tap preview for emoji cells — shares the Key Preview Popup switch & Key Popup Size slider.
    private val pressPopup = KeyPopupController(context)
    private var previewPopupEnabled: Boolean = true

    private var theme = KeyboardThemeTokens.DefaultDark
    private var palette = PanelPalette.from(theme)
    private var activeSkinTone = EmojiSkinTone.DEFAULT
    private var emojiSizeScale = 1.15f
    private var longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong().coerceIn(220L, 650L)

    private val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = 12.5f * density
    }
    private val emojiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 27f * density * emojiSizeScale
    }
    private val pressedHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val variationMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val emptyTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14f * density
    }
    private val emptySubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12.5f * density
    }

    private val pressedRect = RectF()
    private val triPath = Path()

    private val rows = ArrayList<VirtualRow>()
    private val sectionOffsets = LinkedHashMap<EmojiGridSection, Float>()
    private var totalContentHeight = 0f
    private var scrollOffsetY = 0f
    private var cols = 7
    private var cellWidth = 48f * density
    private var cellHeight = 49f * density
    private val headerHeight = 28f * density
    private var gridPaddingH = 6f * density

    private var recentList: List<String> = emptyList()
    private var frequentList: List<String> = emptyList()
    private var searchMode = false
    private var searchQuery = ""
    private var searchResults: List<EmojiEntry> = emptyList()

    private var lastReportedSection: EmojiGridSection? = null

    // Touch & long-press tracking
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var isDragging = false
    private var isSelectingVariation = false
    private var pressedRowIdx = -1
    private var pressedColIdx = -1
    private var longPressRunnable: Runnable? = null

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        contentDescription = "Emoji grid"
        applyTheme(theme)
    }

    fun setPreviewPrefs(enabled: Boolean, scale: Float) {
        previewPopupEnabled = enabled
        pressPopup.setScale(scale)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens) {
        theme = newTheme
        palette = PanelPalette.from(newTheme)
        setBackgroundColor(palette.panelBg)
        headerPaint.color = palette.textSecondary
        pressedHighlightPaint.color = palette.accentContainer
        variationMarkPaint.color = (palette.textSecondary and 0x00FFFFFF) or (0x88 shl 24)
        emptyTitlePaint.color = palette.textPrimary
        emptySubPaint.color = palette.textSecondary
        variationPopup.applyTheme(newTheme)
        pressPopup.applyTheme(newTheme)
        invalidate()
    }

    fun setLongPressDelay(delayMs: Long) {
        longPressTimeoutMs = delayMs.coerceIn(220L, 650L)
    }

    fun setEmojiSizeScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.60f)
        if (clamped == emojiSizeScale) return
        emojiSizeScale = clamped
        emojiPaint.textSize = 27f * density * clamped
        cellHeight = (46f + (clamped - 1.0f) * 20f).coerceIn(44f, 64f) * density
        variationPopup.setEmojiSizeScale(clamped)
        recomputeGridDimensions(width)
        rebuildVirtualRows()
        invalidate()
    }

    fun setData(
        recent: List<String>,
        frequent: List<String>,
        skinTone: EmojiSkinTone,
        isSearch: Boolean,
        query: String,
        matches: List<EmojiEntry>
    ) {
        val structureChanged = recentList != recent ||
            frequentList != frequent ||
            activeSkinTone != skinTone ||
            searchMode != isSearch ||
            searchQuery != query ||
            searchResults !== matches

        recentList = recent
        frequentList = frequent
        activeSkinTone = skinTone
        searchMode = isSearch
        searchQuery = query
        searchResults = matches

        if (structureChanged) {
            if (isSearch) {
                scrollOffsetY = 0f
            }
            rebuildVirtualRows()
            invalidate()
        }
    }

    fun scrollToSection(section: EmojiGridSection, smooth: Boolean = true) {
        val targetY = sectionOffsets[section] ?: return
        val maxScroll = (totalContentHeight - height).coerceAtLeast(0f)
        val clamped = targetY.coerceIn(0f, maxScroll)
        scroller.forceFinished(true)
        if (smooth && height > 0) {
            scroller.startScroll(0, scrollOffsetY.roundToInt(), 0, (clamped - scrollOffsetY).roundToInt(), 240)
            postInvalidateOnAnimation()
        } else {
            scrollOffsetY = clamped
            updateCurrentSectionCallback()
            invalidate()
        }
    }

    fun dismissPopups() {
        cancelPendingLongPress()
        variationPopup.dismiss()
        pressPopup.dismiss()
        isSelectingVariation = false
        pressedRowIdx = -1
        pressedColIdx = -1
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            recomputeGridDimensions(w)
            rebuildVirtualRows()
        }
    }

    private fun recomputeGridDimensions(w: Int) {
        if (w <= 0) return
        val isWide = w >= (540f * density)
        cols = when {
            isWide && emojiSizeScale >= 1.35f -> 9
            isWide -> 11
            emojiSizeScale >= 1.35f -> 6
            else -> 7
        }
        val usableW = (w - gridPaddingH * 2f).coerceAtLeast(1f)
        cellWidth = usableW / cols
    }

    override fun onDetachedFromWindow() {
        dismissPopups()
        velocityTracker?.recycle()
        velocityTracker = null
        super.onDetachedFromWindow()
    }

    private fun rebuildVirtualRows() {
        rows.clear()
        sectionOffsets.clear()
        if (cols <= 0) cols = 7

        var curY = 4f * density

        if (searchMode || searchQuery.isNotBlank()) {
            val section = EmojiGridSection.Search(searchQuery)
            if (searchResults.isNotEmpty()) {
                sectionOffsets[section] = curY
                rows.add(VirtualRow.Header(section, "Matches (${searchResults.size})", curY, headerHeight))
                curY += headerHeight
                curY = appendEmojiRows(section, searchResults.map { toCellData(it) }, curY)
            }
            totalContentHeight = curY + 8f * density
            clampScroll()
            return
        }

        if (recentList.isNotEmpty()) {
            val section = EmojiGridSection.Recent
            sectionOffsets[section] = curY
            rows.add(VirtualRow.Header(section, section.label, curY, headerHeight))
            curY += headerHeight
            val cells = recentList.take(28).map { glyph ->
                val entry = EmojiCatalog.findByGlyph(glyph)
                CellData(
                    displayGlyph = glyph,
                    entry = entry,
                    hasVariations = entry?.hasAnyVariations == true
                )
            }
            curY = appendEmojiRows(section, cells, curY)
        }

        if (frequentList.isNotEmpty()) {
            val section = EmojiGridSection.Frequent
            sectionOffsets[section] = curY
            rows.add(VirtualRow.Header(section, section.label, curY, headerHeight))
            curY += headerHeight
            val cells = frequentList.take(28).map { glyph ->
                val entry = EmojiCatalog.findByGlyph(glyph)
                CellData(
                    displayGlyph = glyph,
                    entry = entry,
                    hasVariations = entry?.hasAnyVariations == true
                )
            }
            curY = appendEmojiRows(section, cells, curY)
        }

        EmojiCategory.entries.forEach { cat ->
            val catEntries = EmojiCatalog.byCategory(cat)
            if (catEntries.isNotEmpty()) {
                val section = EmojiGridSection.Category(cat)
                sectionOffsets[section] = curY
                rows.add(VirtualRow.Header(section, cat.label, curY, headerHeight))
                curY += headerHeight
                curY = appendEmojiRows(section, catEntries.map { toCellData(it) }, curY)
            }
        }

        totalContentHeight = curY + 8f * density
        clampScroll()
        updateCurrentSectionCallback()
    }

    private fun toCellData(entry: EmojiEntry): CellData {
        val display = entry.resolveForSkinTone(activeSkinTone)
        return CellData(
            displayGlyph = display,
            entry = entry,
            hasVariations = entry.hasAnyVariations
        )
    }

    private fun appendEmojiRows(section: EmojiGridSection, cells: List<CellData>, startY: Float): Float {
        var curY = startY
        var idx = 0
        while (idx < cells.size) {
            val end = min(idx + cols, cells.size)
            rows.add(VirtualRow.EmojiRow(section, cells.subList(idx, end), curY, cellHeight))
            curY += cellHeight
            idx = end
        }
        return curY
    }

    private fun clampScroll() {
        val maxScroll = (totalContentHeight - height).coerceAtLeast(0f)
        scrollOffsetY = scrollOffsetY.coerceIn(0f, maxScroll)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollOffsetY = scroller.currY.toFloat()
            clampScroll()
            updateCurrentSectionCallback()
            postInvalidateOnAnimation()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        if (rows.isEmpty()) {
            val cy = height / 2f
            canvas.drawText(
                if (searchQuery.isNotBlank()) "No emojis match \"$searchQuery\"" else "Loading emojis...",
                width / 2f,
                cy - 6f * density,
                emptyTitlePaint
            )
            if (searchQuery.isNotBlank()) {
                canvas.drawText(
                    "Try English, Hindi, or Hinglish keywords (e.g. laugh, dil, khushi)",
                    width / 2f,
                    cy + 16f * density,
                    emptySubPaint
                )
            }
            return
        }

        val viewTop = scrollOffsetY
        val viewBottom = scrollOffsetY + height
        val firstRow = findRowIndexAtY(viewTop).coerceAtLeast(0)
        val headerBaseline = -(headerPaint.ascent() + headerPaint.descent()) / 2f
        val emojiBaseline = -(emojiPaint.ascent() + emojiPaint.descent()) / 2f

        canvas.save()
        canvas.translate(0f, -scrollOffsetY)

        for (i in firstRow until rows.size) {
            val row = rows[i]
            if (row.topPx > viewBottom) break

            when (row) {
                is VirtualRow.Header -> {
                    canvas.drawText(
                        row.title,
                        gridPaddingH + 4f * density,
                        row.topPx + row.heightPx / 2f + headerBaseline,
                        headerPaint
                    )
                }

                is VirtualRow.EmojiRow -> {
                    for (c in row.cells.indices) {
                        val cell = row.cells[c]
                        val left = gridPaddingH + c * cellWidth
                        val right = left + cellWidth
                        val top = row.topPx
                        val bottom = top + row.heightPx

                        if (i == pressedRowIdx && c == pressedColIdx) {
                            pressedRect.set(
                                left + 3f * density,
                                top + 3f * density,
                                right - 3f * density,
                                bottom - 3f * density
                            )
                            canvas.drawRoundRect(pressedRect, 12f * density, 12f * density, pressedHighlightPaint)
                        }

                        canvas.drawText(
                            cell.displayGlyph,
                            (left + right) / 2f,
                            (top + bottom) / 2f + emojiBaseline,
                            emojiPaint
                        )

                        if (cell.hasVariations) {
                            val mx = right - 5f * density
                            val my = bottom - 5f * density
                            val sz = 4f * density
                            triPath.reset()
                            triPath.moveTo(mx, my)
                            triPath.lineTo(mx - sz, my)
                            triPath.lineTo(mx, my - sz)
                            triPath.close()
                            canvas.drawPath(triPath, variationMarkPaint)
                        }
                    }
                }
            }
        }

        canvas.restore()
    }

    private fun findRowIndexAtY(y: Float): Int {
        var lo = 0
        var hi = rows.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val r = rows[mid]
            if (r.topPx + r.heightPx >= y) {
                ans = mid
                hi = mid - 1
            } else {
                lo = mid + 1
            }
        }
        return ans
    }

    private fun updateCurrentSectionCallback() {
        if (rows.isEmpty()) return
        val topIdx = findRowIndexAtY(scrollOffsetY + 8f * density).coerceIn(0, rows.lastIndex)
        val section = when (val r = rows[topIdx]) {
            is VirtualRow.Header -> r.section
            is VirtualRow.EmojiRow -> r.section
        }
        if (section != lastReportedSection) {
            lastReportedSection = section
            onActiveSectionChanged(section)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (rows.isEmpty()) return false
        val x = event.x
        val y = event.y

        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                scroller.forceFinished(true)
                downX = x
                downY = y
                lastY = y
                isDragging = false
                isSelectingVariation = false
                locateCell(x, y)
                showPressPreview()
                scheduleLongPress()
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (isSelectingVariation) {
                    variationPopup.updateSelectionFromAnchorPoint(x, y)
                    return true
                }
                val dx = x - downX
                val dy = y - downY
                if (!isDragging && (abs(dy) > touchSlop || abs(dx) > touchSlop)) {
                    isDragging = true
                    cancelPendingLongPress()
                    pressPopup.dismiss()
                    pressedRowIdx = -1
                    pressedColIdx = -1
                }
                if (isDragging) {
                    val deltaY = lastY - y
                    val maxScroll = (totalContentHeight - height).coerceAtLeast(0f)
                    scrollOffsetY = (scrollOffsetY + deltaY).coerceIn(0f, maxScroll)
                    updateCurrentSectionCallback()
                    invalidate()
                }
                lastY = y
                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelPendingLongPress()
                pressPopup.dismiss()
                if (isSelectingVariation) {
                    val chosen = variationPopup.selectedVariation()
                    val cell = currentPressedCell()
                    variationPopup.dismiss()
                    isSelectingVariation = false
                    pressedRowIdx = -1
                    pressedColIdx = -1
                    if (!chosen.isNullOrEmpty()) {
                        onEmojiSelected(chosen, cell?.entry)
                    }
                    invalidate()
                    return true
                }

                if (isDragging) {
                    velocityTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                    val vy = velocityTracker?.yVelocity ?: 0f
                    if (abs(vy) >= minFlingVelocity) {
                        val maxScroll = (totalContentHeight - height).coerceAtLeast(0f)
                        scroller.fling(
                            0,
                            scrollOffsetY.roundToInt(),
                            0,
                            (-vy).roundToInt(),
                            0,
                            0,
                            0,
                            maxScroll.roundToInt()
                        )
                        postInvalidateOnAnimation()
                    }
                    isDragging = false
                } else {
                    val cell = currentPressedCell()
                    if (cell != null) {
                        onEmojiSelected(cell.displayGlyph, cell.entry)
                    }
                }
                pressedRowIdx = -1
                pressedColIdx = -1
                velocityTracker?.recycle()
                velocityTracker = null
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dismissPopups()
                isDragging = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return false
    }

    private fun showPressPreview() {
        if (!previewPopupEnabled) return
        val cell = currentPressedCell() ?: return
        val row = rows.getOrNull(pressedRowIdx) as? VirtualRow.EmojiRow ?: return
        val left = gridPaddingH + pressedColIdx * cellWidth
        val top = row.topPx - scrollOffsetY
        pressPopup.showSimplePreview(
            this,
            RectF(left, top, left + cellWidth, top + row.heightPx),
            cell.displayGlyph
        )
    }

    private fun locateCell(x: Float, y: Float) {
        pressedRowIdx = -1
        pressedColIdx = -1
        val contentY = y + scrollOffsetY
        val rowIdx = findRowIndexAtY(contentY)
        val row = rows.getOrNull(rowIdx) as? VirtualRow.EmojiRow ?: return
        if (contentY < row.topPx || contentY > row.topPx + row.heightPx) return
        val colIdx = ((x - gridPaddingH) / cellWidth).toInt()
        if (colIdx in row.cells.indices) {
            pressedRowIdx = rowIdx
            pressedColIdx = colIdx
        }
    }

    private fun currentPressedCell(): CellData? {
        val row = rows.getOrNull(pressedRowIdx) as? VirtualRow.EmojiRow ?: return null
        return row.cells.getOrNull(pressedColIdx)
    }

    private fun scheduleLongPress() {
        cancelPendingLongPress()
        val cell = currentPressedCell() ?: return
        if (!cell.hasVariations) return
        val popupItems = cell.entry?.allPopupVariations().orEmpty()
        if (popupItems.isEmpty()) return
        val row = rows.getOrNull(pressedRowIdx) as? VirtualRow.EmojiRow ?: return
        val col = pressedColIdx

        val task = Runnable {
            if (!isAttachedToWindow || isDragging) return@Runnable
            val left = gridPaddingH + col * cellWidth
            val top = row.topPx - scrollOffsetY
            val anchorRect = RectF(left, top, left + cellWidth, top + row.heightPx)
            val initialIdx = popupItems.indexOf(cell.displayGlyph).coerceAtLeast(0)
            pressPopup.dismiss()
            isSelectingVariation = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            variationPopup.show(this, anchorRect, popupItems, initialIdx)
        }
        longPressRunnable = task
        postDelayed(task, longPressTimeoutMs)
    }

    private fun cancelPendingLongPress() {
        longPressRunnable?.let { removeCallbacks(it) }
        longPressRunnable = null
    }
}
