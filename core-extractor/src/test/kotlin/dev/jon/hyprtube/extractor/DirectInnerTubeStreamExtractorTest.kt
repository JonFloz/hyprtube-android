package dev.jon.hyprtube.extractor

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DirectInnerTubeStreamExtractorTest {

    @Test
    fun loginRequiredAntiBotResponseDoesNotThrowFakeHttp429() {
        val calls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls.incrementAndGet()
                val url = chain.request().url.toString()
                val jsonBody = if (url.contains("/visitor_id")) {
                    """{"responseContext":{"visitorData":"test_vd_123"}}"""
                } else {
                    """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Inicia sesión para confirmar que no eres un bot"}}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(jsonBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val extractor = DirectInnerTubeStreamExtractor(http = client)
        extractor.resetVisitorData()

        // Must return null (allowing StreamResolver to fall back to NewPipe) instead of throwing RateLimitException(429)
        val bundle = extractor.extract("CmTOxezMxFw")
        assertNull("Expected null when all profiles return LOGIN_REQUIRED, not a fake 429 exception", bundle)
        assertTrue("Expected fallback across profiles", calls.get() >= 3)
    }

    @Test
    fun genuineHttp429FailsFastWithRateLimitExceptionAndRetryAfter() {
        val calls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .header("Retry-After", "60")
                    .body("Too Many Requests".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val extractor = DirectInnerTubeStreamExtractor(http = client)
        extractor.resetVisitorData()

        try {
            extractor.extract("CmTOxezMxFw")
            fail("Expected RateLimitException on genuine HTTP 429")
        } catch (rl: RateLimitException) {
            assertEquals(429, rl.statusCode)
            assertEquals(60L, rl.retryAfterSec)
            assertEquals("Must stop immediately on genuine HTTP 429", 1, calls.get())
        }
    }

    @Test
    fun resolvesAndChunkDownloadsTopicAudioTracksWithoutFalse429() = runBlocking {
        val resolver = StreamResolver()
        // YouTube Music "- Topic" Art Tracks from Spotify album "No Mercy" (Neutro Shorty)
        val vids = listOf("CmTOxezMxFw", "jQvIg8De5gw", "mDKYeO9D_OA")

        for (vid in vids) {
            var downloadedOk = false
            var lastError: Throwable? = null

            for (attempt in 1..3) {
                try {
                    val t0 = System.currentTimeMillis()
                    val bundle = resolver.resolve(
                        videoIdOrUrl = "https://www.youtube.com/watch?v=$vid",
                        forceRefresh = attempt > 1,
                        preferNewPipeFirst = attempt == 2,
                    )
                    val elapsed = System.currentTimeMillis() - t0
                    val audio = bundle.selectBestAudio(preferM4a = true)
                    assertTrue("Expected playable audio stream for $vid", audio != null && audio.url.isNotBlank())

                    val clen = audio!!.filesizeApprox.takeIf { it > 0L } ?: run {
                        val probeReq = Request.Builder()
                            .url(audio.url)
                            .header("Range", "bytes=0-0")
                            .apply { bundle.httpHeaders.forEach { (k, v) -> header(k, v) } }
                            .get()
                            .build()
                        SharedHttpClient.downloadClient.newCall(probeReq).execute().use { r ->
                            if (r.code !in listOf(200, 206)) throw java.io.IOException("Probe HTTP ${r.code}")
                            r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                                ?: r.header("Content-Length")?.toLongOrNull()
                                ?: 0L
                        }
                    }
                    assertTrue("Expected positive content length for $vid", clen > 0L)

                    var offset = 0L
                    while (offset < clen) {
                        val end = minOf(offset + 1024L * 1024L - 1L, clen - 1L)
                        val req = Request.Builder()
                            .url(audio.url)
                            .header("Range", "bytes=$offset-$end")
                            .apply { bundle.httpHeaders.forEach { (k, v) -> header(k, v) } }
                            .get()
                            .build()
                        SharedHttpClient.downloadClient.newCall(req).execute().use { resp ->
                            if (resp.code !in listOf(200, 206)) {
                                throw java.io.IOException("Chunk HTTP ${resp.code} at $offset/$clen")
                            }
                            val bytes = resp.body?.bytes()?.size?.toLong() ?: 0L
                            assertTrue("Expected non-empty chunk for $vid", bytes > 0L)
                            offset += bytes
                        }
                    }
                    println("OK $vid '${bundle.title}' (attempt $attempt, ${elapsed}ms): $offset/$clen bytes")
                    downloadedOk = true
                    break
                } catch (rl: RateLimitException) {
                    fail("Unexpected fake RateLimitException(429) on $vid: ${rl.message}")
                } catch (t: Throwable) {
                    lastError = t
                    resolver.invalidate(vid)
                }
            }
            assertTrue("Expected $vid to download cleanly within 3 attempts (lastErr=${lastError?.message})", downloadedOk)
        }
    }
}
