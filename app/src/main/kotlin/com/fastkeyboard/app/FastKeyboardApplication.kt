package com.fastkeyboard.app

import android.app.Application
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.data.coroutines.DefaultDispatcherProvider
import com.fastkeyboard.data.database.AppDatabase
import com.fastkeyboard.data.preferences.DataStoreSettingsRepository
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.profiles.ProfileRepository
import com.fastkeyboard.data.profiles.RoomProfileRepository
import com.fastkeyboard.data.themes.RoomThemeRepository
import com.fastkeyboard.data.themes.ThemeAssetStorage
import com.fastkeyboard.data.themes.ThemeRepository
import com.fastkeyboard.ime.ImeDependencies
import com.fastkeyboard.ime.ImeDependenciesProvider
import com.fastkeyboard.language.LanguagePackRegistry
import com.fastkeyboard.privacy.DefaultPrivacyController
import com.fastkeyboard.ui.SettingsDependencies
import com.fastkeyboard.ui.SettingsDependenciesProvider

/**
 * Application composition root wiring shared module singletons lazily without
 * annotation-processing or reflection overhead during IME cold starts.
 */
class FastKeyboardApplication : Application(), ImeDependenciesProvider, SettingsDependenciesProvider {

    private val dispatchers by lazy { DefaultDispatcherProvider() }
    private val database by lazy { AppDatabase.create(this) }
    private val themeAssetStorage by lazy { ThemeAssetStorage(this, dispatchers) }
    private val settingsRepository by lazy { DataStoreSettingsRepository(this, dispatchers) }
    private val themeRepository by lazy {
        RoomThemeRepository(
            context = this,
            databaseProvider = { database },
            assetStorage = themeAssetStorage,
            dispatchers = dispatchers
        )
    }
    private val profileRepository by lazy {
        RoomProfileRepository(
            context = this,
            databaseProvider = { database },
            settingsRepository = settingsRepository,
            dispatchers = dispatchers
        )
    }
    private val privacyController by lazy { DefaultPrivacyController() }
    private val languageEngines by lazy {
        LanguageId.entries.associateWith { LanguagePackRegistry.createEngine(it) }
    }

    override fun provideImeDependencies(): ImeDependencies {
        return ImeDependencies(
            dispatchers = dispatchers,
            settingsRepository = settingsRepository,
            themeRepository = themeRepository,
            privacyController = privacyController,
            languageEngines = languageEngines
        )
    }

    override fun provideSettingsDependencies(): SettingsDependencies {
        return SettingsDependencies(
            settingsRepository = settingsRepository,
            themeRepository = themeRepository,
            profileRepository = profileRepository
        )
    }
}
