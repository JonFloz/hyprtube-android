package dev.jon.hyprtube.storage.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import dev.jon.hyprtube.storage.entity.ApiCacheEntity
import dev.jon.hyprtube.storage.entity.AppStateEntity
import dev.jon.hyprtube.storage.entity.DownloadEntity
import dev.jon.hyprtube.storage.entity.FavoriteEntity
import dev.jon.hyprtube.storage.entity.HistoryEntity
import dev.jon.hyprtube.storage.entity.LocalPlaylistEntity
import dev.jon.hyprtube.storage.entity.LocalPlaylistItemEntity
import dev.jon.hyprtube.storage.entity.OnlinePlaylistEntity
import dev.jon.hyprtube.storage.entity.OnlinePlaylistItemEntity
import dev.jon.hyprtube.storage.entity.PlaylistImportJobEntity
import dev.jon.hyprtube.storage.entity.PlaylistImportTrackEntity
import dev.jon.hyprtube.storage.entity.QueueItemEntity
import dev.jon.hyprtube.storage.entity.RecentSearchEntity
import dev.jon.hyprtube.storage.entity.TrackFingerprintEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppStateDao {
    @Query("SELECT value FROM app_state WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): String?

    @Query("SELECT value FROM app_state WHERE `key` = :key LIMIT 1")
    fun observe(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun set(entity: AppStateEntity)
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items WHERE queueType = :queueType ORDER BY position ASC")
    fun observeByType(queueType: String): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items WHERE queueType = :queueType ORDER BY position ASC")
    suspend fun getByType(queueType: String): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items ORDER BY queueType ASC, position ASC")
    fun observeAll(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items ORDER BY queueType ASC, position ASC")
    suspend fun getAll(): List<QueueItemEntity>

    @Query("SELECT COUNT(*) FROM queue_items")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM queue_items WHERE queueType = :queueType")
    suspend fun clearByType(queueType: String)

    @Query("DELETE FROM queue_items")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<QueueItemEntity>)

    @Transaction
    suspend fun replaceByType(queueType: String, items: List<QueueItemEntity>) {
        clearByType(queueType)
        if (items.isNotEmpty()) {
            insertAll(items.take(500))
        }
    }

    @Transaction
    suspend fun replaceAll(items: List<QueueItemEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            insertAll(items.take(500))
        }
    }
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY playedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY playedAtMs DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 200): List<HistoryEntity>

    @Query("SELECT * FROM history WHERE videoId = :videoId LIMIT 1")
    suspend fun getById(videoId: String): HistoryEntity?

    @Query("SELECT COUNT(*) FROM history")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HistoryEntity)

    @Query("UPDATE history SET lastPositionSec = :positionSec, playedAtMs = :playedAtMs WHERE videoId = :videoId")
    suspend fun updatePosition(videoId: String, positionSec: Double, playedAtMs: Long)

    @Query("DELETE FROM history WHERE videoId = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("DELETE FROM history")
    suspend fun clearAll()

    @Query(
        """
        DELETE FROM history WHERE videoId NOT IN (
            SELECT videoId FROM history ORDER BY playedAtMs DESC LIMIT :maxRows
        )
        """
    )
    suspend fun prune(maxRows: Int = 200)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY addedAtMs DESC")
    suspend fun getAll(): List<FavoriteEntity>

    @Query("SELECT videoId FROM favorites")
    fun observeIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE videoId = :videoId)")
    suspend fun isFavorite(videoId: String): Boolean

    @Query("SELECT COUNT(*) FROM favorites")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE videoId = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("DELETE FROM favorites")
    suspend fun clearAll()
}

@Dao
interface RecentSearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY usedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 16): Flow<List<RecentSearchEntity>>

    @Query("SELECT * FROM recent_searches ORDER BY usedAtMs DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 16): List<RecentSearchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearAll()

    @Query(
        """
        DELETE FROM recent_searches WHERE `query` NOT IN (
            SELECT `query` FROM recent_searches ORDER BY usedAtMs DESC LIMIT :maxRows
        )
        """
    )
    suspend fun prune(maxRows: Int = 16)
}

@Dao
interface ApiCacheDao {
    @Query("SELECT * FROM api_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): ApiCacheEntity?

    @Query("SELECT COUNT(*) FROM api_cache")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ApiCacheEntity)

    @Query("DELETE FROM api_cache WHERE cacheKey = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM api_cache WHERE expiresAtMs <= :nowMs")
    suspend fun deleteExpired(nowMs: Long)

