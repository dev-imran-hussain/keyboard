package com.mykeyboard.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import com.mykeyboard.ui.design.AppIcons
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.VoiceLanguageCatalog
import com.mykeyboard.core.model.ModelType
import com.mykeyboard.core.model.SuggestionLanguageMode
import com.mykeyboard.data.models.ModelRepository
import com.mykeyboard.data.preferences.SettingsRepository
import com.mykeyboard.intelligence.ModelManager
import com.mykeyboard.intelligence.ModelRuntimeState
import com.mykeyboard.intelligence.TranslationEngine
import com.mykeyboard.intelligence.TranslationLanguageOption
import com.mykeyboard.intelligence.VoiceRecognitionEngine
import com.mykeyboard.ui.design.AdaptiveCenteredColumn
import com.mykeyboard.ui.design.AdaptiveTwoPaneContent
import com.mykeyboard.ui.design.ExpressiveSectionCard
import com.mykeyboard.ui.design.ExpressiveSwitchRow
import com.mykeyboard.ui.design.LocalAdaptiveWindowMetrics
import com.mykeyboard.ui.design.SectionHeader
import com.mykeyboard.ui.design.StatePlaceholderCard
import com.mykeyboard.ui.design.StatusPillBadge
import kotlinx.coroutines.launch

private enum class AiScreenSubTab(val label: String) {
    FEATURES("AI Features"),
    MODELS("Models & Packs")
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
    val metrics = LocalAdaptiveWindowMetrics.current
    var subTab by remember { mutableStateOf(AiScreenSubTab.FEATURES) }

