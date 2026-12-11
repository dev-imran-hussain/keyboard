package com.mykeyboard.data.preferences

import android.content.Context
import android.os.UserManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.AdvancedModePreferences
import com.mykeyboard.core.model.AiPreferences
import com.mykeyboard.core.model.AppearancePreferences
import com.mykeyboard.core.model.BuiltInThemes
import com.mykeyboard.core.model.ClipboardPreferences
import com.mykeyboard.core.model.DateFormatPreset
import com.mykeyboard.core.model.EmojiSkinTone
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LanguagePreferences
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.StylishFontStyle
import com.mykeyboard.core.model.SuggestionLanguageMode
import com.mykeyboard.core.model.ToolbarPreferences
import com.mykeyboard.core.model.ToolbarTool
import com.mykeyboard.core.model.TypingPreferences
import com.mykeyboard.core.model.VoiceLanguageCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.mykeyboardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mykeyboard_settings"
)

data class BasicKeyboardSettings(
    val language: LanguagePreferences = LanguagePreferences(),
    val typing: TypingPreferences = TypingPreferences(),
    val appearance: AppearancePreferences = AppearancePreferences(),
    val clipboard: ClipboardPreferences = ClipboardPreferences(),
    val ai: AiPreferences = AiPreferences(),
    val advanced: AdvancedModePreferences = AdvancedModePreferences(),
    val toolbar: ToolbarPreferences = ToolbarPreferences(),
    val dateFormatPreset: DateFormatPreset = DateFormatPreset.MEDIUM_DATE,
    val timeFormatPreset: DateFormatPreset = DateFormatPreset.TIME_12,
    val incognitoMode: Boolean = false,
    val customizePromptShown: Boolean = false
) {
    val activeLanguage: LanguageId get() = language.activeLanguage
    val enabledLanguages: List<LanguageId> get() = language.enabledLanguages
    val hinglishAutoConvertOnSpace: Boolean get() = language.hinglishAutoConvertOnSpace
    val keySizeScale: Float get() = typing.keySizeScale
    val keyboardHeightScale: Float get() = typing.keyboardHeightScale
    val hapticEnabled: Boolean get() = typing.hapticEnabled
    val hapticIntensity: Float get() = typing.hapticIntensity
    val soundEnabled: Boolean get() = typing.soundEnabled
    val soundVolume: Float get() = typing.soundVolume
    val longPressDelayMs: Long get() = typing.longPressDelayMs
    val backspaceRepeatIntervalMs: Long get() = typing.backspaceRepeatIntervalMs
    val showKeyPreviewPopup: Boolean get() = typing.showKeyPreviewPopup
    val activeThemeId: String get() = appearance.activeThemeId
    val activeProfileId: Long get() = appearance.activeProfileId
    val rgbAnimationsEnabled: Boolean get() = appearance.rgbAnimationsEnabled
}

interface SettingsRepository {
    val settings: StateFlow<BasicKeyboardSettings>
    fun update(transform: (BasicKeyboardSettings) -> BasicKeyboardSettings)
}

class InMemorySettingsRepository(
    initial: BasicKeyboardSettings = BasicKeyboardSettings()
) : SettingsRepository {
    private val _settings = MutableStateFlow(initial)
    override val settings: StateFlow<BasicKeyboardSettings> = _settings.asStateFlow()

    override fun update(transform: (BasicKeyboardSettings) -> BasicKeyboardSettings) {
        _settings.update { sanitize(transform(it)) }
    }
}

/**
 * Direct-Boot-safe persistent settings repository backed by Jetpack DataStore.
 * Exposes a non-blocking cached StateFlow so the IME Fast Path never performs disk I/O.
 */
