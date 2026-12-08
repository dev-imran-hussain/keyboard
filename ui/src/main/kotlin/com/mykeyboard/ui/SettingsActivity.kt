package com.mykeyboard.ui

import android.content.Intent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.mykeyboard.core.model.BuiltInThemes
import com.mykeyboard.core.model.KeyboardProfile
import com.mykeyboard.core.model.LanguageId
import com.mykeyboard.core.model.LayoutFormFactor
import com.mykeyboard.core.model.LocalGifItem
import com.mykeyboard.core.model.TypingPreferences
import com.mykeyboard.data.clipboard.ClipboardRepository
import com.mykeyboard.data.clipboard.InMemoryClipboardRepository
import com.mykeyboard.data.models.InMemoryModelRepository
import com.mykeyboard.data.models.ModelRepository
import com.mykeyboard.data.preferences.InMemorySettingsRepository
import com.mykeyboard.data.preferences.SettingsRepository
import com.mykeyboard.data.productivity.EmojiUsageRepository
import com.mykeyboard.data.productivity.InMemoryEmojiUsageRepository
import com.mykeyboard.data.productivity.InMemoryQuickContactRepository
import com.mykeyboard.data.productivity.InMemoryShortcutRepository
import com.mykeyboard.data.productivity.InMemorySnippetRepository
import com.mykeyboard.data.productivity.LocalGifRepository
import com.mykeyboard.data.productivity.QuickContactRepository
import com.mykeyboard.data.productivity.ShortcutRepository
import com.mykeyboard.data.productivity.SnippetRepository
import com.mykeyboard.data.profiles.ProfileRepository
import com.mykeyboard.data.themes.InMemoryThemeRepository
import com.mykeyboard.data.themes.ThemeRepository
import com.mykeyboard.intelligence.MlKitTranslationEngine
import com.mykeyboard.intelligence.ModelManager
import com.mykeyboard.intelligence.TranslationEngine
import com.mykeyboard.intelligence.VoiceRecognitionEngine
import com.mykeyboard.ui.design.AdaptiveWindowMetrics
import com.mykeyboard.ui.design.MykeyboardMotion
import com.mykeyboard.ui.design.MykeyboardTheme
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
    val emojiUsageRepository: EmojiUsageRepository? = null,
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
    HOME("Home", "Mykeyboard", Icons.Rounded.Home),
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

    private data class RouteRequest(val tab: String?, val seq: Long)

    private data class ResolvedRoute(
        val destination: AppDestination,
        val appearanceSection: AppearanceSection,
        val settingsCategory: SettingsCategory?
    )

    private var routeSeq = 0L
    private val routeFlow = MutableStateFlow(RouteRequest(null, 0L))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val deps = (applicationContext as? SettingsDependenciesProvider)
            ?.provideSettingsDependencies()
            ?: fallbackDependencies()

        routeSeq += 1L
        routeFlow.value = RouteRequest(intent?.getStringExtra("extra_start_tab"), routeSeq)

        setContent {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val windowMetrics = remember(maxWidth, maxHeight) {
                    AdaptiveWindowMetrics.from(maxWidth, maxHeight)
                }
                val latestRoute by routeFlow.collectAsState()
                val resolved = remember(latestRoute) { resolveRoute(latestRoute.tab) }
                MykeyboardTheme(windowMetrics = windowMetrics) {
                    MykeyboardCompanionApp(
                        deps = deps,
                        windowMetrics = windowMetrics,
                        routeSeq = latestRoute.seq,
                        initialDestination = resolved.destination,
                        initialAppearanceSection = resolved.appearanceSection,
                        initialSettingsCategory = resolved.settingsCategory
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeSeq += 1L
        routeFlow.value = RouteRequest(intent.getStringExtra("extra_start_tab"), routeSeq)
    }

    private fun resolveRoute(startExtra: String?): ResolvedRoute {
        val destination = when (startExtra) {
            "themes", "toolbar" -> AppDestination.APPEARANCE
            "productivity" -> AppDestination.TOOLS
            "ai" -> AppDestination.AI
            "privacy", "modes", "settings" -> AppDestination.SETTINGS
            else -> AppDestination.HOME
        }
        val appearanceSection = when (startExtra) {
            "toolbar" -> AppearanceSection.FONTS_AND_BAR
            else -> AppearanceSection.THEMES
        }
        val settingsCategory = when (startExtra) {
            "privacy" -> SettingsCategory.PRIVACY
            "modes" -> SettingsCategory.PROFILES_AND_MODES
            else -> null
        }
        return ResolvedRoute(destination, appearanceSection, settingsCategory)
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
private fun MykeyboardCompanionApp(
    deps: SettingsDependencies,
    windowMetrics: AdaptiveWindowMetrics,
    routeSeq: Long,
    initialDestination: AppDestination,
    initialAppearanceSection: AppearanceSection,
    initialSettingsCategory: SettingsCategory?
) {
    var activeDestination by remember { mutableStateOf(initialDestination) }
    var appearanceSection by remember { mutableStateOf(initialAppearanceSection) }
    var settingsCategory by remember { mutableStateOf(initialSettingsCategory) }

    LaunchedEffect(routeSeq) {
        if (routeSeq > 1L) {
            activeDestination = initialDestination
            appearanceSection = initialAppearanceSection
            settingsCategory = initialSettingsCategory
        }
    }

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
                        fadeIn(MykeyboardMotion.effectDefault()) togetherWith
                            fadeOut(MykeyboardMotion.effectFast())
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
                            emojiUsageRepository = deps.emojiUsageRepository,
                            initialCategory = settingsCategory,
                            onShowMessage = showMessage
                        )
                    }
                }
            }
        }
    }
}
