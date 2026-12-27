package dev.jon.hyprtube.ui.offline

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.local.LocalArtworkHelper
import dev.jon.hyprtube.local.LocalMediaScanner
import dev.jon.hyprtube.local.LocalMediaState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.ImportJobStatus
import dev.jon.hyprtube.model.ImportTrackStatus
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.AkiraScreenTitleStrip
import dev.jon.hyprtube.ui.components.AkiraTagBadge
import dev.jon.hyprtube.ui.components.AkiraTopBrandHeader
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprProgressBar
import dev.jon.hyprtube.ui.components.fadingHorizontalEdge
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprBrushes
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.HyprTypography
import dev.jon.hyprtube.ui.theme.akiraCardSurface
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.formatTwoDigits
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape
import java.util.Locale

private val LocalThumbShape = RoundedCornerShape(HyprDimens.ThumbRadius)
private val LocalRowTitleNormalStyle = HyprTypography.titleMedium.copy(color = HyprColors.TextPrimary)
private val LocalRowTitlePlayingStyle = HyprTypography.titleMedium.copy(color = HyprColors.TextWhite)
private val LocalRowMetaNormalStyle = HyprTypography.bodySmall.copy(color = HyprColors.TextSecondary)
private val LocalRowMetaPlayingStyle = HyprTypography.bodySmall.copy(color = HyprColors.BrandStart)
private val AkiraRowTitleNormalStyle = AkiraTextStyles.BodyMd.copy(color = AkiraColors.OnSurface)
private val AkiraRowTitlePlayingStyle = AkiraTextStyles.BodyMd.copy(color = AkiraColors.Secondary)
private val AkiraRowMetaNormalStyle = AkiraTextStyles.LabelSm.copy(color = AkiraColors.OnSurfaceVariant)
private val AkiraRowMetaPlayingStyle = AkiraTextStyles.LabelSm.copy(color = AkiraColors.Secondary)
private val AkiraRowIndexCrimsonStyle = AkiraTextStyles.LabelSm.copy(color = AkiraColors.Primary)
private val AkiraRowIndexCyanStyle = AkiraTextStyles.LabelSm.copy(color = AkiraColors.Secondary)
private val AkiraRowIndexYellowStyle = AkiraTextStyles.LabelSm.copy(color = AkiraColors.Tertiary)
private val AkiraRowSelectionOrderStyle = AkiraTextStyles.LabelMd.copy(color = AkiraColors.OnPrimary)

@Immutable
private data class LocalTrackUiRow(
    val item: VideoItem,
    val artUri: String,
    val meta: String,
)

private fun buildAudioRowMeta(item: VideoItem): String {
    val ch = item.channel
    val dur = item.displayDuration
    return when {
        ch.isNotBlank() && dur.isNotBlank() -> "$ch · $dur"
        ch.isNotBlank() -> ch
        else -> dur
    }
}

private fun buildVideoRowMeta(item: VideoItem): String {
    val parts = ArrayList<String>(3)
    if (item.channel.isNotBlank()) parts.add(item.channel)
    val dur = item.displayDuration
    if (dur.isNotBlank()) parts.add(dur)
    if (item.viewsText.isNotBlank() && !item.channel.contains(item.viewsText)) parts.add(item.viewsText)
    return parts.joinToString(" · ")
}

/**
 * Ultra-lightweight 3-dot vertical overflow icon drawn directly in Draw phase (3 circles).
 * Eliminates per-row `rememberVectorPainter` subcomposition overhead during fast LazyColumn flings.
 */
@Composable
private fun CompactMoreDotsIcon(
    tint: Color = HyprColors.TextSecondary,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier
            .size(18.dp)
            .drawBehind {
                val r = 1.5.dp.toPx()
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val step = 5.dp.toPx()
                drawCircle(color = tint, radius = r, center = Offset(cx, cy - step))
                drawCircle(color = tint, radius = r, center = Offset(cx, cy))
                drawCircle(color = tint, radius = r, center = Offset(cx, cy + step))
            },
    )
}

@Composable
private fun LocalThumbBox(
    artUri: String,
    isVideo: Boolean,
    cornerMaskColor: Color = HyprColors.Background,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val isLocalScheme = artUri.startsWith(LocalArtworkHelper.SCHEME)
    if (!isLocalScheme && artUri.isNotBlank()) {
        AsyncImage(
            model = artUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .then(if (isAkira) Modifier else Modifier.clip(LocalThumbShape))
                .background(if (isAkira) AkiraColors.SurfaceContainerHighest else HyprColors.SurfaceGlass),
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
            // If user is actively flinging past hundreds of rows, wait briefly so transient rows
            // cancel before touching disk or triggering mid-fling recompositions.
            if (LocalArtworkHelper.isUserScrolling) {
                delay(45L)
            }
            loadedBitmap = LocalArtworkHelper.loadThumbForList(context, artUri)
        }
    }

    val bmp = loadedBitmap ?: if (isLocalScheme) {
        LocalArtworkHelper.getSharedPlaceholderImageBitmap()
    } else {
        LocalArtworkHelper.getSharedFallbackImageBitmap(isVideo)
    }
    // Zero-clip Draw-phase rendering: Akira uses crisp square edges, Ambient uses cached corner-cutout
    // mask (identical 10dp rounded look without RenderNode clipToOutline / saveLayer cost during flings!).
    Spacer(
        modifier = modifier.drawWithCache {
            val radiusPx = HyprDimens.ThumbRadius.toPx()
            val cornerMask = if (!isAkira) {
                val fullRect = Rect(0f, 0f, size.width, size.height)
                Path().apply {
                    op(
                        Path().apply { addRect(fullRect) },
                        Path().apply { addRoundRect(RoundRect(fullRect, CornerRadius(radiusPx, radiusPx))) },
                        PathOperation.Difference,
                    )
                }
            } else {
                null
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
                    if (cornerMask != null) {
                        drawPath(path = cornerMask, color = cornerMaskColor)
                    }
                }
            }
        },
    )
}

