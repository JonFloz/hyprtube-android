package dev.jon.hyprtube.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class SearchMode(val key: String, val label: String) {
    ALL("all", "Todo"),
    MUSIC("music", "Música"),
    VIDEO("video", "Videos"),
    PLAYLIST("playlist", "Playlists");

    companion object {
        fun fromKey(key: String?): SearchMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ALL
    }
}

@Serializable
enum class LoopMode(val key: String, val label: String) {
    OFF("off", "Sin repetir"),
    ONE("one", "Repetir pista"),
    QUEUE("queue", "Repetir cola");

    fun next(): LoopMode = when (this) {
        OFF -> ONE
        ONE -> QUEUE
        QUEUE -> OFF
    }

    companion object {
        fun fromKey(key: String?): LoopMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: OFF
    }
}

@Serializable
enum class DownloadMode(val key: String, val label: String) {
    MP4("mp4", "Video MP4"),
    MP3("mp3", "Audio MP3"),
    M4A("m4a", "Audio M4A (Directo)");

    companion object {
        fun fromKey(key: String?): DownloadMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MP4
    }
}

@Serializable
enum class DownloadStatus(val key: String) {
    QUEUED("queued"),
    DOWNLOADING("downloading"),
    PROCESSING("processing"),
    COMPLETED("completed"),
    CANCELLED("cancelled"),
    ERROR("error");

    val isActive: Boolean
        get() = this == QUEUED || this == DOWNLOADING || this == PROCESSING

    companion object {
        fun fromKey(key: String?): DownloadStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: QUEUED
    }
}

@Serializable
enum class SleepTimerOption(val label: String, val durationMinutes: Int?) {
    OFF("Desactivado", null),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_45("45 min", 45),
    MIN_60("60 min", 60),
    END_OF_TRACK("Al terminar pista", -1),
}

@Serializable
enum class LocalSortField(val key: String, val label: String, val shortLabel: String) {
    DATE_MODIFIED("date_modified", "Fecha de modificación", "Modificado"),
    DATE_ADDED("date_added", "Fecha de creación", "Creado"),
    TITLE("title", "Nombre", "Nombre"),
    ARTIST("artist", "Artista", "Artista"),
    DURATION("duration", "Duración", "Duración");

    fun directionLabel(direction: LocalSortDirection): String = when (this) {
        TITLE, ARTIST -> if (direction == LocalSortDirection.ASC) "A → Z" else "Z → A"
        DATE_MODIFIED, DATE_ADDED -> if (direction == LocalSortDirection.DESC) "Más recientes" else "Más antiguos"
        DURATION -> if (direction == LocalSortDirection.DESC) "Más largas" else "Más cortas"
    }

    fun compactPillLabel(direction: LocalSortDirection): String = when (this) {
        TITLE -> if (direction == LocalSortDirection.ASC) "A–Z" else "Z–A"
        ARTIST -> if (direction == LocalSortDirection.ASC) "Artista ↑" else "Artista ↓"
        DATE_MODIFIED -> if (direction == LocalSortDirection.DESC) "Modif. ↓" else "Modif. ↑"
        DATE_ADDED -> if (direction == LocalSortDirection.DESC) "Creac. ↓" else "Creac. ↑"
        DURATION -> if (direction == LocalSortDirection.DESC) "Durac. ↓" else "Durac. ↑"
    }

    companion object {
        fun fromKey(key: String?): LocalSortField =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DATE_MODIFIED
    }
}

@Serializable
enum class LocalSortDirection(val key: String, val label: String) {
    DESC("desc", "Descendente"),
    ASC("asc", "Ascendente");

    fun toggle(): LocalSortDirection = if (this == DESC) ASC else DESC

    companion object {
        fun fromKey(key: String?): LocalSortDirection =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DESC
    }
}

@Serializable
enum class QueueKind(val key: String, val defaultTitle: String) {
    OFFLINE_MUSIC("offline_music", "Playlist actual"),
    MEDIA_QUEUE("media", "Cola de reproducción");

    companion object {
        fun fromKey(key: String?): QueueKind =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MEDIA_QUEUE
    }
}

@Serializable
data class VideoItem(
    val videoId: String,
    val title: String,
    val channel: String = "",
    val durationSec: Int = 0,
    val durationText: String = "",
    val viewsText: String = "",
    val thumbnailUrl: String = "",
    val isMusic: Boolean = false,
    val url: String = "",
    val isPlaylist: Boolean = false,
    val playlistId: String = "",
    val videoCountText: String = "",
    val lastPositionSec: Double = 0.0,
    val playCount: Int = 0,
    val isLocal: Boolean = false,
    val isLocalVideo: Boolean = false,
    val localUri: String = "",
    val localPath: String = "",
    val album: String = "",
    val albumId: Long = -1L,
    val folderPath: String = "",
    val dateAddedSec: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val matchQuery: String = "",
    val onlineTrackId: String = "",
) {
    val isPlayable: Boolean
        get() = !isPlaylist && ((isLocal && localUri.isNotBlank()) || videoId.length == 11 || matchQuery.isNotBlank())

    val isOfflineAudio: Boolean
        get() = isLocal && !isLocalVideo

    val queueKind: QueueKind
        get() = if (isOfflineAudio) QueueKind.OFFLINE_MUSIC else QueueKind.MEDIA_QUEUE

    val normalizedUrl: String
        get() = when {
            isLocal && localUri.isNotBlank() -> localUri
            url.isNotBlank() -> url
            isPlaylist && playlistId.isNotBlank() -> "https://www.youtube.com/playlist?list=$playlistId"
            videoId.isNotBlank() -> "https://www.youtube.com/watch?v=$videoId"
            else -> ""
        }

    val normalizedThumbnailUrl: String
        get() = when {
            thumbnailUrl.isNotBlank() -> thumbnailUrl
            !isLocal && !isPlaylist && videoId.length == 11 -> "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            else -> ""
        }

    val displayDuration: String
        get() = when {
            durationText.isNotBlank() -> durationText
            durationSec > 0 -> YouTubeUrlParser.formatDuration(durationSec)
            else -> ""
        }

    val effectiveDurationSec: Int
        get() = if (durationSec > 0) durationSec else YouTubeUrlParser.parseDurationText(durationText)
}

