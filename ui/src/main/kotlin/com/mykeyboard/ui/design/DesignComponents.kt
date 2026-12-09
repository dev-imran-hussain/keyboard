package com.mykeyboard.ui.design

import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mykeyboard.core.model.FontOption
import com.mykeyboard.core.model.StylishFontStyle
import com.mykeyboard.core.model.ThemeConfig
import com.mykeyboard.core.model.ThemeType
import com.mykeyboard.core.model.ToolbarPreferences
import com.mykeyboard.core.model.TypingPreferences
import com.mykeyboard.core.text.UnicodeFontStyler

/**
 * Primary grouped containment surface built on M3 tone-based Surface Containers.
 */
@Composable
fun ExpressiveSectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    border: BorderStroke? = null,
    cornerRadius: Dp = 20.dp,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

/**
 * Accessible switch row meeting >= 48 dp touch target height, full-row toggleable
 * TalkBack Role.Switch semantics, and clean 8 dp / 4 dp spacing.
 */
@Composable
fun ExpressiveSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled
        )
    }
}

@Composable
fun ExpressiveSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * M3 Expressive selectable container with spring-animated shape morphing
 * (14 dp when active vs 22 dp when idle) and tonal container shift.
 */
@Composable
fun ExpressiveChoiceCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stateLabel: String = if (selected) "Selected" else "Not selected",
    content: @Composable ColumnScope.() -> Unit
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 14.dp else 22.dp,
        animationSpec = MykeyboardMotion.spatialFast(),
        label = "choiceCardRadius"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = MykeyboardMotion.effectDefault(),
        label = "choiceCardBg"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = stateLabel },
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/**
 * Standardized Empty, Loading, Error, and Permission Rationale card
 * with >= 48 dp primary action target.
 */
@Composable
fun StatePlaceholderCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isError: Boolean = false,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val iconTint = if (isError) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }

    ExpressiveSectionCard(
        modifier = modifier,
        containerColor = containerColor,
        contentPadding = 20.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = iconTint.copy(alpha = 0.14f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.height(4.dp))
                if (isError) {
                    OutlinedButton(
                        onClick = onActionClick,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(actionLabel)
                    }
                } else {
                    Button(
                        onClick = onActionClick,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}

@Composable
fun StatusPillBadge(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val textColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * Responsive container enforcing maximum readable content width and horizontal margins
 * across Compact, Medium, Expanded, Large, and Extra-Large screens.
 */
@Composable
fun AdaptiveCenteredColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val metrics = LocalAdaptiveWindowMetrics.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = metrics.paneMaxContentWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = metrics.horizontalMargin, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

/**
 * Canonical adaptive List-Detail / Supporting-Pane layout:
 * - On Expanded / Large / Extra-Large (>= 840 dp), renders two independently scrollable panes side-by-side.
 * - On Compact / Medium (< 840 dp), stacks into a single clean column.
 */
@Composable
fun AdaptiveTwoPaneContent(
    primaryWeight: Float = 0.46f,
    secondaryWeight: Float = 0.54f,
    primaryContent: @Composable ColumnScope.() -> Unit,
    secondaryContent: @Composable ColumnScope.() -> Unit
) {
    val metrics = LocalAdaptiveWindowMetrics.current
    if (metrics.supportsMultiPane) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = metrics.paneMaxContentWidth)
                    .fillMaxSize()
                    .padding(horizontal = metrics.horizontalMargin, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(primaryWeight)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = primaryContent
                )
                Column(
                    modifier = Modifier
                        .weight(secondaryWeight)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = secondaryContent
                )
            }
        }
    } else {
        AdaptiveCenteredColumn {
            primaryContent()
            secondaryContent()
        }
    }
}

/**
 * Interactive proportional keyboard preview card used in Home Studio, Appearance Studio, and Theme Gallery.
 * Mirrors the live IME structure (Top Bar + Emoji/123 Strip + optional Number Row + 4-row QWERTY)
 * using the exact active theme, photo background, typography, spacing, and height aspect ratio.
 */
