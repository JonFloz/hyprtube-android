package dev.jon.hyprtube.ui.player

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.model.ChapterItem
import dev.jon.hyprtube.model.LoopMode
import dev.jon.hyprtube.model.SleepTimerOption
import dev.jon.hyprtube.model.SponsorSegment
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.player.PlaybackUiState
import dev.jon.hyprtube.player.StoryboardManager
import dev.jon.hyprtube.ui.components.AkiraTagBadge
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprBrushes
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.HyprTabularSmall
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import dev.jon.hyprtube.ui.theme.akiraCornerReticles
import dev.jon.hyprtube.ui.theme.hyprAmbientBackground
import dev.jon.hyprtube.ui.theme.hyprAppBackground
import dev.jon.hyprtube.ui.theme.hyprCoverGlow
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferShape
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun PipVideoOnlyView(
    exoPlayer: ExoPlayer?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HyprColors.VideoBlack),
        contentAlignment = Alignment.Center,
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
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerSheet(
    playback: PlaybackUiState,
    exoPlayer: ExoPlayer?,
    storyboardManager: StoryboardManager,
    favoriteIds: Set<String>,
    isFullscreen: Boolean,
    hasExternalOverlayOpen: Boolean = false,
    openQueueTrigger: Int = 0,
    onConsumeOpenQueue: () -> Unit = {},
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
    onAddToPlaylist: (VideoItem) -> Unit = {},
) {
    val item = playback.currentItem ?: return
    if (isVoidTheme()) {
        VoidPlayerSheet(
            playback = playback,
            exoPlayer = exoPlayer,
            storyboardManager = storyboardManager,
            favoriteIds = favoriteIds,
            isFullscreen = isFullscreen,
            hasExternalOverlayOpen = hasExternalOverlayOpen,
            openQueueTrigger = openQueueTrigger,
            onConsumeOpenQueue = onConsumeOpenQueue,
            onCollapse = onCollapse,
            onToggleFullscreen = onToggleFullscreen,
            onEnterPip = onEnterPip,
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSeekBy = onSeekBy,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onShuffleUpcoming = onShuffleUpcoming,
            onSetAudioOnly = onSetAudioOnly,
            onToggleAudioOnly = onToggleAudioOnly,
            onOpenQuality = onOpenQuality,
            onOpenSpeed = onOpenSpeed,
            onCycleLoop = onCycleLoop,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenAudioFx = onOpenAudioFx,
            onOpenChapters = onOpenChapters,
            onToggleFavorite = onToggleFavorite,
            onDownload = onDownload,
            onShare = onShare,
            onTemp2xBoost = onTemp2xBoost,
            onUndoSponsorSkip = onUndoSponsorSkip,
            onRetry = onRetry,
            onPlayQueueIndex = onPlayQueueIndex,
            onMoveQueueItem = onMoveQueueItem,
            onRemoveFromQueue = onRemoveFromQueue,
            onClearQueue = onClearQueue,
            onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
            onPlayRelated = onPlayRelated,
            onPlayNext = onPlayNext,
            onEnqueue = onEnqueue,
            onAddToPlaylist = onAddToPlaylist,
        )
        return
    }
    val isAkira = isAkiraTheme()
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

    // Fullscreen immersive video stage matching pantallas.png ("Pantalla completa")
    if (isFullscreen && !isAudioMode) {
        HyprVideoStage(
            playback = playback,
            item = item,
            exoPlayer = exoPlayer,
            storyboardManager = storyboardManager,
            isFavorite = isFavorite,
            isFullscreen = true,
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSeekBy = onSeekBy,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onToggleFullscreen = onToggleFullscreen,
            onEnterPip = onEnterPip,
            onSwitchToMusic = {
                onToggleFullscreen()
                onSetAudioOnly(true)
            },
            onOpenQuality = onOpenQuality,
            onOpenSpeed = onOpenSpeed,
            onCycleLoop = onCycleLoop,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenAudioFx = onOpenAudioFx,
            onOpenChapters = onOpenChapters,
            onToggleFavorite = { onToggleFavorite(item) },
            onDownload = { onDownload(item) },
            onAddToPlaylist = { onAddToPlaylist(item) },
            onShare = { onShare(item) },
            onTemp2xBoost = onTemp2xBoost,
            onUndoSponsorSkip = onUndoSponsorSkip,
            onRetry = onRetry,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    val sourceContextLabel = remember(item) {
        when {
            item.isLocal && !item.isLocalVideo -> {
                item.album.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    ?: item.folderPath.substringAfterLast('/').takeIf { it.isNotBlank() }
                    ?: "Música local"
            }
            item.isLocalVideo -> "Videos locales"
            else -> item.channel.takeIf { it.isNotBlank() } ?: "YouTube"
        }
    }
    val queuePositionText = remember(playback.currentIndex, playback.queue.size) {
        if (playback.queue.size > 1 && playback.currentIndex >= 0) {
            "${playback.currentIndex + 1}/${playback.queue.size}"
        } else {
            null
        }
    }
    val coverArtModel = playback.currentBundle?.bestThumbnail?.ifBlank { item.normalizedThumbnailUrl }
        ?: item.normalizedThumbnailUrl

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .hyprAppBackground(isAkira)
                // Absorb all pointer events on empty player background so taps/drags never leak through to screens underneath
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                },
        ) {
            val layout = LocalHyprLayout.current
            val isLandscape = layout.useHorizontalPlayer
            val availWidth = maxWidth
            val availHeight = maxHeight

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .then(
                        if (isLandscape) {
                            Modifier
                                .displayCutoutPadding()
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                        } else {
                            Modifier
                        }
                    ),
            ) {
                // Top bar: ChevronDown + ("Reproduciendo desde" / Música|Video segmented pill) + Overflow ⋮
                PlayerTopBar(
                    audioOnly = isAudioMode,
                    isLocalAudio = playback.isLocalAudio,
                    isLocalMedia = playback.isLocalMedia,
                    sourceLabel = sourceContextLabel,
                    queueMenuLabel = if (playback.isLocalAudio) "Playlist actual" else "Cola de reproducción",
                    hasChapters = playback.chapters.isNotEmpty(),
                    equalizerEnabled = playback.equalizerEnabled,
                    equalizerProfileName = playback.equalizerProfileName,
                    onCollapse = onCollapse,
                    onSelectMusic = { onSetAudioOnly(true) },
                    onSelectVideo = { onSetAudioOnly(false) },
                    onOpenQueue = { showQueueScreen = true },
                    onOpenAudioFx = onOpenAudioFx,
                    onOpenChapters = onOpenChapters,
                    onEnterPip = onEnterPip,
                    onToggleFullscreen = onToggleFullscreen,
                    onAddToPlaylist = { onAddToPlaylist(item) },
                    onShare = { onShare(item) },
                )

                if (isLandscape) {
                    // Redesigned Horizontal Layout: Queue is now an independent section opened via the queue button!
                    // Left: Hero circular cover + progress arc (Music) or 16:9 video + seekbar (Video).
                    // Right: Centered Title with Heart & Queue button + compact icon-only options + bottom-anchored transport.
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                            .padding(horizontal = HyprDimens.ScreenMarginH, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isAudioMode) {
                            Box(
                                modifier = Modifier
                                    .weight(0.95f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.Center,
                            ) {
                                val ringSize = (availHeight - 86.dp)
                                    .coerceAtMost(availWidth * 0.40f)
                                    .coerceIn(172.dp, 260.dp)
                                CircularMusicHero(
                                    artModel = coverArtModel,
                                    contentDescription = item.title,
                                    positionMs = playback.positionMs,
                                    durationMs = playback.durationMs,
                                    bufferedMs = playback.bufferedPositionMs,
                                    sponsorSegments = playback.sponsorSegments,
                                    ringDiameter = ringSize,
                                    onSeekTo = onSeekTo,
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1.18f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                HyprVideoStage(
                                    playback = playback,
                                    item = item,
                                    exoPlayer = exoPlayer,
                                    storyboardManager = storyboardManager,
                                    isFavorite = isFavorite,
                                    isFullscreen = false,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSeekTo = onSeekTo,
                                    onSeekBy = onSeekBy,
                                    onSkipNext = onSkipNext,
                                    onSkipPrevious = onSkipPrevious,
                                    onToggleFullscreen = onToggleFullscreen,
                                    onEnterPip = onEnterPip,
                                    onSwitchToMusic = { onSetAudioOnly(true) },
                                    onOpenQuality = onOpenQuality,
                                    onOpenSpeed = onOpenSpeed,
                                    onCycleLoop = onCycleLoop,
                                    onOpenSleepTimer = onOpenSleepTimer,
                                    onOpenAudioFx = onOpenAudioFx,
                                    onOpenChapters = onOpenChapters,
                                    onToggleFavorite = { onToggleFavorite(item) },
                                    onDownload = { onDownload(item) },
                                    onAddToPlaylist = { onAddToPlaylist(item) },
                                    onShare = { onShare(item) },
                                    onTemp2xBoost = onTemp2xBoost,
                                    onUndoSponsorSkip = onUndoSponsorSkip,
                                    onRetry = onRetry,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 140.dp, max = (availHeight - 118.dp).coerceAtLeast(155.dp))
                                        .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                                        .clip(RoundedCornerShape(HyprDimens.ThumbRadius)),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                HyprStoryboardSeekbar(
                                    positionMs = playback.positionMs,
                                    durationMs = playback.durationMs,
                                    bufferedMs = playback.bufferedPositionMs,
                                    chapters = playback.chapters,
                                    sponsorSegments = playback.sponsorSegments,
                                    storyboardManager = storyboardManager,
                                    showTimestamps = true,
                                    onSeekTo = onSeekTo,
                                )
                            }
                        }

                        // Right Control Column — Title in upper/mid area, compact icon options & transport anchored at bottom
                        Column(
                            modifier = Modifier
                                .weight(if (isAudioMode) 1.05f else 0.88f)
                                .fillMaxHeight()
                                .padding(bottom = 4.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                PlayerTitleRow(
                                    item = item,
                                    artistOverride = if (isAudioMode) playback.currentBundle?.artist else null,
                                    queueCounter = queuePositionText,
                                    isFavorite = isFavorite,
                                    onToggleFavorite = { onToggleFavorite(item) },
                                    onOpenQueue = { showQueueScreen = true },
                                )
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                PlayerCompactOptionsRow(
                                    playback = playback,
                                    onOpenQuality = onOpenQuality,
                                    onOpenAudioFx = onOpenAudioFx,
                                    onOpenSpeed = onOpenSpeed,
                                    onOpenSleepTimer = onOpenSleepTimer,
                                    onDownload = { onDownload(item) },
                                    onAddToPlaylist = { onAddToPlaylist(item) },
                                )

                                PlayerTransportControls(
                                    playback = playback,
                                    showLoadingInPlayButton = isAudioMode,
                                    playButtonSize = 60.dp,
                                    onCycleLoop = onCycleLoop,
                                    onPrevious = onSkipPrevious,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onNext = onSkipNext,
                                    onShuffle = onShuffleUpcoming,
                                )
                            }
                        }
                    }
                } else {
                    // Portrait Phone Layout matching Reference Image 1 (Offline Music, Online Music, Offline Video, Online Video)
                    // Enlarged hero viewport filling vertical space cleanly; Title + compact icon-only options + main transport
                    // anchored as low as possible for fast one-handed thumb reach.
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Enlarged Hero Section filling available space without wasted gaps above/below
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isAudioMode) {
                                val ringDiameter = (availWidth * if (layout.isTablet) 0.56f else 0.85f)
                                    .coerceAtMost((availHeight * 0.48f).coerceAtLeast(layout.playerArtMinDiameter))
                                    .coerceIn(layout.playerArtMinDiameter, layout.playerArtMaxDiameter)
                                CircularMusicHero(
                                    artModel = coverArtModel,
                                    contentDescription = item.title,
                                    positionMs = playback.positionMs,
                                    durationMs = playback.durationMs,
                                    bufferedMs = playback.bufferedPositionMs,
                                    sponsorSegments = playback.sponsorSegments,
                                    ringDiameter = ringDiameter,
                                    onSeekTo = onSeekTo,
                                )
                            } else {
                                val videoStageHeight = (availHeight * layout.playerVideoHeightFraction)
                                    .coerceIn(layout.playerVideoMinHeight, layout.playerVideoMaxHeight)
                                val videoContainerMod = if (layout.isTablet) {
                                    Modifier.widthIn(max = 760.dp).fillMaxWidth()
                                } else {
                                    Modifier.fillMaxWidth()
                                }
                                Column(
                                    modifier = videoContainerMod,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    HyprVideoStage(
                                        playback = playback,
                                        item = item,
                                        exoPlayer = exoPlayer,
                                        storyboardManager = storyboardManager,
                                        isFavorite = isFavorite,
                                        isFullscreen = false,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSeekTo = onSeekTo,
                                        onSeekBy = onSeekBy,
                                        onSkipNext = onSkipNext,
                                        onSkipPrevious = onSkipPrevious,
                                        onToggleFullscreen = onToggleFullscreen,
                                        onEnterPip = onEnterPip,
                                        onSwitchToMusic = { onSetAudioOnly(true) },
                                        onOpenQuality = onOpenQuality,
                                        onOpenSpeed = onOpenSpeed,
                                        onCycleLoop = onCycleLoop,
                                        onOpenSleepTimer = onOpenSleepTimer,
                                        onOpenAudioFx = onOpenAudioFx,
                                        onOpenChapters = onOpenChapters,
                                        onToggleFavorite = { onToggleFavorite(item) },
                                        onDownload = { onDownload(item) },
                                        onAddToPlaylist = { onAddToPlaylist(item) },
                                        onShare = { onShare(item) },
                                        onTemp2xBoost = onTemp2xBoost,
                                        onUndoSponsorSkip = onUndoSponsorSkip,
                                        onRetry = onRetry,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(videoStageHeight),
                                    )
                                    Box(modifier = Modifier.padding(horizontal = HyprDimens.ScreenMarginH)) {
                                        HyprStoryboardSeekbar(
                                            positionMs = playback.positionMs,
                                            durationMs = playback.durationMs,
                                            bufferedMs = playback.bufferedPositionMs,
                                            chapters = playback.chapters,
                                            sponsorSegments = playback.sponsorSegments,
                                            storyboardManager = storyboardManager,
                                            showTimestamps = true,
                                            onSeekTo = onSeekTo,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Lower Ergonomic Cluster: Title (Heart | Centered Title | Queue) -> Compact Icon Options -> Main Transport
                        val controlsMod = if (layout.playerControlsMaxWidth != Dp.Unspecified) {
                            Modifier
                                .widthIn(max = layout.playerControlsMaxWidth)
                                .fillMaxWidth()
                                .padding(horizontal = layout.screenMarginH)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = layout.screenMarginH)
                        }
                        Column(
                            modifier = controlsMod,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            PlayerTitleRow(
                                item = item,
                                artistOverride = if (isAudioMode) playback.currentBundle?.artist else null,
                                queueCounter = queuePositionText,
                                isFavorite = isFavorite,
                                onToggleFavorite = { onToggleFavorite(item) },
                                onOpenQueue = { showQueueScreen = true },
                            )

                            PlayerCompactOptionsRow(
                                playback = playback,
                                onOpenQuality = onOpenQuality,
                                onOpenAudioFx = onOpenAudioFx,
                                onOpenSpeed = onOpenSpeed,
                                onOpenSleepTimer = onOpenSleepTimer,
                                onDownload = { onDownload(item) },
                                onAddToPlaylist = { onAddToPlaylist(item) },
                            )

                            PlayerTransportControls(
                                playback = playback,
                                showLoadingInPlayButton = isAudioMode,
                                onCycleLoop = onCycleLoop,
                                onPrevious = onSkipPrevious,
                                onTogglePlayPause = onTogglePlayPause,
                                onNext = onSkipNext,
                                onShuffle = onShuffleUpcoming,
                            )
                        }
                    }
                }
            }
        }

        // Independent Queue Screen overlay opened from the Queue button (≡♪)
        AnimatedVisibility(
            visible = showQueueScreen,
            enter = slideInHorizontally { it / 3 } + fadeIn(),
            exit = slideOutHorizontally { it / 3 } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            PlayerQueueScreen(
                playback = playback,
                favoriteIds = favoriteIds,
                onBack = { showQueueScreen = false },
                onTogglePlayPause = onTogglePlayPause,
                onShuffleUpcoming = onShuffleUpcoming,
                onCycleLoop = onCycleLoop,
                onPlayQueueIndex = onPlayQueueIndex,
                onMoveQueueItem = onMoveQueueItem,
                onRemoveFromQueue = onRemoveFromQueue,
                onClearQueue = onClearQueue,
                onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                onPlayRelated = onPlayRelated,
                onPlayNext = onPlayNext,
                onEnqueue = onEnqueue,
                onToggleFavorite = onToggleFavorite,
                onDownload = onDownload,
                onShare = onShare,
                onAddToPlaylist = onAddToPlaylist,
            )
        }
    }
}