@Composable
fun OfflineScreen(
    isWideLayout: Boolean,
    isActiveTabProvider: () -> Boolean = { true },
    localState: LocalMediaState,
    settings: AppSettings,
    playlists: List<LocalPlaylist>,
    importJobs: List<PlaylistImportJob> = emptyList(),
    observeImportTracks: (String) -> Flow<List<PlaylistImportTrack>> = { flowOf(emptyList()) },
    openPlaylistIdOverride: String? = null,
    onOpenPlaylistIdConsumed: () -> Unit = {},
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
    onOpenImportPlaylist: () -> Unit = {},
    onConvertPlaylistToOnline: (LocalPlaylist) -> Unit = {},
    onOpenPendingTrack: (PlaylistImportTrack) -> Unit = {},
    onPauseImportJob: (String) -> Unit = {},
    onResumeImportJob: (String) -> Unit = {},
    onRetryFailedImportJob: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenRenamePlaylist: (LocalPlaylist) -> Unit,
    onDeletePlaylist: (LocalPlaylist) -> Unit,
    onOpenAddTracksToPlaylist: (LocalPlaylist) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onReorderPlaylist: (String, List<String>) -> Unit,
    onOpenQueue: (() -> Unit)? = null,
    bottomInsetPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (isVoidTheme()) {
        VoidOfflineScreen(
            isWideLayout = isWideLayout,
            isActiveTabProvider = isActiveTabProvider,
            localState = localState,
            settings = settings,
            playlists = playlists,
            importJobs = importJobs,
            observeImportTracks = observeImportTracks,
            openPlaylistIdOverride = openPlaylistIdOverride,
            onOpenPlaylistIdConsumed = onOpenPlaylistIdConsumed,
            favorites = favorites,
            favoriteIds = favoriteIds,
            currentPlayingId = currentPlayingId,
            onRequestMediaPermission = onRequestMediaPermission,
            onOpenFolderScanner = onOpenFolderScanner,
            onOpenSortSheet = onOpenSortSheet,
            onOpenTrackMenu = onOpenTrackMenu,
            onRescanNow = onRescanNow,
            onPlayQueue = onPlayQueue,
            onPlayOfflineSong = onPlayOfflineSong,
            onOpenLocalPlaylist = onOpenLocalPlaylist,
            onPlayLocalVideo = onPlayLocalVideo,
            onPlayNext = onPlayNext,
            onEnqueue = onEnqueue,
            onEnqueueAll = onEnqueueAll,
            onToggleFavorite = onToggleFavorite,
            onOpenSaveToPlaylist = onOpenSaveToPlaylist,
            onOpenCreatePlaylist = onOpenCreatePlaylist,
            onOpenImportPlaylist = onOpenImportPlaylist,
            onConvertPlaylistToOnline = onConvertPlaylistToOnline,
            onOpenPendingTrack = onOpenPendingTrack,
            onPauseImportJob = onPauseImportJob,
            onResumeImportJob = onResumeImportJob,
            onRetryFailedImportJob = onRetryFailedImportJob,
            onOpenDownloads = onOpenDownloads,
            onOpenRenamePlaylist = onOpenRenamePlaylist,
            onDeletePlaylist = onDeletePlaylist,
            onOpenAddTracksToPlaylist = onOpenAddTracksToPlaylist,
            onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
            onReorderPlaylist = onReorderPlaylist,
            onOpenQueue = onOpenQueue,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }
    val isAkira = isAkiraTheme()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val localView = LocalView.current
    val imm = remember(localView) {
        localView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    }

    // Two primary tabs required: 0 = Música (scanned device music + favorites + playlists), 1 = Videos (HyprTube downloads only)
    var mediaTab by rememberSaveable { mutableIntStateOf(0) }
    // Sub-view inside Música: 0 = Canciones, 1 = Favoritos, 2 = Playlists
    var musicSubTab by rememberSaveable { mutableIntStateOf(0) }
    var activePlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(openPlaylistIdOverride) {
        if (!openPlaylistIdOverride.isNullOrBlank()) {
            mediaTab = 0
            musicSubTab = 2
            activePlaylistId = openPlaylistIdOverride
            onOpenPlaylistIdConsumed()
        }
    }
    val importJobsByPlaylistId = remember(importJobs) { importJobs.associateBy { it.playlistId } }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var isFilterFocused by remember { mutableStateOf(false) }
    var videosOnlyFavorites by rememberSaveable { mutableStateOf(false) }

    // Ordered multi-selection state (persists across search queries so user can search Artist A, select, search Artist B, select!)
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }

    fun dismissFilterKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        imm?.hideSoftInputFromWindow(localView.windowToken, 0)
        isFilterFocused = false
    }

    fun clearSelection() {
        selectionMode = false
        selectedIds.clear()
    }

    fun toggleSelection(videoId: String) {
        if (videoId in selectedIds) {
            selectedIds.remove(videoId)
            if (selectedIds.isEmpty()) selectionMode = false
        } else {
            selectionMode = true
            selectedIds.add(videoId)
        }
    }

    LaunchedEffect(mediaTab, musicSubTab, videosOnlyFavorites) {
        clearSelection()
    }

    DisposableEffect(Unit) {
        onDispose {
            LocalArtworkHelper.isUserScrolling = false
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

    // Isolated BackHandler + scroll-flag guard so changing tabs NEVER recomposes OfflineScreen!
    OfflineActiveTabGuards(
        isActiveTabProvider = isActiveTabProvider,
        hasLocalBackAction = isFilterFocused ||
            filterQuery.isNotBlank() ||
            selectionMode ||
            (mediaTab == 0 && musicSubTab == 2 && activePlaylist != null && !isWideLayout),
        onBack = {
            when {
                isFilterFocused -> dismissFilterKeyboard()
                filterQuery.isNotBlank() -> {
                    filterQuery = ""
                    dismissFilterKeyboard()
                }
                selectionMode -> clearSelection()
                activePlaylist != null -> activePlaylistId = null
            }
        },
    )

    val audioById = remember(localState.audioTracks) {
        localState.audioTracks.associateBy { it.videoId }
    }

    val localAudioFavorites = remember(favorites, audioById, settings.localSortField, settings.localSortDirection) {
        val enriched = favorites
            .filter { it.isLocal && !it.isLocalVideo }
            .map { fav -> audioById[fav.videoId] ?: fav }
        if (enriched.size <= 1) {
            enriched
        } else {
            LocalMediaScanner.sortLocalItems(enriched, settings.localSortField, settings.localSortDirection)
        }
    }

    // Full unfiltered lookup maps so selected songs NEVER vanish when changing or clearing the search filter!
    val allSelectableAudioById = remember(localState.audioTracks, localAudioFavorites) {
        val map = LinkedHashMap<String, VideoItem>(localState.audioTracks.size + localAudioFavorites.size)
        localState.audioTracks.forEach { map[it.videoId] = it }
        localAudioFavorites.forEach { map.putIfAbsent(it.videoId, it) }
        map
    }
    val allSelectableVideosById = remember(localState.appVideos) {
        localState.appVideos.associateBy { it.videoId }
    }

    val filteredAudio = remember(localState.audioTracks, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            localState.audioTracks
        } else {
            localState.audioTracks.filter {
                it.title.lowercase(Locale.ROOT).contains(q) ||
                    it.channel.lowercase(Locale.ROOT).contains(q) ||
                    it.album.lowercase(Locale.ROOT).contains(q) ||
                    it.folderPath.lowercase(Locale.ROOT).contains(q)
            }
        }
    }

    val filteredFavoriteAudio = remember(localAudioFavorites, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            localAudioFavorites
        } else {
            localAudioFavorites.filter {
                it.title.lowercase(Locale.ROOT).contains(q) ||
                    it.channel.lowercase(Locale.ROOT).contains(q) ||
                    it.album.lowercase(Locale.ROOT).contains(q) ||
                    it.folderPath.lowercase(Locale.ROOT).contains(q)
            }
        }
    }

    val favoriteVideosCount = remember(localState.appVideos, favoriteIds) {
        localState.appVideos.count { it.videoId in favoriteIds }
    }

    val filteredVideos = remember(
        localState.appVideos,
        filterQuery,
        videosOnlyFavorites,
        favoriteIds,
        settings.localSortField,
        settings.localSortDirection,
    ) {
        val base = if (videosOnlyFavorites) {
            localState.appVideos.filter { it.videoId in favoriteIds }
        } else {
            localState.appVideos
        }
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        val matched = if (q.isEmpty()) {
            base
        } else {
            base.filter {
                it.title.lowercase(Locale.ROOT).contains(q) ||
                    it.channel.lowercase(Locale.ROOT).contains(q)
            }
        }
        LocalMediaScanner.sortLocalItems(matched, settings.localSortField, settings.localSortDirection)
    }

    val filteredAudioRows = remember(filteredAudio) {
        filteredAudio.map { LocalTrackUiRow(it, it.normalizedThumbnailUrl, buildAudioRowMeta(it)) }
    }

    val filteredFavoriteAudioRows = remember(filteredFavoriteAudio) {
        filteredFavoriteAudio.map { LocalTrackUiRow(it, it.normalizedThumbnailUrl, buildAudioRowMeta(it)) }
    }

    val filteredVideoRows = remember(filteredVideos) {
        filteredVideos.map { LocalTrackUiRow(it, it.normalizedThumbnailUrl, buildVideoRowMeta(it)) }
    }

    val selectionExtraBottom = if (selectionMode) (if (isAkira) 118.dp else 60.dp) else 0.dp

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isAkira && !isWideLayout) Modifier else Modifier.padding(top = if (isWideLayout) 6.dp else 10.dp)),
            verticalArrangement = Arrangement.spacedBy(if (isWideLayout) 8.dp else 10.dp),
        ) {
            if (isAkira) {
                if (selectionMode) {
                    val isVideosMode = mediaTab == 1
                    val currentVisibleList = when {
                        isVideosMode -> filteredVideos
                        musicSubTab == 1 -> filteredFavoriteAudio
                        else -> filteredAudio
                    }
                    val allVisibleSelected = currentVisibleList.isNotEmpty() &&
                        currentVisibleList.all { it.videoId in selectedIds }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AkiraColors.SurfaceContainerLow)
                            .drawBehind {
                                drawLine(
                                    color = AkiraColors.Secondary,
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = 2.dp.toPx(),
                                )
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(AkiraShapes.Sm)
                                    .background(AkiraColors.SurfaceContainer)
                                    .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                                    .clickable { clearSelection() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(AkiraIcons.Close, contentDescription = "Cancelar selección", tint = AkiraColors.OnSurface, modifier = Modifier.size(16.dp))
                            }
                            Column {
                                Text("MODO // SELECCIÓN", style = AkiraTextStyles.LabelSm, color = AkiraColors.Secondary)
                                Text(
                                    "${formatTwoDigits(selectedIds.size)} SELECCIONADAS",
                                    style = AkiraTextStyles.HeadlineSm,
                                    color = AkiraColors.OnSurface,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(AkiraShapes.Sm)
                                .background(AkiraColors.SurfaceContainer)
                                .border(1.dp, AkiraColors.Secondary, AkiraShapes.Sm)
                                .clickable {
                                    if (allVisibleSelected) selectedIds.clear()
                                    else currentVisibleList.forEach { t -> if (t.videoId !in selectedIds) selectedIds.add(t.videoId) }
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (allVisibleSelected) "NINGUNA" else "TODO",
                                style = AkiraTextStyles.LabelSm,
                                color = AkiraColors.Secondary,
                            )
                        }
                    }
                } else {
                    if (!isWideLayout && !(mediaTab == 0 && musicSubTab == 2 && activePlaylist != null)) {
                        AkiraTopBrandHeader(onOpenQueue = onOpenQueue)
                    }
                    if (!(mediaTab == 0 && musicSubTab == 2 && activePlaylist != null && !isWideLayout)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = HyprDimens.ScreenMarginH),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AkiraScreenTitleStrip(
                                title = "OFFLINE",
                                telemetry = "BÓVEDA // LOCAL",
                                accentColor = AkiraColors.Secondary,
                                telemetryColor = AkiraColors.Tertiary,
                            )
                            OfflineSegmentedTabs(
                                selectedTab = mediaTab,
                                musicCount = localState.audioTracks.size,
                                videoCount = localState.appVideos.size,
                                onSelectTab = { mediaTab = it },
                            )
                        }
                    }
                }
            } else {
            // Compact single-row Header in BOTH portrait & landscape (Carpetas moved to Ajustes!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HyprDimens.ScreenMarginH),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Offline",
                    style = MaterialTheme.typography.headlineSmall,
                    color = HyprColors.TextPrimary,
                )
                OfflineSegmentedTabs(
                    selectedTab = mediaTab,
                    musicCount = localState.audioTracks.size,
                    videoCount = localState.appVideos.size,
                    onSelectTab = { mediaTab = it },
                )
            }
            }

            if (mediaTab == 0) {
                // ======================== TAB 1: MÚSICA OFFLINE ========================
                if (!localState.hasAudioPermission) {
                    PermissionEmptyCard(
                        title = "Escanea tu música offline",
                        subtitle = "Concede acceso al audio del dispositivo para reproducir tus canciones, omitir notas de voz de WhatsApp y armar playlists.",
                        buttonLabel = "Conceder permiso y escanear",
                        onAction = onRequestMediaPermission,
                    )
                } else if (musicSubTab == 2 && activePlaylist != null && !isWideLayout) {
                    // Portrait Playlist Detail View
                    val detailImportTracksFlow = remember(activePlaylist.id) { observeImportTracks(activePlaylist.id) }
                    val detailImportTracks by detailImportTracksFlow.collectAsState(initial = emptyList())
                    PlaylistDetailPane(
                        playlist = activePlaylist,
                        importJob = importJobsByPlaylistId[activePlaylist.id],
                        importTracks = detailImportTracks,
                        showBackButton = true,
                        favoriteIds = favoriteIds,
                        currentPlayingId = currentPlayingId,
                        onBack = { activePlaylistId = null },
                        onPlayPlaylist = { startIdx, shuffle ->
                            onOpenLocalPlaylist(activePlaylist.items, startIdx, shuffle, activePlaylist.name, activePlaylist.id)
                        },
                        onAddTracks = { onOpenAddTracksToPlaylist(activePlaylist) },
                        onConvertToOnline = { onConvertPlaylistToOnline(activePlaylist) },
                        onOpenPendingTrack = onOpenPendingTrack,
                        onPauseImportJob = { onPauseImportJob(activePlaylist.id) },
                        onResumeImportJob = { onResumeImportJob(activePlaylist.id) },
                        onRetryFailedImportJob = { onRetryFailedImportJob(activePlaylist.id) },
                        onOpenDownloads = onOpenDownloads,
                        onRename = { onOpenRenamePlaylist(activePlaylist) },
                        onDelete = {
                            onDeletePlaylist(activePlaylist)
                            activePlaylistId = null
                        },
                        onRemoveTrack = { vid -> onRemoveTrackFromPlaylist(activePlaylist.id, vid) },
                        onReorder = { orderedIds -> onReorderPlaylist(activePlaylist.id, orderedIds) },
                        onPlayNext = onPlayNext,
                        onEnqueue = onEnqueue,
                        onToggleFavorite = onToggleFavorite,
                        bottomInsetPadding = bottomInsetPadding,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    val activeAudioList = if (musicSubTab == 1) filteredFavoriteAudio else filteredAudio

                    // Single compact toolbar row: Search + View Dropdown (Canciones / Favoritos / Playlists + actions) + Sort
                    if (musicSubTab == 0 || musicSubTab == 1) {
                        val isFavoritesTab = musicSubTab == 1

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = HyprDimens.ScreenMarginH),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OfflineFilterPill(
                                query = filterQuery,
                                placeholder = if (isFavoritesTab) "Buscar favs…" else "Buscar…",
                                onQueryChange = { filterQuery = it },
                                onFocusChanged = { isFilterFocused = it },
                                onSearchDone = ::dismissFilterKeyboard,
                                modifier = Modifier.weight(1f),
                            )
                            OfflineMusicViewDropdownPill(
                                selectedSubTab = musicSubTab,
                                songsCount = localState.audioTracks.size,
                                favoritesCount = localAudioFavorites.size,
                                playlistsCount = playlists.size,
                                hasTracks = activeAudioList.isNotEmpty(),
                                selectionMode = selectionMode,
                                onSelectSubTab = {
                                    dismissFilterKeyboard()
                                    musicSubTab = it
                                },
                                onPlayAll = {
                                    dismissFilterKeyboard()
                                    if (activeAudioList.isNotEmpty()) onPlayQueue(activeAudioList, 0, false, false)
                                },
                                onShuffleAll = {
                                    dismissFilterKeyboard()
                                    if (activeAudioList.isNotEmpty()) onPlayQueue(activeAudioList, 0, true, false)
                                },
                                onToggleSelectMode = {
                                    dismissFilterKeyboard()
                                    if (selectionMode) clearSelection() else selectionMode = true
                                },
                            )
                            OfflineSortPill(
                                label = settings.localSortField.compactPillLabel(settings.localSortDirection),
                                onClick = {
                                    dismissFilterKeyboard()
                                    onOpenSortSheet()
                                },
                            )
                        }
                    } else {
                        // Playlists sub-view compact row: View Dropdown + Nueva playlist button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = HyprDimens.ScreenMarginH),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OfflineMusicViewDropdownPill(
                                selectedSubTab = musicSubTab,
                                songsCount = localState.audioTracks.size,
                                favoritesCount = localAudioFavorites.size,
                                playlistsCount = playlists.size,
                                hasTracks = false,
                                selectionMode = false,
                                onSelectSubTab = { musicSubTab = it },
                                onPlayAll = {},
                                onShuffleAll = {},
                                onToggleSelectMode = {},
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (BuildConfig.ENABLE_DOWNLOADS) {
                                    HyprChip(
                                        text = "Importar",
                                        selected = false,
                                        leadingIcon = HyprIcons.Download,
                                        onClick = onOpenImportPlaylist,
                                    )
                                }
                                HyprChip(
                                    text = "Nueva",
                                    selected = true,
                                    leadingIcon = HyprIcons.Plus,
                                    onClick = onOpenCreatePlaylist,
                                )
                            }
                        }
                    }

                    if (musicSubTab == 0 || musicSubTab == 1) {
                        val isFavoritesTab = musicSubTab == 1

                    when {
                        !isFavoritesTab && localState.isScanning && localState.audioTracks.isEmpty() -> {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = HyprColors.BrandStart,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Text(
                                        text = "Escaneando música en tus carpetas…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = HyprColors.TextSecondary,
                                    )
                                }
                            }
                        }

                        activeAudioList.isEmpty() -> {
                            when {
                                filterQuery.isNotBlank() -> PermissionEmptyCard(
                                    title = "Sin coincidencias",
                                    subtitle = "No hay canciones que coincidan con \"$filterQuery\".",
                                    buttonLabel = "Limpiar filtro",
                                    onAction = { filterQuery = "" },
                                )
                                isFavoritesTab -> PermissionEmptyCard(
                                    title = "Sin canciones favoritas",
                                    subtitle = "Toca el corazón en el reproductor o en el menú de cualquier canción local para guardarla aquí.",
                                    buttonLabel = "Ver todas las canciones",
                                    onAction = { musicSubTab = 0 },
                                )
                                else -> PermissionEmptyCard(
                                    title = "Sin música visible",
                                    subtitle = "Revisa tus carpetas activas o el filtro de duración mínima (${settings.localMinDurationSec} s).",
                                    buttonLabel = "Configurar carpetas",
                                    onAction = onOpenFolderScanner,
                                )
                            }
                        }

                        isWideLayout -> {
                            val activeAudioRows = if (musicSubTab == 1) filteredFavoriteAudioRows else filteredAudioRows
                            val gridState = rememberLazyGridState()
                            val context = LocalContext.current
                            LaunchedEffect(gridState) {
                                snapshotFlow { gridState.isScrollInProgress }
                                    .distinctUntilChanged()
                                    .collect { scrolling ->
                                        LocalArtworkHelper.isUserScrolling = scrolling
                                    }
                            }
                            LaunchedEffect(gridState, activeAudioRows) {
                                if (activeAudioRows.isEmpty()) return@LaunchedEffect
                                val pageSize = LocalArtworkHelper.SECTION_SIZE
                                snapshotFlow { gridState.firstVisibleItemIndex / pageSize }
                                    .distinctUntilChanged()
                                    .collectLatest { section ->
                                        if (LocalArtworkHelper.isUserScrolling) delay(80L)
                                        withContext(Dispatchers.IO) {
                                            val curStart = (section * pageSize).coerceIn(0, activeAudioRows.size)
                                            val curEnd = ((section + 1) * pageSize).coerceAtMost(activeAudioRows.size)
                                            val nextEnd = ((section + 2) * pageSize).coerceAtMost(activeAudioRows.size)
                                            val prevStart = ((section - 1) * pageSize).coerceAtLeast(0)
                                            val orderedUris = ArrayList<String>(pageSize * 3)
                                            for (i in curStart until curEnd) orderedUris.add(activeAudioRows[i].artUri)
                                            for (i in curEnd until nextEnd) orderedUris.add(activeAudioRows[i].artUri)
                                            for (i in prevStart until curStart) orderedUris.add(activeAudioRows[i].artUri)
                                            LocalArtworkHelper.preloadSectionIntoRam(context, orderedUris, allowColdExtract = true)
                                        }
                                    }
                            }
                            val offlineLayout = LocalHyprLayout.current
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = offlineLayout.offlineGridMinCardWidth),
                                contentPadding = PaddingValues(
                                    start = offlineLayout.screenMarginH,
                                    end = offlineLayout.screenMarginH,
                                    bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp + selectionExtraBottom,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) {
                                itemsIndexed(
                                    items = activeAudioRows,
                                    key = { _, row -> row.item.videoId },
                                    contentType = { _, _ -> "local_audio" },
                                ) { idx, row ->
                                    val item = row.item
                                    val isSelected = selectionMode && item.videoId in selectedIds
                                    val selOrder = if (isSelected) {
                                        selectedIds.indexOf(item.videoId).takeIf { it >= 0 }?.plus(1)
                                    } else {
                                        null
                                    }
                                    HyprLocalAudioRow(
                                        row = row,
                                        rowIndex = idx,
                                        isFavorite = item.videoId in favoriteIds,
                                        showFavoriteHeart = isFavoritesTab,
                                        isCurrentlyPlaying = item.videoId == currentPlayingId,
                                        selectionMode = selectionMode,
                                        isSelected = isSelected,
                                        selectionOrder = selOrder,
                                        onClick = {
                                            if (selectionMode) {
                                                toggleSelection(item.videoId)
                                            } else {
                                                onPlayOfflineSong(activeAudioList, idx)
                                            }
                                        },
                                        onLongClick = { toggleSelection(item.videoId) },
                                        onToggleFavorite = { onToggleFavorite(item) },
                                        onOpenMenu = { onOpenTrackMenu(item) { toggleSelection(item.videoId) } },
                                    )
                                }
                            }
                        }

                        else -> {
                            val activeAudioRows = if (musicSubTab == 1) filteredFavoriteAudioRows else filteredAudioRows
                            val listState = rememberLazyListState()
                            val context = LocalContext.current
                            LaunchedEffect(listState) {
                                snapshotFlow { listState.isScrollInProgress }
                                    .distinctUntilChanged()
                                    .collect { scrolling ->
                                        LocalArtworkHelper.isUserScrolling = scrolling
                                    }
                            }
                            LaunchedEffect(listState, activeAudioRows) {
                                if (activeAudioRows.isEmpty()) return@LaunchedEffect
                                val pageSize = LocalArtworkHelper.SECTION_SIZE
                                snapshotFlow { listState.firstVisibleItemIndex / pageSize }
                                    .distinctUntilChanged()
                                    .collectLatest { section ->
                                        if (LocalArtworkHelper.isUserScrolling) delay(80L)
                                        withContext(Dispatchers.IO) {
                                            val curStart = (section * pageSize).coerceIn(0, activeAudioRows.size)
                                            val curEnd = ((section + 1) * pageSize).coerceAtMost(activeAudioRows.size)
                                            val nextEnd = ((section + 2) * pageSize).coerceAtMost(activeAudioRows.size)
                                            val prevStart = ((section - 1) * pageSize).coerceAtLeast(0)
                                            val orderedUris = ArrayList<String>(pageSize * 3)
                                            for (i in curStart until curEnd) orderedUris.add(activeAudioRows[i].artUri)
                                            for (i in curEnd until nextEnd) orderedUris.add(activeAudioRows[i].artUri)
                                            for (i in prevStart until curStart) orderedUris.add(activeAudioRows[i].artUri)
                                            LocalArtworkHelper.preloadSectionIntoRam(context, orderedUris, allowColdExtract = true)
                                        }
                                    }
                            }
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = HyprDimens.ScreenMarginH,
                                    end = HyprDimens.ScreenMarginH,
                                    bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp + selectionExtraBottom,
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) {
                                itemsIndexed(
                                    items = activeAudioRows,
                                    key = { _, row -> row.item.videoId },
                                    contentType = { _, _ -> "local_audio" },
                                ) { idx, row ->
                                    val item = row.item
                                    val isSelected = selectionMode && item.videoId in selectedIds
                                    val selOrder = if (isSelected) {
                                        selectedIds.indexOf(item.videoId).takeIf { it >= 0 }?.plus(1)
                                    } else {
                                        null
                                    }
                                    HyprLocalAudioRow(
                                        row = row,
                                        rowIndex = idx,
                                        isFavorite = item.videoId in favoriteIds,
                                        showFavoriteHeart = isFavoritesTab,
                                        isCurrentlyPlaying = item.videoId == currentPlayingId,
                                        selectionMode = selectionMode,
                                        isSelected = isSelected,
                                        selectionOrder = selOrder,
                                        onClick = {
                                            if (selectionMode) {
                                                toggleSelection(item.videoId)
                                            } else {
                                                onPlayOfflineSong(activeAudioList, idx)
                                            }
                                        },
                                        onLongClick = { toggleSelection(item.videoId) },
                                        onToggleFavorite = { onToggleFavorite(item) },
                                        onOpenMenu = { onOpenTrackMenu(item) { toggleSelection(item.videoId) } },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Playlists Sub-view (Responsive: 2-pane split in landscape/wide, list in portrait)
                    if (playlists.isEmpty()) {
                        PermissionEmptyCard(
                            title = "Aún no tienes playlists",
                            subtitle = "Crea playlists personalizadas, selecciona canciones para armarlas y reordénalas a tu gusto.",
                            buttonLabel = "Crear primera playlist",
                            onAction = onOpenCreatePlaylist,
                        )
                    } else if (isWideLayout) {
                        val effectiveSelected = activePlaylist ?: playlists.first()
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = HyprDimens.ScreenMarginH),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(0.42f).fillMaxHeight(),
                            ) {
                                items(playlists, key = { it.id }) { pl ->
                                    PlaylistCard(
                                        playlist = pl,
                                        importJob = importJobsByPlaylistId[pl.id],
                                        selected = pl.id == effectiveSelected.id,
                                        onClick = { activePlaylistId = pl.id },
                                        onPlay = {
                                            onOpenLocalPlaylist(pl.items, 0, false, pl.name, pl.id)
                                        },
                                        onShuffle = {
                                            onOpenLocalPlaylist(pl.items, 0, true, pl.name, pl.id)
                                        },
                                        onConvertToOnline = { onConvertPlaylistToOnline(pl) },
                                        onRename = { onOpenRenamePlaylist(pl) },
                                        onDelete = { onDeletePlaylist(pl) },
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(0.58f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(HyprDimens.CardRadius))
                                    .background(HyprColors.SurfaceGlass)
                                    .padding(top = 10.dp),
                            ) {
                                val wideTracksFlow = remember(effectiveSelected.id) { observeImportTracks(effectiveSelected.id) }
                                val wideTracks by wideTracksFlow.collectAsState(initial = emptyList())
                                PlaylistDetailPane(
                                    playlist = effectiveSelected,
                                    importJob = importJobsByPlaylistId[effectiveSelected.id],
                                    importTracks = wideTracks,
                                    showBackButton = false,
                                    favoriteIds = favoriteIds,
                                    currentPlayingId = currentPlayingId,
                                    onBack = {},
                                    onPlayPlaylist = { startIdx, shuffle ->
                                        onOpenLocalPlaylist(effectiveSelected.items, startIdx, shuffle, effectiveSelected.name, effectiveSelected.id)
                                    },
                                    onAddTracks = { onOpenAddTracksToPlaylist(effectiveSelected) },
                                    onConvertToOnline = { onConvertPlaylistToOnline(effectiveSelected) },
                                    onOpenPendingTrack = onOpenPendingTrack,
                                    onPauseImportJob = { onPauseImportJob(effectiveSelected.id) },
                                    onResumeImportJob = { onResumeImportJob(effectiveSelected.id) },
                                    onRetryFailedImportJob = { onRetryFailedImportJob(effectiveSelected.id) },
                                    onOpenDownloads = onOpenDownloads,
                                    onRename = { onOpenRenamePlaylist(effectiveSelected) },
                                    onDelete = { onDeletePlaylist(effectiveSelected) },
                                    onRemoveTrack = { vid -> onRemoveTrackFromPlaylist(effectiveSelected.id, vid) },
                                    onReorder = { orderedIds -> onReorderPlaylist(effectiveSelected.id, orderedIds) },
                                    onPlayNext = onPlayNext,
                                    onEnqueue = onEnqueue,
                                    onToggleFavorite = onToggleFavorite,
                                    bottomInsetPadding = bottomInsetPadding,
                                    modifier = Modifier.fillMaxSize(),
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
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                            items(playlists, key = { it.id }) { pl ->
                                PlaylistCard(
                                    playlist = pl,
                                    importJob = importJobsByPlaylistId[pl.id],
                                    selected = false,
                                    onClick = { activePlaylistId = pl.id },
                                    onPlay = {
                                        onOpenLocalPlaylist(pl.items, 0, false, pl.name, pl.id)
                                    },
                                    onShuffle = {
                                        onOpenLocalPlaylist(pl.items, 0, true, pl.name, pl.id)
                                    },
                                    onConvertToOnline = { onConvertPlaylistToOnline(pl) },
                                    onRename = { onOpenRenamePlaylist(pl) },
                                    onDelete = { onDeletePlaylist(pl) },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // ======================== TAB 2: VIDEOS OFFLINE (SOLO DESCARGADOS DESDE LA APP) ========================
            if (!localState.hasVideoPermission && localState.appVideos.isEmpty()) {
                PermissionEmptyCard(
                    title = "Videos descargados offline",
                    subtitle = "Concede acceso para listar únicamente los videos descargados con HyprTube en Movies/HyprTube.",
                    buttonLabel = "Conceder permiso",
                    onAction = onRequestMediaPermission,
                )
            } else {
                // Single compact toolbar row for Videos: Search + View Dropdown + Sort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HyprDimens.ScreenMarginH),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OfflineFilterPill(
                        query = filterQuery,
                        placeholder = "Buscar video…",
                        onQueryChange = { filterQuery = it },
                        onFocusChanged = { isFilterFocused = it },
                        onSearchDone = ::dismissFilterKeyboard,
                        modifier = Modifier.weight(1f),
                    )
                    OfflineVideoViewDropdownPill(
                        onlyFavorites = videosOnlyFavorites,
                        totalCount = localState.appVideos.size,
                        favoritesCount = favoriteVideosCount,
                        hasVideos = filteredVideos.isNotEmpty(),
                        selectionMode = selectionMode,
                        isScanning = localState.isScanning,
                        onSelectFavoritesOnly = {
                            dismissFilterKeyboard()
                            videosOnlyFavorites = it
                        },
                        onPlayAll = {
                            dismissFilterKeyboard()
                            if (filteredVideos.isNotEmpty()) onPlayQueue(filteredVideos, 0, false, true)
                        },
                        onToggleSelectMode = {
                            dismissFilterKeyboard()
                            if (selectionMode) clearSelection() else selectionMode = true
                        },
                        onRescan = {
                            dismissFilterKeyboard()
                            onRescanNow()
                        },
                    )
                    OfflineSortPill(
                        label = settings.localSortField.compactPillLabel(settings.localSortDirection),
                        onClick = {
                            dismissFilterKeyboard()
                            onOpenSortSheet()
                        },
                    )
                }

                if (filteredVideos.isEmpty()) {
                    if (videosOnlyFavorites) {
                        PermissionEmptyCard(
                            title = "Sin videos favoritos",
                            subtitle = "Toca el corazón en un video descargado para guardarlo en favoritos.",
                            buttonLabel = "Ver todos los videos",
                            onAction = { videosOnlyFavorites = false },
                        )
                    } else {
                        PermissionEmptyCard(
                            title = "Sin videos descargados",
                            subtitle = "Aquí solo aparecen los videos MP4/WebM descargados desde HyprTube (Movies/HyprTube).",
                            buttonLabel = "Actualizar lista",
                            onAction = onRescanNow,
                        )
                    }
                } else if (isWideLayout) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 240.dp),
                        contentPadding = PaddingValues(
                            start = HyprDimens.ScreenMarginH,
                            end = HyprDimens.ScreenMarginH,
                            bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp + selectionExtraBottom,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        itemsIndexed(filteredVideos, key = { _, item -> item.videoId }) { idx, item ->
                            HyprLocalVideoGridCard(
                                item = item,
                                isFavorite = item.videoId in favoriteIds,
                                isCurrentlyPlaying = item.videoId == currentPlayingId,
                                selectionMode = selectionMode,
                                isSelected = item.videoId in selectedIds,
                                onClick = {
                                    if (selectionMode) {
                                        toggleSelection(item.videoId)
                                    } else {
                                        onPlayLocalVideo(item)
                                    }
                                },
                                onLongClick = { toggleSelection(item.videoId) },
                                onPlayNext = { onPlayNext(item) },
                                onEnqueue = { onEnqueue(item) },
                                onAddToPlaylist = { onOpenSaveToPlaylist(listOf(item)) },
                                onToggleFavorite = { onToggleFavorite(item) },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = HyprDimens.ScreenMarginH,
                            end = HyprDimens.ScreenMarginH,
                            bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp + selectionExtraBottom,
                        ),
                        verticalArrangement = Arrangement.spacedBy(HyprDimens.SectionGap),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = filteredVideoRows,
                            key = { _, row -> row.item.videoId },
                            contentType = { _, _ -> "local_video" },
                        ) { idx, row ->
                            val item = row.item
                            HyprLocalVideoRow(
                                row = row,
                                isFavorite = item.videoId in favoriteIds,
                                showFavoriteHeart = videosOnlyFavorites,
                                isCurrentlyPlaying = item.videoId == currentPlayingId,
                                selectionMode = selectionMode,
                                isSelected = item.videoId in selectedIds,
                                selectionOrder = selectedIds.indexOf(item.videoId).takeIf { it >= 0 }?.plus(1),
                                onClick = {
                                    if (selectionMode) {
                                        toggleSelection(item.videoId)
                                    } else {
                                        onPlayLocalVideo(item)
                                    }
                                },
                                onLongClick = { toggleSelection(item.videoId) },
                                onToggleFavorite = { onToggleFavorite(item) },
                                onOpenMenu = { onOpenTrackMenu(item) { toggleSelection(item.videoId) } },
                            )
                        }
                        item(key = "videos_scope_note") {
                            Text(
                                text = "Mostrando únicamente videos descargados en Movies/HyprTube",
                                style = MaterialTheme.typography.bodySmall,
                                color = HyprColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
        } // End main Column

        // Compact floating bottom selection dock: preserves 100% list visibility & persists selections across searches!
        if (selectionMode) {
            val isVideosMode = mediaTab == 1
            val currentVisibleList = when {
                isVideosMode -> filteredVideos
                musicSubTab == 1 -> filteredFavoriteAudio
                else -> filteredAudio
            }
            val selectedItems = if (isVideosMode) {
                selectedIds.mapNotNull { allSelectableVideosById[it] }
            } else {
                selectedIds.mapNotNull { allSelectableAudioById[it] }
            }
            val allVisibleSelected = currentVisibleList.isNotEmpty() &&
                currentVisibleList.all { it.videoId in selectedIds }

            FloatingSelectionDock(
                selectedCount = selectedItems.size,
                allVisibleSelected = allVisibleSelected,
                hasVisibleItems = currentVisibleList.isNotEmpty(),
                onSelectAllVisible = {
                    currentVisibleList.forEach { track ->
                        if (track.videoId !in selectedIds) selectedIds.add(track.videoId)
                    }
                },
                onClearAll = { selectedIds.clear() },
                onClose = ::clearSelection,
                onPlaySelected = { shuffle ->
                    if (selectedItems.isNotEmpty()) {
                        dismissFilterKeyboard()
                        if (isVideosMode) {
                            onPlayQueue(selectedItems, 0, shuffle, true)
                        } else {
                            onOpenLocalPlaylist(selectedItems, 0, shuffle, "Selección", "")
                        }
                        clearSelection()
                    }
                },
                onSavePlaylist = {
                    if (selectedItems.isNotEmpty()) {
                        dismissFilterKeyboard()
                        onOpenSaveToPlaylist(selectedItems)
                        clearSelection()
                    }
                },
                onEnqueueSelected = {
                    if (selectedItems.isNotEmpty()) {
                        dismissFilterKeyboard()
                        onEnqueueAll(selectedItems)
                        clearSelection()
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = HyprDimens.ScreenMarginH,
                        end = HyprDimens.ScreenMarginH,
                        bottom = if (isAkira) {
                            (bottomInsetPadding.calculateBottomPadding() - 10.dp).coerceAtLeast(6.dp)
                        } else {
                            bottomInsetPadding.calculateBottomPadding() + 6.dp
                        },
                    ),
            )
        }
    }
}

@Composable
private fun OfflineActiveTabGuards(
    isActiveTabProvider: () -> Boolean,
    hasLocalBackAction: Boolean,
    onBack: () -> Unit,
) {
    val active = isActiveTabProvider()
    LaunchedEffect(active) {
        if (!active) LocalArtworkHelper.isUserScrolling = false
    }
    BackHandler(enabled = active && hasLocalBackAction, onBack = onBack)
}

@Composable
private fun OfflineSegmentedTabs(
    selectedTab: Int,
    musicCount: Int,
    videoCount: Int,
    onSelectTab: (Int) -> Unit,
) {
    if (isAkiraTheme()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                0 to "MÚSICA ($musicCount)",
                1 to "VIDEOS (${formatTwoDigits(videoCount)})",
            ).forEach { (tabId, label) ->
                val selected = selectedTab == tabId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(AkiraShapes.Sm)
                        .background(if (selected) AkiraColors.Primary else AkiraColors.SurfaceContainer)
                        .then(
                            if (!selected) Modifier.border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                            else Modifier
                        )
                        .clickable { onSelectTab(tabId) }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = AkiraTextStyles.LabelMd,
                        color = if (selected) AkiraColors.OnPrimary else AkiraColors.OnSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(HyprDimens.PillRadius))
            .background(HyprColors.SurfaceGlass),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OfflineSegmentOption(
            label = if (musicCount > 0) "Música ($musicCount)" else "Música",
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
        )
        OfflineSegmentOption(
            label = if (videoCount > 0) "Videos ($videoCount)" else "Videos",
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
        )
    }
}

@Composable
private fun OfflineSegmentOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(HyprDimens.PillRadius)
    Box(
        modifier = Modifier
            .clip(shape)
            .then(
                if (selected) {
                    Modifier
                        .background(HyprColors.ChipSelectedBg)
                        .border(HyprDimens.ChipSelectedBorder, HyprBrushes.BrandHorizontal, shape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = HyprColors.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun OfflineMusicViewDropdownPill(
    selectedSubTab: Int,
    songsCount: Int,
    favoritesCount: Int,
    playlistsCount: Int,
    hasTracks: Boolean,
    selectionMode: Boolean,
    onSelectSubTab: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onToggleSelectMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val isAkira = isAkiraTheme()
    val shape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.PillRadius)
    val label = when (selectedSubTab) {
        1 -> if (isAkira) "FAVORITOS" else "Favoritos"
        2 -> if (isAkira) "PLAYLISTS ($playlistsCount)" else "Playlists ($playlistsCount)"
        else -> if (isAkira) "CANCIONES" else "Canciones"
    }
    val isFiltered = selectedSubTab != 0

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 42.dp)
                .clip(shape)
                .background(
                    when {
                        isAkira -> AkiraColors.SurfaceContainerHigh
                        isFiltered -> HyprColors.ChipSelectedBg
                        else -> HyprColors.SurfaceGlass
                    }
                )
                .then(
                    when {
                        isAkira -> Modifier.border(1.dp, if (isFiltered) AkiraColors.Primary else AkiraColors.Secondary, shape)
                        isFiltered -> Modifier.border(1.dp, HyprBrushes.BrandHorizontal, shape)
                        else -> Modifier
                    }
                )
                .clickable { expanded = true }
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) (if (isFiltered) AkiraColors.Primary else AkiraColors.Secondary) else HyprColors.TextPrimary,
                maxLines = 1,
            )
            Icon(
                imageVector = if (isAkira) AkiraIcons.ChevronDown else HyprIcons.ChevronDown,
                contentDescription = "Cambiar vista",
                tint = if (isAkira) (if (isFiltered) AkiraColors.Primary else AkiraColors.Secondary) else if (isFiltered) HyprColors.BrandStart else HyprColors.TextSecondary,
                modifier = Modifier.size(14.dp),
            )
        }

        if (expanded) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.SheetBg,
            border = BorderStroke(1.dp, if (isAkira) AkiraColors.Outline else HyprColors.SubtleDivider),
        ) {
            val activeTint = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart
            val normalTint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (isAkira) "CANCIONES ($songsCount)" else "Canciones ($songsCount)",
                        style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium,
                        color = if (selectedSubTab == 0) activeTint else normalTint,
                        fontWeight = if (selectedSubTab == 0) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = { expanded = false; onSelectSubTab(0) },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (isAkira) "FAVORITOS ($favoritesCount)" else "Favoritos ($favoritesCount)",
                        style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium,
                        color = if (selectedSubTab == 1) activeTint else normalTint,
                        fontWeight = if (selectedSubTab == 1) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = { expanded = false; onSelectSubTab(1) },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (isAkira) "PLAYLISTS ($playlistsCount)" else "Playlists ($playlistsCount)",
                        style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium,
                        color = if (selectedSubTab == 2) activeTint else normalTint,
                        fontWeight = if (selectedSubTab == 2) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = { expanded = false; onSelectSubTab(2) },
            )
            if (selectedSubTab != 2 && hasTracks) {
                HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)
                DropdownMenuItem(
                    text = { Text(if (isAkira) "REPRODUCIR TODO" else "Reproducir todo", style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium, color = normalTint) },
                    onClick = { expanded = false; onPlayAll() },
                )
                DropdownMenuItem(
                    text = { Text(if (isAkira) "ALEATORIO" else "Aleatorio", style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium, color = normalTint) },
                    onClick = { expanded = false; onShuffleAll() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (selectionMode) {
                                if (isAkira) "SALIR DE SELECCIÓN" else "Salir de selección"
                            } else {
                                if (isAkira) "SELECCIONAR VARIAS" else "Seleccionar varias"
                            },
                            style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium,
                            color = if (isAkira) AkiraColors.Primary else HyprColors.BrandStart,
                        )
                    },
                    onClick = { expanded = false; onToggleSelectMode() },
                )
            }
        }
        }
    }
}

