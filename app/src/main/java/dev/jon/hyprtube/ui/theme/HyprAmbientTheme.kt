package dev.jon.hyprtube.ui.theme

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jon.hyprtube.R

/**
 * Single source of truth for the "Hypr Ambient" design system.
 * All screen colors, gradients, radii, spacing, and Inter typography live here.
 */
object HyprColors {
    // Core Canvas & Fixed Ambient Glow
    val Background = Color(0xFF101014)
    val AmbientGlow = Color(0xFF0F3D29)
    val VideoBlack = Color(0xFF000000)

    // Text
    val TextPrimary = Color(0xFFEDEDF2)
    val TextWhite = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF9A9AA6)
    val TextActionLabel = Color(0xFFC5C5CF)

    // Surfaces
    val SurfaceGlass = Color(0x12FFFFFF) // white 7% (chips, cards, search, action circles)
    val ChipSelectedBg = Color(0xFF17171D)
    val MiniPlayerBg = Color(0xFF22222A)
    val BottomBarBg = Color(0xFF141419)
    val SheetBg = Color(0xFF1B1B22)
    val SidePanelBg = Color(0xF517171D)
    val SubtleDivider = Color(0x14FFFFFF)

    // Brand & Navigation Accent
    val BrandStart = Color(0xFF33CCFF)
    val BrandEnd = Color(0xFFFF4FD8)
    val NavActiveIcon = Color(0xFF8F9BFF)

    // Controls & Progress
    val ProgressTrack = Color(0x20FFFFFF) // white ~12%
    val ProgressBuffer = Color(0x40FFFFFF)
    val SwitchOff = Color(0xFF44444F)
    val SwitchThumb = Color(0xFFFFFFFF)
    val PlayCircleBg = Color(0xFFEDEDF2)
    val PlayCircleIcon = Color(0xFF101014)

    // Music Cover Ambient Glow (#19D07A @ 40%)
    val CoverGlow = Color(0x6619D07A)

    // Scrims & Video Overlays
    val ScrimTop = Color(0xAA000000)
    val ScrimBottom = Color(0xDD000000)
    val PanelScrimPortrait = Color(0x94000000)
    val PanelScrimLandscape = Color(0x57000000)
    val OverlayBadgeBg = Color(0xCC101014)

    // Semantic Markers (SponsorBlock, Error, Success)
    val SponsorMarker = Color(0xFF19D07A)
    val IntroMarker = Color(0xFF33CCFF)
    val SelfPromoMarker = Color(0xFFFF4FD8)
    val Success = Color(0xFF19D07A)
    val Error = Color(0xFFFF6B81)
}

object HyprBrushes {
    val BrandHorizontal: Brush = Brush.horizontalGradient(
        colors = listOf(HyprColors.BrandStart, HyprColors.BrandEnd),
    )

    val FullscreenScrim: Brush = Brush.verticalGradient(
        0.0f to HyprColors.ScrimTop,
        0.40f to Color.Transparent,
        1.0f to HyprColors.ScrimBottom,
    )
}

object HyprDimens {
    // Margins & Gaps
    val ScreenMarginH = 16.dp
    val SectionGap = 13.dp
    val ExploreGap = 9.dp
    val ChipGap = 7.dp
    val RowItemGap = 11.dp
    val StripGap = 12.dp

    // Radii
    val ThumbRadius = 10.dp
    val MiniPlayerRadius = 14.dp
    val CardRadius = 16.dp
    val SheetTopRadius = 22.dp
    val PillRadius = 30.dp

    // Component Dimensions
    val ChipPadV = 8.dp
    val ChipPadH = 14.dp
    val ChipSelectedBorder = 1.5.dp
    val SearchPadV = 13.dp
    val SearchPadH = 16.dp
    val VideoThumbW = 92.dp
    val VideoThumbH = 56.dp
    val ContinueCardW = 220.dp
    val ContinueImageH = 108.dp
    val MusicCoverSize = 108.dp
    val MiniPlayerMarginH = 16.dp
    val MiniPlayerThumbW = 54.dp
    val MiniPlayerThumbH = 38.dp
    val ProgressBarH = 3.dp
    val PlayButtonSize = 66.dp
    val ActionCircleSize = 46.dp
    val SwitchW = 40.dp
    val SwitchH = 23.dp
    val SwitchThumb = 17.dp
    val SidePanelWidth = 260.dp
    val MinTouchTarget = 48.dp
}

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val HyprTabularSmall = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    fontFeatureSettings = "tnum",
)

