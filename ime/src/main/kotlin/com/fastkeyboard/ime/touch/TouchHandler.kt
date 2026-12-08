package com.fastkeyboard.ime.touch

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.SparseArray
import android.view.MotionEvent
import com.fastkeyboard.core.model.KeyType
import com.fastkeyboard.ime.layout.PositionedKey

interface TouchCallbacks {
    fun onKeyDownVisual(key: PositionedKey)
    fun onKeyCommit(key: PositionedKey)
    fun onKeyLongPress(key: PositionedKey): Boolean
    fun onAlternateDrag(pointerXInView: Float)
    fun onAlternateCommit(key: PositionedKey)
    fun onPopupDismiss()
    fun onBackspaceRepeat()
    fun onPressedKeysChanged(pressedIds: Set<String>)
}

/**
 * Multi-touch Fast-Path dispatcher supporting:
 * - Roll-over typing (committing earlier character key on subsequent pointer down)
 * - Configurable long-press timing and accelerating continuous backspace repeat
 * - Drag-to-select alternate character popups
 * - Sub-8ms hardware bounce deduplication
 */
class TouchHandler(
    private val callbacks: TouchCallbacks,
    private var longPressTimeoutMs: Long = 350L,
    private var repeatIntervalMs: Long = 55L
) {
    private data class PointerEntry(
        var key: PositionedKey?,
        var committed: Boolean = false,
        var longPressTriggered: Boolean = false,
        var selectingAlternates: Boolean = false
    )

    private val pointers = SparseArray<PointerEntry>()
    private val handler = Handler(Looper.getMainLooper())
    private var rows: List<List<PositionedKey>> = emptyList()

    private var activeLongPressRunnable: Runnable? = null
    private var backspaceRepeatRunnable: Runnable? = null
    private var lastDownKeyId: String? = null
    private var lastDownElapsedMs: Long = 0L

    fun updateLayout(newRows: List<List<PositionedKey>>) {
        rows = newRows
    }

    fun updateTiming(longPressDelayMs: Long, backspaceRepeatMs: Long) {
        longPressTimeoutMs = longPressDelayMs.coerceIn(200L, 700L)
        repeatIntervalMs = backspaceRepeatMs.coerceIn(25L, 120L)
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
                    if (entry.selectingAlternates) {
                        callbacks.onAlternateDrag(event.getX(i))
                        continue
                    }
                    if (entry.committed || entry.longPressTriggered) continue
                    val hovered = findKeyAt(event.getX(i), event.getY(i))
                    if (hovered?.spec?.id != entry.key?.spec?.id) {
                        cancelTimers()
                        entry.key = hovered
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
        pointers.clear()
        callbacks.onPopupDismiss()
        notifyPressedChanged()
    }

    private fun handlePointerDown(event: MotionEvent, index: Int, isRollover: Boolean) {
        val key = findKeyAt(event.getX(index), event.getY(index))
        val now = SystemClock.elapsedRealtime()
        if (!isRollover && key != null && key.spec.id == lastDownKeyId && (now - lastDownElapsedMs) < 8L) {
            return
        }
        lastDownKeyId = key?.spec?.id
        lastDownElapsedMs = now

        if (isRollover) {
            // Commit any earlier non-functional character key immediately for snappy roll-over typing.
            for (i in 0 until pointers.size()) {
                val prev = pointers.valueAt(i)
                val prevKey = prev.key
                if (prevKey != null && !prev.committed && !prev.longPressTriggered &&
                    !prev.selectingAlternates && prevKey.spec.type == KeyType.CHARACTER
                ) {
                    prev.committed = true
                    callbacks.onKeyCommit(prevKey)
                }
            }
        }

        cancelTimers()
        val pointerId = event.getPointerId(index)
        pointers.put(pointerId, PointerEntry(key = key))
        if (key != null) {
            callbacks.onKeyDownVisual(key)
            scheduleLongPress(pointerId, key)
        }
        notifyPressedChanged()
    }

    private fun scheduleLongPress(pointerId: Int, key: PositionedKey) {
        val runnable = Runnable {
            val entry = pointers.get(pointerId) ?: return@Runnable
            if (entry.committed || entry.key?.spec?.id != key.spec.id) return@Runnable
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
