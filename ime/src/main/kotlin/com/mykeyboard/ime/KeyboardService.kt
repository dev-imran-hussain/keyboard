package com.mykeyboard.ime

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.mykeyboard.intelligence.AiResult
import com.mykeyboard.intelligence.UnavailabilityReason
import com.mykeyboard.intelligence.VoiceState
import com.mykeyboard.core.model.AdvancedModePreferences
import com.mykeyboard.core.model.BuiltInThemes
import com.mykeyboard.core.model.ClipboardItem
import com.mykeyboard.core.model.CustomShortcutItem
import com.mykeyboard.core.model.EmojiSkinTone
import com.mykeyboard.core.model.FontOption
import com.mykeyboard.core.model.KeyCode
import com.mykeyboard.core.model.KeyType
import com.mykeyboard.core.model.KeyboardMode
import com.mykeyboard.core.model.KeyboardState
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.LocalGifItem
import com.mykeyboard.core.model.PanelMode
import com.mykeyboard.core.model.ShiftState
import com.mykeyboard.core.model.StylishFontStyle
import com.mykeyboard.core.model.SuggestionChip
import com.mykeyboard.core.model.SuggestionLanguageMode
import com.mykeyboard.core.model.ThemeConfig
import com.mykeyboard.core.model.ThemeType
import com.mykeyboard.core.model.ToolbarTool
import com.mykeyboard.core.model.VoiceLanguageCatalog
import com.mykeyboard.core.state.KeyboardStateMachine
import com.mykeyboard.core.text.UnicodeFontStyler
import com.mykeyboard.data.clipboard.RoomClipboardRepository
import com.mykeyboard.data.coroutines.DefaultDispatcherProvider
import com.mykeyboard.data.preferences.DataStoreSettingsRepository
import com.mykeyboard.data.preferences.InMemorySettingsRepository
import com.mykeyboard.data.productivity.EmojiCatalog
import com.mykeyboard.data.themes.RoomThemeRepository
import com.mykeyboard.ime.clipboard.ClipboardMonitor
import com.mykeyboard.ime.feedback.FeedbackController
import com.mykeyboard.ime.input.AndroidInputController
import com.mykeyboard.ime.layout.KeyboardLayoutManager
import com.mykeyboard.ime.layout.PositionedKey
import com.mykeyboard.ime.touch.TouchCallbacks
import com.mykeyboard.ime.view.KeyboardView
import com.mykeyboard.ime.view.ProductivityPanelHost
import com.mykeyboard.ime.view.ToolbarSuggestionView
import com.mykeyboard.language.EnglishBasicEngine
import com.mykeyboard.language.HandwritingRecognizer
import com.mykeyboard.language.HinglishEngine
import com.mykeyboard.language.LanguageEngine
import com.mykeyboard.language.LanguageInputResult
import com.mykeyboard.language.StrokePoint
import com.mykeyboard.privacy.DefaultPrivacyController
import com.mykeyboard.privacy.SensitiveFieldDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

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

    private var rootFrame: FrameLayout? = null
    private var dockedOuterRow: LinearLayout? = null
    private var keyboardCardWrapper: LinearLayout? = null
    private var oneHandedGutter: LinearLayout? = null
    private var gutterExpandBtn: TextView? = null
    private var gutterSwapBtn: TextView? = null
    private var floatingHandleBar: LinearLayout? = null
    private var floatingTitleText: TextView? = null
    private var floatingDockBtn: TextView? = null
    private var toolbarView: ToolbarSuggestionView? = null
    private var panelHost: ProductivityPanelHost? = null
    private var keyboardView: KeyboardView? = null
    private var floatingMarginLeftPx: Int = -1
    private var floatingMarginTopPx: Int = -1
    private var lastAppliedFormFactor: LayoutFormFactor? = null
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
    private var lastAppliedThemeRenderKey: String = ""
    private var trackedCurrentToken: String = ""
    private var trackedPrevWord1: String = ""
    private var trackedPrevWord2: String = ""

    private var glideJob: Job? = null
    private val activeGlideChars = StringBuilder()
    private val activeGlidePoints = ArrayList<Pair<Float, Float>>(96)
    private var glideShiftState: ShiftState = ShiftState.LOWERCASE
    private var lastSwipedToken: String = ""
    private var lastSwipedHasTrailingSpace: Boolean = false
    private var customizePromptLaunchRequested: Boolean = false
    // Services have no runOnUiThread — post main-thread work through this handler.
    private val mainHandler = Handler(Looper.getMainLooper())
    private var clipLimitBanner: LinearLayout? = null
    private var clipLimitMessage: TextView? = null
    private var clipLimitIncreaseBtn: TextView? = null
    private var pendingLimitClip: String? = null
    private val clipLimitHideRunnable = Runnable {
        flushPendingLimitClip()
        clipLimitBanner?.visibility = View.GONE
    }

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
            dispatchers = deps.dispatchers,
            onClipboardAtLimit = { text -> mainHandler.post { showClipboardLimitNotice(text) } }
        )
        clipboardMonitor.start()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateInputView(): View {
        val density = resources.displayMetrics.density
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
            onOpenSettingsClick = { openSettingsTab("settings") },
            onOpenToolbarCustomizeClick = { openSettingsTab("toolbar") },
            onToggleToolbarTool = { tool ->
                deps.settingsRepository.update { cur ->
                    val existing = cur.toolbar.topBarTools
                    val updated = if (tool in existing) {
                        if (existing.size > 1) existing.filterNot { it == tool } else existing
                    } else {
                        existing + tool
                    }
                    cur.copy(toolbar = cur.toolbar.copy(topBarTools = updated))
                }
            },
            onResetToolbarTools = {
                deps.settingsRepository.update { cur ->
                    cur.copy(toolbar = cur.toolbar.copy(topBarTools = ToolbarTool.DEFAULT_BAR))
                }
            },
            onDismissSuggestionsClick = {
                suggestionJob?.cancel()
                latestSuggestions = emptyList()
                updateToolbarNow()
            },
            onSuggestionClick = { chip -> applySuggestionChip(chip) },
            onQuickEmojiClick = { emoji -> onInsertEmoji(emoji) },
            onQuickNumberClick = { digit ->
                trackedCurrentToken = ""
                inputController.commitText(digit, 1)
                evaluateIntelligenceForCursor(stateMachine.state.value.isPasswordField)
            },
            onSelectStylishFont = { style ->
                deps.settingsRepository.update { cur ->
                    cur.copy(toolbar = cur.toolbar.copy(activeFontStyle = style))
                }
                stateMachine.setStylishFont(style)
            },
            onSetFormFactor = { factor -> onSetFormFactor(factor) },
            onToggleGamingMode = { enabled -> onToggleGamingMode(enabled) },
            onToggleCursorGesture = { enabled -> onToggleCursorGesture(enabled) },
            onToggleIncognitoMode = { enabled -> onToggleIncognitoMode(enabled) },
            onSelectThemeById = { themeId ->
                deps.settingsRepository.update { cur ->
                    cur.copy(appearance = cur.appearance.copy(activeThemeId = themeId))
                }
            },
            onInsertSnippetText = { snippetText -> inputController.commitText(snippetText, 1) },
            onQuickAiAction = { action ->
                onSwitchPanel(PanelMode.AI_ASSISTANT)
                when (action) {
                    ToolbarSuggestionView.QuickAiAction.REWRITE -> onRunAiSentenceCorrection()
                    ToolbarSuggestionView.QuickAiAction.GRAMMAR -> onRunAiGrammar()
                    ToolbarSuggestionView.QuickAiAction.SUMMARIZE -> onRunAiSummarize()
                    ToolbarSuggestionView.QuickAiAction.TRANSLATE -> onRunAiTranslate()
                }
            }
        )
        val panels = ProductivityPanelHost(this, this).apply {
            visibility = View.GONE
        }
        val kbView = KeyboardView(
            context = this,
            layoutManager = KeyboardLayoutManager(),
            callbacks = this
        )

        val handleTitle = TextView(this).apply {
            text = "☰ Drag Floating"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10f * density).toInt(), (6f * density).toInt(), (8f * density).toInt(), (6f * density).toInt())
        }
        val dockBtn = TextView(this).apply {
            text = "Dock"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = (40f * density).toInt()
            minWidth = (56f * density).toInt()
            setPadding((12f * density).toInt(), (8f * density).toInt(), (12f * density).toInt(), (8f * density).toInt())
            setOnClickListener { onSetFormFactor(LayoutFormFactor.DOCKED) }
        }
        val handleBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            addView(handleTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(dockBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                rightMargin = (8f * density).toInt()
            })
        }

        // In-keyboard notice shown when a copy arrives at the clipboard limit.
        val clipBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(0xF024272E.toInt())
                cornerRadius = 14f * density
            }
            setPadding(
                (12f * density).toInt(),
                (8f * density).toInt(),
                (8f * density).toInt(),
                (8f * density).toInt()
            )
        }
        val clipMsg = TextView(this).apply {
            text = "📋 Clipboard limit reached"
            setTextColor(0xFFE8EAED.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
        }
        clipBanner.addView(
            clipMsg,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        fun makeClipAction(label: String, bg: Int, onClick: () -> Unit): TextView =
            TextView(this).apply {
                text = label
                setTextColor(0xFFFFFFFF.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = (34f * density).toInt()
                setPadding((12f * density).toInt(), 0, (12f * density).toInt(), 0)
                background = GradientDrawable().apply {
                    setColor(bg)
                    cornerRadius = 17f * density
                }
                setOnClickListener { onClick() }
            }
        val clipIncrease = makeClipAction("Increase limit", 0xFF3B6FF6.toInt()) {
            hideClipLimitBanner(savePending = true)
            openSettingsTab("productivity")
        }
        clipBanner.addView(
            clipIncrease,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = (8f * density).toInt() }
        )
        val clipClear = makeClipAction("Clear old", 0xFF444A57.toInt()) {
            clearOldClipsAndKeepNewest()
        }
        clipBanner.addView(
            clipClear,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = (8f * density).toInt() }
        )
        clipLimitBanner = clipBanner
        clipLimitMessage = clipMsg
        clipLimitIncreaseBtn = clipIncrease

        val cardWrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                handleBar,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                toolbar,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                clipBanner,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    leftMargin = (10f * density).toInt()
                    rightMargin = (10f * density).toInt()
                    topMargin = (2f * density).toInt()
                }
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

        val expandBtn = TextView(this).apply {
            text = "⤢"
            contentDescription = "Expand to full width"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            minHeight = (48f * density).toInt()
            minWidth = (48f * density).toInt()
            setPadding((8f * density).toInt(), (12f * density).toInt(), (8f * density).toInt(), (12f * density).toInt())
            setOnClickListener { onSetFormFactor(LayoutFormFactor.DOCKED) }
        }
        val swapBtn = TextView(this).apply {
            text = "⇄"
            contentDescription = "Swap one-handed side"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            minHeight = (48f * density).toInt()
            minWidth = (48f * density).toInt()
            setPadding((8f * density).toInt(), (12f * density).toInt(), (8f * density).toInt(), (12f * density).toInt())
            setOnClickListener {
                val cur = deps.settingsRepository.settings.value.advanced.formFactor
                val next = if (cur == LayoutFormFactor.ONE_HANDED_LEFT) {
                    LayoutFormFactor.ONE_HANDED_RIGHT
                } else {
                    LayoutFormFactor.ONE_HANDED_LEFT
                }
                onSetFormFactor(next)
            }
        }
        val gutter = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            addView(
                expandBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12f * density).toInt() }
            )
            addView(
                swapBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val outerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            addView(
                cardWrapper,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val root = FrameLayout(this).apply {
            addView(
                outerRow,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        var dragStartRawX = 0f
        var dragStartRawY = 0f
        var startLeftMargin = 0
        var startTopMargin = 0
        handleBar.setOnTouchListener { _, event ->
            val card = keyboardCardWrapper ?: return@setOnTouchListener false
            val parent = rootFrame ?: return@setOnTouchListener false
            if (deps.settingsRepository.settings.value.advanced.formFactor != LayoutFormFactor.FLOATING) {
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartRawX = event.rawX
                    dragStartRawY = event.rawY
                    val lp = card.layoutParams as? FrameLayout.LayoutParams
                    startLeftMargin = lp?.leftMargin ?: floatingMarginLeftPx.coerceAtLeast(0)
                    startTopMargin = lp?.topMargin ?: floatingMarginTopPx.coerceAtLeast(0)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - dragStartRawX).toInt()
                    val dy = (event.rawY - dragStartRawY).toInt()
                    val maxX = (parent.width - card.width).coerceAtLeast(0)
                    val maxY = (parent.height - card.height).coerceAtLeast(0)
                    val nextX = (startLeftMargin + dx).coerceIn(0, maxX)
                    val nextY = (startTopMargin + dy).coerceIn(0, maxY)
                    floatingMarginLeftPx = nextX
                    floatingMarginTopPx = nextY
                    val lp = (card.layoutParams as? FrameLayout.LayoutParams) ?: return@setOnTouchListener false
                    lp.leftMargin = nextX
                    lp.topMargin = nextY
                    card.layoutParams = lp
                    parent.requestLayout()
                    window?.window?.decorView?.requestLayout()
                    true
                }
                else -> false
            }
        }

        toolbarView = toolbar
        panelHost = panels
        keyboardView = kbView
        floatingHandleBar = handleBar
        floatingTitleText = handleTitle
        floatingDockBtn = dockBtn
        oneHandedGutter = gutter
        gutterExpandBtn = expandBtn
        gutterSwapBtn = swapBtn
        keyboardCardWrapper = cardWrapper
        dockedOuterRow = outerRow
        rootFrame = root
        lastAppliedFormFactor = null

        val initialSettings = deps.settingsRepository.settings.value
        kbView.updatePreferences(initialSettings.typing, initialSettings.advanced)
        stateMachine.setFormFactor(initialSettings.advanced.formFactor)
        stateMachine.setGamingMode(initialSettings.advanced.gamingModeEnabled)
        stateMachine.setStylishFont(initialSettings.toolbar.activeFontStyle)
        panels.updateAdvancedModes(initialSettings.advanced)
        panels.updatePreviewPrefs(
            initialSettings.typing.showKeyPreviewPopup,
            initialSettings.typing.keyPopupSizeScale
        )
        toolbarView?.updateTypingPrefs(
            previewEnabled = initialSettings.typing.showKeyPreviewPopup,
            previewScale = initialSettings.typing.keyPopupSizeScale,
            voiceColor = initialSettings.typing.voiceBarColor,
            voiceGradient = initialSettings.typing.voiceBarGradient,
            voiceTextScale = initialSettings.typing.voiceBarTextScale
        )
        applyFormFactorLayout(initialSettings.advanced)

        serviceScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + deps.dispatchers.mainImmediate)
        serviceScope = scope

        scope.launch(deps.dispatchers.io) {
            EmojiCatalog.ensureLoaded(applicationContext)
        }
        scope.launch(deps.dispatchers.default) {
            runCatching {
                deps.predictionEngine.getCompletions("th", LanguageId.ENGLISH, 1)
                deps.predictionEngine.getCompletions("ka", LanguageId.HINGLISH, 1)
                deps.predictionEngine.getCompletions("न", LanguageId.HINDI, 1)
                deps.spellChecker.checkSpelling("the", LanguageId.ENGLISH)
            }
        }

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
                keyboardView?.updatePreferences(settings.typing, settings.advanced)
                if (stateMachine.state.value.formFactor != settings.advanced.formFactor) {
                    stateMachine.setFormFactor(settings.advanced.formFactor)
                }
                if (stateMachine.state.value.isGamingMode != settings.advanced.gamingModeEnabled) {
                    stateMachine.setGamingMode(settings.advanced.gamingModeEnabled)
                }
                if (stateMachine.state.value.activeFontStyle != settings.toolbar.activeFontStyle) {
                    stateMachine.setStylishFont(settings.toolbar.activeFontStyle)
                }
                applyFormFactorLayout(settings.advanced)
                applyBottomPadding(settings.typing.keyboardBottomPaddingDp, theme.backgroundColor)
                (deps.languageEngines[LanguageId.HINGLISH] as? HinglishEngine)?.autoConvertOnSpace =
                    settings.hinglishAutoConvertOnSpace
                if (stateMachine.state.value.activeLanguage != settings.activeLanguage) {
                    stateMachine.setLanguage(settings.activeLanguage)
                }
                val unlocked = isUserUnlockedSafe()
                deps.privacyController.setIncognito(if (unlocked) settings.incognitoMode else true)
                val policy = deps.privacyController.activePolicy.value
                val effectiveIncognito = policy.isIncognitoEnabled || policy.noPersonalizedLearning
                if (stateMachine.state.value.isIncognito != effectiveIncognito) {
                    stateMachine.setIncognito(effectiveIncognito)
                }
                panelHost?.updateAdvancedModes(settings.advanced, effectiveIncognito)
                panelHost?.updateEmojiSkinTone(settings.toolbar.defaultEmojiSkinTone, settings.typing.longPressDelayMs)
                panelHost?.updateEmojiSizeScale(settings.toolbar.emojiSizeScale)
                panelHost?.updatePreviewPrefs(
                    settings.typing.showKeyPreviewPopup,
                    settings.typing.keyPopupSizeScale
                )
                panelHost?.updateSizing(
                    settings.typing.featureHubHeightScale,
                    // Feature Hub Bottom Padding option removed — pinned to the default.
                    5f
                )
                updateToolbarNow()
                applyThemeAsync(theme, settings.rgbAnimationsEnabled && !settings.advanced.gamingModeEnabled)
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
                deps.emojiUsageRepository.observeRecentEmojis(28),
                deps.emojiUsageRepository.observeFrequentEmojis(28)
            ) { recent, frequent -> recent to frequent }
                .collectLatest { (recent, frequent) ->
                    recentEmojisCache = recent
                    frequentEmojisCache = frequent
                    panelHost?.updateEmojiHistory(recent, frequent)
                    updateToolbarNow()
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
        return root
    }

    override fun onEvaluateFullscreenMode(): Boolean {
        if (deps.settingsRepository.settings.value.advanced.formFactor == LayoutFormFactor.FLOATING) {
            return false
        }
        return super.onEvaluateFullscreenMode()
    }

    override fun onComputeInsets(outInsets: Insets) {
        val root = rootFrame
        val card = keyboardCardWrapper
        if (deps.settingsRepository.settings.value.advanced.formFactor == LayoutFormFactor.FLOATING &&
            root != null && card != null && root.height > 0 && card.width > 0 && card.height > 0
        ) {
            val rootTop = root.top
            outInsets.contentTopInsets = rootTop + root.height
            outInsets.visibleTopInsets = rootTop + root.height
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(
                card.left.coerceAtLeast(0),
                rootTop + card.top.coerceAtLeast(0),
                card.right.coerceAtMost(root.width),
                rootTop + card.bottom.coerceAtMost(root.height)
            )
            return
        }
        super.onComputeInsets(outInsets)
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
        maybeShowCustomizePrompt()
        // A clip held while the keyboard was closed gets its limit notice now.
        pendingLimitClip?.let { held -> showClipboardLimitNotice(held, force = true) }
    }

    /**
     * First-time onboarding: launches the translucent CustomizePromptActivity which
     * shows an attractive "Customize your keyboard" popup with Customize (opens the
     * app) and Later (dismisses) actions. Shown only once per install — the flag is
     * persisted by the activity after the popup is actually visible.
     */
    private fun maybeShowCustomizePrompt() {
        if (deps.settingsRepository.settings.value.customizePromptShown) return
        if (customizePromptLaunchRequested) return
        customizePromptLaunchRequested = true
        val launched = runCatching {
            startActivity(
                Intent().apply {
                    setClassName(packageName, "com.mykeyboard.ui.CustomizePromptActivity")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.isSuccess
        if (!launched) {
            customizePromptLaunchRequested = false
        }
    }

    /**
     * Shown inside the keyboard when a new copy arrives while the user's clipboard
     * limit is already reached. Offers "Increase limit" (opens the app) and
     * "Clear old" (removes old clips, then keeps the new text).
     */
    private fun showClipboardLimitNotice(newText: String, force: Boolean = false) {
        if (clipLimitBanner == null || (!force && !isInputViewShown)) {
            // Keyboard is not on screen — hold the clip instead of silently saving
            // it, and show the notice the next time the input view starts.
            val older = pendingLimitClip
            pendingLimitClip = newText
            if (older != null && older != newText) {
                serviceScope?.launch {
                    deps.clipboardRepository.saveEntry(content = older)
                }
            }
            return
        }
        // Never lose an earlier held clip — store it first (auto-evicts oldest).
        flushPendingLimitClip()
        pendingLimitClip = newText
        val limit = deps.settingsRepository.settings.value.clipboard.maxUnpinnedEntries
        val atMax = limit >= 200
        clipLimitMessage?.text = if (atMax) {
            "📋 Clipboard limit is full ($limit). Clear old clips to copy the new text."
        } else {
            "📋 Clipboard limit reached ($limit). Increase limit or clear old clips to keep copying."
        }
        clipLimitIncreaseBtn?.visibility = if (atMax) View.GONE else View.VISIBLE
        clipLimitBanner?.let { banner ->
            banner.visibility = View.VISIBLE
            banner.removeCallbacks(clipLimitHideRunnable)
            banner.postDelayed(clipLimitHideRunnable, 12_000L)
        }
    }

    private fun flushPendingLimitClip() {
        val pending = pendingLimitClip ?: return
        pendingLimitClip = null
        serviceScope?.launch {
            deps.clipboardRepository.saveEntry(content = pending)
        }
    }

    private fun hideClipLimitBanner(savePending: Boolean) {
        clipLimitBanner?.removeCallbacks(clipLimitHideRunnable)
        clipLimitBanner?.visibility = View.GONE
        if (savePending) flushPendingLimitClip()
    }

    private fun clearOldClipsAndKeepNewest() {
        clipLimitBanner?.removeCallbacks(clipLimitHideRunnable)
        clipLimitBanner?.visibility = View.GONE
        val pending = pendingLimitClip
        pendingLimitClip = null
        serviceScope?.launch {
            deps.clipboardRepository.clearUnpinned()
            if (pending != null) {
                deps.clipboardRepository.saveEntry(content = pending)
            }
            mainHandler.post {
                Toast.makeText(this@KeyboardService, "Old clipboard clips cleared", Toast.LENGTH_SHORT).show()
            }
        }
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
        flushPendingLimitClip()
        clipLimitBanner?.removeCallbacks(clipLimitHideRunnable)
        clipLimitBanner?.visibility = View.GONE
        stopVoiceListening()
        aiAssistantJob?.cancel()
        clearComposingState()
        keyboardView?.resetTouches()
        keyboardView?.releaseRenderCaches()
        panelHost?.dismissPopups()
        stateMachine.onFinishSession()
        activeEngine().resetComposition()
        serviceScope?.launch {
            deps.modelManager?.unloadAllHeavyModels()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.dismissPopups()
        panelHost?.dismissPopups()
        keyboardView?.requestLayout()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            keyboardView?.releaseRenderCaches()
            toolbarView?.releaseCaches()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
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
        glideJob?.cancel()
        themeLoadJob?.cancel()
        clipboardLoadJob?.cancel()
        aiAssistantJob?.cancel()
        pendingLimitClip?.let { held ->
            pendingLimitClip = null
            runCatching {
                runBlocking { deps.clipboardRepository.saveEntry(content = held) }
            }
        }
        serviceScope?.cancel()
        serviceScope = null
        toolbarView = null
        panelHost = null
        keyboardView?.dismissPopups()
        keyboardView = null
        floatingHandleBar = null
        floatingTitleText = null
        floatingDockBtn = null
        oneHandedGutter = null
        gutterExpandBtn = null
        gutterSwapBtn = null
        keyboardCardWrapper = null
        dockedOuterRow = null
        rootFrame = null
        releaseCachedBitmap()
        super.onDestroy()
    }

    // --- TouchCallbacks ---

    override fun onKeyDownVisual(key: PositionedKey) {
        val settings = deps.settingsRepository.settings.value
        val typing = settings.typing
        val adv = settings.advanced
        val hapticOn = typing.hapticEnabled && !(adv.gamingModeEnabled && adv.gamingDisableHaptics)
        val soundOn = typing.soundEnabled && !(adv.gamingModeEnabled && adv.gamingDisableSound)
        feedbackController.performHaptic(hapticOn, typing.hapticIntensity)
        feedbackController.performKeySound(soundOn, typing.soundVolume, key.spec.isFunctional)

        if (key.spec.type == KeyType.CHARACTER && !adv.gamingModeEnabled) {
            val state = stateMachine.state.value
            val label = if (state.isUppercaseActive) key.spec.shiftedLabel else key.spec.primaryLabel
            keyboardView?.showKeyPreview(key, label)
        } else {
            keyboardView?.dismissPopups()
        }
    }

    override fun onKeyCommit(key: PositionedKey) {
        lastSwipedToken = ""
        lastSwipedHasTrailingSpace = false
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
                        // Show the styled composing word live (raw word stays in state).
                        inputController.setComposingText(styleTypedText(composing, currentState), 1)
                        stateMachine.updateComposingWord(composing)
                        requestSuggestionsAsync(composing)
                    }
                    committed != null -> {
                        if (currentState.composingWord.isNotEmpty() && !currentState.isPasswordField) {
                            commitPendingHinglishBeforeDelimiter(committed)
                            val trailing = committed.lastOrNull()
                            if (trailing == ' ' || trailing == '\n') {
                                pushWordToTrackedHistory(currentState.composingWord)
                                trackedCurrentToken = ""
                            } else {
                                trackedCurrentToken = ""
                            }
                            clearComposingState()
                            evaluateIntelligenceForCursor(
                                isPasswordField = currentState.isPasswordField,
                                forceNextWord = true
                            )
                        } else {
                            val styled = styleTypedText(committed, currentState)
                            inputController.commitText(styled, 1)
                            pendingShortcut = null
                            if (!currentState.isPasswordField) {
                                val firstChar = committed.firstOrNull()
                                if (firstChar != null && !firstChar.isWhitespace()) {
                                    if (isWordTokenChar(firstChar)) {
                                        trackedCurrentToken += committed
                                        evaluateIntelligenceForCursor(
                                            isPasswordField = false,
                                            forcedToken = trackedCurrentToken
                                        )
                                    } else {
                                        if (trackedCurrentToken.isNotEmpty()) {
                                            pushWordToTrackedHistory(trackedCurrentToken)
                                            trackedCurrentToken = ""
                                        }
                                        // Still evaluate non-space triggers like @mail, /addr, .sig or next-word after punctuation
                                        evaluateIntelligenceForCursor(
                                            isPasswordField = false,
                                            forceNextWord = false
                                        )
                                    }
                                } else {
                                    if (trackedCurrentToken.isNotEmpty()) {
                                        pushWordToTrackedHistory(trackedCurrentToken)
                                        trackedCurrentToken = ""
                                    }
                                    evaluateIntelligenceForCursor(
                                        isPasswordField = false,
                                        forceNextWord = true
                                    )
                                }
                            } else {
                                trackedCurrentToken = ""
                            }
                        }
                    }
                }

                val isLetter = spec.primaryLabel.length == 1 && spec.primaryLabel[0].isLetter()
                stateMachine.onCharacterCommitted(isLetter)
            }

            KeyType.SPACE -> {
                val learningAllowed = deps.privacyController.activePolicy.value.allowLearningAndHistory && !currentState.isPasswordField
                val beforeWords = if (learningAllowed) {
                    extractLastTwoWords(inputController.getTextBeforeCursor(64))
                } else {
                    emptyList()
                }
                if (currentState.composingWord.isNotEmpty()) {
                    val composingShortcut = deps.shortcutRepository.findMatchingTrigger(currentState.composingWord)
                        ?.takeIf { !it.requireConfirm && !currentState.isPasswordField }
                    if (composingShortcut != null && tryExpandShortcut(composingShortcut, trailingSpace = true)) {
                        trackedCurrentToken = ""
                        clearComposingState()
                        evaluateIntelligenceForCursor(currentState.isPasswordField, forceNextWord = true)
                    } else {
                        val committedToken = latestSuggestions
                            .firstOrNull { it.sourceComposing == currentState.composingWord && it.isTransliteration }
                            ?.takeIf { deps.settingsRepository.settings.value.hinglishAutoConvertOnSpace && currentState.activeLanguage == LanguageId.HINGLISH }
                            ?.text ?: currentState.composingWord
                        commitPendingHinglishBeforeDelimiter(" ")
                        if (learningAllowed) {
                            deps.predictionEngine.recordCommittedWord(
                                previousWord = beforeWords.dropLast(1).lastOrNull(),
                                committedWord = committedToken,
                                language = currentState.activeLanguage
                            )
                        }
                        clearComposingState()
                        evaluateIntelligenceForCursor(currentState.isPasswordField)
                    }
                } else {
                    val beforeToken = if (!currentState.isPasswordField) {
                        extractTrailingNonSpaceToken(inputController.getTextBeforeCursor(32))
                    } else {
                        ""
                    }
                    val resolvedShortcut = pendingShortcut
                        ?: if (beforeToken.isNotEmpty()) deps.shortcutRepository.findMatchingTrigger(beforeToken) else null
                    val autoShortcut = resolvedShortcut?.takeIf { !it.requireConfirm && !currentState.isPasswordField }
                    if (autoShortcut != null && tryExpandShortcut(autoShortcut, trailingSpace = true)) {
                        trackedCurrentToken = ""
                        clearComposingState()
                        evaluateIntelligenceForCursor(currentState.isPasswordField, forceNextWord = true)
                    } else {
                        val wordToLearn = trackedCurrentToken.ifBlank { beforeWords.lastOrNull().orEmpty() }
                        if (learningAllowed && wordToLearn.isNotEmpty()) {
                            deps.predictionEngine.recordCommittedWord(
                                previousWord = trackedPrevWord1.ifBlank { beforeWords.dropLast(1).lastOrNull() },
                                committedWord = wordToLearn,
                                language = currentState.activeLanguage
                            )
                        }
                        if (wordToLearn.isNotEmpty()) {
                            pushWordToTrackedHistory(wordToLearn)
                        }
                        trackedCurrentToken = ""
                        inputController.commitText(" ", 1)
                        pendingShortcut = null
                        evaluateIntelligenceForCursor(
                            isPasswordField = currentState.isPasswordField,
                            forceNextWord = true
                        )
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
                val learningAllowed = deps.privacyController.activePolicy.value.allowLearningAndHistory && !currentState.isPasswordField
                if (currentState.composingWord.isNotEmpty()) {
                    val beforeWords = if (learningAllowed) extractLastTwoWords(inputController.getTextBeforeCursor(64)) else emptyList()
                    commitPendingHinglishBeforeDelimiter("")
                    if (learningAllowed) {
                        deps.predictionEngine.recordCommittedWord(
                            previousWord = beforeWords.dropLast(1).lastOrNull(),
                            committedWord = currentState.composingWord,
                            language = currentState.activeLanguage
                        )
                    }
                    clearComposingState()
                } else if (learningAllowed) {
                    val beforeWords = extractLastTwoWords(inputController.getTextBeforeCursor(64))
                    val lastWord = trackedCurrentToken.ifBlank { beforeWords.lastOrNull().orEmpty() }
                    if (lastWord.isNotEmpty()) {
                        deps.predictionEngine.recordCommittedWord(
                            previousWord = trackedPrevWord1.ifBlank { beforeWords.dropLast(1).lastOrNull() },
                            committedWord = lastWord,
                            language = currentState.activeLanguage
                        )
                        pushWordToTrackedHistory(lastWord)
                    }
                }
                trackedCurrentToken = ""
                inputController.sendEnterKey()
                evaluateIntelligenceForCursor(
                    isPasswordField = currentState.isPasswordField,
                    forceNextWord = true
                )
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
            result.commitText?.let { rawText ->
                inputController.commitText(styleTypedText(rawText, state), 1)
            }
            val isLetter = chosen.length == 1 && chosen[0].isLetter()
            stateMachine.onCharacterCommitted(isLetter)
        }
    }

    override fun onPopupDismiss() {
        activeAlternateOptions = emptyList()
        keyboardView?.dismissPopups()
    }

    override fun onBackspaceRepeat() {
        val settings = deps.settingsRepository.settings.value
        val typing = settings.typing
        val adv = settings.advanced
        val hapticOn = typing.hapticEnabled && !(adv.gamingModeEnabled && adv.gamingDisableHaptics)
        feedbackController.performHaptic(hapticOn, typing.hapticIntensity, baseDurationMs = 8L)
        if (inlineSearchActive) {
            if (inlineSearchQuery.isNotEmpty()) {
                inlineSearchQuery = inlineSearchQuery.dropLast(1)
                refreshActivePanelSearch()
            }
            return
        }
        handleBackspace()
    }

    override fun onCursorGestureStateChanged(active: Boolean) {
        stateMachine.setCursorGestureActive(active)
        if (active) {
            keyboardView?.dismissPopups()
            val state = stateMachine.state.value
            if (state.composingWord.isNotEmpty()) {
                inputController.finishComposingText()
                clearComposingState()
            }
        }
    }

    override fun onCursorStep(deltaSteps: Int) {
        if (deltaSteps == 0) return
        if (inputController.moveHorizontal(deltaSteps)) {
            val settings = deps.settingsRepository.settings.value
            val adv = settings.advanced
            val hapticOn = settings.typing.hapticEnabled && !(adv.gamingModeEnabled && adv.gamingDisableHaptics)
            feedbackController.performHaptic(hapticOn, settings.typing.hapticIntensity, baseDurationMs = 5L)
        }
    }

    override fun onPressedKeysChanged(pressedIds: Set<String>) {
        keyboardView?.updatePressedKeys(pressedIds)
    }

    override fun onSwipeHorizontalToNumbers(toNumbers: Boolean) {
        val currentMode = stateMachine.state.value.keyboardMode
        if (toNumbers && currentMode != KeyboardMode.NUMBER_PAD) {
            inlineSearchActive = false
            inlineSearchQuery = ""
            stateMachine.setKeyboardMode(KeyboardMode.NUMBER_PAD)
            val typing = deps.settingsRepository.settings.value.typing
            feedbackController.performHaptic(typing.hapticEnabled, typing.hapticIntensity, baseDurationMs = 10L)
        } else if (!toNumbers && currentMode == KeyboardMode.NUMBER_PAD) {
            stateMachine.setKeyboardMode(KeyboardMode.ALPHA)
            val typing = deps.settingsRepository.settings.value.typing
            feedbackController.performHaptic(typing.hapticEnabled, typing.hapticIntensity, baseDurationMs = 10L)
        }
    }

    override fun onSwipeGlideStart(key: PositionedKey, x: Float, y: Float) {
        glideJob?.cancel()
        activeGlideChars.clear()
        activeGlidePoints.clear()
        glideShiftState = stateMachine.state.value.shiftState
        val ch = key.spec.primaryLabel.firstOrNull()?.lowercaseChar()
        if (ch != null && ch.isLetter()) {
            activeGlideChars.append(ch)
        }
        activeGlidePoints.add(x to y)
        keyboardView?.startGlideTrail(x, y)
    }

    override fun onSwipeGlideMove(key: PositionedKey?, x: Float, y: Float) {
        if (key != null &&
            key.spec.type == KeyType.CHARACTER &&
            key.spec.primaryLabel.length == 1 &&
            key.spec.primaryLabel[0].isLetter()
        ) {
            val ch = key.spec.primaryLabel[0].lowercaseChar()
            if (activeGlideChars.isEmpty() || activeGlideChars[activeGlideChars.lastIndex] != ch) {
                activeGlideChars.append(ch)
            }
        }
        if (activeGlidePoints.size < 160) {
            activeGlidePoints.add(x to y)
        }
        keyboardView?.appendGlideTrail(x, y)
    }

    override fun onSwipeGlideEnd(cancelled: Boolean) {
        keyboardView?.clearGlideTrail()
        val swipedChars = activeGlideChars.toString()
        val points = activeGlidePoints.toList()
        activeGlideChars.clear()
        activeGlidePoints.clear()
        if (cancelled || swipedChars.length < 2 || points.size < 2) return

        val kb = keyboardView ?: return
        val centers = kb.getLetterKeyCenters()
        val keyWidthPx = kb.getAverageKeyWidthPx()
        if (centers.isEmpty()) return

        val snapshotState = stateMachine.state.value
        if (snapshotState.isPasswordField || inlineSearchActive) return
        val capturedShift = glideShiftState
        val scope = serviceScope ?: return

        glideJob = scope.launch {
            val candidates = withContext(deps.dispatchers.default) {
                deps.predictionEngine.predictGlideWords(
                    swipedChars = swipedChars,
                    keyPath = points,
                    keyCenters = centers,
                    keyWidthPx = keyWidthPx,
                    language = snapshotState.activeLanguage,
                    maxResults = 4
                )
            }
            if (candidates.isEmpty()) return@launch

            val topRaw = candidates.first().text
            val casedTop = applyGlideShift(topRaw, capturedShift)
            val styledTop = styleTypedText(casedTop, snapshotState)

            if (snapshotState.composingWord.isNotEmpty()) {
                inputController.finishComposingText()
                clearComposingState()
            }

            val before = inputController.getTextBeforeCursor(24)
            val needsLeadingSpace = before.isNotEmpty() &&
                !before.last().isWhitespace() &&
                before.last() !in "([\"'/"

            val learningAllowed = deps.privacyController.activePolicy.value.allowLearningAndHistory &&
                !snapshotState.isPasswordField
            if (learningAllowed) {
                val prevWord = extractLastTwoWords(before).lastOrNull() ?: trackedPrevWord1.takeIf { it.isNotEmpty() }
                deps.predictionEngine.recordCommittedWord(
                    previousWord = prevWord,
                    committedWord = casedTop,
                    language = snapshotState.activeLanguage
                )
            }

            val commitChunk = buildString {
                if (needsLeadingSpace) append(' ')
                append(styledTop)
                append(' ')
            }
            inputController.commitText(commitChunk, 1)
            lastSwipedToken = casedTop
            lastSwipedHasTrailingSpace = true
            pushWordToTrackedHistory(casedTop)
            trackedCurrentToken = ""
            if (capturedShift == ShiftState.SHIFTED_ONCE) {
                stateMachine.onCharacterCommitted(isLetter = true)
            }

            val settings = deps.settingsRepository.settings.value
            val gamingSuppressHaptic = settings.advanced.gamingModeEnabled && settings.advanced.gamingDisableHaptics
            feedbackController.performHaptic(
                settings.typing.hapticEnabled && !gamingSuppressHaptic,
                settings.typing.hapticIntensity,
                baseDurationMs = 8L
            )

            val altChips = candidates.drop(1).take(3).map { cand ->
                val altCased = applyGlideShift(cand.text, capturedShift)
                SuggestionChip(
                    text = altCased,
                    sourceComposing = casedTop,
                    isPrimary = false
                )
            }
            if (altChips.isNotEmpty()) {
                latestSuggestions = altChips
                updateToolbarNow()
            } else {
                evaluateIntelligenceForCursor(isPasswordField = false, forceNextWord = true)
            }
        }
    }

    private fun applyGlideShift(word: String, shift: ShiftState): String {
        return when (shift) {
            ShiftState.CAPS_LOCK -> word.uppercase()
            ShiftState.SHIFTED_ONCE -> word.replaceFirstChar { it.uppercaseChar() }
            ShiftState.LOWERCASE -> word
        }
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
            PanelMode.MODES -> panelHost?.updateAdvancedModes(
                deps.settingsRepository.settings.value.advanced,
                stateMachine.state.value.isIncognito
            )
            PanelMode.HANDWRITING -> panelHost?.updateHandwritingState(
                stateMachine.state.value.activeLanguage,
                emptyList()
            )
            PanelMode.KAOMOJI_SYMBOLS,
            PanelMode.NONE -> Unit
        }
    }

    override fun onBackspaceKey() {
        handleBackspace()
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

    override fun onSelectEmojiSkinTone(tone: EmojiSkinTone) {
        deps.settingsRepository.update { cur ->
            cur.copy(toolbar = cur.toolbar.copy(defaultEmojiSkinTone = tone))
        }
    }

    override fun onClearEmojiHistory() {
        serviceScope?.launch {
            deps.emojiUsageRepository.clearHistory()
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

    override fun resolveGifFile(relativePath: String): File? {
        return deps.localGifRepository.resolveGifFile(relativePath)
    }

    override fun onOpenSettingsProductivity() {
        openSettingsTab("productivity")
    }

    override fun onOpenSettingsMain() {
        openSettingsTab("settings")
    }

    override fun onOpenSettingsThemes() {
        openSettingsTab("themes")
    }

    override fun onOpenSettingsPrivacy() {
        openSettingsTab("privacy")
    }

    override fun onOpenSettingsToolbar() {
        openSettingsTab("toolbar")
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
        if (stateMachine.state.value.composingWord.isNotEmpty()) {
            inputController.finishComposingText()
            clearComposingState()
        }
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

    override fun onTriggerVoice() {
        toggleVoiceTyping()
    }

    override fun onToggleNumberPad() {
        inlineSearchActive = false
        inlineSearchQuery = ""
        stateMachine.toggleNumberPad()
    }

    override fun onSetFormFactor(formFactor: LayoutFormFactor) {
        deps.settingsRepository.update { cur ->
            cur.copy(advanced = cur.advanced.copy(formFactor = formFactor))
        }
        stateMachine.setFormFactor(formFactor)
    }

    override fun onToggleGamingMode(enabled: Boolean) {
        deps.settingsRepository.update { cur ->
            cur.copy(advanced = cur.advanced.copy(gamingModeEnabled = enabled))
        }
        stateMachine.setGamingMode(enabled)
        if (enabled) {
            suggestionJob?.cancel()
            latestSuggestions = emptyList()
            keyboardView?.dismissPopups()
            updateToolbarNow()
        }
    }

    override fun onToggleCursorGesture(enabled: Boolean) {
        deps.settingsRepository.update { cur ->
            cur.copy(advanced = cur.advanced.copy(cursorGestureEnabled = enabled))
        }
    }

    override fun onToggleIncognitoMode(enabled: Boolean) {
        deps.settingsRepository.update { cur ->
            cur.copy(incognitoMode = enabled)
        }
        deps.privacyController.setIncognito(enabled)
        stateMachine.setIncognito(enabled)
    }

    override fun onHandwritingStrokesChanged(strokes: List<List<StrokePoint>>, language: LanguageId) {
        if (strokes.isEmpty()) {
            panelHost?.updateHandwritingState(language, emptyList())
            return
        }
        val scope = serviceScope ?: return
        scope.launch {
            val candidates = withContext(deps.dispatchers.default) {
                val base = HandwritingRecognizer.recognizeCandidates(strokes, language, maxResults = 5)
                if (base.isNotEmpty()) {
                    val completions = deps.predictionEngine.getCompletions(base.first(), language, 2).map { it.text }
                    (base + completions).distinct().take(5)
                } else {
                    base
                }
            }
            panelHost?.updateHandwritingState(language, candidates)
        }
    }

    override fun onCommitHandwritingCandidate(text: String) {
        val state = stateMachine.state.value
        inputController.commitText(styleTypedText(text, state), 1)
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

    private fun evaluateIntelligenceForCursor(
        isPasswordField: Boolean,
        forcedToken: String? = null,
        forceNextWord: Boolean = false
    ) {
        val gamingMode = deps.settingsRepository.settings.value.advanced.gamingModeEnabled
        if (isPasswordField || gamingMode || !deps.privacyController.activePolicy.value.allowSuggestions) {
            pendingShortcut = null
            latestSuggestions = emptyList()
            updateToolbarNow()
            return
        }

        val state = stateMachine.state.value
        val ai = deps.settingsRepository.settings.value.ai
        val needBeforeCtx = forcedToken.isNullOrEmpty() || forceNextWord || ai.autoSpellCorrectionEnabled || ai.nextWordPredictionEnabled
        val before = if (needBeforeCtx) inputController.getTextBeforeCursor(64).toString() else ""
        val nonSpaceToken = if (before.isNotEmpty()) extractTrailingNonSpaceToken(before) else ""
        val rawCursorToken = if (before.isNotEmpty()) extractTrailingToken(before) else ""
        val token = when {
            forceNextWord -> ""
            !forcedToken.isNullOrEmpty() -> forcedToken
            rawCursorToken.isNotEmpty() -> rawCursorToken
            else -> ""
        }
        val shortcutMatch = if (!forceNextWord) {
            (nonSpaceToken.takeIf { it.isNotEmpty() }?.let { deps.shortcutRepository.findMatchingTrigger(it) })
                ?: (token.takeIf { it.isNotEmpty() }?.let { deps.shortcutRepository.findMatchingTrigger(it) })
        } else {
            null
        }
        pendingShortcut = shortcutMatch

        val expectedRevision = stateMachine.currentRevision
        val scope = serviceScope ?: return
        val cachedPrev1 = trackedPrevWord1
        val cachedPrev2 = trackedPrevWord2
        val targetLangs = resolveSuggestionLanguages(state.activeLanguage, ai.suggestionLanguageMode, ai.customSuggestionLanguages)
        val wantsDevanagariForLatin = LanguageId.HINDI in targetLangs &&
            (ai.suggestionLanguageMode != SuggestionLanguageMode.AUTO_KEYBOARD || state.activeLanguage == LanguageId.HINGLISH)

        suggestionJob?.cancel()
        suggestionJob = scope.launch(deps.dispatchers.mainImmediate) {
            val chips = buildList {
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
                    // 1. Exact known typo correction (when English suggestions active)
                    if (ai.autoSpellCorrectionEnabled && LanguageId.ENGLISH in targetLangs && token.length >= 2) {
                        deps.spellChecker.getExactTypo(token, LanguageId.ENGLISH)?.let { exact ->
                            add(
                                SuggestionChip(
                                    text = exact,
                                    sourceComposing = token,
                                    isSpellingCorrection = true,
                                    isPrimary = size == 0
                                )
                            )
                        }
                    }
                    // 2. Real-time smart word completions honoring SuggestionLanguageMode
                    if (ai.smartWordSuggestionsEnabled) {
                        if (wantsDevanagariForLatin && token.all { it in 'a'..'z' || it in 'A'..'Z' }) {
                            val hiTranslit = deps.languageEngines[LanguageId.HINGLISH]
                                ?.getSuggestions(token, maxResults = 2)
                                .orEmpty()
                                .filter { it.text.any { ch -> ch in '\u0900'..'\u097F' } }
                            hiTranslit.forEach { tr ->
                                if (size < 3 && none { it.text == tr.text }) {
                                    add(
                                        SuggestionChip(
                                            text = tr.text,
                                            sourceComposing = token,
                                            isTransliteration = true,
                                            isPrimary = size == 0
                                        )
                                    )
                                }
                            }
                        }
                        for (lang in targetLangs) {
                            if (size >= 3) break
                            val completions = deps.predictionEngine.getCompletions(
                                prefix = token,
                                language = lang,
                                maxResults = 3
                            )
                            completions.forEach { cand ->
                                val langOk = if (lang == LanguageId.HINDI) {
                                    cand.text.any { it in '\u0900'..'\u097F' }
                                } else {
                                    true
                                }
                                if (langOk && size < 3 && none { it.text.equals(cand.text, ignoreCase = false) }) {
                                    add(
                                        SuggestionChip(
                                            text = cand.text,
                                            sourceComposing = token,
                                            isPrimary = size == 0
                                        )
                                    )
                                }
                            }
                        }
                    }
                    // 3. Fuzzy edit-distance spelling suggestions when English active
                    if (ai.autoSpellCorrectionEnabled && LanguageId.ENGLISH in targetLangs && token.length >= 2 && size < 3) {
                        val midSentenceCap = isMidSentenceCapitalized(before, token)
                        val corrections = deps.spellChecker.getCorrections(
                            word = token,
                            language = LanguageId.ENGLISH,
                            isMidSentenceCapitalized = midSentenceCap,
                            maxResults = 2
                        )
                        corrections.forEach { corr ->
                            if (size < 3 && none { it.text.equals(corr, ignoreCase = false) }) {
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
                } else if (
                    ai.nextWordPredictionEnabled &&
                    before.isNotBlank() &&
                    (forceNextWord || before.last().isWhitespace() || before.last() in ".!?।,")
                ) {
                    val cursorPrev = extractLastTwoWords(before)
                    if (cursorPrev.isNotEmpty()) {
                        for (lang in targetLangs) {
                            if (size >= 3) break
                            val nextWords = deps.predictionEngine.predictNextWords(
                                previousWords = cursorPrev,
                                language = lang,
                                maxResults = 3
                            )
                            nextWords.forEach { cand ->
                                val langOk = if (lang == LanguageId.HINDI) {
                                    cand.text.any { it in '\u0900'..'\u097F' }
                                } else {
                                    true
                                }
                                if (langOk && size < 3 && none { it.text == cand.text }) {
                                    add(
                                        SuggestionChip(
                                            text = cand.text,
                                            sourceComposing = "",
                                            isNextWordPrediction = true,
                                            isPrimary = size == 0
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }.take(3)
            if (stateMachine.currentRevision == expectedRevision) {
                latestSuggestions = chips
                updateToolbarNow()
            }
        }
    }

    private fun resolveSuggestionLanguages(
        keyboardLang: LanguageId,
        mode: SuggestionLanguageMode,
        customLangs: List<LanguageId>
    ): List<LanguageId> = when (mode) {
        SuggestionLanguageMode.AUTO_KEYBOARD -> listOf(keyboardLang)
        SuggestionLanguageMode.ENGLISH_ONLY -> listOf(LanguageId.ENGLISH)
        SuggestionLanguageMode.HINDI_ONLY -> listOf(LanguageId.HINDI)
        SuggestionLanguageMode.HINGLISH_ONLY -> listOf(LanguageId.HINGLISH)
        SuggestionLanguageMode.EN_AND_HINGLISH -> listOf(LanguageId.ENGLISH, LanguageId.HINGLISH)
        SuggestionLanguageMode.ALL_COMBINED -> listOf(
            keyboardLang,
            LanguageId.ENGLISH,
            LanguageId.HINGLISH,
            LanguageId.HINDI
        ).distinct()
        SuggestionLanguageMode.CUSTOM_COMBINATION -> customLangs.ifEmpty { listOf(keyboardLang) }
    }

    private fun pushWordToTrackedHistory(word: String) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        trackedPrevWord2 = trackedPrevWord1
        trackedPrevWord1 = clean
    }

    private fun isWordTokenChar(ch: Char): Boolean {
        val type = Character.getType(ch).toByte()
        return ch.isLetterOrDigit() ||
            ch == '_' ||
            ch == '-' ||
            ch == '\'' ||
            ch in '\u0900'..'\u097F' ||
            type == Character.NON_SPACING_MARK ||
            type == Character.COMBINING_SPACING_MARK
    }

    private fun isMidSentenceCapitalized(before: String, token: String): Boolean {
        if (token.isEmpty() || !token.first().isUpperCase()) return false
        val prefixBeforeToken = before.dropLast(token.length).trimEnd()
        if (prefixBeforeToken.isEmpty()) return false
        val lastPunct = prefixBeforeToken.last()
        return lastPunct != '.' && lastPunct != '!' && lastPunct != '?' && lastPunct != '\n' && lastPunct != '।'
    }

    private fun tryExpandShortcut(shortcut: CustomShortcutItem, trailingSpace: Boolean): Boolean {
        val currentState = stateMachine.state.value
        val composing = currentState.composingWord
        if (composing.equals(shortcut.trigger, ignoreCase = true)) {
            inputController.setComposingText("", 1)
            inputController.finishComposingText()
            clearComposingState()
            val output = if (trailingSpace) "${shortcut.expansion} " else shortcut.expansion
            inputController.commitText(styleTypedText(output, currentState), 1)
            pendingShortcut = null
            trackedCurrentToken = ""
            return true
        }
        val before = inputController.getTextBeforeCursor(shortcut.trigger.length + 8)
        val nonSpaceToken = extractTrailingNonSpaceToken(before)
        val wordToken = extractTrailingToken(before)
        val styledTrigger = styleTypedText(shortcut.trigger, currentState)
        val matchedToken = when {
            nonSpaceToken.equals(shortcut.trigger, ignoreCase = true) ||
                nonSpaceToken.equals(styledTrigger, ignoreCase = true) -> nonSpaceToken
            wordToken.equals(shortcut.trigger, ignoreCase = true) ||
                wordToken.equals(styledTrigger, ignoreCase = true) -> wordToken
            trackedCurrentToken.equals(shortcut.trigger, ignoreCase = true) -> trackedCurrentToken
            else -> ""
        }
        if (matchedToken.isEmpty()) return false
        inputController.deleteBeforeCursor(matchedToken.codePointCount(0, matchedToken.length))
        val output = if (trailingSpace) "${shortcut.expansion} " else shortcut.expansion
        inputController.commitText(styleTypedText(output, currentState), 1)
        pendingShortcut = null
        trackedCurrentToken = ""
        return true
    }

    private fun extractTrailingNonSpaceToken(before: CharSequence): String {
        if (before.isEmpty()) return ""
        var i = before.length - 1
        while (i >= 0 && !before[i].isWhitespace()) i--
        return before.subSequence(i + 1, before.length).toString()
    }

    private fun extractTrailingToken(before: CharSequence): String {
        if (before.isEmpty()) return ""
        var i = before.length - 1
        while (i >= 0) {
            if (!isWordTokenChar(before[i])) break
            i--
        }
        return before.subSequence(i + 1, before.length).toString()
    }

    private fun extractLastTwoWords(before: CharSequence): List<String> {
        if (before.isEmpty()) return emptyList()
        var end = before.length - 1
        while (end >= 0 && before[end].isWhitespace()) end--
        if (end < 0) return emptyList()
        var start = end
        while (start >= 0 && !before[start].isWhitespace()) start--
        val last = before.subSequence(start + 1, end + 1).toString()

        var end2 = start - 1
        while (end2 >= 0 && before[end2].isWhitespace()) end2--
        if (end2 < 0) return listOf(last)
        var start2 = end2
        while (start2 >= 0 && !before[start2].isWhitespace()) start2--
        val prev = before.subSequence(start2 + 1, end2 + 1).toString()
        return listOf(prev, last)
    }

    private fun applyThemeAsync(theme: ThemeConfig, rgbAnimationsEnabled: Boolean) {
        val appPrefs = deps.settingsRepository.settings.value.appearance
        val effectiveFontName = appPrefs.overrideFontName ?: theme.fontName
        val effectiveFontPath = if (appPrefs.overrideFontName != null) {
            if (appPrefs.overrideFontName == FontOption.CUSTOM.id) appPrefs.overrideCustomFontPath else null
        } else {
            theme.customFontPath
        }
        val renderKey = "${theme.id}|${theme.type}|${theme.transparency}|${theme.keyStyle}|${theme.showKeyBorders}|${theme.backgroundColor}|${theme.backgroundSecondaryColor}|${theme.keyBackgroundColor}|${theme.keyTextColor}|${theme.accentColor}|${theme.backgroundPath}|$effectiveFontName|$effectiveFontPath|$rgbAnimationsEnabled"
        if (renderKey == lastAppliedThemeRenderKey) return
        lastAppliedThemeRenderKey = renderKey

        themeLoadJob?.cancel()
        val scope = serviceScope ?: return
        themeLoadJob = scope.launch {
            val resolvedBgPath = if (theme.type == ThemeType.CUSTOM_PHOTO) {
                deps.themeRepository.resolveBackgroundPath(theme.backgroundPath)
            } else {
                null
            }
            val resolvedFontPath = deps.themeRepository.resolveFontPath(effectiveFontPath)

            val (bitmap, typeface, fallbackToDefault) = withContext(deps.dispatchers.io) {
                val bmp = loadCachedBitmap(resolvedBgPath)
                val customMissing = theme.type == ThemeType.CUSTOM_PHOTO && bmp == null
                val tf = loadCachedTypeface(effectiveFontName, resolvedFontPath)
                Triple(bmp, tf, customMissing)
            }

            val finalTheme = if (fallbackToDefault) BuiltInThemes.Dark else theme
            val tokens = finalTheme.toTokens()
            keyboardView?.applyTheme(tokens, bitmap, typeface, rgbAnimationsEnabled)
            toolbarView?.applyTheme(tokens, typeface)
            panelHost?.applyTheme(tokens)
            applyModeContainerTheme(tokens)
        }
    }

    private fun applyBottomPadding(bottomPaddingDp: Float, bgColor: Int) {
        val root = rootFrame ?: return
        val formFactor = deps.settingsRepository.settings.value.advanced.formFactor
        val px = if (formFactor == LayoutFormFactor.FLOATING) {
            0
        } else {
            (bottomPaddingDp.coerceIn(0f, 48f) * resources.displayMetrics.density + 0.5f).toInt()
        }
        if (formFactor == LayoutFormFactor.FLOATING) {
            root.background = null
        } else {
            root.setBackgroundColor(bgColor)
        }
        if (root.paddingBottom != px) {
            root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, px)
            root.requestLayout()
        }
    }

    private fun applyModeContainerTheme(tokens: KeyboardThemeTokens) {
        val density = resources.displayMetrics.density
        val formFactor = deps.settingsRepository.settings.value.advanced.formFactor
        val isFloating = formFactor == LayoutFormFactor.FLOATING
        val cornerDp = when (formFactor) {
            LayoutFormFactor.FLOATING -> 22f
            LayoutFormFactor.ONE_HANDED_LEFT,
            LayoutFormFactor.ONE_HANDED_RIGHT,
            LayoutFormFactor.SPLIT -> 20f
            LayoutFormFactor.DOCKED -> 0f
        }
        val cornerPx = cornerDp * density
        keyboardCardWrapper?.apply {
            if (cornerPx > 0f) {
                background = GradientDrawable().apply {
                    setColor(tokens.backgroundColor)
                    cornerRadius = cornerPx
                    if (isFloating) {
                        setStroke((1.5f * density).toInt().coerceAtLeast(1), tokens.accentColor)
                    } else {
                        setStroke((1f * density).toInt().coerceAtLeast(1), (tokens.accentColor and 0x00FFFFFF) or (0x44 shl 24))
                    }
                }
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                    }
                }
                clipToOutline = true
            } else {
                background = null
                clipToOutline = false
            }
        }
        applyBottomPadding(deps.settingsRepository.settings.value.typing.keyboardBottomPaddingDp, tokens.backgroundColor)

        // Match IME system navigation bar seamlessly to keyboard surface
        window?.window?.let { imeWin ->
            @Suppress("DEPRECATION")
            imeWin.navigationBarColor = tokens.backgroundColor
            val bg = tokens.backgroundColor
            val r = ((bg ushr 16) and 0xFF) / 255.0
            val g = ((bg ushr 8) and 0xFF) / 255.0
            val b = (bg and 0xFF) / 255.0
            val isLightBg = (0.2126 * r + 0.7152 * g + 0.0722 * b) > 0.52
            WindowCompat.getInsetsController(imeWin, imeWin.decorView).isAppearanceLightNavigationBars = isLightBg
        }

        val ac = tokens.accentColor
        val ar = ((ac ushr 16) and 0xFF) / 255.0
        val ag = ((ac ushr 8) and 0xFF) / 255.0
        val ab = (ac and 0xFF) / 255.0
        val onAccent = if ((0.2126 * ar + 0.7152 * ag + 0.0722 * ab) > 0.56) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()

        floatingHandleBar?.setBackgroundColor(tokens.functionalKeyBackgroundColor)
        floatingTitleText?.setTextColor(tokens.keyTextColor)
        floatingDockBtn?.apply {
            setTextColor(onAccent)
            background = GradientDrawable().apply {
                setColor(tokens.accentColor)
                cornerRadius = 12f * density
            }
        }
        val gutterBg = GradientDrawable().apply {
            setColor(tokens.functionalKeyBackgroundColor)
            cornerRadius = 14f * density
        }
        gutterExpandBtn?.apply {
            setTextColor(tokens.keyTextColor)
            background = gutterBg.constantState?.newDrawable()?.mutate()
        }
        gutterSwapBtn?.apply {
            setTextColor(tokens.keyTextColor)
            background = gutterBg.constantState?.newDrawable()?.mutate()
        }
    }

    private fun applyFormFactorLayout(advanced: AdvancedModePreferences) {
        val root = rootFrame ?: return
        val outer = dockedOuterRow ?: return
        val card = keyboardCardWrapper ?: return
        val gutter = oneHandedGutter ?: return
        val handle = floatingHandleBar ?: return

        val metrics = resources.displayMetrics
        val screenWidth = metrics.widthPixels.coerceAtLeast(1)
        val density = metrics.density
        val formFactor = advanced.formFactor

        outer.removeAllViews()
        if (card.parent === root) {
            root.removeView(card)
        }
        if (outer.parent !== root) {
            root.addView(
                outer,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        when (formFactor) {
            LayoutFormFactor.FLOATING -> {
                val floatAreaHeight = (metrics.heightPixels * 0.56f).toInt().coerceAtLeast((300f * density).toInt())
                root.layoutParams = root.layoutParams?.apply {
                    width = FrameLayout.LayoutParams.MATCH_PARENT
                    height = floatAreaHeight
                } ?: FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, floatAreaHeight)
                gutter.visibility = View.GONE
                outer.visibility = View.GONE
                handle.visibility = View.VISIBLE

                val floatWidth = (screenWidth * 0.84f).toInt().coerceAtMost((420f * density).toInt())
                if (floatingMarginLeftPx < 0 || floatingMarginTopPx < 0 || lastAppliedFormFactor != LayoutFormFactor.FLOATING) {
                    floatingMarginLeftPx = ((screenWidth - floatWidth) / 2).coerceAtLeast(0)
                    floatingMarginTopPx = (floatAreaHeight * 0.18f).toInt().coerceAtLeast(0)
                } else {
                    floatingMarginLeftPx = floatingMarginLeftPx.coerceIn(0, (screenWidth - floatWidth).coerceAtLeast(0))
                    floatingMarginTopPx = floatingMarginTopPx.coerceIn(0, (floatAreaHeight - (180f * density).toInt()).coerceAtLeast(0))
                }
                root.addView(
                    card,
                    FrameLayout.LayoutParams(floatWidth, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                        leftMargin = floatingMarginLeftPx
                        topMargin = floatingMarginTopPx
                    }
                )
            }

            LayoutFormFactor.ONE_HANDED_LEFT,
            LayoutFormFactor.ONE_HANDED_RIGHT -> {
                root.layoutParams = root.layoutParams?.apply {
                    width = FrameLayout.LayoutParams.MATCH_PARENT
                    height = FrameLayout.LayoutParams.WRAP_CONTENT
                } ?: FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
                outer.visibility = View.VISIBLE
                handle.visibility = View.GONE
                gutter.visibility = View.VISIBLE

                val cardWidth = (screenWidth * advanced.oneHandedWidthFraction).toInt().coerceAtLeast(1)
                val gutterWidth = (screenWidth - cardWidth).coerceAtLeast((44f * density).toInt())
                val adjustedCardWidth = (screenWidth - gutterWidth).coerceAtLeast(1)
                val cardLp = LinearLayout.LayoutParams(adjustedCardWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                val gutterLp = LinearLayout.LayoutParams(gutterWidth, LinearLayout.LayoutParams.MATCH_PARENT)
                if (formFactor == LayoutFormFactor.ONE_HANDED_LEFT) {
                    outer.addView(card, cardLp)
                    outer.addView(gutter, gutterLp)
                } else {
                    outer.addView(gutter, gutterLp)
                    outer.addView(card, cardLp)
                }
            }

            LayoutFormFactor.DOCKED,
            LayoutFormFactor.SPLIT -> {
                root.layoutParams = root.layoutParams?.apply {
                    width = FrameLayout.LayoutParams.MATCH_PARENT
                    height = FrameLayout.LayoutParams.WRAP_CONTENT
                } ?: FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
                outer.visibility = View.VISIBLE
                handle.visibility = View.GONE
                gutter.visibility = View.GONE
                outer.addView(
                    card,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
        }
        lastAppliedFormFactor = formFactor
        applyModeContainerTheme(deps.themeRepository.getThemeOrDefault(deps.settingsRepository.settings.value.activeThemeId).toTokens())
        root.requestLayout()
        window?.window?.decorView?.requestLayout()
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
        val decoded = runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(absolutePath, boundsOpts)
            val dm = resources.displayMetrics
            val reqW = dm.widthPixels.coerceIn(480, 1440)
            val reqH = (dm.density * 380f).toInt().coerceIn(360, 1080)
            var sampleSize = 1
            val outW = boundsOpts.outWidth
            val outH = boundsOpts.outHeight
            if (outW > reqW || outH > reqH) {
                val halfW = outW / 2
                val halfH = outH / 2
                while ((halfW / sampleSize) >= reqW && (halfH / sampleSize) >= reqH) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(absolutePath, decodeOpts)
                ?: BitmapFactory.decodeFile(absolutePath)
        }.getOrNull()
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
            setClassName(packageName, "com.mykeyboard.ui.SettingsActivity")
            putExtra(EXTRA_START_TAB, tab)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        val launched = runCatching { startActivity(intent) }.isSuccess
        if (launched) {
            requestHideSelf(0)
        } else {
            stateMachine.setPanelMode(PanelMode.MODES)
        }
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
                    inputController.setComposingText(styleTypedText(next, stateMachine.state.value), 1)
                    stateMachine.updateComposingWord(next)
                    requestSuggestionsAsync(next)
                }
                return
            }
        }
        inputController.deleteBeforeCursor(1)
        stateMachine.onBackspace()
        if (trackedCurrentToken.isNotEmpty()) {
            val end = trackedCurrentToken.length
            val prevCp = trackedCurrentToken.codePointBefore(end)
            val step = Character.charCount(prevCp)
            trackedCurrentToken = trackedCurrentToken.substring(0, (end - step).coerceAtLeast(0))
        }
        evaluateIntelligenceForCursor(
            isPasswordField = stateMachine.state.value.isPasswordField,
            forcedToken = trackedCurrentToken
        )
    }

    /**
     * Applies the active Stylish Unicode font to outgoing text for every non-Hindi
     * language (English + Hinglish) so the Fonts feature works consistently across
     * key commits, composing text, suggestions, glide typing, shortcuts and voice.
     * Devanagari and password fields are always left untouched.
     */
    private fun styleTypedText(text: String, state: KeyboardState): String {
        if (text.isEmpty() || state.isPasswordField || state.activeLanguage == LanguageId.HINDI) {
            return text
        }
        return UnicodeFontStyler.transformText(text, state.activeFontStyle)
    }

    private fun commitPendingHinglishBeforeDelimiter(delimiterAndComposing: String) {
        lastSwipedToken = ""
        lastSwipedHasTrailingSpace = false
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
        inputController.commitText(styleTypedText(chosen + delimiter, currentState), 1)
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
        val finalChipText = styleTypedText(chip.text, state)
        // deleteBeforeCursor() takes a grapheme/code-point count; styled Unicode text
        // uses surrogate pairs, so UTF-16 lengths must be converted first.
        fun codePointCountOf(s: String): Int = s.codePointCount(0, s.length)
        val learningAllowed = deps.privacyController.activePolicy.value.allowLearningAndHistory
        val prevWordForLearn = if (learningAllowed) {
            val beforeCtx = inputController.getTextBeforeCursor(48)
            val words = extractLastTwoWords(beforeCtx)
            if (chip.isNextWordPrediction) words.lastOrNull() else words.dropLast(1).lastOrNull()
        } else {
            null
        }
        if (learningAllowed) {
            deps.predictionEngine.recordCommittedWord(
                previousWord = prevWordForLearn,
                committedWord = chip.text,
                language = state.activeLanguage
            )
        }
        if (chip.isNextWordPrediction) {
            pushWordToTrackedHistory(chip.text)
            trackedCurrentToken = ""
            inputController.commitText("$finalChipText ", 1)
            clearComposingState()
            evaluateIntelligenceForCursor(isPasswordField = false, forceNextWord = true)
            return
        }
        if (state.composingWord.isEmpty() && chip.sourceComposing.isNotEmpty()) {
            val styledSource = styleTypedText(chip.sourceComposing, state)
            if (lastSwipedToken == chip.sourceComposing) {
                val expectedSuffix = if (lastSwipedHasTrailingSpace) "$styledSource " else styledSource
                val before = inputController.getTextBeforeCursor(expectedSuffix.length + 4)
                val deleteCount = when {
                    before.endsWith(expectedSuffix) -> codePointCountOf(expectedSuffix)
                    before.endsWith(styledSource) -> codePointCountOf(styledSource)
                    before.endsWith("${chip.sourceComposing} ") -> codePointCountOf(chip.sourceComposing) + 1
                    before.endsWith(chip.sourceComposing) -> codePointCountOf(chip.sourceComposing)
                    else -> 0
                }
                lastSwipedToken = ""
                lastSwipedHasTrailingSpace = false
                if (deleteCount > 0) {
                    inputController.deleteBeforeCursor(deleteCount)
                    pushWordToTrackedHistory(chip.text)
                    trackedCurrentToken = ""
                    inputController.commitText("$finalChipText ", 1)
                    clearComposingState()
                    evaluateIntelligenceForCursor(isPasswordField = false, forceNextWord = true)
                    return
                }
            }
            val before = inputController.getTextBeforeCursor(maxOf(chip.sourceComposing.length, styledSource.length) + 4)
            val token = extractTrailingToken(before)
            val deleteCount = when {
                token == chip.sourceComposing || token == styledSource -> codePointCountOf(token)
                trackedCurrentToken == chip.sourceComposing -> codePointCountOf(trackedCurrentToken)
                else -> 0
            }
            if (deleteCount > 0) {
                inputController.deleteBeforeCursor(deleteCount)
                pushWordToTrackedHistory(chip.text)
                trackedCurrentToken = ""
                inputController.commitText("$finalChipText ", 1)
                clearComposingState()
                evaluateIntelligenceForCursor(isPasswordField = false, forceNextWord = true)
                return
            }
        }
        pushWordToTrackedHistory(chip.text)
        trackedCurrentToken = ""
        inputController.commitText("$finalChipText ", 1)
        clearComposingState()
        evaluateIntelligenceForCursor(isPasswordField = false, forceNextWord = true)
    }

    private fun requestSuggestionsAsync(composing: String) {
        suggestionJob?.cancel()
        val state = stateMachine.state.value
        if (state.isPasswordField || composing.isBlank()) {
            pendingShortcut = null
            latestSuggestions = emptyList()
            updateToolbarNow()
            return
        }
        val shortcutMatch = deps.shortcutRepository.findMatchingTrigger(composing)
        pendingShortcut = shortcutMatch

        val expectedRevision = stateMachine.currentRevision
        val engine = activeEngine()
        val scope = serviceScope ?: return
        val ai = deps.settingsRepository.settings.value.ai
        val gamingMode = deps.settingsRepository.settings.value.advanced.gamingModeEnabled
        val targetLangs = resolveSuggestionLanguages(state.activeLanguage, ai.suggestionLanguageMode, ai.customSuggestionLanguages)
        val hindiStrictOnly = targetLangs.size == 1 && targetLangs.first() == LanguageId.HINDI

        suggestionJob = scope.launch(deps.dispatchers.mainImmediate) {
            val chips = buildList {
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
                if (!gamingMode) {
                    val baseChips = if (targetLangs == listOf(LanguageId.ENGLISH)) {
                        emptyList()
                    } else {
                        engine.getSuggestions(composing, maxResults = 3)
                    }
                    baseChips.forEach { chip ->
                        if (size < 3 && none { it.text == chip.text }) {
                            if (hindiStrictOnly && !chip.text.any { it in '\u0900'..'\u097F' }) {
                                return@forEach
                            }
                            add(chip.copy(isPrimary = size == 0))
                        }
                    }
                    if (ai.smartWordSuggestionsEnabled && size < 3) {
                        for (lang in targetLangs) {
                            if (size >= 3) break
                            val extra = deps.predictionEngine.getCompletions(composing, lang, 3)
                            extra.forEach { cand ->
                                val langOk = if (lang == LanguageId.HINDI) {
                                    cand.text.any { it in '\u0900'..'\u097F' }
                                } else {
                                    true
                                }
                                if (langOk && size < 3 && none { it.text == cand.text }) {
                                    add(SuggestionChip(text = cand.text, sourceComposing = composing, isPrimary = size == 0))
                                }
                            }
                        }
                    }
                }
            }.take(3)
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
        lastSwipedToken = ""
        lastSwipedHasTrailingSpace = false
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
        val settings = deps.settingsRepository.settings.value
        val voiceLabel = VoiceLanguageCatalog.resolveSelection(
            voiceLanguageCode = settings.ai.voiceLanguageCode,
            keyboardLanguage = state.activeLanguage,
            addedEntries = settings.ai.addedVoiceLanguages
        ).label
        // Devanagari (Hindi) words may only be suggested when Hindi is actually active —
        // either via the Hindi keyboard in Auto mode, or via an explicit suggestion
        // language mode that includes Hindi. English / Hinglish never show pure Hindi.
        val suggestionLangs = resolveSuggestionLanguages(
            state.activeLanguage,
            settings.ai.suggestionLanguageMode,
            settings.ai.customSuggestionLanguages
        )
        val devanagariAllowed = if (settings.ai.suggestionLanguageMode == SuggestionLanguageMode.AUTO_KEYBOARD) {
            state.activeLanguage == LanguageId.HINDI
        } else {
            LanguageId.HINDI in suggestionLangs
        }
        val visibleSuggestions = if (devanagariAllowed) {
            latestSuggestions
        } else {
            latestSuggestions.filterNot { chip -> chip.text.any { it in 'ऀ'..'ॿ' } }
        }
        toolbarView?.updateToolbar(
            newLanguage = state.activeLanguage,
            newSuggestions = visibleSuggestions,
            newPanelMode = state.panelMode,
            numberPadActive = state.keyboardMode == KeyboardMode.NUMBER_PAD,
            passwordField = state.isPasswordField,
            incognito = state.isIncognito,
            voiceListening = isVoiceListening,
            gamingModeActive = state.isGamingMode,
            newToolbarPrefs = settings.toolbar,
            newAdvancedPrefs = settings.advanced,
            newRecentEmojis = if (settings.toolbar.secondBarEmojiFrequent) {
                frequentEmojisCache
            } else {
                recentEmojisCache
            },
            newSnippets = deps.snippetRepository.snippets.value,
            newVoiceLanguageLabel = voiceLabel
        )
        toolbarView?.updateTypingPrefs(
            previewEnabled = settings.typing.showKeyPreviewPopup,
            previewScale = settings.typing.keyPopupSizeScale,
            voiceColor = settings.typing.voiceBarColor,
            voiceGradient = settings.typing.voiceBarGradient,
            voiceTextScale = settings.typing.voiceBarTextScale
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
                setClassName(packageName, "com.mykeyboard.ui.PermissionProxyActivity")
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
        val voiceSelection = VoiceLanguageCatalog.resolveSelection(
            voiceLanguageCode = settings.ai.voiceLanguageCode,
            keyboardLanguage = lang,
            addedEntries = settings.ai.addedVoiceLanguages
        )
        voiceJob = scope.launch {
            voiceEngine.startListening(
                language = lang,
                voiceLocaleTag = voiceSelection.code,
                convertToHinglish = voiceSelection.romanizeDevanagariToHinglish
            ).collectLatest { state ->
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
        val isUnlocked = isUserUnlockedSafe()
        val settings = deps.settingsRepository.settings.value
        deps.privacyController.setIncognito(if (isUnlocked) settings.incognitoMode else true)
        val policy = deps.privacyController.evaluateEditor(snapshot)
        val incognito = policy.isIncognitoEnabled || policy.noPersonalizedLearning
        val persistedLanguage = if (isUnlocked) settings.activeLanguage else LanguageId.ENGLISH
        if (stateMachine.state.value.activeLanguage != persistedLanguage) {
            stateMachine.setLanguage(persistedLanguage)
        }
        inlineSearchActive = false
        inlineSearchQuery = ""
        trackedCurrentToken = ""
        trackedPrevWord1 = ""
        trackedPrevWord2 = ""
        clearComposingState()
        stateMachine.onStartSession(
            editorAction = snapshot.actionType,
            isPasswordField = policy.isPasswordOrSensitive,
            isIncognito = incognito,
            supportsGifContent = snapshot.supportsGifContent
        )
        evaluateIntelligenceForCursor(policy.isPasswordOrSensitive)

        // Number / phone / PIN fields open the built-in number pad automatically.
        // Must run after onStartSession, which resets the mode to ALPHA.
        if (info != null) {
            val inputType = info.inputType
            val typeClass = inputType and InputType.TYPE_MASK_CLASS
            val wantsNumberPad = typeClass == InputType.TYPE_CLASS_NUMBER ||
                typeClass == InputType.TYPE_CLASS_PHONE
            val currentMode = stateMachine.state.value.keyboardMode
            if (wantsNumberPad && currentMode != KeyboardMode.NUMBER_PAD) {
                inlineSearchActive = false
                inlineSearchQuery = ""
                stateMachine.setKeyboardMode(KeyboardMode.NUMBER_PAD)
            } else if (!wantsNumberPad && currentMode == KeyboardMode.NUMBER_PAD) {
                stateMachine.setKeyboardMode(KeyboardMode.ALPHA)
            }
        }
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
