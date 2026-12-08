package com.fastkeyboard.ime.input

import android.content.ClipDescription
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.fastkeyboard.core.input.CursorController
import com.fastkeyboard.core.input.InputController
import com.fastkeyboard.core.model.EditorActionType

/**
 * Fast-Path bridge to Android InputConnection with surrogate-pair safety,
 * rich-content (GIF) commitContent support, and resilient error handling.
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

    override fun getSelectedText(): CharSequence? {
        val ic = currentConnection ?: return null
        return runCatching { ic.getSelectedText(0) }.getOrNull()
    }

    override fun replaceTextBeforeCursor(deleteChars: Int, replacement: CharSequence): Boolean {
        val ic = currentConnection ?: return false
        return runCatching {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText(replacement, 1)
            } else {
                if (deleteChars > 0) {
                    ic.deleteSurroundingText(deleteChars, 0)
                }
                ic.commitText(replacement, 1)
            }
        }.getOrDefault(false)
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

    override fun commitContentUri(uriString: String, mimeType: String, description: String): Boolean {
        val service = serviceProvider()
        val ic = service.currentInputConnection ?: return false
        val editorInfo = service.currentInputEditorInfo ?: return false
        return runCatching {
            val uri = Uri.parse(uriString)
            if (!editorInfo.packageName.isNullOrBlank()) {
                service.grantUriPermission(
                    editorInfo.packageName,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val contentInfo = InputContentInfoCompat(
                uri,
                ClipDescription(description, arrayOf(mimeType)),
                null
            )
            InputConnectionCompat.commitContent(
                ic,
                editorInfo,
                contentInfo,
                InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                null
            )
        }.getOrDefault(false)
    }

    override fun moveHorizontal(deltaSteps: Int): Boolean {
        if (deltaSteps == 0) return true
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
