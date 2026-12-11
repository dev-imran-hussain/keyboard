package com.mykeyboard.ime.touch

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.SparseArray
import android.view.MotionEvent
import com.mykeyboard.core.model.KeyType
import com.mykeyboard.ime.layout.PositionedKey
import kotlin.math.abs

interface TouchCallbacks {
    fun onKeyDownVisual(key: PositionedKey)
    fun onKeyCommit(key: PositionedKey)
    fun onKeyLongPress(key: PositionedKey): Boolean
    fun onAlternateDrag(pointerXInView: Float)
    fun onAlternateCommit(key: PositionedKey)
    fun onPopupDismiss()
    fun onBackspaceRepeat()
    fun onCursorGestureStateChanged(active: Boolean)
    fun onCursorStep(deltaSteps: Int)
    fun onSwipeHorizontalToNumbers(toNumbers: Boolean) {}
    fun onSwipeGlideStart(key: PositionedKey, x: Float, y: Float) {}
    fun onSwipeGlideMove(key: PositionedKey?, x: Float, y: Float) {}
    fun onSwipeGlideEnd(cancelled: Boolean) {}
    fun onPressedKeysChanged(pressedIds: Set<String>)
}

/**
 * Multi-touch Fast-Path dispatcher supporting:
 * - Roll-over typing (committing earlier character key on subsequent pointer down)
 * - Configurable long-press timing and accelerating continuous backspace repeat
 * - Drag-to-select alternate character popups
 * - Horizontal spacebar gesture for precise cursor positioning
 * - Sub-8ms hardware bounce deduplication
 */
