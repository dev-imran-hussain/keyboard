package com.mykeyboard.ime

import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LocalGifItem
import com.mykeyboard.data.clipboard.ClipboardRepository
import com.mykeyboard.data.clipboard.InMemoryClipboardRepository
import com.mykeyboard.data.preferences.SettingsRepository
import com.mykeyboard.data.productivity.EmojiUsageRepository
import com.mykeyboard.data.productivity.InMemoryEmojiUsageRepository
import com.mykeyboard.data.productivity.InMemoryQuickContactRepository
import com.mykeyboard.data.productivity.InMemoryShortcutRepository
import com.mykeyboard.data.productivity.InMemorySnippetRepository
import com.mykeyboard.data.productivity.LocalGifRepository
import com.mykeyboard.data.productivity.QuickContactRepository
import com.mykeyboard.data.productivity.ShortcutRepository
import com.mykeyboard.data.productivity.SnippetRepository
import com.mykeyboard.data.themes.InMemoryThemeRepository
import com.mykeyboard.data.themes.ThemeRepository
import com.mykeyboard.intelligence.GrammarEngine
import com.mykeyboard.intelligence.LocalPredictionEngine
import com.mykeyboard.intelligence.MlKitTranslationEngine
import com.mykeyboard.intelligence.ModelManager
import com.mykeyboard.intelligence.OfflineGrammarAndSentenceEngine
import com.mykeyboard.intelligence.PredictionEngine
import com.mykeyboard.intelligence.SentenceCorrectionEngine
import com.mykeyboard.intelligence.SpellChecker
import com.mykeyboard.intelligence.SummarizationEngine
import com.mykeyboard.intelligence.SymSpellChecker
import com.mykeyboard.intelligence.TranslationEngine
import com.mykeyboard.intelligence.VoiceRecognitionEngine
import com.mykeyboard.language.LanguageEngine
import com.mykeyboard.language.LanguagePackRegistry
import com.mykeyboard.privacy.PrivacyController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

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
    val clipboardRepository: ClipboardRepository = InMemoryClipboardRepository(settingsRepository),
    val snippetRepository: SnippetRepository,
    val shortcutRepository: ShortcutRepository,
    val quickContactRepository: QuickContactRepository,
    val localGifRepository: LocalGifRepository,
    val emojiUsageRepository: EmojiUsageRepository,
    val predictionEngine: PredictionEngine = LocalPredictionEngine(),
    val spellChecker: SpellChecker = SymSpellChecker(),
    val grammarEngine: GrammarEngine = OfflineGrammarAndSentenceEngine(),
    val sentenceCorrectionEngine: SentenceCorrectionEngine = OfflineGrammarAndSentenceEngine(),
    val summarizationEngine: SummarizationEngine? = null,
    val translationEngine: TranslationEngine = MlKitTranslationEngine(),
    val voiceRecognitionEngine: VoiceRecognitionEngine? = null,
    val modelManager: ModelManager? = null,
    val privacyController: PrivacyController,
    val onUserUnlocked: () -> Unit = {},
    val languageEngines: Map<LanguageId, LanguageEngine> = LanguageId.entries.associateWith {
        LanguagePackRegistry.createEngine(it)
    }
) {
    companion object {
        fun fallback(
            dispatchers: DispatcherProvider,
            settingsRepository: SettingsRepository,
            privacyController: PrivacyController
        ): ImeDependencies {
            val snippetRepo = InMemorySnippetRepository()
            val shortcutRepo = InMemoryShortcutRepository()
            val contactRepo = InMemoryQuickContactRepository()
            val emojiRepo = InMemoryEmojiUsageRepository()
            val emptyGifs = object : LocalGifRepository {
                override val gifs: StateFlow<List<LocalGifItem>> = MutableStateFlow(emptyList())
                override suspend fun importGif(sourceUri: android.net.Uri, customName: String?) =
                    Result.failure<LocalGifItem>(UnsupportedOperationException())
                override suspend fun deleteGif(id: Long) = Unit
                override fun resolveGifFile(relativePath: String): File? = null
            }
            return ImeDependencies(
                dispatchers = dispatchers,
                settingsRepository = settingsRepository,
                themeRepository = InMemoryThemeRepository(),
                clipboardRepository = InMemoryClipboardRepository(settingsRepository),
                snippetRepository = snippetRepo,
                shortcutRepository = shortcutRepo,
                quickContactRepository = contactRepo,
                localGifRepository = emptyGifs,
                emojiUsageRepository = emojiRepo,
                privacyController = privacyController
            )
        }
    }
}
