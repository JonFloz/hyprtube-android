package dev.jon.hyprtube.download

import android.content.Context
import android.net.Uri
import dev.jon.hyprtube.model.ExternalPlaylistTrack
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.TrackFingerprint
import dev.jon.hyprtube.model.TrackFingerprintRecord
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.storage.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fast O(1) in-memory + Room-backed deduplication index covering:
 * - D1: internal duplicates within the same playlist
 * - D2: previously imported playlist tracks
 * - D3: existing local MediaStore audio tracks in any folder
 * - D4: post-match YouTube videoId collisions
 * - D5: stale DB rows whose physical files were manually deleted (lazy openAssetFileDescriptor check)
 * - D6: edition-tag & duration-tolerance guard against remix/live/slowed false positives
 */
class TrackDedupIndex(
    private val context: Context,
    private val libraryRepo: LibraryRepository,
) {
    private val appContext = context.applicationContext

    data class MatchedExisting(
        val position: Int,
        val record: TrackFingerprintRecord,
        val offlineItem: VideoItem,
    )

    data class PreviewResult(
        val totalInputCount: Int,
        val deduplicatedCount: Int,
        val internalDuplicatesSkipped: Int,
        val alreadyOnDevice: List<MatchedExisting>,
        val toDownloadCount: Int,
        val estimatedSizeMb: Int,
    )

    suspend fun syncLocalAudioTracks(localTracks: List<VideoItem>) = withContext(Dispatchers.IO) {
        if (localTracks.isEmpty()) return@withContext
        val existingIds = libraryRepo.getAllFingerprintLocalItemVideoIds().toMutableSet()
        val now = System.currentTimeMillis()
        val newRecords = ArrayList<TrackFingerprintRecord>()
        for (item in localTracks) {
            if (!item.isOfflineAudio || item.localUri.isBlank() || item.videoId in existingIds) continue
            val parts = TrackFingerprint.build(item.channel, item.title)
            if (parts.titleNorm.isBlank()) continue
            val mediaId = extractMediaStoreId(item.localUri)
            newRecords.add(
                TrackFingerprintRecord(
                    id = "fp_local_${item.videoId}",
                    fingerprint = parts.fingerprint,
                    artistNorm = parts.artistNorm,
                    titleNorm = parts.titleNorm,
                    editionKey = parts.editionKey,
                    videoId = "",
                    spotifyTrackId = "",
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
        if (newRecords.isNotEmpty()) {
            libraryRepo.upsertTrackFingerprints(newRecords)
        }
    }

    suspend fun previewExternalTracks(
        tracks: List<ExternalPlaylistTrack>,
        localAudioTracks: List<VideoItem>,
        deduplicateInternal: Boolean = true,
    ): PreviewResult = withContext(Dispatchers.IO) {
        syncLocalAudioTracks(localAudioTracks)
        val snapshot = loadSnapshotMap()

        val seenKeys = HashSet<String>()
        val matched = ArrayList<MatchedExisting>()
        var kept = 0
        var skippedInternal = 0
        var toDownload = 0

        tracks.forEachIndexed { rawIdx, t ->
            val fp = TrackFingerprint.build(t.artists, t.title).fingerprint
            val dedupKey = t.spotifyTrackId.takeIf { it.isNotBlank() } ?: fp
            if (deduplicateInternal && dedupKey.isNotBlank() && !seenKeys.add(dedupKey)) {
                skippedInternal++
                return@forEachIndexed
            }
            val pos = kept++
            val hit = findReadableHitInSnapshot(
                snapshot = snapshot,
                spotifyTrackId = t.spotifyTrackId,
                fingerprint = fp,
                videoId = "",
                durationSec = t.durationSec,
            )
            if (hit != null) {
                matched.add(MatchedExisting(pos, hit, toOfflineVideoItem(hit)))
            } else {
                toDownload++
            }
        }

        PreviewResult(
            totalInputCount = tracks.size,
            deduplicatedCount = kept,
            internalDuplicatesSkipped = skippedInternal,
            alreadyOnDevice = matched,
            toDownloadCount = toDownload,
            estimatedSizeMb = (toDownload * 4.2f).toInt().coerceAtLeast(if (toDownload > 0) 1 else 0),
        )
    }

    suspend fun previewOnlineTracks(
        tracks: List<OnlinePlaylistTrack>,
        localAudioTracks: List<VideoItem>,
    ): PreviewResult = withContext(Dispatchers.IO) {
        syncLocalAudioTracks(localAudioTracks)
        val snapshot = loadSnapshotMap()

        val matched = ArrayList<MatchedExisting>()
        var toDownload = 0

        tracks.forEachIndexed { idx, t ->
            val fp = t.fingerprint.ifBlank { TrackFingerprint.build(t.artists, t.title).fingerprint }
            val hit = findReadableHitInSnapshot(
                snapshot = snapshot,
                spotifyTrackId = t.spotifyTrackId,
                fingerprint = fp,
                videoId = t.resolvedVideoId,
                durationSec = t.durationSec,
            )
            if (hit != null) {
                matched.add(MatchedExisting(idx, hit, toOfflineVideoItem(hit)))
            } else {
                toDownload++
            }
        }

        PreviewResult(
            totalInputCount = tracks.size,
            deduplicatedCount = tracks.size,
            internalDuplicatesSkipped = 0,
            alreadyOnDevice = matched,
            toDownloadCount = toDownload,
            estimatedSizeMb = (toDownload * 4.2f).toInt().coerceAtLeast(if (toDownload > 0) 1 else 0),
        )
    }

    suspend fun findExistingReadable(
        spotifyTrackId: String,
        fingerprint: String,
        durationSec: Int,
    ): TrackFingerprintRecord? = withContext(Dispatchers.IO) {
        if (spotifyTrackId.isNotBlank()) {
            val bySp = libraryRepo.findFingerprintsBySpotifyTrackId(spotifyTrackId)
            val valid = pickFirstReadableOrClean(bySp, durationSec)
            if (valid != null) return@withContext valid
        }
        if (fingerprint.isNotBlank()) {
            val byFp = libraryRepo.findFingerprintsByKey(fingerprint)
            val valid = pickFirstReadableOrClean(byFp, durationSec)
            if (valid != null) return@withContext valid
        }
        null
    }

    suspend fun findByVideoIdReadable(
        videoId: String,
        durationSec: Int = 0,
    ): TrackFingerprintRecord? = withContext(Dispatchers.IO) {
        if (videoId.length != 11) return@withContext null
        val hits = libraryRepo.findFingerprintsByVideoId(videoId)
        pickFirstReadableOrClean(hits, durationSec)
    }

    fun isUriReadable(uriStr: String): Boolean {
        if (uriStr.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriStr)
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length != 0L
            } ?: false
        }.getOrDefault(false)
    }

    fun toOfflineVideoItem(record: TrackFingerprintRecord): VideoItem {
        val canonicalId = record.localItemVideoId.ifBlank {
            val mid = if (record.mediaStoreId > 0L) record.mediaStoreId else extractMediaStoreId(record.contentUri)
            if (mid > 0L) "local_audio_$mid" else "local_fp_${record.id}"
        }
        return VideoItem(
            videoId = canonicalId,
            title = record.title.ifBlank { "Audio local" },
            channel = record.artist.ifBlank { "Desconocido" },
            durationSec = record.durationSec,
            durationText = if (record.durationSec > 0) YouTubeUrlParser.formatDuration(record.durationSec) else "",
            thumbnailUrl = "",
            isMusic = true,
            url = record.contentUri,
            isLocal = true,
            isLocalVideo = false,
            localUri = record.contentUri,
            localPath = record.localPath,
            album = record.album,
        )
    }

    private data class Snapshot(
        val bySpotify: Map<String, List<TrackFingerprintRecord>>,
        val byVideoId: Map<String, List<TrackFingerprintRecord>>,
        val byFingerprint: Map<String, List<TrackFingerprintRecord>>,
    )

    private suspend fun loadSnapshotMap(): Snapshot {
        val all = libraryRepo.getAllTrackFingerprints()
        return Snapshot(
            bySpotify = all.filter { it.spotifyTrackId.isNotBlank() }.groupBy { it.spotifyTrackId },
            byVideoId = all.filter { it.videoId.length == 11 }.groupBy { it.videoId },
            byFingerprint = all.filter { it.fingerprint.isNotBlank() }.groupBy { it.fingerprint },
        )
    }

    private suspend fun findReadableHitInSnapshot(
        snapshot: Snapshot,
        spotifyTrackId: String,
        fingerprint: String,
        videoId: String,
        durationSec: Int,
    ): TrackFingerprintRecord? {
        if (spotifyTrackId.isNotBlank()) {
            snapshot.bySpotify[spotifyTrackId]?.let { hits ->
                pickFirstReadableOrClean(hits, durationSec)?.let { return it }
            }
        }
        if (videoId.length == 11) {
            snapshot.byVideoId[videoId]?.let { hits ->
                pickFirstReadableOrClean(hits, durationSec)?.let { return it }
            }
        }
        if (fingerprint.isNotBlank()) {
            snapshot.byFingerprint[fingerprint]?.let { hits ->
                pickFirstReadableOrClean(hits, durationSec)?.let { return it }
            }
        }
        return null
    }

    private suspend fun pickFirstReadableOrClean(
        candidates: List<TrackFingerprintRecord>,
        expectedDurationSec: Int,
    ): TrackFingerprintRecord? {
        for (rec in candidates) {
            if (!TrackFingerprint.isDurationCompatible(rec.durationSec, expectedDurationSec)) continue
            if (isUriReadable(rec.contentUri)) {
                return rec
            } else {
                // D5: File was deleted externally; remove stale index entry so track downloads cleanly
                runCatching { libraryRepo.deleteTrackFingerprint(rec.id) }
            }
        }
        return null
    }

    companion object {
        fun extractMediaStoreId(contentUri: String): Long {
            if (contentUri.isBlank()) return -1L
            return contentUri.substringAfterLast('/').substringBefore('?').toLongOrNull() ?: -1L
        }
    }
}
