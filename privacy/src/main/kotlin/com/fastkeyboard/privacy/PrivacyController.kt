package com.fastkeyboard.privacy

import com.fastkeyboard.core.model.EditorSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class InputPrivacyPolicy(
    val isPasswordOrSensitive: Boolean = false,
    val noPersonalizedLearning: Boolean = false,
    val isIncognitoEnabled: Boolean = false,
    val isOfflineModeForced: Boolean = true
) {
    val allowSuggestions: Boolean get() = !isPasswordOrSensitive
    val allowLearningAndHistory: Boolean get() = !isPasswordOrSensitive && !noPersonalizedLearning && !isIncognitoEnabled
    val allowClipboardCapture: Boolean get() = !isPasswordOrSensitive && !isIncognitoEnabled
    val allowHeavyAi: Boolean get() = !isPasswordOrSensitive && !isIncognitoEnabled
}

interface PrivacyController {
    val activePolicy: StateFlow<InputPrivacyPolicy>
    fun evaluateEditor(editorSnapshot: EditorSnapshot): InputPrivacyPolicy
    fun setIncognito(enabled: Boolean)
}

class DefaultPrivacyController : PrivacyController {
    private var lastEditor: EditorSnapshot = EditorSnapshot()
    private var incognitoEnabled: Boolean = false

    private val _activePolicy = MutableStateFlow(InputPrivacyPolicy())
    override val activePolicy: StateFlow<InputPrivacyPolicy> = _activePolicy.asStateFlow()

    override fun evaluateEditor(editorSnapshot: EditorSnapshot): InputPrivacyPolicy {
        lastEditor = editorSnapshot
        val policy = computePolicy(editorSnapshot, incognitoEnabled)
        _activePolicy.value = policy
        return policy
    }

    override fun setIncognito(enabled: Boolean) {
        incognitoEnabled = enabled
        _activePolicy.value = computePolicy(lastEditor, enabled)
    }

    private fun computePolicy(snapshot: EditorSnapshot, incognito: Boolean): InputPrivacyPolicy {
        return InputPrivacyPolicy(
            isPasswordOrSensitive = SensitiveFieldDetector.isPasswordField(snapshot.inputType),
            noPersonalizedLearning = SensitiveFieldDetector.isNoPersonalizedLearning(snapshot.imeOptions),
            isIncognitoEnabled = incognito,
            isOfflineModeForced = true
        )
    }
}
