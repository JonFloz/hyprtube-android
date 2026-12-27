package dev.jon.hyprtube.download

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteOrder

/**
 * Low-RAM streaming hardware MediaCodec audio decoder -> JNI libmp3lame MP3 encoder.
 * Peak heap footprint < 10 MB regardless of track length.
 *
 * Features:
 * - Supports V0/VBR (with finalized Xing/LAME header patched at offset 0 for exact duration & seek)
 *   as well as 320/192/128k CBR.
 * - Handles multichannel (>2ch) YouTube audio by downmixing cleanly to stereo.
 * - Handles both 16-bit PCM and 32-bit PCM_FLOAT decoder outputs.
 * - Handles mid-stream output format changes (HE-AAC SBR) without losing already-encoded audio.
 */
object AudioToMp3Transcoder {

    suspend fun transcodeToMp3(
        inputAudioFile: File,
        rawMp3OutputFile: File,
        quality: String,
        onProgress: suspend (Float) -> Unit = {},
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var encoder: LameEncoder? = null

        try {
            extractor.setDataSource(inputAudioFile.absolutePath)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                throw IOException("No se encontró pista de audio decodificable.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val totalDurationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                1L
            }

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
            } else {
                44100
            }
            var decodedChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                2
            }
            var pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
            ) {
                inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            val (bitrateKbps, vbrQuality) = LameEncoder.parseQuality(quality)
            val isVbr = LameEncoder.needsVbrTagPatch(vbrQuality)

            codec = createAudioDecoderSafely(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var lastEmitMs = 0L
            var hasEncodedAudio = false
            var totalBytesWritten = 0L
            var lameTagFrame = ByteArray(0)

            FileOutputStream(rawMp3OutputFile).use { mp3Out ->
                var rawShortBuf = ShortArray(16384)
                var stereoShortBuf = ShortArray(16384)
                var floatBuf = FloatArray(8192)
                var mp3Buf = ByteArray(65536)

                while (!sawOutputEos) {
                    currentCoroutineContext().ensureActive()

                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                decodedChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            ) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                            // Only recreate encoder if no audio frames have been encoded yet (normal HE-AAC SBR init)
                            if (!hasEncodedAudio) {
                                encoder?.close()
                                val encChannels = if (decodedChannels == 1) 1 else 2
                                encoder = LameEncoder(sampleRate, encChannels, bitrateKbps, vbrQuality)
                            }
                        }
                        outIdx >= 0 -> {
                            val encChannels = if (decodedChannels == 1) 1 else 2
                            if (encoder == null) {
                                encoder = LameEncoder(sampleRate, encChannels, bitrateKbps, vbrQuality)
                            }
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)

                                val pcmOut: ShortArray
                                val samplesPerChannel: Int

                                if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                    val floatCount = bufferInfo.size / 4
                                    if (floatCount > 0) {
                                        if (floatBuf.size < floatCount) floatBuf = FloatArray(floatCount)
                                        outBuf.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floatBuf, 0, floatCount)
                                        samplesPerChannel = floatCount / decodedChannels
                                        val neededShorts = samplesPerChannel * encChannels
                                        if (stereoShortBuf.size < neededShorts) stereoShortBuf = ShortArray(neededShorts)
                                        if (decodedChannels <= 2) {
                                            for (i in 0 until neededShorts) {
                                                val s = (floatBuf[i].coerceIn(-1f, 1f) * 32767f).toInt()
                                                stereoShortBuf[i] = s.coerceIn(-32768, 32767).toShort()
                                            }
                                        } else {
                                            // Downmix multichannel (>2ch) to stereo using L/R + center
                                            for (f in 0 until samplesPerChannel) {
                                                val base = f * decodedChannels
                                                val center = if (decodedChannels >= 3) floatBuf[base + 2] * 0.707f else 0f
                                                val l = ((floatBuf[base] + center).coerceIn(-1f, 1f) * 32767f).toInt()
                                                val r = ((floatBuf[base + 1] + center).coerceIn(-1f, 1f) * 32767f).toInt()
                                                stereoShortBuf[f * 2] = l.coerceIn(-32768, 32767).toShort()
                                                stereoShortBuf[f * 2 + 1] = r.coerceIn(-32768, 32767).toShort()
                                            }
                                        }
                                        pcmOut = stereoShortBuf
                                    } else {
                                        pcmOut = stereoShortBuf
                                        samplesPerChannel = 0
                                    }
                                } else {
                                    val shortCount = bufferInfo.size / 2
                                    if (shortCount > 0) {
                                        if (rawShortBuf.size < shortCount) rawShortBuf = ShortArray(shortCount)
                                        outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rawShortBuf, 0, shortCount)
                                        samplesPerChannel = shortCount / decodedChannels
                                        if (decodedChannels <= 2) {
                                            pcmOut = rawShortBuf
                                        } else {
                                            val neededShorts = samplesPerChannel * 2
                                            if (stereoShortBuf.size < neededShorts) stereoShortBuf = ShortArray(neededShorts)
                                            for (f in 0 until samplesPerChannel) {
                                                val base = f * decodedChannels
                                                val center = if (decodedChannels >= 3) (rawShortBuf[base + 2] * 0.707f).toInt() else 0
                                                val l = (rawShortBuf[base].toInt() + center).coerceIn(-32768, 32767)
                                                val r = (rawShortBuf[base + 1].toInt() + center).coerceIn(-32768, 32767)
                                                stereoShortBuf[f * 2] = l.toShort()
                                                stereoShortBuf[f * 2 + 1] = r.toShort()
                                            }
                                            pcmOut = stereoShortBuf
                                        }
                                    } else {
                                        pcmOut = rawShortBuf
                                        samplesPerChannel = 0
                                    }
                                }

                                if (samplesPerChannel > 0) {
                                    val requiredMp3Size = (1.25 * samplesPerChannel + 16384).toInt().coerceAtLeast(32768)
                                    if (mp3Buf.size < requiredMp3Size) mp3Buf = ByteArray(requiredMp3Size)
                                    val written = encoder!!.encodeInterleaved(pcmOut, samplesPerChannel, mp3Buf)
                                    if (written < 0) {
                                        throw IOException("Error en codificador MP3 LAME (código $written).")
                                    }
                                    if (written > 0) {
                                        mp3Out.write(mp3Buf, 0, written)
                                        totalBytesWritten += written
                                        hasEncodedAudio = true
                                    }
                                }
                            }

                            val pts = bufferInfo.presentationTimeUs
                            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            codec.releaseOutputBuffer(outIdx, false)

                            if (isEos) {
                                sawOutputEos = true
                            } else if (totalDurationUs > 1L) {
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 300L) {
                                    lastEmitMs = now
                                    onProgress((pts.toFloat() / totalDurationUs.toFloat()).coerceIn(0f, 0.99f))
                                }
                            }
                        }
                    }
                }

                // Flush remaining MP3 frames from LAME and capture finalized Xing/LAME VBR tag frame
                encoder?.let { enc ->
                    if (mp3Buf.size < 32768) mp3Buf = ByteArray(32768)
                    val flushed = enc.flush(mp3Buf)
                    if (flushed < 0) {
                        throw IOException("Error al finalizar MP3 LAME (código $flushed).")
                    }
                    if (flushed > 0) {
                        mp3Out.write(mp3Buf, 0, flushed)
                        totalBytesWritten += flushed
                    }
                    if (isVbr) {
                        lameTagFrame = enc.getLameTagFrame()
                    }
                }
                mp3Out.flush()
            }

            if (totalBytesWritten < 1024L) {
                throw IOException("La pista MP3 resultante quedó vacía o incompleta.")
            }

            // Patch the Xing/LAME VBR header frame at byte 0 so duration, bitrate, and seeking are exact
            if (isVbr && lameTagFrame.isNotEmpty() && rawMp3OutputFile.length() >= lameTagFrame.size) {
                runCatching {
                    RandomAccessFile(rawMp3OutputFile, "rw").use { raf ->
                        raf.seek(0L)
                        raf.write(lameTagFrame)
                    }
                }
            }

            onProgress(1f)
        } finally {
            runCatching { encoder?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Prefers software audio decoders (`c2.android.*` / `OMX.google.*`) for offline MP3 transcoding
     * so background transcoding NEVER contends with ExoPlayer's hardware MediaCodec audio/video pipeline
     * on Unisoc / MediaTek / Exynos devices.
     */
    private fun createAudioDecoderSafely(mime: String): MediaCodec {
        val swName = runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos
                .asSequence()
                .filter { !it.isEncoder }
                .filter { info -> info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
                .firstOrNull { info ->
                    val name = info.name.lowercase()
                    val isSw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        info.isSoftwareOnly
                    } else {
                        name.startsWith("omx.google.") || name.startsWith("c2.android.")
                    }
                    isSw
                }
                ?.name
        }.getOrNull()

        if (!swName.isNullOrBlank()) {
            val created = runCatching { MediaCodec.createByCodecName(swName) }.getOrNull()
            if (created != null) return created
        }
        return MediaCodec.createDecoderByType(mime)
    }
}
