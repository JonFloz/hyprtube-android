package dev.jon.hyprtube.local

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Process
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Dimension
import dev.jon.hyprtube.model.VideoItem
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * High-performance, multi-tier offline artwork resolver + Coil 3 Fetcher for local music & videos.
 *
 * Designed for butter-smooth 60fps scrolling on budget devices (300+ songs):
 * - Respects Coil's requested target size (`160x160` RGB_565 ~50 KB for list rows so ALL 300+ covers
 *   fit in Coil's 16 MB RAM cache simultaneously; `512x512` for full PlayerSheet & notifications).
 * - Two-tier persistent disk cache (`t_<hash>.jpg` ~5 KB thumb + `f_<hash>.jpg` ~22 KB full) plus
 *   0-byte `.none` negative cache markers so untagged files are NEVER re-parsed on subsequent scrolls.
 * - Singleton cached fallback bitmaps (zero per-row Canvas allocations).
 * - Fast in-process binary tag parser FIRST (~1-3 ms, zero Binder IPC), falling back to
 *   MediaMetadataRetriever / loadThumbnail / albumart ONLY if needed.
 * - Bounded IO concurrency (2 extraction slots, 4 cached disk read slots) + amortized cache pruning
 *   (every 60 writes instead of every single file) so fast flings never saturate CPU or storage.
 */
object LocalArtworkHelper {

    const val SCHEME = "hyprart"
    const val LIST_THUMB_DIM = 128
    const val FULL_COVER_DIM = 512
    const val SECTION_SIZE = 32
    private const val CACHE_DIR_NAME = "local_art_cache_v2"
    private const val MAX_DISK_CACHE_BYTES = 20L * 1024L * 1024L
    private const val MAX_RAM_THUMB_CACHE_KB = 18 * 1024 // 18 MB (~350-560 RGB_565 covers in RAM at once)
    private const val PRUNE_EVERY_N_WRITES = 60

    private fun backgroundDispatcher(name: String, threads: Int, priority: Int): ExecutorCoroutineDispatcher {
        val counter = AtomicInteger(1)
        return Executors.newFixedThreadPool(threads) { r ->
            Thread({
                Process.setThreadPriority(priority)
                r.run()
            }, "$name-${counter.getAndIncrement()}").apply { isDaemon = true }
        }.asCoroutineDispatcher()
    }

    // Background-priority pools so disk reads & tag extraction NEVER preempt the Compose UI thread during fast flings
    private val diskReadDispatcher = backgroundDispatcher(
        name = "hypr-art-disk",
        threads = 2,
        priority = Process.THREAD_PRIORITY_BACKGROUND,
    )
    private val extractionDispatcher = backgroundDispatcher(
        name = "hypr-art-extract",
        threads = 1,
        priority = Process.THREAD_PRIORITY_LOWEST,
    )
    internal val prewarmDispatcher = backgroundDispatcher(
        name = "hypr-art-warm",
        threads = 1,
        priority = Process.THREAD_PRIORITY_LOWEST,
    )

    private val sha256ThreadLocal = object : ThreadLocal<MessageDigest>() {
        override fun initialValue(): MessageDigest = MessageDigest.getInstance("SHA-256")
    }

    @Volatile
    var isUserScrolling: Boolean = false

    private val hashMemo = ConcurrentHashMap<String, String>(512)
    private val knownMissing = ConcurrentHashMap<String, Boolean>(256)
    private val writeCounter = AtomicInteger(0)

