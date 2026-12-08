package com.fastkeyboard.ime

import com.fastkeyboard.core.coroutines.DispatcherProvider
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LocalGifItem
import com.fastkeyboard.data.clipboard.ClipboardRepository
import com.fastkeyboard.data.clipboard.InMemoryClipboardRepository
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.productivity.EmojiUsageRepository
import com.fastkeyboard.data.productivity.InMemoryEmojiUsageRepository
import com.fastkeyboard.data.productivity.InMemoryQuickContactRepository
import com.fastkeyboard.data.productivity.InMemoryShortcutRepository
import com.fastkeyboard.data.productivity.InMemorySnippetRepository
import com.fastkeyboard.data.productivity.LocalGifRepository
import com.fastkeyboard.data.productivity.QuickContactRepository
import com.fastkeyboard.data.productivity.ShortcutRepository
import com.fastkeyboard.data.productivity.SnippetRepository
import com.fastkeyboard.data.themes.InMemoryThemeRepository
import com.fastkeyboard.data.themes.ThemeRepository
import com.fastkeyboard.intelligence.GrammarEngine
import com.fastkeyboard.intelligence.LocalPredictionEngine
import com.fastkeyboard.intelligence.MlKitTranslationEngine
import com.fastkeyboard.intelligence.ModelManager
import com.fastkeyboard.intelligence.OfflineGrammarAndSentenceEngine
import com.fastkeyboard.intelligence.PredictionEngine
import com.fastkeyboard.intelligence.SentenceCorrectionEngine
import com.fastkeyboard.intelligence.SpellChecker
import com.fastkeyboard.intelligence.SummarizationEngine
import com.fastkeyboard.intelligence.SymSpellChecker
import com.fastkeyboard.intelligence.TranslationEngine
import com.fastkeyboard.intelligence.VoiceRecognitionEngine
import com.fastkeyboard.language.LanguageEngine
import com.fastkeyboard.language.LanguagePackRegistry
import com.fastkeyboard.privacy.PrivacyController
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
