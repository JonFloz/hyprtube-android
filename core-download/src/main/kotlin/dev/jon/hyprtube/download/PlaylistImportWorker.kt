package dev.jon.hyprtube.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.jon.hyprtube.extractor.InnerTubeClient
import dev.jon.hyprtube.extractor.StreamResolver
import dev.jon.hyprtube.extractor.YouTubeTrackMatcher
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.ImportJobStatus
import dev.jon.hyprtube.model.ImportTrackStatus
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.TrackFingerprint
import dev.jon.hyprtube.model.TrackFingerprintRecord
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.storage.HyprTubeDatabase
import dev.jon.hyprtube.storage.LibraryRepository
import dev.jon.hyprtube.storage.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Single sequential loop worker (`ExistingWorkPolicy.KEEP`) that processes playlist import tracks
 * from SQLite (`ORDER BY priority DESC, createdAtMs ASC, position ASC`).
 *
 * - Never schedules 200+ WorkManager jobs (avoids Android JobScheduler ~100-job cap).
 * - Shares `DownloadGate.semaphore` (`Semaphore(1)`) with `MediaDownloadWorker`.
 * - Deduplicates pre-network (D2/D3) and post-match (D4) via `TrackDedupIndex`.
 * - Guards free storage (`StatFs >= 50 MB`), Wi-Fi-only preference, and HTTP 429 circuit breaker (2 consecutive).
 * - Notifies `:app` via `PlaylistImportBridge.onTrackReady` for incremental RAM registration + live queue insertion.
 */
class PlaylistImportWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val db = HyprTubeDatabase.getInstance(appContext)
    private val settingsStore = SettingsStore(appContext)
    private val repo = LibraryRepository(db, settingsStore)
    private val dedupIndex = TrackDedupIndex(appContext, repo)
    private val downloader = ChunkedDownloader()
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private var lastNotifUpdateMs: Long = 0L
    private var promotedToForeground: Boolean = false
    private val completedNotifiedJobs = HashSet<String>()

    override suspend fun getForegroundInfo(): ForegroundInfo {
        ensureNotificationChannels()
        val notif = buildProgressNotification("Descargando playlist…", "Preparando cola…", 0, indeterminate = true)
        return createForegroundInfo(NOTIF_ID_PROGRESS, notif)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!repo.hasActiveImportJobs()) {
            return@withContext Result.success()
        }

        // Recover any rows stuck in matching/downloading/processing after an OS process kill
        repo.resetStuckInProgressImportTracks()

        ensureNotificationChannels()
        promoteToForegroundOnce(
            NOTIF_ID_PROGRESS,
            buildProgressNotification("Importando playlist", "Iniciando descargas…", 0, indeterminate = true),
        )

        val innerTube = InnerTubeClient()
        val touchedPlaylists = LinkedHashSet<String>()

        try {
            while (!isStopped) {
                val track = repo.getNextPendingImportTrack() ?: break
                val job = repo.getImportJob(track.playlistId)
                if (job == null || !job.status.isActive) {
                    continue
                }
                touchedPlaylists.add(job.playlistId)

                if (job.status == ImportJobStatus.QUEUED) {
                    repo.updateImportJobStatus(job.playlistId, ImportJobStatus.RUNNING, "", job.consecutiveRateLimits)
                }

                // Check Wi-Fi-only preference before starting network work
                val settings = runCatching { settingsStore.getSnapshot() }.getOrElse { dev.jon.hyprtube.model.AppSettings() }
                if (settings.wifiOnlyDownloads && isActiveNetworkMetered()) {
                    repo.updateImportJobStatus(
                        playlistId = job.playlistId,
                        status = ImportJobStatus.PAUSED,
                        pauseReason = "Esperando Wi-Fi",
                        consecutiveRateLimits = job.consecutiveRateLimits,
                    )
                    rescheduleForUnmetered()
                    break
                }

                // Pre-check free disk space (>= 50 MB)
                if (!hasMinimumFreeSpaceMb(MIN_FREE_SPACE_MB)) {
                    repo.updateImportJobStatus(
                        playlistId = job.playlistId,
                        status = ImportJobStatus.PAUSED,
                        pauseReason = "Espacio insuficiente (< 50 MB libres). Libera espacio y reanuda.",
                        consecutiveRateLimits = job.consecutiveRateLimits,
                    )
                    break
                }

                var shouldCooldown = false
                var breakWorkerLoop = false

                DownloadGate.semaphore.withPermit {
                    // Re-verify track and job weren't paused/cancelled while waiting for permit
                    val freshJob = repo.getImportJob(track.playlistId)
                    val freshTrack = repo.getImportTrack(track.id)
                    if (freshJob == null || !freshJob.status.isActive || freshTrack == null || freshTrack.status != ImportTrackStatus.PENDING) {
                        return@withPermit
                    }

                    val activeJob = freshJob
                    val activeTrack = freshTrack
                    val displayTrack = if (activeTrack.artists.isNotBlank()) {
                        "${activeTrack.artists} - ${activeTrack.title}"
                    } else {
                        activeTrack.title
                    }

                    // 1. Fast pre-network deduplication (D2/D3)
                    val preHit = dedupIndex.findExistingReadable(
                        spotifyTrackId = activeTrack.spotifyTrackId,
                        fingerprint = activeTrack.fingerprint,
                        durationSec = activeTrack.durationSec,
                    )
                    if (preHit != null) {
                        val offlineItem = dedupIndex.toOfflineVideoItem(preHit)
                        val updatedJob = repo.markImportTrackReadyAndAddToPlaylist(
                            playlistId = activeTrack.playlistId,
                            trackId = activeTrack.id,
                            position = activeTrack.position,
                            status = ImportTrackStatus.LINKED_EXISTING,
                            offlineItem = offlineItem,
                            resolvedVideoId = preHit.videoId,
                        )
                        PlaylistImportBridge.onTrackReady?.invoke(activeTrack.playlistId, offlineItem)
                        if (updatedJob != null) {
                            updateJobNotification(updatedJob, "Ya en tu teléfono: $displayTrack", force = false)
                            maybeNotifyJobFinished(updatedJob)
                        }
                        return@withPermit
                    }

                    // 2. Resolve YouTube track match if not already resolved (e.g. from Online->Offline conversion)
                    var resolvedVideoId = activeTrack.resolvedVideoId
                    var resolvedUrl = activeTrack.resolvedUrl
                    var thumbUrl = activeTrack.thumbnailUrl

                    if (resolvedUrl.isBlank() && resolvedVideoId.length == 11) {
                        resolvedUrl = "https://www.youtube.com/watch?v=$resolvedVideoId"
                    }

                    if (resolvedUrl.isBlank()) {
                        repo.updateImportTrackProgress(activeTrack.id, ImportTrackStatus.MATCHING, 2f, "Buscando audio…")
                        updateJobNotification(activeJob, "Buscando audio: $displayTrack", force = false)

                        val matched = try {
                            YouTubeTrackMatcher.findBestMatch(
                                innerTube = innerTube,
                                query = activeTrack.searchQuery,
                                expectedDurationSec = activeTrack.durationSec,
                                expectedTitle = activeTrack.title,
                                expectedArtist = activeTrack.artists,
                            )
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            if (handleTrackFailure(activeJob, activeTrack, t)) {
                                breakWorkerLoop = true
                            }
                            return@withPermit
                        }

                        if (matched == null) {
                            repo.updateImportTrackProgress(
                                trackId = activeTrack.id,
                                status = ImportTrackStatus.FAILED,
                                progress = 0f,
                                errorMessage = "No se encontró coincidencia de audio.",
                            )
                            repo.recalculateImportJobCounters(activeTrack.playlistId)?.let { maybeNotifyJobFinished(it) }
                            shouldCooldown = true
                            return@withPermit
                        }

                        resolvedVideoId = matched.videoId
                        resolvedUrl = matched.normalizedUrl
                        thumbUrl = matched.normalizedThumbnailUrl
                        repo.updateImportTrackMatch(activeTrack.id, resolvedVideoId, resolvedUrl, thumbUrl)
                    }

                    // 3. Post-match deduplication by resolved YouTube videoId (D4)
                    if (resolvedVideoId.length == 11) {
                        val vidHit = dedupIndex.findByVideoIdReadable(resolvedVideoId, activeTrack.durationSec)
                        if (vidHit != null) {
                            val offlineItem = dedupIndex.toOfflineVideoItem(vidHit)
                            val updatedJob = repo.markImportTrackReadyAndAddToPlaylist(
                                playlistId = activeTrack.playlistId,
                                trackId = activeTrack.id,
                                position = activeTrack.position,
                                status = ImportTrackStatus.LINKED_EXISTING,
                                offlineItem = offlineItem,
                                resolvedVideoId = resolvedVideoId,
                                resolvedUrl = resolvedUrl,
                                thumbnailUrl = thumbUrl,
                            )
                            PlaylistImportBridge.onTrackReady?.invoke(activeTrack.playlistId, offlineItem)
                            if (updatedJob != null) {
                                updateJobNotification(updatedJob, "Reutilizada: $displayTrack", force = false)
                                maybeNotifyJobFinished(updatedJob)
                            }
                            return@withPermit
                        }
                    }

                    // 4. Download & transcode using shared AudioDownloadExecutor
                    val workDir = File(applicationContext.cacheDir, "dl_tmp_pl_${activeTrack.id}").apply { mkdirs() }
                    val resolver = StreamResolver(fallbackInstanceProvider = { settings.fallbackInstanceUrl })
                    var lastDbUpdateMs = 0L
                    var lastPct = -10f

                    try {
                        var savedFile: MediaStoreSaver.SavedFile? = null
                        var resolvedMeta: AudioDownloadExecutor.CleanMediaMeta? = null
                        var resolvedDurationSec = activeTrack.durationSec
                        var lastError: Throwable? = null

                        for (attempt in 1..AudioDownloadExecutor.MAX_ATTEMPTS) {
                            try {
                                if (attempt > 1) {
                                    repo.updateImportTrackProgress(
                                        activeTrack.id,
                                        ImportTrackStatus.DOWNLOADING,
                                        3f,
                                        "Reintentando ($attempt/${AudioDownloadExecutor.MAX_ATTEMPTS})…",
                                    )
                                    delay(1_500L * attempt)
                                }
                                workDir.listFiles()?.forEach { it.deleteRecursively() }

                                val bundle = resolver.resolve(
                                    resolvedUrl,
                                    forceRefresh = attempt > 1,
                                    preferNewPipeFirst = attempt == 2,
                                )
                                if (bundle.durationSec > 0) resolvedDurationSec = bundle.durationSec
                                val meta = AudioDownloadExecutor.parseCleanMetadata(
                                    bundle = bundle,
                                    fallbackRaw = displayTrack,
                                    preferredTitle = activeTrack.title,
                                    preferredArtist = activeTrack.artists,
                                    preferredAlbum = activeTrack.album,
                                )
                                resolvedMeta = meta

                                val progressCallback: suspend (String, Float, String, String) -> Unit = { phase, pct, speed, eta ->
                                    val now = System.currentTimeMillis()
                                    val status = if (phase == "processing") ImportTrackStatus.PROCESSING else ImportTrackStatus.DOWNLOADING
                                    if (now - lastDbUpdateMs >= 500L || kotlin.math.abs(pct - lastPct) >= 2f) {
                                        lastDbUpdateMs = now
                                        lastPct = pct
                                        repo.updateImportTrackProgress(activeTrack.id, status, pct, speed, eta)
                                        updateJobNotification(
                                            activeJob,
                                            "$displayTrack · ${pct.toInt()}%",
                                            force = false,
                                        )
                                    }
                                }

                                savedFile = when (activeJob.mode) {
                                    DownloadMode.M4A -> AudioDownloadExecutor.executeDirectM4aDownload(
                                        context = applicationContext,
                                        downloader = downloader,
                                        meta = meta,
                                        bundle = bundle,
                                        workDir = workDir,
                                        attempt = attempt,
                                        onProgress = progressCallback,
                                    )
                                    else -> AudioDownloadExecutor.executeMp3Download(
                                        context = applicationContext,
                                        downloader = downloader,
                                        meta = meta,
                                        quality = activeJob.quality.ifBlank { "192k" },
                                        bundle = bundle,
                                        workDir = workDir,
                                        attempt = attempt,
                                        onProgress = progressCallback,
                                    )
                                }
                                break
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                lastError = t
                                if (AudioDownloadExecutor.isNonRetryableError(t)) throw t
                                resolver.invalidate(YouTubeUrlParser.extractVideoId(resolvedUrl).orEmpty())
                                if (attempt >= AudioDownloadExecutor.MAX_ATTEMPTS) throw t
                            }
                        }

                        val saved = savedFile ?: throw (lastError ?: IOException("Error desconocido al descargar."))
                        val meta = resolvedMeta ?: AudioDownloadExecutor.CleanMediaMeta(
                            title = activeTrack.title,
                            artist = activeTrack.artists.ifBlank { "Desconocido" },
                            album = activeTrack.album.ifBlank { activeTrack.title },
                            year = "",
                            displayFileName = displayTrack,
                        )

                        // 5. Atomic commit: canonical local_audio_<mediaId> + fingerprint + local_playlist_items + live queue
                        val mediaId = TrackDedupIndex.extractMediaStoreId(saved.contentUri)
                        val canonicalVideoId = if (mediaId > 0L) "local_audio_$mediaId" else "dl_pl_${activeTrack.id}"
                        val offlineItem = VideoItem(
                            videoId = canonicalVideoId,
                            title = meta.title,
                            channel = meta.artist,
                            durationSec = resolvedDurationSec,
                            durationText = if (resolvedDurationSec > 0) YouTubeUrlParser.formatDuration(resolvedDurationSec) else "",
                            thumbnailUrl = "",
                            isMusic = true,
                            url = saved.contentUri,
                            isLocal = true,
                            isLocalVideo = false,
                            localUri = saved.contentUri,
                            localPath = saved.displayPath,
                            album = meta.album,
                            folderPath = "Music/HyprTube",
                        )

                        val parts = TrackFingerprint.build(meta.artist, meta.title)
                        val fpRecord = TrackFingerprintRecord(
                            id = "fp_${canonicalVideoId}",
                            fingerprint = activeTrack.fingerprint.ifBlank { parts.fingerprint },
                            artistNorm = parts.artistNorm,
                            titleNorm = parts.titleNorm,
                            editionKey = parts.editionKey,
                            videoId = resolvedVideoId,
                            spotifyTrackId = activeTrack.spotifyTrackId,
                            mediaStoreId = mediaId,
                            localItemVideoId = canonicalVideoId,
                            contentUri = saved.contentUri,
                            localPath = saved.displayPath,
                            durationSec = resolvedDurationSec,
                            title = meta.title,
                            artist = meta.artist,
                            album = meta.album,
                        )

                        val updatedJob = repo.markImportTrackReadyAndAddToPlaylist(
                            playlistId = activeTrack.playlistId,
                            trackId = activeTrack.id,
                            position = activeTrack.position,
                            status = ImportTrackStatus.COMPLETED,
                            offlineItem = offlineItem,
                            resolvedVideoId = resolvedVideoId,
                            resolvedUrl = resolvedUrl,
                            thumbnailUrl = thumbUrl,
                            fingerprintRecord = fpRecord,
                        )

                        // Reset consecutive 429 counter on any successful download
                        if (activeJob.consecutiveRateLimits > 0 && updatedJob != null && updatedJob.status.isActive) {
                            repo.updateImportJobStatus(activeJob.playlistId, updatedJob.status, "", 0)
                        }

                        PlaylistImportBridge.onTrackReady?.invoke(activeTrack.playlistId, offlineItem)
                        if (updatedJob != null) {
                            updateJobNotification(updatedJob, "Completada: $displayTrack", force = false)
                            maybeNotifyJobFinished(updatedJob)
                        }
                        shouldCooldown = true
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        if (handleTrackFailure(activeJob, activeTrack, t)) {
                            breakWorkerLoop = true
                        }
                        shouldCooldown = true
                    } finally {
                        runCatching { workDir.deleteRecursively() }
                    }
                }

                if (breakWorkerLoop) break
                if (shouldCooldown && !isStopped) {
                    delay(ANTI_429_COOLDOWN_MS)
                }
            }

            // Ensure final counters are consistent for all touched playlists
            touchedPlaylists.forEach { plId ->
                repo.recalculateImportJobCounters(plId)?.let { maybeNotifyJobFinished(it) }
            }
            // Race-window guard: if another playlist was enqueued right as the loop exited, re-trigger once
            if (!isStopped && repo.getNextPendingImportTrack() != null) {
                val settings = runCatching { settingsStore.getSnapshot() }.getOrElse { dev.jon.hyprtube.model.AppSettings() }
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(if (settings.wifiOnlyDownloads) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build()
                val req = OneTimeWorkRequestBuilder<PlaylistImportWorker>()
                    .setConstraints(constraints)
                    .addTag(UNIQUE_WORK_NAME)
                    .build()
                WorkManager.getInstance(applicationContext)
                    .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
            }
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            if (!promotedToForeground) {
                runCatching { notificationManager.cancel(NOTIF_ID_PROGRESS) }
            }
        }
    }

    /**
     * Handles a track failure and returns true if the worker loop should stop immediately
     * (HTTP 429 circuit breaker or disk/permission error).
     */
    private suspend fun handleTrackFailure(
        job: PlaylistImportJob,
        track: PlaylistImportTrack,
        error: Throwable,
    ): Boolean {
        val friendly = AudioDownloadExecutor.formatFriendlyError(error)

        if (AudioDownloadExecutor.isRateLimitError(error)) {
            val nextConsecutive = job.consecutiveRateLimits + 1
            if (nextConsecutive >= CIRCUIT_BREAKER_THRESHOLD) {
                // Keep track PENDING so resuming picks it right back up
                repo.updateImportTrackProgress(track.id, ImportTrackStatus.PENDING, 0f, "", "", "")
                repo.updateImportJobStatus(
                    playlistId = job.playlistId,
                    status = ImportJobStatus.PAUSED,
                    pauseReason = "Pausada por límite temporal (HTTP 429). Espera unos minutos y reanuda.",
                    consecutiveRateLimits = nextConsecutive,
                )
                postSummaryNotification(
                    notifId = summaryNotifIdFor(job.playlistId),
                    title = "Importación pausada: ${job.name}",
                    body = "Límite temporal (HTTP 429). Espera unos minutos y pulsa Reanudar en Descargas.",
                )
                return true
            } else {
                repo.updateImportTrackProgress(track.id, ImportTrackStatus.FAILED, 0f, "", "", friendly)
                repo.updateImportJobStatus(
                    playlistId = job.playlistId,
                    status = job.status,
                    pauseReason = "",
                    consecutiveRateLimits = nextConsecutive,
                )
                repo.recalculateImportJobCounters(job.playlistId)?.let { maybeNotifyJobFinished(it) }
                return false
            }
        }

        if (AudioDownloadExecutor.isDiskOrPermissionError(error)) {
            repo.updateImportTrackProgress(track.id, ImportTrackStatus.PENDING, 0f, "", "", "")
            repo.updateImportJobStatus(
                playlistId = job.playlistId,
                status = ImportJobStatus.PAUSED,
                pauseReason = friendly,
                consecutiveRateLimits = job.consecutiveRateLimits,
            )
            postSummaryNotification(
                notifId = summaryNotifIdFor(job.playlistId),
                title = "Importación pausada: ${job.name}",
                body = friendly,
            )
            return true
        }

        repo.updateImportTrackProgress(track.id, ImportTrackStatus.FAILED, 0f, "", "", friendly)
        repo.recalculateImportJobCounters(job.playlistId)?.let { maybeNotifyJobFinished(it) }
        return false
    }

    private fun maybeNotifyJobFinished(job: PlaylistImportJob) {
        if (!job.status.isFinished || job.status == ImportJobStatus.CANCELLED) return
        if (!completedNotifiedJobs.add(job.playlistId)) return
        val parts = buildList {
            if (job.completedCount > 0) add("${job.completedCount} descargadas")
            if (job.linkedExistingCount > 0) add("${job.linkedExistingCount} ya en tu teléfono")
            if (job.failedCount > 0) add("${job.failedCount} con error")
        }
        val summary = parts.joinToString(", ").ifBlank { "${job.readyCount} pistas listas" }
        postSummaryNotification(
            notifId = summaryNotifIdFor(job.playlistId),
            title = "Playlist \"${job.name}\" lista",
            body = summary,
        )
    }

    private fun isActiveNetworkMetered(): Boolean {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return cm.isActiveNetworkMetered
    }

    private fun hasMinimumFreeSpaceMb(minMb: Long): Boolean = runCatching {
        val dir = applicationContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: applicationContext.filesDir
        val stat = StatFs(dir.absolutePath)
        val availableMb = stat.availableBytes / (1024L * 1024L)
        availableMb >= minMb
    }.getOrDefault(true)

    private fun rescheduleForUnmetered() {
        val req = OneTimeWorkRequestBuilder<PlaylistImportWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .addTag(UNIQUE_WORK_NAME)
            .build()
        WorkManager.getInstance(applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (notificationManager.getNotificationChannel(MediaDownloadWorker.DOWNLOAD_PROGRESS_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    MediaDownloadWorker.DOWNLOAD_PROGRESS_CHANNEL_ID,
                    "Progreso de descargas",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Barra de progreso en vivo para descargas"
                    setShowBadge(false)
                }
                notificationManager.createNotificationChannel(ch)
            }
            if (notificationManager.getNotificationChannel(MediaDownloadWorker.DOWNLOAD_RESULT_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    MediaDownloadWorker.DOWNLOAD_RESULT_CHANNEL_ID,
                    "Descargas finalizadas y errores",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Avisos cuando una descarga o playlist termina"
                    setShowBadge(true)
                }
                notificationManager.createNotificationChannel(ch)
            }
        }
    }

    private fun buildProgressNotification(
        title: String,
        subtitle: String,
        progress: Int,
        indeterminate: Boolean = false,
    ): Notification {
        val cancelPendingIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        return NotificationCompat.Builder(applicationContext, MediaDownloadWorker.DOWNLOAD_PROGRESS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progress.coerceIn(0, 100), indeterminate)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Detener", cancelPendingIntent)
            .build()
    }

    private fun createForegroundInfo(notifId: Int, notification: Notification): ForegroundInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }

    private suspend fun promoteToForegroundOnce(notifId: Int, notification: Notification) {
        val info = createForegroundInfo(notifId, notification)
        val ok = runCatching { setForeground(info) }.isSuccess
        promotedToForeground = ok
        if (!ok) {
            runCatching { notificationManager.notify(notifId, notification) }
        }
    }

    private fun updateJobNotification(job: PlaylistImportJob, detail: String, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastNotifUpdateMs) < 550L) return
        lastNotifUpdateMs = now
        val pct = (job.progressFraction * 100f).toInt().coerceIn(0, 100)
        val title = "${job.name} (${job.readyCount}/${job.totalCount})"
        val notif = buildProgressNotification(title, detail, pct, indeterminate = false)
        runCatching { notificationManager.notify(NOTIF_ID_PROGRESS, notif) }
    }

    private fun postSummaryNotification(notifId: Int, title: String, body: String) {
        val launchIntent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingOpen = launchIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                notifId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notif = NotificationCompat.Builder(applicationContext, MediaDownloadWorker.DOWNLOAD_RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setOngoing(false)
            .apply { if (pendingOpen != null) setContentIntent(pendingOpen) }
            .build()
        runCatching { notificationManager.notify(notifId, notif) }
    }

    private fun summaryNotifIdFor(playlistId: String): Int =
        ((playlistId.hashCode() and 0x7fffffff) % 50_000) + 190_000

    companion object {
        const val UNIQUE_WORK_NAME = "hyprtube_playlist_import_runner"
        private const val NOTIF_ID_PROGRESS = 1_900
        private const val MIN_FREE_SPACE_MB = 50L
        private const val CIRCUIT_BREAKER_THRESHOLD = 2
        private const val ANTI_429_COOLDOWN_MS = 2_200L
    }
}
