package dev.jon.hyprtube.download

import java.io.Closeable

/**
 * Lightweight JNI wrapper over libmp3lame (~220 KB .so, arm64-v8a & armeabi-v7a).
 * Encodes streaming PCM directly to MP3 (V0 VBR or 320/192/128k CBR) with < 10 MB RAM.
 */
class LameEncoder(
    sampleRate: Int,
    private val channels: Int,
    bitrateKbps: Int = 192,
    vbrQuality: Int = -1,
) : Closeable {

    private var handle: Long

    init {
        ensureNativeLoaded()
        handle = nativeInit(sampleRate, channels.coerceIn(1, 2), bitrateKbps, vbrQuality)
        if (handle == 0L) {
            throw IllegalStateException("No se pudo inicializar el codificador libmp3lame.")
        }
    }

    fun encodeInterleaved(pcm: ShortArray, samplesPerChannel: Int, outBuf: ByteArray): Int {
        check(handle != 0L) { "LameEncoder cerrado" }
        return nativeEncodeInterleaved(handle, pcm, samplesPerChannel, channels.coerceIn(1, 2), outBuf)
    }

    fun flush(outBuf: ByteArray): Int {
        check(handle != 0L) { "LameEncoder cerrado" }
        return nativeFlush(handle, outBuf)
    }

    /**
     * Retrieves the finalized Xing/LAME VBR header frame to patch at byte 0 of the raw MP3 file.
     * Must be called AFTER flush() and BEFORE close().
     */
    fun getLameTagFrame(): ByteArray {
        check(handle != 0L) { "LameEncoder cerrado" }
        val buf = ByteArray(2880)
        val size = nativeGetLameTagFrame(handle, buf)
        return if (size > 0 && size <= buf.size) buf.copyOf(size) else ByteArray(0)
    }

    override fun close() {
        val h = handle
        if (h != 0L) {
            handle = 0L
            nativeClose(h)
        }
    }

    private external fun nativeInit(sampleRate: Int, channels: Int, bitrateKbps: Int, vbrQuality: Int): Long
    private external fun nativeEncodeInterleaved(
        handle: Long,
        pcm: ShortArray,
        numSamplesPerChannel: Int,
        channels: Int,
        outMp3: ByteArray,
    ): Int
    private external fun nativeFlush(handle: Long, outMp3: ByteArray): Int
    private external fun nativeGetLameTagFrame(handle: Long, outBuf: ByteArray): Int
    private external fun nativeClose(handle: Long)

    companion object {
        @Volatile
        private var nativeLoaded = false

        private fun ensureNativeLoaded() {
            if (!nativeLoaded) {
                synchronized(this) {
                    if (!nativeLoaded) {
                        System.loadLibrary("hyprtube_lame")
                        nativeLoaded = true
                    }
                }
            }
        }

        private val STANDARD_CBR_BITRATES = setOf(64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        const val MODE_CBR = -1
        const val MODE_ABR = -2

        fun needsVbrTagPatch(vbrQuality: Int): Boolean =
            vbrQuality in 0..9 || vbrQuality == MODE_ABR

        fun parseQuality(quality: String): Pair<Int, Int> {
            val q = quality.trim().uppercase()
            return when {
                q == "0" || q == "V0" -> 0 to 0 // LAME V0 VBR (~245 kbps average)
                q.startsWith("V") && q.drop(1).toIntOrNull() in 0..9 -> 0 to q.drop(1).toInt()
                else -> {
                    val kbps = q.filter(Char::isDigit).toIntOrNull()?.coerceIn(64, 320) ?: 192
                    // Use LAME ABR (MODE_ABR = -2) for non-standard MPEG-1 bitrates like 240k
                    val mode = if (kbps in STANDARD_CBR_BITRATES) MODE_CBR else MODE_ABR
                    kbps to mode
                }
            }
        }
    }
}
