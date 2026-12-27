package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.SpotifyResourceRef
import dev.jon.hyprtube.model.SpotifyResourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyPlaylistFetcherTest {

    private val fetcher = SpotifyPlaylistFetcher()

    @Test
    fun parsesPlaylistAndAlbumUrlsAndUris() {
        val pl1 = SpotifyPlaylistFetcher.parseSpotifyUrl(
            "https://open.spotify.com/playlist/2HC8AaU5hIPTwpLkEVvamw?sci=spotify%3Acard-config%3A3pAPUOZAidwaXlZPJ1culx&nd=1"
        )
        assertNotNull(pl1)
        assertEquals(SpotifyResourceType.PLAYLIST, pl1!!.type)
        assertEquals("2HC8AaU5hIPTwpLkEVvamw", pl1.id)
        assertEquals("https://open.spotify.com/embed/playlist/2HC8AaU5hIPTwpLkEVvamw", pl1.embedUrl)

        val alb1 = SpotifyPlaylistFetcher.parseSpotifyUrl(
            "https://open.spotify.com/intl-es/album/4aawyAB9vmqN3uQ7FjRGTy?si=abc123"
        )
        assertNotNull(alb1)
        assertEquals(SpotifyResourceType.ALBUM, alb1!!.type)
        assertEquals("4aawyAB9vmqN3uQ7FjRGTy", alb1.id)
        assertEquals("https://open.spotify.com/embed/album/4aawyAB9vmqN3uQ7FjRGTy", alb1.embedUrl)

        val uriPl = SpotifyPlaylistFetcher.parseSpotifyUrl("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        assertEquals(SpotifyResourceType.PLAYLIST, uriPl?.type)

        val uriAlb = SpotifyPlaylistFetcher.parseSpotifyUrl("spotify:album:4aawyAB9vmqN3uQ7FjRGTy")
        assertEquals(SpotifyResourceType.ALBUM, uriAlb?.type)

        assertNull(SpotifyPlaylistFetcher.parseSpotifyUrl("https://open.spotify.com/track/1MKyy1oUeivAmXyO8BKJjd"))
        assertNull(SpotifyPlaylistFetcher.parseSpotifyUrl("https://open.spotify.com/artist/0du5cEVh5yTK9QJze8zA0C"))
        assertNull(SpotifyPlaylistFetcher.parseSpotifyUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun parsesPlaylistNextDataFilteringPodcastsAndNormalizingNbsp() {
        val html = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "type": "playlist",
                        "name": "Xxx",
                        "subtitle": "José",
                        "coverArt": {"sources": [{"url": "https://mosaic.scdn.co/640/test"}]},
                        "trackList": [
                          {"uri": "spotify:track:1MKyy1oUeivAmXyO8BKJjd", "title": "Mantis", "subtitle": "Greeicy,\u00A0Cultura Profética", "duration": 254740, "entityType": "track"},
                          {"uri": "spotify:episode:9999999999999999999999", "title": "Podcast Ep", "subtitle": "Host", "duration": 900000, "entityType": "episode"},
                          {"uri": "spotify:track:5JVbvCHX10U2pLa5DEqGav", "title": "Safe and Sound", "subtitle": "Capital Cities", "duration": 192789, "entityType": "track"}
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script>
            </body></html>
        """.trimIndent()

        val ref = SpotifyResourceRef(SpotifyResourceType.PLAYLIST, "2HC8AaU5hIPTwpLkEVvamw")
        val parsed = fetcher.parseEmbedHtml(html, ref)

        assertEquals("Xxx", parsed.name)
        assertEquals("spotify_playlist", parsed.source)
        assertEquals("https://mosaic.scdn.co/640/test", parsed.coverUrl)
        assertEquals(2, parsed.tracks.size)
        assertEquals(1, parsed.skippedCount)
        assertFalse(parsed.isTruncated)
        assertEquals("Greeicy, Cultura Profética", parsed.tracks[0].artists)
        assertEquals(254, parsed.tracks[0].durationSec)
        assertEquals("1MKyy1oUeivAmXyO8BKJjd", parsed.tracks[0].spotifyTrackId)
    }

    @Test
    fun parsesAlbumNextDataWithArtistFallbackAndAlbumName() {
        val html = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "type": "album",
                        "name": "Random Access Memories",
                        "subtitle": "Daft Punk",
                        "releaseDate": {"isoString": "2013-05-17T00:00:00Z"},
                        "coverArt": {"sources": [{"url": "https://i.scdn.co/image/ram"}]},
                        "trackList": [
                          {"uri": "spotify:track:2Foc5Q5nqNiosCNqttzHof", "title": "Get Lucky", "subtitle": "", "duration": 369626, "entityType": "track"},
                          {"uri": "spotify:track:5W3cjX2J3tjhG8zb6u0qHn", "title": "Instant Crush", "subtitle": "Daft Punk, Julian Casablancas", "duration": 337560, "entityType": "track"}
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script>
            </body></html>
        """.trimIndent()

        val ref = SpotifyResourceRef(SpotifyResourceType.ALBUM, "4m2880jivSbbyEGAKfITCa")
        val parsed = fetcher.parseEmbedHtml(html, ref)

        assertEquals("Random Access Memories", parsed.name)
        assertEquals("spotify_album", parsed.source)
        assertEquals("2013", parsed.releaseYear)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Daft Punk", parsed.tracks[0].artists)
        assertEquals("Random Access Memories", parsed.tracks[0].album)
        assertEquals("Daft Punk, Julian Casablancas", parsed.tracks[1].artists)
    }

    @Test
    fun parsesCsvWithBomCommasAndPlainTextFallback() {
        val csv = "\uFEFFTrack URI,Track Name,Artist Name(s),Album Name,Duration (ms)\r\n" +
            "spotify:track:1MKyy1oUeivAmXyO8BKJjd,\"Song, Pt. 1\",\"Artist A, Artist B\",My Album,215000\r\n" +
            ",\"Simple Song\",Solo Artist,,180000\r\n"

        val parsed = fetcher.parseCsvOrPlainText(csv, "gym_hits.csv")
        assertEquals("gym_hits", parsed.name)
        assertEquals("csv", parsed.source)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Song, Pt. 1", parsed.tracks[0].title)
        assertEquals("Artist A, Artist B", parsed.tracks[0].artists)
        assertEquals(215, parsed.tracks[0].durationSec)
        assertEquals("1MKyy1oUeivAmXyO8BKJjd", parsed.tracks[0].spotifyTrackId)

        val plain = fetcher.parseCsvOrPlainText("1. Capital Cities - Safe and Sound\nAmerican Authors - Best Day Of My Life", "mix.txt")
        assertEquals(2, plain.tracks.size)
        assertEquals("Capital Cities", plain.tracks[0].artists)
        assertEquals("Safe and Sound", plain.tracks[0].title)
        assertTrue(plain.tracks[1].artists == "American Authors")
    }
}