    @Query(
        """
        DELETE FROM api_cache WHERE cacheKey NOT IN (
            SELECT cacheKey FROM api_cache ORDER BY updatedAtMs DESC LIMIT :maxRows
        )
        """
    )
    suspend fun prune(maxRows: Int = 96)

    @Query("DELETE FROM api_cache")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeAll(limit: Int = 100): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT COUNT(*) FROM downloads WHERE status IN ('queued', 'downloading', 'processing')")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM downloads")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query(
        """
        UPDATE downloads SET
            status = :status,
            progress = :progress,
            speed = :speed,
            eta = :eta,
            outputPath = COALESCE(NULLIF(:outputPath, ''), outputPath),
            contentUri = COALESCE(NULLIF(:contentUri, ''), contentUri),
            error = :error
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String,
        status: String,
        progress: Float,
        speed: String,
        eta: String,
        outputPath: String = "",
        contentUri: String = "",
        error: String = "",
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE status NOT IN ('queued', 'downloading', 'processing')")
    suspend fun clearFinished()
}

@Dao
interface LocalPlaylistDao {
    @Query("SELECT * FROM local_playlists ORDER BY updatedAtMs DESC")
    fun observePlaylists(): Flow<List<LocalPlaylistEntity>>

    @Query("SELECT * FROM local_playlists ORDER BY updatedAtMs DESC")
    suspend fun getPlaylists(): List<LocalPlaylistEntity>

    @Query("SELECT * FROM local_playlist_items ORDER BY playlistId ASC, position ASC")
    fun observeAllItems(): Flow<List<LocalPlaylistItemEntity>>

    @Query("SELECT * FROM local_playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getItemsForPlaylist(playlistId: String): List<LocalPlaylistItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM local_playlist_items WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: LocalPlaylistEntity)

    @Query("UPDATE local_playlists SET name = :name, updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: String, name: String, updatedAtMs: Long)

    @Query("UPDATE local_playlists SET updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: String, updatedAtMs: Long)

    @Query("DELETE FROM local_playlists WHERE id = :playlistId")
    suspend fun deletePlaylistRow(playlistId: String)

    @Query("DELETE FROM local_playlist_items WHERE playlistId = :playlistId")
    suspend fun deleteItemsForPlaylist(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<LocalPlaylistItemEntity>)

    @Query("DELETE FROM local_playlist_items WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeItem(playlistId: String, videoId: String)

    @Query("UPDATE local_playlist_items SET position = :position WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun updateItemPosition(playlistId: String, videoId: String, position: Int)

    @Query("UPDATE local_playlist_items SET thumbnailUrl = :thumbnailUrl WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun updateItemThumbnail(playlistId: String, videoId: String, thumbnailUrl: String)

    @Transaction
    suspend fun deletePlaylist(playlistId: String) {
        deleteItemsForPlaylist(playlistId)
        deletePlaylistRow(playlistId)
    }

    @Transaction
    suspend fun reorderItems(playlistId: String, orderedVideoIds: List<String>, updatedAtMs: Long) {
        orderedVideoIds.forEachIndexed { idx, videoId ->
            updateItemPosition(playlistId, videoId, idx)
        }
        touchPlaylist(playlistId, updatedAtMs)
    }
}

@Dao
interface OnlinePlaylistDao {
    @Query("SELECT * FROM online_playlists ORDER BY updatedAtMs DESC")
    fun observePlaylists(): Flow<List<OnlinePlaylistEntity>>

    @Query("SELECT * FROM online_playlists ORDER BY updatedAtMs DESC")
    suspend fun getPlaylists(): List<OnlinePlaylistEntity>

    @Query("SELECT * FROM online_playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: String): OnlinePlaylistEntity?

    @Query("SELECT * FROM online_playlist_items ORDER BY playlistId ASC, position ASC")
    fun observeAllItems(): Flow<List<OnlinePlaylistItemEntity>>

    @Query("SELECT * FROM online_playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeItemsForPlaylist(playlistId: String): Flow<List<OnlinePlaylistItemEntity>>

    @Query("SELECT * FROM online_playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getItemsForPlaylist(playlistId: String): List<OnlinePlaylistItemEntity>

    @Query("SELECT * FROM online_playlist_items WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: String): OnlinePlaylistItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: OnlinePlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<OnlinePlaylistItemEntity>)

    @Query("UPDATE online_playlists SET name = :name, updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: String, name: String, updatedAtMs: Long)

    @Query("UPDATE online_playlists SET updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: String, updatedAtMs: Long)

    @Query(
        """
        UPDATE online_playlist_items SET
            resolvedVideoId = :resolvedVideoId,
            resolvedUrl = :resolvedUrl,
            thumbnailUrl = COALESCE(NULLIF(:thumbnailUrl, ''), thumbnailUrl),
            matchFailed = 0,
            matchError = ''
        WHERE id = :trackId
        """
    )
    suspend fun updateResolvedMatch(
        trackId: String,
        resolvedVideoId: String,
        resolvedUrl: String,
        thumbnailUrl: String,
    )

    @Query("UPDATE online_playlist_items SET matchFailed = 1, matchError = :error WHERE id = :trackId")
    suspend fun markMatchFailed(trackId: String, error: String)

    @Query("DELETE FROM online_playlist_items WHERE id = :trackId")
    suspend fun deleteTrack(trackId: String)

    @Query("UPDATE online_playlist_items SET position = :position WHERE id = :trackId")
    suspend fun updateTrackPosition(trackId: String, position: Int)

    @Query("DELETE FROM online_playlist_items WHERE playlistId = :playlistId")
    suspend fun deleteItemsForPlaylist(playlistId: String)

    @Query("DELETE FROM online_playlists WHERE id = :playlistId")
    suspend fun deletePlaylistRow(playlistId: String)

    @Transaction
    suspend fun deletePlaylist(playlistId: String) {
        deleteItemsForPlaylist(playlistId)
        deletePlaylistRow(playlistId)
    }

    @Transaction
    suspend fun reorderItems(playlistId: String, orderedTrackIds: List<String>, updatedAtMs: Long) {
        orderedTrackIds.forEachIndexed { idx, trackId ->
            updateTrackPosition(trackId, idx)
        }
        touchPlaylist(playlistId, updatedAtMs)
    }
}

data class StatusCountRow(
    val status: String,
    val count: Int,
)

@Dao
interface PlaylistImportDao {
    @Query(
        """
        SELECT * FROM playlist_import_jobs
        ORDER BY CASE WHEN status IN ('running', 'queued') THEN 0 WHEN status = 'paused' THEN 1 ELSE 2 END,
                 updatedAtMs DESC
        """
    )
    fun observeJobs(): Flow<List<PlaylistImportJobEntity>>

    @Query("SELECT * FROM playlist_import_jobs WHERE playlistId = :playlistId LIMIT 1")
    fun observeJob(playlistId: String): Flow<PlaylistImportJobEntity?>

    @Query("SELECT * FROM playlist_import_jobs WHERE playlistId = :playlistId LIMIT 1")
    suspend fun getJob(playlistId: String): PlaylistImportJobEntity?

    @Query("SELECT COUNT(*) FROM playlist_import_jobs WHERE status IN ('queued', 'running')")
    fun observeActiveJobsCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM playlist_import_jobs WHERE status IN ('queued', 'running')")
    suspend fun getActiveJobsCount(): Int

    @Query("SELECT * FROM playlist_import_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeTracksForPlaylist(playlistId: String): Flow<List<PlaylistImportTrackEntity>>

    @Query("SELECT * FROM playlist_import_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTracksForPlaylist(playlistId: String): List<PlaylistImportTrackEntity>

    @Query("SELECT * FROM playlist_import_tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: String): PlaylistImportTrackEntity?

    @Query(
        """
        SELECT t.* FROM playlist_import_tracks t
        INNER JOIN playlist_import_jobs j ON j.playlistId = t.playlistId
        WHERE t.status = 'pending' AND j.status IN ('queued', 'running')
        ORDER BY t.priority DESC, j.createdAtMs ASC, t.position ASC
        LIMIT 1
        """
    )
    suspend fun getNextPendingTrack(): PlaylistImportTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: PlaylistImportJobEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<PlaylistImportTrackEntity>)

    @Query("UPDATE playlist_import_jobs SET name = :name, updatedAtMs = :updatedAtMs WHERE playlistId = :playlistId")
    suspend fun renameJob(playlistId: String, name: String, updatedAtMs: Long)

    @Query(
        """
        UPDATE playlist_import_jobs SET
            status = :status,
            pauseReason = :pauseReason,
            consecutiveRateLimits = :consecutiveRateLimits,
            updatedAtMs = :updatedAtMs
        WHERE playlistId = :playlistId
        """
    )
    suspend fun updateJobStatus(
        playlistId: String,
        status: String,
        pauseReason: String = "",
        consecutiveRateLimits: Int = 0,
        updatedAtMs: Long = System.currentTimeMillis(),
    )

    @Query(
        """
        UPDATE playlist_import_tracks SET
            status = :status,
            progress = :progress,
            speed = :speed,
            eta = :eta,
            errorMessage = :errorMessage,
            updatedAtMs = :updatedAtMs
        WHERE id = :trackId
        """
    )
    suspend fun updateTrackProgress(
        trackId: String,
        status: String,
        progress: Float,
        speed: String = "",
        eta: String = "",
        errorMessage: String = "",
        updatedAtMs: Long = System.currentTimeMillis(),
    )

    @Query(
        """
        UPDATE playlist_import_tracks SET
            resolvedVideoId = :resolvedVideoId,
            resolvedUrl = :resolvedUrl,
            thumbnailUrl = :thumbnailUrl,
            updatedAtMs = :updatedAtMs
        WHERE id = :trackId
        """
    )
    suspend fun updateTrackMatch(
        trackId: String,
        resolvedVideoId: String,
        resolvedUrl: String,
        thumbnailUrl: String,
        updatedAtMs: Long = System.currentTimeMillis(),
    )

    @Query(
        """
        UPDATE playlist_import_tracks SET
            status = :status,
            progress = 100,
            speed = '',
            eta = '',
            localItemVideoId = :localItemVideoId,
            localUri = :localUri,
            localPath = :localPath,
            resolvedVideoId = COALESCE(NULLIF(:resolvedVideoId, ''), resolvedVideoId),
            resolvedUrl = COALESCE(NULLIF(:resolvedUrl, ''), resolvedUrl),
            thumbnailUrl = COALESCE(NULLIF(:thumbnailUrl, ''), thumbnailUrl),
            errorMessage = '',
            updatedAtMs = :updatedAtMs
        WHERE id = :trackId
        """
    )
    suspend fun markTrackReady(
        trackId: String,
        status: String,
        localItemVideoId: String,
        localUri: String,
        localPath: String,
        resolvedVideoId: String = "",
        resolvedUrl: String = "",
        thumbnailUrl: String = "",
        updatedAtMs: Long = System.currentTimeMillis(),
    )

    @Query(
        """
        UPDATE playlist_import_tracks SET
            priority = :nowMs,
            status = CASE WHEN status IN ('failed', 'cancelled') THEN 'pending' ELSE status END,
            progress = CASE WHEN status IN ('failed', 'cancelled') THEN 0 ELSE progress END,
            errorMessage = '',
            updatedAtMs = :nowMs
        WHERE id = :trackId
        """
    )
    suspend fun prioritizeTrack(trackId: String, nowMs: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE playlist_import_tracks SET
            resolvedVideoId = :resolvedVideoId,
            resolvedUrl = :resolvedUrl,
            thumbnailUrl = :thumbnailUrl,
            status = 'pending',
            progress = 0,
            priority = :nowMs,
            errorMessage = '',
            updatedAtMs = :nowMs
        WHERE id = :trackId
        """
    )
    suspend fun setManualMatchAndRequeue(
        trackId: String,
        resolvedVideoId: String,
        resolvedUrl: String,
        thumbnailUrl: String,
        nowMs: Long = System.currentTimeMillis(),
    )

    @Query(
        """
        UPDATE playlist_import_tracks SET
            status = 'pending',
            progress = 0,
            speed = '',
            eta = '',
            errorMessage = '',
            updatedAtMs = :nowMs
        WHERE playlistId = :playlistId AND status IN ('failed', 'cancelled')
        """
    )
    suspend fun retryFailedOrCancelledForPlaylist(playlistId: String, nowMs: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE playlist_import_tracks SET
            status = 'cancelled',
            speed = '',
            eta = '',
            updatedAtMs = :nowMs
        WHERE playlistId = :playlistId AND status IN ('pending', 'matching', 'downloading', 'processing')
        """
    )
    suspend fun cancelPendingTracksForPlaylist(playlistId: String, nowMs: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE playlist_import_tracks SET
            status = 'pending',
            progress = 0,
            speed = '',
            eta = '',
            updatedAtMs = :nowMs
        WHERE status IN ('matching', 'downloading', 'processing')
        """
    )
    suspend fun resetStuckInProgressTracks(nowMs: Long = System.currentTimeMillis())

    @Query("SELECT status, COUNT(*) as count FROM playlist_import_tracks WHERE playlistId = :playlistId GROUP BY status")
    suspend fun countStatusesForPlaylist(playlistId: String): List<StatusCountRow>

    @Query(
        """
        UPDATE playlist_import_jobs SET
            totalCount = :totalCount,
            completedCount = :completedCount,
            linkedExistingCount = :linkedExistingCount,
            failedCount = :failedCount,
            cancelledCount = :cancelledCount,
            status = :status,
            pauseReason = :pauseReason,
            updatedAtMs = :updatedAtMs
        WHERE playlistId = :playlistId
        """
    )
    suspend fun updateJobCounters(
        playlistId: String,
        totalCount: Int,
        completedCount: Int,
        linkedExistingCount: Int,
        failedCount: Int,
        cancelledCount: Int,
        status: String,
        pauseReason: String,
        updatedAtMs: Long,
    )

    @Query("DELETE FROM playlist_import_tracks WHERE id = :trackId")
    suspend fun deleteTrack(trackId: String)

    @Query("DELETE FROM playlist_import_tracks WHERE playlistId = :playlistId")
    suspend fun deleteTracksForPlaylist(playlistId: String)

    @Query("DELETE FROM playlist_import_jobs WHERE playlistId = :playlistId")
    suspend fun deleteJobRow(playlistId: String)

    @Query("DELETE FROM playlist_import_tracks WHERE playlistId IN (SELECT playlistId FROM playlist_import_jobs WHERE status IN ('completed', 'completed_with_errors', 'cancelled'))")
    suspend fun deleteTracksForFinishedJobs()

    @Query("DELETE FROM playlist_import_jobs WHERE status IN ('completed', 'completed_with_errors', 'cancelled')")
    suspend fun deleteFinishedJobs()

    @Transaction
    suspend fun clearFinishedJobsAndTracks() {
        deleteTracksForFinishedJobs()
        deleteFinishedJobs()
    }

    @Transaction
    suspend fun deleteJobAndTracks(playlistId: String) {
        deleteTracksForPlaylist(playlistId)
        deleteJobRow(playlistId)
    }

    @Transaction
    suspend fun recalculateJobCounters(playlistId: String, nowMs: Long = System.currentTimeMillis()): PlaylistImportJobEntity? {
        val job = getJob(playlistId) ?: return null
        val rows = countStatusesForPlaylist(playlistId).associate { it.status to it.count }
        val completed = rows["completed"] ?: 0
        val linked = rows["linked_existing"] ?: 0
        val failed = rows["failed"] ?: 0
        val cancelled = rows["cancelled"] ?: 0
        val pendingOrActive = (rows["pending"] ?: 0) +
            (rows["matching"] ?: 0) +
            (rows["downloading"] ?: 0) +
            (rows["processing"] ?: 0)
        val total = completed + linked + failed + cancelled + pendingOrActive

        val nextStatus = when {
            job.status == "cancelled" -> "cancelled"
            pendingOrActive > 0 -> job.status
            total == 0 -> "completed"
            failed > 0 -> "completed_with_errors"
            cancelled == total -> "cancelled"
            else -> "completed"
        }
        val nextPauseReason = if (nextStatus == "paused") job.pauseReason else ""
        updateJobCounters(
            playlistId = playlistId,
            totalCount = total,
            completedCount = completed,
            linkedExistingCount = linked,
            failedCount = failed,
            cancelledCount = cancelled,
            status = nextStatus,
            pauseReason = nextPauseReason,
            updatedAtMs = nowMs,
        )
        return getJob(playlistId)
    }
}

