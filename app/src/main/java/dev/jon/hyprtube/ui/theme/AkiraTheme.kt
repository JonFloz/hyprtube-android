package dev.jon.hyprtube.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jon.hyprtube.R
import dev.jon.hyprtube.model.AppThemeMode

/**
 * Active visual theme mode provided across the entire Compose tree.
 * Switching in Settings updates every screen immediately with zero Activity restart.
 */
val LocalHyprThemeMode = compositionLocalOf { AppThemeMode.AMBIENT }

@Composable
fun isAkiraTheme(): Boolean = LocalHyprThemeMode.current == AppThemeMode.AKIRA

@Composable
fun isVoidTheme(): Boolean = LocalHyprThemeMode.current == AppThemeMode.VOID

/**
 * Exact color tokens from `hyprtube_akira_design_system.md` (HyprTube Akira).
 */
object AkiraColors {
    val Primary = Color(0xFFFF2A4B)           // Akira Crimson
    val OnPrimary = Color(0xFF000000)
    val Secondary = Color(0xFF00F0FF)         // Electric Cyan
    val OnSecondary = Color(0xFF000000)
    val Tertiary = Color(0xFFFFE600)          // Hazard Yellow
    val OnTertiary = Color(0xFF000000)

    val Background = Color(0xFF09090D)        // Deep Solid Obsidian
    val OnBackground = Color(0xFFF4F4F8)
    val Surface = Color(0xFF09090D)
    val SurfaceContainerLow = Color(0xFF12121A)
    val SurfaceContainer = Color(0xFF181824)
    val SurfaceContainerHigh = Color(0xFF222232)
    val SurfaceContainerHighest = Color(0xFF2D2D42)

    val OnSurface = Color(0xFFF4F4F8)
    val OnSurfaceVariant = Color(0xFF9CA3B8)
    val Outline = Color(0xFF616684)
    val OutlineVariant = Color(0xFF2A2D3D)

    val Error = Color(0xFFFF2A4B)
    val OnError = Color(0xFF000000)
    val Warning = Color(0xFFFFE600)
    val OnWarning = Color(0xFF000000)
    val Success = Color(0xFF00FF9D)
    val OnSuccess = Color(0xFF000000)

    val Scrim = Color(0xCC09090D)
    val ScrimLight = Color(0x99090D0D)

    fun rowAccent(index: Int): Color = when (index % 3) {
        0 -> Primary
        1 -> Secondary
        else -> Tertiary
    }
}

val Exo2FontFamily = FontFamily(
    Font(R.font.exo2_bold, FontWeight.Bold),
    Font(R.font.exo2_extrabold, FontWeight.ExtraBold),
)

val RecursiveFontFamily = FontFamily(
    Font(R.font.recursive_regular, FontWeight.Normal),
    Font(R.font.recursive_medium, FontWeight.Medium),
    Font(R.font.recursive_semibold, FontWeight.SemiBold),
    Font(R.font.recursive_semibold, FontWeight.Bold),
)

val SourceCodeProFontFamily = FontFamily(
    Font(R.font.source_code_pro_medium, FontWeight.Normal),
    Font(R.font.source_code_pro_medium, FontWeight.Medium),
    Font(R.font.source_code_pro_semibold, FontWeight.SemiBold),
    Font(R.font.source_code_pro_semibold, FontWeight.Bold),
)

/**
 * Exact typography tokens from `hyprtube_akira_design_system.md`.
 */
object AkiraTextStyles {
    val HeadlineLg = TextStyle(
        fontFamily = Exo2FontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.4.sp,
    )
    val HeadlineLgMobile = TextStyle(
        fontFamily = Exo2FontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.4.sp,
    )
    val HeadlineSm = TextStyle(
        fontFamily = Exo2FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.6.sp,
    )
    val TitleMd = TextStyle(
        fontFamily = RecursiveFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    )
    val BodyMd = TextStyle(
        fontFamily = RecursiveFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    )
    val BodySm = TextStyle(
        fontFamily = RecursiveFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    )
    val LabelLg = TextStyle(
        fontFamily = SourceCodeProFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.5.sp,
        fontFeatureSettings = "tnum",
    )
    val LabelMd = TextStyle(
        fontFamily = SourceCodeProFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
    )
    val LabelSm = TextStyle(
        fontFamily = SourceCodeProFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
    )
}

val AkiraTypography = Typography(
    headlineLarge = AkiraTextStyles.HeadlineLg,
    headlineSmall = AkiraTextStyles.HeadlineLgMobile,
    titleLarge = AkiraTextStyles.HeadlineSm,
    titleMedium = AkiraTextStyles.TitleMd,
    titleSmall = AkiraTextStyles.BodyMd,
    bodyMedium = AkiraTextStyles.BodyMd,
    bodySmall = AkiraTextStyles.BodySm,
    labelLarge = AkiraTextStyles.LabelLg,
    labelMedium = AkiraTextStyles.LabelMd,
    labelSmall = AkiraTextStyles.LabelSm,
)

