package dev.jon.hyprtube.ui.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.model.LoopMode
import dev.jon.hyprtube.model.SleepTimerOption
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.player.PlaybackUiState
import dev.jon.hyprtube.player.StoryboardManager
import dev.jon.hyprtube.ui.components.VoidCircleIconButton
import dev.jon.hyprtube.ui.components.VoidPillButton
import dev.jon.hyprtube.ui.components.VoidSegmentedBar
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

private val TranslucentFsButtonBg = Color(0x52050507)
private val TranslucentFsButtonBorder = Color(0x2EF5F5F7)
private val TranslucentOsdPillBg = Color(0x99050507)

/**
 * HyprTube Void Bento Player:
 * - Portrait Music: pure square artwork with zero corner badges, title/fav, scrubber, secondary tools, 3-capsule dock.
 * - Portrait Video: large full-width cinema stage matching Akira's generous viewport, zero corner badges,
 *   compact translucent icon-only fullscreen button, tap OSD for Fit/Fill & Quality/Speed/PiP.
 * - Landscape: 5/7 split with unobstructed viewfinder and thumb transport dock.
 * - Fullscreen Video: full-bleed ExoPlayer with gestures, lock toggle, storyboard scrub, and Void HUD.
 * - Strict 500ms tick isolation: sub-composables receive primitive/stable params so ONLY the seekbar
 *   recomposes on playback position ticks.
 */
