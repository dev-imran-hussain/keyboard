package com.mykeyboard.core.model

/**
 * Supported language identifiers. Additional regional packs are registered
 * only once their layout, composer, and test suite are implemented.
 */
enum class LanguageId(val bcp47: String, val displayLabel: String) {
    ENGLISH("en", "EN"),
    HINDI("hi", "HI"),
    HINGLISH("hi-Latn", "HI-EN")
}

enum class ShiftState {
    LOWERCASE,
    SHIFTED_ONCE,
    CAPS_LOCK
}

enum class KeyboardMode {
    ALPHA,
    SYMBOLS_PAGE_1,
    SYMBOLS_PAGE_2,
    NUMBER_PAD
}

enum class PanelMode {
    NONE,
    EMOJI,
    KAOMOJI_SYMBOLS,
    CLIPBOARD,
    SNIPPETS,
    GIF,
    AI_ASSISTANT,
    MODES,
    HANDWRITING
}

enum class StylishFontStyle(val id: String, val displayLabel: String) {
    STANDARD("standard", "Default"),
    BOLD("bold", "𝐁𝐨𝐥𝐝"),
    ITALIC("italic", "𝐼𝑡𝑎𝑙𝑖𝑐"),
    BOLD_ITALIC("bold_italic", "𝑩𝒐𝒍𝒅 𝑰𝒕"),
    GOTHIC("gothic", "𝔊𝔬𝔱𝔥𝔦𝔠"),
    BOLD_GOTHIC("bold_gothic", "𝕭𝖔𝖑𝖉𝔊"),
    SCRIPT("script", "𝒮𝒸𝓇𝒾𝓅𝓉"),
    TYPEWRITER("typewriter", "𝚃𝚢𝚙𝚎"),
    DOUBLE_STRUCK("double_struck", "𝕆𝕦𝕥𝕝𝕚𝕟𝕖"),
    SMALL_CAPS("small_caps", "ᴄᴀᴘɪᴛᴀʟ"),
    CIRCLED("circled", "Ⓒⓘⓡⓒⓛⓔ"),
    FULLWIDTH("fullwidth", "Ｗｉｄｅ")
}

enum class ToolbarTool(
    val id: String,
    val iconLabel: String,
    val shortTitle: String
) {
    FONTS("fonts", "Aa", "Fonts"),
    EMOJI("emoji", "😊", "Emoji"),
    GIF("gif", "GIF", "GIFs"),
    CLIPBOARD("clipboard", "📋", "Clipboard"),
    HANDWRITING("draw", "🖊️", "Draw"),
    SNIPPETS("snippets", "⚡", "Snippets"),
    TRANSLATE("translate", "文A", "Translate"),
    AI("ai", "✨", "AI Tools"),
    NUMPAD("numpad", "123", "NumPad"),
    MODES("modes", "🎛", "Modes"),
    THEMES("themes", "🎨", "Themes"),
    VOICE("voice", "🎙", "Voice"),
    INCOGNITO("incognito", "🕶", "Incognito"),
    SETTINGS("settings", "⚙", "Settings");

    companion object {
        val DEFAULT_BAR: List<ToolbarTool> = listOf(
            FONTS,
            EMOJI,
            GIF,
            CLIPBOARD,
            HANDWRITING,
            TRANSLATE,
            SETTINGS
        )
    }
}

enum class LayoutFormFactor(val label: String) {
    DOCKED("Docked"),
    ONE_HANDED_LEFT("One-Hand L"),
    ONE_HANDED_RIGHT("One-Hand R"),
    FLOATING("Floating"),
    SPLIT("Split")
}

enum class EditorActionType {
    ENTER,
    DONE,
    GO,
    NEXT,
    PREVIOUS,
    SEARCH,
    SEND
}

data class EditorSnapshot(
    val packageName: String = "",
    val inputType: Int = 0,
    val imeOptions: Int = 0,
    val actionType: EditorActionType = EditorActionType.ENTER,
    val isMultiLine: Boolean = false,
    val supportsGifContent: Boolean = false
)

enum class KeyType {
    CHARACTER,
    SHIFT,
    BACKSPACE,
    SPACE,
    ENTER,
    MODE_SWITCH,
    LANGUAGE_SWITCH
}