@Composable
private fun OfflineVideoViewDropdownPill(
    onlyFavorites: Boolean,
    totalCount: Int,
    favoritesCount: Int,
    hasVideos: Boolean,
    selectionMode: Boolean,
    isScanning: Boolean,
    onSelectFavoritesOnly: (Boolean) -> Unit,
    onPlayAll: () -> Unit,
    onToggleSelectMode: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    var expanded by remember { mutableStateOf(false) }
    val shape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.PillRadius)
    val label = if (onlyFavorites) "Favoritos" else "Todos"

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 42.dp)
                .then(
                    if (isAkira) {
                        Modifier.akiraCardSurface(
                            background = AkiraColors.SurfaceContainer,
                            borderColor = if (onlyFavorites) AkiraColors.Primary else AkiraColors.Secondary,
                        )
                    } else {
                        Modifier
                            .clip(shape)
                            .background(if (onlyFavorites) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
                            .then(
                                if (onlyFavorites) {
                                    Modifier.border(1.dp, HyprBrushes.BrandHorizontal, shape)
                                } else {
                                    Modifier
                                }
                            )
                    }
                )
                .clickable { expanded = true }
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (isAkira) label.uppercase() else label,
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) (if (onlyFavorites) AkiraColors.Primary else AkiraColors.Secondary) else HyprColors.TextPrimary,
                maxLines = 1,
            )
            Icon(
                imageVector = HyprIcons.ChevronDown,
                contentDescription = "Filtrar videos",
                tint = if (isAkira) (if (onlyFavorites) AkiraColors.Primary else AkiraColors.Secondary) else if (onlyFavorites) HyprColors.BrandStart else HyprColors.TextSecondary,
                modifier = Modifier.size(14.dp),
            )
        }

        if (expanded) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.SheetBg,
            border = BorderStroke(1.dp, if (isAkira) AkiraColors.Outline else HyprColors.SubtleDivider),
        ) {
            val activeTint = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart
            val normalTint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (isAkira) "TODOS ($totalCount)" else "Todos ($totalCount)",
                        style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium,
                        color = if (!onlyFavorites) activeTint else normalTint,
                        fontWeight = if (!onlyFavorites) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = { expanded = false; onSelectFavoritesOnly(false) },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (isAkira) "FAVORITOS ($favoritesCount)" else "Favoritos ($favoritesCount)",
                        style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium,
                        color = if (onlyFavorites) activeTint else normalTint,
                        fontWeight = if (onlyFavorites) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = { expanded = false; onSelectFavoritesOnly(true) },
            )
            HorizontalDivider(color = if (isAkira) AkiraColors.OutlineVariant else HyprColors.SubtleDivider)
            if (hasVideos) {
                DropdownMenuItem(
                    text = { Text(if (isAkira) "REPRODUCIR TODO" else "Reproducir todo", style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.bodyMedium, color = normalTint) },
                    onClick = { expanded = false; onPlayAll() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (selectionMode) "Salir de selección" else "Seleccionar varios",
                            color = HyprColors.BrandStart,
                        )
                    },
                    onClick = { expanded = false; onToggleSelectMode() },
                )
            }
            DropdownMenuItem(
                text = { Text(if (isScanning) "Actualizando…" else "Actualizar", color = HyprColors.TextSecondary) },
                onClick = { expanded = false; onRescan() },
            )
        }
        }
    }
}

