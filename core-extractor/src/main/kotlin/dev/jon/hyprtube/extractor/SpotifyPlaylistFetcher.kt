package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.ExternalPlaylist
import dev.jon.hyprtube.model.ExternalPlaylistTrack
import dev.jon.hyprtube.model.SpotifyResourceRef
import dev.jon.hyprtube.model.SpotifyResourceType
import dev.jon.hyprtube.model.YouTubeUrlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import java.io.IOException

class SpotifyParseException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Metadata-only playlist & album importer for Spotify (Tier 1 public embed __NEXT_DATA__)
 * and universal CSV / plain-text lists (Tier 3). Zero API keys, zero WebView, zero DRM/audio touch.
 */
class SpotifyPlaylistFetcher {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchFromUrl(rawUrl: String): ExternalPlaylist = withContext(Dispatchers.IO) {
        val ref = parseSpotifyUrl(rawUrl)
            ?: throw SpotifyParseException(
                "Pega un enlace de playlist o álbum de Spotify (open.spotify.com/playlist/… o open.spotify.com/album/…)."
            )

        val req = Request.Builder()
            .url(ref.embedUrl)
            .header("User-Agent", SharedHttpClient.DESKTOP_USER_AGENT)
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .get()
            .build()

        SharedHttpClient.client.newCall(req).execute().use { resp ->
            when {
                resp.code == 404 -> {
                    val msg = if (ref.type == SpotifyResourceType.ALBUM) {
                        "Álbum no encontrado o no disponible."
                    } else {
                        "Playlist no encontrada o es privada."
                    }
                    throw SpotifyParseException(msg)
                }
                resp.code == 429 -> {
                    val retryAfter = resp.header("Retry-After")?.toLongOrNull()
                    throw RateLimitException(statusCode = 429, retryAfterSec = retryAfter)
                }
                resp.code >= 500 -> {
                    throw IOException("Spotify no responde en este momento (HTTP ${resp.code}).")
                }
                !resp.isSuccessful -> {
                    throw IOException("No se pudo abrir el enlace (HTTP ${resp.code}).")
                }
            }
            val html = resp.body?.string().orEmpty()
            if (html.isBlank()) {
                throw SpotifyParseException("Respuesta vacía del enlace público. Prueba importando un archivo CSV.")
            }
            parseEmbedHtml(html, ref)
        }
    }

    fun parseEmbedHtml(html: String, ref: SpotifyResourceRef): ExternalPlaylist {
        val match = NEXT_DATA_REGEX.find(html)
            ?: throw SpotifyParseException(
                "No se encontraron metadatos en el enlace público (puede ser privada o Spotify cambió la página). Usa Importar CSV."
            )
        val rawJson = match.groupValues[1].trim()
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrElse {
            throw SpotifyParseException("No se pudo leer los metadatos de Spotify. Usa Importar CSV.", it)
        }

        val entity = root
            .obj("props")
            ?.obj("pageProps")
            ?.obj("state")
            ?.obj("data")
            ?.obj("entity")
            ?: throw SpotifyParseException(
                "La lista es privada o no está disponible en el enlace público. Exporta un CSV e impórtalo."
            )

        val fallbackTitle = OG_TITLE_REGEX.find(html)?.groupValues?.get(1)?.let(::decodeBasicHtmlEntities)
            ?: HTML_TITLE_REGEX.find(html)?.groupValues?.get(1)?.let(::decodeBasicHtmlEntities)
            ?: if (ref.type == SpotifyResourceType.ALBUM) "Álbum importado" else "Playlist importada"

        val name = cleanText(
            entity.str("name").ifBlank { entity.str("title") }.ifBlank { fallbackTitle }
        ).ifBlank { fallbackTitle }

        val entitySubtitle = cleanText(entity.str("subtitle"))
        val coverUrl = extractCoverUrl(entity)
        val releaseYear = entity.obj("releaseDate")
            ?.str("isoString")
            ?.take(4)
            ?.takeIf { it.length == 4 && it.all(Char::isDigit) }
            .orEmpty()

        val rawTracks = entity.arr("trackList")
            ?: throw SpotifyParseException("No se encontró lista de pistas en este enlace. Usa Importar CSV.")

        val parsedTracks = ArrayList<ExternalPlaylistTrack>(rawTracks.size)
        var skippedCount = 0

        rawTracks.forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val entityType = obj.str("entityType").lowercase()
            if (entityType.isNotBlank() && entityType != "track") {
                skippedCount++
                return@forEach
            }
            val title = cleanText(obj.str("title"))
            if (title.isBlank()) {
                skippedCount++
                return@forEach
            }
            val rawArtists = cleanText(obj.str("subtitle"))
            val artists = if (rawArtists.isBlank() && ref.type == SpotifyResourceType.ALBUM) {
                entitySubtitle
            } else {
                rawArtists
            }
            val durationMs = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
            val durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
            val spotifyTrackId = extractSpotifyTrackId(obj.str("uri"))
            val album = if (ref.type == SpotifyResourceType.ALBUM) {
                name
            } else {
                cleanText(obj.str("album"))
            }

            parsedTracks.add(
                ExternalPlaylistTrack(
                    spotifyTrackId = spotifyTrackId,
                    title = title,
                    artists = artists,
                    album = album,
                    durationSec = durationSec,
                    position = parsedTracks.size,
                )
            )
        }

