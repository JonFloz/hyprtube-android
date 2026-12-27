package dev.jon.hyprtube.ui.offline

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.download.TrackDedupIndex
import dev.jon.hyprtube.extractor.InnerTubeClient
import dev.jon.hyprtube.extractor.SpotifyPlaylistFetcher
import dev.jon.hyprtube.extractor.YouTubeTrackMatcher
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.ExternalPlaylist
import dev.jon.hyprtube.model.ImportTrackStatus
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.PlaylistDestination
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.HyprAdaptiveOptionPanel
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprSwitch
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.akiraCardSurface
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Unified Spotify (playlist + album) & CSV/TXT import panel supporting BOTH destinations:
 * - Online (streaming with internet, 0 downloads)
 * - Offline (progressive background downloads + dedup, gated by BuildConfig.ENABLE_DOWNLOADS)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportPlaylistSheet(
    initialUrl: String = "",
    initialDestination: PlaylistDestination = PlaylistDestination.ONLINE,
    spotifyFetcher: SpotifyPlaylistFetcher,
    onPreviewOffline: suspend (ExternalPlaylist, Boolean) -> TrackDedupIndex.PreviewResult,
    onConfirmOnline: (external: ExternalPlaylist, customName: String, deduplicateInternal: Boolean) -> Unit,
    onConfirmOffline: (external: ExternalPlaylist, customName: String, mode: DownloadMode, quality: String, deduplicateInternal: Boolean) -> Unit,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
) {
    if (isVoidTheme()) {
        VoidImportPlaylistSheet(
            initialUrl = initialUrl,
            initialDestination = initialDestination,
            spotifyFetcher = spotifyFetcher,
            onPreviewOffline = onPreviewOffline,
            onConfirmOnline = onConfirmOnline,
            onConfirmOffline = onConfirmOffline,
            onDismiss = onDismiss,
        )
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val effectiveInitialDest = if (!BuildConfig.ENABLE_DOWNLOADS) {
        PlaylistDestination.ONLINE
    } else {
        initialDestination
    }

    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var destination by remember(effectiveInitialDest) { mutableStateOf(effectiveInitialDest) }
    var selectedFormatIdx by remember { mutableStateOf(0) } // 0=MP3 192k, 1=MP3 320k, 2=MP3 128k, 3=M4A
    var deduplicateInternal by remember { mutableStateOf(true) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var parsedPlaylist by remember { mutableStateOf<ExternalPlaylist?>(null) }
    var customName by remember { mutableStateOf("") }
    var offlinePreview by remember { mutableStateOf<TrackDedupIndex.PreviewResult?>(null) }
    var showMatchedList by remember { mutableStateOf(false) }

    val formats = remember {
        listOf(
            Triple("MP3 V0 (~245k)", DownloadMode.MP3, "V0"),
            Triple("MP3 320k", DownloadMode.MP3, "320k"),
            Triple("MP3 240k", DownloadMode.MP3, "240k"),
            Triple("MP3 192k", DownloadMode.MP3, "192k"),
            Triple("MP3 128k", DownloadMode.MP3, "128k"),
            Triple("M4A Directo", DownloadMode.M4A, "best"),
        )
    }

    fun analyzeUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) {
            errorMsg = "Pega un enlace de playlist o álbum de Spotify."
            return
        }
        isLoading = true
        errorMsg = null
        showMatchedList = false
        scope.launch {
            try {
                val parsed = spotifyFetcher.fetchFromUrl(trimmed)
                parsedPlaylist = parsed
                customName = parsed.name
                offlinePreview = if (BuildConfig.ENABLE_DOWNLOADS && destination == PlaylistDestination.OFFLINE) {
                    onPreviewOffline(parsed, deduplicateInternal)
                } else {
                    null
                }
            } catch (t: Throwable) {
                parsedPlaylist = null
                offlinePreview = null
                errorMsg = t.message ?: "No se pudo analizar el enlace."
            } finally {
                isLoading = false
            }
        }
    }

    // Auto-analyze when opened from ACTION_SEND or Explore search bar with a Spotify URL
    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank() && parsedPlaylist == null && !isLoading) {
            analyzeUrl(initialUrl)
        }
    }

    // Recompute offline duplicate preview whenever destination or dedup toggle changes
    LaunchedEffect(parsedPlaylist, destination, deduplicateInternal) {
        val pl = parsedPlaylist ?: return@LaunchedEffect
        if (BuildConfig.ENABLE_DOWNLOADS && destination == PlaylistDestination.OFFLINE) {
            offlinePreview = runCatching { onPreviewOffline(pl, deduplicateInternal) }.getOrNull()
        } else {
            offlinePreview = null
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isLoading = true
        errorMsg = null
        scope.launch {
            try {
                val (fileName, text) = withContext(Dispatchers.IO) {
                    val displayName = queryDisplayName(context, uri) ?: "Playlist CSV"
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    displayName to content
                }
                val parsed = spotifyFetcher.parseCsvOrPlainText(text, fileName)
                parsedPlaylist = parsed
                customName = parsed.name
                offlinePreview = if (BuildConfig.ENABLE_DOWNLOADS && destination == PlaylistDestination.OFFLINE) {
                    onPreviewOffline(parsed, deduplicateInternal)
                } else {
                    null
                }
            } catch (t: Throwable) {
                parsedPlaylist = null
                errorMsg = t.message ?: "No se pudo leer el archivo CSV / TXT."
            } finally {
                isLoading = false
            }
        }
    }

    val isAkira = isAkiraTheme()
    HyprAdaptiveOptionPanel(
        title = "Importar playlist o álbum",
        subtitle = "Spotify (URL pública) o archivo CSV / TXT",
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        // Destination selector (Online vs Offline)
        if (BuildConfig.ENABLE_DOWNLOADS) {
            Text(
                text = if (isAkira) "01 // DESTINO DE LA PLAYLIST" else "Destino de la playlist",
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
            ) {
                HyprChip(
                    text = "Online (Internet)",
                    selected = destination == PlaylistDestination.ONLINE,
                    onClick = { destination = PlaylistDestination.ONLINE },
                    modifier = Modifier.weight(1f),
                )
                HyprChip(
                    text = "Offline (Descargar)",
                    selected = destination == PlaylistDestination.OFFLINE,
                    onClick = { destination = PlaylistDestination.OFFLINE },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // URL Input + Paste + Analyze
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HyprInlineTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = if (isAkira) "OPEN.SPOTIFY.COM/PLAYLIST/... O /ALBUM/..." else "open.spotify.com/playlist/… o /album/…",
                onDone = { analyzeUrl(urlInput) },
                modifier = Modifier.weight(1f),
            )
            HyprChip(
                text = "Pegar",
                selected = false,
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                    if (clip.isNotBlank()) {
                        urlInput = clip
                        analyzeUrl(clip)
                    } else {
                        Toast.makeText(context, "Portapapeles vacío", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            HyprChip(
                text = if (isLoading) "Analizando…" else "Analizar enlace",
                selected = true,
                onClick = { if (!isLoading) analyzeUrl(urlInput) },
                modifier = Modifier.weight(1f),
            )
            HyprChip(
                text = "CSV / TXT",
                selected = false,
                leadingIcon = if (isAkira) AkiraIcons.NavOffline else HyprIcons.Folder,
                onClick = {
                    csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                },
            )
        }

        if (isLoading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Leyendo metadatos de la lista…",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                )
            }
        }

        if (!errorMsg.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isAkira) {
                            Modifier.akiraCardSurface(
                                background = AkiraColors.Error.copy(alpha = 0.14f),
                                borderColor = AkiraColors.Error,
                                leftAccentColor = AkiraColors.Error,
                                leftAccentWidth = 3.dp,
                            )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                                .background(HyprColors.Error.copy(alpha = 0.14f))
                        }
                    )
                    .padding(10.dp),
            ) {
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.Error else HyprColors.Error,
                )
            }
        }

        // Options (Format when Offline + Deduplicate toggle)
        if (BuildConfig.ENABLE_DOWNLOADS && destination == PlaylistDestination.OFFLINE) {
            Text(
                text = if (isAkira) "02 // FORMATO DE DESCARGA" else "Formato de descarga",
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                verticalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
            ) {
                formats.forEachIndexed { idx, (label, _, _) ->
                    HyprChip(
                        text = label,
                        selected = idx == selectedFormatIdx,
                        onClick = { selectedFormatIdx = idx },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Omitir repetidas dentro de la lista",
                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            HyprSwitch(
                checked = deduplicateInternal,
                onCheckedChange = { deduplicateInternal = it },
            )
        }

        // Preview card
        parsedPlaylist?.let { pl ->
            HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)
            val sourceLabel = when (pl.source) {
                "spotify_album" -> "Álbum Spotify"
                "spotify_playlist" -> "Playlist Spotify"
                "csv" -> "CSV / TXT"
                else -> "Lista"
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isAkira) {
                            Modifier.akiraCardSurface(
                                background = AkiraColors.SurfaceContainer,
                                borderColor = AkiraColors.Outline,
                                leftAccentColor = AkiraColors.Secondary,
                                leftAccentWidth = 3.dp,
                            )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(HyprDimens.CardRadius))
                                .background(HyprColors.SurfaceGlass)
                        }
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pl.coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = pl.coverUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .then(if (isAkira) Modifier else Modifier.clip(RoundedCornerShape(8.dp))),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAkira) sourceLabel.uppercase() else sourceLabel,
                            style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.labelSmall,
                            color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                        )
                        Text(
                            text = "${pl.tracks.size} canciones" + if (pl.skippedCount > 0) " · ${pl.skippedCount} omitidas" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                        )
                    }
                }

                HyprInlineTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    placeholder = "Nombre de la playlist",
                    onDone = {},
                )

                if (destination == PlaylistDestination.ONLINE) {
                    Text(
                        text = "${pl.tracks.size} canciones listas para reproducir con internet (sin descargas).",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                    )
                } else {
                    val prev = offlinePreview
                    if (prev != null) {
                        val reused = prev.alreadyOnDevice.size
                        val summary = buildString {
                            append("${prev.deduplicatedCount} canciones")
                            if (reused > 0) append(" · $reused ya están en tu teléfono")
                            append(" · ${prev.toDownloadCount} por descargar")
                            if (prev.estimatedSizeMb > 0) append(" (~${prev.estimatedSizeMb} MB est.)")
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                        )
                        if (reused > 0) {
                            Text(
                                text = if (showMatchedList) "Ocultar reutilizadas" else "Ver $reused que se reutilizarán",
                                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.labelSmall,
                                color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                                modifier = Modifier.clickable { showMatchedList = !showMatchedList },
                            )
                            if (showMatchedList) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    prev.alreadyOnDevice.take(6).forEach { m ->
                                        Text(
                                            text = "✓ ${m.offlineItem.title} — ${m.offlineItem.channel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (pl.isTruncated) {
                    Text(
                        text = "Aviso: Mostrando las primeras ${pl.tracks.size} canciones (límite del enlace público). Para listas más grandes o privadas usa CSV / TXT.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isAkira) AkiraColors.Tertiary else HyprColors.BrandEnd,
                    )
                }

                val (_, dlMode, dlQuality) = formats[selectedFormatIdx]
                HyprChip(
                    text = if (destination == PlaylistDestination.ONLINE) {
                        "Crear playlist online"
                    } else {
                        "Crear y descargar"
                    },
                    selected = true,
                    fillWidth = true,
                    leadingIcon = if (destination == PlaylistDestination.ONLINE) {
                        if (isAkira) AkiraIcons.Plus else HyprIcons.PlaylistAdd
                    } else {
                        if (isAkira) AkiraIcons.NavDownloads else HyprIcons.Download
                    },
                    onClick = {
                        val finalName = customName.trim().ifBlank { pl.name }
                        if (destination == PlaylistDestination.ONLINE) {
                            onConfirmOnline(pl, finalName, deduplicateInternal)
                        } else {
                            onConfirmOffline(pl, finalName, dlMode, dlQuality, deduplicateInternal)
                        }
                    },
                )
            }
        }
    }
}

