package com.fastkeyboard.ime

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.UserManager
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.fastkeyboard.intelligence.AiResult
import com.fastkeyboard.intelligence.UnavailabilityReason
import com.fastkeyboard.intelligence.VoiceState
import com.fastkeyboard.core.model.BuiltInThemes
import com.fastkeyboard.core.model.ClipboardItem
import com.fastkeyboard.core.model.CustomShortcutItem
import com.fastkeyboard.core.model.FontOption
import com.fastkeyboard.core.model.KeyCode
import com.fastkeyboard.core.model.KeyType
import com.fastkeyboard.core.model.KeyboardMode
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LocalGifItem
import com.fastkeyboard.core.model.PanelMode
import com.fastkeyboard.core.model.SuggestionChip
import com.fastkeyboard.core.model.ThemeConfig
import com.fastkeyboard.core.model.ThemeType
import com.fastkeyboard.core.state.KeyboardStateMachine
import com.fastkeyboard.data.clipboard.RoomClipboardRepository
import com.fastkeyboard.data.coroutines.DefaultDispatcherProvider
import com.fastkeyboard.data.preferences.DataStoreSettingsRepository
import com.fastkeyboard.data.preferences.InMemorySettingsRepository
import com.fastkeyboard.data.themes.RoomThemeRepository
import com.fastkeyboard.ime.clipboard.ClipboardMonitor
import com.fastkeyboard.ime.feedback.FeedbackController
import com.fastkeyboard.ime.input.AndroidInputController
import com.fastkeyboard.ime.layout.KeyboardLayoutManager
import com.fastkeyboard.ime.layout.PositionedKey
import com.fastkeyboard.ime.touch.TouchCallbacks
import com.fastkeyboard.ime.view.KeyboardView
import com.fastkeyboard.ime.view.ProductivityPanelHost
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
 * Intelligence Path, clipboard monitoring, and productivity panels.
 */
class KeyboardService : InputMethodService(), TouchCallbacks, ProductivityPanelHost.Callbacks {

    private lateinit var deps: ImeDependencies
    private lateinit var inputController: AndroidInputController
    private lateinit var feedbackController: FeedbackController
    private lateinit var stateMachine: KeyboardStateMachine
    private lateinit var clipboardMonitor: ClipboardMonitor

    private var rootContainer: LinearLayout? = null
    private var toolbarView: ToolbarSuggestionView? = null
    private var panelHost: ProductivityPanelHost? = null
    private var keyboardView: KeyboardView? = null
    private var serviceScope: CoroutineScope? = null
    private var suggestionJob: Job? = null
    private var themeLoadJob: Job? = null
    private var clipboardLoadJob: Job? = null
    private var aiAssistantJob: Job? = null
    private var voiceJob: Job? = null

    private var activeAlternateOptions: List<String> = emptyList()
    private var selectedAlternateIndex: Int = 0
    private var latestSuggestions: List<SuggestionChip> = emptyList()
    private var pendingShortcut: CustomShortcutItem? = null
    private var isVoiceListening: Boolean = false
    private var voiceLastPartial: String = ""
    private var aiPanelState: ProductivityPanelHost.AiPanelState = ProductivityPanelHost.AiPanelState()

