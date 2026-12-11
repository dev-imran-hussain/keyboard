package com.mykeyboard.ime.view

import android.content.Context
import android.content.res.Configuration
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mykeyboard.core.model.AdvancedModePreferences
import com.mykeyboard.core.model.ClipboardItem
import com.mykeyboard.core.model.DateFormatPreset
import com.mykeyboard.core.model.EmojiSkinTone
import com.mykeyboard.core.model.KeyboardThemeTokens
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.LocalGifItem
import com.mykeyboard.core.model.PanelMode
import com.mykeyboard.core.model.QuickContactItem
import com.mykeyboard.core.model.SnippetItem
import com.mykeyboard.data.productivity.AnimatedGifView
import com.mykeyboard.data.productivity.EmojiCatalog
import com.mykeyboard.data.productivity.EmojiCategory
import com.mykeyboard.data.productivity.KaomojiAndSymbolsCatalog
import com.mykeyboard.data.productivity.SymbolGroup
import com.mykeyboard.language.StrokePoint
import com.mykeyboard.ime.popup.KeyPopupController
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Ground-up M3 Expressive keyboard panel architecture:
 * 1. Top Contextual Header / Inline Search Pill Bar
 * 2. Adaptive Multi-Column Scrollable Content Region (tone-based surface hierarchy)
 * 3. 48dp Bottom Navigation Dock with M3 active pill indicators & Canvas vector icons
 */