        val totalCount = entity["totalCount"]?.jsonPrimitive?.longOrNull
            ?: entity["trackCount"]?.jsonPrimitive?.longOrNull
            ?: -1L
        val isTruncated = (totalCount > 0L && rawTracks.size < totalCount) || rawTracks.size >= 100

        return ExternalPlaylist(
            name = name,
            source = ref.type.sourceKey,
            sourceId = ref.id,
            coverUrl = coverUrl,
            subtitle = entitySubtitle,
            releaseYear = releaseYear,
            tracks = parsedTracks,
            isTruncated = isTruncated,
            skippedCount = skippedCount,
        )
    }

    fun parseCsvOrPlainText(
        rawText: String,
        defaultName: String = "Playlist importada",
    ): ExternalPlaylist {
        val cleanedInput = rawText.removePrefix("\uFEFF")
        val lines = parseRfc4180CsvLines(cleanedInput)
            .filter { row -> row.any { it.isNotBlank() } }

        val cleanName = defaultName.substringBeforeLast('.').trim().ifBlank { "Playlist importada" }
        if (lines.isEmpty()) {
            throw SpotifyParseException("El archivo está vacío o no contiene canciones.")
        }

        val firstRow = lines.first()
        val headerMap = detectHeaderIndices(firstRow)

        val tracks = ArrayList<ExternalPlaylistTrack>(lines.size)
        if (headerMap != null) {
            for (i in 1 until lines.size) {
                val cols = lines[i]
                val title = cleanText(cols.getOrNull(headerMap.titleIdx).orEmpty())
                if (title.isBlank()) continue
                val artists = cleanText(
                    headerMap.artistIdx?.let { cols.getOrNull(it) }.orEmpty()
                        .replace(';', ',')
                )
                val album = cleanText(headerMap.albumIdx?.let { cols.getOrNull(it) }.orEmpty())
                val durRaw = headerMap.durationIdx?.let { cols.getOrNull(it) }.orEmpty().trim()
                val durationSec = parseDurationField(durRaw, headerMap.durationIsMs)
                val trackIdRaw = headerMap.spotifyIdIdx?.let { cols.getOrNull(it) }.orEmpty().trim()
                val spotifyTrackId = extractSpotifyTrackId(trackIdRaw).ifBlank {
                    if (SPOTIFY_ID_ONLY_REGEX.matches(trackIdRaw)) trackIdRaw else ""
                }

                tracks.add(
                    ExternalPlaylistTrack(
                        spotifyTrackId = spotifyTrackId,
                        title = title,
                        artists = artists,
                        album = album,
                        durationSec = durationSec,
                        position = tracks.size,
                    )
                )
            }
        } else {
            // Plain text fallback: each non-empty line is "Artist - Title" or free title
            cleanedInput.lineSequence()
                .map { cleanText(it) }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .forEach { line ->
                    val strippedNum = line.replace(Regex("""^\d+[\.\)]\s+"""), "")
                    val split = if (strippedNum.contains(" - ")) {
                        strippedNum.split(" - ", limit = 2)
                    } else if (strippedNum.contains(" – ")) {
                        strippedNum.split(" – ", limit = 2)
                    } else {
                        null
                    }
                    val (artist, title) = if (split != null && split[0].isNotBlank() && split[1].isNotBlank()) {
                        split[0].trim() to split[1].trim()
                    } else {
                        "" to strippedNum
                    }
                    tracks.add(
                        ExternalPlaylistTrack(
                            title = title,
                            artists = artist,
                            position = tracks.size,
                        )
                    )
                }
        }

        if (tracks.isEmpty()) {
            throw SpotifyParseException("No se encontraron canciones válidas en el archivo.")
        }

        return ExternalPlaylist(
            name = cleanName,
            source = "csv",
            sourceId = "",
            tracks = tracks,
            isTruncated = false,
            skippedCount = 0,
        )
    }

    private data class CsvHeaders(
        val titleIdx: Int,
        val artistIdx: Int?,
        val albumIdx: Int?,
        val durationIdx: Int?,
        val durationIsMs: Boolean,
        val spotifyIdIdx: Int?,
    )

    private fun detectHeaderIndices(row: List<String>): CsvHeaders? {
        if (row.size < 2) return null
        val norm = row.map { it.trim().lowercase() }

        val titleIdx = norm.indexOfFirst {
            it in setOf(
                "track name", "title", "song", "song name", "name",
                "nombre de la canción", "nombre de la cancion", "título", "titulo", "canción", "cancion",
            )
        }
        if (titleIdx < 0) return null

        val artistIdx = norm.indexOfFirst {
            it in setOf(
                "artist name(s)", "artist names", "artist name", "artist", "artists",
                "artista", "artistas", "nombre del artista",
            )
        }.takeIf { it >= 0 }

        val albumIdx = norm.indexOfFirst {
            it in setOf("album name", "album", "álbum", "nombre del álbum", "nombre del album")
        }.takeIf { it >= 0 }

        val durationIdx = norm.indexOfFirst {
            it.contains("duration") || it.contains("duración") || it.contains("duracion") || it == "length"
        }.takeIf { it >= 0 }
        val durationIsMs = durationIdx != null && (norm[durationIdx].contains("ms") || norm[durationIdx].contains("milli"))

        val spotifyIdIdx = norm.indexOfFirst {
            it in setOf("track uri", "spotify uri", "uri", "track id", "spotify id")
        }.takeIf { it >= 0 }

        return CsvHeaders(
            titleIdx = titleIdx,
            artistIdx = artistIdx,
            albumIdx = albumIdx,
            durationIdx = durationIdx,
            durationIsMs = durationIsMs,
            spotifyIdIdx = spotifyIdIdx,
        )
    }

    private fun parseDurationField(raw: String, isMsHeader: Boolean): Int {
        if (raw.isBlank()) return 0
        if (raw.contains(":")) {
            return YouTubeUrlParser.parseDurationText(raw)
        }
        val num = raw.toLongOrNull() ?: return 0
        return when {
            isMsHeader || num > 10_000L -> (num / 1000L).toInt().coerceAtLeast(0)
            else -> num.toInt().coerceAtLeast(0)
        }
    }

    private fun parseRfc4180CsvLines(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val currentRow = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                        if (i + 1 < n && text[i + 1] == '\n') i++
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }

    private fun extractCoverUrl(entity: JsonObject): String {
        val coverSources = entity.obj("coverArt")?.arr("sources")
        val firstCover = coverSources?.firstOrNull()?.let { (it as? JsonObject)?.str("url") }.orEmpty()
        if (firstCover.isNotBlank()) return firstCover

        val visualImages = entity.obj("visualIdentity")?.arr("image")
        val firstVisual = visualImages?.firstOrNull()?.let { (it as? JsonObject)?.str("url") }.orEmpty()
        return firstVisual
    }

    private fun extractSpotifyTrackId(uri: String): String {
        val m = SPOTIFY_TRACK_URI_REGEX.find(uri)
        return m?.groupValues?.get(1).orEmpty()
    }

    private fun cleanText(raw: String): String =
        raw.replace('\u00A0', ' ')
            .replace('\u2007', ' ')
            .replace('\u202F', ' ')
            .replace(MULTISPACE_REGEX, " ")
            .trim()

    private fun decodeBasicHtmlEntities(s: String): String =
        s.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()

    private fun JsonObject.obj(key: String): JsonObject? =
        (this[key] as? JsonObject)

    private fun JsonObject.arr(key: String): JsonArray? =
        (this[key] as? JsonArray)

    private fun JsonObject.str(key: String): String =
        runCatching { (this[key] as? JsonElement)?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")

    companion object {
        private val HTTP_SPOTIFY_REGEX = Regex(
            """(?:https?://)?(?:open|play)\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:embed/)?(playlist|album)/([A-Za-z0-9]{15,30})""",
            RegexOption.IGNORE_CASE,
        )
        private val URI_SPOTIFY_REGEX = Regex(
            """spotify:(playlist|album):([A-Za-z0-9]{15,30})""",
            RegexOption.IGNORE_CASE,
        )
        private val SPOTIFY_TRACK_URI_REGEX = Regex(
            """spotify:track:([A-Za-z0-9]{15,30})""",
            RegexOption.IGNORE_CASE,
        )
        private val SPOTIFY_ID_ONLY_REGEX = Regex("""^[A-Za-z0-9]{15,30}$""")
        private val NEXT_DATA_REGEX = Regex(
            """<script\s+id="__NEXT_DATA__"[^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val OG_TITLE_REGEX = Regex(
            """<meta\s+property="og:title"\s+content="([^"]+)"""",
            RegexOption.IGNORE_CASE,
        )
        private val HTML_TITLE_REGEX = Regex(
            """<title[^>]*>([^<]+)</title>""",
            RegexOption.IGNORE_CASE,
        )
        private val MULTISPACE_REGEX = Regex("""\s+""")

        fun parseSpotifyUrl(raw: String?): SpotifyResourceRef? {
            if (raw.isNullOrBlank()) return null
            val text = raw.trim()
            val match = HTTP_SPOTIFY_REGEX.find(text) ?: URI_SPOTIFY_REGEX.find(text) ?: return null
            val kindRaw = match.groupValues[1].lowercase()
            val id = match.groupValues[2]
            val type = when (kindRaw) {
                "playlist" -> SpotifyResourceType.PLAYLIST
                "album" -> SpotifyResourceType.ALBUM
                else -> return null
            }
            return SpotifyResourceRef(type = type, id = id)
        }

        fun isSpotifyUrl(raw: String?): Boolean {
            if (raw.isNullOrBlank()) return false
            val lower = raw.lowercase()
            return lower.contains("open.spotify.com/") || lower.contains("spotify:")
        }
    }
}
