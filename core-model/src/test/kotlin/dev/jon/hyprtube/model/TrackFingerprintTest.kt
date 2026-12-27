package dev.jon.hyprtube.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackFingerprintTest {

    @Test
    fun normalizesAccentsAndCosmeticNoise() {
        val a = TrackFingerprint.build("Caramelos De Cianuro", "El Instante Pasó")
        val b = TrackFingerprint.build("Caramelos de Cianuro - Topic", "El Instante Paso (Official Video) [HD]")
        assertEquals(a.fingerprint, b.fingerprint)
        assertEquals("caramelos de cianuro|el instante paso|", a.fingerprint)
    }

    @Test
    fun extractsPrimaryArtistFromCollaborationsAndNbsp() {
        val a = TrackFingerprint.build("Greeicy,\u00A0Cultura Profética", "Mantis")
        val b = TrackFingerprint.build("Greeicy", "Mantis (feat. Cultura Profética) [Official Audio]")
        assertEquals(a.fingerprint, b.fingerprint)
    }

    @Test
    fun preservesEditionQualifiersToPreventFalsePositives() {
        val original = TrackFingerprint.build("Daft Punk", "Get Lucky")
        val remix = TrackFingerprint.build("Daft Punk", "Get Lucky (Remix)")
        val live = TrackFingerprint.build("Daft Punk", "Get Lucky (Live)")
        val acoustic = TrackFingerprint.build("Daft Punk", "Get Lucky (Acoustic)")
        val slowed = TrackFingerprint.build("Daft Punk", "Get Lucky (Slowed + Reverb)")
        val pt2 = TrackFingerprint.build("Daft Punk", "Get Lucky Pt. 2")

        val all = setOf(
            original.fingerprint,
            remix.fingerprint,
            live.fingerprint,
            acoustic.fingerprint,
            slowed.fingerprint,
            pt2.fingerprint,
        )
        assertEquals(6, all.size)
        assertEquals("reverb+slowed", slowed.editionKey)
        assertEquals("pt2", pt2.editionKey)
    }

    @Test
    fun radioEditAndRemasteredMatchStudioMaster() {
        val studio = TrackFingerprint.build("Capital Cities", "Safe and Sound")
        val remastered = TrackFingerprint.build("Capital Cities", "Safe and Sound (2023 Remastered) [Radio Edit]")
        assertEquals(studio.fingerprint, remastered.fingerprint)
    }

    @Test
    fun splitsArtistFromTitleWhenMediaStoreArtistIsUnknown() {
        val fromSpotify = TrackFingerprint.build("American Authors", "Best Day Of My Life")
        val fromMediaStore = TrackFingerprint.build("Artista desconocido", "American Authors - Best Day Of My Life (Lyrics)")
        assertEquals(fromSpotify.fingerprint, fromMediaStore.fingerprint)
    }

    @Test
    fun durationCompatibilityTolerance() {
        assertTrue(TrackFingerprint.isDurationCompatible(200, 208))
        assertFalse(TrackFingerprint.isDurationCompatible(200, 215))
        assertTrue(TrackFingerprint.isDurationCompatible(0, 240))
    }
}