class DataStoreSettingsRepository(
    context: Context,
    private val dispatchers: DispatcherProvider
) : SettingsRepository {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _settings = MutableStateFlow(BasicKeyboardSettings())
    override val settings: StateFlow<BasicKeyboardSettings> = _settings.asStateFlow()

    @Volatile
    private var hydrationStarted = false

    init {
        ensureHydrated()
    }

    fun ensureHydrated() {
        if (hydrationStarted || !isUserUnlocked()) return
        synchronized(this) {
            if (hydrationStarted || !isUserUnlocked()) return
            hydrationStarted = true
        }
        scope.launch {
            appContext.mykeyboardDataStore.data
                .catch { ex ->
                    if (ex is IOException) emit(emptyPreferences()) else throw ex
                }
                .collect { prefs ->
                    _settings.value = prefs.toSettings()
                }
        }
    }

    override fun update(transform: (BasicKeyboardSettings) -> BasicKeyboardSettings) {
        val updated = _settings.updateAndGetValidated(transform)
        if (!isUserUnlocked()) return
        ensureHydrated()
        scope.launch {
            runCatching {
                appContext.mykeyboardDataStore.edit { prefs ->
                    prefs[KEY_LANGUAGE] = updated.language.activeLanguage.bcp47
                    prefs[KEY_ENABLED_LANGUAGES] = updated.language.enabledLanguages.joinToString(",") { it.bcp47 }
                    prefs[KEY_HINGLISH_SPACE_CONVERT] = updated.language.hinglishAutoConvertOnSpace
                    prefs[KEY_KEY_SIZE_SCALE] = updated.typing.keySizeScale
                    prefs[KEY_HEIGHT_SCALE] = updated.typing.keyboardHeightScale
                    prefs[KEY_NUMPAD_HEIGHT_SCALE] = updated.typing.numpadHeightScale
                    prefs[KEY_KEY_GAP_SCALE] = updated.typing.keyGapScale
                    prefs[KEY_KEY_POPUP_SCALE] = updated.typing.keyPopupSizeScale
                    prefs[KEY_BOTTOM_PADDING_DP] = updated.typing.keyboardBottomPaddingDp
                    prefs[KEY_FEATURE_HUB_HEIGHT_SCALE] = updated.typing.featureHubHeightScale
                    prefs[KEY_FEATURE_HUB_BOTTOM_PADDING_DP] = updated.typing.featureHubBottomPaddingDp
                    prefs[KEY_VOICE_BAR_COLOR] = updated.typing.voiceBarColor
                    prefs[KEY_VOICE_BAR_GRADIENT] = updated.typing.voiceBarGradient
                    prefs[KEY_VOICE_BAR_TEXT_SCALE] = updated.typing.voiceBarTextScale
                    prefs[KEY_HAPTIC_ENABLED] = updated.typing.hapticEnabled
                    prefs[KEY_HAPTIC_INTENSITY] = updated.typing.hapticIntensity
                    prefs[KEY_SOUND_ENABLED] = updated.typing.soundEnabled
                    prefs[KEY_SOUND_VOLUME] = updated.typing.soundVolume
                    prefs[KEY_LONG_PRESS_DELAY] = updated.typing.longPressDelayMs
                    prefs[KEY_REPEAT_INTERVAL] = updated.typing.backspaceRepeatIntervalMs
                    prefs[KEY_PREVIEW_POPUP] = updated.typing.showKeyPreviewPopup
                    prefs[KEY_SWIPE_TYPING_ENABLED] = updated.typing.swipeTypingEnabled
                    prefs[KEY_SWIPE_RIGHT_NUMBERS] = updated.typing.swipeRightForNumbers
                    prefs[KEY_TOP_BAR_TOOLS] = updated.toolbar.topBarTools.joinToString(",") { it.id }
                    prefs[KEY_TOOLBAR_OPACITY] = updated.toolbar.toolbarBackgroundOpacity
                    val topText = updated.toolbar.topBarTextColor
                    if (topText != null) prefs[KEY_TOP_BAR_TEXT_COLOR] = topText else prefs.remove(KEY_TOP_BAR_TEXT_COLOR)
                    prefs[KEY_SECOND_BAR_HEIGHT_SCALE] = updated.toolbar.secondBarHeightScale
                    prefs[KEY_SECOND_BAR_NUM_TEXT_SCALE] = updated.toolbar.secondBarNumberTextScale
                    prefs[KEY_SECOND_BAR_NUM_BTN_SCALE] = updated.toolbar.secondBarNumberButtonScale
                    prefs[KEY_CUSTOMIZE_PROMPT_SHOWN] = updated.customizePromptShown
                    prefs[KEY_SHOW_EMOJI_STRIP] = updated.toolbar.showEmojiStrip
                    prefs[KEY_SECOND_BAR_EMOJI_FREQUENT] = updated.toolbar.secondBarEmojiFrequent
                    prefs[KEY_STYLISH_FONT] = updated.toolbar.activeFontStyle.id
                    prefs[KEY_EMOJI_SKIN_TONE] = updated.toolbar.defaultEmojiSkinTone.id
                    prefs[KEY_EMOJI_SIZE_SCALE] = updated.toolbar.emojiSizeScale
                    prefs[KEY_TOOLBAR_SIZE_SCALE] = updated.toolbar.toolbarSizeScale
                    prefs[KEY_TOOLBAR_ITEM_SCALE] = updated.toolbar.toolbarItemScale
                    prefs[KEY_SUGGESTION_SIZE_SCALE] = updated.toolbar.suggestionSizeScale
                    prefs[KEY_TOOLBAR_GRADIENT_ENABLED] = updated.toolbar.toolbarGradientEnabled
                    val gradStart = updated.toolbar.toolbarGradientStartColor
                    if (gradStart != null) prefs[KEY_TOOLBAR_GRADIENT_START] = gradStart else prefs.remove(KEY_TOOLBAR_GRADIENT_START)
                    val gradEnd = updated.toolbar.toolbarGradientEndColor
                    if (gradEnd != null) prefs[KEY_TOOLBAR_GRADIENT_END] = gradEnd else prefs.remove(KEY_TOOLBAR_GRADIENT_END)
                    val sugColor = updated.toolbar.suggestionTextColor
                    if (sugColor != null) prefs[KEY_SUGGESTION_TEXT_COLOR] = sugColor else prefs.remove(KEY_SUGGESTION_TEXT_COLOR)
                    prefs[KEY_SHORTCUT_HIGHLIGHT_COLOR] = updated.toolbar.shortcutHighlightColor
                    prefs[KEY_ACTIVE_THEME_ID] = updated.appearance.activeThemeId
                    prefs[KEY_ACTIVE_PROFILE_ID] = updated.appearance.activeProfileId
                    prefs[KEY_RGB_ANIMATED] = updated.appearance.rgbAnimationsEnabled
                    val fontNameOverride = updated.appearance.overrideFontName
                    if (fontNameOverride != null) {
                        prefs[KEY_OVERRIDE_FONT_NAME] = fontNameOverride
                    } else {
                        prefs.remove(KEY_OVERRIDE_FONT_NAME)
                    }
                    val fontPathOverride = updated.appearance.overrideCustomFontPath
                    if (fontPathOverride != null) {
                        prefs[KEY_OVERRIDE_CUSTOM_FONT_PATH] = fontPathOverride
                    } else {
                        prefs.remove(KEY_OVERRIDE_CUSTOM_FONT_PATH)
                    }
                    prefs[KEY_CLIPBOARD_ENABLED] = updated.clipboard.enabled
                    prefs[KEY_CLIPBOARD_MAX_ENTRIES] = updated.clipboard.maxUnpinnedEntries
                    prefs[KEY_CLIPBOARD_MAX_BYTES] = updated.clipboard.maxEntryBytes
                    prefs[KEY_CLIPBOARD_RETENTION_DAYS] = updated.clipboard.retentionDays
                    prefs[KEY_DATE_PRESET] = updated.dateFormatPreset.name
                    prefs[KEY_TIME_PRESET] = updated.timeFormatPreset.name
                    prefs[KEY_SMART_SUGGESTIONS] = updated.ai.smartWordSuggestionsEnabled
                    prefs[KEY_NEXT_WORD_PRED] = updated.ai.nextWordPredictionEnabled
                    prefs[KEY_AUTO_SPELL] = updated.ai.autoSpellCorrectionEnabled
                    prefs[KEY_SENTENCE_CORRECTION] = updated.ai.sentenceCorrectionEnabled
                    prefs[KEY_GRAMMAR_CORRECTION] = updated.ai.grammarCorrectionEnabled
                    prefs[KEY_SUMMARIZATION] = updated.ai.summarizationEnabled
                    prefs[KEY_TRANSLATION] = updated.ai.translationEnabled
                    prefs[KEY_VOICE_TYPING] = updated.ai.voiceTypingEnabled
                    prefs[KEY_TRANSLATE_SRC] = updated.ai.translationSourceCode
                    prefs[KEY_TRANSLATE_TGT] = updated.ai.translationTargetCode
                    prefs[KEY_SUGGESTION_LANG_MODE] = updated.ai.suggestionLanguageMode.id
                    prefs[KEY_CUSTOM_SUGGESTION_LANGS] = updated.ai.customSuggestionLanguages.joinToString(",") { it.bcp47 }
                    prefs[KEY_VOICE_LANG_CODE] = updated.ai.voiceLanguageCode
                    prefs[KEY_ADDED_VOICE_LANGS] = updated.ai.addedVoiceLanguages.joinToString("\n")
                    prefs[KEY_FORM_FACTOR] = updated.advanced.formFactor.name
                    prefs[KEY_ONE_HAND_WIDTH] = updated.advanced.oneHandedWidthFraction
                    prefs[KEY_SPLIT_GAP] = updated.advanced.splitGapDp
                    prefs[KEY_CURSOR_GESTURE] = updated.advanced.cursorGestureEnabled
                    prefs[KEY_CURSOR_SENSITIVITY] = updated.advanced.cursorGestureSensitivity
                    prefs[KEY_GAMING_MODE] = updated.advanced.gamingModeEnabled
                    prefs[KEY_GAMING_NO_SOUND] = updated.advanced.gamingDisableSound
                    prefs[KEY_GAMING_NO_HAPTIC] = updated.advanced.gamingDisableHaptics
                    prefs[KEY_GAMING_NO_ANIM] = updated.advanced.gamingDisableAnimations
                    prefs[KEY_INCOGNITO] = updated.incognitoMode
                }
            }
        }
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }

    private fun Preferences.toSettings(): BasicKeyboardSettings {
        val enabledRaw = this[KEY_ENABLED_LANGUAGES]
        val enabledList = if (enabledRaw.isNullOrBlank()) {
            LanguageId.entries.toList()
        } else {
            enabledRaw.split(",")
                .mapNotNull { code -> LanguageId.entries.firstOrNull { it.bcp47 == code } }
                .distinct()
                .ifEmpty { listOf(LanguageId.ENGLISH) }
        }
        val langCode = this[KEY_LANGUAGE] ?: LanguageId.ENGLISH.bcp47
        val parsedLang = LanguageId.entries.firstOrNull { it.bcp47 == langCode } ?: enabledList.first()
        val activeLang = if (parsedLang in enabledList) parsedLang else enabledList.first()

        val languagePrefs = LanguagePreferences(
            activeLanguage = activeLang,
            enabledLanguages = enabledList,
            hinglishAutoConvertOnSpace = this[KEY_HINGLISH_SPACE_CONVERT] ?: false
        )
        val typing = TypingPreferences(
            keySizeScale = (this[KEY_KEY_SIZE_SCALE] ?: 1.10f).coerceIn(0.85f, 1.50f),
            keyboardHeightScale = (this[KEY_HEIGHT_SCALE] ?: 0.90f).coerceIn(0.50f, 1.45f),
            keyGapScale = (this[KEY_KEY_GAP_SCALE] ?: 1.00f).coerceIn(0.35f, 2.20f),
            keyPopupSizeScale = (this[KEY_KEY_POPUP_SCALE] ?: 1.00f).coerceIn(0.80f, 2.00f),
            keyboardBottomPaddingDp = (this[KEY_BOTTOM_PADDING_DP] ?: 5.0f).coerceIn(0f, 48f),
            featureHubHeightScale = (this[KEY_FEATURE_HUB_HEIGHT_SCALE] ?: 1.00f).coerceIn(0.50f, 1.45f),
            featureHubBottomPaddingDp = (this[KEY_FEATURE_HUB_BOTTOM_PADDING_DP] ?: 5.0f).coerceIn(0f, 48f),
            numpadHeightScale = (this[KEY_NUMPAD_HEIGHT_SCALE] ?: 1.0f).coerceIn(0.50f, 1.45f),
            voiceBarColor = this[KEY_VOICE_BAR_COLOR] ?: 0xFF1B4D45.toInt(),
            voiceBarGradient = this[KEY_VOICE_BAR_GRADIENT] ?: false,
            voiceBarTextScale = (this[KEY_VOICE_BAR_TEXT_SCALE] ?: 1.0f).coerceIn(0.8f, 1.6f),
            hapticEnabled = this[KEY_HAPTIC_ENABLED] ?: true,
            hapticIntensity = (this[KEY_HAPTIC_INTENSITY] ?: 0.6f).coerceIn(0.05f, 1.0f),
            soundEnabled = this[KEY_SOUND_ENABLED] ?: false,
            soundVolume = (this[KEY_SOUND_VOLUME] ?: 0.5f).coerceIn(0.0f, 1.0f),
            longPressDelayMs = (this[KEY_LONG_PRESS_DELAY] ?: 250L).coerceIn(150L, 700L),
            backspaceRepeatIntervalMs = (this[KEY_REPEAT_INTERVAL] ?: 55L).coerceIn(25L, 120L),
            showKeyPreviewPopup = this[KEY_PREVIEW_POPUP] ?: true,
            swipeTypingEnabled = this[KEY_SWIPE_TYPING_ENABLED] ?: true,
            swipeRightForNumbers = this[KEY_SWIPE_RIGHT_NUMBERS] ?: true
        )
        val parsedTools = this[KEY_TOP_BAR_TOOLS]?.split(",")
            ?.mapNotNull { id -> ToolbarTool.entries.firstOrNull { it.id == id } }
            ?.distinct()
            ?.ifEmpty { ToolbarTool.DEFAULT_BAR }
            ?: ToolbarTool.DEFAULT_BAR
        val fontStyle = this[KEY_STYLISH_FONT]?.let { id ->
            StylishFontStyle.entries.firstOrNull { it.id == id }
        } ?: StylishFontStyle.STANDARD
        val skinTone = this[KEY_EMOJI_SKIN_TONE]?.let { id ->
            EmojiSkinTone.entries.firstOrNull { it.id == id }
        } ?: EmojiSkinTone.DEFAULT
        val toolbarPrefs = ToolbarPreferences(
            topBarTools = parsedTools,
            showEmojiStrip = this[KEY_SHOW_EMOJI_STRIP] ?: true,
            secondBarEmojiFrequent = this[KEY_SECOND_BAR_EMOJI_FREQUENT] ?: false,
            activeFontStyle = fontStyle,
            defaultEmojiSkinTone = skinTone,
            emojiSizeScale = (this[KEY_EMOJI_SIZE_SCALE] ?: 1.00f).coerceIn(0.85f, 1.60f),
            toolbarSizeScale = (this[KEY_TOOLBAR_SIZE_SCALE] ?: 0.95f).coerceIn(0.85f, 1.45f),
            toolbarItemScale = (this[KEY_TOOLBAR_ITEM_SCALE] ?: 1.30f).coerceIn(0.80f, 1.45f),
            suggestionSizeScale = (this[KEY_SUGGESTION_SIZE_SCALE] ?: 1.20f).coerceIn(0.80f, 1.55f),
            toolbarGradientEnabled = this[KEY_TOOLBAR_GRADIENT_ENABLED] ?: true,
            toolbarGradientStartColor = this[KEY_TOOLBAR_GRADIENT_START],
            toolbarGradientEndColor = this[KEY_TOOLBAR_GRADIENT_END],
            toolbarBackgroundOpacity = (this[KEY_TOOLBAR_OPACITY] ?: 1.0f).coerceIn(0.25f, 1.0f),
            topBarTextColor = this[KEY_TOP_BAR_TEXT_COLOR],
            secondBarHeightScale = (this[KEY_SECOND_BAR_HEIGHT_SCALE] ?: 1.0f).coerceIn(0.70f, 1.50f),
            secondBarNumberTextScale = (this[KEY_SECOND_BAR_NUM_TEXT_SCALE] ?: 1.0f).coerceIn(0.70f, 1.40f),
            secondBarNumberButtonScale = (this[KEY_SECOND_BAR_NUM_BTN_SCALE] ?: 1.0f).coerceIn(0.70f, 1.40f),
            suggestionTextColor = this[KEY_SUGGESTION_TEXT_COLOR],
            shortcutHighlightColor = this[KEY_SHORTCUT_HIGHLIGHT_COLOR] ?: 0xFFFFB300.toInt()
        )
        val appearance = AppearancePreferences(
            activeThemeId = this[KEY_ACTIVE_THEME_ID] ?: BuiltInThemes.Dark.id,
            activeProfileId = this[KEY_ACTIVE_PROFILE_ID] ?: 1L,
            rgbAnimationsEnabled = this[KEY_RGB_ANIMATED] ?: true,
            overrideFontName = this[KEY_OVERRIDE_FONT_NAME],
            overrideCustomFontPath = this[KEY_OVERRIDE_CUSTOM_FONT_PATH]
        )
        val clipboard = ClipboardPreferences(
            enabled = this[KEY_CLIPBOARD_ENABLED] ?: true,
            maxUnpinnedEntries = (this[KEY_CLIPBOARD_MAX_ENTRIES] ?: 50).coerceIn(10, 200),
            maxEntryBytes = (this[KEY_CLIPBOARD_MAX_BYTES] ?: 65_536).coerceIn(8_192, 262_144),
            retentionDays = (this[KEY_CLIPBOARD_RETENTION_DAYS] ?: 30).coerceIn(0, 365)
        )
        val datePreset = this[KEY_DATE_PRESET]?.let { name ->
            runCatching { DateFormatPreset.valueOf(name) }.getOrNull()
        } ?: DateFormatPreset.MEDIUM_DATE
        val timePreset = this[KEY_TIME_PRESET]?.let { name ->
            runCatching { DateFormatPreset.valueOf(name) }.getOrNull()
        } ?: DateFormatPreset.TIME_12

        val ai = AiPreferences(
            smartWordSuggestionsEnabled = this[KEY_SMART_SUGGESTIONS] ?: true,
            nextWordPredictionEnabled = this[KEY_NEXT_WORD_PRED] ?: true,
            autoSpellCorrectionEnabled = this[KEY_AUTO_SPELL] ?: true,
            sentenceCorrectionEnabled = this[KEY_SENTENCE_CORRECTION] ?: true,
            grammarCorrectionEnabled = this[KEY_GRAMMAR_CORRECTION] ?: true,
            summarizationEnabled = this[KEY_SUMMARIZATION] ?: true,
            translationEnabled = this[KEY_TRANSLATION] ?: true,
            voiceTypingEnabled = this[KEY_VOICE_TYPING] ?: true,
            translationSourceCode = this[KEY_TRANSLATE_SRC] ?: "en",
            translationTargetCode = this[KEY_TRANSLATE_TGT] ?: "hi",
            suggestionLanguageMode = this[KEY_SUGGESTION_LANG_MODE]?.let { id ->
                SuggestionLanguageMode.entries.firstOrNull { it.id == id }
            } ?: SuggestionLanguageMode.AUTO_KEYBOARD,
            customSuggestionLanguages = this[KEY_CUSTOM_SUGGESTION_LANGS]
                ?.split(",")
                ?.mapNotNull { code -> LanguageId.entries.firstOrNull { it.bcp47 == code } }
                ?.distinct()
                ?.ifEmpty { listOf(LanguageId.ENGLISH, LanguageId.HINGLISH) }
                ?: listOf(LanguageId.ENGLISH, LanguageId.HINGLISH),
            voiceLanguageCode = this[KEY_VOICE_LANG_CODE]?.ifBlank { VoiceLanguageCatalog.CODE_AUTO }
                ?: VoiceLanguageCatalog.CODE_AUTO,
            addedVoiceLanguages = this[KEY_ADDED_VOICE_LANGS]
                ?.split("\n")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                ?: emptyList()
        )

        val advanced = AdvancedModePreferences(
            formFactor = this[KEY_FORM_FACTOR]?.let { name ->
                runCatching { LayoutFormFactor.valueOf(name) }.getOrNull()
            } ?: LayoutFormFactor.DOCKED,
            oneHandedWidthFraction = (this[KEY_ONE_HAND_WIDTH] ?: 0.80f).coerceIn(0.72f, 0.90f),
            splitGapDp = (this[KEY_SPLIT_GAP] ?: 64f).coerceIn(36f, 140f),
            cursorGestureEnabled = this[KEY_CURSOR_GESTURE] ?: true,
            cursorGestureSensitivity = (this[KEY_CURSOR_SENSITIVITY] ?: 1.0f).coerceIn(0.5f, 2.0f),
            gamingModeEnabled = this[KEY_GAMING_MODE] ?: false,
            gamingDisableSound = this[KEY_GAMING_NO_SOUND] ?: true,
            gamingDisableHaptics = this[KEY_GAMING_NO_HAPTIC] ?: false,
            gamingDisableAnimations = this[KEY_GAMING_NO_ANIM] ?: true
        )

        return BasicKeyboardSettings(
            language = languagePrefs,
            typing = typing,
            appearance = appearance,
            clipboard = clipboard,
            ai = ai,
            advanced = advanced,
            toolbar = toolbarPrefs,
            dateFormatPreset = datePreset,
            timeFormatPreset = timePreset,
            incognitoMode = this[KEY_INCOGNITO] ?: false,
            customizePromptShown = this[KEY_CUSTOMIZE_PROMPT_SHOWN] ?: false
        )
    }

    private inline fun MutableStateFlow<BasicKeyboardSettings>.updateAndGetValidated(
        transform: (BasicKeyboardSettings) -> BasicKeyboardSettings
    ): BasicKeyboardSettings {
        while (true) {
            val prev = value
            val clamped = sanitize(transform(prev))
            if (compareAndSet(prev, clamped)) return clamped
        }
    }

    private companion object {
        val KEY_LANGUAGE = stringPreferencesKey("active_language")
        val KEY_ENABLED_LANGUAGES = stringPreferencesKey("enabled_languages")
        val KEY_HINGLISH_SPACE_CONVERT = booleanPreferencesKey("hinglish_space_convert")
        val KEY_KEY_SIZE_SCALE = floatPreferencesKey("key_size_scale")
        val KEY_HEIGHT_SCALE = floatPreferencesKey("keyboard_height_scale")
        val KEY_KEY_GAP_SCALE = floatPreferencesKey("key_gap_scale")
        val KEY_KEY_POPUP_SCALE = floatPreferencesKey("key_popup_size_scale")
        val KEY_BOTTOM_PADDING_DP = floatPreferencesKey("keyboard_bottom_padding_dp")
        val KEY_FEATURE_HUB_HEIGHT_SCALE = floatPreferencesKey("feature_hub_height_scale")
        val KEY_FEATURE_HUB_BOTTOM_PADDING_DP = floatPreferencesKey("feature_hub_bottom_padding_dp")
        val KEY_NUMPAD_HEIGHT_SCALE = floatPreferencesKey("numpad_height_scale")
        val KEY_SECOND_BAR_EMOJI_FREQUENT = booleanPreferencesKey("toolbar_second_bar_emoji_frequent")
        val KEY_VOICE_BAR_COLOR = intPreferencesKey("voice_bar_color")
        val KEY_VOICE_BAR_GRADIENT = booleanPreferencesKey("voice_bar_gradient")
        val KEY_VOICE_BAR_TEXT_SCALE = floatPreferencesKey("voice_bar_text_scale")
        val KEY_HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val KEY_HAPTIC_INTENSITY = floatPreferencesKey("haptic_intensity")
        val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val KEY_SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val KEY_LONG_PRESS_DELAY = longPreferencesKey("long_press_delay_ms")
        val KEY_REPEAT_INTERVAL = longPreferencesKey("backspace_repeat_interval_ms")
        val KEY_PREVIEW_POPUP = booleanPreferencesKey("show_key_preview_popup")
        val KEY_SWIPE_TYPING_ENABLED = booleanPreferencesKey("swipe_typing_enabled")
        val KEY_SWIPE_RIGHT_NUMBERS = booleanPreferencesKey("swipe_right_for_numbers")
        val KEY_TOP_BAR_TOOLS = stringPreferencesKey("toolbar_top_bar_tools")
        val KEY_SHOW_EMOJI_STRIP = booleanPreferencesKey("toolbar_show_emoji_strip")
        val KEY_STYLISH_FONT = stringPreferencesKey("toolbar_stylish_font")
        val KEY_EMOJI_SKIN_TONE = stringPreferencesKey("toolbar_emoji_skin_tone")
        val KEY_EMOJI_SIZE_SCALE = floatPreferencesKey("toolbar_emoji_size_scale")
        val KEY_TOOLBAR_SIZE_SCALE = floatPreferencesKey("toolbar_size_scale")
        val KEY_TOOLBAR_ITEM_SCALE = floatPreferencesKey("toolbar_item_scale")
        val KEY_SUGGESTION_SIZE_SCALE = floatPreferencesKey("toolbar_suggestion_size_scale")
        val KEY_TOOLBAR_GRADIENT_ENABLED = booleanPreferencesKey("toolbar_gradient_enabled")
        val KEY_TOOLBAR_GRADIENT_START = intPreferencesKey("toolbar_gradient_start_color")
        val KEY_TOOLBAR_GRADIENT_END = intPreferencesKey("toolbar_gradient_end_color")
        val KEY_TOOLBAR_OPACITY = floatPreferencesKey("toolbar_background_opacity")
        val KEY_TOP_BAR_TEXT_COLOR = intPreferencesKey("toolbar_top_bar_text_color")
        val KEY_SECOND_BAR_HEIGHT_SCALE = floatPreferencesKey("toolbar_second_bar_height_scale")
        val KEY_SECOND_BAR_NUM_TEXT_SCALE = floatPreferencesKey("toolbar_second_bar_num_text_scale")
        val KEY_SECOND_BAR_NUM_BTN_SCALE = floatPreferencesKey("toolbar_second_bar_num_btn_scale")
        val KEY_CUSTOMIZE_PROMPT_SHOWN = booleanPreferencesKey("customize_prompt_shown")
        val KEY_SUGGESTION_TEXT_COLOR = intPreferencesKey("toolbar_suggestion_text_color")
        val KEY_SHORTCUT_HIGHLIGHT_COLOR = intPreferencesKey("toolbar_shortcut_highlight_color")
        val KEY_ACTIVE_THEME_ID = stringPreferencesKey("active_theme_id")
        val KEY_ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val KEY_RGB_ANIMATED = booleanPreferencesKey("rgb_animations_enabled")
        val KEY_OVERRIDE_FONT_NAME = stringPreferencesKey("override_font_name")
        val KEY_OVERRIDE_CUSTOM_FONT_PATH = stringPreferencesKey("override_custom_font_path")
        val KEY_CLIPBOARD_ENABLED = booleanPreferencesKey("clipboard_enabled")
        val KEY_CLIPBOARD_MAX_ENTRIES = intPreferencesKey("clipboard_max_entries")
        val KEY_CLIPBOARD_MAX_BYTES = intPreferencesKey("clipboard_max_bytes")
        val KEY_CLIPBOARD_RETENTION_DAYS = intPreferencesKey("clipboard_retention_days")
        val KEY_DATE_PRESET = stringPreferencesKey("date_format_preset")
        val KEY_TIME_PRESET = stringPreferencesKey("time_format_preset")
        val KEY_SMART_SUGGESTIONS = booleanPreferencesKey("ai_smart_suggestions")
        val KEY_NEXT_WORD_PRED = booleanPreferencesKey("ai_next_word_pred")
        val KEY_AUTO_SPELL = booleanPreferencesKey("ai_auto_spell")
        val KEY_SENTENCE_CORRECTION = booleanPreferencesKey("ai_sentence_correction")
        val KEY_GRAMMAR_CORRECTION = booleanPreferencesKey("ai_grammar_correction")
        val KEY_SUMMARIZATION = booleanPreferencesKey("ai_summarization")
        val KEY_TRANSLATION = booleanPreferencesKey("ai_translation")
        val KEY_VOICE_TYPING = booleanPreferencesKey("ai_voice_typing")
        val KEY_TRANSLATE_SRC = stringPreferencesKey("ai_translate_src")
        val KEY_TRANSLATE_TGT = stringPreferencesKey("ai_translate_tgt")
        val KEY_SUGGESTION_LANG_MODE = stringPreferencesKey("ai_suggestion_lang_mode")
        val KEY_CUSTOM_SUGGESTION_LANGS = stringPreferencesKey("ai_custom_suggestion_langs")
        val KEY_VOICE_LANG_CODE = stringPreferencesKey("ai_voice_language_code")
        val KEY_ADDED_VOICE_LANGS = stringPreferencesKey("ai_added_voice_languages")
        val KEY_FORM_FACTOR = stringPreferencesKey("adv_form_factor")
        val KEY_ONE_HAND_WIDTH = floatPreferencesKey("adv_one_hand_width")
        val KEY_SPLIT_GAP = floatPreferencesKey("adv_split_gap_dp")
        val KEY_CURSOR_GESTURE = booleanPreferencesKey("adv_cursor_gesture")
        val KEY_CURSOR_SENSITIVITY = floatPreferencesKey("adv_cursor_sensitivity")
        val KEY_GAMING_MODE = booleanPreferencesKey("adv_gaming_mode")
        val KEY_GAMING_NO_SOUND = booleanPreferencesKey("adv_gaming_no_sound")
        val KEY_GAMING_NO_HAPTIC = booleanPreferencesKey("adv_gaming_no_haptic")
        val KEY_GAMING_NO_ANIM = booleanPreferencesKey("adv_gaming_no_anim")
        val KEY_INCOGNITO = booleanPreferencesKey("incognito_mode")
    }
}

