package com.fastkeyboard.data.preferences

import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LanguagePreferences
import com.fastkeyboard.core.model.TypingPreferences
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
}
