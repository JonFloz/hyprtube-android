package dev.jon.hyprtube.extractor

import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.TrackFingerprint
import dev.jon.hyprtube.model.VideoItem
import kotlin.math.abs

/**
 * Matches external playlist tracks (Spotify / CSV / local metadata) to the best audio stream
 * candidate returned by InnerTubeClient, prioritizing studio audio, duration accuracy, and
 * penalizing unwanted live/karaoke/cover/slowed/remix versions.
 */
object YouTubeTrackMatcher {

    suspend fun searchCandidates(
        innerTube: InnerTubeClient,
        query: String,
        limit: Int = 8,
    ): List<VideoItem> {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return emptyList()
        val music = innerTube.search(cleanQuery, SearchMode.MUSIC, limit = limit)
            .filter { !it.isPlaylist && it.videoId.length == 11 }
        if (music.size >= 4) return music
        val all = innerTube.search(cleanQuery, SearchMode.ALL, limit = limit)
            .filter { !it.isPlaylist && it.videoId.length == 11 }
        return (music + all).distinctBy { it.videoId }.take(limit)
    }

    suspend fun findBestMatch(
        innerTube: InnerTubeClient,
        query: String,
        expectedDurationSec: Int = 0,
        expectedTitle: String = "",
        expectedArtist: String = "",
    ): VideoItem? {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return null

        val musicCandidates = innerTube.search(cleanQuery, SearchMode.MUSIC, limit = 8)
            .filter { !it.isPlaylist && it.videoId.length == 11 }
        val musicBest = selectBestCandidate(
            candidates = musicCandidates,
            query = cleanQuery,
            expectedDurationSec = expectedDurationSec,
            expectedTitle = expectedTitle,
            expectedArtist = expectedArtist,
        )
        if (musicBest != null && musicBest.second >= 45) {
            return musicBest.first
        }

        val allCandidates = innerTube.search(cleanQuery, SearchMode.ALL, limit = 8)
            .filter { !it.isPlaylist && it.videoId.length == 11 }
        val combined = (musicCandidates + allCandidates).distinctBy { it.videoId }
        val combinedBest = selectBestCandidate(
            candidates = combined,
            query = cleanQuery,
            expectedDurationSec = expectedDurationSec,
            expectedTitle = expectedTitle,
            expectedArtist = expectedArtist,
        )
        return combinedBest?.takeIf { it.second >= 10 }?.first
    }

    fun selectBestCandidate(
        candidates: List<VideoItem>,
        query: String,
        expectedDurationSec: Int = 0,
        expectedTitle: String = "",
        expectedArtist: String = "",
    ): Pair<VideoItem, Int>? {
        val valid = candidates.filter { !it.isPlaylist && it.videoId.length == 11 }
        if (valid.isEmpty()) return null

        val targetTitle = expectedTitle.ifBlank {
            if (query.contains(" - ")) query.substringAfter(" - ").trim() else query
        }
        val targetArtist = expectedArtist.ifBlank {
            if (query.contains(" - ")) query.substringBefore(" - ").trim() else ""
        }

        val targetParts = TrackFingerprint.build(targetArtist, targetTitle)
        val requestedEditions = TrackFingerprint.extractEditionTags("$targetTitle $query")

        return valid.map { item ->
            val score = scoreCandidate(
                item = item,
                targetParts = targetParts,
                requestedEditions = requestedEditions,
                expectedDurationSec = expectedDurationSec,
            )
            item to score
        }.maxByOrNull { it.second }
    }

