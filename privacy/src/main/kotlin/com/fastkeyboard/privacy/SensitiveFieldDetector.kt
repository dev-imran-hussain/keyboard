package com.fastkeyboard.privacy

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.view.inputmethod.EditorInfoCompat
import com.fastkeyboard.core.model.EditorActionType
import com.fastkeyboard.core.model.EditorSnapshot

/**
 * Inspects EditorInfo attributes to detect password/sensitive fields and editor actions
 * without retaining or logging any input content.
 */
object SensitiveFieldDetector {

    fun isPasswordField(inputType: Int): Boolean {
        val textClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (textClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    fun isNoPersonalizedLearning(imeOptions: Int): Boolean {
        return (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
    }

    fun toEditorSnapshot(info: EditorInfo?): EditorSnapshot {
        if (info == null) return EditorSnapshot()
        val rawAction = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val hasNoEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val actionType = if (hasNoEnterAction) {
            EditorActionType.ENTER
        } else {
            when (rawAction) {
                EditorInfo.IME_ACTION_DONE -> EditorActionType.DONE
                EditorInfo.IME_ACTION_GO -> EditorActionType.GO
                EditorInfo.IME_ACTION_NEXT -> EditorActionType.NEXT
                EditorInfo.IME_ACTION_PREVIOUS -> EditorActionType.PREVIOUS
                EditorInfo.IME_ACTION_SEARCH -> EditorActionType.SEARCH
                EditorInfo.IME_ACTION_SEND -> EditorActionType.SEND
                else -> EditorActionType.ENTER
            }
        }
        val isMultiLine = (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val mimeTypes = EditorInfoCompat.getContentMimeTypes(info)
        val supportsGif = mimeTypes.any { mime ->
            mime.equals("image/gif", ignoreCase = true) ||
                mime.equals("image/*", ignoreCase = true) ||
                mime.equals("*/*", ignoreCase = true)
        }
        return EditorSnapshot(
            packageName = info.packageName.orEmpty(),
            inputType = info.inputType,
            imeOptions = info.imeOptions,
            actionType = actionType,
            isMultiLine = isMultiLine,
            supportsGifContent = supportsGif
        )
    }
}