@Dao
interface TrackFingerprintDao {
    @Query("SELECT * FROM track_fingerprints")
    suspend fun getAll(): List<TrackFingerprintEntity>

    @Query("SELECT localItemVideoId FROM track_fingerprints WHERE localItemVideoId != ''")
    suspend fun getAllLocalItemVideoIds(): List<String>

    @Query("SELECT * FROM track_fingerprints WHERE fingerprint = :fingerprint")
    suspend fun findByFingerprint(fingerprint: String): List<TrackFingerprintEntity>

    @Query("SELECT * FROM track_fingerprints WHERE videoId = :videoId AND videoId != '' LIMIT 5")
    suspend fun findByVideoId(videoId: String): List<TrackFingerprintEntity>

    @Query("SELECT * FROM track_fingerprints WHERE spotifyTrackId = :spotifyTrackId AND spotifyTrackId != '' LIMIT 5")
    suspend fun findBySpotifyTrackId(spotifyTrackId: String): List<TrackFingerprintEntity>

    @Query("SELECT * FROM track_fingerprints WHERE localItemVideoId = :localItemVideoId AND localItemVideoId != '' LIMIT 1")
    suspend fun findByLocalItemVideoId(localItemVideoId: String): TrackFingerprintEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackFingerprintEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TrackFingerprintEntity>)

    @Query("DELETE FROM track_fingerprints WHERE id = :id")
    suspend fun deleteById(id: String)
}
