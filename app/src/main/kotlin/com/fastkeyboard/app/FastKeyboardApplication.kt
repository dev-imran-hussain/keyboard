package com.fastkeyboard.app

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.data.clipboard.RoomClipboardRepository
import com.fastkeyboard.data.coroutines.DefaultDispatcherProvider
import com.fastkeyboard.data.database.AppDatabase
import com.fastkeyboard.data.models.RoomModelRepository
import com.fastkeyboard.data.preferences.DataStoreSettingsRepository
import com.fastkeyboard.data.privacy.DataRetentionManager
import com.fastkeyboard.data.productivity.RoomProductivityBundle
import com.fastkeyboard.data.profiles.RoomProfileRepository
import com.fastkeyboard.data.themes.RoomThemeRepository
import com.fastkeyboard.data.themes.ThemeAssetStorage
import com.fastkeyboard.ime.ImeDependencies
import com.fastkeyboard.ime.ImeDependenciesProvider
import com.fastkeyboard.intelligence.AndroidVoiceRecognitionEngine
import com.fastkeyboard.intelligence.LiteRtModelManager
import com.fastkeyboard.intelligence.LiteRtSummarizationEngine
import com.fastkeyboard.intelligence.LocalPredictionEngine
import com.fastkeyboard.intelligence.MlKitTranslationEngine
import com.fastkeyboard.intelligence.OfflineGrammarAndSentenceEngine
import com.fastkeyboard.intelligence.SymSpellChecker
import com.fastkeyboard.language.LanguagePackRegistry
import com.fastkeyboard.privacy.DefaultPrivacyController
import com.fastkeyboard.ui.SettingsDependencies
import com.fastkeyboard.ui.SettingsDependenciesProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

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
    private val clipboardRepository by lazy {
        RoomClipboardRepository(
            context = this,
            databaseProvider = { database },
            settingsRepository = settingsRepository,
            dispatchers = dispatchers
        )
    }
    private val productivityBundle by lazy {
        RoomProductivityBundle(
            context = this,
            databaseProvider = { database },
            dispatchers = dispatchers
        )
    }
    private val modelRepository by lazy {
        RoomModelRepository(
            context = this,
            databaseProvider = { database },
            dispatchers = dispatchers
        )
    }
    private val liteRtModelManager by lazy {
        LiteRtModelManager(this, modelRepository, dispatchers)
    }
    private val predictionEngine by lazy { LocalPredictionEngine() }
    private val spellChecker by lazy { SymSpellChecker() }
    private val grammarAndSentenceEngine by lazy { OfflineGrammarAndSentenceEngine() }
    private val summarizationEngine by lazy { LiteRtSummarizationEngine(liteRtModelManager) }
    private val translationEngine by lazy { MlKitTranslationEngine() }
    private val voiceRecognitionEngine by lazy { AndroidVoiceRecognitionEngine(this, dispatchers) }
    private val privacyController by lazy { DefaultPrivacyController() }
    private val dataRetentionManager by lazy { DataRetentionManager(clipboardRepository, dispatchers) }
    private val appScope by lazy { CoroutineScope(SupervisorJob() + dispatchers.io) }
    private val retentionEnforcedOnce = AtomicBoolean(false)
    private val languageEngines by lazy {
        LanguageId.entries.associateWith { LanguagePackRegistry.createEngine(it) }
    }

    override fun onCreate() {
        super.onCreate()
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggable) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectNetwork()
                    .detectCustomSlowCalls()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectActivityLeaks()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .penaltyLog()
                    .build()
            )
        }
    }

    override fun provideImeDependencies(): ImeDependencies {
        return ImeDependencies(
            dispatchers = dispatchers,
            settingsRepository = settingsRepository,
            themeRepository = themeRepository,
            clipboardRepository = clipboardRepository,
            snippetRepository = productivityBundle.snippetRepository,
            shortcutRepository = productivityBundle.shortcutRepository,
            quickContactRepository = productivityBundle.quickContactRepository,
            localGifRepository = productivityBundle.localGifRepository,
            emojiUsageRepository = productivityBundle.emojiUsageRepository,
            predictionEngine = predictionEngine,
            spellChecker = spellChecker,
            grammarEngine = grammarAndSentenceEngine,
            sentenceCorrectionEngine = grammarAndSentenceEngine,
            summarizationEngine = summarizationEngine,
            translationEngine = translationEngine,
            voiceRecognitionEngine = voiceRecognitionEngine,
            modelManager = liteRtModelManager,
            privacyController = privacyController,
            onUserUnlocked = {
                settingsRepository.ensureHydrated()
                themeRepository.ensureHydrated()
                profileRepository.ensureHydrated()
                productivityBundle.ensureHydrated()
                modelRepository.ensureHydrated()
                if (retentionEnforcedOnce.compareAndSet(false, true)) {
                    appScope.launch {
                        dataRetentionManager.enforceRetentionPolicies()
                    }
                }
            },
            languageEngines = languageEngines
        )
    }

    override fun provideSettingsDependencies(): SettingsDependencies {
        return SettingsDependencies(
            settingsRepository = settingsRepository,
            themeRepository = themeRepository,
            profileRepository = profileRepository,
            clipboardRepository = clipboardRepository,
            snippetRepository = productivityBundle.snippetRepository,
            shortcutRepository = productivityBundle.shortcutRepository,
            quickContactRepository = productivityBundle.quickContactRepository,
            localGifRepository = productivityBundle.localGifRepository,
            modelRepository = modelRepository,
            modelManager = liteRtModelManager,
            translationEngine = translationEngine,
            voiceRecognitionEngine = voiceRecognitionEngine
        )
    }
}
