package com.mykeyboard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import com.mykeyboard.ui.design.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.data.clipboard.ClipboardRepository
import com.mykeyboard.data.preferences.SettingsRepository
import com.mykeyboard.data.productivity.EmojiUsageRepository
import com.mykeyboard.data.profiles.ProfileRepository
import com.mykeyboard.language.LanguagePackRegistry
import com.mykeyboard.ui.design.AdaptiveCenteredColumn
import com.mykeyboard.ui.design.ExpressiveChoiceCard
import com.mykeyboard.ui.design.ExpressiveSectionCard
import com.mykeyboard.ui.design.ExpressiveSliderRow
import com.mykeyboard.ui.design.ExpressiveSwitchRow
import com.mykeyboard.ui.design.MykeyboardMotion
import com.mykeyboard.ui.design.LocalAdaptiveWindowMetrics
import com.mykeyboard.ui.design.SectionHeader
import com.mykeyboard.ui.design.StatusPillBadge
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    LANGUAGES(
        title = "Languages & Input",
        subtitle = "English, Hindi, Hinglish & Spacebar behavior",
        icon = AppIcons.Language
    ),
    PROFILES_AND_MODES(
        title = "Profiles & Form Factors",
        subtitle = "Saved profiles, One-Handed, Split, Floating & Gaming",
        icon = AppIcons.Devices
    ),
    HAPTICS_AND_TIMING(
        title = "Haptics, Sound & Timing",
        subtitle = "Vibration intensity, audio volume, long-press & repeat",
        icon = AppIcons.Vibration
    ),
    PRIVACY(
        title = "Privacy & Data Hygiene",
        subtitle = "Incognito, clipboard retention & zero-telemetry guarantees",
        icon = AppIcons.Shield
    ),
    ABOUT(
        title = "About & Architecture",
        subtitle = "Version, offline guarantee & permission transparency",
        icon = Icons.Rounded.Info
    )
}

