package dev.jon.hyprtube.local

import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.LocalSortDirection
import dev.jon.hyprtube.model.LocalSortField
import dev.jon.hyprtube.model.VideoItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class LocalScannerAndArtTest {

    @Test
    fun excludesWhatsAppVoiceNotesAndTonesWhileKeepingMusicFolders() {
        assertTrue(LocalMediaScanner.isVoiceNoteOrSystemFolder("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/202650"))
        assertTrue(LocalMediaScanner.isVoiceNoteOrSystemFolder("WhatsApp/Media/WhatsApp Audio"))
        assertTrue(LocalMediaScanner.isVoiceNoteOrSystemFolder("Ringtones"))
        assertTrue(LocalMediaScanner.isVoiceNoteOrSystemFolder("Alarms"))
        assertTrue(LocalMediaScanner.isVoiceNoteOrSystemFolder("Notifications"))
        assertTrue(LocalMediaScanner.isVoiceNoteOrSystemFolder("Recordings/Call Recordings"))

        assertFalse(LocalMediaScanner.isVoiceNoteOrSystemFolder("Music"))
        assertFalse(LocalMediaScanner.isVoiceNoteOrSystemFolder("Music/HyprTube"))
        assertFalse(LocalMediaScanner.isVoiceNoteOrSystemFolder("Download/Fyzer Music"))
        assertFalse(LocalMediaScanner.isVoiceNoteOrSystemFolder("Music/Telegram"))

        assertTrue(LocalMediaScanner.isVoiceNoteFileName("PTT-20250429-WA0012.opus"))
        assertTrue(LocalMediaScanner.isVoiceNoteFileName("AUD-20250619-WA0051.m4a"))
        assertFalse(LocalMediaScanner.isVoiceNoteFileName("5% TINT - Travis Scott.mp3"))
        assertFalse(LocalMediaScanner.isVoiceNoteFileName("🔥😎NO HAY NINGUN MAÑANA!!!😎🔥 - ᴄʀᴜꜱʜ 我爱你.mp3"))
    }

    @Test
    fun appliesMinDurationAndFolderOverridesCleanly() {
        val raw = listOf(
            RawAudioEntry(
                mediaId = 1L,
                contentUri = "content://media/external/audio/media/1",
                title = "No Idea",
                artist = "Don Toliver",
                album = "Heaven Or Hell",
                albumId = 10L,
                durationMs = 154_000L,
                sizeBytes = 3_700_000L,
                displayName = "Don Toliver - No Idea.mp3",
                folderPath = "Music/HyprTube",
                filePath = "/sdcard/Music/HyprTube/Don Toliver - No Idea.mp3",
                dateAddedSec = 100L,
                isRingtoneOrSystem = false,
            ),
            RawAudioEntry(
                mediaId = 2L,
                contentUri = "content://media/external/audio/media/2",
                title = "Short Clip",
                artist = "Artista desconocido",
                album = "Music",
                albumId = 11L,
                durationMs = 12_000L,
                sizeBytes = 120_000L,
                displayName = "short.mp3",
                folderPath = "Music",
                filePath = "/sdcard/Music/short.mp3",
                dateAddedSec = 99L,
                isRingtoneOrSystem = false,
            ),
            RawAudioEntry(
                mediaId = 3L,
                contentUri = "content://media/external/audio/media/3",
                title = "AUD-20250429-WA0033",
                artist = "Artista desconocido",
                album = "Download",
                albumId = 12L,
                durationMs = 95_000L,
                sizeBytes = 1_200_000L,
                displayName = "AUD-20250429-WA0033.m4a",
                folderPath = "Download",
                filePath = "/sdcard/Download/AUD-20250429-WA0033.m4a",
                dateAddedSec = 98L,
                isRingtoneOrSystem = false,
            ),
            RawAudioEntry(
                mediaId = 4L,
                contentUri = "content://media/external/audio/media/4",
                title = "Nota de voz",
                artist = "Artista desconocido",
                album = "WhatsApp Voice Notes",
                albumId = 13L,
                durationMs = 65_000L,
                sizeBytes = 300_000L,
                displayName = "PTT-20261210-WA0001.opus",
                folderPath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/202650",
                filePath = "",
                dateAddedSec = 97L,
                isRingtoneOrSystem = false,
            ),
        )

        val defaultRes = LocalMediaScanner.applyAudioFilters(
            raw,
            AppSettings(localMinDurationSec = 30, localExcludeVoiceNotes = true),
        )
        assertEquals(listOf("local_audio_1"), defaultRes.tracks.map { it.videoId })
        assertTrue(defaultRes.folders.first { it.path.contains("WhatsApp") }.isAutoExcluded)
        assertFalse(defaultRes.folders.first { it.path.contains("WhatsApp") }.isEnabled)

        // Lowering duration filter to 0s reveals the 12s track while still blocking WhatsApp voice notes
        val allDurRes = LocalMediaScanner.applyAudioFilters(
            raw,
            AppSettings(localMinDurationSec = 0, localExcludeVoiceNotes = true),
        )
        assertEquals(listOf("local_audio_1", "local_audio_2"), allDurRes.tracks.map { it.videoId })

        // Excluding Music/HyprTube hides track 1
        val excludedFolderRes = LocalMediaScanner.applyAudioFilters(
            raw,
            AppSettings(
                localMinDurationSec = 0,
                localExcludeVoiceNotes = true,
                localExcludedFolders = listOf("music/hyprtube"),
            ),
        )
        assertEquals(listOf("local_audio_2"), excludedFolderRes.tracks.map { it.videoId })
    }

    @Test
    fun normalizesDiverseMetadataSafely() {
        assertEquals("Artista desconocido", LocalMediaScanner.normalizeArtist("<unknown>"))
        assertEquals("Artista desconocido", LocalMediaScanner.normalizeArtist("   \u0000 "))
        assertEquals("Canserbero", LocalMediaScanner.normalizeArtist("  Canserbero\uFEFF "))
        assertEquals("0b1e480574b5dc13b89ecb1e4bb0f7f4", LocalMediaScanner.normalizeTitle("", "0b1e480574b5dc13b89ecb1e4bb0f7f4.mp4.mp3"))
        assertEquals("🔥😎NO HAY NINGUN MAÑANA!!!😎🔥", LocalMediaScanner.normalizeTitle("🔥😎NO HAY NINGUN MAÑANA!!!😎🔥", "fallback.mp3"))
    }

    @Test
    fun extractsEmbeddedId3v23ApicJpegArt() {
        // Minimal valid JPEG magic header + payload (16 bytes)
        val fakeJpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 'J'.code.toByte(), 'F'.code.toByte(),
            'I'.code.toByte(), 'F'.code.toByte(), 0x00, 0x01,
            0x01, 0x00, 0xFF.toByte(), 0xD9.toByte(),
        )
        val apicPayload = ByteArrayOutputStream().apply {
            write(0x03) // UTF-8
            write("image/jpeg".toByteArray(Charsets.ISO_8859_1))
            write(0x00) // MIME terminator
            write(0x03) // Picture type: Front Cover
            write("cover".toByteArray(Charsets.UTF_8))
            write(0x00) // Description terminator
            write(fakeJpeg)
        }.toByteArray()

        val frameSize = apicPayload.size
        val tagBody = ByteArrayOutputStream().apply {
            write("APIC".toByteArray(Charsets.ISO_8859_1))
            write((frameSize ushr 24) and 0xFF)
            write((frameSize ushr 16) and 0xFF)
            write((frameSize ushr 8) and 0xFF)
            write(frameSize and 0xFF)
            write(0x00); write(0x00) // flags
            write(apicPayload)
        }.toByteArray()

        val tagSize = tagBody.size
        val id3File = ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.ISO_8859_1))
            write(3); write(0) // v2.3
            write(0) // flags
            // syncsafe tag size
            write((tagSize ushr 21) and 0x7F)
            write((tagSize ushr 14) and 0x7F)
            write((tagSize ushr 7) and 0x7F)
            write(tagSize and 0x7F)
            write(tagBody)
        }.toByteArray()

        val extracted = EmbeddedArtExtractor.extractFromStream(ByteArrayInputStream(id3File))
        assertNotNull(extracted)
        assertArrayEquals(fakeJpeg, extracted)
    }

    @Test
    fun extractsEmbeddedMp4CovrPngArt() {
        val fakePng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )

        fun atom(type: String, payload: ByteArray): ByteArray {
            val size = 8 + payload.size
            return ByteArrayOutputStream().apply {
                write((size ushr 24) and 0xFF)
                write((size ushr 16) and 0xFF)
                write((size ushr 8) and 0xFF)
                write(size and 0xFF)
                write(type.toByteArray(Charsets.ISO_8859_1))
                write(payload)
            }.toByteArray()
        }

        val dataAtomPayload = ByteArray(8) + fakePng
        val dataAtom = atom("data", dataAtomPayload)
        val covrAtom = atom("covr", dataAtom)
        val ilstAtom = atom("ilst", covrAtom)
        val metaAtom = atom("meta", ByteArray(4) + ilstAtom)
        val udtaAtom = atom("udta", metaAtom)
        val moovAtom = atom("moov", udtaAtom)
        val ftypAtom = atom("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1))

        val mp4Bytes = ftypAtom + moovAtom
        val extracted = EmbeddedArtExtractor.extractFromStream(ByteArrayInputStream(mp4Bytes))
        assertNotNull(extracted)
        assertArrayEquals(fakePng, extracted)
    }

    @Test
    fun extractsCanonicalMediaStoreIdAcrossVolumeVariants() {
        val externalId = LocalMediaScanner.extractCanonicalMediaId("content://media/external/video/media/1000799921")
        val primaryId = LocalMediaScanner.extractCanonicalMediaId("content://media/external_primary/video/media/1000799921")
        val audioId = LocalMediaScanner.extractCanonicalMediaId("content://media/external_primary/audio/media/42")

        assertEquals(1000799921L, externalId)
        assertEquals(externalId, primaryId)
        assertEquals(42L, audioId)
        assertNull(LocalMediaScanner.extractCanonicalMediaId("content://dev.jon.hyprtube.fileprovider/external/Movies/foo.mp4"))
        assertNull(LocalMediaScanner.extractCanonicalMediaId(""))
    }

    @Test
    fun sortsLocalTracksByAllFieldsAndDirections() {
        val tracks = listOf(
            VideoItem(
                videoId = "a",
                title = "Árbol",
                channel = "Zeta",
                durationSec = 240,
                dateAddedSec = 100L,
                dateModifiedSec = 500L,
                isLocal = true,
            ),
            VideoItem(
                videoId = "b",
                title = "Beta",
                channel = "Alpha",
                durationSec = 120,
                dateAddedSec = 300L,
                dateModifiedSec = 200L,
                isLocal = true,
            ),
            VideoItem(
                videoId = "c",
                title = "Cielo",
                channel = "Medio",
                durationSec = 360,
                dateAddedSec = 200L,
                dateModifiedSec = 350L,
                isLocal = true,
            ),
        )

        // Title A-Z / Z-A (accent-aware: Árbol < Beta < Cielo)
        assertEquals(
            listOf("a", "b", "c"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.TITLE, LocalSortDirection.ASC).map { it.videoId },
        )
        assertEquals(
            listOf("c", "b", "a"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.TITLE, LocalSortDirection.DESC).map { it.videoId },
        )

        // Date Modified DESC / ASC
        assertEquals(
            listOf("a", "c", "b"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.DATE_MODIFIED, LocalSortDirection.DESC).map { it.videoId },
        )
        assertEquals(
            listOf("b", "c", "a"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.DATE_MODIFIED, LocalSortDirection.ASC).map { it.videoId },
        )

        // Date Added (Creation) DESC / ASC
        assertEquals(
            listOf("b", "c", "a"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.DATE_ADDED, LocalSortDirection.DESC).map { it.videoId },
        )
        assertEquals(
            listOf("a", "c", "b"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.DATE_ADDED, LocalSortDirection.ASC).map { it.videoId },
        )

        // Artist A-Z
        assertEquals(
            listOf("b", "c", "a"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.ARTIST, LocalSortDirection.ASC).map { it.videoId },
        )

        // Duration DESC / ASC
        assertEquals(
            listOf("c", "a", "b"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.DURATION, LocalSortDirection.DESC).map { it.videoId },
        )
        assertEquals(
            listOf("b", "a", "c"),
            LocalMediaScanner.sortLocalItems(tracks, LocalSortField.DURATION, LocalSortDirection.ASC).map { it.videoId },
        )
    }

    @Test
    fun normalizesUltrawideAndVerticalVideoQualitiesToStandardTiers() {
        // Ultrawide 2.40:1 cinema video (e.g. El Alfa - 4K: 3840x1600, 2560x1066, 1920x800, 1280x534)
        assertEquals(2160, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(3840, 1600, "2160p"))
        assertEquals(2160, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(3840, 1600, null))
        assertEquals(1440, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(2560, 1066, null))
        assertEquals(1080, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(1920, 800, null))
        assertEquals(720, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(1280, 534, null))
        assertEquals(480, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(854, 356, null))
        assertEquals(360, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(640, 266, null))

        // Vertical Shorts (1080x1920 -> 1080p, 720x1280 -> 720p)
        assertEquals(1080, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(1080, 1920, null))
        assertEquals(720, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(720, 1280, null))

        // Standard 16:9
        assertEquals(2160, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(3840, 2160, "2160p60"))
        assertEquals(1080, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(1920, 1080, "1080p60"))
        assertEquals(720, dev.jon.hyprtube.model.StreamBundle.normalizeStandardHeight(1280, 720, "720p"))
    }
}
