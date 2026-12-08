package com.fastkeyboard.ime.view

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import com.fastkeyboard.core.model.AdvancedModePreferences
import com.fastkeyboard.core.model.BuiltInThemes
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LayoutFormFactor
import com.fastkeyboard.core.model.PanelMode
import com.fastkeyboard.core.model.SnippetItem
import com.fastkeyboard.core.model.StylishFontStyle
import com.fastkeyboard.core.model.SuggestionChip
import com.fastkeyboard.core.model.ToolbarPreferences
import com.fastkeyboard.core.model.ToolbarTool
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Dual-strip Canvas toolbar matching the user's reference screenshots:
 * - Row 1 (42dp): Hub icon (⊞) + User-Customizable horizontally-scrollable Tool Strip
 *   (or live Suggestions / Handwriting candidates, OR inline horizontally-scrollable
 *   feature strip such as Stylish Fonts with ← close button), animated with a
 *   left-and-right outward expanding gradient wave when a tool is tapped.
 * - Row 2 (36dp): Horizontally-scrollable Most Recent & Quick Emoji strip (+ ••• button).
 */
@SuppressLint("ViewConstructor")
class ToolbarSuggestionView(
    context: Context,
    private val onLanguageCycleClick: () -> Unit,
    private val onToggleNumberPadClick: () -> Unit,
    private val onTogglePanelClick: (PanelMode) -> Unit,
    private val onVoiceClick: () -> Unit,
    private val onOpenThemesClick: () -> Unit,
    private val onOpenSettingsClick: () -> Unit = {},
    private val onOpenToolbarCustomizeClick: () -> Unit = {},
    private val onDismissSuggestionsClick: () -> Unit,
    private val onSuggestionClick: (SuggestionChip) -> Unit,
    private val onQuickEmojiClick: (String) -> Unit = {},
    private val onSelectStylishFont: (StylishFontStyle) -> Unit = {},
    private val onSetFormFactor: (LayoutFormFactor) -> Unit = {},
    private val onToggleGamingMode: (Boolean) -> Unit = {},
    private val onToggleCursorGesture: (Boolean) -> Unit = {},
    private val onToggleIncognitoMode: (Boolean) -> Unit = {},
    private val onSelectThemeById: (String) -> Unit = {},
    private val onInsertSnippetText: (String) -> Unit = {},
    private val onQuickAiAction: (QuickAiAction) -> Unit = {}
) : View(context) {

    enum class QuickAiAction {
        REWRITE,
        GRAMMAR,
        SUMMARIZE,
        TRANSLATE
    }

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark

    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val primaryPillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val activeHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val subtleDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 13f * density
    }
    private val suggestionTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
        textSize = 14.5f * density
    }
    private val emojiTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 20f * density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val vectorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.8f * density
    }
    private val vectorPath = android.graphics.Path()
    private val vectorRect = RectF()

    private data class StripItem(
        val rect: RectF,
        val label: String,
        val active: Boolean = false,
        val underlineActive: Boolean = false,
        val onClick: (centerX: Float) -> Unit
    )

    private val row1HeightPx = 48f * density
    private val row2HeightPx = 40f * density

    private val hubRect = RectF()
    private val micRightRect = RectF()
    private val dismissRect = RectF()
    private val emojiMoreRect = RectF()
    private val voiceBannerRect = RectF()

    private val row1ScrollItems = ArrayList<StripItem>()
    private val suggestionItems = ArrayList<Pair<RectF, SuggestionChip>>()
    private val row2EmojiItems = ArrayList<Pair<RectF, String>>()

    private var row1ScrollOffset = 0f
    private var row1MaxScroll = 0f
    private var row2ScrollOffset = 0f
    private var row2MaxScroll = 0f

    private var expandedTool: ToolbarTool? = null
    private var toolbarPrefs: ToolbarPreferences = ToolbarPreferences()
    private var advancedPrefs: AdvancedModePreferences = AdvancedModePreferences()
    private var suggestions: List<SuggestionChip> = emptyList()
    private var recentEmojis: List<String> = emptyList()
    private var snippets: List<SnippetItem> = emptyList()
    private var activeLanguage: LanguageId = LanguageId.ENGLISH
    private var activePanel: PanelMode = PanelMode.NONE
    private var isNumberPadActive: Boolean = false
    private var isPasswordField: Boolean = false
    private var isIncognito: Boolean = false
    private var isVoiceListening: Boolean = false
    private var isGamingMode: Boolean = false
    private var lastShowRow2: Boolean = true

    // Gradient wave animation state
    private var waveAnimator: ValueAnimator? = null
    private var waveProgress: Float = 0f
    private var waveOriginX: Float = 0f
    private var waveActive: Boolean = false

    // Touch scroll tracking
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var lastDragX = 0f
    private var isDragging = false
    private var activeTouchRow = 0 // 1 = top row, 2 = emoji row

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        applyTheme(theme, customTypeface = null)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens, customTypeface: Typeface?) {
        theme = newTheme
        pillBgPaint.color = newTheme.functionalKeyBackgroundColor
        primaryPillBgPaint.color = (newTheme.accentColor and 0x00FFFFFF) or (0x4D shl 24)
        activeHighlightPaint.color = (newTheme.accentColor and 0x00FFFFFF) or (0x40 shl 24)
        outlinePaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x44 shl 24)
        underlinePaint.color = newTheme.accentColor
        subtleDividerPaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x24 shl 24)
        textPaint.color = newTheme.keyTextColor
        suggestionTextPaint.color = newTheme.keyTextColor
        dotPaint.color = newTheme.functionalKeyTextColor

        val tf = customTypeface ?: Typeface.DEFAULT
        textPaint.typeface = Typeface.create(tf, Typeface.BOLD)
        suggestionTextPaint.typeface = tf
        invalidate()
    }

    fun updateToolbar(
        newLanguage: LanguageId,
        newSuggestions: List<SuggestionChip>,
        newPanelMode: PanelMode,
        numberPadActive: Boolean,
        passwordField: Boolean,
        incognito: Boolean,
        voiceListening: Boolean = false,
        gamingModeActive: Boolean = false,
        newToolbarPrefs: ToolbarPreferences = toolbarPrefs,
        newAdvancedPrefs: AdvancedModePreferences = advancedPrefs,
        newRecentEmojis: List<String> = recentEmojis,
        newSnippets: List<SnippetItem> = snippets
    ) {
        activeLanguage = newLanguage
        suggestions = if (passwordField) emptyList() else newSuggestions.take(5)
        activePanel = newPanelMode
        isNumberPadActive = numberPadActive
        isPasswordField = passwordField
        isIncognito = incognito
        isVoiceListening = voiceListening
        isGamingMode = gamingModeActive
        toolbarPrefs = newToolbarPrefs
        advancedPrefs = newAdvancedPrefs
        recentEmojis = newRecentEmojis
        snippets = newSnippets

        if (isPasswordField || suggestions.isNotEmpty() || newPanelMode != PanelMode.NONE) {
            if (suggestions.isNotEmpty()) {
                expandedTool = null
            }
        }

        val showRow2 = shouldShowEmojiRow()
        if (showRow2 != lastShowRow2) {
            lastShowRow2 = showRow2
            requestLayout()
        }
        recomputeRects()
        invalidate()
    }

    private fun shouldShowEmojiRow(): Boolean {
        return toolbarPrefs.showEmojiStrip &&
            !isPasswordField &&
            !isGamingMode &&
            activePanel == PanelMode.NONE
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val totalHeight = if (shouldShowEmojiRow()) row1HeightPx + row2HeightPx else row1HeightPx
        val height = resolveSize(totalHeight.roundToInt(), heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeRects()
    }

    override fun onDetachedFromWindow() {
        waveAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.backgroundColor)

        // Row 1 Gradient Ripple Wave (radiates left and right from tapped button!)
        if (waveActive && width > 0) {
            drawGradientWave(canvas)
        }

        drawRow1(canvas)

        if (shouldShowEmojiRow()) {
            canvas.drawLine(8f * density, row1HeightPx, width - 8f * density, row1HeightPx, subtleDividerPaint)
            drawRow2EmojiStrip(canvas)
        }
        canvas.drawLine(0f, height - 1f, width.toFloat(), height - 1f, subtleDividerPaint)
    }

    private fun drawGradientWave(canvas: Canvas) {
        val halfSpan = (width.toFloat() * 0.95f) * waveProgress.coerceIn(0.05f, 1f)
        val leftX = waveOriginX - halfSpan
        val rightX = waveOriginX + halfSpan
        val alpha = ((1f - waveProgress) * 165).toInt().coerceIn(0, 180)
        val c1 = (theme.accentColor and 0x00FFFFFF) or (alpha shl 24)
        val c2 = 0x002DD4BF or ((alpha * 3 / 4) shl 24)
        wavePaint.shader = LinearGradient(
            leftX,
            0f,
            rightX,
            0f,
            intArrayOf(Color.TRANSPARENT, c2, c1, c2, Color.TRANSPARENT),
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), row1HeightPx)
        canvas.drawRect(0f, 0f, width.toFloat(), row1HeightPx, wavePaint)
        canvas.restore()
    }

    private fun drawRow1(canvas: Canvas) {
        val tBaseline = -(textPaint.ascent() + textPaint.descent()) / 2f

        if (isVoiceListening && !voiceBannerRect.isEmpty) {
            canvas.drawRoundRect(voiceBannerRect, 14f * density, 14f * density, primaryPillBgPaint)
            canvas.drawRoundRect(voiceBannerRect, 14f * density, 14f * density, outlinePaint)
            canvas.drawText(
                "🎙 Listening offline... Tap to Stop",
                voiceBannerRect.centerX(),
                voiceBannerRect.centerY() + tBaseline,
                textPaint
            )
            return
        }

        // Left button: ← when expanded feature strip, else 4-dot Feature Hub
        val leftBack = expandedTool != null
        val hubActive = leftBack || activePanel == PanelMode.MODES
        canvas.drawRoundRect(hubRect, 14f * density, 14f * density, if (hubActive) activeHighlightPaint else pillBgPaint)
        if (leftBack) {
            drawBackArrowIcon(canvas, hubRect.centerX(), hubRect.centerY(), theme.keyTextColor)
        } else {
            drawFourDotHubIcon(canvas, hubRect.centerX(), hubRect.centerY(), activePanel == PanelMode.MODES)
        }

        // Right fixed button: × (dismiss suggestions) or Mic quick button
        val rightButtonRect = if (suggestionItems.isNotEmpty()) dismissRect else micRightRect
        if (!rightButtonRect.isEmpty) {
            canvas.drawRoundRect(rightButtonRect, 14f * density, 14f * density, pillBgPaint)
            if (suggestionItems.isNotEmpty()) {
                drawCloseIcon(canvas, rightButtonRect.centerX(), rightButtonRect.centerY(), theme.keyTextColor)
            } else {
                drawMicIcon(canvas, rightButtonRect.centerX(), rightButtonRect.centerY(), theme.keyTextColor)
            }
        }

        val clipLeft = hubRect.right + 4f * density
        val clipRight = if (!rightButtonRect.isEmpty) rightButtonRect.left - 4f * density else width - 6f * density
        if (clipRight <= clipLeft) return

        canvas.save()
        canvas.clipRect(clipLeft, 0f, clipRight, row1HeightPx)
        canvas.translate(-row1ScrollOffset, 0f)

        if (suggestionItems.isNotEmpty()) {
            val sBaseline = -(suggestionTextPaint.ascent() + suggestionTextPaint.descent()) / 2f
            for (i in suggestionItems.indices) {
                val (rect, chip) = suggestionItems[i]
                val isHighlight = chip.isPrimary || chip.isSpellingCorrection || chip.isTransliteration
                if (isHighlight) {
                    suggestionTextPaint.typeface = Typeface.DEFAULT_BOLD
                    suggestionTextPaint.color = theme.accentColor
                } else {
                    suggestionTextPaint.typeface = Typeface.DEFAULT
                    suggestionTextPaint.color = theme.keyTextColor
                }
                val label = TextUtils.ellipsize(
                    chip.text,
                    suggestionTextPaint,
                    (rect.width() - 8f * density).coerceAtLeast(10f),
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(label, rect.centerX(), rect.centerY() + sBaseline, suggestionTextPaint)

                if (i < suggestionItems.lastIndex) {
                    canvas.drawLine(
                        rect.right + 1f * density,
                        9f * density,
                        rect.right + 1f * density,
                        row1HeightPx - 9f * density,
                        subtleDividerPaint
                    )
                }
            }
            suggestionTextPaint.color = theme.keyTextColor
        } else {
            for (i in row1ScrollItems.indices) {
                val item = row1ScrollItems[i]
                if (item.underlineActive) {
                    if (item.active) {
                        canvas.drawRoundRect(item.rect, 12f * density, 12f * density, primaryPillBgPaint)
                        canvas.drawRect(
                            item.rect.left + 8f * density,
                            item.rect.bottom - 2.5f * density,
                            item.rect.right - 8f * density,
                            item.rect.bottom,
                            underlinePaint
                        )
                    } else {
                        canvas.drawRoundRect(item.rect, 12f * density, 12f * density, pillBgPaint)
                    }
                } else if (item.active) {
                    canvas.drawRoundRect(item.rect, 12f * density, 12f * density, activeHighlightPaint)
                    canvas.drawRoundRect(item.rect, 12f * density, 12f * density, outlinePaint)
                }
                canvas.drawText(item.label, item.rect.centerX(), item.rect.centerY() + tBaseline, textPaint)
            }
        }
        canvas.restore()
    }

    private fun drawRow2EmojiStrip(canvas: Canvas) {
        val eBaseline = -(emojiTextPaint.ascent() + emojiTextPaint.descent()) / 2f
        val tBaseline = -(textPaint.ascent() + textPaint.descent()) / 2f

        val clipRight = if (!emojiMoreRect.isEmpty) emojiMoreRect.left - 4f * density else width.toFloat()
        canvas.save()
        canvas.clipRect(4f * density, row1HeightPx, clipRight, height.toFloat())
        canvas.translate(-row2ScrollOffset, 0f)
        for (i in row2EmojiItems.indices) {
            val (rect, emoji) = row2EmojiItems[i]
            canvas.drawText(emoji, rect.centerX(), rect.centerY() + eBaseline, emojiTextPaint)
        }
        canvas.restore()

        if (!emojiMoreRect.isEmpty) {
            canvas.drawRoundRect(emojiMoreRect, 10f * density, 10f * density, pillBgPaint)
            canvas.drawText("•••", emojiMoreRect.centerX(), emojiMoreRect.centerY() + tBaseline, textPaint)
        }
    }

    private fun drawFourDotHubIcon(canvas: Canvas, cx: Float, cy: Float, active: Boolean) {
        dotPaint.color = if (active) theme.accentColor else theme.functionalKeyTextColor
        val box = 4.5f * density
        val gap = 2.8f * density
        val r = 1.6f * density
        val offsets = arrayOf(
            -gap / 2f - box to -gap / 2f - box,
            gap / 2f to -gap / 2f - box,
            -gap / 2f - box to gap / 2f,
            gap / 2f to gap / 2f
        )
        for ((ox, oy) in offsets) {
            canvas.drawRoundRect(cx + ox, cy + oy, cx + ox + box, cy + oy + box, r, r, dotPaint)
        }
    }

    private fun drawBackArrowIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        vectorStrokePaint.color = color
        val s = 6.5f * density
        canvas.drawLine(cx - s, cy, cx + s, cy, vectorStrokePaint)
        vectorPath.reset()
        vectorPath.moveTo(cx - s * 0.25f, cy - s * 0.68f)
        vectorPath.lineTo(cx - s, cy)
        vectorPath.lineTo(cx - s * 0.25f, cy + s * 0.68f)
        canvas.drawPath(vectorPath, vectorStrokePaint)
    }

    private fun drawCloseIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        vectorStrokePaint.color = color
        val s = 5.2f * density
        canvas.drawLine(cx - s, cy - s, cx + s, cy + s, vectorStrokePaint)
        canvas.drawLine(cx + s, cy - s, cx - s, cy + s, vectorStrokePaint)
    }

    private fun drawMicIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        vectorStrokePaint.color = color
        val w = 3.4f * density
        val h = 5.4f * density
        vectorRect.set(cx - w, cy - h - 1.5f * density, cx + w, cy + h * 0.35f)
        canvas.drawRoundRect(vectorRect, w, w, vectorStrokePaint)

        val arcW = 6.2f * density
        vectorRect.set(cx - arcW, cy - 3.5f * density, cx + arcW, cy + 4.8f * density)
        canvas.drawArc(vectorRect, 0f, 180f, false, vectorStrokePaint)
        canvas.drawLine(cx, cy + 4.8f * density, cx, cy + 7.5f * density, vectorStrokePaint)
        canvas.drawLine(cx - 3.5f * density, cy + 7.5f * density, cx + 3.5f * density, cy + 7.5f * density, vectorStrokePaint)
    }

    private fun triggerGradientWave(originXInView: Float) {
        waveOriginX = originXInView
        waveActive = true
        waveProgress = 0f
        waveAnimator?.cancel()
        waveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                waveProgress = anim.animatedValue as Float
                if (waveProgress >= 0.99f) {
                    waveActive = false
                }
                invalidate()
            }
            start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = x
                touchDownY = y
                lastDragX = x
                isDragging = false
                activeTouchRow = if (y <= row1HeightPx) 1 else 2
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dxTotal = x - touchDownX
                if (!isDragging && abs(dxTotal) > touchSlop) {
                    isDragging = true
                }
                if (isDragging) {
                    val delta = lastDragX - x
                    if (activeTouchRow == 1 && row1MaxScroll > 0f) {
                        row1ScrollOffset = (row1ScrollOffset + delta).coerceIn(0f, row1MaxScroll)
                        invalidate()
                    } else if (activeTouchRow == 2 && row2MaxScroll > 0f) {
                        row2ScrollOffset = (row2ScrollOffset + delta).coerceIn(0f, row2MaxScroll)
                        invalidate()
                    }
                }
                lastDragX = x
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (isDragging) {
                    isDragging = false
                    return true
                }
                handleTap(x, y)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                return true
            }
        }
        return false
    }

    private fun handleTap(x: Float, y: Float) {
        if (y <= row1HeightPx) {
            if (isVoiceListening && voiceBannerRect.contains(x, y)) {
                onVoiceClick()
                return
            }
            if (!hubRect.isEmpty && x <= hubRect.right + 4f * density) {
                triggerGradientWave(hubRect.centerX())
                if (expandedTool != null) {
                    expandedTool = null
                    row1ScrollOffset = 0f
                    recomputeRects()
                    invalidate()
                } else {
                    val next = if (activePanel == PanelMode.MODES) PanelMode.NONE else PanelMode.MODES
                    onTogglePanelClick(next)
                }
                return
            }
            if (suggestionItems.isNotEmpty()) {
                if (!dismissRect.isEmpty && x >= dismissRect.left - 4f * density) {
                    onDismissSuggestionsClick()
                    return
                }
                val scrolledX = x + row1ScrollOffset
                for ((rect, chip) in suggestionItems) {
                    if (scrolledX >= rect.left && scrolledX <= rect.right) {
                        triggerGradientWave(x)
                        onSuggestionClick(chip)
                        return
                    }
                }
                return
            }

            if (!micRightRect.isEmpty && x >= micRightRect.left - 4f * density) {
                triggerGradientWave(micRightRect.centerX())
                onVoiceClick()
                return
            }

            val scrolledX = x + row1ScrollOffset
            for (item in row1ScrollItems) {
                if (scrolledX >= item.rect.left && scrolledX <= item.rect.right) {
                    triggerGradientWave(x)
                    item.onClick(x)
                    return
                }
            }
        } else if (shouldShowEmojiRow()) {
            if (!emojiMoreRect.isEmpty && x >= emojiMoreRect.left - 4f * density) {
                val next = if (activePanel == PanelMode.EMOJI) PanelMode.NONE else PanelMode.EMOJI
                onTogglePanelClick(next)
                return
            }
            val scrolledX = x + row2ScrollOffset
            for ((rect, emoji) in row2EmojiItems) {
                if (scrolledX >= rect.left && scrolledX <= rect.right) {
                    onQuickEmojiClick(emoji)
                    return
                }
            }
        }
    }

    private fun handleToolClick(tool: ToolbarTool) {
        when (tool) {
            ToolbarTool.FONTS,
            ToolbarTool.MODES,
            ToolbarTool.THEMES,
            ToolbarTool.AI,
            ToolbarTool.SNIPPETS -> {
                expandedTool = if (expandedTool == tool) null else tool
                row1ScrollOffset = 0f
                recomputeRects()
                invalidate()
            }
            ToolbarTool.EMOJI -> onTogglePanelClick(if (activePanel == PanelMode.EMOJI) PanelMode.NONE else PanelMode.EMOJI)
            ToolbarTool.GIF -> onTogglePanelClick(if (activePanel == PanelMode.GIF) PanelMode.NONE else PanelMode.GIF)
            ToolbarTool.CLIPBOARD -> onTogglePanelClick(if (activePanel == PanelMode.CLIPBOARD) PanelMode.NONE else PanelMode.CLIPBOARD)
            ToolbarTool.HANDWRITING -> onTogglePanelClick(if (activePanel == PanelMode.HANDWRITING) PanelMode.NONE else PanelMode.HANDWRITING)
            ToolbarTool.TRANSLATE -> onQuickAiAction(QuickAiAction.TRANSLATE)
            ToolbarTool.NUMPAD -> onToggleNumberPadClick()
            ToolbarTool.VOICE -> onVoiceClick()
            ToolbarTool.INCOGNITO -> onToggleIncognitoMode(!isIncognito)
            ToolbarTool.SETTINGS -> onOpenSettingsClick()
        }
    }

    private fun recomputeRects() {
        hubRect.setEmpty()
        micRightRect.setEmpty()
        dismissRect.setEmpty()
        emojiMoreRect.setEmpty()
        voiceBannerRect.setEmpty()
        row1ScrollItems.clear()
        suggestionItems.clear()
        row2EmojiItems.clear()
        if (width <= 0 || height <= 0) return

        val padX = 6f * density
        val top1 = 4f * density
        val bot1 = row1HeightPx - 4f * density

        if (isVoiceListening) {
            voiceBannerRect.set(padX, top1, width - padX, bot1)
            row1MaxScroll = 0f
        } else {
            val sideBtnSize = 40f * density
            hubRect.set(padX, top1, padX + sideBtnSize, bot1)

            val rightRect = RectF(width - padX - sideBtnSize, top1, width - padX, bot1)
            if (suggestionItems.isNotEmpty() || suggestions.isNotEmpty()) {
                dismissRect.set(rightRect)
            } else {
                micRightRect.set(rightRect)
            }

            val areaStart = hubRect.right + 6f * density
            val areaEnd = rightRect.left - 6f * density
            val visibleWidth = (areaEnd - areaStart).coerceAtLeast(1f)

            if (suggestions.isNotEmpty()) {
                val minChipW = 78f * density
                val naturalW = visibleWidth / suggestions.size.coerceAtLeast(1)
                val chipW = maxOf(minChipW, naturalW)
                var curX = areaStart
                for (chip in suggestions) {
                    suggestionItems.add(RectF(curX, top1, curX + chipW, bot1) to chip)
                    curX += chipW + 2f * density
                }
                row1MaxScroll = (curX - areaEnd).coerceAtLeast(0f)
                row1ScrollOffset = row1ScrollOffset.coerceIn(0f, row1MaxScroll)
            } else if (expandedTool != null) {
                var curX = areaStart
                val itemSpecs = buildExpandedStripItems(expandedTool!!)
                for ((label, active, action) in itemSpecs) {
                    val textW = textPaint.measureText(label)
                    val itemW = (textW + 24f * density).coerceAtLeast(56f * density)
                    row1ScrollItems.add(
                        StripItem(
                            rect = RectF(curX, top1 + 1f * density, curX + itemW, bot1 - 1f * density),
                            label = label,
                            active = active,
                            underlineActive = true,
                            onClick = { action() }
                        )
                    )
                    curX += itemW + 6f * density
                }
                row1MaxScroll = (curX - areaEnd).coerceAtLeast(0f)
                row1ScrollOffset = row1ScrollOffset.coerceIn(0f, row1MaxScroll)
            } else {
                var curX = areaStart
                val tools = toolbarPrefs.topBarTools.ifEmpty { ToolbarTool.DEFAULT_BAR }
                for (tool in tools) {
                    val label = if (tool == ToolbarTool.INCOGNITO && isIncognito) "🕶 ON" else tool.iconLabel
                    val textW = textPaint.measureText(label)
                    val itemW = (textW + 20f * density).coerceAtLeast(48f * density)
                    val isActive = when (tool) {
                        ToolbarTool.FONTS -> toolbarPrefs.activeFontStyle != StylishFontStyle.STANDARD
                        ToolbarTool.EMOJI -> activePanel == PanelMode.EMOJI
                        ToolbarTool.GIF -> activePanel == PanelMode.GIF
                        ToolbarTool.CLIPBOARD -> activePanel == PanelMode.CLIPBOARD
                        ToolbarTool.HANDWRITING -> activePanel == PanelMode.HANDWRITING
                        ToolbarTool.NUMPAD -> isNumberPadActive
                        ToolbarTool.INCOGNITO -> isIncognito
                        ToolbarTool.MODES -> advancedPrefs.gamingModeEnabled
                        else -> false
                    }
                    row1ScrollItems.add(
                        StripItem(
                            rect = RectF(curX, top1 + 1f * density, curX + itemW, bot1 - 1f * density),
                            label = label,
                            active = isActive,
                            onClick = { handleToolClick(tool) }
                        )
                    )
                    curX += itemW + 4f * density
                }
                // Trailing "+ Edit" shortcut inside custom toolbar
                val editW = 54f * density
                row1ScrollItems.add(
                    StripItem(
                        rect = RectF(curX, top1 + 1f * density, curX + editW, bot1 - 1f * density),
                        label = "+ Edit",
                        active = false,
                        onClick = { onOpenToolbarCustomizeClick() }
                    )
                )
                curX += editW + 4f * density
                row1MaxScroll = (curX - areaEnd).coerceAtLeast(0f)
                row1ScrollOffset = row1ScrollOffset.coerceIn(0f, row1MaxScroll)
            }
        }

        if (shouldShowEmojiRow()) {
            val top2 = row1HeightPx + 2f * density
            val bot2 = height - 2f * density
            val moreW = 42f * density
            emojiMoreRect.set(width - padX - moreW, top2 + 2f * density, width - padX, bot2 - 2f * density)

            val defaults = listOf(
                "😂", "❤️", "🙏", "🥰", "🤣", "👍", "😭", "😁", "🔥", "😍", "👌", "🌹", "🎉", "💯", "🥳", "✨"
            )
            val combinedEmojis = (recentEmojis + defaults).distinct().take(18)
            var curX = padX
            val cellW = 40f * density
            for (em in combinedEmojis) {
                row2EmojiItems.add(RectF(curX, top2, curX + cellW, bot2) to em)
                curX += cellW
            }
            val visibleEmojiWidth = (emojiMoreRect.left - padX - 4f * density).coerceAtLeast(1f)
            row2MaxScroll = (curX - padX - visibleEmojiWidth).coerceAtLeast(0f)
            row2ScrollOffset = row2ScrollOffset.coerceIn(0f, row2MaxScroll)
        } else {
            row2MaxScroll = 0f
            row2ScrollOffset = 0f
        }
    }

    private fun buildExpandedStripItems(tool: ToolbarTool): List<Triple<String, Boolean, () -> Unit>> {
        return when (tool) {
            ToolbarTool.FONTS -> StylishFontStyle.entries.map { style ->
                Triple(style.displayLabel, toolbarPrefs.activeFontStyle == style) {
                    onSelectStylishFont(style)
                }
            }
            ToolbarTool.MODES -> buildList {
                LayoutFormFactor.entries.forEach { factor ->
                    add(Triple(factor.label, advancedPrefs.formFactor == factor) { onSetFormFactor(factor) })
                }
                add(Triple("🎮 Gaming", advancedPrefs.gamingModeEnabled) {
                    onToggleGamingMode(!advancedPrefs.gamingModeEnabled)
                })
                add(Triple("◀▶ Cursor", advancedPrefs.cursorGestureEnabled) {
                    onToggleCursorGesture(!advancedPrefs.cursorGestureEnabled)
                })
            }
            ToolbarTool.THEMES -> buildList {
                BuiltInThemes.all.forEach { t ->
                    add(Triple(t.name, theme.themeId == t.id) { onSelectThemeById(t.id) })
                }
                add(Triple("+ Gallery", false) { onOpenThemesClick() })
            }
            ToolbarTool.AI -> listOf(
                Triple("Rewrite", false) { onQuickAiAction(QuickAiAction.REWRITE) },
                Triple("Grammar", false) { onQuickAiAction(QuickAiAction.GRAMMAR) },
                Triple("Summarize", false) { onQuickAiAction(QuickAiAction.SUMMARIZE) },
                Triple("Translate", false) { onQuickAiAction(QuickAiAction.TRANSLATE) },
                Triple("Open AI", false) { onTogglePanelClick(PanelMode.AI_ASSISTANT) }
            )
            ToolbarTool.SNIPPETS -> buildList {
                snippets.forEach { sn ->
                    add(Triple(sn.title, false) { onInsertSnippetText(sn.content) })
                }
                add(Triple("+ Manage", false) { onTogglePanelClick(PanelMode.SNIPPETS) })
            }
            else -> emptyList()
        }
    }
}
