package com.fastkeyboard.language

import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.SuggestionChip

data class LanguagePackDescriptor(
    val id: LanguageId,
    val nativeName: String,
    val englishName: String,
    val isSupported: Boolean
)

data class LanguageInputResult(
    val commitText: String? = null,
    val composingText: String? = null,
    val isComposingActive: Boolean = false,
    val handled: Boolean = true
)

data class TransliterationCandidate(
    val text: String,
    val score: Float
)

/**
 * Modular language contract implemented independently per language pack.
 * Fast-Path character methods must remain synchronous and allocation-light;
 * suggestion/transliteration methods execute asynchronously off the main thread.
 */
interface LanguageEngine {
    val languageId: LanguageId
    fun getSupportedLanguages(): List<LanguagePackDescriptor>
    fun processCharacter(
        charSequence: CharSequence,
        currentComposing: String,
        precedingChar: Char? = null
    ): LanguageInputResult

    fun processBackspace(currentComposing: String): LanguageInputResult
    suspend fun getSuggestions(
        composingWord: String,
        maxResults: Int = 3
    ): List<SuggestionChip>

    fun resetComposition()
}

interface TransliterationEngine {
    suspend fun transliterate(
        romanWord: String,
        maxCandidates: Int = 3
    ): List<TransliterationCandidate>
}

interface UnicodeComposer {
    fun compose(precedingChar: Char?, incoming: CharSequence): String
    fun decomposeLastCodePoint(text: String): String
    fun normalizeNfc(input: String): String
    fun graphemeClusters(text: String): List<String>
}
