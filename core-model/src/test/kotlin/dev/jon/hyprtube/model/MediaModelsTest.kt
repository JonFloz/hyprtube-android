package dev.jon.hyprtube.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaModelsTest {

    @Test
    fun parsesAllYouTubeUrlFormats() {
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"))
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVM12345678"))
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://m.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("Mira esto https://youtube.com/live/dQw4w9WgXcQ"))
        assertNull(YouTubeUrlParser.extractVideoId("daft punk around the world"))
        assertEquals(
            "PL1234567890abcd",
            YouTubeUrlParser.extractPlaylistId("https://www.youtube.com/playlist?list=PL1234567890abcd"),
        )
        assertTrue(YouTubeUrlParser.isYouTubeUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertFalse(YouTubeUrlParser.isYouTubeUrl("lofi hip hop"))
    }

    @Test
    fun formatsDurationAndPrefersHardwareCodecs() {
        assertEquals("3:45", YouTubeUrlParser.formatDuration(225))
        assertEquals("1:02:05", YouTubeUrlParser.formatDuration(3725))
        assertEquals(3725, YouTubeUrlParser.parseDurationText("1:02:05"))

        val bundle = StreamBundle(
            videoId = "abc12345678",
            title = "Test",
            channel = "Chan",
            durationSec = 200,
            formats = listOf(
                FormatOption("399", 1080, 60f, "mp4", "av01.0.08M.08", url = "https://av1"),
                FormatOption("137", 1080, 30f, "mp4", "avc1.640028", url = "https://h264"),
                FormatOption("248", 1080, 30f, "webm", "vp9", url = "https://vp9"),
                FormatOption("18", 360, 30f, "mp4", "avc1.42001E", url = "https://muxed360", hasAudio = true),
            ),
            audioFormats = listOf(
                AudioFormatOption("251", 160, "webm", "opus", url = "https://opus"),
                AudioFormatOption("140", 128, "m4a", "mp4a.40.2", url = "https://m4a"),
            ),
            audioCandidates = listOf("https://m4a", "https://opus"),
        )

        val (vUrl, aUrl) = bundle.selectStreams("auto")
        assertEquals("https://h264", vUrl)
        assertEquals("https://m4a", aUrl)

        val (dlV, dlA) = bundle.selectDownloadStreamsForMp4(1080)
        assertEquals("137", dlV?.formatId)
        assertEquals("140", dlA?.formatId)

        val fallbacks = bundle.selectFallbackStreams("auto")
        assertTrue(fallbacks.any { it.first == "https://muxed360" && it.second == null })
        assertTrue(fallbacks.any { it.first == "https://h264" && it.second == "https://opus" })
    }

    @Test
    fun pairsVp9WithOpusAndCapsAutoFallbacks() {
        val bundle = StreamBundle(
            videoId = "xyz12345678",
            title = "4K Demo",
            channel = "Chan",
            durationSec = 300,
            formats = listOf(
                FormatOption("313", 2160, 60f, "webm", "vp9", url = "https://vp9_4k"),
                FormatOption("271", 1440, 30f, "webm", "vp9", url = "https://vp9_2k"),
                FormatOption("136", 720, 30f, "mp4", "avc1.4d401f", url = "https://h264_720"),
                FormatOption("247", 720, 30f, "webm", "vp9", url = "https://vp9_720"),
            ),
            audioFormats = listOf(
                AudioFormatOption("251", 160, "webm", "opus", url = "https://opus"),
                AudioFormatOption("140", 128, "m4a", "mp4a.40.2", url = "https://m4a"),
            ),
            audioCandidates = listOf("https://m4a", "https://opus"),
        )

        // When only VP9 is available at 4K (2160p), download must pair VP9 with Opus/WebM so MediaMuxer succeeds
        val (dlV4k, dlA4k) = bundle.selectDownloadStreamsForMp4(2160)
        assertEquals("313", dlV4k?.formatId)
        assertEquals("251", dlA4k?.formatId)

        // When H.264 is available at 720p, download pairs H.264 with AAC/M4A for universal MP4
        val (dlV720, dlA720) = bundle.selectDownloadStreamsForMp4(720)
        assertEquals("136", dlV720?.formatId)
        assertEquals("140", dlA720?.formatId)

        // Auto capped at 720p must NEVER fall back to 2K or 4K streams
        val (autoV, _) = bundle.selectStreams("auto", maxAutoHeight = 720)
        assertEquals("https://h264_720", autoV)
        val fallbacks = bundle.selectFallbackStreams("auto", maxAutoHeight = 720)
        assertTrue(fallbacks.none { it.first == "https://vp9_4k" || it.first == "https://vp9_2k" })
    }

    @Test
    fun musicModePrefersPureAudioAndNeverSelectsHdVideo() {
        val bundle = StreamBundle(
            videoId = "mus12345678",
            title = "Song With HD Video",
            channel = "Artist",
            durationSec = 210,
            formats = listOf(
                FormatOption("137", 1080, 30f, "mp4", "avc1.640028", url = "https://hd1080"),
                FormatOption("22", 720, 30f, "mp4", "avc1.64001F", url = "https://muxed720", hasAudio = true),
                FormatOption("18", 360, 30f, "mp4", "avc1.42001E", url = "https://muxed360", hasAudio = true),
                FormatOption("133", 240, 30f, "mp4", "avc1.4d4015", url = "https://v240", hasAudio = false),
            ),
            audioFormats = listOf(
                AudioFormatOption("251", 160, "webm", "opus", url = "https://opus"),
                AudioFormatOption("140", 128, "m4a", "mp4a.40.2", url = "https://m4a"),
            ),
            audioCandidates = listOf("https://m4a", "https://opus"),
            hlsManifestUrl = "https://hls/manifest.m3u8",
        )

        // Primary music mode stream must be pure audio-only (null videoUrl)
        val (musicV, musicA) = bundle.selectMusicModeStreams()
        assertNull(musicV)
        assertEquals("https://m4a", musicA)

        // Music mode fallbacks must try alternate pure audio first, then <=360p muxed, NEVER 720p/1080p!
        val fallbacks = bundle.selectFallbackStreams(quality = "auto", maxAutoHeight = 1080, audioOnly = true)
        assertEquals(null to "https://opus", fallbacks.first())
        assertTrue(fallbacks.any { it == ("https://muxed360" to null) })
        assertTrue(fallbacks.none { it.first == "https://hd1080" || it.first == "https://muxed720" })
    }

    @Test
    fun musicModeWithoutStandaloneAudioCapsFallbackAt360pOr240p() {
        val muxedOnlyBundle = StreamBundle(
            videoId = "mux12345678",
            title = "Muxed Only",
            channel = "Chan",
            durationSec = 180,
            formats = listOf(
                FormatOption("22", 720, 30f, "mp4", "avc1.64001F", url = "https://muxed720", hasAudio = true),
                FormatOption("18", 360, 30f, "mp4", "avc1.42001E", url = "https://muxed360", hasAudio = true),
                FormatOption("36", 240, 30f, "mp4", "avc1.42001E", url = "https://muxed240", hasAudio = true),
            ),
        )

        val (vUrl, aUrl) = muxedOnlyBundle.selectMusicModeStreams()
        assertEquals("https://muxed360", vUrl)
        assertNull(aUrl)
    }
}
