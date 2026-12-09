package com.mykeyboard.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.LaunchedEffect
import com.mykeyboard.core.model.FontOption
import com.mykeyboard.core.model.ThemeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import androidx.compose.material.icons.rounded.Settings
import com.mykeyboard.ui.design.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.mykeyboard.language.LanguagePackRegistry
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
    var activeThemePhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val resolvedTypeface = remember(
        settings.appearance.overrideFontName,
        settings.appearance.overrideCustomFontPath,
        activeTheme.fontName,
        activeTheme.customFontPath
    ) {
        val fName = settings.appearance.overrideFontName ?: activeTheme.fontName
        val fPath = if (settings.appearance.overrideFontName != null) {
            if (settings.appearance.overrideFontName == FontOption.CUSTOM.id) {
                settings.appearance.overrideCustomFontPath
            } else {
                null
            }
        } else {
            activeTheme.customFontPath
        }
        val absPath = if (fName == FontOption.CUSTOM.id) themeRepository.resolveFontPath(fPath) else null
        if (absPath != null) runCatching { Typeface.createFromFile(absPath) }.getOrNull() else null
    }

    LaunchedEffect(activeTheme.backgroundPath, activeTheme.type) {
        val bgPath = if (activeTheme.type == ThemeType.CUSTOM_PHOTO) {
            themeRepository.resolveBackgroundPath(activeTheme.backgroundPath)
        } else {
            null
        }
        activeThemePhotoBitmap = if (bgPath != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = 2
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeFile(bgPath, opts)
                }.getOrNull()
            }
        } else {
            null
        }
    }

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
                    overrideFontName = settings.appearance.overrideFontName,
                    overrideTypeface = resolvedTypeface,
                    backgroundBitmap = activeThemePhotoBitmap,
                    keyGapScale = settings.typing.keyGapScale,
                    toolbarPrefs = settings.toolbar,
                    typingPrefs = settings.typing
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
                        Icon(AppIcons.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Themes & Gradient")
                    }
                    OutlinedButton(
                        onClick = onOpenAppearanceToolbar,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(AppIcons.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sizing, Fonts & Bar")
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPillBadge(label = "Keys ${(settings.typing.keySizeScale * 100).roundToInt()}%", active = false)
                    StatusPillBadge(label = "Height ${(settings.typing.keyboardHeightScale * 100).roundToInt()}%", active = false)
                    StatusPillBadge(label = if (settings.typing.swipeTypingEnabled) "Swipe On" else "Swipe Off", active = settings.typing.swipeTypingEnabled)
                    StatusPillBadge(label = if (settings.toolbar.showEmojiStrip) "Emoji Bar On" else "Emoji Bar Off", active = settings.toolbar.showEmojiStrip)
                }

                Text(
                    text = "Quick Language",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguagePackRegistry.descriptors.forEach { pack ->
                        FilterChip(
                            selected = settings.activeLanguage == pack.id,
                            onClick = {
                                settingsRepository.update { cur ->
                                    val ensured = if (pack.id in cur.enabledLanguages) {
                                        cur.enabledLanguages
                                    } else {
                                        cur.enabledLanguages + pack.id
                                    }
                                    cur.copy(
                                        language = cur.language.copy(
                                            activeLanguage = pack.id,
                                            enabledLanguages = ensured
                                        )
                                    )
                                }
                            },
                            label = { Text(pack.nativeName) },
                            modifier = Modifier.heightIn(min = 44.dp)
                        )
                    }
                }

                ExpressiveSwitchRow(
                    title = "Swipe Typing (Glide)",
                    subtitle = "Glide continuously across letters to insert English or Hinglish words offline",
                    checked = settings.typing.swipeTypingEnabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update { it.copy(typing = it.typing.copy(swipeTypingEnabled = enabled)) }
                    }
                )
                ExpressiveSwitchRow(
                    title = "Second Emoji & Number Bar",
                    subtitle = "2-page quick strip above keys (Page 1: Recent emojis, Page 2: 1–0 numbers)",
                    checked = settings.toolbar.showEmojiStrip,
                    onCheckedChange = { enabled ->
                        settingsRepository.update { it.copy(toolbar = it.toolbar.copy(showEmojiStrip = enabled)) }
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
                            imageVector = AppIcons.Keyboard,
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
                            imageVector = AppIcons.Shield,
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
                    Icon(AppIcons.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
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
            imageVector = if (completed) Icons.Rounded.CheckCircle else AppIcons.RadioButtonUnchecked,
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