object KeyCode {
    const val SHIFT = -1
    const val BACKSPACE = -2
    const val SPACE = 32
    const val ENTER = 10
    const val MODE_SYMBOLS = -3
    const val MODE_ALPHA = -4
    const val MODE_SYMBOLS_ALT = -5
    const val LANGUAGE_SWITCH = -6
}

data class KeySpec(
    val id: String,
    val code: Int,
    val primaryLabel: String,
    val shiftedLabel: String = primaryLabel,
    val hintLabel: String? = null,
    val type: KeyType = KeyType.CHARACTER,
    val weight: Float = 1.0f,
    val isFunctional: Boolean = type != KeyType.CHARACTER && type != KeyType.SPACE,
    val alternates: List<String> = emptyList(),
    val shiftedAlternates: List<String> = emptyList()
)

enum class ThemeType {
    DARK,
    LIGHT,
    GRADIENT,
    NEON,
    RGB,
    CUSTOM_PHOTO
}

enum class KeyStyle(val cornerRadiusDp: Float) {
    ROUNDED(8f),
    SQUARE(1.5f)
}

enum class FontOption(val id: String, val displayName: String) {
    DEFAULT("default", "System Sans"),
    MEDIUM("sans_medium", "Clean Medium"),
    SERIF("serif", "Classic Serif"),
    MONOSPACE("monospace", "Developer Mono"),
    CUSTOM("custom", "Custom Imported Font")
}

data class ImportedFontItem(
    val relativePath: String,
    val displayName: String
)

data class ThemeConfig(
    val id: String,
    val name: String,
    val type: ThemeType,
    val backgroundPath: String? = null,
    val fontName: String? = FontOption.DEFAULT.id,
    val customFontPath: String? = null,
    val keyStyle: KeyStyle = KeyStyle.ROUNDED,
    val transparency: Float = 0.0f, // 0f = solid keys, 0.85f = highly translucent keys
    val showKeyBorders: Boolean = true,
    val isRgbAnimated: Boolean = false,
    val isBuiltIn: Boolean = false,
    val backgroundColor: Int,
    val backgroundSecondaryColor: Int = backgroundColor,
    val keyBackgroundColor: Int,
    val functionalKeyBackgroundColor: Int,
    val keyPressedColor: Int,
    val keyTextColor: Int,
    val functionalKeyTextColor: Int,
    val accentColor: Int,
    val keyBorderColor: Int,
    val createdAt: Long = 0L
) {
    fun toTokens(): KeyboardThemeTokens {
        val clampedTransparency = transparency.coerceIn(0f, 0.88f)
        val keyAlphaFactor = 1f - clampedTransparency
        return KeyboardThemeTokens(
            themeId = id,
            type = type,
            backgroundPath = backgroundPath,
            fontName = fontName,
            customFontPath = customFontPath,
            backgroundColor = backgroundColor,
            backgroundSecondaryColor = backgroundSecondaryColor,
            keyBackgroundColor = applyAlphaFactor(keyBackgroundColor, keyAlphaFactor),
            functionalKeyBackgroundColor = applyAlphaFactor(functionalKeyBackgroundColor, keyAlphaFactor),
            keyPressedColor = keyPressedColor,
            keyTextColor = keyTextColor,
            functionalKeyTextColor = functionalKeyTextColor,
            accentColor = accentColor,
            keyBorderColor = keyBorderColor,
            cornerRadiusDp = keyStyle.cornerRadiusDp,
            showKeyBorders = showKeyBorders,
            isRgbAnimated = isRgbAnimated,
            keyTransparency = clampedTransparency
        )
    }

    private fun applyAlphaFactor(argb: Int, factor: Float): Int {
        val baseAlpha = (argb ushr 24) and 0xFF
        val scaledAlpha = (baseAlpha * factor).toInt().coerceIn(28, 255)
        return (argb and 0x00FFFFFF) or (scaledAlpha shl 24)
    }
}

