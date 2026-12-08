package com.fastkeyboard.ime.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.PanelMode
import com.fastkeyboard.core.model.SuggestionChip
import kotlin.math.roundToInt

/**
 * Dual-strip Canvas-rendered toolbar inspired by minimalist AMOLED keyboards:
 * - Top strip (36dp): Voice banner, candidate suggestions (+ dismiss), or quick AI pills
 * - Bottom strip (38dp): Clean minimalist icon bar for Hub/Modes, Mic, Emoji, Clipboard,
 *   AI Assistant, 123 Pad, Language, and Themes.
 */
@SuppressLint("ViewConstructor")
class ToolbarSuggestionView(
    context: Context,
    private val onLanguageCycleClick: () -> Unit,
    private val onToggleNumberPadClick: () -> Unit,
    private val onTogglePanelClick: (PanelMode) -> Unit,
    private val onVoiceClick: () -> Unit,
    private val onOpenThemesClick: () -> Unit,
    private val onDismissSuggestionsClick: () -> Unit,
    private val onSuggestionClick: (SuggestionChip) -> Unit,
    private val onQuickAiAction: (QuickAiAction) -> Unit = {}
) : View(context) {

    enum class QuickAiAction {
        REWRITE,
        GRAMMAR,
        SUMMARIZE,
        TRANSLATE
    }

    private val density = resources.displayMetrics.density
    private var theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark

    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val primaryPillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pillOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val activeIconBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val subtleDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 11.5f * density
    }
    private val suggestionTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
        textSize = 14f * density
    }
    private val iconTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14.5f * density
    }
    private val smallBadgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 10.5f * density
    }

    private data class ActionHitTarget(
        val rect: RectF,
        val label: String,
        val active: Boolean = false,
        val outline: Boolean = false,
        val isGridIcon: Boolean = false,
        val onClick: () -> Unit
    )

    private val chipRects = ArrayList<Pair<RectF, SuggestionChip>>(3)
    private val dismissSuggestionsRect = RectF()
    private val voiceBannerRect = RectF()
    private val topQuickPills = ArrayList<ActionHitTarget>(4)
    private val bottomIconButtons = ArrayList<ActionHitTarget>(8)

    private var suggestions: List<SuggestionChip> = emptyList()
    private var activeLanguage: LanguageId = LanguageId.ENGLISH
    private var activePanel: PanelMode = PanelMode.NONE
    private var isNumberPadActive: Boolean = false
    private var isPasswordField: Boolean = false
    private var isIncognito: Boolean = false
    private var isVoiceListening: Boolean = false
    private var isGamingMode: Boolean = false
    private var lastShowsTopStrip: Boolean = true

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        applyTheme(theme, customTypeface = null)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens, customTypeface: Typeface?) {
        theme = newTheme
        pillBgPaint.color = newTheme.functionalKeyBackgroundColor
        primaryPillBgPaint.color = (newTheme.accentColor and 0x00FFFFFF) or (0x4D shl 24)
        activeIconBgPaint.color = (newTheme.accentColor and 0x00FFFFFF) or (0x3D shl 24)
        pillOutlinePaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x44 shl 24)
        subtleDividerPaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x24 shl 24)
        pillTextPaint.color = newTheme.keyTextColor
        suggestionTextPaint.color = newTheme.keyTextColor
        iconTextPaint.color = newTheme.functionalKeyTextColor
        smallBadgePaint.color = newTheme.keyTextColor

        val tf = customTypeface ?: Typeface.DEFAULT
        pillTextPaint.typeface = Typeface.create(tf, Typeface.BOLD)
        suggestionTextPaint.typeface = tf
        iconTextPaint.typeface = Typeface.create(tf, Typeface.BOLD)
        smallBadgePaint.typeface = Typeface.create(tf, Typeface.BOLD)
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
        gamingModeActive: Boolean = false
    ) {
        activeLanguage = newLanguage
        suggestions = if (passwordField) emptyList() else newSuggestions.take(3)
        activePanel = newPanelMode
        isNumberPadActive = numberPadActive
        isPasswordField = passwordField
        isIncognito = incognito
        isVoiceListening = voiceListening
        isGamingMode = gamingModeActive

        val showTopStrip = shouldShowTopStrip()
        if (showTopStrip != lastShowsTopStrip) {
            lastShowsTopStrip = showTopStrip
            requestLayout()
        }
        recomputeRects()
        invalidate()
    }

    private fun shouldShowTopStrip(): Boolean {
        if (isVoiceListening || suggestions.isNotEmpty()) return true
        return !isPasswordField && !isGamingMode
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val totalDp = if (shouldShowTopStrip()) 74f else 40f
        val height = resolveSize((totalDp * density).roundToInt(), heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeRects()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.backgroundColor)

        val topStripVisible = shouldShowTopStrip()
        val topStripBottom = if (topStripVisible) 36f * density else 0f

        if (topStripVisible) {
            drawTopStrip(canvas)
            canvas.drawLine(8f * density, topStripBottom, width - 8f * density, topStripBottom, subtleDividerPaint)
        }

        drawBottomIconBar(canvas)
        canvas.drawLine(0f, height - 1f, width.toFloat(), height - 1f, subtleDividerPaint)
    }

    private fun drawTopStrip(canvas: Canvas) {
        val pillRadius = 15f * density
        val pillBaseline = -(pillTextPaint.ascent() + pillTextPaint.descent()) / 2f

        if (isVoiceListening && !voiceBannerRect.isEmpty) {
            canvas.drawRoundRect(voiceBannerRect, pillRadius, pillRadius, primaryPillBgPaint)
            canvas.drawRoundRect(voiceBannerRect, pillRadius, pillRadius, pillOutlinePaint)
            canvas.drawText(
                "🎙 Listening offline... Tap to Stop",
                voiceBannerRect.centerX(),
                voiceBannerRect.centerY() + pillBaseline,
                pillTextPaint
            )
            return
        }

        if (chipRects.isNotEmpty()) {
            val sugBaseline = -(suggestionTextPaint.ascent() + suggestionTextPaint.descent()) / 2f
            for (i in chipRects.indices) {
                val (rect, chip) = chipRects[i]
                if (chip.isPrimary || chip.isSpellingCorrection) {
                    canvas.drawRoundRect(rect, 10f * density, 10f * density, primaryPillBgPaint)
                    suggestionTextPaint.typeface = Typeface.DEFAULT_BOLD
                } else {
                    suggestionTextPaint.typeface = Typeface.DEFAULT
                }
                val label = TextUtils.ellipsize(
                    chip.text,
                    suggestionTextPaint,
                    (rect.width() - 8f * density).coerceAtLeast(10f),
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(label, rect.centerX(), rect.centerY() + sugBaseline, suggestionTextPaint)

                if (i < chipRects.lastIndex) {
                    canvas.drawLine(
                        rect.right + 2f * density,
                        rect.top + 6f * density,
                        rect.right + 2f * density,
                        rect.bottom - 6f * density,
                        subtleDividerPaint
                    )
                }
            }
            if (!dismissSuggestionsRect.isEmpty) {
                canvas.drawRoundRect(dismissSuggestionsRect, 10f * density, 10f * density, pillBgPaint)
                canvas.drawText(
                    "×",
                    dismissSuggestionsRect.centerX(),
                    dismissSuggestionsRect.centerY() + pillBaseline,
                    pillTextPaint
                )
            }
            return
        }

        if (isIncognito) {
            val r = RectF(8f * density, 5f * density, width - 8f * density, 31f * density)
            canvas.drawRoundRect(r, pillRadius, pillRadius, pillBgPaint)
            canvas.drawRoundRect(r, pillRadius, pillRadius, pillOutlinePaint)
            canvas.drawText(
                "🕶 Incognito Mode • Clipboard & History Paused",
                r.centerX(),
                r.centerY() + pillBaseline,
                pillTextPaint
            )
            return
        }

        for (i in topQuickPills.indices) {
            val pill = topQuickPills[i]
            canvas.drawRoundRect(pill.rect, pillRadius, pillRadius, pillBgPaint)
            canvas.drawRoundRect(pill.rect, pillRadius, pillRadius, pillOutlinePaint)
            val label = TextUtils.ellipsize(
                pill.label,
                pillTextPaint,
                (pill.rect.width() - 8f * density).coerceAtLeast(8f),
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(label, pill.rect.centerX(), pill.rect.centerY() + pillBaseline, pillTextPaint)
        }
    }

    private fun drawBottomIconBar(canvas: Canvas) {
        val iconBaseline = -(iconTextPaint.ascent() + iconTextPaint.descent()) / 2f
        val badgeBaseline = -(smallBadgePaint.ascent() + smallBadgePaint.descent()) / 2f
        val iconRadius = 11f * density

        for (i in bottomIconButtons.indices) {
            val btn = bottomIconButtons[i]
            if (btn.active) {
                canvas.drawRoundRect(btn.rect, iconRadius, iconRadius, activeIconBgPaint)
            }
            if (btn.isGridIcon) {
                drawFourDotHubIcon(canvas, btn.rect.centerX(), btn.rect.centerY(), btn.active)
            } else {
                val paint = if (btn.label.length > 2) smallBadgePaint else iconTextPaint
                val bl = if (btn.label.length > 2) badgeBaseline else iconBaseline
                canvas.drawText(btn.label, btn.rect.centerX(), btn.rect.centerY() + bl, paint)
            }
        }
    }

    private fun drawFourDotHubIcon(canvas: Canvas, cx: Float, cy: Float, active: Boolean) {
        val prevColor = smallBadgePaint.color
        smallBadgePaint.color = if (active) theme.keyTextColor else theme.functionalKeyTextColor
        val box = 4.2f * density
        val gap = 2.6f * density
        val radius = 1.4f * density
        val offsets = arrayOf(
            -gap / 2f - box to -gap / 2f - box,
            gap / 2f to -gap / 2f - box,
            -gap / 2f - box to gap / 2f,
            gap / 2f to gap / 2f
        )
        for ((ox, oy) in offsets) {
            canvas.drawRoundRect(cx + ox, cy + oy, cx + ox + box, cy + oy + box, radius, radius, smallBadgePaint)
        }
        smallBadgePaint.color = prevColor
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            if (isVoiceListening && voiceBannerRect.contains(x, y)) {
                onVoiceClick()
                return true
            }
            if (chipRects.isNotEmpty()) {
                if (!dismissSuggestionsRect.isEmpty && dismissSuggestionsRect.contains(x, y)) {
                    onDismissSuggestionsClick()
                    return true
                }
                for (i in chipRects.indices) {
                    val (rect, chip) = chipRects[i]
                    if (rect.contains(x, y)) {
                        onSuggestionClick(chip)
                        return true
                    }
                }
            }
            for (i in topQuickPills.indices) {
                val pill = topQuickPills[i]
                if (pill.rect.contains(x, y)) {
                    pill.onClick()
                    return true
                }
            }
            for (i in bottomIconButtons.indices) {
                val btn = bottomIconButtons[i]
                if (btn.rect.contains(x, y)) {
                    btn.onClick()
                    return true
                }
            }
        }
        return event.actionMasked == MotionEvent.ACTION_DOWN
    }

    private fun recomputeRects() {
        chipRects.clear()
        dismissSuggestionsRect.setEmpty()
        voiceBannerRect.setEmpty()
        topQuickPills.clear()
        bottomIconButtons.clear()
        if (width <= 0 || height <= 0) return

        val padX = 6f * density
        val showTop = shouldShowTopStrip()
        val topStripBottom = if (showTop) 36f * density else 0f

        if (showTop) {
            val pillTop = 4f * density
            val pillBottom = topStripBottom - 4f * density

            if (isVoiceListening) {
                voiceBannerRect.set(padX, pillTop, width - padX, pillBottom)
            } else if (suggestions.isNotEmpty()) {
                val closeWidth = 30f * density
                dismissSuggestionsRect.set(width - padX - closeWidth, pillTop, width - padX, pillBottom)
                val usable = (width - closeWidth - padX * 2f).coerceAtLeast(1f)
                val count = suggestions.size
                val gap = 4f * density
                val chipWidth = ((usable - gap * (count - 1)) / count.toFloat()).coerceAtLeast(1f)
                for (i in 0 until count) {
                    val left = padX + i * (chipWidth + gap)
                    chipRects.add(RectF(left, pillTop, left + chipWidth, pillBottom) to suggestions[i])
                }
            } else if (!isIncognito) {
                val pills = listOf(
                    "✨ Rewrite" to QuickAiAction.REWRITE,
                    "abc Grammar" to QuickAiAction.GRAMMAR,
                    "📝 Summarize" to QuickAiAction.SUMMARIZE,
                    "文A Translate" to QuickAiAction.TRANSLATE
                )
                val gap = 5f * density
                val pillWidth = ((width - padX * 2f - gap * (pills.size - 1)) / pills.size.toFloat()).coerceAtLeast(1f)
                for (i in pills.indices) {
                    val (label, actionType) = pills[i]
                    val left = padX + i * (pillWidth + gap)
                    topQuickPills.add(
                        ActionHitTarget(
                            rect = RectF(left, pillTop, left + pillWidth, pillBottom),
                            label = label,
                            outline = true,
                            onClick = { onQuickAiAction(actionType) }
                        )
                    )
                }
            }
        }

        val iconTop = topStripBottom + 3f * density
        val iconBottom = height - 3f * density
        val langPrefix = when {
            isPasswordField -> "🔒 "
            isIncognito -> "🕶 "
            else -> ""
        }
        val langLabel = "$langPrefix${activeLanguage.displayLabel}"

        val items = listOf(
            ActionSpec(
                label = "Hub",
                active = activePanel == PanelMode.MODES,
                isGridIcon = true,
                weight = 0.9f
            ) {
                val next = if (activePanel == PanelMode.MODES) PanelMode.NONE else PanelMode.MODES
                onTogglePanelClick(next)
            },
            ActionSpec("🎙", isVoiceListening, weight = 0.9f) { onVoiceClick() },
            ActionSpec(
                label = "😊",
                active = activePanel == PanelMode.EMOJI || activePanel == PanelMode.KAOMOJI_SYMBOLS || activePanel == PanelMode.GIF,
                weight = 0.9f
            ) {
                val next = if (activePanel == PanelMode.EMOJI) PanelMode.NONE else PanelMode.EMOJI
                onTogglePanelClick(next)
            },
            ActionSpec(
                label = "📋",
                active = activePanel == PanelMode.CLIPBOARD || activePanel == PanelMode.SNIPPETS,
                weight = 0.9f
            ) {
                val next = if (activePanel == PanelMode.CLIPBOARD) PanelMode.NONE else PanelMode.CLIPBOARD
                onTogglePanelClick(next)
            },
            ActionSpec("✨", activePanel == PanelMode.AI_ASSISTANT, weight = 0.9f) {
                val next = if (activePanel == PanelMode.AI_ASSISTANT) PanelMode.NONE else PanelMode.AI_ASSISTANT
                onTogglePanelClick(next)
            },
            ActionSpec("123", isNumberPadActive, weight = 0.95f) { onToggleNumberPadClick() },
            ActionSpec(langLabel, false, weight = 1.45f) { onLanguageCycleClick() },
            ActionSpec(if (isGamingMode) "🎮" else "🎨", isGamingMode, weight = 0.9f) {
                if (isGamingMode) {
                    onTogglePanelClick(PanelMode.MODES)
                } else {
                    onOpenThemesClick()
                }
            }
        )

        val gap = 3f * density
        val usableWidth = (width - padX * 2f - gap * (items.size - 1)).coerceAtLeast(1f)
        val totalWeight = items.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        var curX = padX
        for (item in items) {
            val w = usableWidth * (item.weight / totalWeight)
            bottomIconButtons.add(
                ActionHitTarget(
                    rect = RectF(curX, iconTop, curX + w, iconBottom),
                    label = item.label,
                    active = item.active,
                    isGridIcon = item.isGridIcon,
                    onClick = item.onClick
                )
            )
            curX += w + gap
        }
    }

    private data class ActionSpec(
        val label: String,
        val active: Boolean,
        val isGridIcon: Boolean = false,
        val weight: Float = 1f,
        val onClick: () -> Unit
    )
}
