package com.fastkeyboard.ui.design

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
object FastKeyboardMotion {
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
 * Static FastKeyboard brand palette fallback (Teal + Deep Slate + Sky Cyan)
 * used on Android < 12 or when dynamic wallpaper color is disabled/unavailable,
 * preserving >= 4.5:1 text contrast and >= 3:1 UI component contrast.
 */
private val BrandDarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF4FD8CE),
    onPrimary = Color(0xFF003734),
    primaryContainer = Color(0xFF00504C),
    onPrimaryContainer = Color(0xFF8FF5EC),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF003547),
    secondaryContainer = Color(0xFF144A61),
    onSecondaryContainer = Color(0xFFC8ECFF),
    tertiary = Color(0xFFA7B8F8),
    onTertiary = Color(0xFF122359),
    tertiaryContainer = Color(0xFF283A73),
    onTertiaryContainer = Color(0xFFDCE2FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0D1014),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF0D1014),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF3A434D),
    onSurfaceVariant = Color(0xFFBFC8D4),
    outline = Color(0xFF8993A0),
    outlineVariant = Color(0xFF3A434D),
    scrim = Color(0xFF000000),
    surfaceDim = Color(0xFF0B0E12),
    surfaceBright = Color(0xFF2F353E),
    surfaceContainerLowest = Color(0xFF090B0E),
    surfaceContainerLow = Color(0xFF13171D),
    surfaceContainer = Color(0xFF181D24),
    surfaceContainerHigh = Color(0xFF212730),
    surfaceContainerHighest = Color(0xFF2B323D)
)

private val BrandLightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF006A64),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9DF2EA),
    onPrimaryContainer = Color(0xFF00201E),
    secondary = Color(0xFF0B6185),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC5E8FF),
    onSecondaryContainer = Color(0xFF001E2C),
    tertiary = Color(0xFF425590),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDCE2FF),
    onTertiaryContainer = Color(0xFF00154B),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF161B21),
    surface = Color(0xFFF6F8FB),
    onSurface = Color(0xFF161B21),
    surfaceVariant = Color(0xFFDDE3EC),
    onSurfaceVariant = Color(0xFF414A55),
    outline = Color(0xFF707985),
    outlineVariant = Color(0xFFC2C9D4),
    scrim = Color(0xFF000000),
    surfaceDim = Color(0xFFD7DCE3),
    surfaceBright = Color(0xFFF9FBFE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4F8),
    surfaceContainer = Color(0xFFEAEFF5),
    surfaceContainerHigh = Color(0xFFE3E9F0),
    surfaceContainerHighest = Color(0xFFDCE3EB)
)

private val FastKeyboardTypography = Typography(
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

private val FastKeyboardShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FastKeyboardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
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
            typography = FastKeyboardTypography,
            shapes = FastKeyboardShapes,
            content = content
        )
    }
}
