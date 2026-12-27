package dev.jon.hyprtube.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.io.IOException

/**
 * Pure, deterministic Range-chunking state machine shared by [YouTubeChunkedDataSource] and JVM tests.
 * Handles ramp-up sizing, 512 KB audio-stream caps, Content-Range total tracking, mid-chunk transient
 * socket error recovery (up to 3 attempts with backoff), premature TCP EOF recovery, and clean 416 EOF.
 */
@OptIn(UnstableApi::class)
internal class ChunkedRangeReader(
    private val chunkSizeBytes: Long = YouTubeChunkedDataSource.DEFAULT_CHUNK_SIZE,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
    private val openRange: (position: Long, length: Long) -> RangeOpenResult,
    private val readRange: (buffer: ByteArray, offset: Int, length: Int) -> Int,
    private val closeRange: () -> Unit,
    private val isFatalError: (Throwable) -> Boolean,
) {
    sealed class RangeOpenResult {
        data class Opened(val totalContentLength: Long) : RangeOpenResult()
        data object EndOfInput416 : RangeOpenResult()
    }

    var currentPos: Long = 0L
        private set
    var totalContentLength: Long = C.LENGTH_UNSET.toLong()
        private set
    private var bytesReadInCurrentChunk: Long = 0L
    private var currentChunkTargetLen: Long = 0L
    private var chunkIndex: Int = 0

    private fun sustainedChunkSize(): Long {
        val isSmallOrAudioStream = totalContentLength in 1L..SMALL_STREAM_THRESHOLD_BYTES
        return if (isSmallOrAudioStream) {
            minOf(chunkSizeBytes, AUDIO_STREAM_CHUNK_SIZE)
        } else {
            chunkSizeBytes
        }
    }

    private fun nextChunkSize(): Long = when (chunkIndex) {
        0 -> if (currentPos > 0L) SEEK_INITIAL_CHUNK_SIZE else INITIAL_CHUNK_SIZE
        1 -> SECOND_CHUNK_SIZE
        else -> sustainedChunkSize()
    }

    @Throws(IOException::class)
    fun open(startPosition: Long): Long {
        currentPos = startPosition.coerceAtLeast(0L)
        totalContentLength = C.LENGTH_UNSET.toLong()
        bytesReadInCurrentChunk = 0L
        currentChunkTargetLen = 0L
        chunkIndex = 0

        val chunkLen = nextChunkSize()
        chunkIndex++
        val opened = openRangeWithRetry(
            position = currentPos,
            length = chunkLen,
            maxAttempts = OPEN_RETRY_ATTEMPTS,
        )
        if (!opened) return 0L
        return if (totalContentLength > 0L) {
            (totalContentLength - currentPos).coerceAtLeast(0L)
        } else {
            C.LENGTH_UNSET.toLong()
        }
    }

    @Throws(IOException::class)
    fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        var consecutiveEmptyChunks = 0

        while (true) {
            val read = readCurrentChunkWithRetry(buffer, offset, length)
            if (read != C.RESULT_END_OF_INPUT) {
                currentPos += read
                bytesReadInCurrentChunk += read
                return read
            }

            // Reached end of current upstream response — check if full stream is complete
            if (totalContentLength > 0L && currentPos >= totalContentLength) {
                return C.RESULT_END_OF_INPUT
            }
            if (totalContentLength <= 0L &&
                (bytesReadInCurrentChunk == 0L || bytesReadInCurrentChunk < currentChunkTargetLen)
            ) {
                return C.RESULT_END_OF_INPUT
            }

            if (bytesReadInCurrentChunk == 0L) {
                consecutiveEmptyChunks++
                if (consecutiveEmptyChunks > 2) {
                    return C.RESULT_END_OF_INPUT
                }
                sleepInterruptibly(EMPTY_CHUNK_BACKOFF_MS)
            } else {
                consecutiveEmptyChunks = 0
            }

            // Advance seamlessly to next chunk at exact currentPos
            runCatching { closeRange() }
            val targetSize = nextChunkSize()
            chunkIndex++
            val nextLen = if (totalContentLength > 0L) {
                minOf(targetSize, totalContentLength - currentPos)
            } else {
                targetSize
            }
            if (nextLen <= 0L) return C.RESULT_END_OF_INPUT

            val openedNext = openRangeWithRetry(
                position = currentPos,
                length = nextLen,
                maxAttempts = CHUNK_RETRY_ATTEMPTS,
            )
            if (!openedNext) {
                return C.RESULT_END_OF_INPUT
            }
        }
    }

    fun reset() {
        bytesReadInCurrentChunk = 0L
        currentChunkTargetLen = 0L
        totalContentLength = C.LENGTH_UNSET.toLong()
        chunkIndex = 0
    }

    @Throws(IOException::class)
    private fun readCurrentChunkWithRetry(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        var lastErr: IOException? = null
        for (attempt in 0..CHUNK_RETRY_ATTEMPTS) {
            try {
                return readRange(buffer, offset, length)
            } catch (ioe: IOException) {
                if (isFatalError(ioe)) throw ioe
                lastErr = ioe
                if (attempt >= CHUNK_RETRY_ATTEMPTS) break

                val remainingInChunk = (currentChunkTargetLen - bytesReadInCurrentChunk)
                    .coerceAtLeast(MIN_RETRY_CHUNK_BYTES)
                val retryLen = if (totalContentLength > 0L) {
                    minOf(remainingInChunk, totalContentLength - currentPos)
                } else {
                    remainingInChunk
                }
                if (retryLen <= 0L) return C.RESULT_END_OF_INPUT

                runCatching { closeRange() }
                sleepInterruptibly(backoffMsForAttempt(attempt), ioe)

                val reopened = openRangeWithRetry(
                    position = currentPos,
                    length = retryLen,
                    maxAttempts = 1,
                )
                if (!reopened) return C.RESULT_END_OF_INPUT
            }
        }
        throw (lastErr ?: IOException("Error de lectura en el stream de YouTube"))
    }

    @Throws(IOException::class)
    private fun openRangeWithRetry(
        position: Long,
        length: Long,
        maxAttempts: Int,
    ): Boolean {
        var lastErr: IOException? = null
        for (attempt in 0 until maxAttempts.coerceAtLeast(1)) {
            try {
                when (val res = openRange(position, length)) {
                    is RangeOpenResult.EndOfInput416 -> return false
                    is RangeOpenResult.Opened -> {
                        bytesReadInCurrentChunk = 0L
                        currentChunkTargetLen = length
                        if (res.totalContentLength > 0L) {
                            totalContentLength = res.totalContentLength
                        }
                        return true
                    }
                }
            } catch (ioe: IOException) {
                if (isFatalError(ioe)) throw ioe
                lastErr = ioe
            }
            if (attempt + 1 < maxAttempts) {
                runCatching { closeRange() }
                sleepInterruptibly(backoffMsForAttempt(attempt), lastErr)
            }
        }
        throw (lastErr ?: IOException("No se pudo abrir el fragmento del stream"))
    }

    @Throws(IOException::class)
    private fun sleepInterruptibly(delayMs: Long, causeOnInterrupt: IOException? = null) {
        if (delayMs <= 0L) return
        try {
            sleeper(delayMs)
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw (causeOnInterrupt ?: IOException("Interrumpido durante reintento de stream", ie))
        }
    }

    private fun backoffMsForAttempt(attempt: Int): Long = when (attempt) {
        0 -> 250L
        1 -> 600L
        else -> 1_200L
    }

    companion object {
        internal const val INITIAL_CHUNK_SIZE = 256L * 1024L          // 256 KB instant header start
        internal const val SEEK_INITIAL_CHUNK_SIZE = 512L * 1024L     // 512 KB snappy mid-stream seek
        internal const val SECOND_CHUNK_SIZE = 512L * 1024L           // 512 KB smooth ramp-up
        internal const val AUDIO_STREAM_CHUNK_SIZE = 512L * 1024L     // 512 KB resilient audio chunks
        internal const val SMALL_STREAM_THRESHOLD_BYTES = 12L * 1024L * 1024L
        internal const val MIN_RETRY_CHUNK_BYTES = 64L * 1024L
        internal const val OPEN_RETRY_ATTEMPTS = 2
        internal const val CHUNK_RETRY_ATTEMPTS = 3
        internal const val EMPTY_CHUNK_BACKOFF_MS = 300L
    }
}

