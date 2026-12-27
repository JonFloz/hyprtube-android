package dev.jon.hyprtube.ui.library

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.ui.components.AkiraScreenTitleStrip
import dev.jon.hyprtube.ui.components.AkiraTopBrandHeader
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprVideoRow
import dev.jon.hyprtube.ui.components.fadingHorizontalEdge
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.formatTwoDigits
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape

/**
 * Streamlined Biblioteca screen:
 * - Favoritos (unchanged full access)
 * - Historial (strictly max 25 items in DB)
 * - Relacionados (15-item tracked recommendations synced with Explore + live related)
 */
@Composable
fun LibraryScreen(
    related: List<VideoItem>,
    relatedSubtitle: String = "",
    favorites: List<VideoItem>,
    history: List<VideoItem>,
    onlinePlaylists: List<OnlinePlaylist> = emptyList(),
    favoriteIds: Set<String>,
    currentPlayingId: String?,
    onPlayItem: (VideoItem) -> Unit,
    onPlayAllFavorites: (Boolean) -> Unit,
    onEnqueueAllRelated: () -> Unit,
    onRefreshRelated: () -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    onClearHistory: () -> Unit,
    onOpenImportOnline: () -> Unit = {},
    onPlayOnlinePlaylist: (OnlinePlaylist, Int, Boolean) -> Unit = { _, _, _ -> },
    onConvertOnlineToOffline: (OnlinePlaylist) -> Unit = {},
    onRenameOnlinePlaylist: (OnlinePlaylist) -> Unit = {},
    onDeleteOnlinePlaylist: (OnlinePlaylist) -> Unit = {},
    onRemoveOnlineTrack: (String, String) -> Unit = { _, _ -> },
    onChooseOnlineManualMatch: (OnlinePlaylistTrack) -> Unit = {},
    onEnsureOnlinePlaylistMetadata: (OnlinePlaylist) -> Unit = {},
    initialTabOverride: Int? = null,
    onInitialTabConsumed: () -> Unit = {},
    localPlaylists: List<LocalPlaylist> = emptyList(),
    onOpenCreatePlaylist: () -> Unit = {},
    onConvertLocalToOnline: (LocalPlaylist) -> Unit = {},
    onOpenLocalPlaylistInOffline: (String) -> Unit = {},
    onOpenQueue: (() -> Unit)? = null,
    bottomInsetPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (isVoidTheme()) {
        VoidLibraryScreen(
            related = related,
            relatedSubtitle = relatedSubtitle,
            favorites = favorites,
            history = history,
            onlinePlaylists = onlinePlaylists,
            localPlaylists = localPlaylists,
            favoriteIds = favoriteIds,
            currentPlayingId = currentPlayingId,
            onPlayItem = onPlayItem,
            onPlayAllFavorites = onPlayAllFavorites,
            onEnqueueAllRelated = onEnqueueAllRelated,
            onRefreshRelated = onRefreshRelated,
            onPlayNext = onPlayNext,
            onEnqueue = onEnqueue,
            onToggleFavorite = onToggleFavorite,
            onDownload = onDownload,
            onShare = onShare,
            onClearHistory = onClearHistory,
            onOpenImportOnline = onOpenImportOnline,
            onOpenCreatePlaylist = onOpenCreatePlaylist,
            onPlayOnlinePlaylist = onPlayOnlinePlaylist,
            onConvertOnlineToOffline = onConvertOnlineToOffline,
            onConvertLocalToOnline = onConvertLocalToOnline,
            onOpenLocalPlaylistInOffline = onOpenLocalPlaylistInOffline,
            onRenameOnlinePlaylist = onRenameOnlinePlaylist,
            onDeleteOnlinePlaylist = onDeleteOnlinePlaylist,
            onRemoveOnlineTrack = onRemoveOnlineTrack,
            onChooseOnlineManualMatch = onChooseOnlineManualMatch,
            onEnsureOnlinePlaylistMetadata = onEnsureOnlinePlaylistMetadata,
            initialTabOverride = initialTabOverride,
            onInitialTabConsumed = onInitialTabConsumed,
            onOpenQueue = onOpenQueue,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }
    val isAkira = isAkiraTheme()
    val layout = LocalHyprLayout.current
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(initialTabOverride) {
        if (initialTabOverride != null) {
            selectedTab = initialTabOverride.coerceIn(0, 3)
            onInitialTabConsumed()
        }
    }
    val safeTab = selectedTab.coerceIn(0, 3)
    val cappedHistory = history.take(25)
    val tabs = listOf(
        "Favoritos",
        if (isAkira) "Historial" else "Historial (${cappedHistory.size})",
        "Relacionados",
        if (onlinePlaylists.isNotEmpty()) "Playlists (${onlinePlaylists.size})" else "Playlists",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isAkira) Modifier else Modifier.padding(top = 12.dp)),
        verticalArrangement = Arrangement.spacedBy(if (isAkira) 10.dp else HyprDimens.SectionGap),
    ) {
        if (isAkira) {
            if (!layout.useNavRail) {
                AkiraTopBrandHeader(onOpenQueue = onOpenQueue)
            }
            AkiraScreenTitleStrip(
                title = "BIBLIOTECA",
                telemetry = "GUARDADOS · ${formatTwoDigits(favorites.size)}·${formatTwoDigits(cappedHistory.size)}·${formatTwoDigits(related.size)}",
                accentColor = AkiraColors.Primary,
                telemetryColor = AkiraColors.Tertiary,
                modifier = Modifier.padding(horizontal = HyprDimens.ScreenMarginH, vertical = 2.dp),
            )
        } else {
            Text(
                text = "Biblioteca",
                style = MaterialTheme.typography.headlineSmall,
                color = HyprColors.TextPrimary,
                modifier = Modifier.padding(horizontal = HyprDimens.ScreenMarginH),
            )
        }

        val tabsRowState = rememberLazyListState()
        androidx.compose.runtime.LaunchedEffect(safeTab) {
            tabsRowState.animateScrollToItem(safeTab)
        }
        val tabsScrollable by remember(tabsRowState) {
            derivedStateOf { tabsRowState.canScrollBackward || tabsRowState.canScrollForward }
        }
        val fadeInset = 8.dp
        val outerMargin = (HyprDimens.ScreenMarginH - fadeInset).coerceAtLeast(0.dp)
        LazyRow(
            state = tabsRowState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isAkira) 0.dp else outerMargin)
                .then(
                    if (isAkira) Modifier
                    else Modifier.fadingHorizontalEdge(enabled = tabsScrollable, edgeWidth = 12.dp)
                ),
            contentPadding = PaddingValues(horizontal = if (isAkira) HyprDimens.ScreenMarginH else fadeInset),
            horizontalArrangement = Arrangement.spacedBy(if (isAkira) 4.dp else HyprDimens.ChipGap),
        ) {
            itemsIndexed(tabs) { idx, label ->
                HyprChip(
                    text = label,
                    selected = idx == safeTab,
                    onClick = { selectedTab = idx },
                )
            }
        }

        when (safeTab) {
            // 0: Favoritos
            0 -> {
                val playableFavs = favorites.filter { !it.isPlaylist }
                if (playableFavs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HyprDimens.ScreenMarginH),
                        horizontalArrangement = Arrangement.spacedBy(if (isAkira) 8.dp else HyprDimens.ChipGap),
                    ) {
                        if (isAkira) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(chamferSm)
                                    .background(AkiraColors.Primary)
                                    .clickable { onPlayAllFavorites(false) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(AkiraIcons.Play, contentDescription = null, tint = AkiraColors.OnPrimary, modifier = Modifier.size(16.dp))
                                Text("REPRODUCIR TODO", style = AkiraTextStyles.LabelMd, color = AkiraColors.OnPrimary)
                            }
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(chamferSm)
                                    .background(AkiraColors.SurfaceContainer)
                                    .border(1.dp, AkiraColors.Secondary, chamferSm)
                                    .clickable { onPlayAllFavorites(true) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(AkiraIcons.Shuffle, contentDescription = null, tint = AkiraColors.Secondary, modifier = Modifier.size(16.dp))
                                Text("ALEATORIO", style = AkiraTextStyles.LabelMd, color = AkiraColors.Secondary)
                            }
                        } else {
                            HyprChip(
                                text = "Reproducir todo",
                                selected = false,
                                onClick = { onPlayAllFavorites(false) },
                            )
                            HyprChip(
                                text = "Aleatorio",
                                selected = false,
                                onClick = { onPlayAllFavorites(true) },
                            )
                        }
                    }
                }
                if (favorites.isEmpty()) {
                    EmptyLibraryState(
                        title = "Sin favoritos",
                        subtitle = "Marca videos o playlists como favoritos para acceso rápido.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = HyprDimens.ScreenMarginH,
                            end = HyprDimens.ScreenMarginH,
                            bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else HyprDimens.SectionGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(favorites, key = { _, it -> it.videoId }, contentType = { _, _ -> "lib_fav" }) { idx, item ->
                            HyprVideoRow(
                                item = item,
                                isFavorite = true,
                                isCurrentlyPlaying = item.videoId == currentPlayingId,
                                rowIndex = if (isAkira) idx else null,
                                showHeartAction = isAkira,
                                onClick = { onPlayItem(item) },
                                onPlayNext = { onPlayNext(item) },
                                onEnqueue = { onEnqueue(item) },
                                onToggleFavorite = { onToggleFavorite(item) },
                                onDownload = { onDownload(item) },
                                onShare = { onShare(item) },
                            )
                        }
                    }
                }
            }

            // 1: Historial (max 25)
            1 -> {
                if (cappedHistory.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HyprDimens.ScreenMarginH),
                        horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                    ) {
                        HyprChip(
                            text = "Limpiar historial",
                            selected = false,
                            onClick = onClearHistory,
                        )
                    }
                }
                if (cappedHistory.isEmpty()) {
                    EmptyLibraryState(
                        title = "Historial vacío",
                        subtitle = "Tus últimos 25 videos y canciones reproducidos aparecerán aquí.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = HyprDimens.ScreenMarginH,
                            end = HyprDimens.ScreenMarginH,
                            bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else HyprDimens.SectionGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(cappedHistory, key = { _, it -> it.videoId }, contentType = { _, _ -> "lib_hist" }) { idx, item ->
                            val frac = if (item.effectiveDurationSec > 0 && item.lastPositionSec > 5.0) {
                                (item.lastPositionSec / item.effectiveDurationSec.toDouble()).toFloat().coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            HyprVideoRow(
                                item = item,
                                isFavorite = item.videoId in favoriteIds,
                                isCurrentlyPlaying = item.videoId == currentPlayingId,
                                progressFraction = frac,
                                rowIndex = if (isAkira) idx else null,
                                onClick = { onPlayItem(item) },
                                onPlayNext = { onPlayNext(item) },
                                onEnqueue = { onEnqueue(item) },
                                onToggleFavorite = { onToggleFavorite(item) },
                                onDownload = { onDownload(item) },
                                onShare = { onShare(item) },
                            )
                        }
                    }
                }
            }

            // 2: Relacionados (tracked 15-item recommendations + live related)
            2 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HyprDimens.ScreenMarginH),
                    horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (related.isNotEmpty()) {
                        HyprChip(
                            text = "Encolar todos (${related.size})",
                            selected = false,
                            onClick = onEnqueueAllRelated,
                        )
                    }
                    HyprChip(
                        text = "Actualizar",
                        selected = false,
                        leadingIcon = if (isAkira) AkiraIcons.Refresh else HyprIcons.Refresh,
                        onClick = onRefreshRelated,
                    )
                }
                if (relatedSubtitle.isNotBlank() && related.isNotEmpty()) {
                    Text(
                        text = if (isAkira) relatedSubtitle.uppercase() else relatedSubtitle,
                        style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                        color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = HyprDimens.ScreenMarginH),
                    )
                }
                if (related.isEmpty()) {
                    EmptyLibraryState(
                        title = "Sin relacionados aún",
                        subtitle = "Busca o reproduce contenido para ver recomendaciones relacionadas.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = HyprDimens.ScreenMarginH,
                            end = HyprDimens.ScreenMarginH,
                            bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else HyprDimens.SectionGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(related, key = { _, it -> "lib_rel_${it.videoId}" }, contentType = { _, _ -> "lib_rel" }) { idx, item ->
                            HyprVideoRow(
                                item = item,
                                isFavorite = item.videoId in favoriteIds,
                                isCurrentlyPlaying = item.videoId == currentPlayingId,
                                showDurationInMeta = true,
                                rowIndex = if (isAkira) idx else null,
                                onClick = { onPlayItem(item) },
                                onPlayNext = { onPlayNext(item) },
                                onEnqueue = { onEnqueue(item) },
                                onToggleFavorite = { onToggleFavorite(item) },
                                onDownload = { onDownload(item) },
                                onShare = { onShare(item) },
                            )
                        }
                    }
                }
            }

            // 3: Playlists Online (Spotify playlists/albums, CSV, streaming playlists)
            else -> {
                OnlinePlaylistsSection(
                    playlists = onlinePlaylists,
                    currentPlayingId = currentPlayingId,
                    onOpenImport = onOpenImportOnline,
                    onPlayPlaylist = onPlayOnlinePlaylist,
                    onConvertToOffline = onConvertOnlineToOffline,
                    onRenamePlaylist = onRenameOnlinePlaylist,
                    onDeletePlaylist = onDeleteOnlinePlaylist,
                    onRemoveTrack = onRemoveOnlineTrack,
                    onChooseManualMatch = onChooseOnlineManualMatch,
                    onEnsurePlaylistMetadataResolved = onEnsureOnlinePlaylistMetadata,
                    bottomInsetPadding = bottomInsetPadding,
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(title: String, subtitle: String) {
    val isAkira = isAkiraTheme()
    val shape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.CardRadius)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = HyprDimens.ScreenMarginH),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .clip(shape)
                .background(if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SurfaceGlass)
                .then(if (isAkira) Modifier.border(1.dp, AkiraColors.OutlineVariant, shape) else Modifier)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (isAkira) title.uppercase() else title,
                style = if (isAkira) AkiraTextStyles.HeadlineSm else MaterialTheme.typography.titleMedium,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
            )
        }
    }
}
