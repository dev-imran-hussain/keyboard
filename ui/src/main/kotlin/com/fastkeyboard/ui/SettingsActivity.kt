package com.fastkeyboard.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import com.fastkeyboard.core.model.LayoutFormFactor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fastkeyboard.core.model.BuiltInThemes
import com.fastkeyboard.core.model.KeyboardProfile
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LocalGifItem
import com.fastkeyboard.core.model.TypingPreferences
import com.fastkeyboard.data.clipboard.ClipboardRepository
import com.fastkeyboard.data.clipboard.InMemoryClipboardRepository
import com.fastkeyboard.data.models.InMemoryModelRepository
import com.fastkeyboard.data.models.ModelRepository
import com.fastkeyboard.data.preferences.InMemorySettingsRepository
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.productivity.InMemoryQuickContactRepository
import com.fastkeyboard.data.productivity.InMemoryShortcutRepository
import com.fastkeyboard.data.productivity.InMemorySnippetRepository
import com.fastkeyboard.data.productivity.LocalGifRepository
import com.fastkeyboard.data.productivity.QuickContactRepository
import com.fastkeyboard.data.productivity.ShortcutRepository
import com.fastkeyboard.data.productivity.SnippetRepository
import com.fastkeyboard.data.profiles.ProfileRepository
import com.fastkeyboard.data.themes.InMemoryThemeRepository
import com.fastkeyboard.data.themes.ThemeRepository
import com.fastkeyboard.intelligence.MlKitTranslationEngine
import com.fastkeyboard.intelligence.ModelManager
import com.fastkeyboard.intelligence.TranslationEngine
import com.fastkeyboard.intelligence.VoiceRecognitionEngine
import com.fastkeyboard.language.LanguagePackRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

interface SettingsDependenciesProvider {
    fun provideSettingsDependencies(): SettingsDependencies
}

data class SettingsDependencies(
    val settingsRepository: SettingsRepository,
    val themeRepository: ThemeRepository,
    val profileRepository: ProfileRepository,
    val clipboardRepository: ClipboardRepository,
    val snippetRepository: SnippetRepository,
    val shortcutRepository: ShortcutRepository,
    val quickContactRepository: QuickContactRepository,
    val localGifRepository: LocalGifRepository,
    val modelRepository: ModelRepository,
    val modelManager: ModelManager? = null,
    val translationEngine: TranslationEngine = MlKitTranslationEngine(),
    val voiceRecognitionEngine: VoiceRecognitionEngine? = null
)

private enum class SettingsTab(val label: String) {
    HOME("Home"),
    THEMES("Themes"),
    TOOLS("Tools"),
    AI("AI"),
    SETTINGS("Settings")
}

private enum class MoreSettingsSubTab(val label: String) {
    TOOLBAR("Bar & Size"),
    LANGUAGES("Languages"),
    PROFILES("Profiles"),
    PRIVACY("Privacy")
}