data class KeyboardThemeTokens(
    val themeId: String = "built_in_dark",
    val type: ThemeType = ThemeType.DARK,
    val backgroundPath: String? = null,
    val fontName: String? = FontOption.DEFAULT.id,
    val customFontPath: String? = null,
    val backgroundColor: Int,
    val backgroundSecondaryColor: Int = backgroundColor,
    val keyBackgroundColor: Int,
    val functionalKeyBackgroundColor: Int,
    val keyPressedColor: Int,
    val keyTextColor: Int,
    val functionalKeyTextColor: Int,
    val accentColor: Int,
    val keyBorderColor: Int,
    val cornerRadiusDp: Float = 8f,
    val showKeyBorders: Boolean = true,
    val isRgbAnimated: Boolean = false,
    val keyTransparency: Float = 0f
) {
    companion object {
        val DefaultDark = ThemeConfig(
            id = "built_in_dark",
            name = "Midnight Dark",
            type = ThemeType.DARK,
            isBuiltIn = true,
            showKeyBorders = false,
            backgroundColor = 0xFF0E1116.toInt(),
            keyBackgroundColor = 0xFF252A34.toInt(),
            functionalKeyBackgroundColor = 0xFF1A1E26.toInt(),
            keyPressedColor = 0xFF363D4B.toInt(),
            keyTextColor = 0xFFF3F6FA.toInt(),
            functionalKeyTextColor = 0xFFBCC4D2.toInt(),
            accentColor = 0xFF0E7470.toInt(),
            keyBorderColor = 0x26FFFFFF
        ).toTokens()
    }
}

object BuiltInThemes {
    val Dark = ThemeConfig(
        id = "built_in_dark",
        name = "Midnight Dark",
        type = ThemeType.DARK,
        isBuiltIn = true,
        showKeyBorders = false,
        backgroundColor = 0xFF0E1116.toInt(),
        keyBackgroundColor = 0xFF252A34.toInt(),
        functionalKeyBackgroundColor = 0xFF1A1E26.toInt(),
        keyPressedColor = 0xFF363D4B.toInt(),
        keyTextColor = 0xFFF3F6FA.toInt(),
        functionalKeyTextColor = 0xFFBCC4D2.toInt(),
        accentColor = 0xFF0E7470.toInt(),
        keyBorderColor = 0x26FFFFFF
    )

    val Light = ThemeConfig(
        id = "built_in_light",
        name = "Crisp Light",
        type = ThemeType.LIGHT,
        isBuiltIn = true,
        showKeyBorders = false,
        backgroundColor = 0xFFECEFF4.toInt(),
        keyBackgroundColor = 0xFFFFFFFF.toInt(),
        functionalKeyBackgroundColor = 0xFFD9E1EA.toInt(),
        keyPressedColor = 0xFFC8D3E0.toInt(),
        keyTextColor = 0xFF151A22.toInt(),
        functionalKeyTextColor = 0xFF2B3544.toInt(),
        accentColor = 0xFF0F6B66.toInt(),
        keyBorderColor = 0x26000000
    )

    val OceanGradient = ThemeConfig(
        id = "built_in_ocean_gradient",
        name = "Ocean Dusk",
        type = ThemeType.GRADIENT,
        isBuiltIn = true,
        transparency = 0.22f,
        backgroundColor = 0xFF0E1F2A.toInt(),
        backgroundSecondaryColor = 0xFF214A5E.toInt(),
        keyBackgroundColor = 0xFF1B3544.toInt(),
        functionalKeyBackgroundColor = 0xFF132734.toInt(),
        keyPressedColor = 0xFF2D5970.toInt(),
        keyTextColor = 0xFFF3F8FC.toInt(),
        functionalKeyTextColor = 0xFFC2E2F0.toInt(),
        accentColor = 0xFF0369A1.toInt(),
        keyBorderColor = 0x448BE0FF
    )

    val SunsetGradient = ThemeConfig(
        id = "built_in_sunset_gradient",
        name = "Amber Sunset",
        type = ThemeType.GRADIENT,
        isBuiltIn = true,
        transparency = 0.22f,
        backgroundColor = 0xFF29122F.toInt(),
        backgroundSecondaryColor = 0xFF7B2B41.toInt(),
        keyBackgroundColor = 0xFF431C37.toInt(),
        functionalKeyBackgroundColor = 0xFF32142A.toInt(),
        keyPressedColor = 0xFF662A4C.toInt(),
        keyTextColor = 0xFFFFF5F7.toInt(),
        functionalKeyTextColor = 0xFFFAD0DB.toInt(),
        accentColor = 0xFFBE185D.toInt(),
        keyBorderColor = 0x44FFB4C2
    )

