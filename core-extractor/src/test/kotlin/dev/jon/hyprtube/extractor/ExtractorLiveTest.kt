package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.SearchMode
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractorLiveTest {

    @Test
    fun innerTubeSearchMusicRelatedAndSuggestionsWork() = runBlocking {
        val client = InnerTubeClient()
        val t0 = System.currentTimeMillis()
        val allResults = client.search("lofi hip hop", SearchMode.ALL, limit = 8)
        val searchMs = System.currentTimeMillis() - t0
        println("InnerTube ALL search: ${allResults.size} items in ${searchMs}ms; first=${allResults.firstOrNull()?.title}")
        assertTrue("Expected search results", allResults.isNotEmpty())

        val musicResults = client.search("daft punk", SearchMode.MUSIC, limit = 6)
        println("InnerTube MUSIC search: ${musicResults.size} items; first=${musicResults.firstOrNull()?.title}")
        assertTrue("Expected music results", musicResults.isNotEmpty())

        val firstVideo = allResults.first { !it.isPlaylist }
        val related = client.getRelated(firstVideo.videoId, limit = 6)
        println("InnerTube Related: ${related.size} items")
        assertTrue("Expected related videos", related.isNotEmpty())

        val suggestions = client.getSearchSuggestions("daft pu")
        println("Suggestions: $suggestions")
        assertTrue("Expected suggestions", suggestions.isNotEmpty())
    }

    @Test
    fun streamResolverResolvesPlayableDashStreamsWithoutYtDlp() = runBlocking {
        val resolver = StreamResolver()
        // Big Buck Bunny / well-known permanent YouTube video
        val videoId = "aqz-KE-bpKQ"
        val t0 = System.currentTimeMillis()
        val bundle = resolver.resolve(videoId)
        val elapsedMs = System.currentTimeMillis() - t0
        println(
            "StreamResolver resolved '${bundle.title}' in ${elapsedMs}ms | " +
                "heights=${bundle.availableHeights()} | audios=${bundle.audioFormats.size} | " +
                "storyboard=${bundle.storyboard != null} | chapters=${bundle.chapters.size}"
        )
        assertTrue("Expected title", bundle.title.isNotBlank())
        val (vUrl, aUrl) = bundle.selectStreams("1080")
        assertNotNull("Expected video URL", vUrl)
        assertFalse("Video URL must not be blank", vUrl.isNullOrBlank())

        // Verify actual HTTP byte-range fetch succeeds (not 403!)
        val reqBuilder = Request.Builder()
            .url(vUrl!!)
            .header("Range", "bytes=0-1023")
        bundle.httpHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        SharedHttpClient.client.newCall(reqBuilder.build()).execute().use { resp ->
            println("Video stream HTTP status=${resp.code} contentLength=${resp.body?.bytes()?.size}")
            assertTrue("Expected HTTP 200 or 206, got ${resp.code}", resp.code in listOf(200, 206))
        }

        if (!aUrl.isNullOrBlank()) {
            val aReq = Request.Builder()
                .url(aUrl)
                .header("Range", "bytes=0-1023")
            bundle.httpHeaders.forEach { (k, v) -> aReq.header(k, v) }
            SharedHttpClient.client.newCall(aReq.build()).execute().use { resp ->
                println("Audio stream HTTP status=${resp.code} contentLength=${resp.body?.bytes()?.size}")
                assertTrue("Expected Audio HTTP 200 or 206, got ${resp.code}", resp.code in listOf(200, 206))
            }
        }
    }
}
