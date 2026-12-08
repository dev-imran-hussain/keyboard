package com.fastkeyboard.ui

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.fastkeyboard.core.model.BuiltInThemes
import com.fastkeyboard.core.model.KeyboardProfile
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LayoutFormFactor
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
import com.fastkeyboard.ui.design.AdaptiveWindowMetrics
import com.fastkeyboard.ui.design.FastKeyboardMotion
import com.fastkeyboard.ui.design.FastKeyboardTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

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

private enum class AppDestination(
    val label: String,
    val title: String,
    val icon: ImageVector
) {
    HOME("Home", "FastKeyboard", Icons.Rounded.Home),
    APPEARANCE("Studio", "Appearance Studio", Icons.Rounded.Palette),
    TOOLS("Tools", "Productivity Tools", Icons.Rounded.Build),
    AI("AI", "Offline Intelligence", Icons.Rounded.AutoAwesome),
    SETTINGS("Settings", "Settings & Privacy", Icons.Rounded.Tune)
}

/**
 * Companion Settings, Appearance Studio, Productivity Vault, Offline Intelligence,
 * and Privacy Center built with Material Design 3 Expressive and adaptive Window Size Classes.
 */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val deps = (applicationContext as? SettingsDependenciesProvider)
            ?.provideSettingsDependencies()
            ?: fallbackDependencies()

        val startExtra = intent?.getStringExtra("extra_start_tab")
        val initialDestination = when (startExtra) {
            "themes", "toolbar" -> AppDestination.APPEARANCE
            "productivity" -> AppDestination.TOOLS
            "ai" -> AppDestination.AI
            "privacy", "modes" -> AppDestination.SETTINGS
            else -> AppDestination.HOME
        }
        val initialAppearanceSection = when (startExtra) {
            "toolbar" -> AppearanceSection.FONTS_AND_BAR
            else -> AppearanceSection.THEMES
        }
        val initialSettingsCategory = when (startExtra) {
            "privacy" -> SettingsCategory.PRIVACY
            "modes" -> SettingsCategory.PROFILES_AND_MODES
            else -> null
        }

        setContent {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val windowMetrics = remember(maxWidth, maxHeight) {
                    AdaptiveWindowMetrics.from(maxWidth, maxHeight)
                }
                FastKeyboardTheme(windowMetrics = windowMetrics) {
                    FastKeyboardCompanionApp(
                        deps = deps,
                        windowMetrics = windowMetrics,
                        initialDestination = initialDestination,
                        initialAppearanceSection = initialAppearanceSection,
                        initialSettingsCategory = initialSettingsCategory
                    )
                }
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
private fun FastKeyboardCompanionApp(
    deps: SettingsDependencies,
    windowMetrics: AdaptiveWindowMetrics,
    initialDestination: AppDestination,
    initialAppearanceSection: AppearanceSection,
    initialSettingsCategory: SettingsCategory?
) {
    var activeDestination by remember { mutableStateOf(initialDestination) }
    var appearanceSection by remember { mutableStateOf(initialAppearanceSection) }
    var settingsCategory by remember { mutableStateOf(initialSettingsCategory) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = activeDestination.title,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!windowMetrics.useNavigationRail) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    AppDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = activeDestination == dest,
                            onClick = { activeDestination = dest },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(dest.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (windowMetrics.useNavigationRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.padding(top = 12.dp))
                    AppDestination.entries.forEach { dest ->
                        NavigationRailItem(
                            selected = activeDestination == dest,
                            onClick = { activeDestination = dest },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(dest.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                AnimatedContent(
                    targetState = activeDestination,
                    transitionSpec = {
                        fadeIn(FastKeyboardMotion.effectDefault()) togetherWith
                            fadeOut(FastKeyboardMotion.effectFast())
                    },
                    label = "mainDestinationTransition"
                ) { dest ->
                    when (dest) {
                        AppDestination.HOME -> HomeScreen(
                            settingsRepository = deps.settingsRepository,
                            themeRepository = deps.themeRepository,
                            profileRepository = deps.profileRepository,
                            onOpenAppearanceThemes = {
                                appearanceSection = AppearanceSection.THEMES
                                activeDestination = AppDestination.APPEARANCE
                            },
                            onOpenAppearanceToolbar = {
                                appearanceSection = AppearanceSection.FONTS_AND_BAR
                                activeDestination = AppDestination.APPEARANCE
                            },
                            onOpenPrivacy = {
                                settingsCategory = SettingsCategory.PRIVACY
                                activeDestination = AppDestination.SETTINGS
                            }
                        )
                        AppDestination.APPEARANCE -> AppearanceScreen(
                            settingsRepository = deps.settingsRepository,
                            themeRepository = deps.themeRepository,
                            initialSection = appearanceSection,
                            onShowMessage = showMessage
                        )
                        AppDestination.TOOLS -> ProductivityManagersScreen(
                            settingsRepository = deps.settingsRepository,
                            clipboardRepository = deps.clipboardRepository,
                            snippetRepository = deps.snippetRepository,
                            shortcutRepository = deps.shortcutRepository,
                            quickContactRepository = deps.quickContactRepository,
                            localGifRepository = deps.localGifRepository,
                            onShowMessage = showMessage
                        )
                        AppDestination.AI -> IntelligenceSettingsScreen(
                            settingsRepository = deps.settingsRepository,
                            modelRepository = deps.modelRepository,
                            modelManager = deps.modelManager,
                            translationEngine = deps.translationEngine,
                            voiceRecognitionEngine = deps.voiceRecognitionEngine,
                            onShowMessage = showMessage
                        )
                        AppDestination.SETTINGS -> SettingsHubScreen(
                            settingsRepository = deps.settingsRepository,
                            profileRepository = deps.profileRepository,
                            clipboardRepository = deps.clipboardRepository,
                            initialCategory = settingsCategory,
                            onShowMessage = showMessage
                        )
                    }
                }
            }
        }
    }
}
