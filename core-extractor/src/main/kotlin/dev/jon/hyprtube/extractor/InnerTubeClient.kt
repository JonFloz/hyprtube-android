package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.ChapterItem
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Zero-API-key YouTube & YouTube Music discovery client ported 1:1 from desktop `innertube.py`.
 */
class InnerTubeClient(
    private val http: OkHttpClient = SharedHttpClient.client,
    private val persistentCache: ApiCacheStore? = null,
    private val maxRamEntries: Int = 24,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val cacheLock = Any()
    private val ramCache = object : LinkedHashMap<String, Pair<Long, List<VideoItem>>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, List<VideoItem>>>?): Boolean =
            size > maxRamEntries
    }

    suspend fun search(
        query: String,
        mode: SearchMode = SearchMode.ALL,
        limit: Int = 20,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()

        val cacheKey = "search:${mode.key}:${q.lowercase()}"
        cacheGet(cacheKey, ttlMs = 300_000L)?.let { return@withContext it.take(limit) }

        var items = when (mode) {
            SearchMode.MUSIC -> {
                val musicItems = searchMusic(q, limit)
                if (musicItems.isNotEmpty()) musicItems else searchWeb("$q audio", SearchMode.MUSIC, limit)
            }
            else -> searchWeb(q, mode, limit)
        }

        if (items.isNotEmpty()) {
            cachePut(cacheKey, items, ttlMs = 600_000L)
        }
        items
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(q, StandardCharsets.UTF_8.name())
            val req = Request.Builder()
                .url("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=es&q=$encoded")
                .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                val arr = json.parseToJsonElement(body).jsonArray
                if (arr.size < 2) return@use emptyList()
                arr[1].jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }.take(8)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getRelated(
        videoId: String,
        limit: Int = 18,
        isMusic: Boolean = false,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        val cacheKey = "related:$videoId"
        cacheGet(cacheKey, ttlMs = 600_000L)?.let { return@withContext it.take(limit) }

        val payload = buildJsonObject {
            put("context", buildClientContext(WEB_CLIENT_NAME, WEB_CLIENT_VERSION))
            put("videoId", videoId)
        }
        val root = postJson(WEB_NEXT_URL, payload, origin = "https://www.youtube.com") ?: return@withContext emptyList()
        val found = mutableListOf<Pair<String, JsonObject>>()
        walkRenderers(root, setOf("compactVideoRenderer", "lockupViewModel"), found)

        val results = mutableListOf<VideoItem>()
        val seen = mutableSetOf(videoId)
        for ((kind, raw) in found) {
            val item = if (kind == "compactVideoRenderer") {
                parseVideoRenderer(raw, isMusic = isMusic)
            } else {
                parseLockupViewModel(raw, isMusic = isMusic, allowPlaylists = false)
            }
            if (item != null && !item.isPlaylist && seen.add(item.videoId)) {
                results.add(item)
                if (results.size >= limit) break
            }
        }
        if (results.isNotEmpty()) {
            cachePut(cacheKey, results, ttlMs = 900_000L)
        }
        results
    }

    /**
     * Fetches related videos AND video chapters in a single InnerTube /next call.
     */
    suspend fun getRelatedAndChapters(
        videoId: String,
        limit: Int = 18,
        isMusic: Boolean = false,
        durationSec: Int = 0,
    ): Pair<List<VideoItem>, List<ChapterItem>> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList<VideoItem>() to emptyList()

        val payload = buildJsonObject {
            put("context", buildClientContext(WEB_CLIENT_NAME, WEB_CLIENT_VERSION))
            put("videoId", videoId)
        }
        val root = postJson(WEB_NEXT_URL, payload, origin = "https://www.youtube.com")
            ?: return@withContext emptyList<VideoItem>() to emptyList()

        val found = mutableListOf<Pair<String, JsonObject>>()
        walkRenderers(
            root,
            setOf("compactVideoRenderer", "lockupViewModel", "chapterRenderer", "macroMarkersListItemRenderer"),
            found,
        )

        val related = mutableListOf<VideoItem>()
        val seenVideos = mutableSetOf(videoId)
        val rawChapters = mutableListOf<Pair<Double, String>>()

        for ((kind, raw) in found) {
            when (kind) {
                "compactVideoRenderer" -> {
                    if (related.size < limit) {
                        val item = parseVideoRenderer(raw, isMusic = isMusic)
                        if (item != null && !item.isPlaylist && seenVideos.add(item.videoId)) {
                            related.add(item)
                        }
                    }
                }
                "lockupViewModel" -> {
                    if (related.size < limit) {
                        val item = parseLockupViewModel(raw, isMusic = isMusic, allowPlaylists = false)
                        if (item != null && !item.isPlaylist && seenVideos.add(item.videoId)) {
                            related.add(item)
                        }
                    }
                }
                "chapterRenderer" -> {
                    val chTitle = extractText(raw["title"]).trim()
                    val startMs = raw["timeRangeStartMillis"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                    if (chTitle.isNotEmpty() && startMs != null && startMs >= 0.0) {
                        rawChapters.add((startMs / 1000.0) to chTitle)
                    }
                }
                "macroMarkersListItemRenderer" -> {
                    val chTitle = extractText(raw["title"]).trim()
                    val timeStr = extractText(raw["timeDescription"]).trim()
                    if (chTitle.isNotEmpty() && timeStr.contains(':')) {
                        val sec = YouTubeUrlParser.parseDurationText(timeStr).toDouble()
                        rawChapters.add(sec to chTitle)
                    }
                }
            }
        }

        if (related.isNotEmpty()) {
            cachePut("related:$videoId", related, ttlMs = 900_000L)
        }

        val sortedChapters = rawChapters
            .distinctBy { it.first.toInt() }
            .sortedBy { it.first }
        val chapters = sortedChapters.mapIndexed { idx, (start, chTitle) ->
            val end = sortedChapters.getOrNull(idx + 1)?.first ?: durationSec.toDouble().coerceAtLeast(start)
            ChapterItem(title = chTitle, startTimeSec = start, endTimeSec = end)
        }
        related to chapters
    }

    suspend fun getPlaylistItems(
        playlistId: String,
        limit: Int = 100,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val plId = playlistId.trim()
        if (plId.isEmpty()) return@withContext emptyList()

        val cacheKey = "playlist:$plId"
        cacheGet(cacheKey, ttlMs = 600_000L)?.let { return@withContext it.take(limit) }

        val results = mutableListOf<VideoItem>()
        val seen = mutableSetOf<String>()

        // 1. Try /next with playlistId (handles RD mixes + PL playlists)
        val nextPayload = buildJsonObject {
            put("context", buildClientContext(WEB_CLIENT_NAME, WEB_CLIENT_VERSION))
            put("playlistId", plId)
        }
        postJson(WEB_NEXT_URL, nextPayload, origin = "https://www.youtube.com")?.let { root ->
            val found = mutableListOf<Pair<String, JsonObject>>()
            walkRenderers(root, setOf("playlistPanelVideoRenderer"), found)
            for ((_, raw) in found) {
                val item = parseVideoRenderer(raw)
                if (item != null && seen.add(item.videoId)) {
                    results.add(item)
                    if (results.size >= limit) break
                }
            }
        }

        // 2. Fallback to /browse with VL<playlistId>
        if (results.isEmpty()) {
            val browseId = if (plId.startsWith("VL")) plId else "VL$plId"
            val browsePayload = buildJsonObject {
                put("context", buildClientContext(WEB_CLIENT_NAME, WEB_CLIENT_VERSION))
                put("browseId", browseId)
            }
            postJson(WEB_BROWSE_URL, browsePayload, origin = "https://www.youtube.com")?.let { root ->
                val found = mutableListOf<Pair<String, JsonObject>>()
                walkRenderers(root, setOf("playlistVideoRenderer"), found)
                for ((_, raw) in found) {
                    val item = parseVideoRenderer(raw)
                    if (item != null && seen.add(item.videoId)) {
                        results.add(item)
                        if (results.size >= limit) break
                    }
                }
            }
        }

        if (results.isNotEmpty()) {
            cachePut(cacheKey, results, ttlMs = 1_200_000L)
        }
        results
    }

    private fun searchWeb(query: String, mode: SearchMode, limit: Int): List<VideoItem> {
        val payload = buildJsonObject {
            put("context", buildClientContext(WEB_CLIENT_NAME, WEB_CLIENT_VERSION))
            put("query", query)
            when (mode) {
                SearchMode.VIDEO -> put("params", VIDEO_ONLY_PARAMS)
                SearchMode.PLAYLIST -> put("params", PLAYLIST_ONLY_PARAMS)
                else -> Unit
            }
        }
        val root = postJson(WEB_SEARCH_URL, payload, origin = "https://www.youtube.com") ?: return emptyList()
        val allowPlaylists = mode == SearchMode.ALL || mode == SearchMode.PLAYLIST
        val targetKeys = if (mode == SearchMode.PLAYLIST) {
            setOf("playlistRenderer", "lockupViewModel")
        } else {
            setOf("videoRenderer", "playlistRenderer", "lockupViewModel")
        }
        val found = mutableListOf<Pair<String, JsonObject>>()
        walkRenderers(root, targetKeys, found)

        val results = mutableListOf<VideoItem>()
        val seen = mutableSetOf<String>()
        for ((kind, raw) in found) {
            val item = when (kind) {
                "playlistRenderer" -> if (allowPlaylists) parsePlaylistRenderer(raw) else null
                "videoRenderer" -> if (mode == SearchMode.PLAYLIST) null else parseVideoRenderer(raw, isMusic = mode == SearchMode.MUSIC)
                else -> parseLockupViewModel(raw, isMusic = mode == SearchMode.MUSIC, allowPlaylists = allowPlaylists)?.let {
                    if (mode == SearchMode.PLAYLIST && !it.isPlaylist) null else it
                }
            }
            if (item != null && seen.add(item.videoId)) {
                results.add(item)
                if (results.size >= limit) break
            }
        }
        return results
    }

    private fun searchMusic(query: String, limit: Int): List<VideoItem> {
        val payload = buildJsonObject {
            put("context", buildClientContext(MUSIC_CLIENT_NAME, MUSIC_CLIENT_VERSION))
            put("query", query)
            put("params", MUSIC_SONGS_PARAMS)
        }
        val root = postJson(
            MUSIC_SEARCH_URL,
            payload,
            origin = "https://music.youtube.com",
            referer = "https://music.youtube.com/",
        ) ?: return emptyList()

        val found = mutableListOf<Pair<String, JsonObject>>()
        walkRenderers(root, setOf("musicResponsiveListItemRenderer"), found)

        val results = mutableListOf<VideoItem>()
        val seen = mutableSetOf<String>()
        for ((_, raw) in found) {
            val item = parseMusicListItem(raw)
            if (item != null && seen.add(item.videoId)) {
                results.add(item)
                if (results.size >= limit) break
            }
        }
        return results
    }

    private fun postJson(
        url: String,
        payload: JsonObject,
        origin: String,
        referer: String? = null,
    ): JsonObject? {
        return runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
                .header("Origin", origin)
                .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                .post(payload.toString().toRequestBody(jsonMediaType))
            if (referer != null) reqBuilder.header("Referer", referer)

            http.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                json.parseToJsonElement(body).jsonObject
            }
        }.getOrNull()
    }

    private suspend fun cacheGet(key: String, ttlMs: Long): List<VideoItem>? {
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            val hit = ramCache[key]
            if (hit != null) {
                if ((now - hit.first) < ttlMs) return hit.second
                ramCache.remove(key)
            }
        }
        val raw = persistentCache?.get(key) ?: return null
        val decoded = runCatching {
            json.decodeFromString(ListSerializer(VideoItem.serializer()), raw)
        }.getOrNull() ?: return null
        synchronized(cacheLock) {
            ramCache[key] = now to decoded
        }
        return decoded
    }

    private suspend fun cachePut(key: String, items: List<VideoItem>, ttlMs: Long) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            ramCache[key] = now to items
        }
        runCatching {
            val serialized = json.encodeToString(ListSerializer(VideoItem.serializer()), items)
            persistentCache?.put(key, serialized, ttlMs)
        }
    }

    fun clearRamCache() {
        synchronized(cacheLock) { ramCache.clear() }
    }

    companion object {
        private const val WEB_SEARCH_URL = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val WEB_NEXT_URL = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false"
        private const val WEB_BROWSE_URL = "https://www.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val MUSIC_SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"

        private const val WEB_CLIENT_NAME = "WEB"
        private const val WEB_CLIENT_VERSION = "2.20261201.00.00"
        private const val MUSIC_CLIENT_NAME = "WEB_REMIX"
        private const val MUSIC_CLIENT_VERSION = "1.20261201.01.00"

        private const val MUSIC_SONGS_PARAMS = "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"
        private const val VIDEO_ONLY_PARAMS = "EgIQAQ%3D%3D"
        private const val PLAYLIST_ONLY_PARAMS = "EgIQAw%3D%3D"

        private fun buildClientContext(clientName: String, clientVersion: String): JsonObject = buildJsonObject {
            put(
                "client",
                buildJsonObject {
                    put("clientName", clientName)
                    put("clientVersion", clientVersion)
                    put("hl", "es")
                    put("gl", "US")
                },
            )
        }

        private fun extractText(el: JsonElement?): String {
            if (el == null) return ""
            return when (el) {
                is JsonPrimitive -> el.contentOrNull.orEmpty()
                is JsonObject -> {
                    el["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
                    el["content"]?.jsonPrimitive?.contentOrNull?.let { return it }
                    val runs = el["runs"] as? JsonArray
                    if (runs != null) {
                        buildString {
                            for (r in runs) {
                                val t = (r as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
                                if (t != null) append(t)
                            }
                        }
                    } else {
                        ""
                    }
                }
                else -> ""
            }
        }

        private fun bestThumb(thumbsEl: JsonElement?, videoId: String, targetWidth: Int = 360): String {
            val items: List<JsonObject> = when (thumbsEl) {
                is JsonObject -> {
                    val arr = (thumbsEl["thumbnails"] ?: thumbsEl["sources"]) as? JsonArray
                    arr?.mapNotNull { it as? JsonObject }.orEmpty()
                }
                is JsonArray -> thumbsEl.mapNotNull { it as? JsonObject }
                else -> emptyList()
            }
            val valid = items.filter { !it["url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
            if (valid.isNotEmpty()) {
                val above = valid.filter { (it["width"]?.jsonPrimitive?.intOrNull ?: 0) >= 240 }
                val chosen = if (above.isNotEmpty()) {
                    above.minByOrNull { kotlin.math.abs((it["width"]?.jsonPrimitive?.intOrNull ?: 0) - targetWidth) }
                } else {
                    valid.maxByOrNull { it["width"]?.jsonPrimitive?.intOrNull ?: 0 }
                }
                val rawUrl = chosen?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                if (rawUrl.isNotBlank()) {
                    return if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
                }
            }
            return if (videoId.length == 11) "https://i.ytimg.com/vi/$videoId/mqdefault.jpg" else ""
        }

        private fun walkRenderers(
            node: JsonElement,
            targetKeys: Set<String>,
            out: MutableList<Pair<String, JsonObject>>,
        ) {
            when (node) {
                is JsonObject -> {
                    for ((k, v) in node) {
                        if (k in targetKeys && v is JsonObject) {
                            out.add(k to v)
                        } else {
                            walkRenderers(v, targetKeys, out)
                        }
                    }
                }
                is JsonArray -> {
                    for (item in node) {
                        walkRenderers(item, targetKeys, out)
                    }
                }
                else -> Unit
            }
        }

        private fun parseVideoRenderer(data: JsonObject, isMusic: Boolean = false): VideoItem? {
            val vid = data["videoId"]?.jsonPrimitive?.contentOrNull ?: return null
            if (vid.length != 11) return null
            val title = extractText(data["title"]).trim()
            if (title.isEmpty()) return null

            val channel = extractText(data["ownerText"])
                .ifBlank { extractText(data["longBylineText"]) }
                .ifBlank { extractText(data["shortBylineText"]) }
                .trim()

            var durationText = extractText(data["lengthText"]).trim()
            if (durationText.isEmpty()) {
                val overlays = data["thumbnailOverlays"] as? JsonArray
                overlays?.forEach { ov ->
                    val tr = (ov as? JsonObject)?.get("thumbnailOverlayTimeStatusRenderer") as? JsonObject
                    val t = extractText(tr?.get("text")).trim()
                    if (t.isNotEmpty() && durationText.isEmpty()) durationText = t
                }
            }

            val viewsText = extractText(data["shortViewCountText"])
                .ifBlank { extractText(data["viewCountText"]) }
                .trim()
            val thumb = bestThumb(data["thumbnail"], vid)
            return VideoItem(
                videoId = vid,
                title = title,
                channel = channel,
                durationSec = YouTubeUrlParser.parseDurationText(durationText),
                durationText = durationText,
                viewsText = viewsText,
                thumbnailUrl = thumb,
                isMusic = isMusic,
                url = "https://www.youtube.com/watch?v=$vid",
            )
        }

        private fun parsePlaylistRenderer(data: JsonObject): VideoItem? {
            val plId = data["playlistId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (plId.isBlank()) return null
            val title = extractText(data["title"]).trim()
            if (title.isEmpty()) return null
            val channel = extractText(data["shortBylineText"])
                .ifBlank { extractText(data["longBylineText"]) }
                .trim()
                .ifBlank { "Playlist de YouTube" }
            val count = data["videoCount"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val countText = when {
                count.isNotEmpty() && count.all(Char::isDigit) -> "$count vídeos"
                count.isNotEmpty() -> count
                else -> "Playlist"
            }
            val thumbsArr = data["thumbnails"] as? JsonArray
            var thumb = if (thumbsArr != null && thumbsArr.isNotEmpty()) bestThumb(thumbsArr[0], "") else ""
            if (thumb.isBlank()) thumb = bestThumb(data["thumbnail"], "")

            return VideoItem(
                videoId = "pl_$plId",
                title = title,
                channel = channel,
                viewsText = countText,
                thumbnailUrl = thumb,
                url = "https://www.youtube.com/playlist?list=$plId",
                isPlaylist = true,
                playlistId = plId,
                videoCountText = countText,
            )
        }

        private fun parseLockupViewModel(
            data: JsonObject,
            isMusic: Boolean = false,
            allowPlaylists: Boolean = true,
        ): VideoItem? {
            val contentId = data["contentId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val contentType = data["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val meta = (data["metadata"] as? JsonObject)?.get("lockupMetadataViewModel") as? JsonObject ?: return null
            val title = extractText(meta["title"]).trim()
            if (contentId.isBlank() || title.isEmpty()) return null

            val rows = (((meta["metadata"] as? JsonObject)
                ?.get("contentMetadataViewModel") as? JsonObject)
                ?.get("metadataRows") as? JsonArray).orEmpty()

            fun rowText(idx: Int): String {
                val parts = (rows.getOrNull(idx) as? JsonObject)?.get("metadataParts") as? JsonArray
                val first = parts?.firstOrNull() as? JsonObject
                return extractText(first?.get("text")).trim()
            }

            if (contentType == "LOCKUP_CONTENT_TYPE_PLAYLIST") {
                if (!allowPlaylists) return null
                val channel = rowText(0).ifBlank { "Playlist" }
                val collThumb = ((((data["contentImage"] as? JsonObject)
                    ?.get("collectionThumbnailViewModel") as? JsonObject)
                    ?.get("primaryThumbnail") as? JsonObject)
                    ?.get("thumbnailViewModel") as? JsonObject)
                val thumb = bestThumb(collThumb?.get("image"), "")
                var countText = ""
                (collThumb?.get("overlays") as? JsonArray)?.forEach { ov ->
                    val badges = ((ov as? JsonObject)?.get("thumbnailOverlayBadgeViewModel") as? JsonObject)
                        ?.get("thumbnailBadges") as? JsonArray
                    badges?.forEach { b ->
                        val t = ((b as? JsonObject)?.get("thumbnailBadgeViewModel") as? JsonObject)
                            ?.get("text")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (t.isNotEmpty() && countText.isEmpty()) countText = t
                    }
                }
                return VideoItem(
                    videoId = "pl_$contentId",
                    title = title,
                    channel = channel,
                    viewsText = countText.ifBlank { "Playlist" },
                    thumbnailUrl = thumb,
                    url = "https://www.youtube.com/playlist?list=$contentId",
                    isPlaylist = true,
                    playlistId = contentId,
                    videoCountText = countText.ifBlank { "Playlist" },
                )
            }

            if (contentId.length != 11) return null
            if (contentType.isNotEmpty() && contentType != "LOCKUP_CONTENT_TYPE_VIDEO") return null

            val channel = rowText(0)
            val viewsText = rowText(1)
            val thumbVm = (data["contentImage"] as? JsonObject)?.get("thumbnailViewModel") as? JsonObject
            var durationText = ""
            (thumbVm?.get("overlays") as? JsonArray)?.forEach { ov ->
                val badges = ((ov as? JsonObject)?.get("thumbnailBottomOverlayViewModel") as? JsonObject)
                    ?.get("badges") as? JsonArray
                badges?.forEach { b ->
                    val t = ((b as? JsonObject)?.get("thumbnailBadgeViewModel") as? JsonObject)
                        ?.get("text")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (t.contains(':') && durationText.isEmpty()) durationText = t
                }
            }
            val thumb = bestThumb(thumbVm?.get("image"), contentId)
            return VideoItem(
                videoId = contentId,
                title = title,
                channel = channel,
                durationSec = YouTubeUrlParser.parseDurationText(durationText),
                durationText = durationText,
                viewsText = viewsText,
                thumbnailUrl = thumb,
                isMusic = isMusic,
                url = "https://www.youtube.com/watch?v=$contentId",
            )
        }

        private fun parseMusicListItem(data: JsonObject): VideoItem? {
            var vid = (data["playlistItemData"] as? JsonObject)?.get("videoId")?.jsonPrimitive?.contentOrNull
            if (vid.isNullOrBlank()) {
                vid = (((((data["overlay"] as? JsonObject)
                    ?.get("musicItemThumbnailOverlayRenderer") as? JsonObject)
                    ?.get("content") as? JsonObject)
                    ?.get("musicPlayButtonRenderer") as? JsonObject)
                    ?.get("playNavigationEndpoint") as? JsonObject)
                    ?.let { (it["watchEndpoint"] as? JsonObject)?.get("videoId")?.jsonPrimitive?.contentOrNull }
            }
            if (vid == null || vid.length != 11) return null

            val cols = data["flexColumns"] as? JsonArray ?: return null
            var title = ""
            var channel = ""
            var durationText = ""
            var viewsText = ""

            if (cols.isNotEmpty()) {
                val c0 = ((cols[0] as? JsonObject)?.get("musicResponsiveListItemFlexColumnRenderer") as? JsonObject)?.get("text")
                title = extractText(c0).trim()
            }
            if (cols.size > 1) {
                val c1 = ((cols[1] as? JsonObject)?.get("musicResponsiveListItemFlexColumnRenderer") as? JsonObject)
                    ?.get("text") as? JsonObject
                val runs = (c1?.get("runs") as? JsonArray).orEmpty()
                val parts = runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull?.trim() }
                    .filter { it.isNotEmpty() && it != "•" && it != "·" }
                for (part in parts) {
                    val lower = part.lowercase()
                    when {
                        part.contains(':') && part.split(':').all { it.all(Char::isDigit) && it.isNotEmpty() } ->
                            durationText = part
                        listOf("views", "plays", "vistas", "reproducciones").any { lower.contains(it) } ->
                            viewsText = part
                        channel.isEmpty() && lower !in setOf("song", "canción", "video", "vídeo") ->
                            channel = part
                    }
                }
            }
            if (title.isEmpty()) return null

            val thumb = bestThumb(
                ((data["thumbnail"] as? JsonObject)?.get("musicThumbnailRenderer") as? JsonObject)?.get("thumbnail"),
                vid,
                targetWidth = 240,
            )
            return VideoItem(
                videoId = vid,
                title = title,
                channel = channel,
                durationSec = YouTubeUrlParser.parseDurationText(durationText),
                durationText = durationText,
                viewsText = viewsText,
                thumbnailUrl = thumb,
                isMusic = true,
                url = "https://www.youtube.com/watch?v=$vid",
            )
        }
    }
}
