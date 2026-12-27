package dev.jon.hyprtube.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.RecentSearch
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.AkiraSectionHeader
import dev.jon.hyprtube.ui.components.AkiraTagBadge
import dev.jon.hyprtube.ui.components.AkiraTopBrandHeader
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprModeChipRow
import dev.jon.hyprtube.ui.components.HyprProgressBar
import dev.jon.hyprtube.ui.components.HyprSearchBar
import dev.jon.hyprtube.ui.components.HyprThumbBucket
import dev.jon.hyprtube.ui.components.HyprThumbImage
import dev.jon.hyprtube.ui.components.HyprVideoGridCard
import dev.jon.hyprtube.ui.components.HyprVideoRow
import dev.jon.hyprtube.ui.components.fadingHorizontalEdge
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.HyprTabularSmall
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.akiraCornerReticles
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.formatTwoDigits
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferShape

@Composable
fun ExploreScreen(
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
    onOpenImportPlaylist: () -> Unit = {},
    favoritesCount: Int = 0,
    offlineCount: Int = 0,
    localPlaylists: List<LocalPlaylist> = emptyList(),
    onlinePlaylists: List<OnlinePlaylist> = emptyList(),
    onShuffleFavorites: () -> Unit = {},
    onNavigateOffline: () -> Unit = {},
    onNavigateLibrary: () -> Unit = {},
    onOpenOfflinePlaylistId: (String) -> Unit = {},
    onPlayOnlinePlaylist: (OnlinePlaylist) -> Unit = {},
    onOpenQueue: (() -> Unit)? = null,
    bottomInsetPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (isVoidTheme()) {
        VoidExploreScreen(
            isWideLayout = isWideLayout,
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
            favoritesCount = favoritesCount,
            offlineCount = offlineCount,
            localPlaylists = localPlaylists,
            onlinePlaylists = onlinePlaylists,
            currentPlayingId = currentPlayingId,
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
            onOpenImportPlaylist = onOpenImportPlaylist,
            onShuffleFavorites = onShuffleFavorites,
            onNavigateOffline = onNavigateOffline,
            onNavigateLibrary = onNavigateLibrary,
            onOpenOfflinePlaylistId = onOpenOfflinePlaylistId,
            onPlayOnlinePlaylist = onPlayOnlinePlaylist,
            onOpenQueue = onOpenQueue,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }
    val isAkira = isAkiraTheme()
    val layout = LocalHyprLayout.current
    val marginH = layout.screenMarginH
    val fadeInset = 8.dp
    val outerFadeMargin = (marginH - fadeInset).coerceAtLeast(0.dp)

    Column(modifier = Modifier.fillMaxSize()) {
        if (isAkira && !isWideLayout) {
            // Sticky Cyber-HUD Header matching `hyprtube_explorar_cyberpunk_akira/code.html`
            AkiraTopBrandHeader(onOpenQueue = onOpenQueue) {
                HyprModeChipRow(
                    selectedMode = searchMode,
                    onSelectMode = onSelectMode,
                    distributeEvenly = true,
                )
                HyprSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSubmit = { onSubmitSearch(query) },
                    onClear = onClearSearch,
                    onPasteUrl = onPasteUrl,
                )
                if (suggestions.isNotEmpty() && query.isNotBlank() && results.isEmpty() && !isSearching) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AkiraShapes.Sm)
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, AkiraColors.Outline, AkiraShapes.Sm),
                    ) {
                        suggestions.take(6).forEachIndexed { idx, suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSubmitSearch(suggestion) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = AkiraIcons.Search,
                                    contentDescription = null,
                                    tint = AkiraColors.Secondary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = suggestion,
                                    style = AkiraTextStyles.BodyMd,
                                    color = AkiraColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (idx < suggestions.take(6).lastIndex) {
                                HorizontalDivider(color = AkiraColors.OutlineVariant)
                            }
                        }
                    }
                }
            }
        } else {
        // Sleek compact Explore Header (adapts cleanly for phones, foldables & tablets)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = marginH)
                .padding(top = if (isWideLayout) 6.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (isWideLayout) 7.dp else 8.dp),
        ) {
            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!isAkira) {
                        Text(
                            text = "HyprTube",
                            style = MaterialTheme.typography.headlineSmall,
                            color = HyprColors.TextPrimary,
                        )
                    }
                    HyprSearchBar(
                        query = query,
                        onQueryChange = onQueryChange,
                        onSubmit = { onSubmitSearch(query) },
                        onClear = onClearSearch,
                        onPasteUrl = onPasteUrl,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    text = "HyprTube",
                    style = MaterialTheme.typography.headlineSmall,
                    color = HyprColors.TextPrimary,
                )
                HyprSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSubmit = { onSubmitSearch(query) },
                    onClear = onClearSearch,
                    onPasteUrl = onPasteUrl,
                )
            }

            HyprModeChipRow(
                selectedMode = searchMode,
                onSelectMode = onSelectMode,
                distributeEvenly = layout.distributeModeChips,
            )

            // Autocomplete Suggestions (while typing before results appear)
            if (suggestions.isNotEmpty() && query.isNotBlank() && results.isEmpty() && !isSearching) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HyprDimens.CardRadius))
                        .background(HyprColors.SheetBg),
                ) {
                    suggestions.take(6).forEachIndexed { idx, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSubmitSearch(suggestion) }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = HyprIcons.Search,
                                contentDescription = null,
                                tint = HyprColors.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodyMedium,
                                color = HyprColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (idx < suggestions.take(6).lastIndex) {
                            HorizontalDivider(color = HyprColors.SubtleDivider)
                        }
                    }
                }
            }
        }
        }

        Spacer(Modifier.height(8.dp))

        when {
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                            text = "Buscando contenido…",
                            style = MaterialTheme.typography.bodySmall,
                            color = HyprColors.TextSecondary,
                        )
                    }
                }
            }

            !searchError.isNullOrBlank() -> {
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
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Sin resultados",
                            style = MaterialTheme.typography.titleMedium,
                            color = HyprColors.TextPrimary,
                        )
                        Text(
                            text = searchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = HyprColors.TextSecondary,
                        )
                    }
                }
            }

            results.isNotEmpty() -> {
                if (isWideLayout) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 240.dp),
                        contentPadding = PaddingValues(
                            start = HyprDimens.ScreenMarginH,
                            end = HyprDimens.ScreenMarginH,
                            top = 4.dp,
                            bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(results, key = { it.videoId }) { item ->
                            HyprVideoGridCard(
                                item = item,
                                isFavorite = item.videoId in favoriteIds,
                                isCurrentlyPlaying = item.videoId == currentPlayingId,
                                onClick = { onPlayItem(item) },
                                onPlayNext = { onPlayNext(item) },
                                onEnqueue = { onEnqueue(item) },
                                onToggleFavorite = { onToggleFavorite(item) },
                                onDownload = { onDownload(item) },
                                onShare = { onShare(item) },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = HyprDimens.ScreenMarginH,
                            end = HyprDimens.ScreenMarginH,
                            top = 4.dp,
                            bottom = bottomInsetPadding.calculateBottomPadding() + 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (isAkira) 6.dp else HyprDimens.SectionGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(results, key = { _, it -> it.videoId }) { idx, item ->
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

            else -> {
                // Redesigned Idle Explore Dashboard:
                // - Strict FIFO caps: Recent searches (8), Continuar viendo (10), Música (10)
                // - Centered flush to ScreenMarginH with true alpha fading-edge horizontal overflow
                // - Filter-aware sections + 15-item tracked Recomendados feed (10 direct + 5 discovery)
                val cappedRecent = remember(recentSearches) { recentSearches.take(8) }
                val cappedContinue = remember(continueWatching) { continueWatching.take(10) }
                val cappedMusic = remember(musicItems) { musicItems.take(10) }
                val showContinue = (searchMode == SearchMode.ALL || searchMode == SearchMode.VIDEO) && cappedContinue.isNotEmpty()
                val showMusic = (searchMode == SearchMode.ALL || searchMode == SearchMode.MUSIC) && cappedMusic.isNotEmpty()
                val recTitle = when (searchMode) {
                    SearchMode.MUSIC -> "Música recomendada"
                    SearchMode.VIDEO -> "Videos recomendados"
                    SearchMode.PLAYLIST -> "Playlists recomendadas"
                    SearchMode.ALL -> "Recomendados para ti"
                }

                LazyColumn(
                    contentPadding = PaddingValues(
                        bottom = bottomInsetPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Compact Recent Searches strip (max 8) — symmetric subtle fading-edge overflow flush to Search Bar
                    if (cappedRecent.isNotEmpty()) {
                        item(key = "recent_chips") {
                            val recentRowState = rememberLazyListState()
                            val recentScrollable by remember(recentRowState) {
                                derivedStateOf { recentRowState.canScrollBackward || recentRowState.canScrollForward }
                            }
                            LazyRow(
                                state = recentRowState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = outerFadeMargin)
                                    .fadingHorizontalEdge(
                                        enabled = recentScrollable,
                                        edgeWidth = 12.dp,
                                    ),
                                contentPadding = PaddingValues(horizontal = fadeInset),
                                horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                            ) {
                                items(cappedRecent, key = { it.query }) { rs ->
                                    if (isAkira) {
                                        Row(
                                            modifier = Modifier
                                                .clip(AkiraShapes.Sm)
                                                .background(AkiraColors.SurfaceContainerLow)
                                                .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                                                .clickable { onSubmitSearch(rs.query) }
                                                .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = "> ${rs.query.uppercase().replace(' ', '_')}",
                                                style = AkiraTextStyles.LabelSm,
                                                color = AkiraColors.Secondary,
                                                maxLines = 1,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clickable { onDeleteRecent(rs.query) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = AkiraIcons.Close,
                                                    contentDescription = "Quitar",
                                                    tint = AkiraColors.OnSurfaceVariant,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        HyprChip(
                                            text = "↺ ${rs.query}",
                                            selected = false,
                                            trailingIcon = HyprIcons.Close,
                                            onTrailingClick = { onDeleteRecent(rs.query) },
                                            onClick = { onSubmitSearch(rs.query) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Continuar viendo (max 10) — Featured Chamfered Hero + 2-col modules in Akira, fading LazyRow in Ambient
                    if (showContinue) {
                        item(key = "continue_section") {
                            if (isAkira) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = marginH),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AkiraSectionHeader(
                                        title = "CONTINUAR VIENDO",
                                        dotColor = AkiraColors.Primary,
                                        trailingText = "CH-${formatTwoDigits(cappedContinue.size)} // ACTIVOS",
                                        trailingColor = AkiraColors.Tertiary,
                                    )
                                    AkiraContinueHeroCard(
                                        item = cappedContinue.first(),
                                        onClick = { onPlayItem(cappedContinue.first()) },
                                    )
                                    val rest = cappedContinue.drop(1).take(4)
                                    if (rest.isNotEmpty()) {
                                        rest.chunked(2).forEach { pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                pair.forEachIndexed { cIdx, cItem ->
                                                    AkiraContinueCompactCard(
                                                        item = cItem,
                                                        accentColor = if (cIdx % 2 == 0) AkiraColors.Secondary else AkiraColors.Primary,
                                                        onClick = { onPlayItem(cItem) },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                            val continueRowState = rememberLazyListState()
                            val continueScrollable by remember(continueRowState) {
                                derivedStateOf { continueRowState.canScrollBackward || continueRowState.canScrollForward }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExploreSectionHeader(
                                    title = "Continuar viendo",
                                    countBadge = "${cappedContinue.size}",
                                    marginH = marginH,
                                )
                                LazyRow(
                                    state = continueRowState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = outerFadeMargin)
                                        .fadingHorizontalEdge(
                                            enabled = continueScrollable,
                                            edgeWidth = 14.dp,
                                        ),
                                    contentPadding = PaddingValues(horizontal = fadeInset),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(cappedContinue, key = { "cw_${it.videoId}" }) { item ->
                                        ContinueWatchingCard(
                                            item = item,
                                            cardWidth = (layout.continueCardWidth - 24.dp).coerceAtLeast(180.dp),
                                            imageHeight = (layout.continueImageHeight - 8.dp).coerceAtLeast(92.dp),
                                            onClick = { onPlayItem(item) },
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }

                    // Música (max 10) — Numbered Cyber-Sleeves in Akira, fading LazyRow in Ambient
                    if (showMusic) {
                        item(key = "music_section") {
                            val musicRowState = rememberLazyListState()
                            val musicScrollable by remember(musicRowState) {
                                derivedStateOf { musicRowState.canScrollBackward || musicRowState.canScrollForward }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isAkira) {
                                    AkiraSectionHeader(
                                        title = "SONIDO // MIX",
                                        dotColor = AkiraColors.Secondary,
                                        trailingText = "VER_TODO >",
                                        trailingColor = AkiraColors.Secondary,
                                        onTrailingClick = { onSelectMode(SearchMode.MUSIC) },
                                        modifier = Modifier.padding(horizontal = marginH),
                                    )
                                } else {
                                    ExploreSectionHeader(
                                        title = "Música",
                                        countBadge = "${cappedMusic.size}",
                                        marginH = marginH,
                                    )
                                }
                                LazyRow(
                                    state = musicRowState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = if (isAkira) 0.dp else outerFadeMargin)
                                        .then(
                                            if (isAkira) Modifier
                                            else Modifier.fadingHorizontalEdge(enabled = musicScrollable, edgeWidth = 12.dp)
                                        ),
                                    contentPadding = PaddingValues(horizontal = if (isAkira) marginH else fadeInset),
                                    horizontalArrangement = Arrangement.spacedBy(if (isAkira) 8.dp else 10.dp),
                                ) {
                                    itemsIndexed(cappedMusic, key = { _, it -> "music_${it.videoId}" }) { idx, item ->
                                        if (isAkira) {
                                            AkiraMusicSleeveCard(
                                                index = idx,
                                                item = item,
                                                onClick = { onPlayItem(item) },
                                            )
                                        } else {
                                            MusicSquareCard(
                                                item = item,
                                                coverSize = (layout.musicCoverSize - 6.dp).coerceAtLeast(92.dp),
                                                onClick = { onPlayItem(item) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quick Spotify/CSV import shortcut when user is browsing Playlists in Explore
                    if (searchMode == SearchMode.PLAYLIST) {
                        item(key = "import_playlist_shortcut") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = marginH),
                                horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                            ) {
                                HyprChip(
                                    text = "Importar playlist o álbum (Spotify / CSV)",
                                    selected = true,
                                    leadingIcon = HyprIcons.Plus,
                                    onClick = onOpenImportPlaylist,
                                )
                            }
                        }
                    }

                    // Recomendados (15 tracked items: ~10 direct topic + ~5 adjacent discovery)
                    item(key = "rec_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = marginH),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isAkira) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Spacer(Modifier.size(8.dp).background(AkiraColors.Tertiary))
                                    Text(
                                        text = when (searchMode) {
                                            SearchMode.MUSIC -> "MÚSICA // FEED"
                                            SearchMode.VIDEO -> "VIDEOS // FEED"
                                            SearchMode.PLAYLIST -> "LISTAS // FEED"
                                            SearchMode.ALL -> "TRANSMISIÓN // FEED"
                                        },
                                        style = AkiraTextStyles.HeadlineSm,
                                        color = AkiraColors.OnSurface,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(AkiraShapes.Sm)
                                        .background(AkiraColors.SurfaceContainerHigh)
                                        .border(1.dp, AkiraColors.Outline, AkiraShapes.Sm)
                                        .clickable(enabled = !isLoadingRecommendations, onClick = onRefreshRecommendations),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isLoadingRecommendations) {
                                        CircularProgressIndicator(
                                            color = AkiraColors.Secondary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = AkiraIcons.Refresh,
                                            contentDescription = "Actualizar recomendados",
                                            tint = AkiraColors.Secondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = recTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = HyprColors.TextPrimary,
                                    )
                                    if (recommendationFeed.subtitle.isNotBlank()) {
                                        Text(
                                            text = recommendationFeed.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = HyprColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(HyprColors.SurfaceGlass)
                                        .clickable(enabled = !isLoadingRecommendations, onClick = onRefreshRecommendations),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isLoadingRecommendations) {
                                        CircularProgressIndicator(
                                            color = HyprColors.BrandStart,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = HyprIcons.Refresh,
                                            contentDescription = "Actualizar recomendados",
                                            tint = HyprColors.TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (recommendationFeed.items.isEmpty()) {
                        item(key = "rec_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = HyprDimens.ScreenMarginH)
                                    .clip(RoundedCornerShape(HyprDimens.CardRadius))
                                    .background(HyprColors.SurfaceGlass)
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = if (isLoadingRecommendations) {
                                        "Generando recomendaciones personalizadas…"
                                    } else {
                                        "Busca o reproduce un video o canción para generar 15 recomendaciones a tu medida."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HyprColors.TextSecondary,
                                )
                            }
                        }
                    } else if (layout.gridColumns >= 2) {
                        val cols = layout.gridColumns
                        val rows = recommendationFeed.items.chunked(cols)
                        items(
                            items = rows,
                            key = { chunk -> "rec_row_${chunk.first().videoId}" },
                            contentType = { "rec_grid_row" },
                        ) { chunk ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = marginH),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                chunk.forEach { item ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        HyprVideoGridCard(
                                            item = item,
                                            isFavorite = item.videoId in favoriteIds,
                                            isCurrentlyPlaying = item.videoId == currentPlayingId,
                                            onClick = { onPlayItem(item) },
                                            onPlayNext = { onPlayNext(item) },
                                            onEnqueue = { onEnqueue(item) },
                                            onToggleFavorite = { onToggleFavorite(item) },
                                            onDownload = { onDownload(item) },
                                            onShare = { onShare(item) },
                                        )
                                    }
                                }
                                repeat(cols - chunk.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = recommendationFeed.items,
                            key = { _, it -> "rec_${it.videoId}" },
                            contentType = { _, _ -> "rec_row" },
                        ) { idx, item ->
                            Box(modifier = Modifier.padding(horizontal = marginH)) {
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
            }
        }
    }
}

@Composable
private fun ExploreSectionHeader(
    title: String,
    countBadge: String? = null,
    marginH: androidx.compose.ui.unit.Dp = HyprDimens.ScreenMarginH,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = marginH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = HyprColors.TextPrimary,
        )
        if (countBadge != null) {
            Text(
                text = countBadge,
                style = HyprTabularSmall,
                color = HyprColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    item: VideoItem,
    cardWidth: androidx.compose.ui.unit.Dp = 196.dp,
    imageHeight: androidx.compose.ui.unit.Dp = 100.dp,
    onClick: () -> Unit,
) {
    val durSec = item.effectiveDurationSec
    val progress = if (durSec > 0) {
        (item.lastPositionSec / durSec.toDouble()).toFloat().coerceIn(0.03f, 0.98f)
    } else {
        0.25f
    }
    val timeBadge = if (durSec > 0 && item.lastPositionSec > 0.0) {
        "${YouTubeUrlParser.formatDuration(item.lastPositionSec)} / ${YouTubeUrlParser.formatDuration(durSec)}"
    } else {
        item.displayDuration
    }

    Column(
        modifier = Modifier
            .width(cardWidth)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .width(cardWidth)
                .height(imageHeight)
                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(HyprColors.SurfaceGlass),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.HERO,
                modifier = Modifier.fillMaxSize(),
            )
            if (timeBadge.isNotBlank()) {
                Text(
                    text = timeBadge,
                    style = HyprTabularSmall,
                    color = HyprColors.TextPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 7.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xC8101014))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
            HyprProgressBar(
                progress = progress,
                height = 3.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = HyprColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.channel.isNotBlank()) {
            Text(
                text = item.channel,
                style = MaterialTheme.typography.bodySmall,
                color = HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AkiraContinueHeroCard(
    item: VideoItem,
    onClick: () -> Unit,
) {
    val chamfer = rememberCyberChamferShape(12.dp, 12.dp)
    val durSec = item.effectiveDurationSec
    val progress = if (durSec > 0) {
        (item.lastPositionSec / durSec.toDouble()).toFloat().coerceIn(0.03f, 0.98f)
    } else {
        0.25f
    }
    val timeBadge = if (durSec > 0 && item.lastPositionSec > 0.0) {
        "${YouTubeUrlParser.formatDuration(item.lastPositionSec)} / ${YouTubeUrlParser.formatDuration(durSec)}"
    } else {
        item.displayDuration
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(chamfer)
            .background(AkiraColors.SurfaceContainer)
            .border(1.dp, AkiraColors.Outline, chamfer)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .background(AkiraColors.SurfaceContainerHighest)
                .akiraCornerReticles(inset = 8.dp, armLength = 12.dp, bottomColor = null),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.HERO,
                modifier = Modifier.fillMaxSize(),
            )
            AkiraTagBadge(
                text = if (item.isMusic) "AUDIO // HQ" else "STREAM // HQ",
                containerColor = AkiraColors.Background,
                contentColor = AkiraColors.Primary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
            )
            if (timeBadge.isNotBlank()) {
                AkiraTagBadge(
                    text = timeBadge,
                    containerColor = AkiraColors.Background,
                    contentColor = AkiraColors.Secondary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = AkiraTextStyles.TitleMd,
                    color = AkiraColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.channel.isNotBlank()) {
                    Text(
                        text = item.channel,
                        style = AkiraTextStyles.BodySm,
                        color = AkiraColors.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AkiraTagBadge(
                text = "REANUDAR",
                containerColor = AkiraColors.Primary,
                contentColor = AkiraColors.OnPrimary,
                horizontalPad = 10.dp,
                verticalPad = 4.dp,
            )
        }
        HyprProgressBar(progress = progress, height = 4.dp, akiraFillColor = AkiraColors.Primary)
    }
}

@Composable
private fun AkiraContinueCompactCard(
    item: VideoItem,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val durSec = item.effectiveDurationSec
    val progress = if (durSec > 0) {
        (item.lastPositionSec / durSec.toDouble()).toFloat().coerceIn(0.03f, 0.98f)
    } else {
        0.35f
    }
    val timeBadge = if (durSec > 0 && item.lastPositionSec > 0.0) {
        "${YouTubeUrlParser.formatDuration(item.lastPositionSec)} / ${YouTubeUrlParser.formatDuration(durSec)}"
    } else {
        item.displayDuration
    }

    Column(
        modifier = modifier
            .clip(AkiraShapes.Sm)
            .background(AkiraColors.SurfaceContainer)
            .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
            .akiraLeftAccent(accentColor, 2.dp)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier
                    .size(44.dp)
                    .clip(AkiraShapes.Sm)
                    .background(AkiraColors.SurfaceContainerHighest),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = AkiraTextStyles.BodySm,
                    color = AkiraColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (timeBadge.isNotBlank()) {
                    Text(
                        text = timeBadge,
                        style = AkiraTextStyles.LabelSm,
                        color = accentColor,
                        maxLines = 1,
                    )
                }
            }
        }
        HyprProgressBar(progress = progress, height = 3.dp, akiraFillColor = accentColor)
    }
}

@Composable
private fun AkiraMusicSleeveCard(
    index: Int,
    item: VideoItem,
    onClick: () -> Unit,
) {
    val badgeColor = when (index % 3) {
        0 -> AkiraColors.Tertiary
        1 -> AkiraColors.Secondary
        else -> AkiraColors.Primary
    }
    Column(
        modifier = Modifier
            .width(112.dp)
            .clip(AkiraShapes.Sm)
            .background(AkiraColors.SurfaceContainer)
            .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(AkiraShapes.Sm)
                .background(AkiraColors.SurfaceContainerHighest),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier.fillMaxSize(),
            )
            AkiraTagBadge(
                text = formatTwoDigits(index + 1),
                containerColor = AkiraColors.Background,
                contentColor = badgeColor,
                horizontalPad = 5.dp,
                verticalPad = 1.dp,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
            )
        }
        Text(
            text = item.title,
            style = AkiraTextStyles.BodyMd,
            color = AkiraColors.OnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.channel.isNotBlank()) {
            Text(
                text = item.channel.uppercase(),
                style = AkiraTextStyles.LabelSm,
                color = AkiraColors.OnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MusicSquareCard(
    item: VideoItem,
    coverSize: androidx.compose.ui.unit.Dp = 102.dp,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(coverSize)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    ) {
        HyprThumbImage(
            url = item.normalizedThumbnailUrl,
            contentDescription = item.title,
            bucket = HyprThumbBucket.LIST,
            modifier = Modifier
                .size(coverSize)
                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(HyprColors.SurfaceGlass),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = HyprColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.channel.isNotBlank()) {
            Text(
                text = item.channel,
                style = MaterialTheme.typography.labelSmall,
                color = HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