    private val ramThumbCache = object : LruCache<String, ImageBitmap>(MAX_RAM_THUMB_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            // RGB_565 = 2 bytes per pixel
            return ((value.width * value.height * 2) / 1024).coerceAtLeast(16)
        }
    }

    @Volatile
    private var cachedAudioFallbackThumb: Bitmap? = null

    @Volatile
    private var cachedAudioFallbackFull: Bitmap? = null

    @Volatile
    private var cachedVideoFallbackThumb: Bitmap? = null

    @Volatile
    private var cachedVideoFallbackFull: Bitmap? = null

    @Volatile
    private var cachedAudioFallbackThumbImage: ImageBitmap? = null

    @Volatile
    private var cachedVideoFallbackThumbImage: ImageBitmap? = null

    @Volatile
    private var cachedPlaceholderThumbImage: ImageBitmap? = null

    private val HEX_CHARS = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'
    )

    private val GENERIC_ALBUMS = setOf(
        "", "<unknown>", "unknown", "music", "download", "downloads",
        "audio", "mp3", "tomp3", "telegram", "hyprtube", "fyzer music",
        "whatsapp audio", "recordings", "ringtones", "alarms", "notifications",
    )

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun buildAudioArtUri(
        mediaId: Long,
        contentUri: String,
        albumId: Long,
        album: String,
        title: String,
    ): String {
        return "$SCHEME://audio?id=$mediaId" +
            "&uri=${encodeQuery(contentUri)}" +
            "&albumId=$albumId" +
            "&album=${encodeQuery(album)}" +
            "&title=${encodeQuery(title.take(40))}"
    }

    fun buildVideoArtUri(
        mediaId: Long,
        contentUri: String,
        title: String,
    ): String {
        return "$SCHEME://video?id=$mediaId" +
            "&uri=${encodeQuery(contentUri)}" +
            "&title=${encodeQuery(title.take(40))}"
    }

    /**
     * Fast path: tries in-memory negative cache & already-cached disk thumbnail/full JPEG.
     * Returns null ONLY on a cold disk miss (which should run on the throttled extraction dispatcher).
     */
    fun loadCachedOnly(
        context: Context,
        artUriString: String,
        requestedMaxDim: Int = FULL_COVER_DIM,
    ): Bitmap? {
        val isVideo = artUriString.startsWith("$SCHEME://video")
        val isThumb = requestedMaxDim <= 220
        val hash = hashFor(artUriString)

        if (knownMissing.containsKey(hash)) {
            return getSharedFallbackBitmap(isVideo = isVideo, isThumb = isThumb)
        }

        val dir = cacheDir(context)
        val noneFile = File(dir, "n_$hash.none")
        if (noneFile.exists()) {
            knownMissing[hash] = true
            return getSharedFallbackBitmap(isVideo = isVideo, isThumb = isThumb)
        }

        val preferredFile = if (isThumb) File(dir, "t_$hash.jpg") else File(dir, "f_$hash.jpg")
        if (preferredFile.exists() && preferredFile.length() > 64L) {
            val decoded = if (isThumb) {
                decodeCachedThumbFast(preferredFile)
            } else {
                decodeSampledFile(preferredFile, FULL_COVER_DIM)
            }
            if (decoded != null) return decoded
        }

        // If thumb missed but full cover exists, downsample full cover quickly and persist thumb for future instant hits
        if (isThumb) {
            val fullFile = File(dir, "f_$hash.jpg")
            if (fullFile.exists() && fullFile.length() > 64L) {
                decodeSampledFile(fullFile, LIST_THUMB_DIM)?.let { thumb ->
                    writeJpegAtomic(File(dir, "t_$hash.jpg"), thumb, quality = 80)
                    return thumb
                }
            }
        }
        return null
    }

    /**
     * Instant O(1) synchronous RAM lookup for Compose LazyColumn rows.
     * Returns non-null on RAM hit or known-missing fallback (ZERO coroutines / ZERO Coil overhead).
     */
    fun getMemoryThumb(artUriString: String): ImageBitmap? {
        if (artUriString.isBlank()) return getSharedFallbackImageBitmap(isVideo = false)
        val hash = hashFor(artUriString)
        if (knownMissing.containsKey(hash)) {
            return getSharedFallbackImageBitmap(isVideo = artUriString.startsWith("$SCHEME://video"))
        }
        return ramThumbCache.get(hash)
    }

    fun getSharedFallbackImageBitmap(isVideo: Boolean): ImageBitmap {
        return if (isVideo) {
            cachedVideoFallbackThumbImage ?: getSharedFallbackBitmap(isVideo = true, isThumb = true)
                .asImageBitmap()
                .also { cachedVideoFallbackThumbImage = it }
        } else {
            cachedAudioFallbackThumbImage ?: getSharedFallbackBitmap(isVideo = false, isThumb = true)
                .asImageBitmap()
                .also { cachedAudioFallbackThumbImage = it }
        }
    }

    private fun isSharedFallback(bmp: Bitmap): Boolean =
        bmp === cachedAudioFallbackThumb || bmp === cachedAudioFallbackFull ||
            bmp === cachedVideoFallbackThumb || bmp === cachedVideoFallbackFull

    /**
     * Suspends off the main thread to load a compact list thumbnail into Tier-0 RAM cache.
     * Fast-paths cached disk hits immediately (even during fling); pauses cold extraction while scrolling.
     */
    suspend fun loadThumbForList(context: Context, artUriString: String): ImageBitmap {
        getMemoryThumb(artUriString)?.let { return it }
        val isVideo = artUriString.startsWith("$SCHEME://video")
        val hash = hashFor(artUriString)

        val diskHit = withContext(diskReadDispatcher) {
            loadCachedOnly(context, artUriString, LIST_THUMB_DIM)
        }
        if (diskHit != null) {
            if (isSharedFallback(diskHit)) {
                return getSharedFallbackImageBitmap(isVideo)
            }
            val img = diskHit.asImageBitmap()
            ramThumbCache.put(hash, img)
            return img
        }

        // Pause heavy cold MP3/MediaMetadataRetriever extraction briefly while finger is actively flinging
        var waitTicks = 0
        while (isUserScrolling && waitTicks < 8) {
            delay(50L)
            waitTicks++
        }
        getMemoryThumb(artUriString)?.let { return it }

        val extracted = withContext(extractionDispatcher) {
            loadCoverBitmap(context, artUriString, LIST_THUMB_DIM)
        }
        if (isSharedFallback(extracted)) {
            return getSharedFallbackImageBitmap(isVideo)
        }
        val img = extracted.asImageBitmap()
        ramThumbCache.put(hash, img)
        return img
    }

    /**
     * Preloads a section (page of 32 songs) into Tier-0 RAM cache completely off the UI thread.
     */
    suspend fun preloadSectionIntoRam(
        context: Context,
        artUris: List<String>,
        allowColdExtract: Boolean = true,
    ) = withContext(diskReadDispatcher) {
        val ctx = currentCoroutineContext()
        for (uri in artUris) {
            ctx.ensureActive()
            if (uri.isBlank() || getMemoryThumb(uri) != null) continue
            val hash = hashFor(uri)
            val diskHit = loadCachedOnly(context, uri, LIST_THUMB_DIM)
            if (diskHit != null) {
                if (!isSharedFallback(diskHit)) {
                    ramThumbCache.put(hash, diskHit.asImageBitmap())
                }
                continue
            }
            if (allowColdExtract && !isUserScrolling) {
                val extracted = withContext(extractionDispatcher) {
                    loadCoverBitmap(context, uri, LIST_THUMB_DIM)
                }
                if (!isSharedFallback(extracted)) {
                    ramThumbCache.put(hash, extracted.asImageBitmap())
                }
            }
        }
    }

    fun getSharedPlaceholderImageBitmap(): ImageBitmap {
        return cachedPlaceholderThumbImage ?: run {
            val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.RGB_565)
            bmp.eraseColor(0xFF1A1A21.toInt())
            bmp.asImageBitmap().also { cachedPlaceholderThumbImage = it }
        }
    }

    fun precomputeHashes(artUris: List<String>) {
        for (uri in artUris) {
            if (uri.isNotBlank()) hashFor(uri)
        }
    }

    fun trimMemory() {
        ramThumbCache.evictAll()
    }

    fun loadCoverBitmap(
        context: Context,
        artUriString: String,
        requestedMaxDim: Int = FULL_COVER_DIM,
    ): Bitmap {
        loadCachedOnly(context, artUriString, requestedMaxDim)?.let { return it }

        val parsed = runCatching { Uri.parse(artUriString) }.getOrNull()
        val isVideo = parsed?.authority == "video"
        val isThumb = requestedMaxDim <= 220
        val contentUriStr = parsed?.getQueryParameter("uri").orEmpty()
        val albumId = parsed?.getQueryParameter("albumId")?.toLongOrNull() ?: -1L
        val album = parsed?.getQueryParameter("album").orEmpty()
        val hash = hashFor(artUriString)
        val dir = cacheDir(context)

        val contentUri = contentUriStr.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val extracted: Bitmap? = if (contentUri != null) {
            if (isVideo) {
                extractVideoBitmap(context, contentUri)
            } else {
                extractAudioBitmap(context, contentUri, albumId, album)
            }
        } else {
            null
        }

        if (extracted != null) {
            return persistAndReturnSized(dir, hash, extracted, isThumb)
        }

        // Persist 0-byte negative cache marker so untagged files never re-run MediaMetadataRetriever again
        knownMissing[hash] = true
        runCatching { File(dir, "n_$hash.none").createNewFile() }
        return getSharedFallbackBitmap(isVideo = isVideo, isThumb = isThumb)
    }

    /**
     * Background low-priority disk cache warmer. Skips immediately if already cached on disk.
     * Returns true if cold extraction ran, false if already warm.
     */
    fun prewarmDiskThumb(context: Context, artUriString: String): Boolean {
        if (artUriString.isBlank()) return false
        val hash = hashFor(artUriString)
        if (knownMissing.containsKey(hash)) return false
        val dir = cacheDir(context)
        if (File(dir, "t_$hash.jpg").exists() || File(dir, "n_$hash.none").exists()) {
            return false
        }
        val bmp = loadCoverBitmap(context, artUriString, LIST_THUMB_DIM)
        // Do not recycle shared fallback singletons
        if (bmp !== cachedAudioFallbackThumb && bmp !== cachedAudioFallbackFull &&
            bmp !== cachedVideoFallbackThumb && bmp !== cachedVideoFallbackFull
        ) {
            bmp.recycle()
        }
        return true
    }

    suspend fun loadNotificationArtBytes(
        context: Context,
        item: VideoItem,
    ): ByteArray? = withContext(extractionDispatcher) {
        if (!item.isLocal) return@withContext null
        runCatching {
            val artUri = item.normalizedThumbnailUrl.ifBlank {
                if (item.isLocalVideo) {
                    buildVideoArtUri(0L, item.localUri, item.title)
                } else {
                    buildAudioArtUri(0L, item.localUri, item.albumId, item.album, item.title)
                }
            }
            val bmp = loadCoverBitmap(context, artUri, FULL_COVER_DIM)
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
            if (bmp !== cachedAudioFallbackThumb && bmp !== cachedAudioFallbackFull &&
                bmp !== cachedVideoFallbackThumb && bmp !== cachedVideoFallbackFull
            ) {
                bmp.recycle()
            }
            out.toByteArray()
        }.getOrNull()
    }

    private fun persistAndReturnSized(
        dir: File,
        hash: String,
        extracted: Bitmap,
        isThumb: Boolean,
    ): Bitmap {
        val fullBmp = scaleDownIfNeeded(extracted, FULL_COVER_DIM)
        val thumbBmp = scaleDownIfNeeded(fullBmp, LIST_THUMB_DIM)

        writeJpegAtomic(File(dir, "f_$hash.jpg"), fullBmp, quality = 85)
        writeJpegAtomic(File(dir, "t_$hash.jpg"), thumbBmp, quality = 80)

        if (writeCounter.incrementAndGet() % PRUNE_EVERY_N_WRITES == 0) {
            pruneCacheIfNeeded(dir)
        }

        if (extracted !== fullBmp && extracted !== thumbBmp) {
            extracted.recycle()
        }
        return if (isThumb) {
            if (fullBmp !== thumbBmp) fullBmp.recycle()
            thumbBmp
        } else {
            if (thumbBmp !== fullBmp) thumbBmp.recycle()
            fullBmp
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = maxOf(w, h)
        if (longest <= maxDim || longest <= 0) return src
        val ratio = maxDim.toFloat() / longest.toFloat()
        val dstW = (w * ratio).toInt().coerceAtLeast(1)
        val dstH = (h * ratio).toInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(src, dstW, dstH, true) }.getOrDefault(src)
    }

    private fun extractAudioBitmap(
        context: Context,
        contentUri: Uri,
        albumId: Long,
        album: String,
    ): Bitmap? {
        // Tier 1 (FASTEST, ~1-3ms, ZERO Binder IPC!): Pure-Kotlin binary tag parser
        // Handles ID3v2.2/2.3/2.4 APIC, MP4/M4A covr, FLAC/OGG METADATA_BLOCK_PICTURE directly in-process.
        val binaryBytes = runCatching {
            context.contentResolver.openInputStream(contentUri)?.use { stream ->
                EmbeddedArtExtractor.extractFromStream(stream)
            }
        }.getOrNull()
        if (binaryBytes != null && binaryBytes.isNotEmpty()) {
            decodeSampledBytes(binaryBytes, FULL_COVER_DIM)?.let { return it }
        }

        // Tier 2: Direct per-file embedded picture via MediaMetadataRetriever (fallback for exotic tags)
        val mmrBytes = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, contentUri)
                retriever.embeddedPicture
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
        if (mmrBytes != null && mmrBytes.isNotEmpty()) {
            decodeSampledBytes(mmrBytes, FULL_COVER_DIM)?.let { return it }
        }

        // Tier 3: MediaStore albumart ONLY when album name is non-generic (never "Music" / "Download")
        val normalizedAlbum = album.trim().lowercase(Locale.ROOT)
        if (albumId > 0L && normalizedAlbum !in GENERIC_ALBUMS) {
            val albumArtUri = ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId,
            )
            val bytes = runCatching {
                context.contentResolver.openInputStream(albumArtUri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                decodeSampledBytes(bytes, FULL_COVER_DIM)?.let { return it }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val thumb = runCatching {
                    context.contentResolver.loadThumbnail(contentUri, Size(320, 320), null)
                }.getOrNull()
                if (thumb != null && thumb.width > 16 && thumb.height > 16) {
                    return thumb
                }
            }
        }

        return null
    }

    private fun extractVideoBitmap(
        context: Context,
        contentUri: Uri,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumb = runCatching {
                context.contentResolver.loadThumbnail(contentUri, Size(512, 288), null)
            }.getOrNull()
            if (thumb != null && thumb.width > 16 && thumb.height > 16) {
                return thumb
            }
        }

        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, contentUri)
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val targetUs = if (durMs > 4_000L) 2_000_000L else (durMs * 250L).coerceAtLeast(0L)
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        targetUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        512,
                        288,
                    )
                } else {
                    retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                frame ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    private fun getSharedFallbackBitmap(isVideo: Boolean, isThumb: Boolean): Bitmap {
        return when {
            isVideo && isThumb -> cachedVideoFallbackThumb
                ?: createFallbackArtBitmap(width = 240, height = 135, isVideo = true).also { cachedVideoFallbackThumb = it }
            isVideo -> cachedVideoFallbackFull
                ?: createFallbackArtBitmap(width = 480, height = 270, isVideo = true).also { cachedVideoFallbackFull = it }
            isThumb -> cachedAudioFallbackThumb
                ?: createFallbackArtBitmap(width = LIST_THUMB_DIM, height = LIST_THUMB_DIM, isVideo = false).also { cachedAudioFallbackThumb = it }
            else -> cachedAudioFallbackFull
                ?: createFallbackArtBitmap(width = 400, height = 400, isVideo = false).also { cachedAudioFallbackFull = it }
        }
    }

    /**
     * Generates a sleek Hypr Ambient artwork cover when a local file genuinely contains no embedded
     * picture, cached as a singleton per size/type for zero per-row allocation overhead.
     */
    fun createFallbackArtBitmap(
        width: Int = 400,
        height: Int = 400,
        isVideo: Boolean = false,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bmp)

        canvas.drawColor(0xFF17171D.toInt())

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.5f,
                height * 0.32f,
                maxOf(width, height) * 0.72f,
                intArrayOf(0xFF0F3D29.toInt(), 0x0017171D),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glowPaint)

        val cx = width / 2f
        val cy = height / 2f
        val ringRadius = minOf(width, height) * 0.30f
        val scale = minOf(width, height) / 400f
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (4f * scale).coerceAtLeast(1.5f)
            color = 0x26FFFFFF
        }
        canvas.drawCircle(cx, cy, ringRadius, ringPaint)

        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (9f * scale).coerceAtLeast(3f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            shader = LinearGradient(
                cx - ringRadius,
                cy,
                cx + ringRadius,
                cy,
                0xFF33CCFF.toInt(),
                0xFFFF4FD8.toInt(),
                Shader.TileMode.CLAMP,
            )
        }

        if (isVideo) {
            val r = ringRadius * 0.45f
            val path = Path().apply {
                moveTo(cx - r * 0.55f, cy - r * 0.85f)
                lineTo(cx + r * 0.95f, cy)
                lineTo(cx - r * 0.55f, cy + r * 0.85f)
                close()
            }
            canvas.drawPath(path, glyphPaint)
        } else {
            val s = ringRadius * 0.48f
            val stemPath = Path().apply {
                moveTo(cx - s * 0.45f, cy + s * 0.55f)
                lineTo(cx - s * 0.45f, cy - s * 0.70f)
                lineTo(cx + s * 0.65f, cy - s * 0.95f)
                lineTo(cx + s * 0.65f, cy + s * 0.30f)
            }
            canvas.drawPath(stemPath, glyphPaint)
            canvas.drawCircle(cx - s * 0.68f, cy + s * 0.55f, s * 0.24f, glyphPaint)
            canvas.drawCircle(cx + s * 0.42f, cy + s * 0.30f, s * 0.24f, glyphPaint)
        }

        return bmp
    }

    private fun decodeSampledBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull()
    }

    private fun decodeCachedThumbFast(file: File): Bitmap? {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }

    private fun decodeSampledFile(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }

    private fun computeSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while ((w / 2) >= maxDim && (h / 2) >= maxDim) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, CACHE_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun hashFor(key: String): String {
        hashMemo[key]?.let { return it }
        val md = sha256ThreadLocal.get() ?: MessageDigest.getInstance("SHA-256")
        md.reset()
        val digest = md.digest(key.toByteArray(Charsets.UTF_8))
        val out = CharArray(24)
        for (i in 0 until 12) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        val hex = String(out)
        hashMemo[key] = hex
        return hex
    }

    private fun writeJpegAtomic(target: File, bmp: Bitmap, quality: Int) {
        runCatching {
            val tmp = File(target.parentFile, "${target.name}.${Thread.currentThread().name.hashCode()}.tmp")
            tmp.outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun pruneCacheIfNeeded(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_DISK_CACHE_BYTES) return
        val sorted = files.sortedBy { it.lastModified() }
        for (f in sorted) {
            if (total <= MAX_DISK_CACHE_BYTES * 0.75) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    internal suspend fun fetchForCoil(
        context: Context,
        artUri: String,
        requestedMaxDim: Int,
    ): Bitmap {
        // 1. Try fast cached path first (4 parallel lightweight disk readers)
        val fastHit = withContext(diskReadDispatcher) {
            loadCachedOnly(context, artUri, requestedMaxDim)
        }
        if (fastHit != null) return fastHit

        // 2. Cold extraction runs on strict 2-thread bounded dispatcher so fast flings never stall UI
        return withContext(extractionDispatcher) {
            loadCoverBitmap(context, artUri, requestedMaxDim)
        }
    }
}

/**
 * Size-aware Coil 3 Fetcher for `hyprart://` URIs:
 * - List rows (54dp = 108-162px) decode compact `160x160` RGB_565 thumbnails (~50 KB in RAM).
 * - Full PlayerSheet decodes crisp `512x512` covers on demand.
 */
class LocalMediaArtFetcher(
    private val context: Context,
    private val artUri: String,
    private val requestedMaxDim: Int,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val bmp = LocalArtworkHelper.fetchForCoil(context, artUri, requestedMaxDim)
        return ImageFetchResult(
            image = bmp.asImage(),
            isSampled = requestedMaxDim <= 220,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<coil3.Uri> {
        private val appContext = context.applicationContext

        override fun create(
            data: coil3.Uri,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher? {
            if (data.scheme != LocalArtworkHelper.SCHEME) return null
            val reqW = (options.size.width as? Dimension.Pixels)?.px ?: LocalArtworkHelper.FULL_COVER_DIM
            val reqH = (options.size.height as? Dimension.Pixels)?.px ?: LocalArtworkHelper.FULL_COVER_DIM
            val targetDim = maxOf(reqW, reqH).coerceIn(LocalArtworkHelper.LIST_THUMB_DIM, LocalArtworkHelper.FULL_COVER_DIM)
            return LocalMediaArtFetcher(appContext, data.toString(), targetDim)
        }
    }
}
