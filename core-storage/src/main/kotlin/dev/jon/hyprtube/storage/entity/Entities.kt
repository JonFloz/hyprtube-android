package dev.jon.hyprtube.storage.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.DownloadStatus
import dev.jon.hyprtube.model.DownloadTask
import dev.jon.hyprtube.model.ImportJobStatus
import dev.jon.hyprtube.model.ImportTrackStatus
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.RecentSearch
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.TrackFingerprintRecord
import dev.jon.hyprtube.model.VideoItem

@Entity(tableName = "app_state")
data class AppStateEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Entity(
    tableName = "queue_items",
    primaryKeys = ["queueType", "position"],
    indices = [Index(value = ["queueType", "position"])],
)
data class QueueItemEntity(
    val queueType: String = "media",
    val position: Int,
    val videoId: String,
    val title: String,
    val channel: String = "",
    val durationSec: Int = 0,
    val durationText: String = "",
    val viewsText: String = "",
    val thumbnailUrl: String = "",
    val isMusic: Boolean = false,
    val url: String = "",
    val isLocal: Boolean = false,
    val isLocalVideo: Boolean = false,
    val localUri: String = "",
    val localPath: String = "",
    val album: String = "",
    val albumId: Long = -1L,
    val folderPath: String = "",
)

@Entity(
    tableName = "history",
    indices = [Index(value = ["playedAtMs"])],
)
data class HistoryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channel: String = "",
    val durationSec: Int = 0,
    val durationText: String = "",
    val viewsText: String = "",
    val thumbnailUrl: String = "",
    val isMusic: Boolean = false,
    val url: String = "",
    val playedAtMs: Long,
    val playCount: Int = 1,
    val lastPositionSec: Double = 0.0,
    val isLocal: Boolean = false,
    val isLocalVideo: Boolean = false,
    val localUri: String = "",
    val localPath: String = "",
    val album: String = "",
    val albumId: Long = -1L,
    val folderPath: String = "",
)

@Entity(
    tableName = "favorites",
    indices = [Index(value = ["addedAtMs"])],
)
data class FavoriteEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channel: String = "",
    val durationSec: Int = 0,
    val durationText: String = "",
    val viewsText: String = "",
    val thumbnailUrl: String = "",
    val isMusic: Boolean = false,
    val url: String = "",
    val isPlaylist: Boolean = false,
    val playlistId: String = "",
    val videoCountText: String = "",
    val addedAtMs: Long,
    val isLocal: Boolean = false,
    val isLocalVideo: Boolean = false,
    val localUri: String = "",
    val localPath: String = "",
    val album: String = "",
    val albumId: Long = -1L,
    val folderPath: String = "",
)

@Entity(
    tableName = "recent_searches",
    indices = [Index(value = ["usedAtMs"])],
)
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val mode: String = "all",
    val usedAtMs: Long,
)

@Entity(
    tableName = "api_cache",
    indices = [Index(value = ["updatedAtMs"])],
)
data class ApiCacheEntity(
    @PrimaryKey val cacheKey: String,
    val payload: String,
    val expiresAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "downloads",
    indices = [Index(value = ["createdAtMs"])],
)
data class DownloadEntity(
    @PrimaryKey val id: String,
    val videoId: String = "",
    val title: String,
    val channel: String = "",
    val thumbnailUrl: String = "",
    val url: String,
    val mode: String,
    val quality: String,
    val outputDir: String = "",
    val progress: Float = 0f,
    val speed: String = "",
    val eta: String = "",
    val status: String,
    val outputPath: String = "",
    val contentUri: String = "",
    val error: String = "",
    val createdAtMs: Long,
)

