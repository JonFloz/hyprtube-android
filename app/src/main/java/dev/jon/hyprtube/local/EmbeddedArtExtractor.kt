package dev.jon.hyprtube.local

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Pure-Kotlin binary embedded artwork extractor used as a resilient fallback when Android's
 * MediaMetadataRetriever fails on quirky ID3v2.2/2.3/2.4 tags, unsynchronized frames,
 * MP4/M4A covr atoms, FLAC PICTURE blocks, or OGG Vorbis/Opus METADATA_BLOCK_PICTURE comments.
 */
object EmbeddedArtExtractor {

    private const val MAX_HEADER_BYTES = 6 * 1024 * 1024 // 6 MB cap to protect low-RAM devices
    private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024

    fun extractFromStream(stream: InputStream): ByteArray? {
        val buffered = stream.buffered(64 * 1024)
        buffered.mark(16)
        val probe = ByteArray(12)
        val n = readFullyUpTo(buffered, probe, 0, probe.size)
        if (n < 4) return null
        buffered.reset()

        return when {
            probe[0] == 'I'.code.toByte() && probe[1] == 'D'.code.toByte() && probe[2] == '3'.code.toByte() ->
                extractId3v2Picture(buffered)
            probe[0] == 'f'.code.toByte() && probe[1] == 'L'.code.toByte() &&
                probe[2] == 'a'.code.toByte() && probe[3] == 'C'.code.toByte() ->
                extractFlacPicture(buffered)
            probe[0] == 'O'.code.toByte() && probe[1] == 'g'.code.toByte() &&
                probe[2] == 'g'.code.toByte() && probe[3] == 'S'.code.toByte() ->
                extractOggPicture(buffered)
            n >= 8 && probe[4] == 'f'.code.toByte() && probe[5] == 't'.code.toByte() &&
                probe[6] == 'y'.code.toByte() && probe[7] == 'p'.code.toByte() ->
                extractMp4Covr(buffered)
            else -> null
        }
    }

    internal fun extractId3v2Picture(input: InputStream): ByteArray? {
        val header = ByteArray(10)
        if (readFullyUpTo(input, header, 0, 10) < 10) return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return null
        }
        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagUnsync = (flags and 0x80) != 0
        val hasExtendedHeader = (flags and 0x40) != 0
        val tagSize = readSyncSafeInt(header, 6)
        if (tagSize <= 0 || tagSize > MAX_HEADER_BYTES) return null

        val rawTag = ByteArray(tagSize)
        val read = readFullyUpTo(input, rawTag, 0, tagSize)
        if (read < 10) return null

        val tagData = if (tagUnsync && majorVersion < 4) removeUnsync(rawTag, read) else rawTag.copyOf(read)
        var pos = 0

        if (hasExtendedHeader && majorVersion >= 3 && pos + 4 <= tagData.size) {
            val extSize = if (majorVersion == 4) readSyncSafeInt(tagData, pos) else readBigEndianInt(tagData, pos)
            pos += if (majorVersion == 4) extSize.coerceAtLeast(6) else (4 + extSize).coerceAtLeast(4)
        }

        var fallbackImage: ByteArray? = null

