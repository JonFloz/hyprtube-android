package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Lightweight optional SponsorBlock client (2.5s timeout, 32-entry LRU cache, silent fail).
 */
class SponsorBlockClient(
    baseClient: OkHttpClient = SharedHttpClient.client,
) {
    private val http: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, List<SponsorSegment>>(40, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SponsorSegment>>?): Boolean =
            size > 32
    }

    suspend fun getSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.length != 11) return@withContext emptyList()
        synchronized(cacheLock) {
            cache[videoId]?.let { return@withContext it }
        }

        val url = "https://sponsor.ajay.app/api/skipSegments" +
            "?videoID=$videoId" +
            "&categories=%5B%22sponsor%22,%22selfpromo%22,%22interaction%22,%22intro%22,%22outro%22,%22music_offtopic%22%5D"

        val segments = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "HyprTube-Android/1.0")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use emptyList()
                val arr = json.parseToJsonElement(body).jsonArray
                arr.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val seg = obj["segment"] as? JsonArray ?: return@mapNotNull null
                    if (seg.size < 2) return@mapNotNull null
                    val start = seg[0].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                    val end = seg[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                    if (end <= start + 0.5) return@mapNotNull null
                    SponsorSegment(
                        category = obj["category"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        startTimeSec = start,
                        endTimeSec = end,
                        uuid = obj["UUID"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                }.sortedBy { it.startTimeSec }
            }
        }.getOrDefault(emptyList())

        synchronized(cacheLock) {
            cache[videoId] = segments
        }
        segments
    }
}
