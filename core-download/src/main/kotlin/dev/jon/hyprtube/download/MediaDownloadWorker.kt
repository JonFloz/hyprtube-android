package dev.jon.hyprtube.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.jon.hyprtube.extractor.RateLimitException
import dev.jon.hyprtube.extractor.SharedHttpClient
import dev.jon.hyprtube.extractor.StreamResolver
import dev.jon.hyprtube.model.AudioFormatOption
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.DownloadStatus
import dev.jon.hyprtube.model.FormatOption
import dev.jon.hyprtube.model.StreamBundle
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.storage.HyprTubeDatabase
import dev.jon.hyprtube.storage.LibraryRepository
import dev.jon.hyprtube.storage.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Resilient foreground WorkManager download worker executing native MP4 (MediaMuxer),
 * MP3 (MediaCodec + libmp3lame + UTF-16 ID3v2.3 + square 600x600 JPEG cover), and M4A downloads.
 * Features live Android status-bar progress notifications + Cancel button, Completed/Error notifications,
 * and automatic 3-attempt recovery with stream rotation & fresh re-resolution on HTTP 403/network errors.
 */
class MediaDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val db = HyprTubeDatabase.getInstance(appContext)
    private val settingsStore = SettingsStore(appContext)
    private val repo = LibraryRepository(db, settingsStore)
    private val downloader = ChunkedDownloader()
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private var lastNotifUpdateMs: Long = 0L
    private var promotedToForeground: Boolean = false

    override suspend fun getForegroundInfo(): ForegroundInfo {
        ensureNotificationChannels()
        val rawTitle = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "HyprTube" }
        val taskId = inputData.getString(KEY_TASK_ID).orEmpty()
        val notifId = progressNotifIdFor(taskId)
        val notif = buildProgressNotification(rawTitle, "Preparando descarga…", 0, indeterminate = true)
        return createForegroundInfo(notifId, notif)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val taskId = inputData.getString(KEY_TASK_ID) ?: return@withContext Result.failure()
        val videoUrl = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val rawTitle = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "HyprTube" }
        val mode = DownloadMode.fromKey(inputData.getString(KEY_MODE))
        val quality = inputData.getString(KEY_QUALITY).orEmpty().ifBlank { "1080" }

        val workDir = File(applicationContext.cacheDir, "dl_tmp_$taskId").apply { mkdirs() }
        val progressNotifId = progressNotifIdFor(taskId)
        val resultNotifId = progressNotifId + 100_000

        // Abort before waiting if the task was already cancelled or deleted while queued
        val initialTask = repo.getDownloadTask(taskId)
        if (initialTask == null || initialTask.status == DownloadStatus.CANCELLED) {
            runCatching { workDir.deleteRecursively() }
            return@withContext Result.success()
        }

        // Strict sequential concurrency (max 1 active download at a time) shared with PlaylistImportWorker
        try {
            DownloadGate.semaphore.withPermit {
                val activeTask = repo.getDownloadTask(taskId)
                if (activeTask == null || activeTask.status == DownloadStatus.CANCELLED) {
                    return@withPermit
                }

                ensureNotificationChannels()
                val initNotif = buildProgressNotification(rawTitle, "Iniciando descarga…", 0, indeterminate = true)
                promoteToForegroundOnce(progressNotifId, initNotif)
                repo.updateDownloadProgress(taskId, DownloadStatus.DOWNLOADING, 1f, "", "")

                val settings = settingsStore.getSnapshot()
                val resolver = StreamResolver(fallbackInstanceProvider = { settings.fallbackInstanceUrl })

                var lastError: Throwable? = null
                var savedResult: Pair<String, MediaStoreSaver.SavedFile>? = null

                for (attempt in 1..MAX_ATTEMPTS) {
                    try {
                        if (attempt > 1) {
                            val retryMsg = "Reintentando descarga ($attempt/$MAX_ATTEMPTS)…"
                            repo.updateDownloadProgress(taskId, DownloadStatus.DOWNLOADING, 2f, retryMsg, "")
                            updateProgressNotification(progressNotifId, rawTitle, retryMsg, 2, force = true)
                            delay(1_500L * attempt)
                        }

                        // Clean scratch dir before each attempt
                        workDir.listFiles()?.forEach { it.deleteRecursively() }

                        val forceFresh = attempt > 1
                        // Attempt 1: reuse PlayerController's shared StreamResolver cache (0 YouTube hits!)
                        // or resolve with single-POST DirectInnerTube (~250ms, minimal 429 risk).
                        // Attempt 2: fresh NewPipe fallback. Attempt 3: fresh DirectInnerTube + muxed fallback.
                        val preferNewPipe = attempt == 2
                        val bundle = resolver.resolve(
                            videoUrl,
                            forceRefresh = forceFresh,
                            preferNewPipeFirst = preferNewPipe,
                        )

                        val meta = AudioDownloadExecutor.parseCleanMetadata(bundle, rawTitle)
                        val safeFileName = YouTubeUrlParser.sanitizeFileName(meta.displayFileName)

                        val saved = when (mode) {
                            DownloadMode.MP4 -> executeMp4Download(
                                taskId = taskId,
                                notifId = progressNotifId,
                                safeTitle = safeFileName,
                                cleanTitle = meta.title,
                                quality = quality,
                                bundle = bundle,
                                workDir = workDir,
                                attempt = attempt,
                            )
                            DownloadMode.MP3 -> {
                                val res = AudioDownloadExecutor.executeMp3Download(
                                    context = applicationContext,
                                    downloader = downloader,
                                    meta = meta,
                                    quality = quality,
                                    bundle = bundle,
                                    workDir = workDir,
                                    attempt = attempt,
                                ) { phase, pct, speed, eta ->
                                    val st = if (phase == "processing") DownloadStatus.PROCESSING else DownloadStatus.DOWNLOADING
                                    repo.updateDownloadProgress(taskId, st, pct, speed, eta)
                                    val sub = if (phase == "processing") {
                                        "Codificando MP3 ($quality) · ${pct.toInt()}%"
                                    } else {
                                        buildString {
                                            append("Descargando audio · ${pct.toInt()}%")
                                            if (speed.isNotBlank()) append(" · $speed")
                                            if (eta.isNotBlank()) append(" · ETA $eta")
                                        }
                                    }
                                    updateProgressNotification(progressNotifId, meta.title, sub, pct.toInt())
                                }
                                repo.updateDownloadProgress(
                                    id = taskId,
                                    status = DownloadStatus.COMPLETED,
                                    progress = 100f,
                                    speed = "",
                                    eta = "",
                                    outputPath = res.displayPath,
                                    contentUri = res.contentUri,
                                    error = "",
                                )
                                res
                            }
                            DownloadMode.M4A -> {
                                val res = AudioDownloadExecutor.executeDirectM4aDownload(
                                    context = applicationContext,
                                    downloader = downloader,
                                    meta = meta,
                                    bundle = bundle,
                                    workDir = workDir,
                                    attempt = attempt,
                                ) { _, pct, speed, eta ->
                                    repo.updateDownloadProgress(taskId, DownloadStatus.DOWNLOADING, pct, speed, eta)
                                    updateProgressNotification(progressNotifId, meta.title, "Descargando M4A · ${pct.toInt()}%", pct.toInt())
                                }
                                repo.updateDownloadProgress(
                                    id = taskId,
                                    status = DownloadStatus.COMPLETED,
                                    progress = 100f,
                                    speed = "",
                                    eta = "",
                                    outputPath = res.displayPath,
                                    contentUri = res.contentUri,
                                    error = "",
                                )
                                res
                            }
                        }

                        savedResult = meta.title to saved
                        break
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        lastError = t
                        // Never retry in a fast loop on HTTP 429 / anti-bot / 404 / 410 / disk full / permission errors
                        if (AudioDownloadExecutor.isNonRetryableError(t)) {
                            throw t
                        }
                        // Do NOT invalidate the shared cache here (would evict active PlayerController streams);
                        // attempt > 1 already passes forceRefresh = true to fetch fresh URLs cleanly.
                        if (attempt >= MAX_ATTEMPTS) throw t
                    }
                }

                val (doneTitle, saved) = savedResult ?: throw (lastError ?: IOException("Error desconocido"))
                if (!promotedToForeground) {
                    runCatching { notificationManager.cancel(progressNotifId) }
                }
                postCompletionNotification(
                    notifId = resultNotifId,
                    title = doneTitle,
                    savedPath = saved.displayPath,
                    contentUri = saved.contentUri,
                    mode = mode,
                )
            }
            Result.success()
        } catch (ce: CancellationException) {
            if (!promotedToForeground) {
                runCatching { notificationManager.cancel(progressNotifId) }
            }
            val stillPresent = repo.getDownloadTask(taskId) != null
            if (stillPresent) {
                repo.updateDownloadProgress(taskId, DownloadStatus.CANCELLED, 0f, "", "", error = "")
            }
            throw ce
        } catch (t: Throwable) {
            if (!promotedToForeground) {
                runCatching { notificationManager.cancel(progressNotifId) }
            }
            val errMsg = AudioDownloadExecutor.formatFriendlyError(t)
            repo.updateDownloadProgress(
                id = taskId,
                status = DownloadStatus.ERROR,
                progress = 0f,
                speed = "",
                eta = "",
                error = errMsg,
            )
            postErrorNotification(resultNotifId, rawTitle, errMsg)
            Result.failure()
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    private suspend fun executeMp4Download(
        taskId: String,
        notifId: Int,
        safeTitle: String,
        cleanTitle: String,
        quality: String,
        bundle: StreamBundle,
        workDir: File,
        attempt: Int,
    ): MediaStoreSaver.SavedFile {
        val targetHeight = quality.filter(Char::isDigit).toIntOrNull() ?: 1080
        val (videoFmt, audioFmt) = pickMp4StreamsForAttempt(bundle, targetHeight, attempt)
        if (videoFmt == null || videoFmt.url.isBlank()) {
            throw IOException("No hay stream de video disponible para ${targetHeight}p.")
        }

        val videoPart = File(workDir, "video.part")
        val audioPart = if (audioFmt != null) File(workDir, "audio.part") else null

        val videoWeight = if (audioPart != null) 75f else 90f
        downloader.downloadToFile(
            url = videoFmt.url,
            headers = bundle.httpHeaders,
            destinationPartFile = videoPart,
            expectedTotalBytes = videoFmt.filesizeApprox,
        ) { sample ->
            val pct = (sample.fraction * videoWeight).coerceIn(1f, videoWeight)
            repo.updateDownloadProgress(taskId, DownloadStatus.DOWNLOADING, pct, sample.speedText, sample.etaText)
            val sub = buildString {
                append("${pct.toInt()}%")
                if (sample.speedText.isNotBlank()) append(" · ${sample.speedText}")
                if (sample.etaText.isNotBlank()) append(" · ETA ${sample.etaText}")
            }
            updateProgressNotification(notifId, cleanTitle, "Descargando MP4 · $sub", pct.toInt())
        }

        if (audioPart != null && audioFmt != null) {
            downloader.downloadToFile(
                url = audioFmt.url,
                headers = bundle.httpHeaders,
                destinationPartFile = audioPart,
                expectedTotalBytes = audioFmt.filesizeApprox,
            ) { sample ->
                val pct = (75f + sample.fraction * 15f).coerceIn(75f, 90f)
                repo.updateDownloadProgress(taskId, DownloadStatus.DOWNLOADING, pct, sample.speedText, sample.etaText)
                updateProgressNotification(notifId, cleanTitle, "Descargando audio · ${pct.toInt()}%", pct.toInt())
            }
        }

        repo.updateDownloadProgress(taskId, DownloadStatus.PROCESSING, 91f, "Uniendo MP4…", "")
        updateProgressNotification(notifId, cleanTitle, "Empaquetando video…", 92, force = true)

        val muxBase = File(workDir, "muxed_output")
        val muxed = Mp4Muxer.muxVideoAndAudio(
            videoFile = videoPart,
            audioFile = audioPart,
            outputBaseFileNoExt = muxBase,
        ) { frac ->
            val pct = 91f + frac * 7f
            repo.updateDownloadProgress(taskId, DownloadStatus.PROCESSING, pct, "Uniendo…", "")
        }

        val finalName = "$safeTitle [${videoFmt.standardHeight}p].${muxed.extension}"
        val saved = MediaStoreSaver.saveToPublicMedia(
            context = applicationContext,
            sourceFile = muxed.file,
            displayName = finalName,
            mimeType = muxed.mimeType,
            isAudio = false,
            title = cleanTitle,
        )

        repo.updateDownloadProgress(
            id = taskId,
            status = DownloadStatus.COMPLETED,
            progress = 100f,
            speed = "",
            eta = "",
            outputPath = saved.displayPath,
            contentUri = saved.contentUri,
            error = "",
        )
        return saved
    }

    private fun pickMp4StreamsForAttempt(
        bundle: StreamBundle,
        targetHeight: Int,
        attempt: Int,
    ): Pair<FormatOption?, AudioFormatOption?> {
        if (attempt == 3) {
            // Final attempt: prefer progressive muxed stream (most resilient against DASH 403)
            val muxed = bundle.formats
                .filter { it.hasAudio && it.url.isNotBlank() }
                .maxByOrNull { it.height }
            if (muxed != null) return muxed to null
        }
        val (v, a) = bundle.selectDownloadStreamsForMp4(targetHeight)
        if (attempt == 2 && v != null && a != null) {
            // Rotate ONLY to a codec-compatible audio stream (Opus for VP9, AAC/M4A for H.264/MP4)
            val altAudio = bundle.audioFormats.firstOrNull {
                it.url.isNotBlank() && it.url != a.url && (if (v.isVp9) it.isOpusWebm else it.isAacM4a)
            }
            return v to (altAudio ?: a)
        }
        return v to a
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (notificationManager.getNotificationChannel(DOWNLOAD_PROGRESS_CHANNEL_ID) == null) {
                val progressChannel = NotificationChannel(
                    DOWNLOAD_PROGRESS_CHANNEL_ID,
                    "Progreso de descargas",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Barra de progreso en vivo para descargas MP4/MP3"
                    setShowBadge(false)
                }
                notificationManager.createNotificationChannel(progressChannel)
            }
            if (notificationManager.getNotificationChannel(DOWNLOAD_RESULT_CHANNEL_ID) == null) {
                val resultChannel = NotificationChannel(
                    DOWNLOAD_RESULT_CHANNEL_ID,
                    "Descargas finalizadas y errores",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Avisos cuando una descarga termina o falla"
                    setShowBadge(true)
                }
                notificationManager.createNotificationChannel(resultChannel)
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
        return NotificationCompat.Builder(applicationContext, DOWNLOAD_PROGRESS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progress.coerceIn(0, 100), indeterminate)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancelar", cancelPendingIntent)
            .build()
    }

    private fun progressNotifIdFor(taskId: String): Int =
        ((taskId.hashCode() and 0x7fffffff) % 80_000) + 2_000

    private fun createForegroundInfo(notifId: Int, notification: Notification): ForegroundInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    private suspend fun promoteToForegroundOnce(notifId: Int, notification: Notification) {
        val info = createForegroundInfo(notifId, notification)
        val ok = runCatching { setForeground(info) }.isSuccess
        promotedToForeground = ok
        if (!ok) {
            // Fallback when Android 12-16 blocks background FGS promotion
            runCatching { notificationManager.notify(notifId, notification) }
        }
    }

    private fun updateProgressNotification(
        notifId: Int,
        title: String,
        subtitle: String,
        progress: Int,
        force: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastNotifUpdateMs) < 450L) return
        lastNotifUpdateMs = now
        val notif = buildProgressNotification(title, subtitle, progress, indeterminate = false)
        // Update existing foreground/progress notification directly via NotificationManager
        // (avoids hammering SystemForegroundService.onStartCommand on every tick!)
        runCatching { notificationManager.notify(notifId, notif) }
    }

    private fun postCompletionNotification(
        notifId: Int,
        title: String,
        savedPath: String,
        contentUri: String,
        mode: DownloadMode,
    ) {
        val mime = when (mode) {
            DownloadMode.MP4 -> if (savedPath.endsWith(".webm", true)) "video/webm" else "video/mp4"
            DownloadMode.MP3 -> "audio/mpeg"
            DownloadMode.M4A -> "audio/*"
        }
        val viewIntent = if (contentUri.isNotBlank() && contentUri.startsWith("content://")) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(contentUri), mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            null
        }
        val openIntent = if (viewIntent != null && viewIntent.resolveActivity(applicationContext.packageManager) != null) {
            viewIntent
        } else {
            applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
        val pendingOpen = openIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                notifId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notif = NotificationCompat.Builder(applicationContext, DOWNLOAD_RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Descarga completada")
            .setContentText("$title · $savedPath")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title\nGuardado en $savedPath"))
            .setGroup(DOWNLOAD_RESULT_GROUP)
            .setAutoCancel(true)
            .setOngoing(false)
            .apply { if (pendingOpen != null) setContentIntent(pendingOpen) }
            .build()
        runCatching { notificationManager.notify(notifId, notif) }
    }

    private fun postErrorNotification(notifId: Int, title: String, reason: String) {
        val launchIntent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingLaunch = launchIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                notifId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notif = NotificationCompat.Builder(applicationContext, DOWNLOAD_RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Error en la descarga")
            .setContentText("$title: $reason")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title\n$reason"))
            .setGroup(DOWNLOAD_RESULT_GROUP)
            .setAutoCancel(true)
            .setOngoing(false)
            .apply { if (pendingLaunch != null) setContentIntent(pendingLaunch) }
            .build()
        runCatching { notificationManager.notify(notifId, notif) }
    }

    companion object {
        const val DOWNLOAD_PROGRESS_CHANNEL_ID = "hyprtube_downloads_progress"
        const val DOWNLOAD_RESULT_CHANNEL_ID = "hyprtube_downloads_result"
        private const val DOWNLOAD_RESULT_GROUP = "hyprtube_downloads_completed_group"
        const val KEY_TASK_ID = "task_id"
        const val KEY_URL = "url"
        const val KEY_TITLE = "title"
        const val KEY_MODE = "mode"
        const val KEY_QUALITY = "quality"
        private const val MAX_ATTEMPTS = 3
    }
}