    val NeonCyber = ThemeConfig(
        id = "built_in_neon",
        name = "Cyber Neon",
        type = ThemeType.NEON,
        isBuiltIn = true,
        keyStyle = KeyStyle.SQUARE,
        backgroundColor = 0xFF070911.toInt(),
        keyBackgroundColor = 0xFF101629.toInt(),
        functionalKeyBackgroundColor = 0xFF0C1020.toInt(),
        keyPressedColor = 0xFF1C2747.toInt(),
        keyTextColor = 0xFF67E8F9.toInt(),
        functionalKeyTextColor = 0xFFF9A8D4.toInt(),
        accentColor = 0xFF0E7490.toInt(),
        keyBorderColor = 0xAA22D3EE.toInt()
    )

    val RgbGaming = ThemeConfig(
        id = "built_in_rgb",
        name = "RGB Gaming (Animated)",
        type = ThemeType.RGB,
        isBuiltIn = true,
        isRgbAnimated = true,
        keyStyle = KeyStyle.SQUARE,
        backgroundColor = 0xFF09090B.toInt(),
        keyBackgroundColor = 0xFF18181B.toInt(),
        functionalKeyBackgroundColor = 0xFF121215.toInt(),
        keyPressedColor = 0xFF27272A.toInt(),
        keyTextColor = 0xFFFAFAFA.toInt(),
        functionalKeyTextColor = 0xFFE4E4E7.toInt(),
        accentColor = 0xFF15803D.toInt(),
        keyBorderColor = 0xCC22C55E.toInt()
    )

    val BlushMauve = ThemeConfig(
        id = "built_in_blush_mauve",
        name = "Blush & Mauve",
        type = ThemeType.LIGHT,
        isBuiltIn = true,
        showKeyBorders = false,
        backgroundColor = 0xFFFBF0F4.toInt(),
        keyBackgroundColor = 0xFFFFFFFF.toInt(),
        functionalKeyBackgroundColor = 0xFFF1DCE5.toInt(),
        keyPressedColor = 0xFFE5C6D4.toInt(),
        keyTextColor = 0xFF2A1822.toInt(),
        functionalKeyTextColor = 0xFF4C2E3E.toInt(),
        accentColor = 0xFF964B70.toInt(),
        keyBorderColor = 0x268C4368
    )

    val all: List<ThemeConfig> = listOf(
        Dark,
        Light,
        BlushMauve,
        OceanGradient,
        SunsetGradient,
        NeonCyber,
        RgbGaming
    )
}

