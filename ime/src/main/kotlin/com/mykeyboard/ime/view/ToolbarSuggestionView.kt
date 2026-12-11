package com.mykeyboard.ime.view

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import com.mykeyboard.core.model.AdvancedModePreferences
import com.mykeyboard.core.model.BuiltInThemes
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.PanelMode
import com.mykeyboard.core.model.SnippetItem
import com.mykeyboard.core.model.StylishFontStyle
import com.mykeyboard.core.model.SuggestionChip
import com.mykeyboard.core.model.ThemeType
import com.mykeyboard.core.model.ToolbarPreferences
import com.mykeyboard.core.model.ToolbarTool
import com.mykeyboard.ime.popup.KeyPopupController
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Dual-strip Canvas toolbar:
 * - Row 1: Hub icon (⊞ / ←) + scrollable Tool Strip / Suggestions / Expanded strip (Fonts, Themes, etc.)
 *   with smooth strip switch transition and non-interruptible gradient wave ripple on tap.
 * - Row 2: 2-page swipeable Recent Emoji & Number Row strip:
 *     - Page 1: Most recent / quick emojis with 4-second debounced sequence reorder after tap.
 *     - Page 2: Number row (1..0) integrated directly into the top second bar.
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
    private val onToggleToolbarTool: (ToolbarTool) -> Unit = {},
    private val onResetToolbarTools: () -> Unit = {},
    private val onDismissSuggestionsClick: () -> Unit,
    private val onSuggestionClick: (SuggestionChip) -> Unit,
    private val onQuickEmojiClick: (String) -> Unit = {},
    private val onQuickNumberClick: (String) -> Unit = {},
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
    private val shortcutPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shortcutStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.25f * density
    }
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
    private val waveShaderMatrix = Matrix()
    private var waveBaseShader: LinearGradient? = null
    private var lastWaveShaderKey: String = ""
    private val bgGradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bgGradientColors3 = IntArray(3)
    private val bgGradientStopsTheme = floatArrayOf(0f, 0.52f, 1f)
    private val bgGradientStopsFlat = floatArrayOf(0f, 0.48f, 1f)
    private val bgGradientStopsCustom = floatArrayOf(0f, 0.50f, 1f)
    private var bgGradientShader: LinearGradient? = null
    private var lastGradientKey: String = ""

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
    private val numberTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14.5f * density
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
        val outlinedPill: Boolean = false,
        val tool: ToolbarTool? = null,
        val onClick: (centerX: Float) -> Unit
    )

    private var toolbarScale = 1.0f
    private var itemScale = 1.0f
    private var suggestionScale = 1.0f
    private var secondBarScale = 1.0f
    private var secondNumberTextScale = 1.0f
    private var secondNumberButtonScale = 1.0f
    private var backgroundOpacity = 1.0f
    private var row1HeightPx = 48f * density
    private var row2HeightPx = 40f * density

    private val hubRect = RectF()
    private val micRightRect = RectF()
    private val dismissRect = RectF()
    private val row2PageToggleRect = RectF()
    private val voiceBannerRect = RectF()
    private val voiceStopRect = RectF()
    private val voicePillRect = RectF()

    private val row1ScrollItems = ArrayList<StripItem>()
    private val suggestionItems = ArrayList<Pair<RectF, SuggestionChip>>()
    private val row2EmojiItems = ArrayList<Pair<RectF, String>>()
    private val row2NumberItems = ArrayList<Pair<RectF, String>>()

    private var row1ScrollOffset = 0f
    private var row1MaxScroll = 0f
    private var savedMainToolsScrollOffset = 0f

    // Row 2 2-page pager state (0f = Recent Emojis, 1f = Number Row)
    private var row2Page = 0
    private var row2PageFraction = 0f
    private var row2PageAnimator: ValueAnimator? = null
    private var row2ContentWidth = 1f

    // 4-second delayed sequence update for Page 1 recent emojis
    private val mainHandler = Handler(Looper.getMainLooper())
    private var displayedRecentEmojis: List<String> = emptyList()
    private var pendingRecentEmojis: List<String> = emptyList()
    private var freezeRecentOrderUntilMs: Long = 0L
    private var recentReorderRunnable: Runnable? = null

    private var expandedTool: ToolbarTool? = null
    private var inlineEditMode: Boolean = false
    private var toolbarPrefs: ToolbarPreferences = ToolbarPreferences()
    private var advancedPrefs: AdvancedModePreferences = AdvancedModePreferences()
    private var suggestions: List<SuggestionChip> = emptyList()
    private var snippets: List<SnippetItem> = emptyList()
    private var activeLanguage: LanguageId = LanguageId.ENGLISH
    private var activePanel: PanelMode = PanelMode.NONE
    private var isNumberPadActive: Boolean = false
    private var isPasswordField: Boolean = false
    private var isIncognito: Boolean = false
    private var isVoiceListening: Boolean = false
    private var voiceLanguageLabel: String = ""
    // Second-bar press previews — shares the Key Preview Popup switch & Key Popup Size
    // slider with the main keyboard keys.
    private val row2Popup = KeyPopupController(context)
    private var previewPopupEnabled: Boolean = true
    // Voice "Listening..." banner style — customized in Appearance > Voice Input Bar.
    private var voiceBarColor: Int = 0xFF1B4D45.toInt()
    private var voiceBarGradient: Boolean = false
    private var voiceBarTextScale: Float = 1.0f
    private val voicePillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val voiceStopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val voiceSquarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val voiceChipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val voiceLabelTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Typeface.DEFAULT_BOLD
        color = 0xFFFFFFFF.toInt()
    }
    private val voiceChipTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Typeface.DEFAULT_BOLD
        color = 0xFFFFFFFF.toInt()
    }
    private var isGamingMode: Boolean = false
    private var lastShowRow2: Boolean = true

    // Smooth mode transition animation for Row 1
    private var lastStripModeKey: String = "TOOLS"
    private var stripSwitchAnimator: ValueAnimator? = null
    private var stripAnimProgress: Float = 1f

    // Gradient wave animation state
    private var waveAnimator: ValueAnimator? = null
    private var waveProgress: Float = 0f
    private var waveOriginX: Float = 0f
    private var waveActive: Boolean = false

    // Touch tracking
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var lastDragX = 0f
    private var isDragging = false
    private var activeTouchRow = 0 // 1 = top row, 2 = emoji/number row

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        applyTheme(theme, customTypeface = null)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens, customTypeface: Typeface?) {
        theme = newTheme
        pillBgPaint.color = newTheme.functionalKeyBackgroundColor
        primaryPillBgPaint.color = (newTheme.accentColor and 0x00FFFFFF) or (0x4D shl 24)
        activeHighlightPaint.color = (newTheme.accentColor and 0x00FFFFFF) or (0x44 shl 24)
        outlinePaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x44 shl 24)
        underlinePaint.color = newTheme.accentColor
        subtleDividerPaint.color = (newTheme.functionalKeyTextColor and 0x00FFFFFF) or (0x24 shl 24)
        textPaint.color = newTheme.keyTextColor
        suggestionTextPaint.color = newTheme.keyTextColor
        numberTextPaint.color = newTheme.keyTextColor
        dotPaint.color = newTheme.functionalKeyTextColor

        val tf = customTypeface ?: Typeface.DEFAULT
        textPaint.typeface = Typeface.create(tf, Typeface.BOLD)
        suggestionTextPaint.typeface = tf
        numberTextPaint.typeface = Typeface.create(tf, Typeface.BOLD)
        row2Popup.applyTheme(newTheme, customTypeface)
        bgGradientShader = null
        lastGradientKey = ""
        waveBaseShader = null
        lastWaveShaderKey = ""
        invalidate()
    }

    /** Typing-level prefs: key preview popups (row 2) + voice banner styling. */
    fun updateTypingPrefs(
        previewEnabled: Boolean,
        previewScale: Float,
        voiceColor: Int,
        voiceGradient: Boolean,
        voiceTextScale: Float
    ) {
        previewPopupEnabled = previewEnabled
        row2Popup.setScale(previewScale)
        voiceBarColor = voiceColor
        voiceBarGradient = voiceGradient
        voiceBarTextScale = voiceTextScale.coerceIn(0.8f, 1.6f)
        invalidate()
    }

    fun releaseCaches() {
        bgGradientShader = null
        lastGradientKey = ""
        waveBaseShader = null
        lastWaveShaderKey = ""
        wavePaint.shader = null
        bgGradientPaint.shader = null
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
        newRecentEmojis: List<String> = pendingRecentEmojis,
        newSnippets: List<SnippetItem> = snippets,
        newVoiceLanguageLabel: String = voiceLanguageLabel
    ) {
        activeLanguage = newLanguage
        suggestions = if (passwordField) emptyList() else newSuggestions.take(5)
        activePanel = newPanelMode
        isNumberPadActive = numberPadActive
        isPasswordField = passwordField
        isIncognito = incognito
        isVoiceListening = voiceListening
        voiceLanguageLabel = newVoiceLanguageLabel
        isGamingMode = gamingModeActive
        toolbarPrefs = newToolbarPrefs
        advancedPrefs = newAdvancedPrefs
        snippets = newSnippets

        pendingRecentEmojis = newRecentEmojis
        val nowMs = SystemClock.uptimeMillis()
        if (displayedRecentEmojis.isEmpty() || nowMs >= freezeRecentOrderUntilMs) {
            displayedRecentEmojis = newRecentEmojis
        }

        val prevToolbarScale = toolbarScale
        val prevItemScale = itemScale
        val prevSuggestionScale = suggestionScale
        val prevRow2HeightPx = row2HeightPx

        toolbarScale = newToolbarPrefs.toolbarSizeScale.coerceIn(0.85f, 1.45f)
        itemScale = newToolbarPrefs.toolbarItemScale.coerceIn(0.80f, 1.45f)
        suggestionScale = newToolbarPrefs.suggestionSizeScale.coerceIn(0.80f, 1.55f)
        secondBarScale = newToolbarPrefs.secondBarHeightScale.coerceIn(0.70f, 1.50f)
        secondNumberTextScale = newToolbarPrefs.secondBarNumberTextScale.coerceIn(0.70f, 1.40f)
        secondNumberButtonScale = newToolbarPrefs.secondBarNumberButtonScale.coerceIn(0.70f, 1.40f)
        backgroundOpacity = newToolbarPrefs.toolbarBackgroundOpacity.coerceIn(0.25f, 1.0f)
        textPaint.color = newToolbarPrefs.topBarTextColor ?: theme.keyTextColor

        val scaleChanged = prevToolbarScale != toolbarScale ||
            prevItemScale != itemScale ||
            prevSuggestionScale != suggestionScale

        row1HeightPx = 48f * density * toolbarScale
        // Row 2 (emoji + number bar) height has its own dedicated scale, independent of Row 1.
        row2HeightPx = 44f * density * secondBarScale
        textPaint.textSize = 13f * density * itemScale.coerceIn(0.82f, 1.40f)
        suggestionTextPaint.textSize = 14.5f * density * suggestionScale
        emojiTextPaint.textSize = 21.8f * density * newToolbarPrefs.emojiSizeScale.coerceIn(0.85f, 1.60f) *
            (0.90f + 0.10f * toolbarScale)
        numberTextPaint.textSize = 14.5f * density * itemScale.coerceIn(0.85f, 1.38f) *
            secondNumberTextScale

        if (isPasswordField || suggestions.isNotEmpty()) {
            expandedTool = null
            inlineEditMode = false
        }

        checkAndAnimateModeChange()

        val showRow2 = shouldShowEmojiRow()
        if (showRow2 != lastShowRow2 || prevToolbarScale != toolbarScale || prevRow2HeightPx != row2HeightPx) {
            lastShowRow2 = showRow2
            requestLayout()
        }
        recomputeRects()
        invalidate()
    }

    private fun computeStripModeKey(): String {
        return when {
            isVoiceListening -> "VOICE"
            suggestions.isNotEmpty() -> "SUGGESTIONS"
            inlineEditMode -> "EDIT"
            expandedTool != null -> "EXPANDED_${expandedTool?.name}"
            else -> "TOOLS"
        }
    }

    private fun checkAndAnimateModeChange() {
        val nextKey = computeStripModeKey()
        if (nextKey == lastStripModeKey) return
        val prevKey = lastStripModeKey
        lastStripModeKey = nextKey
        if (width <= 0) {
            stripAnimProgress = 1f
            return
        }
        // Instant appearance for Suggestions on 1st letter; smooth fade/slide when switching tool strips
        if (nextKey == "SUGGESTIONS") {
            stripSwitchAnimator?.cancel()
            stripAnimProgress = 1f
        } else if (prevKey != nextKey) {
            triggerStripSwitchAnimation()
        }
    }

    private fun triggerStripSwitchAnimation() {
        stripSwitchAnimator?.cancel()
        stripAnimProgress = 0f
        stripSwitchAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 170L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                stripAnimProgress = (anim.animatedValue as Float).coerceIn(0f, 1f)
                invalidate()
            }
            start()
        }
    }

    private fun shouldShowEmojiRow(): Boolean {
        // Second bar hides while the number pad is open.
        return toolbarPrefs.showEmojiStrip &&
            !isPasswordField &&
            !isGamingMode &&
            !isNumberPadActive &&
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
        bgGradientShader = null
        lastGradientKey = ""
        recomputeRects()
    }

    override fun onDetachedFromWindow() {
        waveAnimator?.cancel()
        stripSwitchAnimator?.cancel()
        row2PageAnimator?.cancel()
        row2Popup.dismiss()
        recentReorderRunnable?.let { mainHandler.removeCallbacks(it) }
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawToolbarBackground(canvas)

        if (waveActive && width > 0) {
            drawGradientWave(canvas)
        }

        drawRow1(canvas)

        if (shouldShowEmojiRow()) {
            canvas.drawLine(8f * density, row1HeightPx, width - 8f * density, row1HeightPx, subtleDividerPaint)
            drawRow2PagedStrip(canvas)
        }
        canvas.drawLine(0f, height - 1f, width.toFloat(), height - 1f, subtleDividerPaint)
    }

    private fun drawToolbarBackground(canvas: Canvas) {
        val customStart = toolbarPrefs.toolbarGradientStartColor
        val customEnd = toolbarPrefs.toolbarGradientEndColor
        val hasCustomGradient = customStart != null || customEnd != null
        val useThemeGradient = theme.type == ThemeType.GRADIENT
        val useToolbarGradient = useThemeGradient || toolbarPrefs.toolbarGradientEnabled || hasCustomGradient
        if (!useToolbarGradient || width <= 0 || height <= 0) {
            canvas.drawColor(withOpacity(theme.backgroundColor, backgroundOpacity))
            return
        }
        val key = "${width}x${height}_${theme.themeId}_${theme.type}_${theme.backgroundColor}_${theme.backgroundSecondaryColor}_${theme.accentColor}_${customStart}_${customEnd}_${backgroundOpacity}_$useToolbarGradient"
        if (bgGradientShader == null || lastGradientKey != key) {
            lastGradientKey = key
            bgGradientShader = when {
                hasCustomGradient -> {
                    val start = customStart ?: theme.backgroundColor
                    val end = customEnd ?: theme.backgroundSecondaryColor
                    bgGradientColors3[0] = withOpacity(start, backgroundOpacity)
                    bgGradientColors3[1] = withOpacity(blendArgb(start, end, 0.50f), backgroundOpacity)
                    bgGradientColors3[2] = withOpacity(end, backgroundOpacity)
                    LinearGradient(
                        0f,
                        0f,
                        width.toFloat(),
                        height.toFloat(),
                        bgGradientColors3,
                        bgGradientStopsCustom,
                        Shader.TileMode.CLAMP
                    )
                }
                useThemeGradient -> {
                    bgGradientColors3[0] = withOpacity(theme.backgroundColor, backgroundOpacity)
                    bgGradientColors3[1] = withOpacity(
                        blendArgb(theme.backgroundColor, theme.backgroundSecondaryColor, 0.55f),
                        backgroundOpacity
                    )
                    bgGradientColors3[2] = withOpacity(theme.backgroundSecondaryColor, backgroundOpacity)
                    LinearGradient(
                        0f,
                        0f,
                        width.toFloat(),
                        height.toFloat(),
                        bgGradientColors3,
                        bgGradientStopsTheme,
                        Shader.TileMode.CLAMP
                    )
                }
                else -> {
                    bgGradientColors3[0] = withOpacity(
                        blendArgb(theme.backgroundColor, theme.accentColor, 0.14f),
                        backgroundOpacity
                    )
                    bgGradientColors3[1] = withOpacity(
                        blendArgb(theme.backgroundColor, theme.functionalKeyBackgroundColor, 0.45f),
                        backgroundOpacity
                    )
                    bgGradientColors3[2] = withOpacity(
                        blendArgb(theme.backgroundColor, theme.accentColor, 0.24f),
                        backgroundOpacity
                    )
                    LinearGradient(
                        0f,
                        0f,
                        width.toFloat(),
                        height.toFloat(),
                        bgGradientColors3,
                        bgGradientStopsFlat,
                        Shader.TileMode.CLAMP
                    )
                }
            }
        }
        bgGradientPaint.shader = bgGradientShader
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgGradientPaint)
    }

    private fun withOpacity(color: Int, opacity: Float): Int {
        val baseAlpha = (color ushr 24) and 0xFF
        val scaled = (baseAlpha * opacity.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (scaled shl 24)
    }

    private fun blendArgb(c1: Int, c2: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        val a = (((c1 ushr 24) and 0xFF) * inv + ((c2 ushr 24) and 0xFF) * t).toInt().coerceIn(0, 255)
        val r = (((c1 ushr 16) and 0xFF) * inv + ((c2 ushr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
        val g = (((c1 ushr 8) and 0xFF) * inv + ((c2 ushr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
        val b = ((c1 and 0xFF) * inv + (c2 and 0xFF) * t).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun colorLuminance(color: Int): Float {
        val r = ((color ushr 16) and 0xFF) / 255f
        val g = ((color ushr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun colorLuminanceDistance(c1: Int, c2: Int): Float {
        return abs(colorLuminance(c1) - colorLuminance(c2))
    }

    private fun drawGradientWave(canvas: Canvas) {
        val p = waveProgress.coerceIn(0f, 1f)
        val halfSpan = (width.toFloat() * 0.92f) * (0.12f + 0.88f * p)
        val leftX = waveOriginX - halfSpan
        val span = (halfSpan * 2f).coerceAtLeast(1f)
        val alpha = ((1f - p) * 200).toInt().coerceIn(0, 210)
        val waveKey = "${theme.accentColor}_${theme.backgroundSecondaryColor}_${theme.keyTextColor}_${theme.type}"
        var baseShader = waveBaseShader
        if (baseShader == null || lastWaveShaderKey != waveKey) {
            lastWaveShaderKey = waveKey
            val cCenterOpaque = (theme.accentColor and 0x00FFFFFF) or (0xFF shl 24)
            val secondaryTint = if (theme.type == ThemeType.GRADIENT) {
                blendArgb(theme.accentColor, theme.backgroundSecondaryColor, 0.40f)
            } else {
                blendArgb(theme.accentColor, theme.keyTextColor, 0.25f)
            }
            val cEdgeOpaque = (secondaryTint and 0x00FFFFFF) or (0x99 shl 24)
            baseShader = LinearGradient(
                0f,
                0f,
                1f,
                0f,
                intArrayOf(Color.TRANSPARENT, cEdgeOpaque, cCenterOpaque, cEdgeOpaque, Color.TRANSPARENT),
                floatArrayOf(0f, 0.24f, 0.50f, 0.76f, 1f),
                Shader.TileMode.CLAMP
            )
            waveBaseShader = baseShader
            wavePaint.shader = baseShader
        }
        waveShaderMatrix.reset()
        waveShaderMatrix.setScale(span, 1f)
        waveShaderMatrix.postTranslate(leftX, 0f)
        baseShader.setLocalMatrix(waveShaderMatrix)
        wavePaint.alpha = alpha
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), row1HeightPx)
        canvas.drawRect(0f, 0f, width.toFloat(), row1HeightPx, wavePaint)
        canvas.restore()
    }

    private fun darkenColor(color: Int): Int {
        val r = (((color ushr 16) and 0xFF) * 0.45f).toInt()
        val g = (((color ushr 8) and 0xFF) * 0.45f).toInt()
        val b = ((color and 0xFF) * 0.45f).toInt()
        return (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    private fun lightenColor(color: Int): Int {
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        val nr = r + ((255 - r) * 0.55f).toInt()
        val ng = g + ((255 - g) * 0.55f).toInt()
        val nb = b + ((255 - b) * 0.55f).toInt()
        return (color and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun drawRow1(canvas: Canvas) {
        val tBaseline = -(textPaint.ascent() + textPaint.descent()) / 2f

        if (isVoiceListening && !voiceBannerRect.isEmpty) {
            val gap = 6f * density
            voicePillRect.set(
                voiceBannerRect.left,
                voiceBannerRect.top,
                (voiceStopRect.left - gap).coerceAtLeast(voiceBannerRect.left + 1f),
                voiceBannerRect.bottom
            )
            val pillRadius = voicePillRect.height() / 2f
            if (voiceBarGradient) {
                voicePillPaint.shader = LinearGradient(
                    voicePillRect.left,
                    voicePillRect.top,
                    voicePillRect.right,
                    voicePillRect.bottom,
                    voiceBarColor,
                    darkenColor(voiceBarColor),
                    Shader.TileMode.CLAMP
                )
            } else {
                voicePillPaint.shader = null
                voicePillPaint.color = voiceBarColor
            }
            canvas.drawRoundRect(voicePillRect, pillRadius, pillRadius, voicePillPaint)

            // Pill content: 🎤 + "Listening..." + language chip, centered.
            val textScale = voiceBarTextScale
            voiceLabelTextPaint.textSize = 13.5f * density * textScale
            voiceChipTextPaint.textSize = 10.5f * density * textScale
            val micGlyph = "🎤"
            val listeningText = "Listening..."
            val micW = voiceLabelTextPaint.measureText(micGlyph)
            val textW = voiceLabelTextPaint.measureText(listeningText)
            val chipLabel = if (voiceLanguageLabel.isBlank()) "" else voiceLanguageLabel.uppercase()
            val chipPad = 10f * density
            val chipTextW = if (chipLabel.isNotEmpty()) voiceChipTextPaint.measureText(chipLabel) else 0f
            val chipW = if (chipLabel.isNotEmpty()) chipTextW + chipPad * 2f else 0f
            val itemGap = 7f * density
            val totalW = micW + itemGap + textW + (if (chipW > 0f) itemGap + chipW else 0f)
            var cx = voicePillRect.centerX() - totalW / 2f
            val midY = voicePillRect.centerY()
            val tBase = -(voiceLabelTextPaint.ascent() + voiceLabelTextPaint.descent()) / 2f
            canvas.drawText(micGlyph, cx, midY + tBase, voiceLabelTextPaint)
            cx += micW + itemGap
            canvas.drawText(listeningText, cx, midY + tBase, voiceLabelTextPaint)
            cx += textW
            if (chipW > 0f) {
                cx += itemGap
                val chipH = (20f * density * textScale).coerceAtMost(voicePillRect.height() - 4f * density)
                val chipRect = RectF(cx, midY - chipH / 2f, cx + chipW, midY + chipH / 2f)
                voiceChipPaint.color = lightenColor(voiceBarColor)
                canvas.drawRoundRect(chipRect, chipH / 2f, chipH / 2f, voiceChipPaint)
                val chipBase = -(voiceChipTextPaint.ascent() + voiceChipTextPaint.descent()) / 2f
                canvas.drawText(chipLabel, chipRect.left + chipPad, midY + chipBase, voiceChipTextPaint)
            }

            // Stop button: red circle with a white square glyph.
            if (!voiceStopRect.isEmpty) {
                voiceStopPaint.color = 0xFFEF4444.toInt()
                canvas.drawOval(voiceStopRect, voiceStopPaint)
                val sq = voiceStopRect.width() * 0.30f
                val sqRect = RectF(
                    voiceStopRect.centerX() - sq / 2f,
                    voiceStopRect.centerY() - sq / 2f,
                    voiceStopRect.centerX() + sq / 2f,
                    voiceStopRect.centerY() + sq / 2f
                )
                voiceSquarePaint.color = 0xFFFFFFFF.toInt()
                canvas.drawRoundRect(sqRect, sq * 0.22f, sq * 0.22f, voiceSquarePaint)
            }
            return
        }

        // Left button: ← when expanded feature strip or inline Edit, else 4-dot Feature Hub
        val leftBack = expandedTool != null || inlineEditMode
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

        val animAlpha = (stripAnimProgress * 255f).roundToInt().coerceIn(40, 255)
        val animSlideX = (1f - stripAnimProgress) * 10f * density

        canvas.save()
        canvas.clipRect(clipLeft, 0f, clipRight, row1HeightPx)
        canvas.translate(-row1ScrollOffset + animSlideX, 0f)

        if (suggestionItems.isNotEmpty()) {
            val sBaseline = -(suggestionTextPaint.ascent() + suggestionTextPaint.descent()) / 2f
            val customSugColor = toolbarPrefs.suggestionTextColor
            val effectiveBgSample = blendArgb(
                toolbarPrefs.toolbarGradientStartColor ?: theme.backgroundColor,
                toolbarPrefs.toolbarGradientEndColor ?: theme.backgroundSecondaryColor,
                0.5f
            )
            val bgLuminance = colorLuminance(effectiveBgSample)
            val contrastFallbackText = if (bgLuminance > 0.45f) 0xFF141824.toInt() else 0xFFF7F8FC.toInt()
            val regularSuggestionColor = customSugColor ?: if (colorLuminanceDistance(theme.keyTextColor, effectiveBgSample) >= 0.25f) {
                theme.keyTextColor
            } else {
                contrastFallbackText
            }
            val primarySuggestionColor = customSugColor ?: if (colorLuminanceDistance(theme.accentColor, effectiveBgSample) >= 0.20f) {
                theme.accentColor
            } else {
                if (bgLuminance > 0.45f) 0xFF0B57D0.toInt() else 0xFFFFB74D.toInt()
            }

            val shortcutHighlight = toolbarPrefs.shortcutHighlightColor
            val shortcutTextColor = if (colorLuminanceDistance(shortcutHighlight, effectiveBgSample) >= 0.18f) {
                shortcutHighlight
            } else {
                contrastFallbackText
            }
            shortcutPillPaint.color = (shortcutHighlight and 0x00FFFFFF) or (0x3D shl 24)
            shortcutStrokePaint.color = (shortcutHighlight and 0x00FFFFFF) or (0xDC shl 24)

            for (i in suggestionItems.indices) {
                val (rect, chip) = suggestionItems[i]
                val isHighlight = chip.isPrimary || chip.isSpellingCorrection || chip.isTransliteration
                if (chip.isShortcutExpansion) {
                    canvas.drawRoundRect(
                        rect.left + 2f * density,
                        rect.top + 2f * density,
                        rect.right - 2f * density,
                        rect.bottom - 2f * density,
                        12f * density,
                        12f * density,
                        shortcutPillPaint
                    )
                    canvas.drawRoundRect(
                        rect.left + 2f * density,
                        rect.top + 2f * density,
                        rect.right - 2f * density,
                        rect.bottom - 2f * density,
                        12f * density,
                        12f * density,
                        shortcutStrokePaint
                    )
                    suggestionTextPaint.typeface = Typeface.DEFAULT_BOLD
                    suggestionTextPaint.color = shortcutTextColor
                } else if (isHighlight) {
                    canvas.drawRoundRect(
                        rect.left + 2f * density,
                        rect.top + 2f * density,
                        rect.right - 2f * density,
                        rect.bottom - 2f * density,
                        12f * density,
                        12f * density,
                        primaryPillBgPaint
                    )
                    suggestionTextPaint.typeface = Typeface.DEFAULT_BOLD
                    suggestionTextPaint.color = primarySuggestionColor
                } else {
                    suggestionTextPaint.typeface = Typeface.DEFAULT
                    suggestionTextPaint.color = regularSuggestionColor
                }
                suggestionTextPaint.alpha = animAlpha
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
            suggestionTextPaint.alpha = 255
            suggestionTextPaint.color = theme.keyTextColor
        } else {
            val prevTextAlpha = textPaint.alpha
            textPaint.alpha = animAlpha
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
                } else if (item.outlinedPill) {
                    canvas.drawRoundRect(item.rect, 12f * density, 12f * density, pillBgPaint)
                    canvas.drawRoundRect(item.rect, 12f * density, 12f * density, outlinePaint)
                }
                if (item.tool == ToolbarTool.SETTINGS && !item.underlineActive) {
                    drawGearIcon(canvas, item.rect.centerX(), item.rect.centerY(), theme.keyTextColor)
                } else {
                    canvas.drawText(item.label, item.rect.centerX(), item.rect.centerY() + tBaseline, textPaint)
                }
            }
            textPaint.alpha = prevTextAlpha
        }
        canvas.restore()
    }

    private fun drawRow2PagedStrip(canvas: Canvas) {
        val eBaseline = -(emojiTextPaint.ascent() + emojiTextPaint.descent()) / 2f
        val nBaseline = -(numberTextPaint.ascent() + numberTextPaint.descent()) / 2f
        val tBaseline = -(textPaint.ascent() + textPaint.descent()) / 2f

        val clipLeft = 4f * density
        val clipRight = if (!row2PageToggleRect.isEmpty) {
            row2PageToggleRect.left - 4f * density
        } else {
            width.toFloat()
        }
        val pageShiftPx = row2PageFraction * row2ContentWidth

        canvas.save()
        canvas.clipRect(clipLeft, row1HeightPx, clipRight, height.toFloat())
        canvas.translate(-pageShiftPx, 0f)

        // Page 1: Recent & quick emojis
        if (row2PageFraction < 0.99f) {
            for (i in row2EmojiItems.indices) {
                val (rect, emoji) = row2EmojiItems[i]
                canvas.drawText(emoji, rect.centerX(), rect.centerY() + eBaseline, emojiTextPaint)
            }
        }

        // Page 2: Number row (1..0) translated right by +row2ContentWidth
        if (row2PageFraction > 0.01f) {
            for (i in row2NumberItems.indices) {
                val (rect, digit) = row2NumberItems[i]
                val shiftedLeft = rect.left + row2ContentWidth
                val shiftedRight = rect.right + row2ContentWidth
                vectorRect.set(shiftedLeft, rect.top, shiftedRight, rect.bottom)
                canvas.drawRoundRect(vectorRect, 10f * density, 10f * density, pillBgPaint)
                canvas.drawText(digit, vectorRect.centerX(), rect.centerY() + nBaseline, numberTextPaint)
            }
        }
        canvas.restore()

        // Page toggle pill ("123" when on emojis -> switches to numbers; "😊" when on numbers -> switches to emojis)
        if (!row2PageToggleRect.isEmpty) {
            canvas.drawRoundRect(
                row2PageToggleRect,
                10f * density,
                10f * density,
                if (row2Page == 1) primaryPillBgPaint else pillBgPaint
            )
            val toggleLabel = if (row2Page == 1) "😊" else "123"
            canvas.drawText(toggleLabel, row2PageToggleRect.centerX(), row2PageToggleRect.centerY() + tBaseline, textPaint)

            // Tiny 2-dot page indicator below toggle icon/edge
            val cyDot = row2PageToggleRect.bottom - 3f * density
            dotPaint.color = if (row2Page == 0) theme.accentColor else subtleDividerPaint.color
            canvas.drawCircle(row2PageToggleRect.centerX() - 3.5f * density, cyDot, 1.6f * density, dotPaint)
            dotPaint.color = if (row2Page == 1) theme.accentColor else subtleDividerPaint.color
            canvas.drawCircle(row2PageToggleRect.centerX() + 3.5f * density, cyDot, 1.6f * density, dotPaint)
        }
    }

    private fun drawFourDotHubIcon(canvas: Canvas, cx: Float, cy: Float, active: Boolean) {
        dotPaint.color = if (active) theme.accentColor else theme.functionalKeyTextColor
        val s = itemScale.coerceIn(0.82f, 1.32f)
        val box = 4.5f * density * s
        val gap = 2.8f * density * s
        val r = 1.6f * density * s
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
        val s = 6.5f * density * itemScale.coerceIn(0.82f, 1.32f)
        canvas.drawLine(cx - s, cy, cx + s, cy, vectorStrokePaint)
        vectorPath.reset()
        vectorPath.moveTo(cx - s * 0.25f, cy - s * 0.68f)
        vectorPath.lineTo(cx - s, cy)
        vectorPath.lineTo(cx - s * 0.25f, cy + s * 0.68f)
        canvas.drawPath(vectorPath, vectorStrokePaint)
    }

    private fun drawCloseIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        vectorStrokePaint.color = color
        val s = 5.2f * density * itemScale.coerceIn(0.82f, 1.32f)
        canvas.drawLine(cx - s, cy - s, cx + s, cy + s, vectorStrokePaint)
        canvas.drawLine(cx + s, cy - s, cx - s, cy + s, vectorStrokePaint)
    }

    private fun drawMicIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        vectorStrokePaint.color = color
        val sc = itemScale.coerceIn(0.82f, 1.32f)
        val w = 3.4f * density * sc
        val h = 5.4f * density * sc
        vectorRect.set(cx - w, cy - h - 1.5f * density * sc, cx + w, cy + h * 0.35f)
        canvas.drawRoundRect(vectorRect, w, w, vectorStrokePaint)

        val arcW = 6.2f * density * sc
        vectorRect.set(cx - arcW, cy - 3.5f * density * sc, cx + arcW, cy + 4.8f * density * sc)
        canvas.drawArc(vectorRect, 0f, 180f, false, vectorStrokePaint)
        canvas.drawLine(cx, cy + 4.8f * density * sc, cx, cy + 7.5f * density * sc, vectorStrokePaint)
        canvas.drawLine(cx - 3.5f * density * sc, cy + 7.5f * density * sc, cx + 3.5f * density * sc, cy + 7.5f * density * sc, vectorStrokePaint)
    }

    private fun drawGearIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        vectorStrokePaint.color = color
        val sc = itemScale.coerceIn(0.82f, 1.32f)
        val outerR = 6.2f * density * sc
        val toothOuterR = 8.4f * density * sc
        val innerR = 2.6f * density * sc
        canvas.drawCircle(cx, cy, outerR, vectorStrokePaint)
        canvas.drawCircle(cx, cy, innerR, vectorStrokePaint)
        for (k in 0 until 8) {
            val angle = Math.toRadians(k * 45.0)
            val cos = kotlin.math.cos(angle).toFloat()
            val sin = kotlin.math.sin(angle).toFloat()
            canvas.drawLine(
                cx + outerR * cos,
                cy + outerR * sin,
                cx + toothOuterR * cos,
                cy + toothOuterR * sin,
                vectorStrokePaint
            )
        }
    }

    private fun triggerGradientWave(originXInView: Float) {
        waveOriginX = originXInView.coerceIn(0f, width.toFloat().coerceAtLeast(1f))
        waveActive = true
        waveProgress = 0f
        waveAnimator?.cancel()
        waveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 400L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                waveProgress = (anim.animatedValue as Float).coerceIn(0f, 1f)
                if (waveProgress >= 0.99f) {
                    waveActive = false
                }
                invalidate()
            }
            start()
        }
    }

    private fun snapRow2ToPage(targetPage: Int) {
        row2Page = targetPage.coerceIn(0, 1)
        val start = row2PageFraction
        val end = row2Page.toFloat()
        row2PageAnimator?.cancel()
        if (abs(end - start) < 0.01f) {
            row2PageFraction = end
            invalidate()
            return
        }
        row2PageAnimator = ValueAnimator.ofFloat(start, end).apply {
            duration = 190L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                row2PageFraction = (anim.animatedValue as Float).coerceIn(0f, 1f)
                invalidate()
            }
            start()
        }
    }

    private fun scheduleRecentEmojiSequenceRefresh() {
        freezeRecentOrderUntilMs = SystemClock.uptimeMillis() + RECENT_EMOJI_REORDER_DELAY_MS
        recentReorderRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            freezeRecentOrderUntilMs = 0L
            if (pendingRecentEmojis.isNotEmpty() && displayedRecentEmojis != pendingRecentEmojis) {
                displayedRecentEmojis = pendingRecentEmojis
                recomputeRects()
                invalidate()
            }
        }
        recentReorderRunnable = r
        mainHandler.postDelayed(r, RECENT_EMOJI_REORDER_DELAY_MS)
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
                if (activeTouchRow == 2) {
                    row2PageAnimator?.cancel()
                    if (previewPopupEnabled && shouldShowEmojiRow()) {
                        showRow2Preview(x, y)
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dxTotal = x - touchDownX
                if (!isDragging && abs(dxTotal) > touchSlop) {
                    isDragging = true
                    row2Popup.dismiss()
                }
                if (isDragging) {
                    val delta = lastDragX - x
                    if (activeTouchRow == 1 && row1MaxScroll > 0f) {
                        row1ScrollOffset = (row1ScrollOffset + delta).coerceIn(0f, row1MaxScroll)
                        invalidate()
                    } else if (activeTouchRow == 2 && shouldShowEmojiRow()) {
                        val contentW = row2ContentWidth.coerceAtLeast(1f)
                        row2PageFraction = (row2Page.toFloat() - dxTotal / contentW).coerceIn(0f, 1f)
                        invalidate()
                    }
                }
                lastDragX = x
                return true
            }

            MotionEvent.ACTION_UP -> {
                row2Popup.dismiss()
                if (isDragging) {
                    isDragging = false
                    if (activeTouchRow == 2 && shouldShowEmojiRow()) {
                        val dxTotal = x - touchDownX
                        val threshold = (row2ContentWidth * 0.16f).coerceAtLeast(28f * density)
                        val nextPage = when {
                            dxTotal < -threshold -> 1
                            dxTotal > threshold -> 0
                            else -> if (row2PageFraction >= 0.5f) 1 else 0
                        }
                        snapRow2ToPage(nextPage)
                    }
                    return true
                }
                handleTap(x, y)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                row2Popup.dismiss()
                if (isDragging && activeTouchRow == 2) {
                    snapRow2ToPage(row2Page)
                }
                isDragging = false
                return true
            }
        }
        return false
    }

    private fun showRow2Preview(x: Float, y: Float) {
        if (row2Page == 0) {
            for ((rect, emoji) in row2EmojiItems) {
                if (x >= rect.left && x <= rect.right && y >= rect.top && y <= rect.bottom) {
                    row2Popup.showSimplePreview(this, rect, emoji)
                    return
                }
            }
        } else {
            for ((rect, digit) in row2NumberItems) {
                if (x >= rect.left && x <= rect.right && y >= rect.top && y <= rect.bottom) {
                    row2Popup.showSimplePreview(this, rect, digit)
                    return
                }
            }
        }
    }

    private fun handleTap(x: Float, y: Float) {
        if (y <= row1HeightPx) {
            if (isVoiceListening && voiceBannerRect.contains(x, y)) {
                onVoiceClick()
                return
            }
            if (!hubRect.isEmpty && x <= hubRect.right + 4f * density) {
                triggerGradientWave(hubRect.centerX())
                if (inlineEditMode || expandedTool != null) {
                    inlineEditMode = false
                    expandedTool = null
                    row1ScrollOffset = savedMainToolsScrollOffset.coerceIn(0f, row1MaxScroll)
                    checkAndAnimateModeChange()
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
            if (!row2PageToggleRect.isEmpty && x >= row2PageToggleRect.left - 4f * density) {
                snapRow2ToPage(if (row2Page == 0) 1 else 0)
                return
            }
            if (row2Page == 0) {
                for ((rect, emoji) in row2EmojiItems) {
                    if (x >= rect.left && x <= rect.right) {
                        scheduleRecentEmojiSequenceRefresh()
                        onQuickEmojiClick(emoji)
                        return
                    }
                }
            } else {
                for ((rect, digit) in row2NumberItems) {
                    if (x >= rect.left && x <= rect.right) {
                        onQuickNumberClick(digit)
                        return
                    }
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
                if (expandedTool == null) {
                    savedMainToolsScrollOffset = row1ScrollOffset
                }
                expandedTool = if (expandedTool == tool) null else tool
                row1ScrollOffset = if (expandedTool == null) savedMainToolsScrollOffset else 0f
                checkAndAnimateModeChange()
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
        row2PageToggleRect.setEmpty()
        voiceBannerRect.setEmpty()
        voiceStopRect.setEmpty()
        row1ScrollItems.clear()
        suggestionItems.clear()
        row2EmojiItems.clear()
        row2NumberItems.clear()
        if (width <= 0 || height <= 0) return

        val padX = 6f * density
        val top1 = 4f * density
        val bot1 = row1HeightPx - 4f * density

        if (isVoiceListening) {
            voiceBannerRect.set(padX, top1, width - padX, bot1)
            val stopSize = (bot1 - top1).coerceAtLeast(1f)
            voiceStopRect.set(width - padX - stopSize, top1, width - padX, bot1)
            row1MaxScroll = 0f
        } else {
            voiceStopRect.setEmpty()
            val sideBtnSize = (40f * density * itemScale).coerceIn(32f * density, 56f * density)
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
                val minChipW = 78f * density * suggestionScale.coerceAtMost(1.30f)
                val naturalW = visibleWidth / suggestions.size.coerceAtLeast(1)
                val chipW = maxOf(minChipW, naturalW)
                var curX = areaStart
                for (chip in suggestions) {
                    suggestionItems.add(RectF(curX, top1, curX + chipW, bot1) to chip)
                    curX += chipW + 2f * density
                }
                row1MaxScroll = (curX - areaEnd).coerceAtLeast(0f)
                row1ScrollOffset = row1ScrollOffset.coerceIn(0f, row1MaxScroll)
            } else if (inlineEditMode) {
                var curX = areaStart
                val editSpecs = buildInlineEditItems()
                for ((label, active, action) in editSpecs) {
                    val textW = textPaint.measureText(label)
                    val itemW = (textW + 22f * density * itemScale).coerceAtLeast(54f * density * itemScale)
                    row1ScrollItems.add(
                        StripItem(
                            rect = RectF(curX, top1 + 1f * density, curX + itemW, bot1 - 1f * density),
                            label = label,
                            active = active,
                            underlineActive = true,
                            outlinedPill = !active,
                            onClick = { action() }
                        )
                    )
                    curX += itemW + 6f * density
                }
                row1MaxScroll = (curX - areaEnd).coerceAtLeast(0f)
                row1ScrollOffset = row1ScrollOffset.coerceIn(0f, row1MaxScroll)
            } else if (expandedTool != null) {
                var curX = areaStart
                val itemSpecs = buildExpandedStripItems(expandedTool!!)
                for ((label, active, action) in itemSpecs) {
                    val textW = textPaint.measureText(label)
                    val itemW = (textW + 24f * density * itemScale).coerceAtLeast(54f * density * itemScale)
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
                    val itemW = (textW + 20f * density * itemScale).coerceAtLeast(46f * density * itemScale)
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
                            tool = tool,
                            onClick = { handleToolClick(tool) }
                        )
                    )
                    curX += itemW + 4f * density
                }
                val editLabel = "+ Edit"
                val editTextW = textPaint.measureText(editLabel)
                val editW = (editTextW + 22f * density * itemScale).coerceAtLeast(56f * density * itemScale)
                row1ScrollItems.add(
                    StripItem(
                        rect = RectF(curX, top1 + 1f * density, curX + editW, bot1 - 1f * density),
                        label = editLabel,
                        active = false,
                        outlinedPill = true,
                        onClick = {
                            savedMainToolsScrollOffset = row1ScrollOffset
                            inlineEditMode = true
                            expandedTool = null
                            row1ScrollOffset = 0f
                            checkAndAnimateModeChange()
                            recomputeRects()
                            invalidate()
                        }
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
            val toggleW = (46f * density * itemScale).coerceIn(38f * density, 58f * density)
            row2PageToggleRect.set(
                width - padX - toggleW,
                top2 + 2f * density,
                width - padX,
                bot2 - 2f * density
            )

            val contentStart = padX
            val contentEnd = (row2PageToggleRect.left - 4f * density).coerceAtLeast(contentStart + 40f * density)
            row2ContentWidth = (contentEnd - contentStart).coerceAtLeast(1f)

            // Page 1: Up to 7 evenly fitted recent emojis so page swipes cleanly
            val defaults = listOf(
                "😂", "❤️", "🙏", "🥰", "🤣", "👍", "😭", "😁", "🔥", "😍"
            )
            val slotCount = ((row2ContentWidth / (38f * density)).toInt()).coerceIn(5, 8)
            val combinedEmojis = (displayedRecentEmojis + defaults).distinct().take(slotCount)
            val emCellW = row2ContentWidth / combinedEmojis.size.coerceAtLeast(1)
            for (idx in combinedEmojis.indices) {
                val left = contentStart + idx * emCellW
                row2EmojiItems.add(RectF(left, top2, left + emCellW, bot2) to combinedEmojis[idx])
            }

            // Page 2: Number row 1..0 fitted evenly across the same content width.
            // Button size scales with secondBarNumberButtonScale but is clamped so it can
            // never grow beyond the second bar height.
            val digits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            val digitCount = digits.size
            val baseGap = 2.5f * density
            val baseCellW = ((row2ContentWidth - baseGap * (digitCount - 1)) / digitCount).coerceAtLeast(10f)
            var numCellW = baseCellW * secondNumberButtonScale.coerceIn(0.70f, 1.40f)
            var gap = baseGap
            if (numCellW * digitCount + gap * (digitCount - 1) > row2ContentWidth) {
                if (numCellW * digitCount > row2ContentWidth) {
                    numCellW = row2ContentWidth / digitCount
                    gap = 0f
                } else {
                    gap = ((row2ContentWidth - numCellW * digitCount) / (digitCount - 1)).coerceAtLeast(0f)
                }
            }
            val totalNumbersW = numCellW * digitCount + gap * (digitCount - 1)
            val numbersStartX = contentStart + ((row2ContentWidth - totalNumbersW) / 2f).coerceAtLeast(0f)
            val cellH = bot2 - top2
            val numBtnH = ((cellH - 6f * density) * secondNumberButtonScale.coerceIn(0.70f, 1.40f))
                .coerceAtMost(cellH)
            val numBtnTop = top2 + ((cellH - numBtnH) / 2f).coerceAtLeast(0f)
            for (idx in digits.indices) {
                val left = numbersStartX + idx * (numCellW + gap)
                row2NumberItems.add(RectF(left, numBtnTop, left + numCellW, numBtnTop + numBtnH) to digits[idx])
            }
        }
    }

    private fun buildInlineEditItems(): List<Triple<String, Boolean, () -> Unit>> {
        val currentTools = toolbarPrefs.topBarTools
        return buildList {
            add(
                Triple("✓ Done", true) {
                    inlineEditMode = false
                    row1ScrollOffset = savedMainToolsScrollOffset.coerceIn(0f, row1MaxScroll)
                    checkAndAnimateModeChange()
                    recomputeRects()
                    invalidate()
                }
            )
            add(
                Triple("Full Editor ↗", false) {
                    inlineEditMode = false
                    row1ScrollOffset = 0f
                    checkAndAnimateModeChange()
                    onOpenToolbarCustomizeClick()
                }
            )
            add(
                Triple("↺ Reset", false) {
                    onResetToolbarTools()
                }
            )
            ToolbarTool.entries.forEach { tool ->
                val enabled = tool in currentTools
                add(
                    Triple("${tool.iconLabel} ${tool.shortTitle}", enabled) {
                        onToggleToolbarTool(tool)
                    }
                )
            }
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

    companion object {
        const val RECENT_EMOJI_REORDER_DELAY_MS = 4000L
    }
}
