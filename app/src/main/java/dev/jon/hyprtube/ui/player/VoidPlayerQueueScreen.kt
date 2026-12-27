package dev.jon.hyprtube.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.player.PlaybackUiState
import dev.jon.hyprtube.ui.components.VoidCircleIconButton
import dev.jon.hyprtube.ui.components.VoidPillButton
import dev.jon.hyprtube.ui.components.VoidSegmentedBar
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import kotlinx.coroutines.launch

/**
 * Exact Jetpack Compose translation of:
 * - Portrait: `hyprtube_cola_de_reproducci_n_bento/code.html`
 * - Horizontal: `hyprtube_cola_horizontal_bento/code.html`
 * Retaining full drag-to-reorder (`onMoveQueueItem`), locate current track, clear queue,
 * En cola | Relacionados switcher, remove item, enqueue related, shuffle, and Save as Playlist!
 */
@Composable
fun VoidPlayerQueueScreen(
    playback: PlaybackUiState,
    favoriteIds: Set<String>,
    onBack: () -> Unit,
    onShuffleUpcoming: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: (keepCurrent: Boolean) -> Unit,
    onSaveQueueAsPlaylist: (List<VideoItem>) -> Unit,
    onPlayRelated: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var selectedTab by remember { mutableIntStateOf(0) }
    val effectiveTab = if (playback.isLocalMedia) 0 else selectedTab

    val queueListState = rememberLazyListState(
        initialFirstVisibleItemIndex = playback.currentIndex.coerceAtLeast(0),
    )

    val totalDurationSec = remember(playback.queue) {
        playback.queue.sumOf { it.effectiveDurationSec.coerceAtLeast(0) }
    }
    val totalMinutes = (totalDurationSec / 60).coerceAtLeast(0)
    val subtitleText = "${playback.queue.size} PISTAS" + if (totalMinutes > 0) " · $totalMinutes MIN" else ""

    var draggedIdx by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(density) { 68.dp.toPx() }

    val currentItem = playback.currentItem
    val curTimeText = "${YouTubeUrlParser.formatDurationMs(playback.positionMs)} / ${YouTubeUrlParser.formatDurationMs(playback.durationMs)}"

    val isLandscape = LocalHyprLayout.current.widthDp >= 600.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidColors.Background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            },
    ) {
        if (isLandscape) {
            // --- HORIZONTAL 5/7 BENTO QUEUE (`hyprtube_cola_horizontal_bento/code.html`) ---
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Left 5 cols: Header + Segmented + Now Playing + Footer actions
                Column(
                    modifier = Modifier
                        .weight(5f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                VoidCircleIconButton(
                                    icon = VoidIcons.ChevronDown,
                                    contentDescription = "Cerrar cola",
                                    size = 40.dp,
                                    border = false,
                                    onClick = onBack,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Cola",
                                        style = VoidTextStyles.HeadlineSm,
                                        color = VoidColors.OnSurface,
                                    )
                                    Text(
                                        text = subtitleText,
                                        style = VoidTextStyles.LabelXs,
                                        color = VoidColors.OnSurfaceVariant,
                                    )
                                }
                            }
                            VoidPillButton(
                                text = "Limpiar",
                                minHeight = 36.dp,
                                horizontalPadding = 12.dp,
                                textColor = VoidColors.Error,
                                onClick = { onClearQueue(true) },
                            )
                        }

                        if (!playback.isLocalMedia) {
                            VoidSegmentedBar(
                                options = listOf("En cola (${playback.queue.size})", "Relacionados"),
                                selectedIndex = effectiveTab,
                                onSelect = { selectedTab = it },
                                bordered = false,
                                minHeight = 32.dp,
                            )
                        }

                        if (currentItem != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(VoidShapes.Xl)
                                    .background(VoidColors.SurfaceContainer)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = currentItem.normalizedThumbnailUrl,
                                    contentDescription = currentItem.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(VoidShapes.Lg)
                                        .background(VoidColors.SurfaceContainerHigh),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("SONANDO AHORA", style = VoidTextStyles.LabelXs, color = VoidColors.Primary)
                                    Text(
                                        text = currentItem.title,
                                        style = VoidTextStyles.TitleMd,
                                        color = VoidColors.OnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${currentItem.channel.ifBlank { "HyprTube" }} · $curTimeText",
                                        style = VoidTextStyles.LabelXs,
                                        color = VoidColors.Secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val shuffleActive = playback.isPlaylistShuffleActive
                        Row(
                            modifier = Modifier
                                .weight(5f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(if (shuffleActive) VoidColors.Primary else VoidColors.SurfaceContainerLow)
                                .clickable(onClick = onShuffleUpcoming),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = VoidIcons.Shuffle,
                                contentDescription = null,
                                tint = if (shuffleActive) VoidColors.OnPrimary else VoidColors.OnSurface,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (shuffleActive) "Mezclado" else "Mezclar",
                                style = VoidTextStyles.LabelSm,
                                color = if (shuffleActive) VoidColors.OnPrimary else VoidColors.OnSurface,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(7f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(VoidColors.Primary)
                                .clickable(enabled = playback.queue.isNotEmpty()) { onSaveQueueAsPlaylist(playback.queue) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Guardar lista", style = VoidTextStyles.LabelSm, color = VoidColors.OnPrimary)
                        }
                    }
                }

                // Right 7 cols: Upcoming Queue or Related
                Column(
                    modifier = Modifier
                        .weight(7f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (effectiveTab == 0) "SIGUIENTES EN SECUENCIA" else "SUGERENCIAS PARA AÑADIR",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        if (effectiveTab == 0) {
                            Text("ARRASTRAR", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant)
                        }
                    }

                    VoidQueueItemsList(
                        effectiveTab = effectiveTab,
                        queue = playback.queue,
                        currentIndex = playback.currentIndex,
                        relatedItems = playback.relatedItems,
                        listState = queueListState,
                        draggedIdx = draggedIdx,
                        dragOffsetY = dragOffsetY,
                        rowHeightPx = rowHeightPx,
                        onDragStart = { idx ->
                            draggedIdx = idx
                            dragOffsetY = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragDelta = { delta ->
                            dragOffsetY += delta
                            val target = draggedIdx + (dragOffsetY / rowHeightPx).toInt()
                            if (target != draggedIdx && target in playback.queue.indices) {
                                onMoveQueueItem(draggedIdx, target)
                                dragOffsetY -= (target - draggedIdx) * rowHeightPx
                                draggedIdx = target
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = { draggedIdx = -1; dragOffsetY = 0f },
                        onPlayQueueIndex = onPlayQueueIndex,
                        onRemoveFromQueue = onRemoveFromQueue,
                        onPlayRelated = onPlayRelated,
                        onEnqueue = onEnqueue,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            // --- PORTRAIT BENTO QUEUE (`hyprtube_cola_de_reproducci_n_bento/code.html`) ---
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = VoidDimens.PageMargin)
                    .padding(top = 12.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Top Queue Header
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                icon = VoidIcons.ChevronDown,
                                contentDescription = "Cerrar cola",
                                border = false,
                                onClick = onBack,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cola",
                                    style = VoidTextStyles.HeadlineLgMobile,
                                    color = VoidColors.OnSurface,
                                )
                                Text(
                                    text = subtitleText,
                                    style = VoidTextStyles.LabelXs,
                                    color = VoidColors.OnSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VoidCircleIconButton(
                                icon = VoidIcons.Locate,
                                contentDescription = "Ubicar pista actual",
                                border = false,
                                onClick = {
                                    if (playback.currentIndex in playback.queue.indices) {
                                        scope.launch { queueListState.animateScrollToItem(playback.currentIndex) }
                                    }
                                },
                            )
                            VoidPillButton(
                                text = "Limpiar",
                                minHeight = 42.dp,
                                textColor = VoidColors.Error,
                                onClick = { onClearQueue(true) },
                            )
                        }
                    }

                    if (!playback.isLocalMedia) {
                        VoidSegmentedBar(
                            options = listOf("En cola (${playback.queue.size})", "Relacionados (${playback.relatedItems.size})"),
                            selectedIndex = effectiveTab,
                            onSelect = { selectedTab = it },
                            bordered = false,
                            minHeight = 36.dp,
                        )
                    }
                }

                // Now Playing Highlight
                if (currentItem != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "REPRODUCIENDO AHORA",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(VoidShapes.Xl)
                                .background(VoidColors.SurfaceContainer)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = currentItem.normalizedThumbnailUrl,
                                contentDescription = currentItem.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(VoidShapes.Lg)
                                    .background(VoidColors.SurfaceContainerHigh),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = currentItem.title,
                                    style = VoidTextStyles.TitleMd,
                                    color = VoidColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${currentItem.channel.ifBlank { "HyprTube" }} · $curTimeText",
                                    style = VoidTextStyles.LabelXs,
                                    color = VoidColors.Secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(VoidColors.PrimarySubtle)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text("SONANDO", style = VoidTextStyles.LabelXs, color = VoidColors.Primary)
                            }
                        }
                    }
                }

                // Section Header + Scrollable Queue / Related
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (effectiveTab == 0) "SIGUIENTES" else "SUGERENCIAS PARA AÑADIR",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        if (effectiveTab == 0) {
                            Text("ARRASTRAR", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant)
                        }
                    }

                    VoidQueueItemsList(
                        effectiveTab = effectiveTab,
                        queue = playback.queue,
                        currentIndex = playback.currentIndex,
                        relatedItems = playback.relatedItems,
                        listState = queueListState,
                        draggedIdx = draggedIdx,
                        dragOffsetY = dragOffsetY,
                        rowHeightPx = rowHeightPx,
                        onDragStart = { idx ->
                            draggedIdx = idx
                            dragOffsetY = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragDelta = { delta ->
                            dragOffsetY += delta
                            val target = draggedIdx + (dragOffsetY / rowHeightPx).toInt()
                            if (target != draggedIdx && target in playback.queue.indices) {
                                onMoveQueueItem(draggedIdx, target)
                                dragOffsetY -= (target - draggedIdx) * rowHeightPx
                                draggedIdx = target
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = { draggedIdx = -1; dragOffsetY = 0f },
                        onPlayQueueIndex = onPlayQueueIndex,
                        onRemoveFromQueue = onRemoveFromQueue,
                        onPlayRelated = onPlayRelated,
                        onEnqueue = onEnqueue,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Bottom Thumb Action Bar (5 / 7 split)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val shuffleActive = playback.isPlaylistShuffleActive
                    Row(
                        modifier = Modifier
                            .weight(5f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(if (shuffleActive) VoidColors.Primary else VoidColors.SurfaceContainerLow)
                            .clickable(onClick = onShuffleUpcoming),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = VoidIcons.Shuffle,
                            contentDescription = null,
                            tint = if (shuffleActive) VoidColors.OnPrimary else VoidColors.OnSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (shuffleActive) "Mezclado" else "Mezclar",
                            style = VoidTextStyles.LabelSm,
                            color = if (shuffleActive) VoidColors.OnPrimary else VoidColors.OnSurface,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(7f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(VoidColors.Primary)
                            .clickable(enabled = playback.queue.isNotEmpty()) { onSaveQueueAsPlaylist(playback.queue) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Guardar como lista", style = VoidTextStyles.LabelSm, color = VoidColors.OnPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun VoidQueueItemsList(
    effectiveTab: Int,
    queue: List<VideoItem>,
    currentIndex: Int,
    relatedItems: List<VideoItem>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    draggedIdx: Int,
    dragOffsetY: Float,
    rowHeightPx: Float,
    onDragStart: (Int) -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onPlayRelated: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (effectiveTab == 0) {
        if (queue.isEmpty()) {
            Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("La cola está vacía", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurfaceVariant)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(
                    items = queue,
                    key = { idx, item -> "${item.videoId}_$idx" },
                    contentType = { _, _ -> "void_q_item" },
                ) { idx, item ->
                    val isCurrent = idx == currentIndex
                    val isDragging = idx == draggedIdx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 2f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                            }
                            .clip(VoidShapes.Xl)
                            .background(
                                when {
                                    isDragging -> VoidColors.SurfaceContainerHigh
                                    isCurrent -> VoidColors.SurfaceContainer
                                    else -> VoidColors.SurfaceContainerLow
                                }
                            )
                            .clickable { onPlayQueueIndex(idx) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 34.dp, height = 42.dp)
                                .pointerInput(idx) {
                                    detectVerticalDragGestures(
                                        onDragStart = { onDragStart(idx) },
                                        onDragEnd = onDragEnd,
                                        onDragCancel = onDragEnd,
                                        onVerticalDrag = { change, amount ->
                                            change.consume()
                                            onDragDelta(amount)
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = VoidIcons.DragHandle,
                                contentDescription = "Reordenar ${item.title}",
                                tint = VoidColors.OnSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }

                        AsyncImage(
                            model = item.normalizedThumbnailUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer),
                        )

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title,
                                style = VoidTextStyles.BodyMd,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                item.channel.takeIf { it.isNotBlank() },
                                item.displayDuration.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            Text(
                                text = meta.ifBlank { if (isCurrent) "Reproduciendo" else "En cola" },
                                style = VoidTextStyles.LabelXs,
                                color = if (isCurrent) VoidColors.Primary else VoidColors.Secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable { onRemoveFromQueue(idx) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = VoidIcons.Close,
                                contentDescription = "Quitar ${item.title}",
                                tint = VoidColors.OnSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    } else {
        if (relatedItems.isEmpty()) {
            Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Sin sugerencias relacionadas", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(relatedItems, key = { "vrel_${it.videoId}" }, contentType = { "void_q_rel" }) { rel ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.SurfaceContainerLow)
                            .clickable { onPlayRelated(rel) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = rel.normalizedThumbnailUrl,
                            contentDescription = rel.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = rel.title,
                                style = VoidTextStyles.BodyMd,
                                color = VoidColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                rel.channel.takeIf { it.isNotBlank() },
                                rel.displayDuration.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            Text(
                                text = meta,
                                style = VoidTextStyles.LabelXs,
                                color = VoidColors.Secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(VoidColors.SurfaceContainer)
                                .clickable { onEnqueue(rel) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = VoidIcons.Plus,
                                contentDescription = "Añadir a la cola",
                                tint = VoidColors.Primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