/**
 * Circular artwork with Hypr Ambient glow, interactive circular scrubbing progress ring
 * (#33CCFF -> #FF4FD8 sweep starting at 12 o'clock), and centered bottom time pill (0:38 | 3:29).
 */
@Composable
private fun CircularMusicHero(
    artModel: Any,
    contentDescription: String,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    sponsorSegments: List<SponsorSegment>,
    ringDiameter: Dp,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val safeDur = durationMs.coerceAtLeast(1L)
    val liveFraction = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    val shownFraction = if (isDragging) dragFraction.coerceIn(0f, 1f) else liveFraction
    val shownMs = (shownFraction * safeDur).toLong()
    val bufferedFraction = (bufferedMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    val isAkira = isAkiraTheme()
    val chamferHero = rememberCyberChamferShape(14.dp, 14.dp)
    val ringPadding = if (isAkira) 22.dp else 10.dp
    val artworkSize = (ringDiameter - ringPadding * 2).coerceAtLeast(140.dp)

    fun offsetToFraction(pos: Offset, sizePx: Int): Float {
        val c = sizePx / 2f
        val rad = atan2((pos.y - c).toDouble(), (pos.x - c).toDouble())
        val deg = ((Math.toDegrees(rad) + 90.0 + 360.0) % 360.0).toFloat()
        return (deg / 360f).coerceIn(0f, 1f)
    }

    val ringSweepBrush = remember {
        Brush.sweepGradient(
            0.0f to HyprColors.BrandStart,
            0.55f to HyprColors.BrandEnd,
            1.0f to HyprColors.BrandStart,
        )
    }

    Box(
        modifier = modifier
            .size(ringDiameter)
            .then(
                if (isAkira) {
                    Modifier.akiraCornerReticles(
                        inset = 0.dp,
                        armLength = 16.dp,
                        strokeWidth = 2.dp,
                        topColor = AkiraColors.Secondary,
                        bottomColor = AkiraColors.Primary,
                    )
                } else {
                    Modifier
                }
            )
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs <= 0L) return@detectTapGestures
                    val c = size.width / 2f
                    val dist = hypot((offset.x - c).toDouble(), (offset.y - c).toDouble()).toFloat()
                    // Only seek on tap near the outer progress ring so accidental center taps don't jump
                    if (dist >= c * 0.56f) {
                        val frac = offsetToFraction(offset, size.width)
                        onSeekTo((frac * durationMs).toLong())
                    }
                }
            }
            .pointerInput(durationMs) {
                var tracking = false
                detectDragGestures(
                    onDragStart = { start ->
                        if (durationMs <= 0L) return@detectDragGestures
                        val c = size.width / 2f
                        val dist = hypot((start.x - c).toDouble(), (start.y - c).toDouble()).toFloat()
                        if (dist >= c * 0.45f) {
                            tracking = true
                            isDragging = true
                            dragFraction = offsetToFraction(start, size.width)
                        }
                    },
                    onDragEnd = {
                        if (tracking && durationMs > 0L) {
                            onSeekTo((dragFraction * durationMs).toLong())
                        }
                        tracking = false
                        isDragging = false
                    },
                    onDragCancel = {
                        tracking = false
                        isDragging = false
                    },
                    onDrag = { change, _ ->
                        if (!tracking) return@detectDragGestures
                        change.consume()
                        val next = offsetToFraction(change.position, size.width)
                        // Prevent jarring 0.99 <-> 0.01 wrap-around jumps across 12 o'clock while scrubbing
                        val delta = next - dragFraction
                        dragFraction = when {
                            delta > 0.65f -> 0f
                            delta < -0.65f -> 1f
                            else -> next
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // Album Artwork (Inset Chamfered Cyber Frame inside the ring in Akira, Circular Glow in Ambient)
        Box(
            modifier = Modifier
                .size(if (isAkira) artworkSize * 0.72f else artworkSize)
                .then(
                    if (isAkira) {
                        Modifier
                            .clip(chamferHero)
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, AkiraColors.Outline, chamferHero)
                    } else {
                        Modifier
                            .hyprCoverGlow(cornerRadius = artworkSize / 2, blurRadius = 56.dp)
                            .clip(CircleShape)
                            .background(HyprColors.SurfaceGlass)
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = artModel,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Bottom Timestamp Pill / Cyber Badge (00:38 | 03:29)
            if (!isAkira) {
                Text(
                    text = "${YouTubeUrlParser.formatDurationMs(shownMs)} | ${YouTubeUrlParser.formatDurationMs(durationMs)}",
                    style = HyprTabularSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = HyprColors.TextPrimary,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(HyprDimens.PillRadius))
                        .background(Color(0xA6101014))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }

        if (isAkira) {
            Text(
                text = "${YouTubeUrlParser.formatDurationMs(shownMs)} | ${YouTubeUrlParser.formatDurationMs(durationMs)}",
                style = AkiraTextStyles.LabelSm,
                color = AkiraColors.Secondary,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
                    .background(AkiraColors.Background)
                    .border(1.dp, AkiraColors.Secondary)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }

        // Circular Progress Arc + Interactive Thumb Knob around the artwork perimeter
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = if (isDragging) 5.5.dp.toPx() else (if (isAkira) 4.8.dp else 4.2.dp).toPx()
            val inset = 8.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val radius = arcSize.width / 2f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val strokeCap = if (isAkira) StrokeCap.Butt else StrokeCap.Round

            // Full-circle background track
            drawArc(
                color = if (isAkira) AkiraColors.SurfaceContainerHighest else HyprColors.ProgressTrack,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = strokeCap),
            )

            // Buffered arc hint
            if (bufferedFraction > 0.005f) {
                drawArc(
                    color = if (isAkira) AkiraColors.Outline else HyprColors.ProgressBuffer,
                    startAngle = -90f,
                    sweepAngle = 360f * bufferedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = strokeCap),
                )
            }

            // SponsorBlock segments along the ring if present
            if (durationMs > 0L && sponsorSegments.isNotEmpty()) {
                val durSec = durationMs / 1000.0
                sponsorSegments.forEach { seg ->
                    val startFrac = (seg.startTimeSec / durSec).toFloat().coerceIn(0f, 1f)
                    val endFrac = (seg.endTimeSec / durSec).toFloat().coerceIn(0f, 1f)
                    val sweep = ((endFrac - startFrac) * 360f).coerceAtLeast(2f)
                    val segColor = when (seg.category) {
                        "sponsor" -> if (isAkira) AkiraColors.Success else HyprColors.SponsorMarker
                        "intro", "outro" -> if (isAkira) AkiraColors.Secondary else HyprColors.IntroMarker
                        else -> if (isAkira) AkiraColors.Tertiary else HyprColors.SelfPromoMarker
                    }
                    drawArc(
                        color = segColor.copy(alpha = 0.85f),
                        startAngle = -90f + startFrac * 360f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                }
            }

            // Active Progress Arc starting at 12 o'clock (-90°)
            if (shownFraction > 0.001f) {
                if (isAkira) {
                    drawArc(
                        color = AkiraColors.Primary,
                        startAngle = -90f,
                        sweepAngle = 360f * shownFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                } else {
                    rotate(degrees = -90f, pivot = Offset(cx, cy)) {
                        drawArc(
                            brush = ringSweepBrush,
                            startAngle = 0f,
                            sweepAngle = 360f * shownFraction,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                    }
                }
            }

            // Thumb Knob positioned along the circumference at the active angle
            val angleRad = (-90.0 + 360.0 * shownFraction) * (PI / 180.0)
            val thumbCenter = Offset(
                x = cx + (radius * cos(angleRad)).toFloat(),
                y = cy + (radius * sin(angleRad)).toFloat(),
            )
            if (isAkira) {
                val sq = if (isDragging) 12.dp.toPx() else 10.dp.toPx()
                drawRect(
                    color = AkiraColors.Secondary,
                    topLeft = Offset(thumbCenter.x - sq / 2f, thumbCenter.y - sq / 2f),
                    size = Size(sq, sq),
                )
            } else {
                if (isDragging) {
                    drawCircle(
                        color = HyprColors.BrandStart.copy(alpha = 0.30f),
                        radius = 12.dp.toPx(),
                        center = thumbCenter,
                    )
                }
                drawCircle(
                    color = HyprColors.PlayCircleBg,
                    radius = if (isDragging) 7.5.dp.toPx() else 6.dp.toPx(),
                    center = thumbCenter,
                )
            }
        }
    }
}

@Composable
private fun PlayerTopBar(
    audioOnly: Boolean,
    isLocalAudio: Boolean,
    isLocalMedia: Boolean,
    sourceLabel: String,
    queueMenuLabel: String = "Cola de reproducción",
    hasChapters: Boolean,
    equalizerEnabled: Boolean,
    equalizerProfileName: String?,
    onCollapse: () -> Unit,
    onSelectMusic: () -> Unit,
    onSelectVideo: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenChapters: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isAkira = isAkiraTheme()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isAkira) 16.dp else 8.dp, vertical = if (isAkira) 6.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .size(HyprDimens.MinTouchTarget)
                .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                .then(
                    if (isAkira) {
                        Modifier
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                    } else {
                        Modifier
                    }
                )
                .clickable(onClick = onCollapse),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAkira) AkiraIcons.ChevronDown else HyprIcons.ChevronDown,
                contentDescription = "Minimizar",
                tint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                modifier = Modifier.size(if (isAkira) 20.dp else 22.dp),
            )
        }

        // Centered header: "Reproduciendo desde / <source>" for local audio,
        // or Música | Video segmented switcher when video switching is available.
        if (isLocalAudio) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = if (isAkira) "LOCAL // AUDIO" else "Reproduciendo desde",
                    style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                    color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isAkira) sourceLabel.uppercase() else sourceLabel,
                    style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.titleSmall,
                    color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .clip(if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.PillRadius))
                    .background(if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.SurfaceGlass)
                    .then(
                        if (isAkira) {
                            Modifier
                                .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                                .padding(3.dp)
                        } else {
                            Modifier
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isAkira) 4.dp else 0.dp),
            ) {
                SegmentedModeOption(
                    label = if (isAkira) "MÚSICA" else "Música",
                    selected = audioOnly,
                    onClick = onSelectMusic,
                )
                SegmentedModeOption(
                    label = if (isAkira) "VIDEO" else "Video",
                    selected = !audioOnly,
                    onClick = onSelectVideo,
                )
            }
        }

        Box {
            Box(
                modifier = Modifier
                    .size(HyprDimens.MinTouchTarget)
                    .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                    .then(
                        if (isAkira) {
                            Modifier
                                .background(AkiraColors.SurfaceContainer)
                                .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { menuExpanded = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isAkira) AkiraIcons.MoreVert else HyprIcons.MoreVert,
                    contentDescription = "Más opciones",
                    tint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (menuExpanded) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.SheetBg,
                border = BorderStroke(1.dp, if (isAkira) AkiraColors.Outline else HyprColors.SubtleDivider),
            ) {
                DropdownMenuItem(
                    text = { Text(queueMenuLabel, color = HyprColors.TextPrimary) },
                    onClick = { menuExpanded = false; onOpenQueue() },
                )
                if (!audioOnly) {
                    DropdownMenuItem(
                        text = { Text("Pantalla completa", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onToggleFullscreen() },
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        DropdownMenuItem(
                            text = { Text("Ventana flotante (PiP)", color = HyprColors.TextPrimary) },
                            onClick = { menuExpanded = false; onEnterPip() },
                        )
                    }
                }
                DropdownMenuItem(
                    text = {
                        val fxLabel = if (equalizerEnabled) {
                            "AudioFX · ${equalizerProfileName ?: "Activo"}"
                        } else {
                            "AudioFX / Ecualizador"
                        }
                        Text(fxLabel, color = HyprColors.TextPrimary)
                    },
                    onClick = { menuExpanded = false; onOpenAudioFx() },
                )
                DropdownMenuItem(
                    text = { Text("Añadir a playlist", color = HyprColors.TextPrimary) },
                    onClick = { menuExpanded = false; onAddToPlaylist() },
                )
                if (hasChapters) {
                    DropdownMenuItem(
                        text = { Text("Capítulos", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onOpenChapters() },
                    )
                }
                if (!isLocalMedia) {
                    DropdownMenuItem(
                        text = { Text("Compartir enlace", color = HyprColors.TextSecondary) },
                        onClick = { menuExpanded = false; onShare() },
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun SegmentedModeOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (isAkiraTheme()) {
        Box(
            modifier = Modifier
                .clip(AkiraShapes.Sm)
                .background(if (selected) AkiraColors.Primary else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = AkiraTextStyles.LabelMd,
                color = if (selected) AkiraColors.OnPrimary else AkiraColors.OnSurfaceVariant,
            )
        }
        return
    }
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
            .padding(horizontal = 20.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = HyprColors.TextPrimary,
        )
    }
}

/**
 * Centered Title Row matching Reference Image 1:
 * Left: Favorite (♡), Center: Title + Artist (+ subtle queue position), Right: Queue button (≡♪).
 */
@Composable
private fun PlayerTitleRow(
    item: VideoItem,
    artistOverride: String?,
    queueCounter: String?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    val subtitle = artistOverride?.takeIf { it.isNotBlank() } ?: item.channel.ifBlank { "Canal" }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isAkira) 8.dp else 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(HyprDimens.MinTouchTarget)
                .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                .then(
                    if (isAkira) {
                        Modifier
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, if (isFavorite) AkiraColors.Primary else AkiraColors.OutlineVariant, AkiraShapes.Sm)
                    } else {
                        Modifier
                    }
                )
                .clickable(onClick = onToggleFavorite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = when {
                    isAkira && isFavorite -> AkiraIcons.HeartFilled
                    isAkira -> AkiraIcons.Heart
                    isFavorite -> HyprIcons.HeartFilled
                    else -> HyprIcons.Heart
                },
                contentDescription = if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                tint = when {
                    isAkira && isFavorite -> AkiraColors.Primary
                    isAkira -> AkiraColors.OnSurfaceVariant
                    isFavorite -> HyprColors.BrandEnd
                    else -> HyprColors.TextPrimary
                },
                modifier = Modifier.size(if (isAkira) 20.dp else 22.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (isAkira) item.title.uppercase() else item.title,
                style = if (isAkira) AkiraTextStyles.HeadlineSm else MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val metaLine = if (queueCounter != null) {
                if (isAkira) "${subtitle.uppercase()} // $queueCounter" else "$subtitle  •  $queueCounter"
            } else {
                if (isAkira) subtitle.uppercase() else subtitle
            }
            Text(
                text = metaLine,
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodyMedium,
                color = if (isAkira) AkiraColors.Secondary else HyprColors.TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .size(HyprDimens.MinTouchTarget)
                .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                .then(
                    if (isAkira) {
                        Modifier
                            .background(AkiraColors.SurfaceContainer)
                            .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                    } else {
                        Modifier
                    }
                )
                .clickable(onClick = onOpenQueue),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAkira) AkiraIcons.Queue else HyprIcons.QueueMusic,
                contentDescription = "Abrir cola de reproducción",
                tint = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextPrimary,
                modifier = Modifier.size(if (isAkira) 20.dp else 23.dp),
            )
        }
    }
}

/**
 * Main Transport Row anchored at the very bottom of the player matching Reference Image 1:
 * [Repeat/Loop]  [Previous]  [Play/Pause Circle]  [Next]  [Shuffle]
 */
@Composable
private fun PlayerTransportControls(
    playback: PlaybackUiState,
    showLoadingInPlayButton: Boolean = true,
    playButtonSize: Dp = HyprDimens.PlayButtonSize,
    onCycleLoop: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoopModeButton(
            loopMode = playback.loopMode,
            onClick = onCycleLoop,
        )
        TransportIconButton(
            icon = if (isAkira) AkiraIcons.Prev else HyprIcons.Prev,
            contentDescription = "Anterior",
            tint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
            boxedInAkira = true,
            onClick = onPrevious,
        )
        PlayCircleButton(
            isPlaying = playback.isPlaying,
            isLoading = showLoadingInPlayButton && (playback.isBuffering || playback.isResolving),
            size = playButtonSize,
            onClick = onTogglePlayPause,
        )
        TransportIconButton(
            icon = if (isAkira) AkiraIcons.Next else HyprIcons.Next,
            contentDescription = "Siguiente",
            tint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
            boxedInAkira = true,
            onClick = onNext,
        )
        ShuffleToggleButton(
            active = playback.isPlaylistShuffleActive,
            isPlaylistQueue = playback.isPlaylistQueue,
            onClick = onShuffle,
        )
    }
}

@Composable
private fun ShuffleToggleButton(
    active: Boolean,
    isPlaylistQueue: Boolean,
    onClick: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    val tint = when {
        active && isAkira -> AkiraColors.Secondary
        active -> HyprColors.BrandStart
        isAkira -> AkiraColors.OnSurfaceVariant
        else -> HyprColors.TextPrimary
    }
    val contentDesc = when {
        isPlaylistQueue && active -> "Desactivar aleatorio (orden original)"
        isPlaylistQueue -> "Mezclar playlist"
        else -> "Aleatorio"
    }
    Box(
        modifier = Modifier
            .size(HyprDimens.MinTouchTarget)
            .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(if (active) 38.dp else 34.dp)
                .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                .then(
                    when {
                        active && isAkira -> Modifier
                            .background(AkiraColors.SurfaceContainerHigh)
                            .border(1.2.dp, AkiraColors.Secondary, AkiraShapes.Sm)
                        active -> Modifier
                            .background(HyprColors.ChipSelectedBg)
                            .border(1.2.dp, HyprBrushes.BrandHorizontal, CircleShape)
                        else -> Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAkira) AkiraIcons.Shuffle else HyprIcons.Shuffle,
                contentDescription = contentDesc,
                tint = tint,
                modifier = Modifier.size(if (isAkira) 21.dp else 23.dp),
            )
        }
    }
}

@Composable
private fun LoopModeButton(
    loopMode: LoopMode,
    onClick: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    val icon = when {
        isAkira && loopMode == LoopMode.ONE -> AkiraIcons.RepeatOne
        isAkira -> AkiraIcons.Repeat
        loopMode == LoopMode.ONE -> HyprIcons.RepeatOne
        else -> HyprIcons.Repeat
    }
    val tint = when (loopMode) {
        LoopMode.OFF -> if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextPrimary
        LoopMode.ONE -> if (isAkira) AkiraColors.Primary else HyprColors.BrandEnd
        LoopMode.QUEUE -> if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart
    }
    Box(
        modifier = Modifier
            .size(HyprDimens.MinTouchTarget)
            .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = loopMode.label,
            tint = tint,
            modifier = Modifier.size(if (isAkira) 21.dp else 24.dp),
        )
    }
}

