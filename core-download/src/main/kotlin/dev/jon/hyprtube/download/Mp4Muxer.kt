package dev.jon.hyprtube.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Native Android MediaMuxer zero-reencode muxer for dual-stream DASH (video + audio).
 * - Automatically chooses MP4 (H.264/HEVC/AV1 + AAC) or WebM (VP9 + Opus) so muxing never fails on 1440p/4K.
 * - Preserves exact out-of-order B-frame presentation timestamps (PTS) on MP4 so MPEG4Writer emits valid
 *   ctts/stts tables and playback stays at full native 24/30/60fps smoothness.
 * - Interleaves video and audio chronologically by sample timestamp for instant startup & clean seeking.
 */
object Mp4Muxer {

    data class MuxResult(
        val file: File,
        val extension: String,
        val mimeType: String,
    )

    suspend fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File?,
        outputBaseFileNoExt: File,
        onProgress: suspend (Float) -> Unit = {},
    ): MuxResult {
        if (audioFile == null) {
            val out = File("${outputBaseFileNoExt.absolutePath}.mp4")
            videoFile.copyTo(out, overwrite = true)
            onProgress(1f)
            return MuxResult(out, "mp4", "video/mp4")
        }

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val (vTrackIdx, vFormat) = findTrack(videoExtractor, "video/")
                ?: throw IOException("No se encontró pista de video para muxing.")
            val (aTrackIdx, aFormat) = findTrack(audioExtractor, "audio/")
                ?: throw IOException("No se encontró pista de audio para muxing.")

            val vMime = vFormat.getString(MediaFormat.KEY_MIME).orEmpty().lowercase()
            val aMime = aFormat.getString(MediaFormat.KEY_MIME).orEmpty().lowercase()
            val videoNeedsWebm = vMime.contains("vp8") || vMime.contains("vp9")
            val audioNeedsWebm = aMime.contains("opus") || aMime.contains("vorbis")
            if (videoNeedsWebm != audioNeedsWebm) {
                throw IOException("Codecs incompatibles para muxing ($vMime + $aMime)")
            }
            val useWebm = videoNeedsWebm || audioNeedsWebm

            val ext = if (useWebm) "webm" else "mp4"
            val outMime = if (useWebm) "video/webm" else "video/mp4"
            val outputFormat = if (useWebm) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            val outputFile = File("${outputBaseFileNoExt.absolutePath}.$ext")

            videoExtractor.selectTrack(vTrackIdx)
            audioExtractor.selectTrack(aTrackIdx)

            muxer = MediaMuxer(outputFile.absolutePath, outputFormat)
            if (vFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                val rotation = runCatching { vFormat.getInteger(MediaFormat.KEY_ROTATION) }.getOrDefault(0)
                if (rotation == 90 || rotation == 180 || rotation == 270) {
                    muxer.setOrientationHint(rotation)
                }
            }
            val muxVideoTrack = muxer.addTrack(vFormat)
            val muxAudioTrack = muxer.addTrack(aFormat)
            muxer.start()

            val totalDurationUs = maxOf(
                if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else 1L,
                if (aFormat.containsKey(MediaFormat.KEY_DURATION)) aFormat.getLong(MediaFormat.KEY_DURATION) else 1L,
                1L,
            )

            // Allocate generous buffer respecting track max input size (handles 4K keyframes safely)
            val maxTrackBytes = maxOf(
                readMaxInputSize(vFormat),
                readMaxInputSize(aFormat),
                2 * 1024 * 1024,
            ).coerceAtMost(8 * 1024 * 1024)
            val buffer = ByteBuffer.allocateDirect(maxTrackBytes)
            val info = MediaCodec.BufferInfo()

            // Preserve true non-monotonic B-frame PTS for MP4 on Android 7.0+ (API 24+ MPEG4Writer supports ctts).
            // Clamping rawPts < lastPts on H.264/HEVC B-frames collapses 30/60fps video into jerky ~10fps playback!
            val preserveVideoBFramePts = !useWebm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N

            var videoDone = false
            var audioDone = false
            var lastVideoPts = 0L
            var lastAudioPts = 0L
            var maxSeenPts = 0L
            var packetCount = 0
            var lastEmitMs = 0L

            while (!videoDone || !audioDone) {
                if (packetCount++ and 63 == 0) {
                    currentCoroutineContext().ensureActive()
                }

                val vTime = if (videoDone) Long.MAX_VALUE else videoExtractor.sampleTime
                val aTime = if (audioDone) Long.MAX_VALUE else audioExtractor.sampleTime

                if (!videoDone && vTime < 0L) {
                    videoDone = true
                    continue
                }
                if (!audioDone && aTime < 0L) {
                    audioDone = true
                    continue
                }
                if (videoDone && audioDone) break

                val writeVideo = !videoDone && (audioDone || vTime <= aTime)
                val extractor = if (writeVideo) videoExtractor else audioExtractor
                val muxTrack = if (writeVideo) muxVideoTrack else muxAudioTrack

                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) {
                    if (writeVideo) videoDone = true else audioDone = true
                    continue
                }

                val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                val pts = if (writeVideo) {
                    if (preserveVideoBFramePts) {
                        rawPts
                    } else {
                        if (rawPts < lastVideoPts) lastVideoPts else rawPts
                    }
                } else {
                    if (rawPts < lastAudioPts) lastAudioPts else rawPts
                }

                if (writeVideo) {
                    if (pts > lastVideoPts) lastVideoPts = pts
                } else {
                    lastAudioPts = pts
                }
                if (pts > maxSeenPts) maxSeenPts = pts

                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = pts
                info.flags = mapExtractorFlags(extractor.sampleFlags)
                muxer.writeSampleData(muxTrack, buffer, info)
                extractor.advance()

                val now = System.currentTimeMillis()
                if (now - lastEmitMs >= 300L) {
                    lastEmitMs = now
                    val frac = (maxSeenPts.toFloat() / totalDurationUs.toFloat()).coerceIn(0f, 0.99f)
                    onProgress(frac)
                }
            }

            muxer.stop()
            onProgress(1f)
            return MuxResult(outputFile, ext, outMime)
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun readMaxInputSize(format: MediaFormat): Int {
        return if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            runCatching { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
        } else {
            0
        }
    }

    private fun mapExtractorFlags(sampleFlags: Int): Int {
        var flags = 0
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        return flags
    }

    private fun findTrack(extractor: MediaExtractor, prefix: String): Pair<Int, MediaFormat>? {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(prefix, ignoreCase = true)) {
                return i to fmt
            }
        }
        return null
    }
}