val HyprTypography = Typography(
    // Screen Title: 22 bold
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
    ),
    // Song / Video Title in Player: 17 bold
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp,
    ),
    // Section & Item Title: 15 bold
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.1).sp,
    ),
    // Compact Title / Subheader
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    // Body / Chips / Search / Inputs: 13 regular
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp,
    ),
    // Secondary / Nav / Captions: 11 regular
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

internal val HyprAmbientColorScheme = darkColorScheme(
    primary = HyprColors.BrandStart,
    onPrimary = HyprColors.Background,
    primaryContainer = HyprColors.ChipSelectedBg,
    onPrimaryContainer = HyprColors.TextPrimary,
    secondary = HyprColors.BrandEnd,
    onSecondary = HyprColors.Background,
    secondaryContainer = HyprColors.SheetBg,
    onSecondaryContainer = HyprColors.TextPrimary,
    background = HyprColors.Background,
    onBackground = HyprColors.TextPrimary,
    surface = HyprColors.BottomBarBg,
    onSurface = HyprColors.TextPrimary,
    surfaceVariant = HyprColors.SheetBg,
    onSurfaceVariant = HyprColors.TextSecondary,
    outline = HyprColors.SubtleDivider,
    outlineVariant = HyprColors.SubtleDivider,
    error = HyprColors.Error,
    onError = HyprColors.Background,
)

/**
 * Draws the fixed Hypr Ambient background:
 * #101014 base + radial ellipse glow (#0F3D29) centered at (50%, 28%), fading to transparent at 62%.
 * Fixed color — never derived from thumbnails.
 */
fun Modifier.hyprAmbientBackground(): Modifier = this.drawWithCache {
    val cx = size.width * 0.50f
    val cy = size.height * 0.28f
    // Matches CSS `radial-gradient(ellipse at 50% 28%, #0f3d29, transparent 62%)`
    val rx = (size.width * 0.50f * 1.4142f * 0.62f).coerceAtLeast(1f)
    val ry = (size.height * 0.72f * 1.4142f * 0.62f).coerceAtLeast(1f)
    val scaleY = ry / rx
    val glowBrush = Brush.radialGradient(
        0.0f to HyprColors.AmbientGlow,
        1.0f to Color.Transparent,
        center = Offset(cx, cy),
        radius = rx,
    )
    onDrawBehind {
        drawRect(color = HyprColors.Background)
        scale(scaleX = 1f, scaleY = scaleY, pivot = Offset(cx, cy)) {
            drawCircle(
                brush = glowBrush,
                radius = rx,
                center = Offset(cx, cy),
            )
        }
    }
}

/**
 * Draws the Music Mode cover ambient glow:
 * #19D07A at 40% alpha, blur 70dp behind the artwork box.
 */
fun Modifier.hyprCoverGlow(
    cornerRadius: Dp = HyprDimens.ThumbRadius,
    blurRadius: Dp = 70.dp,
): Modifier = this.drawWithCache {
    val blurPx = blurRadius.toPx().coerceAtLeast(1f)
    val radiusPx = cornerRadius.toPx()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val frameworkPaint = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            color = HyprColors.CoverGlow.toArgb()
            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        }
        onDrawBehind {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(
                    0f,
                    0f,
                    size.width,
                    size.height,
                    radiusPx,
                    radiusPx,
                    frameworkPaint,
                )
            }
        }
    } else {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = (maxOf(size.width, size.height) * 0.78f).coerceAtLeast(1f)
        val glowBrush = Brush.radialGradient(
            0.0f to HyprColors.CoverGlow,
            1.0f to Color.Transparent,
            center = center,
            radius = r,
        )
        onDrawBehind {
            drawCircle(
                brush = glowBrush,
                radius = r,
                center = center,
            )
        }
    }
}

@Composable
fun HyprAmbientTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HyprAmbientColorScheme,
        typography = HyprTypography,
        content = content,
    )
}