@Composable
private fun TransportIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    boxedInAkira: Boolean = false,
    onClick: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    Box(
        modifier = Modifier
            .size(HyprDimens.MinTouchTarget)
            .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
            .then(
                if (isAkira && boxedInAkira) {
                    Modifier
                        .background(AkiraColors.SurfaceContainer)
                        .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(if (isAkira) 22.dp else 26.dp),
        )
    }
}

@Composable
private fun PlayCircleButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    size: Dp = HyprDimens.PlayButtonSize,
    onClick: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    val chamferBtn = rememberCyberChamferShape(10.dp, 10.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(if (isAkira) chamferBtn else CircleShape)
            .background(if (isAkira) AkiraColors.Primary else HyprColors.PlayCircleBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = if (isAkira) AkiraColors.OnPrimary else HyprColors.PlayCircleIcon,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(26.dp),
            )
        } else {
            Icon(
                imageVector = when {
                    isAkira && isPlaying -> AkiraIcons.Pause
                    isAkira -> AkiraIcons.Play
                    isPlaying -> HyprIcons.Pause
                    else -> HyprIcons.Play
                },
                contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                tint = if (isAkira) AkiraColors.OnPrimary else HyprColors.PlayCircleIcon,
                modifier = Modifier.size(if (isAkira) 28.dp else 26.dp),
            )
        }
    }
}

