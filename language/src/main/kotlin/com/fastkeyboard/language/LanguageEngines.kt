package com.fastkeyboard.language

import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.SuggestionChip

/**
 * Standard English input engine.
 */
class EnglishBasicEngine : LanguageEngine {
    override val languageId: LanguageId = LanguageId.ENGLISH

    override fun getSupportedLanguages(): List<LanguagePackDescriptor> =
        LanguagePackRegistry.descriptors

    override fun processCharacter(
        charSequence: CharSequence,
        currentComposing: String,
        precedingChar: Char?
    ): LanguageInputResult {
        return LanguageInputResult(
            commitText = charSequence.toString(),
            composingText = null,
            isComposingActive = false,
            handled = true
        )
    }

    override fun processBackspace(currentComposing: String): LanguageInputResult {
        return LanguageInputResult(handled = false)
    }

    override suspend fun getSuggestions(
        composingWord: String,
        maxResults: Int
    ): List<SuggestionChip> = emptyList()

    override fun resetComposition() = Unit
}

/**
 * Devanagari Hindi input engine using DevanagariUnicodeComposer.
 */
class HindiEngine(
    private val composer: UnicodeComposer = DevanagariUnicodeComposer()
) : LanguageEngine {
    override val languageId: LanguageId = LanguageId.HINDI

    override fun getSupportedLanguages(): List<LanguagePackDescriptor> =
        LanguagePackRegistry.descriptors

    override fun processCharacter(
        charSequence: CharSequence,
        currentComposing: String,
        precedingChar: Char?
    ): LanguageInputResult {
        val composed = composer.compose(precedingChar, charSequence)
        return LanguageInputResult(
            commitText = composed,
            composingText = null,
            isComposingActive = false,
            handled = true
        )
    }

    override fun processBackspace(currentComposing: String): LanguageInputResult {
        // Devanagari deletion is codepoint-safe at the InputConnection level so users can
        // remove mistyped vowel matras or viramas without losing the base consonant.
        return LanguageInputResult(handled = false)
    }

    override suspend fun getSuggestions(
        composingWord: String,
        maxResults: Int
    ): List<SuggestionChip> = emptyList()

    override fun resetComposition() = Unit
}

/**
 * Bilingual Hinglish input engine: maintains a live Roman composing token while
 * offering non-blocking offline Devanagari transliteration candidates.
 */
class HinglishEngine(
    private val transliterator: TransliterationEngine = OfflineTransliterationEngine(),
    var autoConvertOnSpace: Boolean = false
) : LanguageEngine {
    override val languageId: LanguageId = LanguageId.HINGLISH

    override fun getSupportedLanguages(): List<LanguagePackDescriptor> =
        LanguagePackRegistry.descriptors

    override fun processCharacter(
        charSequence: CharSequence,
        currentComposing: String,
        precedingChar: Char?
    ): LanguageInputResult {
        val incoming = charSequence.toString()
        val isAsciiLetter = incoming.length == 1 && (incoming[0] in 'a'..'z' || incoming[0] in 'A'..'Z')
        return if (isAsciiLetter) {
            val nextComposing = currentComposing + incoming
            LanguageInputResult(
                commitText = null,
                composingText = nextComposing,
                isComposingActive = true,
                handled = true
            )
        } else {
            val commit = if (currentComposing.isNotEmpty()) currentComposing + incoming else incoming
            LanguageInputResult(
                commitText = commit,
                composingText = null,
                isComposingActive = false,
                handled = true
            )
        }
    }

    override fun processBackspace(currentComposing: String): LanguageInputResult {
        if (currentComposing.isEmpty()) {
            return LanguageInputResult(handled = false)
        }
        val next = currentComposing.dropLast(1)
        return LanguageInputResult(
            commitText = null,
            composingText = next,
            isComposingActive = next.isNotEmpty(),
            handled = true
        )
    }

    override suspend fun getSuggestions(
        composingWord: String,
        maxResults: Int
    ): List<SuggestionChip> {
        if (composingWord.isBlank()) return emptyList()
        val transliterations = transliterator.transliterate(
            romanWord = composingWord,
            maxCandidates = (maxResults - 1).coerceAtLeast(1)
        )
        val rawChip = SuggestionChip(
            text = composingWord,
            sourceComposing = composingWord,
            isTransliteration = false,
            isPrimary = !autoConvertOnSpace
        )
        val devanagariChips = transliterations.mapIndexed { idx, candidate ->
            SuggestionChip(
                text = candidate.text,
                sourceComposing = composingWord,
                isTransliteration = true,
                isPrimary = autoConvertOnSpace && idx == 0
            )
        }

        return if (autoConvertOnSpace) {
            (devanagariChips + rawChip).take(maxResults)
        } else {
            (listOf(rawChip) + devanagariChips).take(maxResults)
        }
    }

    override fun resetComposition() = Unit
}

/**
 * Modular Language Pack registry. Future regional packs register here once their
 * layout, Unicode composer, dictionary, and tests are implemented.
 */
object LanguagePackRegistry {
    val descriptors: List<LanguagePackDescriptor> = listOf(
        LanguagePackDescriptor(
            id = LanguageId.ENGLISH,
            nativeName = "English",
            englishName = "English",
            isSupported = true
        ),
        LanguagePackDescriptor(
            id = LanguageId.HINDI,
            nativeName = "हिन्दी",
            englishName = "Hindi (Devanagari)",
            isSupported = true
        ),
        LanguagePackDescriptor(
            id = LanguageId.HINGLISH,
            nativeName = "Hinglish",
            englishName = "Hinglish (Latin -> Devanagari)",
            isSupported = true
        )
    )

    fun createEngine(id: LanguageId, autoConvertOnSpace: Boolean = false): LanguageEngine {
        return when (id) {
            LanguageId.ENGLISH -> EnglishBasicEngine()
            LanguageId.HINDI -> HindiEngine()
            LanguageId.HINGLISH -> HinglishEngine(autoConvertOnSpace = autoConvertOnSpace)
        }
    }
}
