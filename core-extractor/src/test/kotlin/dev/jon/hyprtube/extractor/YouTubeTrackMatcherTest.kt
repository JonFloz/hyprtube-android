package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class YouTubeTrackMatcherTest {

    @Test
    fun prefersStudioTopicTrackOverKaraokeLiveAndWrongDuration() {
        val candidates = listOf(
            VideoItem(
                videoId = "karaoke1111",
                title = "Safe and Sound (Karaoke Version)",
                channel = "Sing King",
                durationSec = 193,
                isMusic = true,
            ),
            VideoItem(
                videoId = "live1111111",
                title = "Capital Cities - Safe and Sound (Live at Coachella)",
                channel = "Capital Cities",
                durationSec = 240,
                isMusic = true,
            ),
            VideoItem(
                videoId = "studio11111",
                title = "Safe And Sound",
                channel = "Capital Cities - Topic",
                durationSec = 193,
                isMusic = true,
            ),
            VideoItem(
                videoId = "slowed11111",
                title = "Safe and Sound (Slowed + Reverb)",
                channel = "Slowed Vibes",
                durationSec = 230,
                isMusic = true,
            ),
        )

        val picked = YouTubeTrackMatcher.selectBestCandidate(
            candidates = candidates,
            query = "Capital Cities - Safe and Sound",
            expectedDurationSec = 193,
            expectedTitle = "Safe and Sound",
            expectedArtist = "Capital Cities",
        )
        assertNotNull(picked)
        assertEquals("studio11111", picked!!.first.videoId)
    }

    @Test
    fun respectsExplicitLiveRequest() {
        val candidates = listOf(
            VideoItem(
                videoId = "studio22222",
                title = "Get Lucky",
                channel = "Daft Punk - Topic",
                durationSec = 369,
                isMusic = true,
            ),
            VideoItem(
                videoId = "live2222222",
                title = "Daft Punk - Get Lucky (Live)",
                channel = "Daft Punk",
                durationSec = 372,
                isMusic = true,
            ),
        )

        val picked = YouTubeTrackMatcher.selectBestCandidate(
            candidates = candidates,
            query = "Daft Punk - Get Lucky (Live)",
            expectedDurationSec = 372,
            expectedTitle = "Get Lucky (Live)",
            expectedArtist = "Daft Punk",
        )
        assertNotNull(picked)
        assertEquals("live2222222", picked!!.first.videoId)
    }
}
