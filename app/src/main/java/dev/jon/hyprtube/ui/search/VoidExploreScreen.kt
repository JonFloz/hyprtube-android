package dev.jon.hyprtube.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.RecentSearch
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.HyprThumbBucket
import dev.jon.hyprtube.ui.components.HyprThumbImage
import dev.jon.hyprtube.ui.components.HyprVideoRow
import dev.jon.hyprtube.ui.components.VoidChevronRightIcon
import dev.jon.hyprtube.ui.components.VoidCircleIconButton
import dev.jon.hyprtube.ui.components.VoidEditorialHeader
import dev.jon.hyprtube.ui.components.VoidHairlineDivider
import dev.jon.hyprtube.ui.components.VoidLinearProgress
import dev.jon.hyprtube.ui.components.VoidPillButton
import dev.jon.hyprtube.ui.components.VoidSegmentedBar
import dev.jon.hyprtube.ui.components.VoidTonalGroup
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles

private val VoidExpCardTitleStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface)
private val VoidExpCardSubStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.OnSurfaceVariant)
private val VoidExpBadgeStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.OnSurface)

/**
 * Exact Jetpack Compose translation of:
 * - Portrait: `hyprtube_explorar_bento_thumb_first/code.html`
 * - Landscape: `hyprtube_explorar_horizontal_bento/code.html`
 * Preserving 100% of HyprTube Explore features (search, URL/Spotify paste, autocomplete,
 * recent searches, SearchMode filter, continue watching, quick favorites mix, offline vault shortcut,
 * personalized recommendations carousel, playlists/recents tonal list, and overflow actions).
 */
