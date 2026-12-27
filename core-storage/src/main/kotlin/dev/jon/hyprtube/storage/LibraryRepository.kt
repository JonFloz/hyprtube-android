package dev.jon.hyprtube.storage

import androidx.room.withTransaction
import dev.jon.hyprtube.model.BackupPayload
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.DownloadStatus
import dev.jon.hyprtube.model.DownloadTask
import dev.jon.hyprtube.model.ExternalPlaylist
import dev.jon.hyprtube.model.ImportJobStatus
import dev.jon.hyprtube.model.ImportTrackStatus
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.RecentSearch
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.StorageStats
import dev.jon.hyprtube.model.TrackFingerprint
import dev.jon.hyprtube.model.TrackFingerprintRecord
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.storage.entity.ApiCacheEntity
import dev.jon.hyprtube.storage.entity.AppStateEntity
import dev.jon.hyprtube.storage.entity.HistoryEntity
import dev.jon.hyprtube.storage.entity.LocalPlaylistEntity
import dev.jon.hyprtube.storage.entity.OnlinePlaylistEntity
import dev.jon.hyprtube.storage.entity.OnlinePlaylistItemEntity
import dev.jon.hyprtube.storage.entity.PlaylistImportJobEntity
import dev.jon.hyprtube.storage.entity.PlaylistImportTrackEntity
import dev.jon.hyprtube.storage.entity.RecentSearchEntity
import dev.jon.hyprtube.storage.entity.toEntity
import dev.jon.hyprtube.storage.entity.toFavoriteEntity
import dev.jon.hyprtube.storage.entity.toLocalPlaylistItemEntity
import dev.jon.hyprtube.storage.entity.toModel
import dev.jon.hyprtube.storage.entity.toQueueEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID

