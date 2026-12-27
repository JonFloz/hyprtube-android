package dev.jon.hyprtube.local

import android.content.Context
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.DownloadStatus
import dev.jon.hyprtube.model.DownloadTask
import dev.jon.hyprtube.model.LocalFolderInfo
import dev.jon.hyprtube.model.LocalSortDirection
import dev.jon.hyprtube.model.LocalSortField
import dev.jon.hyprtube.model.TrackFingerprint
import dev.jon.hyprtube.model.TrackFingerprintRecord
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.storage.LibraryRepository
import dev.jon.hyprtube.storage.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LocalMediaState(
    val isScanning: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val hasVideoPermission: Boolean = false,
    val audioTracks: List<VideoItem> = emptyList(),
    val appVideos: List<VideoItem> = emptyList(),
    val folders: List<LocalFolderInfo> = emptyList(),
    val totalRawAudioCount: Int = 0,
    val lastScannedAtMs: Long = 0L,
)

/**
 * Coordinates MediaStore scanning, real-time filter updates (min duration, WhatsApp voice-note
 * exclusion, per-folder toggles), and automatic refresh when HyprTube downloads complete.
 */
class LocalMediaRepository(
    context: Context,
    private val settingsStore: SettingsStore,
    private val libraryRepo: LibraryRepository,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanMutex = Mutex()
    private var prewarmJob: Job? = null

    @Volatile
    private var cachedRawAudio: List<RawAudioEntry> = emptyList()

    @Volatile
    private var latestSettings: AppSettings = AppSettings()

    @Volatile
    private var latestDownloads: List<DownloadTask> = emptyList()

    private val _state = MutableStateFlow(
        LocalMediaState(
            hasAudioPermission = LocalMediaScanner.hasAudioPermission(appContext),
            hasVideoPermission = LocalMediaScanner.hasVideoPermission(appContext),
        )
    )
    val state: StateFlow<LocalMediaState> = _state.asStateFlow()

    init {
        // Re-apply audio folder & duration filters instantaneously whenever scanner settings change
        scope.launch {
            settingsStore.settingsFlow
                .map { s ->
                    ScanFilterKey(
                        minDurationSec = s.localMinDurationSec,
                        excludeVoiceNotes = s.localExcludeVoiceNotes,
                        excludedFolders = s.localExcludedFolders,
                        forceIncludedFolders = s.localForceIncludedFolders,
                        sortField = s.localSortField,
                        sortDirection = s.localSortDirection,
                    ) to s
                }
                .distinctUntilChanged { a, b -> a.first == b.first }
                .collect { (_, settings) ->
                    latestSettings = settings
                    if (cachedRawAudio.isNotEmpty()) {
                        applyFiltersToState(settings)
                    } else if (LocalMediaScanner.hasAudioPermission(appContext)) {
                        scanNow(triggerSystemRescan = false)
                    }
                }
        }

        // Refresh offline lists automatically when a download finishes
        scope.launch {
            libraryRepo.downloadsFlow.collect { tasks ->
                val prevCompleted = latestDownloads.count { it.status == DownloadStatus.COMPLETED }
                val newCompleted = tasks.count { it.status == DownloadStatus.COMPLETED }
                latestDownloads = tasks
                if (newCompleted != prevCompleted || _state.value.lastScannedAtMs == 0L) {
                    refreshVideosOnly(tasks)
                    if (newCompleted > prevCompleted && LocalMediaScanner.hasAudioPermission(appContext)) {
                        scanNow(triggerSystemRescan = false)
                    }
                }
            }
        }
    }

    fun refreshPermissionState() {
        val hasAudio = LocalMediaScanner.hasAudioPermission(appContext)
        val hasVideo = LocalMediaScanner.hasVideoPermission(appContext)
        val prevAudio = _state.value.hasAudioPermission
        val prevVideo = _state.value.hasVideoPermission
        _state.update { it.copy(hasAudioPermission = hasAudio, hasVideoPermission = hasVideo) }
        if ((hasAudio && !prevAudio) || (hasVideo && !prevVideo)) {
            scanNow(triggerSystemRescan = false)
        }
    }

    fun scanNow(triggerSystemRescan: Boolean = true) {
        scope.launch {
            scanMutex.withLock {
                val hasAudio = LocalMediaScanner.hasAudioPermission(appContext)
                val hasVideo = LocalMediaScanner.hasVideoPermission(appContext)
                _state.update {
                    it.copy(
                        isScanning = true,
                        hasAudioPermission = hasAudio,
                        hasVideoPermission = hasVideo,
                    )
                }
                if (triggerSystemRescan && (hasAudio || hasVideo)) {
                    LocalMediaScanner.triggerSystemMediaScan(appContext)
                }
                val settings = runCatching { settingsStore.getSnapshot() }.getOrElse { latestSettings }
                latestSettings = settings

                val rawAudio = if (hasAudio) {
                    LocalMediaScanner.queryRawAudio(appContext)
                } else {
                    emptyList()
                }
                cachedRawAudio = rawAudio
                val filtered = LocalMediaScanner.applyAudioFilters(rawAudio, settings)
                val videos = LocalMediaScanner.scanHyprTubeVideos(appContext, latestDownloads)

                _state.update {
                    it.copy(
                        isScanning = false,
                        hasAudioPermission = hasAudio,
                        hasVideoPermission = hasVideo,
                        audioTracks = filtered.tracks,
                        appVideos = videos,
                        folders = filtered.folders,
                        totalRawAudioCount = filtered.totalRawCount,
                        lastScannedAtMs = System.currentTimeMillis(),
                    )
                }
                scheduleBackgroundThumbWarmup(filtered.tracks + videos)
                syncScannedAudioToFingerprintIndex(filtered.tracks)
            }
        }
    }

    /**
     * Incrementally adds a freshly imported playlist audio track into BOTH `cachedRawAudio` and
     * RAM `audioTracks` (immediately sorted by the user's active sort setting!) without triggering
     * a full MediaStore scan. Updating `cachedRawAudio` ensures changing sort order or folder
     * filters never drops newly downloaded tracks.
     */
    fun registerImportedTrack(item: VideoItem) {
        if (!item.isOfflineAudio || item.localUri.isBlank()) return
        val nowSec = System.currentTimeMillis() / 1000L
        val mediaId = LocalMediaScanner.extractCanonicalMediaId(item.localUri) ?: -1L
        val artUri = if (item.thumbnailUrl.isNotBlank()) {
            item.thumbnailUrl
        } else if (mediaId > 0L) {
            LocalArtworkHelper.buildAudioArtUri(
                mediaId = mediaId,
                contentUri = item.localUri,
                albumId = item.albumId,
                album = item.album,
                title = item.title,
            )
        } else {
            ""
        }
        val dateAdded = item.dateAddedSec.takeIf { it > 0L } ?: nowSec
        val dateModified = item.dateModifiedSec.takeIf { it > 0L } ?: nowSec
        val folderPath = item.folderPath.ifBlank { "Music/HyprTube" }
        val enriched = item.copy(
            thumbnailUrl = artUri,
            folderPath = folderPath,
            dateAddedSec = dateAdded,
            dateModifiedSec = dateModified,
        )

        // Keep cachedRawAudio synchronized so future re-sorts / filter changes never lose this track
        if (mediaId > 0L && cachedRawAudio.none { it.mediaId == mediaId || it.contentUri == enriched.localUri }) {
            val rawEntry = RawAudioEntry(
                mediaId = mediaId,
                contentUri = enriched.localUri,
                title = enriched.title,
                artist = enriched.channel,
                album = enriched.album,
                albumId = enriched.albumId,
                durationMs = enriched.effectiveDurationSec * 1000L,
                sizeBytes = 1024L,
                displayName = enriched.localPath.substringAfterLast('/').ifBlank { "${enriched.title}.mp3" },
                folderPath = folderPath,
                filePath = enriched.localPath,
                dateAddedSec = dateAdded,
                dateModifiedSec = dateModified,
                isRingtoneOrSystem = false,
            )
            cachedRawAudio = cachedRawAudio + rawEntry
        }

        val settings = latestSettings
        _state.update { cur ->
            if (cur.audioTracks.any { it.videoId == enriched.videoId || (it.localUri.isNotBlank() && it.localUri == enriched.localUri) }) {
                cur
            } else {
                val sorted = LocalMediaScanner.sortLocalItems(
                    cur.audioTracks + enriched,
                    settings.localSortField,
                    settings.localSortDirection,
                )
                cur.copy(
                    audioTracks = sorted,
                    totalRawAudioCount = maxOf(cur.totalRawAudioCount + 1, cachedRawAudio.size),
                )
            }
        }
    }

    private fun syncScannedAudioToFingerprintIndex(tracks: List<VideoItem>) {
        if (tracks.isEmpty()) return
        scope.launch {
            runCatching {
                val existingIds = libraryRepo.getAllFingerprintLocalItemVideoIds().toMutableSet()
                val now = System.currentTimeMillis()
                val missing = ArrayList<TrackFingerprintRecord>()
                for (item in tracks) {
                    if (!item.isOfflineAudio || item.localUri.isBlank() || item.videoId in existingIds) continue
                    val parts = TrackFingerprint.build(item.channel, item.title)
                    if (parts.titleNorm.isBlank()) continue
                    val mediaId = LocalMediaScanner.extractCanonicalMediaId(item.localUri) ?: -1L
                    missing.add(
                        TrackFingerprintRecord(
                            id = "fp_local_${item.videoId}",
                            fingerprint = parts.fingerprint,
                            artistNorm = parts.artistNorm,
                            titleNorm = parts.titleNorm,
                            editionKey = parts.editionKey,
                            mediaStoreId = mediaId,
                            localItemVideoId = item.videoId,
                            contentUri = item.localUri,
                            localPath = item.localPath,
                            durationSec = item.effectiveDurationSec,
                            title = item.title,
                            artist = item.channel,
                            album = item.album,
                            updatedAtMs = now,
                        )
                    )
                    existingIds.add(item.videoId)
                }
                if (missing.isNotEmpty()) {
                    libraryRepo.upsertTrackFingerprints(missing)
                }
            }
        }
    }

    /**
     * Politely pre-warms compact 160x160 disk thumbnails & `.none` negative markers on a single
     * background thread with tiny breathers between cold files so scrolling 300+ songs stays 60fps.
     */
    private fun scheduleBackgroundThumbWarmup(items: List<VideoItem>) {
        prewarmJob?.cancel()
        if (items.isEmpty()) return
        val uris = items.mapNotNull { it.normalizedThumbnailUrl.takeIf { u -> u.startsWith(LocalArtworkHelper.SCHEME) } }
        if (uris.isEmpty()) return
        prewarmJob = scope.launch(LocalArtworkHelper.prewarmDispatcher) {
            // 0. Precompute fast hashes off main thread so UI lookups are pure O(1) map hits
            LocalArtworkHelper.precomputeHashes(uris)

            // 1. Immediately warm Section 0 + Section 1 (first 64 songs) into Tier-0 RAM cache
            val pageSize = LocalArtworkHelper.SECTION_SIZE
            val initialWindow = uris.take(pageSize * 2)
            runCatching {
                LocalArtworkHelper.preloadSectionIntoRam(
                    context = appContext,
                    artUris = initialWindow,
                    allowColdExtract = true,
                )
            }

            // 2. Politely hydrate remaining already-cached sections into RAM (32 songs at a time)
            //    so fast flings across 300+ songs hit RAM 100% of the time with zero disk IO
            delay(250L)
            var idx = initialWindow.size
            while (idx < uris.size && isActive) {
                while (LocalArtworkHelper.isUserScrolling && isActive) {
                    delay(120L)
                }
                val end = (idx + pageSize).coerceAtMost(uris.size)
                runCatching {
                    LocalArtworkHelper.preloadSectionIntoRam(
                        context = appContext,
                        artUris = uris.subList(idx, end),
                        allowColdExtract = false,
                    )
                }
                idx = end
                delay(24L)
            }

            // 3. Finally extract any remaining cold disk misses slowly in background
            for (i in initialWindow.size until uris.size) {
                if (!isActive) break
                while (LocalArtworkHelper.isUserScrolling && isActive) {
                    delay(140L)
                }
                val extractedCold = runCatching {
                    LocalArtworkHelper.prewarmDiskThumb(appContext, uris[i])
                }.getOrDefault(false)
                if (extractedCold) {
                    delay(16L)
                }
            }
        }
    }

    private suspend fun refreshVideosOnly(tasks: List<DownloadTask>) {
        val hasVideo = LocalMediaScanner.hasVideoPermission(appContext)
        val videos = LocalMediaScanner.scanHyprTubeVideos(appContext, tasks)
        _state.update {
            it.copy(
                hasVideoPermission = hasVideo,
                appVideos = videos,
            )
        }
    }

    private fun applyFiltersToState(settings: AppSettings) {
        val filtered = LocalMediaScanner.applyAudioFilters(cachedRawAudio, settings)
        _state.update {
            it.copy(
                audioTracks = filtered.tracks,
                folders = filtered.folders,
                totalRawAudioCount = filtered.totalRawCount,
            )
        }
    }

    private data class ScanFilterKey(
        val minDurationSec: Int,
        val excludeVoiceNotes: Boolean,
        val excludedFolders: List<String>,
        val forceIncludedFolders: List<String>,
        val sortField: LocalSortField,
        val sortDirection: LocalSortDirection,
    )
}
