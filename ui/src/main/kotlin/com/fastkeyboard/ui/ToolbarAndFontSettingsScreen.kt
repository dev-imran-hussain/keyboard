package com.fastkeyboard.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fastkeyboard.core.model.StylishFontStyle
import com.fastkeyboard.core.model.ToolbarTool
import com.fastkeyboard.core.text.UnicodeFontStyler
import com.fastkeyboard.data.preferences.SettingsRepository
import kotlin.math.roundToInt

@Composable
fun ToolbarAndFontSettingsScreen(
    settingsRepository: SettingsRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val typing = settings.typing
    val toolbar = settings.toolbar

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Key Size, Height & Quick Gestures", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Increase text & key height if keys feel small.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SettingSliderRow(
                    title = "Key Text & Symbol Size",
                    valueLabel = "${(typing.keySizeScale * 100).roundToInt()}%",
                    value = typing.keySizeScale,
                    range = 0.85f..1.50f,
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
                    range = 0.80f..1.45f,
                    onValueChange = { heightScale ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(keyboardHeightScale = heightScale))
                        }
                    }
                )
                SettingSwitchRow(
                    title = "Swipe Right for 0–9 Number Pad",
                    subtitle = "Swipe right across keys to open 0–9 pad; swipe left to return",
                    checked = typing.swipeRightForNumbers,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(typing = it.typing.copy(swipeRightForNumbers = enabled))
                        }
                    }
                )
                SettingSwitchRow(
                    title = "Recent Emoji Strip",
                    subtitle = "Show recent emojis directly above top QWERTY row",
                    checked = toolbar.showEmojiStrip,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(toolbar = it.toolbar.copy(showEmojiStrip = enabled))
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Stylish Fonts (Keys + Typed Text)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Changes key labels and typed English text across apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StylishFontStyle.entries.forEach { style ->
                        FilterChip(
                            selected = toolbar.activeFontStyle == style,
                            onClick = {
                                settingsRepository.update {
                                    it.copy(toolbar = it.toolbar.copy(activeFontStyle = style))
                                }
                            },
                            label = { Text(style.displayLabel) }
                        )
                    }
                }
                Text(
                    text = "Preview: ${UnicodeFontStyler.transformText("FastKeyboard 2026", toolbar.activeFontStyle)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Customize Top Toolbar", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tap + below to add tools, or use ▲ ▼ to reorder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val currentTools = toolbar.topBarTools
                currentTools.forEachIndexed { idx, tool ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${tool.iconLabel}  ${tool.shortTitle}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val mutable = currentTools.toMutableList()
                                        val moved = mutable.removeAt(idx)
                                        mutable.add(idx - 1, moved)
                                        settingsRepository.update {
                                            it.copy(toolbar = it.toolbar.copy(topBarTools = mutable))
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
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
                                    }
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                }
                                IconButton(
                                    enabled = currentTools.size > 1,
                                    onClick = {
                                        val next = currentTools.filterNot { it == tool }
                                        settingsRepository.update {
                                            it.copy(toolbar = it.toolbar.copy(topBarTools = next))
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                }

                val available = ToolbarTool.entries.filterNot { it in currentTools }
                if (available.isNotEmpty()) {
                    Text("Tap to Add Tool", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        available.forEach { tool ->
                            OutlinedButton(
                                onClick = {
                                    settingsRepository.update {
                                        it.copy(toolbar = it.toolbar.copy(topBarTools = it.toolbar.topBarTools + tool))
                                    }
                                }
                            ) {
                                Text("+ ${tool.iconLabel} ${tool.shortTitle}")
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        settingsRepository.update {
                            it.copy(toolbar = it.toolbar.copy(topBarTools = ToolbarTool.DEFAULT_BAR))
                        }
                        onShowMessage("Top bar reset to default tools")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset Default Toolbar")
                }
            }
        }
    }
}