class LibraryRepository(
    private val db: HyprTubeDatabase,
    private val settingsStore: SettingsStore,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    val queueFlow: Flow<List<VideoItem>> =
        db.queueDao().observeAll().map { list -> list.map { it.toModel() } }

    val queueIndexFlow: Flow<Int> =
        db.appStateDao().observe("queue_index").map { it?.toIntOrNull() ?: -1 }

    val historyFlow: Flow<List<VideoItem>> =
        db.historyDao().observeRecent(25).map { list -> list.map { it.toModel() } }

    val continueWatchingFlow: Flow<List<VideoItem>> =
        historyFlow.map { items ->
            items.filter { item ->
                val dur = item.effectiveDurationSec
                item.lastPositionSec >= 5.0 && (dur <= 0 || item.lastPositionSec < dur * 0.92)
            }.take(10)
        }

    val favoritesFlow: Flow<List<VideoItem>> =
        db.favoriteDao().observeAll().map { list -> list.map { it.toModel() } }

    val favoriteIdsFlow: Flow<Set<String>> =
        db.favoriteDao().observeIds().map { it.toSet() }

    val recentSearchesFlow: Flow<List<RecentSearch>> =
        db.recentSearchDao().observeRecent(8).map { list -> list.map { it.toModel() } }

    val downloadsFlow: Flow<List<DownloadTask>> =
        db.downloadDao().observeAll(100).map { list -> list.map { it.toModel() } }

    val activeDownloadCountFlow: Flow<Int> =
        combine(
            db.downloadDao().observeActiveCount(),
            db.playlistImportDao().observeActiveJobsCount(),
        ) { dlActive, importActive -> dlActive + importActive }

    val playlistImportJobsFlow: Flow<List<PlaylistImportJob>> =
        db.playlistImportDao().observeJobs().map { list -> list.map { it.toModel() } }.distinctUntilChanged()

    val onlinePlaylistsFlow: Flow<List<OnlinePlaylist>> = combine(
        db.onlinePlaylistDao().observePlaylists(),
        db.onlinePlaylistDao().observeAllItems(),
    ) { playlists, allItems ->
        val grouped = allItems.groupBy { it.playlistId }
        playlists.map { pl ->
            OnlinePlaylist(
                id = pl.id,
                name = pl.name,
                source = pl.source,
                sourceId = pl.sourceId,
                coverUrl = pl.coverUrl,
                isTruncated = pl.isTruncated,
                items = grouped[pl.id].orEmpty().sortedBy { it.position }.map { it.toModel() },
                createdAtMs = pl.createdAtMs,
                updatedAtMs = pl.updatedAtMs,
            )
        }
    }.distinctUntilChanged()

    val localPlaylistsFlow: Flow<List<LocalPlaylist>> = combine(
        db.localPlaylistDao().observePlaylists(),
        db.localPlaylistDao().observeAllItems(),
    ) { playlists, allItems ->
        val grouped = allItems.groupBy { it.playlistId }
        playlists.map { pl ->
            LocalPlaylist(
                id = pl.id,
                name = pl.name,
                items = grouped[pl.id].orEmpty().sortedBy { it.position }.map { it.toModel() },
                createdAtMs = pl.createdAtMs,
                updatedAtMs = pl.updatedAtMs,
            )
        }
    }

    val statsFlow: Flow<StorageStats> = combine(
        db.historyDao().observeCount(),
        db.favoriteDao().observeCount(),
        db.queueDao().observeCount(),
        db.downloadDao().observeCount(),
        db.apiCacheDao().observeCount(),
    ) { h, f, q, d, c ->
        StorageStats(
            historyCount = h,
            favoritesCount = f,
            queueCount = q,
            downloadsCount = d,
            apiCacheCount = c,
        )
    }

    // --- Separated Queues (Offline Music "Playlist actual" vs Online + Local Videos "Cola de reproducción") ---

    data class PersistedQueueBucket(
        val items: List<VideoItem> = emptyList(),
        val currentIndex: Int = -1,
        val customMode: Boolean = false,
        val title: String = "",
        val playlistId: String = "",
    )

    data class PersistedDualQueues(
        val offlineMusic: PersistedQueueBucket = PersistedQueueBucket(),
        val mediaQueue: PersistedQueueBucket = PersistedQueueBucket(),
        val activeKind: dev.jon.hyprtube.model.QueueKind = dev.jon.hyprtube.model.QueueKind.MEDIA_QUEUE,
    )

    suspend fun saveQueueBucket(
        kind: dev.jon.hyprtube.model.QueueKind,
        items: List<VideoItem>,
        currentIndex: Int,
        customMode: Boolean = false,
        title: String = "",
        playlistId: String = "",
        activeKind: dev.jon.hyprtube.model.QueueKind? = null,
    ) {
        val entities = items.take(500).mapIndexed { idx, item -> item.toQueueEntity(idx, kind.key) }
        db.queueDao().replaceByType(kind.key, entities)
        db.appStateDao().set(AppStateEntity("queue_index_${kind.key}", currentIndex.toString()))
        db.appStateDao().set(AppStateEntity("queue_custom_${kind.key}", if (customMode) "1" else "0"))
        db.appStateDao().set(AppStateEntity("queue_title_${kind.key}", title))
        db.appStateDao().set(AppStateEntity("queue_playlist_id_${kind.key}", playlistId))
        if (activeKind != null) {
            db.appStateDao().set(AppStateEntity("active_queue_kind", activeKind.key))
        }
    }

    suspend fun loadDualQueues(): PersistedDualQueues {
        val offlineItems = db.queueDao().getByType(dev.jon.hyprtube.model.QueueKind.OFFLINE_MUSIC.key).map { it.toModel() }
        val offlineIdxRaw = db.appStateDao().get("queue_index_${dev.jon.hyprtube.model.QueueKind.OFFLINE_MUSIC.key}")?.toIntOrNull()
        val offlineIdx = if (offlineItems.isEmpty()) -1 else (offlineIdxRaw ?: 0).coerceIn(0, offlineItems.lastIndex)
        val offlineCustom = db.appStateDao().get("queue_custom_${dev.jon.hyprtube.model.QueueKind.OFFLINE_MUSIC.key}") == "1"
        val offlineTitle = db.appStateDao().get("queue_title_${dev.jon.hyprtube.model.QueueKind.OFFLINE_MUSIC.key}").orEmpty()
        val offlinePlaylistId = db.appStateDao().get("queue_playlist_id_${dev.jon.hyprtube.model.QueueKind.OFFLINE_MUSIC.key}").orEmpty()

        val mediaItems = db.queueDao().getByType(dev.jon.hyprtube.model.QueueKind.MEDIA_QUEUE.key).map { it.toModel() }
        val mediaIdxRaw = db.appStateDao().get("queue_index_${dev.jon.hyprtube.model.QueueKind.MEDIA_QUEUE.key}")?.toIntOrNull()
        val mediaIdx = if (mediaItems.isEmpty()) -1 else (mediaIdxRaw ?: 0).coerceIn(0, mediaItems.lastIndex)

        val savedKindKey = db.appStateDao().get("active_queue_kind")
        val activeKind = when {
            savedKindKey != null -> dev.jon.hyprtube.model.QueueKind.fromKey(savedKindKey)
            offlineItems.isNotEmpty() && mediaItems.isEmpty() -> dev.jon.hyprtube.model.QueueKind.OFFLINE_MUSIC
            else -> dev.jon.hyprtube.model.QueueKind.MEDIA_QUEUE
        }

        return PersistedDualQueues(
            offlineMusic = PersistedQueueBucket(
                items = offlineItems,
                currentIndex = offlineIdx,
                customMode = offlineCustom,
                title = offlineTitle,
                playlistId = offlinePlaylistId,
            ),
            mediaQueue = PersistedQueueBucket(
                items = mediaItems,
                currentIndex = mediaIdx,
            ),
            activeKind = activeKind,
        )
    }

    suspend fun saveQueue(items: List<VideoItem>, currentIndex: Int) {
        val kind = items.getOrNull(currentIndex)?.queueKind
            ?: items.firstOrNull()?.queueKind
            ?: dev.jon.hyprtube.model.QueueKind.MEDIA_QUEUE
        saveQueueBucket(kind = kind, items = items, currentIndex = currentIndex, activeKind = kind)
    }

    suspend fun loadQueue(): Pair<List<VideoItem>, Int> {
        val dual = loadDualQueues()
        val bucket = if (dual.activeKind == dev.jon.hyprtube.model.QueueKind.OFFLINE_MUSIC) {
            dual.offlineMusic
        } else {
            dual.mediaQueue
        }
        return bucket.items to bucket.currentIndex
    }

    // --- History ---

    suspend fun recordHistory(item: VideoItem, positionSec: Double = 0.0) {
        if (item.videoId.isBlank() || item.isPlaylist) return
        val existing = db.historyDao().getById(item.videoId)
        val entity = HistoryEntity(
            videoId = item.videoId,
            title = item.title,
            channel = item.channel.ifBlank { existing?.channel.orEmpty() },
            durationSec = item.effectiveDurationSec.takeIf { it > 0 } ?: (existing?.durationSec ?: 0),
            durationText = item.displayDuration.ifBlank { existing?.durationText.orEmpty() },
            viewsText = item.viewsText.ifBlank { existing?.viewsText.orEmpty() },
            thumbnailUrl = item.normalizedThumbnailUrl.ifBlank { existing?.thumbnailUrl.orEmpty() },
            isMusic = item.isMusic,
            url = item.normalizedUrl,
            playedAtMs = System.currentTimeMillis(),
            playCount = (existing?.playCount ?: 0) + 1,
            lastPositionSec = if (positionSec > 0.0) positionSec else (existing?.lastPositionSec ?: 0.0),
            isLocal = item.isLocal,
            isLocalVideo = item.isLocalVideo,
            localUri = item.localUri.ifBlank { existing?.localUri.orEmpty() },
            localPath = item.localPath.ifBlank { existing?.localPath.orEmpty() },
            album = item.album.ifBlank { existing?.album.orEmpty() },
            albumId = if (item.albumId > 0L) item.albumId else (existing?.albumId ?: -1L),
            folderPath = item.folderPath.ifBlank { existing?.folderPath.orEmpty() },
        )
        db.historyDao().upsert(entity)
        db.historyDao().prune(25)
    }

    suspend fun updateHistoryPosition(videoId: String, positionSec: Double) {
        if (videoId.isBlank()) return
        db.historyDao().updatePosition(videoId, positionSec.coerceAtLeast(0.0), System.currentTimeMillis())
    }

    suspend fun getResumePositionSec(videoId: String): Double {
        val row = db.historyDao().getById(videoId) ?: return 0.0
        val dur = row.durationSec
        if (row.lastPositionSec < 5.0) return 0.0
        if (dur > 0 && row.lastPositionSec > dur * 0.92) return 0.0
        return row.lastPositionSec
    }

    suspend fun removeHistoryItem(videoId: String) = db.historyDao().deleteById(videoId)

    suspend fun clearHistory() = db.historyDao().clearAll()

    suspend fun enforceExploreLimits() {
        db.recentSearchDao().prune(8)
        db.historyDao().prune(25)
        db.apiCacheDao().prune(48)
    }

    // --- Favorites ---

    suspend fun toggleFavorite(item: VideoItem): Boolean {
        val key = item.videoId.ifBlank { return false }
        return if (db.favoriteDao().isFavorite(key)) {
            db.favoriteDao().deleteById(key)
            false
        } else {
            db.favoriteDao().upsert(item.toFavoriteEntity())
            true
        }
    }

    suspend fun isFavorite(videoId: String): Boolean = db.favoriteDao().isFavorite(videoId)

    // --- Recent searches ---

    suspend fun addRecentSearch(query: String, mode: SearchMode) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        db.recentSearchDao().upsert(
            RecentSearchEntity(
                query = cleaned,
                mode = mode.key,
                usedAtMs = System.currentTimeMillis(),
            )
        )
        db.recentSearchDao().prune(8)
    }

    suspend fun deleteRecentSearch(query: String) = db.recentSearchDao().delete(query)

    suspend fun clearRecentSearches() = db.recentSearchDao().clearAll()

    // --- API cache (Room-backed TTL store) ---

    suspend fun getCachedJson(cacheKey: String): String? {
        val row = db.apiCacheDao().get(cacheKey) ?: return null
        val now = System.currentTimeMillis()
        if (row.expiresAtMs <= now) {
            db.apiCacheDao().delete(cacheKey)
            return null
        }
        return row.payload
    }

    suspend fun putCachedJson(cacheKey: String, payload: String, ttlMs: Long = 600_000L) {
        val now = System.currentTimeMillis()
        db.apiCacheDao().upsert(
            ApiCacheEntity(
                cacheKey = cacheKey,
                payload = payload,
                expiresAtMs = now + ttlMs,
                updatedAtMs = now,
            )
        )
        db.apiCacheDao().deleteExpired(now)
        db.apiCacheDao().prune(48)
    }

    suspend fun clearApiCache() = db.apiCacheDao().clearAll()

    // --- Downloads ---

    suspend fun saveDownloadTask(task: DownloadTask) = db.downloadDao().upsert(task.toEntity())

    suspend fun updateDownloadProgress(
        id: String,
        status: DownloadStatus,
        progress: Float,
        speed: String = "",
        eta: String = "",
        outputPath: String = "",
        contentUri: String = "",
        error: String = "",
    ) = db.downloadDao().updateProgress(
        id = id,
        status = status.key,
        progress = progress.coerceIn(0f, 100f),
        speed = speed,
        eta = eta,
        outputPath = outputPath,
        contentUri = contentUri,
        error = error,
    )

    suspend fun getDownloadTask(id: String): DownloadTask? = db.downloadDao().getById(id)?.toModel()

    suspend fun deleteDownloadTask(id: String) = db.downloadDao().deleteById(id)

    suspend fun clearFinishedDownloads() = db.downloadDao().clearFinished()

    // --- Custom Local Playlists ---

    suspend fun createLocalPlaylist(
        name: String,
        initialItems: List<VideoItem> = emptyList(),
    ): String {
        val cleanName = name.trim().ifBlank { "Mi playlist" }
        val now = System.currentTimeMillis()
        val id = "pl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        db.localPlaylistDao().upsertPlaylist(
            LocalPlaylistEntity(
                id = id,
                name = cleanName,
                createdAtMs = now,
                updatedAtMs = now,
            )
        )
        val distinct = initialItems.filter { it.isPlayable }.distinctBy { it.videoId }
        if (distinct.isNotEmpty()) {
            val entities = distinct.mapIndexed { idx, item ->
                item.toLocalPlaylistItemEntity(playlistId = id, position = idx, addedAtMs = now)
            }
            db.localPlaylistDao().insertItems(entities)
        }
        return id
    }

    suspend fun renameLocalPlaylist(playlistId: String, newName: String) {
        val cleaned = newName.trim()
        if (playlistId.isBlank() || cleaned.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.localPlaylistDao().renamePlaylist(playlistId, cleaned, now)
            db.playlistImportDao().renameJob(playlistId, cleaned, now)
        }
    }

    suspend fun upsertLocalPlaylistItemAtPosition(
        playlistId: String,
        item: VideoItem,
        position: Int,
    ) {
        if (playlistId.isBlank() || item.videoId.isBlank()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.localPlaylistDao().insertItems(
                listOf(item.toLocalPlaylistItemEntity(playlistId = playlistId, position = position, addedAtMs = now))
            )
            db.localPlaylistDao().touchPlaylist(playlistId, now)
        }
    }

    suspend fun updateLocalPlaylistItemThumbnail(
        playlistId: String,
        videoId: String,
        thumbnailUrl: String,
    ) {
        if (playlistId.isBlank() || videoId.isBlank() || thumbnailUrl.isBlank()) return
        db.localPlaylistDao().updateItemThumbnail(playlistId, videoId, thumbnailUrl)
    }

    suspend fun deleteLocalPlaylist(playlistId: String) {
        if (playlistId.isBlank()) return
        db.localPlaylistDao().deletePlaylist(playlistId)
    }

    suspend fun addItemsToLocalPlaylist(playlistId: String, items: List<VideoItem>): Int {
        if (playlistId.isBlank()) return 0
        val existing = db.localPlaylistDao().getItemsForPlaylist(playlistId)
        val existingIds = existing.mapTo(HashSet()) { it.videoId }
        var nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
        val now = System.currentTimeMillis()
        val toInsert = items
            .filter { it.isPlayable && existingIds.add(it.videoId) }
            .map { item -> item.toLocalPlaylistItemEntity(playlistId = playlistId, position = nextPos++, addedAtMs = now) }
        if (toInsert.isNotEmpty()) {
            db.localPlaylistDao().insertItems(toInsert)
            db.localPlaylistDao().touchPlaylist(playlistId, now)
        }
        return toInsert.size
    }

    suspend fun removeItemFromLocalPlaylist(playlistId: String, videoId: String) {
        if (playlistId.isBlank() || videoId.isBlank()) return
        db.localPlaylistDao().removeItem(playlistId, videoId)
        val remaining = db.localPlaylistDao().getItemsForPlaylist(playlistId)
        db.localPlaylistDao().reorderItems(
            playlistId = playlistId,
            orderedVideoIds = remaining.map { it.videoId },
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun reorderLocalPlaylistItems(playlistId: String, orderedVideoIds: List<String>) {
        if (playlistId.isBlank() || orderedVideoIds.isEmpty()) return
        db.localPlaylistDao().reorderItems(
            playlistId = playlistId,
            orderedVideoIds = orderedVideoIds,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    // --- Online Playlists (Streaming / Internet) ---

    fun observeOnlinePlaylistTracks(playlistId: String): Flow<List<OnlinePlaylistTrack>> =
        db.onlinePlaylistDao().observeItemsForPlaylist(playlistId).map { list -> list.map { it.toModel() } }

    suspend fun getOnlinePlaylist(playlistId: String): OnlinePlaylist? {
        val pl = db.onlinePlaylistDao().getPlaylistById(playlistId) ?: return null
        val items = db.onlinePlaylistDao().getItemsForPlaylist(playlistId).map { it.toModel() }
        return OnlinePlaylist(
            id = pl.id,
            name = pl.name,
            source = pl.source,
            sourceId = pl.sourceId,
            coverUrl = pl.coverUrl,
            isTruncated = pl.isTruncated,
            items = items,
            createdAtMs = pl.createdAtMs,
            updatedAtMs = pl.updatedAtMs,
        )
    }

    suspend fun createOnlinePlaylistFromExternal(
        external: ExternalPlaylist,
        customName: String = external.name,
        deduplicateInternal: Boolean = true,
    ): String {
        val now = System.currentTimeMillis()
        val id = "opl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val cleanName = customName.trim().ifBlank { external.name.ifBlank { "Playlist online" } }

        val seenKeys = HashSet<String>()
        val items = ArrayList<OnlinePlaylistItemEntity>(external.tracks.size)
        external.tracks.forEach { t ->
            val fp = TrackFingerprint.build(t.artists, t.title).fingerprint
            val dedupKey = t.spotifyTrackId.takeIf { it.isNotBlank() } ?: fp
            if (deduplicateInternal && dedupKey.isNotBlank() && !seenKeys.add(dedupKey)) {
                return@forEach
            }
            items.add(
                OnlinePlaylistItemEntity(
                    id = "otk_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    playlistId = id,
                    position = items.size,
                    spotifyTrackId = t.spotifyTrackId,
                    title = t.title,
                    artists = t.artists,
                    album = t.album,
                    durationSec = t.durationSec,
                    fingerprint = fp,
                    searchQuery = t.buildSearchQuery(),
                    thumbnailUrl = if (external.source == "spotify_album") external.coverUrl else "",
                    addedAtMs = now,
                )
            )
        }

        db.withTransaction {
            db.onlinePlaylistDao().upsertPlaylist(
                OnlinePlaylistEntity(
                    id = id,
                    name = cleanName,
                    source = external.source,
                    sourceId = external.sourceId,
                    coverUrl = external.coverUrl,
                    isTruncated = external.isTruncated,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
            )
            if (items.isNotEmpty()) {
                db.onlinePlaylistDao().insertItems(items)
            }
        }
        return id
    }

    suspend fun createOnlinePlaylistFromVideoItems(
        name: String,
        items: List<VideoItem>,
        source: String = "manual",
    ): String {
        val now = System.currentTimeMillis()
        val id = "opl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val cleanName = name.trim().ifBlank { "Mi playlist online" }
        val entities = items.filter { !it.isPlaylist }.mapIndexed { idx, item ->
            val fp = TrackFingerprint.build(item.channel, item.title).fingerprint
            val resolvedVid = if (!item.isLocal && item.videoId.length == 11) item.videoId else ""
            val query = item.matchQuery.ifBlank {
                if (TrackFingerprint.isGenericArtist(item.channel)) item.title
                else "${item.channel} - ${item.title}"
            }
            OnlinePlaylistItemEntity(
                id = "otk_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                playlistId = id,
                position = idx,
                title = item.title,
                artists = item.channel,
                album = item.album,
                durationSec = item.effectiveDurationSec,
                fingerprint = fp,
                searchQuery = query,
                resolvedVideoId = resolvedVid,
                resolvedUrl = if (resolvedVid.length == 11) "https://www.youtube.com/watch?v=$resolvedVid" else "",
                thumbnailUrl = if (!item.isLocal) item.normalizedThumbnailUrl else "",
                addedAtMs = now,
            )
        }
        db.withTransaction {
            db.onlinePlaylistDao().upsertPlaylist(
                OnlinePlaylistEntity(
                    id = id,
                    name = cleanName,
                    source = source,
                    coverUrl = entities.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty(),
                    createdAtMs = now,
                    updatedAtMs = now,
                )
            )
            if (entities.isNotEmpty()) db.onlinePlaylistDao().insertItems(entities)
        }
        return id
    }

    suspend fun addVideoItemsToOnlinePlaylist(playlistId: String, items: List<VideoItem>): Int {
        if (playlistId.isBlank()) return 0
        val existing = db.onlinePlaylistDao().getItemsForPlaylist(playlistId)
        val existingVids = existing.mapNotNull { it.resolvedVideoId.takeIf { v -> v.length == 11 } }.toHashSet()
        var nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
        val now = System.currentTimeMillis()
        val toInsert = items.filter { !it.isPlaylist }.mapNotNull { item ->
            val resolvedVid = if (!item.isLocal && item.videoId.length == 11) item.videoId else ""
            if (resolvedVid.isNotBlank() && !existingVids.add(resolvedVid)) return@mapNotNull null
            val fp = TrackFingerprint.build(item.channel, item.title).fingerprint
            val query = item.matchQuery.ifBlank {
                if (TrackFingerprint.isGenericArtist(item.channel)) item.title
                else "${item.channel} - ${item.title}"
            }
            OnlinePlaylistItemEntity(
                id = "otk_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                playlistId = playlistId,
                position = nextPos++,
                title = item.title,
                artists = item.channel,
                album = item.album,
                durationSec = item.effectiveDurationSec,
                fingerprint = fp,
                searchQuery = query,
                resolvedVideoId = resolvedVid,
                resolvedUrl = if (resolvedVid.length == 11) "https://www.youtube.com/watch?v=$resolvedVid" else "",
                thumbnailUrl = if (!item.isLocal) item.normalizedThumbnailUrl else "",
                addedAtMs = now,
            )
        }
        if (toInsert.isNotEmpty()) {
            db.withTransaction {
                db.onlinePlaylistDao().insertItems(toInsert)
                db.onlinePlaylistDao().touchPlaylist(playlistId, now)
            }
        }
        return toInsert.size
    }

    suspend fun renameOnlinePlaylist(playlistId: String, newName: String) {
        val cleaned = newName.trim()
        if (playlistId.isBlank() || cleaned.isEmpty()) return
        db.onlinePlaylistDao().renamePlaylist(playlistId, cleaned, System.currentTimeMillis())
    }

    suspend fun deleteOnlinePlaylist(playlistId: String) {
        if (playlistId.isBlank()) return
        db.onlinePlaylistDao().deletePlaylist(playlistId)
    }

    suspend fun removeTrackFromOnlinePlaylist(playlistId: String, trackId: String) {
        if (playlistId.isBlank() || trackId.isBlank()) return
        db.withTransaction {
            db.onlinePlaylistDao().deleteTrack(trackId)
            val remaining = db.onlinePlaylistDao().getItemsForPlaylist(playlistId)
            db.onlinePlaylistDao().reorderItems(
                playlistId = playlistId,
                orderedTrackIds = remaining.map { it.id },
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    suspend fun reorderOnlinePlaylistItems(playlistId: String, orderedTrackIds: List<String>) {
        if (playlistId.isBlank() || orderedTrackIds.isEmpty()) return
        db.onlinePlaylistDao().reorderItems(playlistId, orderedTrackIds, System.currentTimeMillis())
    }

    suspend fun updateOnlineTrackMatch(
        trackId: String,
        resolvedVideoId: String,
        resolvedUrl: String,
        thumbnailUrl: String,
    ) {
        if (trackId.isBlank() || resolvedVideoId.length != 11) return
        db.onlinePlaylistDao().updateResolvedMatch(trackId, resolvedVideoId, resolvedUrl, thumbnailUrl)
    }

    suspend fun markOnlineTrackMatchFailed(trackId: String, error: String) {
        if (trackId.isBlank()) return
        db.onlinePlaylistDao().markMatchFailed(trackId, error.take(140))
    }

    // --- Playlist Import Jobs & Fingerprints (Offline Progressive Import) ---

    fun observeImportJob(playlistId: String): Flow<PlaylistImportJob?> =
        db.playlistImportDao().observeJob(playlistId).map { it?.toModel() }

    fun observeImportTracks(playlistId: String): Flow<List<PlaylistImportTrack>> =
        db.playlistImportDao().observeTracksForPlaylist(playlistId).map { list -> list.map { it.toModel() } }

    suspend fun getImportJob(playlistId: String): PlaylistImportJob? =
        db.playlistImportDao().getJob(playlistId)?.toModel()

    suspend fun getImportTracks(playlistId: String): List<PlaylistImportTrack> =
        db.playlistImportDao().getTracksForPlaylist(playlistId).map { it.toModel() }

    suspend fun getImportTrack(trackId: String): PlaylistImportTrack? =
        db.playlistImportDao().getTrackById(trackId)?.toModel()

    suspend fun getNextPendingImportTrack(): PlaylistImportTrack? =
        db.playlistImportDao().getNextPendingTrack()?.toModel()

    suspend fun hasActiveImportJobs(): Boolean =
        db.playlistImportDao().getActiveJobsCount() > 0

    suspend fun resetStuckInProgressImportTracks() =
        db.playlistImportDao().resetStuckInProgressTracks()

    suspend fun updateImportJobStatus(
        playlistId: String,
        status: ImportJobStatus,
        pauseReason: String = "",
        consecutiveRateLimits: Int = 0,
    ) = db.playlistImportDao().updateJobStatus(
        playlistId = playlistId,
        status = status.key,
        pauseReason = pauseReason,
        consecutiveRateLimits = consecutiveRateLimits,
        updatedAtMs = System.currentTimeMillis(),
    )

    suspend fun updateImportTrackProgress(
        trackId: String,
        status: ImportTrackStatus,
        progress: Float,
        speed: String = "",
        eta: String = "",
        errorMessage: String = "",
    ) = db.playlistImportDao().updateTrackProgress(
        trackId = trackId,
        status = status.key,
        progress = progress.coerceIn(0f, 100f),
        speed = speed,
        eta = eta,
        errorMessage = errorMessage,
        updatedAtMs = System.currentTimeMillis(),
    )

    suspend fun updateImportTrackMatch(
        trackId: String,
        resolvedVideoId: String,
        resolvedUrl: String,
        thumbnailUrl: String,
    ) = db.playlistImportDao().updateTrackMatch(
        trackId = trackId,
        resolvedVideoId = resolvedVideoId,
        resolvedUrl = resolvedUrl,
        thumbnailUrl = thumbnailUrl,
    )

    suspend fun markImportTrackReadyAndAddToPlaylist(
        playlistId: String,
        trackId: String,
        position: Int,
        status: ImportTrackStatus,
        offlineItem: VideoItem,
        resolvedVideoId: String = "",
        resolvedUrl: String = "",
        thumbnailUrl: String = "",
        fingerprintRecord: TrackFingerprintRecord? = null,
    ): PlaylistImportJob? {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            db.localPlaylistDao().insertItems(
                listOf(offlineItem.toLocalPlaylistItemEntity(playlistId = playlistId, position = position, addedAtMs = now))
            )
            db.localPlaylistDao().touchPlaylist(playlistId, now)
            db.playlistImportDao().markTrackReady(
                trackId = trackId,
                status = status.key,
                localItemVideoId = offlineItem.videoId,
                localUri = offlineItem.localUri,
                localPath = offlineItem.localPath,
                resolvedVideoId = resolvedVideoId,
                resolvedUrl = resolvedUrl,
                thumbnailUrl = thumbnailUrl,
                updatedAtMs = now,
            )
            if (fingerprintRecord != null) {
                db.trackFingerprintDao().upsert(fingerprintRecord.toEntity())
            }
            db.playlistImportDao().recalculateJobCounters(playlistId, now)?.toModel()
        }
    }

    suspend fun recalculateImportJobCounters(playlistId: String): PlaylistImportJob? =
        db.playlistImportDao().recalculateJobCounters(playlistId)?.toModel()

    suspend fun prioritizeImportTrack(trackId: String): PlaylistImportTrack? {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val track = db.playlistImportDao().getTrackById(trackId) ?: return@withTransaction null
            db.playlistImportDao().prioritizeTrack(trackId, now)
            val job = db.playlistImportDao().getJob(track.playlistId)
            if (job != null && job.status in setOf("paused", "completed", "completed_with_errors", "cancelled")) {
                db.playlistImportDao().updateJobStatus(track.playlistId, ImportJobStatus.QUEUED.key, "", 0, now)
            }
            db.playlistImportDao().recalculateJobCounters(track.playlistId, now)
            db.playlistImportDao().getTrackById(trackId)?.toModel()
        }
    }

    suspend fun setManualMatchForImportTrack(
        trackId: String,
        resolvedVideoId: String,
        resolvedUrl: String,
        thumbnailUrl: String,
    ): PlaylistImportTrack? {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val track = db.playlistImportDao().getTrackById(trackId) ?: return@withTransaction null
            db.playlistImportDao().setManualMatchAndRequeue(trackId, resolvedVideoId, resolvedUrl, thumbnailUrl, now)
            db.playlistImportDao().updateJobStatus(track.playlistId, ImportJobStatus.QUEUED.key, "", 0, now)
            db.playlistImportDao().recalculateJobCounters(track.playlistId, now)
            db.playlistImportDao().getTrackById(trackId)?.toModel()
        }
    }

    suspend fun retryFailedImportTracks(playlistId: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.playlistImportDao().retryFailedOrCancelledForPlaylist(playlistId, now)
            db.playlistImportDao().updateJobStatus(playlistId, ImportJobStatus.QUEUED.key, "", 0, now)
            db.playlistImportDao().recalculateJobCounters(playlistId, now)
        }
    }

    suspend fun cancelImportJob(playlistId: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.playlistImportDao().cancelPendingTracksForPlaylist(playlistId, now)
            db.playlistImportDao().updateJobStatus(playlistId, ImportJobStatus.CANCELLED.key, "", 0, now)
            db.playlistImportDao().recalculateJobCounters(playlistId, now)
        }
    }

    suspend fun deleteImportJobAndTracks(playlistId: String) {
        db.playlistImportDao().deleteJobAndTracks(playlistId)
    }

    suspend fun clearFinishedImportJobs() {
        db.playlistImportDao().clearFinishedJobsAndTracks()
    }

    suspend fun removeImportTrack(trackId: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val track = db.playlistImportDao().getTrackById(trackId) ?: return@withTransaction
            db.playlistImportDao().deleteTrack(trackId)
            if (track.localItemVideoId.isNotBlank()) {
                db.localPlaylistDao().removeItem(track.playlistId, track.localItemVideoId)
            }
            db.playlistImportDao().recalculateJobCounters(track.playlistId, now)
        }
    }

    suspend fun createPlaylistImportTransaction(
        playlistName: String,
        source: String,
        sourceId: String,
        mode: DownloadMode,
        quality: String,
        isTruncated: Boolean,
        tracks: List<PlaylistImportTrack>,
        preLinkedItems: List<Pair<Int, VideoItem>>,
        removeOnlinePlaylistId: String? = null,
    ): String {
        val now = System.currentTimeMillis()
        val playlistId = "pl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val linkedCount = tracks.count { it.status == ImportTrackStatus.LINKED_EXISTING }
        val pendingCount = tracks.count { it.status == ImportTrackStatus.PENDING }
        val initialStatus = if (pendingCount > 0) ImportJobStatus.QUEUED else ImportJobStatus.COMPLETED

        val finalTracks = tracks.map { it.copy(playlistId = playlistId, updatedAtMs = now).toEntity() }
        val localItems = preLinkedItems.map { (pos, item) ->
            item.toLocalPlaylistItemEntity(playlistId = playlistId, position = pos, addedAtMs = now)
        }

        db.withTransaction {
            db.localPlaylistDao().upsertPlaylist(
                LocalPlaylistEntity(
                    id = playlistId,
                    name = playlistName.trim().ifBlank { "Playlist importada" },
                    createdAtMs = now,
                    updatedAtMs = now,
                )
            )
            if (localItems.isNotEmpty()) {
                db.localPlaylistDao().insertItems(localItems)
            }
            db.playlistImportDao().upsertJob(
                PlaylistImportJobEntity(
                    playlistId = playlistId,
                    name = playlistName.trim().ifBlank { "Playlist importada" },
                    source = source,
                    sourceId = sourceId,
                    mode = mode.key,
                    quality = quality,
                    status = initialStatus.key,
                    totalCount = finalTracks.size,
                    completedCount = 0,
                    linkedExistingCount = linkedCount,
                    failedCount = 0,
                    cancelledCount = 0,
                    isTruncated = isTruncated,
                    pauseReason = "",
                    consecutiveRateLimits = 0,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
            )
            if (finalTracks.isNotEmpty()) {
                db.playlistImportDao().upsertTracks(finalTracks)
            }
            if (!removeOnlinePlaylistId.isNullOrBlank()) {
                db.onlinePlaylistDao().deletePlaylist(removeOnlinePlaylistId)
            }
        }
        return playlistId
    }

    /**
     * Converts an Offline playlist (imported or manually created) into an Online playlist.
     * NEVER deletes physical audio files on disk.
     */
    suspend fun convertOfflineToOnlineTransaction(
        localPlaylistId: String,
        keepOfflineCopy: Boolean = false,
    ): String? {
        val now = System.currentTimeMillis()
        val allLocalPlaylists = db.localPlaylistDao().getPlaylists()
        val localPl = allLocalPlaylists.firstOrNull { it.id == localPlaylistId } ?: return null
        val importJob = db.playlistImportDao().getJob(localPlaylistId)
        val importTracks = db.playlistImportDao().getTracksForPlaylist(localPlaylistId)
        val localItems = db.localPlaylistDao().getItemsForPlaylist(localPlaylistId)

        val onlineId = "opl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val onlineItems = ArrayList<OnlinePlaylistItemEntity>()

        if (importTracks.isNotEmpty()) {
            // Preserve ALL tracks including PENDING / FAILED in original Spotify/CSV order
            val usedLocalIds = HashSet<String>()
            importTracks.sortedBy { it.position }.forEach { t ->
                if (t.localItemVideoId.isNotBlank()) usedLocalIds.add(t.localItemVideoId)
                val fpHit = if (t.resolvedVideoId.length != 11 && t.localItemVideoId.isNotBlank()) {
                    db.trackFingerprintDao().findByLocalItemVideoId(t.localItemVideoId)
                } else {
                    null
                }
                val resolvedVid = t.resolvedVideoId.takeIf { it.length == 11 }
                    ?: fpHit?.videoId?.takeIf { it.length == 11 }.orEmpty()
                val resolvedUrl = t.resolvedUrl.ifBlank {
                    if (resolvedVid.length == 11) "https://www.youtube.com/watch?v=$resolvedVid" else ""
                }
                val thumb = t.thumbnailUrl.ifBlank {
                    if (resolvedVid.length == 11) "https://i.ytimg.com/vi/$resolvedVid/hqdefault.jpg" else ""
                }
                onlineItems.add(
                    OnlinePlaylistItemEntity(
                        id = "otk_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        playlistId = onlineId,
                        position = onlineItems.size,
                        spotifyTrackId = t.spotifyTrackId,
                        title = t.title,
                        artists = t.artists,
                        album = t.album,
                        durationSec = t.durationSec,
                        fingerprint = t.fingerprint.ifBlank { TrackFingerprint.buildFingerprint(t.artists, t.title) },
                        searchQuery = t.searchQuery.ifBlank {
                            if (t.artists.isNotBlank()) "${t.artists} - ${t.title}" else t.title
                        },
                        resolvedVideoId = resolvedVid,
                        resolvedUrl = resolvedUrl,
                        thumbnailUrl = thumb,
                        addedAtMs = now,
                    )
                )
            }
            // Also append any manually added local tracks not in import_tracks
            localItems.filter { it.videoId !in usedLocalIds }.forEach { li ->
                onlineItems.add(buildOnlineItemFromLocal(onlineId, onlineItems.size, li.toModel(), now))
            }
        } else {
            // Manually created Offline playlist
            localItems.sortedBy { it.position }.forEach { li ->
                onlineItems.add(buildOnlineItemFromLocal(onlineId, onlineItems.size, li.toModel(), now))
            }
        }

        val coverUrl = onlineItems.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty()

        db.withTransaction {
            db.onlinePlaylistDao().upsertPlaylist(
                OnlinePlaylistEntity(
                    id = onlineId,
                    name = localPl.name,
                    source = importJob?.source ?: "manual",
                    sourceId = importJob?.sourceId.orEmpty(),
                    coverUrl = coverUrl,
                    isTruncated = importJob?.isTruncated ?: false,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
            )
            if (onlineItems.isNotEmpty()) {
                db.onlinePlaylistDao().insertItems(onlineItems)
            }
            if (!keepOfflineCopy) {
                db.playlistImportDao().deleteJobAndTracks(localPlaylistId)
                db.localPlaylistDao().deletePlaylist(localPlaylistId)
            }
        }
        return onlineId
    }

    private suspend fun buildOnlineItemFromLocal(
        onlinePlaylistId: String,
        position: Int,
        item: VideoItem,
        nowMs: Long,
    ): OnlinePlaylistItemEntity {
        val parts = TrackFingerprint.build(item.channel, item.title)
        val fpRecord = db.trackFingerprintDao().findByLocalItemVideoId(item.videoId)
            ?: db.trackFingerprintDao().findByFingerprint(parts.fingerprint)
                .firstOrNull { TrackFingerprint.isDurationCompatible(it.durationSec, item.effectiveDurationSec) }
        val resolvedVid = fpRecord?.videoId?.takeIf { it.length == 11 }
            ?: item.videoId.takeIf { !item.isLocal && it.length == 11 }.orEmpty()
        val artist = if (TrackFingerprint.isGenericArtist(item.channel)) "" else item.channel.trim()
        val query = if (artist.isNotBlank()) "$artist - ${item.title}" else item.title
        return OnlinePlaylistItemEntity(
            id = "otk_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            playlistId = onlinePlaylistId,
            position = position,
            spotifyTrackId = fpRecord?.spotifyTrackId.orEmpty(),
            title = item.title,
            artists = artist,
            album = item.album,
            durationSec = item.effectiveDurationSec,
            fingerprint = parts.fingerprint,
            searchQuery = query,
            resolvedVideoId = resolvedVid,
            resolvedUrl = if (resolvedVid.length == 11) "https://www.youtube.com/watch?v=$resolvedVid" else "",
            thumbnailUrl = if (resolvedVid.length == 11) "https://i.ytimg.com/vi/$resolvedVid/hqdefault.jpg" else "",
            addedAtMs = nowMs,
        )
    }

    // --- Track Fingerprints (Deduplication Index) ---

    suspend fun getAllTrackFingerprints(): List<TrackFingerprintRecord> =
        db.trackFingerprintDao().getAll().map { it.toModel() }

    suspend fun getAllFingerprintLocalItemVideoIds(): Set<String> =
        db.trackFingerprintDao().getAllLocalItemVideoIds().toHashSet()

    suspend fun findFingerprintsByKey(fingerprint: String): List<TrackFingerprintRecord> =
        db.trackFingerprintDao().findByFingerprint(fingerprint).map { it.toModel() }

    suspend fun findFingerprintsByVideoId(videoId: String): List<TrackFingerprintRecord> =
        db.trackFingerprintDao().findByVideoId(videoId).map { it.toModel() }

    suspend fun findFingerprintsBySpotifyTrackId(spotifyTrackId: String): List<TrackFingerprintRecord> =
        db.trackFingerprintDao().findBySpotifyTrackId(spotifyTrackId).map { it.toModel() }

    suspend fun upsertTrackFingerprint(record: TrackFingerprintRecord) =
        db.trackFingerprintDao().upsert(record.toEntity())

    suspend fun upsertTrackFingerprints(records: List<TrackFingerprintRecord>) {
        if (records.isEmpty()) return
        db.withTransaction {
            db.trackFingerprintDao().upsertAll(records.map { it.toEntity() })
        }
    }

    suspend fun deleteTrackFingerprint(id: String) =
        db.trackFingerprintDao().deleteById(id)

    // --- Backup Export / Import (JSON, great for migrating Infinix <-> Samsung) ---

    suspend fun exportBackupJson(): String {
        val playlists = db.localPlaylistDao().getPlaylists().map { pl ->
            LocalPlaylist(
                id = pl.id,
                name = pl.name,
                items = db.localPlaylistDao().getItemsForPlaylist(pl.id).map { it.toModel() },
                createdAtMs = pl.createdAtMs,
                updatedAtMs = pl.updatedAtMs,
            )
        }
        val onlinePls = db.onlinePlaylistDao().getPlaylists().map { pl ->
            OnlinePlaylist(
                id = pl.id,
                name = pl.name,
                source = pl.source,
                sourceId = pl.sourceId,
                coverUrl = pl.coverUrl,
                isTruncated = pl.isTruncated,
                items = db.onlinePlaylistDao().getItemsForPlaylist(pl.id).map { it.toModel() },
                createdAtMs = pl.createdAtMs,
                updatedAtMs = pl.updatedAtMs,
            )
        }
        val payload = BackupPayload(
            schemaVersion = 3,
            settings = settingsStore.getSnapshot(),
            favorites = db.favoriteDao().getAll().map { it.toModel() },
            history = db.historyDao().getRecent(200).map { it.toModel() },
            recentSearches = db.recentSearchDao().getRecent(16).map { it.toModel() },
            localPlaylists = playlists,
            onlinePlaylists = onlinePls,
        )
        return json.encodeToString(BackupPayload.serializer(), payload)
    }

    suspend fun importBackupJson(rawJson: String): Int {
        val payload = json.decodeFromString(BackupPayload.serializer(), rawJson)
        settingsStore.saveAll(payload.settings)
        var imported = 0
        payload.favorites.forEach { item ->
            db.favoriteDao().upsert(item.toFavoriteEntity())
            imported++
        }
        payload.history.forEach { item ->
            recordHistory(item, positionSec = item.lastPositionSec)
            imported++
        }
        payload.recentSearches.forEach { rs ->
            addRecentSearch(rs.query, rs.mode)
        }
        payload.localPlaylists.forEach { pl ->
            db.localPlaylistDao().upsertPlaylist(
                LocalPlaylistEntity(
                    id = pl.id,
                    name = pl.name,
                    createdAtMs = pl.createdAtMs,
                    updatedAtMs = pl.updatedAtMs,
                )
            )
            val items = pl.items.mapIndexed { idx, item ->
                item.toLocalPlaylistItemEntity(playlistId = pl.id, position = idx)
            }
            if (items.isNotEmpty()) db.localPlaylistDao().insertItems(items)
            imported++
        }
        payload.onlinePlaylists.forEach { pl ->
            db.onlinePlaylistDao().upsertPlaylist(
                OnlinePlaylistEntity(
                    id = pl.id,
                    name = pl.name,
                    source = pl.source,
                    sourceId = pl.sourceId,
                    coverUrl = pl.coverUrl,
                    isTruncated = pl.isTruncated,
                    createdAtMs = pl.createdAtMs,
                    updatedAtMs = pl.updatedAtMs,
                )
            )
            val items = pl.items.mapIndexed { idx, item ->
                item.copy(playlistId = pl.id, position = idx).toEntity()
            }
            if (items.isNotEmpty()) db.onlinePlaylistDao().insertItems(items)
            imported++
        }
        return imported
    }
}