@Serializable
data class LocalFolderInfo(
    val path: String,
    val displayName: String,
    val totalCount: Int = 0,
    val eligibleCount: Int = 0,
    val isAutoExcluded: Boolean = false,
    val isEnabled: Boolean = true,
)

@Serializable
data class LocalPlaylist(
    val id: String,
    val name: String,
    val items: List<VideoItem> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val totalDurationSec: Int
        get() = items.sumOf { it.effectiveDurationSec.coerceAtLeast(0) }
}

@Serializable
data class FormatOption(
    val formatId: String,
    val height: Int,
    val fps: Float = 0f,
    val ext: String = "mp4",
    val vcodec: String = "",
    val bitrate: Int = 0,
    val filesizeApprox: Long = 0L,
    val url: String = "",
    val hasAudio: Boolean = false,
    val protocol: String = "https",
    val mimeType: String = "",
) {
    val label: String
        get() {
            val stdH = standardHeight
            val fpsStr = if (fps >= 48f) "${fps.roundToInt()}" else ""
            return "${stdH}p$fpsStr"
        }

    val standardHeight: Int
        get() = StreamBundle.snapToStandardHeight(height)

    val isH264: Boolean
        get() {
            val vc = vcodec.lowercase()
            return vc.contains("avc1") || vc.contains("h264") || mimeType.lowercase().contains("avc1")
        }

    val isVp9: Boolean
        get() {
            val vc = vcodec.lowercase()
            return vc.contains("vp9") || vc.contains("vp09") || mimeType.lowercase().contains("vp9")
        }

    val isAv1: Boolean
        get() {
            val vc = vcodec.lowercase()
            return vc.contains("av01") || vc.contains("av1") || mimeType.lowercase().contains("av01")
        }
}

@Serializable
data class AudioFormatOption(
    val formatId: String,
    val bitrateKbps: Int = 128,
    val ext: String = "m4a",
    val acodec: String = "",
    val mimeType: String = "",
    val filesizeApprox: Long = 0L,
    val url: String = "",
    val protocol: String = "https",
) {
    val isAacM4a: Boolean
        get() {
            val lower = "${ext.lowercase()} ${acodec.lowercase()} ${mimeType.lowercase()}"
            return lower.contains("m4a") || lower.contains("mp4a") || lower.contains("aac")
        }

    val isOpusWebm: Boolean
        get() {
            val lower = "${ext.lowercase()} ${acodec.lowercase()} ${mimeType.lowercase()}"
            return lower.contains("opus") || lower.contains("webm")
        }
}

@Serializable
data class ChapterItem(
    val title: String,
    val startTimeSec: Double,
    val endTimeSec: Double = 0.0,
)

@Serializable
data class SponsorSegment(
    val category: String,
    val startTimeSec: Double,
    val endTimeSec: Double,
    val uuid: String = "",
) {
    val displayLabel: String
        get() = when (category) {
            "sponsor" -> "Patrocinio"
            "selfpromo" -> "Autopromoción"
            "interaction" -> "Recordatorio"
            "intro" -> "Intro"
            "outro" -> "Outro"
            "music_offtopic" -> "Sin música"
            else -> category
        }
}

@Serializable
data class StoryboardFragment(
    val url: String,
    val durationSec: Double = 0.0,
)

@Serializable
data class StoryboardSpec(
    val width: Int,
    val height: Int,
    val columns: Int,
    val rows: Int,
    val fps: Double,
    val fragments: List<StoryboardFragment> = emptyList(),
)

