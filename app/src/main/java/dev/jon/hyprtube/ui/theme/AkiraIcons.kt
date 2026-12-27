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
 * Original angular geometric 24x24 icons translated directly from the inline `<svg>` definitions
 * of the HyprTube Akira Cyberpunk HUD reference screens (Square caps, Miter joins, zero soft circles).
 */
object AkiraIcons {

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
            strokeLineCap = StrokeCap.Square,
            strokeLineJoin = StrokeJoin.Miter,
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

    // Brand emblem M-crown: M4 17V7l5 5 3-6 3 6 5-5v10h-2.5v-4.5L15 15l-3-5.5L9 15l-2.5-2.5V17H4z
    val Emblem: ImageVector by lazy {
        icon("AkiraEmblem") {
            fillPath {
                moveTo(4f, 17f)
                verticalLineTo(7f)
                lineToRelative(5f, 5f)
                lineToRelative(3f, -6f)
                lineToRelative(3f, 6f)
                lineToRelative(5f, -5f)
                verticalLineToRelative(10f)
                horizontalLineToRelative(-2.5f)
                verticalLineToRelative(-4.5f)
                lineTo(15f, 15f)
                lineToRelative(-3f, -5.5f)
                lineTo(9f, 15f)
                lineToRelative(-2.5f, -2.5f)
                verticalLineTo(17f)
                horizontalLineTo(4f)
                close()
            }
        }
    }

    // Explore nav: polygon(12 3 21 9 21 20 3 20 3 9) + rect(9.5, 13, 5, 7)
    val NavExplore: ImageVector by lazy {
        icon("AkiraNavExplore") {
            strokePath(2.2f) {
                moveTo(12f, 3f); lineTo(21f, 9f); lineTo(21f, 20f); lineTo(3f, 20f); lineTo(3f, 9f); close()
            }
            fillPath {
                moveTo(9.5f, 13f); horizontalLineToRelative(5f); verticalLineToRelative(7f); horizontalLineTo(9.5f); close()
            }
        }
    }

    // Offline nav (cyber disk/vault): polygon(4 5 18 5 20 7 20 19 4 19) + rect(8, 9, 8, 6)
    val NavOffline: ImageVector by lazy {
        icon("AkiraNavOffline") {
            strokePath(2f) {
                moveTo(4f, 5f); lineTo(18f, 5f); lineTo(20f, 7f); lineTo(20f, 19f); lineTo(4f, 19f); close()
                moveTo(8f, 9f); horizontalLineToRelative(8f); verticalLineToRelative(6f); horizontalLineTo(8f); close()
            }
        }
    }

    // Library nav: M4 5v14 M9 5v14 M14 5l6 14
    val NavLibrary: ImageVector by lazy {
        icon("AkiraNavLibrary") {
            strokePath(2.2f) {
                moveTo(4f, 5f); verticalLineToRelative(14f)
                moveTo(9f, 5f); verticalLineToRelative(14f)
                moveTo(14f, 5f); lineToRelative(6f, 14f)
            }
        }
    }

    // Downloads nav: M12 4v11 M8 11l4 4 4-4 M4 19h16
    val NavDownloads: ImageVector by lazy {
        icon("AkiraNavDownloads") {
            strokePath(2.2f) {
                moveTo(12f, 4f); verticalLineToRelative(11f)
                moveTo(8f, 11f); lineToRelative(4f, 4f); lineToRelative(4f, -4f)
                moveTo(4f, 19f); horizontalLineToRelative(16f)
            }
        }
    }

    // Settings nav: M4 7h8 m6 0h2 M4 17h3 m6 0h7 + rect(13,5,4,4) + rect(8,15,4,4)
    val NavSettings: ImageVector by lazy {
        icon("AkiraNavSettings") {
            strokePath(2f) {
                moveTo(4f, 7f); horizontalLineToRelative(8f)
                moveTo(18f, 7f); horizontalLineToRelative(2f)
                moveTo(4f, 17f); horizontalLineToRelative(3f)
                moveTo(13f, 17f); horizontalLineToRelative(7f)
                moveTo(13f, 5f); horizontalLineToRelative(4f); verticalLineToRelative(4f); horizontalLineTo(13f); close()
                moveTo(8f, 15f); horizontalLineToRelative(4f); verticalLineToRelative(4f); horizontalLineTo(8f); close()
            }
        }
    }

