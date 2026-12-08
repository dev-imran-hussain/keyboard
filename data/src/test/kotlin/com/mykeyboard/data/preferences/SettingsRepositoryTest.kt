package com.mykeyboard.data.preferences

import com.mykeyboard.core.model.AdvancedModePreferences
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LanguagePreferences
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.StylishFontStyle
import com.mykeyboard.core.model.ToolbarPreferences
import com.mykeyboard.core.model.ToolbarTool
import com.mykeyboard.core.model.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {

    @Test
    fun `inMemorySettingsRepository updates typing preferences cleanly`() {
        val repo = InMemorySettingsRepository()
        assertTrue(repo.settings.value.showNumberRow)

        repo.update { current ->
            current.copy(
                typing = TypingPreferences(
                    showNumberRow = false,
                    keySizeScale = 1.1f,
                    hapticIntensity = 0.85f,
                    soundEnabled = true,
                    soundVolume = 0.4f,
                    longPressDelayMs = 450L,
                    backspaceRepeatIntervalMs = 40L
                )
            )
        }

        val updated = repo.settings.value
        assertFalse(updated.showNumberRow)
        assertEquals(1.1f, updated.keySizeScale, 0.001f)
        assertEquals(0.85f, updated.hapticIntensity, 0.001f)
        assertTrue(updated.soundEnabled)
        assertEquals(0.4f, updated.soundVolume, 0.001f)
        assertEquals(450L, updated.longPressDelayMs)
        assertEquals(40L, updated.backspaceRepeatIntervalMs)
    }

    @Test
    fun `sanitizes empty enabledLanguages and invalid activeLanguage`() {
        val repo = InMemorySettingsRepository()
        repo.update { current ->
            current.copy(
                language = LanguagePreferences(
                    activeLanguage = LanguageId.HINDI,
                    enabledLanguages = emptyList()
                )
            )
        }
        assertEquals(listOf(LanguageId.ENGLISH), repo.settings.value.enabledLanguages)
        assertEquals(LanguageId.ENGLISH, repo.settings.value.activeLanguage)
    }

    @Test
    fun `sanitizes advanced mode bounds and stores form factor and gaming mode`() {
        val repo = InMemorySettingsRepository()
        repo.update { current ->
            current.copy(
                advanced = AdvancedModePreferences(
                    formFactor = LayoutFormFactor.SPLIT,
                    oneHandedWidthFraction = 0.2f,
                    splitGapDp = 999f,
                    cursorGestureEnabled = true,
                    cursorGestureSensitivity = 9.0f,
                    gamingModeEnabled = true,
                    gamingDisableSound = true,
                    gamingDisableHaptics = false
                )
            )
        }

        val adv = repo.settings.value.advanced
        assertEquals(LayoutFormFactor.SPLIT, adv.formFactor)
        assertEquals(0.72f, adv.oneHandedWidthFraction, 0.001f)
        assertEquals(140f, adv.splitGapDp, 0.001f)
        assertEquals(2.0f, adv.cursorGestureSensitivity, 0.001f)
        assertTrue(adv.gamingModeEnabled)
        assertTrue(adv.gamingDisableSound)
        assertFalse(adv.gamingDisableHaptics)
    }

    @Test
    fun `sanitizes customizable toolbar tools, stylish fonts, and wider key sizing`() {
        val repo = InMemorySettingsRepository()
        repo.update { current ->
            current.copy(
                typing = TypingPreferences(keySizeScale = 1.8f, keyboardHeightScale = 1.6f, swipeRightForNumbers = true),
                toolbar = ToolbarPreferences(
                    topBarTools = listOf(ToolbarTool.FONTS, ToolbarTool.FONTS, ToolbarTool.HANDWRITING),
                    showEmojiStrip = false,
                    activeFontStyle = StylishFontStyle.GOTHIC
                )
            )
        }

        val updated = repo.settings.value
        assertEquals(1.50f, updated.keySizeScale, 0.001f)
        assertEquals(1.45f, updated.keyboardHeightScale, 0.001f)
        assertTrue(updated.typing.swipeRightForNumbers)
        assertEquals(listOf(ToolbarTool.FONTS, ToolbarTool.HANDWRITING), updated.toolbar.topBarTools)
        assertFalse(updated.toolbar.showEmojiStrip)
        assertEquals(StylishFontStyle.GOTHIC, updated.toolbar.activeFontStyle)
    }

    @Test
    fun `sanitizes 50 percent min keyboard height, key gap scale, and popup scale`() {
        val repo = InMemorySettingsRepository()
        repo.update { current ->
            current.copy(
                typing = TypingPreferences(
                    keyboardHeightScale = 0.25f,
                    keyGapScale = 5.0f,
                    keyPopupSizeScale = 0.2f
                )
            )
        }
        val clampedLow = repo.settings.value.typing
        assertEquals(0.50f, clampedLow.keyboardHeightScale, 0.001f)
        assertEquals(2.20f, clampedLow.keyGapScale, 0.001f)
        assertEquals(0.80f, clampedLow.keyPopupSizeScale, 0.001f)

        repo.update { current ->
            current.copy(
                typing = TypingPreferences(
                    keyboardHeightScale = 0.50f,
                    keyGapScale = 0.1f,
                    keyPopupSizeScale = 3.5f
                )
            )
        }
        val clampedHigh = repo.settings.value.typing
        assertEquals(0.50f, clampedHigh.keyboardHeightScale, 0.001f)
        assertEquals(0.35f, clampedHigh.keyGapScale, 0.001f)
        assertEquals(2.00f, clampedHigh.keyPopupSizeScale, 0.001f)
    }
}
