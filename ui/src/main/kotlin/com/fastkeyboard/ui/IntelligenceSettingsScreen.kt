package com.fastkeyboard.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.ModelType
import com.fastkeyboard.data.models.ModelRepository
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.intelligence.ModelManager
import com.fastkeyboard.intelligence.ModelRuntimeState
import com.fastkeyboard.intelligence.TranslationEngine
import com.fastkeyboard.intelligence.TranslationLanguageOption
import com.fastkeyboard.intelligence.VoiceRecognitionEngine
import kotlinx.coroutines.launch

private enum class AiScreenSubTab(val label: String) {
    FEATURES("AI Settings"),
    MODELS("Model Manager")
}

@Composable
fun IntelligenceSettingsScreen(
    settingsRepository: SettingsRepository,
    modelRepository: ModelRepository,
    modelManager: ModelManager?,
    translationEngine: TranslationEngine,
    voiceRecognitionEngine: VoiceRecognitionEngine?,
    onShowMessage: (String) -> Unit
) {
    var subTab by remember { mutableStateOf(AiScreenSubTab.FEATURES) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiScreenSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    label = { Text(tab.label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (subTab) {
            AiScreenSubTab.FEATURES -> AiFeatureTogglesSection(
                settingsRepository = settingsRepository,
                voiceRecognitionEngine = voiceRecognitionEngine,
                onShowMessage = onShowMessage
            )
            AiScreenSubTab.MODELS -> ModelManagerSection(
                settingsRepository = settingsRepository,
                modelRepository = modelRepository,
                modelManager = modelManager,
                translationEngine = translationEngine,
                onShowMessage = onShowMessage
            )
        }
    }
}

@Composable
private fun AiFeatureTogglesSection(
    settingsRepository: SettingsRepository,
    voiceRecognitionEngine: VoiceRecognitionEngine?,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val settings by settingsRepository.settings.collectAsState()
    val ai = settings.ai

    var offlineVoiceReady by remember { mutableStateOf<Boolean?>(null) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    LaunchedEffect(voiceRecognitionEngine) {
        offlineVoiceReady = voiceRecognitionEngine?.isOfflineVoiceAvailable(LanguageId.ENGLISH)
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
                text = "Independent AI & Intelligence Controls",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Typing never waits for AI inference. Optional heavy models load lazily and never transmit typed text externally.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SettingSwitchRow(
                title = "Smart Word Suggestions",
                subtitle = "Prefix completions ranked by local word frequency",
                checked = ai.smartWordSuggestionsEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(smartWordSuggestionsEnabled = enabled)) }
                }
            )
            SettingSwitchRow(
                title = "Next-Word Prediction",
                subtitle = "Predict likely next words after Space using local context",
                checked = ai.nextWordPredictionEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(nextWordPredictionEnabled = enabled)) }
                }
            )
            SettingSwitchRow(
                title = "Automatic Spelling Correction",
                subtitle = "Suggest English spelling fixes while preserving proper nouns",
                checked = ai.autoSpellCorrectionEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(autoSpellCorrectionEnabled = enabled)) }
                }
            )
            SettingSwitchRow(
                title = "AI Sentence Correction",
                subtitle = "Suggest sentence-level improvements in AI Assistant (requires acceptance)",
                checked = ai.sentenceCorrectionEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(sentenceCorrectionEnabled = enabled)) }
                }
            )
            SettingSwitchRow(
                title = "Grammar Correction",
                subtitle = "Identify and explain grammatical issues offline",
                checked = ai.grammarCorrectionEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(grammarCorrectionEnabled = enabled)) }
                }
            )
            SettingSwitchRow(
                title = "Text Summarization",
                subtitle = "Summarize selected text via optional offline LiteRT model",
                checked = ai.summarizationEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(summarizationEnabled = enabled)) }
                }
            )
            SettingSwitchRow(
                title = "Offline Translation",
                subtitle = "Translate selected/submitted text using downloaded offline packs",
                checked = ai.translationEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(translationEnabled = enabled)) }
                }
            )
            SettingSwitchRow(
                title = "Voice-to-Text",
                subtitle = "User-initiated on-device speech recognition (never records in background)",
                checked = ai.voiceTypingEnabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(ai = it.ai.copy(voiceTypingEnabled = enabled)) }
                }
            )
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null)
                Text("Voice Typing Readiness", style = MaterialTheme.typography.titleMedium)
            }
            val voiceStatus = when (offlineVoiceReady) {
                true -> "On-device offline speech recognition reported available."
                false -> "Device does not currently report a compatible offline speech model."
                null -> "Checking device speech recognition capability..."
            }
            Text(voiceStatus, style = MaterialTheme.typography.bodySmall)
            Text(
                text = if (micGranted) "Microphone permission: Granted" else "Microphone permission: Not granted (requested only when tapping Mic)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!micGranted) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(context, PermissionProxyActivity::class.java))
                            micGranted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                        }.onFailure {
                            onShowMessage("Unable to open permission dialog")
                        }
                    }
                ) {
                    Text("Grant Microphone Permission")
                }
            }
        }
    }
}