    // Queue: M3 6h12 M3 11h12 M3 16h7 + filled triangle(15,13 21,16.5 15,20)
    val Queue: ImageVector by lazy {
        icon("AkiraQueue") {
            strokePath(2f) {
                moveTo(3f, 6f); horizontalLineToRelative(12f)
                moveTo(3f, 11f); horizontalLineToRelative(12f)
                moveTo(3f, 16f); horizontalLineToRelative(7f)
            }
            fillPath {
                moveTo(15f, 13f); lineTo(21f, 16.5f); lineTo(15f, 20f); close()
            }
        }
    }

    // Angular square magnifying glass: M4 4h11v11H4z M15 15l5 5
    val Search: ImageVector by lazy {
        icon("AkiraSearch") {
            strokePath(2.2f) {
                moveTo(4f, 4f); horizontalLineToRelative(11f); verticalLineToRelative(11f); horizontalLineTo(4f); close()
                moveTo(15f, 15f); lineToRelative(5f, 5f)
            }
        }
    }

    // URL injector link: M9 17H5V7h4 M15 7h4v10h-4 M8 12h8
    val Link: ImageVector by lazy {
        icon("AkiraLink") {
            strokePath(2.4f) {
                moveTo(9f, 17f); horizontalLineTo(5f); verticalLineTo(7f); horizontalLineToRelative(4f)
                moveTo(15f, 7f); horizontalLineToRelative(4f); verticalLineToRelative(10f); horizontalLineToRelative(-4f)
                moveTo(8f, 12f); horizontalLineToRelative(8f)
            }
        }
    }

    // Close X: M18 6 6 18 M6 6l12 12
    val Close: ImageVector by lazy {
        icon("AkiraClose") {
            strokePath(2.4f) {
                moveTo(18f, 6f); lineTo(6f, 18f)
                moveTo(6f, 6f); lineToRelative(12f, 12f)
            }
        }
    }

    // Square 3-dot MoreVert
    val MoreVert: ImageVector by lazy {
        icon("AkiraMoreVert") {
            fillPath {
                moveTo(10.5f, 4f); horizontalLineToRelative(3f); verticalLineToRelative(3f); horizontalLineTo(10.5f); close()
                moveTo(10.5f, 10.5f); horizontalLineToRelative(3f); verticalLineToRelative(3f); horizontalLineTo(10.5f); close()
                moveTo(10.5f, 17f); horizontalLineToRelative(3f); verticalLineToRelative(3f); horizontalLineTo(10.5f); close()
            }
        }
    }