/**
 * Confirmation panel for Online -> Offline conversion (starts progressive download with dedup).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConvertOnlineToOfflineSheet(
    playlist: OnlinePlaylist,
    onPreview: suspend (OnlinePlaylist) -> TrackDedupIndex.PreviewResult,
    onConfirm: (mode: DownloadMode, quality: String, keepOnlineCopy: Boolean) -> Unit,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
) {
    var selectedFormatIdx by remember { mutableStateOf(0) }
    var keepOnlineCopy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<TrackDedupIndex.PreviewResult?>(null) }

    val formats = remember {
        listOf(
            Triple("MP3 V0 (~245k)", DownloadMode.MP3, "V0"),
            Triple("MP3 320k", DownloadMode.MP3, "320k"),
            Triple("MP3 240k", DownloadMode.MP3, "240k"),
            Triple("MP3 192k", DownloadMode.MP3, "192k"),
            Triple("MP3 128k", DownloadMode.MP3, "128k"),
            Triple("M4A Directo", DownloadMode.M4A, "best"),
        )
    }

    LaunchedEffect(playlist.id) {
        preview = runCatching { onPreview(playlist) }.getOrNull()
    }

    val isAkira = isAkiraTheme()
    HyprAdaptiveOptionPanel(
        title = "Pasar a Offline (Descargar)",
        subtitle = playlist.name,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        val prev = preview
        if (prev == null) {
            Text(
                text = "Analizando ${playlist.items.size} canciones contra tu biblioteca local…",
                style = MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
            )
        } else {
            val summary = buildString {
                append("${prev.deduplicatedCount} canciones")
                if (prev.alreadyOnDevice.isNotEmpty()) append(" · ${prev.alreadyOnDevice.size} ya en tu teléfono")
                append(" · ${prev.toDownloadCount} por descargar")
                if (prev.estimatedSizeMb > 0) append(" (~${prev.estimatedSizeMb} MB)")
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
            )
        }

        Text(
            text = if (isAkira) "01 // FORMATO DE AUDIO" else "Formato de audio",
            style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
            color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
            verticalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            formats.forEachIndexed { idx, (label, _, _) ->
                HyprChip(
                    text = label,
                    selected = idx == selectedFormatIdx,
                    onClick = { selectedFormatIdx = idx },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Mantener también copia en Online",
                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            HyprSwitch(
                checked = keepOnlineCopy,
                onCheckedChange = { keepOnlineCopy = it },
            )
        }

        val (_, mode, quality) = formats[selectedFormatIdx]
        HyprChip(
            text = "Comenzar descarga",
            selected = true,
            fillWidth = true,
            leadingIcon = if (isAkira) AkiraIcons.NavDownloads else HyprIcons.Download,
            onClick = { onConfirm(mode, quality, keepOnlineCopy) },
        )
    }
}

/**
 * Confirmation panel for Offline -> Online conversion.
 * Explicitly reassures user that physical audio files on storage are NEVER deleted.
 */
