package dev.jon.hyprtube.ui.downloads

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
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
import dev.jon.hyprtube.ui.components.HyprThumbBucket
import dev.jon.hyprtube.ui.components.HyprThumbImage
import dev.jon.hyprtube.ui.components.VoidCircleIconButton
import dev.jon.hyprtube.ui.components.VoidEditorialHeader
import dev.jon.hyprtube.ui.components.VoidLinearProgress
import dev.jon.hyprtube.ui.components.VoidMoreDotsIcon
import dev.jon.hyprtube.ui.components.VoidPillButton
import dev.jon.hyprtube.ui.components.VoidSegmentedBar
import dev.jon.hyprtube.ui.components.voidGroupedRowSurface
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

private val VoidDlTitleStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface)
private val VoidDlMetaMutedStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.OnSurfaceVariant)
private val VoidDlMetaSuccessStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.Success)
private val VoidDlMetaErrorStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.Error)

/**
 * Exact Jetpack Compose translation of `hyprtube_descargas_bento/code.html`:
 * - Editorial Header (`HYPRTUBE • GESTOR`, warning amber dot, `"Descargas"`) + `Limpiar` pill + Queue circle
 * - Quick URL Download Capsule (YouTube URL input + `URL` paste + primary submit circle)
 * - 6/6 Bento Stats Grid (`EN CURSO` active count & speed + `COMPLETADAS` / progress bar)
 * - `Cola de bajada` header + 4-col segmented filter (`Todo | Playlists | MP4 | MP3`)
 * - Unified tonal list (`rounded-xl bg-surface-container-low divide-y`) with Playlist Import Jobs
 *   (including failed track inline `"Elegir versión"` row), active progress rows, and completed play rows.
 */
