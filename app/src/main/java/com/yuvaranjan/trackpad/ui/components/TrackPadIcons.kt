package com.yuvaranjan.trackpad.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object TrackPadIcons {

    private fun buildIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float = 1.8f,
        pathBuilder: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathBuilder
        )
    }

    private fun ImageVector.Builder.fillPath(
        pathBuilder: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
    ) {
        path(
            fill = SolidColor(Color.White),
            stroke = null,
            pathBuilder = pathBuilder
        )
    }

    // --- Mode Icons ---

    val Trackpad: ImageVector by lazy {
        buildIcon("Trackpad") {
            strokePath {
                moveTo(5f, 4f)
                lineTo(19f, 4f)
                quadTo(21f, 4f, 21f, 6f)
                lineTo(21f, 18f)
                quadTo(21f, 20f, 19f, 20f)
                lineTo(5f, 20f)
                quadTo(3f, 20f, 3f, 18f)
                lineTo(3f, 6f)
                quadTo(3f, 4f, 5f, 4f)
                close()
                moveTo(3f, 15.5f)
                lineTo(21f, 15.5f)
                moveTo(12f, 15.5f)
                lineTo(12f, 20f)
            }
        }
    }

    val SPen: ImageVector by lazy {
        buildIcon("SPen") {
            strokePath {
                moveTo(16.5f, 3.5f)
                lineTo(20.5f, 7.5f)
                lineTo(8.5f, 19.5f)
                lineTo(3.5f, 20.5f)
                lineTo(4.5f, 15.5f)
                close()
                moveTo(14f, 6f)
                lineTo(18f, 10f)
            }
        }
    }

    val Media: ImageVector by lazy {
        buildIcon("Media") {
            strokePath {
                moveTo(9f, 18f)
                verticalLineTo(6f)
                lineTo(20f, 4f)
                verticalLineTo(16f)
                moveTo(9f, 18f)
                arcTo(2.5f, 2.5f, 0f, true, true, 4f, 18f)
                arcTo(2.5f, 2.5f, 0f, true, true, 9f, 18f)
                moveTo(20f, 16f)
                arcTo(2.5f, 2.5f, 0f, true, true, 15f, 16f)
                arcTo(2.5f, 2.5f, 0f, true, true, 20f, 16f)
            }
        }
    }

    val Windows: ImageVector by lazy {
        buildIcon("Windows") {
            strokePath {
                // Top-left
                moveTo(3.5f, 5f)
                lineTo(10.5f, 4f)
                verticalLineTo(11f)
                lineTo(3.5f, 11f)
                close()
                // Top-right
                moveTo(13.5f, 3.7f)
                lineTo(20.5f, 3f)
                verticalLineTo(11f)
                lineTo(13.5f, 11f)
                close()
                // Bottom-left
                moveTo(3.5f, 13.5f)
                lineTo(10.5f, 13.5f)
                verticalLineTo(20f)
                lineTo(3.5f, 19f)
                close()
                // Bottom-right
                moveTo(13.5f, 13.5f)
                lineTo(20.5f, 13.5f)
                verticalLineTo(21f)
                lineTo(13.5f, 20.3f)
                close()
            }
        }
    }

    val Gamepad: ImageVector by lazy {
        buildIcon("Gamepad") {
            strokePath {
                moveTo(6f, 8f)
                lineTo(18f, 8f)
                curveTo(20.5f, 8f, 22f, 11f, 21.5f, 15.5f)
                curveTo(21.2f, 17.8f, 19.5f, 19f, 18f, 18f)
                lineTo(15.5f, 15.5f)
                lineTo(8.5f, 15.5f)
                lineTo(6f, 18f)
                curveTo(4.5f, 19f, 2.8f, 17.8f, 2.5f, 15.5f)
                curveTo(2f, 11f, 3.5f, 8f, 6f, 8f)
                close()
                // D-pad
                moveTo(7.5f, 10.5f)
                verticalLineTo(13.5f)
                moveTo(6f, 12f)
                horizontalLineTo(9f)
                // Buttons
                moveTo(16f, 11f)
                lineTo(16.01f, 11f)
                moveTo(18f, 12.5f)
                lineTo(18.01f, 12.5f)
            }
        }
    }

    val SteeringWheel: ImageVector by lazy {
        buildIcon("SteeringWheel") {
            strokePath {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                close()
                moveTo(3.5f, 10.5f)
                lineTo(20.5f, 10.5f)
                moveTo(12f, 10.5f)
                verticalLineTo(21f)
                moveTo(12f, 10.5f)
                arcTo(2f, 2f, 0f, true, true, 11.99f, 10.5f)
            }
        }
    }

    // --- UI Chrome Icons ---

    val Settings: ImageVector by lazy {
        buildIcon("Settings") {
            strokePath {
                moveTo(12f, 9f)
                arcTo(3f, 3f, 0f, true, true, 11.99f, 9f)
                close()
                moveTo(12f, 2.5f)
                verticalLineTo(4.5f)
                moveTo(12f, 19.5f)
                verticalLineTo(21.5f)
                moveTo(4.5f, 12f)
                horizontalLineTo(2.5f)
                moveTo(21.5f, 12f)
                horizontalLineTo(19.5f)
                moveTo(5.3f, 5.3f)
                lineTo(6.7f, 6.7f)
                moveTo(17.3f, 17.3f)
                lineTo(18.7f, 18.7f)
                moveTo(18.7f, 5.3f)
                lineTo(17.3f, 6.7f)
                moveTo(6.7f, 17.3f)
                lineTo(5.3f, 18.7f)
            }
        }
    }

    val Keyboard: ImageVector by lazy {
        buildIcon("Keyboard") {
            strokePath {
                moveTo(4f, 6f)
                lineTo(20f, 6f)
                quadTo(22f, 6f, 22f, 8f)
                lineTo(22f, 16f)
                quadTo(22f, 18f, 20f, 18f)
                lineTo(4f, 18f)
                quadTo(2f, 18f, 2f, 16f)
                lineTo(2f, 8f)
                quadTo(2f, 6f, 4f, 6f)
                close()
                moveTo(6f, 10f)
                horizontalLineTo(7f)
                moveTo(10f, 10f)
                horizontalLineTo(11f)
                moveTo(14f, 10f)
                horizontalLineTo(15f)
                moveTo(18f, 10f)
                horizontalLineTo(18.5f)
                moveTo(7f, 14f)
                horizontalLineTo(17f)
            }
        }
    }

    val Close: ImageVector by lazy {
        buildIcon("Close") {
            strokePath {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        buildIcon("Refresh") {
            strokePath {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, true, true, 17.6f, 6.3f)
                moveTo(20f, 4f)
                verticalLineTo(8.5f)
                horizontalLineTo(15.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        buildIcon("Check") {
            strokePath {
                moveTo(5f, 12.5f)
                lineTo(9.5f, 17f)
                lineTo(19f, 7f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        buildIcon("ChevronDown") {
            strokePath {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }
    }

    val Update: ImageVector by lazy {
        buildIcon("Update") {
            strokePath {
                moveTo(12f, 4f)
                verticalLineTo(15f)
                moveTo(7.5f, 10.5f)
                lineTo(12f, 15f)
                lineTo(16.5f, 10.5f)
                moveTo(5f, 19f)
                horizontalLineTo(19f)
            }
        }
    }

    // --- Media Icons ---

    val Play: ImageVector by lazy {
        buildIcon("Play") {
            fillPath {
                moveTo(7f, 5f)
                lineTo(19f, 12f)
                lineTo(7f, 19f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        buildIcon("Pause") {
            fillPath {
                moveTo(6.5f, 5f)
                horizontalLineTo(10f)
                verticalLineTo(19f)
                horizontalLineTo(6.5f)
                close()
                moveTo(14f, 5f)
                horizontalLineTo(17.5f)
                verticalLineTo(19f)
                horizontalLineTo(14f)
                close()
            }
        }
    }

    val SkipNext: ImageVector by lazy {
        buildIcon("SkipNext") {
            fillPath {
                moveTo(5f, 6f)
                lineTo(14f, 12f)
                lineTo(5f, 18f)
                close()
                moveTo(16.5f, 6f)
                horizontalLineTo(19f)
                verticalLineTo(18f)
                horizontalLineTo(16.5f)
                close()
            }
        }
    }

    val SkipPrevious: ImageVector by lazy {
        buildIcon("SkipPrevious") {
            fillPath {
                moveTo(19f, 6f)
                lineTo(10f, 12f)
                lineTo(19f, 18f)
                close()
                moveTo(5f, 6f)
                horizontalLineTo(7.5f)
                verticalLineTo(18f)
                horizontalLineTo(5f)
                close()
            }
        }
    }

    val Replay10: ImageVector by lazy {
        buildIcon("Replay10") {
            strokePath {
                moveTo(12f, 5f)
                arcTo(7f, 7f, 0f, true, true, 5.5f, 14.5f)
                moveTo(12f, 2.5f)
                lineTo(9f, 5f)
                lineTo(12f, 7.5f)
            }
        }
    }

    val Forward10: ImageVector by lazy {
        buildIcon("Forward10") {
            strokePath {
                moveTo(12f, 5f)
                arcTo(7f, 7f, 0f, true, false, 18.5f, 14.5f)
                moveTo(12f, 2.5f)
                lineTo(15f, 5f)
                lineTo(12f, 7.5f)
            }
        }
    }

    val VolumeHigh: ImageVector by lazy {
        buildIcon("VolumeHigh") {
            strokePath {
                moveTo(4f, 9.5f)
                horizontalLineTo(8f)
                lineTo(13f, 5.5f)
                verticalLineTo(18.5f)
                lineTo(8f, 14.5f)
                horizontalLineTo(4f)
                close()
                moveTo(16.5f, 9f)
                arcTo(4f, 4f, 0f, false, true, 16.5f, 15f)
                moveTo(19f, 6.5f)
                arcTo(7.5f, 7.5f, 0f, false, true, 19f, 17.5f)
            }
        }
    }

    val VolumeMuted: ImageVector by lazy {
        buildIcon("VolumeMuted") {
            strokePath {
                moveTo(4f, 9.5f)
                horizontalLineTo(8f)
                lineTo(13f, 5.5f)
                verticalLineTo(18.5f)
                lineTo(8f, 14.5f)
                horizontalLineTo(4f)
                close()
                moveTo(16.5f, 9.5f)
                lineTo(20.5f, 14.5f)
                moveTo(20.5f, 9.5f)
                lineTo(16.5f, 14.5f)
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        buildIcon("Fullscreen") {
            strokePath {
                moveTo(4f, 9f)
                verticalLineTo(4f)
                horizontalLineTo(9f)
                moveTo(20f, 9f)
                verticalLineTo(4f)
                horizontalLineTo(15f)
                moveTo(4f, 15f)
                verticalLineTo(20f)
                horizontalLineTo(9f)
                moveTo(20f, 15f)
                verticalLineTo(20f)
                horizontalLineTo(15f)
            }
        }
    }

    val Captions: ImageVector by lazy {
        buildIcon("Captions") {
            strokePath {
                moveTo(4f, 6f)
                horizontalLineTo(20f)
                quadTo(22f, 6f, 22f, 8f)
                verticalLineTo(16f)
                quadTo(22f, 18f, 20f, 18f)
                horizontalLineTo(4f)
                quadTo(2f, 18f, 2f, 16f)
                verticalLineTo(8f)
                quadTo(2f, 6f, 4f, 6f)
                close()
                moveTo(9.5f, 10f)
                arcTo(2f, 2f, 0f, true, false, 9.5f, 14f)
                moveTo(16.5f, 10f)
                arcTo(2f, 2f, 0f, true, false, 16.5f, 14f)
            }
        }
    }

    val Stop: ImageVector by lazy {
        buildIcon("Stop") {
            fillPath {
                moveTo(6f, 6f)
                horizontalLineTo(18f)
                verticalLineTo(18f)
                horizontalLineTo(6f)
                close()
            }
        }
    }

    // --- Window Action Icons ---

    val FocusWindow: ImageVector by lazy {
        buildIcon("FocusWindow") {
            strokePath {
                moveTo(14f, 4f)
                horizontalLineTo(20f)
                verticalLineTo(10f)
                moveTo(20f, 4f)
                lineTo(12f, 12f)
                moveTo(10f, 6f)
                horizontalLineTo(5f)
                verticalLineTo(19f)
                horizontalLineTo(18f)
                verticalLineTo(14f)
            }
        }
    }

    val MinimizeWindow: ImageVector by lazy {
        buildIcon("MinimizeWindow") {
            strokePath {
                moveTo(5f, 16f)
                horizontalLineTo(19f)
            }
        }
    }

    val CloseWindow: ImageVector by lazy { Close }

    // --- Digitizer Icons ---

    val AspectRatio: ImageVector by lazy {
        buildIcon("AspectRatio") {
            strokePath {
                moveTo(3f, 6f)
                horizontalLineTo(21f)
                verticalLineTo(18f)
                horizontalLineTo(3f)
                close()
                moveTo(6f, 9f)
                horizontalLineTo(9f)
                verticalLineTo(12f)
                moveTo(18f, 15f)
                horizontalLineTo(15f)
                verticalLineTo(12f)
            }
        }
    }

    val Eraser: ImageVector by lazy {
        buildIcon("Eraser") {
            strokePath {
                moveTo(15f, 4f)
                lineTo(20f, 9f)
                lineTo(10f, 19f)
                horizontalLineTo(5f)
                lineTo(3.5f, 17.5f)
                close()
                moveTo(8f, 11f)
                lineTo(13f, 16f)
            }
        }
    }

    val CursorClick: ImageVector by lazy {
        buildIcon("CursorClick") {
            strokePath {
                moveTo(5f, 4f)
                lineTo(10f, 19f)
                lineTo(12.5f, 13.5f)
                lineTo(18f, 11f)
                close()
            }
        }
    }
}
