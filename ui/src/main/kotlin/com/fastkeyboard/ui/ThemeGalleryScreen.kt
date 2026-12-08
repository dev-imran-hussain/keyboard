package com.fastkeyboard.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.fastkeyboard.core.model.FontOption
import com.fastkeyboard.core.model.KeyStyle
import com.fastkeyboard.core.model.ThemeConfig
import com.fastkeyboard.core.model.ThemeType
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.themes.ThemeRepository
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun ThemeGalleryScreen(
    settingsRepository: SettingsRepository,
    themeRepository: ThemeRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val themes by themeRepository.themes.collectAsState()
    val scope = rememberCoroutineScope()

    val activeTheme = remember(settings.activeThemeId, themes) {
        themeRepository.getThemeOrDefault(settings.activeThemeId)
    }

    var showCustomizer by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    // Customizer draft state
    var customName by remember { mutableStateOf("My Theme") }
    var draftStyle by remember { mutableStateOf(activeTheme.keyStyle) }
    var draftTransparency by remember { mutableFloatStateOf(activeTheme.transparency) }
    var draftBorders by remember { mutableStateOf(activeTheme.showKeyBorders) }
    var draftFont by remember { mutableStateOf(activeTheme.fontName ?: FontOption.DEFAULT.id) }
    var draftCustomFontPath by remember { mutableStateOf<String?>(activeTheme.customFontPath) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            showCustomizer = true
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImporting = true
            scope.launch {
                val res = themeRepository.importCustomFont(uri)
                isImporting = false
                res.onSuccess { relPath ->
                    draftFont = FontOption.CUSTOM.id
                    draftCustomFontPath = relPath
                    onShowMessage("Custom font imported")
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to import font file")
                }
            }
        }
    }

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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Active Theme Preview",
                    style = MaterialTheme.typography.titleMedium
                )
                MiniKeyboardPreview(theme = activeTheme)
                Text(
                    text = "${activeTheme.name} • ${activeTheme.keyStyle.name.lowercase().replaceFirstChar { it.uppercase() }} keys",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { photoPicker.launch(arrayOf("image/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Photo Theme")
                    }
                    OutlinedButton(
                        onClick = {
                            customName = "${activeTheme.name} Custom"
                            draftStyle = activeTheme.keyStyle
                            draftTransparency = activeTheme.transparency
                            draftBorders = activeTheme.showKeyBorders
                            draftFont = activeTheme.fontName ?: FontOption.DEFAULT.id
                            draftCustomFontPath = activeTheme.customFontPath
                            selectedPhotoUri = null
                            showCustomizer = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Customize")
                    }
                }
            }
        }

        if (activeTheme.isRgbAnimated) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("RGB Border Animation", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Optional animation; pausing saves battery and CPU when typing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.rgbAnimationsEnabled,
                            onCheckedChange = { enabled ->
                                settingsRepository.update {
                                    it.copy(appearance = it.appearance.copy(rgbAnimationsEnabled = enabled))
                                }
                            }
                        )
                    }
                }
            }
        }

        Text(
            text = "Theme Gallery",
            style = MaterialTheme.typography.titleMedium
        )

        if (themes.isEmpty()) {
            Text(
                text = "No themes available.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            themes.forEach { theme ->
                val isSelected = theme.id == activeTheme.id
                ThemeGalleryItemCard(
                    theme = theme,
                    isSelected = isSelected,
                    onSelect = {
                        settingsRepository.update {
                            it.copy(appearance = it.appearance.copy(activeThemeId = theme.id))
                        }
                    },
                    onDelete = if (!theme.isBuiltIn) {
                        {
                            scope.launch {
                                themeRepository.deleteCustomTheme(theme.id)
                                if (settings.activeThemeId == theme.id) {
                                    settingsRepository.update {
                                        it.copy(appearance = it.appearance.copy(activeThemeId = "built_in_dark"))
                                    }
                                }
                                onShowMessage("Deleted theme ${theme.name}")
                            }
                        }
                    } else {
                        null
                    }
                )
            }
        }
    }

    if (showCustomizer) {
        AlertDialog(
            onDismissRequest = { if (!isImporting) showCustomizer = false },
            title = {
                Text(if (selectedPhotoUri != null) "Create Photo Theme" else "Customize Theme")
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Theme Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Key Shape", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyStyle.entries.forEach { style ->
                            FilterChip(
                                selected = draftStyle == style,
                                onClick = { draftStyle = style },
                                label = { Text(style.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show Key Borders")
                        Switch(checked = draftBorders, onCheckedChange = { draftBorders = it })
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Key Transparency")
                            Text("${(draftTransparency * 100).roundToInt()}%")
                        }
                        Slider(
                            value = draftTransparency,
                            onValueChange = { draftTransparency = it },
                            valueRange = 0f..0.85f
                        )
                    }

                    Text("Key Font", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            FontOption.DEFAULT,
                            FontOption.MEDIUM,
                            FontOption.SERIF,
                            FontOption.MONOSPACE
                        ).forEach { opt ->
                            FilterChip(
                                selected = draftFont == opt.id,
                                onClick = { draftFont = opt.id },
                                label = { Text(opt.displayName) }
                            )
                        }
                        OutlinedButton(
                            onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "*/*")) },
                            enabled = !isImporting
                        ) {
                            Text(if (draftFont == FontOption.CUSTOM.id) "Custom Font Ready (Replace)" else "Import .TTF / .OTF Font")
                        }
                    }

                    if (isImporting) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Text("Processing asset safely...")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isImporting,
                    onClick = {
                        isImporting = true
                        scope.launch {
                            val photo = selectedPhotoUri
                            val result = if (photo != null) {
                                themeRepository.createCustomPhotoTheme(
                                    name = customName,
                                    sourceUri = photo,
                                    keyStyle = draftStyle,
                                    transparency = draftTransparency,
                                    showKeyBorders = draftBorders,
                                    fontName = draftFont,
                                    customFontPath = draftCustomFontPath
                                )
                            } else {
                                val derived = activeTheme.copy(
                                    id = "custom_${UUID.randomUUID()}",
                                    name = customName.trim().ifEmpty { "Custom Theme" },
                                    keyStyle = draftStyle,
                                    transparency = draftTransparency,
                                    showKeyBorders = draftBorders,
                                    fontName = draftFont,
                                    customFontPath = draftCustomFontPath,
                                    isBuiltIn = false,
                                    createdAt = System.currentTimeMillis()
                                )
                                themeRepository.saveCustomTheme(derived)
                            }
                            isImporting = false
                            result.onSuccess { saved ->
                                settingsRepository.update {
                                    it.copy(appearance = it.appearance.copy(activeThemeId = saved.id))
                                }
                                showCustomizer = false
                                onShowMessage("Applied theme ${saved.name}")
                            }.onFailure { err ->
                                onShowMessage(err.message ?: "Could not save theme")
                            }
                        }
                    }
                ) {
                    Text("Save & Apply")
                }
            },
            dismissButton = {
                TextButton(enabled = !isImporting, onClick = { showCustomizer = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ThemeGalleryItemCard(
    theme: ThemeConfig,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniKeyboardPreview(theme = theme)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(theme.name, style = MaterialTheme.typography.titleSmall)
                    val subtitle = buildString {
                        append(theme.type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() })
                        append(" • ")
                        append(theme.keyStyle.name.lowercase().replaceFirstChar { it.uppercase() })
                        if (theme.transparency > 0.01f) {
                            append(" • ${(theme.transparency * 100).roundToInt()}% transparent")
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Active",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete custom theme")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiniKeyboardPreview(theme: ThemeConfig) {
    val bgBrush = if (theme.type == ThemeType.GRADIENT) {
        Brush.linearGradient(listOf(Color(theme.backgroundColor), Color(theme.backgroundSecondaryColor)))
    } else {
        Brush.linearGradient(listOf(Color(theme.backgroundColor), Color(theme.backgroundColor)))
    }
    val keyAlpha = 1f - theme.transparency.coerceIn(0f, 0.85f)
    val keyShape = RoundedCornerShape(theme.keyStyle.cornerRadiusDp.dp)
    val fontFamily = when (theme.fontName) {
        FontOption.SERIF.id -> FontFamily.Serif
        FontOption.MONOSPACE.id -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgBrush)
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P").forEach { ch ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(keyShape)
                            .background(Color(theme.keyBackgroundColor).copy(alpha = keyAlpha)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ch,
                            color = Color(theme.keyTextColor),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.4f)
                        .fillMaxSize()
                        .clip(keyShape)
                        .background(Color(theme.functionalKeyBackgroundColor).copy(alpha = keyAlpha)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("?123", color = Color(theme.functionalKeyTextColor), style = MaterialTheme.typography.labelSmall)
                }
                Box(
                    modifier = Modifier
                        .weight(4.6f)
                        .fillMaxSize()
                        .clip(keyShape)
                        .background(Color(theme.keyBackgroundColor).copy(alpha = keyAlpha)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (theme.type == ThemeType.CUSTOM_PHOTO) "Photo Bg" else "FastKeyboard",
                        color = Color(theme.keyTextColor),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.6f)
                        .fillMaxSize()
                        .clip(keyShape)
                        .background(Color(theme.accentColor)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("↵", color = Color(theme.keyTextColor), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