@Composable
fun SettingsHubScreen(
    settingsRepository: SettingsRepository,
    profileRepository: ProfileRepository,
    clipboardRepository: ClipboardRepository,
    emojiUsageRepository: EmojiUsageRepository? = null,
    initialCategory: SettingsCategory? = null,
    onShowMessage: (String) -> Unit
) {
    val metrics = LocalAdaptiveWindowMetrics.current
    var selectedCategory by remember(initialCategory) {
        mutableStateOf(
            if (metrics.supportsMultiPane) initialCategory ?: SettingsCategory.LANGUAGES else initialCategory
        )
    }

    if (metrics.supportsMultiPane) {
        val activeCat = selectedCategory ?: SettingsCategory.LANGUAGES
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = metrics.paneMaxContentWidth)
                    .fillMaxSize()
                    .padding(horizontal = metrics.horizontalMargin, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsCategory.entries.forEach { cat ->
                        SettingsCategoryListItem(
                            category = cat,
                            selected = activeCat == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AnimatedContent(
                        targetState = activeCat,
                        transitionSpec = {
                            fadeIn(MykeyboardMotion.effectDefault()) togetherWith
                                fadeOut(MykeyboardMotion.effectFast())
                        },
                        label = "settingsDetailPane"
                    ) { cat ->
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SettingsCategoryDetailContent(
                                category = cat,
                                settingsRepository = settingsRepository,
                                profileRepository = profileRepository,
                                clipboardRepository = clipboardRepository,
                                emojiUsageRepository = emojiUsageRepository,
                                onShowMessage = onShowMessage
                            )
                        }
                    }
                }
            }
        }
    } else {
        BackHandler(enabled = selectedCategory != null) {
            selectedCategory = null
        }

        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                fadeIn(MykeyboardMotion.effectDefault()) togetherWith
                    fadeOut(MykeyboardMotion.effectFast())
            },
            label = "compactSettingsNav"
        ) { cat ->
            if (cat == null) {
                AdaptiveCenteredColumn {
                    SectionHeader(
                        title = "Keyboard Settings",
                        subtitle = "Choose a category to configure"
                    )
                    SettingsCategory.entries.forEach { item ->
                        SettingsCategoryListItem(
                            category = item,
                            selected = false,
                            onClick = { selectedCategory = item }
                        )
                    }
                }
            } else {
                AdaptiveCenteredColumn {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { selectedCategory = null },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Settings categories"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = cat.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    SettingsCategoryDetailContent(
                        category = cat,
                        settingsRepository = settingsRepository,
                        profileRepository = profileRepository,
                        clipboardRepository = clipboardRepository,
                        emojiUsageRepository = emojiUsageRepository,
                        onShowMessage = onShowMessage
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryListItem(
    category: SettingsCategory,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = category.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!selected) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsCategoryDetailContent(
    category: SettingsCategory,
    settingsRepository: SettingsRepository,
    profileRepository: ProfileRepository,
    clipboardRepository: ClipboardRepository,
    emojiUsageRepository: EmojiUsageRepository?,
    onShowMessage: (String) -> Unit
) {
    when (category) {
        SettingsCategory.LANGUAGES -> LanguagesDetailSection(settingsRepository)
        SettingsCategory.PROFILES_AND_MODES -> ProfilesAndModesDetailSection(
            settingsRepository = settingsRepository,
            profileRepository = profileRepository,
            onShowMessage = onShowMessage
        )
        SettingsCategory.HAPTICS_AND_TIMING -> HapticsAndTimingDetailSection(settingsRepository)
        SettingsCategory.PRIVACY -> PrivacyDetailSection(
            settingsRepository = settingsRepository,
            clipboardRepository = clipboardRepository,
            emojiUsageRepository = emojiUsageRepository,
            onShowMessage = onShowMessage
        )
        SettingsCategory.ABOUT -> AboutDetailSection()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguagesDetailSection(settingsRepository: SettingsRepository) {
    val settings by settingsRepository.settings.collectAsState()

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Active Keyboard Language",
            subtitle = "Cycle enabled languages directly from the Spacebar or 🌐 key"
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LanguagePackRegistry.descriptors.forEach { pack ->
                FilterChip(
                    selected = settings.activeLanguage == pack.id,
                    onClick = {
                        settingsRepository.update { cur ->
                            val ensuredEnabled = if (pack.id in cur.enabledLanguages) {
                                cur.enabledLanguages
                            } else {
                                cur.enabledLanguages + pack.id
                            }
                            cur.copy(
                                language = cur.language.copy(
                                    activeLanguage = pack.id,
                                    enabledLanguages = ensuredEnabled
                                )
                            )
                        }
                    },
                    label = { Text(pack.nativeName) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Enabled Offline Language Packs",
            subtitle = "Keep at least one language active"
        )
        LanguagePackRegistry.descriptors.forEach { pack ->
            val isChecked = pack.id in settings.enabledLanguages
            val canDisable = !isChecked || settings.enabledLanguages.size > 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = canDisable) {
                        val checked = !isChecked
                        settingsRepository.update { cur ->
                            val nextEnabled = if (checked) {
                                (cur.enabledLanguages + pack.id).distinct()
                            } else {
                                val remaining = cur.enabledLanguages.filterNot { it == pack.id }
                                remaining.ifEmpty { cur.enabledLanguages }
                            }
                            val nextActive = if (cur.activeLanguage in nextEnabled) {
                                cur.activeLanguage
                            } else {
                                nextEnabled.first()
                            }
                            cur.copy(
                                language = cur.language.copy(
                                    activeLanguage = nextActive,
                                    enabledLanguages = nextEnabled
                                )
                            )
                        }
                    }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(pack.englishName, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = if (pack.isSupported) "Offline pack installed" else "Planned / Not installed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Checkbox(
                    checked = isChecked,
                    enabled = canDisable,
                    onCheckedChange = null
                )
            }
        }

        ExpressiveSwitchRow(
            title = "Hinglish: Convert on Space",
            subtitle = "Auto-commit top Devanagari transliteration on Spacebar (off = tap suggestion chip manually)",
            checked = settings.hinglishAutoConvertOnSpace,
            onCheckedChange = { enabled ->
                settingsRepository.update { cur ->
                    cur.copy(language = cur.language.copy(hinglishAutoConvertOnSpace = enabled))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProfilesAndModesDetailSection(
    settingsRepository: SettingsRepository,
    profileRepository: ProfileRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val profiles by profileRepository.profiles.collectAsState()
    val advanced = settings.advanced
    val scope = rememberCoroutineScope()

    var showNewProfileSheet by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Keyboard Profiles",
            subtitle = "Bind a theme, language, typing feel, form factor, and Gaming Mode",
            trailing = {
                OutlinedButton(
                    onClick = {
                        newProfileName = ""
                        showNewProfileSheet = true
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New")
                }
            }
        )

        profiles.forEach { profile ->
            val isActive = profile.id == settings.activeProfileId
            ExpressiveChoiceCard(
                selected = isActive,
                onClick = {
                    scope.launch {
                        profileRepository.switchProfile(profile.id)
                            .onSuccess { onShowMessage("Switched to ${it.name}") }
                    }
                },
                stateLabel = if (isActive) "Active profile" else "Inactive profile"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, style = MaterialTheme.typography.titleSmall)
                        val gamingBadge = if (profile.gamingModeEnabled) " • Gaming" else ""
                        Text(
                            "${profile.language.displayLabel} • ${profile.formFactor.label}$gamingBadge • Key ${(profile.typing.keySizeScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Active profile",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!profile.isDefault) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    profileRepository.deleteProfile(profile.id)
                                    onShowMessage("Deleted profile ${profile.name}")
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete profile")
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                scope.launch {
                    profileRepository.updateCurrentProfileFromSettings()
                        .onSuccess { onShowMessage("Saved current settings to active profile") }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Save Current Settings to Active Profile")
        }
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Form Factors & Adaptive Modes",
            subtitle = "Docked, One-Handed, draggable Floating, Split (tablets/landscape), and Gaming"
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LayoutFormFactor.entries.forEach { factor ->
                FilterChip(
                    selected = advanced.formFactor == factor,
                    onClick = {
                        settingsRepository.update {
                            it.copy(advanced = it.advanced.copy(formFactor = factor))
                        }
                    },
                    label = { Text(factor.label) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        if (advanced.formFactor == LayoutFormFactor.ONE_HANDED_LEFT ||
            advanced.formFactor == LayoutFormFactor.ONE_HANDED_RIGHT
        ) {
            ExpressiveSliderRow(
                title = "One-Handed Width",
                valueLabel = "${(advanced.oneHandedWidthFraction * 100).roundToInt()}%",
                value = advanced.oneHandedWidthFraction,
                range = 0.72f..0.90f,
                onValueChange = { fraction ->
                    settingsRepository.update {
                        it.copy(advanced = it.advanced.copy(oneHandedWidthFraction = fraction))
                    }
                }
            )
        }

        if (advanced.formFactor == LayoutFormFactor.SPLIT) {
            ExpressiveSliderRow(
                title = "Split Center Gap",
                valueLabel = "${advanced.splitGapDp.roundToInt()} dp",
                value = advanced.splitGapDp,
                range = 36f..140f,
                onValueChange = { gap ->
                    settingsRepository.update {
                        it.copy(advanced = it.advanced.copy(splitGapDp = gap))
                    }
                }
            )
        }

        ExpressiveSwitchRow(
            title = "Swipe Typing (Glide)",
            subtitle = "Slide across letters in one continuous stroke to type words",
            checked = settings.typing.swipeTypingEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update {
                    it.copy(typing = it.typing.copy(swipeTypingEnabled = enabled))
                }
            }
        )
        ExpressiveSwitchRow(
            title = "Spacebar Cursor Control",
            subtitle = "Slide left or right across the Spacebar to move the text cursor",
            checked = advanced.cursorGestureEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update {
                    it.copy(advanced = it.advanced.copy(cursorGestureEnabled = enabled))
                }
            }
        )
        if (advanced.cursorGestureEnabled) {
            ExpressiveSliderRow(
                title = "Cursor Drag Sensitivity",
                valueLabel = "${(advanced.cursorGestureSensitivity * 100).roundToInt()}%",
                value = advanced.cursorGestureSensitivity,
                range = 0.5f..2.0f,
                onValueChange = { sens ->
                    settingsRepository.update {
                        it.copy(advanced = it.advanced.copy(cursorGestureSensitivity = sens))
                    }
                }
            )
        }

        ExpressiveSwitchRow(
            title = "Gaming Mode",
            subtitle = "Suppresses key popups, RGB animations, and background AI suggestions",
            checked = advanced.gamingModeEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update {
                    it.copy(advanced = it.advanced.copy(gamingModeEnabled = enabled))
                }
            }
        )
        if (advanced.gamingModeEnabled) {
            ExpressiveSwitchRow(
                title = "Mute Sound in Gaming Mode",
                subtitle = "Suppress keypress audio while Gaming Mode is active",
                checked = advanced.gamingDisableSound,
                onCheckedChange = { enabled ->
                    settingsRepository.update {
                        it.copy(advanced = it.advanced.copy(gamingDisableSound = enabled))
                    }
                }
            )
            ExpressiveSwitchRow(
                title = "Disable Haptics in Gaming Mode",
                subtitle = "Turn off vibration ticks while Gaming Mode is active",
                checked = advanced.gamingDisableHaptics,
                onCheckedChange = { enabled ->
                    settingsRepository.update {
                        it.copy(advanced = it.advanced.copy(gamingDisableHaptics = enabled))
                    }
                }
            )
        }
    }

    if (showNewProfileSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showNewProfileSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(
                    title = "Create Keyboard Profile",
                    subtitle = "Captures your current theme, language, sizing, and mode preferences."
                )
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    label = { Text("Profile Name (e.g., Gaming, Hindi, Work)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showNewProfileSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            scope.launch {
                                profileRepository.createProfile(
                                    name = newProfileName,
                                    themeId = settings.activeThemeId,
                                    language = settings.activeLanguage,
                                    typing = settings.typing,
                                    formFactor = settings.advanced.formFactor,
                                    gamingModeEnabled = settings.advanced.gamingModeEnabled
                                ).onSuccess { created ->
                                    profileRepository.switchProfile(created.id)
                                    showNewProfileSheet = false
                                    onShowMessage("Created & activated ${created.name}")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Unable to create profile")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Create") }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HapticsAndTimingDetailSection(settingsRepository: SettingsRepository) {
    val settings by settingsRepository.settings.collectAsState()
    val typing = settings.typing

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Tactile & Audio Feedback",
            subtitle = "Fine-tune keypress haptics and sound output"
        )
        ExpressiveSwitchRow(
            title = "Keypress Vibration",
            subtitle = "Crisp haptic tick on each key tap",
            checked = typing.hapticEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(typing = it.typing.copy(hapticEnabled = enabled)) }
            }
        )
        if (typing.hapticEnabled) {
            ExpressiveSliderRow(
                title = "Vibration Intensity",
                valueLabel = "${(typing.hapticIntensity * 100).roundToInt()}%",
                value = typing.hapticIntensity,
                range = 0.1f..1.0f,
                onValueChange = { intensity ->
                    settingsRepository.update { it.copy(typing = it.typing.copy(hapticIntensity = intensity)) }
                }
            )
        }
        ExpressiveSwitchRow(
            title = "Keypress Sound",
            subtitle = "System keypress audio feedback",
            checked = typing.soundEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(typing = it.typing.copy(soundEnabled = enabled)) }
            }
        )
        if (typing.soundEnabled) {
            ExpressiveSliderRow(
                title = "Sound Volume",
                valueLabel = "${(typing.soundVolume * 100).roundToInt()}%",
                value = typing.soundVolume,
                range = 0.0f..1.0f,
                onValueChange = { volume ->
                    settingsRepository.update { it.copy(typing = it.typing.copy(soundVolume = volume)) }
                }
            )
        }
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Key Timing",
            subtitle = "Adjust alternate-character hold delay and delete repeat cadence"
        )
        ExpressiveSliderRow(
            title = "Long-Press Delay",
            valueLabel = "${typing.longPressDelayMs} ms",
            value = typing.longPressDelayMs.toFloat(),
            range = 150f..700f,
            onValueChange = { delay ->
                settingsRepository.update {
                    it.copy(typing = it.typing.copy(longPressDelayMs = delay.roundToInt().toLong()))
                }
            }
        )
        ExpressiveSliderRow(
            title = "Backspace Repeat Speed",
            valueLabel = "${typing.backspaceRepeatIntervalMs} ms",
            value = typing.backspaceRepeatIntervalMs.toFloat(),
            range = 25f..120f,
            onValueChange = { interval ->
                settingsRepository.update {
                    it.copy(typing = it.typing.copy(backspaceRepeatIntervalMs = interval.roundToInt().toLong()))
                }
            }
        )
    }
}

@Composable
private fun PrivacyDetailSection(
    settingsRepository: SettingsRepository,
    clipboardRepository: ClipboardRepository,
    emojiUsageRepository: EmojiUsageRepository?,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var confirmWipeAll by remember { mutableStateOf(false) }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Incognito & Local Capture",
            trailing = {
                StatusPillBadge(
                    label = if (settings.incognitoMode) "Incognito ON" else "Protected",
                    active = settings.incognitoMode
                )
            }
        )
        ExpressiveSwitchRow(
            title = "Global Incognito Mode",
            subtitle = "Pause clipboard capture, emoji frequency learning, and heavy AI across all apps",
            checked = settings.incognitoMode,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(incognitoMode = enabled) }
                onShowMessage(if (enabled) "Incognito Mode enabled" else "Incognito Mode disabled")
            }
        )
        ExpressiveSwitchRow(
            title = "Clipboard History Capture",
            subtitle = "Automatically paused in password fields, Incognito Mode, and Android 13+ sensitive clips",
            checked = settings.clipboard.enabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(clipboard = it.clipboard.copy(enabled = enabled)) }
            }
        )
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Retention & Local Data Hygiene",
            subtitle = "Unpinned clips retain up to ${settings.clipboard.retentionDays} days and ${settings.clipboard.maxUnpinnedEntries} entries (${settings.clipboard.maxEntryBytes / 1024} KB max)."
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        clipboardRepository.pruneBySettings()
                        onShowMessage("Expired clipboard items pruned")
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Prune Expired")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        clipboardRepository.clearUnpinned()
                        onShowMessage("Unpinned clipboard entries cleared")
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Clear Unpinned")
            }
        }
        Button(
            onClick = { confirmWipeAll = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Wipe All Clipboard History")
        }
        if (emojiUsageRepository != null) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        emojiUsageRepository.clearHistory()
                        onShowMessage("Recent & frequent emoji history cleared")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Clear Emoji Usage History")
            }
        }
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(title = "Enforced Security & Privacy Guarantees")
        val guarantees = listOf(
            "Zero Keystroke Telemetry: Typed text, suggestions, and composing buffers never leave your device.",
            "Sensitive & No-Learn Fields: Password fields and IME_FLAG_NO_PERSONALIZED_LEARNING disable suggestions, popups, and clipboard capture.",
            "Cloud Backup Excluded: android:allowBackup=\"false\" with backup_rules.xml & data_extraction_rules.xml excluding databases and preferences.",
            "Direct Boot Safety: Room & DataStore stay deferred until device unlock; IME degrades cleanly to English.",
            "Minimal Permissions: VIBRATE for haptics, RECORD_AUDIO strictly on Voice tap, and INTERNET solely for explicit Model/Translation pack downloads.",
            "Release Log Stripping: Verbose/debug android.util.Log calls stripped in ProGuard/R8 release builds."
        )
        guarantees.forEach { item ->
            Text(
                text = "• $item",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (confirmWipeAll) {
        AlertDialog(
            onDismissRequest = { confirmWipeAll = false },
            title = { Text("Wipe All Local Clipboard History?") },
            text = { Text("This permanently deletes all pinned and unpinned clipboard entries.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        clipboardRepository.clearAll()
                        confirmWipeAll = false
                        onShowMessage("All local clipboard history wiped")
                    }
                }) { Text("Wipe All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipeAll = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AboutDetailSection() {
    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
        SectionHeader(
            title = "Mykeyboard",
            subtitle = "Offline-first Android IME • Material 3 Expressive Companion"
        )
        Text(
            text = "Built with a zero-telemetry Canvas keyboard engine, bilingual English/Hindi/Hinglish typing, local productivity vault, and optional on-device LiteRT & ML Kit intelligence.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPillBadge(label = "Min SDK 26", active = false)
            StatusPillBadge(label = "Target SDK 35", active = true)
            StatusPillBadge(label = "Zero Cloud Sync", active = true)
        }
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(title = "Permission Transparency")
        Text(
            text = "• VIBRATE — tactile key press feedback\n" +
                "• RECORD_AUDIO — requested only when you tap Voice typing\n" +
                "• INTERNET & ACCESS_NETWORK_STATE — used only for explicit user-initiated LiteRT / ML Kit model downloads\n" +
                "• Zero Contacts, AccessibilityService, or System Overlay permissions requested.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = "Created by Imran with ❤️",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }
}
