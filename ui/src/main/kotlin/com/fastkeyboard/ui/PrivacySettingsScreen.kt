package com.fastkeyboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fastkeyboard.data.clipboard.ClipboardRepository
import com.fastkeyboard.data.preferences.SettingsRepository
import kotlinx.coroutines.launch

@Composable
fun PrivacySettingsScreen(
    settingsRepository: SettingsRepository,
    clipboardRepository: ClipboardRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val scope = rememberCoroutineScope()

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
                Text("Incognito & Local Capture", style = MaterialTheme.typography.titleMedium)
                SettingSwitchRow(
                    title = "Global Incognito Mode",
                    subtitle = "Pause clipboard capture, emoji frequency learning, and heavy AI features across all apps",
                    checked = settings.incognitoMode,
                    onCheckedChange = { enabled ->
                        settingsRepository.update { it.copy(incognitoMode = enabled) }
                        onShowMessage(if (enabled) "Incognito Mode enabled" else "Incognito Mode disabled")
                    }
                )
                SettingSwitchRow(
                    title = "Clipboard History Capture",
                    subtitle = "Automatically skipped in password fields, Incognito Mode, and Android 13+ sensitive clips",
                    checked = settings.clipboard.enabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(clipboard = it.clipboard.copy(enabled = enabled))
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
                Text("Retention & Local Data Hygiene", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Unpinned clipboard items retain up to ${settings.clipboard.retentionDays} days " +
                        "and ${settings.clipboard.maxUnpinnedEntries} entries (max ${settings.clipboard.maxEntryBytes / 1024} KB per clip).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        modifier = Modifier.weight(1f)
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear Unpinned")
                    }
                }
                Button(
                    onClick = {
                        scope.launch {
                            clipboardRepository.clearAll()
                            onShowMessage("All local clipboard history wiped")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Wipe All Clipboard History")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Enforced Security & Privacy Guarantees", style = MaterialTheme.typography.titleMedium)
                val guarantees = listOf(
                    "Zero Keystroke Telemetry: Typed text, suggestions, and composing buffers never leave your device.",
                    "Sensitive & No-Learn Fields: Password fields and IME_FLAG_NO_PERSONALIZED_LEARNING disable suggestions, popups, clipboard capture, and history.",
                    "Cloud Backup Excluded: android:allowBackup=\"false\" with backup_rules.xml & data_extraction_rules.xml excluding databases, preferences, and files.",
                    "Direct Boot Safety: Room database & DataStore remain deferred until device unlock; IME degrades cleanly to English.",
                    "Minimal Permissions: VIBRATE for haptics, RECORD_AUDIO strictly on user Voice tap, and INTERNET solely for explicit Model/Translation pack downloads.",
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
        }
    }
}
