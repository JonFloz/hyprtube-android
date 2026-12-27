package dev.jon.hyprtube.download

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class ChunkedDownloaderTest {

    @Test
    fun chunkedModeFailsFastOnHttp429WithRetryAfterAndZeroRetries() = runBlocking {
        val callCount = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                callCount.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .header("Retry-After", "45")
                    .body("rate limited".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val dl = ChunkedDownloader(http = client)
        val tmp = File.createTempFile("hypr_test_429_chunk", ".part")
        try {
            dl.downloadToFile(
                url = "https://example.invalid/video",
                headers = emptyMap(),
                destinationPartFile = tmp,
                expectedTotalBytes = 3L * 1024L * 1024L, // forces chunked mode
            )
            fail("Expected HttpStatusException(429)")
        } catch (e: ChunkedDownloader.HttpStatusException) {
            assertEquals(429, e.code)
            assertEquals(45L, e.retryAfterSec)
            assertEquals("Must not retry on 429", 1, callCount.get())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun singleStreamModeFailsFastOnHttp429() = runBlocking {
        val callCount = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                callCount.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .header("Retry-After", "30")
                    .body("rate limited".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val dl = ChunkedDownloader(http = client)
        val tmp = File.createTempFile("hypr_test_429_single", ".part")
        try {
            dl.downloadToFile(
                url = "https://example.invalid/audio",
                headers = emptyMap(),
                destinationPartFile = tmp,
                expectedTotalBytes = 128L * 1024L, // single-stream mode
            )
            fail("Expected HttpStatusException(429)")
        } catch (e: ChunkedDownloader.HttpStatusException) {
            assertEquals(429, e.code)
            assertEquals(30L, e.retryAfterSec)
            assertEquals(1, callCount.get())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun probeContentLengthPropagatesHttp429WithoutDoubleRequest() = runBlocking {
        val callCount = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                callCount.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val dl = ChunkedDownloader(http = client)
        val tmp = File.createTempFile("hypr_test_429_probe", ".part")
        try {
            dl.downloadToFile(
                url = "https://example.invalid/unknown_len",
                headers = emptyMap(),
                destinationPartFile = tmp,
                expectedTotalBytes = 0L, // triggers probeContentLength
            )
            fail("Expected HttpStatusException(429)")
        } catch (e: ChunkedDownloader.HttpStatusException) {
            assertEquals(429, e.code)
            assertEquals("probeContentLength must fail immediately on 429", 1, callCount.get())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun chunkedDownloadReassemblesBytesAccurately() = runBlocking {
        val payload = ByteArray(1_500_000) { (it % 251).toByte() }
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val range = chain.request().header("Range") ?: error("Expected Range header")
                val match = Regex("""bytes=(\d+)-(\d+)""").find(range) ?: error("Bad range $range")
                val start = match.groupValues[1].toInt()
                val end = match.groupValues[2].toInt().coerceAtMost(payload.lastIndex)
                val slice = payload.copyOfRange(start, end + 1)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(206)
                    .message("Partial Content")
                    .header("Content-Range", "bytes $start-$end/${payload.size}")
                    .body(slice.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()

        val dl = ChunkedDownloader(http = client)
        val tmp = File.createTempFile("hypr_test_ok", ".part")
        try {
            var lastFraction = 0f
            val written = dl.downloadToFile(
                url = "https://example.invalid/ok",
                headers = emptyMap(),
                destinationPartFile = tmp,
                expectedTotalBytes = payload.size.toLong(),
            ) { sample ->
                lastFraction = sample.fraction
            }
            assertEquals(payload.size.toLong(), written)
            assertTrue(lastFraction >= 0.99f)
            assertArrayEquals(payload, tmp.readBytes())
        } finally {
            tmp.delete()
        }
    }
}