/**
 * Companion Settings, Theme Gallery, Productivity Manager, Intelligence Settings,
 * Profile Manager, and Live Preview app.
 */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val deps = (applicationContext as? SettingsDependenciesProvider)
            ?.provideSettingsDependencies()
            ?: fallbackDependencies()

        val startExtra = intent?.getStringExtra("extra_start_tab")
        val initialTab = when (startExtra) {
            "themes" -> SettingsTab.THEMES
            "productivity" -> SettingsTab.TOOLS
            "ai" -> SettingsTab.AI
            "privacy", "modes", "toolbar" -> SettingsTab.SETTINGS
            else -> SettingsTab.HOME
        }
        val initialMoreSubTab = when (startExtra) {
            "privacy" -> MoreSettingsSubTab.PRIVACY
            "modes" -> MoreSettingsSubTab.PROFILES
            "toolbar" -> MoreSettingsSubTab.TOOLBAR
            else -> MoreSettingsSubTab.TOOLBAR
        }

        val amoledColors = darkColorScheme(
            primary = Color(0xFF2DD4BF),
            onPrimary = Color(0xFF062422),
            secondary = Color(0xFF38BDF8),
            background = Color(0xFF0B0C0F),
            surface = Color(0xFF14161B),
            surfaceVariant = Color(0xFF1D2027),
            onBackground = Color(0xFFF3F4F6),
            onSurface = Color(0xFFF3F4F6),
            onSurfaceVariant = Color(0xFFB5BAC4)
        )

        setContent {
            MaterialTheme(colorScheme = amoledColors) {
                FastKeyboardSettingsApp(
                    deps = deps,
                    initialTab = initialTab,
                    initialMoreSubTab = initialMoreSubTab
                )
            }
        }
    }

    private fun fallbackDependencies(): SettingsDependencies {
        val settingsRepo = InMemorySettingsRepository()
        val themeRepo = InMemoryThemeRepository()
        val snippetRepo = InMemorySnippetRepository()
        val shortcutRepo = InMemoryShortcutRepository()
        val contactRepo = InMemoryQuickContactRepository()
        val clipRepo = InMemoryClipboardRepository(settingsRepo)
        val modelRepo = InMemoryModelRepository()
        val gifRepo = object : LocalGifRepository {
            override val gifs: StateFlow<List<LocalGifItem>> = MutableStateFlow(emptyList())
            override suspend fun importGif(sourceUri: Uri, customName: String?) =
                Result.failure<LocalGifItem>(UnsupportedOperationException())
            override suspend fun deleteGif(id: Long) = Unit
            override fun resolveGifFile(relativePath: String): File? = null
        }
        val profileRepo = object : ProfileRepository {
            override val profiles: StateFlow<List<KeyboardProfile>> = MutableStateFlow(
                listOf(
                    KeyboardProfile(
                        id = 1L,
                        name = "Default",
                        themeId = BuiltInThemes.Dark.id,
                        language = LanguageId.ENGLISH,
                        isDefault = true
                    )
                )
            )
            override suspend fun switchProfile(profileId: Long) = Result.success(profiles.value.first())
            override suspend fun createProfile(
                name: String,
                themeId: String?,
                language: LanguageId,
                typing: TypingPreferences,
                formFactor: LayoutFormFactor,
                gamingModeEnabled: Boolean
            ) = Result.failure<KeyboardProfile>(UnsupportedOperationException())
            override suspend fun updateCurrentProfileFromSettings() = Result.success(Unit)
            override suspend fun deleteProfile(profileId: Long) = Unit
        }
        return SettingsDependencies(
            settingsRepository = settingsRepo,
            themeRepository = themeRepo,
            profileRepository = profileRepo,
            clipboardRepository = clipRepo,
            snippetRepository = snippetRepo,
            shortcutRepository = shortcutRepo,
            quickContactRepository = contactRepo,
            localGifRepository = gifRepo,
            modelRepository = modelRepo
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FastKeyboardSettingsApp(
    deps: SettingsDependencies,
    initialTab: SettingsTab,
    initialMoreSubTab: MoreSettingsSubTab
) {
    var activeTab by remember { mutableStateOf(initialTab) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = when (activeTab) {
                        SettingsTab.HOME -> "FastKeyboard"
                        SettingsTab.THEMES -> "Theme Gallery"
                        SettingsTab.TOOLS -> "Productivity Tools"
                        SettingsTab.AI -> "Offline Intelligence"
                        SettingsTab.SETTINGS -> "Settings, Profiles & Privacy"
                    }
                    Text(title)
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = activeTab == SettingsTab.HOME,
                    onClick = { activeTab = SettingsTab.HOME },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = activeTab == SettingsTab.THEMES,
                    onClick = { activeTab = SettingsTab.THEMES },
                    icon = { Icon(Icons.Default.Palette, contentDescription = null) },
                    label = { Text("Themes") }
                )
                NavigationBarItem(
                    selected = activeTab == SettingsTab.TOOLS,
                    onClick = { activeTab = SettingsTab.TOOLS },
                    icon = { Icon(Icons.Default.Build, contentDescription = null) },
                    label = { Text("Tools") }
                )
                NavigationBarItem(
                    selected = activeTab == SettingsTab.AI,
                    onClick = { activeTab = SettingsTab.AI },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text("AI") }
                )
                NavigationBarItem(
                    selected = activeTab == SettingsTab.SETTINGS,
                    onClick = { activeTab = SettingsTab.SETTINGS },
                    icon = { Icon(Icons.Default.Tune, contentDescription = null) },
                    label = { Text("More") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (activeTab) {
                SettingsTab.HOME -> HomeAndPreviewScreen(
                    settingsRepository = deps.settingsRepository,
                    themeRepository = deps.themeRepository,
                    profileRepository = deps.profileRepository,
                    onOpenThemes = { activeTab = SettingsTab.THEMES },
                    onOpenToolbarCustomize = {
                        activeTab = SettingsTab.SETTINGS
                    }
                )
                SettingsTab.THEMES -> ThemeGalleryScreen(
                    settingsRepository = deps.settingsRepository,
                    themeRepository = deps.themeRepository,
                    onShowMessage = showMessage
                )
                SettingsTab.TOOLS -> ProductivityManagersScreen(
                    settingsRepository = deps.settingsRepository,
                    clipboardRepository = deps.clipboardRepository,
                    snippetRepository = deps.snippetRepository,
                    shortcutRepository = deps.shortcutRepository,
                    quickContactRepository = deps.quickContactRepository,
                    localGifRepository = deps.localGifRepository,
                    onShowMessage = showMessage
                )
                SettingsTab.AI -> IntelligenceSettingsScreen(
                    settingsRepository = deps.settingsRepository,
                    modelRepository = deps.modelRepository,
                    modelManager = deps.modelManager,
                    translationEngine = deps.translationEngine,
                    voiceRecognitionEngine = deps.voiceRecognitionEngine,
                    onShowMessage = showMessage
                )
                SettingsTab.SETTINGS -> LanguagesAndProfilesContainer(
                    settingsRepository = deps.settingsRepository,
                    profileRepository = deps.profileRepository,
                    clipboardRepository = deps.clipboardRepository,
                    initialSubTab = initialMoreSubTab,
                    onShowMessage = showMessage
                )
            }
        }
    }
}

@Composable
private fun LanguagesAndProfilesContainer(
    settingsRepository: SettingsRepository,
    profileRepository: ProfileRepository,
    clipboardRepository: ClipboardRepository,
    initialSubTab: MoreSettingsSubTab,
    onShowMessage: (String) -> Unit
) {
    var subTab by remember(initialSubTab) { mutableStateOf(initialSubTab) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MoreSettingsSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    label = { Text(tab.label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        when (subTab) {
            MoreSettingsSubTab.TOOLBAR -> ToolbarAndFontSettingsScreen(
                settingsRepository = settingsRepository,
                onShowMessage = onShowMessage
            )
            MoreSettingsSubTab.LANGUAGES -> LanguagesTabScreen(settingsRepository)
            MoreSettingsSubTab.PROFILES -> ProfilesAndTypingScreen(
                settingsRepository = settingsRepository,
                profileRepository = profileRepository,
                onShowMessage = onShowMessage
            )
            MoreSettingsSubTab.PRIVACY -> PrivacySettingsScreen(
                settingsRepository = settingsRepository,
                clipboardRepository = clipboardRepository,
                onShowMessage = onShowMessage
            )
        }
    }
}

@Composable
private fun HomeAndPreviewScreen(
    settingsRepository: SettingsRepository,
    themeRepository: ThemeRepository,
    profileRepository: ProfileRepository,
    onOpenThemes: () -> Unit,
    onOpenToolbarCustomize: () -> Unit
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
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ActivationCard(
            isEnabled = imeStatus.isEnabled,
            isDefaultSelected = imeStatus.isDefault,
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
                    Text("Live Preview & Quick Setup", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = onOpenThemes) {
                        Text("Themes")
                    }
                }
                MiniKeyboardPreview(theme = activeTheme)
                Text(
                    text = "Language: ${settings.activeLanguage.displayLabel} • Font: ${settings.toolbar.activeFontStyle.displayLabel} • Size: ${(settings.typing.keySizeScale * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SettingSliderRow(
                    title = "Key Size",
                    valueLabel = "${(settings.typing.keySizeScale * 100).roundToInt()}%",
                    value = settings.typing.keySizeScale,
                    range = 0.85f..1.50f,
                    onValueChange = { scale ->
                        settingsRepository.update { it.copy(typing = it.typing.copy(keySizeScale = scale)) }
                    }
                )
                SettingSliderRow(
                    title = "Keyboard Height",
                    valueLabel = "${(settings.typing.keyboardHeightScale * 100).roundToInt()}%",
                    value = settings.typing.keyboardHeightScale,
                    range = 0.80f..1.45f,
                    onValueChange = { heightScale ->
                        settingsRepository.update { it.copy(typing = it.typing.copy(keyboardHeightScale = heightScale)) }
                    }
                )
                OutlinedButton(
                    onClick = onOpenToolbarCustomize,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Customize Top Toolbar & Stylish Fonts")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Keyboard, contentDescription = null)
                    Text(
                        text = "Test Your Keyboard",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                OutlinedTextField(
                    value = sandboxText,
                    onValueChange = { sandboxText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Standard / Search sandbox (try EN, HI, Hinglish, AI)") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    minLines = 2
                )
                OutlinedTextField(
                    value = passwordTestText,
                    onValueChange = { passwordTestText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Password field sandbox (predictions & clipboard paused)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    singleLine = true
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Shield, contentDescription = null)
                Column {
                    Text(
                        text = "100% Offline & Private",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "No internet dependency, no keystroke logging, and automatic password field protection.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguagesTabScreen(settingsRepository: SettingsRepository) {
    val settings by settingsRepository.settings.collectAsState()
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
                    text = "Active Keyboard Language",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            label = { Text(pack.nativeName) }
                        )
                    }
                }

                Text(
                    text = "Enabled Language Packs",
                    style = MaterialTheme.typography.titleSmall
                )
                LanguagePackRegistry.descriptors.forEach { pack ->
                    val isChecked = pack.id in settings.enabledLanguages
                    val canDisable = !isChecked || settings.enabledLanguages.size > 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = pack.englishName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (pack.isSupported) "Offline pack ready" else "Not installed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Checkbox(
                            checked = isChecked,
                            enabled = canDisable,
                            onCheckedChange = { checked ->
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
                        )
                    }
                }

                SettingSwitchRow(
                    title = "Hinglish: Convert on Space",
                    subtitle = "Auto-commit top Devanagari match on Spacebar (off = tap suggestion chip manually)",
                    checked = settings.hinglishAutoConvertOnSpace,
                    onCheckedChange = { enabled ->
                        settingsRepository.update { cur ->
                            cur.copy(language = cur.language.copy(hinglishAutoConvertOnSpace = enabled))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ActivationCard(
    isEnabled: Boolean,
    isDefaultSelected: Boolean,
    onEnableClick: () -> Unit,
    onSelectClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Keyboard Setup",
                style = MaterialTheme.typography.titleMedium
            )
            StatusStepRow(
                completed = isEnabled,
                label = "1. Enable FastKeyboard in Android Settings"
            )
            Button(
                onClick = onEnableClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isEnabled) "Manage Input Settings" else "Enable in System Settings")
            }

            StatusStepRow(
                completed = isDefaultSelected,
                label = "2. Select FastKeyboard as active keyboard"
            )
            OutlinedButton(
                onClick = onSelectClick,
                enabled = isEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isDefaultSelected) "Active Default Keyboard" else "Choose Input Method")
            }
        }
    }
}

@Composable
private fun StatusStepRow(completed: Boolean, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (completed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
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
