package dev.jon.hyprtube.ui.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.DownloadStatus
import dev.jon.hyprtube.model.DownloadTask
import dev.jon.hyprtube.model.ImportJobStatus
import dev.jon.hyprtube.model.ImportTrackStatus
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.ui.components.AkiraScreenTitleStrip
import dev.jon.hyprtube.ui.components.AkiraSectionHeader
import dev.jon.hyprtube.ui.components.AkiraTopBrandHeader
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprProgressBar
import dev.jon.hyprtube.ui.components.HyprThumbBucket
import dev.jon.hyprtube.ui.components.HyprThumbImage
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.akiraCardSurface
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTask>,
    importJobs: List<PlaylistImportJob> = emptyList(),
    observeImportTracks: (String) -> Flow<List<PlaylistImportTrack>> = { flowOf(emptyList()) },
    onCancel: (String) -> Unit,
    onRetry: (DownloadTask) -> Unit,
    onPlayOffline: (DownloadTask) -> Unit,
    onOpen: (DownloadTask) -> Unit,
    onDelete: (String) -> Unit,
    onClearFinished: () -> Unit,
    onPauseImportJob: (String) -> Unit = {},
    onResumeImportJob: (String) -> Unit = {},
    onRetryFailedImportJob: (String) -> Unit = {},
    onCancelImportJob: (String) -> Unit = {},
    onHideImportJob: (String) -> Unit = {},
    onOpenImportedPlaylistOffline: (String) -> Unit = {},
    onConvertImportPlaylistToOnline: (String) -> Unit = {},
    onPrioritizeImportTrack: (String) -> Unit = {},
    onOpenImportTrackManualMatch: (PlaylistImportTrack) -> Unit = {},
    onPlayImportTrackOffline: (PlaylistImportTrack) -> Unit = {},
    onQuickDownloadUrl: (String) -> Unit = {},
    onOpenQueue: (() -> Unit)? = null,
    bottomInsetPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (isVoidTheme()) {
        VoidDownloadsScreen(
            tasks = tasks,
            importJobs = importJobs,
            observeImportTracks = observeImportTracks,
            onQuickDownloadUrl = onQuickDownloadUrl,
            onCancel = onCancel,
            onRetry = onRetry,
            onPlayOffline = onPlayOffline,
            onOpen = onOpen,
            onDelete = onDelete,
            onClearFinished = onClearFinished,
            onPauseImportJob = onPauseImportJob,
            onResumeImportJob = onResumeImportJob,
            onRetryFailedImportJob = onRetryFailedImportJob,
            onCancelImportJob = onCancelImportJob,
            onHideImportJob = onHideImportJob,
            onOpenImportedPlaylistOffline = onOpenImportedPlaylistOffline,
            onConvertImportPlaylistToOnline = onConvertImportPlaylistToOnline,
            onPrioritizeImportTrack = onPrioritizeImportTrack,
            onOpenImportTrackManualMatch = onOpenImportTrackManualMatch,
            onPlayImportTrackOffline = onPlayImportTrackOffline,
            onOpenQueue = onOpenQueue,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }
    val isAkira = isAkiraTheme()
    val layout = LocalHyprLayout.current
    // 0 = Todo, 1 = Playlists, 2 = MP4, 3 = MP3
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) }
    var expandedJobId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedTrackFilter by rememberSaveable { mutableIntStateOf(0) } // 0=Todas, 1=Pendientes, 2=Listas, 3=Errores

    // Auto-expand if there is only 1 active job and user hasn't picked anything yet
    val effectiveExpandedJobId = expandedJobId ?: importJobs.singleOrNull { it.status.isActive }?.playlistId

    // Observe tracks ONLY for the currently expanded playlist job (zero recomposition overhead for collapsed jobs!)
    val expandedTracksFlow = remember(effectiveExpandedJobId) {
        if (effectiveExpandedJobId != null) observeImportTracks(effectiveExpandedJobId) else flowOf(emptyList())
    }
    val expandedTracks by expandedTracksFlow.collectAsState(initial = emptyList())

    val showImportSection = BuildConfig.ENABLE_DOWNLOADS &&
        importJobs.isNotEmpty() &&
        (selectedFilter == 0 || selectedFilter == 1)

    val filteredTasks = remember(tasks, selectedFilter) {
        when (selectedFilter) {
            1 -> emptyList()
            2 -> tasks.filter { it.mode == DownloadMode.MP4 }
            3 -> tasks.filter { it.mode == DownloadMode.MP3 || it.mode == DownloadMode.M4A }
            else -> tasks
        }
    }

    val hasFinished = remember(tasks, importJobs) {
        tasks.any { !it.status.isActive } || importJobs.any { it.status.isFinished }
    }

    val filteredExpandedTracks = remember(expandedTracks, expandedTrackFilter) {
        when (expandedTrackFilter) {
            1 -> expandedTracks.filter { it.status == ImportTrackStatus.PENDING || it.status.isInProgress }
            2 -> expandedTracks.filter { it.status.isReadyOffline }
            3 -> expandedTracks.filter { it.status == ImportTrackStatus.FAILED || it.status == ImportTrackStatus.CANCELLED }
            else -> expandedTracks
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isAkira && !layout.useNavRail) {
            AkiraTopBrandHeader(onOpenQueue = onOpenQueue)
        }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = HyprDimens.ScreenMarginH)
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(HyprDimens.SectionGap),
    ) {
        if (isAkira) {
            AkiraScreenTitleStrip(
                title = "DESCARGAS",
                telemetry = "MP4 · MP3 · M4A",
                accentColor = AkiraColors.Tertiary,
                telemetryColor = AkiraColors.Secondary,
            )
        } else {
            Text(
                text = "Descargas",
                style = MaterialTheme.typography.headlineSmall,
                color = HyprColors.TextPrimary,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            val playlistChip = if (importJobs.isNotEmpty()) "Playlists (${importJobs.size})" else "Playlists"
            listOf("Todo", playlistChip, "MP4", "MP3").forEachIndexed { idx, label ->
                HyprChip(
                    text = label,
                    selected = idx == selectedFilter,
                    onClick = { selectedFilter = idx },
                )
            }
            if (hasFinished) {
                HyprChip(
                    text = "Limpiar",
                    selected = false,
                    onClick = onClearFinished,
                )
            }
        }

        if (!showImportSection && filteredTasks.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(HyprDimens.CardRadius))
                        .background(HyprColors.SurfaceGlass)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (selectedFilter == 1) "Sin playlists en progreso" else "Sin descargas",
                        style = MaterialTheme.typography.titleMedium,
                        color = HyprColors.TextPrimary,
                    )
                    Text(
                        text = if (selectedFilter == 1) {
                            "Importa una playlist o álbum en modo Offline o convierte una playlist Online."
                        } else {
                            "Descarga MP4 hasta 4K, MP3 con carátula o playlists completas."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = HyprColors.TextSecondary,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp),
                verticalArrangement = Arrangement.spacedBy(HyprDimens.SectionGap),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (showImportSection) {
                    item(key = "section_playlists_header", contentType = "section_header") {
                        if (isAkira) {
                            AkiraSectionHeader(
                                title = "PLAYLISTS // EN PROGRESO",
                                dotColor = AkiraColors.Secondary,
                            )
                        } else {
                            Text(
                                text = "Playlists en progreso",
                                style = MaterialTheme.typography.titleMedium,
                                color = HyprColors.TextPrimary,
                            )
                        }
                    }

                    importJobs.forEach { job ->
                        val isExpanded = effectiveExpandedJobId == job.playlistId
                        val activeTrackInJob = if (isExpanded) {
                            expandedTracks.firstOrNull { it.status.isInProgress }
                        } else {
                            null
                        }

                        item(key = "job_${job.playlistId}", contentType = "pl_job_card") {
                            PlaylistImportJobCard(
                                job = job,
                                activeTrack = activeTrackInJob,
                                expanded = isExpanded,
                                onToggleExpand = {
                                    expandedJobId = if (isExpanded) "" else job.playlistId
                                    expandedTrackFilter = 0
                                },
                                onPause = { onPauseImportJob(job.playlistId) },
                                onResume = { onResumeImportJob(job.playlistId) },
                                onRetryFailed = { onRetryFailedImportJob(job.playlistId) },
                                onCancel = { onCancelImportJob(job.playlistId) },
                                onHide = { onHideImportJob(job.playlistId) },
                                onOpenOffline = { onOpenImportedPlaylistOffline(job.playlistId) },
                                onConvertToOnline = { onConvertImportPlaylistToOnline(job.playlistId) },
                            )
                        }

                        if (isExpanded) {
                            if (expandedTracks.size > 15) {
                                item(key = "job_filter_${job.playlistId}", contentType = "pl_track_filter") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        listOf("Todas", "Pendientes", "Listas", "Errores").forEachIndexed { idx, lbl ->
                                            HyprChip(
                                                text = lbl,
                                                selected = expandedTrackFilter == idx,
                                                onClick = { expandedTrackFilter = idx },
                                            )
                                        }
                                    }
                                }
                            }

                            items(
                                items = filteredExpandedTracks,
                                key = { "pl_track_${it.id}" },
                                contentType = { "pl_track_row" },
                            ) { track ->
                                PlaylistImportTrackRow(
                                    track = track,
                                    onPlayOffline = { onPlayImportTrackOffline(track) },
                                    onPrioritize = { onPrioritizeImportTrack(track.id) },
                                    onManualMatch = { onOpenImportTrackManualMatch(track) },
                                )
                            }
                        }
                    }
                }

                if (filteredTasks.isNotEmpty()) {
                    if (showImportSection) {
                        item(key = "section_single_header", contentType = "section_header") {
                            if (isAkira) {
                                AkiraSectionHeader(
                                    title = "DESCARGAS // INDIVIDUALES",
                                    dotColor = AkiraColors.Tertiary,
                                )
                            } else {
                                Text(
                                    text = "Descargas individuales",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = HyprColors.TextPrimary,
                                )
                            }
                        }
                    }

                    items(
                        items = filteredTasks,
                        key = { it.id },
                        contentType = { if (it.status.isActive) "dl_active" else "dl_finished" },
                    ) { task ->
                        if (task.status.isActive) {
                            ActiveDownloadCard(
                                task = task,
                                onCancel = { onCancel(task.id) },
                            )
                        } else {
                            FinishedDownloadRow(
                                task = task,
                                onPlayOffline = { onPlayOffline(task) },
                                onOpen = { onOpen(task) },
                                onRetry = { onRetry(task) },
                                onDelete = { onDelete(task.id) },
                            )
                        }
                    }
                }

                item(key = "storage_note") {
                    Text(
                        text = if (isAkira) "RUTA // MOVIES/HYPRTUBE · MUSIC/HYPRTUBE" else "Se guardan en Movies/HyprTube y Music/HyprTube",
                        style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                        color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun PlaylistImportJobCard(
    job: PlaylistImportJob,
    activeTrack: PlaylistImportTrack?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetryFailed: () -> Unit,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    onOpenOffline: () -> Unit,
    onConvertToOnline: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val formatLabel = if (job.mode == DownloadMode.M4A) "M4A" else "MP3 ${job.quality}"
    val countersLine = buildList {
        if (job.completedCount > 0) add("${job.completedCount} descargadas")
        if (job.linkedExistingCount > 0) add("${job.linkedExistingCount} reutilizadas")
        if (job.pendingCount > 0) add("${job.pendingCount} pendientes")
        if (job.failedCount > 0) add("${job.failedCount} error")
    }.joinToString(" · ").ifBlank { "${job.readyCount}/${job.totalCount} pistas" }

    val liveLine = when {
        job.status == ImportJobStatus.PAUSED && job.pauseReason.isNotBlank() -> job.pauseReason
        job.status == ImportJobStatus.PAUSED -> "Pausada"
        job.status == ImportJobStatus.COMPLETED -> "Completada"
        job.status == ImportJobStatus.COMPLETED_WITH_ERRORS -> "Finalizada con ${job.failedCount} errores"
        job.status == ImportJobStatus.CANCELLED -> "Cancelada"
        activeTrack != null -> when (activeTrack.status) {
            ImportTrackStatus.MATCHING -> "Buscando audio: ${activeTrack.title}"
            ImportTrackStatus.PROCESSING -> "Convirtiendo MP3: ${activeTrack.title} · ${activeTrack.progress.toInt()}%"
            ImportTrackStatus.DOWNLOADING -> buildString {
                append("Descargando: ${activeTrack.title} · ${activeTrack.progress.toInt()}%")
                if (activeTrack.speed.isNotBlank()) append(" · ${activeTrack.speed}")
            }
            else -> "En progreso…"
        }
        job.status.isActive -> "En cola…"
        else -> ""
    }

    val isAkira = isAkiraTheme()
    val cardShape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.CardRadius)
    val accentColor = when {
        job.status == ImportJobStatus.COMPLETED -> if (isAkira) AkiraColors.Success else HyprColors.BrandStart
        job.status == ImportJobStatus.PAUSED || job.failedCount > 0 -> if (isAkira) AkiraColors.Primary else HyprColors.BrandEnd
        else -> if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SurfaceGlass)
            .then(
                if (isAkira) {
                    Modifier
                        .border(1.dp, AkiraColors.OutlineVariant, cardShape)
                        .akiraLeftAccent(accentColor, width = 3.dp)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onToggleExpand)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(if (isAkira) AkiraShapes.Sm else RoundedCornerShape(10.dp))
                    .background(if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.SheetBg)
                    .then(
                        if (isAkira) Modifier.border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm) else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isAkira) AkiraIcons.Queue else HyprIcons.QueueMusic,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isAkira) job.name.uppercase() else job.name,
                    style = if (isAkira) AkiraTextStyles.TitleMd else MaterialTheme.typography.titleMedium,
                    color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isAkira) "${job.sourceBadgeLabel.uppercase()} // $formatLabel" else "${job.sourceBadgeLabel} · $formatLabel",
                    style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.labelSmall,
                    color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                )
            }
            Icon(
                imageVector = if (expanded) HyprIcons.ChevronUp else HyprIcons.ChevronDown,
                contentDescription = if (expanded) "Contraer" else "Expandir",
                tint = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Box {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                        .clickable { menuExpanded = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isAkira) AkiraIcons.MoreVert else HyprIcons.MoreVert,
                        contentDescription = "Más opciones",
                        tint = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (menuExpanded) {
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SheetBg,
                    border = BorderStroke(1.dp, if (isAkira) AkiraColors.Outline else HyprColors.SubtleDivider),
                ) {
                    DropdownMenuItem(
                        text = { Text("Abrir playlist en Offline", color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onOpenOffline() },
                    )
                    DropdownMenuItem(
                        text = { Text("Pasar a Online (Streaming)", color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart) },
                        onClick = { menuExpanded = false; onConvertToOnline() },
                    )
                    if (job.status.isFinished) {
                        DropdownMenuItem(
                            text = { Text("Ocultar de Descargas", color = if (isAkira) AkiraColors.Primary else HyprColors.Error) },
                            onClick = { menuExpanded = false; onHide() },
                        )
                    }
                }
                }
            }
        }

        HyprProgressBar(progress = job.progressFraction, akiraFillColor = accentColor)

        Text(
            text = if (isAkira) countersLine.uppercase() else countersLine,
            style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
            color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (liveLine.isNotBlank()) {
            Text(
                text = if (isAkira) liveLine.uppercase() else liveLine,
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.labelSmall,
                color = if (isAkira) accentColor else if (job.status == ImportJobStatus.PAUSED || job.failedCount > 0) HyprColors.BrandEnd else HyprColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (job.status.isActive) {
                HyprChip(text = "Pausar", selected = false, onClick = onPause)
            } else if (job.status == ImportJobStatus.PAUSED || (job.pendingCount > 0 && job.status != ImportJobStatus.CANCELLED)) {
                HyprChip(text = "Reanudar", selected = true, onClick = onResume)
            }
            if (job.failedCount > 0 || job.status == ImportJobStatus.CANCELLED) {
                HyprChip(text = "Reintentar fallidas", selected = false, onClick = onRetryFailed)
            }
            if (job.status.isActive || job.status == ImportJobStatus.PAUSED) {
                HyprChip(text = "Cancelar", selected = false, onClick = onCancel)
            }
        }
    }
}

