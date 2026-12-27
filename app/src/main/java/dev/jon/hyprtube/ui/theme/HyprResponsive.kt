package dev.jon.hyprtube.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Canonical device size classes calibrated against 5 Android phones (anchored to Infinix X6525
 * as the 1.0x reference baseline) and 3 Android tablets:
 *
 * Phones (5 reference baselines):
 * 1. Infinix X6525 (Baseline 1.0x)        : 720x1612 @ 320dpi  -> 360 x 806 dp (STANDARD_PHONE)
 * 2. Compact Phone (Galaxy S10e / Pixel 4a): 720x1280 / 1080x2280 -> 340-360 x 640-720 dp (COMPACT_PHONE)
 * 3. Modern Mid/Flagship (Pixel 8 / S24)  : 1080x2400 @ 420dpi -> 411 x 914 dp (LARGE_PHONE)
 * 4. Ultra Flagship (S24 Ultra / OP 12)   : 1440x3120 @ 540dpi -> 427-448 x 925-960 dp (LARGE_PHONE)
 * 5. Foldable Inner (Galaxy Z Fold)       : 1812x2176 @ 420dpi -> 690 x 829 dp (SMALL_TABLET)
 *
 * Tablets (3 reference baselines):
 * 6. Compact 8" Tablet (Tab A9 / Tab M8)  : 800x1340 @ 213dpi  -> 600 x 1006 dp (SMALL_TABLET)
 * 7. Standard 10-11" Tablet (Tab S9 / Pad6): 1600x2560 @ 300dpi -> 853 x 1365 dp (MEDIUM_TABLET)
 * 8. Ultra 12.4-14.6" Tablet (Tab S9 Ultra): 1848x2960 @ 240dpi -> 1232 x 1973 dp (LARGE_TABLET)
 */
enum class HyprDeviceClass {
    COMPACT_PHONE,
    STANDARD_PHONE,
    LARGE_PHONE,
    SMALL_TABLET,
    MEDIUM_TABLET,
    LARGE_TABLET,
}

@Immutable
data class HyprLayoutMetrics(
    val deviceClass: HyprDeviceClass = HyprDeviceClass.STANDARD_PHONE,
    val widthDp: Dp = 360.dp,
    val heightDp: Dp = 806.dp,
    val isLandscape: Boolean = false,
    val isTablet: Boolean = false,
    val useNavRail: Boolean = false,
    val useHorizontalPlayer: Boolean = false,
    val useSplitOfflinePlaylists: Boolean = false,
    val navRailWidth: Dp = 62.dp,
    val screenMarginH: Dp = 16.dp,
    val sectionGap: Dp = 12.dp,
    val gridColumns: Int = 1,
    val offlineGridMinCardWidth: Dp = 250.dp,
    val continueCardWidth: Dp = 220.dp,
    val continueImageHeight: Dp = 108.dp,
    val musicCoverSize: Dp = 108.dp,
    val miniPlayerMaxWidth: Dp = Dp.Unspecified,
    val settingsMaxWidth: Dp = Dp.Unspecified,
    val playerControlsMaxWidth: Dp = Dp.Unspecified,
    val playerArtMinDiameter: Dp = 248.dp,
    val playerArtMaxDiameter: Dp = 340.dp,
    val playerVideoHeightFraction: Float = 0.37f,
    val playerVideoMinHeight: Dp = 265.dp,
    val playerVideoMaxHeight: Dp = 325.dp,
    val distributeModeChips: Boolean = true,
) {
    val isWideLayout: Boolean get() = useNavRail
}

/**
 * Pure deterministic responsive resolver testable across all phone and tablet dimensions.
 */