@Composable
fun VoidExploreScreen(
    isWideLayout: Boolean,
    query: String,
    searchMode: SearchMode,
    suggestions: List<String>,
    results: List<VideoItem>,
    isSearching: Boolean,
    searchError: String?,
    recentSearches: List<RecentSearch>,
    continueWatching: List<VideoItem>,
    musicItems: List<VideoItem>,
    recommendationFeed: RecommendationFeed,
    isLoadingRecommendations: Boolean,
    favoriteIds: Set<String>,
    favoritesCount: Int,
    offlineCount: Int,
    localPlaylists: List<LocalPlaylist>,
    onlinePlaylists: List<OnlinePlaylist>,
    currentPlayingId: String?,
    onQueryChange: (String) -> Unit,
    onSelectMode: (SearchMode) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPasteUrl: () -> Unit,
    onDeleteRecent: (String) -> Unit,
    onRefreshRecommendations: () -> Unit,
    onPlayItem: (VideoItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    onOpenImportPlaylist: () -> Unit,
    onShuffleFavorites: () -> Unit,
    onNavigateOffline: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onOpenOfflinePlaylistId: (String) -> Unit,
    onPlayOnlinePlaylist: (OnlinePlaylist) -> Unit,
    onOpenQueue: (() -> Unit)?,
    bottomInsetPadding: PaddingValues,
) {
    var searchDrawerOpen by rememberSaveable { mutableStateOf(false) }
    val showSearchDrawer = searchDrawerOpen || query.isNotBlank() || results.isNotEmpty() || isSearching

    if (isWideLayout) {
        VoidExploreLandscape(
            query = query,
            searchMode = searchMode,
            suggestions = suggestions,
            results = results,
            isSearching = isSearching,
            searchError = searchError,
            recentSearches = recentSearches,
            continueWatching = continueWatching,
            musicItems = musicItems,
            recommendationFeed = recommendationFeed,
            isLoadingRecommendations = isLoadingRecommendations,
            favoriteIds = favoriteIds,
            currentPlayingId = currentPlayingId,
            searchOpen = showSearchDrawer,
            onToggleSearch = {
                if (showSearchDrawer) {
                    searchDrawerOpen = false
                    onClearSearch()
                } else {
                    searchDrawerOpen = true
                }
            },
            onQueryChange = onQueryChange,
            onSelectMode = onSelectMode,
            onSubmitSearch = onSubmitSearch,
            onClearSearch = onClearSearch,
            onPasteUrl = onPasteUrl,
            onDeleteRecent = onDeleteRecent,
            onRefreshRecommendations = onRefreshRecommendations,
            onPlayItem = onPlayItem,
            onPlayNext = onPlayNext,
            onEnqueue = onEnqueue,
            onToggleFavorite = onToggleFavorite,
            onDownload = onDownload,
            onShare = onShare,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Ultra-Minimal Editorial Header
        VoidEditorialHeader(
            tag = "VOID",
            dotColor = VoidColors.Success,
            title = "Explorar",
        ) {
            VoidCircleIconButton(
                icon = VoidIcons.Search,
                contentDescription = if (showSearchDrawer) "Cerrar búsqueda" else "Abrir búsqueda",
                active = showSearchDrawer,
                onClick = {
                    if (showSearchDrawer) {
                        searchDrawerOpen = false
                        onClearSearch()
                    } else {
                        searchDrawerOpen = true
                    }
                },
            )
            if (onOpenQueue != null) {
                VoidPillButton(
                    text = "Cola",
                    leadingIcon = VoidIcons.Queue,
                    onClick = onOpenQueue,
                )
            }
        }

        // Collapsible Top Search Drawer
        AnimatedVisibility(
            visible = showSearchDrawer,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VoidDimens.PageMargin)
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VoidCollapsibleSearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSubmit = { onSubmitSearch(query) },
                    onPasteUrl = onPasteUrl,
                    onClose = {
                        searchDrawerOpen = false
                        onClearSearch()
                    },
                )

                // Full SearchMode switcher inside search drawer (Todo | Música | Videos | Playlists)
                VoidSegmentedBar(
                    options = listOf("Todo", "Música", "Video", "Listas"),
                    selectedIndex = when (searchMode) {
                        SearchMode.ALL -> 0
                        SearchMode.MUSIC -> 1
                        SearchMode.VIDEO -> 2
                        SearchMode.PLAYLIST -> 3
                    },
                    onSelect = { idx ->
                        onSelectMode(
                            when (idx) {
                                1 -> SearchMode.MUSIC
                                2 -> SearchMode.VIDEO
                                3 -> SearchMode.PLAYLIST
                                else -> SearchMode.ALL
                            }
                        )
                    },
                )

                // Autocomplete Suggestions
                if (suggestions.isNotEmpty() && query.isNotBlank() && results.isEmpty() && !isSearching) {
                    VoidTonalGroup(border = true) {
                        suggestions.take(6).forEachIndexed { idx, suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSubmitSearch(suggestion) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = VoidIcons.Search,
                                    contentDescription = null,
                                    tint = VoidColors.OnSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = suggestion,
                                    style = VoidTextStyles.BodyMd,
                                    color = VoidColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (idx < suggestions.take(6).lastIndex) VoidHairlineDivider()
                        }
                    }
                } else if (recentSearches.isNotEmpty() && results.isEmpty() && !isSearching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        recentSearches.take(8).forEach { rs ->
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(VoidColors.SurfaceContainerLow)
                                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                                    .clickable { onSubmitSearch(rs.query) }
                                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = rs.query,
                                    style = VoidTextStyles.LabelSm,
                                    color = VoidColors.Secondary,
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteRecent(rs.query) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = VoidIcons.Close,
                                        contentDescription = "Quitar",
                                        tint = VoidColors.OnSurfaceVariant,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Main Content State: Searching / Error / Search Results / Bento Idle Dashboard
        when {
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = VoidColors.Primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = "Buscando contenido...",
                            style = VoidTextStyles.LabelSm,
                            color = VoidColors.OnSurfaceVariant,
                        )
                    }
                }
            }

            !searchError.isNullOrBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = VoidDimens.PageMargin),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.SurfaceContainerLow)
                            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Sin resultados",
                            style = VoidTextStyles.HeadlineSm,
                            color = VoidColors.OnSurface,
                        )
                        Text(
                            text = searchError,
                            style = VoidTextStyles.BodyMd,
                            color = VoidColors.OnSurfaceVariant,
                        )
                    }
                }
            }

            results.isNotEmpty() -> {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = VoidDimens.PageMargin,
                        end = VoidDimens.PageMargin,
                        top = 2.dp,
                        bottom = bottomInsetPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = results,
                        key = { it.videoId },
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
                        )
                    }
                }
            }

            else -> {
                // Idle Bento Thumb-First Dashboard
                val heroItem = continueWatching.firstOrNull()
                    ?: musicItems.firstOrNull()
                    ?: recommendationFeed.items.firstOrNull()

                val carouselItems = remember(searchMode, recommendationFeed.items, musicItems) {
                    val merged = when (searchMode) {
                        SearchMode.MUSIC -> (musicItems + recommendationFeed.items).distinctBy { it.videoId }
                        SearchMode.VIDEO -> recommendationFeed.items.filter { !it.isPlaylist }.ifEmpty { recommendationFeed.items }
                        else -> (recommendationFeed.items + musicItems).distinctBy { it.videoId }
                    }
                    merged.take(12)
                }

                val remainingRecs = remember(recommendationFeed.items, continueWatching) {
                    val extra = (continueWatching.drop(1).take(4) + recommendationFeed.items).distinctBy { it.videoId }
                    extra.take(12)
                }

                LazyColumn(
                    contentPadding = PaddingValues(
                        bottom = bottomInsetPadding.calculateBottomPadding() + 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // 1. Asymmetric Bento Grid (7 cols Active Session + 5 cols Stacked Tiles — fixed height, zero IntrinsicSize double-measure)
                    item(key = "void_bento_hero", contentType = "bento_hero") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoidDimens.PageMargin)
                                .height(256.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Left Tall Tile (7 cols): Continue / Featured
                            Column(
                                modifier = Modifier
                                    .weight(7f)
                                    .fillMaxHeight()
                                    .clip(VoidShapes.Xl)
                                    .background(VoidColors.SurfaceContainerLow)
                                    .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                    .clickable(enabled = heroItem != null) { heroItem?.let(onPlayItem) }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f)
                                        .clip(VoidShapes.Lg)
                                        .background(VoidColors.SurfaceContainer),
                                ) {
                                    if (heroItem != null) {
                                        HyprThumbImage(
                                            url = heroItem.normalizedThumbnailUrl,
                                            contentDescription = heroItem.title,
                                            bucket = HyprThumbBucket.HERO,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        val badge = when {
                                            heroItem.isPlaylist -> "PLAYLIST"
                                            heroItem.isMusic -> "AUDIO"
                                            else -> "VIDEO"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp)
                                                .clip(CircleShape)
                                                .background(VoidColors.Overlay85)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = badge,
                                                style = VoidTextStyles.LabelXs,
                                                color = VoidColors.OnSurface,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = VoidIcons.Play,
                                            contentDescription = null,
                                            tint = VoidColors.OnSurfaceVariant,
                                            modifier = Modifier.align(Alignment.Center).size(26.dp),
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = if (continueWatching.isNotEmpty()) "CONTINUAR" else "DESTACADO",
                                            style = VoidTextStyles.LabelXs,
                                            color = VoidColors.OnSurfaceVariant,
                                        )
                                        Text(
                                            text = heroItem?.title ?: "Explora algo nuevo",
                                            style = VoidTextStyles.HeadlineSm,
                                            color = VoidColors.OnSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = heroItem?.channel?.ifBlank { "HyprTube" } ?: "Busca o pega un enlace",
                                            style = VoidTextStyles.BodyMd,
                                            color = VoidColors.Secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    if (heroItem != null) {
                                        val frac = if (heroItem.effectiveDurationSec > 0 && heroItem.lastPositionSec > 0) {
                                            (heroItem.lastPositionSec / heroItem.effectiveDurationSec.toDouble()).toFloat().coerceIn(0.08f, 1f)
                                        } else {
                                            0.35f
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            VoidLinearProgress(
                                                progress = frac,
                                                height = 4.dp,
                                                modifier = Modifier.weight(1f),
                                            )
                                            val timeText = if (heroItem.lastPositionSec > 5.0) {
                                                YouTubeUrlParser.formatDuration(heroItem.lastPositionSec)
                                            } else {
                                                heroItem.displayDuration.ifBlank { "PLAY" }
                                            }
                                            Text(
                                                text = timeText,
                                                style = VoidTextStyles.LabelXs,
                                                color = VoidColors.OnSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            // Right Stacked Tiles (5 cols)
                            Column(
                                modifier = Modifier
                                    .weight(5f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // Top Right: Instant Shuffle Mix
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .clip(VoidShapes.Xl)
                                        .background(VoidColors.SurfaceContainer)
                                        .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                        .clickable(onClick = onShuffleFavorites)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(VoidColors.Primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = VoidIcons.Shuffle,
                                            contentDescription = null,
                                            tint = VoidColors.OnPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.padding(top = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "Mix rápido",
                                            style = VoidTextStyles.TitleMd,
                                            color = VoidColors.OnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$favoritesCount FAVORITAS",
                                            style = VoidTextStyles.LabelXs,
                                            color = VoidColors.OnSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                // Bottom Right: Offline Vault
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .clip(VoidShapes.Xl)
                                        .background(VoidColors.SurfaceContainerLow)
                                        .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                        .clickable(onClick = onNavigateOffline)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(VoidColors.SurfaceContainerHigh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = VoidIcons.NavOffline,
                                            contentDescription = null,
                                            tint = VoidColors.OnSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.padding(top = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "Sin conexión",
                                            style = VoidTextStyles.TitleMd,
                                            color = VoidColors.OnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$offlineCount PISTAS",
                                            style = VoidTextStyles.LabelXs,
                                            color = VoidColors.OnSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Horizontal Discovery Carousel with Inline Segmented Switch ("Para ti")
                    item(key = "void_para_ti") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = VoidDimens.PageMargin),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Para ti",
                                        style = VoidTextStyles.HeadlineSm,
                                        color = VoidColors.OnSurface,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(VoidColors.SurfaceContainerLow)
                                            .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                                            .clickable(enabled = !isLoadingRecommendations, onClick = onRefreshRecommendations),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isLoadingRecommendations) {
                                            CircularProgressIndicator(
                                                color = VoidColors.Primary,
                                                strokeWidth = 1.8.dp,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = VoidIcons.Refresh,
                                                contentDescription = "Actualizar",
                                                tint = VoidColors.OnSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }

                                VoidSegmentedBar(
                                    options = listOf("Todo", "Audio", "Video"),
                                    selectedIndex = when (searchMode) {
                                        SearchMode.MUSIC -> 1
                                        SearchMode.VIDEO -> 2
                                        else -> 0
                                    },
                                    onSelect = { idx ->
                                        onSelectMode(
                                            when (idx) {
                                                1 -> SearchMode.MUSIC
                                                2 -> SearchMode.VIDEO
                                                else -> SearchMode.ALL
                                            }
                                        )
                                    },
                                    fillWidth = false,
                                    minHeight = 30.dp,
                                )
                            }

                            if (carouselItems.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = VoidDimens.PageMargin)
                                        .clip(VoidShapes.Xl)
                                        .background(VoidColors.SurfaceContainerLow)
                                        .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                        .padding(16.dp),
                                ) {
                                    Text(
                                        text = if (isLoadingRecommendations) {
                                            "Generando recomendaciones personalizadas..."
                                        } else {
                                            "Reproduce o busca un tema para poblar tu carrusel personalizado."
                                        },
                                        style = VoidTextStyles.BodyMd,
                                        color = VoidColors.OnSurfaceVariant,
                                    )
                                }
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = VoidDimens.PageMargin),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(
                                        items = carouselItems,
                                        key = { "void_car_${it.videoId}" },
                                        contentType = { "discovery_card" },
                                    ) { item ->
                                        VoidDiscoveryCard(
                                            item = item,
                                            onClick = { onPlayItem(item) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Unified Tonal Container: Playlists y recientes
                    item(key = "void_playlists_recents_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoidDimens.PageMargin),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Playlists y recientes",
                                style = VoidTextStyles.HeadlineSm,
                                color = VoidColors.OnSurface,
                            )
                            Text(
                                text = "VER TODO",
                                style = VoidTextStyles.LabelSm,
                                color = VoidColors.Secondary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onNavigateLibrary)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }

                    // Featured Playlists tonal card (if user has local or online playlists)
                    if (localPlaylists.isNotEmpty() || onlinePlaylists.isNotEmpty()) {
                        item(key = "void_quick_playlists") {
                            Box(modifier = Modifier.padding(horizontal = VoidDimens.PageMargin)) {
                                VoidTonalGroup {
                                    val onlineSlice = onlinePlaylists.take(2)
                                    val localSlice = localPlaylists.take(2)
                                    onlineSlice.forEachIndexed { idx, opl ->
                                        val cover = opl.coverUrl.ifBlank {
                                            opl.items.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty()
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onPlayOnlinePlaylist(opl) }
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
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
                                                if (cover.isNotBlank()) {
                                                    HyprThumbImage(
                                                        url = cover,
                                                        contentDescription = opl.name,
                                                        bucket = HyprThumbBucket.LIST,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = VoidIcons.Queue,
                                                        contentDescription = null,
                                                        tint = VoidColors.Secondary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = opl.name,
                                                    style = VoidTextStyles.TitleMd,
                                                    color = VoidColors.OnSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${opl.sourceBadgeLabel.uppercase()} · ${opl.items.size} PISTAS",
                                                    style = VoidTextStyles.LabelXs,
                                                    color = VoidColors.OnSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                            VoidChevronRightIcon()
                                        }
                                        if (idx < onlineSlice.lastIndex || localSlice.isNotEmpty()) VoidHairlineDivider()
                                    }
                                    localSlice.forEachIndexed { idx, lpl ->
                                        val cover = lpl.items.firstOrNull()?.normalizedThumbnailUrl.orEmpty()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenOfflinePlaylistId(lpl.id) }
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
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
                                                if (cover.isNotBlank()) {
                                                    HyprThumbImage(
                                                        url = cover,
                                                        contentDescription = lpl.name,
                                                        bucket = HyprThumbBucket.LIST,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = VoidIcons.NavOffline,
                                                        contentDescription = null,
                                                        tint = VoidColors.Secondary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = lpl.name,
                                                    style = VoidTextStyles.TitleMd,
                                                    color = VoidColors.OnSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "LOCAL · ${lpl.items.size} PISTAS",
                                                    style = VoidTextStyles.LabelXs,
                                                    color = VoidColors.OnSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                            VoidChevronRightIcon()
                                        }
                                        if (idx < localSlice.lastIndex) VoidHairlineDivider()
                                    }
                                }
                            }
                        }
                    }

                    // Import Spotify / CSV shortcut when browsing Playlists
                    if (searchMode == SearchMode.PLAYLIST) {
                        item(key = "void_import_shortcut") {
                            Box(modifier = Modifier.padding(horizontal = VoidDimens.PageMargin)) {
                                VoidPillButton(
                                    text = "Importar playlist Spotify / CSV",
                                    leadingIcon = VoidIcons.Plus,
                                    primary = true,
                                    onClick = onOpenImportPlaylist,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    // Remaining recommendations / recent items list (full overflow actions)
                    items(
                        items = remainingRecs,
                        key = { "void_rec_${it.videoId}" },
                        contentType = { "video_row" },
                    ) { item ->
                        Box(modifier = Modifier.padding(horizontal = VoidDimens.PageMargin)) {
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
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoidCollapsibleSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPasteUrl: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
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
            if (query.isEmpty()) {
                Text(
                    text = "Buscar canción, video o pegar URL...",
                    style = VoidTextStyles.BodyMd,
                    color = VoidColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface),
                cursorBrush = SolidColor(VoidColors.Primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clip(CircleShape)
                .background(VoidColors.SurfaceContainer)
                .clickable(onClick = onPasteUrl)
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
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = VoidIcons.Close,
                contentDescription = "Cerrar búsqueda",
                tint = VoidColors.OnSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun VoidDiscoveryCard(
    item: VideoItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(156.dp)
            .drawBehind {
                val r = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                val sw = 1.dp.toPx()
                drawRoundRect(color = VoidColors.SurfaceContainerLow, cornerRadius = r)
                drawRoundRect(
                    color = VoidColors.OutlineVariant,
                    topLeft = Offset(sw * 0.5f, sw * 0.5f),
                    size = Size(size.width - sw, size.height - sw),
                    cornerRadius = r,
                    style = Stroke(width = sw),
                )
            }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(VoidColors.SurfaceContainer),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.LIST,
                cornerRadius = 16.dp,
                cornerMaskColor = VoidColors.SurfaceContainerLow,
                modifier = Modifier.fillMaxSize(),
            )
            val dur = if (item.isPlaylist) item.videoCountText.ifBlank { "LISTA" } else item.displayDuration
            if (dur.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Overlay85)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    BasicText(
                        text = dur,
                        style = VoidExpBadgeStyle,
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = item.title,
                style = VoidExpCardTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = item.channel.ifBlank { "YouTube" },
                style = VoidExpCardSubStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Landscape Bento Explore matching `hyprtube_explorar_horizontal_bento/code.html`:
 * Top Header + Filter Chips + Search toggle, followed by 5-col Featured Card + 7-col 2x2 Bento Cards.
 */
@Composable
private fun VoidExploreLandscape(
    query: String,
    searchMode: SearchMode,
    suggestions: List<String>,
    results: List<VideoItem>,
    isSearching: Boolean,
    searchError: String?,
    recentSearches: List<RecentSearch>,
    continueWatching: List<VideoItem>,
    musicItems: List<VideoItem>,
    recommendationFeed: RecommendationFeed,
    isLoadingRecommendations: Boolean,
    favoriteIds: Set<String>,
    currentPlayingId: String?,
    searchOpen: Boolean,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectMode: (SearchMode) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPasteUrl: () -> Unit,
    onDeleteRecent: (String) -> Unit,
    onRefreshRecommendations: () -> Unit,
    onPlayItem: (VideoItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    bottomInsetPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top Header + Filter Chips + Search button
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
                Text(
                    text = "Explorar",
                    style = VoidTextStyles.HeadlineSm,
                    color = VoidColors.OnSurface,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        SearchMode.ALL to "Para ti",
                        SearchMode.MUSIC to "Música",
                        SearchMode.VIDEO to "Videos",
                        SearchMode.PLAYLIST to "Playlists",
                    ).forEach { (mode, label) ->
                        val active = mode == searchMode
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 32.dp)
                                .clip(CircleShape)
                                .background(if (active) VoidColors.Primary else VoidColors.SurfaceContainerLow)
                                .clickable { onSelectMode(mode) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = VoidTextStyles.LabelSm,
                                color = if (active) VoidColors.OnPrimary else VoidColors.OnSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoidCircleIconButton(
                    icon = VoidIcons.Refresh,
                    contentDescription = "Actualizar",
                    size = 40.dp,
                    iconSize = 16.dp,
                    border = false,
                    onClick = onRefreshRecommendations,
                )
                VoidCircleIconButton(
                    icon = VoidIcons.Search,
                    contentDescription = "Buscar",
                    active = searchOpen,
                    size = 40.dp,
                    iconSize = 16.dp,
                    border = false,
                    onClick = onToggleSearch,
                )
            }
        }

        if (searchOpen) {
            VoidCollapsibleSearchField(
                query = query,
                onQueryChange = onQueryChange,
                onSubmit = { onSubmitSearch(query) },
                onPasteUrl = onPasteUrl,
                onClose = onToggleSearch,
            )
            if (suggestions.isNotEmpty() && query.isNotBlank() && results.isEmpty() && !isSearching) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    suggestions.take(6).forEach { s ->
                        VoidPillButton(
                            text = s,
                            minHeight = 34.dp,
                            onClick = { onSubmitSearch(s) },
                        )
                    }
                }
            }
        }

        if (isSearching) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = VoidColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
            }
        } else if (!searchError.isNullOrBlank()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(searchError, style = VoidTextStyles.BodyMd, color = VoidColors.OnSurfaceVariant)
            }
        } else if (results.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(results.chunked(2), key = { it.first().videoId }) { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { item ->
                            Box(modifier = Modifier.weight(1f)) {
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
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            val pool = remember(continueWatching, musicItems, recommendationFeed.items) {
                (continueWatching + recommendationFeed.items + musicItems).distinctBy { it.videoId }
            }
            val featured = pool.firstOrNull()
            val rightFour = pool.drop(1).take(4)
            val rest = pool.drop(5)

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (featured != null) {
                    item(key = "void_land_bento") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(216.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Left 5-col Featured Card
                            Box(
                                modifier = Modifier
                                    .weight(5f)
                                    .fillMaxHeight()
                                    .clip(VoidShapes.Xl)
                                    .background(VoidColors.SurfaceContainerLow)
                                    .clickable { onPlayItem(featured) },
                            ) {
                                HyprThumbImage(
                                    url = featured.normalizedThumbnailUrl,
                                    contentDescription = featured.title,
                                    bucket = HyprThumbBucket.HERO,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(VoidColors.Overlay85)
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = if (featured.isMusic) "DESTACADO · AUDIO" else "DESTACADO · VIDEO",
                                            style = VoidTextStyles.LabelXs,
                                            color = VoidColors.OnSurfaceVariant,
                                        )
                                        Text(
                                            text = featured.title,
                                            style = VoidTextStyles.TitleMd,
                                            color = VoidColors.OnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = listOfNotNull(
                                            featured.channel.takeIf { it.isNotBlank() },
                                            featured.displayDuration.takeIf { it.isNotBlank() },
                                        ).joinToString(" · ")
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = VoidTextStyles.LabelXs,
                                                color = VoidColors.Secondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(VoidColors.Primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = VoidIcons.Play,
                                            contentDescription = "Reproducir",
                                            tint = VoidColors.OnPrimary,
                                            modifier = Modifier.size(16.dp).offset(x = 1.dp),
                                        )
                                    }
                                }
                            }

                            // Right 7-col 2x2 Bento Cards
                            Column(
                                modifier = Modifier
                                    .weight(7f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rightFour.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        pair.forEach { cardItem ->
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(VoidShapes.Xl)
                                                    .background(VoidColors.SurfaceContainerLow)
                                                    .clickable { onPlayItem(cardItem) }
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                HyprThumbImage(
                                                    url = cardItem.normalizedThumbnailUrl,
                                                    contentDescription = cardItem.title,
                                                    bucket = HyprThumbBucket.LIST,
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(VoidShapes.Lg)
                                                        .background(VoidColors.SurfaceContainer),
                                                )
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        text = when {
                                                            cardItem.isPlaylist -> "LISTA"
                                                            cardItem.isMusic -> "AUDIO"
                                                            else -> "VIDEO"
                                                        },
                                                        style = VoidTextStyles.LabelXs,
                                                        color = VoidColors.OnSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = cardItem.title,
                                                        style = VoidTextStyles.TitleMd,
                                                        color = VoidColors.OnSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val meta = listOfNotNull(
                                                        cardItem.channel.takeIf { it.isNotBlank() },
                                                        cardItem.displayDuration.takeIf { it.isNotBlank() },
                                                    ).joinToString(" · ")
                                                    Text(
                                                        text = meta,
                                                        style = VoidTextStyles.LabelXs,
                                                        color = VoidColors.Secondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                if (rest.isNotEmpty()) {
                    items(rest.chunked(2), key = { "land_rest_${it.first().videoId}" }) { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { item ->
                                Box(modifier = Modifier.weight(1f)) {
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
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
