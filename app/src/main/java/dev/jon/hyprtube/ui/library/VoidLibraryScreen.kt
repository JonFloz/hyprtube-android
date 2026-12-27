package dev.jon.hyprtube.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.HyprThumbBucket
import dev.jon.hyprtube.ui.components.HyprThumbImage
import dev.jon.hyprtube.ui.components.HyprVideoRow
import dev.jon.hyprtube.ui.components.VoidCircleIconButton
import dev.jon.hyprtube.ui.components.VoidEditorialHeader
import dev.jon.hyprtube.ui.components.VoidMoreDotsIcon
import dev.jon.hyprtube.ui.components.VoidPillButton
import dev.jon.hyprtube.ui.components.VoidSegmentedBar
import dev.jon.hyprtube.ui.components.voidGroupedRowSurface
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles

private val VoidLibTitleStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface)
private val VoidLibMetaXsStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.OnSurfaceVariant)
private val VoidLibMetaSmStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.OnSurfaceVariant)
private val VoidLibMetaErrorStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.Error)

/**
 * Exact Jetpack Compose translation of `hyprtube_biblioteca_bento/code.html`:
 * - Editorial Header (`HYPRTUBE • COLECCIÓN` / `"Biblioteca"`) + `+ Nueva` pill + Queue circle
 * - Smooth native-scroll Bento Hero inside unified LazyColumn (GPU parallax/fade, zero jitter/bounce)
 * - Sticky 4-segment pill switcher (`Playlists | Favs | Historial | Relac.`)
 * - Virtualized tonal lists with Online<->Offline conversion pills, full Online Playlist Detail view,
 *   Favorites, History, and Related recommendations!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoidLibraryScreen(
    related: List<VideoItem>,
    relatedSubtitle: String,
    favorites: List<VideoItem>,
    history: List<VideoItem>,
    onlinePlaylists: List<OnlinePlaylist>,
    localPlaylists: List<LocalPlaylist>,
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
    onOpenImportOnline: () -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onPlayOnlinePlaylist: (OnlinePlaylist, Int, Boolean) -> Unit,
    onConvertOnlineToOffline: (OnlinePlaylist) -> Unit,
    onConvertLocalToOnline: (LocalPlaylist) -> Unit,
    onOpenLocalPlaylistInOffline: (String) -> Unit,
    onRenameOnlinePlaylist: (OnlinePlaylist) -> Unit,
    onDeleteOnlinePlaylist: (OnlinePlaylist) -> Unit,
    onRemoveOnlineTrack: (String, String) -> Unit,
    onChooseOnlineManualMatch: (OnlinePlaylistTrack) -> Unit,
    onEnsureOnlinePlaylistMetadata: (OnlinePlaylist) -> Unit,
    initialTabOverride: Int?,
    onInitialTabConsumed: () -> Unit,
    onOpenQueue: (() -> Unit)?,
    bottomInsetPadding: PaddingValues,
) {
    // 0 = Playlists (Online + Local with convert pills), 1 = Favs, 2 = Historial, 3 = Relac.
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activeOnlinePlaylistId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(initialTabOverride) {
        if (initialTabOverride != null) {
            selectedTab = when (initialTabOverride) {
                3 -> 0 // Online playlists -> Playlists tab
                0 -> 1 // Favorites -> Favs tab
                1 -> 2 // History -> Historial tab
                2 -> 3 // Related -> Relac. tab
                else -> 0
            }
            onInitialTabConsumed()
        }
    }

    val activeOnlinePlaylist = remember(onlinePlaylists, activeOnlinePlaylistId) {
        activeOnlinePlaylistId?.let { id -> onlinePlaylists.firstOrNull { it.id == id } }
    }

    if (activeOnlinePlaylist != null) {
        LaunchedEffect(activeOnlinePlaylist.id) {
            onEnsureOnlinePlaylistMetadata(activeOnlinePlaylist)
        }
        VoidOnlinePlaylistDetail(
            playlist = activeOnlinePlaylist,
            currentPlayingId = currentPlayingId,
            onBack = { activeOnlinePlaylistId = null },
            onPlayAt = { idx, shuffle -> onPlayOnlinePlaylist(activeOnlinePlaylist, idx, shuffle) },
            onConvertToOffline = { onConvertOnlineToOffline(activeOnlinePlaylist) },
            onRename = { onRenameOnlinePlaylist(activeOnlinePlaylist) },
            onDelete = {
                onDeleteOnlinePlaylist(activeOnlinePlaylist)
                activeOnlinePlaylistId = null
            },
            onRemoveTrack = { trackId -> onRemoveOnlineTrack(activeOnlinePlaylist.id, trackId) },
            onChooseManualMatch = onChooseOnlineManualMatch,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val heroTotalDp = 190.dp // 176dp hero + 14dp gap
    val tabsTotalDp = 96.dp
    val heroHeightPx = remember(density) { with(density) { heroTotalDp.toPx() } }
    val heroCollapsePx by remember(listState, heroHeightPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, heroHeightPx)
            } else {
                heroHeightPx
            }
        }
    }

    val cappedHistory = remember(history) { history.take(25) }
    val totalPlaylistsCount = onlinePlaylists.size + localPlaylists.size

    // Keep hero collapsed cleanly when switching tabs while scrolled down
    LaunchedEffect(selectedTab) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > heroHeightPx.roundToInt()) {
            listState.scrollToItem(0, heroHeightPx.roundToInt())
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Editorial Header
        VoidEditorialHeader(
            tag = "COLECCIÓN",
            dotColor = VoidColors.Secondary,
            title = "Biblioteca",
        ) {
            VoidPillButton(
                text = "Nueva",
                leadingIcon = VoidIcons.Plus,
                primary = true,
                onClick = onOpenCreatePlaylist,
            )
            if (onOpenQueue != null) {
                VoidCircleIconButton(
                    icon = VoidIcons.Queue,
                    contentDescription = "Cola de reproducción",
                    onClick = onOpenQueue,
                )
            }
        }

        // Zero-stickyHeader 60fps Collapsing Header + Pure Virtualized LazyColumn
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = bottomInsetPadding.calculateBottomPadding() + 20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "void_lib_header_spacer", contentType = "spacer") {
                    Spacer(Modifier.height(heroTotalDp + tabsTotalDp))
                }

                // Virtualized Tab Body
                when (selectedTab) {
                    // 0: Playlists (Online + Local virtualized unified tonal list)
                    0 -> {
                        if (onlinePlaylists.isEmpty() && localPlaylists.isEmpty()) {
                            item(key = "void_lib_pl_empty", contentType = "empty") {
                                VoidLibraryEmptyCard(
                                    title = "Sin playlists todavía",
                                    subtitle = "Importa una playlist de Spotify o archivo CSV, o crea una lista local desde tus archivos.",
                                    actionText = "Importar Spotify / CSV",
                                    onAction = onOpenImportOnline,
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = onlinePlaylists,
                                key = { _, opl -> "void_opl_${opl.id}" },
                                contentType = { _, _ -> "online_playlist" },
                            ) { idx, opl ->
                                val isFirst = idx == 0
                                val isLast = idx == onlinePlaylists.lastIndex && localPlaylists.isEmpty()
                                VoidOnlinePlaylistRow(
                                    playlist = opl,
                                    isFirst = isFirst,
                                    isLast = isLast,
                                    onClick = { activeOnlinePlaylistId = opl.id },
                                    onPlay = { if (opl.items.isNotEmpty()) onPlayOnlinePlaylist(opl, 0, false) },
                                    onShuffle = { if (opl.items.isNotEmpty()) onPlayOnlinePlaylist(opl, 0, true) },
                                    onConvertToOffline = { onConvertOnlineToOffline(opl) },
                                    onRename = { onRenameOnlinePlaylist(opl) },
                                    onDelete = { onDeleteOnlinePlaylist(opl) },
                                )
                            }
                            itemsIndexed(
                                items = localPlaylists,
                                key = { _, lpl -> "void_lpl_${lpl.id}" },
                                contentType = { _, _ -> "local_playlist" },
                            ) { idx, lpl ->
                                val isFirst = onlinePlaylists.isEmpty() && idx == 0
                                val isLast = idx == localPlaylists.lastIndex
                                VoidLocalPlaylistRowInLibrary(
                                    playlist = lpl,
                                    isFirst = isFirst,
                                    isLast = isLast,
                                    onClick = { onOpenLocalPlaylistInOffline(lpl.id) },
                                    onConvertToOnline = { onConvertLocalToOnline(lpl) },
                                )
                            }
                        }
                    }

                    // 1: Favoritas
                    1 -> {
                        if (favorites.isEmpty()) {
                            item(key = "void_lib_fav_empty", contentType = "empty") {
                                VoidLibraryEmptyCard(
                                    title = "Sin favoritas",
                                    subtitle = "Pulsa el corazón en cualquier canción o video para guardarlo aquí.",
                                )
                            }
                        } else {
                            items(
                                items = favorites,
                                key = { "void_fav_${it.videoId}" },
                                contentType = { "video_row" },
                            ) { item ->
                                HyprVideoRow(
                                    item = item,
                                    isFavorite = true,
                                    isCurrentlyPlaying = item.videoId == currentPlayingId,
                                    showDurationInMeta = true,
                                    showHeartAction = true,
                                    onClick = { onPlayItem(item) },
                                    onPlayNext = { onPlayNext(item) },
                                    onEnqueue = { onEnqueue(item) },
                                    onToggleFavorite = { onToggleFavorite(item) },
                                    onDownload = { onDownload(item) },
                                    onShare = { onShare(item) },
                                    modifier = Modifier
                                        .padding(horizontal = VoidDimens.PageMargin)
                                        .padding(bottom = 8.dp),
                                )
                            }
                        }
                    }

                    // 2: Historial
                    2 -> {
                        if (cappedHistory.isEmpty()) {
                            item(key = "void_lib_hist_empty", contentType = "empty") {
                                VoidLibraryEmptyCard(
                                    title = "Historial vacío",
                                    subtitle = "Tus últimos 25 videos y canciones reproducidos aparecerán aquí.",
                                )
                            }
                        } else {
                            item(key = "void_clear_hist_row", contentType = "header_action") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = VoidDimens.PageMargin)
                                        .padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    VoidPillButton(
                                        text = "Limpiar historial",
                                        minHeight = 36.dp,
                                        textColor = VoidColors.Error,
                                        onClick = onClearHistory,
                                    )
                                }
                            }
                            items(
                                items = cappedHistory,
                                key = { "void_hist_${it.videoId}" },
                                contentType = { "video_row" },
                            ) { item ->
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
                                    showDurationInMeta = true,
                                    onClick = { onPlayItem(item) },
                                    onPlayNext = { onPlayNext(item) },
                                    onEnqueue = { onEnqueue(item) },
                                    onToggleFavorite = { onToggleFavorite(item) },
                                    onDownload = { onDownload(item) },
                                    onShare = { onShare(item) },
                                    modifier = Modifier
                                        .padding(horizontal = VoidDimens.PageMargin)
                                        .padding(bottom = 8.dp),
                                )
                            }
                        }
                    }

                    // 3: Relacionados
                    else -> {
                        if (related.isEmpty()) {
                            item(key = "void_lib_rel_empty", contentType = "empty") {
                                VoidLibraryEmptyCard(
                                    title = "Sin relacionados aún",
                                    subtitle = "Busca o reproduce contenido para generar recomendaciones relacionadas.",
                                    actionText = "Actualizar",
                                    onAction = onRefreshRelated,
                                )
                            }
                        } else {
                            item(key = "void_rel_actions", contentType = "header_action") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = VoidDimens.PageMargin)
                                        .padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    VoidPillButton(
                                        text = "Encolar todos (${related.size})",
                                        minHeight = 36.dp,
                                        onClick = onEnqueueAllRelated,
                                    )
                                    VoidPillButton(
                                        text = "Actualizar",
                                        leadingIcon = VoidIcons.Refresh,
                                        minHeight = 36.dp,
                                        onClick = onRefreshRelated,
                                    )
                                }
                            }
                            if (relatedSubtitle.isNotBlank()) {
                                item(key = "void_rel_sub", contentType = "subtitle") {
                                    Text(
                                        text = relatedSubtitle,
                                        style = VoidTextStyles.LabelSm,
                                        color = VoidColors.OnSurfaceVariant,
                                        modifier = Modifier
                                            .padding(horizontal = VoidDimens.PageMargin)
                                            .padding(bottom = 8.dp),
                                    )
                                }
                            }
                            items(
                                items = related,
                                key = { "void_rel_${it.videoId}" },
                                contentType = { "video_row" },
                            ) { item ->
                                HyprVideoRow(
                                    item = item,
                                    isFavorite = item.videoId in favoriteIds,
                                    isCurrentlyPlaying = item.videoId == currentPlayingId,
                                    showDurationInMeta = true,
                                    onClick = { onPlayItem(item) },
                                    onPlayNext = { onPlayNext(item) },
                                    onEnqueue = { onEnqueue(item) },
                                    onToggleFavorite = { onToggleFavorite(item) },
                                    onDownload = { onDownload(item) },
                                    onShare = { onShare(item) },
                                    modifier = Modifier
                                        .padding(horizontal = VoidDimens.PageMargin)
                                        .padding(bottom = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Collapsing Bento Hero
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, -heroCollapsePx.roundToInt()) }
                    .padding(horizontal = VoidDimens.PageMargin)
                    .padding(bottom = 14.dp)
                    .height(176.dp)
                    .graphicsLayer {
                        val frac = (heroCollapsePx / heroHeightPx).coerceIn(0f, 1f)
                        alpha = (1f - frac * 1.35f).coerceIn(0f, 1f)
                        val s = 1f - (frac * 0.03f)
                        scaleX = s
                        scaleY = s
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Left 7-col Favorites Bento Card
                Column(
                    modifier = Modifier
                        .weight(7f)
                        .fillMaxHeight()
                        .clip(VoidShapes.Xl)
                        .background(VoidColors.SurfaceContainerLow)
                        .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = VoidIcons.HeartFilled,
                                contentDescription = null,
                                tint = VoidColors.Primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FAVORITAS",
                                style = VoidTextStyles.LabelXs,
                                color = VoidColors.OnSurfaceVariant,
                            )
                            Text(
                                text = "${favorites.size} pistas",
                                style = VoidTextStyles.HeadlineSm,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(CircleShape)
                                .background(VoidColors.Primary)
                                .clickable(enabled = favorites.isNotEmpty()) { onPlayAllFavorites(false) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = VoidIcons.Play,
                                contentDescription = null,
                                tint = VoidColors.OnPrimary,
                                modifier = Modifier.size(13.dp).offset(x = 1.dp),
                            )
                            Text(
                                text = "Tocar",
                                style = VoidTextStyles.LabelSm,
                                color = VoidColors.OnPrimary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(VoidColors.SurfaceContainer)
                                .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                                .clickable(enabled = favorites.isNotEmpty()) { onPlayAllFavorites(true) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = VoidIcons.Shuffle,
                                contentDescription = "Mezclar favoritas",
                                tint = VoidColors.OnSurface,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // Right 5-col Stacked Tiles: Importar Spotify/CSV + Historial
                Column(
                    modifier = Modifier
                        .weight(5f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.SurfaceContainer)
                            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                            .clickable(onClick = onOpenImportOnline)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "IMPORTAR",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        Column {
                            Text(
                                text = "Spotify / CSV",
                                style = VoidTextStyles.TitleMd,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "+ NUEVA LISTA",
                                style = VoidTextStyles.LabelXs,
                                color = VoidColors.Secondary,
                                maxLines = 1,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.SurfaceContainerLow)
                            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                            .clickable {
                                if (selectedTab == 2 && cappedHistory.isNotEmpty()) {
                                    onClearHistory()
                                } else {
                                    selectedTab = 2
                                }
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "HISTORIAL",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        Column {
                            Text(
                                text = "${cappedHistory.size} recientes",
                                style = VoidTextStyles.TitleMd,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (selectedTab == 2) "Limpiar" else "Ver lista",
                                style = VoidTextStyles.LabelXs,
                                color = VoidColors.OnSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Pinned Section Header + 4-Col Segmented Tabs
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, (heroHeightPx - heroCollapsePx).roundToInt()) }
                    .height(tabsTotalDp)
                    .background(VoidColors.Background)
                    .padding(horizontal = VoidDimens.PageMargin)
                    .padding(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (selectedTab) {
                            0 -> "Colecciones"
                            1 -> "Favoritas"
                            2 -> "Historial"
                            else -> "Relacionados"
                        },
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                    )
                    Text(
                        text = when (selectedTab) {
                            0 -> "$totalPlaylistsCount LISTAS"
                            1 -> "${favorites.size} PISTAS"
                            2 -> "${cappedHistory.size} RECIENTES"
                            else -> "${related.size} SUGERENCIAS"
                        },
                        style = VoidTextStyles.LabelSm,
                        color = VoidColors.OnSurfaceVariant,
                    )
                }

                VoidSegmentedBar(
                    options = listOf("Playlists", "Favs", "Historial", "Relac."),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )
            }
        }
    }
}

@Composable
private fun VoidOnlinePlaylistRow(
    playlist: OnlinePlaylist,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onConvertToOffline: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val cover = playlist.coverUrl.ifBlank {
        playlist.items.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = VoidDimens.PageMargin)
            .height(72.dp)
            .voidGroupedRowSurface(isFirst = isFirst, isLast = isLast)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(VoidShapes.Md)
                .background(VoidColors.SurfaceContainer),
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
                    imageVector = VoidIcons.Queue,
                    contentDescription = null,
                    tint = VoidColors.Secondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = playlist.name,
                style = VoidLibTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val durStr = if (playlist.totalDurationSec > 0) " · ${YouTubeUrlParser.formatDuration(playlist.totalDurationSec)}" else ""
            BasicText(
                text = "${playlist.sourceBadgeLabel.uppercase()} · ${playlist.items.size} PISTAS$durStr",
                style = VoidLibMetaXsStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (BuildConfig.ENABLE_DOWNLOADS && playlist.items.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(CircleShape)
                    .background(VoidColors.SurfaceContainer)
                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                    .clickable(onClick = onConvertToOffline)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Offline",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.Secondary,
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
                    if (playlist.items.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Reproducir todo", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                            onClick = { menuOpen = false; onPlay() },
                        )
                        DropdownMenuItem(
                            text = { Text("Aleatorio", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                            onClick = { menuOpen = false; onShuffle() },
                        )
                    }
                    if (BuildConfig.ENABLE_DOWNLOADS && playlist.items.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Pasar a Offline (Descargar)", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary) },
                            onClick = { menuOpen = false; onConvertToOffline() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Renombrar", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                        onClick = { menuOpen = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Eliminar playlist", style = VoidTextStyles.BodyMd, color = VoidColors.Error) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun VoidLocalPlaylistRowInLibrary(
    playlist: LocalPlaylist,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onConvertToOnline: () -> Unit,
) {
    val cover = playlist.items.firstOrNull()?.normalizedThumbnailUrl.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = VoidDimens.PageMargin)
            .height(72.dp)
            .voidGroupedRowSurface(isFirst = isFirst, isLast = isLast)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(VoidShapes.Md)
                .background(VoidColors.SurfaceContainer),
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
                    imageVector = VoidIcons.NavOffline,
                    contentDescription = null,
                    tint = VoidColors.Secondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = playlist.name,
                style = VoidLibTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = "LOCAL · ${playlist.items.size} PISTAS",
                style = VoidLibMetaXsStyle,
                maxLines = 1,
            )
        }
        if (playlist.items.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(CircleShape)
                    .background(VoidColors.SurfaceContainer)
                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                    .clickable(onClick = onConvertToOnline)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Online",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.Secondary,
                )
            }
        }
    }
}

@Composable
private fun VoidOnlinePlaylistDetail(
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
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = VoidDimens.PageMargin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VoidCircleIconButton(
                icon = VoidIcons.ChevronLeft,
                contentDescription = "Volver",
                onClick = onBack,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = VoidTextStyles.HeadlineLgMobile,
                    color = VoidColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val durStr = if (playlist.totalDurationSec > 0) " · ${YouTubeUrlParser.formatDuration(playlist.totalDurationSec)}" else ""
                Text(
                    text = "${playlist.sourceBadgeLabel.uppercase()} · ${playlist.items.size} PISTAS$durStr",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.OnSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = VoidDimens.PageMargin),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (playlist.items.isNotEmpty()) {
                VoidPillButton(
                    text = "Reproducir",
                    leadingIcon = VoidIcons.Play,
                    primary = true,
                    minHeight = 40.dp,
                    onClick = { onPlayAt(0, false) },
                )
                VoidCircleIconButton(
                    icon = VoidIcons.Shuffle,
                    contentDescription = "Aleatorio",
                    size = 40.dp,
                    onClick = { onPlayAt(0, true) },
                )
            }
            if (BuildConfig.ENABLE_DOWNLOADS && playlist.items.isNotEmpty()) {
                VoidPillButton(
                    text = "Offline",
                    leadingIcon = VoidIcons.NavOffline,
                    minHeight = 40.dp,
                    onClick = onConvertToOffline,
                )
            }
            VoidPillButton(
                text = "Renombrar",
                minHeight = 40.dp,
                onClick = onRename,
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(
                start = VoidDimens.PageMargin,
                end = VoidDimens.PageMargin,
                bottom = bottomInsetPadding.calculateBottomPadding() + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(
                items = playlist.items,
                key = { _, t -> t.id },
                contentType = { _, _ -> "online_track" },
            ) { idx, track ->
                var menuOpen by remember { mutableStateOf(false) }
                val isPlaying = currentPlayingId != null &&
                    (currentPlayingId == track.resolvedVideoId || currentPlayingId == "sp_${track.id}")
                val thumbUrl = track.thumbnailUrl.ifBlank {
                    if (playlist.source == "spotify_album") playlist.coverUrl else ""
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(VoidShapes.Xl)
                        .background(if (isPlaying) VoidColors.SurfaceContainer else VoidColors.SurfaceContainerLow)
                        .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                        .clickable { onPlayAt(idx, false) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(VoidShapes.Md)
                            .background(VoidColors.SurfaceContainer),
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
                                imageVector = VoidIcons.Play,
                                contentDescription = null,
                                tint = if (track.matchFailed) VoidColors.Error else VoidColors.OnSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        BasicText(
                            text = track.title,
                            style = VoidLibTitleStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = remember(track.artists, track.durationSec, track.matchFailed, track.matchError) {
                            if (track.matchFailed) {
                                track.matchError.ifBlank { "Sin coincidencia · elige versión" }
                            } else {
                                listOfNotNull(
                                    track.artists.takeIf { it.isNotBlank() },
                                    track.durationSec.takeIf { it > 0 }?.let { YouTubeUrlParser.formatDuration(it) },
                                ).joinToString(" · ")
                            }
                        }
                        BasicText(
                            text = meta,
                            style = if (track.matchFailed) VoidLibMetaErrorStyle else VoidLibMetaSmStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                                    text = { Text("Reproducir ahora", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                                    onClick = { menuOpen = false; onPlayAt(idx, false) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Elegir versión manualmente", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary) },
                                    onClick = { menuOpen = false; onChooseManualMatch(track) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Quitar de la playlist", style = VoidTextStyles.BodyMd, color = VoidColors.Error) },
                                    onClick = { menuOpen = false; onRemoveTrack(track.id) },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "void_delete_opl_btn") {
                Box(modifier = Modifier.padding(top = 8.dp)) {
                    VoidPillButton(
                        text = "Eliminar playlist",
                        textColor = VoidColors.Error,
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun VoidLibraryEmptyCard(
    title: String,
    subtitle: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = VoidDimens.PageMargin, vertical = 12.dp)
            .clip(VoidShapes.Xl)
            .background(VoidColors.SurfaceContainerLow)
            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = VoidTextStyles.HeadlineSm,
            color = VoidColors.OnSurface,
        )
        Text(
            text = subtitle,
            style = VoidTextStyles.BodyMd,
            color = VoidColors.OnSurfaceVariant,
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            VoidPillButton(
                text = actionText,
                primary = true,
                onClick = onAction,
            )
        }
    }
}
