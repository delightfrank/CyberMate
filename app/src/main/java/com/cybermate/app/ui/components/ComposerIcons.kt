package com.cybermate.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object ComposerIcons {

    val Plus: ImageVector by lazy {
        outlineIcon("ComposerPlus") {
            // Vertical bar
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
            }
            // Horizontal bar
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }
    }

    val Mic: ImageVector by lazy {
        outlineIcon("ComposerMic") {
            // Capsule body
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                curveTo(10.34f, 3.5f, 9f, 4.84f, 9f, 6.5f)
                lineTo(9f, 11.5f)
                curveTo(9f, 13.16f, 10.34f, 14.5f, 12f, 14.5f)
                curveTo(13.66f, 14.5f, 15f, 13.16f, 15f, 11.5f)
                lineTo(15f, 6.5f)
                curveTo(15f, 4.84f, 13.66f, 3.5f, 12f, 3.5f)
                close()
            }
            // Outer arc + stem + base
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.75f, 11.2f)
                curveTo(5.75f, 14.7f, 8.55f, 17.4f, 12f, 17.4f)
                curveTo(15.45f, 17.4f, 18.25f, 14.7f, 18.25f, 11.2f)
                moveTo(12f, 17.4f)
                lineTo(12f, 20.5f)
                moveTo(8.8f, 20.5f)
                lineTo(15.2f, 20.5f)
            }
        }
    }

    val SendUp: ImageVector by lazy {
        outlineIcon("ComposerSendUp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 19f)
                lineTo(12f, 5f)
                moveTo(6.5f, 10.5f)
                lineTo(12f, 5f)
                lineTo(17.5f, 10.5f)
            }
        }
    }

    val StopSquare: ImageVector by lazy {
        ImageVector.Builder(
            name = "ComposerStopSquare",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
                moveTo(7.5f, 7.5f)
                lineTo(16.5f, 7.5f)
                lineTo(16.5f, 16.5f)
                lineTo(7.5f, 16.5f)
                close()
            }
        }.build()
    }

    val Camera: ImageVector by lazy {
        outlineIcon("ComposerCamera") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 8.5f)
                curveTo(4f, 7.4f, 4.9f, 6.5f, 6f, 6.5f)
                lineTo(8.2f, 6.5f)
                lineTo(9.6f, 4.6f)
                lineTo(14.4f, 4.6f)
                lineTo(15.8f, 6.5f)
                lineTo(18f, 6.5f)
                curveTo(19.1f, 6.5f, 20f, 7.4f, 20f, 8.5f)
                lineTo(20f, 17.5f)
                curveTo(20f, 18.6f, 19.1f, 19.5f, 18f, 19.5f)
                lineTo(6f, 19.5f)
                curveTo(4.9f, 19.5f, 4f, 18.6f, 4f, 17.5f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 9.6f)
                curveTo(10.0f, 9.6f, 8.4f, 11.2f, 8.4f, 13.2f)
                curveTo(8.4f, 15.2f, 10.0f, 16.8f, 12f, 16.8f)
                curveTo(14.0f, 16.8f, 15.6f, 15.2f, 15.6f, 13.2f)
                curveTo(15.6f, 11.2f, 14.0f, 9.6f, 12f, 9.6f)
                close()
            }
        }
    }

    val Photo: ImageVector by lazy {
        outlineIcon("ComposerPhoto") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 6f)
                curveTo(4.5f, 5.17f, 5.17f, 4.5f, 6f, 4.5f)
                lineTo(18f, 4.5f)
                curveTo(18.83f, 4.5f, 19.5f, 5.17f, 19.5f, 6f)
                lineTo(19.5f, 18f)
                curveTo(19.5f, 18.83f, 18.83f, 19.5f, 18f, 19.5f)
                lineTo(6f, 19.5f)
                curveTo(5.17f, 19.5f, 4.5f, 18.83f, 4.5f, 18f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.2f, 16.6f)
                lineTo(10.0f, 11.8f)
                lineTo(13.6f, 15.2f)
                lineTo(15.8f, 13.1f)
                lineTo(19.0f, 16.6f)
            }
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(9f, 8.2f)
                curveTo(8.3f, 8.2f, 7.8f, 8.7f, 7.8f, 9.4f)
                curveTo(7.8f, 10.1f, 8.3f, 10.6f, 9f, 10.6f)
                curveTo(9.7f, 10.6f, 10.2f, 10.1f, 10.2f, 9.4f)
                curveTo(10.2f, 8.7f, 9.7f, 8.2f, 9f, 8.2f)
                close()
            }
        }
    }

    val Document: ImageVector by lazy {
        outlineIcon("ComposerDocument") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 3.8f)
                lineTo(14.2f, 3.8f)
                lineTo(18f, 7.6f)
                lineTo(18f, 19.2f)
                curveTo(18f, 19.8f, 17.5f, 20.2f, 17f, 20.2f)
                lineTo(7f, 20.2f)
                curveTo(6.5f, 20.2f, 6f, 19.8f, 6f, 19.2f)
                lineTo(6f, 4.8f)
                curveTo(6f, 4.2f, 6.5f, 3.8f, 7f, 3.8f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 4.0f)
                lineTo(14f, 7.8f)
                lineTo(17.8f, 7.8f)
                moveTo(9f, 12f)
                lineTo(15f, 12f)
                moveTo(9f, 15.5f)
                lineTo(13.5f, 15.5f)
            }
        }
    }

    val CloseSmall: ImageVector by lazy {
        outlineIcon("ComposerCloseSmall") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7f, 7f)
                lineTo(17f, 17f)
                moveTo(17f, 7f)
                lineTo(7f, 17f)
            }
        }
    }

    private inline fun outlineIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()
}