private fun sanitize(raw: BasicKeyboardSettings): BasicKeyboardSettings {
    val enabled = raw.language.enabledLanguages.distinct().ifEmpty { listOf(LanguageId.ENGLISH) }
    val active = if (raw.language.activeLanguage in enabled) raw.language.activeLanguage else enabled.first()
    return raw.copy(
        language = raw.language.copy(
            activeLanguage = active,
            enabledLanguages = enabled
        ),
        typing = raw.typing.copy(
            keySizeScale = raw.typing.keySizeScale.coerceIn(0.85f, 1.50f),
            keyboardHeightScale = raw.typing.keyboardHeightScale.coerceIn(0.50f, 1.45f),
            keyGapScale = raw.typing.keyGapScale.coerceIn(0.35f, 2.20f),
            keyPopupSizeScale = raw.typing.keyPopupSizeScale.coerceIn(0.80f, 2.00f),
            keyboardBottomPaddingDp = raw.typing.keyboardBottomPaddingDp.coerceIn(0f, 48f),
            featureHubHeightScale = raw.typing.featureHubHeightScale.coerceIn(0.50f, 1.45f),
            featureHubBottomPaddingDp = raw.typing.featureHubBottomPaddingDp.coerceIn(0f, 48f),
            numpadHeightScale = raw.typing.numpadHeightScale.coerceIn(0.50f, 1.45f),
            voiceBarTextScale = raw.typing.voiceBarTextScale.coerceIn(0.8f, 1.6f),
            hapticIntensity = raw.typing.hapticIntensity.coerceIn(0.05f, 1.0f),
            soundVolume = raw.typing.soundVolume.coerceIn(0.0f, 1.0f),
            longPressDelayMs = raw.typing.longPressDelayMs.coerceIn(150L, 700L),
            backspaceRepeatIntervalMs = raw.typing.backspaceRepeatIntervalMs.coerceIn(25L, 120L),
            // The swipe-right 0-9 pad is always available; the settings toggle was removed.
            swipeRightForNumbers = true
        ),
        toolbar = raw.toolbar.copy(
            topBarTools = raw.toolbar.topBarTools.distinct().ifEmpty { ToolbarTool.DEFAULT_BAR },
            emojiSizeScale = raw.toolbar.emojiSizeScale.coerceIn(0.85f, 1.60f),
            toolbarSizeScale = raw.toolbar.toolbarSizeScale.coerceIn(0.85f, 1.45f),
            toolbarItemScale = raw.toolbar.toolbarItemScale.coerceIn(0.80f, 1.45f),
            suggestionSizeScale = raw.toolbar.suggestionSizeScale.coerceIn(0.80f, 1.55f),
            toolbarBackgroundOpacity = raw.toolbar.toolbarBackgroundOpacity.coerceIn(0.25f, 1.0f),
            secondBarHeightScale = raw.toolbar.secondBarHeightScale.coerceIn(0.70f, 1.50f),
            secondBarNumberTextScale = raw.toolbar.secondBarNumberTextScale.coerceIn(0.70f, 1.40f),
            secondBarNumberButtonScale = raw.toolbar.secondBarNumberButtonScale.coerceIn(0.70f, 1.40f)
        ),
        ai = raw.ai.copy(
            customSuggestionLanguages = raw.ai.customSuggestionLanguages.distinct().ifEmpty {
                listOf(LanguageId.ENGLISH)
            },
            voiceLanguageCode = raw.ai.voiceLanguageCode.ifBlank { VoiceLanguageCatalog.CODE_AUTO },
            addedVoiceLanguages = raw.ai.addedVoiceLanguages.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        ),
        appearance = raw.appearance.copy(
            activeThemeId = raw.appearance.activeThemeId.ifBlank { BuiltInThemes.Dark.id }
        ),
        clipboard = raw.clipboard.copy(
            maxUnpinnedEntries = raw.clipboard.maxUnpinnedEntries.coerceIn(10, 200),
            maxEntryBytes = raw.clipboard.maxEntryBytes.coerceIn(8_192, 262_144),
            retentionDays = raw.clipboard.retentionDays.coerceIn(0, 365)
        ),
        advanced = raw.advanced.copy(
            oneHandedWidthFraction = raw.advanced.oneHandedWidthFraction.coerceIn(0.72f, 0.90f),
            splitGapDp = raw.advanced.splitGapDp.coerceIn(36f, 140f),
            cursorGestureSensitivity = raw.advanced.cursorGestureSensitivity.coerceIn(0.5f, 2.0f)
        )
    )
}
