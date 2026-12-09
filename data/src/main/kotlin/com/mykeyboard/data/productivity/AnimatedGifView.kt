package com.mykeyboard.data.productivity

import android.content.Context
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Outline
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Lightweight, zero-dependency animated GIF player view.
 * Uses ImageDecoder + AnimatedImageDrawable on Android 9+ (API 28+) with bounded downsampling,
 * and falls back cleanly to Movie playback on Android 8.0/8.1 (API 26-27).
 */
class AnimatedGifView(
    context: Context,
    cornerRadiusDp: Float = 12f
) : ImageView(context) {

    private val density = context.resources.displayMetrics.density
    private val cornerPx = cornerRadiusDp * density
    private var scope: CoroutineScope? = null
    private var loadJob: Job? = null
    private var currentPath: String? = null
    private var activeAnimatedDrawable: AnimatedImageDrawable? = null

    @Suppress("DEPRECATION")
    private var legacyMovie: Movie? = null
    private var legacyMovieStartMs: Long = 0L

    init {
        scaleType = ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
            }
        }
    }

    fun setGifFile(file: File?) {
        val nextPath = file?.absolutePath
        if (nextPath == currentPath) return
        currentPath = nextPath

        loadJob?.cancel()
        stopAnimation()
        setImageDrawable(null)
        legacyMovie = null

        if (file == null || !file.exists() || !file.isFile) {
            return
        }

        val activeScope = ensureScope()
        loadJob = activeScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val decoded: Drawable? = withContext(Dispatchers.IO) {
                    runCatching {
                        val source = ImageDecoder.createSource(file)
                        ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                            val w = info.size.width
                            val h = info.size.height
                            val maxDim = 360
                            if (w > maxDim || h > maxDim) {
                                val sample = max(w / maxDim, h / maxDim).coerceAtLeast(1)
                                decoder.setTargetSampleSize(sample)
                            }
                        }
                    }.getOrNull()
                }
                if (currentPath != nextPath) return@launch
                setImageDrawable(decoded)
                if (decoded is AnimatedImageDrawable) {
                    decoded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    activeAnimatedDrawable = decoded
                    if (isAttachedToWindow) {
                        decoded.start()
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val movie: Movie? = withContext(Dispatchers.IO) {
                    runCatching { Movie.decodeFile(file.absolutePath) }.getOrNull()
                }
                if (currentPath != nextPath) return@launch
                legacyMovie = movie
                legacyMovieStartMs = 0L
                invalidate()
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureScope()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activeAnimatedDrawable?.start()
        } else if (legacyMovie != null) {
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        loadJob?.cancel()
        stopAnimation()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    private fun stopAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { activeAnimatedDrawable?.stop() }
        }
    }

    private fun ensureScope(): CoroutineScope {
        return scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope = it }
    }

    @Suppress("DEPRECATION")
    override fun onDraw(canvas: Canvas) {
        val movie = legacyMovie
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P && movie != null && width > 0 && height > 0) {
            val now = SystemClock.uptimeMillis()
            if (legacyMovieStartMs == 0L) {
                legacyMovieStartMs = now
            }
            val duration = movie.duration().takeIf { it > 0 } ?: 1000
            val relTime = ((now - legacyMovieStartMs) % duration).toInt()
            movie.setTime(relTime)

            val mw = movie.width().coerceAtLeast(1).toFloat()
            val mh = movie.height().coerceAtLeast(1).toFloat()
            val scale = max(width / mw, height / mh)
            val dx = (width - mw * scale) / 2f
            val dy = (height - mh * scale) / 2f

            canvas.save()
            canvas.translate(dx, dy)
            canvas.scale(scale, scale)
            movie.draw(canvas, 0f, 0f)
            canvas.restore()
            postInvalidateOnAnimation()
            return
        }
        super.onDraw(canvas)
    }
}
