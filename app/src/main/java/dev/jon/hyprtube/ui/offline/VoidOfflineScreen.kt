package dev.jon.hyprtube.ui.offline

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import coil3.compose.AsyncImage
import dev.jon.hyprtube.local.LocalArtworkHelper
import dev.jon.hyprtube.local.LocalMediaScanner
import dev.jon.hyprtube.local.LocalMediaState
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.ImportJobStatus
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.VideoItem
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.util.Locale

private val VoidOfflineTitleStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface)
private val VoidOfflineMetaNormalStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.OnSurfaceVariant)
private val VoidOfflineMetaPlayingStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.Secondary)
private val VoidOfflineSelMetaNormalStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.OnSurfaceVariant)
private val VoidOfflineSelMetaSelectedStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.Secondary)

@Immutable
private data class VoidLocalRowUi(
    val item: VideoItem,
    val artUri: String,
    val meta: String,
)

private fun buildVoidLocalRowUi(item: VideoItem): VoidLocalRowUi {
    val parts = ArrayList<String>(3)
    if (item.channel.isNotBlank()) parts.add(item.channel)
    parts.add(if (item.isLocalVideo) "MP4" else "AUDIO")
    val dur = item.displayDuration
    if (dur.isNotBlank()) parts.add(dur)
    return VoidLocalRowUi(
        item = item,
        artUri = item.normalizedThumbnailUrl,
        meta = parts.joinToString(" · "),
    )
}

