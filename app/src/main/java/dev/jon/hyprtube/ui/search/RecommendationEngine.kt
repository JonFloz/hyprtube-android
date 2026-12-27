package dev.jon.hyprtube.ui.search

import dev.jon.hyprtube.extractor.InnerTubeClient
import dev.jon.hyprtube.model.RecentSearch
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.storage.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class RecommendationFeed(
    val items: List<VideoItem> = emptyList(),
    val subtitle: String = "",
    val modeKey: String = SearchMode.ALL.key,
    val generatedAtMs: Long = 0L,
)

/**
 * Lightweight, Room-cached recommendation engine that tracks the user's latest searches (max 6),
 * continue-watching / online history (max 10), and recent music (max 10) to produce a fresh
 * 15-item recommendation feed:
 * - ~10 items directly tied to the user's recent topic / artist / video
 * - ~5 adjacent discovery items (similar artists in music, or related complementary subjects in video)
 */
class RecommendationEngine(
    private val innerTube: InnerTubeClient,
    private val libraryRepo: LibraryRepository,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Builds a compact deterministic signature for the current tracking inputs so recommendations
     * auto-refresh cleanly whenever the user performs a new search or plays new online content.
     */
    fun buildSeedSignature(
        mode: SearchMode,
        recentSearches: List<RecentSearch>,
        recentHistory: List<VideoItem>,
        musicItems: List<VideoItem>,
        offlineArtists: List<String>,
    ): String {
        val searchKey = recentSearches.take(4).joinToString("|") { it.query.trim().lowercase(Locale.ROOT) }
        val onlineHistKey = recentHistory.filter { !it.isLocal && !it.isPlaylist }.take(5).joinToString("|") { it.videoId }
        val musicKey = musicItems.filter { !it.isPlaylist }.take(4).joinToString("|") {
            if (!it.isLocal) it.videoId else it.channel.trim().lowercase(Locale.ROOT)
        }
        val fallbackKey = if (searchKey.isEmpty() && onlineHistKey.isEmpty()) {
            offlineArtists.take(2).joinToString("|") { it.trim().lowercase(Locale.ROOT) }
        } else {
            ""
        }
        return "${mode.key}::$searchKey::$onlineHistKey::$musicKey::$fallbackKey"
    }

    suspend fun loadCachedOnly(
        mode: SearchMode,
        signature: String,
    ): RecommendationFeed? = withContext(Dispatchers.IO) {
        val cacheKey = cacheKeyFor(mode, signature)
        val raw = libraryRepo.getCachedJson(cacheKey) ?: return@withContext null
        runCatching { json.decodeFromString(RecommendationFeed.serializer(), raw) }.getOrNull()
    }

    suspend fun loadRecommendations(
        mode: SearchMode,
        recentSearches: List<RecentSearch>,
        recentHistory: List<VideoItem>,
        musicItems: List<VideoItem>,
        offlineArtists: List<String> = emptyList(),
        forceRefresh: Boolean = false,
    ): RecommendationFeed = withContext(Dispatchers.IO) {
        val signature = buildSeedSignature(mode, recentSearches, recentHistory, musicItems, offlineArtists)
        val cacheKey = cacheKeyFor(mode, signature)

        if (!forceRefresh) {
            val cached = libraryRepo.getCachedJson(cacheKey)?.let { raw ->
                runCatching { json.decodeFromString(RecommendationFeed.serializer(), raw) }.getOrNull()
            }
            if (cached != null && cached.items.isNotEmpty()) {
                return@withContext cached
            }
        }

        val onlineHistory = recentHistory.filter { !it.isLocal && !it.isPlaylist && it.videoId.length == 11 }.take(10)
        val onlineMusic = musicItems.filter { !it.isLocal && !it.isPlaylist && it.videoId.length == 11 }.take(10)
        val localMusicArtists = musicItems
            .map { it.channel.trim() }
            .filter { it.isNotBlank() && !it.equals("Artista desconocido", ignoreCase = true) && !it.equals("Desconocido", ignoreCase = true) }
            .distinct()
            .take(5)
        val cleanOfflineArtists = (localMusicArtists + offlineArtists)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Artista desconocido", ignoreCase = true) && !it.equals("Desconocido", ignoreCase = true) }
            .distinct()

        // Pick primary & secondary seeds tailored to the active Explore filter tab
        val primaryQuery = when (mode) {
            SearchMode.MUSIC -> recentSearches.firstOrNull { it.mode == SearchMode.MUSIC }?.query
                ?: recentSearches.firstOrNull()?.query
                ?: cleanOfflineArtists.firstOrNull()
            SearchMode.VIDEO -> recentSearches.firstOrNull { it.mode == SearchMode.VIDEO || it.mode == SearchMode.ALL }?.query
                ?: recentSearches.firstOrNull()?.query
            SearchMode.PLAYLIST -> recentSearches.firstOrNull { it.mode == SearchMode.PLAYLIST }?.query
                ?: recentSearches.firstOrNull()?.query
                ?: cleanOfflineArtists.firstOrNull()
            SearchMode.ALL -> recentSearches.firstOrNull()?.query
                ?: cleanOfflineArtists.firstOrNull()
        }?.trim().orEmpty()

        val secondaryQuery = recentSearches
            .map { it.query.trim() }
            .firstOrNull { it.isNotBlank() && !it.equals(primaryQuery, ignoreCase = true) }
            ?: cleanOfflineArtists.firstOrNull { !it.equals(primaryQuery, ignoreCase = true) }
            ?: ""

        val primarySeedItem = when (mode) {
            SearchMode.MUSIC -> onlineMusic.firstOrNull() ?: onlineHistory.firstOrNull { it.isMusic } ?: onlineHistory.firstOrNull()
            SearchMode.VIDEO -> onlineHistory.firstOrNull { !it.isMusic } ?: onlineHistory.firstOrNull()
            SearchMode.PLAYLIST -> onlineHistory.firstOrNull() ?: onlineMusic.firstOrNull()
            SearchMode.ALL -> onlineHistory.firstOrNull() ?: onlineMusic.firstOrNull()
        }

        val secondarySeedItem = when (mode) {
            SearchMode.MUSIC -> onlineMusic.firstOrNull { it.videoId != primarySeedItem?.videoId }
                ?: onlineHistory.firstOrNull { it.videoId != primarySeedItem?.videoId }
            else -> onlineHistory.firstOrNull {
                it.videoId != primarySeedItem?.videoId &&
                    !it.channel.equals(primarySeedItem?.channel, ignoreCase = true)
            } ?: onlineHistory.firstOrNull { it.videoId != primarySeedItem?.videoId }
        }

        if (primaryQuery.isBlank() && primarySeedItem == null) {
            return@withContext RecommendationFeed(
                items = emptyList(),
                subtitle = "Busca un tema o artista para generar recomendaciones",
                modeKey = mode.key,
                generatedAtMs = System.currentTimeMillis(),
            )
        }

        val excludedIds = buildSet {
            onlineHistory.take(6).forEach { add(it.videoId) }
            if (primarySeedItem != null) add(primarySeedItem.videoId)
        }

        // Phase 1: Parallel direct topic fetch (target: 10 direct items)
        val (relatedFromPrimary, searchFromPrimary) = coroutineScope {
            val relDef = async {
                if (mode != SearchMode.PLAYLIST && primarySeedItem != null) {
                    runCatching {
                        innerTube.getRelated(
                            videoId = primarySeedItem.videoId,
                            limit = 14,
                            isMusic = mode == SearchMode.MUSIC || primarySeedItem.isMusic,
                        )
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            val searchDef = async {
                if (primaryQuery.isNotBlank()) {
                    runCatching {
                        innerTube.search(primaryQuery, mode = mode, limit = 14)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            relDef.await() to searchDef.await()
        }

        val seenIds = HashSet<String>(excludedIds)
        val directItems = ArrayList<VideoItem>(DIRECT_TARGET)
        val primaryChannels = HashSet<String>()
        primarySeedItem?.channel?.takeIf { it.isNotBlank() }?.let { primaryChannels.add(it.lowercase(Locale.ROOT)) }

        fun matchesMode(item: VideoItem): Boolean = when (mode) {
            SearchMode.PLAYLIST -> item.isPlaylist && item.playlistId.isNotBlank()
            else -> !item.isPlaylist && item.videoId.length == 11
        }

        // Interleave related & direct search so direct 10 reflect both active plays and latest search
        val maxDirectLen = maxOf(relatedFromPrimary.size, searchFromPrimary.size)
        for (i in 0 until maxDirectLen) {
            if (directItems.size >= DIRECT_TARGET) break
            relatedFromPrimary.getOrNull(i)?.let { item ->
                if (directItems.size < DIRECT_TARGET && matchesMode(item) && seenIds.add(item.videoId)) {
                    directItems.add(item)
                    item.channel.takeIf { it.isNotBlank() }?.let { primaryChannels.add(it.lowercase(Locale.ROOT)) }
                }
            }
            searchFromPrimary.getOrNull(i)?.let { item ->
                if (directItems.size < DIRECT_TARGET && matchesMode(item) && seenIds.add(item.videoId)) {
                    directItems.add(item)
                    item.channel.takeIf { it.isNotBlank() }?.let { primaryChannels.add(it.lowercase(Locale.ROOT)) }
                }
            }
        }

        // Phase 2: Adjacent discovery fetch (target: 5 items from similar artists / complementary topics)
        val hopSeed = secondarySeedItem
            ?: relatedFromPrimary.firstOrNull {
                !it.isPlaylist &&
                    it.videoId.length == 11 &&
                    it.channel.isNotBlank() &&
                    !it.channel.equals(primarySeedItem?.channel, ignoreCase = true)
            }

        val discoveryQuery = when {
            secondaryQuery.isNotBlank() -> secondaryQuery
            primaryQuery.isNotBlank() && mode == SearchMode.MUSIC -> "$primaryQuery artistas similares mix"
            primaryQuery.isNotBlank() && mode == SearchMode.PLAYLIST -> "$primaryQuery mix"
            primaryQuery.isNotBlank() -> "$primaryQuery temas relacionados"
            primarySeedItem != null && primarySeedItem.channel.isNotBlank() -> "${primarySeedItem.channel} mix"
            else -> ""
        }

        val (hopRelated, discoverySearch) = coroutineScope {
            val hopDef = async {
                if (mode != SearchMode.PLAYLIST && hopSeed != null) {
                    runCatching {
                        innerTube.getRelated(
                            videoId = hopSeed.videoId,
                            limit = 12,
                            isMusic = mode == SearchMode.MUSIC || hopSeed.isMusic,
                        )
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            val discDef = async {
                if (discoveryQuery.isNotBlank()) {
                    runCatching {
                        innerTube.search(discoveryQuery, mode = mode, limit = 10)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            hopDef.await() to discDef.await()
        }

        val discoveryItems = ArrayList<VideoItem>(DISCOVERY_TARGET)
        val discoveryCandidates = hopRelated + discoverySearch
        // First pass: prefer genuinely different artists/channels for discovery variety
        for (item in discoveryCandidates) {
            if (discoveryItems.size >= DISCOVERY_TARGET) break
            val ch = item.channel.trim().lowercase(Locale.ROOT)
            if (matchesMode(item) && (ch.isEmpty() || ch !in primaryChannels) && seenIds.add(item.videoId)) {
                discoveryItems.add(item)
            }
        }
        // Second pass: fill remaining discovery slots if needed so we reliably deliver 15 total
        if (discoveryItems.size < DISCOVERY_TARGET) {
            for (item in discoveryCandidates) {
                if (discoveryItems.size >= DISCOVERY_TARGET) break
                if (matchesMode(item) && seenIds.add(item.videoId)) {
                    discoveryItems.add(item)
                }
            }
        }

        // Combine in an organic 2-direct + 1-discovery rhythm up to TOTAL_TARGET (15)
        val combined = ArrayList<VideoItem>(TOTAL_TARGET)
        var dIdx = 0
        var aIdx = 0
        while (combined.size < TOTAL_TARGET && (dIdx < directItems.size || aIdx < discoveryItems.size)) {
            repeat(2) {
                if (dIdx < directItems.size && combined.size < TOTAL_TARGET) {
                    combined.add(directItems[dIdx++])
                }
            }
            if (aIdx < discoveryItems.size && combined.size < TOTAL_TARGET) {
                combined.add(discoveryItems[aIdx++])
            }
        }

        val subtitle = buildString {
            val parts = mutableListOf<String>()
            if (primaryQuery.isNotBlank()) parts.add("\"$primaryQuery\"")
            primarySeedItem?.channel?.takeIf { it.isNotBlank() && !it.equals(primaryQuery, ignoreCase = true) }?.let {
                parts.add(it)
            }
            if (parts.isNotEmpty()) {
                append("Basado en ${parts.take(2).joinToString(" y ")} · +descubrimiento")
            } else {
                append("Basado en tu actividad reciente")
            }
        }

        val feed = RecommendationFeed(
            items = combined.take(TOTAL_TARGET),
            subtitle = subtitle,
            modeKey = mode.key,
            generatedAtMs = System.currentTimeMillis(),
        )

        if (feed.items.isNotEmpty()) {
            runCatching {
                val encoded = json.encodeToString(RecommendationFeed.serializer(), feed)
                libraryRepo.putCachedJson(cacheKey, encoded, ttlMs = CACHE_TTL_MS)
            }
        }

        feed
    }

    private fun cacheKeyFor(mode: SearchMode, signature: String): String =
        "recs_v1:${mode.key}:${signature.hashCode()}"

    companion object {
        const val DIRECT_TARGET = 10
        const val DISCOVERY_TARGET = 5
        const val TOTAL_TARGET = 15
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
    }
}
