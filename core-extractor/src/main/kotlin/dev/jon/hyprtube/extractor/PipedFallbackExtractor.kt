package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.AudioFormatOption
import dev.jon.hyprtube.model.ChapterItem
import dev.jon.hyprtube.model.FormatOption
import dev.jon.hyprtube.model.StreamBundle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Tier-3 emergency fallback using a user-configured Piped or Invidious API instance.
 */
class PipedFallbackExtractor(
    private val http: OkHttpClient = SharedHttpClient.client,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun extract(videoId: String, instanceBaseUrl: String): StreamBundle? {
        val base = instanceBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return null

        // Try Piped API format: <base>/streams/<videoId>
        runCatching { extractPiped(videoId, base) }.getOrNull()?.let { return it }
        // Try Invidious API format: <base>/api/v1/videos/<videoId>
        return runCatching { extractInvidious(videoId, base) }.getOrNull()
    }

    private fun extractPiped(videoId: String, base: String): StreamBundle? {
        val req = Request.Builder()
            .url("$base/streams/$videoId")
            .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
            .get()
            .build()
        val root = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            json.parseToJsonElement(body).jsonObject
        }
        val title = root["title"]?.jsonPrimitive?.contentOrNull ?: return null
        val channel = root["uploader"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val duration = root["duration"]?.jsonPrimitive?.intOrNull ?: 0
        val hls = root["hls"]?.jsonPrimitive?.contentOrNull
        val thumb = root["thumbnailUrl"]?.jsonPrimitive?.contentOrNull
            .orEmpty().ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

        val formats = (root["videoStreams"] as? JsonArray).orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            val rawHeight = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            val quality = obj["quality"]?.jsonPrimitive?.contentOrNull
            val height = StreamBundle.normalizeStandardHeight(width, rawHeight, quality)
            if (height < 144) return@mapNotNull null
            val videoOnly = obj["videoOnly"]?.jsonPrimitive?.booleanOrNull ?: true
            FormatOption(
                formatId = obj["itag"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                height = height,
                fps = obj["fps"]?.jsonPrimitive?.intOrNull?.toFloat() ?: 30f,
                ext = obj["format"]?.jsonPrimitive?.contentOrNull?.lowercase()?.let {
                    if (it.contains("webm")) "webm" else "mp4"
                } ?: "mp4",
                vcodec = obj["codec"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 0,
                url = url,
                hasAudio = !videoOnly,
                mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }

        val audios = (root["audioStreams"] as? JsonArray).orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val kbps = ((obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 128000) / 1000).coerceAtLeast(32)
            AudioFormatOption(
                formatId = obj["itag"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                bitrateKbps = kbps,
                ext = obj["format"]?.jsonPrimitive?.contentOrNull?.lowercase()?.let {
                    if (it.contains("webm") || it.contains("opus")) "webm" else "m4a"
                } ?: "m4a",
                acodec = obj["codec"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                url = url,
            )
        }

        val chapters = (root["chapters"] as? JsonArray).orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val chTitle = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val start = obj["start"]?.jsonPrimitive?.intOrNull?.toDouble() ?: 0.0
            ChapterItem(title = chTitle, startTimeSec = start)
        }

        if (formats.isEmpty() && audios.isEmpty() && hls.isNullOrBlank()) return null

        val bundle = StreamBundle(
            videoId = videoId,
            title = title,
            channel = channel,
            durationSec = duration,
            hlsManifestUrl = hls,
            formats = formats.sortedWith(StreamBundle.formatComparator(false).reversed()),
            audioFormats = audios,
            audioCandidates = audios.map { it.url }.distinct(),
            bestThumbnail = thumb,
            chapters = chapters,
            viewCount = root["views"]?.jsonPrimitive?.longOrNull ?: 0L,
            isLive = root["livestream"]?.jsonPrimitive?.booleanOrNull == true,
        )
        val (v, a) = bundle.selectStreams("auto")
        return bundle.copy(videoUrl = v, audioUrl = a)
    }

    private fun extractInvidious(videoId: String, base: String): StreamBundle? {
        val req = Request.Builder()
            .url("$base/api/v1/videos/$videoId")
            .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
            .get()
            .build()
        val root = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            json.parseToJsonElement(body).jsonObject
        }
        val title = root["title"]?.jsonPrimitive?.contentOrNull ?: return null
        val channel = root["author"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val duration = root["lengthSeconds"]?.jsonPrimitive?.intOrNull ?: 0
        val hls = root["hlsUrl"]?.jsonPrimitive?.contentOrNull

        val formats = mutableListOf<FormatOption>()
        val audios = mutableListOf<AudioFormatOption>()

        (root["formatStreams"] as? JsonArray)?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val h = Regex("""(\d{3,4})p""").find(obj["resolution"]?.jsonPrimitive?.contentOrNull.orEmpty())
                ?.groupValues?.get(1)?.toIntOrNull() ?: 360
            formats.add(
                FormatOption(
                    formatId = obj["itag"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    height = h,
                    ext = obj["container"]?.jsonPrimitive?.contentOrNull ?: "mp4",
                    vcodec = obj["encoding"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    url = url,
                    hasAudio = true,
                )
            )
        }

        (root["adaptiveFormats"] as? JsonArray)?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val bitrate = obj["bitrate"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            if (type.startsWith("audio/")) {
                audios.add(
                    AudioFormatOption(
                        formatId = obj["itag"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        bitrateKbps = (bitrate / 1000).coerceAtLeast(32),
                        ext = if (type.contains("mp4")) "m4a" else "webm",
                        mimeType = type,
                        url = url,
                    )
                )
            } else if (type.startsWith("video/")) {
                val res = obj["resolution"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val h = Regex("""(\d{3,4})p""").find(res)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                if (h >= 144) {
                    formats.add(
                        FormatOption(
                            formatId = obj["itag"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            height = h,
                            fps = obj["fps"]?.jsonPrimitive?.intOrNull?.toFloat() ?: 30f,
                            ext = if (type.contains("webm")) "webm" else "mp4",
                            vcodec = obj["encoding"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            bitrate = bitrate,
                            url = url,
                            hasAudio = false,
                            mimeType = type,
                        )
                    )
                }
            }
        }

        if (formats.isEmpty() && audios.isEmpty() && hls.isNullOrBlank()) return null

        val bundle = StreamBundle(
            videoId = videoId,
            title = title,
            channel = channel,
            durationSec = duration,
            hlsManifestUrl = hls,
            formats = formats.sortedWith(StreamBundle.formatComparator(false).reversed()),
            audioFormats = audios,
            audioCandidates = audios.map { it.url }.distinct(),
            bestThumbnail = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            viewCount = root["viewCount"]?.jsonPrimitive?.longOrNull ?: 0L,
            isLive = root["liveNow"]?.jsonPrimitive?.booleanOrNull == true,
        )
        val (v, a) = bundle.selectStreams("auto")
        return bundle.copy(videoUrl = v, audioUrl = a)
    }
}
