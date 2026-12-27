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
 * Minimal geometric 24x24 icons translated verbatim from the inline `<svg>` definitions
 * of the HyprTube Void Bento screens (`stroke-width="1.75"`, round caps & joins).
 */
object VoidIcons {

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
        strokeWidth: Float = 1.75f,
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

    private fun PathBuilder.circlePath(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = false, cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = false, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundRectPath(x: Float, y: Float, w: Float, h: Float, r: Float) {
        val rr = r.coerceAtMost(minOf(w, h) / 2f)
        moveTo(x + rr, y)
        horizontalLineTo(x + w - rr)
        arcTo(rr, rr, 0f, false, true, x + w, y + rr)
        verticalLineTo(y + h - rr)
        arcTo(rr, rr, 0f, false, true, x + w - rr, y + h)
        horizontalLineTo(x + rr)
        arcTo(rr, rr, 0f, false, true, x, y + h - rr)
        verticalLineTo(y + rr)
        arcTo(rr, rr, 0f, false, true, x + rr, y)
        close()
    }

    // Explore / Search: circle(11,11,7) + M21 21l-4.35-4.35
    val Search: ImageVector by lazy {
        icon("VoidSearch") {
            strokePath(1.85f) {
                circlePath(11f, 11f, 7f)
                moveTo(21f, 21f); lineToRelative(-4.35f, -4.35f)
            }
        }
    }

    // Offline nav: tray with down arrow
    val NavOffline: ImageVector by lazy {
        icon("VoidNavOffline") {
            strokePath(1.75f) {
                moveTo(4f, 17f); verticalLineToRelative(2f)
                arcTo(2f, 2f, 0f, false, false, 6f, 21f)
                horizontalLineToRelative(12f)
                arcTo(2f, 2f, 0f, false, false, 20f, 19f)
                verticalLineToRelative(-2f)
                moveTo(7f, 11f); lineToRelative(5f, 5f); lineToRelative(5f, -5f)
                moveTo(12f, 4f); verticalLineToRelative(12f)
            }
        }
    }

    // Library nav: book
    val NavLibrary: ImageVector by lazy {
        icon("VoidNavLibrary") {
            strokePath(1.75f) {
                moveTo(4f, 19.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 6.5f, 17f)
                horizontalLineTo(20f)
                moveTo(6.5f, 2f)
                horizontalLineTo(20f)
                verticalLineToRelative(20f)
                horizontalLineTo(6.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 4f, 19.5f)
                verticalLineToRelative(-15f)
                arcTo(2.5f, 2.5f, 0f, false, true, 6.5f, 2f)
                close()
            }
        }
    }

    // Downloads nav: circle(12,12,9) + arrow down
    val NavDownloads: ImageVector by lazy {
        icon("VoidNavDownloads") {
            strokePath(1.75f) {
                circlePath(12f, 12f, 9f)
                moveTo(12f, 8f); verticalLineToRelative(8f)
                moveTo(8.5f, 12.5f); lineTo(12f, 16f); lineToRelative(3.5f, -3.5f)
            }
        }
    }

    // Settings nav: minimal gear
    val NavSettings: ImageVector by lazy {
        icon("VoidNavSettings") {
            strokePath(1.75f) {
                circlePath(12f, 12f, 3f)
                moveTo(19.4f, 15f)
                arcTo(1.65f, 1.65f, 0f, false, false, 19.73f, 16.82f)
                lineToRelative(0.06f, 0.06f)
                arcTo(2f, 2f, 0f, true, true, 16.96f, 19.71f)
                lineToRelative(-0.06f, -0.06f)
                arcTo(1.65f, 1.65f, 0f, false, false, 15.08f, 19.32f)
                arcTo(1.65f, 1.65f, 0f, false, false, 14.08f, 20.83f)
                verticalLineTo(21f)
                arcTo(2f, 2f, 0f, true, true, 10.08f, 21f)
                verticalLineToRelative(-0.09f)
                arcTo(1.65f, 1.65f, 0f, false, false, 9.08f, 19.4f)
                arcTo(1.65f, 1.65f, 0f, false, false, 7.26f, 19.73f)
                lineToRelative(-0.06f, 0.06f)
                arcTo(2f, 2f, 0f, true, true, 4.37f, 16.96f)
                lineToRelative(0.06f, -0.06f)
                arcTo(1.65f, 1.65f, 0f, false, false, 4.76f, 15.14f)
                arcTo(1.65f, 1.65f, 0f, false, false, 3.25f, 14.14f)
                horizontalLineTo(3f)
                arcTo(2f, 2f, 0f, true, true, 3f, 10.14f)
                horizontalLineToRelative(0.09f)
                arcTo(1.65f, 1.65f, 0f, false, false, 4.6f, 9.14f)
                arcTo(1.65f, 1.65f, 0f, false, false, 4.27f, 7.32f)
                lineToRelative(-0.06f, -0.06f)
                arcTo(2f, 2f, 0f, true, true, 7.04f, 4.43f)
                lineToRelative(0.06f, 0.06f)
                arcTo(1.65f, 1.65f, 0f, false, false, 8.92f, 4.82f)
                horizontalLineTo(9f)
                arcTo(1.65f, 1.65f, 0f, false, false, 10f, 3.31f)
                verticalLineTo(3f)
                arcTo(2f, 2f, 0f, true, true, 14f, 3f)
                verticalLineToRelative(0.09f)
                arcTo(1.65f, 1.65f, 0f, false, false, 15f, 4.6f)
                arcTo(1.65f, 1.65f, 0f, false, false, 16.82f, 4.27f)
                lineToRelative(0.06f, -0.06f)
                arcTo(2f, 2f, 0f, true, true, 19.71f, 7.04f)
                lineToRelative(-0.06f, 0.06f)
                arcTo(1.65f, 1.65f, 0f, false, false, 19.32f, 8.92f)
                verticalLineTo(9f)
                arcTo(1.65f, 1.65f, 0f, false, false, 20.83f, 10f)
                horizontalLineTo(21f)
                arcTo(2f, 2f, 0f, true, true, 21f, 14f)
                horizontalLineToRelative(-0.09f)
                arcTo(1.65f, 1.65f, 0f, false, false, 19.4f, 15f)
                close()
            }
        }
    }

    // Queue: M4 6h12 M4 12h12 M4 18h8 + triangle(17,14 21,17 17,20)
    val Queue: ImageVector by lazy {
        icon("VoidQueue") {
            strokePath(1.75f) {
                moveTo(4f, 6f); horizontalLineToRelative(12f)
                moveTo(4f, 12f); horizontalLineToRelative(12f)
                moveTo(4f, 18f); horizontalLineToRelative(8f)
            }
            fillPath {
                moveTo(17f, 14f); lineTo(21f, 17f); lineTo(17f, 20f); close()
            }
        }
    }

    // Play solid triangle: polygon(6 4 20 12 6 20 6 4)
    val Play: ImageVector by lazy {
        icon("VoidPlay") {
            fillPath {
                moveTo(6f, 4f); lineTo(20f, 12f); lineTo(6f, 20f); close()
            }
        }
    }

    // Pause solid rounded bars
    val Pause: ImageVector by lazy {
        icon("VoidPause") {
            fillPath {
                roundRectPath(6f, 4f, 4f, 16f, 1f)
                roundRectPath(14f, 4f, 4f, 16f, 1f)
            }
        }
    }

    // Skip Next
    val SkipNext: ImageVector by lazy {
        icon("VoidSkipNext") {
            fillPath {
                moveTo(5f, 4f); lineTo(15f, 12f); lineTo(5f, 20f); close()
                roundRectPath(17f, 4f, 2.5f, 16f, 1f)
            }
        }
    }

    // Skip Previous
    val SkipPrev: ImageVector by lazy {
        icon("VoidSkipPrev") {
            fillPath {
                moveTo(19f, 4f); lineTo(9f, 12f); lineTo(19f, 20f); close()
                roundRectPath(4.5f, 4f, 2.5f, 16f, 1f)
            }
        }
    }

    // Shuffle
    val Shuffle: ImageVector by lazy {
        icon("VoidShuffle") {
            strokePath(1.85f) {
                moveTo(16f, 3f); lineTo(21f, 3f); lineTo(21f, 8f)
                moveTo(4f, 20f); lineTo(21f, 3f)
                moveTo(21f, 16f); lineTo(21f, 21f); lineTo(16f, 21f)
                moveTo(15f, 15f); lineTo(21f, 21f)
                moveTo(4f, 4f); lineTo(9f, 9f)
            }
        }
    }

    // Repeat
    val Repeat: ImageVector by lazy {
        icon("VoidRepeat") {
            strokePath(1.75f) {
                moveTo(17f, 1f); lineTo(21f, 5f); lineTo(17f, 9f)
                moveTo(3f, 11f); verticalLineTo(9f)
                arcTo(4f, 4f, 0f, false, true, 7f, 5f)
                horizontalLineToRelative(14f)
                moveTo(7f, 23f); lineTo(3f, 19f); lineTo(7f, 15f)
                moveTo(21f, 13f); verticalLineToRelative(2f)
                arcTo(4f, 4f, 0f, false, true, 17f, 19f)
                horizontalLineTo(3f)
            }
        }
    }

    // Repeat One
    val RepeatOne: ImageVector by lazy {
        icon("VoidRepeatOne") {
            strokePath(1.75f) {
                moveTo(17f, 1f); lineTo(21f, 5f); lineTo(17f, 9f)
                moveTo(3f, 11f); verticalLineTo(9f)
                arcTo(4f, 4f, 0f, false, true, 7f, 5f)
                horizontalLineToRelative(14f)
                moveTo(7f, 23f); lineTo(3f, 19f); lineTo(7f, 15f)
                moveTo(21f, 13f); verticalLineToRelative(2f)
                arcTo(4f, 4f, 0f, false, true, 17f, 19f)
                horizontalLineTo(3f)
                moveTo(11f, 10f); lineTo(12.5f, 9f); verticalLineTo(15f)
            }
        }
    }

    // Heart Outline
    val Heart: ImageVector by lazy {
        icon("VoidHeart") {
            strokePath(1.75f) {
                moveTo(12f, 21f)
                curveTo(12f, 21f, 5f, 16.5f, 5f, 11f)
                arcTo(4f, 4f, 0f, false, true, 12f, 8.4f)
                arcTo(4f, 4f, 0f, false, true, 19f, 11f)
                curveTo(19f, 16.5f, 12f, 21f, 12f, 21f)
                close()
            }
        }
    }

    // Heart Filled
    val HeartFilled: ImageVector by lazy {
        icon("VoidHeartFilled") {
            fillPath {
                moveTo(12f, 21f)
                curveTo(12f, 21f, 5f, 16.5f, 5f, 11f)
                arcTo(4f, 4f, 0f, false, true, 12f, 8.4f)
                arcTo(4f, 4f, 0f, false, true, 19f, 11f)
                curveTo(19f, 16.5f, 12f, 21f, 12f, 21f)
                close()
            }
        }
    }

    // Chevron Down
    val ChevronDown: ImageVector by lazy {
        icon("VoidChevronDown") {
            strokePath(1.75f) {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }

    // Chevron Up
    val ChevronUp: ImageVector by lazy {
        icon("VoidChevronUp") {
            strokePath(1.75f) {
                moveTo(18f, 15f); lineTo(12f, 9f); lineTo(6f, 15f)
            }
        }
    }

    // Chevron Right
    val ChevronRight: ImageVector by lazy {
        icon("VoidChevronRight") {
            strokePath(1.75f) {
                moveTo(9f, 18f); lineTo(15f, 12f); lineTo(9f, 6f)
            }
        }
    }

    // Chevron Left
    val ChevronLeft: ImageVector by lazy {
        icon("VoidChevronLeft") {
            strokePath(1.75f) {
                moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f)
            }
        }
    }

    // Close X
    val Close: ImageVector by lazy {
        icon("VoidClose") {
            strokePath(1.85f) {
                moveTo(18f, 6f); lineTo(6f, 18f)
                moveTo(6f, 6f); lineTo(18f, 18f)
            }
        }
    }

    // Plus
    val Plus: ImageVector by lazy {
        icon("VoidPlus") {
            strokePath(2f) {
                moveTo(12f, 5f); verticalLineTo(19f)
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
    }

    // Refresh / Rescan
    val Refresh: ImageVector by lazy {
        icon("VoidRefresh") {
            strokePath(1.75f) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 18.36f, 5.64f)
                moveTo(21f, 3f); lineTo(21f, 9f); lineTo(15f, 9f)
            }
        }
    }

    // Sort bars
    val Sort: ImageVector by lazy {
        icon("VoidSort") {
            strokePath(1.75f) {
                moveTo(3f, 6f); horizontalLineTo(21f)
                moveTo(6f, 12f); horizontalLineTo(18f)
                moveTo(10f, 18f); horizontalLineTo(14f)
            }
        }
    }

    // Multi-select checkbox
    val CheckSquare: ImageVector by lazy {
        icon("VoidCheckSquare") {
            strokePath(1.75f) {
                moveTo(9f, 11f); lineTo(12f, 14f); lineTo(22f, 4f)
                moveTo(21f, 12f); verticalLineToRelative(7f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 3f)
                horizontalLineToRelative(11f)
            }
        }
    }

    // Checkmark
    val Check: ImageVector by lazy {
        icon("VoidCheck") {
            strokePath(2.4f) {
                moveTo(20f, 6f); lineTo(9f, 17f); lineTo(4f, 12f)
            }
        }
    }

    // MoreVert 3 dots
    val MoreVert: ImageVector by lazy {
        icon("VoidMoreVert") {
            fillPath {
                circlePath(12f, 5f, 1.5f)
                circlePath(12f, 12f, 1.5f)
                circlePath(12f, 19f, 1.5f)
            }
        }
    }

    // Folder
    val Folder: ImageVector by lazy {
        icon("VoidFolder") {
            strokePath(1.75f) {
                moveTo(22f, 19f)
                arcTo(2f, 2f, 0f, false, true, 20f, 21f)
                horizontalLineTo(4f)
                arcTo(2f, 2f, 0f, false, true, 2f, 19f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 4f, 3f)
                horizontalLineToRelative(5f)
                lineToRelative(2f, 3f)
                horizontalLineToRelative(9f)
                arcTo(2f, 2f, 0f, false, true, 22f, 8f)
                close()
            }
        }
    }

    // Upload CSV
    val Upload: ImageVector by lazy {
        icon("VoidUpload") {
            strokePath(1.75f) {
                moveTo(21f, 15f); verticalLineToRelative(4f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineToRelative(-4f)
                moveTo(17f, 8f); lineTo(12f, 3f); lineTo(7f, 8f)
                moveTo(12f, 3f); verticalLineTo(15f)
            }
        }
    }

    // Headphones (Audio-only)
    val Headphones: ImageVector by lazy {
        icon("VoidHeadphones") {
            strokePath(1.75f) {
                moveTo(3f, 18f); verticalLineToRelative(-6f)
                arcTo(9f, 9f, 0f, false, true, 21f, 12f)
                verticalLineToRelative(6f)
                moveTo(21f, 19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineToRelative(-1f)
                arcTo(2f, 2f, 0f, false, true, 16f, 19f)
                verticalLineToRelative(-3f)
                arcTo(2f, 2f, 0f, false, true, 18f, 14f)
                horizontalLineToRelative(3f)
                close()
                moveTo(3f, 19f)
                arcTo(2f, 2f, 0f, false, false, 5f, 21f)
                horizontalLineToRelative(1f)
                arcTo(2f, 2f, 0f, false, false, 8f, 19f)
                verticalLineToRelative(-3f)
                arcTo(2f, 2f, 0f, false, false, 6f, 14f)
                horizontalLineTo(3f)
                close()
            }
        }
    }

    // Timer
    val Timer: ImageVector by lazy {
        icon("VoidTimer") {
            strokePath(1.75f) {
                circlePath(12f, 13f, 8f)
                moveTo(12f, 9f); verticalLineToRelative(4f); lineToRelative(2.5f, 2.5f)
                moveTo(9f, 2f); horizontalLineToRelative(6f)
            }
        }
    }

    // Fullscreen
    val Fullscreen: ImageVector by lazy {
        icon("VoidFullscreen") {
            strokePath(1.85f) {
                moveTo(15f, 3f); lineTo(21f, 3f); lineTo(21f, 9f)
                moveTo(9f, 21f); lineTo(3f, 21f); lineTo(3f, 15f)
                moveTo(21f, 3f); lineTo(14f, 10f)
                moveTo(3f, 21f); lineTo(10f, 14f)
            }
        }
    }

    // Fullscreen Exit
    val FullscreenExit: ImageVector by lazy {
        icon("VoidFullscreenExit") {
            strokePath(1.85f) {
                moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f)
                moveTo(20f, 10f); lineTo(14f, 10f); lineTo(14f, 4f)
                moveTo(14f, 10f); lineTo(21f, 3f)
                moveTo(3f, 21f); lineTo(10f, 14f)
            }
        }
    }

    // Lock
    val Lock: ImageVector by lazy {
        icon("VoidLock") {
            strokePath(1.75f) {
                roundRectPath(5f, 11f, 14f, 10f, 2f)
                moveTo(8f, 11f); verticalLineTo(7f)
                arcTo(4f, 4f, 0f, false, true, 16f, 7f)
                verticalLineToRelative(4f)
            }
        }
    }

    // Trash / Delete
    val Trash: ImageVector by lazy {
        icon("VoidTrash") {
            strokePath(1.75f) {
                moveTo(3f, 6f); horizontalLineTo(21f)
                moveTo(19f, 6f); lineToRelative(-1f, 14f)
                arcTo(2f, 2f, 0f, false, true, 16f, 22f)
                horizontalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 6f, 20f)
                lineTo(5f, 6f)
                moveTo(10f, 11f); verticalLineToRelative(6f)
                moveTo(14f, 11f); verticalLineToRelative(6f)
            }
        }
    }

    // Drag handle (2 horizontal bars)
    val DragHandle: ImageVector by lazy {
        icon("VoidDragHandle") {
            strokePath(1.75f) {
                moveTo(5f, 9f); horizontalLineToRelative(14f)
                moveTo(5f, 15f); horizontalLineToRelative(14f)
            }
        }
    }

    // Locate current track crosshair circle
    val Locate: ImageVector by lazy {
        icon("VoidLocate") {
            strokePath(1.75f) {
                circlePath(12f, 12f, 7f)
            }
            fillPath {
                circlePath(12f, 12f, 2f)
            }
        }
    }

    // Download arrow
    val DownloadArrow: ImageVector by lazy {
        icon("VoidDownloadArrow") {
            strokePath(2f) {
                moveTo(12f, 4f); verticalLineToRelative(12f)
                moveTo(7f, 11f); lineToRelative(5f, 5f); lineToRelative(5f, -5f)
                moveTo(4f, 20f); horizontalLineToRelative(16f)
            }
        }
    }

    // Pip icon
    val Pip: ImageVector by lazy {
        icon("VoidPip") {
            strokePath(1.75f) {
                roundRectPath(3f, 5f, 18f, 14f, 2f)
            }
            fillPath {
                roundRectPath(12f, 11f, 7f, 5f, 1f)
            }
        }
    }
}
