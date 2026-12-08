package com.fastkeyboard.core.input

/**
 * Abstraction over Android InputConnection so Fast Path keyboard operations
 * remain decoupled from framework types and unit-testable.
 */
interface InputController {
    fun commitText(text: CharSequence, newCursorPosition: Int = 1): Boolean
    fun setComposingText(text: CharSequence, newCursorPosition: Int = 1): Boolean
    fun finishComposingText(): Boolean
    fun deleteBeforeCursor(codePoints: Int = 1): Boolean
    fun getTextBeforeCursor(maxChars: Int): CharSequence
    fun getSelectedText(): CharSequence?
    fun replaceTextBeforeCursor(deleteChars: Int, replacement: CharSequence): Boolean
    fun performEditorAction(actionId: Int): Boolean
    fun sendEnterKey(): Boolean
    fun commitContentUri(uriString: String, mimeType: String, description: String): Boolean
}

interface CursorController {
    fun moveHorizontal(deltaSteps: Int): Boolean
}