    if (metrics.supportsMultiPane) {
        AdaptiveTwoPaneContent(
            primaryWeight = 0.50f,
            secondaryWeight = 0.50f,
            primaryContent = {
                AiFeatureTogglesSection(
                    settingsRepository = settingsRepository,
                    voiceRecognitionEngine = voiceRecognitionEngine,
                    onShowMessage = onShowMessage
                )
            },
            secondaryContent = {
                ModelManagerSection(
                    settingsRepository = settingsRepository,
                    modelRepository = modelRepository,
                    modelManager = modelManager,
                    translationEngine = translationEngine,
                    onShowMessage = onShowMessage
                )
            }
        )
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    AiScreenSubTab.entries.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = subTab == tab,
                            onClick = { subTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(idx, AiScreenSubTab.entries.size),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            AdaptiveCenteredColumn {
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiFeatureTogglesSection(
    settingsRepository: SettingsRepository,
    voiceRecognitionEngine: VoiceRecognitionEngine?,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by settingsRepository.settings.collectAsState()
    val ai = settings.ai

    var offlineVoiceReady by remember { mutableStateOf<Boolean?>(null) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                micGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(voiceRecognitionEngine) {
        offlineVoiceReady = voiceRecognitionEngine?.isOfflineVoiceAvailable(LanguageId.ENGLISH)
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Fast Local Typing",
            subtitle = "Zero-latency suggestions that run off the main thread without ever transmitting typed text.",
            trailing = {
                StatusPillBadge(label = "On-Device", active = true)
            }
        )
        ExpressiveSwitchRow(
            title = "Smart Word Suggestions",
            subtitle = "Prefix completions ranked by local word frequency",
            checked = ai.smartWordSuggestionsEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(smartWordSuggestionsEnabled = enabled)) }
            }
        )
        ExpressiveSwitchRow(
            title = "Next-Word Prediction",
            subtitle = "Predict likely next words after Space using local bigrams",
            checked = ai.nextWordPredictionEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(nextWordPredictionEnabled = enabled)) }
            }
        )
        ExpressiveSwitchRow(
            title = "Automatic Spelling Correction",
            subtitle = "Suggest English spelling fixes while preserving proper nouns",
            checked = ai.autoSpellCorrectionEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(autoSpellCorrectionEnabled = enabled)) }
            }
        )
        Text(
            text = "Top Bar Suggestion Language",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        ExpressiveSwitchRow(
            title = "Match Active Keyboard Automatically",
            subtitle = "Follow active keyboard language automatically, or build your own combination below",
            checked = ai.suggestionLanguageMode == SuggestionLanguageMode.AUTO_KEYBOARD,
            onCheckedChange = { auto ->
                settingsRepository.update {
                    it.copy(
                        ai = it.ai.copy(
                            suggestionLanguageMode = if (auto) {
                                SuggestionLanguageMode.AUTO_KEYBOARD
                            } else {
                                SuggestionLanguageMode.CUSTOM_COMBINATION
                            }
                        )
                    )
                }
            }
        )
        Text(
            text = "Custom Language Combination (Tap to toggle any 1, 2, or 3 languages)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val effectiveSelectedLangs: Set<LanguageId> = when (ai.suggestionLanguageMode) {
            SuggestionLanguageMode.AUTO_KEYBOARD -> emptySet()
            SuggestionLanguageMode.ENGLISH_ONLY -> setOf(LanguageId.ENGLISH)
            SuggestionLanguageMode.HINDI_ONLY -> setOf(LanguageId.HINDI)
            SuggestionLanguageMode.HINGLISH_ONLY -> setOf(LanguageId.HINGLISH)
            SuggestionLanguageMode.EN_AND_HINGLISH -> setOf(LanguageId.ENGLISH, LanguageId.HINGLISH)
            SuggestionLanguageMode.ALL_COMBINED -> setOf(LanguageId.ENGLISH, LanguageId.HINDI, LanguageId.HINGLISH)
            SuggestionLanguageMode.CUSTOM_COMBINATION -> ai.customSuggestionLanguages.toSet()
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                LanguageId.ENGLISH to "English",
                LanguageId.HINDI to "Hindi (हिन्दी)",
                LanguageId.HINGLISH to "Hinglish"
            ).forEach { (lang, label) ->
                val selected = lang in effectiveSelectedLangs
                FilterChip(
                    selected = selected,
                    onClick = {
                        settingsRepository.update { cur ->
                            val currentSet = when (cur.ai.suggestionLanguageMode) {
                                SuggestionLanguageMode.CUSTOM_COMBINATION -> cur.ai.customSuggestionLanguages.toMutableList()
                                SuggestionLanguageMode.AUTO_KEYBOARD -> cur.ai.customSuggestionLanguages.toMutableList()
                                SuggestionLanguageMode.ENGLISH_ONLY -> mutableListOf(LanguageId.ENGLISH)
                                SuggestionLanguageMode.HINDI_ONLY -> mutableListOf(LanguageId.HINDI)
                                SuggestionLanguageMode.HINGLISH_ONLY -> mutableListOf(LanguageId.HINGLISH)
                                SuggestionLanguageMode.EN_AND_HINGLISH -> mutableListOf(LanguageId.ENGLISH, LanguageId.HINGLISH)
                                SuggestionLanguageMode.ALL_COMBINED -> mutableListOf(LanguageId.ENGLISH, LanguageId.HINDI, LanguageId.HINGLISH)
                            }
                            if (lang in currentSet && currentSet.size > 1) {
                                currentSet.remove(lang)
                            } else if (lang !in currentSet) {
                                currentSet.add(lang)
                            }
                            cur.copy(
                                ai = cur.ai.copy(
                                    suggestionLanguageMode = SuggestionLanguageMode.CUSTOM_COMBINATION,
                                    customSuggestionLanguages = currentSet.distinct()
                                )
                            )
                        }
                    },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = 44.dp)
                )
            }
        }
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "On-Demand AI Assistant",
            subtitle = "Explicit preview-and-accept tools inside the AI panel; never silently replaces your text."
        )
        ExpressiveSwitchRow(
            title = "AI Sentence Correction",
            subtitle = "Suggest sentence-level improvements in AI Assistant",
            checked = ai.sentenceCorrectionEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(sentenceCorrectionEnabled = enabled)) }
            }
        )
        ExpressiveSwitchRow(
            title = "Grammar Correction",
            subtitle = "Identify and explain grammatical issues offline",
            checked = ai.grammarCorrectionEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(grammarCorrectionEnabled = enabled)) }
            }
        )
        ExpressiveSwitchRow(
            title = "Text Summarization",
            subtitle = "Instant offline key-sentence summary (plus optional LiteRT model)",
            checked = ai.summarizationEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(summarizationEnabled = enabled)) }
            }
        )
        ExpressiveSwitchRow(
            title = "Offline Translation",
            subtitle = "Translate draft/selected text using downloaded offline packs",
            checked = ai.translationEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(translationEnabled = enabled)) }
            }
        )
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        var showAddMicLangDialog by remember { mutableStateOf(false) }
        var customMicLangName by remember { mutableStateOf("") }
        var customMicLangCode by remember { mutableStateOf("") }
        val selectedVoice = VoiceLanguageCatalog.resolveSelection(
            voiceLanguageCode = ai.voiceLanguageCode,
            keyboardLanguage = settings.activeLanguage,
            addedEntries = ai.addedVoiceLanguages
        )
        val addedPresets = remember(ai.addedVoiceLanguages) {
            ai.addedVoiceLanguages.mapNotNull(VoiceLanguageCatalog::parseAddedEntry)
        }

        SectionHeader(
            title = "Voice Typing & Microphone Language",
            subtitle = "Supports English, Hindi, Hinglish, and regional/global languages with offline-first speech recognition.",
            trailing = {
                Icon(
                    imageVector = AppIcons.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        )
        ExpressiveSwitchRow(
            title = "Enable Voice-to-Text",
            subtitle = "Show and activate speech recognition from the keyboard toolbar",
            checked = ai.voiceTypingEnabled,
            onCheckedChange = { enabled ->
                settingsRepository.update { it.copy(ai = it.ai.copy(voiceTypingEnabled = enabled)) }
            }
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Microphone Language (Selected: ${selectedVoice.label})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Choose what language the microphone listens and types in—independent of or matching your keyboard.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VoiceLanguageCatalog.defaultOptions.forEach { option ->
                    FilterChip(
                        selected = ai.voiceLanguageCode.equals(option.code, ignoreCase = true),
                        onClick = {
                            settingsRepository.update {
                                it.copy(ai = it.ai.copy(voiceLanguageCode = option.code))
                            }
                            onShowMessage("Mic language: ${option.label}")
                        },
                        label = { Text(option.label) }
                    )
                }
                addedPresets.forEach { customOpt ->
                    val isSelected = ai.voiceLanguageCode.equals(customOpt.code, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            settingsRepository.update {
                                it.copy(ai = it.ai.copy(voiceLanguageCode = customOpt.code))
                            }
                            onShowMessage("Mic language: ${customOpt.label}")
                        },
                        label = { Text(customOpt.label) },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    settingsRepository.update { cur ->
                                        val remaining = cur.ai.addedVoiceLanguages.filterNot { raw ->
                                            VoiceLanguageCatalog.parseAddedEntry(raw)?.code.equals(customOpt.code, ignoreCase = true)
                                        }
                                        val nextSelected = if (cur.ai.voiceLanguageCode.equals(customOpt.code, ignoreCase = true)) {
                                            VoiceLanguageCatalog.CODE_AUTO
                                        } else {
                                            cur.ai.voiceLanguageCode
                                        }
                                        cur.copy(
                                            ai = cur.ai.copy(
                                                addedVoiceLanguages = remaining,
                                                voiceLanguageCode = nextSelected
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.size(18.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove ${customOpt.label}",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    )
                }
            }
            OutlinedButton(
                onClick = { showAddMicLangDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Language for Microphone")
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val voiceStatus = when (offlineVoiceReady) {
                    true -> "On-device offline speech available, with automatic system fallback for Hindi, Hinglish & added languages."
                    false -> "Uses Android's system speech recognizer for selected languages."
                    null -> "Checking device speech recognition capability..."
                }
                Text(
                    text = voiceStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (micGranted) {
                        "Microphone permission: Granted"
                    } else {
                        "Microphone permission: Not granted (requested only when you tap Mic or grant below)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!micGranted) {
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(context, PermissionProxyActivity::class.java))
                    }.onFailure {
                        onShowMessage("Unable to open permission dialog")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(AppIcons.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Grant Microphone Permission")
            }
        }

        if (showAddMicLangDialog) {
            AlertDialog(
                onDismissRequest = { showAddMicLangDialog = false },
                title = { Text("Add Microphone Language") },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Tap any regional or world language to add and activate it for microphone dictation:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VoiceLanguageCatalog.additionalPresets.forEach { preset ->
                                val alreadyAdded = addedPresets.any { it.code.equals(preset.code, ignoreCase = true) }
                                FilterChip(
                                    selected = alreadyAdded,
                                    onClick = {
                                        val entry = VoiceLanguageCatalog.formatAddedEntry(preset.label, preset.code)
                                        settingsRepository.update { cur ->
                                            val updatedList = (cur.ai.addedVoiceLanguages + entry).distinct()
                                            cur.copy(
                                                ai = cur.ai.copy(
                                                    addedVoiceLanguages = updatedList,
                                                    voiceLanguageCode = preset.code
                                                )
                                            )
                                        }
                                        showAddMicLangDialog = false
                                        onShowMessage("Microphone set to ${preset.label}")
                                    },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        Text(
                            text = "Or enter a custom BCP-47 locale:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = customMicLangName,
                            onValueChange = { customMicLangName = it },
                            label = { Text("Display Name (e.g. Rajasthani)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customMicLangCode,
                            onValueChange = { customMicLangCode = it },
                            label = { Text("Locale Code (e.g. hi-IN, ar-SA, ko-KR)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = customMicLangCode.trim().isNotEmpty(),
                        onClick = {
                            val code = customMicLangCode.trim()
                            val label = customMicLangName.trim().ifEmpty { code }
                            val entry = VoiceLanguageCatalog.formatAddedEntry(label, code)
                            settingsRepository.update { cur ->
                                cur.copy(
                                    ai = cur.ai.copy(
                                        addedVoiceLanguages = (cur.ai.addedVoiceLanguages + entry).distinct(),
                                        voiceLanguageCode = code
                                    )
                                )
                            }
                            customMicLangName = ""
                            customMicLangCode = ""
                            showAddMicLangDialog = false
                            onShowMessage("Added microphone language: $label")
                        }
                    ) { Text("Add Custom") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddMicLangDialog = false }) { Text("Close") }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    var isLoadingLangs by remember { mutableStateOf(true) }
    var busyLangCode by remember { mutableStateOf<String?>(null) }
    var isBusyModel by remember { mutableStateOf(false) }

    var showDownloadSheet by remember { mutableStateOf(false) }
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
        isLoadingLangs = true
        translationLangs = translationEngine.getSupportedLanguages()
        isLoadingLangs = false
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "LiteRT Local AI Models",
            subtitle = "Import a local .tflite model or schedule a SHA-256 verified HTTPS download. Enforces a 256 MB free-RAM guard."
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { tflitePicker.launch(arrayOf("*/*")) },
                enabled = modelManager != null && !isBusyModel,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(AppIcons.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Import .tflite", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { showDownloadSheet = true },
                enabled = modelManager != null && !isBusyModel,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("HTTPS URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (models.isEmpty()) {
            StatePlaceholderCard(
                icon = AppIcons.AutoAwesome,
                title = "No optional LiteRT models installed",
                description = "Lightweight word prediction and grammar work out of the box. Import a .tflite model for summarization."
            )
        } else {
            models.forEach { model ->
                val runtime = runtimeStates[model.id]
                val isBundled = model.localPath.startsWith("bundled://")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = model.modelName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val kb = (model.fileSize / 1024L).coerceAtLeast(1L)
                            val stateLabel = runtime?.name ?: if (model.isInstalled) "Installed" else "Not Installed"
                            Text(
                                text = "$kb KB • ${model.modelType.name} • $stateLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!isBundled && modelManager != null) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        modelManager.deleteModel(model.id)
                                        onShowMessage("Deleted ${model.modelName}")
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete model")
                            }
                        }
                    }
                }
            }
        }
    }

    ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader(
            title = "Offline Translation Packs (ML Kit)",
            subtitle = "Download packs once over Wi-Fi/data; translation runs 100% offline.",
            trailing = {
                StatusPillBadge(
                    label = "${settings.ai.translationSourceCode.uppercase()} → ${settings.ai.translationTargetCode.uppercase()}",
                    active = true
                )
            }
        )

        if (isLoadingLangs) {
            StatePlaceholderCard(
                icon = AppIcons.Translate,
                title = "Checking translation packs",
                description = "Inspecting downloaded offline language models...",
                isLoading = true
            )
        } else {
            translationLangs.forEach { opt ->
                val isBusy = busyLangCode == opt.code
                val isTarget = settings.ai.translationTargetCode == opt.code
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isTarget) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opt.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (opt.isDownloaded) "Downloaded • Offline Ready" else "Not Downloaded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else if (opt.isDownloaded) {
                            TextButton(
                                onClick = {
                                    settingsRepository.update { cur ->
                                        cur.copy(ai = cur.ai.copy(translationTargetCode = opt.code))
                                    }
                                    onShowMessage("Target language set to ${opt.displayName}")
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (isTarget) "Target" else "Set Target")
                            }
                            if (opt.code != "en") {
                                IconButton(
                                    onClick = {
                                        busyLangCode = opt.code
                                        scope.launch {
                                            translationEngine.deleteLanguage(opt.code)
                                            translationLangs = translationEngine.getSupportedLanguages()
                                            busyLangCode = null
                                            onShowMessage("Deleted ${opt.displayName} pack")
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete pack")
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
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
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Download")
                            }
                        }
                    }
                }
            }
        }
    }

    pendingImportUri?.let { uri ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!isBusyModel) pendingImportUri = null },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(
                    title = "Import Summarization .tflite",
                    subtitle = "Optionally enter the expected SHA-256 checksum to verify file integrity before activating."
                )
                OutlinedTextField(
                    value = importExpectedSha,
                    onValueChange = { importExpectedSha = it },
                    label = { Text("Expected SHA-256 (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        enabled = !isBusyModel,
                        onClick = { pendingImportUri = null },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cancel") }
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
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Verify & Import") }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showDownloadSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDownloadSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(
                    title = "Verified HTTPS Download",
                    subtitle = "Schedules a WorkManager download with mandatory SHA-256 verification."
                )
                OutlinedTextField(
                    value = dlName,
                    onValueChange = { dlName = it },
                    label = { Text("Model Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dlUrl,
                    onValueChange = { dlUrl = it },
                    label = { Text("HTTPS Model URL (https://...)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dlSha,
                    onValueChange = { dlSha = it },
                    label = { Text("Required 64-char SHA-256 Checksum") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDownloadSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            val res = modelManager?.scheduleHttpsDownload(
                                modelId = "litert_summarizer_v1",
                                modelName = dlName,
                                modelType = ModelType.SUMMARIZATION,
                                httpsUrl = dlUrl,
                                expectedSha256 = dlSha
                            )
                            res?.onSuccess {
                                showDownloadSheet = false
                                onShowMessage("Scheduled WorkManager HTTPS download")
                            }?.onFailure { err ->
                                onShowMessage(err.message ?: "Invalid URL or checksum")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Start Download") }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
