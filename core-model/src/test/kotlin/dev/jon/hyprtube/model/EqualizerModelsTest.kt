package dev.jon.hyprtube.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `built-in presets contain all 4 required acoustic profiles and Modo Normal is flat`() {
        val cfg = EqualizerConfig()
        assertEquals(4, cfg.builtInProfiles.size)

        val ids = cfg.builtInProfiles.map { it.id }
        assertEquals(
            listOf(
                EqualizerConfig.PRESET_NORMAL_ID,
                EqualizerConfig.PRESET_AIRPODS_ID,
                EqualizerConfig.PRESET_EARPHONES_ID,
                EqualizerConfig.PRESET_BT_SPEAKER_ID,
            ),
            ids,
        )

        val normal = cfg.builtInProfiles.first { it.id == EqualizerConfig.PRESET_NORMAL_ID }
        assertEquals("Modo Normal", normal.name)
        assertEquals(List(10) { 0 }, normal.bandsDb)
        assertEquals(0, normal.bassBoost)
        assertTrue(normal.isBuiltIn)

        // Built-in profiles cannot be deleted or overwritten
        val selectedAirpods = cfg.selectProfile(EqualizerConfig.PRESET_AIRPODS_ID)
        assertTrue(selectedAirpods.enabled)
        assertEquals("AirPods", selectedAirpods.activeDisplayName)
        assertEquals(selectedAirpods, selectedAirpods.deleteProfile(EqualizerConfig.PRESET_AIRPODS_ID))
        assertEquals(
            selectedAirpods,
            selectedAirpods.updateExistingProfile(EqualizerConfig.PRESET_AIRPODS_ID, newName = "Hacked"),
        )
    }

    @Test
    fun `normalization enforces 10 bands clamped to -12 to +12 dB and 0 to 100 bass`() {
        val raw = EqualizerConfig(
            enabled = true,
            activeProfileId = "missing_id",
            bandsDb = listOf(-30, 25, 4),
            bassBoost = 150,
            profiles = listOf(
                EqualizerProfile(id = "p1", name = "  Trap  ", bandsDb = listOf(20, -20), bassBoost = -5),
                EqualizerProfile(id = "p1", name = "Duplicate"),
                EqualizerProfile(id = EqualizerConfig.PRESET_AIRPODS_ID, name = "Fake BuiltIn"),
                EqualizerProfile(id = "", name = "Invalid"),
            ),
        ).normalized()

        assertNull(raw.activeProfileId)
        assertEquals(10, raw.bandsDb.size)
        assertEquals(listOf(-12, 12, 4, 0, 0, 0, 0, 0, 0, 0), raw.bandsDb)
        assertEquals(100, raw.bassBoost)
        assertEquals(1, raw.profiles.size)
        assertEquals("Trap", raw.profiles.first().name)
        assertEquals(listOf(12, -12, 0, 0, 0, 0, 0, 0, 0, 0), raw.profiles.first().bandsDb)
        assertEquals(0, raw.profiles.first().bassBoost)
    }

    @Test
    fun `profile lifecycle create select modify update rename delete`() {
        var cfg = EqualizerConfig()
            .withBand(0, 6)
            .withBand(1, 5)
            .withBand(9, 4)
            .withBass(70)
            .saveAsNewProfile(rawName = "Bass Heavy", id = "eq_1", nowMs = 1000L)

        assertTrue(cfg.enabled)
        assertEquals("eq_1", cfg.activeProfileId)
        assertEquals("Bass Heavy", cfg.activeDisplayName)
        assertFalse(cfg.isModifiedFromActiveProfile)

        // Modifying a band marks profile as modified
        cfg = cfg.withBand(0, 9)
        assertTrue(cfg.isModifiedFromActiveProfile)

        // Updating active profile clears modified flag
        cfg = cfg.updateExistingProfile(profileId = "eq_1", newBandsDb = cfg.bandsDb, newBassBoost = 80, nowMs = 2000L)
        assertFalse(cfg.isModifiedFromActiveProfile)
        assertEquals(80, cfg.bassBoost)
        assertEquals(9, cfg.activeProfile?.bandsDb?.get(0))

        // Renaming active profile
        cfg = cfg.updateExistingProfile(profileId = "eq_1", newName = "Club Bass")
        assertEquals("Club Bass", cfg.activeDisplayName)

        // Create second profile and switch between built-in and custom
        cfg = cfg.resetFlat().withBand(5, 5).withBand(6, 6).saveAsNewProfile("Vocal", "eq_2")
        assertEquals("eq_2", cfg.activeProfileId)
        assertEquals("Vocal", cfg.activeDisplayName)

        cfg = cfg.selectProfile(EqualizerConfig.PRESET_BT_SPEAKER_ID)
        assertEquals("Parlante Bluetooth", cfg.activeDisplayName)

        cfg = cfg.selectProfile("eq_1")
        assertEquals("eq_1", cfg.activeProfileId)
        assertEquals(80, cfg.bassBoost)
        assertEquals(9, cfg.bandsDb[0])

        // Deleting active custom profile clears activeProfileId cleanly
        cfg = cfg.deleteProfile("eq_1")
        assertNull(cfg.activeProfileId)
        assertEquals("Personalizado", cfg.activeDisplayName)
        assertEquals(1, cfg.profiles.size)
        assertEquals(5, cfg.allProfiles.size) // 4 built-in + 1 custom
    }

    @Test
    fun `json roundtrip preserves AppSettings with equalizer profiles`() {
        val eq = EqualizerConfig()
            .withBand(0, 8)
            .withBand(8, 5)
            .withBass(60)
            .saveAsNewProfile("Custom 1", "p_custom")
        val settings = AppSettings(themeMode = AppThemeMode.AKIRA, equalizer = eq)
        val encoded = json.encodeToString(settings)
        val decoded = json.decodeFromString<AppSettings>(encoded)
        assertEquals(settings, decoded)
    }
}