@Serializable
data class StreamBundle(
    val videoId: String,
    val title: String,
    val channel: String,
    val durationSec: Int,
    val videoUrl: String? = null,
    val audioUrl: String? = null,
    val hlsManifestUrl: String? = null,
    val formats: List<FormatOption> = emptyList(),
    val audioFormats: List<AudioFormatOption> = emptyList(),
    val audioCandidates: List<String> = emptyList(),
    val httpHeaders: Map<String, String> = emptyMap(),
    val bestThumbnail: String = "",
    val chapters: List<ChapterItem> = emptyList(),
    val artist: String = "",
    val album: String = "",
    val track: String = "",
    val releaseYear: String = "",
    val viewCount: Long = 0L,
    val storyboard: StoryboardSpec? = null,
    val isLive: Boolean = false,
    val fetchedAtMs: Long = System.currentTimeMillis(),
) {
    fun isExpired(ttlMs: Long = 900_000L, nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - fetchedAtMs) > ttlMs

    fun availableHeights(): List<Int> =
        formats.asSequence()
            .filter { it.url.isNotBlank() && it.height >= 120 }
            .map { it.standardHeight }
            .distinct()
            .sortedDescending()
            .toList()

    fun selectBestAudio(preferM4a: Boolean = true): AudioFormatOption? {
        val valid = audioFormats.filter { it.url.isNotBlank() }
        if (valid.isEmpty()) return null
        return valid.maxWithOrNull(
            compareBy<AudioFormatOption>(
                { if (preferM4a && it.isAacM4a) 2 else if (it.isOpusWebm) 1 else 0 },
                { it.bitrateKbps },
            )
        )
    }

    fun selectStreams(
        quality: String = "auto",
        preferHls: Boolean = false,
        maxAutoHeight: Int = 1080,
    ): Pair<String?, String?> {
        if (isLive && !hlsManifestUrl.isNullOrBlank()) {
            return hlsManifestUrl to null
        }

        val primaryAudio = audioCandidates.firstOrNull()
            ?: selectBestAudio(preferM4a = true)?.url
            ?: audioUrl

        if (formats.isEmpty()) {
            if (!videoUrl.isNullOrBlank()) return videoUrl to primaryAudio
            if (!hlsManifestUrl.isNullOrBlank()) return hlsManifestUrl to null
            return null to primaryAudio
        }

        val targetHeight = if (quality.equals("auto", ignoreCase = true)) {
            maxAutoHeight
        } else {
            snapToStandardHeight(quality.filter { it.isDigit() }.toIntOrNull() ?: maxAutoHeight)
        }

        val validFormats = formats.filter { it.url.isNotBlank() && it.height >= 120 }
        val candidates = validFormats.filter { it.standardHeight in 144..targetHeight }
        val chosen = if (candidates.isNotEmpty()) {
            candidates.maxWithOrNull(formatComparator(preferHls))
        } else {
            validFormats.minByOrNull { it.standardHeight }
        } ?: return (videoUrl ?: hlsManifestUrl) to primaryAudio

        return if (chosen.hasAudio) {
            chosen.url to null
        } else {
            chosen.url to primaryAudio
        }
    }

    /**
     * Selects streams for Music / Audio-Only mode:
     * 1. Pure audio-only stream first (0 KB video, zero quality fluctuation or MergingMediaSource risk).
     * 2. If no standalone audio stream exists, falls back strictly to low-res 240p/360p muxed video
     *    (never 720p/1080p Auto HD video).
     */
    fun selectMusicModeStreams(
        maxFallbackVideoHeight: Int = MUSIC_FALLBACK_MAX_HEIGHT,
    ): Pair<String?, String?> {
        if (isLive && !hlsManifestUrl.isNullOrBlank()) {
            return hlsManifestUrl to null
        }

        val bestAudio = selectBestAudio(preferM4a = true)?.url
            ?: audioCandidates.firstOrNull { it.isNotBlank() }
            ?: audioUrl?.takeIf { it.isNotBlank() }
        if (!bestAudio.isNullOrBlank()) {
            return null to bestAudio
        }

        val cappedH = snapToStandardHeight(maxFallbackVideoHeight).coerceAtMost(MUSIC_FALLBACK_MAX_HEIGHT)
        val validMuxed = formats.filter { it.hasAudio && it.url.isNotBlank() && it.height >= 120 }
        val lowMuxed = validMuxed
            .filter { it.standardHeight in 240..cappedH }
            .maxWithOrNull(formatComparator(preferHls = false))
            ?: validMuxed.filter { it.standardHeight <= cappedH }.maxByOrNull { it.standardHeight }
            ?: validMuxed.minByOrNull { it.standardHeight }
        if (lowMuxed != null) {
            return lowMuxed.url to null
        }

        if (!hlsManifestUrl.isNullOrBlank()) {
            return hlsManifestUrl to null
        }
        return selectStreams(quality = "${cappedH}p", preferHls = false, maxAutoHeight = cappedH)
    }

    fun selectFallbackStreams(
        quality: String = "auto",
        maxAutoHeight: Int = 1080,
        audioOnly: Boolean = false,
    ): List<Pair<String?, String?>> {
        if (audioOnly || quality.equals("audio_only", ignoreCase = true)) {
            val primary = selectMusicModeStreams(maxFallbackVideoHeight = MUSIC_FALLBACK_MAX_HEIGHT)
            val fallbacks = mutableListOf<Pair<String?, String?>>()

            // 1. Alternate pure audio-only streams first (M4A + Opus diversity, zero video stall risk)
            val allAudioUrls = buildList {
                audioFormats.filter { it.url.isNotBlank() }.forEach { add(it.url) }
                audioCandidates.filter { it.isNotBlank() }.forEach { add(it) }
                audioUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.distinct()
            for (altAudio in allAudioUrls) {
                val pair: Pair<String?, String?> = null to altAudio
                if (pair != primary && pair !in fallbacks) {
                    fallbacks.add(pair)
                }
            }

            // 2. Low-resolution progressive muxed stream strictly capped to 240p/360p (never HD 720p/1080p)
            val validMuxed = formats.filter { it.hasAudio && it.url.isNotBlank() }
            val lowMuxed = validMuxed
                .filter { it.standardHeight in 240..MUSIC_FALLBACK_MAX_HEIGHT }
                .maxByOrNull { it.standardHeight }
                ?: validMuxed.filter { it.standardHeight <= MUSIC_FALLBACK_MAX_HEIGHT }.maxByOrNull { it.standardHeight }
                ?: validMuxed.minByOrNull { it.standardHeight }
            if (lowMuxed != null) {
                val pair: Pair<String?, String?> = lowMuxed.url to null
                if (pair != primary && pair !in fallbacks) {
                    fallbacks.add(pair)
                }
            }

            // 3. HLS manifest last resort (ExoPlayer keeps TRACK_TYPE_VIDEO disabled & capped <= 360p)
            if (!hlsManifestUrl.isNullOrBlank()) {
                val hlsPair: Pair<String?, String?> = hlsManifestUrl to null
                if (hlsPair != primary && hlsPair !in fallbacks) {
                    fallbacks.add(hlsPair)
                }
            }
            return fallbacks
        }

        val targetHeight = if (quality.equals("auto", ignoreCase = true)) {
            maxAutoHeight
        } else {
            snapToStandardHeight(quality.filter { it.isDigit() }.toIntOrNull() ?: maxAutoHeight)
        }
        val primary = selectStreams(quality = quality, preferHls = false, maxAutoHeight = maxAutoHeight)
        val fallbacks = mutableListOf<Pair<String?, String?>>()

        // 1. Progressive muxed stream within targetHeight (most resilient against DASH 403 / split errors)
        val validMuxed = formats.filter { it.hasAudio && it.url.isNotBlank() }
        val muxed = validMuxed.filter { it.standardHeight <= targetHeight }.maxByOrNull { it.standardHeight }
            ?: validMuxed.minByOrNull { it.standardHeight }
        if (muxed != null) {
            val pair = muxed.url to null
            if (pair != primary) fallbacks.add(pair)
        }

        // 2. Alternate audio candidate with primary video
        for (altAudio in audioCandidates.drop(1).take(3)) {
            val pair = primary.first to altAudio
            if (pair != primary && pair !in fallbacks) {
                fallbacks.add(pair)
            }
        }

        // 3. HLS manifest fallback (works reliably on Android Media3)
        if (!hlsManifestUrl.isNullOrBlank()) {
            val hlsPair = hlsManifestUrl to null
            if (hlsPair != primary && hlsPair !in fallbacks) {
                fallbacks.add(hlsPair)
            }
        }

        // 4. Alternative video stream capped to targetHeight (never jumps above Auto display cap!)
        val validAlt = formats.filter { it.url.isNotBlank() && it.url != primary.first }
        val altVideo = validAlt.filter { it.standardHeight <= targetHeight }.maxByOrNull { it.standardHeight }
            ?: validAlt.minByOrNull { it.standardHeight }
        if (altVideo != null) {
            val pair = if (altVideo.hasAudio) altVideo.url to null else altVideo.url to primary.second
            if (pair != primary && pair !in fallbacks) {
                fallbacks.add(pair)
            }
        }

        return fallbacks
    }

    /**
     * Picks codec-compatible video + audio streams for MediaMuxer packaging:
     * - H.264/HEVC + AAC/M4A -> MP4 (universal playback in Gallery, iOS, Windows, Linux)
     * - VP9 + Opus/WebM -> WebM (prevents MediaMuxer IllegalArgumentException on 1440p/4K VP9!)
     */
    fun selectDownloadStreamsForMp4(targetHeight: Int): Pair<FormatOption?, AudioFormatOption?> {
        val normTarget = snapToStandardHeight(targetHeight)
        val validVideos = formats.filter { it.url.isNotBlank() && it.protocol != "m3u8_native" && it.height >= 120 }
        val anyWithin = validVideos.filter { it.standardHeight in 144..normTarget }
        val bestHeight = anyWithin.maxOfOrNull { it.standardHeight }
        val h264AtBestHeight = if (bestHeight != null) {
            anyWithin.filter { it.standardHeight == bestHeight && it.isH264 }
        } else {
            emptyList()
        }

        val chosenVideo = when {
            h264AtBestHeight.isNotEmpty() -> h264AtBestHeight.maxWithOrNull(
                compareBy<FormatOption>({ !it.hasAudio }, { it.fps }, { it.bitrate })
            )
            anyWithin.isNotEmpty() -> anyWithin.maxWithOrNull(
                compareBy<FormatOption>({ it.standardHeight }, { if (it.isH264) 3 else if (it.isVp9) 2 else 0 }, { it.fps }, { it.bitrate })
            )
            else -> validVideos.minByOrNull { it.standardHeight }
        }

        val chosenAudio = if (chosenVideo?.hasAudio == true) {
            null
        } else {
            // Pair VP9 with Opus/WebM so MUXER_OUTPUT_WEBM succeeds; pair H.264/HEVC/AV1 with AAC/M4A for MP4
            val preferM4a = chosenVideo == null || !chosenVideo.isVp9
            selectBestAudio(preferM4a = preferM4a)
        }
        return chosenVideo to chosenAudio
    }

    companion object {
        const val MUSIC_FALLBACK_MAX_HEIGHT: Int = 360
        val STANDARD_HEIGHTS: List<Int> = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)
        private val QUALITY_LABEL_REGEX = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)

        /**
         * Snaps any pixel height to YouTube's standard quality tiers (2160, 1440, 1080, 720, 480, 360, 240, 144).
         */
        fun snapToStandardHeight(rawHeight: Int): Int = when {
            rawHeight >= 1800 -> 2160
            rawHeight >= 1260 -> 1440
            rawHeight >= 900 -> 1080
            rawHeight >= 600 -> 720
            rawHeight >= 420 -> 480
            rawHeight >= 300 -> 360
            rawHeight >= 200 -> 240
            else -> 144
        }

        /**
         * Normalizes ultrawide (e.g. 3840x1600 -> 2160p, 1920x800 -> 1080p, 1280x534 -> 720p) and
         * vertical/Shorts (e.g. 1080x1920 -> 1080p) streams back to standard YouTube quality tiers.
         */
        fun normalizeStandardHeight(
            width: Int,
            height: Int,
            qualityLabel: String? = null,
        ): Int {
            val fromLabel = qualityLabel?.let { QUALITY_LABEL_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }
            if (fromLabel != null && fromLabel >= 120) {
                return snapToStandardHeight(fromLabel)
            }
            val effective = when {
                width > 0 && height > 0 && height > width -> width // Vertical Shorts: short side defines quality
                width > 0 && height > 0 -> maxOf(height, (width * 9 + 8) / 16) // Ultrawide 2.39:1 -> 16:9 tier
                height > 0 -> height
                width > 0 -> (width * 9 + 8) / 16
                else -> 0
            }
            if (effective < 120) return 0
            return snapToStandardHeight(effective)
        }

        fun formatComparator(preferHls: Boolean = false): Comparator<FormatOption> =
            compareBy<FormatOption>(
                { it.standardHeight },
                {
                    val isHls = if (it.protocol == "m3u8_native") 1 else 0
                    if (preferHls) isHls else (1 - isHls)
                },
                {
                    // Prefer HW-accelerated codecs on Unisoc/Exynos/Snapdragon (avoid SW AV1)
                    when {
                        it.isH264 -> 3
                        it.isVp9 -> 2
                        it.isAv1 -> 0
                        else -> 1
                    }
                },
                { it.fps },
                { if (it.ext.equals("mp4", ignoreCase = true)) 1 else 0 },
                { it.bitrate },
            )
    }
}