@Composable
private fun PlaylistImportTrackRow(
    track: PlaylistImportTrack,
    onPlayOffline: () -> Unit,
    onPrioritize: () -> Unit,
    onManualMatch: () -> Unit,
) {
    val statusText = when (track.status) {
        ImportTrackStatus.COMPLETED -> "Descargada"
        ImportTrackStatus.LINKED_EXISTING -> "Ya estaba en tu teléfono"
        ImportTrackStatus.MATCHING -> "Buscando audio…"
        ImportTrackStatus.DOWNLOADING -> buildString {
            append("${track.progress.toInt()}%")
            if (track.speed.isNotBlank()) append(" · ${track.speed}")
        }
        ImportTrackStatus.PROCESSING -> "Convirtiendo MP3…"
        ImportTrackStatus.PENDING -> "En cola"
        ImportTrackStatus.FAILED -> track.errorMessage.ifBlank { "Error al descargar" }
        ImportTrackStatus.CANCELLED -> "Cancelada"
    }

    val isAkira = isAkiraTheme()
    val statusColor = when (track.status) {
        ImportTrackStatus.FAILED -> if (isAkira) AkiraColors.Error else HyprColors.Error
        ImportTrackStatus.LINKED_EXISTING, ImportTrackStatus.COMPLETED -> if (isAkira) AkiraColors.Success else HyprColors.BrandStart
        else -> if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp)
            .then(
                if (isAkira) {
                    Modifier.akiraCardSurface(
                        background = AkiraColors.SurfaceContainerLow,
                        borderColor = AkiraColors.OutlineVariant,
                        leftAccentColor = statusColor,
                        leftAccentWidth = 2.dp,
                    )
                } else {
                    Modifier
                        .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                        .background(HyprColors.SheetBg.copy(alpha = 0.7f))
                }
            )
            .clickable {
                when {
                    track.status.isReadyOffline -> onPlayOffline()
                    track.status == ImportTrackStatus.FAILED -> onManualMatch()
                    track.status == ImportTrackStatus.PENDING || track.status == ImportTrackStatus.CANCELLED -> onPrioritize()
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = track.title,
                    style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.bodyMedium,
                    color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = listOfNotNull(
                    track.artists.takeIf { it.isNotBlank() },
                    statusText,
                ).joinToString(" · ")
                Text(
                    text = if (isAkira) sub.uppercase() else sub,
                    style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when (track.status) {
                ImportTrackStatus.COMPLETED, ImportTrackStatus.LINKED_EXISTING -> {
                    Icon(
                        imageVector = if (isAkira) AkiraIcons.Check else HyprIcons.Check,
                        contentDescription = "Lista",
                        tint = if (isAkira) AkiraColors.Success else HyprColors.BrandStart,
                        modifier = Modifier.size(18.dp),
                    )
                }
                ImportTrackStatus.MATCHING, ImportTrackStatus.DOWNLOADING, ImportTrackStatus.PROCESSING -> {
                    CircularProgressIndicator(
                        color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                }
                ImportTrackStatus.PENDING -> {
                    HyprChip(text = "Priorizar", selected = false, onClick = onPrioritize)
                }
                ImportTrackStatus.FAILED -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HyprChip(text = "Reintentar", selected = false, onClick = onPrioritize)
                        HyprChip(text = "Versión", selected = false, onClick = onManualMatch)
                    }
                }
                ImportTrackStatus.CANCELLED -> {
                    HyprChip(text = "Reintentar", selected = false, onClick = onPrioritize)
                }
            }
        }

        if (track.status == ImportTrackStatus.DOWNLOADING || track.status == ImportTrackStatus.PROCESSING) {
            HyprProgressBar(
                progress = (track.progress / 100f).coerceIn(0f, 1f),
                height = 3.dp,
            )
        }
    }
}

