package com.fastkeyboard.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.profiles.ProfileRepository
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ProfilesAndTypingScreen(
    settingsRepository: SettingsRepository,
    profileRepository: ProfileRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val profiles by profileRepository.profiles.collectAsState()
    val typing = settings.typing
    val scope = rememberCoroutineScope()

    var showNewProfileDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Keyboard Profiles", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = {
                        newProfileName = ""
                        showNewProfileDialog = true
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text("New")
                    }
                }
                Text(
                    "Each profile binds a theme, default language, and typing feel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                profiles.forEach { profile ->
                    val isActive = profile.id == settings.activeProfileId
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    profileRepository.switchProfile(profile.id)
                                        .onSuccess { onShowMessage("Switched to ${it.name}") }
                                }
                            },
                        border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${profile.language.displayLabel} • Key ${(profile.typing.keySizeScale * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isActive) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Active profile",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (!profile.isDefault) {
                                    IconButton(onClick = {
                                        scope.launch {
                                            profileRepository.deleteProfile(profile.id)
                                            onShowMessage("Deleted profile ${profile.name}")
                                        }
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete profile")
                                    }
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Changes to Active Profile")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Keyboard Layout & Sizing",
                    style = MaterialTheme.typography.titleMedium
                )
                SettingSwitchRow(
                    title = "Dedicated Number Row",
                    subtitle = "Show 0–9 row above main keys",
                    checked = typing.showNumberRow,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(showNumberRow = enabled))
                        }
                    }
                )
                SettingSwitchRow(
                    title = "Key Preview Popup",
                    subtitle = "Show magnified key cap on tap (disabled in passwords)",
                    checked = typing.showKeyPreviewPopup,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(showKeyPreviewPopup = enabled))
                        }
                    }
                )
                SettingSliderRow(
                    title = "Key Size",
                    valueLabel = "${(typing.keySizeScale * 100).roundToInt()}%",
                    value = typing.keySizeScale,
                    range = 0.85f..1.15f,
                    onValueChange = { scale ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(keySizeScale = scale))
                        }
                    }
                )
                SettingSliderRow(
                    title = "Keyboard Height",
                    valueLabel = "${(typing.keyboardHeightScale * 100).roundToInt()}%",
                    value = typing.keyboardHeightScale,
                    range = 0.80f..1.25f,
                    onValueChange = { heightScale ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(keyboardHeightScale = heightScale))
                        }
                    }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Haptics, Sound & Timing",
                    style = MaterialTheme.typography.titleMedium
                )
                SettingSwitchRow(
                    title = "Keypress Vibration",
                    subtitle = "Haptic tick on key press",
                    checked = typing.hapticEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(hapticEnabled = enabled))
                        }
                    }
                )
                if (typing.hapticEnabled) {
                    SettingSliderRow(
                        title = "Vibration Intensity",
                        valueLabel = "${(typing.hapticIntensity * 100).roundToInt()}%",
                        value = typing.hapticIntensity,
                        range = 0.1f..1.0f,
                        onValueChange = { intensity ->
                            settingsRepository.update {
                                it.copy(typing = it.typing.copy(hapticIntensity = intensity))
                            }
                        }
                    )
                }
                SettingSwitchRow(
                    title = "Keypress Sound",
                    subtitle = "System keypress audio feedback",
                    checked = typing.soundEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(soundEnabled = enabled))
                        }
                    }
                )
                if (typing.soundEnabled) {
                    SettingSliderRow(
                        title = "Sound Volume",
                        valueLabel = "${(typing.soundVolume * 100).roundToInt()}%",
                        value = typing.soundVolume,
                        range = 0.0f..1.0f,
                        onValueChange = { volume ->
                            settingsRepository.update {
                                it.copy(typing = it.typing.copy(soundVolume = volume))
                            }
                        }
                    )
                }
                SettingSliderRow(
                    title = "Long-Press Delay",
                    valueLabel = "${typing.longPressDelayMs} ms",
                    value = typing.longPressDelayMs.toFloat(),
                    range = 200f..700f,
                    onValueChange = { delay ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(longPressDelayMs = delay.roundToInt().toLong()))
                        }
                    }
                )
                SettingSliderRow(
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
    }

    if (showNewProfileDialog) {
        AlertDialog(
            onDismissRequest = { showNewProfileDialog = false },
            title = { Text("Create Keyboard Profile") },
            text = {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    label = { Text("Profile Name (e.g., Gaming, Hindi, Work)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        profileRepository.createProfile(
                            name = newProfileName,
                            themeId = settings.activeThemeId,
                            language = settings.activeLanguage,
                            typing = settings.typing
                        ).onSuccess { created ->
                            profileRepository.switchProfile(created.id)
                            showNewProfileDialog = false
                            onShowMessage("Created & activated ${created.name}")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Unable to create profile")
                        }
                    }
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProfileDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun SettingSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
