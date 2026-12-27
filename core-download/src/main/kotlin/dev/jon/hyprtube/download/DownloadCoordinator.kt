package dev.jon.hyprtube.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.DownloadStatus
import dev.jon.hyprtube.model.DownloadTask
import dev.jon.hyprtube.model.ExternalPlaylist
import dev.jon.hyprtube.model.ImportJobStatus
import dev.jon.hyprtube.model.ImportTrackStatus
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.TrackFingerprint
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.storage.LibraryRepository
import dev.jon.hyprtube.storage.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class DownloadCoordinator(
    private val context: Context,
    private val libraryRepo: LibraryRepository,
    private val settingsStore: SettingsStore,
) {
    private val appContext = context.applicationContext
    private val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val dedupIndex: TrackDedupIndex by lazy { TrackDedupIndex(appContext, libraryRepo) }

    fun enqueueDownload(
        item: VideoItem,
        mode: DownloadMode,
        quality: String,
    ): DownloadTask {
        val taskId = UUID.randomUUID().toString().replace("-", "").take(12)
        val task = DownloadTask(
            id = taskId,
            videoId = item.videoId,
            title = item.title.ifBlank { "Video" },
            channel = item.channel,
            thumbnailUrl = item.normalizedThumbnailUrl,
            url = item.normalizedUrl,
            mode = mode,
            quality = quality,
            outputDir = if (mode == DownloadMode.MP4) "Movies/HyprTube" else "Music/HyprTube",
            status = DownloadStatus.QUEUED,
        )

        scope.launch {
            libraryRepo.saveDownloadTask(task)
            val wifiOnly = settingsStore.getSnapshot().wifiOnlyDownloads
            scheduleWorker(task, wifiOnly)
        }
        return task
    }

    fun retryDownload(task: DownloadTask) {
        scope.launch {
            val reset = task.copy(
                status = DownloadStatus.QUEUED,
                progress = 0f,
                speed = "",
                eta = "",
                error = "",
            )
            libraryRepo.saveDownloadTask(reset)
            val wifiOnly = settingsStore.getSnapshot().wifiOnlyDownloads
            scheduleWorker(reset, wifiOnly)
        }
    }

    fun cancelDownload(taskId: String) {
        scope.launch {
            libraryRepo.updateDownloadProgress(
                id = taskId,
                status = DownloadStatus.CANCELLED,
                progress = 0f,
                speed = "",
                eta = "",
                error = "",
            )
            workManager.cancelUniqueWork(uniqueWorkName(taskId))
        }
    }

    fun deleteTask(taskId: String) {
        scope.launch {
            libraryRepo.deleteDownloadTask(taskId)
            workManager.cancelUniqueWork(uniqueWorkName(taskId))
        }
    }

    fun clearFinished() {
        scope.launch { libraryRepo.clearFinishedDownloads() }
    }

    // --- Playlist Import & Online -> Offline Conversion ---

    suspend fun previewExternalPlaylistOffline(
        external: ExternalPlaylist,
        localAudioTracks: List<VideoItem>,
        deduplicateInternal: Boolean = true,
    ): TrackDedupIndex.PreviewResult =
        dedupIndex.previewExternalTracks(external.tracks, localAudioTracks, deduplicateInternal)

    suspend fun previewOnlinePlaylistOffline(
        playlist: OnlinePlaylist,
        localAudioTracks: List<VideoItem>,
    ): TrackDedupIndex.PreviewResult =
        dedupIndex.previewOnlineTracks(playlist.items, localAudioTracks)

    suspend fun startOfflinePlaylistImport(
        external: ExternalPlaylist,
        customName: String,
        mode: DownloadMode,
        quality: String,
        localAudioTracks: List<VideoItem>,
        deduplicateInternal: Boolean = true,
    ): String = withContext(Dispatchers.IO) {
        val preview = dedupIndex.previewExternalTracks(external.tracks, localAudioTracks, deduplicateInternal)
        val matchedByPos = preview.alreadyOnDevice.associateBy { it.position }

        val seenKeys = HashSet<String>()
        val importTracks = ArrayList<PlaylistImportTrack>(preview.deduplicatedCount)
        val preLinkedItems = ArrayList<Pair<Int, VideoItem>>(preview.alreadyOnDevice.size)
        var pos = 0

        for (t in external.tracks) {
            val fp = TrackFingerprint.build(t.artists, t.title).fingerprint
            val dedupKey = t.spotifyTrackId.takeIf { it.isNotBlank() } ?: fp
            if (deduplicateInternal && dedupKey.isNotBlank() && !seenKeys.add(dedupKey)) continue

            val curPos = pos++
            val hit = matchedByPos[curPos]
            val trackId = "itk_${UUID.randomUUID().toString().replace("-", "").take(12)}"

            if (hit != null) {
                preLinkedItems.add(curPos to hit.offlineItem)
                importTracks.add(
                    PlaylistImportTrack(
                        id = trackId,
                        playlistId = "",
                        position = curPos,
                        spotifyTrackId = t.spotifyTrackId,
                        title = t.title,
                        artists = t.artists,
                        album = t.album,
                        durationSec = t.durationSec,
                        fingerprint = fp,
                        searchQuery = t.buildSearchQuery(),
                        status = ImportTrackStatus.LINKED_EXISTING,
                        progress = 100f,
                        resolvedVideoId = hit.record.videoId,
                        localItemVideoId = hit.offlineItem.videoId,
                        localUri = hit.offlineItem.localUri,
                        localPath = hit.offlineItem.localPath,
                    )
                )
            } else {
                importTracks.add(
                    PlaylistImportTrack(
                        id = trackId,
                        playlistId = "",
                        position = curPos,
                        spotifyTrackId = t.spotifyTrackId,
                        title = t.title,
                        artists = t.artists,
                        album = t.album,
                        durationSec = t.durationSec,
                        fingerprint = fp,
                        searchQuery = t.buildSearchQuery(),
                        status = ImportTrackStatus.PENDING,
                    )
                )
            }
        }

        val playlistId = libraryRepo.createPlaylistImportTransaction(
            playlistName = customName.trim().ifBlank { external.name },
            source = external.source,
            sourceId = external.sourceId,
            mode = mode,
            quality = quality,
            isTruncated = external.isTruncated,
            tracks = importTracks,
            preLinkedItems = preLinkedItems,
        )

        if (preview.toDownloadCount > 0) {
            ensureImportRunnerScheduled()
        }
        playlistId
    }

    suspend fun convertOnlineToOffline(
        onlinePlaylist: OnlinePlaylist,
        mode: DownloadMode,
        quality: String,
        localAudioTracks: List<VideoItem>,
        keepOnlineCopy: Boolean = false,
    ): String = withContext(Dispatchers.IO) {
        val preview = dedupIndex.previewOnlineTracks(onlinePlaylist.items, localAudioTracks)
        val matchedByPos = preview.alreadyOnDevice.associateBy { it.position }

        val importTracks = ArrayList<PlaylistImportTrack>(onlinePlaylist.items.size)
        val preLinkedItems = ArrayList<Pair<Int, VideoItem>>(preview.alreadyOnDevice.size)

        onlinePlaylist.items.sortedBy { it.position }.forEachIndexed { idx, t ->
            val fp = t.fingerprint.ifBlank { TrackFingerprint.build(t.artists, t.title).fingerprint }
            val hit = matchedByPos[idx]
            val trackId = "itk_${UUID.randomUUID().toString().replace("-", "").take(12)}"

            if (hit != null) {
                preLinkedItems.add(idx to hit.offlineItem)
                importTracks.add(
                    PlaylistImportTrack(
                        id = trackId,
                        playlistId = "",
                        position = idx,
                        spotifyTrackId = t.spotifyTrackId,
                        title = t.title,
                        artists = t.artists,
                        album = t.album,
                        durationSec = t.durationSec,
                        fingerprint = fp,
                        searchQuery = t.searchQuery,
                        status = ImportTrackStatus.LINKED_EXISTING,
                        progress = 100f,
                        resolvedVideoId = t.resolvedVideoId.ifBlank { hit.record.videoId },
                        resolvedUrl = t.resolvedUrl,
                        thumbnailUrl = t.thumbnailUrl,
                        localItemVideoId = hit.offlineItem.videoId,
                        localUri = hit.offlineItem.localUri,
                        localPath = hit.offlineItem.localPath,
                    )
                )
            } else {
                importTracks.add(
                    PlaylistImportTrack(
                        id = trackId,
                        playlistId = "",
                        position = idx,
                        spotifyTrackId = t.spotifyTrackId,
                        title = t.title,
                        artists = t.artists,
                        album = t.album,
                        durationSec = t.durationSec,
                        fingerprint = fp,
                        searchQuery = t.searchQuery.ifBlank {
                            if (t.artists.isNotBlank()) "${t.artists} - ${t.title}" else t.title
                        },
                        status = ImportTrackStatus.PENDING,
                        resolvedVideoId = t.resolvedVideoId,
                        resolvedUrl = t.resolvedUrl,
                        thumbnailUrl = t.thumbnailUrl,
                    )
                )
            }
        }

        val localPlaylistId = libraryRepo.createPlaylistImportTransaction(
            playlistName = onlinePlaylist.name,
            source = onlinePlaylist.source,
            sourceId = onlinePlaylist.sourceId,
            mode = mode,
            quality = quality,
            isTruncated = onlinePlaylist.isTruncated,
            tracks = importTracks,
            preLinkedItems = preLinkedItems,
            removeOnlinePlaylistId = if (keepOnlineCopy) null else onlinePlaylist.id,
        )

        if (preview.toDownloadCount > 0) {
            ensureImportRunnerScheduled()
        }
        localPlaylistId
    }

    fun pausePlaylistImport(playlistId: String, reason: String = "Pausada por el usuario") {
        scope.launch {
            libraryRepo.updateImportJobStatus(playlistId, ImportJobStatus.PAUSED, reason, 0)
        }
    }

    fun resumePlaylistImport(playlistId: String) {
        scope.launch {
            libraryRepo.updateImportJobStatus(playlistId, ImportJobStatus.QUEUED, "", 0)
            ensureImportRunnerScheduled()
        }
    }

    fun retryFailedForPlaylist(playlistId: String) {
        scope.launch {
            libraryRepo.retryFailedImportTracks(playlistId)
            ensureImportRunnerScheduled()
        }
    }

    fun cancelPlaylistImport(playlistId: String) {
        scope.launch {
            libraryRepo.cancelImportJob(playlistId)
            if (!libraryRepo.hasActiveImportJobs()) {
                workManager.cancelUniqueWork(PlaylistImportWorker.UNIQUE_WORK_NAME)
            }
        }
    }

    fun cancelAndDeletePlaylistImport(playlistId: String) {
        scope.launch {
            libraryRepo.cancelImportJob(playlistId)
            libraryRepo.deleteImportJobAndTracks(playlistId)
            if (!libraryRepo.hasActiveImportJobs()) {
                workManager.cancelUniqueWork(PlaylistImportWorker.UNIQUE_WORK_NAME)
            }
        }
    }

    fun clearFinishedImportJobs() {
        scope.launch {
            libraryRepo.clearFinishedImportJobs()
        }
    }

    fun prioritizeImportTrack(trackId: String) {
        scope.launch {
            val updated = libraryRepo.prioritizeImportTrack(trackId)
            if (updated != null) {
                ensureImportRunnerScheduled()
            }
        }
    }

    fun setManualMatchForTrack(trackId: String, match: VideoItem) {
        scope.launch {
            libraryRepo.setManualMatchForImportTrack(
                trackId = trackId,
                resolvedVideoId = match.videoId,
                resolvedUrl = match.normalizedUrl,
                thumbnailUrl = match.normalizedThumbnailUrl,
            )
            ensureImportRunnerScheduled()
        }
    }

    fun removeImportTrack(trackId: String) {
        scope.launch {
            libraryRepo.removeImportTrack(trackId)
        }
    }

    fun ensureImportRunnerScheduled() {
        scope.launch {
            val wifiOnly = runCatching { settingsStore.getSnapshot().wifiOnlyDownloads }.getOrDefault(false)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<PlaylistImportWorker>()
                .setConstraints(constraints)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .addTag(PlaylistImportWorker.UNIQUE_WORK_NAME)
                .build()
            workManager.enqueueUniqueWork(
                PlaylistImportWorker.UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                req,
            )
        }
    }

    fun createOpenFileIntent(task: DownloadTask): Intent? {
        val uriStr = task.contentUri.ifBlank { return null }
        if (!uriStr.startsWith("content://")) return null
        val uri = Uri.parse(uriStr)
        val mime = when (task.mode) {
            DownloadMode.MP4 -> if (task.outputPath.endsWith(".webm", true)) "video/webm" else "video/mp4"
            DownloadMode.MP3 -> "audio/mpeg"
            DownloadMode.M4A -> "audio/*"
        }
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun scheduleWorker(task: DownloadTask, wifiOnly: Boolean) {
        val input = Data.Builder()
            .putString(MediaDownloadWorker.KEY_TASK_ID, task.id)
            .putString(MediaDownloadWorker.KEY_URL, task.url)
            .putString(MediaDownloadWorker.KEY_TITLE, task.title)
            .putString(MediaDownloadWorker.KEY_MODE, task.mode.key)
            .putString(MediaDownloadWorker.KEY_QUALITY, task.quality)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

        val req = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(input)
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag("hyprtube_download")
            .addTag(uniqueWorkName(task.id))
            .build()

        // Keep per-task unique name so cancelling one queued/active download never cascades to others;
        // strict 1-at-a-time concurrency is enforced inside MediaDownloadWorker via Semaphore(1).
        workManager.enqueueUniqueWork(uniqueWorkName(task.id), ExistingWorkPolicy.REPLACE, req)
    }

    private fun uniqueWorkName(taskId: String) = "hyprtube_dl_$taskId"
}