private fun formatModeQuality(task: DownloadTask): String = when (task.mode) {
    DownloadMode.MP4 -> when (task.quality) {
        "2160" -> "MP4 4K"
        "1440" -> "MP4 2K"
        else -> "MP4 ${task.quality}p"
    }
    DownloadMode.MP3 -> {
        val q = task.quality.trim().uppercase()
        if (q.isNotBlank()) "MP3 $q" else "MP3 con carátula"
    }
    DownloadMode.M4A -> "Audio M4A"
}

@Composable
private fun ActiveDownloadCard(
    task: DownloadTask,
    onCancel: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    val modeLabel = formatModeQuality(task)
    val isProcessing = task.status == DownloadStatus.PROCESSING
    val statusLine = when (task.status) {
        DownloadStatus.QUEUED -> if (isAkira) "${modeLabel.uppercase()} // EN COLA..." else "$modeLabel, en cola…"
        DownloadStatus.DOWNLOADING -> if (isAkira) "${modeLabel.uppercase()} // DESCARGANDO ${task.progress.toInt()}%" else "$modeLabel, descargando ${task.progress.toInt()} %"
        DownloadStatus.PROCESSING -> if (isAkira) "${modeLabel.uppercase()} // PROCESANDO ${task.progress.toInt()}%" else "$modeLabel, procesando ${task.progress.toInt()} %"
        else -> modeLabel
    }
    val cardShape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.CardRadius)
    val accent = if (isProcessing) AkiraColors.Tertiary else AkiraColors.Secondary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SurfaceGlass)
            .then(
                if (isAkira) Modifier.border(1.dp, if (isProcessing) AkiraColors.OutlineVariant else AkiraColors.Secondary, cardShape)
                else Modifier
            )
            .padding(if (isAkira) 10.dp else 13.dp),
        verticalArrangement = Arrangement.spacedBy(if (isAkira) 8.dp else 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
        ) {
            HyprThumbImage(
                url = task.thumbnailUrl,
                contentDescription = task.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier
                    .width(if (isAkira) 64.dp else HyprDimens.VideoThumbW)
                    .height(if (isAkira) 44.dp else HyprDimens.VideoThumbH)
                    .clip(if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.ThumbRadius))
                    .background(if (isAkira) AkiraColors.SurfaceContainerHighest else HyprColors.SheetBg),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = task.title,
                    style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.titleMedium,
                    color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusLine,
                    style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                    color = if (isAkira) accent else HyprColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(if (isAkira) 36.dp else 40.dp)
                    .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                    .then(
                        if (isAkira) {
                            Modifier
                                .background(AkiraColors.SurfaceContainerHigh)
                                .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                        } else {
                            Modifier
                        }
                    )
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isAkira) AkiraIcons.Close else HyprIcons.Close,
                    contentDescription = "Cancelar",
                    tint = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        HyprProgressBar(
            progress = (task.progress / 100f).coerceIn(0f, 1f),
            height = if (isAkira) 5.dp else HyprDimens.ProgressBarH,
            akiraFillColor = accent,
        )
    }
}

