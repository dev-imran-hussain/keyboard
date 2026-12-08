package com.mykeyboard.ui.design

import android.os.Build
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Android Window Size Classes (5 width tiers, 3 height tiers) evaluated dynamically
 * so phones, foldables, tablets, split-screen, and desktop windows adapt smoothly.
 */
enum class WindowWidthTier {
    COMPACT,      // width < 600 dp
    MEDIUM,       // 600 dp <= width < 840 dp
    EXPANDED,     // 840 dp <= width < 1200 dp
    LARGE,        // 1200 dp <= width < 1600 dp
    EXTRA_LARGE   // width >= 1600 dp
}

enum class WindowHeightTier {
    COMPACT,      // height < 480 dp
    MEDIUM,       // 480 dp <= height < 900 dp
    EXPANDED      // height >= 900 dp
}

@Immutable
data class AdaptiveWindowMetrics(
    val widthDp: Dp = 400.dp,
    val heightDp: Dp = 800.dp,
    val widthTier: WindowWidthTier = WindowWidthTier.COMPACT,
    val heightTier: WindowHeightTier = WindowHeightTier.MEDIUM
) {
    val useNavigationRail: Boolean
        get() = widthTier != WindowWidthTier.COMPACT

    val supportsMultiPane: Boolean
        get() = widthTier == WindowWidthTier.EXPANDED ||
            widthTier == WindowWidthTier.LARGE ||
            widthTier == WindowWidthTier.EXTRA_LARGE

    val horizontalMargin: Dp
        get() = when (widthTier) {
            WindowWidthTier.COMPACT -> 16.dp
            WindowWidthTier.MEDIUM -> 24.dp
            WindowWidthTier.EXPANDED,
            WindowWidthTier.LARGE,
            WindowWidthTier.EXTRA_LARGE -> 28.dp
        }

    val paneMaxContentWidth: Dp
        get() = when (widthTier) {
            WindowWidthTier.COMPACT -> 600.dp
            WindowWidthTier.MEDIUM -> 720.dp
            WindowWidthTier.EXPANDED -> 1080.dp
            WindowWidthTier.LARGE -> 1240.dp
            WindowWidthTier.EXTRA_LARGE -> 1360.dp
        }

    companion object {
        fun from(widthDp: Dp, heightDp: Dp): AdaptiveWindowMetrics {
            val wTier = when {
                widthDp < 600.dp -> WindowWidthTier.COMPACT
                widthDp < 840.dp -> WindowWidthTier.MEDIUM
                widthDp < 1200.dp -> WindowWidthTier.EXPANDED
                widthDp < 1600.dp -> WindowWidthTier.LARGE
                else -> WindowWidthTier.EXTRA_LARGE
            }
            val hTier = when {
                heightDp < 480.dp -> WindowHeightTier.COMPACT
                heightDp < 900.dp -> WindowHeightTier.MEDIUM
                else -> WindowHeightTier.EXPANDED
            }
            return AdaptiveWindowMetrics(
                widthDp = widthDp,
                heightDp = heightDp,
                widthTier = wTier,
                heightTier = hTier
            )
        }
    }
}

val LocalAdaptiveWindowMetrics = staticCompositionLocalOf { AdaptiveWindowMetrics() }

/**
 * Material 3 Expressive spring-physics motion tokens:
 * - Spatial springs allow gentle natural overshoot for layout, bounds, and shape morphing.
 * - Effect springs avoid overshoot for color, alpha, and tonal transitions.
 */
object MykeyboardMotion {
    fun <T> spatialFast(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> spatialDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.76f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> spatialSlow(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessLow
    )

    fun spatialIntSize(): FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> effectFast(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    fun <T> effectDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
}

/**
 * Mykeyboard Material 3 Expressive palette:
 * Blush Pink & Soft Mauve tonal surfaces paired with >= 4.5:1 text contrast
 * and >= 3:1 component contrast across Dark and Light modes.
 */
private val BrandDarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE8A8C6),
    onPrimary = Color(0xFF4B1934),
    primaryContainer = Color(0xFF6B2E4E),
    onPrimaryContainer = Color(0xFFFFD9EA),
    secondary = Color(0xFFD7BCC9),
    onSecondary = Color(0xFF3B2933),
    secondaryContainer = Color(0xFF523E49),
    onSecondaryContainer = Color(0xFFF5DAE6),
    tertiary = Color(0xFFF0B8A8),
    onTertiary = Color(0xFF4A251B),
    tertiaryContainer = Color(0xFF653B2F),
    onTertiaryContainer = Color(0xFFFFDBD1),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF161014),
    onBackground = Color(0xFFF3EBF0),
    surface = Color(0xFF161014),
    onSurface = Color(0xFFF3EBF0),
    surfaceVariant = Color(0xFF4B3D45),
    onSurfaceVariant = Color(0xFFD2C2CB),
    outline = Color(0xFF9A8B93),
    outlineVariant = Color(0xFF4B3D45),
    scrim = Color(0xFF000000),
    surfaceDim = Color(0xFF120C10),
    surfaceBright = Color(0xFF3B2E36),
    surfaceContainerLowest = Color(0xFF100B0E),
    surfaceContainerLow = Color(0xFF1E171C),
    surfaceContainer = Color(0xFF251C22),
    surfaceContainerHigh = Color(0xFF30252C),
    surfaceContainerHighest = Color(0xFF3B2E36)
)

private val BrandLightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF8E4168),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF8D8E6),
    onPrimaryContainer = Color(0xFF3A1025),
    secondary = Color(0xFF6E5365),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2DCE8),
    onSecondaryContainer = Color(0xFF271722),
    tertiary = Color(0xFF8C4F3E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBD1),
    onTertiaryContainer = Color(0xFF361209),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFDF4F7),
    onBackground = Color(0xFF23171E),
    surface = Color(0xFFFDF4F7),
    onSurface = Color(0xFF23171E),
    surfaceVariant = Color(0xFFEEDCE4),
    onSurfaceVariant = Color(0xFF54424C),
    outline = Color(0xFF85727C),
    outlineVariant = Color(0xFFD8C2CC),
    scrim = Color(0xFF000000),
    surfaceDim = Color(0xFFE6D4DC),
    surfaceBright = Color(0xFFFFF9FB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF0F4),
    surfaceContainer = Color(0xFFF5E6EC),
    surfaceContainerHigh = Color(0xFFEFDCE4),
    surfaceContainerHighest = Color(0xFFE8D2DC)
)

private val MykeyboardTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp
    ),
    // Enforces >= 12 sp legibility floor across all readable metadata labels
    labelSmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    )
)

private val MykeyboardShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MykeyboardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    windowMetrics: AdaptiveWindowMetrics = AdaptiveWindowMetrics(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> BrandDarkColorScheme
        else -> BrandLightColorScheme
    }

    CompositionLocalProvider(LocalAdaptiveWindowMetrics provides windowMetrics) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MykeyboardTypography,
            shapes = MykeyboardShapes,
            content = content
        )
    }
}