@OptIn(UnstableApi::class)
@Composable
fun VoidPlayerSheet(
    playback: PlaybackUiState,
    exoPlayer: ExoPlayer?,
    storyboardManager: StoryboardManager,
    favoriteIds: Set<String>,
    isFullscreen: Boolean,
    hasExternalOverlayOpen: Boolean,
    openQueueTrigger: Int,
    onConsumeOpenQueue: () -> Unit,
    onCollapse: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onShuffleUpcoming: () -> Unit,
    onSetAudioOnly: (Boolean) -> Unit,
    onToggleAudioOnly: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenSpeed: () -> Unit,
    onCycleLoop: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenChapters: () -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    onTemp2xBoost: (Boolean) -> Unit,
    onUndoSponsorSkip: () -> Unit,
    onRetry: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: (Boolean) -> Unit,
    onSaveQueueAsPlaylist: (List<VideoItem>) -> Unit,
    onPlayRelated: (VideoItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
) {
    val item = playback.currentItem ?: return
    val isFavorite = item.videoId in favoriteIds
    val isAudioMode = playback.effectiveAudioOnly
    var showQueueScreen by remember { mutableStateOf(false) }

    LaunchedEffect(openQueueTrigger) {
        if (openQueueTrigger > 0) {
            showQueueScreen = true
            onConsumeOpenQueue()
        }
    }

    BackHandler(enabled = showQueueScreen && !hasExternalOverlayOpen) {
        showQueueScreen = false
    }

    if (isFullscreen && !isAudioMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            VoidFullscreenVideoStage(
                playback = playback,
                item = item,
                exoPlayer = exoPlayer,
                storyboardManager = storyboardManager,
                onTogglePlayPause = onTogglePlayPause,
                onSeekTo = onSeekTo,
                onSeekBy = onSeekBy,
                onSkipNext = onSkipNext,
                onToggleFullscreen = onToggleFullscreen,
                onEnterPip = onEnterPip,
                onOpenQuality = onOpenQuality,
                onOpenSpeed = onOpenSpeed,
                onOpenChapters = onOpenChapters,
                onOpenQueue = { showQueueScreen = true },
                onTemp2xBoost = onTemp2xBoost,
                onUndoSponsorSkip = onUndoSponsorSkip,
                onRetry = onRetry,
            )

            AnimatedVisibility(
                visible = showQueueScreen,
                enter = slideInHorizontally { it } + fadeIn(),
                exit = slideOutHorizontally { it } + fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                VoidPlayerQueueScreen(
                    playback = playback,
                    favoriteIds = favoriteIds,
                    onBack = { showQueueScreen = false },
                    onShuffleUpcoming = onShuffleUpcoming,
                    onPlayQueueIndex = onPlayQueueIndex,
                    onMoveQueueItem = onMoveQueueItem,
                    onRemoveFromQueue = onRemoveFromQueue,
                    onClearQueue = onClearQueue,
                    onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                    onPlayRelated = onPlayRelated,
                    onEnqueue = onEnqueue,
                )
            }
        }
        return
    }

    val coverArtModel = playback.currentBundle?.bestThumbnail?.ifBlank { item.normalizedThumbnailUrl }
        ?: item.normalizedThumbnailUrl

    val qualityLabel = remember(playback.selectedQuality, playback.isLocalMedia) {
        when {
            playback.isLocalMedia -> ""
            playback.selectedQuality.equals("auto", ignoreCase = true) -> "Auto"
            else -> "${playback.selectedQuality}p"
        }
    }
    val speedLabel = remember(playback.speed) {
        if (playback.speed == playback.speed.toInt().toFloat()) "${playback.speed.toInt()}.0x" else "${playback.speed}x"
    }
    val subtitleText = remember(item.channel, item.album, item.isLocal, item.durationSec) {
        listOfNotNull(
            item.channel.takeIf { it.isNotBlank() },
            when {
                item.isLocal && item.album.isNotBlank() && !item.album.equals("<unknown>", ignoreCase = true) -> item.album
                item.isLocal -> "Offline"
                item.displayDuration.isNotBlank() -> item.displayDuration
                else -> null
            },
        ).joinToString(" · ").ifBlank { "HyprTube" }
    }

    val showPoster = playback.currentBundle == null && !playback.isPlaying && !playback.isResolving && playback.positionMs == 0L
    val skippedLabel = playback.skippedNotice?.segment?.displayLabel

    val layout = LocalHyprLayout.current
    val isLandscape = layout.useHorizontalPlayer

    Box(modifier = Modifier.fillMaxSize()) {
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
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // Left 5 cols: Minimize + Mode Switch + Unobstructed Media Viewfinder
                    Column(
                        modifier = Modifier
                            .weight(5f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VoidCircleIconButton(
                                icon = VoidIcons.ChevronDown,
                                contentDescription = "Minimizar reproductor",
                                size = 40.dp,
                                border = false,
                                onClick = onCollapse,
                            )
                            if (!playback.isLocalAudio) {
                                VoidSegmentedBar(
                                    options = listOf("Música", "Video"),
                                    selectedIndex = if (isAudioMode) 0 else 1,
                                    onSelect = { onSetAudioOnly(it == 0) },
                                    bordered = false,
                                    fillWidth = false,
                                    minHeight = 32.dp,
                                )
                            }
                        }

                        VoidPlayerMediaViewfinder(
                            title = item.title,
                            coverArtModel = coverArtModel,
                            exoPlayer = exoPlayer,
                            isAudioMode = isAudioMode,
                            isPlaying = playback.isPlaying,
                            isLoading = playback.isResolving || playback.isBuffering,
                            showPoster = showPoster,
                            errorMessage = playback.errorMessage,
                            isTemp2xBoost = playback.isTemp2xBoost,
                            skippedNoticeLabel = skippedLabel,
                            isLocalMedia = playback.isLocalMedia,
                            qualityLabel = qualityLabel,
                            speedLabel = speedLabel,
                            edgeToEdge = false,
                            onOpenQuality = onOpenQuality,
                            onOpenSpeed = onOpenSpeed,
                            onEnterPip = onEnterPip,
                            onOpenFullscreen = onToggleFullscreen,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekBy = onSeekBy,
                            onTemp2xBoost = onTemp2xBoost,
                            onUndoSponsorSkip = onUndoSponsorSkip,
                            onRetry = onRetry,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }

                    // Right 7 cols: Metadata + Scrubber + Secondary Tools + 3-Capsule Dock
                    Column(
                        modifier = Modifier
                            .weight(7f)
                            .fillMaxHeight()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val trackPos = if (playback.queue.size > 1 && playback.currentIndex >= 0) {
                                    "PISTA ${playback.currentIndex + 1}/${playback.queue.size}"
                                } else if (playback.isLocalMedia) {
                                    "ARCHIVO LOCAL"
                                } else {
                                    "EN LÍNEA"
                                }
                                Text(
                                    text = trackPos,
                                    style = VoidTextStyles.LabelXs,
                                    color = VoidColors.OnSurfaceVariant,
                                )
                                Text(
                                    text = item.title,
                                    style = VoidTextStyles.HeadlineLgMobile,
                                    color = VoidColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                                Text(
                                    text = subtitleText,
                                    style = VoidTextStyles.BodyMd,
                                    color = VoidColors.Secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                VoidFavoriteButton(
                                    isFavorite = isFavorite,
                                    onClick = { onToggleFavorite(item) },
                                )
                                VoidPlayerOverflowMenu(
                                    isLocalAudio = playback.isLocalAudio,
                                    isLocalMedia = playback.isLocalMedia,
                                    isAudioMode = isAudioMode,
                                    isPlaylist = item.isPlaylist,
                                    chaptersCount = playback.chapters.size,
                                    equalizerEnabled = playback.equalizerEnabled,
                                    equalizerProfileName = playback.equalizerProfileName,
                                    qualityLabel = qualityLabel,
                                    speedLabel = speedLabel,
                                    onOpenQueue = { showQueueScreen = true },
                                    onOpenQuality = onOpenQuality,
                                    onOpenSpeed = onOpenSpeed,
                                    onOpenAudioFx = onOpenAudioFx,
                                    onOpenChapters = onOpenChapters,
                                    onEnterPip = onEnterPip,
                                    onDownload = { onDownload(item) },
                                    onAddToPlaylist = { onAddToPlaylist(item) },
                                    onShare = { onShare(item) },
                                )
                            }
                        }

                        HyprStoryboardSeekbar(
                            positionMs = playback.positionMs,
                            durationMs = playback.durationMs,
                            bufferedMs = playback.bufferedPositionMs,
                            chapters = playback.chapters,
                            sponsorSegments = playback.sponsorSegments,
                            storyboardManager = if (isAudioMode) null else storyboardManager,
                            showTimestamps = true,
                            onSeekTo = onSeekTo,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            VoidSecondaryToolsStrip(
                                isLocalAudio = playback.isLocalAudio,
                                isAudioMode = isAudioMode,
                                equalizerEnabled = playback.equalizerEnabled,
                                isShuffleActive = playback.isPlaylistShuffleActive,
                                loopMode = playback.loopMode,
                                sleepTimerOption = playback.sleepTimerOption,
                                sleepTimerRemainingSec = playback.sleepTimerRemainingSec,
                                onShuffle = onShuffleUpcoming,
                                onOpenQueue = { showQueueScreen = true },
                                onOpenTimer = onOpenSleepTimer,
                                onAudioOnlyOrFx = { if (playback.isLocalAudio) onOpenAudioFx() else onToggleAudioOnly() },
                                onCycleLoop = onCycleLoop,
                            )
                            VoidAsymmetricTransportDock(
                                isPlaying = playback.isPlaying,
                                isLoading = playback.isResolving || playback.isBuffering,
                                onSkipPrevious = onSkipPrevious,
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipNext = onSkipNext,
                            )
                        }
                    }
                }
            } else {
                // --- PORTRAIT VOID BENTO PLAYER ---
                // Video Mode expands edge-to-edge to fill ALL available height above title/scrubber (like Akira)!
                val controlsMaxW = layout.playerControlsMaxWidth

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .then(
                                if (controlsMaxW != Dp.Unspecified) Modifier.widthIn(max = controlsMaxW)
                                else Modifier
                            )
                            .fillMaxSize()
                            .padding(top = 10.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Top Player Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoidDimens.PageMargin),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VoidCircleIconButton(
                                icon = VoidIcons.ChevronDown,
                                contentDescription = "Minimizar reproductor",
                                border = false,
                                onClick = onCollapse,
                            )

                            if (!playback.isLocalAudio) {
                                VoidSegmentedBar(
                                    options = listOf("Música", "Video"),
                                    selectedIndex = if (isAudioMode) 0 else 1,
                                    onSelect = { onSetAudioOnly(it == 0) },
                                    bordered = false,
                                    fillWidth = false,
                                    minHeight = 32.dp,
                                )
                            } else {
                                Text(
                                    text = "REPRODUCTOR",
                                    style = VoidTextStyles.LabelSm,
                                    color = VoidColors.OnSurfaceVariant,
                                )
                            }

                            VoidPlayerOverflowMenu(
                                isLocalAudio = playback.isLocalAudio,
                                isLocalMedia = playback.isLocalMedia,
                                isAudioMode = isAudioMode,
                                isPlaylist = item.isPlaylist,
                                chaptersCount = playback.chapters.size,
                                equalizerEnabled = playback.equalizerEnabled,
                                equalizerProfileName = playback.equalizerProfileName,
                                qualityLabel = qualityLabel,
                                speedLabel = speedLabel,
                                onOpenQueue = { showQueueScreen = true },
                                onOpenQuality = onOpenQuality,
                                onOpenSpeed = onOpenSpeed,
                                onOpenAudioFx = onOpenAudioFx,
                                onOpenChapters = onOpenChapters,
                                onEnterPip = onEnterPip,
                                onDownload = { onDownload(item) },
                                onAddToPlaylist = { onAddToPlaylist(item) },
                                onShare = { onShare(item) },
                            )
                        }

                        // Main Stage: Full-height Edge-to-Edge Video Stage OR Clean Square Music Art + Title + Scrubber
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalArrangement = if (isAudioMode) {
                                Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
                            } else {
                                Arrangement.spacedBy(12.dp)
                            },
                        ) {
                            if (isAudioMode) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                        .padding(horizontal = VoidDimens.PageMargin),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    VoidPlayerMediaViewfinder(
                                        title = item.title,
                                        coverArtModel = coverArtModel,
                                        exoPlayer = exoPlayer,
                                        isAudioMode = true,
                                        isPlaying = playback.isPlaying,
                                        isLoading = playback.isResolving || playback.isBuffering,
                                        showPoster = showPoster,
                                        errorMessage = playback.errorMessage,
                                        isTemp2xBoost = playback.isTemp2xBoost,
                                        skippedNoticeLabel = skippedLabel,
                                        isLocalMedia = playback.isLocalMedia,
                                        qualityLabel = qualityLabel,
                                        speedLabel = speedLabel,
                                        edgeToEdge = false,
                                        onOpenQuality = onOpenQuality,
                                        onOpenSpeed = onOpenSpeed,
                                        onEnterPip = onEnterPip,
                                        onOpenFullscreen = onToggleFullscreen,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSeekBy = onSeekBy,
                                        onTemp2xBoost = onTemp2xBoost,
                                        onUndoSponsorSkip = onUndoSponsorSkip,
                                        onRetry = onRetry,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f),
                                    )
                                }
                            } else {
                                // Large Edge-to-Edge Video Stage filling all available height above title & scrubber!
                                VoidPlayerMediaViewfinder(
                                    title = item.title,
                                    coverArtModel = coverArtModel,
                                    exoPlayer = exoPlayer,
                                    isAudioMode = false,
                                    isPlaying = playback.isPlaying,
                                    isLoading = playback.isResolving || playback.isBuffering,
                                    showPoster = showPoster,
                                    errorMessage = playback.errorMessage,
                                    isTemp2xBoost = playback.isTemp2xBoost,
                                    skippedNoticeLabel = skippedLabel,
                                    isLocalMedia = playback.isLocalMedia,
                                    qualityLabel = qualityLabel,
                                    speedLabel = speedLabel,
                                    edgeToEdge = true,
                                    onOpenQuality = onOpenQuality,
                                    onOpenSpeed = onOpenSpeed,
                                    onEnterPip = onEnterPip,
                                    onOpenFullscreen = onToggleFullscreen,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSeekBy = onSeekBy,
                                    onTemp2xBoost = onTemp2xBoost,
                                    onUndoSponsorSkip = onUndoSponsorSkip,
                                    onRetry = onRetry,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .heightIn(min = 220.dp),
                                )
                            }

                            // Title & Favorite Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = VoidDimens.PageMargin),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.title,
                                        style = VoidTextStyles.HeadlineLgMobile,
                                        color = VoidColors.OnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subtitleText,
                                        style = VoidTextStyles.BodyMd,
                                        color = VoidColors.Secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                VoidFavoriteButton(
                                    isFavorite = isFavorite,
                                    onClick = { onToggleFavorite(item) },
                                )
                            }

                            // Scrubber Directly Under Title
                            HyprStoryboardSeekbar(
                                positionMs = playback.positionMs,
                                durationMs = playback.durationMs,
                                bufferedMs = playback.bufferedPositionMs,
                                chapters = playback.chapters,
                                sponsorSegments = playback.sponsorSegments,
                                storyboardManager = if (isAudioMode) null else storyboardManager,
                                showTimestamps = true,
                                onSeekTo = onSeekTo,
                                modifier = Modifier.padding(horizontal = VoidDimens.PageMargin),
                            )
                        }

                        // Bottom Thumb Zone: Quiet Secondary Strip + Asymmetric 3-Capsule Transport
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoidDimens.PageMargin),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            VoidSecondaryToolsStrip(
                                isLocalAudio = playback.isLocalAudio,
                                isAudioMode = isAudioMode,
                                equalizerEnabled = playback.equalizerEnabled,
                                isShuffleActive = playback.isPlaylistShuffleActive,
                                loopMode = playback.loopMode,
                                sleepTimerOption = playback.sleepTimerOption,
                                sleepTimerRemainingSec = playback.sleepTimerRemainingSec,
                                onShuffle = onShuffleUpcoming,
                                onOpenQueue = { showQueueScreen = true },
                                onOpenTimer = onOpenSleepTimer,
                                onAudioOnlyOrFx = { if (playback.isLocalAudio) onOpenAudioFx() else onToggleAudioOnly() },
                                onCycleLoop = onCycleLoop,
                            )
                            VoidAsymmetricTransportDock(
                                isPlaying = playback.isPlaying,
                                isLoading = playback.isResolving || playback.isBuffering,
                                onSkipPrevious = onSkipPrevious,
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipNext = onSkipNext,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showQueueScreen,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            VoidPlayerQueueScreen(
                playback = playback,
                favoriteIds = favoriteIds,
                onBack = { showQueueScreen = false },
                onShuffleUpcoming = onShuffleUpcoming,
                onPlayQueueIndex = onPlayQueueIndex,
                onMoveQueueItem = onMoveQueueItem,
                onRemoveFromQueue = onRemoveFromQueue,
                onClearQueue = onClearQueue,
                onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                onPlayRelated = onPlayRelated,
                onEnqueue = onEnqueue,
            )
        }
    }
}