data class KeyboardProfile(
    val id: Long = 0L,
    val name: String,
    val themeId: String?,
    val language: LanguageId,
    val typing: TypingPreferences = TypingPreferences(),
    val formFactor: LayoutFormFactor = LayoutFormFactor.DOCKED,
    val gamingModeEnabled: Boolean = false,
    val isDefault: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class LanguagePreferences(
    val activeLanguage: LanguageId = LanguageId.ENGLISH,
    val enabledLanguages: List<LanguageId> = listOf(
        LanguageId.ENGLISH,
        LanguageId.HINDI,
        LanguageId.HINGLISH
    ),
    val hinglishAutoConvertOnSpace: Boolean = false
)

data class SuggestionChip(
    val text: String,
    val sourceComposing: String,
    val isTransliteration: Boolean = false,
    val isPrimary: Boolean = false,
    val isShortcutExpansion: Boolean = false,
    val isSpellingCorrection: Boolean = false,
    val isNextWordPrediction: Boolean = false
)

enum class SuggestionLanguageMode(val id: String, val label: String) {
    AUTO_KEYBOARD("auto", "Match Active Keyboard"),
    ENGLISH_ONLY("en", "English Only"),
    HINDI_ONLY("hi", "Hindi Only (हिन्दी)"),
    HINGLISH_ONLY("hinglish", "Hinglish Only"),
    EN_AND_HINGLISH("en_hinglish", "English + Hinglish"),
    ALL_COMBINED("all", "All (En + Hi + Hinglish)"),
    CUSTOM_COMBINATION("custom", "Custom Combination")
}

data class VoiceLanguagePreset(
    val code: String,
    val label: String,
    val recognizerLocale: String,
    val romanizeDevanagariToHinglish: Boolean = false
)

object VoiceLanguageCatalog {
    const val CODE_AUTO = "auto"
    const val CODE_HINGLISH = "hinglish"

    val defaultOptions: List<VoiceLanguagePreset> = listOf(
        VoiceLanguagePreset(CODE_AUTO, "Match Keyboard", "", false),
        VoiceLanguagePreset("en-IN", "English (India)", "en-IN", false),
        VoiceLanguagePreset("en-US", "English (US)", "en-US", false),
        VoiceLanguagePreset("hi-IN", "Hindi (हिन्दी)", "hi-IN", false),
        VoiceLanguagePreset(CODE_HINGLISH, "Hinglish", "hi-IN", true)
    )

    val additionalPresets: List<VoiceLanguagePreset> = listOf(
        VoiceLanguagePreset("mr-IN", "Marathi (मराठी)", "mr-IN"),
        VoiceLanguagePreset("ur-IN", "Urdu (اردو)", "ur-IN"),
        VoiceLanguagePreset("bn-IN", "Bengali (বাংলা)", "bn-IN"),
        VoiceLanguagePreset("ta-IN", "Tamil (தமிழ்)", "ta-IN"),
        VoiceLanguagePreset("te-IN", "Telugu (తెలుగు)", "te-IN"),
        VoiceLanguagePreset("gu-IN", "Gujarati (ગુજરાતી)", "gu-IN"),
        VoiceLanguagePreset("pa-IN", "Punjabi (ਪੰਜਾਬੀ)", "pa-IN"),
        VoiceLanguagePreset("kn-IN", "Kannada (ಕನ್ನಡ)", "kn-IN"),
        VoiceLanguagePreset("ml-IN", "Malayalam (മലയാളം)", "ml-IN"),
        VoiceLanguagePreset("or-IN", "Odia (ଓଡ଼ିଆ)", "or-IN"),
        VoiceLanguagePreset("as-IN", "Assamese (অসমীয়া)", "as-IN"),
        VoiceLanguagePreset("ne-NP", "Nepali (नेपाली)", "ne-NP"),
        VoiceLanguagePreset("ar-SA", "Arabic (العربية)", "ar-SA"),
        VoiceLanguagePreset("es-ES", "Spanish (Español)", "es-ES"),
        VoiceLanguagePreset("fr-FR", "French (Français)", "fr-FR"),
        VoiceLanguagePreset("de-DE", "German (Deutsch)", "de-DE"),
        VoiceLanguagePreset("ja-JP", "Japanese (日本語)", "ja-JP"),
        VoiceLanguagePreset("ko-KR", "Korean (한국어)", "ko-KR")
    )

    fun parseAddedEntry(raw: String): VoiceLanguagePreset? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split("|", limit = 2)
        return if (parts.size == 2) {
            val label = parts[0].trim().ifEmpty { parts[1].trim() }
            val code = parts[1].trim()
            if (code.isEmpty()) null else VoiceLanguagePreset(code, label, code)
        } else {
            val preset = additionalPresets.firstOrNull { it.code.equals(trimmed, ignoreCase = true) }
            preset ?: VoiceLanguagePreset(trimmed, trimmed, trimmed)
        }
    }

    fun formatAddedEntry(label: String, code: String): String {
        val cleanCode = code.trim()
        val cleanLabel = label.trim().replace("|", " ").ifEmpty { cleanCode }
        return "$cleanLabel|$cleanCode"
    }

    fun resolveSelection(
        voiceLanguageCode: String,
        keyboardLanguage: LanguageId,
        addedEntries: List<String> = emptyList()
    ): VoiceLanguagePreset {
        val normalized = voiceLanguageCode.trim()
        if (normalized.isEmpty() || normalized == CODE_AUTO) {
            return when (keyboardLanguage) {
                LanguageId.HINDI -> VoiceLanguagePreset("hi-IN", "Hindi (हिन्दी)", "hi-IN", false)
                LanguageId.HINGLISH -> VoiceLanguagePreset(CODE_HINGLISH, "Hinglish", "hi-IN", true)
                LanguageId.ENGLISH -> VoiceLanguagePreset("en-US", "English", "en-US", false)
            }
        }
        defaultOptions.firstOrNull { it.code.equals(normalized, ignoreCase = true) }?.let { return it }
        addedEntries.mapNotNull(::parseAddedEntry)
            .firstOrNull { it.code.equals(normalized, ignoreCase = true) }
            ?.let { return it }
        additionalPresets.firstOrNull { it.code.equals(normalized, ignoreCase = true) }?.let { return it }
        return VoiceLanguagePreset(normalized, normalized, normalized, false)
    }
}