@Composable
private fun ModelManagerSection(
    settingsRepository: SettingsRepository,
    modelRepository: ModelRepository,
    modelManager: ModelManager?,
    translationEngine: TranslationEngine,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val models by modelRepository.models.collectAsState()
    val runtimeStates by (modelManager?.runtimeStates?.collectAsState()
        ?: remember { mutableStateOf(emptyMap<String, ModelRuntimeState>()) })
    val scope = rememberCoroutineScope()

    var translationLangs by remember { mutableStateOf<List<TranslationLanguageOption>>(emptyList()) }
    var busyLangCode by remember { mutableStateOf<String?>(null) }
    var isBusyModel by remember { mutableStateOf(false) }

    var showDownloadDialog by remember { mutableStateOf(false) }
    var dlUrl by remember { mutableStateOf("") }
    var dlSha by remember { mutableStateOf("") }
    var dlName by remember { mutableStateOf("Summarizer Model") }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var importExpectedSha by remember { mutableStateOf("") }

    val tflitePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            importExpectedSha = ""
        }
    }

    LaunchedEffect(Unit) {
        translationLangs = translationEngine.getSupportedLanguages()
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Optional LiteRT Models (Summarization / AI)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Import a local .tflite model via Storage Access Framework or schedule a verified HTTPS download. Models load lazily with a 256 MB free-RAM guard.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { tflitePicker.launch(arrayOf("*/*")) },
                    enabled = modelManager != null && !isBusyModel,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Import .tflite")
                }
                OutlinedButton(
                    onClick = { showDownloadDialog = true },
                    enabled = modelManager != null && !isBusyModel,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("HTTPS URL")
                }
            }

            models.forEach { model ->
                val runtime = runtimeStates[model.id]
                val isBundled = model.localPath.startsWith("bundled://")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(model.modelName, style = MaterialTheme.typography.bodyLarge)
                        val kb = (model.fileSize / 1024L).coerceAtLeast(1L)
                        val stateLabel = runtime?.name ?: if (model.isInstalled) "Installed" else "Not Installed"
                        Text(
                            "$kb KB • ${model.modelType.name} • $stateLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isBundled && modelManager != null) {
                        IconButton(onClick = {
                            scope.launch {
                                modelManager.deleteModel(model.id)
                                onShowMessage("Deleted ${model.modelName}")
                            }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete model")
                        }
                    }
                }
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Offline Translation Packs (ML Kit)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Source: ${settings.ai.translationSourceCode.uppercase()} -> Target: ${settings.ai.translationTargetCode.uppercase()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Download language packs explicitly over Wi-Fi/network; translation itself runs 100% offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            translationLangs.forEach { opt ->
                val isBusy = busyLangCode == opt.code
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(opt.displayName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (opt.isDownloaded) "Downloaded (Offline Ready)" else "Not Downloaded",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    } else if (opt.isDownloaded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                settingsRepository.update { cur ->
                                    cur.copy(ai = cur.ai.copy(translationTargetCode = opt.code))
                                }
                                onShowMessage("Target language set to ${opt.displayName}")
                            }) { Text("Set Target") }
                            if (opt.code != "en") {
                                IconButton(onClick = {
                                    busyLangCode = opt.code
                                    scope.launch {
                                        translationEngine.deleteLanguage(opt.code)
                                        translationLangs = translationEngine.getSupportedLanguages()
                                        busyLangCode = null
                                        onShowMessage("Deleted ${opt.displayName} pack")
                                    }
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete pack")
                                }
                            }
                        }
                    } else {
                        OutlinedButton(onClick = {
                            busyLangCode = opt.code
                            scope.launch {
                                val res = translationEngine.downloadLanguage(opt.code, wifiOnly = false)
                                translationLangs = translationEngine.getSupportedLanguages()
                                busyLangCode = null
                                res.onSuccess {
                                    onShowMessage("Downloaded ${opt.displayName} offline pack")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Download failed (check network)")
                                }
                            }
                        }) {
                            Text("Download")
                        }
                    }
                }
            }
        }
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { if (!isBusyModel) pendingImportUri = null },
            title = { Text("Import Summarization .tflite Model") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Optionally enter the expected SHA-256 checksum to verify file integrity before activating.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = importExpectedSha,
                        onValueChange = { importExpectedSha = it },
                        label = { Text("Expected SHA-256 (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusyModel,
                    onClick = {
                        isBusyModel = true
                        scope.launch {
                            val res = modelManager?.importLocalModel(
                                sourceUri = uri,
                                modelId = "litert_summarizer_v1",
                                modelName = "Offline Summarization Model",
                                modelType = ModelType.SUMMARIZATION,
                                expectedSha256 = importExpectedSha.takeIf { it.isNotBlank() }
                            )
                            isBusyModel = false
                            pendingImportUri = null
                            res?.onSuccess {
                                onShowMessage("Verified & imported (${it.checksum.take(12)}...)")
                            }?.onFailure { err ->
                                onShowMessage(err.message ?: "Model import failed")
                            }
                        }
                    }
                ) { Text("Verify & Import") }
            },
            dismissButton = {
                TextButton(enabled = !isBusyModel, onClick = { pendingImportUri = null }) { Text("Cancel") }
            }
        )
    }

    if (showDownloadDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadDialog = false },
            title = { Text("Schedule Verified HTTPS Model Download") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dlName,
                        onValueChange = { dlName = it },
                        label = { Text("Model Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dlUrl,
                        onValueChange = { dlUrl = it },
                        label = { Text("HTTPS Model URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dlSha,
                        onValueChange = { dlSha = it },
                        label = { Text("Required 64-char SHA-256 Checksum") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val res = modelManager?.scheduleHttpsDownload(
                        modelId = "litert_summarizer_v1",
                        modelName = dlName,
                        modelType = ModelType.SUMMARIZATION,
                        httpsUrl = dlUrl,
                        expectedSha256 = dlSha
                    )
                    res?.onSuccess {
                        showDownloadDialog = false
                        onShowMessage("Scheduled WorkManager HTTPS download")
                    }?.onFailure { err ->
                        onShowMessage(err.message ?: "Invalid URL or checksum")
                    }
                }) { Text("Start Download") }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadDialog = false }) { Text("Cancel") }
            }
        )
    }
}
