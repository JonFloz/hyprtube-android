package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.AudioFormatOption
import dev.jon.hyprtube.model.FormatOption
import dev.jon.hyprtube.model.StoryboardFragment
import dev.jon.hyprtube.model.StoryboardSpec
import dev.jon.hyprtube.model.StreamBundle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.math.ceil

/**
 * Tier-1 ultra-fast stream extractor (~250-500 ms, ZERO JS runtime) using mobile InnerTube /player clients.
 * Primary profile is `VISIONOS 1.04` with a cached `visitorData` session (supports YouTube Music `- Topic`
 * Art Tracks and full chunked downloads without PoToken 403), followed by `ANDROID_VR` and `IOS` fallbacks.
 */
class DirectInnerTubeStreamExtractor(
    private val http: OkHttpClient = SharedHttpClient.client,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private data class ClientProfile(
        val name: String,
        val version: String,
        val userAgent: String,
        val clientIdHeader: String,
        val requiresVisitorData: Boolean = false,
        val extraFields: Map<String, Any> = emptyMap(),
    )

    private val profiles = listOf(
        ClientProfile(
            name = "VISIONOS",
            version = "1.04",
            userAgent = SharedHttpClient.VISIONOS_USER_AGENT,
            clientIdHeader = "101",
            requiresVisitorData = true,
            extraFields = mapOf(
                "clientScreen" to "WATCH",
                "platform" to "MOBILE",
                "deviceMake" to "Apple",
                "deviceModel" to "RealityDevice17,1",
                "osName" to "visionOS",
                "osVersion" to "26.6.0.23O770",
            ),
        ),
        ClientProfile(
            name = "ANDROID_VR",
            version = "1.60.19",
            userAgent = SharedHttpClient.ANDROID_VR_USER_AGENT,
            clientIdHeader = "28",
            extraFields = mapOf(
                "deviceMake" to "Oculus",
                "deviceModel" to "Quest 3",
                "osName" to "Android",
                "osVersion" to "12L",
                "androidSdkVersion" to 32,
            ),
        ),
        ClientProfile(
            name = "IOS",
            version = "20.10.4",
            userAgent = SharedHttpClient.IOS_USER_AGENT,
            clientIdHeader = "5",
            extraFields = mapOf(
                "deviceMake" to "Apple",
                "deviceModel" to "iPhone16,2",
                "osName" to "iPhone",
                "osVersion" to "18.3.2.22D82",
            ),
        ),
    )

    fun resetVisitorData() {
        synchronized(visitorDataLock) {
            cachedVisitorData = null
            cachedVisitorDataAtMs = 0L
        }
    }

    fun extract(videoId: String): StreamBundle? {
        for (profile in profiles) {
            try {
                val bundle = fetchWithProfile(videoId, profile, allowVisitorRefresh = true)
                if (bundle != null && (bundle.formats.isNotEmpty() || bundle.audioCandidates.isNotEmpty() || !bundle.hlsManifestUrl.isNullOrBlank())) {
                    return bundle
                }
            } catch (rl: RateLimitException) {
                // Propagate genuine HTTP 429 immediately instead of hammering additional profiles
                throw rl
            } catch (_: Throwable) {
                // Try next profile on non-rate-limit errors
            }
        }
        return null
    }

    private fun getOrFetchVisitorData(profile: ClientProfile, forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            synchronized(visitorDataLock) {
                val cur = cachedVisitorData
                if (!cur.isNullOrBlank() && (now - cachedVisitorDataAtMs) < VISITOR_DATA_TTL_MS) {
                    return cur
                }
            }
        }

        val payload = buildJsonObject {
            put(
                "context",
                buildJsonObject {
                    put("client", buildClientJson(profile, visitorData = null))
                },
            )
        }
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
            .header("User-Agent", profile.userAgent)
            .header("X-YouTube-Client-Name", profile.clientIdHeader)
            .header("X-YouTube-Client-Version", profile.version)
            .header("Origin", "https://www.youtube.com")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val fetched = http.newCall(req).execute().use { resp ->
            if (resp.code == 429) {
                val retryAfter = resp.header("Retry-After")?.trim()?.toLongOrNull()
                throw RateLimitException(
                    statusCode = 429,
                    retryAfterSec = retryAfter,
                    message = "HTTP 429 Too Many Requests en /visitor_id",
                )
            }
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@use null
            val root = json.parseToJsonElement(body).jsonObject
            (root["responseContext"] as? JsonObject)
                ?.get("visitorData")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
        }

        if (!fetched.isNullOrBlank()) {
            synchronized(visitorDataLock) {
                cachedVisitorData = fetched
                cachedVisitorDataAtMs = System.currentTimeMillis()
            }
        }
        return fetched
    }

    private fun buildClientJson(profile: ClientProfile, visitorData: String?): JsonObject = buildJsonObject {
        put("clientName", profile.name)
        put("clientVersion", profile.version)
        put("hl", "es")
        put("gl", "US")
        if (!visitorData.isNullOrBlank()) {
            put("visitorData", visitorData)
        }
        profile.extraFields.forEach { (k, v) ->
            when (v) {
                is Int -> put(k, v)
                is Boolean -> put(k, v)
                else -> put(k, v.toString())
            }
        }
    }

    private fun fetchWithProfile(
        videoId: String,
        profile: ClientProfile,
        allowVisitorRefresh: Boolean,
    ): StreamBundle? {
        val visitorData = if (profile.requiresVisitorData) {
            getOrFetchVisitorData(profile, forceRefresh = false)
        } else {
            null
        }

        val payload = buildJsonObject {
            put(
                "context",
                buildJsonObject {
                    put("client", buildClientJson(profile, visitorData))
                },
            )
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }

        val reqBuilder = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", profile.userAgent)
            .header("X-YouTube-Client-Name", profile.clientIdHeader)
            .header("X-YouTube-Client-Version", profile.version)
            .header("Origin", "https://www.youtube.com")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (!visitorData.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitorData)
        }

        val root = http.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 429) {
                val retryAfter = resp.header("Retry-After")?.trim()?.toLongOrNull()
                throw RateLimitException(
                    statusCode = 429,
                    retryAfterSec = retryAfter,
                    message = "HTTP 429 Too Many Requests en /player",
                )
            }
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            json.parseToJsonElement(body).jsonObject
        }

        val playability = root["playabilityStatus"] as? JsonObject
        val status = playability?.get("status")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (status != "OK") {
            // Client-specific LOGIN_REQUIRED (e.g. ANDROID_VR rejected on YouTube Music Topic tracks,
            // or a stale VISIONOS visitorData session) is NOT an IP-level HTTP 429 rate limit.
            // Refresh visitorData once if applicable, otherwise return null so fallback profiles
            // and Tier-2 NewPipeExtractor can handle the video cleanly.
            if (profile.requiresVisitorData && allowVisitorRefresh && status.equals("LOGIN_REQUIRED", ignoreCase = true)) {
                resetVisitorData()
                return fetchWithProfile(videoId, profile, allowVisitorRefresh = false)
            }
            return null
        }

        val streamingData = root["streamingData"] as? JsonObject ?: return null
        val details = root["videoDetails"] as? JsonObject
        val microformat = ((root["microformat"] as? JsonObject)
            ?.get("playerMicroformatRenderer") as? JsonObject)

        val title = details?.get("title")?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Sin título" }
        val channel = details?.get("author")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val durationSec = details?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
        val viewCount = details?.get("viewCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        val isLive = details?.get("isLiveContent")?.jsonPrimitive?.booleanOrNull == true && durationSec == 0
        val releaseYear = microformat?.get("publishDate")?.jsonPrimitive?.contentOrNull?.take(4).orEmpty()

        val thumbs = ((details?.get("thumbnail") as? JsonObject)?.get("thumbnails") as? JsonArray).orEmpty()
        val bestThumbnail = thumbs
            .mapNotNull { it as? JsonObject }
            .maxByOrNull { it["width"]?.jsonPrimitive?.intOrNull ?: 0 }
            ?.get("url")?.jsonPrimitive?.contentOrNull
            .orEmpty()
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

        val hlsManifestUrl = streamingData["hlsManifestUrl"]?.jsonPrimitive?.contentOrNull

        val formats = mutableListOf<FormatOption>()
        val audioFormats = mutableListOf<AudioFormatOption>()

        // IOS direct adaptive URLs frequently enforce PoToken (HTTP 403); use HLS manifest only for IOS
        val rawCombined = mutableListOf<Pair<JsonObject, Boolean>>()
        if (profile.name != "IOS") {
            (streamingData["formats"] as? JsonArray)?.forEach {
                (it as? JsonObject)?.let { obj -> rawCombined.add(obj to true) }
            }
            (streamingData["adaptiveFormats"] as? JsonArray)?.forEach {
                (it as? JsonObject)?.let { obj -> rawCombined.add(obj to false) }
            }
        }

        for ((fmt, isMuxed) in rawCombined) {
            val url = fmt["url"]?.jsonPrimitive?.contentOrNull ?: continue
            if (url.isBlank()) continue
            val mimeType = fmt["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val itag = fmt["itag"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val bitrate = fmt["bitrate"]?.jsonPrimitive?.intOrNull ?: 0
            val contentLength = fmt["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            val codec = Regex("""codecs="([^"]+)"""").find(mimeType)?.groupValues?.get(1).orEmpty()

            if (mimeType.startsWith("audio/", ignoreCase = true)) {
                val audioTrack = fmt["audioTrack"] as? JsonObject
                val isDefaultTrack = audioTrack == null ||
                    audioTrack["audioIsDefault"]?.jsonPrimitive?.booleanOrNull == true
                // Skip dubbed non-default audio tracks if possible (score handled later)
                val ext = if (mimeType.contains("mp4", true)) "m4a" else "webm"
                val kbps = (bitrate / 1000).coerceAtLeast(32)
                audioFormats.add(
                    AudioFormatOption(
                        formatId = itag,
                        bitrateKbps = if (isDefaultTrack) kbps else (kbps / 2).coerceAtLeast(16),
                        ext = ext,
                        acodec = codec,
                        mimeType = mimeType,
                        filesizeApprox = contentLength,
                        url = url,
                        protocol = "https",
                    )
                )
            } else if (mimeType.startsWith("video/", ignoreCase = true)) {
                val width = fmt["width"]?.jsonPrimitive?.intOrNull ?: 0
                val rawHeight = fmt["height"]?.jsonPrimitive?.intOrNull ?: 0
                val qualityLabel = fmt["qualityLabel"]?.jsonPrimitive?.contentOrNull
                val height = StreamBundle.normalizeStandardHeight(width, rawHeight, qualityLabel)
                if (height < 144) continue
                val fps = fmt["fps"]?.jsonPrimitive?.intOrNull?.toFloat() ?: 30f
                val ext = if (mimeType.contains("webm", true)) "webm" else "mp4"
                formats.add(
                    FormatOption(
                        formatId = itag,
                        height = height,
                        fps = fps,
                        ext = ext,
                        vcodec = codec,
                        bitrate = bitrate,
                        filesizeApprox = contentLength,
                        url = url,
                        hasAudio = isMuxed,
                        protocol = "https",
                        mimeType = mimeType,
                    )
                )
            }
        }

        if (formats.isEmpty() && audioFormats.isEmpty() && hlsManifestUrl.isNullOrBlank()) {
            return null
        }

        val sortedAudio = audioFormats.sortedWith(
            compareByDescending<AudioFormatOption> { if (it.isAacM4a) 2 else if (it.isOpusWebm) 1 else 0 }
                .thenByDescending { it.bitrateKbps }
        )
        val audioCandidates = sortedAudio.map { it.url }.distinct()
        val sortedFormats = formats.sortedWith(StreamBundle.formatComparator(preferHls = false).reversed())

        val storyboardSpec = parseStoryboardSpec(
            ((root["storyboards"] as? JsonObject)
                ?.get("playerStoryboardSpecRenderer") as? JsonObject)
                ?.get("spec")?.jsonPrimitive?.contentOrNull,
            durationSec = durationSec,
        )

        val headers = mapOf("User-Agent" to profile.userAgent)
        val bundle = StreamBundle(
            videoId = videoId,
            title = title,
            channel = channel,
            durationSec = durationSec,
            hlsManifestUrl = hlsManifestUrl,
            formats = sortedFormats,
            audioFormats = sortedAudio,
            audioCandidates = audioCandidates,
            httpHeaders = headers,
            bestThumbnail = bestThumbnail,
            releaseYear = releaseYear,
            viewCount = viewCount,
            storyboard = storyboardSpec,
            isLive = isLive,
        )
        val (defaultVideo, defaultAudio) = bundle.selectStreams("auto")
        return bundle.copy(videoUrl = defaultVideo, audioUrl = defaultAudio ?: bundle.audioCandidates.firstOrNull())
    }

    companion object {
        private const val VISITOR_DATA_TTL_MS = 30L * 60L * 1000L
        private val visitorDataLock = Any()
        @Volatile
        private var cachedVisitorData: String? = null
        @Volatile
        private var cachedVisitorDataAtMs: Long = 0L

        internal fun parseStoryboardSpec(spec: String?, durationSec: Int): StoryboardSpec? {
            if (spec.isNullOrBlank()) return null
            val parts = spec.split('|')
            if (parts.size < 2) return null
            val baseUrl = parts[0]
            val levels = parts.drop(1).mapIndexedNotNull { levelIndex, raw ->
                val fields = raw.split('#')
                if (fields.size < 8) return@mapIndexedNotNull null
                val w = fields[0].toIntOrNull() ?: return@mapIndexedNotNull null
                val h = fields[1].toIntOrNull() ?: return@mapIndexedNotNull null
                val totalCount = fields[2].toIntOrNull() ?: return@mapIndexedNotNull null
                val cols = fields[3].toIntOrNull() ?: return@mapIndexedNotNull null
                val rows = fields[4].toIntOrNull() ?: return@mapIndexedNotNull null
                val intervalMs = fields[5].toLongOrNull() ?: 0L
                val nameTemplate = fields[6]
                val sigh = fields[7]
                if (w <= 0 || h <= 0 || cols <= 0 || rows <= 0 || totalCount <= 0) return@mapIndexedNotNull null

                val perSheet = cols * rows
                val sheetCount = ceil(totalCount.toDouble() / perSheet.toDouble()).toInt().coerceAtLeast(1)
                val frameDurSec = when {
                    intervalMs > 0L -> intervalMs / 1000.0
                    durationSec > 0 -> durationSec.toDouble() / totalCount.toDouble()
                    else -> 2.0
                }
                val fps = if (frameDurSec > 0.0) 1.0 / frameDurSec else 0.5
                val fragments = (0 until sheetCount).map { idx ->
                    val replacedBase = baseUrl
                        .replace("\$L", levelIndex.toString())
                        .replace("\$N", nameTemplate)
                        .replace("\$M", idx.toString())
                    val sep = if (replacedBase.contains('?')) "&" else "?"
                    val finalUrl = "${replacedBase}${sep}sigh=$sigh"
                    StoryboardFragment(url = finalUrl, durationSec = frameDurSec * perSheet)
                }
                StoryboardSpec(
                    width = w,
                    height = h,
                    columns = cols,
                    rows = rows,
                    fps = fps,
                    fragments = fragments,
                )
            }
            return levels.minByOrNull { kotlin.math.abs(it.width - 160) }
        }
    }
}