@Composable
fun ConvertOfflineToOnlineSheet(
    playlist: LocalPlaylist,
    activeImportJob: PlaylistImportJob?,
    onConfirm: (keepOfflineCopy: Boolean) -> Unit,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    var keepOfflineCopy by remember { mutableStateOf(false) }

    HyprAdaptiveOptionPanel(
        title = "Pasar a Online (Streaming)",
        subtitle = playlist.name,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        Text(
            text = "La playlist se reproducirá con internet desde Biblioteca → Playlists. Los archivos de audio ya descargados en tu teléfono NO se borrarán.",
            style = MaterialTheme.typography.bodySmall,
            color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
        )

        if (activeImportJob != null && (activeImportJob.status.isActive || activeImportJob.pendingCount > 0)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isAkira) {
                            Modifier.akiraCardSurface(
                                background = AkiraColors.SurfaceContainer,
                                borderColor = AkiraColors.Outline,
                                leftAccentColor = AkiraColors.Secondary,
                                leftAccentWidth = 3.dp,
                            )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                                .background(HyprColors.SurfaceGlass)
                        }
                    )
                    .padding(10.dp),
            ) {
                Text(
                    text = "Si mueves la playlist, se detendrán las ${activeImportJob.pendingCount} descargas pendientes y todas las pistas (incluidas las pendientes) pasarán a Online.",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Mantener también copia en Offline",
                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            HyprSwitch(
                checked = keepOfflineCopy,
                onCheckedChange = { keepOfflineCopy = it },
            )
        }

        HyprChip(
            text = "Pasar a Online",
            selected = true,
            fillWidth = true,
            leadingIcon = if (isAkira) AkiraIcons.NavLibrary else HyprIcons.Library,
            onClick = { onConfirm(keepOfflineCopy) },
        )
    }
}

