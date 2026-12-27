package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.StreamBundle
import dev.jon.hyprtube.model.YouTubeUrlParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Multi-tier native Kotlin StreamResolver that eliminates yt-dlp / Python / deno completely:
 *  Tier 1: Direct mobile InnerTube /player (VISIONOS + visitorData / ANDROID_VR / IOS) — ~250-500ms, zero JS engine.
 *  Tier 2: NewPipeExtractor v0.27.1 — signature & n-param deciphering + chapters/storyboards.
 *  Tier 3: Optional user-configured Piped / Invidious fallback instance.
 *
 * Includes a bounded 16-entry LRU cache (15-min TTL) and non-blocking next-track prefetch.
 */
class StreamResolver(
    private val directExtractor: DirectInnerTubeStreamExtractor = DirectInnerTubeStreamExtractor(),
    private val newPipeExtractor: NewPipeStreamExtractor = NewPipeStreamExtractor(),
    private val pipedFallback: PipedFallbackExtractor = PipedFallbackExtractor(),
    private val fallbackInstanceProvider: () -> String = { "" },
    private val maxCacheEntries: Int = 16,
) {
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun resolve(
        videoIdOrUrl: String,
        forceRefresh: Boolean = false,
        preferNewPipeFirst: Boolean = true,
    ): StreamBundle = withContext(Dispatchers.IO) {
        val videoId = YouTubeUrlParser.extractVideoId(videoIdOrUrl)
            ?: videoIdOrUrl.trim().takeIf { it.length == 11 }
            ?: throw IllegalArgumentException("Video ID o URL de YouTube inválido: $videoIdOrUrl")

        if (forceRefresh) {
            directExtractor.resetVisitorData()
        } else {
            synchronized(sharedCacheLock) {
                val hit = sharedCache[videoId]
                if (hit != null && !hit.isExpired()) return@withContext hit
                sharedCache.remove(videoId)
            }
        }

        val errors = mutableListOf<String>()
        var result: StreamBundle? = null
        var rateLimitError: RateLimitException? = null

        if (!preferNewPipeFirst) {
            // Tier 1: Ultra-fast direct InnerTube mobile client
            try {
                val direct = directExtractor.extract(videoId)
                if (direct != null && isUsable(direct)) {
                    result = direct
                }
            } catch (rl: RateLimitException) {
                rateLimitError = rl
                errors.add("InnerTube directo: ${rl.message}")
            } catch (t: Throwable) {
                errors.add("InnerTube directo: ${t.message}")
            }
        }

        // Tier 2: NewPipeExtractor (skip if IP is already rate-limited on direct tier!)
        if (result == null && rateLimitError == null) {
            try {
                val np = newPipeExtractor.extract(videoId)
                if (isUsable(np)) {
                    result = np
                }
            } catch (rl: RateLimitException) {
                rateLimitError = rl
                errors.add("NewPipeExtractor: ${rl.message}")
            } catch (t: Throwable) {
                errors.add("NewPipeExtractor: ${t.message}")
            }
        }

        // If preferNewPipeFirst failed (and NOT due to rate-limit!), still try Tier 1 as backup
        if (result == null && preferNewPipeFirst && rateLimitError == null) {
            try {
                val direct = directExtractor.extract(videoId)
                if (direct != null && isUsable(direct)) {
                    result = direct
                }
            } catch (rl: RateLimitException) {
                rateLimitError = rl
                errors.add("InnerTube directo: ${rl.message}")
            } catch (t: Throwable) {
                errors.add("InnerTube directo: ${t.message}")
            }
        }

        // Tier 3: Optional user-configured Piped / Invidious external instance (different IP, safe even on 429)
        if (result == null) {
            val fallbackBase = fallbackInstanceProvider().trim()
            if (fallbackBase.isNotEmpty()) {
                val fb = runCatching { pipedFallback.extract(videoId, fallbackBase) }
                    .onFailure { errors.add("Fallback ($fallbackBase): ${it.message}") }
                    .getOrNull()
                if (fb != null && isUsable(fb)) {
                    result = fb
                }
            }
        }

        val finalBundle = result
            ?: throw (rateLimitError ?: IOException("No se pudo extraer streams para $videoId (${errors.joinToString("; ")})"))

        synchronized(sharedCacheLock) {
            sharedCache[videoId] = finalBundle
            while (sharedCache.size > maxCacheEntries.coerceAtLeast(DEFAULT_SHARED_CACHE_LIMIT)) {
                val eldestKey = sharedCache.entries.firstOrNull()?.key ?: break
                sharedCache.remove(eldestKey)
            }
        }
        finalBundle
    }

    fun getCached(videoId: String): StreamBundle? = synchronized(sharedCacheLock) {
        val hit = sharedCache[videoId]
        if (hit != null && !hit.isExpired()) hit else null
    }

    fun warmUp() {
        prefetchScope.launch {
            runCatching { newPipeExtractor.warmUp() }
        }
    }

    fun prefetch(videoId: String) {
        if (videoId.length != 11) return
        if (getCached(videoId) != null) return
        prefetchScope.launch {
            runCatching { resolve(videoId, forceRefresh = false) }
        }
    }

    fun invalidate(videoId: String) {
        synchronized(sharedCacheLock) {
            sharedCache.remove(videoId)
        }
    }

    fun clearCache() {
        synchronized(sharedCacheLock) {
            sharedCache.clear()
        }
    }

    private fun isUsable(bundle: StreamBundle): Boolean =
        bundle.formats.any { it.url.isNotBlank() } ||
            bundle.audioCandidates.isNotEmpty() ||
            !bundle.hlsManifestUrl.isNullOrBlank()

    companion object {
        private const val DEFAULT_SHARED_CACHE_LIMIT = 24
        private val sharedCacheLock = Any()
        private val sharedCache = LinkedHashMap<String, StreamBundle>(32, 0.75f, true)
    }
}
