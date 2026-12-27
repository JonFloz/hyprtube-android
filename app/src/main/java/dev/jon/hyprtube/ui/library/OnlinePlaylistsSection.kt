package dev.jon.hyprtube.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprThumbBucket
import dev.jon.hyprtube.ui.components.HyprThumbImage
import dev.jon.hyprtube.ui.components.fadingHorizontalEdge
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape

/**
 * Online Playlists tab inside Biblioteca (`LibraryScreen`), allowing streaming playback of
 * Spotify playlists/albums, CSV imports, and converted playlists without mandatory downloads.
 */
@Composable
fun OnlinePlaylistsSection(
    playlists: List<OnlinePlaylist>,
    currentPlayingId: String?,
    onOpenImport: () -> Unit,
    onPlayPlaylist: (OnlinePlaylist, Int, Boolean) -> Unit,
    onConvertToOffline: (OnlinePlaylist) -> Unit,
    onRenamePlaylist: (OnlinePlaylist) -> Unit,
    onDeletePlaylist: (OnlinePlaylist) -> Unit,
    onRemoveTrack: (playlistId: String, trackId: String) -> Unit,
    onChooseManualMatch: (OnlinePlaylistTrack) -> Unit,
    onEnsurePlaylistMetadataResolved: (OnlinePlaylist) -> Unit = {},
    bottomInsetPadding: PaddingValues,
) {
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    val activePlaylist = remember(playlists, selectedPlaylistId) {
        selectedPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
    }

    if (activePlaylist != null) {
        androidx.compose.runtime.LaunchedEffect(activePlaylist.id) {
            onEnsurePlaylistMetadataResolved(activePlaylist)
        }
        OnlinePlaylistDetailPane(
            playlist = activePlaylist,
            currentPlayingId = currentPlayingId,
            onBack = { selectedPlaylistId = null },
            onPlayAt = { idx, shuffle -> onPlayPlaylist(activePlaylist, idx, shuffle) },
            onConvertToOffline = { onConvertToOffline(activePlaylist) },
            onRename = { onRenamePlaylist(activePlaylist) },
            onDelete = {
                onDeletePlaylist(activePlaylist)
                selectedPlaylistId = null
            },
            onRemoveTrack = { trackId -> onRemoveTrack(activePlaylist.id, trackId) },
            onChooseManualMatch = onChooseManualMatch,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(HyprDimens.SectionGap),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyprDimens.ScreenMarginH),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            HyprChip(
                text = "Importar Spotify / CSV",
                selected = true,
                leadingIcon = HyprIcons.Plus,
                onClick = onOpenImport,
            )
        }

        if (playlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = HyprDimens.ScreenMarginH),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(HyprDimens.CardRadius))
                        .background(HyprColors.SurfaceGlass)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Sin playlists online",
                        style = MaterialTheme.typography.titleMedium,
                        color = HyprColors.TextPrimary,
                    )
                    Text(
                        text = "Importa playlists o álbumes de Spotify o CSV para escucharlos con internet, o pásalos a Offline cuando quieras descargarlos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HyprColors.TextSecondary,
                    )
                    HyprChip(
                        text = "Importar ahora",
                        selected = true,
                        leadingIcon = HyprIcons.Plus,
                        onClick = onOpenImport,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = HyprDimens.ScreenMarginH,
                    end = HyprDimens.ScreenMarginH,
                    bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(playlists, key = { it.id }, contentType = { "online_pl_card" }) { pl ->
                    OnlinePlaylistCard(
                        playlist = pl,
                        onClick = { selectedPlaylistId = pl.id },
                        onPlay = { if (pl.items.isNotEmpty()) onPlayPlaylist(pl, 0, false) },
                        onShuffle = { if (pl.items.isNotEmpty()) onPlayPlaylist(pl, 0, true) },
                        onConvertToOffline = { onConvertToOffline(pl) },
                        onRename = { onRenamePlaylist(pl) },
                        onDelete = { onDeletePlaylist(pl) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlinePlaylistCard(
    playlist: OnlinePlaylist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onConvertToOffline: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isAkira = isAkiraTheme()
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    val cardShape = if (isAkira) chamferSm else RoundedCornerShape(HyprDimens.CardRadius)
    val cover = playlist.coverUrl.ifBlank {
        playlist.items.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SurfaceGlass)
            .then(
                if (isAkira) Modifier
                    .border(1.dp, AkiraColors.OutlineVariant, cardShape)
                    .akiraLeftAccent(AkiraColors.Secondary, 3.dp)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(HyprColors.SheetBg),
            contentAlignment = Alignment.Center,
        ) {
            if (cover.isNotBlank()) {
                HyprThumbImage(
                    url = cover,
                    contentDescription = playlist.name,
                    bucket = HyprThumbBucket.LIST,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = HyprIcons.QueueMusic,
                    contentDescription = null,
                    tint = HyprColors.BrandStart,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = HyprColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val durStr = if (playlist.totalDurationSec > 0) {
                " · ${YouTubeUrlParser.formatDuration(playlist.totalDurationSec)}"
            } else {
                ""
            }
            Text(
                text = "${playlist.sourceBadgeLabel} · ${playlist.items.size} pistas$durStr",
                style = MaterialTheme.typography.bodySmall,
                color = HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (playlist.items.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(HyprColors.SheetBg)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HyprIcons.Play,
                    contentDescription = "Reproducir playlist online",
                    tint = HyprColors.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Box {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 34.dp, minHeight = HyprDimens.MinTouchTarget)
                    .clip(CircleShape)
                    .clickable { menuExpanded = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HyprIcons.MoreVert,
                    contentDescription = "Opciones",
                    tint = HyprColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (menuExpanded) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = HyprColors.SheetBg,
                border = BorderStroke(1.dp, HyprColors.SubtleDivider),
            ) {
                if (playlist.items.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Reproducir todo", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onPlay() },
                    )
                    DropdownMenuItem(
                        text = { Text("Aleatorio", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onShuffle() },
                    )
                }
                if (BuildConfig.ENABLE_DOWNLOADS && playlist.items.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Pasar a Offline (Descargar)", color = HyprColors.BrandStart) },
                        onClick = { menuExpanded = false; onConvertToOffline() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Renombrar", color = HyprColors.TextPrimary) },
                    onClick = { menuExpanded = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text("Eliminar playlist", color = HyprColors.Error) },
                    onClick = { menuExpanded = false; onDelete() },
                )
            }
            }
        }
    }
}

@Composable
private fun OnlinePlaylistDetailPane(
    playlist: OnlinePlaylist,
    currentPlayingId: String?,
    onBack: () -> Unit,
    onPlayAt: (Int, Boolean) -> Unit,
    onConvertToOffline: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (String) -> Unit,
    onChooseManualMatch: (OnlinePlaylistTrack) -> Unit,
    bottomInsetPadding: PaddingValues,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyprDimens.ScreenMarginH),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(HyprColors.SurfaceGlass)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HyprIcons.ArrowBack,
                    contentDescription = "Volver",
                    tint = HyprColors.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = HyprColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val resolvedCount = playlist.items.count { it.isResolved }
                val durStr = if (playlist.totalDurationSec > 0) {
                    " · ${YouTubeUrlParser.formatDuration(playlist.totalDurationSec)}"
                } else {
                    ""
                }
                Text(
                    text = "${playlist.sourceBadgeLabel} · ${playlist.items.size} pistas$durStr" +
                        if (resolvedCount in 1 until playlist.items.size) " · cargando carátulas ($resolvedCount/${playlist.items.size})" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                )
            }
        }

        val actionsRowState = rememberLazyListState()
        val scrollable by remember(actionsRowState) {
            derivedStateOf { actionsRowState.canScrollBackward || actionsRowState.canScrollForward }
        }
        val fadeInset = 8.dp
        val outerMargin = (HyprDimens.ScreenMarginH - fadeInset).coerceAtLeast(0.dp)
        LazyRow(
            state = actionsRowState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = outerMargin)
                .fadingHorizontalEdge(enabled = scrollable, edgeWidth = 12.dp),
            contentPadding = PaddingValues(horizontal = fadeInset),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            if (playlist.items.isNotEmpty()) {
                item(key = "opl_play") {
                    HyprChip(
                        text = "Reproducir",
                        selected = true,
                        leadingIcon = HyprIcons.Play,
                        onClick = { onPlayAt(0, false) },
                    )
                }
                item(key = "opl_shuffle") {
                    HyprChip(
                        text = "Aleatorio",
                        selected = false,
                        leadingIcon = HyprIcons.Shuffle,
                        onClick = { onPlayAt(0, true) },
                    )
                }
            }
            if (BuildConfig.ENABLE_DOWNLOADS && playlist.items.isNotEmpty()) {
                item(key = "opl_offline") {
                    HyprChip(
                        text = "Pasar a Offline",
                        selected = false,
                        leadingIcon = HyprIcons.Download,
                        onClick = onConvertToOffline,
                    )
                }
            }
            item(key = "opl_rename") {
                HyprChip(text = "Renombrar", selected = false, onClick = onRename)
            }
            item(key = "opl_delete") {
                HyprChip(text = "Eliminar", selected = false, onClick = onDelete)
            }
        }

        if (playlist.isTruncated) {
            Text(
                text = "Mostrando las primeras ${playlist.items.size} pistas (límite del enlace público).",
                style = MaterialTheme.typography.labelSmall,
                color = HyprColors.BrandEnd,
                modifier = Modifier.padding(horizontal = HyprDimens.ScreenMarginH),
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(
                start = HyprDimens.ScreenMarginH,
                end = HyprDimens.ScreenMarginH,
                bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            itemsIndexed(playlist.items, key = { _, t -> t.id }, contentType = { _, _ -> "online_pl_track" }) { idx, track ->
                var trackMenu by remember { mutableStateOf(false) }
                val isPlaying = currentPlayingId != null &&
                    (currentPlayingId == track.resolvedVideoId || currentPlayingId == "sp_${track.id}")

                val isAkiraRow = isAkiraTheme()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (isAkiraRow) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.ThumbRadius))
                        .background(
                            when {
                                isAkiraRow && isPlaying -> AkiraColors.SurfaceContainerHigh
                                isAkiraRow -> AkiraColors.SurfaceContainer
                                isPlaying -> HyprColors.ChipSelectedBg
                                else -> HyprColors.SurfaceGlass
                            }
                        )
                        .then(
                            if (isAkiraRow) Modifier
                                .border(1.dp, if (isPlaying) AkiraColors.Secondary else AkiraColors.OutlineVariant, AkiraShapes.Sm)
                                .akiraLeftAccent(AkiraColors.rowAccent(idx), 2.dp)
                            else Modifier
                        )
                        .clickable { onPlayAt(idx, false) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val thumbUrl = track.thumbnailUrl.ifBlank {
                        if (playlist.source == "spotify_album") playlist.coverUrl else ""
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(HyprColors.SheetBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (thumbUrl.isNotBlank()) {
                            HyprThumbImage(
                                url = thumbUrl,
                                contentDescription = null,
                                bucket = HyprThumbBucket.LIST,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = HyprIcons.MusicNote,
                                contentDescription = null,
                                tint = if (track.matchFailed) HyprColors.Error else HyprColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isPlaying) HyprColors.BrandStart else HyprColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = if (track.matchFailed) {
                            track.matchError.ifBlank { "Error al buscar audio · elige versión" }
                        } else {
                            listOfNotNull(
                                track.artists.takeIf { it.isNotBlank() },
                                track.durationSec.takeIf { it > 0 }?.let { YouTubeUrlParser.formatDuration(it) },
                            ).joinToString(" · ")
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (track.matchFailed) HyprColors.Error else HyprColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { trackMenu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = HyprIcons.MoreVert,
                                contentDescription = "Opciones de pista",
                                tint = HyprColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (trackMenu) {
                        DropdownMenu(
                            expanded = trackMenu,
                            onDismissRequest = { trackMenu = false },
                            containerColor = HyprColors.SheetBg,
                            border = BorderStroke(1.dp, HyprColors.SubtleDivider),
                        ) {
                            DropdownMenuItem(
                                text = { Text("Reproducir ahora", color = HyprColors.TextPrimary) },
                                onClick = { trackMenu = false; onPlayAt(idx, false) },
                            )
                            DropdownMenuItem(
                                text = { Text("Elegir versión manualmente", color = HyprColors.BrandStart) },
                                onClick = { trackMenu = false; onChooseManualMatch(track) },
                            )
                            DropdownMenuItem(
                                text = { Text("Quitar de la playlist", color = HyprColors.Error) },
                                onClick = { trackMenu = false; onRemoveTrack(track.id) },
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}