private fun shortQualityChip(playback: PlaybackUiState): String {
    val raw = playback.activeQualityLabel
    return when {
        raw.contains("Auto", ignoreCase = true) -> {
            val digits = raw.filter(Char::isDigit)
            if (digits.isNotEmpty()) "Auto ${digits}p" else "Auto ${playback.displayMaxHeight}p"
        }
        raw.contains("2160") || raw.contains("4K", ignoreCase = true) -> "4K"
        raw.contains("1440") || raw.contains("2K", ignoreCase = true) -> "2K"
        else -> raw
    }
}

/**
 * Compact, icon-only secondary options strip placed directly above the main transport buttons
 * (Speed, Timer, AudioFX/Quality, Playlist/Download — no text labels, Hypr gradient border when active).
 */
@Composable
private fun PlayerCompactOptionsRow(
    playback: PlaybackUiState,
    onOpenQuality: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val isAkira = isAkiraTheme()
    val speedActive = playback.speed != 1.0f
    val timerActive = playback.sleepTimerOption != SleepTimerOption.OFF
    val fxActive = playback.equalizerEnabled
    val qualityActive = playback.selectedQuality != "auto"

    if (isAkira) {
        val speedLabel = "${playback.speed}X"
        val timerLabel = if (playback.sleepTimerRemainingSec > 0) "${(playback.sleepTimerRemainingSec + 59) / 60}M" else "TMR"
        val fxLabel = if (fxActive) {
            playback.equalizerProfileName?.trim()?.take(6)?.uppercase()?.ifBlank { "EQ ON" } ?: "EQ ON"
        } else {
            "EQ"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (playback.isLocalMedia) {
                AkiraOptionTile(AkiraIcons.AudioFx, fxLabel, fxActive, onOpenAudioFx, Modifier.weight(1f))
                AkiraOptionTile(AkiraIcons.Speed, speedLabel, speedActive, onOpenSpeed, Modifier.weight(1f))
                AkiraOptionTile(AkiraIcons.Timer, timerLabel, timerActive, onOpenSleepTimer, Modifier.weight(1f))
                AkiraOptionTile(AkiraIcons.Plus, "LISTA", false, onAddToPlaylist, Modifier.weight(1f))
            } else {
                val qLbl = if (playback.effectiveAudioOnly) "HQ" else shortQualityChip(playback).replace("Auto ", "").uppercase()
                AkiraOptionTile(AkiraIcons.Quality, qLbl, qualityActive, onOpenQuality, Modifier.weight(1f))
                AkiraOptionTile(AkiraIcons.Speed, speedLabel, speedActive, onOpenSpeed, Modifier.weight(1f))
                AkiraOptionTile(AkiraIcons.Timer, timerLabel, timerActive, onOpenSleepTimer, Modifier.weight(1f))
                AkiraOptionTile(AkiraIcons.AudioFx, fxLabel, fxActive, onOpenAudioFx, Modifier.weight(1f))
                if (BuildConfig.ENABLE_DOWNLOADS) {
                    AkiraOptionTile(
                        icon = AkiraIcons.NavDownloads,
                        label = if (playback.effectiveAudioOnly) "MP3" else "MP4",
                        active = false,
                        onClick = onDownload,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (playback.isLocalMedia) {
            CompactOptionIconButton(
                icon = HyprIcons.AudioBoost,
                contentDescription = "AudioFX",
                active = fxActive,
                onClick = onOpenAudioFx,
            )
            CompactOptionIconButton(
                icon = HyprIcons.Speed,
                contentDescription = "Velocidad ${playback.speed}x",
                active = speedActive,
                onClick = onOpenSpeed,
            )
            CompactOptionIconButton(
                icon = HyprIcons.Timer,
                contentDescription = "Temporizador",
                active = timerActive,
                onClick = onOpenSleepTimer,
            )
            CompactOptionIconButton(
                icon = HyprIcons.PlaylistAdd,
                contentDescription = "Añadir a playlist",
                active = false,
                onClick = onAddToPlaylist,
            )
        } else {
            CompactOptionIconButton(
                icon = HyprIcons.Settings,
                contentDescription = "Calidad ${shortQualityChip(playback)}",
                active = qualityActive,
                onClick = onOpenQuality,
            )
            CompactOptionIconButton(
                icon = HyprIcons.Speed,
                contentDescription = "Velocidad ${playback.speed}x",
                active = speedActive,
                onClick = onOpenSpeed,
            )
            CompactOptionIconButton(
                icon = HyprIcons.Timer,
                contentDescription = "Temporizador",
                active = timerActive,
                onClick = onOpenSleepTimer,
            )
            CompactOptionIconButton(
                icon = HyprIcons.AudioBoost,
                contentDescription = "AudioFX",
                active = fxActive,
                onClick = onOpenAudioFx,
            )
            if (BuildConfig.ENABLE_DOWNLOADS) {
                CompactOptionIconButton(
                    icon = HyprIcons.Download,
                    contentDescription = "Descargar",
                    active = false,
                    onClick = onDownload,
                )
            }
        }
    }
}

@Composable
private fun AkiraOptionTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(AkiraShapes.Sm)
            .background(AkiraColors.SurfaceContainer)
            .border(1.dp, if (active) AkiraColors.Secondary else AkiraColors.OutlineVariant, AkiraShapes.Sm)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) AkiraColors.Secondary else AkiraColors.OnSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = AkiraTextStyles.LabelSm,
            color = if (active) AkiraColors.Secondary else AkiraColors.OnSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun CompactOptionIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (active) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
                .then(
                    if (active) {
                        Modifier.border(1.2.dp, HyprBrushes.BrandHorizontal, CircleShape)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) HyprColors.BrandStart else HyprColors.TextActionLabel,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun HyprVideoStage(
    playback: PlaybackUiState,
    item: VideoItem,
    exoPlayer: ExoPlayer?,
    storyboardManager: StoryboardManager,
    isFavorite: Boolean,
    isFullscreen: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onSwitchToMusic: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenSpeed: () -> Unit,
    onCycleLoop: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenChapters: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    onShare: () -> Unit,
    onTemp2xBoost: (Boolean) -> Unit,
    onUndoSponsorSkip: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val chamferHero = rememberCyberChamferShape(12.dp, 12.dp)
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    // Inline video defaults to clean unobstructed playback; Fullscreen starts with OSD visible then auto-hides
    var showOsd by remember(isFullscreen) { mutableStateOf(isFullscreen) }
    var osdInteractionSeq by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var hudLabel by remember { mutableStateOf<String?>(null) }
    var stageWidthPx by remember { mutableIntStateOf(1) }
    var stageHeightPx by remember { mutableIntStateOf(1) }
    var fsMenuExpanded by remember { mutableStateOf(false) }
    var zoomToFill by remember(isFullscreen) { mutableStateOf(false) }

    fun bumpOsd() {
        showOsd = true
        osdInteractionSeq++
    }

    LaunchedEffect(showOsd, osdInteractionSeq, playback.isPlaying, isScrubbing, fsMenuExpanded) {
        if (showOsd && playback.isPlaying && !isScrubbing && !fsMenuExpanded) {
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
        modifier = modifier
            .then(
                if (isAkira && !isFullscreen) {
                    Modifier
                        .clip(chamferHero)
                        .border(1.dp, AkiraColors.Outline, chamferHero)
                } else {
                    Modifier
                }
            )
            .background(if (isAkira) AkiraColors.Background else HyprColors.VideoBlack)
            .then(
                if (isAkira) {
                    Modifier.akiraCornerReticles(
                        inset = 8.dp,
                        armLength = 12.dp,
                        topColor = AkiraColors.Secondary,
                        bottomColor = AkiraColors.Primary,
                    )
                } else {
                    Modifier
                }
            )
            .onSizeChanged {
                stageWidthPx = it.width.coerceAtLeast(1)
                stageHeightPx = it.height.coerceAtLeast(1)
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        showOsd = !showOsd
                        if (showOsd) osdInteractionSeq++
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
            .pointerInput(isFullscreen) {
                val topExclusionPx = 56.dp.toPx()
                val bottomExclusionPx = 48.dp.toPx()
                val sideExclusionPx = 36.dp.toPx()
                val activationSlopPx = 16.dp.toPx()
                val minStepPx = 24.dp.toPx()

                var accumY = 0f
                var totalDeltaY = 0f
                var isLeftSide = true
                var gestureAllowed = false
                var gestureLocked = false

                detectVerticalDragGestures(
                    onDragStart = { start ->
                        accumY = 0f
                        totalDeltaY = 0f
                        gestureLocked = false
                        // Exclude top status/notification pull-down zone, bottom nav bar, side back/nav edges, and center band
                        val inVerticalSafeZone = start.y >= topExclusionPx && start.y <= (stageHeightPx - bottomExclusionPx)
                        val inSideSafeZone = start.x >= sideExclusionPx && start.x <= (stageWidthPx - sideExclusionPx)
                        val inCenterDeadZone = start.x in (stageWidthPx * 0.42f)..(stageWidthPx * 0.58f)
                        gestureAllowed = isFullscreen && inVerticalSafeZone && inSideSafeZone && !inCenterDeadZone
                        isLeftSide = start.x < stageWidthPx * 0.42f
                    },
                    onDragEnd = {
                        gestureAllowed = false
                        gestureLocked = false
                    },
                    onDragCancel = {
                        gestureAllowed = false
                        gestureLocked = false
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (!gestureAllowed) return@detectVerticalDragGestures
                        totalDeltaY -= dragAmount
                        if (!gestureLocked) {
                            if (kotlin.math.abs(totalDeltaY) < activationSlopPx) return@detectVerticalDragGestures
                            gestureLocked = true
                            accumY = 0f
                        }
                        change.consume()
                        accumY -= dragAmount
                        val threshold = (stageHeightPx / 16f).coerceAtLeast(minStepPx)
                        if (kotlin.math.abs(accumY) >= threshold) {
                            val step = if (accumY > 0) 1 else -1
                            accumY = 0f
                            if (isLeftSide && activity != null) {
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
                view.resizeMode = if (zoomToFill) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                view.keepScreenOn = playback.isPlaying && !playback.effectiveAudioOnly
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Show crisp video poster while idle before playback starts (avoids black box on restored queue)
        if (playback.currentBundle == null && !playback.isPlaying && !playback.isResolving && playback.positionMs == 0L) {
            AsyncImage(
                model = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Loading spinner
        if ((playback.isResolving || playback.isBuffering) && playback.errorMessage.isNullOrBlank()) {
            CircularProgressIndicator(
                color = HyprColors.TextPrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp),
            )
        }

        // Error overlay with Retry
        if (!playback.errorMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(HyprDimens.CardRadius))
                    .background(HyprColors.OverlayBadgeBg)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = playback.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextPrimary,
                    maxLines = 3,
                )
                HyprChip(
                    text = "Reintentar",
                    selected = true,
                    onClick = onRetry,
                )
            }
        }

        // Temporary 2x speed pill
        if (playback.isTemp2xBoost) {
            Text(
                text = "2.0x »",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = HyprColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isFullscreen) 18.dp else 10.dp)
                    .clip(RoundedCornerShape(HyprDimens.PillRadius))
                    .background(HyprColors.ChipSelectedBg)
                    .border(HyprDimens.ChipSelectedBorder, HyprBrushes.BrandHorizontal, RoundedCornerShape(HyprDimens.PillRadius))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        // Gesture HUD badge (-10s / +10s / Brillo / Volumen)
        if (hudLabel != null) {
            Text(
                text = hudLabel!!,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = HyprColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(HyprDimens.PillRadius))
                    .background(HyprColors.OverlayBadgeBg)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }

        // SponsorBlock skip toast with Undo
        playback.skippedNotice?.let { notice ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (isFullscreen) 18.dp else 10.dp)
                    .clip(RoundedCornerShape(HyprDimens.PillRadius))
                    .background(HyprColors.OverlayBadgeBg)
                    .clickable(onClick = onUndoSponsorSkip)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Saltado: ${notice.segment.displayLabel} · Deshacer",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.SponsorMarker,
                )
            }
        }

        // Auto-hiding OSD Overlay
        AnimatedVisibility(
            visible = (showOsd || isScrubbing) && playback.errorMessage.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.matchParentSize(),
        ) {
            if (isFullscreen) {
                // --- PANTALLA COMPLETA OVERLAY (matches pantallas.png) ---
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(HyprBrushes.FullscreenScrim)
                        .displayCutoutPadding()
                        .padding(horizontal = 28.dp, vertical = 18.dp),
                ) {
                    // Top Row: Title + Channel on left, PiP + ⋮ on right
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Box(
                                    modifier = Modifier
                                        .size(HyprDimens.MinTouchTarget)
                                        .clip(CircleShape)
                                        .clickable { bumpOsd(); onEnterPip() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = HyprIcons.Pip,
                                        contentDescription = "PiP",
                                        tint = HyprColors.TextPrimary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(HyprDimens.MinTouchTarget)
                                        .clip(CircleShape)
                                        .clickable { bumpOsd(); fsMenuExpanded = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = HyprIcons.MoreVert,
                                        contentDescription = "Más opciones",
                                        tint = HyprColors.TextPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = fsMenuExpanded,
                                    onDismissRequest = { fsMenuExpanded = false },
                                    containerColor = HyprColors.SheetBg,
                                    border = BorderStroke(1.dp, HyprColors.SubtleDivider),
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                                                color = HyprColors.TextPrimary,
                                            )
                                        },
                                        onClick = { fsMenuExpanded = false; bumpOsd(); onToggleFavorite() },
                                    )
                                    if (playback.chapters.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Capítulos (${playback.chapters.size})", color = HyprColors.TextPrimary) },
                                            onClick = { fsMenuExpanded = false; bumpOsd(); onOpenChapters() },
                                        )
                                    }
                                    if (!playback.isLocalMedia) {
                                        DropdownMenuItem(
                                            text = { Text("Compartir enlace", color = HyprColors.TextPrimary) },
                                            onClick = { fsMenuExpanded = false; bumpOsd(); onShare() },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Salir de pantalla completa", color = HyprColors.TextSecondary) },
                                        onClick = { fsMenuExpanded = false; onToggleFullscreen() },
                                    )
                                }
                            }
                        }
                    }

                    // Center Transport Row (-10S / Prev / Play / Next / +10S in Akira, Prev / Play / Next in Ambient)
                    if (!playback.isBuffering && !playback.isResolving) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(if (isAkira) 360.dp else 260.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isAkira) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(AkiraShapes.Sm)
                                        .background(AkiraColors.SurfaceContainer.copy(alpha = 0.9f))
                                        .border(1.dp, AkiraColors.Outline, AkiraShapes.Sm)
                                        .clickable { bumpOsd(); onSeekBy(-10_000L); hudLabel = "-10s" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("-10S", style = AkiraTextStyles.LabelSm, color = AkiraColors.OnSurface)
                                }
                            }
                            TransportIconButton(
                                icon = if (isAkira) AkiraIcons.Prev else HyprIcons.Prev,
                                contentDescription = "Anterior",
                                tint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                                boxedInAkira = true,
                                onClick = { bumpOsd(); onSkipPrevious() },
                            )
                            PlayCircleButton(
                                isPlaying = playback.isPlaying,
                                isLoading = false,
                                size = if (isAkira) 58.dp else HyprDimens.PlayButtonSize,
                                onClick = { bumpOsd(); onTogglePlayPause() },
                            )
                            TransportIconButton(
                                icon = if (isAkira) AkiraIcons.Next else HyprIcons.Next,
                                contentDescription = "Siguiente",
                                tint = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                                boxedInAkira = true,
                                onClick = { bumpOsd(); onSkipNext() },
                            )
                            if (isAkira) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(AkiraShapes.Sm)
                                        .background(AkiraColors.SurfaceContainer.copy(alpha = 0.9f))
                                        .border(1.dp, AkiraColors.Outline, AkiraShapes.Sm)
                                        .clickable { bumpOsd(); onSeekBy(10_000L); hudLabel = "+10s" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("+10S", style = AkiraTextStyles.LabelSm, color = AkiraColors.OnSurface)
                                }
                            }
                        }
                    }

                    // Bottom Section: Time + Fullscreen icon, Gradient Seekbar, Chips strip
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${YouTubeUrlParser.formatDurationMs(playback.positionMs)} / ${YouTubeUrlParser.formatDurationMs(playback.durationMs)}",
                                style = HyprTabularSmall,
                                color = HyprColors.TextSecondary,
                            )
                            Box(
                                modifier = Modifier
                                    .size(HyprDimens.MinTouchTarget)
                                    .clip(CircleShape)
                                    .clickable { bumpOsd(); onToggleFullscreen() },
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Icon(
                                    imageVector = HyprIcons.FullscreenExit,
                                    contentDescription = "Salir de pantalla completa",
                                    tint = HyprColors.TextPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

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
                            onSeekTo = {
                                bumpOsd()
                                onSeekTo(it)
                            },
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                        ) {
                            HyprChip(
                                text = "Música",
                                selected = false,
                                onClick = onSwitchToMusic,
                            )
                            if (!playback.isLocalMedia) {
                                HyprChip(
                                    text = shortQualityChip(playback),
                                    selected = false,
                                    onClick = { bumpOsd(); onOpenQuality() },
                                )
                            }
                            HyprChip(
                                text = "${playback.speed}x",
                                selected = playback.speed != 1.0f,
                                onClick = { bumpOsd(); onOpenSpeed() },
                            )
                            HyprChip(
                                text = when (playback.loopMode) {
                                    LoopMode.OFF -> "Loop"
                                    LoopMode.ONE -> "Loop 1"
                                    LoopMode.QUEUE -> "Loop Cola"
                                },
                                selected = playback.loopMode != LoopMode.OFF,
                                onClick = { bumpOsd(); onCycleLoop() },
                            )
                            HyprChip(
                                text = if (playback.sleepTimerRemainingSec > 0) {
                                    YouTubeUrlParser.formatDuration(playback.sleepTimerRemainingSec)
                                } else {
                                    "Timer"
                                },
                                selected = playback.sleepTimerOption != SleepTimerOption.OFF,
                                onClick = { bumpOsd(); onOpenSleepTimer() },
                            )
                            HyprChip(
                                text = if (playback.equalizerEnabled) {
                                    playback.equalizerProfileName?.take(14) ?: "Ecualizador"
                                } else {
                                    "AudioFX"
                                },
                                selected = playback.equalizerEnabled,
                                onClick = { bumpOsd(); onOpenAudioFx() },
                            )
                            if (playback.isLocalMedia) {
                                HyprChip(
                                    text = "Playlist",
                                    selected = false,
                                    onClick = { bumpOsd(); onAddToPlaylist() },
                                )
                            } else if (BuildConfig.ENABLE_DOWNLOADS) {
                                HyprChip(
                                    text = "Descargar",
                                    selected = false,
                                    onClick = { bumpOsd(); onDownload() },
                                )
                            }
                            if (playback.chapters.isNotEmpty()) {
                                HyprChip(
                                    text = "Capítulos",
                                    selected = false,
                                    onClick = { bumpOsd(); onOpenChapters() },
                                )
                            }
                        }
                    }
                }
            } else {
                // --- INLINE VIDEO OVERLAY (tap video to toggle Fit/Fill, PiP, & Fullscreen cleanly) ---
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(HyprBrushes.FullscreenScrim)
                        .padding(10.dp),
                ) {
                    HyprChip(
                        text = if (zoomToFill) "Ajustar" else "Llenar",
                        selected = zoomToFill,
                        onClick = { bumpOsd(); zoomToFill = !zoomToFill },
                        modifier = Modifier.align(Alignment.BottomStart),
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(HyprDimens.MinTouchTarget)
                                .clip(CircleShape)
                                .clickable { bumpOsd(); onEnterPip() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = HyprIcons.Pip,
                                contentDescription = "PiP",
                                tint = HyprColors.TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(HyprDimens.MinTouchTarget)
                            .clip(CircleShape)
                            .clickable { bumpOsd(); onToggleFullscreen() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = HyprIcons.Fullscreen,
                            contentDescription = "Pantalla completa",
                            tint = HyprColors.TextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HyprStoryboardSeekbar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    chapters: List<ChapterItem>,
    sponsorSegments: List<SponsorSegment>,
    storyboardManager: StoryboardManager?,
    showTimestamps: Boolean = true,
    onScrubbingChanged: (Boolean) -> Unit = {},
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableIntStateOf(1) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sheetTrigger by remember { mutableIntStateOf(0) }

    val safeDur = durationMs.coerceAtLeast(1L)
    val shownFraction = if (isDragging) {
        dragFraction.coerceIn(0f, 1f)
    } else {
        (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    }
    val shownMs = (shownFraction * safeDur).toLong()
    val bufferedFraction = (bufferedMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    LaunchedEffect(isDragging, shownMs, sheetTrigger) {
        if (isDragging && storyboardManager != null && durationMs > 0L) {
            previewBitmap = storyboardManager.getFrameBitmap(shownMs / 1000.0) {
                sheetTrigger++
            }
        } else if (!isDragging) {
            previewBitmap = null
        }
    }

    val isAkira = isAkiraTheme()
    val isVoid = isVoidTheme()
    val density = LocalDensity.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (isDragging && durationMs > 0L) {
            val bubbleW = 148.dp
            val bubbleWPx = with(density) { bubbleW.toPx() }
            val xPx = (shownFraction * trackWidthPx - bubbleWPx / 2f)
                .coerceIn(0f, (trackWidthPx - bubbleWPx).coerceAtLeast(0f))
            val dragSec = shownMs / 1000.0
            val dragChapter = chapters.lastOrNull { dragSec >= it.startTimeSec - 0.5 }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            ) {
                Column(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), 0) }
                        .width(bubbleW)
                        .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                        .background(HyprColors.SheetBg)
                        .padding(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                    }
                    Text(
                        text = YouTubeUrlParser.formatDurationMs(shownMs),
                        style = HyprTabularSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = HyprColors.TextPrimary,
                    )
                    if (dragChapter != null) {
                        Text(
                            text = dragChapter.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = HyprColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L) {
                            val frac = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            onSeekTo((frac * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            onScrubbingChanged(true)
                            dragFraction = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (durationMs > 0L) {
                                onSeekTo((dragFraction * durationMs).toLong())
                            }
                            isDragging = false
                            onScrubbingChanged(false)
                        },
                        onDragCancel = {
                            isDragging = false
                            onScrubbingChanged(false)
                        },
                    ) { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
                val trackH = when {
                    isAkira -> 6.dp.toPx()
                    isVoid -> 6.dp.toPx()
                    else -> HyprDimens.ProgressBarH.toPx()
                }
                val cy = size.height / 2f
                val top = cy - trackH / 2f
                val corner = if (isAkira) CornerRadius(2.dp.toPx(), 2.dp.toPx()) else CornerRadius(trackH, trackH)

                // Track
                drawRoundRect(
                    color = when {
                        isAkira -> AkiraColors.SurfaceContainerHighest
                        isVoid -> VoidColors.SurfaceContainerHighest
                        else -> HyprColors.ProgressTrack
                    },
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackH),
                    cornerRadius = corner,
                )
                // Buffered subtle hint
                if (bufferedFraction > 0f) {
                    drawRoundRect(
                        color = when {
                            isAkira -> AkiraColors.Outline
                            isVoid -> VoidColors.Outline
                            else -> HyprColors.ProgressBuffer
                        },
                        topLeft = Offset(0f, top),
                        size = Size(size.width * bufferedFraction, trackH),
                        cornerRadius = corner,
                    )
                }
                // Active progress fill (Solid Akira Crimson, Void Stark Primary, or Brand Gradient)
                if (shownFraction > 0f) {
                    when {
                        isAkira -> drawRoundRect(
                            color = AkiraColors.Primary,
                            topLeft = Offset(0f, top),
                            size = Size(size.width * shownFraction, trackH),
                            cornerRadius = corner,
                        )
                        isVoid -> drawRoundRect(
                            color = VoidColors.Primary,
                            topLeft = Offset(0f, top),
                            size = Size(size.width * shownFraction, trackH),
                            cornerRadius = corner,
                        )
                        else -> drawRoundRect(
                            brush = HyprBrushes.BrandHorizontal,
                            topLeft = Offset(0f, top),
                            size = Size(size.width * shownFraction, trackH),
                            cornerRadius = corner,
                        )
                    }
                }

                // Subtle SponsorBlock & chapter ticks
                if (durationMs > 0L) {
                    val durSec = durationMs / 1000.0
                    sponsorSegments.forEach { seg ->
                        val sX = ((seg.startTimeSec / durSec).toFloat().coerceIn(0f, 1f)) * size.width
                        val eX = ((seg.endTimeSec / durSec).toFloat().coerceIn(0f, 1f)) * size.width
                        val segColor = when (seg.category) {
                            "sponsor" -> when {
                                isAkira -> AkiraColors.Success
                                isVoid -> VoidColors.Success
                                else -> HyprColors.SponsorMarker
                            }
                            "intro", "outro" -> when {
                                isAkira -> AkiraColors.Secondary
                                isVoid -> VoidColors.Warning
                                else -> HyprColors.IntroMarker
                            }
                            else -> when {
                                isAkira -> AkiraColors.Tertiary
                                isVoid -> VoidColors.Secondary
                                else -> HyprColors.SelfPromoMarker
                            }
                        }
                        drawRect(
                            color = segColor.copy(alpha = 0.85f),
                            topLeft = Offset(sX, top),
                            size = Size((eX - sX).coerceAtLeast(3f), trackH),
                        )
                    }
                    chapters.drop(1).forEach { ch ->
                        val tickX = ((ch.startTimeSec / durSec).toFloat().coerceIn(0f, 1f)) * size.width
                        drawRect(
                            color = when {
                                isAkira -> AkiraColors.Background
                                isVoid -> VoidColors.Background
                                else -> HyprColors.Background
                            },
                            topLeft = Offset(tickX - 1f, top),
                            size = Size(2.dp.toPx(), trackH),
                        )
                    }
                }

                // Scrub thumb handle (always visible square thumb in Akira, drag-only dot in Ambient/Void)
                if (isAkira || isDragging) {
                    val thumbX = (size.width * shownFraction).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                    if (isAkira) {
                        val sq = if (isDragging) 12.dp.toPx() else 10.dp.toPx()
                        drawRect(
                            color = AkiraColors.Primary,
                            topLeft = Offset(thumbX - sq / 2f, cy - sq / 2f),
                            size = Size(sq, sq),
                        )
                    } else {
                        drawCircle(
                            color = if (isVoid) VoidColors.Primary else HyprColors.TextPrimary,
                            radius = 6.dp.toPx(),
                            center = Offset(thumbX, cy),
                        )
                    }
                }
            }
        }

        if (showTimestamps) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = YouTubeUrlParser.formatDurationMs(shownMs),
                    style = when {
                        isAkira -> AkiraTextStyles.LabelSm
                        isVoid -> VoidTextStyles.LabelSm
                        else -> HyprTabularSmall
                    },
                    color = when {
                        isAkira -> AkiraColors.Secondary
                        isVoid -> VoidColors.OnSurfaceVariant
                        else -> HyprColors.TextSecondary
                    },
                )
                Text(
                    text = YouTubeUrlParser.formatDurationMs(durationMs),
                    style = when {
                        isAkira -> AkiraTextStyles.LabelSm
                        isVoid -> VoidTextStyles.LabelSm
                        else -> HyprTabularSmall
                    },
                    color = when {
                        isAkira -> AkiraColors.OnSurfaceVariant
                        isVoid -> VoidColors.OnSurfaceVariant
                        else -> HyprColors.TextSecondary
                    },
                )
            }
        }
    }
}
