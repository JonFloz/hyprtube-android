package dev.jon.hyprtube.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Exact 24x24 stroke icons from mockup-codigo.html (strokeWidth=2, round caps/joins)
 * plus harmonized icons for retained app features. Zero external icon library dependencies.
 */
object HyprIcons {

    private fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float = 2f,
        pathBuilder: PathBuilder.() -> Unit,
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathBuilder,
        )
    }

    private fun ImageVector.Builder.fillPath(
        pathBuilder: PathBuilder.() -> Unit,
    ) {
        path(
            fill = SolidColor(Color.White),
            pathFillType = PathFillType.NonZero,
            pathBuilder = pathBuilder,
        )
    }

    // M11 4a7 7 0 100 14 7 7 0 000-14zM21 21l-5-5
    val Search: ImageVector by lazy {
        icon("Search") {
            strokePath {
                moveTo(11f, 4f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, 14f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, -14f)
                close()
                moveTo(21f, 21f)
                lineToRelative(-5f, -5f)
            }
        }
    }

    // M4 7h13v13H4zM8 4h12v12M9 10l5 3-5 3z
    val Library: ImageVector by lazy {
        icon("Library") {
            strokePath {
                moveTo(4f, 7f); horizontalLineToRelative(13f); verticalLineToRelative(13f); horizontalLineTo(4f); close()
                moveTo(8f, 4f); horizontalLineToRelative(12f); verticalLineToRelative(12f)
                moveTo(9f, 10f); lineToRelative(5f, 3f); lineToRelative(-5f, 3f); close()
            }
        }
    }

    // M12 3v12M7 11l5 5 5-5M5 21h14
    val Download: ImageVector by lazy {
        icon("Download") {
            strokePath {
                moveTo(12f, 3f); verticalLineToRelative(12f)
                moveTo(7f, 11f); lineToRelative(5f, 5f); lineToRelative(5f, -5f)
                moveTo(5f, 21f); horizontalLineToRelative(14f)
            }
        }
    }

    // M4 7h10M18 7h2M4 17h4M12 17h8M16 4v6M10 14v6
    val Settings: ImageVector by lazy {
        icon("Settings") {
            strokePath {
                moveTo(4f, 7f); horizontalLineToRelative(10f)
                moveTo(18f, 7f); horizontalLineToRelative(2f)
                moveTo(4f, 17f); horizontalLineToRelative(4f)
                moveTo(12f, 17f); horizontalLineToRelative(8f)
                moveTo(16f, 4f); verticalLineToRelative(6f)
                moveTo(10f, 14f); verticalLineToRelative(6f)
            }
        }
    }

    // M6 5v14M19 5l-10 7 10 7z
    val Prev: ImageVector by lazy {
        icon("Prev") {
            strokePath {
                moveTo(6f, 5f); verticalLineToRelative(14f)
                moveTo(19f, 5f); lineToRelative(-10f, 7f); lineToRelative(10f, 7f); close()
            }
        }
    }

    // M18 5v14M5 5l10 7-10 7z
    val Next: ImageVector by lazy {
        icon("Next") {
            strokePath {
                moveTo(18f, 5f); verticalLineToRelative(14f)
                moveTo(5f, 5f); lineToRelative(10f, 7f); lineToRelative(-10f, 7f); close()
            }
        }
    }

    // M8 5v14M16 5v14
    val Pause: ImageVector by lazy {
        icon("Pause") {
            strokePath {
                moveTo(8f, 5f); verticalLineToRelative(14f)
                moveTo(16f, 5f); verticalLineToRelative(14f)
            }
        }
    }

    // Harmonized outline Play matching Prev/Next/Pause stroke language
    val Play: ImageVector by lazy {
        icon("Play") {
            strokePath {
                moveTo(7f, 5f); lineToRelative(12f, 7f); lineToRelative(-12f, 7f); close()
            }
        }
    }

    // M3 6h4l10 12h4M3 18h4L17 6h4M18 3l3 3-3 3M18 15l3 3-3 3
    val Shuffle: ImageVector by lazy {
        icon("Shuffle") {
            strokePath {
                moveTo(3f, 6f); horizontalLineToRelative(4f); lineToRelative(10f, 12f); horizontalLineToRelative(4f)
                moveTo(3f, 18f); horizontalLineToRelative(4f); lineTo(17f, 6f); horizontalLineToRelative(4f)
                moveTo(18f, 3f); lineToRelative(3f, 3f); lineToRelative(-3f, 3f)
                moveTo(18f, 15f); lineToRelative(3f, 3f); lineToRelative(-3f, 3f)
            }
        }
    }

    // M4 12V7h16l-3-3M20 12v5H4l3 3
    val Repeat: ImageVector by lazy {
        icon("Repeat") {
            strokePath {
                moveTo(4f, 12f); verticalLineTo(7f); horizontalLineToRelative(16f); lineToRelative(-3f, -3f)
                moveTo(20f, 12f); verticalLineToRelative(5f); horizontalLineTo(4f); lineToRelative(3f, 3f)
            }
        }
    }

    // Repeat with crisp "1" in the center for LoopMode.ONE
    val RepeatOne: ImageVector by lazy {
        icon("RepeatOne") {
            strokePath {
                moveTo(4f, 12f); verticalLineTo(7f); horizontalLineToRelative(16f); lineToRelative(-3f, -3f)
                moveTo(20f, 12f); verticalLineToRelative(5f); horizontalLineTo(4f); lineToRelative(3f, 3f)
                moveTo(10.8f, 10.6f); lineTo(12.2f, 9.6f); verticalLineTo(14.4f)
            }
        }
    }

    // M12 20L4 12a5 5 0 018-6 5 5 0 018 6z
    val Heart: ImageVector by lazy {
        icon("Heart") {
            strokePath {
                moveTo(12f, 20f)
                lineTo(4f, 12f)
                arcToRelative(5f, 5f, 0f, false, true, 8f, -6f)
                arcToRelative(5f, 5f, 0f, false, true, 8f, 6f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        icon("HeartFilled") {
            fillPath {
                moveTo(12f, 20f)
                lineTo(4f, 12f)
                arcToRelative(5f, 5f, 0f, false, true, 8f, -6f)
                arcToRelative(5f, 5f, 0f, false, true, 8f, 6f)
                close()
            }
        }
    }

    // M12 6a8 8 0 100 16 8 8 0 000-16zM12 10v4M9 2h6
    val Timer: ImageVector by lazy {
        icon("Timer") {
            strokePath {
                moveTo(12f, 6f)
                arcToRelative(8f, 8f, 0f, true, false, 0f, 16f)
                arcToRelative(8f, 8f, 0f, true, false, 0f, -16f)
                close()
                moveTo(12f, 10f); verticalLineToRelative(4f)
                moveTo(9f, 2f); horizontalLineToRelative(6f)
            }
        }
    }

    // M4 18a9 9 0 1116 0M12 15l4-5
    val Speed: ImageVector by lazy {
        icon("Speed") {
            strokePath {
                moveTo(4f, 18f)
                arcToRelative(9f, 9f, 0f, true, true, 16f, 0f)
                moveTo(12f, 15f); lineToRelative(4f, -5f)
            }
        }
    }

    // M6 9l6 6 6-6
    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            strokePath {
                moveTo(6f, 9f); lineToRelative(6f, 6f); lineToRelative(6f, -6f)
            }
        }
    }

    // M6 15l6-6 6 6 (mirror of ChevronDown for queue expand)
    val ChevronUp: ImageVector by lazy {
        icon("ChevronUp") {
            strokePath {
                moveTo(6f, 15f); lineToRelative(6f, -6f); lineToRelative(6f, 6f)
            }
        }
    }

    // Dual up/down sort arrows matching 2.0-stroke language
    val Sort: ImageVector by lazy {
        icon("Sort") {
            strokePath {
                moveTo(8f, 5f); verticalLineTo(19f)
                moveTo(4.5f, 8.5f); lineTo(8f, 5f); lineTo(11.5f, 8.5f)
                moveTo(16f, 19f); verticalLineTo(5f)
                moveTo(12.5f, 15.5f); lineTo(16f, 19f); lineTo(19.5f, 15.5f)
            }
        }
    }

    // M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5
    val Fullscreen: ImageVector by lazy {
        icon("Fullscreen") {
            strokePath {
                moveTo(4f, 9f); verticalLineTo(4f); horizontalLineToRelative(5f)
                moveTo(20f, 9f); verticalLineTo(4f); horizontalLineToRelative(-5f)
                moveTo(4f, 15f); verticalLineToRelative(5f); horizontalLineToRelative(5f)
                moveTo(20f, 15f); verticalLineToRelative(5f); horizontalLineToRelative(-5f)
            }
        }
    }

    val FullscreenExit: ImageVector by lazy {
        icon("FullscreenExit") {
            strokePath {
                moveTo(9f, 4f); verticalLineToRelative(5f); horizontalLineTo(4f)
                moveTo(15f, 4f); verticalLineToRelative(5f); horizontalLineToRelative(5f)
                moveTo(9f, 20f); verticalLineToRelative(-5f); horizontalLineTo(4f)
                moveTo(15f, 20f); verticalLineToRelative(-5f); horizontalLineToRelative(5f)
            }
        }
    }

    // --- Harmonized 2.0-stroke icons for app utilities ---

    val MoreVert: ImageVector by lazy {
        icon("MoreVert") {
            fillPath {
                moveTo(12f, 5f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, 2.8f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, -2.8f); close()
                moveTo(12f, 10.6f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, 2.8f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, -2.8f); close()
                moveTo(12f, 16.2f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, 2.8f); arcToRelative(1.4f, 1.4f, 0f, true, false, 0f, -2.8f); close()
            }
        }
    }

    val QueueHandle: ImageVector by lazy {
        icon("QueueHandle") {
            strokePath {
                moveTo(5f, 8f); horizontalLineToRelative(14f)
                moveTo(5f, 12f); horizontalLineToRelative(14f)
                moveTo(5f, 16f); horizontalLineToRelative(14f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            strokePath {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            strokePath {
                moveTo(5f, 13f); lineTo(10f, 18f); lineTo(19f, 7f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            strokePath {
                moveTo(20f, 11f); arcToRelative(8f, 8f, 0f, true, false, -2.3f, 5.7f)
                moveTo(20f, 4f); verticalLineToRelative(7f); horizontalLineToRelative(-7f)
            }
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            strokePath {
                moveTo(4f, 12f); arcToRelative(8f, 8f, 0f, true, true, 2.3f, 5.7f)
                moveTo(4f, 5f); verticalLineToRelative(7f); horizontalLineToRelative(7f)
            }
        }
    }

    val Link: ImageVector by lazy {
        icon("Link") {
            strokePath {
                moveTo(10f, 13f); arcTo(4f, 4f, 0f, false, false, 15.5f, 13f); lineTo(18f, 10.5f)
                arcTo(3.5f, 3.5f, 0f, false, false, 13f, 5.5f); lineTo(11.5f, 7f)
                moveTo(14f, 11f); arcTo(4f, 4f, 0f, false, false, 8.5f, 11f); lineTo(6f, 13.5f)
                arcTo(3.5f, 3.5f, 0f, false, false, 11f, 18.5f); lineTo(12.5f, 17f)
            }
        }
    }

    val Pip: ImageVector by lazy {
        icon("Pip") {
            strokePath {
                moveTo(3f, 6f); horizontalLineTo(21f); verticalLineTo(18f); horizontalLineTo(3f); close()
                moveTo(12.5f, 11.5f); horizontalLineTo(18.5f); verticalLineTo(15.5f); horizontalLineTo(12.5f); close()
            }
        }
    }

    val AudioBoost: ImageVector by lazy {
        icon("AudioBoost") {
            strokePath {
                moveTo(5f, 10f); verticalLineTo(14f)
                moveTo(9f, 7f); verticalLineTo(17f)
                moveTo(13f, 4.5f); verticalLineTo(19.5f)
                moveTo(17f, 8f); verticalLineTo(16f)
                moveTo(20.5f, 10.5f); verticalLineTo(13.5f)
            }
        }
    }

    val Chapters: ImageVector by lazy {
        icon("Chapters") {
            strokePath {
                moveTo(4f, 6f); horizontalLineTo(6f); moveTo(9f, 6f); horizontalLineTo(20f)
                moveTo(4f, 12f); horizontalLineTo(6f); moveTo(9f, 12f); horizontalLineTo(20f)
                moveTo(4f, 18f); horizontalLineTo(6f); moveTo(9f, 18f); horizontalLineTo(20f)
            }
        }
    }

    val Share: ImageVector by lazy {
        icon("Share") {
            strokePath {
                moveTo(12f, 16f); verticalLineTo(4f)
                moveTo(7f, 9f); lineTo(12f, 4f); lineTo(17f, 9f)
                moveTo(5f, 20f); horizontalLineTo(19f)
            }
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            strokePath {
                moveTo(4f, 7f); horizontalLineTo(20f)
                moveTo(9f, 7f); verticalLineTo(4f); horizontalLineTo(15f); verticalLineTo(7f)
                moveTo(7f, 7f); lineTo(8f, 20f); horizontalLineTo(16f); lineTo(17f, 7f)
            }
        }
    }

    val OpenExternal: ImageVector by lazy {
        icon("OpenExternal") {
            strokePath {
                moveTo(14f, 4f); horizontalLineTo(20f); verticalLineTo(10f)
                moveTo(10f, 14f); lineTo(20f, 4f)
                moveTo(18f, 14f); verticalLineTo(19f); horizontalLineTo(5f); verticalLineTo(6f); horizontalLineTo(10f)
            }
        }
    }

    val MusicNote: ImageVector by lazy {
        icon("MusicNote") {
            strokePath {
                moveTo(9f, 18f); verticalLineTo(6f); lineTo(20f, 4f); verticalLineTo(16f)
                moveTo(6.5f, 18f); arcToRelative(2.5f, 2.5f, 0f, true, false, 0f, 0.01f); close()
                moveTo(17.5f, 16f); arcToRelative(2.5f, 2.5f, 0f, true, false, 0f, 0.01f); close()
            }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            strokePath {
                moveTo(3f, 7f)
                verticalLineTo(18f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
                horizontalLineTo(19f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
                verticalLineTo(9f)
                arcToRelative(2f, 2f, 0f, false, false, -2f, -2f)
                horizontalLineTo(11f)
                lineTo(9f, 5f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
                close()
            }
        }
    }

    val PlaylistAdd: ImageVector by lazy {
        icon("PlaylistAdd") {
            strokePath {
                moveTo(4f, 6f); horizontalLineTo(15f)
                moveTo(4f, 11f); horizontalLineTo(15f)
                moveTo(4f, 16f); horizontalLineTo(11f)
                moveTo(17f, 13f); verticalLineTo(19f)
                moveTo(14f, 16f); horizontalLineTo(20f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        icon("Plus") {
            strokePath {
                moveTo(12f, 5f); verticalLineTo(19f)
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            strokePath {
                moveTo(19f, 12f); horizontalLineTo(5f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        icon("ArrowUp") {
            strokePath {
                moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f)
            }
        }
    }

    val ArrowDown: ImageVector by lazy {
        icon("ArrowDown") {
            strokePath {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }

    // Queue list with music note (≡♪) for opening the independent queue screen
    val QueueMusic: ImageVector by lazy {
        icon("QueueMusic") {
            strokePath {
                moveTo(4f, 6f); horizontalLineTo(18f)
                moveTo(4f, 10.5f); horizontalLineTo(18f)
                moveTo(4f, 15f); horizontalLineTo(12f)
                moveTo(17.5f, 18.5f); verticalLineTo(12.5f); lineTo(21f, 11.5f)
                moveTo(15.5f, 18.5f)
                arcToRelative(2f, 1.8f, 0f, true, false, 0.01f, 0f)
                close()
            }
        }
    }

    // Crisp 2-bar drag handle (=) for queue reordering
    val DragHandle: ImageVector by lazy {
        icon("DragHandle") {
            strokePath {
                moveTo(5f, 9.5f); horizontalLineTo(19f)
                moveTo(5f, 14.5f); horizontalLineTo(19f)
            }
        }
    }

    // Circle with minus (⊖) for one-tap removal from queue
    val RemoveCircle: ImageVector by lazy {
        icon("RemoveCircle") {
            strokePath(strokeWidth = 1.8f) {
                moveTo(12f, 3.5f)
                arcToRelative(8.5f, 8.5f, 0f, true, false, 0f, 17f)
                arcToRelative(8.5f, 8.5f, 0f, true, false, 0f, -17f)
                close()
                moveTo(8.5f, 12f); horizontalLineTo(15.5f)
            }
        }
    }

    // Crosshair / target (⌖) for scrolling to the currently playing track in queue
    val LocateTrack: ImageVector by lazy {
        icon("LocateTrack") {
            strokePath(strokeWidth = 1.9f) {
                moveTo(12f, 6f)
                arcToRelative(6f, 6f, 0f, true, false, 0f, 12f)
                arcToRelative(6f, 6f, 0f, true, false, 0f, -12f)
                close()
                moveTo(12f, 2.5f); verticalLineTo(5.5f)
                moveTo(12f, 18.5f); verticalLineTo(21.5f)
                moveTo(2.5f, 12f); horizontalLineTo(5.5f)
                moveTo(18.5f, 12f); horizontalLineTo(21.5f)
            }
            fillPath {
                moveTo(12f, 10.2f)
                arcToRelative(1.8f, 1.8f, 0f, true, false, 0f, 3.6f)
                arcToRelative(1.8f, 1.8f, 0f, true, false, 0f, -3.6f)
                close()
            }
        }
    }
}