data class AiPreferences(
    val smartWordSuggestionsEnabled: Boolean = true,
    val nextWordPredictionEnabled: Boolean = true,
    val autoSpellCorrectionEnabled: Boolean = true,
    val sentenceCorrectionEnabled: Boolean = true,
    val grammarCorrectionEnabled: Boolean = true,
    val summarizationEnabled: Boolean = true,
    val translationEnabled: Boolean = true,
    val voiceTypingEnabled: Boolean = true,
    val translationSourceCode: String = "en",
    val translationTargetCode: String = "hi",
    val suggestionLanguageMode: SuggestionLanguageMode = SuggestionLanguageMode.AUTO_KEYBOARD,
    val customSuggestionLanguages: List<LanguageId> = listOf(LanguageId.ENGLISH, LanguageId.HINGLISH),
    val voiceLanguageCode: String = VoiceLanguageCatalog.CODE_AUTO,
    val addedVoiceLanguages: List<String> = emptyList()
)

enum class ModelType {
    PREDICTION,
    GRAMMAR,
    SENTENCE_CORRECTION,
    SUMMARIZATION,
    TRANSLATION,
    SPEECH
}

data class ModelMetadataItem(
    val id: String,
    val modelName: String,
    val modelVersion: String,
    val modelType: ModelType,
    val localPath: String,
    val fileSize: Long,
    val checksum: String,
    val isInstalled: Boolean,
    val createdAt: Long = 0L
)

enum class DateFormatPreset(val pattern: String, val label: String) {
    ISO("yyyy-MM-dd", "2026-12-08"),
    SLASH_DMY("dd/MM/yyyy", "08/12/2026"),
    MEDIUM_DATE("dd MMM yyyy", "08 Dec 2026"),
    TIME_24("HH:mm", "16:45"),
    TIME_12("hh:mm a", "04:45 PM"),
    DATE_TIME("dd MMM yyyy, hh:mm a", "08 Dec 2026, 04:45 PM")
}

data class ClipboardPreferences(
    val enabled: Boolean = true,
    val maxUnpinnedEntries: Int = 50,
    val maxEntryBytes: Int = 65_536,
    val retentionDays: Int = 30
)

data class ClipboardItem(
    val id: Long = 0L,
    val content: String,
    val contentType: String = "TEXT",
    val createdAt: Long,
    val updatedAt: Long,
    val isPinned: Boolean = false,
    val contentHash: String,
    val sizeBytes: Long
)

