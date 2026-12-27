package dev.jon.hyprtube.download

import dev.jon.hyprtube.extractor.SharedHttpClient
import dev.jon.hyprtube.model.YouTubeUrlParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Chunked Range-based HTTP downloader (~1 MB ranges) with live speed/ETA reporting,
 * strict HTTP 429/403/404/410 fail-fast handling (respecting Retry-After),
 * progressive retry backoff on transient errors, and instant cancellation cleanup.
 */
class ChunkedDownloader(
    private val http: OkHttpClient = SharedHttpClient.downloadClient,
) {
    data class ProgressSample(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val fraction: Float,
        val speedText: String,
        val etaText: String,
    )

    suspend fun downloadToFile(
        url: String,
        headers: Map<String, String>,
        destinationPartFile: File,
        expectedTotalBytes: Long = 0L,
        onProgress: suspend (ProgressSample) -> Unit = {},
    ): Long {
        destinationPartFile.parentFile?.mkdirs()
        var totalBytes = expectedTotalBytes
        if (totalBytes <= 0L) {
            totalBytes = probeContentLength(url, headers)
        }

        val startTimeMs = System.currentTimeMillis()
        var lastEmitMs = 0L
        var downloaded = 0L

        BufferedOutputStream(FileOutputStream(destinationPartFile), 128 * 1024).use { out ->
            if (totalBytes > PLAYBACK_COOP_CHUNK_SIZE_BYTES) {
                var offset = 0L
                val buf = ByteArray(64 * 1024)
                while (offset < totalBytes) {
                    currentCoroutineContext().ensureActive()
                    val playbackActive = DownloadGate.isOnlinePlaybackActive()
                    val chunkStep = if (playbackActive) PLAYBACK_COOP_CHUNK_SIZE_BYTES else CHUNK_SIZE_BYTES
                    val end = (offset + chunkStep - 1L).coerceAtMost(totalBytes - 1L)
                    var attempt = 0
                    var chunkDone = false
                    var lastErr: Throwable? = null
                    while (attempt < MAX_CHUNK_ATTEMPTS && !chunkDone) {
                        if (offset > end) {
                            chunkDone = true
                            break
                        }
                        attempt++
                        currentCoroutineContext().ensureActive()
                        if (attempt > 1) {
                            delay(600L * attempt)
                        }
                        try {
                            val req = Request.Builder()
                                .url(url)
                                .header("Range", "bytes=$offset-$end")
                                .apply {
                                    headers.forEach { (k, v) -> header(k, v) }
                                    if (!headers.containsKey("User-Agent")) {
                                        header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
                                    }
                                }
                                .get()
                                .build()
                            http.newCall(req).execute().use { resp ->
                                throwIfFatalHttpStatus(resp.code, resp.header("Retry-After"), "al descargar fragmento")
                                if (!resp.isSuccessful && resp.code != 206) {
                                    throw IOException("HTTP ${resp.code} al descargar fragmento")
                                }
                                val body = resp.body ?: throw IOException("Respuesta vacía")
                                body.byteStream().use { stream ->
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        val read = stream.read(buf)
                                        if (read <= 0) break
                                        out.write(buf, 0, read)
                                        downloaded += read
                                        offset += read
                                        val now = System.currentTimeMillis()
                                        if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                            lastEmitMs = now
                                            onProgress(buildSample(downloaded, totalBytes, startTimeMs, now))
                                        }
                                    }
                                }
                            }
                            chunkDone = true
                            // Yield briefly between chunks while online playback is active so ExoPlayer
                            // always gets radio/bandwidth priority and never stalls or rebuffers.
                            if (playbackActive && offset < totalBytes) {
                                delay(PLAYBACK_COOP_YIELD_MS)
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: HttpStatusException) {
                            // Never hammer the same URL on 403/404/410/429
                            throw e
                        } catch (e: Throwable) {
                            lastErr = e
                            if (attempt >= MAX_CHUNK_ATTEMPTS) throw e
                        }
                    }
                    if (!chunkDone && lastErr != null) throw lastErr
                }
            } else {
                // Single streaming download
                val req = Request.Builder()
                    .url(url)
                    .apply {
                        headers.forEach { (k, v) -> header(k, v) }
                        if (!headers.containsKey("User-Agent")) {
                            header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
                        }
                    }
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    throwIfFatalHttpStatus(resp.code, resp.header("Retry-After"), "al descargar")
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} al descargar")
                    val body = resp.body ?: throw IOException("Respuesta vacía")
                    if (totalBytes <= 0L) totalBytes = body.contentLength().coerceAtLeast(0L)
                    val buf = ByteArray(64 * 1024)
                    body.byteStream().use { stream ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = stream.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                lastEmitMs = now
                                onProgress(buildSample(downloaded, totalBytes, startTimeMs, now))
                            }
                        }
                    }
                }
            }
            out.flush()
        }

        if (downloaded <= 0L) {
            throw IOException("El archivo descargado está vacío (0 bytes).")
        }

        val now = System.currentTimeMillis()
        onProgress(buildSample(downloaded, totalBytes.coerceAtLeast(downloaded), startTimeMs, now))
        return downloaded
    }

    private fun probeContentLength(url: String, headers: Map<String, String>): Long {
        val req = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-0")
            .apply {
                headers.forEach { (k, v) -> header(k, v) }
                if (!headers.containsKey("User-Agent")) {
                    header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
                }
            }
            .get()
            .build()
        return try {
            http.newCall(req).execute().use { resp ->
                throwIfFatalHttpStatus(resp.code, resp.header("Retry-After"), "al consultar tamaño")
                val cr = resp.header("Content-Range")
                if (cr != null && cr.contains('/')) {
                    cr.substringAfterLast('/').trim().toLongOrNull() ?: 0L
                } else {
                    resp.header("Content-Length")?.toLongOrNull() ?: 0L
                }
            }
        } catch (e: HttpStatusException) {
            // Propagate 403/404/410/429 immediately instead of retrying the same blocked URL
            throw e
        } catch (_: Throwable) {
            0L
        }
    }

    private fun throwIfFatalHttpStatus(code: Int, retryAfterHeader: String?, contextLabel: String) {
        if (code == 403 || code == 404 || code == 410 || code == 429) {
            val retryAfterSec = retryAfterHeader?.trim()?.toLongOrNull()
            throw HttpStatusException(
                code = code,
                message = "HTTP $code $contextLabel",
                retryAfterSec = retryAfterSec,
            )
        }
    }

    private fun buildSample(downloaded: Long, total: Long, startMs: Long, nowMs: Long): ProgressSample {
        val elapsedSec = ((nowMs - startMs).coerceAtLeast(100L)) / 1000.0
        val speedBps = downloaded / elapsedSec
        val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        val remainingSec = if (total > downloaded && speedBps > 1.0) {
            (total - downloaded) / speedBps
        } else {
            0.0
        }
        return ProgressSample(
            bytesDownloaded = downloaded,
            totalBytes = total,
            fraction = frac,
            speedText = YouTubeUrlParser.formatSpeed(speedBps),
            etaText = YouTubeUrlParser.formatEta(remainingSec),
        )
    }

    companion object {
        private const val CHUNK_SIZE_BYTES = 1L * 1024L * 1024L
        private const val PLAYBACK_COOP_CHUNK_SIZE_BYTES = 512L * 1024L
        private const val PLAYBACK_COOP_YIELD_MS = 35L
        private const val MAX_CHUNK_ATTEMPTS = 3
        private const val PROGRESS_EMIT_INTERVAL_MS = 450L
    }

    class HttpStatusException(
        val code: Int,
        message: String,
        val retryAfterSec: Long? = null,
    ) : IOException(message)
}
