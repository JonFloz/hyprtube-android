package dev.jon.hyprtube.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.DownloadStatus
import dev.jon.hyprtube.model.DownloadTask
import dev.jon.hyprtube.model.LocalFolderInfo
import dev.jon.hyprtube.model.LocalSortDirection
import dev.jon.hyprtube.model.LocalSortField
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.Collator
import java.util.Locale
import kotlin.coroutines.resume

data class RawAudioEntry(
    val mediaId: Long,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val displayName: String,
    val folderPath: String,
    val filePath: String,
    val dateAddedSec: Long,
    val dateModifiedSec: Long = dateAddedSec,
    val isRingtoneOrSystem: Boolean,
)

data class AudioFilterResult(
    val tracks: List<VideoItem>,
    val folders: List<LocalFolderInfo>,
    val totalRawCount: Int,
)

/**
 * MediaStore-backed local audio & HyprTube-only video scanner across Android 6 (API 23) to Android 16 (API 36).
 *
 * - Automatically identifies & excludes WhatsApp Voice Notes, WhatsApp forwarded audios, call recordings,
 *   ringtones, alarms, notifications, and 0-byte corrupt files.
 * - Filters out audios shorter than the user-configured minimum duration (seconds).
 * - For offline Videos, strictly returns ONLY videos downloaded by HyprTube (Movies/HyprTube & verified app MP4 tasks).
 */
object LocalMediaScanner {

    private val EXCLUDED_FOLDER_PATTERNS = listOf(
        "whatsapp voice notes",
        "whatsapp audio",
        "whatsapp/media",
        "whatsapp business",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "voice notes",
        "notas de voz",
        "voice recorder",
        "voicerecorder",
        "sound_recorder",
        "soundrecorder",
        "call recordings",
        "callrecordings",
        "call_rec",
        "miui/sound_recorder",
        "grabaciones",
        "recordings",
        "ringtones",
        "notifications",
        "alarms",
        "podcasts/whatsapp",
    )

    private val VOICE_NOTE_FILENAME_REGEX = Regex(
        """^(?:PTT-\d{8}-WA\d+|AUD-\d{8}-WA\d+|VOICE[-_]\d+|REC[-_]\d+|GRABACI[ÓO]N).*""",
        RegexOption.IGNORE_CASE,
    )

