package dev.jon.hyprtube.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.jon.hyprtube.extractor.RateLimitException
import dev.jon.hyprtube.extractor.SharedHttpClient
import dev.jon.hyprtube.model.AudioFormatOption
import dev.jon.hyprtube.model.StreamBundle
import dev.jon.hyprtube.model.YouTubeUrlParser
import kotlinx.coroutines.CancellationException
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Shared audio download, transcode (MediaCodec + libmp3lame + UTF-16 ID3v2.3 + 600x600 square JPEG),
 * metadata cleanup, and error classification logic used by both MediaDownloadWorker and PlaylistImportWorker.
 */
internal object AudioDownloadExecutor {

    const val MAX_ATTEMPTS = 3

    private val NOISE_SUFFIX_REGEX = Regex(
        """\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|visualizer|lyric\s*video)|lyric\s*video|lyrics|audio|hd|4k|hq|mv|video\s*oficial|audio\s*oficial)\s*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )

    data class CleanMediaMeta(
        val title: String,
        val artist: String,
        val album: String,
        val year: String,
        val displayFileName: String,
    )

    data class AudioDownloadCandidate(
        val url: String,
        val filesizeApprox: Long,
    )

    fun parseCleanMetadata(
        bundle: StreamBundle,
        fallbackRaw: String,
        preferredTitle: String = "",
        preferredArtist: String = "",
        preferredAlbum: String = "",
        preferredYear: String = "",
    ): CleanMediaMeta {
        val raw = bundle.title.ifBlank { fallbackRaw }.trim()
        val stripped = NOISE_SUFFIX_REGEX.replace(raw, "").replace(Regex("""\s+"""), " ").trim()
        val cleanFull = stripped.ifBlank { raw }

        var parsedArtist = preferredArtist.trim().ifBlank { bundle.artist.trim() }
        var parsedTitle = preferredTitle.trim().ifBlank { bundle.track.trim().ifBlank { cleanFull } }

        if (parsedArtist.isBlank() && cleanFull.contains(" - ")) {
            val parts = cleanFull.split(" - ", limit = 2)
            val left = parts[0].trim()
            val right = parts[1].trim()
            if (left.length in 2..48 && right.isNotBlank()) {
                parsedArtist = left
                parsedTitle = right
            }
        }
        if (parsedArtist.isBlank()) {
            parsedArtist = bundle.channel.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
        }

        // CRITICAL: Never use a shared generic "HyprTube" album name!
        // Android MediaStore & LocalArtworkHelper cache album art per ALBUM name — unique album per track
        // guarantees cover art never collides across different tracks.
        val uniqueAlbum = preferredAlbum.trim()
            .ifBlank { bundle.album.trim() }
            .ifBlank { parsedTitle }

        val displayFile = if (preferredArtist.isNotBlank() && preferredTitle.isNotBlank()) {
            "${preferredArtist.trim()} - ${preferredTitle.trim()}"
        } else {
            cleanFull
        }

        return CleanMediaMeta(
            title = parsedTitle,
            artist = parsedArtist.ifBlank { "Desconocido" },
            album = uniqueAlbum,
            year = preferredYear.trim().ifBlank { bundle.releaseYear },
            displayFileName = displayFile,
        )
    }

    suspend fun executeMp3Download(
        context: Context,
        downloader: ChunkedDownloader,
        meta: CleanMediaMeta,
        quality: String,
        bundle: StreamBundle,
        workDir: File,
        attempt: Int,
        onProgress: suspend (phase: String, percent: Float, speed: String, eta: String) -> Unit,
    ): MediaStoreSaver.SavedFile {
        val audioCandidates = buildAudioDownloadCandidates(bundle, attempt)
        if (audioCandidates.isEmpty()) {
            throw IOException("No hay pista de audio disponible.")
        }

        val rawMp3 = File(workDir, "encoded_raw.mp3")
        var lastTranscodeError: Throwable? = null
        var succeeded = false

        for ((candIdx, cand) in audioCandidates.withIndex()) {
            val audioPart = File(workDir, "audio_src_$candIdx.part")
            if (audioPart.exists()) audioPart.delete()
            if (rawMp3.exists()) rawMp3.delete()

            try {
                downloader.downloadToFile(
                    url = cand.url,
                    headers = bundle.httpHeaders,
                    destinationPartFile = audioPart,
                    expectedTotalBytes = cand.filesizeApprox,
                ) { sample ->
                    val pct = (sample.fraction * 60f).coerceIn(1f, 60f)
                    onProgress("downloading", pct, sample.speedText, sample.etaText)
                }

                onProgress("processing", 62f, "Codificando MP3 ($quality)…", "")

                AudioToMp3Transcoder.transcodeToMp3(
                    inputAudioFile = audioPart,
                    rawMp3OutputFile = rawMp3,
                    quality = quality,
                ) { frac ->
                    val pct = (62f + frac * 33f).coerceIn(62f, 95f)
                    onProgress("processing", pct, "Codificando MP3 ($quality)…", "")
                }

                succeeded = true
                break
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastTranscodeError = t
                runCatching { audioPart.delete() }
                if (isNonRetryableError(t) || candIdx == audioCandidates.lastIndex) {
                    throw t
                }
            }
        }

        if (!succeeded) {
            throw (lastTranscodeError ?: IOException("Error al convertir audio a MP3 ($quality)."))
        }

        val coverBytes = fetchSquareCoverJpeg(bundle.videoId, bundle.bestThumbnail)
        val taggedMp3 = File(workDir, "tagged.mp3")
        Id3v2Tagger.writeTaggedMp3(
            rawMp3File = rawMp3,
            taggedOutputFile = taggedMp3,
            title = meta.title,
            artist = meta.artist,
            album = meta.album,
            year = meta.year,
            coverJpegBytes = coverBytes,
        )

        val safeTitle = YouTubeUrlParser.sanitizeFileName(meta.displayFileName)
        return MediaStoreSaver.saveToPublicMedia(
            context = context,
            sourceFile = taggedMp3,
            displayName = "$safeTitle.mp3",
            mimeType = "audio/mpeg",
            isAudio = true,
            title = meta.title,
            artist = meta.artist,
            album = meta.album,
        )
    }

    suspend fun executeDirectM4aDownload(
        context: Context,
        downloader: ChunkedDownloader,
        meta: CleanMediaMeta,
        bundle: StreamBundle,
        workDir: File,
        attempt: Int,
        onProgress: suspend (phase: String, percent: Float, speed: String, eta: String) -> Unit,
    ): MediaStoreSaver.SavedFile {
        val audioFmt = pickAudioForAttempt(bundle, attempt)
            ?: throw IOException("No hay pista de audio disponible.")
        val ext = if (audioFmt.isAacM4a) "m4a" else "opus"
        val mime = if (audioFmt.isAacM4a) "audio/mp4" else "audio/ogg"

        val audioPart = File(workDir, "audio_direct.part")
        downloader.downloadToFile(
            url = audioFmt.url,
            headers = bundle.httpHeaders,
            destinationPartFile = audioPart,
            expectedTotalBytes = audioFmt.filesizeApprox,
        ) { sample ->
            val pct = (sample.fraction * 95f).coerceIn(1f, 95f)
            onProgress("downloading", pct, sample.speedText, sample.etaText)
        }

        val safeTitle = YouTubeUrlParser.sanitizeFileName(meta.displayFileName)
        return MediaStoreSaver.saveToPublicMedia(
            context = context,
            sourceFile = audioPart,
            displayName = "$safeTitle.$ext",
            mimeType = mime,
            isAudio = true,
            title = meta.title,
            artist = meta.artist,
            album = meta.album,
        )
    }

    fun buildAudioDownloadCandidates(
        bundle: StreamBundle,
        attempt: Int,
    ): List<AudioDownloadCandidate> {
        val valid = bundle.audioFormats.filter { it.url.isNotBlank() }
        val m4aSorted = valid.filter { it.isAacM4a }.sortedByDescending { it.bitrateKbps }
        val otherSorted = valid.filter { !it.isAacM4a }.sortedByDescending { it.bitrateKbps }
        val muxedFallback = bundle.formats
            .filter { it.hasAudio && it.url.isNotBlank() }
            .sortedBy { it.height }
            .firstOrNull()

        val ordered = LinkedHashMap<String, AudioDownloadCandidate>()
        val primaryList = when (attempt) {
            1 -> m4aSorted + otherSorted
            2 -> m4aSorted.drop(1) + m4aSorted.take(1) + otherSorted
            else -> otherSorted + m4aSorted
        }
        primaryList.forEach { fmt ->
            ordered.putIfAbsent(fmt.url, AudioDownloadCandidate(fmt.url, fmt.filesizeApprox))
        }
        if (muxedFallback != null) {
            ordered.putIfAbsent(muxedFallback.url, AudioDownloadCandidate(muxedFallback.url, muxedFallback.filesizeApprox))
        }
        return ordered.values.take(3).toList()
    }

    fun pickAudioForAttempt(bundle: StreamBundle, attempt: Int): AudioFormatOption? {
        val valid = bundle.audioFormats.filter { it.url.isNotBlank() }
        if (valid.isEmpty()) return null
        return when (attempt) {
            1 -> bundle.selectBestAudio(preferM4a = true)
            2 -> bundle.selectBestAudio(preferM4a = false) ?: valid.firstOrNull()
            else -> valid.getOrNull(1) ?: valid.firstOrNull()
        }
    }

    fun fetchSquareCoverJpeg(videoId: String, bestThumbUrl: String): ByteArray? {
        val candidates = buildList {
            if (videoId.length == 11) {
                add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
            }
            if (bestThumbUrl.isNotBlank()) add(bestThumbUrl)
        }.distinct()

        for (url in candidates) {
            val bytes = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
                    .get()
                    .build()
                SharedHttpClient.client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body?.bytes()
                }
            }.getOrNull() ?: continue

            val decoded = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                ?: continue
            try {
                if (decoded.width < 200 || decoded.height < 150) continue

                val w = decoded.width
                val h = decoded.height
                val is4by3 = kotlin.math.abs((w.toFloat() / h.toFloat()) - (4f / 3f)) < 0.08f
                val activeHeight = if (is4by3) (h * 0.75f).toInt().coerceAtLeast(1) else h
                val cropSize = minOf(w, activeHeight)
                val cropX = ((w - cropSize) / 2).coerceAtLeast(0)
                val cropY = ((h - cropSize) / 2).coerceAtLeast(0)

                val square = Bitmap.createBitmap(decoded, cropX, cropY, cropSize, cropSize)
                val scaled = if (cropSize > 600) {
                    Bitmap.createScaledBitmap(square, 600, 600, true).also {
                        if (it !== square) square.recycle()
                    }
                } else {
                    square
                }
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                scaled.recycle()
                return out.toByteArray()
            } finally {
                decoded.recycle()
            }
        }
        return null
    }

    fun findCause(t: Throwable, predicate: (Throwable) -> Boolean): Throwable? {
        var cur: Throwable? = t
        while (cur != null) {
            if (predicate(cur)) return cur
            cur = cur.cause
        }
        return null
    }

    fun isRateLimitError(t: Throwable): Boolean =
        findCause(t) {
            it is RateLimitException ||
                (it is ChunkedDownloader.HttpStatusException && it.code == 429) ||
                it.javaClass.simpleName.equals("ReCaptchaException", ignoreCase = true)
        } != null

    fun isDiskOrPermissionError(t: Throwable): Boolean {
        if (findCause(t) { it is SecurityException } != null) return true
        val raw = t.message.orEmpty()
        return raw.contains("ENOSPC", ignoreCase = true) || raw.contains("No space left", ignoreCase = true)
    }

    fun isNonRetryableError(t: Throwable): Boolean {
        if (isRateLimitError(t)) return true
        val gone = findCause(t) {
            it is ChunkedDownloader.HttpStatusException && (it.code == 404 || it.code == 410)
        }
        if (gone != null) return true
        if (isDiskOrPermissionError(t)) return true
        return false
    }

    fun formatFriendlyError(t: Throwable): String {
        val rateLimit = findCause(t) {
            it is RateLimitException ||
                (it is ChunkedDownloader.HttpStatusException && it.code == 429) ||
                it.javaClass.simpleName.equals("ReCaptchaException", ignoreCase = true)
        }
        if (rateLimit != null) {
            val retrySec = when (rateLimit) {
                is RateLimitException -> rateLimit.retryAfterSec
                is ChunkedDownloader.HttpStatusException -> rateLimit.retryAfterSec
                else -> null
            }
            val waitHint = if (retrySec != null && retrySec > 0L) " (~${retrySec}s)" else ""
            return "Límite temporal de peticiones alcanzado (HTTP 429)$waitHint. Espera unos minutos antes de reintentar."
        }

        val httpErr = findCause(t) { it is ChunkedDownloader.HttpStatusException } as? ChunkedDownloader.HttpStatusException
        if (httpErr != null) {
            return when (httpErr.code) {
                403 -> "Stream expirado o rechazado (HTTP 403 tras $MAX_ATTEMPTS intentos). Reintenta."
                404, 410 -> "Contenido no disponible o eliminado (HTTP ${httpErr.code})."
                else -> "Error del servidor (HTTP ${httpErr.code}). Reintenta más tarde."
            }
        }

        if (findCause(t) { it is SecurityException } != null) {
            return "Sin permiso de almacenamiento para guardar el archivo."
        }

        val raw = t.message.orEmpty()
        return when {
            raw.contains("ENOSPC", true) || raw.contains("No space left", true) ->
                "Espacio insuficiente en el almacenamiento."
            raw.contains("429") ->
                "Límite temporal de peticiones alcanzado (HTTP 429). Espera unos minutos antes de reintentar."
            raw.contains("403") ->
                "Stream expirado o rechazado (HTTP 403 tras $MAX_ATTEMPTS intentos). Reintenta."
            raw.contains("timeout", true) || raw.contains("Unable to resolve host", true) || raw.contains("Failed to connect", true) ->
                "Sin conexión a internet o tiempo agotado."
            raw.contains("MediaMuxer", true) || raw.contains("mux", true) ->
                "Error al empaquetar video/audio. Prueba con otra calidad."
            raw.contains("MediaStore", true) ->
                "No se pudo guardar el archivo en la galería/música."
            else -> raw.take(150).ifBlank { "Error al descargar el archivo." }
        }
    }
}