class ProductivityPanelHost(
    context: Context,
    private val callbacks: Callbacks
) : LinearLayout(context) {

    interface Callbacks {
        fun onSwitchPanel(mode: PanelMode)
        fun onToggleInlineSearch(enabled: Boolean)
        fun onClearInlineSearch()
        fun onInsertText(text: String)
        fun onInsertEmoji(emoji: String)
        fun onSelectEmojiSkinTone(tone: EmojiSkinTone)
        fun onClearEmojiHistory()
        fun onBackspaceKey()
        fun onPasteClipboard(item: ClipboardItem)
        fun onTogglePinClipboard(item: ClipboardItem)
        fun onDeleteClipboard(id: Long)
        fun onClearUnpinnedClipboard()
        fun onLoadMoreClipboard()
        fun onSendGif(item: LocalGifItem)
        fun resolveGifFile(relativePath: String): File? = null
        fun onOpenSettingsProductivity()
        fun onOpenSettingsMain()
        fun onOpenSettingsThemes()
        fun onOpenSettingsPrivacy()
        fun onOpenSettingsToolbar()
        fun onRunAiGrammar()
        fun onRunAiSentenceCorrection()
        fun onRunAiSummarize()
        fun onRunAiTranslate()
        fun onSwapTranslationLanguages()
        fun onAcceptAiSuggestion(replacement: String, replaceSelectionOnly: Boolean, replaceCharCount: Int)
        fun onDiscardAiSuggestion()
        fun onOpenModelManager()
        fun onTriggerVoice()
        fun onToggleNumberPad()
        fun onSetFormFactor(formFactor: LayoutFormFactor)
        fun onToggleGamingMode(enabled: Boolean)
        fun onToggleCursorGesture(enabled: Boolean)
        fun onToggleIncognitoMode(enabled: Boolean)
        fun onHandwritingStrokesChanged(strokes: List<List<StrokePoint>>, language: LanguageId)
        fun onCommitHandwritingCandidate(text: String)
    }

    data class AiPanelState(
        val sourceText: String = "",
        val isFromSelection: Boolean = false,
        val sourceLangCode: String = "en",
        val targetLangCode: String = "hi",
        val isLoading: Boolean = false,
        val resultTitle: String? = null,
        val resultText: String? = null,
        val notes: List<String> = emptyList(),
        val unavailableMessage: String? = null,
        val showOpenModelManager: Boolean = false
    )

    private val density = context.resources.displayMetrics.density
    private var theme = KeyboardThemeTokens.DefaultDark
    private var palette = PanelPalette.from(theme)
    private var activePanel = PanelMode.NONE
    private var inlineSearchActive = false
    private var searchQuery = ""

    private var activeEmojiSection: EmojiGridSection = EmojiGridSection.Category(EmojiCategory.SMILEYS)
    private var emojiSkinTone: EmojiSkinTone = EmojiSkinTone.DEFAULT
    private var showSkinToneBar: Boolean = false
    private var selectedSymbolGroup: SymbolGroup = SymbolGroup.KAOMOJI

    private val topHeaderBar: LinearLayout
    private val searchBanner: LinearLayout
    private val searchBannerText: TextView
    private val handwritingCandidateStrip: LinearLayout
    private val emojiContainer: LinearLayout
    private val emojiCategoryScroll: HorizontalScrollView
    private val emojiCategoryRow: LinearLayout
    private val emojiSkinToneBar: LinearLayout
    private val emojiGridView: EmojiGridView
    // Kaomoji/symbol tile press preview — shares the Key Preview Popup switch and
    // Key Popup Size slider with the main keyboard keys.
    private val tilePopup = KeyPopupController(context)
    private var tilePreviewEnabled: Boolean = true
    private val contentScroll: ScrollView
    private val contentColumn: LinearLayout
    private val bottomDivider: View
    private val bottomBar: LinearLayout

    // Cached state snapshots
    private var recentEmojis: List<String> = emptyList()
    private var frequentEmojis: List<String> = emptyList()
    private var clipboardItems: List<ClipboardItem> = emptyList()
    private var hasMoreClipboard: Boolean = false
    private var isClipboardPaused: Boolean = false
    private var snippets: List<SnippetItem> = emptyList()
    private var quickContacts: List<QuickContactItem> = emptyList()
    private var datePreset: DateFormatPreset = DateFormatPreset.MEDIUM_DATE
    private var timePreset: DateFormatPreset = DateFormatPreset.TIME_12
    private var localGifs: List<LocalGifItem> = emptyList()
    private var supportsGifContent: Boolean = false
    private var aiPanelState: AiPanelState = AiPanelState()
    private var advancedModes: AdvancedModePreferences = AdvancedModePreferences()
    private var isIncognitoActive: Boolean = false
    private var handwritingLanguage: LanguageId = LanguageId.ENGLISH
    private var handwritingCandidates: List<String> = emptyList()
    private var handwritingCanvas: HandwritingCanvasView? = null

    // Independent Feature Hub height / bottom-padding options (kept next to the
    // keyboard's own height & padding options in the app settings UI).
    private var featureHubHeightScale: Float = 1.00f
    private var featureHubBottomPaddingDp: Float = 5.0f

    init {
        orientation = VERTICAL

        topHeaderBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        addView(topHeaderBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        searchBanner = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(6), dp(8), dp(6))
        }
        val searchIcon = ImageView(context).apply {
            setPadding(0, 0, dp(8), 0)
        }
        searchBannerText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        searchBanner.addView(searchIcon, LayoutParams(dp(26), dp(22)))
        searchBanner.addView(searchBannerText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        searchBanner.addView(makeActionChip(label = "Clear", icon = null, highlighted = false) {
            callbacks.onClearInlineSearch()
        })
        searchBanner.addView(makeActionChip(label = "Done", icon = null, highlighted = true) {
            callbacks.onToggleInlineSearch(false)
        })
        addView(
            searchBanner,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(10), dp(6), dp(10), dp(4))
            }
        )

        handwritingCandidateStrip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        addView(handwritingCandidateStrip, LayoutParams(LayoutParams.MATCH_PARENT, dp(48)))

        emojiCategoryRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        emojiCategoryScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(emojiCategoryRow)
        }
        emojiSkinToneBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(10), dp(4), dp(10), dp(6))
        }
        emojiGridView = EmojiGridView(
            context = context,
            onEmojiSelected = { glyph, _ ->
                callbacks.onInsertEmoji(glyph)
            },
            onActiveSectionChanged = { section ->
                if (activeEmojiSection != section) {
                    activeEmojiSection = section
                    if (activePanel == PanelMode.EMOJI && !inlineSearchActive) {
                        rebuildEmojiCategoryBar()
                        updateEmojiHeaderBadge()
                    }
                }
            }
        )
        emojiContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = View.GONE
            addView(emojiCategoryScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(emojiSkinToneBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(emojiGridView, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }
        addView(emojiContainer, LayoutParams(LayoutParams.MATCH_PARENT, dp(248)))

        contentColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), dp(4), dp(10), (featureHubBottomPaddingDp * density + 0.5f).toInt())
        }
        contentScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            // Stretch short content to the viewport so the content column's bottom
            // padding (Feature Hub Bottom Padding option) always sits at the panel
            // bottom and is actually visible.
            isFillViewport = true
            addView(contentColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(contentScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(248)))

        bottomDivider = View(context)
        addView(bottomDivider, LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))

        bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(52)))

        applyTheme(theme)
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        if (activePanel != PanelMode.NONE) {
            updateAdaptiveContainerHeights()
            renderCurrentPanel()
        }
    }

    fun applyTheme(newTheme: KeyboardThemeTokens) {
        theme = newTheme
        palette = PanelPalette.from(newTheme)
        setBackgroundColor(palette.panelBg)
        topHeaderBar.setBackgroundColor(palette.headerBg)
        bottomBar.setBackgroundColor(palette.headerBg)
        bottomDivider.setBackgroundColor(palette.hairline)

        searchBanner.background = panelRoundedDrawable(
            fillColor = palette.containerHigh,
            cornerPx = 22f * density,
            strokeColor = palette.hairline,
            strokeWidthPx = dp(1)
        )
        (searchBanner.getChildAt(0) as? ImageView)?.setImageDrawable(
            PanelVectorIconDrawable(PanelIconKind.SEARCH, palette.textSecondary, dp(18))
        )
        searchBannerText.setTextColor(palette.textPrimary)
        emojiGridView.applyTheme(newTheme)
        tilePopup.applyTheme(newTheme)
        handwritingCanvas?.applyTheme(newTheme)
        renderCurrentPanel()
    }

    /** Key-preview popup prefs shared by the emoji grid and kaomoji/symbol tiles. */
    fun updatePreviewPrefs(enabled: Boolean, scale: Float) {
        tilePreviewEnabled = enabled
        tilePopup.setScale(scale)
        emojiGridView.setPreviewPrefs(enabled, scale)
    }

    fun dismissPopups() {
        emojiGridView.dismissPopups()
        tilePopup.dismiss()
    }

    fun showPanel(mode: PanelMode, inlineSearch: Boolean, query: String) {
        if (mode != PanelMode.EMOJI) {
            emojiGridView.dismissPopups()
        }
        activePanel = mode
        inlineSearchActive = inlineSearch
        searchQuery = query
        visibility = if (mode == PanelMode.NONE) View.GONE else View.VISIBLE
        if (mode == PanelMode.NONE) return

        updateAdaptiveContainerHeights()

        topHeaderBar.visibility = if (inlineSearch || mode == PanelMode.HANDWRITING) View.GONE else View.VISIBLE
        bottomBar.visibility = if (inlineSearch) View.GONE else View.VISIBLE
        bottomDivider.visibility = if (inlineSearch) View.GONE else View.VISIBLE
        searchBanner.visibility = if (inlineSearch) View.VISIBLE else View.GONE
        if (inlineSearch) {
            (searchBanner.getChildAt(0) as? ImageView)?.setImageDrawable(
                PanelVectorIconDrawable(PanelIconKind.SEARCH, palette.accent, dp(18))
            )
            searchBannerText.text = if (query.isEmpty()) "Type below to filter..." else query
            searchBannerText.setTextColor(if (query.isEmpty()) palette.textSecondary else palette.textPrimary)
        }

        renderCurrentPanel()
    }

    fun updateEmojiHistory(recent: List<String>, frequent: List<String>) {
        recentEmojis = recent
        frequentEmojis = frequent
        if (activePanel == PanelMode.EMOJI) renderCurrentPanel()
    }

    fun updateEmojiSkinTone(tone: EmojiSkinTone, longPressDelayMs: Long = 350L) {
        emojiSkinTone = tone
        emojiGridView.setLongPressDelay(longPressDelayMs)
        if (activePanel == PanelMode.EMOJI) renderCurrentPanel()
    }

    fun updateEmojiSizeScale(scale: Float) {
        emojiGridView.setEmojiSizeScale(scale)
    }

    fun updateClipboard(items: List<ClipboardItem>, hasMore: Boolean, paused: Boolean) {
        clipboardItems = items
        hasMoreClipboard = hasMore
        isClipboardPaused = paused
        if (activePanel == PanelMode.CLIPBOARD) renderCurrentPanel()
    }

    fun updateSnippetsAndContacts(
        newSnippets: List<SnippetItem>,
        newContacts: List<QuickContactItem>,
        newDatePreset: DateFormatPreset,
        newTimePreset: DateFormatPreset
    ) {
        snippets = newSnippets
        quickContacts = newContacts
        datePreset = newDatePreset
        timePreset = newTimePreset
        if (activePanel == PanelMode.SNIPPETS) renderCurrentPanel()
    }

    fun updateGifs(gifs: List<LocalGifItem>, hostSupportsGif: Boolean) {
        localGifs = gifs
        supportsGifContent = hostSupportsGif
        if (activePanel == PanelMode.GIF) renderCurrentPanel()
    }

    fun updateAiState(newState: AiPanelState) {
        aiPanelState = newState
        if (activePanel == PanelMode.AI_ASSISTANT) renderCurrentPanel()
    }

    fun updateAdvancedModes(prefs: AdvancedModePreferences, incognitoActive: Boolean = isIncognitoActive) {
        advancedModes = prefs
        isIncognitoActive = incognitoActive
        if (activePanel == PanelMode.MODES) renderCurrentPanel()
    }

    fun updateHandwritingState(language: LanguageId, candidates: List<String>) {
        handwritingLanguage = if (language == LanguageId.HINDI) LanguageId.HINDI else LanguageId.ENGLISH
        handwritingCandidates = candidates
        handwritingCanvas?.setLanguage(handwritingLanguage)
        if (activePanel == PanelMode.HANDWRITING) {
            rebuildHandwritingSuggestionStrip()
        }
    }

    private fun isWideViewport(): Boolean = resources.configuration.screenWidthDp >= 600
    private fun isCompactHeight(): Boolean =
        resources.configuration.screenHeightDp < 480 ||
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /**
     * Applies the app's independent Feature Hub Height and Feature Hub Bottom
     * Padding options (kept right next to the keyboard's height/padding options).
     */
    fun updateSizing(heightScale: Float, bottomPaddingDp: Float) {
        val clampedScale = heightScale.coerceIn(0.50f, 1.45f)
        val clampedPadding = bottomPaddingDp.coerceIn(0f, 48f)
        val changed = clampedScale != featureHubHeightScale || clampedPadding != featureHubBottomPaddingDp
        featureHubHeightScale = clampedScale
        featureHubBottomPaddingDp = clampedPadding
        if (!changed) return
        // Bottom padding is exactly the Feature Hub Bottom Padding option.
        contentColumn.setPadding(dp(10), dp(4), dp(10), (featureHubBottomPaddingDp * density + 0.5f).toInt())
        if (activePanel != PanelMode.NONE) {
            updateAdaptiveContainerHeights()
            requestLayout()
        }
    }

    private fun updateAdaptiveContainerHeights() {
        val baseHeightDp = when {
            inlineSearchActive -> 118f
            isCompactHeight() -> 156f
            advancedModes.formFactor == LayoutFormFactor.FLOATING -> 204f
            isWideViewport() -> 256f
            else -> 244f
        }
        // Scale with the Keyboard Height option so the Feature Hub follows the keyboard size.
        // Scaled by the dedicated Feature Hub Height option.
        val targetHeightDp = (baseHeightDp * featureHubHeightScale).roundToInt().coerceAtLeast(96)
        val scrollLp = contentScroll.layoutParams as LayoutParams
        if (scrollLp.height != dp(targetHeightDp)) {
            scrollLp.height = dp(targetHeightDp)
            contentScroll.layoutParams = scrollLp
        }
        val emojiLp = emojiContainer.layoutParams as LayoutParams
        if (emojiLp.height != dp(targetHeightDp)) {
            emojiLp.height = dp(targetHeightDp)
            emojiContainer.layoutParams = emojiLp
        }
    }

    private fun renderCurrentPanel() {
        if (activePanel == PanelMode.NONE) return
        val isHandwriting = activePanel == PanelMode.HANDWRITING
        val isEmoji = activePanel == PanelMode.EMOJI
        handwritingCandidateStrip.visibility = if (isHandwriting) View.VISIBLE else View.GONE
        emojiContainer.visibility = if (isEmoji) View.VISIBLE else View.GONE
        contentScroll.visibility = if (!isHandwriting && !isEmoji) View.VISIBLE else View.GONE

        if (!isHandwriting) {
            handwritingCanvas?.let { removeView(it) }
            handwritingCanvas = null
        }

        topHeaderBar.removeAllViews()
        contentColumn.removeAllViews()
        rebuildBottomBar()

        when (activePanel) {
            PanelMode.EMOJI -> renderEmojiPanel()
            PanelMode.KAOMOJI_SYMBOLS -> renderKaomojiPanel()
            PanelMode.GIF -> renderGifPanel()
            PanelMode.CLIPBOARD -> renderClipboardPanel()
            PanelMode.SNIPPETS -> renderSnippetsPanel()
            PanelMode.AI_ASSISTANT -> renderAiAssistantPanel()
            PanelMode.MODES -> renderHubAndModesPanel()
            PanelMode.HANDWRITING -> renderHandwritingPanel()
            PanelMode.NONE -> Unit
        }
    }

    // =========================================================================
    // 1. TOP CONTEXTUAL HEADER BUILDER
    // =========================================================================

    private fun setHeader(
        title: String,
        badge: String? = null,
        actions: List<HeaderAction> = emptyList()
    ) {
        topHeaderBar.removeAllViews()
        val titleStack = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(context).apply {
            text = title
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleStack.addView(titleView)

        if (!badge.isNullOrBlank()) {
            val badgeView = TextView(context).apply {
                text = badge
                setTextColor(palette.onAccentContainer)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                background = panelRoundedDrawable(palette.accentContainer, 50f * density)
                setPadding(dp(8), dp(2), dp(8), dp(2))
            }
            titleStack.addView(
                badgeView,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = dp(8)
                }
            )
        }
        topHeaderBar.addView(titleStack, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        actions.forEach { act ->
            topHeaderBar.addView(
                makeActionChip(
                    label = act.label,
                    icon = act.icon,
                    highlighted = act.highlighted,
                    contentDesc = act.contentDesc,
                    onClick = act.onClick
                )
            )
        }
    }

    private data class HeaderAction(
        val label: String?,
        val icon: PanelIconKind?,
        val highlighted: Boolean = false,
        val contentDesc: String = label ?: "",
        val onClick: () -> Unit
    )

    // =========================================================================
    // 2. BOTTOM M3 NAVIGATION DOCK (48dp+ TOUCH TARGETS)
    // =========================================================================

    private fun rebuildBottomBar() {
        bottomBar.removeAllViews()
        bottomBar.addView(
            makeDockTab(
                icon = PanelIconKind.KEYBOARD_BACK,
                label = "Keys",
                selected = false,
                contentDesc = "Return to keyboard"
            ) {
                callbacks.onSwitchPanel(PanelMode.NONE)
            }
        )

        when (activePanel) {
            PanelMode.EMOJI,
            PanelMode.KAOMOJI_SYMBOLS,
            PanelMode.GIF -> {
                bottomBar.addView(
                    makeDockTab(PanelIconKind.EMOJI, "Emoji", activePanel == PanelMode.EMOJI, "Emoji panel") {
                        callbacks.onSwitchPanel(PanelMode.EMOJI)
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.SYMBOLS, "Symbols", activePanel == PanelMode.KAOMOJI_SYMBOLS, "Symbols panel") {
                        callbacks.onSwitchPanel(PanelMode.KAOMOJI_SYMBOLS)
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.GIF, "GIFs", activePanel == PanelMode.GIF, "Local GIFs panel") {
                        callbacks.onSwitchPanel(PanelMode.GIF)
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.BACKSPACE, null, false, "Backspace") {
                        callbacks.onBackspaceKey()
                    }
                )
            }

            PanelMode.CLIPBOARD,
            PanelMode.SNIPPETS -> {
                bottomBar.addView(
                    makeDockTab(PanelIconKind.CLIPBOARD, "Clipboard", activePanel == PanelMode.CLIPBOARD, "Clipboard panel") {
                        callbacks.onSwitchPanel(PanelMode.CLIPBOARD)
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.SNIPPETS, "Snippets", activePanel == PanelMode.SNIPPETS, "Snippets panel") {
                        callbacks.onSwitchPanel(PanelMode.SNIPPETS)
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.SETTINGS, "Manage", false, "Manage productivity in app") {
                        callbacks.onOpenSettingsProductivity()
                    }
                )
            }

            PanelMode.MODES,
            PanelMode.AI_ASSISTANT -> {
                bottomBar.addView(
                    makeDockTab(PanelIconKind.HUB, "All Tools", activePanel == PanelMode.MODES, "All keyboard tools") {
                        callbacks.onSwitchPanel(PanelMode.MODES)
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.SETTINGS, "Settings", false, "Open settings") {
                        callbacks.onOpenSettingsMain()
                    }
                )
            }

            PanelMode.HANDWRITING -> {
                val langLabel = if (handwritingLanguage == LanguageId.HINDI) "हिन्दी" else "English"
                bottomBar.addView(
                    makeDockTab(PanelIconKind.GLOBE, langLabel, selected = true, contentDesc = "Switch handwriting language") {
                        handwritingLanguage = if (handwritingLanguage == LanguageId.HINDI) {
                            LanguageId.ENGLISH
                        } else {
                            LanguageId.HINDI
                        }
                        handwritingCanvas?.setLanguage(handwritingLanguage)
                        handwritingCanvas?.clear()
                        handwritingCandidates = emptyList()
                        rebuildHandwritingSuggestionStrip()
                        rebuildBottomBar()
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.CLEAR, "Clear", false, "Clear canvas") {
                        handwritingCanvas?.clear()
                        handwritingCandidates = emptyList()
                        rebuildHandwritingSuggestionStrip()
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.SPACE_BAR, "Space", false, "Insert space or commit candidate") {
                        val top = handwritingCandidates.firstOrNull()
                        if (top != null) {
                            callbacks.onCommitHandwritingCandidate("$top ")
                            handwritingCanvas?.clear()
                            handwritingCandidates = emptyList()
                            rebuildHandwritingSuggestionStrip()
                        } else {
                            callbacks.onInsertText(" ")
                        }
                    }
                )
                bottomBar.addView(
                    makeDockTab(PanelIconKind.BACKSPACE, null, false, "Clear stroke or backspace") {
                        if (handwritingCanvas?.hasStrokes() == true) {
                            handwritingCanvas?.clear()
                            handwritingCandidates = emptyList()
                            rebuildHandwritingSuggestionStrip()
                        } else {
                            callbacks.onBackspaceKey()
                        }
                    }
                )
            }

            PanelMode.NONE -> Unit
        }
    }

    private fun makeDockTab(
        icon: PanelIconKind,
        label: String?,
        selected: Boolean,
        contentDesc: String,
        onClick: () -> Unit
    ): LinearLayout {
        val fgColor = if (selected) palette.onAccentContainer else palette.textSecondary
        val pillBg = if (selected) palette.accentContainer else 0x00000000

        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = contentDesc
            minimumHeight = dp(44)
            background = panelRippleDrawable(
                fillColor = pillBg,
                rippleColor = palette.ripple,
                cornerPx = 22f * density
            )
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setOnClickListener { onClick() }

            val iconView = ImageView(context).apply {
                setImageDrawable(PanelVectorIconDrawable(icon, fgColor, dp(19)))
            }
            addView(iconView, LayoutParams(dp(20), dp(20)))

            if (!label.isNullOrBlank()) {
                val txt = TextView(context).apply {
                    text = label
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(fgColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setPadding(dp(5), 0, 0, 0)
                }
                addView(txt)
            }

            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }
    }

    // =========================================================================
    // 3. PANEL CONTENT IMPLEMENTATIONS
    // =========================================================================

    private fun renderEmojiPanel() {
        updateEmojiHeaderBadge()
        val isSearching = inlineSearchActive || searchQuery.isNotBlank()
        emojiCategoryScroll.visibility = if (isSearching) View.GONE else View.VISIBLE
        emojiSkinToneBar.visibility = if (!isSearching && showSkinToneBar) View.VISIBLE else View.GONE

        if (!isSearching) {
            rebuildEmojiCategoryBar()
            if (showSkinToneBar) {
                rebuildSkinToneBar()
            }
        }

        val matches = if (isSearching) {
            EmojiCatalog.search(searchQuery, limit = 96)
        } else {
            emptyList()
        }

        emojiGridView.setData(
            recent = recentEmojis,
            frequent = frequentEmojis,
            skinTone = emojiSkinTone,
            isSearch = isSearching,
            query = searchQuery,
            matches = matches
        )
    }

    private fun updateEmojiHeaderBadge() {
        val isSearching = inlineSearchActive || searchQuery.isNotBlank()
        val badgeText = when {
            isSearching -> "Search"
            else -> activeEmojiSection.label
        }
        val actions = buildList {
            if (recentEmojis.isNotEmpty() || frequentEmojis.isNotEmpty()) {
                add(
                    HeaderAction(
                        label = "Clear",
                        icon = PanelIconKind.DELETE,
                        highlighted = false,
                        contentDesc = "Clear recent emoji history"
                    ) {
                        callbacks.onClearEmojiHistory()
                    }
                )
            }
            add(
                HeaderAction(
                    label = if (emojiSkinTone == EmojiSkinTone.DEFAULT) "Tone" else emojiSkinTone.label,
                    icon = null,
                    highlighted = showSkinToneBar || emojiSkinTone != EmojiSkinTone.DEFAULT,
                    contentDesc = "Select default skin tone"
                ) {
                    showSkinToneBar = !showSkinToneBar
                    renderEmojiPanel()
                }
            )
            add(
                HeaderAction(
                    label = if (inlineSearchActive) "Done" else "Search",
                    icon = PanelIconKind.SEARCH,
                    highlighted = inlineSearchActive,
                    contentDesc = "Search emojis"
                ) {
                    showSkinToneBar = false
                    callbacks.onToggleInlineSearch(!inlineSearchActive)
                }
            )
        }
        setHeader(
            title = "Emoji",
            badge = badgeText,
            actions = actions
        )
    }

    private fun rebuildEmojiCategoryBar() {
        emojiCategoryRow.removeAllViews()
        var activePillView: View? = null

        if (recentEmojis.isNotEmpty()) {
            val selected = activeEmojiSection == EmojiGridSection.Recent
            val pill = makeCategoryPill("🕒", "Recent emojis", selected) {
                activeEmojiSection = EmojiGridSection.Recent
                emojiGridView.scrollToSection(EmojiGridSection.Recent)
                rebuildEmojiCategoryBar()
                updateEmojiHeaderBadge()
            }
            if (selected) activePillView = pill
            emojiCategoryRow.addView(pill)
        }

        if (frequentEmojis.isNotEmpty()) {
            val selected = activeEmojiSection == EmojiGridSection.Frequent
            val pill = makeCategoryPill("⭐", "Frequently used emojis", selected) {
                activeEmojiSection = EmojiGridSection.Frequent
                emojiGridView.scrollToSection(EmojiGridSection.Frequent)
                rebuildEmojiCategoryBar()
                updateEmojiHeaderBadge()
            }
            if (selected) activePillView = pill
            emojiCategoryRow.addView(pill)
        }

        val categoryIcons = mapOf(
            EmojiCategory.SMILEYS to "😀",
            EmojiCategory.PEOPLE to "👋",
            EmojiCategory.ANIMALS to "🐶",
            EmojiCategory.FOOD to "🍕",
            EmojiCategory.TRAVEL to "✈️",
            EmojiCategory.ACTIVITIES to "⚽",
            EmojiCategory.OBJECTS to "💡",
            EmojiCategory.SYMBOLS to "❤️",
            EmojiCategory.FLAGS to "🇮🇳"
        )

        EmojiCategory.entries.forEach { cat ->
            val section = EmojiGridSection.Category(cat)
            val selected = activeEmojiSection == section
            val glyph = categoryIcons[cat] ?: "😀"
            val pill = makeCategoryPill(glyph, cat.label, selected) {
                activeEmojiSection = section
                emojiGridView.scrollToSection(section)
                rebuildEmojiCategoryBar()
                updateEmojiHeaderBadge()
            }
            if (selected) activePillView = pill
            emojiCategoryRow.addView(pill)
        }

        activePillView?.let { target ->
            emojiCategoryScroll.post {
                val scrollX = (target.left - emojiCategoryScroll.width / 2 + target.width / 2).coerceAtLeast(0)
                emojiCategoryScroll.smoothScrollTo(scrollX, 0)
            }
        }
    }

    private fun rebuildSkinToneBar() {
        emojiSkinToneBar.removeAllViews()
        emojiSkinToneBar.background = panelRoundedDrawable(palette.containerLow, 16f * density)
        EmojiSkinTone.entries.forEach { tone ->
            val isSelected = emojiSkinTone == tone
            val swatchBtn = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                contentDescription = "${tone.label} skin tone"
                background = panelRippleDrawable(
                    fillColor = if (isSelected) palette.accentContainer else 0x00000000,
                    rippleColor = palette.ripple,
                    cornerPx = 14f * density,
                    strokeColor = if (isSelected) palette.accent else null,
                    strokeWidthPx = if (isSelected) dp(1) else 0
                )
                setOnClickListener {
                    emojiSkinTone = tone
                    showSkinToneBar = false
                    callbacks.onSelectEmojiSkinTone(tone)
                    renderEmojiPanel()
                }
                val swatch = View(context).apply {
                    background = panelRoundedDrawable(
                        fillColor = tone.swatchColor,
                        cornerPx = 12f * density,
                        strokeColor = palette.hairline,
                        strokeWidthPx = dp(1)
                    )
                }
                addView(swatch, LayoutParams(dp(22), dp(22)))
            }
            emojiSkinToneBar.addView(
                swatchBtn,
                LayoutParams(0, dp(40), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
            )
        }
    }

    private fun makeCategoryPill(
        glyph: String,
        contentDesc: String,
        selected: Boolean,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = glyph
            contentDescription = contentDesc
            gravity = Gravity.CENTER
            minWidth = dp(42)
            minHeight = dp(40)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            background = panelRippleDrawable(
                fillColor = if (selected) palette.accentContainer else palette.containerLow,
                rippleColor = palette.ripple,
                cornerPx = 14f * density,
                strokeColor = if (selected) palette.accent else null,
                strokeWidthPx = if (selected) dp(1) else 0
            )
            setPadding(dp(9), dp(4), dp(9), dp(4))
            val lp = MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(3), 0, dp(3), 0)
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun renderKaomojiPanel() {
        setHeader(
            title = "Symbols & Kaomoji",
            badge = selectedSymbolGroup.label
        )

        val tabs = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        SymbolGroup.entries.forEach { grp ->
            tabs.addView(
                makeTabChip(grp.label, selected = selectedSymbolGroup == grp) {
                    selectedSymbolGroup = grp
                    renderCurrentPanel()
                }
            )
        }
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabs)
        }
        contentColumn.addView(scroll)

        val items = KaomojiAndSymbolsCatalog.itemsByGroup[selectedSymbolGroup].orEmpty()
        val cols = when {
            selectedSymbolGroup == SymbolGroup.KAOMOJI && isWideViewport() -> 4
            selectedSymbolGroup == SymbolGroup.KAOMOJI -> 3
            isWideViewport() -> 8
            else -> 6
        }
        var idx = 0
        while (idx < items.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val glyph = items.getOrNull(idx + c)
                if (glyph != null) {
                    val cell = makeKeyTile(glyph) { callbacks.onInsertText(glyph) }
                    row.addView(
                        cell,
                        LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(dp(3), dp(3), dp(3), dp(3))
                        }
                    )
                } else {
                    row.addView(View(context), LayoutParams(0, 1, 1f))
                }
            }
            contentColumn.addView(row)
            idx += cols
        }
    }

    private fun renderClipboardPanel() {
        setHeader(
            title = "Clipboard Vault",
            badge = if (isClipboardPaused) "Paused" else "${clipboardItems.size}",
            actions = listOf(
                HeaderAction(
                    label = if (inlineSearchActive) "Done" else "Search",
                    icon = PanelIconKind.SEARCH,
                    highlighted = inlineSearchActive
                ) {
                    callbacks.onToggleInlineSearch(!inlineSearchActive)
                }
            )
        )

        if (isClipboardPaused) {
            contentColumn.addView(
                makeBannerCard(
                    icon = PanelIconKind.INCOGNITO,
                    textValue = "Clipboard capture is paused while Incognito or Password protection is active."
                )
            )
        }

        if (clipboardItems.isEmpty()) {
            contentColumn.addView(
                makeEmptyStateCard(
                    icon = PanelIconKind.CLIPBOARD,
                    title = if (searchQuery.isNotBlank()) "No matching clips" else "Clipboard vault is empty",
                    subtitle = if (searchQuery.isNotBlank()) {
                        "No entries match \"$searchQuery\"."
                    } else {
                        "Text copied while Mykeyboard is active appears here for instant 1-tap pasting."
                    }
                )
            )
            return
        }

        val pinned = clipboardItems.filter { it.isPinned }
        val recent = clipboardItems.filterNot { it.isPinned }

        if (pinned.isNotEmpty()) {
            contentColumn.addView(makeSectionLabel("Pinned"))
            addClipboardGrid(pinned)
        }
        if (recent.isNotEmpty()) {
            if (pinned.isNotEmpty()) {
                contentColumn.addView(makeSectionLabel("Recent"))
            }
            addClipboardGrid(recent)
        }

        if (hasMoreClipboard) {
            contentColumn.addView(
                makeTabChip("Load More Clips", selected = false) {
                    callbacks.onLoadMoreClipboard()
                }.apply {
                    layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(2), dp(6), dp(2), dp(4))
                    }
                }
            )
        }
    }

    private fun addClipboardGrid(items: List<ClipboardItem>) {
        val cols = if (isWideViewport()) 2 else 1
        var idx = 0
        while (idx < items.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val item = items.getOrNull(idx + c)
                if (item != null) {
                    row.addView(
                        makeClipboardCard(item),
                        LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(dp(3), dp(4), dp(3), dp(4))
                        }
                    )
                } else {
                    row.addView(View(context), LayoutParams(0, 1, 1f))
                }
            }
            contentColumn.addView(row)
            idx += cols
        }
    }

    private fun makeClipboardCard(item: ClipboardItem): LinearLayout {
        val cardFill = if (item.isPinned) palette.accentContainer else palette.containerHigh
        val cardTextColor = if (item.isPinned) palette.onAccentContainer else palette.textPrimary

        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelRippleDrawable(
                fillColor = cardFill,
                rippleColor = palette.ripple,
                cornerPx = 16f * density,
                strokeColor = if (item.isPinned) palette.accent else palette.hairline,
                strokeWidthPx = dp(if (item.isPinned) 2 else 1)
            )
            setPadding(dp(14), dp(12), dp(10), dp(12))
            minimumHeight = dp(52)
            setOnClickListener { callbacks.onPasteClipboard(item) }

            val textView = TextView(context).apply {
                text = item.content
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(cardTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setLineSpacing(dp(2).toFloat(), 1f)
            }
            addView(
                textView,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, dp(10), 0)
                }
            )

            addView(
                makeIconButton(
                    icon = PanelIconKind.PIN,
                    tint = if (item.isPinned) palette.onAccent else palette.textSecondary,
                    fillColor = if (item.isPinned) palette.accent else palette.container,
                    strokeColor = if (item.isPinned) palette.onAccentContainer else palette.hairline,
                    contentDesc = if (item.isPinned) "Unpin clip" else "Pin clip"
                ) { callbacks.onTogglePinClipboard(item) }
            )
        }
    }

    private fun renderSnippetsPanel() {
        setHeader(
            title = "Snippets & Quick Info",
            actions = listOf(
                HeaderAction(
                    label = "Manage",
                    icon = PanelIconKind.SETTINGS,
                    highlighted = true
                ) {
                    callbacks.onOpenSettingsProductivity()
                }
            )
        )

        val now = ZonedDateTime.now()
        val formattedDate = runCatching { now.format(DateTimeFormatter.ofPattern(datePreset.pattern)) }
            .getOrDefault(datePreset.label)
        val formattedTime = runCatching { now.format(DateTimeFormatter.ofPattern(timePreset.pattern)) }
            .getOrDefault(timePreset.label)
        val formattedDateTime = runCatching {
            now.format(DateTimeFormatter.ofPattern(DateFormatPreset.DATE_TIME.pattern))
        }.getOrDefault(DateFormatPreset.DATE_TIME.label)

        contentColumn.addView(makeSectionLabel("Date & Time"))
        val dtRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        dtRow.addView(
            makeKeyTile(formattedDate) { callbacks.onInsertText(formattedDate) },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        )
        dtRow.addView(
            makeKeyTile(formattedTime) { callbacks.onInsertText(formattedTime) },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        )
        dtRow.addView(
            makeKeyTile("Date+Time") { callbacks.onInsertText(formattedDateTime) },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        )
        contentColumn.addView(dtRow)

        if (quickContacts.isNotEmpty()) {
            contentColumn.addView(makeSectionLabel("Quick Email & Phone"))
            quickContacts.forEach { contact ->
                val card = makeTwoLineInsertCard(
                    title = contact.label,
                    body = contact.value,
                    badge = contact.entryType.name
                ) { callbacks.onInsertText(contact.value) }
                contentColumn.addView(
                    card,
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(2), dp(3), dp(2), dp(3))
                    }
                )
            }
        }

        contentColumn.addView(makeSectionLabel("Snippets"))
        if (snippets.isEmpty()) {
            contentColumn.addView(
                makeEmptyStateCard(
                    icon = PanelIconKind.SNIPPETS,
                    title = "No snippets saved yet",
                    subtitle = "Tap Manage above to create reusable templates and shortcuts."
                )
            )
        } else {
            val cols = if (isWideViewport()) 2 else 1
            var idx = 0
            while (idx < snippets.size) {
                val row = LinearLayout(context).apply { orientation = HORIZONTAL }
                for (c in 0 until cols) {
                    val sn = snippets.getOrNull(idx + c)
                    if (sn != null) {
                        row.addView(
                            makeTwoLineInsertCard(sn.title, sn.content, sn.category) {
                                callbacks.onInsertText(sn.content)
                            },
                            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                                setMargins(dp(3), dp(3), dp(3), dp(3))
                            }
                        )
                    } else {
                        row.addView(View(context), LayoutParams(0, 1, 1f))
                    }
                }
                contentColumn.addView(row)
                idx += cols
            }
        }
    }

    private fun renderGifPanel() {
        setHeader(
            title = "Local GIF Vault",
            badge = "${localGifs.size}",
            actions = listOf(
                HeaderAction(
                    label = "Import",
                    icon = PanelIconKind.GIF,
                    highlighted = true
                ) {
                    callbacks.onOpenSettingsProductivity()
                }
            )
        )

        if (!supportsGifContent) {
            contentColumn.addView(
                makeBannerCard(
                    icon = PanelIconKind.GIF,
                    textValue = "Note: Current text field does not advertise image/gif insertion."
                )
            )
        }

        if (localGifs.isEmpty()) {
            contentColumn.addView(
                makeEmptyStateCard(
                    icon = PanelIconKind.GIF,
                    title = "No local GIFs imported",
                    subtitle = "Mykeyboard stays 100% offline. Tap Import to add local .gif files from your device."
                )
            )
            return
        }

        val cols = if (isWideViewport()) 4 else 3
        val tileHeight = dp(92)
        var idx = 0
        while (idx < localGifs.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val gif = localGifs.getOrNull(idx + c)
                if (gif != null) {
                    val gifFile = callbacks.resolveGifFile(gif.filePath)
                    val tile = LinearLayout(context).apply {
                        orientation = VERTICAL
                        gravity = Gravity.CENTER
                        contentDescription = "Send GIF"
                        background = panelRippleDrawable(
                            fillColor = palette.containerHigh,
                            rippleColor = palette.ripple,
                            cornerPx = 12f * density,
                            strokeColor = palette.hairline,
                            strokeWidthPx = dp(1)
                        )
                        setPadding(dp(2), dp(2), dp(2), dp(2))
                        setOnClickListener { callbacks.onSendGif(gif) }
                        addView(
                            AnimatedGifView(context, cornerRadiusDp = 10f).apply {
                                setGifFile(gifFile)
                            },
                            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                        )
                    }
                    row.addView(
                        tile,
                        LayoutParams(0, tileHeight, 1f).apply {
                            setMargins(dp(3), dp(3), dp(3), dp(3))
                        }
                    )
                } else {
                    row.addView(View(context), LayoutParams(0, tileHeight, 1f).apply {
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    })
                }
            }
            contentColumn.addView(row)
            idx += cols
        }
    }

    private fun renderAiAssistantPanel() {
        val state = aiPanelState
        setHeader(
            title = "Offline AI Assistant",
            badge = "${state.sourceLangCode.uppercase()} → ${state.targetLangCode.uppercase()}",
            actions = listOf(
                HeaderAction(
                    label = "Swap",
                    icon = PanelIconKind.TRANSLATE,
                    highlighted = false
                ) { callbacks.onSwapTranslationLanguages() },
                HeaderAction(
                    label = "Models",
                    icon = PanelIconKind.SETTINGS,
                    highlighted = false
                ) { callbacks.onOpenModelManager() }
            )
        )

        val preview = if (state.sourceText.isBlank()) {
            "Type or select text in the app to check grammar, rewrite, summarize, or translate offline."
        } else {
            state.sourceText
        }
        contentColumn.addView(
            makeBannerCard(
                icon = PanelIconKind.AI_SPARKLE,
                textValue = "${if (state.isFromSelection) "Selection" else "Draft"}: $preview"
            )
        )

        val actionRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        actionRow.addView(
            makeKeyTile("Grammar") { callbacks.onRunAiGrammar() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) }
        )
        actionRow.addView(
            makeKeyTile("Rewrite") { callbacks.onRunAiSentenceCorrection() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) }
        )
        actionRow.addView(
            makeKeyTile("Summarize") { callbacks.onRunAiSummarize() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) }
        )
        actionRow.addView(
            makeKeyTile("Translate") { callbacks.onRunAiTranslate() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) }
        )
        contentColumn.addView(actionRow)

        if (state.isLoading) {
            contentColumn.addView(
                makeBannerCard(icon = PanelIconKind.AI_SPARKLE, textValue = "Running offline AI analysis...")
            )
            return
        }

        val unavailable = state.unavailableMessage
        if (unavailable != null) {
            contentColumn.addView(makeBannerCard(icon = PanelIconKind.AI_SPARKLE, textValue = unavailable))
            if (state.showOpenModelManager) {
                contentColumn.addView(
                    makeTabChip("Open Model Manager", selected = true) { callbacks.onOpenModelManager() }
                )
            }
            return
        }

        val result = state.resultText
        if (result != null) {
            val resultCard = LinearLayout(context).apply {
                orientation = VERTICAL
                background = panelRoundedDrawable(
                    fillColor = palette.containerHigh,
                    cornerPx = 16f * density,
                    strokeColor = palette.accent,
                    strokeWidthPx = dp(1)
                )
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            resultCard.addView(
                TextView(context).apply {
                    text = state.resultTitle ?: "Suggested Result"
                    setTextColor(palette.accent)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = Typeface.DEFAULT_BOLD
                }
            )
            resultCard.addView(
                TextView(context).apply {
                    text = result
                    maxLines = 4
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(0, dp(4), 0, dp(4))
                }
            )
            state.notes.take(3).forEach { note ->
                resultCard.addView(
                    TextView(context).apply {
                        text = "• $note"
                        setTextColor(palette.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    }
                )
            }
            val confirmRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                setPadding(0, dp(8), 0, 0)
            }
            confirmRow.addView(
                makeTabChip("Accept & Replace", selected = true) {
                    callbacks.onAcceptAiSuggestion(result, state.isFromSelection, state.sourceText.length)
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, dp(4), 0) }
            )
            confirmRow.addView(
                makeTabChip("Discard", selected = false) {
                    callbacks.onDiscardAiSuggestion()
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(4), 0, 0, 0) }
            )
            resultCard.addView(confirmRow)
            contentColumn.addView(
                resultCard,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(2), dp(4), dp(2), dp(4))
                }
            )
        }
    }

    private data class HubTile(
        val icon: PanelIconKind,
        val label: String,
        val active: Boolean = false,
        val onClick: () -> Unit
    )

    private fun renderHubAndModesPanel() {
        setHeader(
            title = "Feature Hub",
            badge = advancedModes.formFactor.label,
            actions = listOf(
                HeaderAction(
                    label = if (isIncognitoActive) "Incognito ON" else "Incognito",
                    icon = PanelIconKind.INCOGNITO,
                    highlighted = isIncognitoActive
                ) { callbacks.onToggleIncognitoMode(!isIncognitoActive) }
            )
        )

        val tiles = listOf(
            HubTile(PanelIconKind.THEMES, "Themes") { callbacks.onOpenSettingsThemes() },
            HubTile(PanelIconKind.DRAW, "Draw Write") { callbacks.onSwitchPanel(PanelMode.HANDWRITING) },
            HubTile(PanelIconKind.CLIPBOARD, "Clipboard") { callbacks.onSwitchPanel(PanelMode.CLIPBOARD) },
            HubTile(PanelIconKind.SNIPPETS, "Snippets") { callbacks.onSwitchPanel(PanelMode.SNIPPETS) },
            HubTile(PanelIconKind.EMOJI, "Emoji") { callbacks.onSwitchPanel(PanelMode.EMOJI) },
            HubTile(PanelIconKind.GIF, "GIF Vault") { callbacks.onSwitchPanel(PanelMode.GIF) },
            HubTile(PanelIconKind.TRANSLATE, "Translate") {
                callbacks.onSwitchPanel(PanelMode.AI_ASSISTANT)
                callbacks.onRunAiTranslate()
            },
            HubTile(PanelIconKind.AI_SPARKLE, "AI Tools") { callbacks.onSwitchPanel(PanelMode.AI_ASSISTANT) },
            HubTile(PanelIconKind.VOICE_MIC, "Voice") { callbacks.onTriggerVoice() },
            HubTile(PanelIconKind.NUMPAD, "NumPad") { callbacks.onToggleNumberPad() },
            HubTile(PanelIconKind.CURSOR, if (advancedModes.cursorGestureEnabled) "Cursor ON" else "Cursor", advancedModes.cursorGestureEnabled) {
                callbacks.onToggleCursorGesture(!advancedModes.cursorGestureEnabled)
            },
            HubTile(PanelIconKind.GAMING, if (advancedModes.gamingModeEnabled) "Gaming ON" else "Gaming", advancedModes.gamingModeEnabled) {
                callbacks.onToggleGamingMode(!advancedModes.gamingModeEnabled)
            }
        )

        val cols = if (isWideViewport()) 6 else 4
        var idx = 0
        while (idx < tiles.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val tile = tiles.getOrNull(idx + c)
                if (tile != null) {
                    row.addView(
                        makeHubGridTile(tile),
                        LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(dp(3), dp(4), dp(3), dp(4))
                        }
                    )
                } else {
                    row.addView(View(context), LayoutParams(0, 1, 1f))
                }
            }
            contentColumn.addView(row)
            idx += cols
        }

        contentColumn.addView(makeSectionLabel("Layout Form Factor"))
        val layoutContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            background = panelRoundedDrawable(palette.containerLow, 16f * density)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val layoutRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        LayoutFormFactor.entries.forEach { factor ->
            layoutRow.addView(
                makeTabChip(factor.label, selected = advancedModes.formFactor == factor) {
                    callbacks.onSetFormFactor(factor)
                }
            )
        }
        val layoutScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(layoutRow)
        }
        layoutContainer.addView(layoutScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        contentColumn.addView(layoutContainer)

        val privacyRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        privacyRow.addView(
            makeTabChip("Privacy & Data", selected = false) {
                callbacks.onOpenSettingsPrivacy()
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
        contentColumn.addView(privacyRow)
    }

    private fun renderHandwritingPanel() {
        handwritingCandidateStrip.visibility = View.VISIBLE
        rebuildHandwritingSuggestionStrip()
        val canvasHeightDp = if (isCompactHeight()) 136 else 204
        val canvas = handwritingCanvas ?: HandwritingCanvasView(context) { strokes ->
            callbacks.onHandwritingStrokesChanged(strokes, handwritingLanguage)
        }.also {
            handwritingCanvas = it
            val bottomIdx = indexOfChild(bottomDivider).coerceAtLeast(1)
            addView(it, bottomIdx, LayoutParams(LayoutParams.MATCH_PARENT, dp(canvasHeightDp)))
        }
        val lp = canvas.layoutParams as? LayoutParams
        if (lp != null && lp.height != dp(canvasHeightDp)) {
            lp.height = dp(canvasHeightDp)
            canvas.layoutParams = lp
        }
        canvas.setLanguage(handwritingLanguage)
        canvas.applyTheme(theme)
    }

    private fun rebuildHandwritingSuggestionStrip() {
        handwritingCandidateStrip.removeAllViews()
        if (handwritingCandidates.isEmpty()) {
            val hint = TextView(context).apply {
                text = if (handwritingLanguage == LanguageId.HINDI) {
                    "हिन्दी अक्षर लिखें — ऊपर सुझाव दिखेंगे"
                } else {
                    "Draw letters below — top matches appear here"
                }
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
            }
            handwritingCandidateStrip.addView(hint, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            return
        }
        handwritingCandidates.take(5).forEachIndexed { idx, word ->
            val isTop = idx == 0
            val chip = TextView(context).apply {
                text = word
                gravity = Gravity.CENTER
                minHeight = dp(40)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = if (isTop) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (isTop) palette.onAccent else palette.textPrimary)
                background = panelRippleDrawable(
                    fillColor = if (isTop) palette.accent else palette.containerHigh,
                    rippleColor = palette.ripple,
                    cornerPx = 14f * density
                )
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setOnClickListener {
                    callbacks.onCommitHandwritingCandidate(word)
                    handwritingCanvas?.clear()
                    handwritingCandidates = emptyList()
                    rebuildHandwritingSuggestionStrip()
                }
            }
            handwritingCandidateStrip.addView(
                chip,
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(dp(3), dp(2), dp(3), dp(2))
                }
            )
        }
    }

    // =========================================================================
    // 4. REUSABLE M3 EXPRESSIVE PANEL PRIMITIVES
    // =========================================================================

    private fun makeHubGridTile(tile: HubTile): LinearLayout {
        val iconFill = if (tile.active) palette.accent else palette.containerHigh
        val iconTint = if (tile.active) palette.onAccent else palette.textPrimary
        val corner = if (tile.active) 18f else 14f

        return LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            contentDescription = tile.label
            minimumHeight = dp(64)
            setOnClickListener { tile.onClick() }

            val iconBox = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                background = panelRippleDrawable(
                    fillColor = iconFill,
                    rippleColor = palette.ripple,
                    cornerPx = corner * density,
                    strokeColor = if (!tile.active && palette.showBorders) palette.borderColor else null,
                    strokeWidthPx = if (!tile.active && palette.showBorders) dp(1) else 0
                )
                val img = ImageView(context).apply {
                    setImageDrawable(PanelVectorIconDrawable(tile.icon, iconTint, dp(22)))
                }
                addView(img, LayoutParams(dp(22), dp(22)))
            }
            addView(iconBox, LayoutParams(dp(52), dp(46)))

            val title = TextView(context).apply {
                text = tile.label
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setTextColor(if (tile.active) palette.textPrimary else palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = if (tile.active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setPadding(0, dp(4), 0, 0)
            }
            addView(title, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    private fun makeTwoLineInsertCard(
        title: String,
        body: String,
        badge: String?,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = VERTICAL
            minimumHeight = dp(52)
            background = panelRippleDrawable(
                fillColor = palette.containerHigh,
                rippleColor = palette.ripple,
                cornerPx = 14f * density,
                strokeColor = palette.hairline,
                strokeWidthPx = dp(1)
            )
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { onClick() }

            val topRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(
                TextView(context).apply {
                    text = title
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.DEFAULT_BOLD
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
            if (!badge.isNullOrBlank()) {
                topRow.addView(
                    TextView(context).apply {
                        text = badge
                        setTextColor(palette.onAccentContainer)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        background = panelRoundedDrawable(palette.accentContainer, 50f * density)
                        setPadding(dp(8), dp(2), dp(8), dp(2))
                    }
                )
            }
            addView(topRow)

            addView(
                TextView(context).apply {
                    text = body
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(palette.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, dp(3), 0, 0)
                }
            )
        }
    }

    private fun makeBannerCard(icon: PanelIconKind, textValue: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelRoundedDrawable(
                fillColor = palette.containerLow,
                cornerPx = 14f * density,
                strokeColor = palette.hairline,
                strokeWidthPx = dp(1)
            )
            setPadding(dp(12), dp(10), dp(12), dp(10))
            val lp = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(2), dp(3), dp(2), dp(5))
            layoutParams = lp

            val img = ImageView(context).apply {
                setImageDrawable(PanelVectorIconDrawable(icon, palette.accent, dp(18)))
            }
            addView(
                img,
                LayoutParams(dp(18), dp(18)).apply { rightMargin = dp(10) }
            )
            addView(
                TextView(context).apply {
                    text = textValue
                    setTextColor(palette.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
        }
    }

    private fun makeEmptyStateCard(
        icon: PanelIconKind,
        title: String,
        subtitle: String
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = panelRoundedDrawable(
                fillColor = palette.containerLow,
                cornerPx = 18f * density,
                strokeColor = palette.hairline,
                strokeWidthPx = dp(1)
            )
            setPadding(dp(18), dp(18), dp(18), dp(18))
            val lp = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(2), dp(6), dp(2), dp(6))
            layoutParams = lp

            val iconCircle = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                background = panelRoundedDrawable(palette.accentContainer, 24f * density)
                addView(
                    ImageView(context).apply {
                        setImageDrawable(PanelVectorIconDrawable(icon, palette.onAccentContainer, dp(22)))
                    },
                    LayoutParams(dp(22), dp(22))
                )
            }
            addView(iconCircle, LayoutParams(dp(44), dp(44)))

            addView(
                TextView(context).apply {
                    text = title
                    gravity = Gravity.CENTER
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dp(8), 0, dp(3))
                }
            )
            addView(
                TextView(context).apply {
                    text = subtitle
                    gravity = Gravity.CENTER
                    setTextColor(palette.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                }
            )
        }
    }

    private fun makeActionChip(
        label: String?,
        icon: PanelIconKind?,
        highlighted: Boolean,
        contentDesc: String = label ?: "",
        onClick: () -> Unit
    ): LinearLayout {
        val fill = if (highlighted) palette.accentContainer else palette.container
        val fg = if (highlighted) palette.onAccentContainer else palette.textPrimary
        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = contentDesc
            minimumHeight = dp(40)
            minimumWidth = dp(44)
            background = panelRippleDrawable(
                fillColor = fill,
                rippleColor = palette.ripple,
                cornerPx = 20f * density,
                strokeColor = if (highlighted) palette.accent else null,
                strokeWidthPx = if (highlighted) dp(1) else 0
            )
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { onClick() }

            if (icon != null) {
                addView(
                    ImageView(context).apply {
                        setImageDrawable(PanelVectorIconDrawable(icon, fg, dp(16)))
                    },
                    LayoutParams(dp(16), dp(16))
                )
            }
            if (!label.isNullOrBlank()) {
                addView(
                    TextView(context).apply {
                        text = label
                        setTextColor(fg)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = Typeface.DEFAULT_BOLD
                        if (icon != null) setPadding(dp(5), 0, 0, 0)
                    }
                )
            }
            val lp = MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(4), 0, 0, 0)
            layoutParams = lp
        }
    }

    private fun makeIconButton(
        icon: PanelIconKind,
        tint: Int,
        contentDesc: String,
        fillColor: Int = palette.container,
        strokeColor: Int? = null,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = contentDesc
            background = panelRippleDrawable(
                fillColor = fillColor,
                rippleColor = palette.ripple,
                cornerPx = 22f * density,
                strokeColor = strokeColor,
                strokeWidthPx = if (strokeColor != null) dp(1) else 0
            )
            setOnClickListener { onClick() }
            addView(
                ImageView(context).apply {
                    setImageDrawable(PanelVectorIconDrawable(icon, tint, dp(18)))
                },
                LayoutParams(dp(18), dp(18))
            )
            layoutParams = LayoutParams(dp(44), dp(44)).apply {
                setMargins(dp(4), 0, 0, 0)
            }
        }
    }

    private fun makeTabChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        val fill = if (selected) palette.accent else palette.container
        val fg = if (selected) palette.onAccent else palette.textPrimary
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            minHeight = dp(42)
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            background = panelRippleDrawable(fill, palette.ripple, 18f * density)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            val lp = MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(3), dp(2), dp(3), dp(2))
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun makeKeyTile(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            background = panelRippleDrawable(
                fillColor = palette.containerHigh,
                rippleColor = palette.ripple,
                cornerPx = 14f * density,
                strokeColor = if (palette.showBorders) palette.borderColor else palette.hairline,
                strokeWidthPx = dp(1)
            )
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (tilePreviewEnabled && v.isAttachedToWindow) {
                            tilePopup.showSimplePreview(
                                v,
                                RectF(0f, 0f, v.width.toFloat(), v.height.toFloat()),
                                label
                            )
                        }
                    }
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> tilePopup.dismiss()
                }
                false
            }
        }
    }

    private fun makeSectionLabel(textValue: String): TextView {
        return TextView(context).apply {
            text = textValue
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(4), dp(8), dp(4), dp(4))
        }
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()
    private fun dp(value: Float): Int = (value * density).roundToInt()
}