@Composable
private fun FinishedDownloadRow(
    task: DownloadTask,
    onPlayOffline: () -> Unit,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    var menuExpanded by remember { mutableStateOf(false) }
    val isCompleted = task.status == DownloadStatus.COMPLETED
    val isError = task.status == DownloadStatus.ERROR

    val subtitle = when (task.status) {
        DownloadStatus.COMPLETED -> if (isAkira) "${formatModeQuality(task).uppercase()} // GUARDADO" else formatModeQuality(task)
        DownloadStatus.CANCELLED -> "${formatModeQuality(task)} · Cancelada"
        DownloadStatus.ERROR -> if (isAkira) "${task.error.ifBlank { "ERROR DE RED" }.uppercase()} // REINTENTAR" else task.error.ifBlank { "Error en la descarga" }
        else -> formatModeQuality(task)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.ThumbRadius))
            .then(
                if (isAkira) {
                    Modifier
                        .background(AkiraColors.SurfaceContainerLow)
                        .border(1.dp, if (isError) AkiraColors.Error else AkiraColors.OutlineVariant, AkiraShapes.Sm)
                        .clickable { if (isCompleted) onPlayOffline() else onRetry() }
                        .padding(8.dp)
                } else {
                    Modifier
                        .clickable { if (isCompleted) onPlayOffline() else onRetry() }
                        .padding(vertical = 2.dp)
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
    ) {
        HyprThumbImage(
            url = task.thumbnailUrl,
            contentDescription = task.title,
            bucket = HyprThumbBucket.LIST,
            modifier = Modifier
                .width(if (isAkira) 56.dp else HyprDimens.VideoThumbW)
                .height(if (isAkira) 44.dp else HyprDimens.VideoThumbH)
                .clip(if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(if (isAkira) AkiraColors.SurfaceContainerHighest else HyprColors.SurfaceGlass),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = task.title,
                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.titleMedium,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = when {
                    isError -> if (isAkira) AkiraColors.Error else HyprColors.Error
                    isAkira && isCompleted -> AkiraColors.Success
                    isAkira -> AkiraColors.OnSurfaceVariant
                    else -> HyprColors.TextSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(if (isAkira) 38.dp else 40.dp)
                    .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                    .then(
                        if (isAkira && isError) {
                            Modifier
                                .background(AkiraColors.SurfaceContainer)
                                .border(1.dp, AkiraColors.Error, AkiraShapes.Sm)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { menuExpanded = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        isAkira && isCompleted -> AkiraIcons.Check
                        isAkira -> AkiraIcons.Refresh
                        isCompleted -> HyprIcons.Check
                        else -> HyprIcons.Refresh
                    },
                    contentDescription = if (isCompleted) "Opciones de descarga" else "Reintentar u opciones",
                    tint = when {
                        isError -> if (isAkira) AkiraColors.Error else HyprColors.Error
                        isAkira && isCompleted -> AkiraColors.Success
                        else -> HyprColors.TextPrimary
                    },
                    modifier = Modifier.size(if (isAkira) 18.dp else 16.dp),
                )
            }
            if (menuExpanded) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = HyprColors.SheetBg,
                border = BorderStroke(1.dp, HyprColors.SubtleDivider),
            ) {
                if (isCompleted) {
                    DropdownMenuItem(
                        text = { Text("Reproducir en HyprTube", color = HyprColors.BrandStart) },
                        onClick = { menuExpanded = false; onPlayOffline() },
                    )
                    DropdownMenuItem(
                        text = { Text("Abrir en otra app", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onOpen() },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Reintentar descarga", color = HyprColors.BrandStart) },
                        onClick = { menuExpanded = false; onRetry() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Eliminar de la lista", color = HyprColors.Error) },
                    onClick = { menuExpanded = false; onDelete() },
                )
            }
            }
        }
    }
}
