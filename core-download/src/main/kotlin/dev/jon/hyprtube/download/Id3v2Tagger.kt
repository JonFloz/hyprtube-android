package dev.jon.hyprtube.download

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin ID3v2.3 tagger writing UTF-16 metadata (TIT2, TPE1, TALB, TYER) + APIC JPEG cover art.
 * Compatible with Samsung Music, Poweramp, VLC, Android MediaStore, Windows, and Linux players.
 */
object Id3v2Tagger {

    fun writeTaggedMp3(
        rawMp3File: File,
        taggedOutputFile: File,
        title: String,
        artist: String,
        album: String,
        year: String,
        coverJpegBytes: ByteArray?,
    ) {
        val header = buildId3v23Header(
            title = title,
            artist = artist,
            album = album,
            year = year,
            coverJpegBytes = coverJpegBytes,
        )
        FileOutputStream(taggedOutputFile).use { out ->
            out.write(header)
            FileInputStream(rawMp3File).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                }
            }
        }
    }

    fun buildId3v23Header(
        title: String,
        artist: String,
        album: String,
        year: String,
        coverJpegBytes: ByteArray?,
    ): ByteArray {
        val frames = ByteArrayOutputStream()
        if (title.isNotBlank()) frames.write(textFrame("TIT2", title))
        if (artist.isNotBlank()) frames.write(textFrame("TPE1", artist))
        if (album.isNotBlank()) frames.write(textFrame("TALB", album))
        if (year.length >= 4 && year.take(4).all(Char::isDigit)) {
            frames.write(textFrame("TYER", year.take(4)))
        }
        if (coverJpegBytes != null && coverJpegBytes.isNotEmpty()) {
            frames.write(apicFrame(coverJpegBytes))
        }

        val frameBytes = frames.toByteArray()
        val tagSize = frameBytes.size
        val result = ByteArrayOutputStream(10 + tagSize)
        // ID3v2.3.0 header
        result.write('I'.code)
        result.write('D'.code)
        result.write('3'.code)
        result.write(3) // major version 3
        result.write(0) // minor version 0
        result.write(0) // flags
        // Syncsafe 28-bit size
        result.write((tagSize ushr 21) and 0x7F)
        result.write((tagSize ushr 14) and 0x7F)
        result.write((tagSize ushr 7) and 0x7F)
        result.write(tagSize and 0x7F)
        result.write(frameBytes)
        return result.toByteArray()
    }

    private fun textFrame(id: String, value: String): ByteArray {
        // Encoding 0x01 = UTF-16 with BOM (universally supported by ID3v2.3 & Samsung Music)
        val utf16 = value.toByteArray(StandardCharsets.UTF_16)
        val payload = ByteArray(1 + utf16.size)
        payload[0] = 0x01
        System.arraycopy(utf16, 0, payload, 1, utf16.size)
        return wrapFrame(id, payload)
    }

    private fun apicFrame(jpegBytes: ByteArray): ByteArray {
        val mime = "image/jpeg".toByteArray(StandardCharsets.ISO_8859_1)
        val out = ByteArrayOutputStream(1 + mime.size + 1 + 1 + 1 + jpegBytes.size)
        out.write(0x00) // ISO-8859-1 encoding for description
        out.write(mime)
        out.write(0x00) // null terminator for MIME
        out.write(0x03) // picture type 3 = Cover (front)
        out.write(0x00) // empty description null terminator
        out.write(jpegBytes)
        return wrapFrame("APIC", out.toByteArray())
    }

    private fun wrapFrame(id: String, payload: ByteArray): ByteArray {
        val size = payload.size
        val out = ByteArray(10 + size)
        for (i in 0..3) out[i] = id[i].code.toByte()
        out[4] = ((size ushr 24) and 0xFF).toByte()
        out[5] = ((size ushr 16) and 0xFF).toByte()
        out[6] = ((size ushr 8) and 0xFF).toByte()
        out[7] = (size and 0xFF).toByte()
        out[8] = 0
        out[9] = 0
        System.arraycopy(payload, 0, out, 10, size)
        return out
    }
}
