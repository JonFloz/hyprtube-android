package dev.jon.hyprtube.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import dev.jon.hyprtube.extractor.SharedHttpClient
import dev.jon.hyprtube.model.StoryboardSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Lazy-loaded YouTube storyboard seekbar preview decoder with strict 3-sheet LRU cap
 * using BitmapRegionDecoder + RGB_565 (~28 KB per cropped frame) for minimal RAM usage.
 */
class StoryboardManager(
    private val http: OkHttpClient = SharedHttpClient.client,
    private val maxCachedSheets: Int = 3,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var spec: StoryboardSpec? = null
    private var specSeq: Int = 0
    private val sheetBytesCache = object : LinkedHashMap<Int, ByteArray>(6, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>?): Boolean =
            size > maxCachedSheets
    }
    private val fetching = mutableSetOf<Int>()

    fun setStoryboard(newSpec: StoryboardSpec?) {
        synchronized(lock) {
            specSeq++
            spec = newSpec
            sheetBytesCache.clear()
            fetching.clear()
        }
    }

    fun clearCache() {
        synchronized(lock) {
            sheetBytesCache.clear()
            fetching.clear()
        }
    }

    fun getFrameBitmap(
        seconds: Double,
        onSheetReady: (() -> Unit)? = null,
    ): Bitmap? {
        val currentSpec: StoryboardSpec
        val currentSeq: Int
        val sheetIdx: Int
        val localIdx: Int
        val bytes: ByteArray?

        synchronized(lock) {
            currentSpec = spec ?: return null
            if (currentSpec.fragments.isEmpty()) return null
            currentSeq = specSeq
            val perSheet = (currentSpec.columns * currentSpec.rows).coerceAtLeast(1)
            val located = locateFrame(currentSpec, seconds, perSheet)
            sheetIdx = located.first
            localIdx = located.second
            bytes = sheetBytesCache[sheetIdx]
        }

        if (bytes == null) {
            requestSheet(currentSeq, currentSpec, sheetIdx, onSheetReady)
            return null
        }

        val col = localIdx % currentSpec.columns
        val row = localIdx / currentSpec.columns
        val left = col * currentSpec.width
        val top = row * currentSpec.height
        val rect = Rect(left, top, left + currentSpec.width, top + currentSpec.height)

        return runCatching {
            val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
            }
            try {
                val safeRect = Rect(
                    rect.left.coerceIn(0, decoder.width - 1),
                    rect.top.coerceIn(0, decoder.height - 1),
                    rect.right.coerceIn(1, decoder.width),
                    rect.bottom.coerceIn(1, decoder.height),
                )
                if (safeRect.width() <= 0 || safeRect.height() <= 0) return@runCatching null
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                decoder.decodeRegion(safeRect, opts)
            } finally {
                decoder.recycle()
            }
        }.getOrNull()
    }

    private fun requestSheet(
        seq: Int,
        currentSpec: StoryboardSpec,
        sheetIdx: Int,
        onSheetReady: (() -> Unit)?,
    ) {
        if (sheetIdx < 0 || sheetIdx >= currentSpec.fragments.size) return
        synchronized(lock) {
            if (seq != specSeq || sheetBytesCache.containsKey(sheetIdx) || fetching.contains(sheetIdx)) {
                return
            }
            fetching.add(sheetIdx)
        }
        val url = currentSpec.fragments[sheetIdx].url
        if (url.isBlank()) {
            synchronized(lock) { fetching.remove(sheetIdx) }
            return
        }

        scope.launch {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
                    .get()
                    .build()
                val data = http.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.bytes() else null
                }
                if (data != null && data.isNotEmpty()) {
                    var stored = false
                    synchronized(lock) {
                        if (seq == specSeq) {
                            sheetBytesCache[sheetIdx] = data
                            stored = true
                        }
                    }
                    if (stored) onSheetReady?.invoke()
                }
            } catch (_: Throwable) {
                // Ignore transient storyboard fetch errors
            } finally {
                synchronized(lock) { fetching.remove(sheetIdx) }
            }
        }
    }

    private fun locateFrame(spec: StoryboardSpec, seconds: Double, perSheet: Int): Pair<Int, Int> {
        val sec = seconds.coerceAtLeast(0.0)
        val hasDurations = spec.fragments.all { it.durationSec > 0.0 }
        if (hasDurations) {
            var acc = 0.0
            for (idx in spec.fragments.indices) {
                val fdur = spec.fragments[idx].durationSec
                if (sec < acc + fdur || idx == spec.fragments.lastIndex) {
                    val frac = ((sec - acc) / fdur).coerceIn(0.0, 0.9999)
                    val local = (frac * perSheet).toInt().coerceIn(0, perSheet - 1)
                    return idx to local
                }
                acc += fdur
            }
        }
        val fps = if (spec.fps > 0.0) spec.fps else 0.5
        val frameNum = (sec * fps).toInt().coerceAtLeast(0)
        val sheetIdx = (frameNum / perSheet).coerceIn(0, spec.fragments.lastIndex)
        val localIdx = (frameNum % perSheet).coerceIn(0, perSheet - 1)
        return sheetIdx to localIdx
    }
}
