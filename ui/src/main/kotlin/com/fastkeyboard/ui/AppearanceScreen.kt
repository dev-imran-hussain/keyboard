package com.fastkeyboard.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fastkeyboard.core.model.FontOption
import com.fastkeyboard.core.model.KeyStyle
import com.fastkeyboard.core.model.StylishFontStyle
import com.fastkeyboard.core.model.ThemeConfig
import com.fastkeyboard.core.model.ToolbarTool
import com.fastkeyboard.core.text.UnicodeFontStyler
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.themes.ThemeRepository
import com.fastkeyboard.ui.design.AdaptiveTwoPaneContent
import com.fastkeyboard.ui.design.ExpressiveChoiceCard
import com.fastkeyboard.ui.design.ExpressiveSectionCard
import com.fastkeyboard.ui.design.ExpressiveSliderRow
import com.fastkeyboard.ui.design.ExpressiveSwitchRow
import com.fastkeyboard.ui.design.InteractiveKeyboardPreview
import com.fastkeyboard.ui.design.LocalAdaptiveWindowMetrics
import com.fastkeyboard.ui.design.SectionHeader
import com.fastkeyboard.ui.design.StatePlaceholderCard
import com.fastkeyboard.ui.design.StatusPillBadge
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

enum class AppearanceSection(val label: String) {
    THEMES("Themes"),
    FONTS_AND_BAR("Fonts & Bar"),
    SIZING("Sizing")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    settingsRepository: SettingsRepository,
    themeRepository: ThemeRepository,
    initialSection: AppearanceSection = AppearanceSection.THEMES,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val themes by themeRepository.themes.collectAsState()
    val scope = rememberCoroutineScope()
    val metrics = LocalAdaptiveWindowMetrics.current

    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var showCustomizerSheet by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    val activeTheme = remember(settings.activeThemeId, themes) {
        themeRepository.getThemeOrDefault(settings.activeThemeId)
    }

