package dev.jon.hyprtube.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies deterministic responsive layout adaptation across:
 * - 5 Android phone profiles (Infinix X6525 baseline, Compact phone, Modern flagship, Ultra phone, Foldable)
 * - 3 Android tablet profiles (8" compact tablet, 10-11" standard tablet, 12.4-14.6" ultra tablet)
 * in both Portrait and Landscape orientations.
 */
class HyprResponsiveTest {

    @Test
    fun infinixX6525_baseline_portrait_and_landscape() {
        // Phone #1: Infinix X6525 (720x1612 @ 320dpi -> 360x806 dp)
        val portrait = computeHyprLayoutMetrics(360.dp, 806.dp)
        assertEquals(HyprDeviceClass.STANDARD_PHONE, portrait.deviceClass)
        assertFalse(portrait.isTablet)
        assertFalse(portrait.useNavRail)
        assertFalse(portrait.useHorizontalPlayer)
        assertEquals(16.dp, portrait.screenMarginH)
        assertEquals(1, portrait.gridColumns)
        assertEquals(220.dp, portrait.continueCardWidth)
        assertEquals(108.dp, portrait.musicCoverSize)
        assertEquals(265.dp, portrait.playerVideoMinHeight)
        assertEquals(325.dp, portrait.playerVideoMaxHeight)
        assertTrue(portrait.distributeModeChips)

        val landscape = computeHyprLayoutMetrics(806.dp, 360.dp)
        assertEquals(HyprDeviceClass.STANDARD_PHONE, landscape.deviceClass)
        assertTrue(landscape.isLandscape)
        assertTrue(landscape.useNavRail)
        assertTrue(landscape.useHorizontalPlayer)
        assertEquals(62.dp, landscape.navRailWidth)
        assertEquals(2, landscape.gridColumns)
    }

    @Test
    fun compact_modern_ultra_and_foldable_phones() {
        // Phone #2: Compact phone (340x680 dp / 360x640 dp)
        val compact = computeHyprLayoutMetrics(360.dp, 640.dp)
        assertEquals(HyprDeviceClass.COMPACT_PHONE, compact.deviceClass)
        assertEquals(14.dp, compact.screenMarginH)
        assertEquals(200.dp, compact.continueCardWidth)
        assertTrue(compact.playerVideoMaxHeight <= 290.dp)

        // Phone #3: Modern Standard/Large (Pixel 8 / Galaxy S24: 412x915 dp)
        val modern = computeHyprLayoutMetrics(412.dp, 915.dp)
        assertEquals(HyprDeviceClass.LARGE_PHONE, modern.deviceClass)
        assertFalse(modern.useNavRail)
        assertEquals(18.dp, modern.screenMarginH)
        assertEquals(240.dp, modern.continueCardWidth)

        // Phone #4: Flagship Ultra (S24 Ultra / OnePlus 12: 448x960 dp)
        val ultraLand = computeHyprLayoutMetrics(960.dp, 448.dp)
        assertEquals(HyprDeviceClass.LARGE_PHONE, ultraLand.deviceClass)
        assertTrue(ultraLand.useNavRail)
        assertTrue(ultraLand.useHorizontalPlayer)
        assertEquals(3, ultraLand.gridColumns)

        // Phone #5: Foldable Unfolded Inner (Galaxy Z Fold: 690x829 dp)
        val fold = computeHyprLayoutMetrics(690.dp, 829.dp)
        assertEquals(HyprDeviceClass.SMALL_TABLET, fold.deviceClass)
        assertTrue(fold.useNavRail)
        assertTrue(fold.useSplitOfflinePlaylists)
        assertFalse(fold.useHorizontalPlayer) // Portrait-like foldable uses centered vertical player
        assertEquals(2, fold.gridColumns)
    }

    @Test
    fun three_android_tablet_profiles_portrait_and_landscape() {
        // Tablet #1: Compact 8" Tablet (Galaxy Tab A9 / Tab M8: 600x960 dp)
        val tab8Port = computeHyprLayoutMetrics(600.dp, 960.dp)
        assertEquals(HyprDeviceClass.SMALL_TABLET, tab8Port.deviceClass)
        assertTrue(tab8Port.isTablet)
        assertTrue(tab8Port.useNavRail)
        assertFalse(tab8Port.useHorizontalPlayer)
        assertEquals(2, tab8Port.gridColumns)
        assertEquals(74.dp, tab8Port.navRailWidth)

        val tab8Land = computeHyprLayoutMetrics(960.dp, 600.dp)
        assertTrue(tab8Land.useHorizontalPlayer)
        assertEquals(3, tab8Land.gridColumns)
        assertEquals(600.dp, tab8Land.miniPlayerMaxWidth)

        // Tablet #2: Standard 10-11" Tablet (Galaxy Tab S9 / Xiaomi Pad 6: 800x1280 dp)
        val tab10Port = computeHyprLayoutMetrics(800.dp, 1280.dp)
        assertEquals(HyprDeviceClass.MEDIUM_TABLET, tab10Port.deviceClass)
        assertTrue(tab10Port.isTablet)
        assertFalse(tab10Port.useHorizontalPlayer)
        assertEquals(2, tab10Port.gridColumns)
        assertEquals(540.dp, tab10Port.playerControlsMaxWidth)

        val tab10Land = computeHyprLayoutMetrics(1280.dp, 800.dp)
        assertTrue(tab10Land.useHorizontalPlayer)
        assertEquals(4, tab10Land.gridColumns)
        assertEquals(780.dp, tab10Land.settingsMaxWidth)

        // Tablet #3: Large 12.4-14.6" Ultra Tablet (Galaxy Tab S9 Ultra: 1000x1480 dp)
        val tabUltraPort = computeHyprLayoutMetrics(1000.dp, 1480.dp)
        assertEquals(HyprDeviceClass.LARGE_TABLET, tabUltraPort.deviceClass)
        assertEquals(84.dp, tabUltraPort.navRailWidth)
        assertEquals(3, tabUltraPort.gridColumns)
        assertEquals(Dp(148f), tabUltraPort.musicCoverSize)

        val tabUltraLand = computeHyprLayoutMetrics(1480.dp, 1000.dp)
        assertEquals(4, tabUltraLand.gridColumns)
        assertEquals(36.dp, tabUltraLand.screenMarginH)
        assertTrue(tabUltraLand.useHorizontalPlayer)
    }
}