/**
 * Transparent Range-chunking DataSource wrapper for YouTube `googlevideo.com` DASH streams.
 * Prevents YouTube's single-request bandwidth throttle, uses smaller chunks for audio-sized
 * streams so weak connections recover rapidly, and transparently retries transient socket drops
 * or premature EOFs without losing byte alignment or restarting playback.
 */
@OptIn(UnstableApi::class)
class YouTubeChunkedDataSource(
    private val upstream: HttpDataSource,
    private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
) : DataSource {

    private var baseSpec: DataSpec? = null
    private var chunkingActive: Boolean = false

    private val reader = ChunkedRangeReader(
        chunkSizeBytes = chunkSizeBytes,
        sleeper = sleeper,
        openRange = { position, length ->
            val spec = baseSpec ?: throw IOException("DataSpec no inicializado")
            val rangeSpec = spec.buildUpon()
                .setPosition(position)
                .setLength(length)
                .build()
            try {
                upstream.open(rangeSpec)
                ChunkedRangeReader.RangeOpenResult.Opened(
                    totalContentLength = parseTotalLengthFromHeaders(upstream.responseHeaders),
                )
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode == 416) {
                    ChunkedRangeReader.RangeOpenResult.EndOfInput416
                } else {
                    throw e
                }
            }
        },
        readRange = { buffer, offset, length -> upstream.read(buffer, offset, length) },
        closeRange = { upstream.close() },
        isFatalError = ::isFatalHttpError,
    )

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        baseSpec = dataSpec
        val uriStr = dataSpec.uri.toString()
        val isGoogleVideo = dataSpec.uri.host?.contains("googlevideo.com", ignoreCase = true) == true
        val isHls = uriStr.contains(".m3u8", ignoreCase = true) || uriStr.contains("/manifest/hls", ignoreCase = true)

        chunkingActive = isGoogleVideo && !isHls && dataSpec.length == C.LENGTH_UNSET.toLong()
        if (!chunkingActive) {
            return upstream.open(dataSpec)
        }
        return reader.open(dataSpec.position)
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!chunkingActive) {
            return upstream.read(buffer, offset, length)
        }
        return reader.read(buffer, offset, length)
    }

    private fun isFatalHttpError(t: Throwable): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            if (cur is HttpDataSource.InvalidResponseCodeException) {
                val c = cur.responseCode
                if (c == 403 || c == 404 || c == 410 || c == 416 || c == 429) return true
            }
            cur = cur.cause
        }
        return false
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    @Throws(IOException::class)
    override fun close() {
        baseSpec = null
        chunkingActive = false
        reader.reset()
        upstream.close()
    }

    private fun parseTotalLengthFromHeaders(headers: Map<String, List<String>>): Long {
        val entry = headers.entries.firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?: return -1L
        val raw = entry.value.firstOrNull() ?: return -1L
        val slash = raw.lastIndexOf('/')
        if (slash < 0 || slash + 1 >= raw.length) return -1L
        return raw.substring(slash + 1).trim().toLongOrNull() ?: -1L
    }

    class Factory(
        private val client: OkHttpClient,
        private val userAgent: String,
        private val extraHeaders: Map<String, String> = emptyMap(),
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            val okFactory = OkHttpDataSource.Factory(client)
                .setUserAgent(userAgent)
            if (extraHeaders.isNotEmpty()) {
                okFactory.setDefaultRequestProperties(extraHeaders)
            }
            return YouTubeChunkedDataSource(okFactory.createDataSource())
        }
    }

    companion object {
        internal const val DEFAULT_CHUNK_SIZE = 1024L * 1024L // 1 MB anti-throttle sustained video
    }
}