/**
 * Exact Jetpack Compose translation of:
 * - `hyprtube_offline_bento/code.html`
 * - `hyprtube_selecci_n_m_ltiple_bento/code.html`
 * Preserving 100% of Offline features: permissions, folder scanner, sort, rescan, collapsible filter,
 * collapsible-on-scroll Bento Hero, Todo/Audio/Video/Playlists tabs, multi-selection with batch dock,
 * local playlists detail with pending import tracks, rename/delete/add/convert-to-online!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoidOfflineScreen(
    isWideLayout: Boolean,
    isActiveTabProvider: () -> Boolean,
    localState: LocalMediaState,
    settings: AppSettings,
    playlists: List<LocalPlaylist>,
    importJobs: List<PlaylistImportJob>,
    observeImportTracks: (String) -> Flow<List<PlaylistImportTrack>>,
    openPlaylistIdOverride: String?,
    onOpenPlaylistIdConsumed: () -> Unit,
    favorites: List<VideoItem>,
    favoriteIds: Set<String>,
    currentPlayingId: String?,
    onRequestMediaPermission: () -> Unit,
    onOpenFolderScanner: () -> Unit,
    onOpenSortSheet: () -> Unit,
    onOpenTrackMenu: (VideoItem, () -> Unit) -> Unit,
    onRescanNow: () -> Unit,
    onPlayQueue: (List<VideoItem>, Int, Boolean, Boolean) -> Unit,
    onPlayOfflineSong: (List<VideoItem>, Int) -> Unit,
    onOpenLocalPlaylist: (List<VideoItem>, Int, Boolean, String, String) -> Unit,
    onPlayLocalVideo: (VideoItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onEnqueueAll: (List<VideoItem>) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    onOpenSaveToPlaylist: (List<VideoItem>) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onOpenImportPlaylist: () -> Unit,
    onConvertPlaylistToOnline: (LocalPlaylist) -> Unit,
    onOpenPendingTrack: (PlaylistImportTrack) -> Unit,
    onPauseImportJob: (String) -> Unit,
    onResumeImportJob: (String) -> Unit,
    onRetryFailedImportJob: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenRenamePlaylist: (LocalPlaylist) -> Unit,
    onDeletePlaylist: (LocalPlaylist) -> Unit,
    onOpenAddTracksToPlaylist: (LocalPlaylist) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onReorderPlaylist: (String, List<String>) -> Unit,
    onOpenQueue: (() -> Unit)?,
    bottomInsetPadding: PaddingValues,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val localView = LocalView.current
    val imm = remember(localView) {
        localView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    }

    // 0 = Todo, 1 = Audio, 2 = Video, 3 = Playlists (matches `hyprtube_offline_bento/code.html`!)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var filterDrawerOpen by rememberSaveable { mutableStateOf(false) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var activePlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }

    LaunchedEffect(openPlaylistIdOverride) {
        if (!openPlaylistIdOverride.isNullOrBlank()) {
            selectedTab = 3
            activePlaylistId = openPlaylistIdOverride
            onOpenPlaylistIdConsumed()
        }
    }

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        imm?.hideSoftInputFromWindow(localView.windowToken, 0)
    }

    fun clearSelection() {
        selectionMode = false
        selectedIds.clear()
    }

    fun toggleSelection(id: String) {
        if (id in selectedIds) {
            selectedIds.remove(id)
            if (selectedIds.isEmpty()) selectionMode = false
        } else {
            selectionMode = true
            selectedIds.add(id)
        }
    }

    val activePlaylist = remember(playlists, activePlaylistId) {
        playlists.firstOrNull { it.id == activePlaylistId }
    }
    LaunchedEffect(activePlaylistId, playlists) {
        if (activePlaylistId != null && playlists.none { it.id == activePlaylistId }) {
            activePlaylistId = null
        }
    }

    DisposableEffect(Unit) {
        onDispose { LocalArtworkHelper.isUserScrolling = false }
    }

    BackHandler(
        enabled = isActiveTabProvider() && (selectionMode || filterDrawerOpen || filterQuery.isNotBlank() || activePlaylist != null),
    ) {
        when {
            selectionMode -> clearSelection()
            filterDrawerOpen || filterQuery.isNotBlank() -> {
                filterQuery = ""
                filterDrawerOpen = false
                dismissKeyboard()
            }
            activePlaylist != null -> activePlaylistId = null
        }
    }

    val sortedVideos = remember(localState.appVideos, settings.localSortField, settings.localSortDirection) {
        if (localState.appVideos.size <= 1) localState.appVideos
        else LocalMediaScanner.sortLocalItems(localState.appVideos, settings.localSortField, settings.localSortDirection)
    }

    val filteredAudio = remember(localState.audioTracks, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) localState.audioTracks
        else localState.audioTracks.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.channel.lowercase(Locale.ROOT).contains(q) ||
                it.album.lowercase(Locale.ROOT).contains(q)
        }
    }

    val filteredVideos = remember(sortedVideos, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) sortedVideos
        else sortedVideos.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.channel.lowercase(Locale.ROOT).contains(q)
        }
    }

    val filteredCombined = remember(filteredAudio, filteredVideos, selectedTab) {
        when (selectedTab) {
            1 -> filteredAudio
            2 -> filteredVideos
            else -> filteredAudio + filteredVideos
        }
    }

    val filteredCombinedUi = remember(filteredCombined) {
        filteredCombined.map(::buildVoidLocalRowUi)
    }

    val audioIndexById = remember(filteredAudio) {
        HashMap<String, Int>(filteredAudio.size).apply {
            filteredAudio.forEachIndexed { idx, item -> put(item.videoId, idx) }
        }
    }

    val filteredPlaylists = remember(playlists, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) playlists
        else playlists.filter { it.name.lowercase(Locale.ROOT).contains(q) }
    }

    val allItemsById = remember(localState.audioTracks, localState.appVideos) {
        val map = LinkedHashMap<String, VideoItem>(localState.audioTracks.size + localState.appVideos.size)
        localState.audioTracks.forEach { map[it.videoId] = it }
        localState.appVideos.forEach { map[it.videoId] = it }
        map
    }

    // Active Playlist Detail View
    if (activePlaylist != null) {
        val jobForPl = remember(importJobs, activePlaylist.id) {
            importJobs.firstOrNull { it.playlistId == activePlaylist.id }
        }
        val tracksFlow = remember(activePlaylist.id) { observeImportTracks(activePlaylist.id) }
        val importTracks by tracksFlow.collectAsState(initial = emptyList())
        VoidLocalPlaylistDetail(
            playlist = activePlaylist,
            importJob = jobForPl,
            importTracks = importTracks,
            currentPlayingId = currentPlayingId,
            onBack = { activePlaylistId = null },
            onPlayAt = { idx, shuffle ->
                onOpenLocalPlaylist(activePlaylist.items, idx, shuffle, activePlaylist.name, activePlaylist.id)
            },
            onAddTracks = { onOpenAddTracksToPlaylist(activePlaylist) },
            onConvertToOnline = { onConvertPlaylistToOnline(activePlaylist) },
            onRename = { onOpenRenamePlaylist(activePlaylist) },
            onDelete = {
                onDeletePlaylist(activePlaylist)
                activePlaylistId = null
            },
            onRemoveTrack = { vid -> onRemoveTrackFromPlaylist(activePlaylist.id, vid) },
            onOpenPendingTrack = onOpenPendingTrack,
            onPauseImport = { onPauseImportJob(activePlaylist.id) },
            onResumeImport = { onResumeImportJob(activePlaylist.id) },
            onRetryFailed = { onRetryFailedImportJob(activePlaylist.id) },
            onOpenDownloads = onOpenDownloads,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }

    // Multi-Selection Screen (`hyprtube_selecci_n_m_ltiple_bento/code.html`)
    if (selectionMode) {
        val selectableList = if (selectedTab == 2) filteredVideos else if (selectedTab == 1) filteredAudio else filteredCombined
        val selectedItems = remember(selectedIds.toList(), allItemsById) {
            selectedIds.mapNotNull { allItemsById[it] }
        }
        VoidMultiSelectionScreen(
            items = selectableList,
            selectedIds = selectedIds,
            onToggleSelect = ::toggleSelection,
            onSelectAllToggle = {
                val allVisibleSelected = selectableList.isNotEmpty() && selectableList.all { it.videoId in selectedIds }
                if (allVisibleSelected) {
                    selectedIds.clear()
                } else {
                    selectableList.forEach { if (it.videoId !in selectedIds) selectedIds.add(it.videoId) }
                }
            },
            onExit = ::clearSelection,
            onBatchPlay = {
                if (selectedItems.isNotEmpty()) {
                    val isVideoOnly = selectedItems.all { it.isLocalVideo }
                    onPlayQueue(selectedItems, 0, false, isVideoOnly)
                    clearSelection()
                }
            },
            onBatchQueue = {
                if (selectedItems.isNotEmpty()) {
                    onEnqueueAll(selectedItems)
                    clearSelection()
                }
            },
            onBatchSaveToPlaylist = {
                if (selectedItems.isNotEmpty()) {
                    onOpenSaveToPlaylist(selectedItems)
                    clearSelection()
                }
            },
            onBatchClear = ::clearSelection,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val heroTotalDp = 202.dp // 188dp hero + 14dp gap
    val tabsTotalDp = 96.dp
    val heroHeightPx = remember(density) { with(density) { heroTotalDp.toPx() } }

    // Derived collapse offset: once scrolled past item 0, stays constant == heroHeightPx
    // so Hero & Sticky Tabs perform ZERO recomposition/relayout/draw invalidation during fast flings!
    val heroCollapsePx by remember(listState, heroHeightPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, heroHeightPx)
            } else {
                heroHeightPx
            }
        }
    }

    // Keep hero collapsed cleanly when switching tabs mid-scroll
    LaunchedEffect(selectedTab) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > heroHeightPx.roundToInt()) {
            listState.scrollToItem(0, heroHeightPx.roundToInt())
        }
    }

    // Fast section-based RAM artwork preloading matching OfflineScreen 60fps architecture
    // Offset by 1 because item 0 = empty header spacer
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling -> LocalArtworkHelper.isUserScrolling = scrolling }
    }
    LaunchedEffect(listState, filteredCombinedUi, selectedTab) {
        if (selectedTab == 3 || filteredCombinedUi.isEmpty()) return@LaunchedEffect
        val pageSize = LocalArtworkHelper.SECTION_SIZE
        snapshotFlow { ((listState.firstVisibleItemIndex - 1).coerceAtLeast(0)) / pageSize }
            .distinctUntilChanged()
            .collectLatest { section ->
                if (LocalArtworkHelper.isUserScrolling) delay(80L)
                withContext(Dispatchers.IO) {
                    val start = (section * pageSize).coerceIn(0, filteredCombinedUi.size)
                    val end = ((section + 2) * pageSize).coerceAtMost(filteredCombinedUi.size)
                    val uris = ArrayList<String>(pageSize * 2)
                    for (i in start until end) {
                        val u = filteredCombinedUi[i].artUri
                        if (u.startsWith(LocalArtworkHelper.SCHEME)) uris.add(u)
                    }
                    if (uris.isNotEmpty()) {
                        LocalArtworkHelper.preloadSectionIntoRam(context, uris, allowColdExtract = true)
                    }
                }
            }
    }

    val totalFilesCount = localState.audioTracks.size + localState.appVideos.size
    val hasAnyPerm = localState.hasAudioPermission || localState.hasVideoPermission

    Column(modifier = Modifier.fillMaxSize()) {
        // Editorial Header
        VoidEditorialHeader(
            tag = "LOCAL",
            dotColor = VoidColors.Success,
            title = "Offline",
        ) {
            VoidCircleIconButton(
                icon = VoidIcons.Search,
                contentDescription = "Filtrar archivos locales",
                active = filterDrawerOpen || filterQuery.isNotBlank(),
                size = 40.dp,
                iconSize = 16.dp,
                onClick = {
                    if (filterDrawerOpen || filterQuery.isNotBlank()) {
                        filterQuery = ""
                        filterDrawerOpen = false
                        dismissKeyboard()
                    } else {
                        filterDrawerOpen = true
                    }
                },
            )
            VoidCircleIconButton(
                icon = VoidIcons.Folder,
                contentDescription = "Carpetas locales",
                size = 40.dp,
                iconSize = 16.dp,
                onClick = onOpenFolderScanner,
            )
            VoidPillButton(
                text = if (localState.isScanning) "..." else "Escanear",
                leadingIcon = VoidIcons.Refresh,
                minHeight = 40.dp,
                horizontalPadding = 12.dp,
                onClick = onRescanNow,
            )
        }

        // Collapsible Filter Drawer
        AnimatedVisibility(
            visible = filterDrawerOpen || filterQuery.isNotBlank(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VoidDimens.PageMargin)
                    .padding(bottom = 14.dp)
                    .defaultMinSize(minHeight = 46.dp)
                    .clip(CircleShape)
                    .background(VoidColors.SurfaceContainerLow)
                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                    .padding(start = 16.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = VoidIcons.Search,
                    contentDescription = null,
                    tint = VoidColors.OnSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (filterQuery.isEmpty()) {
                        Text(
                            text = "Filtrar por título o artista...",
                            style = VoidTextStyles.BodyMd,
                            color = VoidColors.OnSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        textStyle = VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface),
                        cursorBrush = SolidColor(VoidColors.Primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { dismissKeyboard() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable {
                            filterQuery = ""
                            filterDrawerOpen = false
                            dismissKeyboard()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = VoidIcons.Close,
                        contentDescription = "Cerrar filtro",
                        tint = VoidColors.OnSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Zero-stickyHeader 60fps Collapsing Header + Pure Virtualized LazyColumn:
        // - LazyColumn has NO stickyHeader (eliminating Compose Foundation per-frame subcomposition!)
        // - Hero + Tabs translate in Placement phase via `heroCollapsePx` (`derivedStateOf` clamps to
        //   a constant once past item 0 -> ZERO work during fast flings through 343 tracks!).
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
                item(key = "void_offline_header_spacer", contentType = "spacer") {
                    Spacer(Modifier.height(heroTotalDp + tabsTotalDp))
                }

                // Tab Body inside pure high-FPS LazyColumn
                if (!hasAnyPerm && selectedTab != 3) {
                    item(key = "void_off_perm", contentType = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoidDimens.PageMargin, vertical = 12.dp)
                                .clip(VoidShapes.Xl)
                                .background(VoidColors.SurfaceContainerLow)
                                .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Permiso de archivos locales",
                                style = VoidTextStyles.HeadlineSm,
                                color = VoidColors.OnSurface,
                            )
                            Text(
                                text = "Concede acceso a Música y audio / Videos para ver tus archivos sin conexión.",
                                style = VoidTextStyles.BodyMd,
                                color = VoidColors.OnSurfaceVariant,
                            )
                            VoidPillButton(
                                text = "Conceder permisos",
                                primary = true,
                                onClick = onRequestMediaPermission,
                            )
                        }
                    }
                } else if (selectedTab == 3) {
                    item(key = "void_pl_new_row", contentType = "pl_actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoidDimens.PageMargin)
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VoidPillButton(
                                text = "Nueva playlist",
                                leadingIcon = VoidIcons.Plus,
                                primary = true,
                                minHeight = 40.dp,
                                onClick = onOpenCreatePlaylist,
                                modifier = Modifier.weight(1f),
                            )
                            VoidPillButton(
                                text = "Spotify / CSV",
                                leadingIcon = VoidIcons.NavOffline,
                                minHeight = 40.dp,
                                onClick = onOpenImportPlaylist,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (filteredPlaylists.isEmpty()) {
                        item(key = "void_pl_empty", contentType = "empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = VoidDimens.PageMargin)
                                    .clip(VoidShapes.Xl)
                                    .background(VoidColors.SurfaceContainerLow)
                                    .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Sin playlists locales", style = VoidTextStyles.HeadlineSm, color = VoidColors.OnSurface)
                                Text(
                                    "Crea una playlist desde Seleccionar o importa una lista de Spotify/CSV.",
                                    style = VoidTextStyles.BodyMd,
                                    color = VoidColors.OnSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = filteredPlaylists,
                            key = { _, pl -> "void_off_pl_${pl.id}" },
                            contentType = { _, _ -> "playlist_row" },
                        ) { idx, pl ->
                            var menuOpen by remember { mutableStateOf(false) }
                            val cover = pl.items.firstOrNull()?.normalizedThumbnailUrl.orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = VoidDimens.PageMargin)
                                    .height(72.dp)
                                    .voidGroupedRowSurface(
                                        isFirst = idx == 0,
                                        isLast = idx == filteredPlaylists.lastIndex,
                                    )
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                        onClick = { activePlaylistId = pl.id },
                                    )
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                VoidLocalThumb(
                                    artUri = cover,
                                    isVideo = false,
                                    cornerMaskColor = VoidColors.SurfaceContainerLow,
                                    modifier = Modifier.size(48.dp),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    BasicText(
                                        text = pl.name,
                                        style = VoidOfflineTitleStyle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    BasicText(
                                        text = "OFFLINE · ${pl.items.size} PISTAS",
                                        style = VoidOfflineSelMetaNormalStyle,
                                        maxLines = 1,
                                    )
                                }
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clickable(
                                                interactionSource = null,
                                                indication = null,
                                                onClick = { menuOpen = true },
                                            ),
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
                                            if (pl.items.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Reproducir todo", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                                                    onClick = { menuOpen = false; onOpenLocalPlaylist(pl.items, 0, false, pl.name, pl.id) },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Aleatorio", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                                                    onClick = { menuOpen = false; onOpenLocalPlaylist(pl.items, 0, true, pl.name, pl.id) },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Pasar a Online", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary) },
                                                    onClick = { menuOpen = false; onConvertPlaylistToOnline(pl) },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Añadir pistas", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                                                onClick = { menuOpen = false; onOpenAddTracksToPlaylist(pl) },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Renombrar", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                                                onClick = { menuOpen = false; onOpenRenamePlaylist(pl) },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Eliminar", style = VoidTextStyles.BodyMd, color = VoidColors.Error) },
                                                onClick = { menuOpen = false; onDeletePlaylist(pl) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (filteredCombinedUi.isEmpty()) {
                    item(key = "void_off_empty", contentType = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoidDimens.PageMargin, vertical = 12.dp)
                                .clip(VoidShapes.Xl)
                                .background(VoidColors.SurfaceContainerLow)
                                .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Sin archivos aquí", style = VoidTextStyles.HeadlineSm, color = VoidColors.OnSurface)
                            Text(
                                "Pulsa Escanear o revisa Carpetas locales para incluir tus archivos de audio y video.",
                                style = VoidTextStyles.BodyMd,
                                color = VoidColors.OnSurfaceVariant,
                            )
                            VoidPillButton(text = "Carpetas locales", primary = true, onClick = onOpenFolderScanner)
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredCombinedUi,
                        key = { _, row -> "void_off_${row.item.videoId}" },
                        contentType = { _, row -> if (row.item.isLocalVideo) "void_off_video" else "void_off_audio" },
                    ) { idx, row ->
                        val item = row.item
                        VoidOfflineTrackRow(
                            row = row,
                            isPlaying = item.videoId == currentPlayingId,
                            isFirst = idx == 0,
                            isLast = idx == filteredCombinedUi.lastIndex,
                            onClick = {
                                if (item.isLocalVideo) {
                                    onPlayLocalVideo(item)
                                } else {
                                    val audioIdx = audioIndexById[item.videoId] ?: -1
                                    if (audioIdx >= 0) onPlayOfflineSong(filteredAudio, audioIdx)
                                    else onPlayQueue(listOf(item), 0, false, false)
                                }
                            },
                            onLongClick = { toggleSelection(item.videoId) },
                            onOpenMenu = {
                                onOpenTrackMenu(item) {
                                    selectionMode = true
                                    if (item.videoId !in selectedIds) selectedIds.add(item.videoId)
                                }
                            },
                        )
                    }
                }
            }

            // Collapsing Bento Hero (glides smoothly 1:1 with finger and pins out of bounds)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, -heroCollapsePx.roundToInt()) }
                    .padding(horizontal = VoidDimens.PageMargin)
                    .padding(bottom = 14.dp)
                    .height(188.dp)
                    .graphicsLayer {
                        val frac = (heroCollapsePx / heroHeightPx).coerceIn(0f, 1f)
                        alpha = (1f - frac * 1.35f).coerceIn(0f, 1f)
                        val s = 1f - (frac * 0.03f)
                        scaleX = s
                        scaleY = s
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Left 7-col Tall Card: Vault & Play All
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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "ARCHIVOS LOCALES",
                                    style = VoidTextStyles.LabelXs,
                                    color = VoidColors.OnSurfaceVariant,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "$totalFilesCount archivos",
                                    style = VoidTextStyles.HeadlineSm,
                                    color = VoidColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(VoidColors.SurfaceContainer)
                                    .clickable(onClick = onOpenSortSheet),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = VoidIcons.Sort,
                                    contentDescription = "Ordenar",
                                    tint = VoidColors.OnSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Text(
                            text = "${localState.audioTracks.size} AUDIO · ${localState.appVideos.size} VIDEO",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.Secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(CircleShape)
                            .background(VoidColors.Primary)
                            .clickable(enabled = localState.audioTracks.isNotEmpty() || localState.appVideos.isNotEmpty()) {
                                if (localState.audioTracks.isNotEmpty()) {
                                    onPlayOfflineSong(localState.audioTracks, 0)
                                } else if (localState.appVideos.isNotEmpty()) {
                                    onPlayLocalVideo(localState.appVideos.first())
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = VoidIcons.Play,
                            contentDescription = null,
                            tint = VoidColors.OnPrimary,
                            modifier = Modifier.size(15.dp).offset(x = 1.dp),
                        )
                        Text(
                            text = "Reproducir",
                            style = VoidTextStyles.LabelLg,
                            color = VoidColors.OnPrimary,
                        )
                    }
                }

                // Right 5-col Stacked Tiles: Seleccionar + Importar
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
                            .clickable {
                                if (selectedTab == 3) selectedTab = 0
                                selectionMode = true
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(VoidColors.SurfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = VoidIcons.CheckSquare,
                                contentDescription = null,
                                tint = VoidColors.OnSurface,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Seleccionar",
                                style = VoidTextStyles.TitleMd,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "CREAR PLAYLIST",
                                style = VoidTextStyles.LabelXs,
                                color = VoidColors.OnSurfaceVariant,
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
                            .clickable(onClick = onOpenImportPlaylist)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(VoidColors.SurfaceContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = VoidIcons.Plus,
                                contentDescription = null,
                                tint = VoidColors.Secondary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Importar",
                                style = VoidTextStyles.TitleMd,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "SPOTIFY / CSV",
                                style = VoidTextStyles.LabelXs,
                                color = VoidColors.OnSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Pinned Section Header + 4-Col Segmented Tabs (glides smoothly to y=0 and locks with ZERO stickyHeader cost!)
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
                        text = if (selectedTab == 3) "Playlists locales" else "Guardados",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                    )
                    Text(
                        text = if (selectedTab == 3) "${filteredPlaylists.size} LISTAS" else "${filteredCombinedUi.size} ELEMENTOS",
                        style = VoidTextStyles.LabelSm,
                        color = VoidColors.OnSurfaceVariant,
                    )
                }

                VoidSegmentedBar(
                    options = listOf("Todo", "Audio", "Video", "Playlists"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VoidOfflineTrackRow(
    row: VoidLocalRowUi,
    isPlaying: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val item = row.item
    val rowBg = if (isPlaying) VoidColors.SurfaceContainer else VoidColors.SurfaceContainerLow
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = VoidDimens.PageMargin)
            .height(68.dp)
            .voidGroupedRowSurface(
                isFirst = isFirst,
                isLast = isLast,
                containerColor = rowBg,
            )
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VoidLocalThumb(
            artUri = row.artUri,
            isVideo = item.isLocalVideo,
            cornerMaskColor = rowBg,
            modifier = Modifier.size(
                width = if (item.isLocalVideo) 64.dp else 48.dp,
                height = 48.dp,
            ),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = item.title,
                style = VoidOfflineTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = row.meta,
                style = if (isPlaying) VoidOfflineMetaPlayingStyle else VoidOfflineMetaNormalStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 52.dp)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onOpenMenu,
                ),
            contentAlignment = Alignment.Center,
        ) {
            VoidMoreDotsIcon()
        }
    }
}

/**
 * Exact translation of `hyprtube_selecci_n_m_ltiple_bento/code.html`:
 * Top X + count header + "Todo" pill, selectable tonal rows with 24dp primary check circles,
 * and Bottom 4-col Thumb Batch Action Dock (`Sonar | A cola | Lista | Salir`).
 */