@Composable
fun VoidDownloadsScreen(
    tasks: List<DownloadTask>,
    importJobs: List<PlaylistImportJob>,
    observeImportTracks: (String) -> Flow<List<PlaylistImportTrack>>,
    onQuickDownloadUrl: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (DownloadTask) -> Unit,
    onPlayOffline: (DownloadTask) -> Unit,
    onOpen: (DownloadTask) -> Unit,
    onDelete: (String) -> Unit,
    onClearFinished: () -> Unit,
    onPauseImportJob: (String) -> Unit,
    onResumeImportJob: (String) -> Unit,
    onRetryFailedImportJob: (String) -> Unit,
    onCancelImportJob: (String) -> Unit,
    onHideImportJob: (String) -> Unit,
    onOpenImportedPlaylistOffline: (String) -> Unit,
    onConvertImportPlaylistToOnline: (String) -> Unit,
    onPrioritizeImportTrack: (String) -> Unit,
    onOpenImportTrackManualMatch: (PlaylistImportTrack) -> Unit,
    onPlayImportTrackOffline: (PlaylistImportTrack) -> Unit,
    onOpenQueue: (() -> Unit)?,
    bottomInsetPadding: PaddingValues,
) {
    val context = LocalContext.current
    var urlDraft by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) } // 0=Todo, 1=Playlists, 2=MP4, 3=MP3
    var expandedJobId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedTrackFilter by rememberSaveable { mutableIntStateOf(0) }

    val effectiveExpandedJobId = expandedJobId ?: importJobs.singleOrNull { it.status.isActive }?.playlistId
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

    val activeTaskCount = remember(tasks, importJobs) {
        tasks.count { it.status.isActive } + importJobs.count { it.status.isActive }
    }
    val completedTaskCount = remember(tasks, importJobs) {
        tasks.count { it.status == DownloadStatus.COMPLETED } + importJobs.sumOf { it.readyCount }
    }
    val totalElements = (if (showImportSection) importJobs.size else 0) + filteredTasks.size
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
        // Editorial Header
        VoidEditorialHeader(
            tag = "DESCARGAS",
            dotColor = VoidColors.Warning,
            title = "Descargas",
        ) {
            if (hasFinished) {
                VoidPillButton(
                    text = "Limpiar",
                    textColor = VoidColors.Secondary,
                    onClick = onClearFinished,
                )
            }
            if (onOpenQueue != null) {
                VoidCircleIconButton(
                    icon = VoidIcons.Queue,
                    contentDescription = "Cola de reproducción",
                    onClick = onOpenQueue,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = VoidDimens.PageMargin,
                end = VoidDimens.PageMargin,
                bottom = bottomInsetPadding.calculateBottomPadding() + 20.dp,
            ),
        ) {
            // 1. Quick URL Download Capsule
            item(key = "void_dl_url_capsule", contentType = "url_capsule") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(VoidColors.SurfaceContainerLow)
                        .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                        .padding(start = 16.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (urlDraft.isEmpty()) {
                            Text(
                                text = "Pegar enlace de YouTube...",
                                style = VoidTextStyles.BodyMd,
                                color = VoidColors.OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = urlDraft,
                            onValueChange = { urlDraft = it },
                            singleLine = true,
                            textStyle = VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface),
                            cursorBrush = SolidColor(VoidColors.Primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (urlDraft.isNotBlank()) {
                                    onQuickDownloadUrl(urlDraft.trim())
                                    urlDraft = ""
                                }
                            }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(CircleShape)
                            .background(VoidColors.SurfaceContainer)
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                if (clip.isNotBlank()) {
                                    urlDraft = clip
                                } else {
                                    Toast.makeText(context, "Portapapeles vacío", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "URL",
                            style = VoidTextStyles.LabelSm,
                            color = VoidColors.Secondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(VoidColors.Primary)
                            .clickable {
                                if (urlDraft.isNotBlank()) {
                                    onQuickDownloadUrl(urlDraft.trim())
                                    urlDraft = ""
                                } else {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                    if (clip.isNotBlank()) {
                                        onQuickDownloadUrl(clip)
                                    } else {
                                        Toast.makeText(context, "Pega un enlace de YouTube primero", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = VoidIcons.DownloadArrow,
                            contentDescription = "Iniciar descarga",
                            tint = VoidColors.OnPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // 2. Bento Stats Grid (6 / 6 cols — fixed height, zero IntrinsicSize double-measure)
            item(key = "void_dl_stats", contentType = "stats") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp)
                        .height(104.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.SurfaceContainerLow)
                            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "EN CURSO",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        Column {
                            Text(
                                text = "$activeTaskCount activas",
                                style = VoidTextStyles.HeadlineSm,
                                color = VoidColors.OnSurface,
                            )
                            Text(
                                text = if (activeTaskCount > 0) "DESCARGANDO" else "EN ESPERA",
                                style = VoidTextStyles.LabelXs,
                                color = if (activeTaskCount > 0) VoidColors.Success else VoidColors.OnSurfaceVariant,
                            )
                        }
                    }

                    val totalCount = (tasks.size + importJobs.sumOf { it.totalCount }).coerceAtLeast(1)
                    val ratio = (completedTaskCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.SurfaceContainer)
                            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "COMPLETADAS",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "$completedTaskCount listas",
                                style = VoidTextStyles.TitleMd,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                            )
                            VoidLinearProgress(progress = if (completedTaskCount > 0) ratio.coerceAtLeast(0.12f) else 0f)
                        }
                    }
                }
            }

            // 3. Cola de bajada header + 4-col segmented filter
            item(key = "void_dl_filter", contentType = "filter") {
                Column(
                    modifier = Modifier.padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Cola de bajada",
                            style = VoidTextStyles.HeadlineSm,
                            color = VoidColors.OnSurface,
                        )
                        Text(
                            text = "$totalElements ELEMENTOS",
                            style = VoidTextStyles.LabelSm,
                            color = VoidColors.OnSurfaceVariant,
                        )
                    }
                    VoidSegmentedBar(
                        options = listOf("Todo", "Playlists", "MP4", "MP3"),
                        selectedIndex = selectedFilter,
                        onSelect = { selectedFilter = it },
                    )
                }
            }

            // 4. Unified Downloads Queue & Completed (fully virtualized!)
            if (!showImportSection && filteredTasks.isEmpty()) {
                item(key = "void_dl_empty", contentType = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.SurfaceContainerLow)
                            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (selectedFilter == 1) "Sin playlists en progreso" else "Sin descargas",
                            style = VoidTextStyles.HeadlineSm,
                            color = VoidColors.OnSurface,
                        )
                        Text(
                            text = "Pega un enlace de YouTube arriba o descarga MP4, MP3 o playlists completas desde cualquier pantalla.",
                            style = VoidTextStyles.BodyMd,
                            color = VoidColors.OnSurfaceVariant,
                        )
                    }
                }
            } else {
                if (showImportSection) {
                    importJobs.forEach { job ->
                        val isExpanded = effectiveExpandedJobId == job.playlistId
                        val activeTrackInJob = if (isExpanded) {
                            expandedTracks.firstOrNull { it.status.isInProgress }
                        } else {
                            null
                        }
                        val firstFailedTrack = if (isExpanded) {
                            expandedTracks.firstOrNull { it.status == ImportTrackStatus.FAILED }
                        } else {
                            null
                        }
                        item(key = "void_job_${job.playlistId}", contentType = "import_job") {
                            Box(modifier = Modifier.padding(bottom = 12.dp)) {
                                VoidImportJobCard(
                                    job = job,
                                    activeTrack = activeTrackInJob,
                                    firstFailedTrack = firstFailedTrack,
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
                                    onOpenManualMatch = onOpenImportTrackManualMatch,
                                )
                            }
                        }
                        if (isExpanded) {
                            if (expandedTracks.size > 12) {
                                item(key = "void_job_filter_${job.playlistId}", contentType = "job_filter") {
                                    Box(modifier = Modifier.padding(bottom = 10.dp)) {
                                        VoidSegmentedBar(
                                            options = listOf("Todas", "Pend.", "Listas", "Error"),
                                            selectedIndex = expandedTrackFilter,
                                            onSelect = { expandedTrackFilter = it },
                                        )
                                    }
                                }
                            }
                            items(
                                items = filteredExpandedTracks,
                                key = { "void_pltr_${it.id}" },
                                contentType = { "import_track" },
                            ) { track ->
                                Box(modifier = Modifier.padding(bottom = 8.dp)) {
                                    VoidImportTrackRow(
                                        track = track,
                                        onPlayOffline = { onPlayImportTrackOffline(track) },
                                        onPrioritize = { onPrioritizeImportTrack(track.id) },
                                        onManualMatch = { onOpenImportTrackManualMatch(track) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredTasks.isNotEmpty()) {
                    itemsIndexed(
                        items = filteredTasks,
                        key = { _, task -> "void_dl_${task.id}" },
                        contentType = { _, task -> if (task.status.isActive) "dl_active" else "dl_finished" },
                    ) { idx, task ->
                        val isFirst = idx == 0
                        val isLast = idx == filteredTasks.lastIndex
                        if (task.status.isActive) {
                            VoidActiveDownloadRow(
                                task = task,
                                isFirst = isFirst,
                                isLast = isLast,
                                onCancel = { onCancel(task.id) },
                            )
                        } else {
                            VoidFinishedDownloadRow(
                                task = task,
                                isFirst = isFirst,
                                isLast = isLast,
                                onPlayOffline = { onPlayOffline(task) },
                                onOpen = { onOpen(task) },
                                onRetry = { onRetry(task) },
                                onDelete = { onDelete(task.id) },
                            )
                        }
                    }
                }

                item(key = "void_dl_path_note", contentType = "footer_note") {
                    Text(
                        text = "Movies/HyprTube · Music/HyprTube",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.OnSurfaceVariant,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VoidImportJobCard(
    job: PlaylistImportJob,
    activeTrack: PlaylistImportTrack?,
    firstFailedTrack: PlaylistImportTrack?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetryFailed: () -> Unit,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    onOpenOffline: () -> Unit,
    onConvertToOnline: () -> Unit,
    onOpenManualMatch: (PlaylistImportTrack) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val summary = buildString {
        append("${job.readyCount} / ${job.totalCount} listas")
        if (job.failedCount > 0) append(" · ${job.failedCount} sin coincidencia")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(VoidShapes.Xl)
            .background(VoidColors.SurfaceContainer)
            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
            .clickable(onClick = onToggleExpand)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "PLAYLIST OFFLINE · ${job.sourceBadgeLabel.uppercase()}",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.OnSurfaceVariant,
                )
                Text(
                    text = job.name,
                    style = VoidTextStyles.TitleMd,
                    color = VoidColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (activeTrack != null) "${activeTrack.title} · ${activeTrack.progress.toInt()}%" else summary,
                    style = VoidTextStyles.LabelSm,
                    color = VoidColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (job.status.isActive) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(CircleShape)
                        .background(VoidColors.SurfaceContainerHigh)
                        .clickable(onClick = onPause)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Pausar", style = VoidTextStyles.LabelSm, color = VoidColors.OnSurface)
                }
            } else if (job.status == ImportJobStatus.PAUSED || (job.pendingCount > 0 && job.status != ImportJobStatus.CANCELLED)) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Primary)
                        .clickable(onClick = onResume)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Reanudar", style = VoidTextStyles.LabelSm, color = VoidColors.OnPrimary)
                }
            }
            Box {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    VoidMoreDotsIcon()
                }
                if (menuOpen) {
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = VoidColors.SurfaceContainer,
                        border = BorderStroke(1.dp, VoidColors.OutlineVariant),
                    ) {
                        DropdownMenuItem(
                            text = { Text("Abrir playlist en Offline", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                            onClick = { menuOpen = false; onOpenOffline() },
                        )
                        DropdownMenuItem(
                            text = { Text("Pasar a Online (Streaming)", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary) },
                            onClick = { menuOpen = false; onConvertToOnline() },
                        )
                        if (job.failedCount > 0 || job.status == ImportJobStatus.CANCELLED) {
                            DropdownMenuItem(
                                text = { Text("Reintentar fallidas", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                                onClick = { menuOpen = false; onRetryFailed() },
                            )
                        }
                        if (job.status.isActive || job.status == ImportJobStatus.PAUSED) {
                            DropdownMenuItem(
                                text = { Text("Cancelar importación", style = VoidTextStyles.BodyMd, color = VoidColors.Error) },
                                onClick = { menuOpen = false; onCancel() },
                            )
                        }
                        if (job.status.isFinished) {
                            DropdownMenuItem(
                                text = { Text("Ocultar de Descargas", style = VoidTextStyles.BodyMd, color = VoidColors.Error) },
                                onClick = { menuOpen = false; onHide() },
                            )
                        }
                    }
                }
            }
        }

        VoidLinearProgress(progress = job.progressFraction)

        // Highlight first failed track right inside the job card (matches `code.html`)
        if (firstFailedTrack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VoidShapes.Lg)
                    .background(VoidColors.SurfaceContainerLow)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = firstFailedTrack.title,
                        style = VoidTextStyles.BodyMd,
                        color = VoidColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "SIN COINCIDENCIA EXACTA",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.Error,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Primary)
                        .clickable { onOpenManualMatch(firstFailedTrack) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Elegir versión",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.OnPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun VoidImportTrackRow(
    track: PlaylistImportTrack,
    onPlayOffline: () -> Unit,
    onPrioritize: () -> Unit,
    onManualMatch: () -> Unit,
) {
    val statusText = when (track.status) {
        ImportTrackStatus.COMPLETED -> "COMPLETADO"
        ImportTrackStatus.LINKED_EXISTING -> "YA DESCARGADA"
        ImportTrackStatus.MATCHING -> "BUSCANDO AUDIO..."
        ImportTrackStatus.DOWNLOADING -> "${track.progress.toInt()}% ${track.speed}"
        ImportTrackStatus.PROCESSING -> "CONVIRTIENDO MP3..."
        ImportTrackStatus.PENDING -> "EN COLA"
        ImportTrackStatus.FAILED -> track.errorMessage.ifBlank { "SIN COINCIDENCIA" }.uppercase()
        ImportTrackStatus.CANCELLED -> "CANCELADA"
    }
    val statusColor = when (track.status) {
        ImportTrackStatus.COMPLETED, ImportTrackStatus.LINKED_EXISTING -> VoidColors.Success
        ImportTrackStatus.FAILED -> VoidColors.Error
        else -> VoidColors.OnSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(VoidShapes.Lg)
            .background(VoidColors.SurfaceContainerLow)
            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Lg)
            .clickable {
                when {
                    track.status.isReadyOffline -> onPlayOffline()
                    track.status == ImportTrackStatus.FAILED -> onManualMatch()
                    else -> onPrioritize()
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = track.title,
                    style = VoidTextStyles.BodyMd,
                    color = VoidColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.artists.ifBlank { "Pista" }} · $statusText",
                    style = VoidTextStyles.LabelXs,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (track.status) {
                ImportTrackStatus.COMPLETED, ImportTrackStatus.LINKED_EXISTING -> {
                    Icon(VoidIcons.Check, contentDescription = null, tint = VoidColors.Success, modifier = Modifier.size(16.dp))
                }
                ImportTrackStatus.MATCHING, ImportTrackStatus.DOWNLOADING, ImportTrackStatus.PROCESSING -> {
                    CircularProgressIndicator(color = VoidColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                }
                ImportTrackStatus.FAILED -> {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(VoidColors.Primary)
                            .clickable(onClick = onManualMatch)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("Versión", style = VoidTextStyles.LabelXs, color = VoidColors.OnPrimary)
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(VoidColors.SurfaceContainer)
                            .clickable(onClick = onPrioritize)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("Priorizar", style = VoidTextStyles.LabelXs, color = VoidColors.Secondary)
                    }
                }
            }
        }
        if (track.status == ImportTrackStatus.DOWNLOADING || track.status == ImportTrackStatus.PROCESSING) {
            VoidLinearProgress(progress = (track.progress / 100f).coerceIn(0f, 1f), height = 3.dp)
        }
    }
}

@Composable
private fun VoidActiveDownloadRow(
    task: DownloadTask,
    isFirst: Boolean,
    isLast: Boolean,
    onCancel: () -> Unit,
) {
    val modeLabel = when (task.mode) {
        DownloadMode.MP4 -> "MP4 ${task.quality}P"
        DownloadMode.MP3 -> "MP3 ${task.quality.uppercase().ifBlank { "AUDIO" }}"
        DownloadMode.M4A -> "M4A"
    }
    val statusLine = when (task.status) {
        DownloadStatus.QUEUED -> "$modeLabel · EN COLA"
        DownloadStatus.DOWNLOADING -> "$modeLabel · ${task.progress.toInt()}%"
        DownloadStatus.PROCESSING -> "$modeLabel · PROCESANDO ${task.progress.toInt()}%"
        else -> modeLabel
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .voidGroupedRowSurface(isFirst = isFirst, isLast = isLast)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HyprThumbImage(
                url = task.thumbnailUrl,
                contentDescription = task.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier
                    .size(width = if (task.mode == DownloadMode.MP4) 56.dp else 48.dp, height = 44.dp)
                    .clip(VoidShapes.Md)
                    .background(VoidColors.SurfaceContainer),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText(
                    text = task.title,
                    style = VoidDlTitleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    text = statusLine,
                    style = VoidDlMetaMutedStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = VoidIcons.Close,
                    contentDescription = "Cancelar descarga",
                    tint = VoidColors.OnSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        VoidLinearProgress(progress = (task.progress / 100f).coerceIn(0f, 1f))
    }
}

@Composable
private fun VoidFinishedDownloadRow(
    task: DownloadTask,
    isFirst: Boolean,
    isLast: Boolean,
    onPlayOffline: () -> Unit,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val isDone = task.status == DownloadStatus.COMPLETED
    val isError = task.status == DownloadStatus.ERROR
    val modeLabel = when (task.mode) {
        DownloadMode.MP4 -> "MP4 ${task.quality}P"
        DownloadMode.MP3 -> "MP3 ${task.quality.uppercase().ifBlank { "AUDIO" }}"
        DownloadMode.M4A -> "M4A"
    }
    val subText = when (task.status) {
        DownloadStatus.COMPLETED -> "COMPLETADO · $modeLabel"
        DownloadStatus.ERROR -> task.error.ifBlank { "ERROR DE DESCARGA" }.uppercase()
        else -> "CANCELADA · $modeLabel"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .voidGroupedRowSurface(isFirst = isFirst, isLast = isLast)
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = { if (isDone) onPlayOffline() else onRetry() },
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HyprThumbImage(
            url = task.thumbnailUrl,
            contentDescription = task.title,
            bucket = HyprThumbBucket.LIST,
            modifier = Modifier
                .size(width = if (task.mode == DownloadMode.MP4) 56.dp else 48.dp, height = 44.dp)
                .clip(VoidShapes.Md)
                .background(VoidColors.SurfaceContainer),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = task.title,
                style = VoidDlTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = subText,
                style = when {
                    isDone -> VoidDlMetaSuccessStyle
                    isError -> VoidDlMetaErrorStyle
                    else -> VoidDlMetaMutedStyle
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isDone) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(VoidColors.SurfaceContainer)
                    .clickable(onClick = onPlayOffline),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = VoidIcons.Play,
                    contentDescription = "Reproducir",
                    tint = VoidColors.OnSurface,
                    modifier = Modifier.size(15.dp).offset(x = 1.dp),
                )
            }
        }
        Box {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(interactionSource = null, indication = null, onClick = { menuOpen = true }),
                contentAlignment = Alignment.Center,
            ) {
                VoidMoreDotsIcon()
            }
            if (menuOpen) {
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = VoidColors.SurfaceContainer,
                    border = BorderStroke(1.dp, VoidColors.OutlineVariant),
                ) {
                    if (isDone) {
                        DropdownMenuItem(
                            text = { Text("Reproducir en HyprTube", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                            onClick = { menuOpen = false; onPlayOffline() },
                        )
                        DropdownMenuItem(
                            text = { Text("Abrir con otra app", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary) },
                            onClick = { menuOpen = false; onOpen() },
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Reintentar", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                            onClick = { menuOpen = false; onRetry() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Quitar de la lista", style = VoidTextStyles.BodyMd, color = VoidColors.Error) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}
