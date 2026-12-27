package dev.jon.hyprtube.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.local.LocalArtworkHelper
import dev.jon.hyprtube.model.LoopMode
import dev.jon.hyprtube.model.QueueKind
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.player.PlaybackUiState
import dev.jon.hyprtube.ui.components.AkiraTagBadge
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprProgressBar
import dev.jon.hyprtube.ui.components.HyprVideoRow
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprBrushes
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.HyprTabularSmall
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.hyprAmbientBackground
import dev.jon.hyprtube.ui.theme.hyprAppBackground
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Independent full-screen Queue section opened from the Player's queue button (≡♪).
 * Follows the reference queue layout (top action bar, bold header + position/total/duration,
 * drag-handle reordering, quick remove ⊖, overflow menu, right scrollbar thumb, and bottom
 * docked now-playing mini-bar with Locate Current Track ⌖) styled strictly in Hypr Ambient.
 */
@Composable
fun PlayerQueueScreen(
    playback: PlaybackUiState,
    favoriteIds: Set<String>,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onShuffleUpcoming: () -> Unit,
    onCycleLoop: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: (keepCurrent: Boolean) -> Unit,
    onSaveQueueAsPlaylist: (List<VideoItem>) -> Unit,
    onPlayRelated: (VideoItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isVoidTheme()) {
        VoidPlayerQueueScreen(
            playback = playback,
            favoriteIds = favoriteIds,
            onBack = onBack,
            onShuffleUpcoming = onShuffleUpcoming,
            onPlayQueueIndex = onPlayQueueIndex,
            onMoveQueueItem = onMoveQueueItem,
            onRemoveFromQueue = onRemoveFromQueue,
            onClearQueue = onClearQueue,
            onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
            onPlayRelated = onPlayRelated,
            onEnqueue = onEnqueue,
        )
        return
    }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var selectedTab by remember { mutableIntStateOf(0) }
    val effectiveTab = if (playback.isLocalMedia) 0 else selectedTab
    var overflowExpanded by remember { mutableStateOf(false) }

    val queueListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (playback.currentIndex - 1).coerceAtLeast(0),
    )

    // Build stable unique keys per queue item so drag-to-reorder keeps pointer gestures attached across swaps
    val stableQueueKeys = remember(playback.queue) {
        val seen = HashMap<String, Int>(playback.queue.size)
        playback.queue.map { item ->
            val count = seen[item.videoId] ?: 0
            seen[item.videoId] = count + 1
            if (count == 0) item.videoId else "${item.videoId}#$count"
        }
    }

    val totalQueueDurationSec = remember(playback.queue) {
        playback.queue.sumOf { it.effectiveDurationSec.coerceAtLeast(0) }
    }
    val queueSummaryText = remember(playback.currentIndex, playback.queue.size, totalQueueDurationSec) {
        val posText = if (playback.queue.isNotEmpty() && playback.currentIndex >= 0) {
            "${playback.currentIndex + 1}/${playback.queue.size}"
        } else {
            "0/${playback.queue.size}"
        }
        val durText = if (totalQueueDurationSec > 0) formatQueueTotalDuration(totalQueueDurationSec) else null
        buildString {
            append("A continuación  •  ")
            append(posText)
            if (durText != null) {
                append("  •  ")
                append(durText)
            }
        }
    }

    // Drag-to-reorder state
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var draggedIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val defaultRowHeightPx = with(density) { 64.dp.toPx() }

    // Section-based RAM cover preloading + fling gating (same 60fps architecture as OfflineScreen)
    val context = LocalContext.current
    val isOfflineMusicQueue = playback.activeQueueKind == QueueKind.OFFLINE_MUSIC
    val queueHeaderTitle = playback.queueDisplayTitle

    DisposableEffect(Unit) {
        onDispose { LocalArtworkHelper.isUserScrolling = false }
    }
    LaunchedEffect(queueListState) {
        snapshotFlow { queueListState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                LocalArtworkHelper.isUserScrolling = scrolling
            }
    }
    LaunchedEffect(queueListState, playback.queue) {
        if (playback.queue.isEmpty()) return@LaunchedEffect
        val pageSize = LocalArtworkHelper.SECTION_SIZE
        snapshotFlow { queueListState.firstVisibleItemIndex / pageSize }
            .distinctUntilChanged()
            .collectLatest { section ->
                withContext(Dispatchers.IO) {
                    val q = playback.queue
                    val curStart = (section * pageSize).coerceIn(0, q.size)
                    val curEnd = ((section + 1) * pageSize).coerceAtMost(q.size)
                    val nextEnd = ((section + 2) * pageSize).coerceAtMost(q.size)
                    val prevStart = ((section - 1) * pageSize).coerceAtLeast(0)
                    val orderedUris = ArrayList<String>(pageSize * 3)
                    for (i in curStart until curEnd) {
                        val u = q[i].normalizedThumbnailUrl
                        if (u.startsWith(LocalArtworkHelper.SCHEME)) orderedUris.add(u)
                    }
                    for (i in curEnd until nextEnd) {
                        val u = q[i].normalizedThumbnailUrl
                        if (u.startsWith(LocalArtworkHelper.SCHEME)) orderedUris.add(u)
                    }
                    for (i in prevStart until curStart) {
                        val u = q[i].normalizedThumbnailUrl
                        if (u.startsWith(LocalArtworkHelper.SCHEME)) orderedUris.add(u)
                    }
                    if (orderedUris.isNotEmpty()) {
                        LocalArtworkHelper.preloadSectionIntoRam(context, orderedUris, allowColdExtract = true)
                    }
                }
            }
    }

    val isAkira = isAkiraTheme()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .hyprAppBackground(isAkira)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            },
    ) {
        val isLandscape = maxWidth >= 600.dp
        val horizontalSafeModifier = Modifier
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top bar: Back arrow + (compact title in landscape) + Shuffle + Repeat + Overflow ⋮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(horizontalSafeModifier)
                    .padding(horizontal = 8.dp, vertical = if (isLandscape) 2.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(HyprDimens.MinTouchTarget)
                            .clip(CircleShape)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = HyprIcons.ArrowBack,
                            contentDescription = "Volver al reproductor",
                            tint = HyprColors.TextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    if (isLandscape) {
                        Column(
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = queueHeaderTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = HyprColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = queueSummaryText,
                                style = HyprTabularSmall,
                                color = HyprColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val shuffleActive = playback.isPlaylistShuffleActive
                    val shuffleTint = when {
                        shuffleActive && isAkira -> AkiraColors.Secondary
                        shuffleActive -> HyprColors.BrandStart
                        isAkira -> AkiraColors.OnSurfaceVariant
                        else -> HyprColors.TextPrimary
                    }
                    Box(
                        modifier = Modifier
                            .size(HyprDimens.MinTouchTarget)
                            .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                            .clickable(onClick = onShuffleUpcoming),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                                .then(
                                    when {
                                        shuffleActive && isAkira -> Modifier
                                            .background(AkiraColors.SurfaceContainerHigh)
                                            .border(1.dp, AkiraColors.Secondary, AkiraShapes.Sm)
                                        shuffleActive -> Modifier
                                            .background(HyprColors.ChipSelectedBg)
                                            .border(1.2.dp, HyprBrushes.BrandHorizontal, CircleShape)
                                        else -> Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isAkira) AkiraIcons.Shuffle else HyprIcons.Shuffle,
                                contentDescription = if (shuffleActive) "Orden original" else "Mezclar cola",
                                tint = shuffleTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    val loopIcon = if (playback.loopMode == LoopMode.ONE) HyprIcons.RepeatOne else HyprIcons.Repeat
                    val loopTint = when (playback.loopMode) {
                        LoopMode.OFF -> HyprColors.TextPrimary
                        LoopMode.ONE -> HyprColors.BrandEnd
                        LoopMode.QUEUE -> HyprColors.BrandStart
                    }
                    Box(
                        modifier = Modifier
                            .size(HyprDimens.MinTouchTarget)
                            .clip(CircleShape)
                            .clickable(onClick = onCycleLoop),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = loopIcon,
                            contentDescription = playback.loopMode.label,
                            tint = loopTint,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(HyprDimens.MinTouchTarget)
                                .clip(CircleShape)
                                .clickable { overflowExpanded = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = HyprIcons.MoreVert,
                                contentDescription = "Opciones de la cola",
                                tint = HyprColors.TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false },
                            containerColor = HyprColors.SheetBg,
                            border = BorderStroke(1.dp, HyprColors.SubtleDivider),
                        ) {
                            if (playback.queue.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isOfflineMusicQueue) "Guardar como playlist" else "Guardar cola como playlist",
                                            color = HyprColors.TextPrimary,
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onSaveQueueAsPlaylist(playback.queue)
                                    },
                                )
                            }
                            if (playback.queue.size > 1) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isOfflineMusicQueue) "Limpiar playlist actual (mantener pista)" else "Limpiar cola (mantener actual)",
                                            color = HyprColors.TextPrimary,
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onClearQueue(true)
                                    },
                                )
                            }
                            if (playback.queue.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isOfflineMusicQueue) "Vaciar playlist actual" else "Vaciar toda la cola",
                                            color = HyprColors.Error,
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onClearQueue(false)
                                        onBack()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Portrait large title & summary matching reference image 2
            if (!isLandscape) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HyprDimens.ScreenMarginH)
                        .padding(top = 2.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isAkira) 3.dp else 6.dp),
                ) {
                    Text(
                        text = if (isAkira) queueHeaderTitle.uppercase() else queueHeaderTitle,
                        style = if (isAkira) AkiraTextStyles.HeadlineLgMobile else MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 26.sp,
                            lineHeight = 31.sp,
                        ),
                        color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isAkira) queueSummaryText.uppercase() else queueSummaryText,
                        style = if (isAkira) AkiraTextStyles.LabelSm else HyprTabularSmall.copy(fontSize = 12.sp),
                        color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Online/Media queue keeps Related tracks accessible via HyprChip tabs
            if (!isOfflineMusicQueue && !playback.isLocalMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(horizontalSafeModifier)
                        .padding(horizontal = HyprDimens.ScreenMarginH)
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HyprChip(
                        text = "Cola (${playback.queue.size})",
                        selected = effectiveTab == 0,
                        onClick = { selectedTab = 0 },
                    )
                    HyprChip(
                        text = if (playback.relatedItems.isNotEmpty()) {
                            "Relacionados (${playback.relatedItems.size})"
                        } else {
                            "Relacionados"
                        },
                        selected = effectiveTab == 1,
                        onClick = { selectedTab = 1 },
                    )
                }
            }

            // Main scrollable queue / related list with subtle right scrollbar thumb
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(horizontalSafeModifier),
            ) {
                if (effectiveTab == 0) {
                    if (playback.queue.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "La cola está vacía",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HyprColors.TextSecondary,
                            )
                        }
                    } else {
                        val latestQueueSize by rememberUpdatedState(playback.queue.size)
                        val latestMoveCallback by rememberUpdatedState(onMoveQueueItem)

                        LazyColumn(
                            state = queueListState,
                            contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(
                                items = playback.queue,
                                key = { idx, _ -> stableQueueKeys.getOrElse(idx) { "qi_$idx" } },
                                contentType = { _, _ -> "queue_track" },
                            ) { idx, track ->
                                val itemKey = stableQueueKeys.getOrElse(idx) { "qi_$idx" }
                                val isBeingDragged = draggedKey == itemKey
                                val isCurrentlyPlaying = idx == playback.currentIndex
                                val latestIdx by rememberUpdatedState(idx)

                                QueueTrackRow(
                                    item = track,
                                    isCurrentlyPlaying = isCurrentlyPlaying,
                                    isPlayingAudio = playback.isPlaying && isCurrentlyPlaying,
                                    isFavorite = track.videoId in favoriteIds,
                                    canMoveUp = idx > 0,
                                    canMoveDown = idx < playback.queue.lastIndex,
                                    isDragged = isBeingDragged,
                                    dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
                                    onClick = { onPlayQueueIndex(idx) },
                                    onRemove = { onRemoveFromQueue(idx) },
                                    onMoveUp = { if (idx > 0) onMoveQueueItem(idx, idx - 1) },
                                    onMoveDown = { if (idx < playback.queue.lastIndex) onMoveQueueItem(idx, idx + 1) },
                                    onPlayNext = { onPlayNext(track) },
                                    onEnqueue = { onEnqueue(track) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onDownload = { onDownload(track) },
                                    onShare = { onShare(track) },
                                    dragHandleModifier = Modifier.pointerInput(itemKey) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                draggedKey = itemKey
                                                draggedIndex = latestIdx
                                                dragOffsetY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragEnd = {
                                                draggedKey = null
                                                draggedIndex = -1
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedKey = null
                                                draggedIndex = -1
                                                dragOffsetY = 0f
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                if (draggedKey != itemKey) return@detectVerticalDragGestures
                                                dragOffsetY += dragAmount
                                                val currentPos = draggedIndex.takeIf { it in 0 until latestQueueSize }
                                                    ?: latestIdx
                                                val itemHeight = queueListState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { it.index == currentPos }
                                                    ?.size
                                                    ?.toFloat()
                                                    ?.coerceAtLeast(48f)
                                                    ?: defaultRowHeightPx
                                                val threshold = itemHeight * 0.62f

                                                if (dragOffsetY > threshold && currentPos < latestQueueSize - 1) {
                                                    val target = currentPos + 1
                                                    latestMoveCallback(currentPos, target)
                                                    draggedIndex = target
                                                    dragOffsetY -= itemHeight
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (dragOffsetY < -threshold && currentPos > 0) {
                                                    val target = currentPos - 1
                                                    latestMoveCallback(currentPos, target)
                                                    draggedIndex = target
                                                    dragOffsetY += itemHeight
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            },
                                        )
                                    },
                                )
                            }
                        }

                        // Sleek right-edge scrollbar thumb (Hypr brand accent)
                        if (playback.queue.size > 10) {
                            QueueScrollbarIndicator(
                                listState = queueListState,
                                totalItems = playback.queue.size,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .padding(vertical = 8.dp, horizontal = 3.dp)
                                    .width(4.dp),
                            )
                        }
                    }
                } else {
                    if (playback.relatedItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No hay sugerencias relacionadas disponibles",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HyprColors.TextSecondary,
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(
                                start = HyprDimens.ScreenMarginH,
                                end = HyprDimens.ScreenMarginH,
                                top = 4.dp,
                                bottom = 12.dp,
                            ),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(playback.relatedItems, key = { "rel_${it.videoId}" }) { relItem ->
                                HyprVideoRow(
                                    item = relItem,
                                    isFavorite = relItem.videoId in favoriteIds,
                                    isCurrentlyPlaying = relItem.videoId == playback.currentItem?.videoId,
                                    onClick = { onPlayRelated(relItem) },
                                    onPlayNext = { onPlayNext(relItem) },
                                    onEnqueue = { onEnqueue(relItem) },
                                    onToggleFavorite = { onToggleFavorite(relItem) },
                                    onDownload = { onDownload(relItem) },
                                    onShare = { onShare(relItem) },
                                    onAddToPlaylist = { onAddToPlaylist(relItem) },
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Docked Mini-Player Bar with Progress Strip + Play/Pause + Locate Current Track (⌖)
            playback.currentItem?.let { current ->
                QueueBottomMiniBar(
                    item = current,
                    artistOverride = playback.currentBundle?.artist,
                    isPlaying = playback.isPlaying,
                    progress = if (playback.durationMs > 0L) {
                        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    },
                    onOpenPlayer = onBack,
                    onTogglePlayPause = onTogglePlayPause,
                    onLocateCurrent = {
                        if (effectiveTab != 0) selectedTab = 0
                        val target = playback.currentIndex.coerceIn(0, (playback.queue.size - 1).coerceAtLeast(0))
                        scope.launch {
                            queueListState.animateScrollToItem((target - 1).coerceAtLeast(0))
                        }
                    },
                    contentSafeModifier = horizontalSafeModifier,
                )
            }
        }
    }
}

@Composable
private fun QueueTrackRow(
    item: VideoItem,
    isCurrentlyPlaying: Boolean,
    isPlayingAudio: Boolean,
    isFavorite: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    isDragged: Boolean,
    dragOffsetY: Float,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPlayNext: () -> Unit,
    onEnqueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    dragHandleModifier: Modifier,
) {
    val isAkira = isAkiraTheme()
    var menuExpanded by remember { mutableStateOf(false) }
    val rowBg = when {
        isAkira && isDragged -> AkiraColors.SurfaceContainerHighest
        isAkira && isCurrentlyPlaying -> AkiraColors.SurfaceContainerHigh
        isAkira -> AkiraColors.SurfaceContainer
        isDragged -> HyprColors.SheetBg
        isCurrentlyPlaying -> Color(0x1633CCFF)
        else -> Color.Transparent
    }

    val metaText = remember(item.displayDuration, item.channel) {
        buildString {
            val dur = item.displayDuration
            if (dur.isNotBlank()) append(dur)
            if (item.channel.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(item.channel)
            }
        }.ifBlank { if (item.isLocal) "Archivo local" else "YouTube" }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isAkira) Modifier.padding(horizontal = 12.dp, vertical = 3.dp) else Modifier)
            .zIndex(if (isDragged) 10f else 0f)
            .graphicsLayer {
                translationY = dragOffsetY
                if (isDragged) {
                    shadowElevation = 10f
                    scaleX = 1.01f
                    scaleY = 1.01f
                }
            }
            .then(if (isAkira) Modifier.clip(AkiraShapes.Sm) else Modifier)
            .background(rowBg)
            .then(
                when {
                    isAkira && isCurrentlyPlaying -> Modifier
                        .border(1.dp, AkiraColors.Secondary, AkiraShapes.Sm)
                        .akiraLeftAccent(AkiraColors.Primary, 4.dp)
                    isAkira -> Modifier.border(
                        1.dp,
                        if (isDragged) AkiraColors.Primary else AkiraColors.OutlineVariant,
                        AkiraShapes.Sm,
                    )
                    isDragged -> Modifier.border(1.dp, HyprBrushes.BrandHorizontal, RoundedCornerShape(10.dp))
                    else -> Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left Drag Handle (=)
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 46.dp)
                .then(dragHandleModifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAkira) AkiraIcons.DragHandle else HyprIcons.DragHandle,
                contentDescription = "Arrastrar para reordenar",
                tint = when {
                    isAkira && isDragged -> AkiraColors.Primary
                    isAkira -> AkiraColors.Secondary
                    isDragged -> HyprColors.BrandStart
                    else -> HyprColors.TextSecondary
                },
                modifier = Modifier.size(18.dp),
            )
        }

        // Thumbnail with playing equalizer overlay on the active track
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(if (isAkira) AkiraColors.SurfaceContainerHighest else HyprColors.SurfaceGlass)
                .then(
                    if (isAkira) Modifier.border(1.dp, if (isCurrentlyPlaying) AkiraColors.Secondary else AkiraColors.OutlineVariant, AkiraShapes.Sm)
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            QueueThumbImage(
                artUri = item.normalizedThumbnailUrl,
                isVideo = item.isLocalVideo || !item.isMusic,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrentlyPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99101014)),
                    contentAlignment = Alignment.Center,
                ) {
                    PlayingEqualizerBars(active = isPlayingAudio)
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Title + Duration • Artist
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.title,
                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isCurrentlyPlaying) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 14.sp,
                ),
                color = when {
                    isAkira && isCurrentlyPlaying -> AkiraColors.Secondary
                    isAkira -> AkiraColors.OnSurface
                    isCurrentlyPlaying -> HyprColors.BrandStart
                    else -> HyprColors.TextPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (isAkira) metaText.uppercase() else metaText,
                style = if (isAkira) AkiraTextStyles.LabelSm else HyprTabularSmall.copy(fontSize = 12.sp),
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isAkira && isCurrentlyPlaying) {
            AkiraTagBadge(
                text = "ON AIR",
                containerColor = AkiraColors.Background,
                contentColor = AkiraColors.Secondary,
                borderColor = AkiraColors.Secondary,
            )
        }

        // Quick Remove (⊖ / −)
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAkira) AkiraIcons.Minus else HyprIcons.RemoveCircle,
                contentDescription = "Quitar de la cola",
                tint = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                modifier = Modifier.size(if (isAkira) 16.dp else 20.dp),
            )
        }

        // Row Overflow Menu (⋮)
        Box {
            Box(
                modifier = Modifier
                    .size(36.dp)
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
                containerColor = if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.SheetBg,
                border = BorderStroke(1.dp, if (isAkira) AkiraColors.Outline else HyprColors.SubtleDivider),
            ) {
                if (!isCurrentlyPlaying) {
                    DropdownMenuItem(
                        text = { Text("Reproducir siguiente", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onPlayNext() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Añadir al final", color = HyprColors.TextPrimary) },
                    onClick = { menuExpanded = false; onEnqueue() },
                )
                if (canMoveUp) {
                    DropdownMenuItem(
                        text = { Text("Mover arriba", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onMoveUp() },
                    )
                }
                if (canMoveDown) {
                    DropdownMenuItem(
                        text = { Text("Mover abajo", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onMoveDown() },
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                            color = HyprColors.TextPrimary,
                        )
                    },
                    onClick = { menuExpanded = false; onToggleFavorite() },
                )
                DropdownMenuItem(
                    text = { Text("Añadir a playlist", color = HyprColors.TextPrimary) },
                    onClick = { menuExpanded = false; onAddToPlaylist() },
                )
                if (!item.isLocal && BuildConfig.ENABLE_DOWNLOADS) {
                    DropdownMenuItem(
                        text = { Text("Descargar", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onDownload() },
                    )
                }
                if (!item.isLocal) {
                    DropdownMenuItem(
                        text = { Text("Compartir", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onShare() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Quitar de la cola", color = HyprColors.Error) },
                    onClick = { menuExpanded = false; onRemove() },
                )
            }
            }
        }
    }
}

@Composable
private fun PlayingEqualizerBars(
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val barHeights: List<Dp> = if (active) listOf(8.dp, 14.dp, 10.dp) else listOf(5.dp, 8.dp, 5.dp)
        barHeights.forEachIndexed { i, h ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i == 1) HyprColors.BrandEnd else HyprColors.BrandStart),
            )
        }
    }
}

@Composable
private fun QueueThumbImage(
    artUri: String,
    isVideo: Boolean,
    modifier: Modifier = Modifier,
) {
    val isLocalScheme = artUri.startsWith(LocalArtworkHelper.SCHEME)
    if (!isLocalScheme && artUri.isNotBlank()) {
        AsyncImage(
            model = artUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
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
            loadedBitmap = LocalArtworkHelper.loadThumbForList(context, artUri)
        }
    }

    val bmp = loadedBitmap ?: if (isLocalScheme) {
        LocalArtworkHelper.getSharedPlaceholderImageBitmap()
    } else {
        LocalArtworkHelper.getSharedFallbackImageBitmap(isVideo)
    }
    Image(
        bitmap = bmp,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
private fun QueueScrollbarIndicator(
    listState: LazyListState,
    totalItems: Int,
    modifier: Modifier = Modifier,
) {
    val thumbFraction by remember(listState, totalItems) {
        derivedStateOf {
            val info = listState.layoutInfo
            val visibleCount = info.visibleItemsInfo.size.coerceAtLeast(1)
            val maxFirst = (totalItems - visibleCount).coerceAtLeast(1)
            val progress = (listState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
            val sizeRatio = (visibleCount.toFloat() / totalItems.toFloat()).coerceIn(0.08f, 0.5f)
            progress to sizeRatio
        }
    }

    Canvas(modifier = modifier) {
        val (progress, sizeRatio) = thumbFraction
        val trackW = size.width
        val trackH = size.height
        val thumbH = (trackH * sizeRatio).coerceIn(28.dp.toPx(), trackH * 0.55f)
        val thumbTop = (trackH - thumbH) * progress

        drawRoundRect(
            color = HyprColors.ProgressTrack,
            topLeft = Offset.Zero,
            size = Size(trackW, trackH),
            cornerRadius = CornerRadius(trackW, trackW),
        )
        drawRoundRect(
            brush = HyprBrushes.BrandHorizontal,
            topLeft = Offset(0f, thumbTop),
            size = Size(trackW, thumbH),
            cornerRadius = CornerRadius(trackW, trackW),
        )
    }
}

@Composable
private fun QueueBottomMiniBar(
    item: VideoItem,
    artistOverride: String?,
    isPlaying: Boolean,
    progress: Float,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onLocateCurrent: () -> Unit,
    contentSafeModifier: Modifier = Modifier,
) {
    val artist = artistOverride?.takeIf { it.isNotBlank() } ?: item.channel.ifBlank { "HyprTube" }
    val albumPart = item.album.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
    val subtitle = if (albumPart != null) "$artist • $albumPart" else artist

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HyprColors.SheetBg)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
    ) {
        HorizontalDivider(thickness = 1.dp, color = HyprColors.SubtleDivider)
        HyprProgressBar(
            progress = progress,
            height = 2.5.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenPlayer)
                .then(contentSafeModifier)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HyprColors.SurfaceGlass),
            ) {
                QueueThumbImage(
                    artUri = item.normalizedThumbnailUrl,
                    isVideo = item.isLocalVideo || !item.isMusic,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = HyprColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) HyprIcons.Pause else HyprIcons.Play,
                    contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    tint = HyprColors.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onLocateCurrent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HyprIcons.LocateTrack,
                    contentDescription = "Ir a la pista actual",
                    tint = HyprColors.TextPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

private fun formatQueueTotalDuration(totalSec: Int): String {
    if (totalSec <= 0) return "0:00"
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
