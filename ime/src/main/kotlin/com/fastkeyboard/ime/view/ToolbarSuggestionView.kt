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
import com.fastkeyboard.core.model.SuggestionChip
import kotlin.math.roundToInt

/**
 * Lightweight Canvas-rendered toolbar and suggestion/transliteration strip.
 * Zero child view inflation; displays active candidate chips or idle
 * language/theme/privacy controls.
 */
@SuppressLint("ViewConstructor")
class ToolbarSuggestionView(
    context: Context,
    private val onLanguageCycleClick: () -> Unit,
    private val onOpenThemesClick: () -> Unit,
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
        textSize = 14f * density
    }
    private val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
        textSize = 11.5f * density
    }

    private val chipRects = ArrayList<Pair<RectF, SuggestionChip>>(3)
    private val langPillRect = RectF()
    private val themePillRect = RectF()

    private var suggestions: List<SuggestionChip> = emptyList()
    private var activeLanguage: LanguageId = LanguageId.ENGLISH
    private var isPasswordField: Boolean = false
    private var isIncognito: Boolean = false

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
        badgeTextPaint.color = newTheme.functionalKeyTextColor
        val tf = customTypeface ?: Typeface.DEFAULT
        chipTextPaint.typeface = Typeface.create(tf, Typeface.BOLD)
        badgeTextPaint.typeface = tf
        invalidate()
    }

    fun updateToolbar(
        newLanguage: LanguageId,
        newSuggestions: List<SuggestionChip>,
        passwordField: Boolean,
        incognito: Boolean
    ) {
        activeLanguage = newLanguage
        suggestions = if (passwordField) emptyList() else newSuggestions.take(3)
        isPasswordField = passwordField
        isIncognito = incognito
        recomputeChipRects()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = resolveSize((40f * density).roundToInt(), heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeChipRects()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.backgroundColor)
        canvas.drawLine(0f, height - 1f, width.toFloat(), height - 1f, dividerPaint)

        val baseline = -(chipTextPaint.ascent() + chipTextPaint.descent()) / 2f

        if (chipRects.isNotEmpty()) {
            val radius = theme.cornerRadiusDp * density
            for (i in chipRects.indices) {
                val (rect, chip) = chipRects[i]
                val paint = if (chip.isPrimary) primaryChipBgPaint else chipBgPaint
                canvas.drawRoundRect(rect, radius, radius, paint)
                if (chip.isPrimary || theme.showKeyBorders) {
                    canvas.drawRoundRect(rect, radius, radius, dividerPaint)
                }
                canvas.drawText(chip.text, rect.centerX(), rect.centerY() + baseline, chipTextPaint)
            }
            return
        }

        val radius = theme.cornerRadiusDp * density
        if (!langPillRect.isEmpty) {
            canvas.drawRoundRect(langPillRect, radius, radius, chipBgPaint)
            if (theme.showKeyBorders) {
                canvas.drawRoundRect(langPillRect, radius, radius, dividerPaint)
            }
            val label = when (activeLanguage) {
                LanguageId.ENGLISH -> "EN • English"
                LanguageId.HINDI -> "HI • हिन्दी"
                LanguageId.HINGLISH -> "HI-EN • Hinglish"
            }
            canvas.drawText(label, langPillRect.centerX(), langPillRect.centerY() + baseline, chipTextPaint)
        }

        if (!themePillRect.isEmpty) {
            canvas.drawRoundRect(themePillRect, radius, radius, chipBgPaint)
            if (theme.showKeyBorders) {
                canvas.drawRoundRect(themePillRect, radius, radius, dividerPaint)
            }
            canvas.drawText("Themes", themePillRect.centerX(), themePillRect.centerY() + baseline, chipTextPaint)
        }

        val statusLabel = when {
            isPasswordField -> "Password"
            isIncognito -> "Incognito"
            else -> null
        }
        if (statusLabel != null) {
            val badgeBaseline = -(badgeTextPaint.ascent() + badgeTextPaint.descent()) / 2f
            val centerBetween = (langPillRect.right + themePillRect.left) / 2f
            canvas.drawText(
                statusLabel,
                centerBetween,
                height / 2f + badgeBaseline,
                badgeTextPaint
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            if (chipRects.isNotEmpty()) {
                for (i in chipRects.indices) {
                    val (rect, chip) = chipRects[i]
                    if (rect.contains(x, y)) {
                        onSuggestionClick(chip)
                        return true
                    }
                }
            } else {
                if (langPillRect.contains(x, y)) {
                    onLanguageCycleClick()
                    return true
                }
                if (themePillRect.contains(x, y)) {
                    onOpenThemesClick()
                    return true
                }
            }
        }
        return event.actionMasked == MotionEvent.ACTION_DOWN
    }

    private fun recomputeChipRects() {
        chipRects.clear()
        if (width <= 0 || height <= 0) return

        val padX = 6f * density
        val padY = 4f * density
        if (suggestions.isEmpty()) {
            val pillWidth = (138f * density).coerceAtMost(width * 0.45f)
            val themeWidth = (82f * density).coerceAtMost(width * 0.28f)
            langPillRect.set(padX, padY, padX + pillWidth, height - padY)
            themePillRect.set(width - padX - themeWidth, padY, width - padX, height - padY)
            return
        }

        langPillRect.setEmpty()
        themePillRect.setEmpty()
        val count = suggestions.size
        val totalGap = padX * (count + 1)
        val chipWidth = ((width - totalGap) / count.toFloat()).coerceAtLeast(1f)
        for (i in 0 until count) {
            val left = padX + i * (chipWidth + padX)
            val rect = RectF(left, padY, left + chipWidth, height - padY)
            chipRects.add(rect to suggestions[i])
        }
    }
}