@Composable
private fun VoidMultiSelectionScreen(
    items: List<VideoItem>,
    selectedIds: List<String>,
    onToggleSelect: (String) -> Unit,
    onSelectAllToggle: () -> Unit,
    onExit: () -> Unit,
    onBatchPlay: () -> Unit,
    onBatchQueue: () -> Unit,
    onBatchSaveToPlaylist: () -> Unit,
    onBatchClear: () -> Unit,
    bottomInsetPadding: PaddingValues,
) {
    val count = selectedIds.size
    val countLabel = if (count == 1) "1 seleccionada" else "$count seleccionadas"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = VoidDimens.PageMargin)
            .padding(top = 14.dp, bottom = bottomInsetPadding.calculateBottomPadding() + 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top Selection Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                VoidCircleIconButton(
                    icon = VoidIcons.Close,
                    contentDescription = "Cancelar selección",
                    border = false,
                    onClick = onExit,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = countLabel,
                        style = VoidTextStyles.HeadlineLgMobile,
                        color = VoidColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${items.size} DISPONIBLES EN LISTA",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.OnSurfaceVariant,
                    )
                }
            }
            VoidPillButton(
                text = "Todo",
                minHeight = 42.dp,
                onClick = onSelectAllToggle,
            )
        }

        // Selectable Media List
        val selectableRows = remember(items) { items.map(::buildVoidLocalRowUi) }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = selectableRows,
                key = { "sel_${it.item.videoId}" },
                contentType = { "sel_row" },
            ) { row ->
                val item = row.item
                val selected = item.videoId in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(66.dp)
                        .clip(VoidShapes.Xl)
                        .background(if (selected) VoidColors.SurfaceContainer else VoidColors.SurfaceContainerLow)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = { onToggleSelect(item.videoId) },
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (selected) VoidColors.Primary else VoidColors.SurfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = VoidIcons.Check,
                                contentDescription = null,
                                tint = VoidColors.OnPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    VoidLocalThumb(
                        artUri = row.artUri,
                        isVideo = item.isLocalVideo,
                        modifier = Modifier.size(44.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        BasicText(
                            text = item.title,
                            style = VoidOfflineTitleStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(
                            text = row.meta,
                            style = if (selected) VoidOfflineSelMetaSelectedStyle else VoidOfflineSelMetaNormalStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Bottom 4-Col Thumb Batch Action Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(VoidShapes.Xl)
                .background(VoidColors.SurfaceContainerLow)
                .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            VoidBatchDockButton(
                label = "Sonar",
                icon = VoidIcons.Play,
                primary = true,
                enabled = count > 0,
                onClick = onBatchPlay,
                modifier = Modifier.weight(1f),
            )
            VoidBatchDockButton(
                label = "A cola",
                icon = VoidIcons.Queue,
                enabled = count > 0,
                onClick = onBatchQueue,
                modifier = Modifier.weight(1f),
            )
            VoidBatchDockButton(
                label = "Lista",
                icon = VoidIcons.Plus,
                enabled = count > 0,
                onClick = onBatchSaveToPlaylist,
                modifier = Modifier.weight(1f),
            )
            VoidBatchDockButton(
                label = "Limpiar",
                icon = VoidIcons.Trash,
                contentColor = VoidColors.Error,
                onClick = onBatchClear,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VoidBatchDockButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    contentColor: Color = VoidColors.OnSurface,
) {
    val bg = if (primary) VoidColors.Primary else Color.Transparent
    val fg = when {
        primary -> VoidColors.OnPrimary
        !enabled -> VoidColors.OnSurfaceVariant
        else -> contentColor
    }
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(VoidShapes.Lg)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
        Text(text = label, style = VoidTextStyles.LabelXs, color = fg, maxLines = 1)
    }
}

@Composable
private fun VoidLocalPlaylistDetail(
    playlist: LocalPlaylist,
    importJob: PlaylistImportJob?,
    importTracks: List<PlaylistImportTrack>,
    currentPlayingId: String?,
    onBack: () -> Unit,
    onPlayAt: (Int, Boolean) -> Unit,
    onAddTracks: () -> Unit,
    onConvertToOnline: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (String) -> Unit,
    onOpenPendingTrack: (PlaylistImportTrack) -> Unit,
    onPauseImport: () -> Unit,
    onResumeImport: () -> Unit,
    onRetryFailed: () -> Unit,
    onOpenDownloads: () -> Unit,
    bottomInsetPadding: PaddingValues,
) {
    val pendingTracks = remember(importTracks) {
        importTracks.filter { !it.status.isReadyOffline }
    }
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
                Text(
                    text = "LOCAL · ${playlist.items.size} PISTAS",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.OnSurfaceVariant,
                )
            }
            VoidCircleIconButton(
                icon = VoidIcons.Plus,
                contentDescription = "Añadir pistas",
                onClick = onAddTracks,
            )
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
                VoidPillButton(
                    text = "Online",
                    minHeight = 40.dp,
                    onClick = onConvertToOnline,
                )
            }
            VoidPillButton(text = "Renombrar", minHeight = 40.dp, onClick = onRename)
        }

        if (importJob != null && !importJob.status.isFinished) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VoidDimens.PageMargin)
                    .clip(VoidShapes.Xl)
                    .background(VoidColors.SurfaceContainer)
                    .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "DESCARGANDO · ${importJob.readyCount}/${importJob.totalCount}",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.Secondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (importJob.status.isActive) {
                            VoidPillButton(text = "Pausar", minHeight = 32.dp, onClick = onPauseImport)
                        } else if (importJob.status == ImportJobStatus.PAUSED) {
                            VoidPillButton(text = "Reanudar", primary = true, minHeight = 32.dp, onClick = onResumeImport)
                        }
                        if (importJob.failedCount > 0) {
                            VoidPillButton(text = "Reintentar", minHeight = 32.dp, onClick = onRetryFailed)
                        }
                        VoidPillButton(text = "Ver", minHeight = 32.dp, onClick = onOpenDownloads)
                    }
                }
                VoidLinearProgress(progress = importJob.progressFraction)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = VoidDimens.PageMargin,
                end = VoidDimens.PageMargin,
                bottom = bottomInsetPadding.calculateBottomPadding() + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(playlist.items, key = { idx, it -> "${it.videoId}_$idx" }) { idx, item ->
                val isPlaying = item.videoId == currentPlayingId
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
                    VoidLocalThumb(
                        artUri = item.normalizedThumbnailUrl,
                        isVideo = item.isLocalVideo,
                        modifier = Modifier.size(44.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = VoidTextStyles.TitleMd,
                            color = VoidColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOfNotNull(item.channel.takeIf { it.isNotBlank() }, item.displayDuration.takeIf { it.isNotBlank() }).joinToString(" · "),
                            style = VoidTextStyles.LabelSm,
                            color = VoidColors.OnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { onRemoveTrack(item.videoId) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = VoidIcons.Close,
                            contentDescription = "Quitar de la playlist",
                            tint = VoidColors.OnSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            if (pendingTracks.isNotEmpty()) {
                item(key = "void_pending_hdr") {
                    Text(
                        text = "PENDIENTES DE DESCARGA (${pendingTracks.size})",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.OnSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(pendingTracks, key = { "pend_${it.id}" }) { pTrack ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(VoidShapes.Lg)
                            .background(VoidColors.SurfaceContainerLow)
                            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Lg)
                            .clickable { onOpenPendingTrack(pTrack) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pTrack.title, style = VoidTextStyles.BodyMd, color = VoidColors.Secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pTrack.artists.ifBlank { "Pendiente" }, style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant, maxLines = 1)
                        }
                        Text("Opciones", style = VoidTextStyles.LabelXs, color = VoidColors.Secondary)
                    }
                }
            }

            item(key = "void_delete_pl") {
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
private fun VoidLocalThumb(
    artUri: String,
    isVideo: Boolean,
    cornerMaskColor: Color = VoidColors.SurfaceContainerLow,
    modifier: Modifier = Modifier,
) {
    val isLocalScheme = artUri.startsWith(LocalArtworkHelper.SCHEME)
    if (!isLocalScheme && artUri.isNotBlank()) {
        AsyncImage(
            model = artUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .clip(VoidShapes.Md)
                .background(VoidColors.SurfaceContainer),
        )
        return
    }
    val context = LocalContext.current
    val initialMem = remember(artUri) {
        if (isLocalScheme) LocalArtworkHelper.getMemoryThumb(artUri) else null
    }
    var loadedBitmap by remember(artUri) { mutableStateOf<ImageBitmap?>(initialMem) }
    if (loadedBitmap == null && isLocalScheme) {
        LaunchedEffect(artUri) {
            if (LocalArtworkHelper.isUserScrolling) delay(45L)
            loadedBitmap = LocalArtworkHelper.loadThumbForList(context, artUri)
        }
    }
    val bmp = loadedBitmap ?: if (isLocalScheme) {
        LocalArtworkHelper.getSharedPlaceholderImageBitmap()
    } else {
        LocalArtworkHelper.getSharedFallbackImageBitmap(isVideo)
    }
    // Zero-clip RRect rounding: draws center-cropped bitmap directly and masks only the 4 corners
    // using a cached Path (zero RenderNode clipToOutline / saveLayer overhead during 60fps flings!).
    Spacer(
        modifier = modifier.drawWithCache {
            val radiusPx = 12.dp.toPx()
            val fullRect = Rect(0f, 0f, size.width, size.height)
            val cornerMask = Path().apply {
                op(
                    Path().apply { addRect(fullRect) },
                    Path().apply { addRoundRect(RoundRect(fullRect, CornerRadius(radiusPx, radiusPx))) },
                    PathOperation.Difference,
                )
            }
            val dstW = size.width.toInt().coerceAtLeast(1)
            val dstH = size.height.toInt().coerceAtLeast(1)
            onDrawBehind {
                val srcW = bmp.width
                val srcH = bmp.height
                if (srcW > 0 && srcH > 0) {
                    val scale = maxOf(size.width / srcW, size.height / srcH)
                    val cropW = (size.width / scale).toInt().coerceIn(1, srcW)
                    val cropH = (size.height / scale).toInt().coerceIn(1, srcH)
                    val cropX = ((srcW - cropW) / 2).coerceAtLeast(0)
                    val cropY = ((srcH - cropH) / 2).coerceAtLeast(0)
                    drawImage(
                        image = bmp,
                        srcOffset = IntOffset(cropX, cropY),
                        srcSize = IntSize(cropW, cropH),
                        dstSize = IntSize(dstW, dstH),
                    )
                    drawPath(path = cornerMask, color = cornerMaskColor)
                }
            }
        },
    )
}