/**
 * Action panel shown when tapping a non-downloaded track inside an Offline playlist.
 */
@Composable
fun PendingTrackSheet(
    track: PlaylistImportTrack,
    onPrioritizeDownload: () -> Unit,
    onChooseManualMatch: () -> Unit,
    onStreamNow: () -> Unit,
    onRemove: () -> Unit,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
) {
    val statusText = when (track.status) {
        ImportTrackStatus.PENDING -> "En cola (posición #${track.position + 1})"
        ImportTrackStatus.MATCHING -> "Buscando audio…"
        ImportTrackStatus.DOWNLOADING -> "Descargando ${track.progress.toInt()}% ${track.speed}".trim()
        ImportTrackStatus.PROCESSING -> "Convirtiendo audio ${track.progress.toInt()}%"
        ImportTrackStatus.FAILED -> track.errorMessage.ifBlank { "Error al descargar esta canción." }
        ImportTrackStatus.CANCELLED -> "Descarga cancelada."
        else -> "Lista offline"
    }

    HyprAdaptiveOptionPanel(
        title = track.title,
        subtitle = listOfNotNull(
            track.artists.takeIf { it.isNotBlank() },
            track.durationSec.takeIf { it > 0 }?.let { YouTubeUrlParser.formatDuration(it) },
        ).joinToString(" · "),
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = if (track.status == ImportTrackStatus.FAILED) HyprColors.Error else HyprColors.TextSecondary,
        )

        if (track.status == ImportTrackStatus.PENDING ||
            track.status == ImportTrackStatus.FAILED ||
            track.status == ImportTrackStatus.CANCELLED
        ) {
            HyprChip(
                text = "Descargar ahora (siguiente en cola)",
                selected = true,
                fillWidth = true,
                leadingIcon = HyprIcons.Download,
                onClick = onPrioritizeDownload,
            )
        }

        HyprChip(
            text = "Elegir versión manualmente",
            selected = false,
            fillWidth = true,
            leadingIcon = HyprIcons.Search,
            onClick = onChooseManualMatch,
        )

        HyprChip(
            text = "Escuchar ahora en streaming (no entra a cola offline)",
            selected = false,
            fillWidth = true,
            leadingIcon = HyprIcons.Play,
            onClick = onStreamNow,
        )

        HyprChip(
            text = "Quitar de la playlist",
            selected = false,
            fillWidth = true,
            leadingIcon = HyprIcons.Delete,
            onClick = onRemove,
        )
    }
}

