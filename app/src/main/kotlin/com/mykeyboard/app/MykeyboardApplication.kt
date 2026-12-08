package com.mykeyboard.app

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.data.clipboard.RoomClipboardRepository
import com.mykeyboard.data.coroutines.DefaultDispatcherProvider
import com.mykeyboard.data.database.AppDatabase
import com.mykeyboard.data.models.RoomModelRepository
import com.mykeyboard.data.preferences.DataStoreSettingsRepository
import com.mykeyboard.data.privacy.DataRetentionManager
import com.mykeyboard.data.productivity.RoomProductivityBundle
import com.mykeyboard.data.profiles.RoomProfileRepository
import com.mykeyboard.data.themes.RoomThemeRepository
import com.mykeyboard.data.themes.ThemeAssetStorage
import com.mykeyboard.ime.ImeDependencies
import com.mykeyboard.ime.ImeDependenciesProvider
import com.mykeyboard.intelligence.AndroidVoiceRecognitionEngine
import com.mykeyboard.intelligence.LiteRtModelManager
import com.mykeyboard.intelligence.LiteRtSummarizationEngine
import com.mykeyboard.intelligence.LocalPredictionEngine
import com.mykeyboard.intelligence.MlKitTranslationEngine
import com.mykeyboard.intelligence.OfflineGrammarAndSentenceEngine
import com.mykeyboard.intelligence.SymSpellChecker
import com.mykeyboard.language.LanguagePackRegistry
import com.mykeyboard.privacy.DefaultPrivacyController
import com.mykeyboard.ui.SettingsDependencies
import com.mykeyboard.ui.SettingsDependenciesProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application composition root wiring shared module singletons lazily without
 * annotation-processing or reflection overhead during IME cold starts.
 */
class MykeyboardApplication : Application(), ImeDependenciesProvider, SettingsDependenciesProvider {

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
            emojiUsageRepository = productivityBundle.emojiUsageRepository,
            modelRepository = modelRepository,
            modelManager = liteRtModelManager,
            translationEngine = translationEngine,
            voiceRecognitionEngine = voiceRecognitionEngine
        )
    }
}