@Composable
private fun OfflineSortPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val shape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.PillRadius)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .clip(shape)
            .background(if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SurfaceGlass)
            .then(if (isAkira) Modifier.border(1.dp, AkiraColors.OutlineVariant, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = if (isAkira) AkiraIcons.Sort else HyprIcons.Sort,
            contentDescription = "Ordenar",
            tint = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = if (isAkira) label.uppercase() else label,
            style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
            color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun OfflineFilterPill(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit = {},
    onSearchDone: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val shape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.PillRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 42.dp)
            .clip(shape)
            .background(if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SurfaceGlass)
            .then(if (isAkira) Modifier.border(1.dp, AkiraColors.Outline, shape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (isAkira) AkiraIcons.Search else HyprIcons.Search,
            contentDescription = null,
            tint = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
            modifier = Modifier.size(15.dp),
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = if (isAkira) "FILTRAR PISTA O ARTISTA..." else placeholder,
                    style = if (isAkira) AkiraTextStyles.BodySm else MaterialTheme.typography.bodyMedium,
                    color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                ),
                cursorBrush = SolidColor(if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchDone() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChanged(it.isFocused) },
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isAkira) AkiraIcons.Close else HyprIcons.Close,
                    contentDescription = "Limpiar",
                    tint = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/**
 * Compact single-row floating bottom dock for multi-select actions.
 * Keeps 100% of the song/search list visible while giving one-tap access to Play, Shuffle, Queue, and Save Playlist.
 */
@Composable
private fun FloatingSelectionDock(
    selectedCount: Int,
    allVisibleSelected: Boolean,
    hasVisibleItems: Boolean,
    onSelectAllVisible: () -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit,
    onPlaySelected: (Boolean) -> Unit,
    onSavePlaylist: () -> Unit,
    onEnqueueSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isAkiraTheme()) {
        val chamferSm = rememberCyberChamferSmShape(8.dp)
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(AkiraColors.SurfaceContainerLow)
                .border(1.dp, AkiraColors.Primary, AkiraShapes.Sm)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "REPRODUCIR" to { onPlaySelected(false) },
                    "ALEATORIO" to { onPlaySelected(true) },
                    "ENCOLAR" to onEnqueueSelected,
                ).forEach { (lbl, action) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(AkiraShapes.Sm)
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, AkiraColors.Outline, AkiraShapes.Sm)
                            .clickable(enabled = selectedCount > 0, onClick = action),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = lbl,
                            style = AkiraTextStyles.LabelSm,
                            color = if (selectedCount > 0) AkiraColors.OnSurface else AkiraColors.Outline,
                            maxLines = 1,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(chamferSm)
                    .background(if (selectedCount > 0) AkiraColors.Primary else AkiraColors.SurfaceContainerHighest)
                    .clickable(enabled = selectedCount > 0, onClick = onSavePlaylist),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = AkiraIcons.Plus,
                    contentDescription = null,
                    tint = if (selectedCount > 0) AkiraColors.OnPrimary else AkiraColors.OnSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "CREAR PLAYLIST CON SELECCIÓN ($selectedCount)",
                    style = AkiraTextStyles.LabelMd,
                    color = if (selectedCount > 0) AkiraColors.OnPrimary else AkiraColors.OnSurfaceVariant,
                )
            }
        }
        return
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(HyprColors.MiniPlayerBg)
            .border(1.dp, androidx.compose.ui.graphics.Color(0x26FFFFFF), shape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = HyprIcons.Close,
                contentDescription = "Salir de selección",
                tint = HyprColors.TextSecondary,
                modifier = Modifier.size(17.dp),
            )
        }

        Text(
            text = "$selectedCount",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = HyprColors.TextPrimary,
            maxLines = 1,
        )

        if (hasVisibleItems) {
            Text(
                text = if (allVisibleSelected) "Ning." else "Todo",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = HyprColors.TextSecondary,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (allVisibleSelected) onClearAll() else onSelectAllVisible()
                    }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        SelectionDockIconButton(
            icon = HyprIcons.Play,
            contentDescription = "Reproducir seleccionadas",
            enabled = selectedCount > 0,
            accent = false,
            onClick = { onPlaySelected(false) },
        )
        SelectionDockIconButton(
            icon = HyprIcons.Shuffle,
            contentDescription = "Reproducir en aleatorio",
            enabled = selectedCount > 0,
            accent = false,
            onClick = { onPlaySelected(true) },
        )
        SelectionDockIconButton(
            icon = HyprIcons.QueueMusic,
            contentDescription = "Añadir a cola / playlist actual",
            enabled = selectedCount > 0,
            accent = false,
            onClick = onEnqueueSelected,
        )
        SelectionDockIconButton(
            icon = HyprIcons.PlaylistAdd,
            contentDescription = "Guardar en playlist",
            enabled = selectedCount > 0,
            accent = true,
            onClick = onSavePlaylist,
        )
    }
}