data class SnippetItem(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val category: String = "General",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class CustomShortcutItem(
    val id: Long = 0L,
    val trigger: String,
    val expansion: String,
    val requireConfirm: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

enum class QuickContactType {
    EMAIL,
    PHONE
}

data class QuickContactItem(
    val id: Long = 0L,
    val label: String,
    val value: String,
    val entryType: QuickContactType,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class LocalGifItem(
    val id: Long = 0L,
    val displayName: String,
    val filePath: String,
    val sizeBytes: Long,
    val mimeType: String = "image/gif",
    val createdAt: Long = 0L
)

data class TypingPreferences(
    val keySizeScale: Float = 1.10f,
    val keyboardHeightScale: Float = 0.90f,
    // Independent height for the number pad (applies only in NUMBER_PAD mode).
    val numpadHeightScale: Float = 1.0f,
    val keyGapScale: Float = 1.00f,
    val keyPopupSizeScale: Float = 1.00f,
    val keyboardBottomPaddingDp: Float = 5.0f,
    // Independent Feature Hub (productivity panel) sizing options, kept next to the
    // keyboard height/padding options in the app UI.
    val featureHubHeightScale: Float = 1.00f,
    val featureHubBottomPaddingDp: Float = 5.0f,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: Float = 0.6f,
    val soundEnabled: Boolean = false,
    val soundVolume: Float = 0.5f,
    val longPressDelayMs: Long = 250L,
    val backspaceRepeatIntervalMs: Long = 55L,
    val showKeyPreviewPopup: Boolean = true,
    // Voice "Listening..." banner styling (color, gradient & text size) — Appearance settings.
    val voiceBarColor: Int = 0xFF1B4D45.toInt(),
    val voiceBarGradient: Boolean = false,
    val voiceBarTextScale: Float = 1.0f,
    val swipeTypingEnabled: Boolean = true,
    // Swipe-right-to-0-9 pad is a permanent feature (no settings toggle anymore).
    val swipeRightForNumbers: Boolean = true
)

enum class EmojiSkinTone(val id: String, val label: String, val modifier: String, val swatchColor: Int) {
    DEFAULT("default", "Default", "", 0xFFFFD54F.toInt()),
    LIGHT("light", "Light", "\uD83C\uDFFB", 0xFFF7D7C4.toInt()),
    MEDIUM_LIGHT("medium_light", "Medium-Light", "\uD83C\uDFFC", 0xFFDDB692.toInt()),
    MEDIUM("medium", "Medium", "\uD83C\uDFFD", 0xFFBB8D62.toInt()),
    MEDIUM_DARK("medium_dark", "Medium-Dark", "\uD83C\uDFFE", 0xFF8C5A3C.toInt()),
    DARK("dark", "Dark", "\uD83C\uDFFF", 0xFF533424.toInt())
}

data class ToolbarPreferences(
    val topBarTools: List<ToolbarTool> = ToolbarTool.DEFAULT_BAR,
    val showEmojiStrip: Boolean = true,
    // Second-bar Page 1 source: false = recent emojis, true = most-used emojis.
    val secondBarEmojiFrequent: Boolean = false,
    val activeFontStyle: StylishFontStyle = StylishFontStyle.STANDARD,
    val defaultEmojiSkinTone: EmojiSkinTone = EmojiSkinTone.DEFAULT,
    val emojiSizeScale: Float = 1.00f,
    val toolbarSizeScale: Float = 0.95f,
    val toolbarItemScale: Float = 1.30f,
    val suggestionSizeScale: Float = 1.20f,
    val toolbarGradientEnabled: Boolean = true,
    val toolbarGradientStartColor: Int? = null,
    val toolbarGradientEndColor: Int? = null,
    val toolbarBackgroundOpacity: Float = 1.0f,
    val topBarTextColor: Int? = null,
    val secondBarHeightScale: Float = 1.0f,
    val secondBarNumberTextScale: Float = 1.0f,
    val secondBarNumberButtonScale: Float = 1.0f,
    val suggestionTextColor: Int? = null,
    val shortcutHighlightColor: Int = 0xFFFFB300.toInt()
)

data class AppearancePreferences(
    val activeThemeId: String = BuiltInThemes.Dark.id,
    val activeProfileId: Long = 1L,
    val rgbAnimationsEnabled: Boolean = true,
    val overrideFontName: String? = null,
    val overrideCustomFontPath: String? = null
)

data class AdvancedModePreferences(
    val formFactor: LayoutFormFactor = LayoutFormFactor.DOCKED,
    val oneHandedWidthFraction: Float = 0.80f,
    val splitGapDp: Float = 64f,
    val cursorGestureEnabled: Boolean = true,
    val cursorGestureSensitivity: Float = 1.0f,
    val gamingModeEnabled: Boolean = false,
    val gamingDisableSound: Boolean = true,
    val gamingDisableHaptics: Boolean = false,
    val gamingDisableAnimations: Boolean = true
)

data class KeyboardState(
    val activeLanguage: LanguageId = LanguageId.ENGLISH,
    val shiftState: ShiftState = ShiftState.LOWERCASE,
    val keyboardMode: KeyboardMode = KeyboardMode.ALPHA,
    val panelMode: PanelMode = PanelMode.NONE,
    val formFactor: LayoutFormFactor = LayoutFormFactor.DOCKED,
    val activeFontStyle: StylishFontStyle = StylishFontStyle.STANDARD,
    val isGamingMode: Boolean = false,
    val isCursorGestureActive: Boolean = false,
    val editorAction: EditorActionType = EditorActionType.ENTER,
    val isPasswordField: Boolean = false,
    val isIncognito: Boolean = false,
    val supportsGifContent: Boolean = false,
    val isInputViewVisible: Boolean = false,
    val composingWord: String = ""
) {
    val isUppercaseActive: Boolean
        get() = shiftState == ShiftState.SHIFTED_ONCE || shiftState == ShiftState.CAPS_LOCK
}