/**
 * Clean, distraction-free Media Viewfinder:
 * - Zero permanent corner pills (`LOCAL · AUDIO` / `LOCAL · VIDEO` / `1.0x` removed).
 * - Compact, translucent, icon-only fullscreen button (`34dp` circle) in bottom-right of video.
 * - Tapping video toggles subtle auto-hiding translucent OSD (Fit/Fill, Speed, Quality, PiP).
 * - Accepts ONLY primitive/stable params so 500ms position ticks NEVER recompose it.
 */
@OptIn(UnstableApi::class)
@Composable
private fun VoidPlayerMediaViewfinder(
    title: String,
    coverArtModel: String,
    exoPlayer: ExoPlayer?,
    isAudioMode: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    showPoster: Boolean,
    errorMessage: String?,
    isTemp2xBoost: Boolean,
    skippedNoticeLabel: String?,
    isLocalMedia: Boolean,
    qualityLabel: String,
    speedLabel: String,
    edgeToEdge: Boolean,
    onOpenQuality: () -> Unit,
    onOpenSpeed: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onTemp2xBoost: (Boolean) -> Unit,
    onUndoSponsorSkip: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var stageWidthPx by remember { mutableIntStateOf(1) }
    var hudLabel by remember { mutableStateOf<String?>(null) }
    var showTapOsd by remember(isAudioMode) { mutableStateOf(false) }
    var osdSeq by remember { mutableIntStateOf(0) }
    var zoomToFill by remember { mutableStateOf(false) }

    LaunchedEffect(hudLabel) {
        if (hudLabel != null) {
            delay(950L)
            hudLabel = null
        }
    }

    LaunchedEffect(showTapOsd, osdSeq, isPlaying) {
        if (showTapOsd && isPlaying) {
            delay(2_800L)
            showTapOsd = false
        }
    }

    Box(
        modifier = modifier
            .then(if (edgeToEdge) Modifier else Modifier.clip(VoidShapes.Xl))
            .background(if (isAudioMode) VoidColors.SurfaceContainerLow else Color.Black)
            .onSizeChanged { stageWidthPx = it.width.coerceAtLeast(1) }
            .then(
                if (!isAudioMode) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                showTapOsd = !showTapOsd
                                if (showTapOsd) osdSeq++
                            },
                            onDoubleTap = { offset ->
                                if (offset.x < stageWidthPx * 0.42f) {
                                    onSeekBy(-10_000L)
                                    hudLabel = "-10s"
                                } else if (offset.x > stageWidthPx * 0.58f) {
                                    onSeekBy(10_000L)
                                    hudLabel = "+10s"
                                } else {
                                    onTogglePlayPause()
                                }
                            },
                            onPress = {
                                coroutineScope {
                                    var boosted = false
                                    try {
                                        val timer = withTimeoutOrNull(420L) { tryAwaitRelease() }
                                        if (timer == null) {
                                            boosted = true
                                            onTemp2xBoost(true)
                                            tryAwaitRelease()
                                        }
                                    } finally {
                                        if (boosted) onTemp2xBoost(false)
                                    }
                                }
                            },
                        )
                    }
                } else {
                    Modifier
                }
            ),
    ) {
        if (isAudioMode) {
            AsyncImage(
                model = coverArtModel,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                    view.resizeMode = if (zoomToFill) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    view.keepScreenOn = isPlaying
                },
                onRelease = { view -> view.player = null },
                modifier = Modifier.fillMaxSize(),
            )
            if (showPoster) {
                AsyncImage(
                    model = coverArtModel,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Loading spinner in video mode
        if (!isAudioMode && isLoading && errorMessage.isNullOrBlank()) {
            CircularProgressIndicator(
                color = VoidColors.Primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.align(Alignment.Center).size(30.dp),
            )
        }

        // Error overlay with Retry
        if (!errorMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
                    .clip(VoidShapes.Lg)
                    .background(VoidColors.Overlay85)
                    .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Lg)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = errorMessage,
                    style = VoidTextStyles.BodyMd,
                    color = VoidColors.OnSurface,
                    maxLines = 3,
                )
                VoidPillButton(text = "Reintentar", primary = true, minHeight = 36.dp, onClick = onRetry)
            }
        }

        // 2x Boost / Gesture HUD pill
        val centerHud = if (isTemp2xBoost) "2.0x »" else hudLabel
        if (centerHud != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(VoidColors.Overlay85)
                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(centerHud, style = VoidTextStyles.LabelMd, color = VoidColors.OnSurface)
            }
        }

        // SponsorBlock skip notice
        if (skippedNoticeLabel != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(VoidColors.Overlay85)
                    .clickable(onClick = onUndoSponsorSkip)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Saltado: $skippedNoticeLabel · Deshacer",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.Success,
                )
            }
        }

        // Auto-hiding subtle OSD on video tap (Fit/Fill, Speed, Quality, PiP) — hidden at rest!
        if (!isAudioMode) {
            AnimatedVisibility(
                visible = showTapOsd && errorMessage.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isLocalMedia && qualityLabel.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(TranslucentOsdPillBg)
                                    .clickable { osdSeq++; onOpenQuality() }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(qualityLabel, style = VoidTextStyles.LabelXs, color = VoidColors.OnSurface)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(TranslucentOsdPillBg)
                                .clickable { osdSeq++; onOpenSpeed() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(speedLabel, style = VoidTextStyles.LabelXs, color = VoidColors.OnSurface)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(TranslucentOsdPillBg)
                                    .clickable { osdSeq++; onEnterPip() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = VoidIcons.Pip,
                                    contentDescription = "PiP",
                                    tint = VoidColors.OnSurface,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .clip(CircleShape)
                            .background(TranslucentOsdPillBg)
                            .clickable { osdSeq++; zoomToFill = !zoomToFill }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (zoomToFill) "Ajustar" else "Llenar",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurface,
                        )
                    }
                }
            }

            // Compact, translucent, icon-only Fullscreen button (no text!)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(TranslucentFsButtonBg)
                    .border(1.dp, TranslucentFsButtonBorder, CircleShape)
                    .clickable(onClick = onOpenFullscreen),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = VoidIcons.Fullscreen,
                    contentDescription = "Pantalla completa",
                    tint = VoidColors.OnSurface.copy(alpha = 0.88f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun VoidFavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isFavorite) VoidIcons.HeartFilled else VoidIcons.Heart,
            contentDescription = if (isFavorite) "Quitar de favoritas" else "Guardar en favoritas",
            tint = if (isFavorite) VoidColors.Primary else VoidColors.OnSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun VoidPlayerOverflowMenu(
    isLocalAudio: Boolean,
    isLocalMedia: Boolean,
    isAudioMode: Boolean,
    isPlaylist: Boolean,
    chaptersCount: Int,
    equalizerEnabled: Boolean,
    equalizerProfileName: String?,
    qualityLabel: String,
    speedLabel: String,
    onOpenQueue: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenChapters: () -> Unit,
    onEnterPip: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        VoidCircleIconButton(
            icon = VoidIcons.MoreVert,
            contentDescription = "Opciones de reproducción",
            border = false,
            onClick = { menuOpen = true },
        )
        if (menuOpen) {
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = VoidColors.SurfaceContainer,
                border = BorderStroke(1.dp, VoidColors.OutlineVariant),
            ) {
                if (!isLocalMedia && qualityLabel.isNotBlank()) {
                    DropdownMenuItem(
                        text = { Text("Calidad ($qualityLabel)", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                        onClick = { menuOpen = false; onOpenQuality() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Velocidad ($speedLabel)", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                    onClick = { menuOpen = false; onOpenSpeed() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isLocalAudio) "Playlist actual" else "Cola de reproducción",
                            style = VoidTextStyles.BodyMd,
                            color = VoidColors.OnSurface,
                        )
                    },
                    onClick = { menuOpen = false; onOpenQueue() },
                )
                DropdownMenuItem(
                    text = {
                        val eqText = if (equalizerEnabled) {
                            "AudioFX · ${equalizerProfileName ?: "Activo"}"
                        } else {
                            "AudioFX / Ecualizador"
                        }
                        Text(eqText, style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface)
                    },
                    onClick = { menuOpen = false; onOpenAudioFx() },
                )
                if (chaptersCount > 0) {
                    DropdownMenuItem(
                        text = { Text("Capítulos ($chaptersCount)", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                        onClick = { menuOpen = false; onOpenChapters() },
                    )
                }
                if (!isAudioMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    DropdownMenuItem(
                        text = { Text("Ventana flotante (PiP)", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                        onClick = { menuOpen = false; onEnterPip() },
                    )
                }
                if (BuildConfig.ENABLE_DOWNLOADS && !isLocalMedia && !isPlaylist) {
                    DropdownMenuItem(
                        text = { Text("Descargar MP4 / MP3", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary) },
                        onClick = { menuOpen = false; onDownload() },
                    )
                }
                if (!isPlaylist) {
                    DropdownMenuItem(
                        text = { Text("Añadir a playlist", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                        onClick = { menuOpen = false; onAddToPlaylist() },
                    )
                }
                if (!isLocalMedia) {
                    DropdownMenuItem(
                        text = { Text("Compartir enlace", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurfaceVariant) },
                        onClick = { menuOpen = false; onShare() },
                    )
                }
            }
        }
    }
}

@Composable
private fun VoidSecondaryToolsStrip(
    isLocalAudio: Boolean,
    isAudioMode: Boolean,
    equalizerEnabled: Boolean,
    isShuffleActive: Boolean,
    loopMode: LoopMode,
    sleepTimerOption: SleepTimerOption,
    sleepTimerRemainingSec: Int,
    onShuffle: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenTimer: () -> Unit,
    onAudioOnlyOrFx: () -> Unit,
    onCycleLoop: () -> Unit,
) {
    val timerActive = sleepTimerOption != SleepTimerOption.OFF
    val timerText = if (sleepTimerRemainingSec > 0) {
        YouTubeUrlParser.formatDuration(sleepTimerRemainingSec)
    } else {
        "Timer"
    }
    val loopActive = loopMode != LoopMode.OFF

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (isShuffleActive) VoidColors.Primary else Color.Transparent)
                .clickable(onClick = onShuffle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = VoidIcons.Shuffle,
                contentDescription = if (isShuffleActive) "Desactivar aleatorio (orden original)" else "Aleatorio",
                tint = if (isShuffleActive) VoidColors.OnPrimary else VoidColors.OnSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }

        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenQueue)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = VoidIcons.Queue,
                contentDescription = null,
                tint = VoidColors.OnSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text("Cola", style = VoidTextStyles.LabelSm, color = VoidColors.OnSurfaceVariant)
        }

        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .clip(CircleShape)
                .background(if (timerActive) VoidColors.SurfaceContainer else Color.Transparent)
                .clickable(onClick = onOpenTimer)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = VoidIcons.Timer,
                contentDescription = null,
                tint = if (timerActive) VoidColors.Primary else VoidColors.OnSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = timerText,
                style = VoidTextStyles.LabelSm,
                color = if (timerActive) VoidColors.Primary else VoidColors.OnSurfaceVariant,
            )
        }

        val audioOrFxActive = if (isLocalAudio) equalizerEnabled else isAudioMode
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (audioOrFxActive) VoidColors.SurfaceContainer else Color.Transparent)
                .clickable(onClick = onAudioOnlyOrFx),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = VoidIcons.Headphones,
                contentDescription = if (isLocalAudio) "AudioFX / Ecualizador" else "Modo solo audio",
                tint = if (audioOrFxActive) VoidColors.Primary else VoidColors.OnSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (loopActive) VoidColors.SurfaceContainer else Color.Transparent)
                .clickable(onClick = onCycleLoop),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (loopMode == LoopMode.ONE) VoidIcons.RepeatOne else VoidIcons.Repeat,
                contentDescription = loopMode.label,
                tint = if (loopActive) VoidColors.Primary else VoidColors.OnSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun VoidAsymmetricTransportDock(
    isPlaying: Boolean,
    isLoading: Boolean,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(3f)
                .height(56.dp)
                .clip(CircleShape)
                .background(VoidColors.SurfaceContainerLow)
                .clickable(onClick = onSkipPrevious),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = VoidIcons.SkipPrev,
                contentDescription = "Anterior",
                tint = VoidColors.OnSurface,
                modifier = Modifier.size(20.dp),
            )
        }

        Box(
            modifier = Modifier
                .weight(5f)
                .height(56.dp)
                .clip(CircleShape)
                .background(VoidColors.Primary)
                .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = VoidColors.OnPrimary,
                    strokeWidth = 2.4.dp,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) VoidIcons.Pause else VoidIcons.Play,
                    contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    tint = VoidColors.OnPrimary,
                    modifier = Modifier
                        .size(24.dp)
                        .then(if (!isPlaying) Modifier.offset(x = 1.dp) else Modifier),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(4f)
                .height(56.dp)
                .clip(CircleShape)
                .background(VoidColors.SurfaceContainerHigh)
                .clickable(onClick = onSkipNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = VoidIcons.SkipNext,
                contentDescription = "Siguiente",
                tint = VoidColors.OnSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VoidFullscreenVideoStage(
    playback: PlaybackUiState,
    item: VideoItem,
    exoPlayer: ExoPlayer?,
    storyboardManager: StoryboardManager,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenChapters: () -> Unit,
    onOpenQueue: () -> Unit,
    onTemp2xBoost: (Boolean) -> Unit,
    onUndoSponsorSkip: () -> Unit,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var showOsd by remember { mutableStateOf(true) }
    var osdSeq by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var zoomToFill by remember { mutableStateOf(false) }
    var hudLabel by remember { mutableStateOf<String?>(null) }
    var stageWidthPx by remember { mutableIntStateOf(1) }
    var stageHeightPx by remember { mutableIntStateOf(1) }

    fun bumpOsd() {
        showOsd = true
        osdSeq++
    }

    LaunchedEffect(showOsd, osdSeq, playback.isPlaying, isScrubbing) {
        if (showOsd && playback.isPlaying && !isScrubbing) {
            delay(3_200L)
            showOsd = false
        }
    }

    LaunchedEffect(hudLabel) {
        if (hudLabel != null) {
            delay(1_000L)
            hudLabel = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                stageWidthPx = it.width.coerceAtLeast(1)
                stageHeightPx = it.height.coerceAtLeast(1)
            }
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = {
                        showOsd = !showOsd
                        if (showOsd) osdSeq++
                    },
                    onDoubleTap = { offset ->
                        if (isLocked) return@detectTapGestures
                        if (offset.x < stageWidthPx * 0.42f) {
                            onSeekBy(-10_000L)
                            hudLabel = "-10s"
                        } else if (offset.x > stageWidthPx * 0.58f) {
                            onSeekBy(10_000L)
                            hudLabel = "+10s"
                        } else {
                            onTogglePlayPause()
                        }
                    },
                    onPress = {
                        if (isLocked) return@detectTapGestures
                        coroutineScope {
                            var boosted = false
                            try {
                                val timer = withTimeoutOrNull(420L) { tryAwaitRelease() }
                                if (timer == null) {
                                    boosted = true
                                    onTemp2xBoost(true)
                                    tryAwaitRelease()
                                }
                            } finally {
                                if (boosted) onTemp2xBoost(false)
                            }
                        }
                    },
                )
            }
            .pointerInput(isLocked) {
                if (isLocked) return@pointerInput
                val topEx = 56.dp.toPx()
                val botEx = 48.dp.toPx()
                val sideEx = 36.dp.toPx()
                val slop = 16.dp.toPx()
                val minStep = 24.dp.toPx()
                var accumY = 0f
                var totalDeltaY = 0f
                var isLeft = true
                var allowed = false
                var lockedAxis = false

                detectVerticalDragGestures(
                    onDragStart = { start ->
                        accumY = 0f
                        totalDeltaY = 0f
                        lockedAxis = false
                        val vOk = start.y in topEx..(stageHeightPx - botEx)
                        val sOk = start.x in sideEx..(stageWidthPx - sideEx)
                        val center = start.x in (stageWidthPx * 0.42f)..(stageWidthPx * 0.58f)
                        allowed = vOk && sOk && !center
                        isLeft = start.x < stageWidthPx * 0.42f
                    },
                    onDragEnd = { allowed = false; lockedAxis = false },
                    onDragCancel = { allowed = false; lockedAxis = false },
                    onVerticalDrag = { change, dragAmount ->
                        if (!allowed) return@detectVerticalDragGestures
                        totalDeltaY -= dragAmount
                        if (!lockedAxis) {
                            if (kotlin.math.abs(totalDeltaY) < slop) return@detectVerticalDragGestures
                            lockedAxis = true
                            accumY = 0f
                        }
                        change.consume()
                        accumY -= dragAmount
                        val threshold = (stageHeightPx / 16f).coerceAtLeast(minStep)
                        if (kotlin.math.abs(accumY) >= threshold) {
                            val step = if (accumY > 0) 1 else -1
                            accumY = 0f
                            if (isLeft && activity != null) {
                                val attrs = activity.window.attributes
                                val cur = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                val next = (cur + step * 0.06f).coerceIn(0.05f, 1.0f)
                                attrs.screenBrightness = next
                                activity.window.attributes = attrs
                                hudLabel = "Brillo ${(next * 100).roundToInt()}%"
                            } else {
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val nextVol = (curVol + step).coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                hudLabel = "Volumen ${(nextVol * 100f / maxVol).roundToInt()}%"
                            }
                        }
                    },
                )
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
                view.resizeMode = if (zoomToFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                view.keepScreenOn = playback.isPlaying && !playback.effectiveAudioOnly
            },
            onRelease = { view -> view.player = null },
            modifier = Modifier.fillMaxSize(),
        )

        if ((playback.isResolving || playback.isBuffering) && playback.errorMessage.isNullOrBlank()) {
            CircularProgressIndicator(
                color = VoidColors.Primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.align(Alignment.Center).size(34.dp),
            )
        }

        if (!playback.errorMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(VoidShapes.Xl)
                    .background(VoidColors.Overlay85)
                    .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(playback.errorMessage, style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface)
                VoidPillButton(text = "Reintentar", primary = true, onClick = onRetry)
            }
        }

        val centerHud = if (playback.isTemp2xBoost) "2.0x »" else hudLabel
        if (centerHud != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(VoidColors.Overlay85)
                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(centerHud, style = VoidTextStyles.LabelMd, color = VoidColors.OnSurface)
            }
        }

        playback.skippedNotice?.let { notice ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .displayCutoutPadding()
                    .padding(18.dp)
                    .clip(CircleShape)
                    .background(VoidColors.Overlay85)
                    .clickable(onClick = onUndoSponsorSkip)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Saltado: ${notice.segment.displayLabel} · Deshacer",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.Success,
                )
            }
        }

        AnimatedVisibility(
            visible = (showOsd || isScrubbing) && playback.errorMessage.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (isLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .padding(24.dp),
                ) {
                    VoidPillButton(
                        text = "Desbloquear",
                        leadingIcon = VoidIcons.Lock,
                        primary = true,
                        onClick = { isLocked = false; bumpOsd() },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VoidColors.Overlay75)
                            .displayCutoutPadding()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            VoidCircleIconButton(
                                icon = VoidIcons.ChevronLeft,
                                contentDescription = "Salir de pantalla completa",
                                onClick = onToggleFullscreen,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = VoidTextStyles.HeadlineSm,
                                    color = VoidColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val chText = item.channel.ifBlank { "HyprTube" }
                                Text(
                                    text = chText,
                                    style = VoidTextStyles.LabelXs,
                                    color = VoidColors.Secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val spText = if (playback.speed == playback.speed.toInt().toFloat()) "${playback.speed.toInt()}.0x" else "${playback.speed}x"
                            VoidPillButton(
                                text = spText,
                                minHeight = 36.dp,
                                horizontalPadding = 12.dp,
                                onClick = { bumpOsd(); onOpenSpeed() },
                            )
                            if (!playback.isLocalMedia) {
                                VoidPillButton(
                                    text = if (playback.selectedQuality == "auto") "Auto" else "${playback.selectedQuality}p",
                                    minHeight = 36.dp,
                                    horizontalPadding = 12.dp,
                                    onClick = { bumpOsd(); onOpenQuality() },
                                )
                            }
                            VoidPillButton(
                                text = if (zoomToFill) "Ajustar" else "Llenar",
                                minHeight = 36.dp,
                                horizontalPadding = 10.dp,
                                onClick = { bumpOsd(); zoomToFill = !zoomToFill },
                            )
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                VoidCircleIconButton(
                                    icon = VoidIcons.Pip,
                                    contentDescription = "PiP",
                                    size = 40.dp,
                                    iconSize = 16.dp,
                                    onClick = { bumpOsd(); onEnterPip() },
                                )
                            }
                            VoidCircleIconButton(
                                icon = VoidIcons.Lock,
                                contentDescription = "Bloquear controles",
                                size = 40.dp,
                                iconSize = 16.dp,
                                onClick = { isLocked = true; bumpOsd() },
                            )
                        }
                    }

                    if (!playback.isBuffering && !playback.isResolving) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(VoidColors.Overlay75)
                                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                                    .clickable { bumpOsd(); onSeekBy(-10_000L); hudLabel = "-10s" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("-10s", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurface)
                            }
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(VoidColors.Primary)
                                    .clickable { bumpOsd(); onTogglePlayPause() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playback.isPlaying) VoidIcons.Pause else VoidIcons.Play,
                                    contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir",
                                    tint = VoidColors.OnPrimary,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .then(if (!playback.isPlaying) Modifier.offset(x = 1.dp) else Modifier),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(VoidColors.Overlay75)
                                    .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                                    .clickable { bumpOsd(); onSeekBy(10_000L); hudLabel = "+10s" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("+10s", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurface)
                            }
                        }
                    } else {
                        Spacer(Modifier.height(64.dp))
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VoidColors.Overlay75)
                            .displayCutoutPadding()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HyprStoryboardSeekbar(
                            positionMs = playback.positionMs,
                            durationMs = playback.durationMs,
                            bufferedMs = playback.bufferedPositionMs,
                            chapters = playback.chapters,
                            sponsorSegments = playback.sponsorSegments,
                            storyboardManager = storyboardManager,
                            showTimestamps = false,
                            onScrubbingChanged = { scrubbing ->
                                isScrubbing = scrubbing
                                if (scrubbing) bumpOsd()
                            },
                            onSeekTo = { bumpOsd(); onSeekTo(it) },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = YouTubeUrlParser.formatDurationMs(playback.positionMs),
                                    style = VoidTextStyles.LabelSm,
                                    color = VoidColors.OnSurface,
                                )
                                Text(
                                    text = "/ ${YouTubeUrlParser.formatDurationMs(playback.durationMs)}",
                                    style = VoidTextStyles.LabelSm,
                                    color = VoidColors.OnSurfaceVariant,
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (playback.chapters.isNotEmpty()) {
                                    VoidPillButton(
                                        text = "Capítulos",
                                        minHeight = 36.dp,
                                        horizontalPadding = 12.dp,
                                        onClick = { bumpOsd(); onOpenChapters() },
                                    )
                                }
                                VoidPillButton(
                                    text = "Cola",
                                    minHeight = 36.dp,
                                    horizontalPadding = 12.dp,
                                    onClick = { bumpOsd(); onOpenQueue() },
                                )
                                VoidPillButton(
                                    text = "Siguiente",
                                    minHeight = 36.dp,
                                    horizontalPadding = 12.dp,
                                    onClick = { bumpOsd(); onSkipNext() },
                                )
                                VoidCircleIconButton(
                                    icon = VoidIcons.FullscreenExit,
                                    contentDescription = "Salir de pantalla completa",
                                    size = 40.dp,
                                    iconSize = 16.dp,
                                    onClick = onToggleFullscreen,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
