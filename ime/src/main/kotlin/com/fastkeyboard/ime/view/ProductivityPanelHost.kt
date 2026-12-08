package com.fastkeyboard.ime.view

import android.content.Context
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
import com.fastkeyboard.core.model.LayoutFormFactor
import com.fastkeyboard.core.model.LocalGifItem
import com.fastkeyboard.core.model.PanelMode
import com.fastkeyboard.core.model.QuickContactItem
import com.fastkeyboard.core.model.SnippetItem
import com.fastkeyboard.data.productivity.EmojiCatalog
import com.fastkeyboard.data.productivity.EmojiCategory
import com.fastkeyboard.data.productivity.KaomojiAndSymbolsCatalog
import com.fastkeyboard.data.productivity.SymbolGroup
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Native ViewGroup panel host rendered inside InputMethodService for productivity tools:
 * - Emoji (categories, Recent/Frequent, inline search)
 * - Kaomoji & Symbols (Math, Currency, Arrows)
 * - Clipboard History (paged, search, pin/unpin, delete, clear unpinned)
 * - Snippets, Quick Email/Phone, Date & Time insertion
 * - Local Offline GIFs (via commitContent)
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
        fun onPasteClipboard(item: ClipboardItem)
        fun onTogglePinClipboard(item: ClipboardItem)
        fun onDeleteClipboard(id: Long)
        fun onClearUnpinnedClipboard()
        fun onLoadMoreClipboard()
        fun onSendGif(item: LocalGifItem)
        fun onOpenSettingsProductivity()
        fun onRunAiGrammar()
        fun onRunAiSentenceCorrection()
        fun onRunAiSummarize()
        fun onRunAiTranslate()
        fun onSwapTranslationLanguages()
        fun onAcceptAiSuggestion(replacement: String, replaceSelectionOnly: Boolean, replaceCharCount: Int)
        fun onDiscardAiSuggestion()
        fun onOpenModelManager()
        fun onSetFormFactor(formFactor: LayoutFormFactor)
        fun onToggleGamingMode(enabled: Boolean)
        fun onToggleCursorGesture(enabled: Boolean)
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

    private var selectedEmojiCategory: EmojiCategory? = null // null = Recent/Frequent
    private var selectedSymbolGroup: SymbolGroup = SymbolGroup.KAOMOJI

    private val headerBar: LinearLayout
    private val searchBanner: LinearLayout
    private val searchBannerText: TextView
    private val contentScroll: ScrollView
    private val contentColumn: LinearLayout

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

    init {
        orientation = VERTICAL
        setPadding(dp(6), dp(4), dp(6), dp(6))

        headerBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headerScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(headerBar)
        }
        addView(headerScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        searchBanner = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        searchBannerText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val clearSearchBtn = makeSmallButton("Clear") {
            callbacks.onClearInlineSearch()
        }
        val doneSearchBtn = makeSmallButton("Done") {
            callbacks.onToggleInlineSearch(false)
        }
        searchBanner.addView(searchBannerText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        searchBanner.addView(clearSearchBtn)
        searchBanner.addView(doneSearchBtn)
        addView(searchBanner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        contentColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        contentScroll = ScrollView(context).apply {
            addView(contentColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(contentScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(200)))

        applyTheme(theme)
    }

    fun applyTheme(newTheme: KeyboardThemeTokens) {
        theme = newTheme
        setBackgroundColor(newTheme.backgroundColor)
        searchBannerText.setTextColor(newTheme.keyTextColor)
        renderCurrentPanel()
    }

    fun showPanel(mode: PanelMode, inlineSearch: Boolean, query: String) {
        activePanel = mode
        inlineSearchActive = inlineSearch
        searchQuery = query
        visibility = if (mode == PanelMode.NONE) View.GONE else View.VISIBLE
        if (mode == PanelMode.NONE) return

        // Compact height when inline search is open so KeyboardView stays visible underneath
        val scrollLp = contentScroll.layoutParams as LayoutParams
        scrollLp.height = if (inlineSearch) dp(104) else dp(204)
        contentScroll.layoutParams = scrollLp

        searchBanner.visibility = if (inlineSearch) View.VISIBLE else View.GONE
        searchBannerText.text = if (query.isEmpty()) {
            "Type below to filter..."
        } else {
            "Filter: $query"
        }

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

    fun updateAdvancedModes(prefs: AdvancedModePreferences) {
        advancedModes = prefs
        if (activePanel == PanelMode.MODES) renderCurrentPanel()
    }

    private fun renderCurrentPanel() {
        if (activePanel == PanelMode.NONE) return
        rebuildHeaderTabs()
        contentColumn.removeAllViews()

        when (activePanel) {
            PanelMode.EMOJI -> renderEmojiPanel()
            PanelMode.KAOMOJI_SYMBOLS -> renderKaomojiPanel()
            PanelMode.CLIPBOARD -> renderClipboardPanel()
            PanelMode.SNIPPETS -> renderSnippetsPanel()
            PanelMode.GIF -> renderGifPanel()
            PanelMode.AI_ASSISTANT -> renderAiAssistantPanel()
            PanelMode.MODES -> renderModesPanel()
            PanelMode.NONE -> Unit
        }
    }

    private fun rebuildHeaderTabs() {
        headerBar.removeAllViews()
        headerBar.addView(makeTabChip("ABC", selected = false) { callbacks.onSwitchPanel(PanelMode.NONE) })
        headerBar.addView(makeTabChip("Emoji", selected = activePanel == PanelMode.EMOJI) {
            callbacks.onSwitchPanel(PanelMode.EMOJI)
        })
        headerBar.addView(makeTabChip("Kaomoji", selected = activePanel == PanelMode.KAOMOJI_SYMBOLS) {
            callbacks.onSwitchPanel(PanelMode.KAOMOJI_SYMBOLS)
        })
        headerBar.addView(makeTabChip("GIF", selected = activePanel == PanelMode.GIF) {
            callbacks.onSwitchPanel(PanelMode.GIF)
        })
        headerBar.addView(makeTabChip("Clipboard", selected = activePanel == PanelMode.CLIPBOARD) {
            callbacks.onSwitchPanel(PanelMode.CLIPBOARD)
        })
        headerBar.addView(makeTabChip("Snippets", selected = activePanel == PanelMode.SNIPPETS) {
            callbacks.onSwitchPanel(PanelMode.SNIPPETS)
        })
        headerBar.addView(makeTabChip("AI", selected = activePanel == PanelMode.AI_ASSISTANT) {
            callbacks.onSwitchPanel(PanelMode.AI_ASSISTANT)
        })
        headerBar.addView(makeTabChip("Modes", selected = activePanel == PanelMode.MODES) {
            callbacks.onSwitchPanel(PanelMode.MODES)
        })
    }

    private fun renderEmojiPanel() {
        val catRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        catRow.addView(
            makeTabChip(
                if (inlineSearchActive) "Close 🔍" else "Search 🔍",
                selected = inlineSearchActive
            ) {
                callbacks.onToggleInlineSearch(!inlineSearchActive)
            }
        )
        catRow.addView(makeTabChip("Recent", selected = selectedEmojiCategory == null && !inlineSearchActive) {
            selectedEmojiCategory = null
            renderCurrentPanel()
        })
        EmojiCategory.entries.forEach { cat ->
            catRow.addView(makeTabChip(cat.label, selected = selectedEmojiCategory == cat && !inlineSearchActive) {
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
            val matches = EmojiCatalog.search(searchQuery, limit = 42).map { it.glyph }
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
                contentColumn.addView(makeSectionLabel("Recently Used"))
                addEmojiGrid(recentEmojis.take(16))
            }
            if (frequentEmojis.isNotEmpty()) {
                contentColumn.addView(makeSectionLabel("Frequently Used"))
                addEmojiGrid(frequentEmojis.take(16))
            }
            if (recentEmojis.isEmpty() && frequentEmojis.isEmpty()) {
                contentColumn.addView(makeSectionLabel("Popular"))
                addEmojiGrid(EmojiCatalog.all.take(24).map { it.glyph })
            }
        } else {
            addEmojiGrid(EmojiCatalog.byCategory(cat).map { it.glyph })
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
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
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
                        setMargins(dp(2), dp(2), dp(2), dp(2))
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
        val actionBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actionBar.addView(makeTabChip(if (inlineSearchActive) "Close 🔍" else "Search 🔍", inlineSearchActive) {
            callbacks.onToggleInlineSearch(!inlineSearchActive)
        })
        actionBar.addView(makeTabChip("Clear Unpinned", false) {
            callbacks.onClearUnpinnedClipboard()
        })
        actionBar.addView(makeTabChip("Settings", false) {
            callbacks.onOpenSettingsProductivity()
        })
        contentColumn.addView(actionBar)

        if (isClipboardPaused) {
            contentColumn.addView(makeInfoText("Clipboard capture is paused in Incognito or Password mode."))
        } else {
            contentColumn.addView(
                makeInfoText("OS privacy note: only clips copied while FastKeyboard is active are captured.")
            )
        }

        if (clipboardItems.isEmpty()) {
            contentColumn.addView(makeInfoText("No saved clipboard entries yet."))
            return
        }

        clipboardItems.forEach { item ->
            val card = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBox(theme.keyBackgroundColor)
                setPadding(dp(8), dp(6), dp(6), dp(6))
            }
            val textView = TextView(context).apply {
                text = if (item.isPinned) "📌 ${item.content}" else item.content
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(theme.keyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setOnClickListener { callbacks.onPasteClipboard(item) }
            }
            val pinBtn = makeSmallButton(if (item.isPinned) "Unpin" else "Pin") {
                callbacks.onTogglePinClipboard(item)
            }
            val delBtn = makeSmallButton("Del") {
                callbacks.onDeleteClipboard(item.id)
            }
            card.addView(textView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            card.addView(pinBtn)
            card.addView(delBtn)
            contentColumn.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            })
        }

        if (hasMoreClipboard) {
            contentColumn.addView(makeTabChip("Load More", false) { callbacks.onLoadMoreClipboard() })
        }
    }

    private fun renderSnippetsPanel() {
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
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                })
            }
        }

        contentColumn.addView(makeSectionLabel("Snippets"))
        if (snippets.isEmpty()) {
            contentColumn.addView(makeInfoText("No snippets saved yet. Add snippets, shortcuts, or email/phone in Settings."))
            contentColumn.addView(makeTabChip("Manage Snippets & Shortcuts", false) {
                callbacks.onOpenSettingsProductivity()
            })
        } else {
            snippets.forEach { snippet ->
                val tile = makeKeyTile("${snippet.title} — ${snippet.content}") {
                    callbacks.onInsertText(snippet.content)
                }
                contentColumn.addView(tile, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                })
            }
        }
    }

    private fun renderGifPanel() {
        contentColumn.addView(
            makeInfoText("Offline GIF library: only user-imported local GIFs are stored (zero online GIF APIs).")
        )
        if (!supportsGifContent) {
            contentColumn.addView(
                makeInfoText("Target field does not advertise image/gif support; tapping a GIF may be ignored by this app.")
            )
        }
        contentColumn.addView(makeTabChip("Import / Manage Local GIFs", false) {
            callbacks.onOpenSettingsProductivity()
        })

        if (localGifs.isEmpty()) {
            contentColumn.addView(makeInfoText("No local GIFs imported yet."))
            return
        }

        localGifs.forEach { gif ->
            val kb = (gif.sizeBytes / 1024L).coerceAtLeast(1L)
            val tile = makeKeyTile("🎞 ${gif.displayName} (${kb} KB)") {
                callbacks.onSendGif(gif)
            }
            contentColumn.addView(tile, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            })
        }
    }

    private fun renderAiAssistantPanel() {
        val state = aiPanelState
        val sourceHeader = if (state.isFromSelection) "Selected text:" else "Recent text before cursor:"
        contentColumn.addView(makeSectionLabel(sourceHeader))
        val preview = if (state.sourceText.isBlank()) {
            "(Type or select text in the app to analyze offline)"
        } else {
            state.sourceText
        }
        contentColumn.addView(makeInfoText(preview))

        val actionRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        actionRow.addView(makeKeyTile("Grammar") { callbacks.onRunAiGrammar() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        actionRow.addView(makeKeyTile("Improve") { callbacks.onRunAiSentenceCorrection() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        actionRow.addView(makeKeyTile("Summarize") { callbacks.onRunAiSummarize() },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        actionRow.addView(makeKeyTile("${state.sourceLangCode.uppercase()}→${state.targetLangCode.uppercase()}") {
            callbacks.onRunAiTranslate()
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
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
            contentColumn.addView(makeInfoText("Running offline AI analysis..."))
            return
        }

        val unavailable = state.unavailableMessage
        if (unavailable != null) {
            contentColumn.addView(makeInfoText(unavailable))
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
                setMargins(dp(2), dp(3), dp(2), dp(3))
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

    private fun renderModesPanel() {
        contentColumn.addView(makeSectionLabel("Keyboard Layout Mode"))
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

        contentColumn.addView(makeSectionLabel("Gaming & Precision Controls"))
        val toggleRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        toggleRow.addView(
            makeTabChip(
                if (advancedModes.gamingModeEnabled) "🎮 Gaming Mode: ON" else "🎮 Gaming Mode: OFF",
                selected = advancedModes.gamingModeEnabled
            ) {
                callbacks.onToggleGamingMode(!advancedModes.gamingModeEnabled)
            }
        )
        toggleRow.addView(
            makeTabChip(
                if (advancedModes.cursorGestureEnabled) "◀ Cursor Drag ▶: ON" else "Cursor Drag: OFF",
                selected = advancedModes.cursorGestureEnabled
            ) {
                callbacks.onToggleCursorGesture(!advancedModes.cursorGestureEnabled)
            }
        )
        contentColumn.addView(toggleRow)

        contentColumn.addView(
            makeInfoText(
                "Gaming Mode suppresses key popups, RGB animations, and background AI suggestions. " +
                    "Drag horizontally on the Spacebar for precision cursor control."
            )
        )

        contentColumn.addView(
            makeTabChip("Configure Width, Split Gap & Profiles", selected = false) {
                callbacks.onOpenSettingsProductivity()
            }
        )
    }

    private fun makeTabChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(theme.keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            background = roundedBox(if (selected) theme.accentColor else theme.functionalKeyBackgroundColor)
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
            background = roundedBox(theme.keyBackgroundColor)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { onClick() }
        }
    }

    private fun makeSmallButton(label: String, onClick: () -> Unit): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            setTextColor(theme.keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            background = roundedBox(theme.functionalKeyBackgroundColor)
            minimumHeight = 0
            minHeight = 0
            minimumWidth = 0
            minWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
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
            setPadding(dp(4), dp(6), dp(4), dp(2))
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

    private fun roundedBox(colorInt: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(colorInt)
            cornerRadius = theme.cornerRadiusDp * density
            if (theme.showKeyBorders) {
                setStroke((1f * density).roundToInt(), theme.keyBorderColor)
            }
        }
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()
}