    private val CONTROL_CHARS_REGEX = Regex("""[\u0000-\u001F\u007F\uFEFF]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val AUDIO_EXT_REGEX = Regex("""\.(mp3|m4a|aac|ogg|opus|flac|wav|wma|amr|3gp)$""", RegexOption.IGNORE_CASE)
    private val VIDEO_EXT_REGEX = Regex("""\.(mp4|webm|mkv|mov)$""", RegexOption.IGNORE_CASE)
    private val MEDIASTORE_ID_REGEX = Regex("""^content://media/[^/]+/(?:video|audio|file)/media/(\d+)$""", RegexOption.IGNORE_CASE)

    /**
     * Extracts canonical numeric MediaStore ID from any volume variant
     * (`content://media/external/.../123` == `content://media/external_primary/.../123`)
     * so saved download URIs and MediaStore scan results never produce duplicates.
     */
    fun extractCanonicalMediaId(uriStr: String?): Long? {
        if (uriStr.isNullOrBlank()) return null
        val match = MEDIASTORE_ID_REGEX.matchEntire(uriStr.trim()) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    fun sortLocalItems(
        items: List<VideoItem>,
        field: LocalSortField,
        direction: LocalSortDirection,
    ): List<VideoItem> {
        if (items.size <= 1) return items
        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }
        val baseComparator: Comparator<VideoItem> = when (field) {
            LocalSortField.DATE_MODIFIED -> compareBy<VideoItem> {
                if (it.dateModifiedSec > 0L) it.dateModifiedSec else it.dateAddedSec
            }.thenComparator { a, b -> collator.compare(a.title, b.title) }

            LocalSortField.DATE_ADDED -> compareBy<VideoItem> {
                if (it.dateAddedSec > 0L) it.dateAddedSec else it.dateModifiedSec
            }.thenComparator { a, b -> collator.compare(a.title, b.title) }

            LocalSortField.TITLE -> Comparator { a, b ->
                val cmp = collator.compare(a.title, b.title)
                if (cmp != 0) cmp else collator.compare(a.channel, b.channel)
            }

            LocalSortField.ARTIST -> Comparator { a, b ->
                val cmp = collator.compare(a.channel, b.channel)
                if (cmp != 0) cmp else collator.compare(a.title, b.title)
            }

            LocalSortField.DURATION -> compareBy<VideoItem> {
                it.effectiveDurationSec
            }.thenComparator { a, b -> collator.compare(a.title, b.title) }
        }
        val finalComparator = if (direction == LocalSortDirection.DESC) {
            baseComparator.reversed()
        } else {
            baseComparator
        }
        return items.sortedWith(finalComparator)
    }

    fun requiredMediaPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun hasAudioPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun hasVideoPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun isVoiceNoteOrSystemFolder(folderPath: String): Boolean {
        val lower = folderPath.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false
        return EXCLUDED_FOLDER_PATTERNS.any { pattern ->
            lower == pattern ||
                lower.startsWith("$pattern/") ||
                lower.endsWith("/$pattern") ||
                lower.contains("/$pattern/") ||
                lower.contains(pattern)
        }
    }

    fun isVoiceNoteFileName(displayName: String): Boolean {
        val clean = displayName.trim()
        return clean.isNotEmpty() && VOICE_NOTE_FILENAME_REGEX.matches(clean)
    }

    fun sanitizeMetadata(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return MULTI_SPACE_REGEX.replace(CONTROL_CHARS_REGEX.replace(raw, " "), " ").trim()
    }

    fun normalizeArtist(rawArtist: String?): String {
        val clean = sanitizeMetadata(rawArtist)
        return when {
            clean.isEmpty() -> "Artista desconocido"
            clean.equals("<unknown>", ignoreCase = true) -> "Artista desconocido"
            clean.equals("unknown", ignoreCase = true) -> "Artista desconocido"
            clean.equals("unknown artist", ignoreCase = true) -> "Artista desconocido"
            clean.equals("null", ignoreCase = true) -> "Artista desconocido"
            else -> clean
        }
    }

    fun normalizeTitle(rawTitle: String?, displayName: String?): String {
        val cleanTitle = sanitizeMetadata(rawTitle)
        val cleanFile = sanitizeMetadata(displayName)
            .let { AUDIO_EXT_REGEX.replace(it, "") }
            .let { VIDEO_EXT_REGEX.replace(it, "") }
            .trim()
        val chosen = when {
            cleanTitle.isEmpty() -> cleanFile
            cleanTitle.equals("<unknown>", ignoreCase = true) -> cleanFile
            cleanTitle.equals("unknown", ignoreCase = true) -> cleanFile
            else -> AUDIO_EXT_REGEX.replace(cleanTitle, "").trim().ifEmpty { cleanTitle }
        }
        return chosen.ifEmpty { "Audio local" }
    }

    fun normalizeFolderPath(relativePath: String?, absoluteDataPath: String?): String {
        val rel = relativePath.orEmpty().replace('\\', '/').trim().trim('/')
        if (rel.isNotEmpty()) return rel
        val abs = absoluteDataPath.orEmpty().replace('\\', '/')
        val parent = abs.substringBeforeLast('/', "")
        val stripped = parent
            .replace(Regex("^/storage/emulated/\\d+/?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^/sdcard/?", RegexOption.IGNORE_CASE), "")
            .trim('/')
        return stripped.ifEmpty { "Almacenamiento" }
    }

    suspend fun triggerSystemMediaScan(context: Context) = withContext(Dispatchers.IO) {
        val dirsToScan = buildList {
            runCatching {
                @Suppress("DEPRECATION")
                val root = Environment.getExternalStorageDirectory()
                listOf(
                    File(root, Environment.DIRECTORY_MUSIC),
                    File(root, "${Environment.DIRECTORY_MUSIC}/HyprTube"),
                    File(root, "${Environment.DIRECTORY_MOVIES}/HyprTube"),
                    File(root, Environment.DIRECTORY_DOWNLOADS),
                ).filter { it.exists() && it.isDirectory }.forEach { add(it.absolutePath) }
            }
        }
        if (dirsToScan.isEmpty()) return@withContext
        withTimeoutOrNull(2_000L) {
            suspendCancellableCoroutine { cont ->
                var remaining = dirsToScan.size
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    dirsToScan.toTypedArray(),
                    null,
                ) { _, _ ->
                    remaining--
                    if (remaining <= 0 && cont.isActive) {
                        cont.resume(Unit)
                    }
                }
            }
        }
    }