@Entity(
    tableName = "local_playlists",
    indices = [Index(value = ["updatedAtMs"])],
)
data class LocalPlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "local_playlist_items",
    primaryKeys = ["playlistId", "videoId"],
    indices = [Index(value = ["playlistId", "position"])],
)
data class LocalPlaylistItemEntity(
    val playlistId: String,
    val videoId: String,
    val position: Int,
    val title: String,
    val channel: String = "",
    val album: String = "",
    val albumId: Long = -1L,
    val durationSec: Int = 0,
    val durationText: String = "",
    val thumbnailUrl: String = "",
    val isMusic: Boolean = true,
    val isLocal: Boolean = true,
    val isLocalVideo: Boolean = false,
    val localUri: String = "",
    val localPath: String = "",
    val folderPath: String = "",
    val url: String = "",
    val addedAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "online_playlists",
    indices = [Index(value = ["updatedAtMs"])],
)
data class OnlinePlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val source: String = "manual",
    val sourceId: String = "",
    val coverUrl: String = "",
    val isTruncated: Boolean = false,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "online_playlist_items",
    indices = [
        Index(value = ["playlistId", "position"]),
        Index(value = ["resolvedVideoId"]),
        Index(value = ["fingerprint"]),
    ],
)
data class OnlinePlaylistItemEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val position: Int,
    val spotifyTrackId: String = "",
    val title: String,
    val artists: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val fingerprint: String = "",
    val searchQuery: String = "",
    val resolvedVideoId: String = "",
    val resolvedUrl: String = "",
    val thumbnailUrl: String = "",
    val matchFailed: Boolean = false,
    val matchError: String = "",
    val addedAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_import_jobs",
    indices = [Index(value = ["status", "updatedAtMs"])],
)
data class PlaylistImportJobEntity(
    @PrimaryKey val playlistId: String,
    val name: String,
    val source: String = "spotify_playlist",
    val sourceId: String = "",
    val mode: String = "mp3",
    val quality: String = "192k",
    val status: String = "queued",
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val linkedExistingCount: Int = 0,
    val failedCount: Int = 0,
    val cancelledCount: Int = 0,
    val isTruncated: Boolean = false,
    val pauseReason: String = "",
    val consecutiveRateLimits: Int = 0,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "playlist_import_tracks",
    indices = [
        Index(value = ["playlistId", "position"]),
        Index(value = ["status", "priority", "position"]),
        Index(value = ["resolvedVideoId"]),
        Index(value = ["fingerprint"]),
    ],
)
data class PlaylistImportTrackEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val position: Int,
    val spotifyTrackId: String = "",
    val title: String,
    val artists: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val fingerprint: String = "",
    val searchQuery: String = "",
    val status: String = "pending",
    val progress: Float = 0f,
    val speed: String = "",
    val eta: String = "",
    val priority: Long = 0L,
    val attemptCount: Int = 0,
    val resolvedVideoId: String = "",
    val resolvedUrl: String = "",
    val thumbnailUrl: String = "",
    val localItemVideoId: String = "",
    val localUri: String = "",
    val localPath: String = "",
    val errorMessage: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "track_fingerprints",
    indices = [
        Index(value = ["fingerprint"]),
        Index(value = ["videoId"]),
        Index(value = ["spotifyTrackId"]),
        Index(value = ["mediaStoreId"]),
    ],
)
data class TrackFingerprintEntity(
    @PrimaryKey val id: String,
    val fingerprint: String,
    val artistNorm: String,
    val titleNorm: String,
    val editionKey: String,
    val videoId: String = "",
    val spotifyTrackId: String = "",
    val mediaStoreId: Long = -1L,
    val localItemVideoId: String = "",
    val contentUri: String = "",
    val localPath: String = "",
    val durationSec: Int = 0,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

fun QueueItemEntity.toModel(): VideoItem = VideoItem(
    videoId = videoId,
    title = title,
    channel = channel,
    durationSec = durationSec,
    durationText = durationText,
    viewsText = viewsText,
    thumbnailUrl = thumbnailUrl,
    isMusic = isMusic,
    url = url,
    isLocal = isLocal,
    isLocalVideo = isLocalVideo,
    localUri = localUri,
    localPath = localPath,
    album = album,
    albumId = albumId,
    folderPath = folderPath,
)

fun VideoItem.toQueueEntity(position: Int, queueType: String = "media"): QueueItemEntity = QueueItemEntity(
    queueType = queueType,
    position = position,
    videoId = videoId,
    title = title,
    channel = channel,
    durationSec = effectiveDurationSec,
    durationText = displayDuration,
    viewsText = viewsText,
    thumbnailUrl = normalizedThumbnailUrl,
    isMusic = isMusic,
    url = normalizedUrl,
    isLocal = isLocal,
    isLocalVideo = isLocalVideo,
    localUri = localUri,
    localPath = localPath,
    album = album,
    albumId = albumId,
    folderPath = folderPath,
)

fun HistoryEntity.toModel(): VideoItem = VideoItem(
    videoId = videoId,
    title = title,
    channel = channel,
    durationSec = durationSec,
    durationText = durationText,
    viewsText = viewsText,
    thumbnailUrl = thumbnailUrl,
    isMusic = isMusic,
    url = url,
    lastPositionSec = lastPositionSec,
    playCount = playCount,
    isLocal = isLocal,
    isLocalVideo = isLocalVideo,
    localUri = localUri,
    localPath = localPath,
    album = album,
    albumId = albumId,
    folderPath = folderPath,
)

fun FavoriteEntity.toModel(): VideoItem = VideoItem(
    videoId = videoId,
    title = title,
    channel = channel,
    durationSec = durationSec,
    durationText = durationText,
    viewsText = viewsText,
    thumbnailUrl = thumbnailUrl,
    isMusic = isMusic,
    url = url,
    isPlaylist = isPlaylist,
    playlistId = playlistId,
    videoCountText = videoCountText,
    isLocal = isLocal,
    isLocalVideo = isLocalVideo,
    localUri = localUri,
    localPath = localPath,
    album = album,
    albumId = albumId,
    folderPath = folderPath,
)

fun VideoItem.toFavoriteEntity(addedAtMs: Long = System.currentTimeMillis()): FavoriteEntity =
    FavoriteEntity(
        videoId = videoId,
        title = title,
        channel = channel,
        durationSec = effectiveDurationSec,
        durationText = displayDuration,
        viewsText = viewsText,
        thumbnailUrl = normalizedThumbnailUrl,
        isMusic = isMusic,
        url = normalizedUrl,
        isPlaylist = isPlaylist,
        playlistId = playlistId,
        videoCountText = videoCountText,
        addedAtMs = addedAtMs,
        isLocal = isLocal,
        isLocalVideo = isLocalVideo,
        localUri = localUri,
        localPath = localPath,
        album = album,
        albumId = albumId,
        folderPath = folderPath,
    )

fun LocalPlaylistItemEntity.toModel(): VideoItem = VideoItem(
    videoId = videoId,
    title = title,
    channel = channel,
    durationSec = durationSec,
    durationText = durationText,
    thumbnailUrl = thumbnailUrl,
    isMusic = isMusic,
    url = url,
    isLocal = isLocal,
    isLocalVideo = isLocalVideo,
    localUri = localUri,
    localPath = localPath,
    album = album,
    albumId = albumId,
    folderPath = folderPath,
)

fun VideoItem.toLocalPlaylistItemEntity(
    playlistId: String,
    position: Int,
    addedAtMs: Long = System.currentTimeMillis(),
): LocalPlaylistItemEntity = LocalPlaylistItemEntity(
    playlistId = playlistId,
    videoId = videoId,
    position = position,
    title = title,
    channel = channel,
    album = album,
    albumId = albumId,
    durationSec = effectiveDurationSec,
    durationText = displayDuration,
    thumbnailUrl = normalizedThumbnailUrl,
    isMusic = isMusic,
    isLocal = isLocal,
    isLocalVideo = isLocalVideo,
    localUri = localUri,
    localPath = localPath,
    folderPath = folderPath,
    url = normalizedUrl,
    addedAtMs = addedAtMs,
)

fun RecentSearchEntity.toModel(): RecentSearch = RecentSearch(
    query = query,
    mode = SearchMode.fromKey(mode),
    usedAtMs = usedAtMs,
)

fun DownloadEntity.toModel(): DownloadTask = DownloadTask(
    id = id,
    videoId = videoId,
    title = title,
    channel = channel,
    thumbnailUrl = thumbnailUrl,
    url = url,
    mode = DownloadMode.fromKey(mode),
    quality = quality,
    outputDir = outputDir,
    progress = progress,
    speed = speed,
    eta = eta,
    status = DownloadStatus.fromKey(status),
    outputPath = outputPath,
    contentUri = contentUri,
    error = error,
    createdAtMs = createdAtMs,
)

fun DownloadTask.toEntity(): DownloadEntity = DownloadEntity(
    id = id,
    videoId = videoId,
    title = title,
    channel = channel,
    thumbnailUrl = thumbnailUrl,
    url = url,
    mode = mode.key,
    quality = quality,
    outputDir = outputDir,
    progress = progress,
    speed = speed,
    eta = eta,
    status = status.key,
    outputPath = outputPath,
    contentUri = contentUri,
    error = error,
    createdAtMs = createdAtMs,
)

fun OnlinePlaylistItemEntity.toModel(): OnlinePlaylistTrack = OnlinePlaylistTrack(
    id = id,
    playlistId = playlistId,
    position = position,
    spotifyTrackId = spotifyTrackId,
    title = title,
    artists = artists,
    album = album,
    durationSec = durationSec,
    fingerprint = fingerprint,
    searchQuery = searchQuery,
    resolvedVideoId = resolvedVideoId,
    resolvedUrl = resolvedUrl,
    thumbnailUrl = thumbnailUrl,
    matchFailed = matchFailed,
    matchError = matchError,
    addedAtMs = addedAtMs,
)

fun OnlinePlaylistTrack.toEntity(): OnlinePlaylistItemEntity = OnlinePlaylistItemEntity(
    id = id,
    playlistId = playlistId,
    position = position,
    spotifyTrackId = spotifyTrackId,
    title = title,
    artists = artists,
    album = album,
    durationSec = durationSec,
    fingerprint = fingerprint,
    searchQuery = searchQuery,
    resolvedVideoId = resolvedVideoId,
    resolvedUrl = resolvedUrl,
    thumbnailUrl = thumbnailUrl,
    matchFailed = matchFailed,
    matchError = matchError,
    addedAtMs = addedAtMs,
)

fun PlaylistImportJobEntity.toModel(): PlaylistImportJob = PlaylistImportJob(
    playlistId = playlistId,
    name = name,
    source = source,
    sourceId = sourceId,
    mode = DownloadMode.fromKey(mode),
    quality = quality,
    status = ImportJobStatus.fromKey(status),
    totalCount = totalCount,
    completedCount = completedCount,
    linkedExistingCount = linkedExistingCount,
    failedCount = failedCount,
    cancelledCount = cancelledCount,
    isTruncated = isTruncated,
    pauseReason = pauseReason,
    consecutiveRateLimits = consecutiveRateLimits,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
)

fun PlaylistImportJob.toEntity(): PlaylistImportJobEntity = PlaylistImportJobEntity(
    playlistId = playlistId,
    name = name,
    source = source,
    sourceId = sourceId,
    mode = mode.key,
    quality = quality,
    status = status.key,
    totalCount = totalCount,
    completedCount = completedCount,
    linkedExistingCount = linkedExistingCount,
    failedCount = failedCount,
    cancelledCount = cancelledCount,
    isTruncated = isTruncated,
    pauseReason = pauseReason,
    consecutiveRateLimits = consecutiveRateLimits,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
)

fun PlaylistImportTrackEntity.toModel(): PlaylistImportTrack = PlaylistImportTrack(
    id = id,
    playlistId = playlistId,
    position = position,
    spotifyTrackId = spotifyTrackId,
    title = title,
    artists = artists,
    album = album,
    durationSec = durationSec,
    fingerprint = fingerprint,
    searchQuery = searchQuery,
    status = ImportTrackStatus.fromKey(status),
    progress = progress,
    speed = speed,
    eta = eta,
    priority = priority,
    attemptCount = attemptCount,
    resolvedVideoId = resolvedVideoId,
    resolvedUrl = resolvedUrl,
    thumbnailUrl = thumbnailUrl,
    localItemVideoId = localItemVideoId,
    localUri = localUri,
    localPath = localPath,
    errorMessage = errorMessage,
    updatedAtMs = updatedAtMs,
)

fun PlaylistImportTrack.toEntity(): PlaylistImportTrackEntity = PlaylistImportTrackEntity(
    id = id,
    playlistId = playlistId,
    position = position,
    spotifyTrackId = spotifyTrackId,
    title = title,
    artists = artists,
    album = album,
    durationSec = durationSec,
    fingerprint = fingerprint,
    searchQuery = searchQuery,
    status = status.key,
    progress = progress,
    speed = speed,
    eta = eta,
    priority = priority,
    attemptCount = attemptCount,
    resolvedVideoId = resolvedVideoId,
    resolvedUrl = resolvedUrl,
    thumbnailUrl = thumbnailUrl,
    localItemVideoId = localItemVideoId,
    localUri = localUri,
    localPath = localPath,
    errorMessage = errorMessage,
    updatedAtMs = updatedAtMs,
)

fun TrackFingerprintEntity.toModel(): TrackFingerprintRecord = TrackFingerprintRecord(
    id = id,
    fingerprint = fingerprint,
    artistNorm = artistNorm,
    titleNorm = titleNorm,
    editionKey = editionKey,
    videoId = videoId,
    spotifyTrackId = spotifyTrackId,
    mediaStoreId = mediaStoreId,
    localItemVideoId = localItemVideoId,
    contentUri = contentUri,
    localPath = localPath,
    durationSec = durationSec,
    title = title,
    artist = artist,
    album = album,
    updatedAtMs = updatedAtMs,
)

fun TrackFingerprintRecord.toEntity(): TrackFingerprintEntity = TrackFingerprintEntity(
    id = id,
    fingerprint = fingerprint,
    artistNorm = artistNorm,
    titleNorm = titleNorm,
    editionKey = editionKey,
    videoId = videoId,
    spotifyTrackId = spotifyTrackId,
    mediaStoreId = mediaStoreId,
    localItemVideoId = localItemVideoId,
    contentUri = contentUri,
    localPath = localPath,
    durationSec = durationSec,
    title = title,
    artist = artist,
    album = album,
    updatedAtMs = updatedAtMs,
)
