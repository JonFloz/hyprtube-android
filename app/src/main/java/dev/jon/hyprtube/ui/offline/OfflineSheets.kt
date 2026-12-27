package dev.jon.hyprtube.ui.offline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jon.hyprtube.local.LocalMediaState
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.LocalFolderInfo
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.LocalSortDirection
import dev.jon.hyprtube.model.LocalSortField
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.ui.components.HyprAdaptiveOptionPanel
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprSwitch
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprBrushes
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import dev.jon.hyprtube.ui.theme.akiraCardSurface
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape
import java.util.Locale

/**
 * Adaptive Folder Scanner & Audio Filter panel:
 * - Portrait: 22dp bottom sheet (#1B1B22)
 * - Landscape / Wide: 260dp right side panel (#17171DF5)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderScannerSheet(
    localState: LocalMediaState,
    settings: AppSettings,
    isFullscreen: Boolean = false,
    onScanNow: () -> Unit,
    onRequestPermission: () -> Unit,
    onUpdateMinDuration: (Int) -> Unit,
    onToggleExcludeVoiceNotes: (Boolean) -> Unit,
    onToggleFolder: (LocalFolderInfo, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    if (isVoidTheme()) {
        VoidFolderScannerSheet(
            localState = localState,
            settings = settings,
            onScanNow = onScanNow,
            onRequestPermission = onRequestPermission,
            onUpdateMinDuration = onUpdateMinDuration,
            onToggleExcludeVoiceNotes = onToggleExcludeVoiceNotes,
            onToggleFolder = onToggleFolder,
            onDismiss = onDismiss,
        )
        return
    }
    val isAkira = isAkiraTheme()
    val badge = if (localState.isScanning) {
        "Escaneando…"
    } else {
        "${localState.audioTracks.size} pistas"
    }

    HyprAdaptiveOptionPanel(
        title = "Carpetas",
        subtitle = "Filtra carpetas, notas de voz y audios cortos",
        badge = badge,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        if (!localState.hasAudioPermission) {
            HyprChip(
                text = "Conceder permiso de audio",
                selected = true,
                fillWidth = true,
                leadingIcon = if (isAkira) AkiraIcons.NavOffline else HyprIcons.Folder,
                onClick = onRequestPermission,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HyprChip(
                    text = if (localState.isScanning) "Escaneando…" else "Escanear carpetas",
                    selected = true,
                    fillWidth = true,
                    leadingIcon = if (localState.isScanning) null else if (isAkira) AkiraIcons.Refresh else HyprIcons.Refresh,
                    onClick = { if (!localState.isScanning) onScanNow() },
                    modifier = Modifier.weight(1f),
                )
                if (localState.isScanning) {
                    CircularProgressIndicator(
                        color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)
        Spacer(Modifier.height(2.dp))

        // Minimum duration filter ("omitir audios inferiores a X segundos")
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (isAkira) "OMITIR AUDIOS CORTOS" else "Omitir audios cortos",
                style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.titleSmall,
                color = if (isAkira) AkiraColors.Secondary else HyprColors.TextPrimary,
            )
            Text(
                text = if (settings.localMinDurationSec <= 0) {
                    "Mostrando audios de cualquier duración"
                } else {
                    "Omitiendo audios menores a ${settings.localMinDurationSec} s"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
            )
        }

        val durationOptions = listOf(
            0 to "Todos",
            15 to "15 s",
            30 to "30 s",
            45 to "45 s",
            60 to "60 s",
            90 to "90 s",
            120 to "2 min",
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
            verticalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            durationOptions.forEach { (sec, label) ->
                HyprChip(
                    text = label,
                    selected = settings.localMinDurationSec == sec,
                    onClick = { onUpdateMinDuration(sec) },
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)

        // Exclude WhatsApp voice notes & system sounds toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
                .clickable { onToggleExcludeVoiceNotes(!settings.localExcludeVoiceNotes) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Omitir notas de voz y tonos",
                    style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.titleSmall,
                    color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                )
                Text(
                    text = "Excluye WhatsApp Voice Notes, audios WA, grabaciones y tonos",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                )
            }
            HyprSwitch(
                checked = settings.localExcludeVoiceNotes,
                onCheckedChange = onToggleExcludeVoiceNotes,
            )
        }

        HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)
        Spacer(Modifier.height(2.dp))

        // Detected folders list with per-folder toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isAkira) "CARPETAS DETECTADAS (${localState.folders.size})" else "Carpetas detectadas (${localState.folders.size})",
                style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.titleSmall,
                color = if (isAkira) AkiraColors.Secondary else HyprColors.TextPrimary,
            )
            Text(
                text = if (isAkira) "${localState.folders.count { it.isEnabled }} ACTIVAS" else "${localState.folders.count { it.isEnabled }} activas",
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.Tertiary else HyprColors.TextSecondary,
            )
        }

        if (localState.folders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isAkira) {
                            Modifier.akiraCardSurface(
                                background = AkiraColors.SurfaceContainer,
                                borderColor = AkiraColors.OutlineVariant,
                            )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(HyprDimens.CardRadius))
                                .background(HyprColors.SurfaceGlass)
                        }
                    )
                    .padding(14.dp),
            ) {
                Text(
                    text = if (localState.hasAudioPermission) {
                        "No se encontraron carpetas con audio. Pulsa Escanear carpetas ahora."
                    } else {
                        "Concede permiso de almacenamiento de audio para explorar tus carpetas."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else 8.dp)) {
                localState.folders.forEach { folder ->
                    FolderToggleCard(
                        folder = folder,
                        onToggle = { enabled -> onToggleFolder(folder, enabled) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderToggleCard(
    folder: LocalFolderInfo,
    onToggle: (Boolean) -> Unit,
) {
    val isAkira = isAkiraTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isAkira) {
                    Modifier.akiraCardSurface(
                        background = if (folder.isEnabled) AkiraColors.SurfaceContainerHigh else AkiraColors.SurfaceContainer,
                        borderColor = if (folder.isEnabled) AkiraColors.Outline else AkiraColors.OutlineVariant,
                        leftAccentColor = if (folder.isEnabled) AkiraColors.Secondary else null,
                        leftAccentWidth = 2.dp,
                    )
                } else {
                    Modifier
                        .clip(RoundedCornerShape(HyprDimens.CardRadius))
                        .background(HyprColors.SurfaceGlass)
                }
            )
            .clickable { onToggle(!folder.isEnabled) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (isAkira) AkiraIcons.NavOffline else HyprIcons.Folder,
            contentDescription = null,
            tint = when {
                isAkira && folder.isEnabled -> AkiraColors.Secondary
                isAkira -> AkiraColors.OnSurfaceVariant
                folder.isEnabled -> HyprColors.BrandStart
                else -> HyprColors.TextSecondary
            },
            modifier = Modifier.size(18.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = folder.displayName,
                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.titleSmall,
                color = when {
                    isAkira && folder.isEnabled -> AkiraColors.OnSurface
                    isAkira -> AkiraColors.OnSurfaceVariant
                    folder.isEnabled -> HyprColors.TextPrimary
                    else -> HyprColors.TextSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = buildString {
                append(folder.path)
                append(" · ")
                append("${folder.eligibleCount}/${folder.totalCount}")
                if (folder.isAutoExcluded) append(" · Omitida por defecto")
            }
            Text(
                text = detail,
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HyprSwitch(
            checked = folder.isEnabled,
            onCheckedChange = onToggle,
        )
    }
}

/**
 * Adaptive sheet to save one or more tracks into an existing playlist or create a brand-new named playlist.
 */