        if (majorVersion == 2) {
            while (pos + 6 <= tagData.size) {
                if (tagData[pos] == 0.toByte()) break
                val frameId = String(tagData, pos, 3, Charsets.ISO_8859_1)
                val frameSize = ((tagData[pos + 3].toInt() and 0xFF) shl 16) or
                    ((tagData[pos + 4].toInt() and 0xFF) shl 8) or
                    (tagData[pos + 5].toInt() and 0xFF)
                pos += 6
                if (frameSize <= 0 || pos + frameSize > tagData.size) break
                if (frameId == "PIC") {
                    val pic = parseId3v22PicFrame(tagData, pos, frameSize)
                    if (pic != null) return pic
                }
                pos += frameSize
            }
        } else {
            while (pos + 10 <= tagData.size) {
                if (tagData[pos] == 0.toByte()) break
                val frameId = String(tagData, pos, 4, Charsets.ISO_8859_1)
                val rawFrameSize = if (majorVersion == 4) {
                    val ss = readSyncSafeInt(tagData, pos + 4)
                    val be = readBigEndianInt(tagData, pos + 4)
                    // Some faulty taggers write non-syncsafe sizes in ID3v2.4
                    if (ss > 0 && pos + 10 + ss <= tagData.size) ss else be
                } else {
                    readBigEndianInt(tagData, pos + 4)
                }
                val frameFlags2 = tagData[pos + 9].toInt() and 0xFF
                val frameUnsync = majorVersion == 4 && ((frameFlags2 and 0x02) != 0 || tagUnsync)
                val hasDataLengthIndicator = majorVersion == 4 && (frameFlags2 and 0x01) != 0
                pos += 10
                if (rawFrameSize <= 0 || pos + rawFrameSize > tagData.size) break

                if (frameId == "APIC") {
                    var start = pos
                    var len = rawFrameSize
                    if (hasDataLengthIndicator && len > 4) {
                        start += 4
                        len -= 4
                    }
                    val frameBytes = if (frameUnsync) {
                        removeUnsync(tagData.copyOfRange(start, start + len), len)
                    } else {
                        tagData.copyOfRange(start, start + len)
                    }
                    val (picType, img) = parseId3ApicFrame(frameBytes)
                    if (img != null) {
                        if (picType == 3) return img // Front Cover preferred
                        if (fallbackImage == null) fallbackImage = img
                    }
                }
                pos += rawFrameSize
            }
        }
        return fallbackImage
    }

    private fun parseId3v22PicFrame(data: ByteArray, offset: Int, length: Int): ByteArray? {
        if (length < 6) return null
        val encoding = data[offset].toInt() and 0xFF
        // offset+1..offset+3 = image format (JPG/PNG), offset+4 = picture type, offset+5 = description
        val descStart = offset + 5
        val end = offset + length
        val imgStart = skipEncodedString(data, descStart, end, encoding)
        if (imgStart >= end) return null
        val slice = data.copyOfRange(imgStart, end)
        return slice.takeIf { looksLikeImage(it) }
    }

    private fun parseId3ApicFrame(frame: ByteArray): Pair<Int, ByteArray?> {
        if (frame.size < 6) return -1 to null
        val encoding = frame[0].toInt() and 0xFF
        var p = 1
        while (p < frame.size && frame[p] != 0.toByte()) p++
        p++ // skip null terminator of MIME type
        if (p >= frame.size) return -1 to null
        val picType = frame[p].toInt() and 0xFF
        p++ // skip picture type byte
        val imgStart = skipEncodedString(frame, p, frame.size, encoding)
        if (imgStart >= frame.size) return picType to null
        val raw = frame.copyOfRange(imgStart, frame.size)
        if (looksLikeImage(raw)) return picType to raw
        // Sometimes description termination is malformed; scan forward for JPEG/PNG/WebP magic bytes
        val magicOffset = findImageMagicOffset(frame, p)
        if (magicOffset >= 0 && magicOffset < frame.size) {
            return picType to frame.copyOfRange(magicOffset, frame.size)
        }
        return picType to null
    }

    private fun skipEncodedString(data: ByteArray, start: Int, end: Int, encoding: Int): Int {
        var p = start
        val isUtf16 = encoding == 1 || encoding == 2
        if (isUtf16) {
            while (p + 1 < end) {
                if (data[p] == 0.toByte() && data[p + 1] == 0.toByte()) {
                    return p + 2
                }
                p += 2
            }
            return end
        } else {
            while (p < end && data[p] != 0.toByte()) p++
            return (p + 1).coerceAtMost(end)
        }
    }

    internal fun extractMp4Covr(input: InputStream): ByteArray? {
        // Read top-level atoms sequentially until moov is found (can be before or after mdat).
        // Limit total scanned metadata to protect low-RAM devices.
        val header = ByteArray(8)
        var scanned = 0L
        val maxSkipBytes = 128L * 1024L * 1024L
        while (scanned < maxSkipBytes) {
            val n = readFullyUpTo(input, header, 0, 8)
            if (n < 8) return null
            var atomSize = readUnsignedInt(header, 0)
            val atomType = String(header, 4, 4, Charsets.ISO_8859_1)
            var headerSize = 8L
            if (atomSize == 1L) {
                val ext = ByteArray(8)
                if (readFullyUpTo(input, ext, 0, 8) < 8) return null
                atomSize = readBigEndianLong(ext, 0)
                headerSize = 16L
            } else if (atomSize == 0L) {
                break
            }
            if (atomSize < headerSize) return null
            val payloadSize = atomSize - headerSize
            if (atomType == "moov") {
                if (payloadSize > MAX_HEADER_BYTES) return null
                val moov = ByteArray(payloadSize.toInt())
                val read = readFullyUpTo(input, moov, 0, moov.size)
                return findCovrInAtomBuffer(moov, 0, read)
            } else {
                if (!skipExact(input, payloadSize)) return null
            }
            scanned += atomSize
        }
        return null
    }

    private fun findCovrInAtomBuffer(buf: ByteArray, start: Int, end: Int): ByteArray? {
        var pos = start
        while (pos + 8 <= end) {
            val size = readUnsignedInt(buf, pos).toInt()
            val type = String(buf, pos + 4, 4, Charsets.ISO_8859_1)
            if (size < 8 || pos + size > end) break
            val childEnd = pos + size
            when (type) {
                "udta", "ilst" -> {
                    val found = findCovrInAtomBuffer(buf, pos + 8, childEnd)
                    if (found != null) return found
                }
                "meta" -> {
                    // FullBox has 4 bytes version/flags after 8-byte header
                    val metaChildStart = if (pos + 12 <= childEnd && isLikelyContainerAtom(buf, pos + 12, childEnd)) {
                        pos + 12
                    } else {
                        pos + 8
                    }
                    val found = findCovrInAtomBuffer(buf, metaChildStart, childEnd)
                    if (found != null) return found
                }
                "covr" -> {
                    var dp = pos + 8
                    while (dp + 16 <= childEnd) {
                        val dSize = readUnsignedInt(buf, dp).toInt()
                        val dType = String(buf, dp + 4, 4, Charsets.ISO_8859_1)
                        if (dSize < 16 || dp + dSize > childEnd) break
                        if (dType == "data") {
                            val img = buf.copyOfRange(dp + 16, dp + dSize)
                            if (looksLikeImage(img)) return img
                        }
                        dp += dSize
                    }
                }
            }
            pos = childEnd
        }
        return null
    }

    private fun isLikelyContainerAtom(buf: ByteArray, pos: Int, end: Int): Boolean {
        if (pos + 8 > end) return false
        val sz = readUnsignedInt(buf, pos).toInt()
        return sz in 8..(end - pos)
    }

    internal fun extractFlacPicture(input: InputStream): ByteArray? {
        val magic = ByteArray(4)
        if (readFullyUpTo(input, magic, 0, 4) < 4) return null
        var isLast = false
        while (!isLast) {
            val blkHeader = ByteArray(4)
            if (readFullyUpTo(input, blkHeader, 0, 4) < 4) return null
            val b0 = blkHeader[0].toInt() and 0xFF
            isLast = (b0 and 0x80) != 0
            val blockType = b0 and 0x7F
            val length = ((blkHeader[1].toInt() and 0xFF) shl 16) or
                ((blkHeader[2].toInt() and 0xFF) shl 8) or
                (blkHeader[3].toInt() and 0xFF)
            if (length < 0 || length > MAX_IMAGE_BYTES) return null
            if (blockType == 6) { // METADATA_BLOCK_PICTURE
                val data = ByteArray(length)
                if (readFullyUpTo(input, data, 0, length) < length) return null
                return parseFlacPictureBlock(data)
            } else {
                if (!skipExact(input, length.toLong())) return null
            }
        }
        return null
    }

    internal fun extractOggPicture(input: InputStream): ByteArray? {
        // Read first ~256 KB of Ogg stream where Vorbis/Opus comment headers live
        val cap = 512 * 1024
        val buf = ByteArray(cap)
        val n = readFullyUpTo(input, buf, 0, cap)
        if (n <= 32) return null
        val marker = "METADATA_BLOCK_PICTURE=".toByteArray(Charsets.US_ASCII)
        val idx = indexOfBytes(buf, n, marker)
        if (idx < 4) return null
        // Vorbis comment length (4-byte little-endian) sits immediately before marker
        val commentLen = (buf[idx - 4].toInt() and 0xFF) or
            ((buf[idx - 3].toInt() and 0xFF) shl 8) or
            ((buf[idx - 2].toInt() and 0xFF) shl 16) or
            ((buf[idx - 1].toInt() and 0xFF) shl 24)
        val b64Start = idx + marker.size
        val b64Len = (commentLen - marker.size).coerceAtMost(n - b64Start)
        if (b64Len <= 32) return null
        val b64Str = String(buf, b64Start, b64Len, Charsets.US_ASCII)
            .filter { !it.isWhitespace() }
        val decoded = runCatching { Base64.decode(b64Str, Base64.DEFAULT) }.getOrNull() ?: return null
        return parseFlacPictureBlock(decoded)
    }

    internal fun parseFlacPictureBlock(data: ByteArray): ByteArray? {
        if (data.size < 32) return null
        var p = 4 // skip picture type
        val mimeLen = readBigEndianInt(data, p)
        p += 4 + mimeLen
        if (p + 4 > data.size || mimeLen < 0) return null
        val descLen = readBigEndianInt(data, p)
        p += 4 + descLen + 16 // width, height, depth, colors
        if (p + 4 > data.size || descLen < 0) return null
        val imgLen = readBigEndianInt(data, p)
        p += 4
        if (imgLen <= 0 || p + imgLen > data.size) return null
        val img = data.copyOfRange(p, p + imgLen)
        return img.takeIf { looksLikeImage(it) }
    }

    internal fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // JPEG
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true
        // PNG
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true
        // WebP (RIFF....WEBP)
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return true
        // GIF
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) return true
        // BMP
        if (b0 == 0x42 && b1 == 0x4D) return true
        return false
    }

    private fun findImageMagicOffset(data: ByteArray, start: Int): Int {
        val limit = (data.size - 12).coerceAtMost(start + 512)
        for (i in start..limit) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = data[i + 1].toInt() and 0xFF
            val b2 = data[i + 2].toInt() and 0xFF
            val b3 = data[i + 3].toInt() and 0xFF
            if ((b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) ||
                (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47)
            ) {
                return i
            }
        }
        return -1
    }

    private fun removeUnsync(src: ByteArray, len: Int): ByteArray {
        val out = ByteArrayOutputStream(len)
        var i = 0
        while (i < len) {
            val b = src[i]
            out.write(b.toInt() and 0xFF)
            if ((b.toInt() and 0xFF) == 0xFF && i + 1 < len && src[i + 1] == 0.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.toByteArray()
    }

    private fun readSyncSafeInt(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0x7F) shl 21) or
            ((buf[off + 1].toInt() and 0x7F) shl 14) or
            ((buf[off + 2].toInt() and 0x7F) shl 7) or
            (buf[off + 3].toInt() and 0x7F)

    private fun readBigEndianInt(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 24) or
            ((buf[off + 1].toInt() and 0xFF) shl 16) or
            ((buf[off + 2].toInt() and 0xFF) shl 8) or
            (buf[off + 3].toInt() and 0xFF)

    private fun readUnsignedInt(buf: ByteArray, off: Int): Long =
        readBigEndianInt(buf, off).toLong() and 0xFFFFFFFFL

    private fun readBigEndianLong(buf: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 0 until 8) {
            v = (v shl 8) or (buf[off + i].toLong() and 0xFFL)
        }
        return v
    }

    private fun readFullyUpTo(input: InputStream, dest: ByteArray, offset: Int, length: Int): Int {
        var total = 0
        while (total < length) {
            val r = input.read(dest, offset + total, length - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private fun skipExact(input: InputStream, bytes: Long): Boolean {
        var remaining = bytes
        val scratch = ByteArray(8192)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val r = input.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
                if (r <= 0) return false
                remaining -= r
            }
        }
        return true
    }

    private fun indexOfBytes(haystack: ByteArray, haystackLen: Int, needle: ByteArray): Int {
        if (needle.isEmpty() || haystackLen < needle.size) return -1
        outer@ for (i in 0..(haystackLen - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