/**
 * Interactive picker allowing the user to manually choose the exact audio source for any
 * Offline import track or Online playlist track.
 */
@Composable
fun ManualMatchPickerSheet(
    title: String,
    initialQuery: String,
    innerTube: InnerTubeClient,
    onSelectMatch: (VideoItem) -> Unit,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var isSearching by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<VideoItem>>(emptyList()) }

    fun runSearch(q: String) {
        if (q.isBlank()) return
        isSearching = true
        scope.launch {
            results = runCatching { YouTubeTrackMatcher.searchCandidates(innerTube, q, limit = 8) }
                .getOrDefault(emptyList())
            isSearching = false
        }
    }

    LaunchedEffect(initialQuery) {
        runSearch(initialQuery)
    }

    HyprAdaptiveOptionPanel(
        title = "Elegir versión",
        subtitle = title,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HyprInlineTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Buscar artista y canción…",
                onDone = { runSearch(query) },
                modifier = Modifier.weight(1f),
            )
            HyprChip(
                text = "Buscar",
                selected = true,
                onClick = { runSearch(query) },
            )
        }

        val isAkira = isAkiraTheme()
        if (isSearching) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp),
                )
            }
        } else if (results.isEmpty()) {
            Text(
                text = "Sin coincidencias. Prueba acortando el término de búsqueda.",
                style = MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else 8.dp),
            ) {
                items(results, key = { it.videoId }) { cand ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isAkira) {
                                    Modifier.akiraCardSurface(
                                        background = AkiraColors.SurfaceContainer,
                                        borderColor = AkiraColors.OutlineVariant,
                                        leftAccentColor = AkiraColors.Secondary,
                                        leftAccentWidth = 2.dp,
                                    )
                                } else {
                                    Modifier
                                        .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                                        .background(HyprColors.SurfaceGlass)
                                }
                            )
                            .clickable { onSelectMatch(cand) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AsyncImage(
                            model = cand.normalizedThumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .then(
                                    if (isAkira) {
                                        Modifier.background(AkiraColors.SurfaceContainerLow)
                                    } else {
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(HyprColors.SheetBg)
                                    }
                                ),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = cand.title,
                                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(
                                    cand.channel.takeIf { it.isNotBlank() },
                                    cand.displayDuration.takeIf { it.isNotBlank() },
                                ).joinToString(" · "),
                                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()
