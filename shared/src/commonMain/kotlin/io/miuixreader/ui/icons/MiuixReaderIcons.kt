package io.miuixreader.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Crisp, rounded-stroke HyperOS / Miuix minimalist vector icon set (24x24 viewport).
 * Zero external binary bloat while matching Xiaomi HyperOS stroke weights & rounded geometry.
 */
object MiuixReaderIcons {

    private fun strokeIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

    val Bookshelf: ImageVector by lazy {
        strokeIcon("Bookshelf") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Open book / shelf silhouette
                moveTo(4f, 6.5f)
                curveTo(4f, 5.4f, 4.9f, 4.5f, 6f, 4.5f)
                horizontalLineTo(9.5f)
                curveTo(10.9f, 4.5f, 12f, 5.6f, 12f, 7f)
                verticalLineTo(19.5f)
                curveTo(12f, 18.4f, 11.1f, 17.5f, 10f, 17.5f)
                horizontalLineTo(6f)
                curveTo(4.9f, 17.5f, 4f, 16.6f, 4f, 15.5f)
                close()
                moveTo(20f, 6.5f)
                curveTo(20f, 5.4f, 19.1f, 4.5f, 18f, 4.5f)
                horizontalLineTo(14.5f)
                curveTo(13.1f, 4.5f, 12f, 5.6f, 12f, 7f)
                verticalLineTo(19.5f)
                curveTo(12f, 18.4f, 12.9f, 17.5f, 14f, 17.5f)
                horizontalLineTo(18f)
                curveTo(19.1f, 17.5f, 20f, 16.6f, 20f, 15.5f)
                close()
            }
        }
    }

    val Stats: ImageVector by lazy {
        strokeIcon("Stats") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Three balanced rounded chart bars + baseline
                moveTo(5.5f, 19f)
                verticalLineTo(13.5f)
                moveTo(12f, 19f)
                verticalLineTo(6.5f)
                moveTo(18.5f, 19f)
                verticalLineTo(10.5f)
                moveTo(3.5f, 19.5f)
                horizontalLineTo(20.5f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Minimalist HyperOS dual-slider settings glyph
                moveTo(4f, 7.5f)
                horizontalLineTo(13.5f)
                moveTo(17.5f, 7.5f)
                horizontalLineTo(20f)
                moveTo(4f, 16.5f)
                horizontalLineTo(6.5f)
                moveTo(10.5f, 16.5f)
                horizontalLineTo(20f)
                // Upper knob circle
                moveTo(15.5f, 5.5f)
                arcTo(2f, 2f, 0f, true, true, 15.49f, 5.5f)
                // Lower knob circle
                moveTo(8.5f, 14.5f)
                arcTo(2f, 2f, 0f, true, true, 8.49f, 14.5f)
            }
        }
    }

    val BackChevron: ImageVector by lazy {
        strokeIcon("BackChevron") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15f, 5.5f)
                lineTo(8.5f, 12f)
                lineTo(15f, 18.5f)
            }
        }
    }

    val NextChevron: ImageVector by lazy {
        strokeIcon("NextChevron") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 6f)
                lineTo(15f, 12f)
                lineTo(9f, 18f)
            }
        }
    }

    val TocList: ImageVector by lazy {
        strokeIcon("TocList") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.5f, 6.5f)
                horizontalLineTo(19.5f)
                moveTo(8.5f, 12f)
                horizontalLineTo(19.5f)
                moveTo(8.5f, 17.5f)
                horizontalLineTo(16.5f)
                moveTo(4.5f, 6.5f)
                horizontalLineTo(4.6f)
                moveTo(4.5f, 12f)
                horizontalLineTo(4.6f)
                moveTo(4.5f, 17.5f)
                horizontalLineTo(4.6f)
            }
        }
    }

    val AutoPlay: ImageVector by lazy {
        strokeIcon("AutoPlay") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Outer circle
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                // Inner rounded play triangle
                moveTo(10.2f, 8.8f)
                lineTo(15.6f, 12f)
                lineTo(10.2f, 15.2f)
                close()
            }
        }
    }

    val AutoPause: ImageVector by lazy {
        strokeIcon("AutoPause") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                moveTo(10f, 9.2f)
                verticalLineTo(14.8f)
                moveTo(14f, 9.2f)
                verticalLineTo(14.8f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11f, 4.5f)
                arcTo(6.5f, 6.5f, 0f, true, true, 10.99f, 4.5f)
                moveTo(16f, 16f)
                lineTo(19.8f, 19.8f)
            }
        }
    }

    val SunMoon: ImageVector by lazy {
        strokeIcon("SunMoon") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18.5f, 14.5f)
                arcTo(7.2f, 7.2f, 0f, true, true, 9.5f, 5.5f)
                arcTo(5.6f, 5.6f, 0f, false, false, 18.5f, 14.5f)
                close()
            }
        }
    }

    val SortMenu: ImageVector by lazy {
        strokeIcon("SortMenu") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(7.5f, 12f)
                horizontalLineTo(16.5f)
                moveTo(10.5f, 17f)
                horizontalLineTo(13.5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 5.5f)
                verticalLineTo(18.5f)
                moveTo(5.5f, 12f)
                horizontalLineTo(18.5f)
            }
        }
    }

    val StarFilled: ImageVector by lazy {
        strokeIcon("StarFilled") {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(12f, 3.2f)
                lineTo(14.7f, 8.7f)
                lineTo(20.8f, 9.6f)
                lineTo(16.4f, 13.9f)
                lineTo(17.4f, 20f)
                lineTo(12f, 17.1f)
                lineTo(6.6f, 20f)
                lineTo(7.6f, 13.9f)
                lineTo(3.2f, 9.6f)
                lineTo(9.3f, 8.7f)
                close()
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.2f, 12.5f)
                lineTo(9.8f, 17.1f)
                lineTo(19.0f, 7.6f)
            }
        }
    }

    val SwitchSource: ImageVector by lazy {
        strokeIcon("SwitchSource") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.5f, 7.5f)
                lineTo(4.5f, 12f)
                lineTo(9.5f, 16.5f)
                moveTo(14.5f, 7.5f)
                lineTo(19.5f, 12f)
                lineTo(14.5f, 16.5f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, true, true, 17.3f, 6.7f)
                moveTo(19.5f, 4.5f)
                verticalLineTo(8.5f)
                horizontalLineTo(15.5f)
            }
        }
    }

    val Headphones: ImageVector by lazy {
        strokeIcon("Headphones") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 13.5f)
                verticalLineTo(12f)
                arcTo(8f, 8f, 0f, false, true, 20f, 12f)
                verticalLineTo(13.5f)
                moveTo(4f, 14f)
                horizontalLineTo(6.2f)
                curveTo(7.2f, 14f, 8f, 14.8f, 8f, 15.8f)
                verticalLineTo(18.2f)
                curveTo(8f, 19.2f, 7.2f, 20f, 6.2f, 20f)
                horizontalLineTo(5.2f)
                curveTo(4.5f, 20f, 4f, 19.5f, 4f, 18.8f)
                close()
                moveTo(20f, 14f)
                horizontalLineTo(17.8f)
                curveTo(16.8f, 14f, 16f, 14.8f, 16f, 15.8f)
                verticalLineTo(18.2f)
                curveTo(16f, 19.2f, 16.8f, 20f, 17.8f, 20f)
                horizontalLineTo(18.8f)
                curveTo(19.5f, 20f, 20f, 19.5f, 20f, 18.8f)
                close()
            }
        }
    }
}
