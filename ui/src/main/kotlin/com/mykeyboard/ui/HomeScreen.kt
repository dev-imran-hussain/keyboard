package com.mykeyboard.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mykeyboard.data.preferences.SettingsRepository
import com.mykeyboard.data.profiles.ProfileRepository
import com.mykeyboard.data.themes.ThemeRepository
import com.mykeyboard.ui.design.AdaptiveTwoPaneContent
import com.mykeyboard.ui.design.ExpressiveSectionCard
import com.mykeyboard.ui.design.ExpressiveSliderRow
import com.mykeyboard.ui.design.ExpressiveSwitchRow
import com.mykeyboard.ui.design.MykeyboardMotion
import com.mykeyboard.ui.design.InteractiveKeyboardPreview
import com.mykeyboard.ui.design.SectionHeader
import com.mykeyboard.ui.design.StatusPillBadge
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    settingsRepository: SettingsRepository,
    themeRepository: ThemeRepository,
    profileRepository: ProfileRepository,
    onOpenAppearanceThemes: () -> Unit,
    onOpenAppearanceToolbar: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by settingsRepository.settings.collectAsState()
    val themes by themeRepository.themes.collectAsState()
    val profiles by profileRepository.profiles.collectAsState()

    val activeTheme = remember(settings.activeThemeId, themes) {
        themeRepository.getThemeOrDefault(settings.activeThemeId)
    }
    val activeProfile = profiles.firstOrNull { it.id == settings.activeProfileId }

    var imeStatus by remember { mutableStateOf(queryImeStatus(context)) }
    var sandboxText by remember { mutableStateOf("") }
    var passwordTestText by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                imeStatus = queryImeStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AdaptiveTwoPaneContent(
        primaryWeight = 0.52f,
        secondaryWeight = 0.48f,
        primaryContent = {
            // 1. IME Activation Status Card
            ImeSetupCard(
                status = imeStatus,
                onEnableClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                },
                onSelectClick = {
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showInputMethodPicker()
                    imeStatus = queryImeStatus(context)
                }
            )

            // 2. Hero Moment: Live Keyboard Studio
            ExpressiveSectionCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = 24.dp,
                contentPadding = 18.dp
            ) {
                SectionHeader(
                    title = "Keyboard Studio",
                    subtitle = "${activeProfile?.name ?: "Default"} profile • ${settings.activeLanguage.displayLabel} • ${activeTheme.name}",
                    trailing = {
                        StatusPillBadge(
                            label = if (settings.incognitoMode) "Incognito" else "Offline",
                            active = !settings.incognitoMode
                        )
                    }
                )

                InteractiveKeyboardPreview(
                    theme = activeTheme,
                    fontStyle = settings.toolbar.activeFontStyle,
                    languageLabel = settings.activeLanguage.displayLabel,
                    showNumberRow = settings.typing.showNumberRow,
                    height = if (settings.typing.showNumberRow) 128.dp else 104.dp
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenAppearanceThemes,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Themes & Photos")
                    }
                    OutlinedButton(
                        onClick = onOpenAppearanceToolbar,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Fonts & Top Bar")
                    }
                }

                ExpressiveSliderRow(
                    title = "Key Size & Labels",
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
                    range = 0.50f..1.45f,
                    onValueChange = { heightScale ->
                        settingsRepository.update { it.copy(typing = it.typing.copy(keyboardHeightScale = heightScale)) }
                    }
                )
                ExpressiveSliderRow(
                    title = "Key Spacing / Gap",
                    valueLabel = "${(settings.typing.keyGapScale * 100).roundToInt()}%",
                    value = settings.typing.keyGapScale,
                    range = 0.35f..2.20f,
                    onValueChange = { gapScale ->
                        settingsRepository.update { it.copy(typing = it.typing.copy(keyGapScale = gapScale)) }
                    }
                )
                ExpressiveSliderRow(
                    title = "Key Popup Size",
                    valueLabel = "${(settings.typing.keyPopupSizeScale * 100).roundToInt()}%",
                    value = settings.typing.keyPopupSizeScale,
                    range = 0.80f..2.00f,
                    onValueChange = { popupScale ->
                        settingsRepository.update { it.copy(typing = it.typing.copy(keyPopupSizeScale = popupScale)) }
                    }
                )
                ExpressiveSliderRow(
                    title = "Emoji Grid Size",
                    valueLabel = "${(settings.toolbar.emojiSizeScale * 100).roundToInt()}%",
                    value = settings.toolbar.emojiSizeScale,
                    range = 0.85f..1.60f,
                    onValueChange = { emojiScale ->
                        settingsRepository.update { it.copy(toolbar = it.toolbar.copy(emojiSizeScale = emojiScale)) }
                    }
                )
                ExpressiveSliderRow(
                    title = "Top Bar Size",
                    valueLabel = "${(settings.toolbar.toolbarSizeScale * 100).roundToInt()}%",
                    value = settings.toolbar.toolbarSizeScale,
                    range = 0.85f..1.45f,
                    onValueChange = { barScale ->
                        settingsRepository.update { it.copy(toolbar = it.toolbar.copy(toolbarSizeScale = barScale)) }
                    }
                )
                ExpressiveSwitchRow(
                    title = "Top Bar Gradient",
                    subtitle = "Smooth accent-blended gradient background on keyboard toolbar",
                    checked = settings.toolbar.toolbarGradientEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(toolbar = it.toolbar.copy(toolbarGradientEnabled = enabled))
                        }
                    }
                )
            }
        },
        secondaryContent = {
            // 3. Interactive Test Sandbox
            ExpressiveSectionCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                cornerRadius = 22.dp
            ) {
                SectionHeader(
                    title = "Live Typing Sandbox",
                    subtitle = "Test themes, Hinglish transliteration, fonts, and AI tools directly here.",
                    trailing = {
                        Icon(
                            imageVector = Icons.Rounded.Keyboard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                )
                OutlinedTextField(
                    value = sandboxText,
                    onValueChange = { sandboxText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Standard / Search field") },
                    placeholder = { Text("Try typing English, Hindi, or Hinglish...") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = RoundedCornerShape(14.dp),
                    minLines = 2
                )
                OutlinedTextField(
                    value = passwordTestText,
                    onValueChange = { passwordTestText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Password field test") },
                    placeholder = { Text("Predictions & clipboard pause automatically") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
            }

            // 4. Quick Controls (Incognito + Gaming)
            ExpressiveSectionCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                cornerRadius = 22.dp
            ) {
                SectionHeader(
                    title = "Quick Modes",
                    subtitle = "Instant toggles synced across all apps"
                )
                ExpressiveSwitchRow(
                    title = "Incognito Mode",
                    subtitle = "Pause clipboard capture, emoji frequency & heavy AI",
                    checked = settings.incognitoMode,
                    onCheckedChange = { enabled ->
                        settingsRepository.update { it.copy(incognitoMode = enabled) }
                    }
                )
                ExpressiveSwitchRow(
                    title = "Gaming Mode",
                    subtitle = "Compact feel: suppresses popups, RGB & suggestions",
                    checked = settings.advanced.gamingModeEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(advanced = it.advanced.copy(gamingModeEnabled = enabled))
                        }
                    }
                )
            }

            // 5. Privacy & Offline Guarantee
            ExpressiveSectionCard(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f),
                cornerRadius = 22.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "100% On-Device & Private",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Zero keystroke telemetry, no cloud sync, and automatic sensitive-field protection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = onOpenPrivacy,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Inspect")
                    }
                }
            }
        }
    )
}