@Composable
fun InteractiveKeyboardPreview(
    theme: ThemeConfig,
    fontStyle: StylishFontStyle = StylishFontStyle.STANDARD,
    languageLabel: String = "English",
    showNumberRow: Boolean = false,
    overrideFontName: String? = null,
    overrideTypeface: Typeface? = null,
    backgroundBitmap: Bitmap? = null,
    keyGapScale: Float = 1.0f,
    toolbarPrefs: ToolbarPreferences = ToolbarPreferences(),
    typingPrefs: TypingPreferences = TypingPreferences(showNumberRow = showNumberRow, keyGapScale = keyGapScale),
    modifier: Modifier = Modifier,
    height: Dp? = null
) {
    val effectiveNumberRow = typingPrefs.showNumberRow || showNumberRow
    val effectiveGapScale = (typingPrefs.keyGapScale.takeIf { it != 1.0f || keyGapScale == 1.0f } ?: keyGapScale)
        .coerceIn(0.35f, 2.20f)
    val effectiveHeightScale = typingPrefs.keyboardHeightScale.coerceIn(0.55f, 1.35f)
    val effectiveKeySizeScale = typingPrefs.keySizeScale.coerceIn(0.75f, 1.45f)
    val isCompactCard = height != null

    val bgBrush = if (theme.type == ThemeType.GRADIENT) {
        Brush.linearGradient(listOf(Color(theme.backgroundColor), Color(theme.backgroundSecondaryColor)))
    } else {
        Brush.linearGradient(listOf(Color(theme.backgroundColor), Color(theme.backgroundColor)))
    }
    val keyAlpha = 1f - theme.transparency.coerceIn(0f, 0.85f)
    val keyRadius = (theme.keyStyle.cornerRadiusDp * (if (isCompactCard) 0.45f else 0.62f)).dp
    val keyShape = RoundedCornerShape(keyRadius)
    val effectiveFont = overrideFontName ?: theme.fontName
    val fontFamily = if (overrideTypeface != null) {
        FontFamily(overrideTypeface)
    } else {
        when (effectiveFont) {
            FontOption.SERIF.id -> FontFamily.Serif
            FontOption.MONOSPACE.id -> FontFamily.Monospace
            else -> FontFamily.SansSerif
        }
    }
    val hGap = (if (isCompactCard) 4f else 3.2f * effectiveGapScale).dp
    val vGap = (if (isCompactCard) 5f else 4.0f * effectiveGapScale).dp
    val accentBg = Color(theme.accentColor)
    val onAccentColor = if (accentBg.luminance() > 0.36f) Color(0xFF111827) else Color(0xFFFFFFFF)
    val borderModifier = if (theme.showKeyBorders || theme.isRgbAnimated) {
        Modifier.border(0.8.dp, Color(theme.keyBorderColor), keyShape)
    } else {
        Modifier
    }

    val gradStart = toolbarPrefs.toolbarGradientStartColor?.let { Color(it) }
        ?: Color(theme.functionalKeyBackgroundColor).copy(alpha = (keyAlpha * 0.72f).coerceIn(0.24f, 0.85f))
    val gradEnd = toolbarPrefs.toolbarGradientEndColor?.let { Color(it) }
        ?: accentBg.copy(alpha = 0.28f)
    val toolbarBrush = if (toolbarPrefs.toolbarGradientEnabled) {
        Brush.linearGradient(listOf(gradStart, gradEnd))
    } else {
        val c = toolbarPrefs.toolbarGradientStartColor?.let { Color(it) }
            ?: Color(theme.functionalKeyBackgroundColor).copy(alpha = (keyAlpha * 0.55f).coerceIn(0.18f, 0.7f))
        Brush.linearGradient(listOf(c, c))
    }
    val suggestionTextColor = toolbarPrefs.suggestionTextColor?.let { Color(it) }
        ?: Color(theme.keyTextColor)
    val suggestionPillColor = accentBg.copy(alpha = 0.22f)

    val showEmojiStrip = !isCompactCard && toolbarPrefs.showEmojiStrip
    val rowUnits = (if (isCompactCard) 0.55f else 0.72f) +
        (if (showEmojiStrip) 0.52f else 0f) +
        (if (effectiveNumberRow) 0.85f else 0f) +
        4.0f
    val proportionalRatio = (7.25f / (rowUnits * (0.55f + 0.45f * effectiveHeightScale))).coerceIn(1.05f, 2.05f)

    val sizeModifier = if (height != null) {
        modifier.fillMaxWidth().height(height)
    } else {
        modifier.fillMaxWidth().aspectRatio(proportionalRatio)
    }

    val letterTextSize = ((if (isCompactCard) 8.5f else 11.5f) * effectiveKeySizeScale.coerceIn(0.8f, 1.25f)).sp
    val funcTextSize = ((if (isCompactCard) 7.5f else 9.5f) * effectiveKeySizeScale.coerceIn(0.8f, 1.2f)).sp

    val previewDescription = "Keyboard preview using ${theme.name} theme, " +
        "${theme.keyStyle.name.lowercase()} keys, and ${fontStyle.displayLabel} font."

    @Composable
    fun MiniKey(
        label: String,
        modifier: Modifier = Modifier,
        bgColor: Color = Color(theme.keyBackgroundColor).copy(alpha = keyAlpha),
        textColor: Color = Color(theme.keyTextColor),
        fontSize: androidx.compose.ui.unit.TextUnit = letterTextSize,
        shape: RoundedCornerShape = keyShape,
        applyBorder: Boolean = true
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .clip(shape)
                .background(bgColor)
                .then(if (applyBorder) borderModifier else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = textColor,
                fontSize = fontSize,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    Box(
        modifier = sizeModifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgBrush)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .clearAndSetSemantics { contentDescription = previewDescription }
    ) {
        if (backgroundBitmap != null && !backgroundBitmap.isRecycled) {
            Image(
                bitmap = backgroundBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (isCompactCard) 8.dp else 6.dp,
                    end = if (isCompactCard) 8.dp else 6.dp,
                    top = if (isCompactCard) 8.dp else 5.dp,
                    bottom = if (isCompactCard) 8.dp else (4f + typingPrefs.keyboardBottomPaddingDp * 0.25f).coerceIn(4f, 12f).dp
                ),
            verticalArrangement = Arrangement.spacedBy(vGap)
        ) {
            if (isCompactCard) {
                // Classic compact 2-row preview inside Theme Gallery thumbnails
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P").forEach { ch ->
                        MiniKey(
                            label = UnicodeFontStyler.transformKeyLabel(ch, fontStyle),
                            modifier = Modifier.weight(1f),
                            fontSize = 10.sp
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    MiniKey(
                        label = "?123",
                        modifier = Modifier.weight(1.4f),
                        bgColor = Color(theme.functionalKeyBackgroundColor).copy(alpha = keyAlpha),
                        textColor = Color(theme.functionalKeyTextColor),
                        fontSize = 9.5.sp
                    )
                    MiniKey(
                        label = if (theme.type == ThemeType.CUSTOM_PHOTO) "Photo • $languageLabel" else languageLabel,
                        modifier = Modifier.weight(4.6f),
                        fontSize = 9.5.sp,
                        shape = RoundedCornerShape(50)
                    )
                    MiniKey(
                        label = "↵",
                        modifier = Modifier.weight(1.6f),
                        bgColor = accentBg,
                        textColor = onAccentColor,
                        fontSize = 11.sp,
                        shape = RoundedCornerShape(50),
                        applyBorder = false
                    )
                }
            } else {
                // Top Bar Row 1 (Toolbar / Suggestions)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.72f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(toolbarBrush)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "⊞",
                        color = suggestionTextColor,
                        fontSize = funcTextSize,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("smart", "quick", "typing").forEach { sample ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(suggestionPillColor)
                                    .padding(horizontal = 7.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sample,
                                    color = suggestionTextColor,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Text(
                        text = "☺",
                        color = suggestionTextColor.copy(alpha = 0.85f),
                        fontSize = funcTextSize
                    )
                }

                // Top Bar Row 2 (Quick Emoji / 123 Swipe Strip)
                if (showEmojiStrip) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.50f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(theme.functionalKeyBackgroundColor).copy(alpha = (keyAlpha * 0.35f).coerceIn(0.12f, 0.45f)))
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("😊", "😂", "❤️", "🔥", "👍", "🙏").forEach { em ->
                            Text(text = em, fontSize = 9.5.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(theme.keyBackgroundColor).copy(alpha = 0.45f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "123",
                                color = Color(theme.keyTextColor),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Optional Dedicated Number Row
                if (effectiveNumberRow) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(0.85f),
                        horizontalArrangement = Arrangement.spacedBy(hGap)
                    ) {
                        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").forEach { d ->
                            MiniKey(label = d, modifier = Modifier.weight(1f), fontSize = funcTextSize)
                        }
                    }
                }

                // Row 1: Q W E R T Y U I O P
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P").forEach { ch ->
                        MiniKey(
                            label = UnicodeFontStyler.transformKeyLabel(ch, fontStyle),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Row 2: A S D F G H J K L (centered with 0.5f side margins)
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    Spacer(modifier = Modifier.weight(0.5f))
                    listOf("A", "S", "D", "F", "G", "H", "J", "K", "L").forEach { ch ->
                        MiniKey(
                            label = UnicodeFontStyler.transformKeyLabel(ch, fontStyle),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.weight(0.5f))
                }

                // Row 3: Shift + Z X C V B N M + Backspace
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    MiniKey(
                        label = "⇧",
                        modifier = Modifier.weight(1.5f),
                        bgColor = Color(theme.functionalKeyBackgroundColor).copy(alpha = keyAlpha),
                        textColor = Color(theme.functionalKeyTextColor),
                        fontSize = funcTextSize
                    )
                    listOf("Z", "X", "C", "V", "B", "N", "M").forEach { ch ->
                        MiniKey(
                            label = UnicodeFontStyler.transformKeyLabel(ch, fontStyle),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MiniKey(
                        label = "⌫",
                        modifier = Modifier.weight(1.5f),
                        bgColor = Color(theme.functionalKeyBackgroundColor).copy(alpha = keyAlpha),
                        textColor = Color(theme.functionalKeyTextColor),
                        fontSize = funcTextSize
                    )
                }

                // Row 4: ?123, 🌐, ',', Space, '.', ↵
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    MiniKey(
                        label = "?123",
                        modifier = Modifier.weight(1.3f),
                        bgColor = Color(theme.functionalKeyBackgroundColor).copy(alpha = keyAlpha),
                        textColor = Color(theme.functionalKeyTextColor),
                        fontSize = funcTextSize
                    )
                    MiniKey(
                        label = "🌐",
                        modifier = Modifier.weight(1.0f),
                        bgColor = Color(theme.functionalKeyBackgroundColor).copy(alpha = keyAlpha),
                        textColor = Color(theme.functionalKeyTextColor),
                        fontSize = funcTextSize
                    )
                    MiniKey(label = ",", modifier = Modifier.weight(1.0f), fontSize = funcTextSize)
                    MiniKey(
                        label = if (theme.type == ThemeType.CUSTOM_PHOTO) "Photo • $languageLabel" else languageLabel,
                        modifier = Modifier.weight(4.2f),
                        fontSize = funcTextSize,
                        shape = RoundedCornerShape(50)
                    )
                    MiniKey(label = ".", modifier = Modifier.weight(1.0f), fontSize = funcTextSize)
                    MiniKey(
                        label = "↵",
                        modifier = Modifier.weight(1.5f),
                        bgColor = accentBg,
                        textColor = onAccentColor,
                        fontSize = funcTextSize,
                        shape = RoundedCornerShape(50),
                        applyBorder = false
                    )
                }
            }
        }
    }
}

@Composable
fun PrimaryActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = ButtonDefaults.ContentPadding
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
