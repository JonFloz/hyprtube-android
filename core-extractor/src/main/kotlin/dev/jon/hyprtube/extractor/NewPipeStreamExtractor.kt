package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.AudioFormatOption
import dev.jon.hyprtube.model.ChapterItem
import dev.jon.hyprtube.model.FormatOption
import dev.jon.hyprtube.model.StoryboardFragment
import dev.jon.hyprtube.model.StoryboardSpec
import dev.jon.hyprtube.model.StreamBundle
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException

/**
 * Tier-2 stream extractor powered by NewPipeExtractor (JVM/Rhino on-demand deciphering
 * for signature / n-parameter protected streams — zero Python, zero deno, zero yt-dlp).
 */
class NewPipeStreamExtractor(
    private val http: OkHttpClient = SharedHttpClient.client,
) {
    @Volatile
    private var initialized = false

    fun warmUp() {
        ensureInitialized()
    }

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(INIT_LOCK) {
            if (!initialized) {
                NewPipe.init(OkHttpNewPipeDownloader(http), Localization("es", "US"))
                initialized = true
            }
        }
    }

    fun extract(videoId: String): StreamBundle {
        ensureInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val info = try {
            StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        } catch (t: Throwable) {
            unwrapRateLimit(t)?.let { throw it }
            throw t
        }

        val formats = mutableListOf<FormatOption>()

        // Video-only DASH streams (high resolutions 360p..2160p)
        for (vs in info.videoOnlyStreams) {
            val url = vs.content?.takeIf { vs.isUrl && it.isNotBlank() } ?: continue
            val height = StreamBundle.normalizeStandardHeight(vs.width, vs.height, vs.resolution)
            if (height < 144) continue
            val fmt = vs.format
            formats.add(
                FormatOption(
                    formatId = vs.itag.takeIf { it > 0 }?.toString() ?: vs.id.orEmpty(),
                    height = height,
                    fps = vs.fps.toFloat().coerceAtLeast(0f),
                    ext = fmt?.suffix ?: "mp4",
                    vcodec = vs.codec.orEmpty(),
                    bitrate = vs.bitrate.coerceAtLeast(0),
                    url = url,
                    hasAudio = false,
                    protocol = "https",
                    mimeType = fmt?.mimeType.orEmpty(),
                )
            )
        }

        // Progressive muxed streams (fallback)
        for (vs in info.videoStreams) {
            val url = vs.content?.takeIf { vs.isUrl && it.isNotBlank() } ?: continue
            val height = StreamBundle.normalizeStandardHeight(vs.width, vs.height, vs.resolution)
            if (height < 144) continue
            val fmt = vs.format
            formats.add(
                FormatOption(
                    formatId = vs.itag.takeIf { it > 0 }?.toString() ?: vs.id.orEmpty(),
                    height = height,
                    fps = vs.fps.toFloat().coerceAtLeast(0f),
                    ext = fmt?.suffix ?: "mp4",
                    vcodec = vs.codec.orEmpty(),
                    bitrate = vs.bitrate.coerceAtLeast(0),
                    url = url,
                    hasAudio = true,
                    protocol = "https",
                    mimeType = fmt?.mimeType.orEmpty(),
                )
            )
        }

        val audioFormats = info.audioStreams.mapNotNull { audio ->
            val url = audio.content?.takeIf { audio.isUrl && it.isNotBlank() } ?: return@mapNotNull null
            val fmt = audio.format
            val trackBonus = when (audio.audioTrackType) {
                AudioTrackType.ORIGINAL, null -> 0
                AudioTrackType.DUBBED -> -80
                AudioTrackType.DESCRIPTIVE -> -120
                else -> -20
            }
            val kbps = (audio.averageBitrate.takeIf { it > 0 } ?: 128) + trackBonus
            AudioFormatOption(
                formatId = audio.itag.takeIf { it > 0 }?.toString() ?: audio.id.orEmpty(),
                bitrateKbps = kbps.coerceAtLeast(16),
                ext = fmt?.suffix ?: "m4a",
                acodec = audio.codec.orEmpty(),
                mimeType = fmt?.mimeType.orEmpty(),
                url = url,
                protocol = "https",
            )
        }.sortedWith(
            compareByDescending<AudioFormatOption> { if (it.isAacM4a) 2 else if (it.isOpusWebm) 1 else 0 }
                .thenByDescending { it.bitrateKbps }
        )

        val audioCandidates = audioFormats.map { it.url }.distinct()
        val sortedFormats = formats.sortedWith(StreamBundle.formatComparator(preferHls = false).reversed())

        val chapters = info.streamSegments.mapIndexed { idx, seg ->
            val nextStart = info.streamSegments.getOrNull(idx + 1)?.startTimeSeconds?.toDouble()
                ?: info.duration.toDouble().coerceAtLeast(0.0)
            ChapterItem(
                title = seg.title.orEmpty(),
                startTimeSec = seg.startTimeSeconds.toDouble(),
                endTimeSec = nextStart,
            )
        }

        val storyboard = info.previewFrames
            .filter { it.urls.isNotEmpty() && it.frameWidth > 0 && it.frameHeight > 0 }
            .minByOrNull { kotlin.math.abs(it.frameWidth - 160) }
            ?.let { fs ->
                val durPerFrameSec = (fs.durationPerFrame / 1000.0).takeIf { it > 0.0 } ?: 2.0
                val perSheet = (fs.framesPerPageX * fs.framesPerPageY).coerceAtLeast(1)
                StoryboardSpec(
                    width = fs.frameWidth,
                    height = fs.frameHeight,
                    columns = fs.framesPerPageX,
                    rows = fs.framesPerPageY,
                    fps = 1.0 / durPerFrameSec,
                    fragments = fs.urls.map { u ->
                        StoryboardFragment(url = u, durationSec = durPerFrameSec * perSheet)
                    },
                )
            }

        val bestThumb = info.thumbnails
            .maxByOrNull { it.width }
            ?.url
            .orEmpty()
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

        val isLive = info.streamType == StreamType.LIVE_STREAM ||
            info.streamType == StreamType.AUDIO_LIVE_STREAM

        val bundle = StreamBundle(
            videoId = videoId,
            title = info.name.orEmpty().ifBlank { "Sin título" },
            channel = info.uploaderName.orEmpty(),
            durationSec = info.duration.toInt().coerceAtLeast(0),
            hlsManifestUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
            formats = sortedFormats,
            audioFormats = audioFormats,
            audioCandidates = audioCandidates,
            httpHeaders = mapOf("User-Agent" to SharedHttpClient.DESKTOP_USER_AGENT),
            bestThumbnail = bestThumb,
            chapters = chapters,
            viewCount = info.viewCount.coerceAtLeast(0L),
            storyboard = storyboard,
            isLive = isLive,
        )
        val (defaultV, defaultA) = bundle.selectStreams("auto")
        return bundle.copy(videoUrl = defaultV, audioUrl = defaultA ?: audioCandidates.firstOrNull())
    }

    private fun parseHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        return Regex("""(\d{3,4})p""").find(resolution)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private class OkHttpNewPipeDownloader(
        private val client: OkHttpClient,
    ) : Downloader() {
        @Throws(IOException::class, ReCaptchaException::class)
        override fun execute(request: Request): Response {
            val method = request.httpMethod()
            val url = request.url()
            val bodyBytes = request.dataToSend()
            val reqBody = if (bodyBytes != null) {
                bodyBytes.toRequestBody(null)
            } else if (method.equals("POST", ignoreCase = true)) {
                ByteArray(0).toRequestBody(null)
            } else {
                null
            }

            val builder = okhttp3.Request.Builder()
                .method(method, reqBody)
                .url(url)
                .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)

            request.headers().forEach { (name, values) ->
                builder.removeHeader(name)
                values.forEach { value -> builder.addHeader(name, value) }
            }

            client.newCall(builder.build()).execute().use { resp ->
                if (resp.code == 429) {
                    val retryAfter = resp.header("Retry-After")?.trim()?.toLongOrNull()
                    throw RateLimitException(
                        statusCode = 429,
                        retryAfterSec = retryAfter,
                        message = "HTTP 429 Too Many Requests ($url)",
                    )
                }
                val respBody = resp.body?.string().orEmpty()
                return Response(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    respBody,
                    resp.request.url.toString(),
                )
            }
        }
    }

    companion object {
        private val INIT_LOCK = Any()

        private fun unwrapRateLimit(t: Throwable): RateLimitException? {
            var cur: Throwable? = t
            while (cur != null) {
                if (cur is RateLimitException) return cur
                if (cur is ReCaptchaException) {
                    return RateLimitException(
                        statusCode = 429,
                        retryAfterSec = null,
                        message = "HTTP 429 / verificación anti-bot requerida",
                        cause = cur,
                    )
                }
                cur = cur.cause
            }
            return null
        }
    }
}
