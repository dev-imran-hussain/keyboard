package com.mykeyboard.ime.view

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import com.mykeyboard.core.model.AdvancedModePreferences
import com.mykeyboard.core.model.KeyboardMode
import com.mykeyboard.core.model.KeyboardState
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.TypingPreferences
import com.mykeyboard.ime.layout.KeyboardLayoutManager
import com.mykeyboard.ime.layout.PositionedKey
import com.mykeyboard.ime.popup.KeyPopupController
import com.mykeyboard.ime.render.KeyRenderer
import com.mykeyboard.ime.touch.TouchCallbacks
import com.mykeyboard.ime.touch.TouchHandler
import kotlin.math.roundToInt

/**
 * Primary high-speed Canvas-rendered keyboard surface.
 * Supports Docked, One-Handed Left/Right, Floating, Split, Cursor Gestures, and Gaming Mode.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(
    context: Context,
    private val layoutManager: KeyboardLayoutManager,
    callbacks: TouchCallbacks
) : View(context) {

    private val density = resources.displayMetrics.density
    private val renderer = KeyRenderer(KeyboardThemeTokens.DefaultDark, density)
    private val popupController = KeyPopupController(context, KeyboardThemeTokens.DefaultDark)
    private val touchHandler = TouchHandler(
        callbacks = callbacks,
        cursorActivationSlopPx = 10f * density
    )

    private var state: KeyboardState = KeyboardState()
    private var typingPrefs: TypingPreferences = TypingPreferences()
    private var advancedPrefs: AdvancedModePreferences = AdvancedModePreferences()
    private var themeTokens: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark
    private var rgbAllowed: Boolean = true
    private var positionedRows: List<List<PositionedKey>> = emptyList()
    private var cachedLetterKeyCenters: Map<Char, Pair<Float, Float>> = emptyMap()
    private var cachedAvgKeyWidthPx: Float = 42f * density
    private var pressedKeyIds: Set<String> = emptySet()

    private var lastLayoutWidth = 0
    private var lastLayoutHeight = 0
    private var lastLayoutMode: KeyboardMode? = null
    private var lastEditorAction = state.editorAction
    private var lastShowNumberRow = typingPrefs.showNumberRow
    private var lastLanguage: LanguageId? = null
    private var lastFormFactor: LayoutFormFactor? = null
    private var lastSplitGapDp: Float = -1f
    private var lastKeyGapScale: Float = -1f

    private var rgbAnimator: ValueAnimator? = null
    private var lastRgbFrameMs: Long = 0L
    private val glideTrailPoints = ArrayList<Pair<Float, Float>>(96)
    private val glideTrailPath = Path()
    private val glideTrailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 5.5f * density
    }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
    }

    fun applyTheme(
        tokens: KeyboardThemeTokens,
        backgroundBitmap: Bitmap?,
        typeface: Typeface?,
        rgbAnimationsEnabled: Boolean
    ) {
        themeTokens = tokens
        rgbAllowed = rgbAnimationsEnabled
        glideTrailPaint.color = (tokens.accentColor and 0x00FFFFFF) or (0xCC shl 24)
        renderer.applyTheme(tokens, backgroundBitmap, typeface)
        popupController.applyTheme(tokens, typeface)
        updateRgbAnimationState()
        invalidate()
    }

    fun updateState(newState: KeyboardState) {
        val rowCountModeChanged =
            typingPrefs.showNumberRow && (newState.keyboardMode == KeyboardMode.ALPHA) != (state.keyboardMode == KeyboardMode.ALPHA)
        val layoutChanged = newState.keyboardMode != lastLayoutMode ||
            newState.editorAction != lastEditorAction ||
            newState.activeLanguage != lastLanguage ||
            newState.formFactor != lastFormFactor
        val visibilityChanged = newState.isInputViewVisible != state.isInputViewVisible ||
            newState.isGamingMode != state.isGamingMode
        state = newState
        touchHandler.updateSwipeTyping(
            typingPrefs.swipeTypingEnabled &&
                state.keyboardMode == KeyboardMode.ALPHA &&
                !state.isPasswordField
        )
        if (rowCountModeChanged) {
            requestLayout()
        }
        if (layoutChanged && width > 0 && height > 0) {
            recomputeLayout(width, height)
        }
        if (visibilityChanged) {
            updateRgbAnimationState()
        }
        invalidate()
    }

    fun updatePreferences(prefs: TypingPreferences, advanced: AdvancedModePreferences = advancedPrefs) {
        val layoutSizingChanged = prefs.keyboardHeightScale != typingPrefs.keyboardHeightScale ||
            prefs.keyGapScale != typingPrefs.keyGapScale ||
            prefs.showNumberRow != typingPrefs.showNumberRow ||
            advanced.formFactor != advancedPrefs.formFactor ||
            advanced.oneHandedWidthFraction != advancedPrefs.oneHandedWidthFraction ||
            advanced.splitGapDp != advancedPrefs.splitGapDp
        val keySizeChanged = prefs.keySizeScale != typingPrefs.keySizeScale
        val gamingAnimChanged = advanced.gamingModeEnabled != advancedPrefs.gamingModeEnabled ||
            advanced.gamingDisableAnimations != advancedPrefs.gamingDisableAnimations

        typingPrefs = prefs
        advancedPrefs = advanced
        renderer.applyKeySizeScale(prefs.keySizeScale)
        popupController.setScale(prefs.keyPopupSizeScale)
        touchHandler.updateTiming(prefs.longPressDelayMs, prefs.backspaceRepeatIntervalMs)

        val stepPx = (14f * density / advanced.cursorGestureSensitivity.coerceIn(0.5f, 2.0f))
        touchHandler.updateCursorGesture(advanced.cursorGestureEnabled, stepPx)
        touchHandler.updateSwipeForNumbers(prefs.swipeRightForNumbers, 56f * density)
        touchHandler.updateSwipeTyping(
            prefs.swipeTypingEnabled &&
                state.keyboardMode == KeyboardMode.ALPHA &&
                !state.isPasswordField
        )

        if (gamingAnimChanged) {
            updateRgbAnimationState()
        }
        if (layoutSizingChanged) {
            requestLayout()
            if (width > 0 && height > 0) {
                recomputeLayout(width, height)
            }
        } else if (keySizeChanged) {
            invalidate()
        }
    }

    fun updatePressedKeys(ids: Set<String>) {
        if (pressedKeyIds == ids) return
        pressedKeyIds = ids
        invalidate()
    }

    fun showKeyPreview(key: PositionedKey, label: String) {
        val gamingSuppress = state.isGamingMode && advancedPrefs.gamingDisableAnimations
        if (!typingPrefs.showKeyPreviewPopup || state.isPasswordField || gamingSuppress) return
        popupController.showKeyPreview(this, key, label)
    }

    fun showAlternatesPopup(key: PositionedKey, alternates: List<String>) {
        popupController.showAlternates(this, key, alternates, selectedIndex = 0)
    }

    fun updateAlternateSelection(pointerXInView: Float): Int {
        return popupController.updateAlternatesSelectionFromRawX(pointerXInView)
    }

    fun dismissPopups() {
        popupController.dismiss()
    }

    fun resetTouches() {
        touchHandler.reset()
        popupController.dismiss()
        stopRgbAnimator()
    }

    fun releaseRenderCaches() {
        renderer.releaseCaches()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateRgbAnimationState()
    }

    override fun onDetachedFromWindow() {
        stopRgbAnimator()
        popupController.dismiss()
        renderer.releaseCaches()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availableWidth = MeasureSpec.getSize(widthMeasureSpec)
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val showNumRowNow = typingPrefs.showNumberRow && state.keyboardMode == KeyboardMode.ALPHA
        val baseRowCountHeight = when {
            isLandscape && showNumRowNow -> 216f
            isLandscape -> 182f
            showNumRowNow -> 292f
            else -> 244f
        }
        val floatingScale = if (state.formFactor == LayoutFormFactor.FLOATING) 0.86f else 1.0f
        val targetHeightDp = baseRowCountHeight *
            typingPrefs.keyboardHeightScale.coerceIn(0.50f, 1.45f) *
            (0.92f + 0.08f * typingPrefs.keySizeScale.coerceIn(0.85f, 1.50f)) *
            floatingScale
        val desiredHeight = (targetHeightDp * density).roundToInt()
        val resolvedHeight = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(availableWidth, resolvedHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            renderer.updateSurfaceSize(w, h)
            recomputeLayout(w, h)
        }
    }

    fun startGlideTrail(x: Float, y: Float) {
        glideTrailPoints.clear()
        glideTrailPoints.add(x to y)
        invalidate()
    }

    fun appendGlideTrail(x: Float, y: Float) {
        val last = glideTrailPoints.lastOrNull()
        if (last == null || (x - last.first) * (x - last.first) + (y - last.second) * (y - last.second) >= 16f) {
            if (glideTrailPoints.size >= 160) {
                glideTrailPoints.removeAt(0)
            }
            glideTrailPoints.add(x to y)
            invalidate()
        }
    }

    fun clearGlideTrail() {
        if (glideTrailPoints.isNotEmpty()) {
            glideTrailPoints.clear()
            invalidate()
        }
    }

    fun getLetterKeyCenters(): Map<Char, Pair<Float, Float>> = cachedLetterKeyCenters

    fun getAverageKeyWidthPx(): Float = cachedAvgKeyWidthPx

    private fun refreshCachedLetterMetrics() {
        if (positionedRows.isEmpty()) {
            cachedLetterKeyCenters = emptyMap()
            cachedAvgKeyWidthPx = 42f * density
            return
        }
        val centers = HashMap<Char, Pair<Float, Float>>(32)
        var total = 0f
        var count = 0
        for (row in positionedRows) {
            for (pk in row) {
                if (pk.spec.type == com.mykeyboard.core.model.KeyType.CHARACTER) {
                    total += pk.rect.width()
                    count++
                    val label = pk.spec.primaryLabel
                    if (label.length == 1 && label[0].isLetter()) {
                        centers[label[0].lowercaseChar()] = pk.rect.centerX() to pk.rect.centerY()
                    }
                }
            }
        }
        cachedLetterKeyCenters = centers
        cachedAvgKeyWidthPx = if (count > 0) total / count else 42f * density
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        renderer.draw(canvas, positionedRows, state, pressedKeyIds)
        drawGlideTrail(canvas)
    }

    private fun drawGlideTrail(canvas: Canvas) {
        if (glideTrailPoints.size < 2) return
        glideTrailPath.reset()
        val first = glideTrailPoints[0]
        glideTrailPath.moveTo(first.first, first.second)
        for (i in 1 until glideTrailPoints.size) {
            val prev = glideTrailPoints[i - 1]
            val cur = glideTrailPoints[i]
            glideTrailPath.quadTo(prev.first, prev.second, (prev.first + cur.first) * 0.5f, (prev.second + cur.second) * 0.5f)
        }
        val last = glideTrailPoints.last()
        glideTrailPath.lineTo(last.first, last.second)
        canvas.drawPath(glideTrailPath, glideTrailPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        return touchHandler.onTouchEvent(event)
    }

    private fun updateRgbAnimationState() {
        val gamingSuppress = state.isGamingMode && advancedPrefs.gamingDisableAnimations
        val shouldRun = themeTokens.isRgbAnimated &&
            rgbAllowed &&
            !gamingSuppress &&
            state.isInputViewVisible &&
            isAttachedToWindow
        if (shouldRun) {
            startRgbAnimator()
        } else {
            stopRgbAnimator()
        }
    }

    private fun startRgbAnimator() {
        if (rgbAnimator?.isRunning == true) return
        val anim = rgbAnimator ?: ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 3600L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastRgbFrameMs >= 42L) {
                    lastRgbFrameMs = now
                    renderer.updateRgbHue(animator.animatedValue as Float)
                    invalidate()
                }
            }
        }.also { rgbAnimator = it }
        anim.start()
    }

    private fun stopRgbAnimator() {
        rgbAnimator?.cancel()
    }

    private fun recomputeLayout(w: Int, h: Int) {
        if (w == lastLayoutWidth &&
            h == lastLayoutHeight &&
            state.keyboardMode == lastLayoutMode &&
            state.editorAction == lastEditorAction &&
            typingPrefs.showNumberRow == lastShowNumberRow &&
            state.activeLanguage == lastLanguage &&
            state.formFactor == lastFormFactor &&
            advancedPrefs.splitGapDp == lastSplitGapDp &&
            typingPrefs.keyGapScale == lastKeyGapScale
        ) {
            return
        }
        lastLayoutWidth = w
        lastLayoutHeight = h
        lastLayoutMode = state.keyboardMode
        lastEditorAction = state.editorAction
        lastShowNumberRow = typingPrefs.showNumberRow
        lastLanguage = state.activeLanguage
        lastFormFactor = state.formFactor
        lastSplitGapDp = advancedPrefs.splitGapDp
        lastKeyGapScale = typingPrefs.keyGapScale

        val gapScale = typingPrefs.keyGapScale.coerceIn(0.35f, 2.20f)
        positionedRows = layoutManager.layoutKeys(
            viewWidthPx = w,
            viewHeightPx = h,
            horizontalGapPx = 3.5f * density * gapScale,
            verticalGapPx = 6f * density * gapScale,
            outerPaddingPx = 3f * density,
            mode = state.keyboardMode,
            editorAction = state.editorAction,
            showNumberRow = typingPrefs.showNumberRow,
            activeLanguage = state.activeLanguage,
            formFactor = state.formFactor,
            splitGapPx = advancedPrefs.splitGapDp * density
        )
        touchHandler.updateLayout(positionedRows)
        refreshCachedLetterMetrics()
    }
}
