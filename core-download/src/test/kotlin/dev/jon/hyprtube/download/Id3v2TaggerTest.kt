package dev.jon.hyprtube.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Id3v2TaggerTest {

    @Test
    fun buildsValidId3v23HeaderWithMetadataAndApicCover() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
        val header = Id3v2Tagger.buildId3v23Header(
            title = "Canción de Prueba",
            artist = "Artista Ñandú",
            album = "HyprTube",
            year = "2026",
            coverJpegBytes = fakeJpeg,
        )
        assertEquals('I'.code.toByte(), header[0])
        assertEquals('D'.code.toByte(), header[1])
        assertEquals('3'.code.toByte(), header[2])
        assertEquals(3.toByte(), header[3])
        val asAscii = String(header, Charsets.ISO_8859_1)
        assertTrue(asAscii.contains("TIT2"))
        assertTrue(asAscii.contains("TPE1"))
        assertTrue(asAscii.contains("TALB"))
        assertTrue(asAscii.contains("TYER"))
        assertTrue(asAscii.contains("APIC"))
        assertTrue(asAscii.contains("image/jpeg"))
    }
}