@Composable
private fun SelectionDockIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val btnShape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(btnShape)
            .background(if (accent && enabled) HyprColors.SurfaceGlass else androidx.compose.ui.graphics.Color.Transparent)
            .then(
                if (accent && enabled) {
                    Modifier.border(1.dp, androidx.compose.ui.graphics.Color(0x28FFFFFF), btnShape)
                } else {
                    Modifier
                }
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> HyprColors.TextSecondary.copy(alpha = 0.4f)
                accent -> HyprColors.TextWhite
                else -> HyprColors.TextPrimary
            },
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HyprLocalAudioRow(
    row: LocalTrackUiRow,
    rowIndex: Int = 0,
    isFavorite: Boolean,
    showFavoriteHeart: Boolean = false,
    isCurrentlyPlaying: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    selectionOrder: Int?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = row.item
    val isAkira = isAkiraTheme()
    if (isAkira) {
        val accentColor = AkiraColors.rowAccent(rowIndex)
        val indexStyle = when (rowIndex % 3) {
            0 -> AkiraRowIndexCrimsonStyle
            1 -> AkiraRowIndexCyanStyle
            else -> AkiraRowIndexYellowStyle
        }
        val bg = when {
            isSelected || isCurrentlyPlaying -> AkiraColors.SurfaceContainerHigh
            else -> AkiraColors.SurfaceContainer
        }
        val borderColor = when {
            isSelected -> AkiraColors.Primary
            isCurrentlyPlaying -> AkiraColors.Secondary
            else -> AkiraColors.OutlineVariant
        }
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(62.dp)
                .akiraCardSurface(
                    background = bg,
                    borderColor = borderColor,
                    leftAccentColor = if (!selectionMode) accentColor else null,
                    leftAccentWidth = 2.dp,
                )
                .combinedClickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selectionMode) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .akiraCardSurface(
                            background = if (isSelected) AkiraColors.Primary else AkiraColors.SurfaceContainerLow,
                            borderColor = if (isSelected) AkiraColors.Primary else AkiraColors.Outline,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected && selectionOrder != null) {
                        BasicText(
                            text = selectionOrder.toString(),
                            style = AkiraRowSelectionOrderStyle,
                        )
                    }
                }
            } else {
                BasicText(
                    text = formatTwoDigits((rowIndex + 1).coerceAtMost(999)),
                    style = indexStyle,
                    modifier = Modifier.width(24.dp),
                )
            }

            LocalThumbBox(
                artUri = row.artUri,
                isVideo = false,
                modifier = Modifier.size(46.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                BasicText(
                    text = item.title,
                    style = if (isCurrentlyPlaying) AkiraRowTitlePlayingStyle else AkiraRowTitleNormalStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.meta.isNotBlank()) {
                    BasicText(
                        text = row.meta,
                        style = if (isCurrentlyPlaying || isSelected) AkiraRowMetaPlayingStyle else AkiraRowMetaNormalStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!selectionMode) {
                if (showFavoriteHeart) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(interactionSource = null, indication = null, onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFavorite) AkiraIcons.HeartFilled else AkiraIcons.Heart,
                            contentDescription = if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                            tint = if (isFavorite) AkiraColors.Primary else AkiraColors.OnSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 48.dp)
                        .clickable(interactionSource = null, indication = null, onClick = onOpenMenu),
                    contentAlignment = Alignment.Center,
                ) {
                    CompactMoreDotsIcon(tint = AkiraColors.OnSurfaceVariant)
                }
            }
        }
        return
    }
    val rowModifier = if (isSelected) {
        modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(LocalThumbShape)
            .background(HyprColors.ChipSelectedBg)
            .border(1.dp, HyprBrushes.BrandHorizontal, LocalThumbShape)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 6.dp)
    } else {
        modifier
            .fillMaxWidth()
            .height(60.dp)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
    ) {
        if (selectionMode) {
            SelectionBadge(selected = isSelected, orderNumber = selectionOrder)
        }

        LocalThumbBox(
            artUri = row.artUri,
            isVideo = false,
            modifier = Modifier.size(54.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BasicText(
                text = item.title,
                style = if (isCurrentlyPlaying) LocalRowTitlePlayingStyle else LocalRowTitleNormalStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.meta.isNotBlank()) {
                BasicText(
                    text = row.meta,
                    style = if (isCurrentlyPlaying) LocalRowMetaPlayingStyle else LocalRowMetaNormalStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (!selectionMode) {
            if (showFavoriteHeart) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(interactionSource = null, indication = null, onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isFavorite) HyprIcons.HeartFilled else HyprIcons.Heart,
                        contentDescription = if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                        tint = if (isFavorite) HyprColors.BrandEnd else HyprColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 48.dp)
                    .clickable(interactionSource = null, indication = null, onClick = onOpenMenu),
                contentAlignment = Alignment.CenterEnd,
            ) {
                CompactMoreDotsIcon()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HyprLocalVideoRow(
    row: LocalTrackUiRow,
    isFavorite: Boolean,
    showFavoriteHeart: Boolean = false,
    isCurrentlyPlaying: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    selectionOrder: Int?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val item = row.item
    val rowModifier = if (isSelected) {
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(LocalThumbShape)
            .background(HyprColors.ChipSelectedBg)
            .border(1.dp, HyprBrushes.BrandHorizontal, LocalThumbShape)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 6.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
    ) {
        if (selectionMode) {
            SelectionBadge(selected = isSelected, orderNumber = selectionOrder)
        }
        LocalThumbBox(
            artUri = row.artUri,
            isVideo = true,
            modifier = Modifier
                .width(HyprDimens.VideoThumbW)
                .height(HyprDimens.VideoThumbH),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrentlyPlaying) HyprColors.TextWhite else HyprColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.meta.isNotBlank()) {
                Text(
                    text = row.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCurrentlyPlaying) HyprColors.BrandStart else HyprColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!selectionMode) {
            if (showFavoriteHeart) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(interactionSource = null, indication = null, onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isFavorite) HyprIcons.HeartFilled else HyprIcons.Heart,
                        contentDescription = if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                        tint = if (isFavorite) HyprColors.BrandEnd else HyprColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 48.dp)
                    .clickable(interactionSource = null, indication = null, onClick = onOpenMenu),
                contentAlignment = Alignment.CenterEnd,
            ) {
                CompactMoreDotsIcon()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HyprLocalVideoGridCard(
    item: VideoItem,
    isFavorite: Boolean,
    isCurrentlyPlaying: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayNext: () -> Unit,
    onEnqueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(HyprDimens.CardRadius))
            .background(if (isSelected) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
            .then(
                if (isSelected || isCurrentlyPlaying) {
                    Modifier.border(
                        HyprDimens.ChipSelectedBorder,
                        HyprBrushes.BrandHorizontal,
                        RoundedCornerShape(HyprDimens.CardRadius),
                    )
                } else {
                    Modifier
                }
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(HyprColors.SheetBg),
        ) {
            AsyncImage(
                model = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            if (selectionMode) {
                Box(modifier = Modifier.align(Alignment.TopStart).padding(6.dp)) {
                    SelectionBadge(selected = isSelected, orderNumber = null)
                }
            }
        }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    item.displayDuration.takeIf { it.isNotBlank() },
                    item.viewsText.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = HyprColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!selectionMode) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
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
                        DropdownMenuItem(
                            text = { Text("Reproducir siguiente", color = HyprColors.TextPrimary) },
                            onClick = { menuExpanded = false; onPlayNext() },
                        )
                        DropdownMenuItem(
                            text = { Text("Añadir a la cola", color = HyprColors.TextPrimary) },
                            onClick = { menuExpanded = false; onEnqueue() },
                        )
                        DropdownMenuItem(
                            text = { Text("Añadir a playlist", color = HyprColors.BrandStart) },
                            onClick = { menuExpanded = false; onAddToPlaylist() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (isFavorite) "Quitar favorito" else "Favorito", color = HyprColors.TextPrimary) },
                            onClick = { menuExpanded = false; onToggleFavorite() },
                        )
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: LocalPlaylist,
    importJob: PlaylistImportJob? = null,
    selected: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onConvertToOnline: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isAkira = isAkiraTheme()
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    val cardShape = if (isAkira) chamferSm else RoundedCornerShape(HyprDimens.CardRadius)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                when {
                    isAkira && selected -> AkiraColors.SurfaceContainerHigh
                    isAkira -> AkiraColors.SurfaceContainer
                    selected -> HyprColors.ChipSelectedBg
                    else -> HyprColors.SurfaceGlass
                }
            )
            .then(
                when {
                    isAkira -> Modifier
                        .border(1.dp, if (selected) AkiraColors.Primary else AkiraColors.OutlineVariant, cardShape)
                        .akiraLeftAccent(if (selected) AkiraColors.Primary else AkiraColors.Secondary, 3.dp)
                    selected -> Modifier.border(
                        HyprDimens.ChipSelectedBorder,
                        HyprBrushes.BrandHorizontal,
                        RoundedCornerShape(HyprDimens.CardRadius),
                    )
                    else -> Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
    ) {
        PlaylistCoverMosaic(items = playlist.items)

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
            val subText = if (importJob != null && (importJob.status.isActive || importJob.status == ImportJobStatus.PAUSED || importJob.pendingCount > 0)) {
                "Descargando ${importJob.readyCount}/${importJob.totalCount}" +
                    if (importJob.status == ImportJobStatus.PAUSED) " · Pausada" else ""
            } else {
                "${playlist.items.size} ${if (playlist.items.size == 1) "pista" else "pistas"}$durStr"
            }
            Text(
                text = subText,
                style = MaterialTheme.typography.bodySmall,
                color = if (importJob != null && importJob.status.isActive) HyprColors.BrandStart else HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (playlist.items.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(HyprColors.SurfaceGlass)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HyprIcons.Play,
                    contentDescription = "Reproducir playlist",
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
                    contentDescription = "Opciones de playlist",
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
                        text = { Text("Reproducir aleatorio", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onShuffle() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Pasar a Online (Streaming)", color = HyprColors.BrandStart) },
                    onClick = { menuExpanded = false; onConvertToOnline() },
                )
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

private fun resolveOfflineArtUri(item: VideoItem): String {
    val existing = item.normalizedThumbnailUrl
    if (existing.isNotBlank()) return existing
    if (item.isOfflineAudio && item.localUri.isNotBlank()) {
        val mediaId = LocalMediaScanner.extractCanonicalMediaId(item.localUri) ?: -1L
        if (mediaId > 0L) {
            return LocalArtworkHelper.buildAudioArtUri(
                mediaId = mediaId,
                contentUri = item.localUri,
                albumId = item.albumId,
                album = item.album,
                title = item.title,
            )
        }
    }
    return ""
}

@Composable
private fun PlaylistCoverMosaic(items: List<VideoItem>) {
    val covers = remember(items) { items.take(4).map { resolveOfflineArtUri(it) to it.isLocalVideo } }
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
            .background(HyprColors.SheetBg),
        contentAlignment = Alignment.Center,
    ) {
        when {
            covers.isEmpty() -> {
                Icon(
                    imageVector = HyprIcons.MusicNote,
                    contentDescription = null,
                    tint = HyprColors.BrandStart,
                    modifier = Modifier.size(24.dp),
                )
            }
            covers.size < 4 -> {
                LocalThumbBox(
                    artUri = covers.first().first,
                    isVideo = covers.first().second,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LocalThumbBox(
                            artUri = covers[0].first,
                            isVideo = covers[0].second,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        LocalThumbBox(
                            artUri = covers[1].first,
                            isVideo = covers[1].second,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LocalThumbBox(
                            artUri = covers[2].first,
                            isVideo = covers[2].second,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        LocalThumbBox(
                            artUri = covers[3].first,
                            isVideo = covers[3].second,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Playlist detail & interactive reordering view:
 * - Drag vertically on the drag handle (QueueHandle) to reorder live and persist to Room.
 * - Or enable "Reordenar" mode for crisp 1-tap Up/Down arrow controls alongside dragging.
 */
@Composable
private fun PlaylistDetailPane(
    playlist: LocalPlaylist,
    importJob: PlaylistImportJob? = null,
    importTracks: List<PlaylistImportTrack> = emptyList(),
    showBackButton: Boolean,
    favoriteIds: Set<String>,
    currentPlayingId: String?,
    onBack: () -> Unit,
    onPlayPlaylist: (Int, Boolean) -> Unit,
    onAddTracks: () -> Unit,
    onConvertToOnline: () -> Unit,
    onOpenPendingTrack: (PlaylistImportTrack) -> Unit,
    onPauseImportJob: () -> Unit,
    onResumeImportJob: () -> Unit,
    onRetryFailedImportJob: () -> Unit,
    onOpenDownloads: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    bottomInsetPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    var reorderMode by remember(playlist.id) { mutableStateOf(false) }
    val localOrder = remember(playlist.id) {
        mutableStateListOf<VideoItem>().apply { addAll(playlist.items) }
    }
    var draggingId by remember(playlist.id) { mutableStateOf<String?>(null) }
    var dragOffsetY by remember(playlist.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(playlist.items) {
        if (draggingId == null && localOrder.toList() != playlist.items) {
            localOrder.clear()
            localOrder.addAll(playlist.items)
        }
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val itemSlotPx = with(density) { 68.dp.toPx() }

    fun commitSwap(fromIdx: Int, toIdx: Int) {
        if (fromIdx !in localOrder.indices || toIdx !in localOrder.indices || fromIdx == toIdx) return
        val moved = localOrder.removeAt(fromIdx)
        localOrder.add(toIdx, moved)
        onReorder(localOrder.map { it.videoId })
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Playlist Header
        if (isAkira) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AkiraColors.SurfaceContainerLow)
                        .drawBehind {
                            drawLine(
                                color = AkiraColors.OutlineVariant,
                                start = Offset(0f, size.height),
                                end = Offset(size.width, size.height),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                        .padding(horizontal = HyprDimens.ScreenMarginH, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showBackButton) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(AkiraShapes.Sm)
                                .background(AkiraColors.SurfaceContainer)
                                .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                                .clickable(onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AkiraIcons.ArrowBack, contentDescription = "Volver", tint = AkiraColors.OnSurface, modifier = Modifier.size(18.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("PLAYLIST // LOCAL", style = AkiraTextStyles.LabelSm, color = AkiraColors.Secondary)
                        Text(
                            text = playlist.name.uppercase(),
                            style = AkiraTextStyles.HeadlineSm,
                            color = AkiraColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(AkiraShapes.Sm)
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                            .clickable(onClick = onRename),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AkiraIcons.Edit, contentDescription = "Renombrar", tint = AkiraColors.OnSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(AkiraShapes.Sm)
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AkiraIcons.Trash, contentDescription = "Eliminar", tint = AkiraColors.Error, modifier = Modifier.size(16.dp))
                    }
                }

                // Hero Mosaic Card matching `hyprtube_playlist_cyberpunk_akira`
                val durStr = if (playlist.totalDurationSec > 0) " · ${YouTubeUrlParser.formatDuration(playlist.totalDurationSec)}" else ""
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HyprDimens.ScreenMarginH)
                        .clip(AkiraShapes.Sm)
                        .background(AkiraColors.SurfaceContainer)
                        .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                        .akiraLeftAccent(AkiraColors.Primary, 4.dp)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlaylistCoverMosaic(items = playlist.items)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AkiraTagBadge(
                            text = "LOCAL AUDIO",
                            containerColor = AkiraColors.Tertiary,
                            contentColor = AkiraColors.OnTertiary,
                        )
                        Text(
                            text = playlist.name.uppercase(),
                            style = AkiraTextStyles.HeadlineSm,
                            color = AkiraColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatTwoDigits(localOrder.size)} PISTAS$durStr",
                            style = AkiraTextStyles.LabelSm,
                            color = AkiraColors.Secondary,
                        )
                    }
                }
            }
        } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyprDimens.ScreenMarginH),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showBackButton) {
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
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleLarge,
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
                    text = "${localOrder.size} ${if (localOrder.size == 1) "pista" else "pistas"}$durStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                )
            }
        }
        }

        // Action chips — symmetric subtle fading-edge overflow aligned flush to ScreenMarginH
        val actionsRowState = rememberLazyListState()
        val actionsScrollable by remember(actionsRowState) {
            derivedStateOf { actionsRowState.canScrollBackward || actionsRowState.canScrollForward }
        }
        val fadeInset = 8.dp
        val outerMargin = (HyprDimens.ScreenMarginH - fadeInset).coerceAtLeast(0.dp)
        LazyRow(
            state = actionsRowState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = outerMargin)
                .fadingHorizontalEdge(
                    enabled = actionsScrollable,
                    edgeWidth = 12.dp,
                ),
            contentPadding = PaddingValues(horizontal = fadeInset),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            if (localOrder.isNotEmpty()) {
                item(key = "pl_play") {
                    HyprChip(
                        text = "Reproducir",
                        selected = true,
                        leadingIcon = HyprIcons.Play,
                        onClick = { onPlayPlaylist(0, false) },
                    )
                }
                item(key = "pl_shuffle") {
                    HyprChip(
                        text = "Aleatorio",
                        selected = false,
                        leadingIcon = HyprIcons.Shuffle,
                        onClick = { onPlayPlaylist(0, true) },
                    )
                }
            }
            item(key = "pl_add") {
                HyprChip(
                    text = "Añadir",
                    selected = false,
                    leadingIcon = HyprIcons.Plus,
                    onClick = onAddTracks,
                )
            }
            if (localOrder.size > 1) {
                item(key = "pl_reorder") {
                    HyprChip(
                        text = if (reorderMode) "Guardar orden" else "Reordenar",
                        selected = reorderMode,
                        leadingIcon = HyprIcons.QueueHandle,
                        onClick = { reorderMode = !reorderMode },
                    )
                }
            }
            item(key = "pl_online") {
                HyprChip(
                    text = "Pasar a Online",
                    selected = false,
                    leadingIcon = HyprIcons.Library,
                    onClick = onConvertToOnline,
                )
            }
            item(key = "pl_rename") {
                HyprChip(
                    text = "Renombrar",
                    selected = false,
                    onClick = onRename,
                )
            }
            item(key = "pl_delete") {
                HyprChip(
                    text = "Eliminar",
                    selected = false,
                    onClick = onDelete,
                )
            }
        }

        val pendingImportTracks = remember(importTracks) {
            importTracks.filter { !it.status.isReadyOffline }
        }

        if (importJob != null && (importJob.status.isActive || importJob.status == ImportJobStatus.PAUSED || importJob.failedCount > 0)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HyprDimens.ScreenMarginH)
                    .clip(RoundedCornerShape(HyprDimens.CardRadius))
                    .background(HyprColors.SurfaceGlass)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = buildString {
                        append("Descargando: ${importJob.readyCount} / ${importJob.totalCount}")
                        if (importJob.linkedExistingCount > 0) append(" · ${importJob.linkedExistingCount} ya en tu teléfono")
                        if (importJob.failedCount > 0) append(" · ${importJob.failedCount} error")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextPrimary,
                )
                HyprProgressBar(progress = importJob.progressFraction)
                if (importJob.status == ImportJobStatus.PAUSED && importJob.pauseReason.isNotBlank()) {
                    Text(
                        text = importJob.pauseReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = HyprColors.BrandEnd,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (importJob.status.isActive) {
                        HyprChip(text = "Pausar", selected = false, onClick = onPauseImportJob)
                    } else if (importJob.status == ImportJobStatus.PAUSED || importJob.pendingCount > 0) {
                        HyprChip(text = "Reanudar", selected = true, onClick = onResumeImportJob)
                    }
                    if (importJob.failedCount > 0) {
                        HyprChip(text = "Reintentar fallidas", selected = false, onClick = onRetryFailedImportJob)
                    }
                    if (BuildConfig.ENABLE_DOWNLOADS) {
                        HyprChip(text = "Ver en Descargas", selected = false, onClick = onOpenDownloads)
                    }
                }
            }
        }

        if (reorderMode) {
            Text(
                text = "Arrastra el ícono ≡ o usa ↑ ↓ para cambiar el orden",
                style = MaterialTheme.typography.bodySmall,
                color = HyprColors.BrandStart,
                modifier = Modifier.padding(horizontal = HyprDimens.ScreenMarginH),
            )
        }

        if (localOrder.isEmpty() && pendingImportTracks.isEmpty()) {
            PermissionEmptyCard(
                title = "Playlist vacía",
                subtitle = "Pulsa Añadir para elegir canciones o videos offline para esta playlist.",
                buttonLabel = "Añadir pistas",
                onAction = onAddTracks,
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = HyprDimens.ScreenMarginH,
                    end = HyprDimens.ScreenMarginH,
                    bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                itemsIndexed(localOrder, key = { _, it -> it.videoId }) { idx, item ->
                    val isDragging = draggingId == item.videoId
                    var menuExpanded by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 4f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                            }
                            .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                            .background(if (isDragging) HyprColors.ChipSelectedBg else HyprColors.Background.copy(alpha = 0f))
                            .then(
                                if (isDragging) {
                                    Modifier.border(
                                        HyprDimens.ChipSelectedBorder,
                                        HyprBrushes.BrandHorizontal,
                                        RoundedCornerShape(HyprDimens.ThumbRadius),
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(enabled = !reorderMode) { onPlayPlaylist(idx, false) }
                            .padding(vertical = 3.dp, horizontal = if (isDragging) 6.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Drag handle (always draggable vertically to reorder effortlessly)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .pointerInput(item.videoId) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggingId = item.videoId
                                            dragOffsetY = 0f
                                        },
                                        onDragEnd = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                            onReorder(localOrder.map { it.videoId })
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                            onReorder(localOrder.map { it.videoId })
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount.y
                                            val curIdx = localOrder.indexOfFirst { it.videoId == item.videoId }
                                            if (curIdx >= 0) {
                                                if (dragOffsetY > itemSlotPx * 0.65f && curIdx < localOrder.lastIndex) {
                                                    val moved = localOrder.removeAt(curIdx)
                                                    localOrder.add(curIdx + 1, moved)
                                                    dragOffsetY -= itemSlotPx
                                                } else if (dragOffsetY < -itemSlotPx * 0.65f && curIdx > 0) {
                                                    val moved = localOrder.removeAt(curIdx)
                                                    localOrder.add(curIdx - 1, moved)
                                                    dragOffsetY += itemSlotPx
                                                }
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = HyprIcons.QueueHandle,
                                contentDescription = "Arrastrar para reordenar",
                                tint = if (isDragging || reorderMode) HyprColors.BrandStart else HyprColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        val resolvedArtUri = remember(item.videoId, item.localUri, item.thumbnailUrl) {
                            resolveOfflineArtUri(item)
                        }
                        LocalThumbBox(
                            artUri = resolvedArtUri,
                            isVideo = item.isLocalVideo,
                            modifier = Modifier.size(50.dp),
                        )

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (item.videoId == currentPlayingId) HyprColors.TextWhite else HyprColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                item.channel.takeIf { it.isNotBlank() },
                                item.displayDuration.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.videoId == currentPlayingId) HyprColors.BrandStart else HyprColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (reorderMode) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(HyprColors.SurfaceGlass)
                                        .clickable(enabled = idx > 0) { commitSwap(idx, idx - 1) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = HyprIcons.ArrowUp,
                                        contentDescription = "Subir",
                                        tint = if (idx > 0) HyprColors.TextPrimary else HyprColors.SwitchOff,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(HyprColors.SurfaceGlass)
                                        .clickable(enabled = idx < localOrder.lastIndex) { commitSwap(idx, idx + 1) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = HyprIcons.ArrowDown,
                                        contentDescription = "Bajar",
                                        tint = if (idx < localOrder.lastIndex) HyprColors.TextPrimary else HyprColors.SwitchOff,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else {
                            Box {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 34.dp, minHeight = HyprDimens.MinTouchTarget)
                                        .clip(CircleShape)
                                        .clickable { menuExpanded = true },
                                    contentAlignment = Alignment.CenterEnd,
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
                                        expanded = true,
                                        onDismissRequest = { menuExpanded = false },
                                        containerColor = HyprColors.SheetBg,
                                        border = BorderStroke(1.dp, HyprColors.SubtleDivider),
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Reproducir siguiente", color = HyprColors.TextPrimary) },
                                            onClick = { menuExpanded = false; onPlayNext(item) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Añadir a la cola", color = HyprColors.TextPrimary) },
                                            onClick = { menuExpanded = false; onEnqueue(item) },
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (item.videoId in favoriteIds) "Quitar favorito" else "Guardar en favoritos",
                                                    color = HyprColors.TextPrimary,
                                                )
                                            },
                                            onClick = { menuExpanded = false; onToggleFavorite(item) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Quitar de la playlist", color = HyprColors.Error) },
                                            onClick = { menuExpanded = false; onRemoveTrack(item.videoId) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (pendingImportTracks.isNotEmpty()) {
                    item(key = "pending_section_divider") {
                        Text(
                            text = "Pendientes de descarga (${pendingImportTracks.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = HyprColors.TextSecondary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(pendingImportTracks, key = { "pending_${it.id}" }) { pTrack ->
                        val statusLabel = when (pTrack.status) {
                            ImportTrackStatus.PENDING -> "En cola…"
                            ImportTrackStatus.MATCHING -> "Buscando audio…"
                            ImportTrackStatus.DOWNLOADING -> "Descargando ${pTrack.progress.toInt()}%"
                            ImportTrackStatus.PROCESSING -> "Convirtiendo MP3…"
                            ImportTrackStatus.FAILED -> pTrack.errorMessage.ifBlank { "Error al descargar" }
                            ImportTrackStatus.CANCELLED -> "Cancelada"
                            else -> ""
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(0.62f)
                                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                                .background(HyprColors.SurfaceGlass)
                                .clickable { onOpenPendingTrack(pTrack) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(HyprColors.SheetBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (pTrack.status.isInProgress) {
                                    CircularProgressIndicator(
                                        color = HyprColors.BrandStart,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = HyprIcons.Download,
                                        contentDescription = null,
                                        tint = if (pTrack.status == ImportTrackStatus.FAILED) HyprColors.Error else HyprColors.TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = pTrack.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = HyprColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOfNotNull(
                                        pTrack.artists.takeIf { it.isNotBlank() },
                                        statusLabel.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (pTrack.status == ImportTrackStatus.FAILED) HyprColors.Error else HyprColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionBadge(
    selected: Boolean,
    orderNumber: Int?,
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
            .border(
                width = 1.5.dp,
                brush = if (selected) HyprBrushes.BrandHorizontal else SolidColor(HyprColors.TextSecondary),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            if (orderNumber != null) {
                Text(
                    text = orderNumber.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = HyprColors.TextWhite,
                )
            } else {
                Icon(
                    imageVector = HyprIcons.Check,
                    contentDescription = null,
                    tint = HyprColors.TextWhite,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun PermissionEmptyCard(
    title: String,
    subtitle: String,
    buttonLabel: String,
    onAction: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = HyprDimens.ScreenMarginH),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(HyprDimens.CardRadius))
                .background(HyprColors.SurfaceGlass)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = HyprColors.TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = HyprColors.TextSecondary,
            )
            Spacer(Modifier.height(2.dp))
            HyprChip(
                text = buttonLabel,
                selected = true,
                onClick = onAction,
            )
        }
    }
}