private val AkiraColorScheme = darkColorScheme(
    primary = AkiraColors.Primary,
    onPrimary = AkiraColors.OnPrimary,
    primaryContainer = AkiraColors.SurfaceContainerHigh,
    onPrimaryContainer = AkiraColors.OnSurface,
    secondary = AkiraColors.Secondary,
    onSecondary = AkiraColors.OnSecondary,
    secondaryContainer = AkiraColors.SurfaceContainer,
    onSecondaryContainer = AkiraColors.OnSurface,
    tertiary = AkiraColors.Tertiary,
    onTertiary = AkiraColors.OnTertiary,
    background = AkiraColors.Background,
    onBackground = AkiraColors.OnBackground,
    surface = AkiraColors.Surface,
    onSurface = AkiraColors.OnSurface,
    surfaceVariant = AkiraColors.SurfaceContainer,
    onSurfaceVariant = AkiraColors.OnSurfaceVariant,
    outline = AkiraColors.Outline,
    outlineVariant = AkiraColors.OutlineVariant,
    error = AkiraColors.Error,
    onError = AkiraColors.OnError,
)

/**
 * Immutable 45-degree chamfered shape matching `.cyber-chamfer` (top-right + bottom-left cuts)
 * and `.cyber-chamfer-sm` (top-right cut only) without per-composition allocations.
 */
@Immutable
class CyberChamferShape(
    val topRightCut: Dp,
    val bottomLeftCut: Dp = 0.dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val maxCut = minOf(size.width, size.height) * 0.45f
        val tr = with(density) { topRightCut.toPx() }.coerceIn(0f, maxCut)
        val bl = with(density) { bottomLeftCut.toPx() }.coerceIn(0f, maxCut)
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width - tr, 0f)
            lineTo(size.width, tr)
            lineTo(size.width, size.height)
            lineTo(bl, size.height)
            if (bl > 0f) {
                lineTo(0f, size.height - bl)
            }
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is CyberChamferShape && topRightCut == other.topRightCut && bottomLeftCut == other.bottomLeftCut)

    override fun hashCode(): Int = 31 * topRightCut.hashCode() + bottomLeftCut.hashCode()
}

object AkiraShapes {
    val None = RoundedCornerShape(0.dp)
    val Sm = RoundedCornerShape(2.dp)
    val Default = RoundedCornerShape(4.dp)
    val Md = RoundedCornerShape(6.dp)
    val Chamfer12: Shape = CyberChamferShape(12.dp, 12.dp)
    val Chamfer10: Shape = CyberChamferShape(10.dp, 10.dp)
    val Chamfer8: Shape = CyberChamferShape(8.dp, 8.dp)
    val ChamferSm10: Shape = CyberChamferShape(10.dp, 0.dp)
    val ChamferSm8: Shape = CyberChamferShape(8.dp, 0.dp)
    val ChamferSm6: Shape = CyberChamferShape(6.dp, 0.dp)
}

@Composable
fun rememberCyberChamferShape(
    topRightCut: Dp = 12.dp,
    bottomLeftCut: Dp = 12.dp,
): Shape = when {
    topRightCut == 12.dp && bottomLeftCut == 12.dp -> AkiraShapes.Chamfer12
    topRightCut == 10.dp && bottomLeftCut == 10.dp -> AkiraShapes.Chamfer10
    topRightCut == 8.dp && bottomLeftCut == 8.dp -> AkiraShapes.Chamfer8
    topRightCut == 10.dp && bottomLeftCut == 0.dp -> AkiraShapes.ChamferSm10
    topRightCut == 8.dp && bottomLeftCut == 0.dp -> AkiraShapes.ChamferSm8
    topRightCut == 6.dp && bottomLeftCut == 0.dp -> AkiraShapes.ChamferSm6
    else -> remember(topRightCut, bottomLeftCut) { CyberChamferShape(topRightCut, bottomLeftCut) }
}

@Composable
fun rememberCyberChamferSmShape(cut: Dp = 8.dp): Shape =
    rememberCyberChamferShape(topRightCut = cut, bottomLeftCut = 0.dp)

private val TwoDigitLookup = Array(100) { i -> if (i < 10) "0$i" else i.toString() }

/** Zero-allocation 2-digit index formatter for LazyColumn cyber rows ("01".."99", "100"..). */
fun formatTwoDigits(value: Int): String =
    if (value in 0..99) TwoDigitLookup[value] else value.toString()

