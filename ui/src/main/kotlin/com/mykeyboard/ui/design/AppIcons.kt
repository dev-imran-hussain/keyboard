package com.mykeyboard.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight bundled vector icons replacing `material-icons-extended` (~25+ MB DEX savings).
 */
object AppIcons {
    private inline fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    private val fill = SolidColor(Color.Black)

    val AddPhotoAlternate: ImageVector by lazy {
        icon("AddPhotoAlternate") {
            path(fill = fill) {
                moveTo(19f, 7f); verticalLineToRelative(2.99f); horizontalLineToRelative(-2f); verticalLineTo(7f); horizontalLineToRelative(-3f); verticalLineTo(5f); horizontalLineToRelative(3f); verticalLineTo(2f); horizontalLineToRelative(2f); verticalLineToRelative(3f); horizontalLineToRelative(3f); verticalLineToRelative(2f); horizontalLineToRelative(-3f); close()
                moveTo(16f, 11f); verticalLineTo(8f); horizontalLineToRelative(-3f); verticalLineTo(5f); horizontalLineTo(5f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(12f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(12f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineToRelative(-8f); horizontalLineToRelative(-3f); close()
                moveTo(5f, 19f); lineToRelative(3f, -4f); lineToRelative(2f, 3f); lineToRelative(3f, -4f); lineToRelative(4f, 5f); horizontalLineTo(5f); close()
            }
        }
    }

    val ArrowDownward: ImageVector by lazy {
        icon("ArrowDownward") {
            path(fill = fill) {
                moveTo(20f, 12f); lineToRelative(-1.41f, -1.41f); lineTo(13f, 16.17f); verticalLineTo(4f); horizontalLineToRelative(-2f); verticalLineToRelative(12.17f); lineToRelative(-5.58f, -5.59f); lineTo(4f, 12f); lineToRelative(8f, 8f); lineToRelative(8f, -8f); close()
            }
        }
    }

    val ArrowUpward: ImageVector by lazy {
        icon("ArrowUpward") {
            path(fill = fill) {
                moveTo(4f, 12f); lineToRelative(1.41f, 1.41f); lineTo(11f, 7.83f); verticalLineTo(20f); horizontalLineToRelative(2f); verticalLineTo(7.83f); lineToRelative(5.58f, 5.59f); lineTo(20f, 12f); lineToRelative(-8f, -8f); lineToRelative(-8f, 8f); close()
            }
        }
    }

    val AutoAwesome: ImageVector by lazy {
        icon("AutoAwesome") {
            path(fill = fill) {
                moveTo(19f, 9f); lineToRelative(1.25f, -2.75f); lineTo(23f, 5f); lineToRelative(-2.75f, -1.25f); lineTo(19f, 1f); lineToRelative(-1.25f, 2.75f); lineTo(15f, 5f); lineToRelative(2.75f, 1.25f); lineTo(19f, 9f); close()
                moveTo(11.5f, 9.5f); lineTo(9f, 4f); lineTo(6.5f, 9.5f); lineTo(1f, 12f); lineToRelative(5.5f, 2.5f); lineTo(9f, 20f); lineToRelative(2.5f, -5.5f); lineTo(17f, 12f); lineToRelative(-5.5f, -2.5f); close()
                moveTo(19f, 15f); lineToRelative(-1.25f, 2.75f); lineTo(15f, 19f); lineToRelative(2.75f, 1.25f); lineTo(19f, 23f); lineToRelative(1.25f, -2.75f); lineTo(23f, 19f); lineToRelative(-2.75f, -1.25f); lineTo(19f, 15f); close()
            }
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            path(fill = fill) {
                moveTo(11f, 21f); horizontalLineToRelative(-1f); lineToRelative(1f, -7f); horizontalLineTo(7.5f); curveToRelative(-0.58f, 0f, -0.57f, -0.32f, -0.38f, -0.66f); lineTo(13f, 3f); horizontalLineToRelative(1f); lineToRelative(-1f, 7f); horizontalLineToRelative(3.5f); curveToRelative(0.49f, 0f, 0.56f, 0.33f, 0.47f, 0.51f); lineTo(11f, 21f); close()
            }
        }
    }

    val Build: ImageVector by lazy {
        icon("Build") {
            path(fill = fill) {
                moveTo(22.7f, 19f); lineToRelative(-9.1f, -9.1f); curveToRelative(0.9f, -2.3f, 0.4f, -5f, -1.5f, -6.9f); curveToRelative(-2f, -2f, -5f, -2.4f, -7.4f, -1.3f); lineTo(9f, 6f); lineTo(6f, 9f); lineTo(1.6f, 4.7f); curveTo(0.4f, 7.1f, 0.9f, 10.1f, 2.9f, 12.1f); curveToRelative(1.9f, 1.9f, 4.6f, 2.4f, 6.9f, 1.5f); lineToRelative(9.1f, 9.1f); curveToRelative(0.4f, 0.4f, 1f, 0.4f, 1.4f, 0f); lineToRelative(2.3f, -2.3f); curveToRelative(0.5f, -0.4f, 0.5f, -1.1f, 0.1f, -1.4f); close()
            }
        }
    }

    val ContactMail: ImageVector by lazy {
        icon("ContactMail") {
            path(fill = fill) {
                moveTo(21f, 8f); verticalLineTo(7f); lineToRelative(-3f, 2f); lineToRelative(-3f, -2f); verticalLineToRelative(1f); lineToRelative(3f, 2f); lineToRelative(3f, -2f); close()
                moveTo(22f, 3f); horizontalLineTo(2f); curveTo(0.9f, 3f, 0f, 3.9f, 0f, 5f); verticalLineToRelative(14f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(20f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(5f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
                moveTo(8f, 6f); curveToRelative(1.66f, 0f, 3f, 1.34f, 3f, 3f); reflectiveCurveToRelative(-1.34f, 3f, -3f, 3f); reflectiveCurveToRelative(-3f, -1.34f, -3f, -3f); reflectiveCurveToRelative(1.34f, -3f, 3f, -3f); close()
                moveTo(14f, 18f); horizontalLineTo(2f); verticalLineToRelative(-1f); curveToRelative(0f, -2f, 4f, -3.1f, 6f, -3.1f); reflectiveCurveToRelative(6f, 1.1f, 6f, 3.1f); verticalLineToRelative(1f); close()
                moveTo(22f, 12f); horizontalLineToRelative(-8f); verticalLineTo(6f); horizontalLineToRelative(8f); verticalLineToRelative(6f); close()
            }
        }
    }

    val ContentPaste: ImageVector by lazy {
        icon("ContentPaste") {
            path(fill = fill) {
                moveTo(19f, 2f); horizontalLineToRelative(-4.18f); curveTo(14.4f, 0.84f, 13.3f, 0f, 12f, 0f); curveToRelative(-1.3f, 0f, -2.4f, 0.84f, -2.82f, 2f); horizontalLineTo(5f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(16f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(14f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(4f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
                moveTo(12f, 2f); curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f); reflectiveCurveToRelative(-0.45f, 1f, -1f, 1f); reflectiveCurveToRelative(-1f, -0.45f, -1f, -1f); reflectiveCurveToRelative(0.45f, -1f, 1f, -1f); close()
                moveTo(19f, 20f); horizontalLineTo(5f); verticalLineTo(4f); horizontalLineToRelative(2f); verticalLineToRelative(3f); horizontalLineToRelative(10f); verticalLineTo(4f); horizontalLineToRelative(2f); verticalLineToRelative(16f); close()
            }
        }
    }

    val Devices: ImageVector by lazy {
        icon("Devices") {
            path(fill = fill) {
                moveTo(4f, 6f); horizontalLineToRelative(18f); verticalLineTo(4f); horizontalLineTo(4f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(11f); horizontalLineTo(0f); verticalLineToRelative(3f); horizontalLineToRelative(14f); verticalLineToRelative(-3f); horizontalLineTo(4f); verticalLineTo(6f); close()
                moveTo(23f, 8f); horizontalLineToRelative(-6f); curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f); verticalLineToRelative(10f); curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f); horizontalLineToRelative(6f); curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f); verticalLineTo(9f); curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f); close()
                moveTo(22f, 17f); horizontalLineToRelative(-4f); verticalLineToRelative(-7f); horizontalLineToRelative(4f); verticalLineToRelative(7f); close()
            }
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            path(fill = fill) {
                moveTo(5f, 20f); horizontalLineToRelative(14f); verticalLineToRelative(-2f); horizontalLineTo(5f); verticalLineToRelative(2f); close()
                moveTo(19f, 9f); horizontalLineToRelative(-4f); verticalLineTo(3f); horizontalLineTo(9f); verticalLineToRelative(6f); horizontalLineTo(5f); lineToRelative(7f, 7f); lineToRelative(7f, -7f); close()
            }
        }
    }

    val GifBox: ImageVector by lazy {
        icon("GifBox") {
            path(fill = fill) {
                moveTo(19f, 3f); horizontalLineTo(5f); curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f); verticalLineToRelative(14f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(14f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(5f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
                moveTo(10f, 10.5f); horizontalLineTo(8f); verticalLineToRelative(3f); horizontalLineToRelative(1f); verticalLineTo(12f); horizontalLineToRelative(1f); verticalLineToRelative(2f); curveToRelative(0f, 0.55f, -0.45f, 1f, -1f, 1f); horizontalLineTo(7.5f); curveToRelative(-0.55f, 0f, -1f, -0.45f, -1f, -1f); verticalLineToRelative(-4f); curveToRelative(0f, -0.55f, 0.45f, -1f, 1f, -1f); horizontalLineTo(9f); curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f); verticalLineToRelative(0.5f); close()
                moveTo(13f, 15f); horizontalLineToRelative(-1.5f); verticalLineTo(9f); horizontalLineTo(13f); verticalLineToRelative(6f); close()
                moveTo(17.5f, 10.5f); horizontalLineTo(15.5f); verticalLineToRelative(1f); horizontalLineToRelative(1.5f); verticalLineTo(13f); horizontalLineToRelative(-1.5f); verticalLineToRelative(2f); horizontalLineTo(14f); verticalLineTo(9f); horizontalLineToRelative(3.5f); verticalLineToRelative(1.5f); close()
            }
        }
    }

    val Keyboard: ImageVector by lazy {
        icon("Keyboard") {
            path(fill = fill) {
                moveTo(20f, 5f); horizontalLineTo(4f); curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f); lineTo(2f, 17f); curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(16f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(7f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
                moveTo(11f, 8f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineToRelative(-2f); verticalLineTo(8f); close()
                moveTo(11f, 11f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineToRelative(-2f); verticalLineToRelative(-2f); close()
                moveTo(8f, 8f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineTo(8f); verticalLineTo(8f); close()
                moveTo(8f, 11f); horizontalLineToRelative(2f); verticalLineToRelative(2f); horizontalLineTo(8f); verticalLineToRelative(-2f); close()
                moveTo(7f, 13f); horizontalLineTo(5f); verticalLineToRelative(-2f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
                moveTo(7f, 10f); horizontalLineTo(5f); verticalLineTo(8f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
                moveTo(16f, 17f); horizontalLineTo(8f); verticalLineToRelative(-2f); horizontalLineToRelative(8f); verticalLineToRelative(2f); close()
                moveTo(16f, 13f); horizontalLineToRelative(-2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
                moveTo(16f, 10f); horizontalLineToRelative(-2f); verticalLineTo(8f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
                moveTo(19f, 13f); horizontalLineToRelative(-2f); verticalLineToRelative(-2f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
                moveTo(19f, 10f); horizontalLineToRelative(-2f); verticalLineTo(8f); horizontalLineToRelative(2f); verticalLineToRelative(2f); close()
            }
        }
    }

    val Language: ImageVector by lazy {
        icon("Language") {
            path(fill = fill) {
                moveTo(11.99f, 2f); curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f); reflectiveCurveToRelative(4.47f, 10f, 9.99f, 10f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f); reflectiveCurveTo(17.52f, 2f, 11.99f, 2f); close()
                moveTo(18.92f, 8f); horizontalLineToRelative(-2.95f); curveToRelative(-0.32f, -1.25f, -0.78f, -2.45f, -1.38f, -3.56f); curveToRelative(1.84f, 0.63f, 3.37f, 1.91f, 4.33f, 3.56f); close()
                moveTo(12f, 4.04f); curveToRelative(0.83f, 1.2f, 1.48f, 2.53f, 1.91f, 3.96f); horizontalLineToRelative(-3.82f); curveToRelative(0.43f, -1.43f, 1.08f, -2.76f, 1.91f, -3.96f); close()
                moveTo(4.26f, 14f); curveTo(4.1f, 13.36f, 4f, 12.69f, 4f, 12f); reflectiveCurveToRelative(0.1f, -1.36f, 0.26f, -2f); horizontalLineToRelative(3.38f); curveToRelative(-0.08f, 0.66f, -0.14f, 1.32f, -0.14f, 2f); reflectiveCurveToRelative(0.06f, 1.34f, 0.14f, 2f); horizontalLineTo(4.26f); close()
                moveTo(5.08f, 16f); horizontalLineToRelative(2.95f); curveToRelative(0.32f, 1.25f, 0.78f, 2.45f, 1.38f, 3.56f); curveToRelative(-1.84f, -0.63f, -3.37f, -1.9f, -4.33f, -3.56f); close()
                moveTo(8.03f, 8f); horizontalLineTo(5.08f); curveToRelative(0.96f, -1.66f, 2.49f, -2.93f, 4.33f, -3.56f); curveTo(8.81f, 5.55f, 8.35f, 6.75f, 8.03f, 8f); close()
                moveTo(12f, 19.96f); curveToRelative(-0.83f, -1.2f, -1.48f, -2.53f, -1.91f, -3.96f); horizontalLineToRelative(3.82f); curveToRelative(-0.43f, 1.43f, -1.08f, 2.76f, -1.91f, 3.96f); close()
                moveTo(14.34f, 14f); horizontalLineTo(9.66f); curveToRelative(-0.09f, -0.66f, -0.16f, -1.32f, -0.16f, -2f); reflectiveCurveToRelative(0.07f, -1.35f, 0.16f, -2f); horizontalLineToRelative(4.68f); curveToRelative(0.09f, 0.65f, 0.16f, 1.32f, 0.16f, 2f); reflectiveCurveToRelative(-0.07f, 1.34f, -0.16f, 2f); close()
                moveTo(14.59f, 19.56f); curveToRelative(0.6f, -1.11f, 1.06f, -2.31f, 1.38f, -3.56f); horizontalLineToRelative(2.95f); curveToRelative(-0.96f, 1.65f, -2.49f, 2.93f, -4.33f, 3.56f); close()
                moveTo(16.36f, 14f); curveToRelative(0.08f, -0.66f, 0.14f, -1.32f, 0.14f, -2f); reflectiveCurveToRelative(-0.06f, -1.34f, -0.14f, -2f); horizontalLineToRelative(3.38f); curveToRelative(0.16f, 0.64f, 0.26f, 1.31f, 0.26f, 2f); reflectiveCurveToRelative(-0.1f, 1.36f, -0.26f, 2f); horizontalLineToRelative(-3.38f); close()
            }
        }
    }

    val Mic: ImageVector by lazy {
        icon("Mic") {
            path(fill = fill) {
                moveTo(12f, 14f); curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f); verticalLineTo(5f); curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f); reflectiveCurveTo(9f, 3.34f, 9f, 5f); verticalLineToRelative(6f); curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f); close()
                moveTo(17f, 11f); curveToRelative(0f, 2.76f, -2.24f, 5f, -5f, 5f); reflectiveCurveToRelative(-5f, -2.24f, -5f, -5f); horizontalLineTo(5f); curveToRelative(0f, 3.53f, 2.61f, 6.43f, 6f, 6.92f); verticalLineTo(21f); horizontalLineToRelative(2f); verticalLineToRelative(-3.08f); curveToRelative(3.39f, -0.49f, 6f, -3.39f, 6f, -6.92f); horizontalLineToRelative(-2f); close()
            }
        }
    }

    val Palette: ImageVector by lazy {
        icon("Palette") {
            path(fill = fill) {
                moveTo(12f, 3f); curveToRelative(-4.97f, 0f, -9f, 4.03f, -9f, 9f); curveToRelative(0f, 4.97f, 4.03f, 9f, 9f, 9f); curveToRelative(0.83f, 0f, 1.5f, -0.67f, 1.5f, -1.5f); curveToRelative(0f, -0.39f, -0.15f, -0.74f, -0.39f, -1.01f); curveToRelative(-0.23f, -0.26f, -0.38f, -0.61f, -0.38f, -0.99f); curveToRelative(0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f); horizontalLineTo(16f); curveToRelative(2.76f, 0f, 5f, -2.24f, 5f, -5f); curveToRelative(0f, -4.42f, -4.03f, -8f, -9f, -8f); close()
                moveTo(6.5f, 12f); curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f); reflectiveCurveTo(5.67f, 9f, 6.5f, 9f); reflectiveCurveTo(8f, 9.67f, 8f, 10.5f); reflectiveCurveTo(7.33f, 12f, 6.5f, 12f); close()
                moveTo(9.5f, 8f); curveTo(8.67f, 8f, 8f, 7.33f, 8f, 6.5f); reflectiveCurveTo(8.67f, 5f, 9.5f, 5f); reflectiveCurveTo(11f, 5.67f, 11f, 6.5f); reflectiveCurveTo(10.33f, 8f, 9.5f, 8f); close()
                moveTo(14.5f, 8f); curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f); reflectiveCurveTo(13.67f, 5f, 14.5f, 5f); reflectiveCurveTo(16f, 5.67f, 16f, 6.5f); reflectiveCurveTo(15.33f, 8f, 14.5f, 8f); close()
                moveTo(17.5f, 12f); curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f); reflectiveCurveTo(16.67f, 9f, 17.5f, 9f); reflectiveCurveTo(19f, 9.67f, 19f, 10.5f); reflectiveCurveTo(18.33f, 12f, 17.5f, 12f); close()
            }
        }
    }

    val PushPin: ImageVector by lazy {
        icon("PushPin") {
            path(fill = fill, pathFillType = PathFillType.EvenOdd) {
                moveTo(16f, 9f); verticalLineTo(4f); horizontalLineToRelative(1f); curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f); reflectiveCurveToRelative(-0.45f, -1f, -1f, -1f); horizontalLineTo(7f); curveTo(6.45f, 2f, 6f, 2.45f, 6f, 3f); reflectiveCurveToRelative(0.45f, 1f, 1f, 1f); horizontalLineToRelative(1f); verticalLineToRelative(5f); curveToRelative(0f, 1.66f, -1.34f, 3f, -3f, 3f); verticalLineToRelative(2f); horizontalLineToRelative(5.97f); verticalLineToRelative(7f); lineToRelative(1f, 1f); lineToRelative(1f, -1f); verticalLineToRelative(-7f); horizontalLineTo(19f); verticalLineToRelative(-2f); curveToRelative(-1.66f, 0f, -3f, -1.34f, -3f, -3f); close()
            }
        }
    }

    val RadioButtonUnchecked: ImageVector by lazy {
        icon("RadioButtonUnchecked") {
            path(fill = fill) {
                moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f); reflectiveCurveToRelative(4.48f, 10f, 10f, 10f); reflectiveCurveToRelative(10f, -4.48f, 10f, -10f); reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
                moveTo(12f, 20f); curveToRelative(-4.42f, 0f, -8f, -3.58f, -8f, -8f); reflectiveCurveToRelative(3.58f, -8f, 8f, -8f); reflectiveCurveToRelative(8f, 3.58f, 8f, 8f); reflectiveCurveToRelative(-3.58f, 8f, -8f, 8f); close()
            }
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            path(fill = fill) {
                moveTo(12f, 2f); lineTo(4f, 5f); verticalLineToRelative(6.09f); curveToRelative(0f, 5.05f, 3.41f, 9.76f, 8f, 10.91f); curveToRelative(4.59f, -1.15f, 8f, -5.86f, 8f, -10.91f); verticalLineTo(5f); lineToRelative(-8f, -3f); close()
            }
        }
    }

    val SportsEsports: ImageVector by lazy {
        icon("SportsEsports") {
            path(fill = fill) {
                moveTo(21.58f, 16.09f); lineToRelative(-1.09f, -7.66f); curveTo(20.21f, 6.46f, 18.52f, 5f, 16.53f, 5f); horizontalLineTo(7.47f); curveTo(5.48f, 5f, 3.79f, 6.46f, 3.51f, 8.43f); lineToRelative(-1.09f, 7.66f); curveTo(2.2f, 17.63f, 3.39f, 19f, 4.94f, 19f); curveToRelative(0.68f, 0f, 1.32f, -0.27f, 1.8f, -0.75f); lineTo(9f, 16f); horizontalLineToRelative(6f); lineToRelative(2.25f, 2.25f); curveToRelative(0.48f, 0.48f, 1.13f, 0.75f, 1.8f, 0.75f); curveToRelative(1.56f, 0f, 2.75f, -1.37f, 2.53f, -2.91f); close()
                moveTo(11f, 11f); horizontalLineTo(9f); verticalLineToRelative(2f); horizontalLineTo(8f); verticalLineToRelative(-2f); horizontalLineTo(6f); verticalLineToRelative(-1f); horizontalLineToRelative(2f); verticalLineTo(8f); horizontalLineToRelative(1f); verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineToRelative(1f); close()
                moveTo(15f, 10f); curveToRelative(-0.55f, 0f, -1f, -0.45f, -1f, -1f); reflectiveCurveToRelative(0.45f, -1f, 1f, -1f); reflectiveCurveToRelative(1f, 0.45f, 1f, 1f); reflectiveCurveToRelative(-0.45f, 1f, -1f, 1f); close()
                moveTo(17f, 13f); curveToRelative(-0.55f, 0f, -1f, -0.45f, -1f, -1f); reflectiveCurveToRelative(0.45f, -1f, 1f, -1f); reflectiveCurveToRelative(1f, 0.45f, 1f, 1f); reflectiveCurveToRelative(-0.45f, 1f, -1f, 1f); close()
            }
        }
    }

    val Translate: ImageVector by lazy {
        icon("Translate") {
            path(fill = fill) {
                moveTo(12.87f, 15.07f); lineToRelative(-2.54f, -2.51f); lineToRelative(0.03f, -0.03f); curveToRelative(1.74f, -1.94f, 2.98f, -4.17f, 3.71f, -6.53f); horizontalLineTo(17f); verticalLineTo(4f); horizontalLineToRelative(-7f); verticalLineTo(2f); horizontalLineTo(8f); verticalLineToRelative(2f); horizontalLineTo(1f); verticalLineToRelative(1.99f); horizontalLineToRelative(11.17f); curveTo(11.5f, 7.92f, 10.44f, 9.75f, 9f, 11.35f); curveTo(8.07f, 10.32f, 7.3f, 9.19f, 6.69f, 8f); horizontalLineToRelative(-2f); curveToRelative(0.73f, 1.63f, 1.73f, 3.17f, 2.98f, 4.56f); lineToRelative(-5.09f, 5.02f); lineTo(4f, 19f); lineToRelative(5f, -5f); lineToRelative(3.11f, 3.11f); lineToRelative(0.76f, -2.04f); close()
                moveTo(18.5f, 10f); horizontalLineToRelative(-2f); lineTo(12f, 22f); horizontalLineToRelative(2f); lineToRelative(1.12f, -3f); horizontalLineToRelative(4.75f); lineTo(21f, 22f); horizontalLineToRelative(2f); lineToRelative(-4.5f, -12f); close()
                moveTo(15.88f, 17f); lineToRelative(1.62f, -4.33f); lineTo(19.12f, 17f); horizontalLineToRelative(-3.24f); close()
            }
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            path(fill = fill) {
                moveTo(3f, 17f); verticalLineToRelative(2f); horizontalLineToRelative(6f); verticalLineToRelative(-2f); horizontalLineTo(3f); close()
                moveTo(3f, 5f); verticalLineToRelative(2f); horizontalLineToRelative(10f); verticalLineTo(5f); horizontalLineTo(3f); close()
                moveTo(13f, 21f); verticalLineToRelative(-2f); horizontalLineToRelative(8f); verticalLineToRelative(-2f); horizontalLineToRelative(-8f); verticalLineToRelative(-2f); horizontalLineToRelative(-2f); verticalLineToRelative(6f); horizontalLineToRelative(2f); close()
                moveTo(7f, 9f); verticalLineToRelative(2f); horizontalLineTo(3f); verticalLineToRelative(2f); horizontalLineToRelative(4f); verticalLineToRelative(2f); horizontalLineToRelative(2f); verticalLineTo(9f); horizontalLineTo(7f); close()
                moveTo(21f, 13f); verticalLineToRelative(-2f); horizontalLineTo(11f); verticalLineToRelative(2f); horizontalLineToRelative(10f); close()
                moveTo(15f, 9f); horizontalLineToRelative(2f); verticalLineTo(7f); horizontalLineToRelative(4f); verticalLineTo(5f); horizontalLineToRelative(-4f); verticalLineTo(3f); horizontalLineToRelative(-2f); verticalLineToRelative(6f); close()
            }
        }
    }

    val UploadFile: ImageVector by lazy {
        icon("UploadFile") {
            path(fill = fill) {
                moveTo(14f, 2f); horizontalLineTo(6f); curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f); lineTo(4f, 20f); curveToRelative(0f, 1.1f, 0.89f, 2f, 1.99f, 2f); horizontalLineTo(18f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f); verticalLineTo(8f); lineToRelative(-6f, -6f); close()
                moveTo(13f, 15f); verticalLineToRelative(4f); horizontalLineToRelative(-2f); verticalLineToRelative(-4f); horizontalLineTo(8f); lineToRelative(4.01f, -4f); lineTo(16f, 15f); horizontalLineToRelative(-3f); close()
                moveTo(13f, 9f); verticalLineTo(3.5f); lineTo(18.5f, 9f); horizontalLineTo(13f); close()
            }
        }
    }

    val Vibration: ImageVector by lazy {
        icon("Vibration") {
            path(fill = fill) {
                moveTo(0f, 15f); horizontalLineToRelative(2f); verticalLineTo(9f); horizontalLineTo(0f); verticalLineToRelative(6f); close()
                moveTo(3f, 17f); horizontalLineToRelative(2f); verticalLineTo(7f); horizontalLineTo(3f); verticalLineToRelative(10f); close()
                moveTo(22f, 9f); verticalLineToRelative(6f); horizontalLineToRelative(2f); verticalLineTo(9f); horizontalLineToRelative(-2f); close()
                moveTo(19f, 17f); horizontalLineToRelative(2f); verticalLineTo(7f); horizontalLineToRelative(-2f); verticalLineToRelative(10f); close()
                moveTo(16.5f, 3f); horizontalLineToRelative(-9f); curveTo(6.67f, 3f, 6f, 3.67f, 6f, 4.5f); verticalLineToRelative(15f); curveToRelative(0f, 0.83f, 0.67f, 1.5f, 1.5f, 1.5f); horizontalLineToRelative(9f); curveToRelative(0.83f, 0f, 1.5f, -0.67f, 1.5f, -1.5f); verticalLineToRelative(-15f); curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f); close()
                moveTo(16f, 19f); horizontalLineTo(8f); verticalLineTo(5f); horizontalLineToRelative(8f); verticalLineToRelative(14f); close()
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            path(fill = fill) {
                moveTo(12f, 7f); curveToRelative(2.76f, 0f, 5f, 2.24f, 5f, 5f); curveToRelative(0f, 0.65f, -0.13f, 1.26f, -0.36f, 1.83f); lineToRelative(2.92f, 2.92f); curveToRelative(1.51f, -1.26f, 2.7f, -2.89f, 3.43f, -4.75f); curveToRelative(-1.73f, -4.39f, -6f, -7.5f, -11f, -7.5f); curveToRelative(-1.4f, 0f, -2.74f, 0.25f, -3.98f, 0.7f); lineToRelative(2.16f, 2.16f); curveTo(10.74f, 7.13f, 11.35f, 7f, 12f, 7f); close()
                moveTo(2f, 4.27f); lineToRelative(2.28f, 2.28f); lineToRelative(0.46f, 0.46f); curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1f, 12f); curveToRelative(1.73f, 4.39f, 6f, 7.5f, 11f, 7.5f); curveToRelative(1.55f, 0f, 3.03f, -0.3f, 4.38f, -0.84f); lineToRelative(0.42f, 0.42f); lineTo(19.73f, 22f); lineTo(21f, 20.73f); lineTo(3.27f, 3f); lineTo(2f, 4.27f); close()
                moveTo(7.53f, 9.8f); lineToRelative(1.55f, 1.55f); curveToRelative(-0.05f, 0.21f, -0.08f, 0.43f, -0.08f, 0.65f); curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f); curveToRelative(0.22f, 0f, 0.44f, -0.03f, 0.65f, -0.08f); lineToRelative(1.55f, 1.55f); curveToRelative(-0.67f, 0.33f, -1.41f, 0.53f, -2.2f, 0.53f); curveToRelative(-2.76f, 0f, -5f, -2.24f, -5f, -5f); curveToRelative(0f, -0.79f, 0.2f, -1.53f, 0.53f, -2.2f); close()
            }
        }
    }
}