    suspend fun queryRawAudio(context: Context): List<RawAudioEntry> = withContext(Dispatchers.IO) {
        if (!hasAudioPermission(context)) return@withContext emptyList()
        val result = mutableListOf<RawAudioEntry>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.IS_RINGTONE)
            add(MediaStore.Audio.Media.IS_ALARM)
            add(MediaStore.Audio.Media.IS_NOTIFICATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }.toTypedArray()

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Audio.Media.SIZE} > 0 AND ${MediaStore.Audio.Media.IS_PENDING} = 0"
        } else {
            "${MediaStore.Audio.Media.SIZE} > 0"
        }
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val ringCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
                val alarmCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
                val notifCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (size <= 0L) continue
                    val durationMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol).orEmpty() else ""
                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol).orEmpty() else ""
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L
                    val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                    val rawDateMod = if (dateModifiedCol >= 0) cursor.getLong(dateModifiedCol) else 0L
                    val dateModified = if (rawDateMod > 0L) rawDateMod else dateAdded
                    val relPath = if (relCol >= 0) cursor.getString(relCol) else null
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val isRing = (if (ringCol >= 0) cursor.getInt(ringCol) else 0) != 0
                    val isAlarm = (if (alarmCol >= 0) cursor.getInt(alarmCol) else 0) != 0
                    val isNotif = (if (notifCol >= 0) cursor.getInt(notifCol) else 0) != 0

                    val folder = normalizeFolderPath(relPath, dataPath)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    ).toString()

                    result.add(
                        RawAudioEntry(
                            mediaId = id,
                            contentUri = contentUri,
                            title = normalizeTitle(rawTitle, displayName),
                            artist = normalizeArtist(rawArtist),
                            album = sanitizeMetadata(rawAlbum),
                            albumId = albumId,
                            durationMs = durationMs,
                            sizeBytes = size,
                            displayName = displayName,
                            folderPath = folder,
                            filePath = dataPath.orEmpty(),
                            dateAddedSec = if (dateAdded > 0L) dateAdded else dateModified,
                            dateModifiedSec = dateModified,
                            isRingtoneOrSystem = isRing || isAlarm || isNotif,
                        )
                    )
                }
            }
        }
        result
    }

    fun applyAudioFilters(
        rawEntries: List<RawAudioEntry>,
        settings: AppSettings,
    ): AudioFilterResult {
        val minDurationMs = settings.localMinDurationSec.coerceAtLeast(0) * 1000L
        val excludedFolders = settings.localExcludedFolders.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        val forceIncludedFolders = settings.localForceIncludedFolders.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }

        val byFolder = rawEntries.groupBy { it.folderPath }
        val folderInfos = byFolder.entries.map { (folderPath, items) ->
            val key = folderPath.lowercase(Locale.ROOT)
            val autoExcluded = isVoiceNoteOrSystemFolder(folderPath)
            val enabled = when {
                key in excludedFolders -> false
                key in forceIncludedFolders -> true
                autoExcluded && settings.localExcludeVoiceNotes -> false
                else -> true
            }
            val eligibleCount = items.count { entry ->
                val meetsDuration = minDurationMs == 0L || entry.durationMs >= minDurationMs
                val passesVoiceFilter = !settings.localExcludeVoiceNotes ||
                    key in forceIncludedFolders ||
                    (!entry.isRingtoneOrSystem && !isVoiceNoteFileName(entry.displayName))
                meetsDuration && passesVoiceFilter
            }
            val displayName = folderPath.substringAfterLast('/').ifBlank { folderPath }
            LocalFolderInfo(
                path = folderPath,
                displayName = displayName,
                totalCount = items.size,
                eligibleCount = eligibleCount,
                isAutoExcluded = autoExcluded,
                isEnabled = enabled,
            )
        }.sortedWith(
            compareByDescending<LocalFolderInfo> { it.isEnabled }
                .thenBy { it.isAutoExcluded }
                .thenByDescending { it.eligibleCount }
                .thenBy { it.path.lowercase(Locale.ROOT) }
        )

        val enabledFolderSet = folderInfos.filter { it.isEnabled }.mapTo(HashSet()) { it.path.lowercase(Locale.ROOT) }

        val filteredTracks = rawEntries.mapNotNull { entry ->
            val key = entry.folderPath.lowercase(Locale.ROOT)
            if (key !in enabledFolderSet) return@mapNotNull null
            if (minDurationMs > 0L && entry.durationMs < minDurationMs) return@mapNotNull null
            if (settings.localExcludeVoiceNotes && key !in forceIncludedFolders) {
                if (entry.isRingtoneOrSystem || isVoiceNoteFileName(entry.displayName)) {
                    return@mapNotNull null
                }
            }
            val durSec = ((entry.durationMs + 500L) / 1000L).toInt().coerceAtLeast(0)
            val artUri = LocalArtworkHelper.buildAudioArtUri(
                mediaId = entry.mediaId,
                contentUri = entry.contentUri,
                albumId = entry.albumId,
                album = entry.album,
                title = entry.title,
            )
            VideoItem(
                videoId = "local_audio_${entry.mediaId}",
                title = entry.title,
                channel = entry.artist,
                durationSec = durSec,
                durationText = YouTubeUrlParser.formatDuration(durSec),
                thumbnailUrl = artUri,
                isMusic = true,
                url = entry.contentUri,
                isLocal = true,
                isLocalVideo = false,
                localUri = entry.contentUri,
                localPath = entry.filePath.ifBlank { "${entry.folderPath}/${entry.displayName}" },
                album = entry.album,
                albumId = entry.albumId,
                folderPath = entry.folderPath,
                dateAddedSec = entry.dateAddedSec,
                dateModifiedSec = entry.dateModifiedSec,
            )
        }

        val sortedTracks = sortLocalItems(
            items = filteredTracks,
            field = settings.localSortField,
            direction = settings.localSortDirection,
        )

        return AudioFilterResult(
            tracks = sortedTracks,
            folders = folderInfos,
            totalRawCount = rawEntries.size,
        )
    }

    /**
     * Scans ONLY videos downloaded from HyprTube (Movies/HyprTube + verified completed MP4 downloads).
     * Never scans camera videos, WhatsApp videos, or third-party download folders.
     * Deduplicates strictly by canonical MediaStore ID (normalizing external vs external_primary URIs),
     * exact URI, and lowercase filename so freshly downloaded videos never appear twice.
     */
    suspend fun scanHyprTubeVideos(
        context: Context,
        completedDownloads: List<DownloadTask>,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val completedVideoTasks = completedDownloads.filter {
            it.mode == DownloadMode.MP4 && it.status == DownloadStatus.COMPLETED
        }
        val byMediaId = HashMap<Long, DownloadTask>()
        val byUri = HashMap<String, DownloadTask>()
        val byFileName = HashMap<String, DownloadTask>()
        for (task in completedVideoTasks) {
            extractCanonicalMediaId(task.contentUri)?.let { id -> byMediaId.putIfAbsent(id, task) }
            val u = task.contentUri.trim()
            if (u.isNotEmpty()) byUri.putIfAbsent(u, task)
            val fn = task.outputPath.substringAfterLast('/').trim().lowercase(Locale.ROOT)
            if (fn.isNotEmpty()) byFileName.putIfAbsent(fn, task)
        }

        val found = LinkedHashMap<String, VideoItem>()
        val seenMediaIds = HashSet<Long>()
        val seenUris = HashSet<String>()
        val seenFileNames = HashSet<String>()

        if (hasVideoPermission(context)) {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            val projection = buildList {
                add(MediaStore.Video.Media._ID)
                add(MediaStore.Video.Media.TITLE)
                add(MediaStore.Video.Media.DURATION)
                add(MediaStore.Video.Media.SIZE)
                add(MediaStore.Video.Media.DISPLAY_NAME)
                add(MediaStore.Video.Media.DATE_ADDED)
                add(MediaStore.Video.Media.DATE_MODIFIED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Video.Media.RELATIVE_PATH)
                }
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }.toTypedArray()

            val (selection, selectionArgs) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Video.Media.SIZE} > 0 AND ${MediaStore.Video.Media.IS_PENDING} = 0 AND ${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?" to
                    arrayOf("Movies/HyprTube%")
            } else {
                @Suppress("DEPRECATION")
                "${MediaStore.Video.Media.SIZE} > 0 AND ${MediaStore.Video.Media.DATA} LIKE ?" to
                    arrayOf("%/Movies/HyprTube/%")
            }

            val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

            runCatching {
                context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                    val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                    val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                    val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                    val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                    val dateAddedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                    val dateModCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                    val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                    } else {
                        -1
                    }
                    @Suppress("DEPRECATION")
                    val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                    while (cursor.moveToNext()) {
                        val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        if (size <= 0L) continue
                        val durationMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                        val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                        val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                        val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                        val rawDateMod = if (dateModCol >= 0) cursor.getLong(dateModCol) else 0L
                        val dateMod = if (rawDateMod > 0L) rawDateMod else dateAdded
                        val relPath = if (relCol >= 0) cursor.getString(relCol) else null
                        val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val folder = normalizeFolderPath(relPath, dataPath)
                        if (!folder.lowercase(Locale.ROOT).startsWith("movies/hyprtube")) continue

                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            id,
                        ).toString()

                        val lowerFileName = displayName.trim().lowercase(Locale.ROOT)
                        val matchedTask = byMediaId[id] ?: byUri[contentUri] ?: byFileName[lowerFileName]
                        val cleanTitle = matchedTask?.title?.takeIf { it.isNotBlank() }
                            ?: normalizeTitle(rawTitle, displayName)
                        val channel = matchedTask?.channel?.takeIf { it.isNotBlank() }
                            ?: "Descargado · ${YouTubeUrlParser.formatBytes(size)}"
                        val durSec = ((durationMs + 500L) / 1000L).toInt().coerceAtLeast(0)
                        val artUri = LocalArtworkHelper.buildVideoArtUri(
                            mediaId = id,
                            contentUri = contentUri,
                            title = cleanTitle,
                        )
                        val videoId = "local_video_$id"
                        seenMediaIds.add(id)
                        seenUris.add(contentUri)
                        matchedTask?.contentUri?.trim()?.takeIf { it.isNotEmpty() }?.let { seenUris.add(it) }
                        if (lowerFileName.isNotEmpty()) seenFileNames.add(lowerFileName)

                        found[videoId] = VideoItem(
                            videoId = videoId,
                            title = cleanTitle,
                            channel = channel,
                            durationSec = durSec,
                            durationText = YouTubeUrlParser.formatDuration(durSec),
                            viewsText = YouTubeUrlParser.formatBytes(size),
                            thumbnailUrl = artUri,
                            isMusic = false,
                            url = contentUri,
                            isLocal = true,
                            isLocalVideo = true,
                            localUri = contentUri,
                            localPath = dataPath.orEmpty().ifBlank { "$folder/$displayName" },
                            folderPath = folder,
                            dateAddedSec = if (dateAdded > 0L) dateAdded else dateMod,
                            dateModifiedSec = dateMod,
                        )
                    }
                }
            }
        }

        // Also include completed HyprTube MP4 downloads not yet indexed by MediaStore (legacy paths / instant post-download)
        for (task in completedVideoTasks) {
            val uriStr = task.contentUri.trim()
            if (uriStr.isBlank()) continue
            val canonicalId = extractCanonicalMediaId(uriStr)
            val taskFileName = task.outputPath.substringAfterLast('/').trim().lowercase(Locale.ROOT)
            if (canonicalId != null && canonicalId in seenMediaIds) continue
            if (uriStr in seenUris) continue
            if (taskFileName.isNotEmpty() && taskFileName in seenFileNames) continue

            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val readable = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length != 0L } ?: false
            }.getOrDefault(false)
            if (!readable) continue

            if (canonicalId != null) seenMediaIds.add(canonicalId)
            seenUris.add(uriStr)
            if (taskFileName.isNotEmpty()) seenFileNames.add(taskFileName)

            val stableHash = canonicalId ?: (task.id.hashCode().toLong() and 0x7FFFFFFFL)
            val artUri = LocalArtworkHelper.buildVideoArtUri(
                mediaId = stableHash,
                contentUri = uriStr,
                title = task.title,
            )
            val createdSec = (task.createdAtMs / 1000L).coerceAtLeast(0L)
            val videoId = if (canonicalId != null) "local_video_$canonicalId" else "local_video_dl_${task.id}"
            found[videoId] = VideoItem(
                videoId = videoId,
                title = task.title.ifBlank { "Video descargado" },
                channel = task.channel.ifBlank { "HyprTube" },
                thumbnailUrl = artUri,
                isMusic = false,
                url = uriStr,
                isLocal = true,
                isLocalVideo = true,
                localUri = uriStr,
                localPath = task.outputPath,
                folderPath = "Movies/HyprTube",
                dateAddedSec = createdSec,
                dateModifiedSec = createdSec,
            )
        }

        found.values.toList()
    }
}
