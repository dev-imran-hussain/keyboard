package com.fastkeyboard.ime.view

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import com.fastkeyboard.core.model.KeyboardMode
import com.fastkeyboard.core.model.KeyboardState
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.TypingPreferences
import com.fastkeyboard.ime.layout.KeyboardLayoutManager
import com.fastkeyboard.ime.layout.PositionedKey
import com.fastkeyboard.ime.popup.KeyPopupController
import com.fastkeyboard.ime.render.KeyRenderer
import com.fastkeyboard.ime.touch.TouchCallbacks
import com.fastkeyboard.ime.touch.TouchHandler
import kotlin.math.roundToInt

/**
 * Primary high-speed Canvas-rendered keyboard surface.
 * Uses zero per-frame allocations and caches layout geometry until size/mode/language/preferences change.
 * Optional RGB animation runs strictly while attached and input view is visible.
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
    private val touchHandler = TouchHandler(callbacks)

    private var state: KeyboardState = KeyboardState()
    private var typingPrefs: TypingPreferences = TypingPreferences()
    private var themeTokens: KeyboardThemeTokens = KeyboardThemeTokens.DefaultDark
    private var rgbAllowed: Boolean = true
    private var positionedRows: List<List<PositionedKey>> = emptyList()
    private var pressedKeyIds: Set<String> = emptySet()

    private var lastLayoutWidth = 0
    private var lastLayoutHeight = 0
    private var lastLayoutMode: KeyboardMode? = null
    private var lastEditorAction = state.editorAction
    private var lastShowNumberRow = typingPrefs.showNumberRow
    private var lastLanguage: LanguageId? = null

    private var rgbAnimator: ValueAnimator? = null
    private var lastRgbFrameMs: Long = 0L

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
        renderer.applyTheme(tokens, backgroundBitmap, typeface)
        popupController.applyTheme(tokens)
        updateRgbAnimationState()
        invalidate()
    }

    fun updateState(newState: KeyboardState) {
        val layoutChanged = newState.keyboardMode != lastLayoutMode ||
            newState.editorAction != lastEditorAction ||
            newState.activeLanguage != lastLanguage
        val visibilityChanged = newState.isInputViewVisible != state.isInputViewVisible
        state = newState
        if (layoutChanged && width > 0 && height > 0) {
            recomputeLayout(width, height)
        }
        if (visibilityChanged) {
            updateRgbAnimationState()
        }
        invalidate()
    }

    fun updatePreferences(prefs: TypingPreferences) {
        val heightChanged = prefs.keyboardHeightScale != typingPrefs.keyboardHeightScale ||
            prefs.showNumberRow != typingPrefs.showNumberRow
        val keySizeChanged = prefs.keySizeScale != typingPrefs.keySizeScale

        typingPrefs = prefs
        renderer.applyKeySizeScale(prefs.keySizeScale)
        touchHandler.updateTiming(prefs.longPressDelayMs, prefs.backspaceRepeatIntervalMs)

        if (heightChanged) {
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
        if (!typingPrefs.showKeyPreviewPopup || state.isPasswordField) return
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

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateRgbAnimationState()
    }

    override fun onDetachedFromWindow() {
        stopRgbAnimator()
        popupController.dismiss()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val baseRowCountHeight = when {
            isLandscape && typingPrefs.showNumberRow -> 208f
            isLandscape -> 176f
            typingPrefs.showNumberRow -> 276f
            else -> 232f
        }
        val targetHeightDp = baseRowCountHeight *
            typingPrefs.keyboardHeightScale.coerceIn(0.80f, 1.25f) *
            (0.92f + 0.08f * typingPrefs.keySizeScale.coerceIn(0.85f, 1.15f))
        val desiredHeight = (targetHeightDp * density).roundToInt()
        val resolvedHeight = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(width, resolvedHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            renderer.updateSurfaceSize(w, h)
            recomputeLayout(w, h)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        renderer.draw(canvas, positionedRows, state, pressedKeyIds)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        return touchHandler.onTouchEvent(event)
    }

    private fun updateRgbAnimationState() {
        val shouldRun = themeTokens.isRgbAnimated &&
            rgbAllowed &&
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
                // Throttle RGB hue repaints to ~24 FPS to conserve battery & CPU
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
            state.activeLanguage == lastLanguage
        ) {
            return
        }
        lastLayoutWidth = w
        lastLayoutHeight = h
        lastLayoutMode = state.keyboardMode
        lastEditorAction = state.editorAction
        lastShowNumberRow = typingPrefs.showNumberRow
        lastLanguage = state.activeLanguage

        positionedRows = layoutManager.layoutKeys(
            viewWidthPx = w,
            viewHeightPx = h,
            horizontalGapPx = 4f * density,
            verticalGapPx = 6.5f * density,
            outerPaddingPx = 5f * density,
            mode = state.keyboardMode,
            editorAction = state.editorAction,
            showNumberRow = typingPrefs.showNumberRow,
            activeLanguage = state.activeLanguage
        )
        touchHandler.updateLayout(positionedRows)
    }
}