    fun scoreCandidate(
        item: VideoItem,
        targetParts: TrackFingerprint.Parts,
        requestedEditions: Set<String>,
        expectedDurationSec: Int,
    ): Int {
        var score = 0

        val candParts = TrackFingerprint.build(item.channel, item.title)
        val candCombinedNorm = TrackFingerprint.normalizeBase("${item.title} ${item.channel}")
        val candEditions = TrackFingerprint.extractEditionTags("${item.title} ${item.channel}")

        // Handle YouTube titles formatted as "Artist - Song Title" where channel already has Artist
        val strippedTitleNorm = if (targetParts.artistNorm.isNotBlank() &&
            candParts.titleNorm.startsWith("${targetParts.artistNorm} ")
        ) {
            candParts.titleNorm.removePrefix("${targetParts.artistNorm} ").trim()
        } else {
            candParts.titleNorm
        }
        val candStrippedFp = "${candParts.artistNorm}|$strippedTitleNorm|${candParts.editionKey}"

        // 1. Exact fingerprint match
        if (targetParts.titleNorm.isNotBlank() &&
            (candParts.fingerprint == targetParts.fingerprint || candStrippedFp == targetParts.fingerprint)
        ) {
            score += 65
        } else if (targetParts.titleNorm.isNotBlank() &&
            (candParts.titleNorm == targetParts.titleNorm || strippedTitleNorm == targetParts.titleNorm)
        ) {
            score += 35
        }

        // 2. Title token overlap
        val titleTokens = targetParts.titleNorm.split(" ").filter { it.length >= 2 }
        if (titleTokens.isNotEmpty()) {
            val matched = titleTokens.count { tok -> candCombinedNorm.contains(tok) }
            val ratio = matched.toFloat() / titleTokens.size.toFloat()
            score += (ratio * 35f).toInt()
            if (ratio < 0.4f) score -= 25
        }

        // 3. Artist token overlap
        val artistTokens = targetParts.artistNorm.split(" ").filter { it.length >= 2 }
        if (artistTokens.isNotEmpty()) {
            val matched = artistTokens.count { tok -> candCombinedNorm.contains(tok) }
            val ratio = matched.toFloat() / artistTokens.size.toFloat()
            score += (ratio * 25f).toInt()
            if (ratio == 0f) score -= 20
        }

        // 4. Official / Topic audio preference
        val rawChannelLower = item.channel.lowercase()
        val rawTitleLower = item.title.lowercase()
        if (rawChannelLower.endsWith("- topic")) score += 18
        if (item.isMusic) score += 8
        if (rawTitleLower.contains("official audio") || rawTitleLower.contains("audio oficial")) score += 10
        if (rawTitleLower.contains("official video") || rawTitleLower.contains("video oficial")) score += 4

        // 5. Duration accuracy (critical for avoiding 1-hour loops, shorts, or extended live medleys)
        val candDur = item.effectiveDurationSec
        if (expectedDurationSec > 0 && candDur > 0) {
            val diff = abs(candDur - expectedDurationSec)
            when {
                diff <= 5 -> score += 35
                diff <= 12 -> score += 22
                diff <= 25 -> score += 8
                diff <= 45 -> score -= 10
                diff <= 90 -> score -= 35
                else -> score -= 70
            }
            if (expectedDurationSec >= 60 && candDur < 30) score -= 60
            if (expectedDurationSec < 480 && candDur > 900) score -= 80
        }

        // 6. Penalize unwanted edition variants (karaoke, live, cover, slowed, remix, etc.)
        val unwanted = candEditions - requestedEditions
        for (tag in unwanted) {
            score -= when (tag) {
                "karaoke", "instrumental", "cover", "nightcore", "8d", "slowed", "sped_up" -> 55
                "live", "remix", "acoustic" -> 40
                else -> 20
            }
        }
        // Bonus if user explicitly wanted a specific edition and candidate matches it;
        // penalize candidates that are missing an explicitly requested edition (e.g. Live / Remix)
        val matchedEditions = candEditions.intersect(requestedEditions)
        val missingEditions = requestedEditions - candEditions
        score += matchedEditions.size * 30
        score -= missingEditions.size * 35

        // Penalize reaction / tutorial / guitar lesson / piano cover noise
        if (NOISE_NON_TRACK_REGEX.containsMatchIn(candCombinedNorm) &&
            !NOISE_NON_TRACK_REGEX.containsMatchIn(targetParts.titleNorm)
        ) {
            score -= 55
        }

        return score
    }

    private val NOISE_NON_TRACK_REGEX = Regex(
        """\b(?:reaction|reaccion|tutorial|lesson|guitar\s+tab|piano\s+tutorial|how\s+to\s+play|full\s+album|1\s+hour|10\s+hours|playlist|mix\s+\d{4})\b""",
        RegexOption.IGNORE_CASE,
    )
}
