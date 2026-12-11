package com.mykeyboard.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import com.mykeyboard.ui.design.AppIcons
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mykeyboard.core.model.FontOption
import com.mykeyboard.core.model.KeyStyle
import com.mykeyboard.core.model.StylishFontStyle
import com.mykeyboard.core.model.ThemeConfig
import com.mykeyboard.core.model.ThemeType
import com.mykeyboard.core.model.ToolbarTool
import com.mykeyboard.core.text.UnicodeFontStyler
import com.mykeyboard.data.preferences.SettingsRepository
import com.mykeyboard.data.themes.ThemeRepository
import com.mykeyboard.ui.design.AdaptiveTwoPaneContent
import com.mykeyboard.ui.design.ExpressiveChoiceCard
import com.mykeyboard.ui.design.ExpressiveSectionCard
import com.mykeyboard.ui.design.ExpressiveSliderRow
import com.mykeyboard.ui.design.ExpressiveSwitchRow
import com.mykeyboard.ui.design.InteractiveKeyboardPreview
import com.mykeyboard.ui.design.LocalAdaptiveWindowMetrics
import com.mykeyboard.ui.design.SectionHeader
import com.mykeyboard.ui.design.StatePlaceholderCard
import com.mykeyboard.ui.design.StatusPillBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

enum class AppearanceSection(val label: String) {
    THEMES("Themes"),
    FONTS_AND_BAR("Fonts & Bar"),
    SIZING("Sizing")
}

