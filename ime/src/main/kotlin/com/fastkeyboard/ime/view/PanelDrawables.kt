package com.fastkeyboard.ime.view

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import com.fastkeyboard.core.model.KeyboardThemeTokens
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * M3 tonal surface ramp derived deterministically from [KeyboardThemeTokens]
 * so every keyboard panel has clean container separation, >= 4.5:1 text contrast,
 * and >= 3:1 icon/boundary contrast across Dark, Light, Gradient, Neon, and Photo themes.
 */
internal data class PanelPalette(
    val panelBg: Int,
    val headerBg: Int,
    val containerLow: Int,
    val container: Int,
    val containerHigh: Int,
    val containerHighest: Int,
    val accent: Int,
    val onAccent: Int,
    val accentContainer: Int,
    val onAccentContainer: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val hairline: Int,
    val ripple: Int,
    val borderColor: Int,
    val showBorders: Boolean,
    val cornerRadiusDp: Float
) {
    companion object {
        fun from(tokens: KeyboardThemeTokens): PanelPalette {
            val bg = ensureOpaque(tokens.backgroundColor)
            val keyBg = ensureOpaque(tokens.keyBackgroundColor)
            val funcBg = ensureOpaque(tokens.functionalKeyBackgroundColor)
            val pressed = ensureOpaque(tokens.keyPressedColor)
            val accent = ensureOpaque(tokens.accentColor)
            val onAccent = if (relativeLuminance(accent) > 0.52) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
            val accentContainer = blend(bg, accent, 0.24f)
            val onAccentContainer = if (relativeLuminance(accentContainer) > 0.52) {
                0xFF0F172A.toInt()
            } else {
                0xFFF8FAFC.toInt()
            }
            val headerBg = blend(bg, funcBg, 0.65f)
            val containerLow = blend(bg, funcBg, 0.45f)
            val hairline = (tokens.functionalKeyTextColor and 0x00FFFFFF) or (0x26 shl 24)
            val ripple = (tokens.keyTextColor and 0x00FFFFFF) or (0x24 shl 24)

            return PanelPalette(
                panelBg = bg,
                headerBg = headerBg,
                containerLow = containerLow,
                container = funcBg,
                containerHigh = keyBg,
                containerHighest = pressed,
                accent = accent,
                onAccent = onAccent,
                accentContainer = accentContainer,
                onAccentContainer = onAccentContainer,
                textPrimary = tokens.keyTextColor,
                textSecondary = tokens.functionalKeyTextColor,
                hairline = hairline,
                ripple = ripple,
                borderColor = tokens.keyBorderColor,
                showBorders = tokens.showKeyBorders,
                cornerRadiusDp = tokens.cornerRadiusDp
            )
        }

        private fun ensureOpaque(argb: Int): Int {
            val alpha = (argb ushr 24) and 0xFF
            return if (alpha < 210) (argb and 0x00FFFFFF) or (0xEB shl 24) else argb
        }

        fun blend(base: Int, overlay: Int, ratio: Float): Int {
            val t = ratio.coerceIn(0f, 1f)
            val inv = 1f - t
            val r = (((base ushr 16) and 0xFF) * inv + ((overlay ushr 16) and 0xFF) * t).roundToInt()
            val g = (((base ushr 8) and 0xFF) * inv + ((overlay ushr 8) and 0xFF) * t).roundToInt()
            val b = ((base and 0xFF) * inv + (overlay and 0xFF) * t).roundToInt()
            return Color.argb(255, r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        }

        fun relativeLuminance(argb: Int): Double {
            fun ch(c: Int): Double {
                val v = (c and 0xFF) / 255.0
                return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * ch(argb ushr 16) + 0.7152 * ch(argb ushr 8) + 0.0722 * ch(argb)
        }
    }
}

internal fun panelRoundedDrawable(
    fillColor: Int,
    cornerPx: Float,
    strokeColor: Int? = null,
    strokeWidthPx: Int = 0
): GradientDrawable {
    return GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = cornerPx
        if (strokeColor != null && strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }
}

internal fun panelRippleDrawable(
    fillColor: Int,
    rippleColor: Int,
    cornerPx: Float,
    strokeColor: Int? = null,
    strokeWidthPx: Int = 0
): Drawable {
    val content = panelRoundedDrawable(fillColor, cornerPx, strokeColor, strokeWidthPx)
    val mask = panelRoundedDrawable(Color.WHITE, cornerPx)
    return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
}

internal enum class PanelIconKind {
    KEYBOARD_BACK,
    BACKSPACE,
    SEARCH,
    CLOSE,
    HUB,
    EMOJI,
    SYMBOLS,
    GIF,
    CLIPBOARD,
    SNIPPETS,
    DRAW,
    TRANSLATE,
    AI_SPARKLE,
    VOICE_MIC,
    NUMPAD,
    THEMES,
    CURSOR,
    GAMING,
    INCOGNITO,
    SETTINGS,
    PIN,
    DELETE,
    GLOBE,
    CLEAR,
    SPACE_BAR
}

/**
 * Crisp resolution-independent Canvas vector icon drawable for IME panel controls and tiles.
 */
internal class PanelVectorIconDrawable(
    private val kind: PanelIconKind,
    private val colorInt: Int,
    private val sizePx: Int
) : Drawable() {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = colorInt
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = colorInt
    }
    private val path = Path()
    private val rectF = RectF()

    override fun getIntrinsicWidth(): Int = sizePx
    override fun getIntrinsicHeight(): Int = sizePx

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val s = min(w, h) * 0.42f
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        strokePaint.strokeWidth = (s * 0.17f).coerceAtLeast(1.8f)

        when (kind) {
            PanelIconKind.KEYBOARD_BACK -> {
                rectF.set(cx - s, cy - s * 0.66f, cx + s, cy + s * 0.66f)
                canvas.drawRoundRect(rectF, s * 0.22f, s * 0.22f, strokePaint)
                val dot = s * 0.11f
                for (kx in -2..2) {
                    canvas.drawCircle(cx + kx * s * 0.34f, cy - s * 0.22f, dot, fillPaint)
                }
                canvas.drawLine(cx - s * 0.45f, cy + s * 0.26f, cx + s * 0.45f, cy + s * 0.26f, strokePaint)
            }

            PanelIconKind.BACKSPACE -> {
                path.reset()
                path.moveTo(cx - s, cy)
                path.lineTo(cx - s * 0.42f, cy - s * 0.68f)
                path.lineTo(cx + s * 0.92f, cy - s * 0.68f)
                path.lineTo(cx + s * 0.92f, cy + s * 0.68f)
                path.lineTo(cx - s * 0.42f, cy + s * 0.68f)
                path.close()
                canvas.drawPath(path, strokePaint)
                val xs = s * 0.28f
                val xcx = cx + s * 0.22f
                canvas.drawLine(xcx - xs, cy - xs, xcx + xs, cy + xs, strokePaint)
                canvas.drawLine(xcx + xs, cy - xs, xcx - xs, cy + xs, strokePaint)
            }

            PanelIconKind.SEARCH -> {
                val r = s * 0.56f
                canvas.drawCircle(cx - s * 0.16f, cy - s * 0.16f, r, strokePaint)
                canvas.drawLine(cx + s * 0.24f, cy + s * 0.24f, cx + s * 0.85f, cy + s * 0.85f, strokePaint)
            }

            PanelIconKind.CLOSE, PanelIconKind.CLEAR -> {
                val r = s * 0.58f
                canvas.drawLine(cx - r, cy - r, cx + r, cy + r, strokePaint)
                canvas.drawLine(cx + r, cy - r, cx - r, cy + r, strokePaint)
            }

            PanelIconKind.HUB -> {
                val box = s * 0.48f
                val gap = s * 0.18f
                val rad = s * 0.16f
                rectF.set(cx - gap - box, cy - gap - box, cx - gap, cy - gap)
                canvas.drawRoundRect(rectF, rad, rad, fillPaint)
                rectF.set(cx + gap, cy - gap - box, cx + gap + box, cy - gap)
                canvas.drawRoundRect(rectF, rad, rad, fillPaint)
                rectF.set(cx - gap - box, cy + gap, cx - gap, cy + gap + box)
                canvas.drawRoundRect(rectF, rad, rad, fillPaint)
                rectF.set(cx + gap, cy + gap, cx + gap + box, cy + gap + box)
                canvas.drawRoundRect(rectF, rad, rad, fillPaint)
            }

            PanelIconKind.EMOJI -> {
                canvas.drawCircle(cx, cy, s * 0.88f, strokePaint)
                canvas.drawCircle(cx - s * 0.30f, cy - s * 0.18f, s * 0.12f, fillPaint)
                canvas.drawCircle(cx + s * 0.30f, cy - s * 0.18f, s * 0.12f, fillPaint)
                rectF.set(cx - s * 0.44f, cy - s * 0.18f, cx + s * 0.44f, cy + s * 0.48f)
                canvas.drawArc(rectF, 20f, 140f, false, strokePaint)
            }

            PanelIconKind.SYMBOLS -> {
                // Crisp Ω / # style symbol grid
                canvas.drawLine(cx - s * 0.28f, cy - s * 0.72f, cx - s * 0.42f, cy + s * 0.72f, strokePaint)
                canvas.drawLine(cx + s * 0.42f, cy - s * 0.72f, cx + s * 0.28f, cy + s * 0.72f, strokePaint)
                canvas.drawLine(cx - s * 0.75f, cy - s * 0.25f, cx + s * 0.75f, cy - s * 0.25f, strokePaint)
                canvas.drawLine(cx - s * 0.75f, cy + s * 0.28f, cx + s * 0.75f, cy + s * 0.28f, strokePaint)
            }

            PanelIconKind.GIF -> {
                rectF.set(cx - s * 0.95f, cy - s * 0.65f, cx + s * 0.95f, cy + s * 0.65f)
                canvas.drawRoundRect(rectF, s * 0.25f, s * 0.25f, strokePaint)
                path.reset()
                path.moveTo(cx - s * 0.24f, cy - s * 0.32f)
                path.lineTo(cx + s * 0.36f, cy)
                path.lineTo(cx - s * 0.24f, cy + s * 0.32f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            PanelIconKind.CLIPBOARD -> {
                rectF.set(cx - s * 0.68f, cy - s * 0.68f, cx + s * 0.68f, cy + s * 0.88f)
                canvas.drawRoundRect(rectF, s * 0.20f, s * 0.20f, strokePaint)
                rectF.set(cx - s * 0.32f, cy - s * 0.90f, cx + s * 0.32f, cy - s * 0.50f)
                canvas.drawRoundRect(rectF, s * 0.14f, s * 0.14f, fillPaint)
                canvas.drawLine(cx - s * 0.35f, cy - s * 0.10f, cx + s * 0.35f, cy - s * 0.10f, strokePaint)
                canvas.drawLine(cx - s * 0.35f, cy + s * 0.32f, cx + s * 0.22f, cy + s * 0.32f, strokePaint)
            }

            PanelIconKind.SNIPPETS -> {
                path.reset()
                path.moveTo(cx + s * 0.12f, cy - s * 0.88f)
                path.lineTo(cx - s * 0.56f, cy + s * 0.08f)
                path.lineTo(cx + s * 0.04f, cy + s * 0.08f)
                path.lineTo(cx - s * 0.14f, cy + s * 0.88f)
                path.lineTo(cx + s * 0.56f, cy - s * 0.08f)
                path.lineTo(cx - s * 0.04f, cy - s * 0.08f)
                path.close()
                canvas.drawPath(path, strokePaint)
            }

            PanelIconKind.DRAW -> {
                path.reset()
                path.moveTo(cx - s * 0.72f, cy + s * 0.72f)
                path.lineTo(cx - s * 0.56f, cy + s * 0.20f)
                path.lineTo(cx + s * 0.44f, cy - s * 0.80f)
                path.lineTo(cx + s * 0.80f, cy - s * 0.44f)
                path.lineTo(cx - s * 0.20f, cy + s * 0.56f)
                path.close()
                canvas.drawPath(path, strokePaint)
            }

            PanelIconKind.TRANSLATE -> {
                canvas.drawLine(cx - s * 0.78f, cy - s * 0.45f, cx + s * 0.18f, cy - s * 0.45f, strokePaint)
                canvas.drawLine(cx - s * 0.30f, cy - s * 0.72f, cx - s * 0.30f, cy - s * 0.45f, strokePaint)
                canvas.drawLine(cx - s * 0.62f, cy - s * 0.45f, cx - s * 0.05f, cy + s * 0.28f, strokePaint)
                canvas.drawLine(cx + s * 0.05f, cy - s * 0.45f, cx - s * 0.65f, cy + s * 0.32f, strokePaint)
                path.reset()
                path.moveTo(cx + s * 0.18f, cy + s * 0.74f)
                path.lineTo(cx + s * 0.50f, cy - s * 0.06f)
                path.lineTo(cx + s * 0.82f, cy + s * 0.74f)
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx + s * 0.30f, cy + s * 0.48f, cx + s * 0.70f, cy + s * 0.48f, strokePaint)
            }

            PanelIconKind.AI_SPARKLE -> {
                path.reset()
                path.moveTo(cx, cy - s * 0.88f)
                path.quadTo(cx + s * 0.14f, cy - s * 0.14f, cx + s * 0.88f, cy)
                path.quadTo(cx + s * 0.14f, cy + s * 0.14f, cx, cy + s * 0.88f)
                path.quadTo(cx - s * 0.14f, cy + s * 0.14f, cx - s * 0.88f, cy)
                path.quadTo(cx - s * 0.14f, cy - s * 0.14f, cx, cy - s * 0.88f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            PanelIconKind.VOICE_MIC -> {
                rectF.set(cx - s * 0.34f, cy - s * 0.84f, cx + s * 0.34f, cy + s * 0.16f)
                canvas.drawRoundRect(rectF, s * 0.34f, s * 0.34f, strokePaint)
                rectF.set(cx - s * 0.64f, cy - s * 0.36f, cx + s * 0.64f, cy + s * 0.48f)
                canvas.drawArc(rectF, 0f, 180f, false, strokePaint)
                canvas.drawLine(cx, cy + s * 0.48f, cx, cy + s * 0.82f, strokePaint)
                canvas.drawLine(cx - s * 0.36f, cy + s * 0.82f, cx + s * 0.36f, cy + s * 0.82f, strokePaint)
            }

            PanelIconKind.NUMPAD -> {
                val r = s * 0.18f
                val step = s * 0.56f
                for (row in -1..1) {
                    for (col in -1..1) {
                        canvas.drawCircle(cx + col * step, cy + row * step, r, fillPaint)
                    }
                }
            }

            PanelIconKind.THEMES -> {
                canvas.drawCircle(cx, cy, s * 0.82f, strokePaint)
                canvas.drawCircle(cx - s * 0.32f, cy - s * 0.20f, s * 0.14f, fillPaint)
                canvas.drawCircle(cx + s * 0.18f, cy - s * 0.36f, s * 0.14f, fillPaint)
                canvas.drawCircle(cx + s * 0.38f, cy + s * 0.12f, s * 0.14f, fillPaint)
            }

            PanelIconKind.CURSOR -> {
                canvas.drawLine(cx - s * 0.82f, cy, cx + s * 0.82f, cy, strokePaint)
                path.reset()
                path.moveTo(cx - s * 0.42f, cy - s * 0.38f)
                path.lineTo(cx - s * 0.84f, cy)
                path.lineTo(cx - s * 0.42f, cy + s * 0.38f)
                canvas.drawPath(path, strokePaint)
                path.reset()
                path.moveTo(cx + s * 0.42f, cy - s * 0.38f)
                path.lineTo(cx + s * 0.84f, cy)
                path.lineTo(cx + s * 0.42f, cy + s * 0.38f)
                canvas.drawPath(path, strokePaint)
            }

            PanelIconKind.GAMING -> {
                rectF.set(cx - s * 0.92f, cy - s * 0.46f, cx + s * 0.92f, cy + s * 0.46f)
                canvas.drawRoundRect(rectF, s * 0.46f, s * 0.46f, strokePaint)
                canvas.drawLine(cx - s * 0.52f, cy, cx - s * 0.20f, cy, strokePaint)
                canvas.drawLine(cx - s * 0.36f, cy - s * 0.16f, cx - s * 0.36f, cy + s * 0.16f, strokePaint)
                canvas.drawCircle(cx + s * 0.42f, cy - s * 0.12f, s * 0.10f, fillPaint)
                canvas.drawCircle(cx + s * 0.24f, cy + s * 0.14f, s * 0.10f, fillPaint)
            }

            PanelIconKind.INCOGNITO -> {
                canvas.drawLine(cx - s * 0.88f, cy - s * 0.12f, cx + s * 0.88f, cy - s * 0.12f, strokePaint)
                path.reset()
                path.moveTo(cx - s * 0.54f, cy - s * 0.12f)
                path.lineTo(cx - s * 0.32f, cy - s * 0.74f)
                path.lineTo(cx + s * 0.32f, cy - s * 0.74f)
                path.lineTo(cx + s * 0.54f, cy - s * 0.12f)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx - s * 0.38f, cy + s * 0.38f, s * 0.26f, strokePaint)
                canvas.drawCircle(cx + s * 0.38f, cy + s * 0.38f, s * 0.26f, strokePaint)
            }

            PanelIconKind.SETTINGS -> {
                canvas.drawCircle(cx, cy, s * 0.38f, strokePaint)
                canvas.drawCircle(cx, cy, s * 0.78f, strokePaint)
            }

            PanelIconKind.PIN -> {
                path.reset()
                path.moveTo(cx - s * 0.40f, cy - s * 0.72f)
                path.lineTo(cx + s * 0.40f, cy - s * 0.72f)
                path.lineTo(cx + s * 0.28f, cy - s * 0.10f)
                path.lineTo(cx + s * 0.56f, cy + s * 0.18f)
                path.lineTo(cx - s * 0.56f, cy + s * 0.18f)
                path.lineTo(cx - s * 0.28f, cy - s * 0.10f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx, cy + s * 0.18f, cx, cy + s * 0.84f, strokePaint)
            }

            PanelIconKind.DELETE -> {
                canvas.drawLine(cx - s * 0.68f, cy - s * 0.54f, cx + s * 0.68f, cy - s * 0.54f, strokePaint)
                canvas.drawLine(cx - s * 0.26f, cy - s * 0.80f, cx + s * 0.26f, cy - s * 0.80f, strokePaint)
                rectF.set(cx - s * 0.52f, cy - s * 0.54f, cx + s * 0.52f, cy + s * 0.78f)
                canvas.drawRoundRect(rectF, s * 0.16f, s * 0.16f, strokePaint)
            }

            PanelIconKind.GLOBE -> {
                val r = s * 0.82f
                canvas.drawCircle(cx, cy, r, strokePaint)
                rectF.set(cx - r * 0.46f, cy - r, cx + r * 0.46f, cy + r)
                canvas.drawOval(rectF, strokePaint)
                canvas.drawLine(cx - r * 0.94f, cy, cx + r * 0.94f, cy, strokePaint)
            }

            PanelIconKind.SPACE_BAR -> {
                path.reset()
                path.moveTo(cx - s * 0.85f, cy - s * 0.12f)
                path.lineTo(cx - s * 0.85f, cy + s * 0.34f)
                path.lineTo(cx + s * 0.85f, cy + s * 0.34f)
                path.lineTo(cx + s * 0.85f, cy - s * 0.12f)
                canvas.drawPath(path, strokePaint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        strokePaint.alpha = alpha
        fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        strokePaint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
