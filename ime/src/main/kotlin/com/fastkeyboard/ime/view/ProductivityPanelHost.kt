package com.fastkeyboard.ime.view

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.fastkeyboard.core.model.AdvancedModePreferences
import com.fastkeyboard.core.model.ClipboardItem
import com.fastkeyboard.core.model.DateFormatPreset
import com.fastkeyboard.core.model.KeyboardThemeTokens
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LayoutFormFactor
import com.fastkeyboard.core.model.LocalGifItem
import com.fastkeyboard.core.model.PanelMode
import com.fastkeyboard.core.model.QuickContactItem
import com.fastkeyboard.core.model.SnippetItem
import com.fastkeyboard.data.productivity.EmojiCatalog
import com.fastkeyboard.data.productivity.EmojiCategory
import com.fastkeyboard.data.productivity.KaomojiAndSymbolsCatalog
import com.fastkeyboard.data.productivity.SymbolGroup
import com.fastkeyboard.language.StrokePoint
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Well-structured AMOLED dark ViewGroup host for all FastKeyboard panels:
 * - Emoji (search + category icons + 7-col grid + backspace footer)
 * - Kaomoji & Symbols (Math, Currency, Arrows)
 * - Local Offline GIFs (via FileProvider + commitContent)
 * - Clipboard History (elevated rounded cards + quick Pin/Del/Search)
 * - Snippets, Contacts, Date & Time
 * - Offline AI Assistant (Grammar, Rewrite, Summarize, Translate)
 * - Feature Hub & Modes (4-column icon grid + Form Factor selector + quick toggles)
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
        fun onBackspaceKey()
        fun onPasteClipboard(item: ClipboardItem)
        fun onTogglePinClipboard(item: ClipboardItem)
        fun onDeleteClipboard(id: Long)
        fun onClearUnpinnedClipboard()
        fun onLoadMoreClipboard()
        fun onSendGif(item: LocalGifItem)
        fun onOpenSettingsProductivity()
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
    private var activePanel = PanelMode.NONE
    private var inlineSearchActive = false
    private var searchQuery = ""

    private var selectedEmojiCategory: EmojiCategory? = null
    private var selectedSymbolGroup: SymbolGroup = SymbolGroup.KAOMOJI

    private val searchBanner: LinearLayout
    private val searchBannerText: TextView
    private val contentScroll: ScrollView
    private val contentColumn: LinearLayout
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
    private val handwritingCandidateStrip: LinearLayout

    init {
        orientation = VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(4))

        handwritingCandidateStrip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }
        addView(handwritingCandidateStrip, LayoutParams(LayoutParams.MATCH_PARENT, dp(36)))

        searchBanner = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        searchBannerText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(4), dp(4), dp(6), dp(4))
        }
        searchBanner.addView(searchBannerText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        searchBanner.addView(makeSmallButton("Clear") { callbacks.onClearInlineSearch() })
        searchBanner.addView(makeSmallButton("Done") { callbacks.onToggleInlineSearch(false) })
        addView(searchBanner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        contentColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, dp(2), 0, dp(6))
        }
        contentScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(contentColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(contentScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(230)))

        bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(2))
        }
        addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(40)))

        applyTheme(theme)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens) {
        theme = newTheme
        setBackgroundColor(newTheme.backgroundColor)
        searchBanner.background = roundedBox(newTheme.functionalKeyBackgroundColor, cornerDp = 16f)
        searchBannerText.setTextColor(newTheme.keyTextColor)
        renderCurrentPanel()
    }

    fun showPanel(mode: PanelMode, inlineSearch: Boolean, query: String) {
        activePanel = mode
        inlineSearchActive = inlineSearch
        searchQuery = query
        visibility = if (mode == PanelMode.NONE) View.GONE else View.VISIBLE
        if (mode == PanelMode.NONE) return

        val scrollLp = contentScroll.layoutParams as LayoutParams
        scrollLp.height = if (inlineSearch) dp(112) else dp(236)
        contentScroll.layoutParams = scrollLp

        bottomBar.visibility = if (inlineSearch) View.GONE else View.VISIBLE
        searchBanner.visibility = if (inlineSearch) View.VISIBLE else View.GONE
        searchBannerText.text = if (query.isEmpty()) "Type below to filter..." else "🔍  $query"

        renderCurrentPanel()
    }

    fun updateEmojiHistory(recent: List<String>, frequent: List<String>) {
        recentEmojis = recent
        frequentEmojis = frequent
        if (activePanel == PanelMode.EMOJI) renderCurrentPanel()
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
        if (activePanel == PanelMode.HANDWRITING) {
            rebuildHandwritingSuggestionStrip()
        }
    }

    private fun renderCurrentPanel() {
        if (activePanel == PanelMode.NONE) return
        handwritingCandidateStrip.visibility = if (activePanel == PanelMode.HANDWRITING) View.VISIBLE else View.GONE
        contentScroll.visibility = if (activePanel == PanelMode.HANDWRITING) View.GONE else View.VISIBLE
        if (activePanel != PanelMode.HANDWRITING) {
            handwritingCanvas?.let { removeView(it) }
            handwritingCanvas = null
        }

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

    private fun rebuildBottomBar() {
        bottomBar.removeAllViews()
        bottomBar.addView(makeFooterTab("⌨", selected = false) {
            callbacks.onSwitchPanel(PanelMode.NONE)
        })

        when (activePanel) {
            PanelMode.EMOJI,
            PanelMode.KAOMOJI_SYMBOLS,
            PanelMode.GIF -> {
                bottomBar.addView(makeFooterTab("😊", selected = activePanel == PanelMode.EMOJI) {
                    callbacks.onSwitchPanel(PanelMode.EMOJI)
                })
                bottomBar.addView(makeFooterTab("☺ Symbols", selected = activePanel == PanelMode.KAOMOJI_SYMBOLS) {
                    callbacks.onSwitchPanel(PanelMode.KAOMOJI_SYMBOLS)
                })
                bottomBar.addView(makeFooterTab("GIF", selected = activePanel == PanelMode.GIF) {
                    callbacks.onSwitchPanel(PanelMode.GIF)
                })
                bottomBar.addView(makeFooterTab("⌫", selected = false) {
                    callbacks.onBackspaceKey()
                })
            }

            PanelMode.CLIPBOARD,
            PanelMode.SNIPPETS -> {
                bottomBar.addView(makeFooterTab("Clipboard", selected = activePanel == PanelMode.CLIPBOARD) {
                    callbacks.onSwitchPanel(PanelMode.CLIPBOARD)
                })
                bottomBar.addView(makeFooterTab("Snippets", selected = activePanel == PanelMode.SNIPPETS) {
                    callbacks.onSwitchPanel(PanelMode.SNIPPETS)
                })
                bottomBar.addView(makeFooterTab("⚙ Manage", selected = false) {
                    callbacks.onOpenSettingsProductivity()
                })
            }

            PanelMode.MODES,
            PanelMode.AI_ASSISTANT -> {
                bottomBar.addView(makeFooterTab("All Tools", selected = activePanel == PanelMode.MODES) {
                    callbacks.onSwitchPanel(PanelMode.MODES)
                })
                bottomBar.addView(makeFooterTab("✨ AI", selected = activePanel == PanelMode.AI_ASSISTANT) {
                    callbacks.onSwitchPanel(PanelMode.AI_ASSISTANT)
                })
                bottomBar.addView(makeFooterTab("✍ Draw", selected = false) {
                    callbacks.onSwitchPanel(PanelMode.HANDWRITING)
                })
                bottomBar.addView(makeFooterTab("Settings", selected = false) {
                    callbacks.onOpenSettingsProductivity()
                })
            }

            PanelMode.HANDWRITING -> {
                bottomBar.addView(
                    makeFooterTab(
                        if (handwritingLanguage == LanguageId.HINDI) "🌐 हिन्दी" else "🌐 English",
                        selected = true
                    ) {
                        handwritingLanguage = if (handwritingLanguage == LanguageId.HINDI) {
                            LanguageId.ENGLISH
                        } else {
                            LanguageId.HINDI
                        }
                        handwritingCanvas?.clear()
                        handwritingCandidates = emptyList()
                        rebuildHandwritingSuggestionStrip()
                        rebuildBottomBar()
                    }
                )
                bottomBar.addView(makeFooterTab("Clear", selected = false) {
                    handwritingCanvas?.clear()
                    handwritingCandidates = emptyList()
                    rebuildHandwritingSuggestionStrip()
                })
                bottomBar.addView(makeFooterTab("Space", selected = false) {
                    val top = handwritingCandidates.firstOrNull()
                    if (top != null) {
                        callbacks.onCommitHandwritingCandidate("$top ")
                        handwritingCanvas?.clear()
                        handwritingCandidates = emptyList()
                        rebuildHandwritingSuggestionStrip()
                    } else {
                        callbacks.onInsertText(" ")
                    }
                })
                bottomBar.addView(makeFooterTab("⌫", selected = false) {
                    if (handwritingCanvas?.hasStrokes() == true) {
                        handwritingCanvas?.clear()
                        handwritingCandidates = emptyList()
                        rebuildHandwritingSuggestionStrip()
                    } else {
                        callbacks.onBackspaceKey()
                    }
                })
            }

            PanelMode.NONE -> Unit
        }
    }

    private fun renderHandwritingPanel() {
        handwritingCandidateStrip.visibility = View.VISIBLE
        rebuildHandwritingSuggestionStrip()
        val canvas = handwritingCanvas ?: HandwritingCanvasView(context) { strokes ->
            callbacks.onHandwritingStrokesChanged(strokes, handwritingLanguage)
        }.also {
            handwritingCanvas = it
            val bottomIdx = indexOfChild(bottomBar).coerceAtLeast(1)
            addView(it, bottomIdx, LayoutParams(LayoutParams.MATCH_PARENT, dp(200)))
        }
        canvas.applyTheme(theme)
    }

    private fun rebuildHandwritingSuggestionStrip() {
        handwritingCandidateStrip.removeAllViews()
        if (handwritingCandidates.isEmpty()) {
            val hint = TextView(context).apply {
                text = if (handwritingLanguage == LanguageId.HINDI) {
                    "चित्र / अक्षर लिखें (जैसे: न, क, म, नही) — ऊपर सुझाव दिखेंगे"
                } else {
                    "Draw letters or short words below (English) — suggestions appear here"
                }
                setTextColor(theme.functionalKeyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                gravity = Gravity.CENTER
            }
            handwritingCandidateStrip.addView(hint, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            return
        }
        handwritingCandidates.take(5).forEachIndexed { idx, word ->
            val chip = TextView(context).apply {
                text = word
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = if (idx == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (idx == 0) theme.accentColor else theme.keyTextColor)
                background = roundedBox(
                    if (idx == 0) theme.keyPressedColor else theme.functionalKeyBackgroundColor,
                    cornerDp = 12f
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
                    setMargins(dp(2), 0, dp(2), 0)
                }
            )
        }
    }

    private fun makeFooterTab(label: String, selected: Boolean, onClick: () -> Unit): LinearLayout {
        return LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            layoutParams = lp
            setOnClickListener { onClick() }

            val txt = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (selected) theme.keyTextColor else theme.functionalKeyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            addView(txt, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

            val indicator = View(context).apply {
                setBackgroundColor(if (selected) theme.accentColor else Color.TRANSPARENT)
            }
            addView(indicator, LayoutParams(dp(28), dp(3)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            })
        }
    }

    private fun renderEmojiPanel() {
        val catRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        catRow.addView(
            makeTabChip(
                if (inlineSearchActive) "Close" else "🔍 Search",
                selected = inlineSearchActive
            ) {
                callbacks.onToggleInlineSearch(!inlineSearchActive)
            }
        )
        catRow.addView(makeCategoryIconChip("🕒", selected = selectedEmojiCategory == null && !inlineSearchActive) {
            selectedEmojiCategory = null
            renderCurrentPanel()
        })
        EmojiCategory.entries.forEach { cat ->
            val icon = categoryIconFor(cat)
            catRow.addView(makeCategoryIconChip(icon, selected = selectedEmojiCategory == cat && !inlineSearchActive) {
                selectedEmojiCategory = cat
                renderCurrentPanel()
            })
        }
        val catScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(catRow)
        }
        contentColumn.addView(catScroll)

        if (inlineSearchActive || searchQuery.isNotBlank()) {
            val matches = EmojiCatalog.search(searchQuery, limit = 49).map { it.glyph }
            if (matches.isEmpty()) {
                contentColumn.addView(makeInfoText("No matching emojis for \"$searchQuery\""))
            } else {
                addEmojiGrid(matches)
            }
            return
        }

        val cat = selectedEmojiCategory
        if (cat == null) {
            if (recentEmojis.isNotEmpty()) {
                contentColumn.addView(makeSectionLabel("Recent"))
                addEmojiGrid(recentEmojis.take(14))
            }
            if (frequentEmojis.isNotEmpty()) {
                contentColumn.addView(makeSectionLabel("Frequent"))
                addEmojiGrid(frequentEmojis.take(14))
            }
            if (recentEmojis.isEmpty() && frequentEmojis.isEmpty()) {
                contentColumn.addView(makeSectionLabel("Popular"))
                addEmojiGrid(EmojiCatalog.all.take(28).map { it.glyph })
            }
        } else {
            contentColumn.addView(makeSectionLabel(cat.label))
            addEmojiGrid(EmojiCatalog.byCategory(cat).map { it.glyph })
        }
    }

    private fun categoryIconFor(cat: EmojiCategory): String {
        val first = EmojiCatalog.byCategory(cat).firstOrNull()?.glyph
        return first ?: cat.label.take(2)
    }

    private fun makeCategoryIconChip(icon: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = icon
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = if (selected) roundedBox(theme.accentColor, cornerDp = 14f) else null
            setPadding(dp(9), dp(5), dp(9), dp(5))
            setOnClickListener { onClick() }
        }
    }

    private fun addEmojiGrid(emojis: List<String>) {
        val cols = 7
        var idx = 0
        while (idx < emojis.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val item = emojis.getOrNull(idx + c)
                if (item != null) {
                    val btn = TextView(context).apply {
                        text = item
                        gravity = Gravity.CENTER
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                        setPadding(dp(2), dp(6), dp(2), dp(6))
                        setOnClickListener { callbacks.onInsertEmoji(item) }
                    }
                    row.addView(btn, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                } else {
                    row.addView(View(context), LayoutParams(0, 1, 1f))
                }
            }
            contentColumn.addView(row)
            idx += cols
        }
    }

    private fun renderKaomojiPanel() {
        val tabs = LinearLayout(context).apply { orientation = HORIZONTAL }
        SymbolGroup.entries.forEach { grp ->
            tabs.addView(makeTabChip(grp.label, selected = selectedSymbolGroup == grp) {
                selectedSymbolGroup = grp
                renderCurrentPanel()
            })
        }
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabs)
        }
        contentColumn.addView(scroll)

        val items = KaomojiAndSymbolsCatalog.itemsByGroup[selectedSymbolGroup].orEmpty()
        val cols = if (selectedSymbolGroup == SymbolGroup.KAOMOJI) 3 else 6
        var idx = 0
        while (idx < items.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val glyph = items.getOrNull(idx + c)
                if (glyph != null) {
                    val cell = makeKeyTile(glyph) { callbacks.onInsertText(glyph) }
                    row.addView(cell, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    })
                } else {
                    row.addView(View(context), LayoutParams(0, 1, 1f))
                }
            }
            contentColumn.addView(row)
            idx += cols
        }
    }

    private fun renderClipboardPanel() {
        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }
        topBar.addView(
            makeSectionLabel("Clipboard History").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(theme.keyTextColor)
            },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        topBar.addView(makeTabChip(if (inlineSearchActive) "Close" else "🔍 Search", inlineSearchActive) {
            callbacks.onToggleInlineSearch(!inlineSearchActive)
        })
        topBar.addView(makeTabChip("Clear", false) {
            callbacks.onClearUnpinnedClipboard()
        })
        contentColumn.addView(topBar)

        if (isClipboardPaused) {
            contentColumn.addView(makeBannerCard("🕶 Clipboard capture is paused in Incognito or Password mode."))
        }

        if (clipboardItems.isEmpty()) {
            contentColumn.addView(makeBannerCard("No clipboard entries yet. Text copied while FastKeyboard is active appears here."))
            return
        }

        clipboardItems.forEach { item ->
            val card = LinearLayout(context).apply {
                orientation = VERTICAL
                background = roundedBox(theme.keyBackgroundColor, cornerDp = 12f)
                setPadding(dp(12), dp(10), dp(12), dp(8))
            }
            val textView = TextView(context).apply {
                text = if (item.isPinned) "📌  ${item.content}" else item.content
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(theme.keyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setOnClickListener { callbacks.onPasteClipboard(item) }
            }
            card.addView(textView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

            val footerRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, 0)
            }
            footerRow.addView(makeSmallButton("Paste") { callbacks.onPasteClipboard(item) })
            footerRow.addView(makeSmallButton(if (item.isPinned) "Unpin" else "Pin") {
                callbacks.onTogglePinClipboard(item)
            })
            footerRow.addView(View(context), LayoutParams(0, 1, 1f))
            footerRow.addView(makeSmallButton("Delete") { callbacks.onDeleteClipboard(item.id) })
            card.addView(footerRow)

            contentColumn.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(2), dp(4), dp(2), dp(4))
            })
        }

        if (hasMoreClipboard) {
            contentColumn.addView(makeTabChip("Load More Clips", false) { callbacks.onLoadMoreClipboard() })
        }
    }

    private fun renderSnippetsPanel() {
        val addCard = makeKeyTile("+ Add Snippets, Shortcuts & Quick Info") {
            callbacks.onOpenSettingsProductivity()
        }
        addCard.background = roundedBox(theme.functionalKeyBackgroundColor, cornerDp = 12f)
        contentColumn.addView(addCard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(2), dp(3), dp(2), dp(6))
        })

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
        dtRow.addView(makeKeyTile(formattedDate) { callbacks.onInsertText(formattedDate) },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        dtRow.addView(makeKeyTile(formattedTime) { callbacks.onInsertText(formattedTime) },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        dtRow.addView(makeKeyTile("Date+Time") { callbacks.onInsertText(formattedDateTime) },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        contentColumn.addView(dtRow)

        if (quickContacts.isNotEmpty()) {
            contentColumn.addView(makeSectionLabel("Quick Email & Phone"))
            quickContacts.forEach { contact ->
                val row = makeKeyTile("${contact.label}: ${contact.value}") {
                    callbacks.onInsertText(contact.value)
                }
                contentColumn.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(2), dp(3), dp(2), dp(3))
                })
            }
        }

        contentColumn.addView(makeSectionLabel("Snippets"))
        if (snippets.isEmpty()) {
            contentColumn.addView(makeInfoText("No snippets saved yet. Tap '+ Add Snippets' above to create reusable text."))
        } else {
            snippets.forEach { snippet ->
                val tile = makeKeyTile("${snippet.title} — ${snippet.content}") {
                    callbacks.onInsertText(snippet.content)
                }
                contentColumn.addView(tile, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(2), dp(3), dp(2), dp(3))
                })
            }
        }
    }

    private fun renderGifPanel() {
        contentColumn.addView(
            makeBannerCard("Offline GIF Vault: Only local GIFs imported by you are stored (no online GIF search).")
        )
        if (!supportsGifContent) {
            contentColumn.addView(
                makeInfoText("Note: Current text box does not advertise image/gif insertion.")
            )
        }
        contentColumn.addView(
            makeKeyTile("+ Import / Manage Local GIFs") { callbacks.onOpenSettingsProductivity() },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(2), dp(4), dp(2), dp(6))
            }
        )

        if (localGifs.isEmpty()) {
            contentColumn.addView(makeInfoText("No local GIFs imported yet."))
            return
        }

        localGifs.forEach { gif ->
            val kb = (gif.sizeBytes / 1024L).coerceAtLeast(1L)
            val tile = makeKeyTile("🎞  ${gif.displayName} ($kb KB)") {
                callbacks.onSendGif(gif)
            }
            contentColumn.addView(tile, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            })
        }
    }

    private fun renderAiAssistantPanel() {
        val state = aiPanelState
        contentColumn.addView(
            makeSectionLabel(if (state.isFromSelection) "Selected Text" else "Text Before Cursor")
        )
        val preview = if (state.sourceText.isBlank()) {
            "(Type or select text in the app to check grammar, rewrite, summarize, or translate offline)"
        } else {
            state.sourceText
        }
        contentColumn.addView(makeBannerCard(preview))

        val actionRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        actionRow.addView(makeKeyTile("Grammar") { callbacks.onRunAiGrammar() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) })
        actionRow.addView(makeKeyTile("Rewrite") { callbacks.onRunAiSentenceCorrection() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) })
        actionRow.addView(makeKeyTile("Summarize") { callbacks.onRunAiSummarize() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) })
        actionRow.addView(makeKeyTile("${state.sourceLangCode.uppercase()}→${state.targetLangCode.uppercase()}") {
            callbacks.onRunAiTranslate()
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) })
        contentColumn.addView(actionRow)

        val utilRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        utilRow.addView(makeTabChip("Swap ${state.sourceLangCode.uppercase()}↔${state.targetLangCode.uppercase()}", false) {
            callbacks.onSwapTranslationLanguages()
        })
        utilRow.addView(makeTabChip("Model Manager", false) {
            callbacks.onOpenModelManager()
        })
        contentColumn.addView(utilRow)

        if (state.isLoading) {
            contentColumn.addView(makeBannerCard("Running offline AI analysis..."))
            return
        }

        val unavailable = state.unavailableMessage
        if (unavailable != null) {
            contentColumn.addView(makeBannerCard(unavailable))
            if (state.showOpenModelManager) {
                contentColumn.addView(makeTabChip("Open Model Manager", true) {
                    callbacks.onOpenModelManager()
                })
            }
            return
        }

        val result = state.resultText
        if (result != null) {
            contentColumn.addView(makeSectionLabel(state.resultTitle ?: "Suggested Result"))
            val resultBox = makeKeyTile(result) {}
            resultBox.maxLines = 4
            contentColumn.addView(resultBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(2), dp(3), dp(2), dp(4))
            })
            state.notes.take(3).forEach { note ->
                contentColumn.addView(makeInfoText("• $note"))
            }
            val confirmRow = LinearLayout(context).apply { orientation = HORIZONTAL }
            confirmRow.addView(makeTabChip("Accept & Replace", true) {
                callbacks.onAcceptAiSuggestion(result, state.isFromSelection, state.sourceText.length)
            })
            confirmRow.addView(makeTabChip("Discard", false) {
                callbacks.onDiscardAiSuggestion()
            })
            contentColumn.addView(confirmRow)
        }
    }

    private data class HubTile(
        val icon: String,
        val label: String,
        val active: Boolean = false,
        val onClick: () -> Unit
    )

    private fun renderHubAndModesPanel() {
        contentColumn.addView(makeSectionLabel("FastKeyboard Feature Hub"))
        val tiles = listOf(
            HubTile("🎨", "Themes") { callbacks.onOpenSettingsThemes() },
            HubTile("✍", "Draw Write") { callbacks.onSwitchPanel(PanelMode.HANDWRITING) },
            HubTile("📋", "Clipboard") { callbacks.onSwitchPanel(PanelMode.CLIPBOARD) },
            HubTile("⚡", "Snippets") { callbacks.onSwitchPanel(PanelMode.SNIPPETS) },
            HubTile("😊", "Emoji") { callbacks.onSwitchPanel(PanelMode.EMOJI) },
            HubTile("🎞", "Add GIFs") { callbacks.onSwitchPanel(PanelMode.GIF) },
            HubTile("文A", "Translate") {
                callbacks.onSwitchPanel(PanelMode.AI_ASSISTANT)
                callbacks.onRunAiTranslate()
            },
            HubTile("✨", "AI Tools") { callbacks.onSwitchPanel(PanelMode.AI_ASSISTANT) },
            HubTile("🎙", "Voice") { callbacks.onTriggerVoice() },
            HubTile("🔢", "NumPad") { callbacks.onToggleNumberPad() },
            HubTile("◀▶", if (advancedModes.cursorGestureEnabled) "Cursor ON" else "Cursor OFF", advancedModes.cursorGestureEnabled) {
                callbacks.onToggleCursorGesture(!advancedModes.cursorGestureEnabled)
            },
            HubTile("🎮", if (advancedModes.gamingModeEnabled) "Gaming ON" else "Gaming", advancedModes.gamingModeEnabled) {
                callbacks.onToggleGamingMode(!advancedModes.gamingModeEnabled)
            }
        )

        val cols = 4
        var idx = 0
        while (idx < tiles.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val tile = tiles.getOrNull(idx + c)
                if (tile != null) {
                    row.addView(makeHubGridTile(tile), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(3), dp(4), dp(3), dp(4))
                    })
                } else {
                    row.addView(View(context), LayoutParams(0, 1, 1f))
                }
            }
            contentColumn.addView(row)
            idx += cols
        }

        contentColumn.addView(makeSectionLabel("Layout Form Factor"))
        val layoutScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val layoutRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        LayoutFormFactor.entries.forEach { factor ->
            layoutRow.addView(makeTabChip(factor.label, selected = advancedModes.formFactor == factor) {
                callbacks.onSetFormFactor(factor)
            })
        }
        layoutScroll.addView(layoutRow)
        contentColumn.addView(layoutScroll)

        val quickCtrlRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        quickCtrlRow.addView(
            makeTabChip("Customize Top Bar", selected = false) {
                callbacks.onOpenSettingsToolbar()
            }
        )
        quickCtrlRow.addView(
            makeTabChip(if (isIncognitoActive) "🕶 Incognito: ON" else "🕶 Incognito", selected = isIncognitoActive) {
                callbacks.onToggleIncognitoMode(!isIncognitoActive)
            }
        )
        quickCtrlRow.addView(
            makeTabChip("Privacy", selected = false) {
                callbacks.onOpenSettingsPrivacy()
            }
        )
        contentColumn.addView(quickCtrlRow)
    }

    private fun makeHubGridTile(tile: HubTile): LinearLayout {
        return LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setOnClickListener { tile.onClick() }

            val iconBox = TextView(context).apply {
                text = tile.icon
                gravity = Gravity.CENTER
                setTextColor(theme.keyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                background = roundedBox(
                    if (tile.active) theme.accentColor else theme.keyBackgroundColor,
                    cornerDp = 12f
                )
            }
            addView(iconBox, LayoutParams(dp(46), dp(42)))

            val title = TextView(context).apply {
                text = tile.label
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setTextColor(if (tile.active) theme.keyTextColor else theme.functionalKeyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                setPadding(0, dp(3), 0, 0)
            }
            addView(title, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    private fun makeBannerCard(textValue: String): TextView {
        return TextView(context).apply {
            text = textValue
            setTextColor(theme.functionalKeyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            background = roundedBox(theme.functionalKeyBackgroundColor, cornerDp = 10f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            val lp = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(2), dp(2), dp(2), dp(4))
            layoutParams = lp
        }
    }

    private fun makeTabChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(theme.keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            background = roundedBox(if (selected) theme.accentColor else theme.functionalKeyBackgroundColor, cornerDp = 14f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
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
            setTextColor(theme.keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = roundedBox(theme.keyBackgroundColor, cornerDp = 10f)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            setOnClickListener { onClick() }
        }
    }

    private fun makeSmallButton(label: String, onClick: () -> Unit): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            setTextColor(theme.keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            background = roundedBox(theme.functionalKeyBackgroundColor, cornerDp = 8f)
            minimumHeight = 0
            minHeight = 0
            minimumWidth = 0
            minWidth = 0
            setPadding(dp(10), dp(4), dp(10), dp(4))
            val lp = MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(4), 0, 0, 0)
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun makeSectionLabel(textValue: String): TextView {
        return TextView(context).apply {
            text = textValue
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(theme.functionalKeyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(4), dp(6), dp(4), dp(3))
        }
    }

    private fun makeInfoText(textValue: String): TextView {
        return TextView(context).apply {
            text = textValue
            setTextColor(theme.functionalKeyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
    }

    private fun roundedBox(colorInt: Int, cornerDp: Float = theme.cornerRadiusDp): GradientDrawable {
        return GradientDrawable().apply {
            setColor(colorInt)
            cornerRadius = cornerDp * density
            if (theme.showKeyBorders) {
                setStroke((1f * density).roundToInt(), theme.keyBorderColor)
            }
        }
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()
}