private enum class ThemeColorSlot(val label: String) {
    BACKGROUND("Background"),
    BG_SECONDARY("Gradient End"),
    KEY_BG("Keys"),
    FUNC_BG("Special Keys"),
    KEY_TEXT("Key Text"),
    ACCENT("Accent / Enter")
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
    val customFonts by themeRepository.customFonts.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val metrics = LocalAdaptiveWindowMetrics.current

    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var showCustomizerSheet by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }
    var studioTestText by remember { mutableStateOf("") }
    var gradientSlotIsEnd by remember { mutableStateOf(false) }

    val activeTheme = remember(settings.activeThemeId, themes) {
        themeRepository.getThemeOrDefault(settings.activeThemeId)
    }

    val resolvedTypeface = remember(
        settings.appearance.overrideFontName,
        settings.appearance.overrideCustomFontPath,
        activeTheme.fontName,
        activeTheme.customFontPath
    ) {
        val fName = settings.appearance.overrideFontName ?: activeTheme.fontName
        val fPath = if (settings.appearance.overrideFontName != null) {
            if (settings.appearance.overrideFontName == FontOption.CUSTOM.id) {
                settings.appearance.overrideCustomFontPath
            } else {
                null
            }
        } else {
            activeTheme.customFontPath
        }
        val absPath = if (fName == FontOption.CUSTOM.id) themeRepository.resolveFontPath(fPath) else null
        if (absPath != null) runCatching { Typeface.createFromFile(absPath) }.getOrNull() else null
    }

    // Customizer draft state
    var customName by remember { mutableStateOf("My Theme") }
    var draftStyle by remember { mutableStateOf(activeTheme.keyStyle) }
    var draftTransparency by remember { mutableFloatStateOf(activeTheme.transparency) }
    var draftBorders by remember { mutableStateOf(activeTheme.showKeyBorders) }
    var draftFont by remember { mutableStateOf(activeTheme.fontName ?: FontOption.DEFAULT.id) }
    var draftCustomFontPath by remember { mutableStateOf<String?>(activeTheme.customFontPath) }
    var draftIsGradient by remember { mutableStateOf(activeTheme.type == ThemeType.GRADIENT) }
    var draftBgColor by remember { mutableIntStateOf(activeTheme.backgroundColor) }
    var draftBgSecondaryColor by remember { mutableIntStateOf(activeTheme.backgroundSecondaryColor) }
    var draftKeyBgColor by remember { mutableIntStateOf(activeTheme.keyBackgroundColor) }
    var draftFuncBgColor by remember { mutableIntStateOf(activeTheme.functionalKeyBackgroundColor) }
    var draftKeyTextColor by remember { mutableIntStateOf(activeTheme.keyTextColor) }
    var draftAccentColor by remember { mutableIntStateOf(activeTheme.accentColor) }
    var activeColorSlot by remember { mutableStateOf(ThemeColorSlot.BACKGROUND) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var activeThemePhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var draftPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(activeTheme.backgroundPath, activeTheme.type) {
        val bgPath = if (activeTheme.type == ThemeType.CUSTOM_PHOTO) {
            themeRepository.resolveBackgroundPath(activeTheme.backgroundPath)
        } else {
            null
        }
        activeThemePhotoBitmap = if (bgPath != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = 2
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeFile(bgPath, opts)
                }.getOrNull()
            }
        } else {
            null
        }
    }

    LaunchedEffect(selectedPhotoUri) {
        val uri = selectedPhotoUri
        draftPhotoBitmap = if (uri != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(resolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val rw = info.size.width.coerceAtLeast(1)
                            val rh = info.size.height.coerceAtLeast(1)
                            if (rw > 1080 || rh > 720) {
                                val ratio = minOf(1080f / rw, 720f / rh)
                                decoder.setTargetSize(
                                    (rw * ratio).toInt().coerceAtLeast(1),
                                    (rh * ratio).toInt().coerceAtLeast(1)
                                )
                            }
                        }
                    } else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        var sample = 1
                        while ((bounds.outWidth / sample) > 1080 || (bounds.outHeight / sample) > 720) {
                            sample *= 2
                        }
                        val opts = BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    }
                }.getOrNull()
            }
        } else {
            null
        }
    }

    fun seedDraftFromActiveTheme(nameOverride: String? = null) {
        customName = nameOverride ?: "${activeTheme.name} Custom"
        draftStyle = activeTheme.keyStyle
        draftTransparency = activeTheme.transparency
        draftBorders = activeTheme.showKeyBorders
        draftFont = activeTheme.fontName ?: FontOption.DEFAULT.id
        draftCustomFontPath = activeTheme.customFontPath
        draftIsGradient = activeTheme.type == ThemeType.GRADIENT
        draftBgColor = activeTheme.backgroundColor
        draftBgSecondaryColor = activeTheme.backgroundSecondaryColor
        draftKeyBgColor = activeTheme.keyBackgroundColor
        draftFuncBgColor = activeTheme.functionalKeyBackgroundColor
        draftKeyTextColor = activeTheme.keyTextColor
        draftAccentColor = activeTheme.accentColor
        activeColorSlot = ThemeColorSlot.BACKGROUND
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            seedDraftFromActiveTheme("Photo Theme")
            draftTransparency = 0.52f
            draftBorders = true
            draftIsGradient = false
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

    val fontLibraryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = themeRepository.importCustomFont(uri)
                res.onSuccess { relPath ->
                    settingsRepository.update {
                        it.copy(
                            appearance = it.appearance.copy(
                                overrideFontName = FontOption.CUSTOM.id,
                                overrideCustomFontPath = relPath
                            )
                        )
                    }
                    onShowMessage("Font imported & applied to keyboard")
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
                OutlinedTextField(
                    value = studioTestText,
                    onValueChange = { studioTestText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Test Keyboard Live") },
                    placeholder = { Text("Tap here to test sizing, popups, swipe & gradient...") },
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
                InteractiveKeyboardPreview(
                    theme = activeTheme,
                    fontStyle = settings.toolbar.activeFontStyle,
                    languageLabel = settings.activeLanguage.displayLabel,
                    overrideFontName = settings.appearance.overrideFontName,
                    overrideTypeface = resolvedTypeface,
                    backgroundBitmap = activeThemePhotoBitmap,
                    keyGapScale = settings.typing.keyGapScale,
                    toolbarPrefs = settings.toolbar,
                    typingPrefs = settings.typing
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { photoPicker.launch("image/*") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(AppIcons.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo Theme", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            selectedPhotoUri = null
                            seedDraftFromActiveTheme()
                            showCustomizerSheet = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(AppIcons.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Colors & Style", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        subtitle = "Previewing ${UnicodeFontStyler.transformText("Mykeyboard", settings.toolbar.activeFontStyle)}"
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
                            icon = AppIcons.Palette,
                            title = "No themes available",
                            description = "Create a custom photo theme or customize the default dark palette.",
                            actionLabel = "Create Photo Theme",
                            onActionClick = { photoPicker.launch("image/*") }
                        )
                    } else {
                        themes.forEach { theme ->
                            val isSelected = theme.id == activeTheme.id
                            val cardPhotoPath = remember(theme.backgroundPath, theme.type) {
                                if (theme.type == ThemeType.CUSTOM_PHOTO) {
                                    themeRepository.resolveBackgroundPath(theme.backgroundPath)
                                } else {
                                    null
                                }
                            }
                            var cardPhotoBitmap by remember(cardPhotoPath) { mutableStateOf<Bitmap?>(null) }
                            LaunchedEffect(cardPhotoPath) {
                                cardPhotoBitmap = if (cardPhotoPath != null) {
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            val opts = BitmapFactory.Options().apply {
                                                inSampleSize = 4
                                                inPreferredConfig = Bitmap.Config.RGB_565
                                            }
                                            BitmapFactory.decodeFile(cardPhotoPath, opts)
                                        }.getOrNull()
                                    }
                                } else {
                                    null
                                }
                            }
                            ThemeGalleryCard(
                                theme = theme,
                                backgroundBitmap = cardPhotoBitmap,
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

                        ExpressiveSwitchRow(
                            title = "Top Bar Gradient",
                            subtitle = "Blend custom or theme colors as a smooth gradient across the top toolbar",
                            checked = settings.toolbar.toolbarGradientEnabled,
                            onCheckedChange = { enabled ->
                                settingsRepository.update {
                                    it.copy(toolbar = it.toolbar.copy(toolbarGradientEnabled = enabled))
                                }
                            }
                        )

                        if (settings.toolbar.toolbarGradientEnabled) {
                            val effectiveStart = settings.toolbar.toolbarGradientStartColor ?: activeTheme.backgroundColor
                            val effectiveEnd = settings.toolbar.toolbarGradientEndColor ?: activeTheme.backgroundSecondaryColor

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(Color(effectiveStart), Color(effectiveEnd))
                                        )
                                    ),
                                color = Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "⊞   😀   GIF   📋   🎙",
                                        color = Color(activeTheme.keyTextColor),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    StatusPillBadge(
                                        label = if (settings.toolbar.toolbarGradientStartColor != null || settings.toolbar.toolbarGradientEndColor != null) {
                                            "Custom Gradient"
                                        } else {
                                            "Theme Blend"
                                        },
                                        active = true
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !gradientSlotIsEnd,
                                    onClick = { gradientSlotIsEnd = false },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .background(Color(effectiveStart), CircleShape)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                    },
                                    label = { Text("Start Color") },
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                )
                                FilterChip(
                                    selected = gradientSlotIsEnd,
                                    onClick = { gradientSlotIsEnd = true },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .background(Color(effectiveEnd), CircleShape)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                    },
                                    label = { Text("End Color") },
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                )
                            }

                            val presetGradients = listOf(
                                Triple("Blush → Mauve", 0xFF2D1924.toInt(), 0xFF6B2D5C.toInt()),
                                Triple("Midnight → Indigo", 0xFF121622.toInt(), 0xFF2B3568.toInt()),
                                Triple("Cyber Cyan → Pink", 0xFF0A3242.toInt(), 0xFF681E4C.toInt()),
                                Triple("Emerald → Teal", 0xFF0E2F26.toInt(), 0xFF155E63.toInt()),
                                Triple("Sunset Ember", 0xFF3A1818.toInt(), 0xFF8C3B2B.toInt())
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                presetGradients.forEach { (presetName, pStart, pEnd) ->
                                    FilterChip(
                                        selected = settings.toolbar.toolbarGradientStartColor == pStart &&
                                            settings.toolbar.toolbarGradientEndColor == pEnd,
                                        onClick = {
                                            settingsRepository.update {
                                                it.copy(
                                                    toolbar = it.toolbar.copy(
                                                        toolbarGradientStartColor = pStart,
                                                        toolbarGradientEndColor = pEnd
                                                    )
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.horizontalGradient(listOf(Color(pStart), Color(pEnd)))
                                                    )
                                            )
                                        },
                                        label = { Text(presetName) },
                                        modifier = Modifier.heightIn(min = 42.dp)
                                    )
                                }
                                if (settings.toolbar.toolbarGradientStartColor != null || settings.toolbar.toolbarGradientEndColor != null) {
                                    TextButton(
                                        onClick = {
                                            settingsRepository.update {
                                                it.copy(
                                                    toolbar = it.toolbar.copy(
                                                        toolbarGradientStartColor = null,
                                                        toolbarGradientEndColor = null
                                                    )
                                                )
                                            }
                                            onShowMessage("Top bar gradient reset to theme colors")
                                        },
                                        modifier = Modifier.heightIn(min = 42.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Theme Default")
                                    }
                                }
                            }

                            val editingArgb = if (gradientSlotIsEnd) effectiveEnd else effectiveStart
                            val curR = (editingArgb ushr 16) and 0xFF
                            val curG = (editingArgb ushr 8) and 0xFF
                            val curB = editingArgb and 0xFF
                            fun updateEditingChannel(newColor: Int) {
                                settingsRepository.update { cur ->
                                    val nextToolbar = if (gradientSlotIsEnd) {
                                        cur.toolbar.copy(toolbarGradientEndColor = newColor)
                                    } else {
                                        cur.toolbar.copy(toolbarGradientStartColor = newColor)
                                    }
                                    cur.copy(toolbar = nextToolbar)
                                }
                            }
                            Text(
                                text = if (gradientSlotIsEnd) "End Color RGB Sliders" else "Start Color RGB Sliders",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            RgbChannelSliderRow(
                                label = "R",
                                value = curR,
                                trackColor = Color(0xFFEF5350),
                                onValueChange = { r ->
                                    updateEditingChannel((0xFF shl 24) or (r shl 16) or (curG shl 8) or curB)
                                }
                            )
                            RgbChannelSliderRow(
                                label = "G",
                                value = curG,
                                trackColor = Color(0xFF66BB6A),
                                onValueChange = { g ->
                                    updateEditingChannel((0xFF shl 24) or (curR shl 16) or (g shl 8) or curB)
                                }
                            )
                            RgbChannelSliderRow(
                                label = "B",
                                value = curB,
                                trackColor = Color(0xFF42A5F5),
                                onValueChange = { b ->
                                    updateEditingChannel((0xFF shl 24) or (curR shl 16) or (curG shl 8) or b)
                                }
                            )
                        }

                        // Top bar background opacity (range selector) — applies to Row 1 + Row 2 background
                        ExpressiveSliderRow(
                            title = "Top Bar Background Opacity",
                            subtitle = "Make the top bar background more transparent or solid",
                            valueLabel = "${(settings.toolbar.toolbarBackgroundOpacity * 100).roundToInt()}%",
                            value = settings.toolbar.toolbarBackgroundOpacity,
                            range = 0.25f..1.0f,
                            onValueChange = { opacity ->
                                settingsRepository.update {
                                    it.copy(toolbar = it.toolbar.copy(toolbarBackgroundOpacity = opacity))
                                }
                            }
                        )
                        val opacityPreviewStart = withAlpha(
                            settings.toolbar.toolbarGradientStartColor ?: activeTheme.backgroundColor,
                            settings.toolbar.toolbarBackgroundOpacity
                        )
                        val opacityPreviewEnd = withAlpha(
                            settings.toolbar.toolbarGradientEndColor ?: activeTheme.backgroundSecondaryColor,
                            settings.toolbar.toolbarBackgroundOpacity
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(opacityPreviewStart), Color(opacityPreviewEnd))
                                    )
                                ),
                            color = Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🖊️   😀   GIF   📋",
                                    color = Color(activeTheme.keyTextColor),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                StatusPillBadge(
                                    label = "${(settings.toolbar.toolbarBackgroundOpacity * 100).roundToInt()}% Opacity",
                                    active = settings.toolbar.toolbarBackgroundOpacity < 0.999f
                                )
                            }
                        }

                        // Independent Suggested Words color selector distinct from Top Bar background
                        val previewBarBgStart = settings.toolbar.toolbarGradientStartColor ?: activeTheme.backgroundColor
                        val previewBarBgEnd = settings.toolbar.toolbarGradientEndColor ?: activeTheme.backgroundSecondaryColor
                        val activeSugWordColor = settings.toolbar.suggestionTextColor ?: activeTheme.accentColor
                        Text(
                            text = "Suggested Words Color (Distinct from Top Bar)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.horizontalGradient(listOf(Color(previewBarBgStart), Color(previewBarBgEnd)))),
                            color = Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("hello", "world", "mykeyboard").forEachIndexed { idx, w ->
                                    Text(
                                        text = w,
                                        color = Color(activeSugWordColor),
                                        style = if (idx == 0) {
                                            MaterialTheme.typography.titleSmall
                                        } else {
                                            MaterialTheme.typography.bodyMedium
                                        }
                                    )
                                }
                            }
                        }
                        val suggestionColorSwatches = listOf(
                            "Auto Contrast" to null,
                            "Cream White" to 0xFFFFF8F0.toInt(),
                            "Soft Gold" to 0xFFFFD54F.toInt(),
                            "Mint Cyan" to 0xFF64FFDA.toInt(),
                            "Blush Pink" to 0xFFFF80AB.toInt(),
                            "Ink Dark" to 0xFF141824.toInt()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            suggestionColorSwatches.forEach { (label, argb) ->
                                FilterChip(
                                    selected = settings.toolbar.suggestionTextColor == argb,
                                    onClick = {
                                        settingsRepository.update { cur ->
                                            cur.copy(toolbar = cur.toolbar.copy(suggestionTextColor = argb))
                                        }
                                    },
                                    leadingIcon = {
                                        if (argb != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .background(Color(argb), CircleShape)
                                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                            )
                                        }
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.heightIn(min = 42.dp)
                                )
                            }
                        }

                        // Top bar tool-label text color (independent of background)
                        Text(
                            text = "Top Bar Text Color",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val effectiveTopBarTextColor = settings.toolbar.topBarTextColor
                            ?: activeTheme.keyTextColor
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(withAlpha(previewBarBgStart, settings.toolbar.toolbarBackgroundOpacity)),
                                            Color(withAlpha(previewBarBgEnd, settings.toolbar.toolbarBackgroundOpacity))
                                        )
                                    )
                                ),
                            color = Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Aa   😀   GIF   📋   🖊️",
                                    color = Color(effectiveTopBarTextColor),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                StatusPillBadge(
                                    label = if (settings.toolbar.topBarTextColor != null) "Custom" else "Theme",
                                    active = settings.toolbar.topBarTextColor != null
                                )
                            }
                        }
                        val topBarTextColorSwatches = listOf(
                            "Auto (Theme)" to null,
                            "Pure White" to 0xFFFFFFFF.toInt(),
                            "Soft Cream" to 0xFFFFF8E7.toInt(),
                            "Gold" to 0xFFFFD54F.toInt(),
                            "Mint" to 0xFF64FFDA.toInt(),
                            "Sky Blue" to 0xFF64B5F6.toInt(),
                            "Lavender" to 0xFFB39DDB.toInt(),
                            "Coral" to 0xFFFF8A65.toInt(),
                            "Ink Black" to 0xFF101418.toInt()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            topBarTextColorSwatches.forEach { (label, argb) ->
                                FilterChip(
                                    selected = settings.toolbar.topBarTextColor == argb,
                                    onClick = {
                                        settingsRepository.update { cur ->
                                            cur.copy(toolbar = cur.toolbar.copy(topBarTextColor = argb))
                                        }
                                    },
                                    leadingIcon = {
                                        if (argb != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .background(Color(argb), CircleShape)
                                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                            )
                                        }
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.heightIn(min = 42.dp)
                                )
                            }
                        }
                        val topBarTextR = (effectiveTopBarTextColor ushr 16) and 0xFF
                        val topBarTextG = (effectiveTopBarTextColor ushr 8) and 0xFF
                        val topBarTextB = effectiveTopBarTextColor and 0xFF
                        Text(
                            text = "Top Bar Text RGB Sliders",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        RgbChannelSliderRow(
                            label = "R",
                            value = topBarTextR,
                            trackColor = Color(0xFFEF5350),
                            onValueChange = { r ->
                                settingsRepository.update { cur ->
                                    cur.copy(
                                        toolbar = cur.toolbar.copy(
                                            topBarTextColor = (0xFF shl 24) or (r shl 16) or (topBarTextG shl 8) or topBarTextB
                                        )
                                    )
                                }
                            }
                        )
                        RgbChannelSliderRow(
                            label = "G",
                            value = topBarTextG,
                            trackColor = Color(0xFF66BB6A),
                            onValueChange = { g ->
                                settingsRepository.update { cur ->
                                    cur.copy(
                                        toolbar = cur.toolbar.copy(
                                            topBarTextColor = (0xFF shl 24) or (topBarTextR shl 16) or (g shl 8) or topBarTextB
                                        )
                                    )
                                }
                            }
                        )
                        RgbChannelSliderRow(
                            label = "B",
                            value = topBarTextB,
                            trackColor = Color(0xFF42A5F5),
                            onValueChange = { b ->
                                settingsRepository.update { cur ->
                                    cur.copy(
                                        toolbar = cur.toolbar.copy(
                                            topBarTextColor = (0xFF shl 24) or (topBarTextR shl 16) or (topBarTextG shl 8) or b
                                        )
                                    )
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
                                        Icon(AppIcons.ArrowUpward, contentDescription = "Move ${tool.shortTitle} up")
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
                                        Icon(AppIcons.ArrowDownward, contentDescription = "Move ${tool.shortTitle} down")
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
                                        "Mykeyboard 2026 — Quick brown fox",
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
                            title = "Keyboard Typeface & Font Files",
                            subtitle = "Pick a built-in typeface or import multiple .TTF / .OTF files"
                        )

                        val previewSampleFontFamily = remember(resolvedTypeface, settings.appearance.overrideFontName, activeTheme.fontName) {
                            if (resolvedTypeface != null) {
                                FontFamily(resolvedTypeface)
                            } else {
                                when (settings.appearance.overrideFontName ?: activeTheme.fontName) {
                                    FontOption.SERIF.id -> FontFamily.Serif
                                    FontOption.MONOSPACE.id -> FontFamily.Monospace
                                    else -> FontFamily.SansSerif
                                }
                            }
                        }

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
                                    text = "LIVE TYPEFACE PREVIEW",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Mykeyboard • Abcdefg 0123456789",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = previewSampleFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = settings.appearance.overrideFontName == null,
                                onClick = {
                                    settingsRepository.update {
                                        it.copy(
                                            appearance = it.appearance.copy(
                                                overrideFontName = null,
                                                overrideCustomFontPath = null
                                            )
                                        )
                                    }
                                },
                                label = { Text("Theme Default") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            listOf(
                                FontOption.DEFAULT,
                                FontOption.MEDIUM,
                                FontOption.SERIF,
                                FontOption.MONOSPACE
                            ).forEach { opt ->
                                val selected = settings.appearance.overrideFontName == opt.id
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        settingsRepository.update {
                                            it.copy(
                                                appearance = it.appearance.copy(
                                                    overrideFontName = opt.id,
                                                    overrideCustomFontPath = null
                                                )
                                            )
                                        }
                                    },
                                    label = { Text(opt.displayName) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                fontLibraryPicker.launch(
                                    arrayOf(
                                        "font/ttf",
                                        "font/otf",
                                        "application/x-font-ttf",
                                        "application/x-font-opentype",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Custom Font File (.TTF / .OTF)")
                        }

                        if (customFonts.isNotEmpty()) {
                            Text(
                                text = "Imported Font Files (${customFonts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            customFonts.forEach { fontItem ->
                                val isActiveFont =
                                    settings.appearance.overrideFontName == FontOption.CUSTOM.id &&
                                        settings.appearance.overrideCustomFontPath == fontItem.relativePath
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isActiveFont) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            settingsRepository.update {
                                                it.copy(
                                                    appearance = it.appearance.copy(
                                                        overrideFontName = FontOption.CUSTOM.id,
                                                        overrideCustomFontPath = fontItem.relativePath
                                                    )
                                                )
                                            }
                                            onShowMessage("Applied ${fontItem.displayName}")
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .padding(start = 14.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = fontItem.displayName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (isActiveFont) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isActiveFont) {
                                            StatusPillBadge(label = "Active", active = true)
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    themeRepository.deleteCustomFont(fontItem.relativePath)
                                                    if (isActiveFont) {
                                                        settingsRepository.update {
                                                            it.copy(
                                                                appearance = it.appearance.copy(
                                                                    overrideFontName = null,
                                                                    overrideCustomFontPath = null
                                                                )
                                                            )
                                                        }
                                                    }
                                                    onShowMessage("Deleted ${fontItem.displayName}")
                                                }
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete ${fontItem.displayName}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AppearanceSection.SIZING -> {
                    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        SectionHeader(
                            title = "Keys, Popups & Board Geometry",
                            subtitle = "Scale key labels, board height, spacing, bottom padding, and popups"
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
                            subtitle = "Height of the keyboard itself",
                            valueLabel = "${(settings.typing.keyboardHeightScale * 100).roundToInt()}%",
                            value = settings.typing.keyboardHeightScale,
                            range = 0.50f..1.45f,
                            onValueChange = { heightScale ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(keyboardHeightScale = heightScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Bottom Padding / Space",
                            subtitle = "Add ergonomic space between keyboard bottom and screen bottom",
                            valueLabel = "${settings.typing.keyboardBottomPaddingDp.roundToInt()} dp",
                            value = settings.typing.keyboardBottomPaddingDp,
                            range = 0f..48f,
                            onValueChange = { bottomDp ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(keyboardBottomPaddingDp = bottomDp)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Feature Hub Height",
                            subtitle = "Height of the Feature Hub / productivity panel",
                            valueLabel = "${(settings.typing.featureHubHeightScale * 100).roundToInt()}%",
                            value = settings.typing.featureHubHeightScale,
                            range = 0.50f..1.45f,
                            onValueChange = { hubScale ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(featureHubHeightScale = hubScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Number Pad Height",
                            subtitle = "Height of the number pad (numpad) keyboard",
                            valueLabel = "${(settings.typing.numpadHeightScale * 100).roundToInt()}%",
                            value = settings.typing.numpadHeightScale,
                            range = 0.50f..1.45f,
                            onValueChange = { npScale ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(numpadHeightScale = npScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Key Spacing / Gap",
                            subtitle = "Adjust space between keys and rows across QWERTY, ?123, and =\\<",
                            valueLabel = "${(settings.typing.keyGapScale * 100).roundToInt()}%",
                            value = settings.typing.keyGapScale,
                            range = 0.35f..2.20f,
                            onValueChange = { gapScale ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(keyGapScale = gapScale)) }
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
                        ExpressiveSliderRow(
                            title = "Key Popup Size",
                            subtitle = "Scale the popup bubble & letter when pressing a key",
                            valueLabel = "${(settings.typing.keyPopupSizeScale * 100).roundToInt()}%",
                            value = settings.typing.keyPopupSizeScale,
                            range = 0.80f..2.00f,
                            onValueChange = { popupScale ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(keyPopupSizeScale = popupScale)) }
                            }
                        )
                        if (settings.typing.showKeyPreviewPopup) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val boxW = (42f * settings.typing.keyPopupSizeScale).dp
                                    val boxH = (52f * settings.typing.keyPopupSizeScale).dp
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = androidx.compose.ui.graphics.Color(activeTheme.keyPressedColor),
                                        modifier = Modifier.size(width = boxW, height = boxH)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "A",
                                                fontSize = (21f * settings.typing.keyPopupSizeScale).sp,
                                                color = androidx.compose.ui.graphics.Color(activeTheme.keyTextColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        ExpressiveSwitchRow(
                            title = "Swipe Typing (Glide)",
                            subtitle = "Glide across letters in a single stroke to insert words offline",
                            checked = settings.typing.swipeTypingEnabled,
                            onCheckedChange = { enabled ->
                                settingsRepository.update { it.copy(typing = it.typing.copy(swipeTypingEnabled = enabled)) }
                            }
                        )
                    }

                    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        SectionHeader(
                            title = "Top Bar, Suggestions & Emoji Size",
                            subtitle = "Control bar height, suggestion word size, emoji size & number rows"
                        )
                        ExpressiveSliderRow(
                            title = "Top Bar Height (Row 1)",
                            subtitle = "Adjust height of the keyboard top toolbar (tools & suggestions row)",
                            valueLabel = "${(settings.toolbar.toolbarSizeScale * 100).roundToInt()}%",
                            value = settings.toolbar.toolbarSizeScale,
                            range = 0.85f..1.45f,
                            onValueChange = { barScale ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(toolbarSizeScale = barScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Second Bar Height (Row 2)",
                            subtitle = "Adjust height of the emoji & number bar separately from Row 1",
                            valueLabel = "${(settings.toolbar.secondBarHeightScale * 100).roundToInt()}%",
                            value = settings.toolbar.secondBarHeightScale,
                            range = 0.70f..1.50f,
                            onValueChange = { secondScale ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(secondBarHeightScale = secondScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Second Bar Number Text Size",
                            subtitle = "Increase / decrease 1–0 digit text size on Page 2 of the second bar",
                            valueLabel = "${(settings.toolbar.secondBarNumberTextScale * 100).roundToInt()}%",
                            value = settings.toolbar.secondBarNumberTextScale,
                            range = 0.70f..1.40f,
                            onValueChange = { textScale ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(secondBarNumberTextScale = textScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Second Bar Number Button Size",
                            subtitle = "Scale 1–0 number buttons (auto-clamped so they never exceed the second bar height)",
                            valueLabel = "${(settings.toolbar.secondBarNumberButtonScale * 100).roundToInt()}%",
                            value = settings.toolbar.secondBarNumberButtonScale,
                            range = 0.70f..1.40f,
                            onValueChange = { btnScale ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(secondBarNumberButtonScale = btnScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Top Bar Element Size",
                            subtitle = "Adjust size of top bar icons & buttons",
                            valueLabel = "${(settings.toolbar.toolbarItemScale * 100).roundToInt()}%",
                            value = settings.toolbar.toolbarItemScale,
                            range = 0.80f..1.45f,
                            onValueChange = { itemScale ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(toolbarItemScale = itemScale)) }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Suggestion Word Size",
                            subtitle = "Adjust text size of suggested & next-word chips in top bar",
                            valueLabel = "${(settings.toolbar.suggestionSizeScale * 100).roundToInt()}%",
                            value = settings.toolbar.suggestionSizeScale,
                            range = 0.80f..1.55f,
                            onValueChange = { sugScale ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(suggestionSizeScale = sugScale)) }
                            }
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((44f * settings.toolbar.toolbarSizeScale).dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((44f * settings.toolbar.toolbarSizeScale).dp)
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val barSp = (13f * settings.toolbar.toolbarItemScale).sp
                                listOf("⊞", "😀", "📋", "🎙").forEach { icon ->
                                    Text(text = icon, fontSize = barSp)
                                }
                            }
                        }
                        ExpressiveSliderRow(
                            title = "Emoji Grid Size",
                            subtitle = "Adjust emoji size in the Emoji picker & quick strip",
                            valueLabel = "${(settings.toolbar.emojiSizeScale * 100).roundToInt()}%",
                            value = settings.toolbar.emojiSizeScale,
                            range = 0.85f..1.60f,
                            onValueChange = { emojiScale ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(emojiSizeScale = emojiScale)) }
                            }
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val previewSp = (26f * settings.toolbar.emojiSizeScale).sp
                                listOf("😀", "😂", "❤️", "👍", "🙏").forEach { glyph ->
                                    Text(text = glyph, fontSize = previewSp)
                                }
                            }
                        }
                        ExpressiveSwitchRow(
                            title = "Second Emoji & Number Bar",
                            subtitle = "Enable 2-page bar above keys (Page 1: Recent emojis, Page 2: 1–0 numbers)",
                            checked = settings.toolbar.showEmojiStrip,
                            onCheckedChange = { enabled ->
                                settingsRepository.update { it.copy(toolbar = it.toolbar.copy(showEmojiStrip = enabled)) }
                            }
                        )
                        Text(
                            text = "Second Bar Emoji Order",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        // Segmented toggle: LEFT = Recent (default), RIGHT = Most Used.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val segmentShape = RoundedCornerShape(10.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(segmentShape)
                                    .background(
                                        if (!settings.toolbar.secondBarEmojiFrequent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .clickable {
                                        settingsRepository.update {
                                            it.copy(toolbar = it.toolbar.copy(secondBarEmojiFrequent = false))
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Recent",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (!settings.toolbar.secondBarEmojiFrequent) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(segmentShape)
                                    .background(
                                        if (settings.toolbar.secondBarEmojiFrequent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .clickable {
                                        settingsRepository.update {
                                            it.copy(toolbar = it.toolbar.copy(secondBarEmojiFrequent = true))
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Most Used",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (settings.toolbar.secondBarEmojiFrequent) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        Text(
                            text = "Voice Input Bar",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val voicePresets = listOf(
                                "Teal" to 0xFF1B4D45.toInt(),
                                "Green" to 0xFF166534.toInt(),
                                "Blue" to 0xFF1E40AF.toInt(),
                                "Indigo" to 0xFF3730A3.toInt(),
                                "Purple" to 0xFF6B21A8.toInt(),
                                "Rose" to 0xFF9F1239.toInt(),
                                "Orange" to 0xFF9A3412.toInt(),
                                "Graphite" to 0xFF27272A.toInt(),
                                "Black" to 0xFF101012.toInt(),
                                "Crimson" to 0xFF7F1D1D.toInt()
                            )
                            voicePresets.forEach { (name, argb) ->
                                FilterChip(
                                    selected = settings.typing.voiceBarColor == argb,
                                    onClick = {
                                        settingsRepository.update {
                                            it.copy(typing = it.typing.copy(voiceBarColor = argb))
                                        }
                                    },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .background(
                                                    color = androidx.compose.ui.graphics.Color(argb),
                                                    shape = RoundedCornerShape(50)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.outline,
                                                    shape = RoundedCornerShape(50)
                                                )
                                        )
                                    },
                                    label = { Text(name) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        ExpressiveSwitchRow(
                            title = "Voice Bar Gradient",
                            subtitle = "Blend the voice color into a darker gradient",
                            checked = settings.typing.voiceBarGradient,
                            onCheckedChange = { enabled ->
                                settingsRepository.update {
                                    it.copy(typing = it.typing.copy(voiceBarGradient = enabled))
                                }
                            }
                        )
                        ExpressiveSliderRow(
                            title = "Voice Bar Text Size",
                            subtitle = "Scale the Listening text and language chip",
                            valueLabel = "${(settings.typing.voiceBarTextScale * 100).roundToInt()}%",
                            value = settings.typing.voiceBarTextScale,
                            range = 0.80f..1.60f,
                            onValueChange = { scale ->
                                settingsRepository.update {
                                    it.copy(typing = it.typing.copy(voiceBarTextScale = scale))
                                }
                            }
                        )
                    }
                }
            }
        }
    )

    if (showCustomizerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val previewTypeface = remember(draftFont, draftCustomFontPath) {
            val abs = if (draftFont == FontOption.CUSTOM.id) themeRepository.resolveFontPath(draftCustomFontPath) else null
            if (abs != null) runCatching { Typeface.createFromFile(abs) }.getOrNull() else null
        }
        val previewType = when {
            selectedPhotoUri != null -> ThemeType.CUSTOM_PHOTO
            draftIsGradient -> ThemeType.GRADIENT
            activeTheme.type == ThemeType.NEON -> ThemeType.NEON
            activeTheme.type == ThemeType.RGB -> ThemeType.RGB
            else -> ThemeType.DARK
        }
        val previewTheme = remember(
            activeTheme,
            customName,
            draftStyle,
            draftTransparency,
            draftBorders,
            draftFont,
            draftCustomFontPath,
            draftIsGradient,
            draftBgColor,
            draftBgSecondaryColor,
            draftKeyBgColor,
            draftFuncBgColor,
            draftKeyTextColor,
            draftAccentColor,
            previewType
        ) {
            activeTheme.copy(
                name = customName.ifBlank { "Custom Theme" },
                type = previewType,
                keyStyle = draftStyle,
                transparency = draftTransparency,
                showKeyBorders = draftBorders,
                fontName = draftFont,
                customFontPath = draftCustomFontPath,
                backgroundColor = draftBgColor,
                backgroundSecondaryColor = if (draftIsGradient) draftBgSecondaryColor else draftBgColor,
                keyBackgroundColor = draftKeyBgColor,
                functionalKeyBackgroundColor = draftFuncBgColor,
                keyPressedColor = blendColorsArgb(draftKeyBgColor, draftAccentColor, 0.35f),
                keyTextColor = draftKeyTextColor,
                functionalKeyTextColor = blendColorsArgb(draftKeyTextColor, draftFuncBgColor, 0.22f),
                accentColor = draftAccentColor,
                keyBorderColor = (draftKeyTextColor and 0x00FFFFFF) or (0x44 shl 24)
            )
        }

        ModalBottomSheet(
            onDismissRequest = { if (!isImporting) showCustomizerSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                // Pinned real-time keyboard preview so users see color & style changes live while editing
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(
                        title = if (selectedPhotoUri != null) "Create Photo Theme" else "Theme & Color Studio",
                        subtitle = "Live real-time preview as you pick colors or enter RGB values"
                    )
                    InteractiveKeyboardPreview(
                        theme = previewTheme,
                        fontStyle = settings.toolbar.activeFontStyle,
                        languageLabel = settings.activeLanguage.displayLabel,
                        overrideTypeface = previewTypeface,
                        backgroundBitmap = if (selectedPhotoUri != null) draftPhotoBitmap else null,
                        keyGapScale = settings.typing.keyGapScale,
                        toolbarPrefs = settings.toolbar,
                        typingPrefs = settings.typing
                    )
                    if (selectedPhotoUri != null) {
                        OutlinedButton(
                            onClick = { photoPicker.launch("image/*") },
                            enabled = !isImporting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(AppIcons.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Choose Different Photo")
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Theme Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    KeyboardColorStudioCard(
                        selectedSlot = activeColorSlot,
                        onSelectSlot = { activeColorSlot = it },
                        isGradient = draftIsGradient,
                        onToggleGradient = { enabled ->
                            draftIsGradient = enabled
                            if (!enabled && activeColorSlot == ThemeColorSlot.BG_SECONDARY) {
                                activeColorSlot = ThemeColorSlot.BACKGROUND
                            }
                        },
                        bgColor = draftBgColor,
                        bgSecondaryColor = draftBgSecondaryColor,
                        keyBgColor = draftKeyBgColor,
                        funcBgColor = draftFuncBgColor,
                        keyTextColor = draftKeyTextColor,
                        accentColor = draftAccentColor,
                        onColorChanged = { slot, argb ->
                            when (slot) {
                                ThemeColorSlot.BACKGROUND -> draftBgColor = argb
                                ThemeColorSlot.BG_SECONDARY -> draftBgSecondaryColor = argb
                                ThemeColorSlot.KEY_BG -> draftKeyBgColor = argb
                                ThemeColorSlot.FUNC_BG -> draftFuncBgColor = argb
                                ThemeColorSlot.KEY_TEXT -> draftKeyTextColor = argb
                                ThemeColorSlot.ACCENT -> draftAccentColor = argb
                            }
                        }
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
                                onClick = {
                                    draftFont = opt.id
                                    draftCustomFontPath = null
                                },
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
                                        ).mapCatching { created ->
                                            val merged = created.copy(
                                                backgroundColor = draftBgColor,
                                                backgroundSecondaryColor = if (draftIsGradient) draftBgSecondaryColor else draftBgColor,
                                                keyBackgroundColor = draftKeyBgColor,
                                                functionalKeyBackgroundColor = draftFuncBgColor,
                                                keyPressedColor = previewTheme.keyPressedColor,
                                                keyTextColor = draftKeyTextColor,
                                                functionalKeyTextColor = previewTheme.functionalKeyTextColor,
                                                accentColor = draftAccentColor,
                                                keyBorderColor = previewTheme.keyBorderColor
                                            )
                                            themeRepository.saveCustomTheme(merged).getOrThrow()
                                        }
                                    } else {
                                        val derived = previewTheme.copy(
                                            id = "custom_${UUID.randomUUID()}",
                                            name = customName.trim().ifEmpty { "Custom Theme" },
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
}

@Composable
private fun ThemeGalleryCard(
    theme: ThemeConfig,
    backgroundBitmap: Bitmap? = null,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    ExpressiveChoiceCard(
        selected = isSelected,
        onClick = onSelect,
        stateLabel = if (isSelected) "Active theme" else "Inactive theme"
    ) {
        InteractiveKeyboardPreview(
            theme = theme,
            backgroundBitmap = backgroundBitmap,
            height = 84.dp
        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyboardColorStudioCard(
    selectedSlot: ThemeColorSlot,
    onSelectSlot: (ThemeColorSlot) -> Unit,
    isGradient: Boolean,
    onToggleGradient: (Boolean) -> Unit,
    bgColor: Int,
    bgSecondaryColor: Int,
    keyBgColor: Int,
    funcBgColor: Int,
    keyTextColor: Int,
    accentColor: Int,
    onColorChanged: (ThemeColorSlot, Int) -> Unit
) {
    val activeArgb = when (selectedSlot) {
        ThemeColorSlot.BACKGROUND -> bgColor
        ThemeColorSlot.BG_SECONDARY -> bgSecondaryColor
        ThemeColorSlot.KEY_BG -> keyBgColor
        ThemeColorSlot.FUNC_BG -> funcBgColor
        ThemeColorSlot.KEY_TEXT -> keyTextColor
        ThemeColorSlot.ACCENT -> accentColor
    }

    val rVal = (activeArgb ushr 16) and 0xFF
    val gVal = (activeArgb ushr 8) and 0xFF
    val bVal = activeArgb and 0xFF

    var hsv by remember(selectedSlot) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(activeArgb, arr)
        mutableStateOf(arr)
    }

    var rInput by remember(selectedSlot, rVal) { mutableStateOf(rVal.toString()) }
    var gInput by remember(selectedSlot, gVal) { mutableStateOf(gVal.toString()) }
    var bInput by remember(selectedSlot, bVal) { mutableStateOf(bVal.toString()) }
    var hexInput by remember(selectedSlot, activeArgb) {
        mutableStateOf(String.format("#%06X", activeArgb and 0x00FFFFFF))
    }

    fun emitRgb(r: Int, g: Int, b: Int) {
        val cr = r.coerceIn(0, 255)
        val cg = g.coerceIn(0, 255)
        val cb = b.coerceIn(0, 255)
        val argb = (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
        val nextHsv = FloatArray(3)
        android.graphics.Color.colorToHSV(argb, nextHsv)
        hsv = nextHsv
        onColorChanged(selectedSlot, argb)
    }

    fun emitHsv(h: Float, s: Float, v: Float) {
        val next = floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
        hsv = next
        val argb = android.graphics.Color.HSVToColor(0xFF, next)
        onColorChanged(selectedSlot, argb)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeader(
                title = "Custom Color Picker & RGB",
                subtitle = "Tap any slot and tune via Color Picker or exact R / G / B"
            )

            ExpressiveSwitchRow(
                title = "Gradient Keyboard Background",
                subtitle = "Blend Background into Gradient End across the keyboard",
                checked = isGradient,
                onCheckedChange = onToggleGradient
            )

            val slots = remember(isGradient) {
                if (isGradient) ThemeColorSlot.entries else ThemeColorSlot.entries.filterNot { it == ThemeColorSlot.BG_SECONDARY }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                slots.forEach { slot ->
                    val slotArgb = when (slot) {
                        ThemeColorSlot.BACKGROUND -> bgColor
                        ThemeColorSlot.BG_SECONDARY -> bgSecondaryColor
                        ThemeColorSlot.KEY_BG -> keyBgColor
                        ThemeColorSlot.FUNC_BG -> funcBgColor
                        ThemeColorSlot.KEY_TEXT -> keyTextColor
                        ThemeColorSlot.ACCENT -> accentColor
                    }
                    FilterChip(
                        selected = selectedSlot == slot,
                        onClick = { onSelectSlot(slot) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(Color(slotArgb), CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        },
                        label = { Text(slot.label) },
                        modifier = Modifier.heightIn(min = 44.dp)
                    )
                }
            }

            // 2D Saturation x Value Canvas
            val huePureColor = remember(hsv[0]) {
                Color(android.graphics.Color.HSVToColor(0xFF, floatArrayOf(hsv[0], 1f, 1f)))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .pointerInput(selectedSlot, hsv[0]) {
                            detectTapGestures { offset ->
                                val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val v = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                emitHsv(hsv[0], s, v)
                            }
                        }
                        .pointerInput(selectedSlot, hsv[0]) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val s = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val v = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                emitHsv(hsv[0], s, v)
                            }
                        }
                ) {
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, huePureColor)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = hsv[1].coerceIn(0f, 1f) * size.width
                    val cy = (1f - hsv[2].coerceIn(0f, 1f)) * size.height
                    drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.5.dp.toPx()))
                    drawCircle(color = Color.Black, radius = 10.5.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                }
            }

            // Rainbow Hue Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
            ) {
                val hueStops = remember {
                    listOf(
                        Color.Red,
                        Color.Yellow,
                        Color.Green,
                        Color.Cyan,
                        Color.Blue,
                        Color.Magenta,
                        Color.Red
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .pointerInput(selectedSlot) {
                            detectTapGestures { offset ->
                                val h = ((offset.x / size.width.toFloat()) * 360f).coerceIn(0f, 360f)
                                emitHsv(h, hsv[1], hsv[2])
                            }
                        }
                        .pointerInput(selectedSlot) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val h = ((change.position.x / size.width.toFloat()) * 360f).coerceIn(0f, 360f)
                                emitHsv(h, hsv[1], hsv[2])
                            }
                        }
                ) {
                    drawRect(brush = Brush.horizontalGradient(hueStops))
                    val hx = (hsv[0].coerceIn(0f, 360f) / 360f) * size.width
                    drawCircle(color = Color.White, radius = 10.dp.toPx(), center = Offset(hx, size.height / 2f), style = Stroke(width = 2.5.dp.toPx()))
                }
            }

            // Curated Expressive Quick Swatches
            val quickSwatches = remember {
                listOf(
                    0xFF0E1116.toInt(),
                    0xFF1E293B.toInt(),
                    0xFF2B193D.toInt(),
                    0xFF964B70.toInt(),
                    0xFFFBF0F4.toInt(),
                    0xFFFFFFFF.toInt(),
                    0xFF0EA5E9.toInt(),
                    0xFF10B981.toInt(),
                    0xFFF43F5E.toInt(),
                    0xFFF59E0B.toInt(),
                    0xFF8B5CF6.toInt(),
                    0xFFEC4899.toInt()
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickSwatches.forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(swatch))
                            .border(
                                width = if (swatch == activeArgb) 2.5.dp else 1.dp,
                                color = if (swatch == activeArgb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable {
                                val nextHsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(swatch, nextHsv)
                                hsv = nextHsv
                                onColorChanged(selectedSlot, swatch)
                            }
                    )
                }
            }

            // R / G / B Sliders (0..255)
            RgbChannelSliderRow(
                label = "R",
                value = rVal,
                trackColor = Color(0xFFEF4444),
                onValueChange = { nextR -> emitRgb(nextR, gVal, bVal) }
            )
            RgbChannelSliderRow(
                label = "G",
                value = gVal,
                trackColor = Color(0xFF22C55E),
                onValueChange = { nextG -> emitRgb(rVal, nextG, bVal) }
            )
            RgbChannelSliderRow(
                label = "B",
                value = bVal,
                trackColor = Color(0xFF3B82F6),
                onValueChange = { nextB -> emitRgb(rVal, gVal, nextB) }
            )

            // Exact Numeric RGB & Hex Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = rInput,
                    onValueChange = { txt ->
                        val cleaned = txt.filter { it.isDigit() }.take(3)
                        rInput = cleaned
                        cleaned.toIntOrNull()?.let { emitRgb(it.coerceIn(0, 255), gVal, bVal) }
                    },
                    label = { Text("R") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = gInput,
                    onValueChange = { txt ->
                        val cleaned = txt.filter { it.isDigit() }.take(3)
                        gInput = cleaned
                        cleaned.toIntOrNull()?.let { emitRgb(rVal, it.coerceIn(0, 255), bVal) }
                    },
                    label = { Text("G") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = bInput,
                    onValueChange = { txt ->
                        val cleaned = txt.filter { it.isDigit() }.take(3)
                        bInput = cleaned
                        cleaned.toIntOrNull()?.let { emitRgb(rVal, gVal, it.coerceIn(0, 255)) }
                    },
                    label = { Text("B") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { txt ->
                        hexInput = txt.take(7)
                        val clean = txt.removePrefix("#")
                        if (clean.length == 6) {
                            clean.toIntOrNull(16)?.let { rgb ->
                                val argb = (0xFF shl 24) or rgb
                                val nextHsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(argb, nextHsv)
                                hsv = nextHsv
                                onColorChanged(selectedSlot, argb)
                            }
                        }
                    },
                    label = { Text("Hex") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.45f)
                )
            }
        }
    }
}

@Composable
private fun RgbChannelSliderRow(
    label: String,
    value: Int,
    trackColor: Color,
    onValueChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelLarge,
            color = trackColor,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 24.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = trackColor,
                activeTrackColor = trackColor
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value.toString().padStart(3, ' '),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(30.dp)
        )
    }
}

private fun blendColorsArgb(c1: Int, c2: Int, ratio: Float): Int {
    val t = ratio.coerceIn(0f, 1f)
    val inv = 1f - t
    val a = (((c1 ushr 24) and 0xFF) * inv + ((c2 ushr 24) and 0xFF) * t).toInt().coerceIn(0, 255)
    val r = (((c1 ushr 16) and 0xFF) * inv + ((c2 ushr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
    val g = (((c1 ushr 8) and 0xFF) * inv + ((c2 ushr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
    val b = ((c1 and 0xFF) * inv + (c2 and 0xFF) * t).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

private fun withAlpha(color: Int, opacity: Float): Int {
    val baseAlpha = ((color ushr 24) and 0xFF)
    val scaled = (baseAlpha * opacity.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
    return (color and 0x00FFFFFF) or (scaled shl 24)
}
