package com.fastkeyboard.ime

import com.fastkeyboard.core.coroutines.DispatcherProvider
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.themes.InMemoryThemeRepository
import com.fastkeyboard.data.themes.ThemeRepository
import com.fastkeyboard.language.LanguageEngine
import com.fastkeyboard.language.LanguagePackRegistry
import com.fastkeyboard.privacy.PrivacyController

/**
 * Contract implemented by Application to provide shared dependencies to KeyboardService
 * without introducing a dependency from :ime onto :app.
 */
interface ImeDependenciesProvider {
    fun provideImeDependencies(): ImeDependencies
}

data class ImeDependencies(
    val dispatchers: DispatcherProvider,
    val settingsRepository: SettingsRepository,
    val themeRepository: ThemeRepository = InMemoryThemeRepository(),
    val privacyController: PrivacyController,
    val languageEngines: Map<LanguageId, LanguageEngine> = LanguageId.entries.associateWith {
        LanguagePackRegistry.createEngine(it)
    }
)
