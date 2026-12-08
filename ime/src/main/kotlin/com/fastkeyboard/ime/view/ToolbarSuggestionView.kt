package com.fastkeyboard.ime.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.PanelMode
import com.fastkeyboard.core.model.SuggestionChip
import kotlin.math.roundToInt

/**
 * Lightweight Canvas-rendered toolbar and suggestion/transliteration/shortcut strip.
 * Idle bar exposes: Language switch, 123 Number Pad, Emoji, Clipboard, AI Assistant, Mic, and Themes.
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
    private val onSuggestionClick: (SuggestionChip) -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private var theme: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark

    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val primaryChipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val chipTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 12.5f * density
    }

    private data class ToolbarActionButton(
        val rect: RectF,
        val label: String,
        val active: Boolean = false,
        val onClick: () -> Unit
    )

    private val chipRects = ArrayList<Pair<RectF, SuggestionChip>>(3)
    private val dismissSuggestionsRect = RectF()
    private val voiceBannerRect = RectF()
    private val idleButtons = ArrayList<ToolbarActionButton>(8)

    private var suggestions: List<SuggestionChip> = emptyList()
    private var activeLanguage: LanguageId = LanguageId.ENGLISH
    private var activePanel: PanelMode = PanelMode.NONE
    private var isNumberPadActive: Boolean = false
    private var isPasswordField: Boolean = false
    private var isIncognito: Boolean = false
    private var isVoiceListening: Boolean = false
    private var isGamingMode: Boolean = false

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        applyTheme(theme, customTypeface = null)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens, customTypeface: Typeface?) {
        theme = newTheme
        chipBgPaint.color = newTheme.keyBackgroundColor
        primaryChipBgPaint.color = (newTheme.accentColor and 0x00FFFFFF) or (0x44 shl 24)
        dividerPaint.color = newTheme.keyBorderColor
        chipTextPaint.color = newTheme.keyTextColor
        val tf = customTypeface ?: Typeface.DEFAULT
        chipTextPaint.typeface = Typeface.create(tf, Typeface.BOLD)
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
        recomputeRects()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = resolveSize((42f * density).roundToInt(), heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeRects()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.backgroundColor)
        canvas.drawLine(0f, height - 1f, width.toFloat(), height - 1f, dividerPaint)

        val baseline = -(chipTextPaint.ascent() + chipTextPaint.descent()) / 2f
        val radius = theme.cornerRadiusDp * density

        if (isVoiceListening && !voiceBannerRect.isEmpty) {
            canvas.drawRoundRect(voiceBannerRect, radius, radius, primaryChipBgPaint)
            canvas.drawRoundRect(voiceBannerRect, radius, radius, dividerPaint)
            canvas.drawText(
                "🎙 Listening... Tap to Stop",
                voiceBannerRect.centerX(),
                voiceBannerRect.centerY() + baseline,
                chipTextPaint
            )
            return
        }

        if (chipRects.isNotEmpty()) {
            for (i in chipRects.indices) {
                val (rect, chip) = chipRects[i]
                val paint = if (chip.isPrimary || chip.isSpellingCorrection) primaryChipBgPaint else chipBgPaint
                canvas.drawRoundRect(rect, radius, radius, paint)
                if (chip.isPrimary || chip.isSpellingCorrection || theme.showKeyBorders) {
                    canvas.drawRoundRect(rect, radius, radius, dividerPaint)
                }
                canvas.drawText(chip.text, rect.centerX(), rect.centerY() + baseline, chipTextPaint)
            }
            if (!dismissSuggestionsRect.isEmpty) {
                canvas.drawRoundRect(dismissSuggestionsRect, radius, radius, chipBgPaint)
                canvas.drawText("×", dismissSuggestionsRect.centerX(), dismissSuggestionsRect.centerY() + baseline, chipTextPaint)
            }
            return
        }

        for (i in idleButtons.indices) {
            val btn = idleButtons[i]
            val paint = if (btn.active) primaryChipBgPaint else chipBgPaint
            canvas.drawRoundRect(btn.rect, radius, radius, paint)
            if (btn.active || theme.showKeyBorders) {
                canvas.drawRoundRect(btn.rect, radius, radius, dividerPaint)
            }
            canvas.drawText(btn.label, btn.rect.centerX(), btn.rect.centerY() + baseline, chipTextPaint)
        }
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
            } else {
                for (i in idleButtons.indices) {
                    val btn = idleButtons[i]
                    if (btn.rect.contains(x, y)) {
                        btn.onClick()
                        return true
                    }
                }
            }
        }
        return event.actionMasked == MotionEvent.ACTION_DOWN
    }

    private fun recomputeRects() {
        chipRects.clear()
        dismissSuggestionsRect.setEmpty()
        voiceBannerRect.setEmpty()
        idleButtons.clear()
        if (width <= 0 || height <= 0) return

        val padX = 4f * density
        val padY = 5f * density

        if (isVoiceListening) {
            voiceBannerRect.set(padX, padY, width - padX, height - padY)
            return
        }

        if (suggestions.isNotEmpty()) {
            val closeWidth = 30f * density
            dismissSuggestionsRect.set(width - padX - closeWidth, padY, width - padX, height - padY)
            val usableForChips = (width - closeWidth - padX).coerceAtLeast(1f)
            val count = suggestions.size
            val totalGap = padX * (count + 1)
            val chipWidth = ((usableForChips - totalGap) / count.toFloat()).coerceAtLeast(1f)
            for (i in 0 until count) {
                val left = padX + i * (chipWidth + padX)
                chipRects.add(RectF(left, padY, left + chipWidth, height - padY) to suggestions[i])
            }
            return
        }

        val statusPrefix = when {
            isPasswordField -> "🔒"
            isIncognito -> "🕶"
            else -> ""
        }
        val items = listOf(
            Triple("$statusPrefix${activeLanguage.displayLabel}", false) { onLanguageCycleClick() },
            Triple("123", isNumberPadActive) { onToggleNumberPadClick() },
            Triple("😊", activePanel == PanelMode.EMOJI || activePanel == PanelMode.KAOMOJI_SYMBOLS || activePanel == PanelMode.GIF) {
                val next = if (activePanel == PanelMode.EMOJI) PanelMode.NONE else PanelMode.EMOJI
                onTogglePanelClick(next)
            },
            Triple("📋", activePanel == PanelMode.CLIPBOARD || activePanel == PanelMode.SNIPPETS) {
                val next = if (activePanel == PanelMode.CLIPBOARD) PanelMode.NONE else PanelMode.CLIPBOARD
                onTogglePanelClick(next)
            },
            Triple("✨", activePanel == PanelMode.AI_ASSISTANT) {
                val next = if (activePanel == PanelMode.AI_ASSISTANT) PanelMode.NONE else PanelMode.AI_ASSISTANT
                onTogglePanelClick(next)
            },
            Triple("🎙", false) { onVoiceClick() },
            Triple(if (isGamingMode) "🎮" else "🎛", activePanel == PanelMode.MODES || isGamingMode) {
                val next = if (activePanel == PanelMode.MODES) PanelMode.NONE else PanelMode.MODES
                onTogglePanelClick(next)
            },
            Triple("🎨", false) { onOpenThemesClick() }
        )

        val totalGap = padX * (items.size + 1)
        val btnWidth = ((width - totalGap) / items.size.toFloat()).coerceAtLeast(1f)
        for (i in items.indices) {
            val (label, active, action) = items[i]
            val left = padX + i * (btnWidth + padX)
            idleButtons.add(
                ToolbarActionButton(
                    rect = RectF(left, padY, left + btnWidth, height - padY),
                    label = label,
                    active = active,
                    onClick = action
                )
            )
        }
    }
}
