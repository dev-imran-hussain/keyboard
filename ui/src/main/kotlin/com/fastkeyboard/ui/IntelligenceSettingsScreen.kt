package com.fastkeyboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fastkeyboard.data.models.ModelRepository
import com.fastkeyboard.data.preferences.SettingsRepository

@Composable
fun IntelligenceSettingsScreen(
    settingsRepository: SettingsRepository,
    modelRepository: ModelRepository
) {
    val settings by settingsRepository.settings.collectAsState()
    val models by modelRepository.models.collectAsState()
    val ai = settings.ai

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
                Text(
                    text = "Offline Typing Intelligence",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "All predictions and spell checks run asynchronously off the main thread without transmitting any text.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SettingSwitchRow(
                    title = "Smart Word Suggestions",
                    subtitle = "Prefix completions ranked by local word frequency & active language",
                    checked = ai.smartWordSuggestionsEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(ai = it.ai.copy(smartWordSuggestionsEnabled = enabled))
                        }
                    }
                )
                SettingSwitchRow(
                    title = "Next-Word Prediction",
                    subtitle = "Predict likely next words after Space using local context",
                    checked = ai.nextWordPredictionEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(ai = it.ai.copy(nextWordPredictionEnabled = enabled))
                        }
                    }
                )
                SettingSwitchRow(
                    title = "Automatic Spelling Correction",
                    subtitle = "Suggest corrections for misspelled English words while preserving proper nouns",
                    checked = ai.autoSpellCorrectionEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update {
                            it.copy(ai = it.ai.copy(autoSpellCorrectionEnabled = enabled))
                        }
                    }
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Offline Model & Lexicon Status",
                    style = MaterialTheme.typography.titleMedium
                )
                if (models.isEmpty()) {
                    Text(
                        text = "No offline language packs registered.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    models.forEach { model ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(model.modelName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "v${model.modelVersion} • ${(model.fileSize / 1024L).coerceAtLeast(1L)} KB • ${model.modelType.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (model.isInstalled) "Installed" else "Not Installed",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (model.isInstalled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