@Composable
private fun ImeSetupCard(
    status: ImeRegistrationStatus,
    onEnableClick: () -> Unit,
    onSelectClick: () -> Unit
) {
    val allReady = status.isEnabled && status.isDefault
    val containerColor = if (allReady) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    ExpressiveSectionCard(
        containerColor = containerColor,
        cornerRadius = 22.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (allReady) "Mykeyboard is Active" else "Complete Keyboard Setup",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (allReady) {
                        "Enabled in system settings and selected as your default keyboard."
                    } else {
                        "Follow these 2 quick steps to start typing."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (allReady) {
                OutlinedButton(
                    onClick = onSelectClick,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Switch")
                }
            }
        }

        AnimatedVisibility(
            visible = !allReady,
            enter = fadeIn(MykeyboardMotion.effectDefault()),
            exit = fadeOut(MykeyboardMotion.effectFast())
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SetupStepRow(
                    completed = status.isEnabled,
                    label = "1. Enable Mykeyboard in Android Settings"
                )
                Button(
                    onClick = onEnableClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (status.isEnabled) "Manage Input Settings" else "Enable in System Settings")
                }

                SetupStepRow(
                    completed = status.isDefault,
                    label = "2. Select Mykeyboard as active input method"
                )
                OutlinedButton(
                    onClick = onSelectClick,
                    enabled = status.isEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (status.isDefault) "Active Default Keyboard" else "Choose Input Method")
                }
            }
        }
    }
}

@Composable
private fun SetupStepRow(completed: Boolean, label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (completed) "Completed" else "Pending",
            tint = if (completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private data class ImeRegistrationStatus(
    val isEnabled: Boolean,
    val isDefault: Boolean
)

private fun queryImeStatus(context: Context): ImeRegistrationStatus {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        ?: return ImeRegistrationStatus(isEnabled = false, isDefault = false)
    val pkg = context.packageName
    val isEnabled = imm.enabledInputMethodList.any { it.packageName == pkg }
    val defaultIme = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.DEFAULT_INPUT_METHOD
    ).orEmpty()
    val isDefault = defaultIme.startsWith("$pkg/")
    return ImeRegistrationStatus(isEnabled = isEnabled, isDefault = isDefault)
}
