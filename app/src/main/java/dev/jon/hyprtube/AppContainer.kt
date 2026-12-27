package dev.jon.hyprtube

import android.content.Context
import dev.jon.hyprtube.download.DownloadCoordinator
import dev.jon.hyprtube.download.PlaylistImportBridge
import dev.jon.hyprtube.extractor.ApiCacheStore
import dev.jon.hyprtube.extractor.InnerTubeClient
import dev.jon.hyprtube.extractor.RateLimitException
import dev.jon.hyprtube.extractor.SponsorBlockClient
import dev.jon.hyprtube.extractor.SpotifyPlaylistFetcher
import dev.jon.hyprtube.extractor.StreamResolver
import dev.jon.hyprtube.extractor.YouTubeTrackMatcher
import dev.jon.hyprtube.local.LocalArtworkHelper
import dev.jon.hyprtube.local.LocalMediaRepository
import dev.jon.hyprtube.local.LocalMediaScanner
import dev.jon.hyprtube.model.OnlinePlaylist
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap
import dev.jon.hyprtube.player.PlayerController
import dev.jon.hyprtube.player.StoryboardManager
import dev.jon.hyprtube.storage.HyprTubeDatabase
import dev.jon.hyprtube.storage.LibraryRepository
import dev.jon.hyprtube.storage.SettingsStore
import dev.jon.hyprtube.ui.search.RecommendationEngine
import dev.jon.hyprtube.update.AppUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lightweight zero-reflection manual DI container (fast cold start, minimal APK size).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedFallbackUrl: String = ""

    val database: HyprTubeDatabase by lazy { HyprTubeDatabase.getInstance(appContext) }
    val settingsStore: SettingsStore by lazy { SettingsStore(appContext) }
    val libraryRepo: LibraryRepository by lazy { LibraryRepository(database, settingsStore) }

    private val roomApiCache: ApiCacheStore by lazy {
        object : ApiCacheStore {
            override suspend fun get(key: String): String? = libraryRepo.getCachedJson(key)
            override suspend fun put(key: String, payload: String, ttlMs: Long) =
                libraryRepo.putCachedJson(key, payload, ttlMs)
        }
    }

    val innerTube: InnerTubeClient by lazy {
        InnerTubeClient(persistentCache = roomApiCache)
    }

    val streamResolver: StreamResolver by lazy {
        StreamResolver(fallbackInstanceProvider = { cachedFallbackUrl })
    }

    val sponsorBlock: SponsorBlockClient by lazy { SponsorBlockClient() }
    val spotifyFetcher: SpotifyPlaylistFetcher by lazy { SpotifyPlaylistFetcher() }
    val storyboardManager: StoryboardManager by lazy { StoryboardManager() }
    val recommendationEngine: RecommendationEngine by lazy {
        RecommendationEngine(
            innerTube = innerTube,
            libraryRepo = libraryRepo,
        )
    }

    val downloadCoordinator: DownloadCoordinator by lazy {
        DownloadCoordinator(
            context = appContext,
            libraryRepo = libraryRepo,
            settingsStore = settingsStore,
        )
    }

    val localMediaRepo: LocalMediaRepository by lazy {
        LocalMediaRepository(
            context = appContext,
            settingsStore = settingsStore,
            libraryRepo = libraryRepo,
        )
    }

    val updateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            context = appContext,
            settingsStore = settingsStore,
        )
    }

    val playerController: PlayerController by lazy {
        PlayerController(
            context = appContext,
            libraryRepo = libraryRepo,
            settingsStore = settingsStore,
            innerTube = innerTube,
            streamResolver = streamResolver,
            sponsorBlock = sponsorBlock,
            storyboardManager = storyboardManager,
        )
    }

    private val resolvingOnlinePlaylists = ConcurrentHashMap.newKeySet<String>()

    /**
     * Politely resolves missing YouTube IDs & cover thumbnails for an Online Playlist in the
     * background (1 track at a time with 450ms spacing; stops immediately on HTTP 429) so every
     * track displays real cover art and plays instantly without "Streaming" placeholders.
     */
    fun resolveOnlinePlaylistMetadataInBackground(playlist: OnlinePlaylist, maxBatch: Int = 25) {
        val pending = playlist.items
            .filter { (!it.isResolved || it.thumbnailUrl.isBlank()) && !it.matchFailed }
            .take(maxBatch)
        if (pending.isEmpty()) return
        if (!resolvingOnlinePlaylists.add(playlist.id)) return

        appScope.launch {
            try {
                for (track in pending) {
                    val query = track.searchQuery.ifBlank {
                        if (track.artists.isNotBlank()) "${track.artists} - ${track.title}" else track.title
                    }
                    try {
                        val matched = YouTubeTrackMatcher.findBestMatch(
                            innerTube = innerTube,
                            query = query,
                            expectedDurationSec = track.durationSec,
                            expectedTitle = track.title,
                            expectedArtist = track.artists,
                        )
                        if (matched != null) {
                            libraryRepo.updateOnlineTrackMatch(
                                trackId = track.id,
                                resolvedVideoId = matched.videoId,
                                resolvedUrl = matched.normalizedUrl,
                                thumbnailUrl = matched.normalizedThumbnailUrl,
                            )
                        }
                    } catch (_: RateLimitException) {
                        // Respect rate limits immediately — stop background enrichment cleanly
                        break
                    } catch (_: Throwable) {
                        // Skip individual transient error; track still resolves lazily on tap
                    }
                    delay(450L)
                }
            } finally {
                resolvingOnlinePlaylists.remove(playlist.id)
            }
        }
    }

    init {
        appScope.launch {
            settingsStore.settingsFlow.collect { s ->
                cachedFallbackUrl = s.fallbackInstanceUrl
            }
        }
        appScope.launch {
            runCatching { libraryRepo.enforceExploreLimits() }
            runCatching {
                // Clean stale orphaned download scratch folders older than 2 hours to save storage
                val cutoff = System.currentTimeMillis() - 2L * 60L * 60L * 1000L
                appContext.cacheDir.listFiles { f -> f.isDirectory && f.name.startsWith("dl_tmp_") }
                    ?.filter { it.lastModified() < cutoff }
                    ?.forEach { it.deleteRecursively() }
            }
        }
        // Connect decoupled PlaylistImportWorker -> incremental RAM audio track + persisted embedded art + live offline queue
        PlaylistImportBridge.onTrackReady = { playlistId, item ->
            val mediaId = LocalMediaScanner.extractCanonicalMediaId(item.localUri) ?: -1L
            val enrichedItem = if (item.thumbnailUrl.isBlank() && mediaId > 0L) {
                item.copy(
                    thumbnailUrl = LocalArtworkHelper.buildAudioArtUri(
                        mediaId = mediaId,
                        contentUri = item.localUri,
                        albumId = item.albumId,
                        album = item.album,
                        title = item.title,
                    )
                )
            } else {
                item
            }
            if (enrichedItem.thumbnailUrl.isNotBlank() && playlistId.isNotBlank()) {
                appScope.launch {
                    runCatching {
                        libraryRepo.updateLocalPlaylistItemThumbnail(
                            playlistId = playlistId,
                            videoId = enrichedItem.videoId,
                            thumbnailUrl = enrichedItem.thumbnailUrl,
                        )
                    }
                }
            }
            localMediaRepo.registerImportedTrack(enrichedItem)
            playerController.appendToOfflinePlaylistQueueIfActive(playlistId, enrichedItem)
        }
        // Pre-warm NewPipeExtractor in background to cut first-video startup latency
        streamResolver.warmUp()
        // Initialize updater (cleans up old installed APKs & restores any pending downloaded APK)
        updateManager
    }
}
