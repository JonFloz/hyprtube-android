package dev.jon.hyprtube.model

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-Kotlin track fingerprinting for O(1) deduplication across Spotify imports,
 * completed downloads, and local MediaStore audio tracks.
 *
 * Preserves edition qualifiers (remix, live, acoustic, slowed, instrumental, pt. 2, etc.)
 * so distinct versions never collide, while stripping cosmetic platform noise
 * (official video, lyrics, HQ, remastered, explicit, etc.).
 */
object TrackFingerprint {

    data class Parts(
        val fingerprint: String,
        val artistNorm: String,
        val titleNorm: String,
        val editionKey: String,
    )

    private val DIACRITICS_REGEX = Regex("\\p{M}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val MULTISPACE_REGEX = Regex("\\s+")
    private val NBSP_REGEX = Regex("[\\u00A0\\u2007\\u202F]+")

    private val GENERIC_ARTISTS = setOf(
        "",
        "desconocido",
        "artista desconocido",
        "unknown",
        "unknown artist",
        "<unknown>",
        "various artists",
        "varios artistas",
        "hyprtube",
        "music",
    )

    // Separators used to split primary artist from featured collaborators
    private val ARTIST_SPLIT_REGEX = Regex(
        """(?:\s*(?:,|;|&|/|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|\bcon\b|\bx\b)\s*)""",
        RegexOption.IGNORE_CASE,
    )

    // Remove featured-artist clauses from titles like "(feat. Drake)" or "ft. Bad Bunny"
    private val TITLE_FEAT_BRACKET_REGEX = Regex(
        """[\(\[]\s*(?:feat\.?|ft\.?|featuring|with|con)\s+[^\)\]]+[\)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val TITLE_FEAT_TRAILING_REGEX = Regex(
        """(?:\s+-\s+|\s+)(?:feat\.?|ft\.?|featuring)\s+.*$""",
        RegexOption.IGNORE_CASE,
    )

    // Cosmetic platform noise that should NOT differentiate two copies of the same master
    private val COSMETIC_NOISE_REGEXES = listOf(
        Regex("""\bofficial\s+music\s+video\b""", RegexOption.IGNORE_CASE),
        Regex("""\bofficial\s+lyric\s+video\b""", RegexOption.IGNORE_CASE),
        Regex("""\bofficial\s+video\b""", RegexOption.IGNORE_CASE),
        Regex("""\bofficial\s+audio\b""", RegexOption.IGNORE_CASE),
        Regex("""\bofficial\s+visualizer\b""", RegexOption.IGNORE_CASE),
        Regex("""\bvideo\s+oficial\b""", RegexOption.IGNORE_CASE),
        Regex("""\baudio\s+oficial\b""", RegexOption.IGNORE_CASE),
        Regex("""\bletra\s+oficial\b""", RegexOption.IGNORE_CASE),
        Regex("""\blyric\s+video\b""", RegexOption.IGNORE_CASE),
        Regex("""\blyrics\b""", RegexOption.IGNORE_CASE),
        Regex("""\bvisualizer\b""", RegexOption.IGNORE_CASE),
        Regex("""\bradio\s+edit\b""", RegexOption.IGNORE_CASE),
        Regex("""\b\d{4}\s+remaster(?:ed)?\b""", RegexOption.IGNORE_CASE),
        Regex("""\bremaster(?:ed)?(?:\s+\d{4})?\b""", RegexOption.IGNORE_CASE),
        Regex("""\bexplicit\b""", RegexOption.IGNORE_CASE),
        Regex("""\bclean\s+version\b""", RegexOption.IGNORE_CASE),
        Regex("""\bclean\b""", RegexOption.IGNORE_CASE),
        Regex("""\b4k\b""", RegexOption.IGNORE_CASE),
        Regex("""\bhd\b""", RegexOption.IGNORE_CASE),
        Regex("""\bhq\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmv\b""", RegexOption.IGNORE_CASE),
        Regex("""\bm/v\b""", RegexOption.IGNORE_CASE),
        Regex("""\baudio\b""", RegexOption.IGNORE_CASE),
        Regex("""\btopic\b""", RegexOption.IGNORE_CASE),
        Regex("""\bvevo\b""", RegexOption.IGNORE_CASE),
    )

    // Edition / version discriminators that MUST be preserved separately to prevent false positives
    private val EDITION_EXTRACTORS: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("""\b(?:en\s+vivo|live(?:\s+at\b|\s+from\b|\s+version\b|\s+session\b)?)\b""", RegexOption.IGNORE_CASE) to { "live" },
        Regex("""\bremix(?:ed)?\b""", RegexOption.IGNORE_CASE) to { "remix" },
        Regex("""\b(?:acoustic|acustico|acustica|unplugged)\b""", RegexOption.IGNORE_CASE) to { "acoustic" },
        Regex("""\binstrumental\b""", RegexOption.IGNORE_CASE) to { "instrumental" },
        Regex("""\bkaraoke\b""", RegexOption.IGNORE_CASE) to { "karaoke" },
        Regex("""\bcover\b""", RegexOption.IGNORE_CASE) to { "cover" },
        Regex("""\bslowed(?:\s+down)?\b""", RegexOption.IGNORE_CASE) to { "slowed" },
        Regex("""\breverb\b""", RegexOption.IGNORE_CASE) to { "reverb" },
        Regex("""\bsped\s+up\b""", RegexOption.IGNORE_CASE) to { "sped_up" },
        Regex("""\bnightcore\b""", RegexOption.IGNORE_CASE) to { "nightcore" },
        Regex("""\b8d\b""", RegexOption.IGNORE_CASE) to { "8d" },
        Regex("""\bdemo\b""", RegexOption.IGNORE_CASE) to { "demo" },
        Regex("""\bextended(?:\s+mix|\s+version)?\b""", RegexOption.IGNORE_CASE) to { "extended" },
        Regex("""\bvip\b""", RegexOption.IGNORE_CASE) to { "vip" },
        Regex("""\b(?:pt\.?|part|parte)\s*(\d+)\b""", RegexOption.IGNORE_CASE) to { m -> "pt${m.groupValues[1]}" },
        Regex("""\bvol\.?\s*(\d+)\b""", RegexOption.IGNORE_CASE) to { m -> "vol${m.groupValues[1]}" },
        Regex("""\bedit\b""", RegexOption.IGNORE_CASE) to { "edit" },
    )

    fun normalizeBase(raw: String): String {
        val noNbsp = NBSP_REGEX.replace(raw, " ")
        val decomposed = Normalizer.normalize(noNbsp.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "").trim()
    }

    fun isGenericArtist(artist: String): Boolean {
        val norm = normalizeBase(artist).replace(NON_ALNUM_REGEX, " ").replace(MULTISPACE_REGEX, " ").trim()
        return norm in GENERIC_ARTISTS
    }

    fun build(artist: String, title: String): Parts {
        var workingArtist = artist.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
        var workingTitle = title.trim()

        // If MediaStore artist is generic ("<unknown>", "Artista desconocido", etc.), parse "Artist - Title" from title
        if (isGenericArtist(workingArtist) && workingTitle.contains(" - ")) {
            val split = workingTitle.split(" - ", limit = 2)
            val left = split[0].trim()
            val right = split[1].trim()
            if (left.length in 2..64 && right.isNotBlank()) {
                workingArtist = left
                workingTitle = right
            }
        }

        val primaryArtistRaw = extractPrimaryArtist(workingArtist)
        val artistNorm = collapseAlnum(normalizeBase(primaryArtistRaw))

        // Normalize title & extract edition tags BEFORE stripping them from the title body
        var titleWork = normalizeBase(workingTitle)
        titleWork = TITLE_FEAT_BRACKET_REGEX.replace(titleWork, " ")
        titleWork = TITLE_FEAT_TRAILING_REGEX.replace(titleWork, " ")

        // Strip cosmetic noise FIRST (so "radio edit" is removed before generic "edit" extractor runs!)
        for (noiseRegex in COSMETIC_NOISE_REGEXES) {
            titleWork = noiseRegex.replace(titleWork, " ")
        }

        val editionTags = sortedSetOf<String>()
        for ((regex, tagFn) in EDITION_EXTRACTORS) {
            val matches = regex.findAll(titleWork).toList()
            if (matches.isNotEmpty()) {
                matches.forEach { editionTags.add(tagFn(it)) }
                titleWork = regex.replace(titleWork, " ")
            }
        }

        // Also inspect artist string for edition hints like "Karaoke" if title missed it
        val titleNorm = collapseAlnum(titleWork)
        val editionKey = editionTags.joinToString("+")
        val fp = "$artistNorm|$titleNorm|$editionKey"
        return Parts(
            fingerprint = fp,
            artistNorm = artistNorm,
            titleNorm = titleNorm,
            editionKey = editionKey,
        )
    }

    fun buildFingerprint(artist: String, title: String): String = build(artist, title).fingerprint

    /**
     * Checks whether two tracks with the same fingerprint also satisfy duration proximity
     * (<= 8 seconds tolerance when both durations are known).
     */
    fun isDurationCompatible(
        durationSecA: Int,
        durationSecB: Int,
        toleranceSec: Int = 8,
    ): Boolean {
        if (durationSecA <= 0 || durationSecB <= 0) return true
        return abs(durationSecA - durationSecB) <= toleranceSec
    }

    fun extractEditionTags(rawTitle: String): Set<String> {
        var work = normalizeBase(rawTitle)
        for (noiseRegex in COSMETIC_NOISE_REGEXES) {
            work = noiseRegex.replace(work, " ")
        }
        val tags = linkedSetOf<String>()
        for ((regex, tagFn) in EDITION_EXTRACTORS) {
            regex.findAll(work).forEach { tags.add(tagFn(it)) }
        }
        return tags
    }

    private fun extractPrimaryArtist(artist: String): String {
        val cleaned = normalizeBase(artist)
        if (cleaned.isBlank()) return ""
        val first = ARTIST_SPLIT_REGEX.split(cleaned, limit = 2).firstOrNull().orEmpty().trim()
        return first.ifBlank { cleaned }
    }

    private fun collapseAlnum(text: String): String =
        NON_ALNUM_REGEX.replace(text, " ")
            .replace(MULTISPACE_REGEX, " ")
            .trim()
}
