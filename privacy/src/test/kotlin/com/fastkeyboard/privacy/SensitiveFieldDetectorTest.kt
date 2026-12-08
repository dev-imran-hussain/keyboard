package com.fastkeyboard.privacy

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.fastkeyboard.core.model.EditorSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveFieldDetectorTest {

    @Test
    fun `detects all Android password input variations`() {
        val textPwd = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val webPwd = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        val visiblePwd = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        val numPwd = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        val normalText = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL

        assertTrue(SensitiveFieldDetector.isPasswordField(textPwd))
        assertTrue(SensitiveFieldDetector.isPasswordField(webPwd))
        assertTrue(SensitiveFieldDetector.isPasswordField(visiblePwd))
        assertTrue(SensitiveFieldDetector.isPasswordField(numPwd))
        assertFalse(SensitiveFieldDetector.isPasswordField(normalText))
    }

    @Test
    fun `privacy controller blocks suggestions and clipboard in password fields`() {
        val controller = DefaultPrivacyController()
        val policy = controller.evaluateEditor(
            EditorSnapshot(
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            )
        )

        assertTrue(policy.isPasswordOrSensitive)
        assertTrue(policy.noPersonalizedLearning)
        assertFalse(policy.allowSuggestions)
        assertFalse(policy.allowLearningAndHistory)
        assertFalse(policy.allowClipboardCapture)
        assertFalse(policy.allowHeavyAi)
    }

    @Test
    fun `incognito disables learning clipboard and heavy ai while keeping basic suggestions`() {
        val controller = DefaultPrivacyController()
        controller.evaluateEditor(EditorSnapshot(inputType = InputType.TYPE_CLASS_TEXT))
        controller.setIncognito(true)

        val policy = controller.activePolicy.value
        assertFalse(policy.isPasswordOrSensitive)
        assertTrue(policy.isIncognitoEnabled)
        assertTrue(policy.allowSuggestions)
        assertFalse(policy.allowLearningAndHistory)
        assertFalse(policy.allowClipboardCapture)
        assertFalse(policy.allowHeavyAi)
    }

    @Test
    fun `global incognito survives editor transitions and forces offline mode`() {
        val controller = DefaultPrivacyController()
        controller.setIncognito(true)

        val nextFieldPolicy = controller.evaluateEditor(EditorSnapshot(inputType = InputType.TYPE_CLASS_TEXT))
        assertTrue(nextFieldPolicy.isIncognitoEnabled)
        assertTrue(nextFieldPolicy.isOfflineModeForced)
        assertFalse(nextFieldPolicy.allowClipboardCapture)
        assertFalse(nextFieldPolicy.allowLearningAndHistory)
        assertFalse(nextFieldPolicy.allowHeavyAi)

        controller.setIncognito(false)
        val restoredPolicy = controller.activePolicy.value
        assertFalse(restoredPolicy.isIncognitoEnabled)
        assertTrue(restoredPolicy.allowClipboardCapture)
    }
}