@Composable
fun SaveToPlaylistSheet(
    itemsToSave: List<VideoItem>,
    playlists: List<LocalPlaylist>,
    isFullscreen: Boolean = false,
    onCreatePlaylist: (String, List<VideoItem>) -> Unit,
    onAddToExisting: (String, List<VideoItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    var newName by remember { mutableStateOf("") }
    val subtitle = when (itemsToSave.size) {
        0 -> "Crea una nueva playlist personalizada"
        1 -> itemsToSave.first().title
        else -> "${itemsToSave.size} pistas seleccionadas"
    }

    HyprAdaptiveOptionPanel(
        title = if (itemsToSave.isEmpty()) "Nueva playlist" else "Guardar en playlist",
        subtitle = subtitle,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        // Create new playlist row
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isAkira) "01 // CREAR NUEVA PLAYLIST" else "Crear nueva playlist",
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HyprInlineTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = if (isAkira) "EJ. GYM, FAVORITAS, VIAJE..." else "Ej. Gym, Favoritas, Viaje…",
                    onDone = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreatePlaylist(trimmed, itemsToSave)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                HyprChip(
                    text = "Crear",
                    selected = newName.isNotBlank(),
                    onClick = {
                        val trimmed = newName.trim().ifBlank { "Mi playlist ${playlists.size + 1}" }
                        onCreatePlaylist(trimmed, itemsToSave)
                    },
                )
            }
        }

        if (itemsToSave.isNotEmpty() && playlists.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isAkira) "02 // O AÑADIR A UNA PLAYLIST GUARDADA" else "O añadir a una playlist guardada",
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else 8.dp)) {
                playlists.forEach { pl ->
                    HyprChip(
                        text = "${pl.name} (${pl.items.size})",
                        selected = false,
                        fillWidth = true,
                        leadingIcon = if (isAkira) AkiraIcons.Plus else HyprIcons.PlaylistAdd,
                        onClick = { onAddToExisting(pl.id, itemsToSave) },
                    )
                }
            }
        }
    }
}