    private var inlineSearchActive: Boolean = false
    private var inlineSearchQuery: String = ""
    private var clipboardPageLimit: Int = CLIPBOARD_PAGE_SIZE
    private var recentEmojisCache: List<String> = emptyList()
    private var frequentEmojisCache: List<String> = emptyList()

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
        clipboardMonitor = ClipboardMonitor(
            context = this,
            clipboardRepository = deps.clipboardRepository,
            privacyController = deps.privacyController,
            dispatchers = deps.dispatchers
        )
        clipboardMonitor.start()
    }

    override fun onCreateInputView(): View {
        val toolbar = ToolbarSuggestionView(
            context = this,
            onLanguageCycleClick = { cycleLanguage() },
            onToggleNumberPadClick = {
                inlineSearchActive = false
                inlineSearchQuery = ""
                stateMachine.toggleNumberPad()
            },
            onTogglePanelClick = { mode -> onSwitchPanel(mode) },
            onVoiceClick = { toggleVoiceTyping() },
            onOpenThemesClick = { openSettingsTab("themes") },
            onDismissSuggestionsClick = {
                suggestionJob?.cancel()
                latestSuggestions = emptyList()
                updateToolbarNow()
            },
            onSuggestionClick = { chip -> applySuggestionChip(chip) }
        )
        val panels = ProductivityPanelHost(this, this).apply {
            visibility = View.GONE
        }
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
                panels,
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
        panelHost = panels
        keyboardView = kbView
        rootContainer = container
        kbView.updatePreferences(deps.settingsRepository.settings.value.typing)

        serviceScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + deps.dispatchers.mainImmediate)
        serviceScope = scope

        scope.launch {
            stateMachine.state.collectLatest { state ->
                keyboardView?.updateState(state)
                updatePanelAndKeyboardVisibility(state.panelMode)
                updateToolbarNow()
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
                panelHost?.updateSnippetsAndContacts(
                    newSnippets = deps.snippetRepository.snippets.value,
                    newContacts = deps.quickContactRepository.contacts.value,
                    newDatePreset = settings.dateFormatPreset,
                    newTimePreset = settings.timeFormatPreset
                )
            }
        }
        scope.launch {
            combine(
                deps.emojiUsageRepository.observeRecentEmojis(),
                deps.emojiUsageRepository.observeFrequentEmojis()
            ) { recent, frequent -> recent to frequent }
                .collectLatest { (recent, frequent) ->
                    recentEmojisCache = recent
                    frequentEmojisCache = frequent
                    panelHost?.updateEmojiHistory(recent, frequent)
                }
        }
        scope.launch {
            deps.clipboardRepository.changesSignal.collectLatest {
                if (stateMachine.state.value.panelMode == PanelMode.CLIPBOARD) {
                    refreshClipboardPanel()
                }
            }
        }
        scope.launch {
            combine(
                deps.snippetRepository.snippets,
                deps.quickContactRepository.contacts
            ) { snippets, contacts -> snippets to contacts }
                .collectLatest { (snippets, contacts) ->
                    val s = deps.settingsRepository.settings.value
                    panelHost?.updateSnippetsAndContacts(
                        newSnippets = snippets,
                        newContacts = contacts,
                        newDatePreset = s.dateFormatPreset,
                        newTimePreset = s.timeFormatPreset
                    )
                }
        }
        scope.launch {
            deps.localGifRepository.gifs.collectLatest { gifs ->
                panelHost?.updateGifs(gifs, stateMachine.state.value.supportsGifContent)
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
            deps.onUserUnlocked()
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
        inlineSearchActive = false
        inlineSearchQuery = ""
        stopVoiceListening()
        aiAssistantJob?.cancel()
        clearComposingState()
        keyboardView?.resetTouches()
        stateMachine.onFinishSession()
        activeEngine().resetComposition()
        serviceScope?.launch {
            deps.modelManager?.unloadAllHeavyModels()
        }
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
            serviceScope?.launch {
                deps.modelManager?.unloadAllHeavyModels()
            }
        }
    }

    override fun onDestroy() {
        clipboardMonitor.destroy()
        stopVoiceListening()
        suggestionJob?.cancel()
        themeLoadJob?.cancel()
        clipboardLoadJob?.cancel()
        aiAssistantJob?.cancel()
        serviceScope?.cancel()
        serviceScope = null
        toolbarView = null
        panelHost = null
        keyboardView?.dismissPopups()
        keyboardView = null
        rootContainer = null
        releaseCachedBitmap()
        super.onDestroy()
    }

    // --- TouchCallbacks ---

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

        if (inlineSearchActive && (currentState.panelMode == PanelMode.EMOJI || currentState.panelMode == PanelMode.CLIPBOARD)) {
            handleInlineSearchKey(spec.type, spec.code, if (currentState.isUppercaseActive) spec.shiftedLabel else spec.primaryLabel)
            val isLetter = spec.type == KeyType.CHARACTER && spec.primaryLabel.length == 1 && spec.primaryLabel[0].isLetter()
            if (isLetter) stateMachine.onCharacterCommitted(true)
            return
        }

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
                        evaluateIntelligenceForCursor(currentState.isPasswordField)
                    }
                }

                val isLetter = spec.primaryLabel.length == 1 && spec.primaryLabel[0].isLetter()
                stateMachine.onCharacterCommitted(isLetter)
            }

            KeyType.SPACE -> {
                if (currentState.composingWord.isNotEmpty()) {
                    commitPendingHinglishBeforeDelimiter(" ")
                    clearComposingState()
                    evaluateIntelligenceForCursor(currentState.isPasswordField)
                } else {
                    val autoShortcut = pendingShortcut?.takeIf { !it.requireConfirm && !currentState.isPasswordField }
                    if (autoShortcut != null && tryExpandShortcut(autoShortcut, trailingSpace = true)) {
                        clearComposingState()
                    } else {
                        inputController.commitText(" ", 1)
                        pendingShortcut = null
                        evaluateIntelligenceForCursor(currentState.isPasswordField)
                    }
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
                    KeyCode.MODE_SYMBOLS -> stateMachine.toggleSymbolsMode()
                    KeyCode.MODE_ALPHA -> {
                        if (currentState.keyboardMode == KeyboardMode.NUMBER_PAD) {
                            stateMachine.setKeyboardMode(KeyboardMode.ALPHA)
                        } else {
                            stateMachine.toggleSymbolsMode()
                        }
                    }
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
            if (inlineSearchActive) {
                inlineSearchQuery += chosen
                refreshActivePanelSearch()
                return
            }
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
        if (inlineSearchActive) {
            if (inlineSearchQuery.isNotEmpty()) {
                inlineSearchQuery = inlineSearchQuery.dropLast(1)
                refreshActivePanelSearch()
            }
            return
        }
        handleBackspace()
    }

    override fun onPressedKeysChanged(pressedIds: Set<String>) {
        keyboardView?.updatePressedKeys(pressedIds)
    }

    // --- ProductivityPanelHost.Callbacks ---

    override fun onSwitchPanel(mode: PanelMode) {
        inlineSearchActive = false
        inlineSearchQuery = ""
        clipboardPageLimit = CLIPBOARD_PAGE_SIZE
        stateMachine.setPanelMode(mode)
        when (mode) {
            PanelMode.EMOJI -> panelHost?.updateEmojiHistory(recentEmojisCache, frequentEmojisCache)
            PanelMode.CLIPBOARD -> refreshClipboardPanel()
            PanelMode.SNIPPETS -> {
                val s = deps.settingsRepository.settings.value
                panelHost?.updateSnippetsAndContacts(
                    newSnippets = deps.snippetRepository.snippets.value,
                    newContacts = deps.quickContactRepository.contacts.value,
                    newDatePreset = s.dateFormatPreset,
                    newTimePreset = s.timeFormatPreset
                )
            }
            PanelMode.GIF -> panelHost?.updateGifs(
                deps.localGifRepository.gifs.value,
                stateMachine.state.value.supportsGifContent
            )
            PanelMode.AI_ASSISTANT -> refreshAiPanelSource()
            PanelMode.KAOMOJI_SYMBOLS,
            PanelMode.NONE -> Unit
        }
    }

    override fun onToggleInlineSearch(enabled: Boolean) {
        inlineSearchActive = enabled
        if (!enabled) {
            inlineSearchQuery = ""
        }
        val mode = stateMachine.state.value.panelMode
        updatePanelAndKeyboardVisibility(mode)
        if (mode == PanelMode.CLIPBOARD) {
            refreshClipboardPanel()
        }
    }

    override fun onClearInlineSearch() {
        inlineSearchQuery = ""
        refreshActivePanelSearch()
    }

    override fun onInsertText(text: String) {
        inputController.commitText(text, 1)
    }

    override fun onInsertEmoji(emoji: String) {
        inputController.commitText(emoji, 1)
        if (deps.privacyController.activePolicy.value.allowLearningAndHistory) {
            serviceScope?.launch {
                deps.emojiUsageRepository.recordUsage(emoji)
            }
        }
    }

    override fun onPasteClipboard(item: ClipboardItem) {
        inputController.commitText(item.content, 1)
    }

    override fun onTogglePinClipboard(item: ClipboardItem) {
        serviceScope?.launch {
            deps.clipboardRepository.setPinned(item.id, !item.isPinned)
            refreshClipboardPanel()
        }
    }

    override fun onDeleteClipboard(id: Long) {
        serviceScope?.launch {
            deps.clipboardRepository.deleteEntry(id)
            refreshClipboardPanel()
        }
    }

    override fun onClearUnpinnedClipboard() {
        serviceScope?.launch {
            deps.clipboardRepository.clearUnpinned()
            refreshClipboardPanel()
        }
    }

    override fun onLoadMoreClipboard() {
        clipboardPageLimit += CLIPBOARD_PAGE_SIZE
        refreshClipboardPanel()
    }

    override fun onSendGif(item: LocalGifItem) {
        val state = stateMachine.state.value
        if (!state.supportsGifContent) {
            Toast.makeText(this, "Current field does not accept GIF insertion", Toast.LENGTH_SHORT).show()
            return
        }
        val file = deps.localGifRepository.resolveGifFile(item.filePath)
        if (file == null) {
            Toast.makeText(this, "GIF file is missing from local storage", Toast.LENGTH_SHORT).show()
            return
        }
        val authority = "$packageName.fileprovider"
        val uri = runCatching { FileProvider.getUriForFile(this, authority, file) }.getOrNull()
        if (uri == null) {
            Toast.makeText(this, "Unable to share local GIF URI", Toast.LENGTH_SHORT).show()
            return
        }
        val ok = inputController.commitContentUri(uri.toString(), item.mimeType, item.displayName)
        if (!ok) {
            Toast.makeText(this, "App rejected GIF insertion", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onOpenSettingsProductivity() {
        openSettingsTab("productivity")
    }

    override fun onRunAiGrammar() {
        runAiTask(title = "Grammar Suggestion") { source, lang, privacyOk ->
            val ai = deps.settingsRepository.settings.value.ai
            when (val res = deps.grammarEngine.checkGrammar(source, lang, ai.grammarCorrectionEnabled, privacyOk)) {
                is AiResult.Success -> AiTaskOutput(
                    text = res.value.corrected,
                    notes = res.value.issues.map { it.message }
                )
                is AiResult.Unavailable -> AiTaskOutput(unavailable = res.reason, detail = res.detail)
                is AiResult.Error -> AiTaskOutput(errorMsg = res.message)
            }
        }
    }

    override fun onRunAiSentenceCorrection() {
        runAiTask(title = "Sentence Improvement") { source, lang, privacyOk ->
            val ai = deps.settingsRepository.settings.value.ai
            when (val res = deps.sentenceCorrectionEngine.correctSentence(source, lang, ai.sentenceCorrectionEnabled, privacyOk)) {
                is AiResult.Success -> AiTaskOutput(text = res.value.corrected, notes = res.value.notes)
                is AiResult.Unavailable -> AiTaskOutput(unavailable = res.reason, detail = res.detail)
                is AiResult.Error -> AiTaskOutput(errorMsg = res.message)
            }
        }
    }

    override fun onRunAiSummarize() {
        val summarizer = deps.summarizationEngine
        if (summarizer == null) {
            aiPanelState = aiPanelState.copy(
                unavailableMessage = "Optional summarization model is not installed. Open Model Manager to import one.",
                showOpenModelManager = true
            )
            panelHost?.updateAiState(aiPanelState)
            return
        }
        runAiTask(title = "Offline Summary") { source, _, privacyOk ->
            val ai = deps.settingsRepository.settings.value.ai
            when (val res = summarizer.summarize(source, ai.summarizationEnabled, privacyOk)) {
                is AiResult.Success -> AiTaskOutput(text = res.value)
                is AiResult.Unavailable -> AiTaskOutput(unavailable = res.reason, detail = res.detail)
                is AiResult.Error -> AiTaskOutput(errorMsg = res.message)
            }
        }
    }

    override fun onRunAiTranslate() {
        runAiTask(title = "Offline Translation") { source, _, privacyOk ->
            val ai = deps.settingsRepository.settings.value.ai
            when (
                val res = deps.translationEngine.translate(
                    text = source,
                    sourceCode = ai.translationSourceCode,
                    targetCode = ai.translationTargetCode,
                    enabled = ai.translationEnabled,
                    privacyAllowed = privacyOk
                )
            ) {
                is AiResult.Success -> AiTaskOutput(text = res.value)
                is AiResult.Unavailable -> AiTaskOutput(unavailable = res.reason, detail = res.detail)
                is AiResult.Error -> AiTaskOutput(errorMsg = res.message)
            }
        }
    }

    override fun onSwapTranslationLanguages() {
        deps.settingsRepository.update { cur ->
            cur.copy(
                ai = cur.ai.copy(
                    translationSourceCode = cur.ai.translationTargetCode,
                    translationTargetCode = cur.ai.translationSourceCode
                )
            )
        }
        val ai = deps.settingsRepository.settings.value.ai
        aiPanelState = aiPanelState.copy(
            sourceLangCode = ai.translationSourceCode,
            targetLangCode = ai.translationTargetCode
        )
        panelHost?.updateAiState(aiPanelState)
    }

    override fun onAcceptAiSuggestion(
        replacement: String,
        replaceSelectionOnly: Boolean,
        replaceCharCount: Int
    ) {
        if (replaceSelectionOnly) {
            inputController.commitText(replacement, 1)
        } else {
            inputController.replaceTextBeforeCursor(replaceCharCount, replacement)
        }
        aiPanelState = aiPanelState.copy(resultText = null, resultTitle = null, notes = emptyList())
        refreshAiPanelSource()
    }

    override fun onDiscardAiSuggestion() {
        aiPanelState = aiPanelState.copy(
            resultText = null,
            resultTitle = null,
            notes = emptyList(),
            unavailableMessage = null,
            showOpenModelManager = false
        )
        panelHost?.updateAiState(aiPanelState)
    }

    override fun onOpenModelManager() {
        openSettingsTab("ai")
    }

    // --- Internal Logic ---

    private fun handleInlineSearchKey(type: KeyType, code: Int, text: String) {
        when (type) {
            KeyType.CHARACTER -> {
                inlineSearchQuery += text
                refreshActivePanelSearch()
            }
            KeyType.SPACE -> {
                inlineSearchQuery += " "
                refreshActivePanelSearch()
            }
            KeyType.BACKSPACE -> {
                if (inlineSearchQuery.isNotEmpty()) {
                    inlineSearchQuery = inlineSearchQuery.dropLast(1)
                    refreshActivePanelSearch()
                }
            }
            KeyType.SHIFT -> stateMachine.onShiftTap(System.currentTimeMillis())
            KeyType.ENTER -> onToggleInlineSearch(false)
            KeyType.MODE_SWITCH -> when (code) {
                KeyCode.MODE_SYMBOLS, KeyCode.MODE_ALPHA -> stateMachine.toggleSymbolsMode()
                KeyCode.MODE_SYMBOLS_ALT -> stateMachine.toggleSymbolsAltPage()
            }
            KeyType.LANGUAGE_SWITCH -> cycleLanguage()
        }
    }

    private fun refreshActivePanelSearch() {
        val mode = stateMachine.state.value.panelMode
        panelHost?.showPanel(mode, inlineSearchActive, inlineSearchQuery)
        if (mode == PanelMode.CLIPBOARD) {
            refreshClipboardPanel()
        }
    }

    private fun updatePanelAndKeyboardVisibility(panelMode: PanelMode) {
        panelHost?.showPanel(panelMode, inlineSearchActive, inlineSearchQuery)
        keyboardView?.visibility = if (panelMode == PanelMode.NONE || inlineSearchActive) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun refreshClipboardPanel() {
        val scope = serviceScope ?: return
        clipboardLoadJob?.cancel()
        val query = inlineSearchQuery
        val limit = clipboardPageLimit
        val paused = !deps.privacyController.activePolicy.value.allowClipboardCapture ||
            !deps.settingsRepository.settings.value.clipboard.enabled

        clipboardLoadJob = scope.launch {
            val items = deps.clipboardRepository.loadPage(query, limit + 1, offset = 0)
            val hasMore = items.size > limit
            panelHost?.updateClipboard(
                items = if (hasMore) items.take(limit) else items,
                hasMore = hasMore,
                paused = paused
            )
        }
    }

    private fun evaluateIntelligenceForCursor(isPasswordField: Boolean) {
        if (isPasswordField || !deps.privacyController.activePolicy.value.allowSuggestions) {
            pendingShortcut = null
            latestSuggestions = emptyList()
            updateToolbarNow()
            return
        }

        val before = inputController.getTextBeforeCursor(48).toString()
        val token = extractTrailingToken(before)
        val shortcutMatch = if (token.isNotEmpty()) deps.shortcutRepository.findMatchingTrigger(token) else null
        pendingShortcut = shortcutMatch

        val state = stateMachine.state.value
        val ai = deps.settingsRepository.settings.value.ai
        val expectedRevision = stateMachine.currentRevision
        val scope = serviceScope ?: return

        suggestionJob?.cancel()
        suggestionJob = scope.launch {
            val chips = withContext(deps.dispatchers.default) {
                buildList {
                    if (shortcutMatch != null) {
                        add(
                            SuggestionChip(
                                text = "${shortcutMatch.trigger} → ${shortcutMatch.expansion}",
                                sourceComposing = shortcutMatch.trigger,
                                isPrimary = true,
                                isShortcutExpansion = true
                            )
                        )
                    }
                    if (token.isNotEmpty()) {
                        if (ai.autoSpellCorrectionEnabled && state.activeLanguage == LanguageId.ENGLISH && token.length >= 2) {
                            val midSentenceCap = isMidSentenceCapitalized(before, token)
                            val corrections = deps.spellChecker.getCorrections(
                                word = token,
                                language = state.activeLanguage,
                                isMidSentenceCapitalized = midSentenceCap,
                                maxResults = 2
                            )
                            corrections.forEach { corr ->
                                if (none { it.text == corr }) {
                                    add(
                                        SuggestionChip(
                                            text = corr,
                                            sourceComposing = token,
                                            isSpellingCorrection = true,
                                            isPrimary = size == 0
                                        )
                                    )
                                }
                            }
                        }
                        if (ai.smartWordSuggestionsEnabled) {
                            val completions = deps.predictionEngine.getCompletions(
                                prefix = token,
                                language = state.activeLanguage,
                                maxResults = 3
                            )
                            completions.forEach { cand ->
                                if (size < 3 && none { it.text.equals(cand.text, ignoreCase = false) }) {
                                    add(
                                        SuggestionChip(
                                            text = cand.text,
                                            sourceComposing = token,
                                            isPrimary = false
                                        )
                                    )
                                }
                            }
                        }
                    } else if (ai.nextWordPredictionEnabled && before.endsWith(" ")) {
                        val prevWords = before.trim()
                            .split(Regex("\\s+"))
                            .filter { it.isNotEmpty() }
                            .takeLast(2)
                        val nextWords = deps.predictionEngine.predictNextWords(
                            previousWords = prevWords,
                            language = state.activeLanguage,
                            maxResults = 3
                        )
                        nextWords.forEachIndexed { idx, cand ->
                            add(
                                SuggestionChip(
                                    text = cand.text,
                                    sourceComposing = "",
                                    isNextWordPrediction = true,
                                    isPrimary = idx == 0
                                )
                            )
                        }
                    }
                }.take(3)
            }
            if (stateMachine.currentRevision == expectedRevision) {
                latestSuggestions = chips
                updateToolbarNow()
            }
        }
    }

    private fun isMidSentenceCapitalized(before: String, token: String): Boolean {
        if (token.isEmpty() || !token.first().isUpperCase()) return false
        val prefixBeforeToken = before.dropLast(token.length).trimEnd()
        if (prefixBeforeToken.isEmpty()) return false
        val lastPunct = prefixBeforeToken.last()
        return lastPunct != '.' && lastPunct != '!' && lastPunct != '?' && lastPunct != '\n' && lastPunct != '।'
    }

    private fun tryExpandShortcut(shortcut: CustomShortcutItem, trailingSpace: Boolean): Boolean {
        val before = inputController.getTextBeforeCursor(shortcut.trigger.length + 4)
        val token = extractTrailingToken(before)
        if (!token.equals(shortcut.trigger, ignoreCase = true)) return false
        inputController.deleteBeforeCursor(token.length)
        val output = if (trailingSpace) "${shortcut.expansion} " else shortcut.expansion
        inputController.commitText(output, 1)
        pendingShortcut = null
        return true
    }

    private fun extractTrailingToken(before: CharSequence): String {
        if (before.isEmpty()) return ""
        var i = before.length - 1
        while (i >= 0) {
            val ch = before[i]
            if (!ch.isLetterOrDigit() && ch != '_' && ch != '-') break
            i--
        }
        return before.subSequence(i + 1, before.length).toString()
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
            panelHost?.applyTheme(tokens)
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

    private fun openSettingsTab(tab: String) {
        val intent = Intent().apply {
            setClassName(packageName, "com.fastkeyboard.ui.SettingsActivity")
            putExtra(EXTRA_START_TAB, tab)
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
        evaluateIntelligenceForCursor(stateMachine.state.value.isPasswordField)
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
        if (chip.isShortcutExpansion) {
            val shortcut = pendingShortcut
            if (shortcut != null && tryExpandShortcut(shortcut, trailingSpace = false)) {
                latestSuggestions = emptyList()
                updateToolbarNow()
            }
            return
        }
        if (chip.isNextWordPrediction) {
            inputController.commitText("${chip.text} ", 1)
            clearComposingState()
            evaluateIntelligenceForCursor(isPasswordField = false)
            return
        }
        if (state.composingWord.isEmpty() && chip.sourceComposing.isNotEmpty()) {
            val before = inputController.getTextBeforeCursor(chip.sourceComposing.length + 4)
            val token = extractTrailingToken(before)
            if (token == chip.sourceComposing) {
                inputController.deleteBeforeCursor(token.length)
                inputController.commitText("${chip.text} ", 1)
                clearComposingState()
                evaluateIntelligenceForCursor(isPasswordField = false)
                return
            }
        }
        inputController.commitText("${chip.text} ", 1)
        clearComposingState()
        evaluateIntelligenceForCursor(isPasswordField = false)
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
                val baseChips = engine.getSuggestions(composing, maxResults = 3)
                val ai = deps.settingsRepository.settings.value.ai
                if (ai.smartWordSuggestionsEnabled && baseChips.size < 3) {
                    val extra = deps.predictionEngine.getCompletions(composing, state.activeLanguage, 3)
                        .map { SuggestionChip(text = it.text, sourceComposing = composing) }
                        .filter { cand -> baseChips.none { it.text == cand.text } }
                    (baseChips + extra).take(3)
                } else {
                    baseChips
                }
            }
            if (stateMachine.currentRevision == expectedRevision) {
                latestSuggestions = chips
                updateToolbarNow()
            }
        }
    }

    private fun clearComposingState() {
        suggestionJob?.cancel()
        pendingShortcut = null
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
            newPanelMode = state.panelMode,
            numberPadActive = state.keyboardMode == KeyboardMode.NUMBER_PAD,
            passwordField = state.isPasswordField,
            incognito = state.isIncognito,
            voiceListening = isVoiceListening
        )
    }

    private data class AiTaskOutput(
        val text: String? = null,
        val notes: List<String> = emptyList(),
        val unavailable: UnavailabilityReason? = null,
        val detail: String = "",
        val errorMsg: String? = null
    )

    private fun refreshAiPanelSource() {
        val selected = inputController.getSelectedText()?.toString().orEmpty()
        val before = if (selected.isNotEmpty()) selected else inputController.getTextBeforeCursor(350).toString()
        val ai = deps.settingsRepository.settings.value.ai
        aiPanelState = ProductivityPanelHost.AiPanelState(
            sourceText = before,
            isFromSelection = selected.isNotEmpty(),
            sourceLangCode = ai.translationSourceCode,
            targetLangCode = ai.translationTargetCode
        )
        panelHost?.updateAiState(aiPanelState)
    }

    private fun runAiTask(
        title: String,
        block: suspend (String, LanguageId, Boolean) -> AiTaskOutput
    ) {
        refreshAiPanelSource()
        val source = aiPanelState.sourceText
        val lang = stateMachine.state.value.activeLanguage
        val privacyOk = deps.privacyController.activePolicy.value.allowHeavyAi
        val scope = serviceScope ?: return

        aiAssistantJob?.cancel()
        aiPanelState = aiPanelState.copy(
            isLoading = true,
            resultText = null,
            unavailableMessage = null,
            showOpenModelManager = false
        )
        panelHost?.updateAiState(aiPanelState)

        aiAssistantJob = scope.launch {
            val out = withContext(deps.dispatchers.default) {
                block(source, lang, privacyOk)
            }
            val unavailableText = when (out.unavailable) {
                UnavailabilityReason.FEATURE_DISABLED -> "This AI feature is turned OFF in AI Settings."
                UnavailabilityReason.PRIVACY_RESTRICTED -> "Disabled in Password or Incognito mode."
                UnavailabilityReason.MODEL_NOT_INSTALLED -> out.detail.ifBlank { "Required offline model is not installed yet." }
                UnavailabilityReason.LOW_MEMORY_DEVICE -> "Device free memory is too low to load this model safely."
                UnavailabilityReason.OFFLINE_VOICE_MODEL_MISSING -> "Offline voice model unavailable on this device."
                UnavailabilityReason.EMPTY_INPUT -> "Type or select some text first."
                null -> out.errorMsg
            }
            aiPanelState = aiPanelState.copy(
                isLoading = false,
                resultTitle = title,
                resultText = out.text,
                notes = out.notes,
                unavailableMessage = unavailableText,
                showOpenModelManager = out.unavailable == UnavailabilityReason.MODEL_NOT_INSTALLED
            )
            panelHost?.updateAiState(aiPanelState)
        }
    }

    private fun toggleVoiceTyping() {
        if (isVoiceListening) {
            stopVoiceListening()
            return
        }
        val settings = deps.settingsRepository.settings.value
        if (!settings.ai.voiceTypingEnabled) {
            Toast.makeText(this, "Voice Typing is disabled in AI Settings", Toast.LENGTH_SHORT).show()
            return
        }
        if (stateMachine.state.value.isPasswordField) {
            Toast.makeText(this, "Voice Typing is disabled in password fields", Toast.LENGTH_SHORT).show()
            return
        }
        val voiceEngine = deps.voiceRecognitionEngine
        if (voiceEngine == null) {
            Toast.makeText(this, "Voice engine unavailable", Toast.LENGTH_SHORT).show()
            return
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) {
            val intent = Intent().apply {
                setClassName(packageName, "com.fastkeyboard.ui.PermissionProxyActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { startActivity(intent) }
            return
        }

        voiceLastPartial = ""
        isVoiceListening = true
        updateToolbarNow()
        val scope = serviceScope ?: return
        val lang = stateMachine.state.value.activeLanguage
        voiceJob = scope.launch {
            voiceEngine.startListening(lang).collectLatest { state ->
                when (state) {
                    is VoiceState.Listening -> {
                        isVoiceListening = true
                        updateToolbarNow()
                    }
                    is VoiceState.Partial -> {
                        voiceLastPartial = state.text
                        inputController.setComposingText(state.text, 1)
                    }
                    is VoiceState.Final -> {
                        inputController.commitText("${state.text} ", 1)
                        voiceLastPartial = ""
                        isVoiceListening = false
                        updateToolbarNow()
                    }
                    is VoiceState.Unavailable -> {
                        Toast.makeText(this@KeyboardService, state.reason, Toast.LENGTH_LONG).show()
                        stopVoiceListening()
                    }
                    is VoiceState.Error -> {
                        Toast.makeText(this@KeyboardService, state.message, Toast.LENGTH_SHORT).show()
                        stopVoiceListening()
                    }
                    is VoiceState.Idle -> {
                        if (voiceLastPartial.isNotBlank()) {
                            inputController.commitText("$voiceLastPartial ", 1)
                            voiceLastPartial = ""
                        }
                        isVoiceListening = false
                        updateToolbarNow()
                    }
                }
            }
        }
    }

    private fun stopVoiceListening() {
        if (isVoiceListening) {
            deps.voiceRecognitionEngine?.stopListening()
        }
        voiceJob?.cancel()
        voiceJob = null
        if (voiceLastPartial.isNotBlank()) {
            inputController.finishComposingText()
            voiceLastPartial = ""
        }
        isVoiceListening = false
        updateToolbarNow()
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
        inlineSearchActive = false
        inlineSearchQuery = ""
        clearComposingState()
        stateMachine.onStartSession(
            editorAction = snapshot.actionType,
            isPasswordField = policy.isPasswordOrSensitive,
            isIncognito = incognito,
            supportsGifContent = snapshot.supportsGifContent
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
        return ImeDependencies.fallback(
            dispatchers = DefaultDispatcherProvider(),
            settingsRepository = InMemorySettingsRepository(),
            privacyController = DefaultPrivacyController()
        )
    }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
        private const val CLIPBOARD_PAGE_SIZE = 20
    }
}
