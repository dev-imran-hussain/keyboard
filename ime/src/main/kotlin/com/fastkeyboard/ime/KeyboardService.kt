package com.fastkeyboard.ime

import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.UserManager
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import com.fastkeyboard.core.model.BuiltInThemes
import com.fastkeyboard.core.model.FontOption
import com.fastkeyboard.core.model.KeyCode
import com.fastkeyboard.core.model.KeyType
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.SuggestionChip
import com.fastkeyboard.core.model.ThemeConfig
import com.fastkeyboard.core.model.ThemeType
import com.fastkeyboard.core.state.KeyboardStateMachine
import com.fastkeyboard.data.coroutines.DefaultDispatcherProvider
import com.fastkeyboard.data.preferences.DataStoreSettingsRepository
import com.fastkeyboard.data.preferences.InMemorySettingsRepository
import com.fastkeyboard.data.themes.RoomThemeRepository
import com.fastkeyboard.ime.feedback.FeedbackController
import com.fastkeyboard.ime.input.AndroidInputController
import com.fastkeyboard.ime.layout.KeyboardLayoutManager
import com.fastkeyboard.ime.layout.PositionedKey
import com.fastkeyboard.ime.touch.TouchCallbacks
import com.fastkeyboard.ime.view.KeyboardView
import com.fastkeyboard.ime.view.ToolbarSuggestionView
import com.fastkeyboard.language.EnglishBasicEngine
import com.fastkeyboard.language.HinglishEngine
import com.fastkeyboard.language.LanguageEngine
import com.fastkeyboard.language.LanguageInputResult
import com.fastkeyboard.privacy.DefaultPrivacyController
import com.fastkeyboard.privacy.SensitiveFieldDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Primary Android InputMethodService entry point.
 * Separates Fast-Path key commits/rendering from the cancellable asynchronous
 * Intelligence Path and off-thread theme asset loading.
 */
class KeyboardService : InputMethodService(), TouchCallbacks {

    private lateinit var deps: ImeDependencies
    private lateinit var inputController: AndroidInputController
    private lateinit var feedbackController: FeedbackController
    private lateinit var stateMachine: KeyboardStateMachine

    private var rootContainer: LinearLayout? = null
    private var toolbarView: ToolbarSuggestionView? = null
    private var keyboardView: KeyboardView? = null
    private var serviceScope: CoroutineScope? = null
    private var suggestionJob: Job? = null
    private var themeLoadJob: Job? = null

    private var activeAlternateOptions: List<String> = emptyList()
    private var selectedAlternateIndex: Int = 0
    private var latestSuggestions: List<SuggestionChip> = emptyList()

    private var cachedBitmapPath: String? = null
    private var cachedBackgroundBitmap: Bitmap? = null
    private var cachedFontKey: String? = null
    private var cachedTypeface: Typeface? = null

    override fun onCreate() {
        super.onCreate()
        deps = resolveDependencies()
        inputController = AndroidInputController { this }
        feedbackController = FeedbackController(this)
        stateMachine = KeyboardStateMachine()
    }

    override fun onCreateInputView(): View {
        val toolbar = ToolbarSuggestionView(
            context = this,
            onLanguageCycleClick = { cycleLanguage() },
            onOpenThemesClick = { openThemeGallery() },
            onSuggestionClick = { chip -> applySuggestionChip(chip) }
        )
        val kbView = KeyboardView(
            context = this,
            layoutManager = KeyboardLayoutManager(),
            callbacks = this
        )
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                toolbar,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                kbView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        toolbarView = toolbar
        keyboardView = kbView
        rootContainer = container
        kbView.updatePreferences(deps.settingsRepository.settings.value.typing)

        serviceScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + deps.dispatchers.mainImmediate)
        serviceScope = scope