/**
 * Adaptive sheet to rename an existing playlist cleanly.
 */
@Composable
fun RenamePlaylistSheet(
    playlist: LocalPlaylist,
    isFullscreen: Boolean = false,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(playlist.id) { mutableStateOf(playlist.name) }

    HyprAdaptiveOptionPanel(
        title = "Renombrar playlist",
        subtitle = playlist.name,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        HyprInlineTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = "Nuevo nombre",
            onDone = {
                if (draft.isNotBlank()) onRename(draft.trim())
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            HyprChip(
                text = "Cancelar",
                selected = false,
                fillWidth = true,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            HyprChip(
                text = "Guardar",
                selected = true,
                fillWidth = true,
                onClick = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotEmpty()) onRename(trimmed)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Adaptive multi-select track picker to add scanned local songs or downloaded videos into a playlist.
 */
@Composable
fun AddTracksToPlaylistSheet(
    playlist: LocalPlaylist,
    availableAudio: List<VideoItem>,
    availableVideos: List<VideoItem>,
    isFullscreen: Boolean = false,
    onConfirmAdd: (List<VideoItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    val existingIds = remember(playlist.items) { playlist.items.mapTo(HashSet()) { it.videoId } }
    val allCandidates = remember(availableAudio, availableVideos, existingIds) {
        (availableAudio + availableVideos).filter { it.videoId !in existingIds }
    }
    var filterQuery by remember { mutableStateOf("") }
    val chosenIds = remember { mutableStateListOf<String>() }

    val filtered = remember(allCandidates, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            allCandidates
        } else {
            allCandidates.filter {
                it.title.lowercase(Locale.ROOT).contains(q) ||
                    it.channel.lowercase(Locale.ROOT).contains(q) ||
                    it.folderPath.lowercase(Locale.ROOT).contains(q)
            }
        }
    }

    HyprAdaptiveOptionPanel(
        title = "Añadir a ${playlist.name}",
        subtitle = if (chosenIds.isEmpty()) "Toca para seleccionar pistas" else "${chosenIds.size} seleccionadas",
        badge = if (chosenIds.isNotEmpty()) "+${chosenIds.size}" else null,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        HyprInlineTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            placeholder = if (isAkira) "FILTRAR CANCIONES O VIDEOS..." else "Filtrar canciones o videos…",
            onDone = {},
            modifier = Modifier.fillMaxWidth(),
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isAkira) {
                            Modifier.akiraCardSurface(
                                background = AkiraColors.SurfaceContainer,
                                borderColor = AkiraColors.OutlineVariant,
                            )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(HyprDimens.CardRadius))
                                .background(HyprColors.SurfaceGlass)
                        }
                    )
                    .padding(14.dp),
            ) {
                Text(
                    text = if (allCandidates.isEmpty()) {
                        "Todas tus pistas locales ya están en esta playlist."
                    } else {
                        "Sin coincidencias para \"$filterQuery\"."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else 8.dp),
            ) {
                items(filtered, key = { it.videoId }) { item ->
                    val checked = item.videoId in chosenIds
                    if (isAkira) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .akiraCardSurface(
                                    background = if (checked) AkiraColors.SurfaceContainerHigh else AkiraColors.SurfaceContainer,
                                    borderColor = if (checked) AkiraColors.Primary else AkiraColors.OutlineVariant,
                                    leftAccentColor = if (checked) AkiraColors.Primary else null,
                                    leftAccentWidth = 3.dp,
                                )
                                .clickable {
                                    if (checked) chosenIds.remove(item.videoId) else chosenIds.add(item.videoId)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .akiraCardSurface(
                                        background = if (checked) AkiraColors.Primary else AkiraColors.SurfaceContainerLow,
                                        borderColor = if (checked) AkiraColors.Primary else AkiraColors.Outline,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (checked) {
                                    Icon(
                                        imageVector = AkiraIcons.Check,
                                        contentDescription = null,
                                        tint = AkiraColors.OnPrimary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            AsyncImage(
                                model = item.normalizedThumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(AkiraColors.Background),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.title,
                                    style = AkiraTextStyles.BodyMd,
                                    color = if (checked) AkiraColors.OnSurface else AkiraColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOfNotNull(
                                        item.channel.takeIf { it.isNotBlank() },
                                        item.displayDuration.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = AkiraTextStyles.LabelSm,
                                    color = if (checked) AkiraColors.Secondary else AkiraColors.OnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                                .background(if (checked) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
                                .then(
                                    if (checked) {
                                        Modifier.border(
                                            1.dp,
                                            HyprBrushes.BrandHorizontal,
                                            RoundedCornerShape(HyprDimens.ThumbRadius),
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable {
                                    if (checked) chosenIds.remove(item.videoId) else chosenIds.add(item.videoId)
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (checked) HyprColors.ChipSelectedBg else HyprColors.Background)
                                    .border(
                                        width = 1.5.dp,
                                        brush = if (checked) HyprBrushes.BrandHorizontal else SolidColor(HyprColors.TextSecondary),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (checked) {
                                    Icon(
                                        imageVector = HyprIcons.Check,
                                        contentDescription = null,
                                        tint = HyprColors.TextWhite,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            AsyncImage(
                                model = item.normalizedThumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(HyprColors.Background),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = HyprColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOfNotNull(
                                        item.channel.takeIf { it.isNotBlank() },
                                        item.displayDuration.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HyprColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (chosenIds.isNotEmpty()) {
            val byId = remember(allCandidates) { allCandidates.associateBy { it.videoId } }
            if (isAkira) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(chamferSm)
                        .background(AkiraColors.Secondary)
                        .clickable {
                            val ordered = chosenIds.mapNotNull { byId[it] }
                            onConfirmAdd(ordered)
                        },
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AkiraIcons.Plus,
                        contentDescription = null,
                        tint = AkiraColors.OnSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "AÑADIR ${chosenIds.size} PISTAS",
                        style = AkiraTextStyles.LabelMd,
                        color = AkiraColors.OnSecondary,
                    )
                }
            } else {
                HyprChip(
                    text = "Añadir ${chosenIds.size} pistas",
                    selected = true,
                    fillWidth = true,
                    onClick = {
                        val ordered = chosenIds.mapNotNull { byId[it] }
                        onConfirmAdd(ordered)
                    },
                )
            }
        }
    }
}

/**
 * Adaptive Sort Filter panel for local music & videos:
 * - Portrait: 22dp bottom sheet (#1B1B22) / Akira sharp console panel
 * - Landscape / Wide: 260dp right side panel (#17171DF5)
 */
@Composable
fun LocalSortSheet(
    activeField: LocalSortField,
    activeDirection: LocalSortDirection,
    isFullscreen: Boolean = false,
    onSelectSort: (LocalSortField, LocalSortDirection) -> Unit,
    onDismiss: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    HyprAdaptiveOptionPanel(
        title = "Ordenar",
        subtitle = "${activeField.label} · ${activeField.directionLabel(activeDirection)}",
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrowPanel = maxWidth < 260.dp
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isAkira) "01 // DIRECCIÓN" else "Dirección",
                    style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
                )
                if (isNarrowPanel) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else 8.dp)) {
                        SortDirectionCompactRow(
                            title = "Ascendente",
                            hint = activeField.directionLabel(LocalSortDirection.ASC),
                            icon = HyprIcons.ArrowUp,
                            selected = activeDirection == LocalSortDirection.ASC,
                            onClick = { onSelectSort(activeField, LocalSortDirection.ASC) },
                        )
                        SortDirectionCompactRow(
                            title = "Descendente",
                            hint = activeField.directionLabel(LocalSortDirection.DESC),
                            icon = HyprIcons.ArrowDown,
                            selected = activeDirection == LocalSortDirection.DESC,
                            onClick = { onSelectSort(activeField, LocalSortDirection.DESC) },
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else HyprDimens.ChipGap),
                    ) {
                        SortDirectionOptionChip(
                            title = "Ascendente",
                            hint = activeField.directionLabel(LocalSortDirection.ASC),
                            icon = HyprIcons.ArrowUp,
                            selected = activeDirection == LocalSortDirection.ASC,
                            onClick = { onSelectSort(activeField, LocalSortDirection.ASC) },
                            modifier = Modifier.weight(1f),
                        )
                        SortDirectionOptionChip(
                            title = "Descendente",
                            hint = activeField.directionLabel(LocalSortDirection.DESC),
                            icon = HyprIcons.ArrowDown,
                            selected = activeDirection == LocalSortDirection.DESC,
                            onClick = { onSelectSort(activeField, LocalSortDirection.DESC) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)

                Text(
                    text = if (isAkira) "02 // ORDENAR POR" else "Ordenar por",
                    style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
                )

                Column(verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else 8.dp)) {
                    LocalSortField.entries.forEach { field ->
                        val selected = field == activeField
                        val label = when (field) {
                            LocalSortField.TITLE -> "Nombre (A–Z / Z–A)"
                            LocalSortField.ARTIST -> "Artista (A–Z / Z–A)"
                            else -> field.label
                        }
                        val onFieldClick = {
                            val nextDir = if (selected) {
                                activeDirection.toggle()
                            } else {
                                when (field) {
                                    LocalSortField.TITLE, LocalSortField.ARTIST -> LocalSortDirection.ASC
                                    LocalSortField.DATE_MODIFIED, LocalSortField.DATE_ADDED, LocalSortField.DURATION -> LocalSortDirection.DESC
                                }
                            }
                            onSelectSort(field, nextDir)
                        }
                        if (isAkira) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
                                    .akiraCardSurface(
                                        background = if (selected) AkiraColors.SurfaceContainerHigh else AkiraColors.SurfaceContainer,
                                        borderColor = if (selected) AkiraColors.Secondary else AkiraColors.OutlineVariant,
                                        leftAccentColor = if (selected) AkiraColors.Primary else null,
                                        leftAccentWidth = 3.dp,
                                    )
                                    .clickable(onClick = onFieldClick)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = label.uppercase(),
                                    style = AkiraTextStyles.LabelMd,
                                    color = if (selected) AkiraColors.OnSurface else AkiraColors.OnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    if (!isNarrowPanel) {
                                        Text(
                                            text = field.directionLabel(activeDirection).uppercase(),
                                            style = AkiraTextStyles.LabelSm,
                                            color = AkiraColors.Secondary,
                                            maxLines = 1,
                                        )
                                    }
                                    Icon(
                                        imageVector = AkiraIcons.Check,
                                        contentDescription = null,
                                        tint = AkiraColors.Secondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else {
                            val shape = RoundedCornerShape(HyprDimens.PillRadius)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
                                    .clip(shape)
                                    .background(if (selected) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
                                    .then(
                                        if (selected) {
                                            Modifier.border(HyprDimens.ChipSelectedBorder, HyprBrushes.BrandHorizontal, shape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable(onClick = onFieldClick)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HyprColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    if (!isNarrowPanel) {
                                        Text(
                                            text = field.directionLabel(activeDirection),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = HyprColors.BrandStart,
                                            maxLines = 1,
                                        )
                                    }
                                    Icon(
                                        imageVector = HyprIcons.Check,
                                        contentDescription = null,
                                        tint = HyprColors.BrandStart,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortDirectionCompactRow(
    title: String,
    hint: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    if (isAkira) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
                .akiraCardSurface(
                    background = if (selected) AkiraColors.SurfaceContainerHigh else AkiraColors.SurfaceContainer,
                    borderColor = if (selected) AkiraColors.Primary else AkiraColors.OutlineVariant,
                    leftAccentColor = if (selected) AkiraColors.Primary else null,
                    leftAccentWidth = 3.dp,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) AkiraColors.Secondary else AkiraColors.OnSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title.uppercase(),
                    style = AkiraTextStyles.LabelMd,
                    color = if (selected) AkiraColors.OnSurface else AkiraColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = hint.uppercase(),
                    style = AkiraTextStyles.LabelSm,
                    color = if (selected) AkiraColors.Secondary else AkiraColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }
    val shape = RoundedCornerShape(HyprDimens.CardRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
            .clip(shape)
            .background(if (selected) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
            .then(
                if (selected) {
                    Modifier.border(HyprDimens.ChipSelectedBorder, HyprBrushes.BrandHorizontal, shape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) HyprColors.BrandStart else HyprColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = HyprColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) HyprColors.BrandStart else HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SortDirectionOptionChip(
    title: String,
    hint: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    if (isAkira) {
        Column(
            modifier = modifier
                .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
                .akiraCardSurface(
                    background = if (selected) AkiraColors.SurfaceContainerHigh else AkiraColors.SurfaceContainer,
                    borderColor = if (selected) AkiraColors.Primary else AkiraColors.OutlineVariant,
                    leftAccentColor = if (selected) AkiraColors.Primary else null,
                    leftAccentWidth = 3.dp,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title.uppercase(),
                style = AkiraTextStyles.LabelMd,
                color = if (selected) AkiraColors.OnSurface else AkiraColors.OnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) AkiraColors.Secondary else AkiraColors.OnSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = hint.uppercase(),
                    style = AkiraTextStyles.LabelSm,
                    color = if (selected) AkiraColors.Secondary else AkiraColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }
    val shape = RoundedCornerShape(HyprDimens.CardRadius)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
            .clip(shape)
            .background(if (selected) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
            .then(
                if (selected) {
                    Modifier.border(HyprDimens.ChipSelectedBorder, HyprBrushes.BrandHorizontal, shape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = HyprColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) HyprColors.BrandStart else HyprColors.TextSecondary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) HyprColors.BrandStart else HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun HyprInlineTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val isVoid = isVoidTheme()
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
            .then(
                when {
                    isAkira -> Modifier.akiraCardSurface(
                        background = AkiraColors.SurfaceContainerLow,
                        borderColor = AkiraColors.Outline,
                    )
                    isVoid -> Modifier
                        .clip(VoidShapes.Lg)
                        .background(VoidColors.SurfaceContainer)
                        .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Lg)
                    else -> Modifier
                        .clip(RoundedCornerShape(HyprDimens.PillRadius))
                        .background(HyprColors.Background)
                }
            )
            .padding(horizontal = if (isAkira) 12.dp else 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = when {
                        isAkira -> AkiraTextStyles.LabelSm
                        isVoid -> VoidTextStyles.BodyMd
                        else -> MaterialTheme.typography.bodyMedium
                    },
                    color = when {
                        isAkira -> AkiraColors.OnSurfaceVariant
                        isVoid -> VoidColors.OnSurfaceVariant
                        else -> HyprColors.TextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = when {
                    isAkira -> AkiraTextStyles.BodyMd.copy(color = AkiraColors.OnSurface)
                    isVoid -> VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface)
                    else -> MaterialTheme.typography.bodyMedium.copy(color = HyprColors.TextPrimary)
                },
                cursorBrush = SolidColor(
                    when {
                        isAkira -> AkiraColors.Secondary
                        isVoid -> VoidColors.Primary
                        else -> HyprColors.BrandStart
                    }
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        isAkira -> AkiraIcons.Close
                        isVoid -> VoidIcons.Close
                        else -> HyprIcons.Close
                    },
                    contentDescription = "Limpiar",
                    tint = when {
                        isAkira -> AkiraColors.OnSurfaceVariant
                        isVoid -> VoidColors.OnSurfaceVariant
                        else -> HyprColors.TextSecondary
                    },
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