fun computeHyprLayoutMetrics(widthDp: Dp, heightDp: Dp): HyprLayoutMetrics {
    val minDim = minOf(widthDp, heightDp)
    val maxDim = maxOf(widthDp, heightDp)
    val isLandscape = widthDp > heightDp
    val isTablet = minDim >= 600.dp

    val deviceClass = when {
        minDim >= 920.dp -> HyprDeviceClass.LARGE_TABLET
        minDim >= 750.dp -> HyprDeviceClass.MEDIUM_TABLET
        minDim >= 600.dp -> HyprDeviceClass.SMALL_TABLET
        minDim >= 405.dp -> HyprDeviceClass.LARGE_PHONE
        minDim < 355.dp || maxDim < 700.dp -> HyprDeviceClass.COMPACT_PHONE
        else -> HyprDeviceClass.STANDARD_PHONE // Infinix X6525 (360 x 806 dp) exact baseline
    }

    val useNavRail = widthDp >= 600.dp
    // Use horizontal side-by-side player only when actually wider than tall on >=600dp viewports;
    // tablets in Portrait (e.g. 800x1280) get a dedicated spacious Portrait player instead!
    val useHorizontalPlayer = widthDp >= 600.dp && isLandscape

    val navRailWidth = when {
        !isTablet -> 62.dp // Phone landscape: tight rail hugging 22dp icons
        deviceClass == HyprDeviceClass.LARGE_TABLET -> 84.dp
        else -> 74.dp
    }

    val screenMarginH = when (deviceClass) {
        HyprDeviceClass.COMPACT_PHONE -> 14.dp
        HyprDeviceClass.STANDARD_PHONE -> 16.dp // Infinix baseline
        HyprDeviceClass.LARGE_PHONE -> 18.dp
        HyprDeviceClass.SMALL_TABLET -> if (isLandscape) 24.dp else 20.dp
        HyprDeviceClass.MEDIUM_TABLET -> if (isLandscape) 28.dp else 24.dp
        HyprDeviceClass.LARGE_TABLET -> if (isLandscape) 36.dp else 28.dp
    }

    val gridColumns = when {
        widthDp >= 1140.dp -> 4
        widthDp >= 840.dp -> 3
        widthDp >= 600.dp -> 2
        else -> 1
    }

    val offlineGridMinCardWidth = when (deviceClass) {
        HyprDeviceClass.LARGE_TABLET -> 290.dp
        HyprDeviceClass.MEDIUM_TABLET -> 270.dp
        else -> 250.dp
    }

    val (continueW, continueH) = when (deviceClass) {
        HyprDeviceClass.COMPACT_PHONE -> 200.dp to 98.dp
        HyprDeviceClass.STANDARD_PHONE -> 220.dp to 108.dp
        HyprDeviceClass.LARGE_PHONE -> 240.dp to 120.dp
        HyprDeviceClass.SMALL_TABLET -> 256.dp to 132.dp
        HyprDeviceClass.MEDIUM_TABLET -> 274.dp to 142.dp
        HyprDeviceClass.LARGE_TABLET -> 296.dp to 156.dp
    }

    val musicCoverSize = when (deviceClass) {
        HyprDeviceClass.COMPACT_PHONE -> 98.dp
        HyprDeviceClass.STANDARD_PHONE -> 108.dp
        HyprDeviceClass.LARGE_PHONE -> 118.dp
        HyprDeviceClass.SMALL_TABLET -> 128.dp
        HyprDeviceClass.MEDIUM_TABLET -> 136.dp
        HyprDeviceClass.LARGE_TABLET -> 148.dp
    }

    val miniPlayerMaxWidth = when {
        isTablet && widthDp >= 780.dp -> 600.dp
        else -> Dp.Unspecified
    }

    val settingsMaxWidth = when {
        isTablet -> 780.dp
        else -> Dp.Unspecified
    }

    val playerControlsMaxWidth = when {
        isTablet && !useHorizontalPlayer -> 540.dp
        else -> Dp.Unspecified
    }

    val (artMin, artMax) = when (deviceClass) {
        HyprDeviceClass.COMPACT_PHONE -> 212.dp to 290.dp
        HyprDeviceClass.STANDARD_PHONE -> 248.dp to 340.dp
        HyprDeviceClass.LARGE_PHONE -> 264.dp to 360.dp
        HyprDeviceClass.SMALL_TABLET -> 280.dp to 370.dp
        HyprDeviceClass.MEDIUM_TABLET -> 310.dp to 420.dp
        HyprDeviceClass.LARGE_TABLET -> 340.dp to 460.dp
    }

    val (videoFrac, videoMin, videoMax) = when {
        isTablet && !useHorizontalPlayer -> Triple(0.42f, 340.dp, 520.dp)
        deviceClass == HyprDeviceClass.COMPACT_PHONE -> Triple(0.35f, 220.dp, 285.dp)
        else -> Triple(0.37f, 265.dp, 325.dp) // Exact Infinix baseline midpoint
    }

    // Evenly distribute the 4 mode chips flush to the search bar width on phones & compact portrait
    val distributeModeChips = !isLandscape && !isTablet

    return HyprLayoutMetrics(
        deviceClass = deviceClass,
        widthDp = widthDp,
        heightDp = heightDp,
        isLandscape = isLandscape,
        isTablet = isTablet,
        useNavRail = useNavRail,
        useHorizontalPlayer = useHorizontalPlayer,
        useSplitOfflinePlaylists = widthDp >= 600.dp,
        navRailWidth = navRailWidth,
        screenMarginH = screenMarginH,
        sectionGap = if (isTablet) 14.dp else 12.dp,
        gridColumns = gridColumns,
        offlineGridMinCardWidth = offlineGridMinCardWidth,
        continueCardWidth = continueW,
        continueImageHeight = continueH,
        musicCoverSize = musicCoverSize,
        miniPlayerMaxWidth = miniPlayerMaxWidth,
        settingsMaxWidth = settingsMaxWidth,
        playerControlsMaxWidth = playerControlsMaxWidth,
        playerArtMinDiameter = artMin,
        playerArtMaxDiameter = artMax,
        playerVideoHeightFraction = videoFrac,
        playerVideoMinHeight = videoMin,
        playerVideoMaxHeight = videoMax,
        distributeModeChips = distributeModeChips,
    )
}

val LocalHyprLayout = staticCompositionLocalOf { HyprLayoutMetrics() }