/**
 * Dispatches root screen background cleanly between Hypr Ambient (emerald radial glow),
 * HyprTube Akira (matte deep solid obsidian `#09090D`), and HyprTube Void (`#050507`).
 */
fun Modifier.hyprAppBackground(themeMode: AppThemeMode): Modifier = when (themeMode) {
    AppThemeMode.AKIRA -> this.background(AkiraColors.Background)
    AppThemeMode.VOID -> this.background(VoidColors.Background)
    AppThemeMode.AMBIENT -> this.hyprAmbientBackground()
}

fun Modifier.hyprAppBackground(isAkira: Boolean): Modifier =
    if (isAkira) this.background(AkiraColors.Background) else this.hyprAmbientBackground()

/**
 * Draws a crisp left neon accent bar (`border-l-2` / `border-l-4`) with cached geometry.
 */
fun Modifier.akiraLeftAccent(
    color: Color,
    width: Dp = 2.dp,
): Modifier = this.drawWithCache {
    val w = width.toPx()
    val barSize = Size(w, size.height)
    onDrawBehind {
        drawRect(
            color = color,
            topLeft = Offset.Zero,
            size = barSize,
        )
    }
}

/**
 * Single-pass, zero-clip Akira card surface for high-FPS LazyColumn scrolling:
 * draws solid background + hairline 1dp border + optional left neon accent bar in ONE draw pass
 * with ZERO RRect clip layer overhead.
 */
fun Modifier.akiraCardSurface(
    background: Color,
    borderColor: Color,
    leftAccentColor: Color? = null,
    leftAccentWidth: Dp = 2.dp,
): Modifier = this.drawWithCache {
    val strokePx = 1.dp.toPx()
    val halfStroke = strokePx / 2f
    val borderTopLeft = Offset(halfStroke, halfStroke)
    val borderSize = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
    val borderStroke = Stroke(width = strokePx)
    val accentW = leftAccentWidth.toPx()
    val accentSize = Size(accentW, size.height)
    onDrawBehind {
        drawRect(color = background)
        drawRect(
            color = borderColor,
            topLeft = borderTopLeft,
            size = borderSize,
            style = borderStroke,
        )
        if (leftAccentColor != null) {
            drawRect(
                color = leftAccentColor,
                topLeft = Offset.Zero,
                size = accentSize,
            )
        }
    }
}

/**
 * Draws crisp HUD viewfinder corner reticles (Cyan top corners, optional Crimson bottom corners)
 * in Draw phase with zero extra layout nodes.
 */
fun Modifier.akiraCornerReticles(
    inset: Dp = 8.dp,
    armLength: Dp = 12.dp,
    strokeWidth: Dp = 2.dp,
    topColor: Color = AkiraColors.Secondary,
    bottomColor: Color? = AkiraColors.Primary,
): Modifier = this.drawWithCache {
    val pad = inset.toPx()
    val arm = armLength.toPx()
    val sw = strokeWidth.toPx()
    onDrawWithContent {
        drawContent()
        val left = pad
        val top = pad
        val right = size.width - pad
        val bottom = size.height - pad
        // Top-Left
        drawLine(topColor, Offset(left, top), Offset(left + arm, top), sw, StrokeCap.Square)
        drawLine(topColor, Offset(left, top), Offset(left, top + arm), sw, StrokeCap.Square)
        // Top-Right
        drawLine(topColor, Offset(right - arm, top), Offset(right, top), sw, StrokeCap.Square)
        drawLine(topColor, Offset(right, top), Offset(right, top + arm), sw, StrokeCap.Square)
        // Bottom corners (optional)
        if (bottomColor != null) {
            drawLine(bottomColor, Offset(left, bottom), Offset(left + arm, bottom), sw, StrokeCap.Square)
            drawLine(bottomColor, Offset(left, bottom - arm), Offset(left, bottom), sw, StrokeCap.Square)
            drawLine(bottomColor, Offset(right - arm, bottom), Offset(right, bottom), sw, StrokeCap.Square)
            drawLine(bottomColor, Offset(right, bottom - arm), Offset(right, bottom), sw, StrokeCap.Square)
        }
    }
}

@Composable
fun HyprTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalHyprThemeMode provides themeMode) {
        MaterialTheme(
            colorScheme = when (themeMode) {
                AppThemeMode.AKIRA -> AkiraColorScheme
                AppThemeMode.VOID -> VoidColorScheme
                AppThemeMode.AMBIENT -> HyprAmbientColorScheme
            },
            typography = when (themeMode) {
                AppThemeMode.AKIRA -> AkiraTypography
                AppThemeMode.VOID -> VoidTypography
                AppThemeMode.AMBIENT -> HyprTypography
            },
            content = content,
        )
    }
}