@Serializable
data class DownloadTask(
    val id: String,
    val videoId: String = "",
    val title: String,
    val channel: String = "",
    val thumbnailUrl: String = "",
    val url: String,
    val mode: DownloadMode,
    val quality: String,
    val outputDir: String = "",
    val progress: Float = 0f,
    val speed: String = "",
    val eta: String = "",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val outputPath: String = "",
    val contentUri: String = "",
    val error: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class RecentSearch(
    val query: String,
    val mode: SearchMode = SearchMode.ALL,
    val usedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class AppThemeMode(val key: String, val label: String) {
    AMBIENT("ambient", "Hypr Ambient"),
    AKIRA("akira", "HyprTube Akira"),
    VOID("void", "Void Bento"),
    ;

    companion object {
        fun fromKey(raw: String?): AppThemeMode = when {
            raw.equals("void", ignoreCase = true) || raw.equals("void-bento", ignoreCase = true) -> VOID
            else -> entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: AMBIENT
        }
    }
}

@Serializable
data class EqualizerProfile(
    val id: String,
    val name: String,
    val bandsDb: List<Int> = EqualizerConfig.FLAT_BANDS,
    val bassBoost: Int = 0,
    val subtitle: String = "",
    val isBuiltIn: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    fun normalized(): EqualizerProfile = copy(
        id = id.trim(),
        name = name.trim().take(36),
        bandsDb = EqualizerConfig.normalizeBands(bandsDb),
        bassBoost = bassBoost.coerceIn(0, EqualizerConfig.MAX_BASS),
        subtitle = subtitle.trim().take(48),
    )
}

@Serializable
data class EqualizerConfig(
    val enabled: Boolean = false,
    val activeProfileId: String? = null,
    val bandsDb: List<Int> = FLAT_BANDS,
    val bassBoost: Int = 0,
    val profiles: List<EqualizerProfile> = emptyList(),
) {
    val builtInProfiles: List<EqualizerProfile>
        get() = BUILT_IN_PROFILES

    val allProfiles: List<EqualizerProfile>
        get() = BUILT_IN_PROFILES + profiles

    val activeProfile: EqualizerProfile?
        get() = activeProfileId?.let { id -> allProfiles.firstOrNull { it.id == id } }

    val isFlat: Boolean
        get() = bandsDb.all { it == 0 } && bassBoost == 0

    val isModifiedFromActiveProfile: Boolean
        get() {
            val active = activeProfile ?: return false
            return bandsDb != active.bandsDb || bassBoost != active.bassBoost
        }

    val activeDisplayName: String?
        get() = when {
            !enabled -> null
            activeProfile != null -> activeProfile!!.name
            else -> "Personalizado"
        }

    fun normalized(): EqualizerConfig {
        val cleanProfiles = profiles
            .map { it.copy(isBuiltIn = false).normalized() }
            .filter { it.id.isNotBlank() && it.name.isNotBlank() && it.id !in BUILT_IN_IDS }
            .distinctBy { it.id }
        val validActiveId = activeProfileId?.takeIf { id ->
            id in BUILT_IN_IDS || cleanProfiles.any { it.id == id }
        }
        return copy(
            activeProfileId = validActiveId,
            bandsDb = normalizeBands(bandsDb),
            bassBoost = bassBoost.coerceIn(0, MAX_BASS),
            profiles = cleanProfiles,
        )
    }

    fun withBand(index: Int, db: Int): EqualizerConfig {
        if (index !in 0 until BAND_COUNT) return this
        val next = normalizeBands(bandsDb).toMutableList()
        next[index] = db.coerceIn(MIN_DB, MAX_DB)
        return copy(bandsDb = next)
    }

    fun withBass(level: Int): EqualizerConfig =
        copy(bassBoost = level.coerceIn(0, MAX_BASS))

    fun resetFlat(): EqualizerConfig =
        copy(activeProfileId = PRESET_NORMAL_ID, bandsDb = FLAT_BANDS, bassBoost = 0)

    fun selectProfile(profileId: String): EqualizerConfig {
        val target = allProfiles.firstOrNull { it.id == profileId } ?: return this
        return copy(
            enabled = true,
            activeProfileId = target.id,
            bandsDb = normalizeBands(target.bandsDb),
            bassBoost = target.bassBoost.coerceIn(0, MAX_BASS),
        )
    }

    fun saveAsNewProfile(rawName: String, id: String, nowMs: Long = System.currentTimeMillis()): EqualizerConfig {
        val cleanName = rawName.trim().take(36)
        if (cleanName.isEmpty() || id in BUILT_IN_IDS) return this
        val profile = EqualizerProfile(
            id = id,
            name = cleanName,
            bandsDb = normalizeBands(bandsDb),
            bassBoost = bassBoost.coerceIn(0, MAX_BASS),
            isBuiltIn = false,
            updatedAtMs = nowMs,
        )
        return copy(
            enabled = true,
            activeProfileId = profile.id,
            profiles = profiles + profile,
        ).normalized()
    }

    fun updateExistingProfile(
        profileId: String,
        newName: String? = null,
        newBandsDb: List<Int>? = null,
        newBassBoost: Int? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): EqualizerConfig {
        if (profileId in BUILT_IN_IDS) return this
        var found = false
        val updated = profiles.map { p ->
            if (p.id != profileId) {
                p
            } else {
                found = true
                p.copy(
                    name = (newName?.trim()?.takeIf { it.isNotEmpty() } ?: p.name).take(36),
                    bandsDb = normalizeBands(newBandsDb ?: p.bandsDb),
                    bassBoost = (newBassBoost ?: p.bassBoost).coerceIn(0, MAX_BASS),
                    isBuiltIn = false,
                    updatedAtMs = nowMs,
                )
            }
        }
        if (!found) return this
        val isActive = activeProfileId == profileId
        return copy(
            bandsDb = if (isActive && newBandsDb != null) normalizeBands(newBandsDb) else bandsDb,
            bassBoost = if (isActive && newBassBoost != null) newBassBoost.coerceIn(0, MAX_BASS) else bassBoost,
            profiles = updated,
        ).normalized()
    }

    fun deleteProfile(profileId: String): EqualizerConfig {
        if (profileId in BUILT_IN_IDS) return this
        val nextProfiles = profiles.filterNot { it.id == profileId }
        val wasActive = activeProfileId == profileId
        return copy(
            activeProfileId = if (wasActive) null else activeProfileId,
            profiles = nextProfiles,
        ).normalized()
    }

    companion object {
        const val BAND_COUNT = 10
        const val MIN_DB = -12
        const val MAX_DB = 12
        const val MAX_BASS = 100
        val FLAT_BANDS: List<Int> = List(BAND_COUNT) { 0 }
        val BAND_FREQUENCIES_HZ: List<Int> = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val BAND_LABELS: List<String> = listOf("31", "63", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")

        const val PRESET_NORMAL_ID = "preset_normal"
        const val PRESET_AIRPODS_ID = "preset_airpods"
        const val PRESET_EARPHONES_ID = "preset_earphones"
        const val PRESET_BT_SPEAKER_ID = "preset_bt_speaker"

        /**
         * 4 acoustically calibrated default profiles:
         * 1. Modo Normal: bit-exact flat 0 dB (untouched sound).
         * 2. AirPods (Pro 1-3 & Gen 1-3): restores sub-bass roll-off, clears 250 Hz thickness,
         *    preserves neutral Apple mids, adds airy non-fatiguing sparkle above 8 kHz.
         * 3. Audífonos (QKZ / Cable e inalámbricos): tames V-shaped 125-250 Hz bass bloat and
         *    4-8 kHz sibilant peaks while bringing recessed vocals (500-2K Hz) forward cleanly.
         * 4. Parlante Bluetooth: trims wasteful 31 Hz excursion, boosts 63-125 Hz kick punch,
         *    cuts 250-500 Hz boxy cabinet resonance, and adds crisp room projection (2-8 kHz).
         */
        val BUILT_IN_PROFILES: List<EqualizerProfile> = listOf(
            EqualizerProfile(
                id = PRESET_NORMAL_ID,
                name = "Modo Normal",
                bandsDb = listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
                bassBoost = 0,
                subtitle = "Plano · Sin cambios",
                isBuiltIn = true,
                updatedAtMs = 0L,
            ),
            EqualizerProfile(
                id = PRESET_AIRPODS_ID,
                name = "AirPods",
                bandsDb = listOf(3, 2, 0, -1, 0, 0, 1, 1, 2, 2),
                bassBoost = 15,
                subtitle = "Pro 1–3 y Gen 1–3",
                isBuiltIn = true,
                updatedAtMs = 0L,
            ),
            EqualizerProfile(
                id = PRESET_EARPHONES_ID,
                name = "Audífonos (QKZ)",
                bandsDb = listOf(1, -1, -3, -2, 1, 2, 2, -1, -2, 2),
                bassBoost = 0,
                subtitle = "Cable e inalámbricos",
                isBuiltIn = true,
                updatedAtMs = 0L,
            ),
            EqualizerProfile(
                id = PRESET_BT_SPEAKER_ID,
                name = "Parlante Bluetooth",
                bandsDb = listOf(-2, 3, 2, -2, -1, 0, 1, 2, 2, 1),
                bassBoost = 20,
                subtitle = "Bocinas y altavoces BT",
                isBuiltIn = true,
                updatedAtMs = 0L,
            ),
        )

        val BUILT_IN_IDS: Set<String> = BUILT_IN_PROFILES.mapTo(HashSet()) { it.id }

        fun normalizeBands(raw: List<Int>): List<Int> =
            List(BAND_COUNT) { idx -> (raw.getOrNull(idx) ?: 0).coerceIn(MIN_DB, MAX_DB) }
    }
}

@Serializable
data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.AMBIENT,
    val preferredQuality: String = "auto",
    val mobileDataQuality: String = "480",
    val dataSaverEnabled: Boolean = false,
    val wifiOnlyDownloads: Boolean = false,
    val audioOnly: Boolean = false,
    val speed: Float = 1.0f,
    val loopMode: LoopMode = LoopMode.OFF,
    val autoplayRelated: Boolean = true,
    val resumePlayback: Boolean = true,
    val sponsorBlockEnabled: Boolean = true,
    val pipAutoEnter: Boolean = true,
    val loudnessBoostMb: Int = 0,
    val fallbackInstanceUrl: String = "",
    val localMinDurationSec: Int = 30,
    val localExcludeVoiceNotes: Boolean = true,
    val localExcludedFolders: List<String> = emptyList(),
    val localForceIncludedFolders: List<String> = emptyList(),
    val localSortField: LocalSortField = LocalSortField.DATE_MODIFIED,
    val localSortDirection: LocalSortDirection = LocalSortDirection.DESC,
    val pauseFadeEnabled: Boolean = false,
    val pauseFadeDurationMs: Int = 400,
    val ignoreBluetoothButtons: Boolean = false,
    val autoUpdateEnabled: Boolean = true,
    val autoUpdateWifiOnly: Boolean = false,
    val equalizer: EqualizerConfig = EqualizerConfig(),
)

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 3,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val settings: AppSettings = AppSettings(),
    val favorites: List<VideoItem> = emptyList(),
    val history: List<VideoItem> = emptyList(),
    val recentSearches: List<RecentSearch> = emptyList(),
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val onlinePlaylists: List<OnlinePlaylist> = emptyList(),
)

@Serializable
enum class PlaylistDestination(val key: String, val label: String) {
    ONLINE("online", "Online (con internet)"),
    OFFLINE("offline", "Offline (descargar)");

    companion object {
        fun fromKey(key: String?): PlaylistDestination =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ONLINE
    }
}

@Serializable
enum class SpotifyResourceType(val pathSegment: String, val label: String, val sourceKey: String) {
    PLAYLIST("playlist", "Playlist", "spotify_playlist"),
    ALBUM("album", "Álbum", "spotify_album");

    companion object {
        fun fromSourceKey(key: String?): SpotifyResourceType? =
            entries.firstOrNull { it.sourceKey.equals(key, ignoreCase = true) }
    }
}

@Serializable
data class SpotifyResourceRef(
    val type: SpotifyResourceType,
    val id: String,
) {
    val embedUrl: String
        get() = "https://open.spotify.com/embed/${type.pathSegment}/$id"
}

@Serializable
data class ExternalPlaylistTrack(
    val spotifyTrackId: String = "",
    val title: String,
    val artists: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val position: Int = 0,
) {
    fun buildSearchQuery(): String {
        val cleanArtists = artists.trim()
        val cleanTitle = title.trim()
        return when {
            cleanArtists.isNotBlank() && cleanTitle.isNotBlank() -> "$cleanArtists - $cleanTitle"
            cleanTitle.isNotBlank() -> cleanTitle
            else -> cleanArtists
        }
    }
}

@Serializable
data class ExternalPlaylist(
    val name: String,
    val source: String = "spotify_playlist",
    val sourceId: String = "",
    val coverUrl: String = "",
    val subtitle: String = "",
    val releaseYear: String = "",
    val tracks: List<ExternalPlaylistTrack> = emptyList(),
    val isTruncated: Boolean = false,
    val skippedCount: Int = 0,
)

@Serializable
data class OnlinePlaylistTrack(
    val id: String,
    val playlistId: String,
    val position: Int = 0,
    val spotifyTrackId: String = "",
    val title: String,
    val artists: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val fingerprint: String = "",
    val searchQuery: String = "",
    val resolvedVideoId: String = "",
    val resolvedUrl: String = "",
    val thumbnailUrl: String = "",
    val matchFailed: Boolean = false,
    val matchError: String = "",
    val addedAtMs: Long = System.currentTimeMillis(),
) {
    val isResolved: Boolean
        get() = resolvedVideoId.length == 11

    fun toVideoItem(): VideoItem {
        val effectiveVid = if (resolvedVideoId.length == 11) resolvedVideoId else "sp_$id"
        val effectiveUrl = when {
            resolvedUrl.isNotBlank() -> resolvedUrl
            resolvedVideoId.length == 11 -> "https://www.youtube.com/watch?v=$resolvedVideoId"
            else -> ""
        }
        val effectiveThumb = when {
            thumbnailUrl.isNotBlank() -> thumbnailUrl
            resolvedVideoId.length == 11 -> "https://i.ytimg.com/vi/$resolvedVideoId/hqdefault.jpg"
            else -> ""
        }
        val query = searchQuery.ifBlank {
            if (artists.isNotBlank()) "$artists - $title" else title
        }
        return VideoItem(
            videoId = effectiveVid,
            title = title,
            channel = artists,
            durationSec = durationSec,
            durationText = if (durationSec > 0) YouTubeUrlParser.formatDuration(durationSec) else "",
            thumbnailUrl = effectiveThumb,
            isMusic = true,
            url = effectiveUrl,
            isLocal = false,
            isLocalVideo = false,
            album = album,
            matchQuery = if (resolvedVideoId.length == 11) "" else query,
            onlineTrackId = id,
        )
    }
}

@Serializable
data class OnlinePlaylist(
    val id: String,
    val name: String,
    val source: String = "manual",
    val sourceId: String = "",
    val coverUrl: String = "",
    val isTruncated: Boolean = false,
    val items: List<OnlinePlaylistTrack> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val totalDurationSec: Int
        get() = items.sumOf { it.durationSec.coerceAtLeast(0) }

    val sourceBadgeLabel: String
        get() = when (source) {
            "spotify_playlist" -> "Playlist Spotify"
            "spotify_album" -> "Álbum Spotify"
            "csv" -> "CSV"
            else -> "Online"
        }
}

@Serializable
enum class ImportJobStatus(val key: String) {
    QUEUED("queued"),
    RUNNING("running"),
    PAUSED("paused"),
    COMPLETED("completed"),
    COMPLETED_WITH_ERRORS("completed_with_errors"),
    CANCELLED("cancelled");

    val isActive: Boolean
        get() = this == QUEUED || this == RUNNING

    val isFinished: Boolean
        get() = this == COMPLETED || this == COMPLETED_WITH_ERRORS || this == CANCELLED

    companion object {
        fun fromKey(key: String?): ImportJobStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: QUEUED
    }
}

@Serializable
enum class ImportTrackStatus(val key: String) {
    PENDING("pending"),
    MATCHING("matching"),
    DOWNLOADING("downloading"),
    PROCESSING("processing"),
    COMPLETED("completed"),
    LINKED_EXISTING("linked_existing"),
    FAILED("failed"),
    CANCELLED("cancelled");

    val isReadyOffline: Boolean
        get() = this == COMPLETED || this == LINKED_EXISTING

    val isInProgress: Boolean
        get() = this == MATCHING || this == DOWNLOADING || this == PROCESSING

    val isTerminal: Boolean
        get() = this == COMPLETED || this == LINKED_EXISTING || this == FAILED || this == CANCELLED

    companion object {
        fun fromKey(key: String?): ImportTrackStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: PENDING
    }
}

@Serializable
data class PlaylistImportJob(
    val playlistId: String,
    val name: String,
    val source: String = "spotify_playlist",
    val sourceId: String = "",
    val mode: DownloadMode = DownloadMode.MP3,
    val quality: String = "192k",
    val status: ImportJobStatus = ImportJobStatus.QUEUED,
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val linkedExistingCount: Int = 0,
    val failedCount: Int = 0,
    val cancelledCount: Int = 0,
    val isTruncated: Boolean = false,
    val pauseReason: String = "",
    val consecutiveRateLimits: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val readyCount: Int
        get() = completedCount + linkedExistingCount

    val pendingCount: Int
        get() = (totalCount - readyCount - failedCount - cancelledCount).coerceAtLeast(0)

    val progressFraction: Float
        get() = if (totalCount <= 0) 0f else (readyCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)

    val sourceBadgeLabel: String
        get() = when (source) {
            "spotify_playlist" -> "Playlist Spotify"
            "spotify_album" -> "Álbum Spotify"
            "csv" -> "CSV"
            else -> "Importada"
        }
}

@Serializable
data class PlaylistImportTrack(
    val id: String,
    val playlistId: String,
    val position: Int = 0,
    val spotifyTrackId: String = "",
    val title: String,
    val artists: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val fingerprint: String = "",
    val searchQuery: String = "",
    val status: ImportTrackStatus = ImportTrackStatus.PENDING,
    val progress: Float = 0f,
    val speed: String = "",
    val eta: String = "",
    val priority: Long = 0L,
    val attemptCount: Int = 0,
    val resolvedVideoId: String = "",
    val resolvedUrl: String = "",
    val thumbnailUrl: String = "",
    val localItemVideoId: String = "",
    val localUri: String = "",
    val localPath: String = "",
    val errorMessage: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class TrackFingerprintRecord(
    val id: String,
    val fingerprint: String,
    val artistNorm: String,
    val titleNorm: String,
    val editionKey: String,
    val videoId: String = "",
    val spotifyTrackId: String = "",
    val mediaStoreId: Long = -1L,
    val localItemVideoId: String = "",
    val contentUri: String = "",
    val localPath: String = "",
    val durationSec: Int = 0,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class StorageStats(
    val historyCount: Int = 0,
    val favoritesCount: Int = 0,
    val queueCount: Int = 0,
    val downloadsCount: Int = 0,
    val apiCacheCount: Int = 0,
)
