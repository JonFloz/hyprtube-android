package dev.jon.hyprtube.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jon.hyprtube.R

/**
 * Exact color tokens from `hyprtube_void_design_system.md` (HyprTube Void / Void Bento).
 * Strictly achromatic obsidian void with stark off-white primary ink, cool graphite tonal steps,
 * barely-there 1dp hairline outlines, and isolated functional status hues.
 */
object VoidColors {
    val Primary = Color(0xFFF5F5F7)
    val OnPrimary = Color(0xFF0D0D11)
    val PrimaryContainer = Color(0xFF22222B)
    val OnPrimaryContainer = Color(0xFFF5F5F7)

    val Secondary = Color(0xFFB0B2BE)
    val OnSecondary = Color(0xFF0D0D11)
    val SecondaryContainer = Color(0xFF1A1A21)
    val OnSecondaryContainer = Color(0xFFE2E2E8)

    val Tertiary = Color(0xFFE2E2E8)
    val OnTertiary = Color(0xFF0D0D11)

    val Background = Color(0xFF050507)
    val OnBackground = Color(0xFFF5F5F7)
    val Surface = Color(0xFF050507)
    val SurfaceContainerLowest = Color(0xFF08080B)
    val SurfaceContainerLow = Color(0xFF0D0D11)
    val SurfaceContainer = Color(0xFF131318)
    val SurfaceContainerHigh = Color(0xFF1A1A21)
    val SurfaceContainerHighest = Color(0xFF22222B)

    val OnSurface = Color(0xFFF5F5F7)
    val OnSurfaceVariant = Color(0xFF9294A0)
    val Outline = Color(0xFF3B3C46)
    val OutlineVariant = Color(0xFF1B1B22)

    val Error = Color(0xFFFF5449)
    val OnError = Color(0xFF050507)
    val Warning = Color(0xFFF5B749)
    val OnWarning = Color(0xFF050507)
    val Success = Color(0xFF4ADE80)
    val OnSuccess = Color(0xFF050507)

    // Semi-transparent surfaces matching Tailwind modifiers (bg-background/95, /85, /80, /75, /60)
    val DockBackdrop = Color(0xF2050507)      // bg-background/95
    val Overlay85 = Color(0xD9050507)         // bg-background/85
    val Overlay80 = Color(0xCC050507)         // bg-background/80
    val Overlay75 = Color(0xBF050507)         // bg-background/75
    val Background60 = Color(0x99050507)      // bg-background/60
    val Background50 = Color(0x80050507)      // bg-background/50
    val PrimarySubtle = Color(0x1AF5F5F7)     // bg-primary/10
    val Scrim = Color(0xCC050507)
}

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val GeistFontFamily = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_semibold, FontWeight.Bold),
)

val SpaceMonoFontFamily = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.Normal),
    Font(R.font.space_mono_regular, FontWeight.Medium),
    Font(R.font.space_mono_bold, FontWeight.SemiBold),
    Font(R.font.space_mono_bold, FontWeight.Bold),
)

/**
 * Exact typography tokens from `hyprtube_void_design_system.md`.
 */
object VoidTextStyles {
    val DisplayLg = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.75).sp,
    )
    val DisplayLgMobile = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    )
    val HeadlineLg = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    )
    val HeadlineLgMobile = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    )
    val HeadlineSm = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
    )
    val TitleMd = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    )
    val BodyMd = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    )
    val LabelLg = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    )
    val LabelMd = TextStyle(
        fontFamily = SpaceMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
    )
    val LabelSm = TextStyle(
        fontFamily = SpaceMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.35.sp,
        fontFeatureSettings = "tnum",
    )
    val LabelXs = TextStyle(
        fontFamily = SpaceMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.35.sp,
        fontFeatureSettings = "tnum",
    )
}

val VoidTypography = Typography(
    displayLarge = VoidTextStyles.DisplayLg,
    displayMedium = VoidTextStyles.DisplayLgMobile,
    headlineLarge = VoidTextStyles.HeadlineLg,
    headlineSmall = VoidTextStyles.HeadlineLgMobile,
    titleLarge = VoidTextStyles.HeadlineSm,
    titleMedium = VoidTextStyles.TitleMd,
    titleSmall = VoidTextStyles.LabelLg,
    bodyMedium = VoidTextStyles.BodyMd,
    bodySmall = VoidTextStyles.LabelSm,
    labelLarge = VoidTextStyles.LabelLg,
    labelMedium = VoidTextStyles.LabelMd,
    labelSmall = VoidTextStyles.LabelSm,
)

internal val VoidColorScheme = darkColorScheme(
    primary = VoidColors.Primary,
    onPrimary = VoidColors.OnPrimary,
    primaryContainer = VoidColors.PrimaryContainer,
    onPrimaryContainer = VoidColors.OnPrimaryContainer,
    secondary = VoidColors.Secondary,
    onSecondary = VoidColors.OnSecondary,
    secondaryContainer = VoidColors.SecondaryContainer,
    onSecondaryContainer = VoidColors.OnSecondaryContainer,
    tertiary = VoidColors.Tertiary,
    onTertiary = VoidColors.OnTertiary,
    background = VoidColors.Background,
    onBackground = VoidColors.OnBackground,
    surface = VoidColors.Surface,
    onSurface = VoidColors.OnSurface,
    surfaceVariant = VoidColors.SurfaceContainer,
    onSurfaceVariant = VoidColors.OnSurfaceVariant,
    outline = VoidColors.Outline,
    outlineVariant = VoidColors.OutlineVariant,
    error = VoidColors.Error,
    onError = VoidColors.OnError,
)

object VoidShapes {
    val Sm = RoundedCornerShape(8.dp)       // rounded-sm
    val Md = RoundedCornerShape(12.dp)      // rounded-md / DEFAULT
    val Lg = RoundedCornerShape(16.dp)      // rounded-lg
    val Xl = RoundedCornerShape(20.dp)      // rounded-xl
    val SheetTop = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val Full = CircleShape                  // rounded-full
}

object VoidDimens {
    val GutterXs = 4.dp
    val GutterSm = 8.dp
    val GutterMd = 16.dp
    val GutterLg = 24.dp
    val GutterXl = 32.dp
    val SectionGap = 24.dp
    val PageMargin = 20.dp
    val BentoGap = 10.dp
}
