package dev.jon.hyprtube.model

import java.util.Locale

object YouTubeUrlParser {
    private val videoPatterns = listOf(
        Regex("""(?:https?://)?(?:www\.|m\.|music\.)?youtube\.com/watch\?[^\s]*v=([A-Za-z0-9_-]{11})"""),
        Regex("""(?:https?://)?youtu\.be/([A-Za-z0-9_-]{11})"""),
        Regex("""(?:https?://)?(?:www\.|m\.|music\.)?youtube\.com/(?:shorts|embed|live|v)/([A-Za-z0-9_-]{11})"""),
    )

    private val playlistPattern = Regex(
        """(?:https?://)?(?:www\.|m\.|music\.)?youtube\.com/(?:playlist|watch)\?[^\s]*list=([A-Za-z0-9_-]{10,})"""
    )

    private val invalidFilenameChars = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

    fun extractVideoId(text: String?): String? {
        val cleaned = text?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        if (cleaned.length == 11 && cleaned.all { it.isLetterOrDigit() || it == '_' || it == '-' } &&
            !cleaned.contains(' ')
        ) {
            // Only accept bare video IDs when explicitly looking like an ID, not arbitrary words.
            // Keep URL-only extraction by default to avoid treating 11-letter search terms as IDs.
        }
        for (pattern in videoPatterns) {
            val match = pattern.find(cleaned)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    fun extractPlaylistId(text: String?): String? {
        val cleaned = text?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return playlistPattern.find(cleaned)?.groupValues?.get(1)
    }

    fun isYouTubeUrl(text: String?): Boolean =
        extractVideoId(text) != null || extractPlaylistId(text) != null

    fun formatDuration(seconds: Double): String = formatDuration(seconds.toInt())

    fun formatDuration(seconds: Int): String {
        if (seconds < 0) return "0:00"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    fun formatDurationMs(ms: Long): String {
        if (ms <= 0L) return "0:00"
        return formatDuration((ms / 1000L).toInt())
    }

    fun parseDurationText(text: String?): Int {
        val cleaned = text?.trim().orEmpty()
        if (cleaned.isEmpty() || !cleaned.contains(':')) return 0
        val parts = cleaned.split(':').map { it.trim() }
        if (parts.any { it.isEmpty() || !it.all(Char::isDigit) }) return 0
        var total = 0
        for (part in parts) {
            total = total * 60 + (part.toIntOrNull() ?: return 0)
        }
        return total
    }

    fun formatViews(count: Long): String {
        if (count <= 0L) return ""
        return when {
            count >= 1_000_000_000L -> String.format(Locale.US, "%.1f B vistas", count / 1_000_000_000.0)
            count >= 1_000_000L -> String.format(Locale.US, "%.1f M vistas", count / 1_000_000.0)
            count >= 1_000L -> String.format(Locale.US, "%.1f K vistas", count / 1_000.0)
            else -> "$count vistas"
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
            bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
            bytes >= 1_024L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Double): String {
        if (bytesPerSec <= 0.0) return ""
        return when {
            bytesPerSec >= 1_048_576.0 -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1_048_576.0)
            bytesPerSec >= 1_024.0 -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1_024.0)
            else -> "${bytesPerSec.toInt()} B/s"
        }
    }

    fun formatEta(remainingSeconds: Double): String {
        if (remainingSeconds.isNaN() || remainingSeconds.isInfinite() || remainingSeconds <= 0.0) return ""
        val sec = remainingSeconds.toInt()
        return when {
            sec >= 3600 -> String.format(Locale.US, "%dh %02dm", sec / 3600, (sec % 3600) / 60)
            sec >= 60 -> String.format(Locale.US, "%dm %02ds", sec / 60, sec % 60)
            else -> "${sec}s"
        }
    }

    fun sanitizeFileName(raw: String, maxLength: Int = 96): String {
        val cleaned = invalidFilenameChars.replace(raw, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        val safe = cleaned.ifEmpty { "HyprTube_Media" }
        return if (safe.length > maxLength) safe.substring(0, maxLength).trim() else safe
    }
}