        scope.launch {
            stateMachine.state.collectLatest { state ->
                keyboardView?.updateState(state)
                toolbarView?.updateToolbar(
                    newLanguage = state.activeLanguage,
                    newSuggestions = latestSuggestions,
                    passwordField = state.isPasswordField,
                    incognito = state.isIncognito
                )
            }
        }
        scope.launch {
            combine(
                deps.settingsRepository.settings,
                deps.themeRepository.themes
            ) { settings, _ ->
                settings to deps.themeRepository.getThemeOrDefault(settings.activeThemeId)
            }.collectLatest { (settings, theme) ->
                keyboardView?.updatePreferences(settings.typing)
                (deps.languageEngines[LanguageId.HINGLISH] as? HinglishEngine)?.autoConvertOnSpace =
                    settings.hinglishAutoConvertOnSpace
                if (stateMachine.state.value.activeLanguage != settings.activeLanguage) {
                    stateMachine.setLanguage(settings.activeLanguage)
                }
                applyThemeAsync(theme, settings.rgbAnimationsEnabled)
            }
        }
        return container
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        applyEditorPolicy(attribute)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (isUserUnlockedSafe()) {
            (deps.settingsRepository as? DataStoreSettingsRepository)?.ensureHydrated()
            (deps.themeRepository as? RoomThemeRepository)?.ensureHydrated()
        }
        applyEditorPolicy(info)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        val currentComposing = stateMachine.state.value.composingWord
        if (currentComposing.isNotEmpty() &&
            ((candidatesStart == -1 && candidatesEnd == -1) ||
                newSelStart < candidatesStart || newSelEnd > candidatesEnd)
        ) {
            clearComposingState()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        activeAlternateOptions = emptyList()
        clearComposingState()
        keyboardView?.resetTouches()
        stateMachine.onFinishSession()
        activeEngine().resetComposition()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.dismissPopups()
        keyboardView?.requestLayout()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            releaseCachedBitmap()
        }
    }

    override fun onDestroy() {
        suggestionJob?.cancel()
        themeLoadJob?.cancel()
        serviceScope?.cancel()
        serviceScope = null
        toolbarView = null
        keyboardView?.dismissPopups()
        keyboardView = null
        rootContainer = null
        releaseCachedBitmap()
        super.onDestroy()
    }

    override fun onKeyDownVisual(key: PositionedKey) {
        val typing = deps.settingsRepository.settings.value.typing
        feedbackController.performHaptic(typing.hapticEnabled, typing.hapticIntensity)
        feedbackController.performKeySound(typing.soundEnabled, typing.soundVolume, key.spec.isFunctional)

        if (key.spec.type == KeyType.CHARACTER) {
            val state = stateMachine.state.value
            val label = if (state.isUppercaseActive) key.spec.shiftedLabel else key.spec.primaryLabel
            keyboardView?.showKeyPreview(key, label)
        } else {
            keyboardView?.dismissPopups()
        }
    }

    override fun onKeyCommit(key: PositionedKey) {
        val currentState = stateMachine.state.value
        val spec = key.spec
        when (spec.type) {
            KeyType.CHARACTER -> {
                val text = if (currentState.isUppercaseActive) spec.shiftedLabel else spec.primaryLabel
                val engine = activeEngine()
                val precedingChar = if (currentState.activeLanguage == LanguageId.HINDI) {
                    val before = inputController.getTextBeforeCursor(2)
                    if (before.isEmpty()) null else before[before.length - 1]
                } else {
                    null
                }

                val result = if (currentState.isPasswordField) {
                    LanguageInputResult(commitText = text)
                } else {
                    engine.processCharacter(text, currentState.composingWord, precedingChar)
                }

                val composing = result.composingText
                val committed = result.commitText
                when {
                    result.isComposingActive && composing != null -> {
                        inputController.setComposingText(composing, 1)
                        stateMachine.updateComposingWord(composing)
                        requestSuggestionsAsync(composing)
                    }
                    committed != null -> {
                        if (currentState.composingWord.isNotEmpty() && !currentState.isPasswordField) {
                            commitPendingHinglishBeforeDelimiter(committed)
                        } else {
                            inputController.commitText(committed, 1)
                        }
                        clearComposingState()
                    }
                }

                val isLetter = spec.primaryLabel.length == 1 && spec.primaryLabel[0].isLetter()
                stateMachine.onCharacterCommitted(isLetter)
            }

            KeyType.SPACE -> {
                if (currentState.composingWord.isNotEmpty()) {
                    commitPendingHinglishBeforeDelimiter(" ")
                    clearComposingState()
                } else {
                    inputController.commitText(" ", 1)
                }
                stateMachine.onCharacterCommitted(isLetter = false)
            }

            KeyType.BACKSPACE -> {
                handleBackspace()
            }

            KeyType.SHIFT -> {
                stateMachine.onShiftTap(System.currentTimeMillis())
            }

            KeyType.ENTER -> {
                if (currentState.composingWord.isNotEmpty()) {
                    commitPendingHinglishBeforeDelimiter("")
                    clearComposingState()
                }
                inputController.sendEnterKey()
            }

            KeyType.MODE_SWITCH -> {
                when (spec.code) {
                    KeyCode.MODE_SYMBOLS,
                    KeyCode.MODE_ALPHA -> stateMachine.toggleSymbolsMode()
                    KeyCode.MODE_SYMBOLS_ALT -> stateMachine.toggleSymbolsAltPage()
                }
            }

            KeyType.LANGUAGE_SWITCH -> {
                cycleLanguage()
            }
        }
    }

    override fun onKeyLongPress(key: PositionedKey): Boolean {
        if (key.spec.type == KeyType.SHIFT) {
            stateMachine.onShiftLongPress()
            return false
        }
        if (key.spec.type == KeyType.LANGUAGE_SWITCH) {
            cycleLanguage()
            return false
        }
        val state = stateMachine.state.value
        val alternates = if (state.isUppercaseActive && key.spec.shiftedAlternates.isNotEmpty()) {
            key.spec.shiftedAlternates
        } else {
            key.spec.alternates
        }
        if (alternates.isEmpty()) return false

        activeAlternateOptions = alternates
        selectedAlternateIndex = 0
        keyboardView?.showAlternatesPopup(key, alternates)
        return true
    }

    override fun onAlternateDrag(pointerXInView: Float) {
        val view = keyboardView ?: return
        selectedAlternateIndex = view.updateAlternateSelection(pointerXInView)
    }

    override fun onAlternateCommit(key: PositionedKey) {
        val chosen = activeAlternateOptions.getOrNull(selectedAlternateIndex)
        activeAlternateOptions = emptyList()
        selectedAlternateIndex = 0
        keyboardView?.dismissPopups()
        if (chosen != null) {
            val state = stateMachine.state.value
            if (state.composingWord.isNotEmpty()) {
                inputController.finishComposingText()
                clearComposingState()
            }
            val precedingChar = if (state.activeLanguage == LanguageId.HINDI) {
                val before = inputController.getTextBeforeCursor(2)
                if (before.isEmpty()) null else before[before.length - 1]
            } else {
                null
            }
            val result = activeEngine().processCharacter(chosen, "", precedingChar)
            result.commitText?.let { inputController.commitText(it, 1) }
            val isLetter = chosen.length == 1 && chosen[0].isLetter()
            stateMachine.onCharacterCommitted(isLetter)
        }
    }

    override fun onPopupDismiss() {
        activeAlternateOptions = emptyList()
        keyboardView?.dismissPopups()
    }

    override fun onBackspaceRepeat() {
        val typing = deps.settingsRepository.settings.value.typing
        feedbackController.performHaptic(typing.hapticEnabled, typing.hapticIntensity, baseDurationMs = 8L)
        handleBackspace()
    }

    override fun onPressedKeysChanged(pressedIds: Set<String>) {
        keyboardView?.updatePressedKeys(pressedIds)
    }

    private fun applyThemeAsync(theme: ThemeConfig, rgbAnimationsEnabled: Boolean) {
        themeLoadJob?.cancel()
        val scope = serviceScope ?: return
        themeLoadJob = scope.launch {
            val resolvedBgPath = if (theme.type == ThemeType.CUSTOM_PHOTO) {
                deps.themeRepository.resolveBackgroundPath(theme.backgroundPath)
            } else {
                null
            }
            val resolvedFontPath = deps.themeRepository.resolveFontPath(theme.customFontPath)

            val (bitmap, typeface, fallbackToDefault) = withContext(deps.dispatchers.io) {
                val bmp = loadCachedBitmap(resolvedBgPath)
                val customMissing = theme.type == ThemeType.CUSTOM_PHOTO && bmp == null
                val tf = loadCachedTypeface(theme.fontName, resolvedFontPath)
                Triple(bmp, tf, customMissing)
            }

            val finalTheme = if (fallbackToDefault) BuiltInThemes.Dark else theme
            val tokens = finalTheme.toTokens()
            keyboardView?.applyTheme(tokens, bitmap, typeface, rgbAnimationsEnabled)
            toolbarView?.applyTheme(tokens, typeface)
        }
    }

    private fun loadCachedBitmap(absolutePath: String?): Bitmap? {
        if (absolutePath.isNullOrBlank()) {
            releaseCachedBitmap()
            return null
        }
        val existing = cachedBackgroundBitmap
        if (cachedBitmapPath == absolutePath && existing != null && !existing.isRecycled) {
            return existing
        }
        val decoded = runCatching { BitmapFactory.decodeFile(absolutePath) }.getOrNull()
        releaseCachedBitmap()
        if (decoded != null) {
            cachedBitmapPath = absolutePath
            cachedBackgroundBitmap = decoded
        }
        return decoded
    }

    private fun releaseCachedBitmap() {
        cachedBitmapPath = null
        val old = cachedBackgroundBitmap
        cachedBackgroundBitmap = null
        if (old != null && !old.isRecycled) {
            old.recycle()
        }
    }

    private fun loadCachedTypeface(fontName: String?, customFontPath: String?): Typeface {
        val key = "${fontName.orEmpty()}|${customFontPath.orEmpty()}"
        cachedTypeface?.let {
            if (cachedFontKey == key) return it
        }
        val tf = when (fontName) {
            FontOption.MEDIUM.id -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            FontOption.SERIF.id -> Typeface.SERIF
            FontOption.MONOSPACE.id -> Typeface.MONOSPACE
            FontOption.CUSTOM.id -> {
                if (!customFontPath.isNullOrBlank()) {
                    runCatching { Typeface.createFromFile(customFontPath) }.getOrDefault(Typeface.DEFAULT)
                } else {
                    Typeface.DEFAULT
                }
            }
            else -> Typeface.DEFAULT
        }
        cachedFontKey = key
        cachedTypeface = tf
        return tf
    }

    private fun openThemeGallery() {
        val intent = Intent().apply {
            setClassName(packageName, "com.fastkeyboard.ui.SettingsActivity")
            putExtra(EXTRA_START_TAB, "themes")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(intent) }
    }

    private fun handleBackspace() {
        val currentComposing = stateMachine.state.value.composingWord
        if (currentComposing.isNotEmpty()) {
            val backResult = activeEngine().processBackspace(currentComposing)
            if (backResult.handled) {
                val next = backResult.composingText.orEmpty()
                if (next.isEmpty()) {
                    inputController.setComposingText("", 1)
                    inputController.finishComposingText()
                    clearComposingState()
                } else {
                    inputController.setComposingText(next, 1)
                    stateMachine.updateComposingWord(next)
                    requestSuggestionsAsync(next)
                }
                return
            }
        }
        inputController.deleteBeforeCursor(1)
        stateMachine.onBackspace()
    }

    private fun commitPendingHinglishBeforeDelimiter(delimiterAndComposing: String) {
        val currentState = stateMachine.state.value
        val composing = currentState.composingWord
        val settings = deps.settingsRepository.settings.value
        val delimiter = if (delimiterAndComposing.startsWith(composing)) {
            delimiterAndComposing.removePrefix(composing)
        } else {
            delimiterAndComposing
        }

        val chosen = if (
            currentState.activeLanguage == LanguageId.HINGLISH &&
            settings.hinglishAutoConvertOnSpace &&
            !currentState.isPasswordField
        ) {
            latestSuggestions
                .firstOrNull { it.sourceComposing == composing && it.isTransliteration }
                ?.text ?: composing
        } else {
            composing
        }
        inputController.commitText(chosen + delimiter, 1)
    }

    private fun applySuggestionChip(chip: SuggestionChip) {
        val state = stateMachine.state.value
        if (state.isPasswordField) return
        inputController.commitText("${chip.text} ", 1)
        clearComposingState()
    }

    private fun requestSuggestionsAsync(composing: String) {
        suggestionJob?.cancel()
        val state = stateMachine.state.value
        if (state.isPasswordField || composing.isBlank()) {
            latestSuggestions = emptyList()
            updateToolbarNow()
            return
        }
        val expectedRevision = stateMachine.currentRevision
        val engine = activeEngine()
        val scope = serviceScope ?: return

        suggestionJob = scope.launch {
            val chips = withContext(deps.dispatchers.default) {
                engine.getSuggestions(composing, maxResults = 3)
            }
            if (stateMachine.currentRevision == expectedRevision) {
                latestSuggestions = chips
                updateToolbarNow()
            }
        }
    }

    private fun clearComposingState() {
        suggestionJob?.cancel()
        latestSuggestions = emptyList()
        if (stateMachine.state.value.composingWord.isNotEmpty()) {
            stateMachine.updateComposingWord("")
        }
        updateToolbarNow()
    }

    private fun cycleLanguage() {
        val currentState = stateMachine.state.value
        if (currentState.composingWord.isNotEmpty()) {
            inputController.finishComposingText()
            clearComposingState()
        }
        val enabled = deps.settingsRepository.settings.value.enabledLanguages
        if (enabled.size <= 1) return
        val currentIdx = enabled.indexOf(currentState.activeLanguage)
        val nextLang = enabled[(currentIdx + 1) % enabled.size]

        deps.settingsRepository.update { settings ->
            settings.copy(language = settings.language.copy(activeLanguage = nextLang))
        }
        stateMachine.setLanguage(nextLang)
    }

    private fun updateToolbarNow() {
        val state = stateMachine.state.value
        toolbarView?.updateToolbar(
            newLanguage = state.activeLanguage,
            newSuggestions = latestSuggestions,
            passwordField = state.isPasswordField,
            incognito = state.isIncognito
        )
    }

    private fun activeEngine(): LanguageEngine {
        val lang = stateMachine.state.value.activeLanguage
        return deps.languageEngines[lang] ?: EnglishBasicEngine()
    }

    private fun applyEditorPolicy(info: EditorInfo?) {
        val snapshot = SensitiveFieldDetector.toEditorSnapshot(info)
        val policy = deps.privacyController.evaluateEditor(snapshot)
        val isUnlocked = isUserUnlockedSafe()
        val settings = deps.settingsRepository.settings.value
        val incognito = if (isUnlocked) {
            settings.incognitoMode || policy.isIncognitoEnabled
        } else {
            true
        }
        val persistedLanguage = if (isUnlocked) settings.activeLanguage else LanguageId.ENGLISH
        if (stateMachine.state.value.activeLanguage != persistedLanguage) {
            stateMachine.setLanguage(persistedLanguage)
        }
        clearComposingState()
        stateMachine.onStartSession(
            editorAction = snapshot.actionType,
            isPasswordField = policy.isPasswordOrSensitive,
            isIncognito = incognito
        )
    }

    private fun isUserUnlockedSafe(): Boolean {
        val um = getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }

    private fun resolveDependencies(): ImeDependencies {
        val app = applicationContext
        if (app is ImeDependenciesProvider) {
            return app.provideImeDependencies()
        }
        return ImeDependencies(
            dispatchers = DefaultDispatcherProvider(),
            settingsRepository = InMemorySettingsRepository(),
            privacyController = DefaultPrivacyController()
        )
    }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
    }
}
