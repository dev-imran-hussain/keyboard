package com.fastkeyboard.data.themes

import com.fastkeyboard.core.model.BuiltInThemes
import com.fastkeyboard.core.model.KeyStyle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRepositoryTest {

    @Test
    fun `falls back to dark theme when requested id is missing`() {
        val repo = InMemoryThemeRepository()
        val resolved = repo.getThemeOrDefault("non_existent_id")
        assertEquals(BuiltInThemes.Dark.id, resolved.id)
    }

    @Test
    fun `saves and deletes custom theme while protecting built-in themes`() = runTest {
        val repo = InMemoryThemeRepository()
        val custom = BuiltInThemes.Dark.copy(
            id = "custom_test_1",
            name = "Custom Test",
            keyStyle = KeyStyle.SQUARE,
            isBuiltIn = false
        )
        repo.saveCustomTheme(custom)
        assertEquals("Custom Test", repo.getThemeOrDefault("custom_test_1").name)

        // Attempting to delete built-in theme is ignored
        repo.deleteCustomTheme(BuiltInThemes.Dark.id)
        assertTrue(repo.themes.value.any { it.id == BuiltInThemes.Dark.id })

        // Deleting custom theme removes it
        repo.deleteCustomTheme("custom_test_1")
        assertEquals(BuiltInThemes.Dark.id, repo.getThemeOrDefault("custom_test_1").id)
    }
}