    // Angular geometric polygon Heart
    val Heart: ImageVector by lazy {
        icon("AkiraHeart") {
            strokePath(2f) {
                moveTo(12f, 20f); lineTo(4f, 12f); lineTo(4f, 6f); lineTo(8f, 4f)
                lineTo(12f, 7f); lineTo(16f, 4f); lineTo(20f, 6f); lineTo(20f, 12f); close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        icon("AkiraHeartFilled") {
            fillPath {
                moveTo(12f, 20f); lineTo(4f, 12f); lineTo(4f, 6f); lineTo(8f, 4f)
                lineTo(12f, 7f); lineTo(16f, 4f); lineTo(20f, 6f); lineTo(20f, 12f); close()
            }
        }
    }

    // Solid angular Play: M6 4l14 8-14 8V4z
    val Play: ImageVector by lazy {
        icon("AkiraPlay") {
            fillPath {
                moveTo(6f, 4f); lineToRelative(14f, 8f); lineToRelative(-14f, 8f); close()
            }
        }
    }

    // Solid angular Pause: two crisp rectangles
    val Pause: ImageVector by lazy {
        icon("AkiraPause") {
            fillPath {
                moveTo(6f, 5f); horizontalLineToRelative(4f); verticalLineToRelative(14f); horizontalLineTo(6f); close()
                moveTo(14f, 5f); horizontalLineToRelative(4f); verticalLineToRelative(14f); horizontalLineTo(14f); close()
            }
        }
    }

    // Solid Prev: bar + left triangle
    val Prev: ImageVector by lazy {
        icon("AkiraPrev") {
            fillPath {
                moveTo(5f, 5f); horizontalLineToRelative(3f); verticalLineToRelative(14f); horizontalLineTo(5f); close()
                moveTo(19f, 5f); lineTo(9f, 12f); lineTo(19f, 19f); close()
            }
        }
    }

    // Solid Next: right triangle + bar
    val Next: ImageVector by lazy {
        icon("AkiraNext") {
            fillPath {
                moveTo(16f, 5f); horizontalLineToRelative(3f); verticalLineToRelative(14f); horizontalLineTo(16f); close()
                moveTo(5f, 5f); lineTo(15f, 12f); lineTo(5f, 19f); close()
            }
        }
    }

    val Shuffle: ImageVector by lazy {
        icon("AkiraShuffle") {
            strokePath(2f) {
                moveTo(3f, 6f); horizontalLineToRelative(4f); lineToRelative(10f, 12f); horizontalLineToRelative(4f)
                moveTo(3f, 18f); horizontalLineToRelative(4f); lineTo(17f, 6f); horizontalLineToRelative(4f)
                moveTo(18f, 3f); lineToRelative(3f, 3f); lineToRelative(-3f, 3f)
                moveTo(18f, 15f); lineToRelative(3f, 3f); lineToRelative(-3f, 3f)
            }
        }
    }

    val Repeat: ImageVector by lazy {
        icon("AkiraRepeat") {
            strokePath(2f) {
                moveTo(4f, 11f); verticalLineTo(7f); horizontalLineToRelative(15f); lineToRelative(-3f, -3f)
                moveTo(20f, 13f); verticalLineToRelative(4f); horizontalLineTo(5f); lineToRelative(3f, 3f)
            }
        }
    }

    val RepeatOne: ImageVector by lazy {
        icon("AkiraRepeatOne") {
            strokePath(2f) {
                moveTo(4f, 11f); verticalLineTo(7f); horizontalLineToRelative(15f); lineToRelative(-3f, -3f)
                moveTo(20f, 13f); verticalLineToRelative(4f); horizontalLineTo(5f); lineToRelative(3f, 3f)
                moveTo(11f, 10.5f); lineTo(12.2f, 9.5f); verticalLineTo(14.5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("AkiraChevronDown") {
            strokePath(2.2f) {
                moveTo(6f, 9f); lineToRelative(6f, 6f); lineToRelative(6f, -6f)
            }
        }
    }

    val ChevronUp: ImageVector by lazy {
        icon("AkiraChevronUp") {
            strokePath(2.2f) {
                moveTo(6f, 15f); lineToRelative(6f, -6f); lineToRelative(6f, 6f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("AkiraArrowBack") {
            strokePath(2.2f) {
                moveTo(15f, 6f); lineToRelative(-6f, 6f); lineToRelative(6f, 6f)
            }
        }
    }

    val Sort: ImageVector by lazy {
        icon("AkiraSort") {
            strokePath(2f) {
                moveTo(4f, 7f); horizontalLineToRelative(10f)
                moveTo(4f, 12f); horizontalLineToRelative(7f)
                moveTo(4f, 17f); horizontalLineToRelative(4f)
                moveTo(17f, 6f); verticalLineToRelative(12f)
                moveTo(14f, 15f); lineToRelative(3f, 3f); lineToRelative(3f, -3f)
            }
        }
    }

    val SelectBox: ImageVector by lazy {
        icon("AkiraSelectBox") {
            strokePath(2f) {
                moveTo(4f, 4f); horizontalLineToRelative(16f); verticalLineToRelative(16f); horizontalLineTo(4f); close()
                moveTo(8f, 12f); lineToRelative(3f, 3f); lineToRelative(5f, -6f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("AkiraRefresh") {
            strokePath(2.2f) {
                moveTo(20f, 11f)
                arcToRelative(8f, 8f, 0f, true, false, -2.3f, 5.7f)
                moveTo(20f, 4f); verticalLineToRelative(7f); horizontalLineToRelative(-7f)
            }
        }
    }

    val Check: ImageVector by lazy {
        icon("AkiraCheck") {
            strokePath(2.4f) {
                moveTo(5f, 12f); lineToRelative(5f, 5f); lineToRelative(9f, -9f)
            }
        }
    }

    val Pip: ImageVector by lazy {
        icon("AkiraPip") {
            strokePath(2f) {
                moveTo(3f, 5f); horizontalLineToRelative(18f); verticalLineToRelative(14f); horizontalLineTo(3f); close()
            }
            fillPath {
                moveTo(12f, 11f); horizontalLineToRelative(7f); verticalLineToRelative(5f); horizontalLineTo(12f); close()
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        icon("AkiraFullscreen") {
            strokePath(2f) {
                moveTo(4f, 9f); verticalLineTo(4f); horizontalLineToRelative(5f)
                moveTo(20f, 9f); verticalLineTo(4f); horizontalLineToRelative(-5f)
                moveTo(4f, 15f); verticalLineToRelative(5f); horizontalLineToRelative(5f)
                moveTo(20f, 15f); verticalLineToRelative(5f); horizontalLineToRelative(-5f)
            }
        }
    }

    val FullscreenExit: ImageVector by lazy {
        icon("AkiraFullscreenExit") {
            strokePath(2.2f) {
                moveTo(9f, 4f); verticalLineToRelative(5f); horizontalLineTo(4f)
                moveTo(15f, 4f); verticalLineToRelative(5f); horizontalLineToRelative(5f)
                moveTo(9f, 20f); verticalLineToRelative(-5f); horizontalLineTo(4f)
                moveTo(15f, 20f); verticalLineToRelative(-5f); horizontalLineToRelative(5f)
            }
        }
    }

    val Quality: ImageVector by lazy {
        icon("AkiraQuality") {
            strokePath(2f) {
                moveTo(3f, 5f); horizontalLineToRelative(18f); verticalLineToRelative(14f); horizontalLineTo(3f); close()
                moveTo(7f, 15f); verticalLineTo(9f); horizontalLineToRelative(2f)
                lineToRelative(1.5f, 3f); lineTo(12f, 9f); horizontalLineToRelative(2f); verticalLineToRelative(6f)
            }
        }
    }

    val Speed: ImageVector by lazy {
        icon("AkiraSpeed") {
            strokePath(2f) {
                moveTo(4f, 17f)
                arcToRelative(8f, 8f, 0f, true, true, 16f, 0f)
                moveTo(12f, 14f); lineToRelative(4f, -5f)
            }
        }
    }

    val Timer: ImageVector by lazy {
        icon("AkiraTimer") {
            strokePath(2f) {
                moveTo(12f, 4f); lineTo(20f, 8f); lineTo(20f, 16f); lineTo(12f, 20f)
                lineTo(4f, 16f); lineTo(4f, 8f); close()
                moveTo(12f, 8f); verticalLineToRelative(4f); lineToRelative(3f, 2f)
            }
        }
    }

    val AudioFx: ImageVector by lazy {
        icon("AkiraAudioFx") {
            strokePath(2f) {
                moveTo(4f, 14f); verticalLineToRelative(-4f)
                moveTo(9f, 17f); verticalLineTo(7f)
                moveTo(14f, 19f); verticalLineTo(5f)
                moveTo(19f, 15f); verticalLineTo(9f)
            }
        }
    }

    val Locate: ImageVector by lazy {
        icon("AkiraLocate") {
            strokePath(2.2f) {
                moveTo(12f, 3f); lineTo(21f, 12f); lineTo(12f, 21f); lineTo(3f, 12f); close()
            }
            fillPath {
                moveTo(10f, 10f); horizontalLineToRelative(4f); verticalLineToRelative(4f); horizontalLineTo(10f); close()
            }
        }
    }

    val DragHandle: ImageVector by lazy {
        icon("AkiraDragHandle") {
            strokePath(2.2f) {
                moveTo(5f, 9f); horizontalLineToRelative(14f)
                moveTo(5f, 15f); horizontalLineToRelative(14f)
            }
        }
    }

    val Minus: ImageVector by lazy {
        icon("AkiraMinus") {
            strokePath(2.2f) {
                moveTo(5f, 12f); horizontalLineToRelative(14f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        icon("AkiraPlus") {
            strokePath(2.4f) {
                moveTo(12f, 5f); verticalLineToRelative(14f)
                moveTo(5f, 12f); horizontalLineToRelative(14f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        icon("AkiraEdit") {
            strokePath(2f) {
                moveTo(4f, 20f); horizontalLineToRelative(4f); lineToRelative(10f, -10f)
                lineToRelative(-4f, -4f); lineTo(4f, 16f); close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        icon("AkiraTrash") {
            strokePath(2f) {
                moveTo(4f, 6f); horizontalLineToRelative(16f)
                moveTo(9f, 6f); verticalLineTo(4f); horizontalLineToRelative(6f); verticalLineToRelative(2f)
                moveTo(7f, 6f); lineToRelative(1f, 14f); horizontalLineToRelative(8f); lineToRelative(1f, -14f)
            }
        }
    }

    val HexGear: ImageVector by lazy {
        icon("AkiraHexGear") {
            strokePath(2f) {
                moveTo(12f, 3f); lineTo(19f, 7f); lineTo(19f, 17f); lineTo(12f, 21f)
                lineTo(5f, 17f); lineTo(5f, 7f); close()
                moveTo(10f, 10f); horizontalLineToRelative(4f); verticalLineToRelative(4f); horizontalLineTo(10f); close()
            }
        }
    }
}
