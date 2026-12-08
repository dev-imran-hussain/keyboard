package com.fastkeyboard.ime.input

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.fastkeyboard.core.input.CursorController
import com.fastkeyboard.core.input.InputController
import com.fastkeyboard.core.model.EditorActionType

/**
 * Fast-Path bridge to Android InputConnection with surrogate-pair safety
 * and resilient error handling against disconnected host editors.
 */
class AndroidInputController(
    private val serviceProvider: () -> InputMethodService
) : InputController, CursorController {

    private val currentConnection: InputConnection?
        get() = serviceProvider().currentInputConnection

    private val currentEditorInfo: EditorInfo?
        get() = serviceProvider().currentInputEditorInfo

    override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
        val ic = currentConnection ?: return false
        return runCatching {
            ic.commitText(text, newCursorPosition)
        }.getOrDefault(false)
    }

    override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
        val ic = currentConnection ?: return false
        return runCatching {
            ic.setComposingText(text, newCursorPosition)
        }.getOrDefault(false)
    }

    override fun finishComposingText(): Boolean {
        val ic = currentConnection ?: return false
        return runCatching {
            ic.finishComposingText()
        }.getOrDefault(false)
    }

    override fun deleteBeforeCursor(codePoints: Int): Boolean {
        val ic = currentConnection ?: return false
        if (codePoints <= 0) return false
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
                return@runCatching true
            }

            // Read ahead enough UTF-16 chars to avoid splitting surrogate pairs (e.g., emojis).
            val before = ic.getTextBeforeCursor(codePoints * 2 + 2, 0)
            if (before.isNullOrEmpty()) {
                return@runCatching ic.deleteSurroundingText(1, 0)
            }

            var utf16ToDelete = 0
            var index = before.length
            var remaining = codePoints
            while (remaining > 0 && index > 0) {
                val cp = Character.codePointBefore(before, index)
                val charCount = Character.charCount(cp)
                utf16ToDelete += charCount
                index -= charCount
                remaining--
            }
            ic.deleteSurroundingText(utf16ToDelete.coerceAtLeast(1), 0)
        }.getOrDefault(false)
    }

    override fun getTextBeforeCursor(maxChars: Int): CharSequence {
        val ic = currentConnection ?: return ""
        return runCatching { ic.getTextBeforeCursor(maxChars, 0) ?: "" }.getOrDefault("")
    }

    override fun performEditorAction(actionId: Int): Boolean {
        val ic = currentConnection ?: return false
        return runCatching { ic.performEditorAction(actionId) }.getOrDefault(false)
    }

    override fun sendEnterKey(): Boolean {
        val ic = currentConnection ?: return false
        val info = currentEditorInfo
        if (info != null) {
            val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val rawAction = info.imeOptions and EditorInfo.IME_MASK_ACTION
            if (!noEnterAction && rawAction != EditorInfo.IME_ACTION_NONE && rawAction != EditorInfo.IME_ACTION_UNSPECIFIED) {
                if (ic.performEditorAction(rawAction)) {
                    return true
                }
            }
        }
        return runCatching {
            serviceProvider().sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            true
        }.getOrDefault(false)
    }

    override fun moveHorizontal(deltaSteps: Int): Boolean {
        if (deltaSteps == 0) return true
        val ic = currentConnection ?: return false
        val keyCode = if (deltaSteps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        val count = kotlin.math.abs(deltaSteps)
        return runCatching {
            repeat(count) {
                serviceProvider().sendDownUpKeyEvents(keyCode)
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        fun editorActionLabel(action: EditorActionType): String = when (action) {
            EditorActionType.DONE -> "Done"
            EditorActionType.GO -> "Go"
            EditorActionType.NEXT -> "Next"
            EditorActionType.PREVIOUS -> "Prev"
            EditorActionType.SEARCH -> "Search"
            EditorActionType.SEND -> "Send"
            EditorActionType.ENTER -> "↵"
        }
    }
}