    // Customizer draft state
    var customName by remember { mutableStateOf("My Theme") }
    var draftStyle by remember { mutableStateOf(activeTheme.keyStyle) }
    var draftTransparency by remember { mutableFloatStateOf(activeTheme.transparency) }
    var draftBorders by remember { mutableStateOf(activeTheme.showKeyBorders) }
    var draftFont by remember { mutableStateOf(activeTheme.fontName ?: FontOption.DEFAULT.id) }
    var draftCustomFontPath by remember { mutableStateOf<String?>(activeTheme.customFontPath) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            customName = "Photo Theme"
            showCustomizerSheet = true
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImporting = true
            scope.launch {
                val res = themeRepository.importCustomFont(uri)
                isImporting = false
                res.onSuccess { relPath ->
                    draftFont = FontOption.CUSTOM.id
                    draftCustomFontPath = relPath
                    onShowMessage("Custom font imported")
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to import font file")
                }
            }
        }
    }

    AdaptiveTwoPaneContent(
        primaryWeight = 0.44f,
        secondaryWeight = 0.56f,
        primaryContent = {
            // Live Preview & Studio Header
            ExpressiveSectionCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = 24.dp,
                contentPadding = 18.dp
            ) {
                SectionHeader(
                    title = "Appearance Studio",
                    subtitle = "${activeTheme.name} • ${activeTheme.keyStyle.name.lowercase().replaceFirstChar { it.uppercase() }} • ${settings.toolbar.activeFontStyle.displayLabel}"
                )
                InteractiveKeyboardPreview(
                    theme = activeTheme,
                    fontStyle = settings.toolbar.activeFontStyle,
                    languageLabel = settings.activeLanguage.displayLabel,
                    showNumberRow = settings.typing.showNumberRow,
                    height = if (settings.typing.showNumberRow) 128.dp else 108.dp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { photoPicker.launch(arrayOf("image/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo Theme", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            customName = "${activeTheme.name} Custom"
                            draftStyle = activeTheme.keyStyle
                            draftTransparency = activeTheme.transparency
                            draftBorders = activeTheme.showKeyBorders
                            draftFont = activeTheme.fontName ?: FontOption.DEFAULT.id
                            draftCustomFontPath = activeTheme.customFontPath
                            selectedPhotoUri = null
                            showCustomizerSheet = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Customize", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (activeTheme.isRgbAnimated) {
                ExpressiveSectionCard(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f),
                    cornerRadius = 20.dp
                ) {
                    ExpressiveSwitchRow(
                        title = "RGB Border Animation",
                        subtitle = "Optional neon glow; pausing saves battery and CPU while typing.",
                        checked = settings.rgbAnimationsEnabled,
                        onCheckedChange = { enabled ->
                            settingsRepository.update {
                                it.copy(appearance = it.appearance.copy(rgbAnimationsEnabled = enabled))
                            }
                        }
                    )
                }
            }

            // Section switcher pinned in left pane on Expanded+ or above content on Compact/Medium
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                AppearanceSection.entries.forEachIndexed { idx, section ->
                    SegmentedButton(
                        selected = activeSection == section,
                        onClick = { activeSection = section },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = AppearanceSection.entries.size
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(section.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (metrics.supportsMultiPane && activeSection == AppearanceSection.THEMES) {
                ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    SectionHeader(
                        title = "Active Typographic Style",
                        subtitle = "Previewing ${UnicodeFontStyler.transformText("FastKeyboard", settings.toolbar.activeFontStyle)}"
                    )
                    Text(
                        text = "Switch to Fonts & Bar to reorder toolbar tools or change Unicode styles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        secondaryContent = {
            when (activeSection) {
                AppearanceSection.THEMES -> {
                    SectionHeader(
                        title = "Theme Gallery",
                        subtitle = "Tap any theme to apply immediately across the keyboard"
                    )
                    if (themes.isEmpty()) {
                        StatePlaceholderCard(
                            icon = Icons.Rounded.Palette,
                            title = "No themes available",
                            description = "Create a custom photo theme or customize the default dark palette.",
                            actionLabel = "Create Photo Theme",
                            onActionClick = { photoPicker.launch(arrayOf("image/*")) }
                        )
                    } else {
                        themes.forEach { theme ->
                            val isSelected = theme.id == activeTheme.id
                            ThemeGalleryCard(
                                theme = theme,
                                isSelected = isSelected,
                                onSelect = {
                                    settingsRepository.update {
                                        it.copy(appearance = it.appearance.copy(activeThemeId = theme.id))
                                    }
                                },
                                onDelete = if (!theme.isBuiltIn) {
                                    {
                                        scope.launch {
                                            themeRepository.deleteCustomTheme(theme.id)
                                            if (settings.activeThemeId == theme.id) {
                                                settingsRepository.update {
                                                    it.copy(appearance = it.appearance.copy(activeThemeId = "built_in_dark"))
                                                }
                                            }
                                            onShowMessage("Deleted theme ${theme.name}")
                                        }
                                    }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }

                AppearanceSection.FONTS_AND_BAR -> {
                    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        SectionHeader(
                            title = "Stylish Unicode Fonts",
                            subtitle = "Dynamically styles key caps and typed English text across apps"
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "LIVE FONT PREVIEW",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = UnicodeFontStyler.transformText(
                                        "FastKeyboard 2026 — Quick brown fox",
                                        settings.toolbar.activeFontStyle
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StylishFontStyle.entries.forEach { style ->
                                val selected = settings.toolbar.activeFontStyle == style
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        settingsRepository.update {
                                            it.copy(toolbar = it.toolbar.copy(activeFontStyle = style))
                                        }
                                    },
                                    label = { Text(style.displayLabel) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        SectionHeader(
                            title = "Top Toolbar Builder",
                            subtitle = "Reorder, remove, or add tools to your keyboard's top strip",
                            trailing = {
                                TextButton(
                                    onClick = {
                                        settingsRepository.update {
                                            it.copy(toolbar = it.toolbar.copy(topBarTools = ToolbarTool.DEFAULT_BAR))
                                        }
                                        onShowMessage("Top bar reset to default tools")
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                        )

                        val currentTools = settings.toolbar.topBarTools
                        currentTools.forEachIndexed { idx, tool ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .padding(start = 14.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${tool.iconLabel}   ${tool.shortTitle}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = {
                                            val mutable = currentTools.toMutableList()
                                            val moved = mutable.removeAt(idx)
                                            mutable.add(idx - 1, moved)
                                            settingsRepository.update {
                                                it.copy(toolbar = it.toolbar.copy(topBarTools = mutable))
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move ${tool.shortTitle} up")
                                    }
                                    IconButton(
                                        enabled = idx < currentTools.lastIndex,
                                        onClick = {
                                            val mutable = currentTools.toMutableList()
                                            val moved = mutable.removeAt(idx)
                                            mutable.add(idx + 1, moved)
                                            settingsRepository.update {
                                                it.copy(toolbar = it.toolbar.copy(topBarTools = mutable))
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move ${tool.shortTitle} down")
                                    }
                                    IconButton(
                                        enabled = currentTools.size > 1,
                                        onClick = {
                                            val next = currentTools.filterNot { it == tool }
                                            settingsRepository.update {
                                                it.copy(toolbar = it.toolbar.copy(topBarTools = next))
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove ${tool.shortTitle}")
                                    }
                                }
                            }
                        }

                        val available = ToolbarTool.entries.filterNot { it in currentTools }
                        if (available.isNotEmpty()) {
                            Text(
                                text = "Add Tools",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                available.forEach { tool ->
                                    OutlinedButton(
                                        onClick = {
                                            settingsRepository.update {
                                                it.copy(toolbar = it.toolbar.copy(topBarTools = it.toolbar.topBarTools + tool))
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("${tool.iconLabel} ${tool.shortTitle}")
                                    }
                                }
                            }
                        }
                    }
                }

                AppearanceSection.SIZING -> {
                    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        SectionHeader(
                            title = "Key Proportions & Ergonomics",
                            subtitle = "Tune key scale, row height, and quick visual aids"
                        )
                        ExpressiveSliderRow(
                            title = "Key Text & Symbol Size",
                            valueLabel = "${(settings.typing.keySizeScale * 100).roundToInt()}%",
                            value = settings.typing.keySizeScale,
                            range = 0.85f..1.50f,
                            onValueChange = { scale ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(keySizeScale = scale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Keyboard Height",
                            valueLabel = "${(settings.typing.keyboardHeightScale * 100).roundToInt()}%",
                            value = settings.typing.keyboardHeightScale,
                            range = 0.80f..1.45f,
                            onValueChange = { heightScale ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(keyboardHeightScale = heightScale)) }
                            }
                        )
                        ExpressiveSwitchRow(
                            title = "Dedicated Number Row",
                            subtitle = "Show 0–9 row permanently above the top QWERTY row",
                            checked = settings.typing.showNumberRow,
                            onCheckedChange = { enabled ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(showNumberRow = enabled)) }
                            }
                        )
                        ExpressiveSwitchRow(
                            title = "Recent Emoji Strip",
                            subtitle = "Display quick-tap recent emojis directly above keys",
                            checked = settings.toolbar.showEmojiStrip,
                            onCheckedChange = { enabled ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(showEmojiStrip = enabled)) }
                            }
                        )
                        ExpressiveSwitchRow(
                            title = "Key Preview Popup",
                            subtitle = "Show magnified callout above pressed letter keys",
                            checked = settings.typing.showKeyPreviewPopup,
                            onCheckedChange = { enabled ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(showKeyPreviewPopup = enabled)) }
                            }
                        )
                        ExpressiveSwitchRow(
                            title = "Swipe Right for 0–9 Number Pad",
                            subtitle = "Swipe right across keys to open 0–9 pad; swipe left to return",
                            checked = settings.typing.swipeRightForNumbers,
                            onCheckedChange = { enabled ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(swipeRightForNumbers = enabled)) }
                            }
                        )
                    }
                }
            }
        }
    )

    if (showCustomizerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!isImporting) showCustomizerSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SectionHeader(
                    title = if (selectedPhotoUri != null) "Create Photo Theme" else "Customize Theme",
                    subtitle = "Preview updates live before saving"
                )

                val previewTheme = remember(
                    activeTheme,
                    customName,
                    draftStyle,
                    draftTransparency,
                    draftBorders,
                    draftFont,
                    draftCustomFontPath
                ) {
                    activeTheme.copy(
                        name = customName.ifBlank { "Custom Theme" },
                        keyStyle = draftStyle,
                        transparency = draftTransparency,
                        showKeyBorders = draftBorders,
                        fontName = draftFont,
                        customFontPath = draftCustomFontPath
                    )
                }

                InteractiveKeyboardPreview(
                    theme = previewTheme,
                    fontStyle = settings.toolbar.activeFontStyle,
                    height = 96.dp
                )

                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Theme Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Key Shape", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    KeyStyle.entries.forEachIndexed { idx, style ->
                        SegmentedButton(
                            selected = draftStyle == style,
                            onClick = { draftStyle = style },
                            shape = SegmentedButtonDefaults.itemShape(idx, KeyStyle.entries.size),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(style.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }

                ExpressiveSwitchRow(
                    title = "Show Key Borders",
                    subtitle = "Draws crisp key cap outlines",
                    checked = draftBorders,
                    onCheckedChange = { draftBorders = it }
                )

                ExpressiveSliderRow(
                    title = "Key Transparency",
                    valueLabel = "${(draftTransparency * 100).roundToInt()}%",
                    value = draftTransparency,
                    range = 0f..0.85f,
                    onValueChange = { draftTransparency = it }
                )

                Text("Keycap Font", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        FontOption.DEFAULT,
                        FontOption.MEDIUM,
                        FontOption.SERIF,
                        FontOption.MONOSPACE
                    ).forEach { opt ->
                        FilterChip(
                            selected = draftFont == opt.id,
                            onClick = { draftFont = opt.id },
                            label = { Text(opt.displayName) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "*/*")) },
                    enabled = !isImporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (draftFont == FontOption.CUSTOM.id) "Custom Font Ready (Replace)" else "Import .TTF / .OTF Font")
                }

                if (isImporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text("Processing asset safely...", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        enabled = !isImporting,
                        onClick = { showCustomizerSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = !isImporting,
                        onClick = {
                            isImporting = true
                            scope.launch {
                                val photo = selectedPhotoUri
                                val result = if (photo != null) {
                                    themeRepository.createCustomPhotoTheme(
                                        name = customName,
                                        sourceUri = photo,
                                        keyStyle = draftStyle,
                                        transparency = draftTransparency,
                                        showKeyBorders = draftBorders,
                                        fontName = draftFont,
                                        customFontPath = draftCustomFontPath
                                    )
                                } else {
                                    val derived = activeTheme.copy(
                                        id = "custom_${UUID.randomUUID()}",
                                        name = customName.trim().ifEmpty { "Custom Theme" },
                                        keyStyle = draftStyle,
                                        transparency = draftTransparency,
                                        showKeyBorders = draftBorders,
                                        fontName = draftFont,
                                        customFontPath = draftCustomFontPath,
                                        isBuiltIn = false,
                                        createdAt = System.currentTimeMillis()
                                    )
                                    themeRepository.saveCustomTheme(derived)
                                }
                                isImporting = false
                                result.onSuccess { saved ->
                                    settingsRepository.update {
                                        it.copy(appearance = it.appearance.copy(activeThemeId = saved.id))
                                    }
                                    showCustomizerSheet = false
                                    onShowMessage("Applied theme ${saved.name}")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Could not save theme")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Save & Apply")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ThemeGalleryCard(
    theme: ThemeConfig,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    ExpressiveChoiceCard(
        selected = isSelected,
        onClick = onSelect,
        stateLabel = if (isSelected) "Active theme" else "Inactive theme"
    ) {
        InteractiveKeyboardPreview(theme = theme, height = 84.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = theme.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val subtitle = buildString {
                    append(theme.type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() })
                    append(" • ")
                    append(theme.keyStyle.name.lowercase().replaceFirstChar { it.uppercase() })
                    if (theme.transparency > 0.01f) {
                        append(" • ${(theme.transparency * 100).roundToInt()}% transparent")
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSelected) {
                    StatusPillBadge(label = "Active", active = true)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete custom theme")
                    }
                }
            }
        }
    }
}