class TouchHandler(
    private val callbacks: TouchCallbacks,
    private var longPressTimeoutMs: Long = 350L,
    private var repeatIntervalMs: Long = 55L,
    private val cursorActivationSlopPx: Float = 24f
) {
    private data class PointerEntry(
        var key: PositionedKey?,
        val originKey: PositionedKey? = key,
        var downX: Float = 0f,
        var originDownX: Float = 0f,
        var originDownY: Float = 0f,
        var lastCursorX: Float = 0f,
        var committed: Boolean = false,
        var longPressTriggered: Boolean = false,
        var selectingAlternates: Boolean = false,
        var isCursorDragging: Boolean = false,
        var isGlideDragging: Boolean = false,
        var swipeTriggered: Boolean = false
    )

    private val pointers = SparseArray<PointerEntry>()
    private val handler = Handler(Looper.getMainLooper())
    private var rows: List<List<PositionedKey>> = emptyList()

    private var activeLongPressRunnable: Runnable? = null
    private var backspaceRepeatRunnable: Runnable? = null
    private var lastDownKeyId: String? = null
    private var lastDownElapsedMs: Long = 0L

    private var cursorGestureEnabled: Boolean = true
    private var cursorStepPx: Float = 32f
    private var swipeNumbersEnabled: Boolean = true
    private var swipeNumbersThresholdPx: Float = 160f
    private var swipeTypingEnabled: Boolean = false

    fun updateLayout(newRows: List<List<PositionedKey>>) {
        rows = newRows
    }

    fun updateTiming(longPressDelayMs: Long, backspaceRepeatMs: Long) {
        longPressTimeoutMs = longPressDelayMs.coerceIn(150L, 700L)
        repeatIntervalMs = backspaceRepeatMs.coerceIn(25L, 120L)
    }

    fun updateCursorGesture(enabled: Boolean, stepPx: Float) {
        cursorGestureEnabled = enabled
        cursorStepPx = stepPx.coerceAtLeast(10f)
    }

    fun updateSwipeForNumbers(enabled: Boolean, thresholdPx: Float) {
        swipeNumbersEnabled = enabled
        swipeNumbersThresholdPx = thresholdPx.coerceAtLeast(80f)
    }

    fun updateSwipeTyping(enabled: Boolean) {
        swipeTypingEnabled = enabled
    }

    private fun isGlideEligibleKey(key: PositionedKey?): Boolean {
        if (key == null || key.spec.type != KeyType.CHARACTER) return false
        val ch = key.spec.primaryLabel.firstOrNull() ?: return false
        return key.spec.primaryLabel.length == 1 && ch.isLetter()
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handlePointerDown(event, event.actionIndex, isRollover = false)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                handlePointerDown(event, event.actionIndex, isRollover = true)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val pointerId = event.getPointerId(i)
                    val entry = pointers.get(pointerId) ?: continue
                    val x = event.getX(i)
                    val y = event.getY(i)

                    if (entry.selectingAlternates) {
                        callbacks.onAlternateDrag(x)
                        continue
                    }

                    if (entry.isCursorDragging) {
                        handleCursorDragMove(entry, x)
                        continue
                    }

                    if (entry.isGlideDragging) {
                        val hoveredGlide = findKeyAt(x, y)
                        entry.key = hoveredGlide
                        callbacks.onSwipeGlideMove(hoveredGlide, x, y)
                        continue
                    }

                    if (entry.swipeTriggered) {
                        continue
                    }

                    if (cursorGestureEnabled &&
                        entry.key?.spec?.type == KeyType.SPACE &&
                        !entry.committed &&
                        !entry.longPressTriggered &&
                        abs(x - entry.downX) >= cursorActivationSlopPx
                    ) {
                        cancelTimers()
                        entry.isCursorDragging = true
                        entry.lastCursorX = entry.downX
                        callbacks.onPopupDismiss()
                        callbacks.onCursorGestureStateChanged(true)
                        handleCursorDragMove(entry, x)
                        continue
                    }

                    val hovered = findKeyAt(x, y)
                    if (swipeTypingEnabled &&
                        pointers.size() == 1 &&
                        !entry.committed &&
                        !entry.longPressTriggered &&
                        isGlideEligibleKey(entry.originKey)
                    ) {
                        val dx = x - entry.originDownX
                        val dy = y - entry.originDownY
                        val glideTriggerPx = (cursorActivationSlopPx * 2.2f).coerceAtLeast(20f)
                        val movedToNewKey = hovered != null && hovered.spec.id != entry.originKey?.spec?.id
                        val movedFarEnough = (dx * dx + dy * dy) >= glideTriggerPx * glideTriggerPx
                        if (movedToNewKey || movedFarEnough) {
                            cancelTimers()
                            entry.isGlideDragging = true
                            entry.committed = true
                            entry.key = hovered ?: entry.originKey
                            callbacks.onPopupDismiss()
                            callbacks.onSwipeGlideStart(entry.originKey!!, entry.originDownX, entry.originDownY)
                            callbacks.onSwipeGlideMove(hovered, x, y)
                            continue
                        }
                    }

                    if (swipeNumbersEnabled &&
                        entry.key?.spec?.type != KeyType.SPACE &&
                        !entry.committed &&
                        !entry.longPressTriggered
                    ) {
                        val totalDx = x - entry.originDownX
                        val totalDy = y - entry.originDownY
                        if (abs(totalDx) >= swipeNumbersThresholdPx && abs(totalDx) > abs(totalDy) * 1.9f) {
                            cancelTimers()
                            entry.swipeTriggered = true
                            entry.committed = true
                            callbacks.onPopupDismiss()
                            callbacks.onSwipeHorizontalToNumbers(totalDx > 0f)
                            continue
                        }
                    }

                    if (entry.committed || entry.longPressTriggered) continue
                    if (hovered?.spec?.id != entry.key?.spec?.id) {
                        cancelTimers()
                        entry.key = hovered
                        entry.downX = x
                        entry.lastCursorX = x
                        if (hovered != null) {
                            callbacks.onKeyDownVisual(hovered)
                            scheduleLongPress(pointerId, hovered)
                        } else {
                            callbacks.onPopupDismiss()
                        }
                    }
                }
                notifyPressedChanged()
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                val entry = pointers.get(pointerId)
                cancelTimers()
                if (entry != null) {
                    val key = entry.key
                    when {
                        entry.isGlideDragging -> {
                            callbacks.onSwipeGlideEnd(cancelled = false)
                        }
                        entry.isCursorDragging -> {
                            callbacks.onCursorGestureStateChanged(false)
                        }
                        entry.selectingAlternates && key != null -> {
                            callbacks.onAlternateCommit(key)
                        }
                        key != null && !entry.committed && !entry.longPressTriggered -> {
                            callbacks.onKeyCommit(key)
                        }
                    }
                    pointers.remove(pointerId)
                }
                if (pointers.size() == 0) {
                    callbacks.onPopupDismiss()
                }
                notifyPressedChanged()
            }
            MotionEvent.ACTION_CANCEL -> {
                reset()
            }
        }
        return true
    }

    fun reset() {
        cancelTimers()
        var hadCursorDrag = false
        var hadGlideDrag = false
        for (i in 0 until pointers.size()) {
            val entry = pointers.valueAt(i)
            if (entry.isCursorDragging) hadCursorDrag = true
            if (entry.isGlideDragging) hadGlideDrag = true
        }
        pointers.clear()
        if (hadGlideDrag) {
            callbacks.onSwipeGlideEnd(cancelled = true)
        }
        if (hadCursorDrag) {
            callbacks.onCursorGestureStateChanged(false)
        }
        callbacks.onPopupDismiss()
        notifyPressedChanged()
    }

    private fun handleCursorDragMove(entry: PointerEntry, x: Float) {
        var dx = x - entry.lastCursorX
        while (abs(dx) >= cursorStepPx) {
            val dir = if (dx > 0f) 1 else -1
            callbacks.onCursorStep(dir)
            entry.lastCursorX += dir * cursorStepPx
            dx = x - entry.lastCursorX
        }
    }

    private fun handlePointerDown(event: MotionEvent, index: Int, isRollover: Boolean) {
        val x = event.getX(index)
        val y = event.getY(index)
        val key = findKeyAt(x, y)
        val now = SystemClock.elapsedRealtime()
        if (!isRollover && key != null && key.spec.id == lastDownKeyId && (now - lastDownElapsedMs) < 8L) {
            return
        }
        lastDownKeyId = key?.spec?.id
        lastDownElapsedMs = now

        if (isRollover) {
            for (i in 0 until pointers.size()) {
                val prev = pointers.valueAt(i)
                val prevKey = prev.key
                if (prevKey != null && !prev.committed && !prev.longPressTriggered &&
                    !prev.selectingAlternates && !prev.isCursorDragging &&
                    prevKey.spec.type == KeyType.CHARACTER
                ) {
                    prev.committed = true
                    callbacks.onKeyCommit(prevKey)
                }
            }
        }

        cancelTimers()
        val pointerId = event.getPointerId(index)
        pointers.put(
            pointerId,
            PointerEntry(
                key = key,
                downX = x,
                originDownX = x,
                originDownY = y,
                lastCursorX = x
            )
        )
        if (key != null) {
            callbacks.onKeyDownVisual(key)
            scheduleLongPress(pointerId, key)
        }
        notifyPressedChanged()
    }

    private fun scheduleLongPress(pointerId: Int, key: PositionedKey) {
        val runnable = Runnable {
            val entry = pointers.get(pointerId) ?: return@Runnable
            if (entry.committed || entry.isCursorDragging || entry.key?.spec?.id != key.spec.id) return@Runnable
            entry.longPressTriggered = true

            if (key.spec.type == KeyType.BACKSPACE) {
                callbacks.onBackspaceRepeat()
                startBackspaceRepeat(pointerId)
            } else {
                entry.selectingAlternates = callbacks.onKeyLongPress(key)
            }
        }
        activeLongPressRunnable = runnable
        handler.postDelayed(runnable, longPressTimeoutMs)
    }

    private fun startBackspaceRepeat(pointerId: Int) {
        var tickCount = 0
        val repeat = object : Runnable {
            override fun run() {
                val entry = pointers.get(pointerId) ?: return
                if (entry.key?.spec?.type != KeyType.BACKSPACE) return
                callbacks.onBackspaceRepeat()
                tickCount++
                val nextDelay = if (tickCount >= 10) {
                    (repeatIntervalMs * 0.65f).toLong().coerceAtLeast(22L)
                } else {
                    repeatIntervalMs
                }
                handler.postDelayed(this, nextDelay)
            }
        }
        backspaceRepeatRunnable = repeat
        handler.postDelayed(repeat, repeatIntervalMs)
    }

    private fun cancelTimers() {
        activeLongPressRunnable?.let { handler.removeCallbacks(it) }
        backspaceRepeatRunnable?.let { handler.removeCallbacks(it) }
        activeLongPressRunnable = null
        backspaceRepeatRunnable = null
    }

    private fun notifyPressedChanged() {
        val ids = HashSet<String>(pointers.size())
        for (i in 0 until pointers.size()) {
            pointers.valueAt(i).key?.spec?.id?.let { ids.add(it) }
        }
        callbacks.onPressedKeysChanged(ids)
    }

    private fun findKeyAt(x: Float, y: Float): PositionedKey? {
        if (rows.isEmpty()) return null
        for (row in rows) {
            if (row.isEmpty()) continue
            val sampleRect = row[0].rect
            if (y >= sampleRect.top - 12f && y <= sampleRect.bottom + 12f) {
                for (key in row) {
                    if (x >= key.rect.left && x <= key.rect.right) {
                        return key
                    }
                }
                return if (x < row.first().rect.left) row.first() else row.last()
            }
        }
        return null
    }
}
