package dev.jon.hyprtube.player

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.jon.hyprtube.download.DownloadGate
import dev.jon.hyprtube.extractor.InnerTubeClient
import dev.jon.hyprtube.extractor.RateLimitException
import dev.jon.hyprtube.extractor.SharedHttpClient
import dev.jon.hyprtube.extractor.SponsorBlockClient
import dev.jon.hyprtube.extractor.StreamResolver
import dev.jon.hyprtube.extractor.YouTubeTrackMatcher
import dev.jon.hyprtube.local.LocalArtworkHelper
import dev.jon.hyprtube.local.LocalMediaScanner
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.ChapterItem
import dev.jon.hyprtube.model.EqualizerConfig
import dev.jon.hyprtube.model.LoopMode
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.QueueKind
import dev.jon.hyprtube.model.SleepTimerOption
import dev.jon.hyprtube.model.SponsorSegment
import dev.jon.hyprtube.model.StreamBundle
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.storage.LibraryRepository
import dev.jon.hyprtube.storage.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

data class SkippedSegmentNotice(
    val segment: SponsorSegment,
    val returnPositionMs: Long,
)

data class PlaybackUiState(
    val currentItem: VideoItem? = null,
    val currentBundle: StreamBundle? = null,
    val queue: List<VideoItem> = emptyList(),
    val currentIndex: Int = -1,
    val activeQueueKind: QueueKind = QueueKind.MEDIA_QUEUE,
    val queueSourceTitle: String = "",
    val isOfflineCustomPlaylist: Boolean = false,
    val isPlaylistQueue: Boolean = false,
    val isPlaylistShuffleActive: Boolean = false,
    val offlineQueueCount: Int = 0,
    val mediaQueueCount: Int = 0,
    val relatedItems: List<VideoItem> = emptyList(),
    val chapters: List<ChapterItem> = emptyList(),
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val skippedNotice: SkippedSegmentNotice? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolving: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val audioOnly: Boolean = false,
    val selectedQuality: String = "auto",
    val activeQualityLabel: String = "Auto",
    val displayMaxHeight: Int = 1080,
    val availableHeights: List<Int> = emptyList(),
    val speed: Float = 1.0f,
    val isTemp2xBoost: Boolean = false,
    val loopMode: LoopMode = LoopMode.OFF,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingSec: Int = 0,
    val loudnessBoostMb: Int = 0,
    val equalizerEnabled: Boolean = false,
    val equalizerProfileName: String? = null,
    val errorMessage: String? = null,
    val videoAspectRatio: Float = 16f / 9f,
) {
    val hasActiveMedia: Boolean get() = currentItem != null
    val isLocalMedia: Boolean get() = currentItem?.isLocal == true
    val isLocalAudio: Boolean get() = currentItem?.let { it.isLocal && !it.isLocalVideo } == true
    val isLocalVideo: Boolean get() = currentItem?.let { it.isLocal && it.isLocalVideo } == true
    val effectiveAudioOnly: Boolean get() = isLocalAudio || audioOnly
    val queueDisplayTitle: String
        get() = when (activeQueueKind) {
            QueueKind.OFFLINE_MUSIC -> if (queueSourceTitle.isNotBlank()) "Playlist actual · $queueSourceTitle" else "Playlist actual"
            QueueKind.MEDIA_QUEUE -> "Cola de reproducción"
        }
    val hasNext: Boolean get() = queue.isNotEmpty() && (currentIndex in 0 until queue.lastIndex || loopMode == LoopMode.QUEUE)
    val hasPrevious: Boolean get() = queue.isNotEmpty() && (currentIndex > 0 || loopMode == LoopMode.QUEUE)
    val currentChapter: ChapterItem?
        get() {
            if (chapters.isEmpty()) return null
            val posSec = positionMs / 1000.0
            return chapters.lastOrNull { posSec >= it.startTimeSec - 0.5 }
        }
}

@OptIn(UnstableApi::class)
class PlayerController(
    private val context: Context,
    private val libraryRepo: LibraryRepository,
    private val settingsStore: SettingsStore,
    private val innerTube: InnerTubeClient,
    private val streamResolver: StreamResolver,
    private val sponsorBlock: SponsorBlockClient,
    val storyboardManager: StoryboardManager,
) {
    private val appContext = context.applicationContext
    private val checkpointPrefs = appContext.getSharedPreferences(CHECKPOINT_PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(PlaybackUiState(displayMaxHeight = computeDisplayMaxHeight()))
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    @Volatile
    private var settings: AppSettings = AppSettings()

    private var mediaController: MediaController? = null
    private var attachedExo: ExoPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var resolveJob: Job? = null
    private var relatedJob: Job? = null
    private var sponsorJob: Job? = null
    private var tickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var noticeDismissJob: Job? = null
    private var videoDisableJob: Job? = null
    private var fadeJob: Job? = null
    @Volatile
    private var isFadingOut: Boolean = false
    private var persistOfflineJob: Job? = null
    private var persistMediaJob: Job? = null

    // Two completely independent queues:
    // 1. OFFLINE_MUSIC ("Playlist actual") -> ONLY offline audio tracks, supports custom playlist mode & duplicates
    // 2. MEDIA_QUEUE ("Cola de reproducción") -> Online music, online videos & downloaded local videos, supports duplicates
    private var offlineMusicQueue: List<VideoItem> = emptyList()
    private var offlineMusicIndex: Int = -1
    private var offlineMusicCustomMode: Boolean = false
    private var offlineMusicSourceTitle: String = ""
    private var offlineMusicSourcePlaylistId: String = ""
    private var offlinePlaylistShuffle: PlaylistShuffleMeta = PlaylistShuffleMeta()

    private var mediaQueue: List<VideoItem> = emptyList()
    private var mediaQueueIndex: Int = -1
    private var mediaPlaylistShuffle: PlaylistShuffleMeta = PlaylistShuffleMeta()
    private var activeQueueKind: QueueKind = QueueKind.MEDIA_QUEUE

    private var pendingPlayAction: (() -> Unit)? = null
    private var fallbackQueue: MutableList<Pair<String?, String?>> = mutableListOf()
    private var retriedFreshResolve: Boolean = false
    private var localRecoveryAttempts: Int = 0
    private var stallRecoveryAttempts: Int = 0
    private var bufferingStartedAtMs: Long = 0L
    private var frozenReadySinceMs: Long = 0L
    private var lastWatchdogPosMs: Long = -1L
    private var healthyAnchorPosMs: Long = 0L
    private var watchdogNudged: Boolean = false
    private var loadedWithVideoTrack: Boolean = false
    private var prefetchedNextForVideoId: String? = null
    private var skippedSegmentUuids: MutableSet<String> = mutableSetOf()
    private var lastSavedHistoryMs: Long = 0L

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isFadingOut && isPlaying) return
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) persistCurrentPosition()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (bufferingStartedAtMs == 0L) {
                        bufferingStartedAtMs = SystemClock.elapsedRealtime()
                    }
                    frozenReadySinceMs = 0L
                    _state.update { it.copy(isBuffering = true) }
                }
                Player.STATE_READY -> {
                    bufferingStartedAtMs = 0L
                    val dur = attachedExo?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update { it.copy(isBuffering = false, durationMs = dur, errorMessage = null) }
                    if (videoDisableJob?.isActive != true) {
                        applyAudioOnlyTrackSelection(_state.value.effectiveAudioOnly)
                    }
                    applyLoudnessBoost(settings.loudnessBoostMb)
                }
                Player.STATE_ENDED -> {
                    bufferingStartedAtMs = 0L
                    frozenReadySinceMs = 0L
                    _state.update { it.copy(isBuffering = false, isPlaying = false) }
                    handleTrackEnded()
                }
                Player.STATE_IDLE -> {
                    bufferingStartedAtMs = 0L
                    frozenReadySinceMs = 0L
                    _state.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                    videoSize.height.toFloat()
                if (ratio in 0.4f..3.2f) {
                    _state.update { it.copy(videoAspectRatio = ratio) }
                }
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                applyLoudnessBoost(settings.loudnessBoostMb)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlaybackError(error)
        }
    }

    init {
        PlaybackBridge.onSkipNext = { mainHandler.post { skipNext() } }
        PlaybackBridge.onSkipPrevious = { mainHandler.post { skipPrevious() } }
        PlaybackBridge.onHasNext = {
            _state.value.hasNext || (!_state.value.isLocalMedia && settings.autoplayRelated && _state.value.relatedItems.isNotEmpty())
        }
        PlaybackBridge.onHasPrevious = { _state.value.hasPrevious || _state.value.positionMs > 4_000L }
        PlaybackBridge.onPlayerAttached = { exo -> mainHandler.post { bindExoPlayer(exo) } }
        PlaybackBridge.onCloseRequested = { mainHandler.post { handleCloseFromNotification() } }
        PlaybackBridge.onPauseRequested = {
            if (settings.pauseFadeEnabled) {
                mainHandler.post { pause() }
                true
            } else {
                false
            }
        }
        PlaybackBridge.onPlayRequested = {
            if (settings.pauseFadeEnabled || isFadingOut) {
                mainHandler.post { playWithOptionalFadeIn() }
                true
            } else {
                false
            }
        }
        DownloadGate.isOnlinePlaybackActive = {
            val st = _state.value
            (st.isPlaying || st.isBuffering) && !st.isLocalMedia
        }

        scope.launch {
            var initialized = false
            settingsStore.settingsFlow.collect { s ->
                val prevBoost = settings.loudnessBoostMb
                val prevAudioOnly = settings.audioOnly
                val prevSpeed = settings.speed
                val prevEq = settings.equalizer
                settings = s
                PlaybackBridge.ignoreBluetoothButtons = s.ignoreBluetoothButtons
                val eq = s.equalizer.normalized()
                _state.update {
                    it.copy(
                        selectedQuality = s.preferredQuality,
                        audioOnly = s.audioOnly,
                        speed = s.speed,
                        loopMode = s.loopMode,
                        loudnessBoostMb = s.loudnessBoostMb,
                        equalizerEnabled = eq.enabled,
                        equalizerProfileName = eq.activeDisplayName,
                    )
                }
                if (!initialized || prevEq != eq) {
                    PlaybackBridge.applyEqualizer(eq)
                }
                if (!initialized || prevAudioOnly != s.audioOnly) {
                    applyAudioOnlyTrackSelection(_state.value.effectiveAudioOnly)
                }
                if (!initialized || prevSpeed != s.speed) {
                    applyPlaybackSpeed(if (_state.value.isTemp2xBoost) 2.0f else s.speed)
                }
                if (prevBoost != s.loudnessBoostMb) {
                    applyLoudnessBoost(s.loudnessBoostMb)
                }
                initialized = true
            }
        }

        scope.launch {
            val dual = libraryRepo.loadDualQueues()
            if (offlineMusicQueue.isEmpty() && mediaQueue.isEmpty() && _state.value.currentItem == null) {
                offlineMusicQueue = dual.offlineMusic.items.map(::enrichLocalItemArtwork)
                offlineMusicIndex = dual.offlineMusic.currentIndex
                offlineMusicCustomMode = dual.offlineMusic.customMode
                offlineMusicSourceTitle = dual.offlineMusic.title
                offlineMusicSourcePlaylistId = dual.offlineMusic.playlistId
                offlinePlaylistShuffle = if (offlineMusicCustomMode && offlineMusicSourcePlaylistId.isNotBlank() && offlineMusicQueue.isNotEmpty()) {
                    PlaylistShuffleMeta(
                        isPlaylist = true,
                        isShuffled = false,
                        originalOrder = offlineMusicQueue,
                    )
                } else {
                    PlaylistShuffleMeta()
                }
                mediaQueue = dual.mediaQueue.items.map(::enrichLocalItemArtwork)
                mediaQueueIndex = dual.mediaQueue.currentIndex
                mediaPlaylistShuffle = PlaylistShuffleMeta()
                activeQueueKind = dual.activeKind

                val activeItems = currentBucketItems(activeQueueKind)
                val activeIdx = currentBucketIndex(activeQueueKind)
                val safeIdx = if (activeItems.isEmpty()) -1 else activeIdx.coerceIn(0, activeItems.lastIndex)
                val restoredItem = activeItems.getOrNull(safeIdx)
                val restoredPosMs = if (restoredItem != null) {
                    val cpPos = loadCheckpointPosMs(restoredItem.videoId)
                    val durMs = restoredItem.effectiveDurationSec * 1000L
                    when {
                        cpPos >= 1_000L && (durMs <= 0L || cpPos < durMs - 2_000L) -> cpPos
                        else -> {
                            val histSec = libraryRepo.getResumePositionSec(restoredItem.videoId)
                            (histSec * 1000.0).toLong().coerceAtLeast(0L)
                        }
                    }
                } else {
                    0L
                }
                _state.update {
                    val activeMeta = currentShuffleMeta(activeQueueKind)
                    it.copy(
                        queue = activeItems,
                        currentIndex = safeIdx,
                        currentItem = restoredItem,
                        positionMs = restoredPosMs,
                        durationMs = (restoredItem?.effectiveDurationSec ?: 0) * 1000L,
                        activeQueueKind = activeQueueKind,
                        queueSourceTitle = if (activeQueueKind == QueueKind.OFFLINE_MUSIC) offlineMusicSourceTitle else "",
                        isOfflineCustomPlaylist = activeQueueKind == QueueKind.OFFLINE_MUSIC && offlineMusicCustomMode,
                        isPlaylistQueue = activeMeta.isPlaylist,
                        isPlaylistShuffleActive = activeMeta.isPlaylist && activeMeta.isShuffled,
                        offlineQueueCount = offlineMusicQueue.size,
                        mediaQueueCount = mediaQueue.size,
                    )
                }
            }
        }

        startPositionTicker()
    }

    fun getExoPlayer(): ExoPlayer? = attachedExo ?: PlaybackBridge.activePlayer

    fun syncFromLivePlayer() {
        val live = attachedExo ?: PlaybackBridge.activePlayer ?: return
        if (attachedExo !== live) {
            bindExoPlayer(live)
        }
        // Never clobber a restored checkpoint position if the fresh ExoPlayer hasn't loaded a source yet
        if (live.mediaItemCount == 0 || live.playbackState == Player.STATE_IDLE) {
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
            return
        }
        val pos = live.currentPosition.coerceAtLeast(0L)
        val dur = live.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.durationMs
        val rawBuf = live.bufferedPosition
        val buf = if (rawBuf == C.TIME_END_OF_SOURCE) dur else rawBuf.coerceAtLeast(0L)
        _state.update {
            it.copy(
                isPlaying = live.isPlaying,
                isBuffering = live.playbackState == Player.STATE_BUFFERING,
                positionMs = pos,
                durationMs = dur,
                bufferedPositionMs = buf,
            )
        }
    }

    private fun handleCloseFromNotification() {
        cancelFadeAndRestoreVolume()
        persistCurrentPosition()
        resolveJob?.cancel()
        relatedJob?.cancel()
        sponsorJob?.cancel()
        sleepTimerJob?.cancel()
        videoDisableJob?.cancel()
        pendingPlayAction = null
        attachedExo?.removeListener(playerListener)
        attachedExo = null
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        runCatching { mediaController?.release() }
        mediaController = null
        storyboardManager.clearCache()
        _state.update {
            it.copy(
                currentItem = null,
                currentBundle = null,
                isPlaying = false,
                isBuffering = false,
                isResolving = false,
                sleepTimerOption = SleepTimerOption.OFF,
                sleepTimerRemainingSec = 0,
                skippedNotice = null,
                errorMessage = null,
            )
        }
    }

    fun ensureServiceConnected() {
        if (mediaController != null && attachedExo != null) return
        PlaybackBridge.activePlayer?.let { bindExoPlayer(it) }
        if (mediaController != null) return

        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mainHandler.post {
                        mediaController = controller
                        PlaybackBridge.activePlayer?.let { bindExoPlayer(it) }
                    }
                }
            },
            Executors.newSingleThreadExecutor(),
        )
    }

    private fun bindExoPlayer(exo: ExoPlayer) {
        if (attachedExo === exo) {
            pendingPlayAction?.let { action ->
                pendingPlayAction = null
                action()
            }
            return
        }
        attachedExo?.removeListener(playerListener)
        attachedExo = exo
        exo.addListener(playerListener)
        // If ExoPlayer is already playing in background (reopening from notification after clearing Recents),
        // sync state WITHOUT resetting media source or interrupting audio/video!
        if (exo.mediaItemCount > 0 && exo.playbackState != Player.STATE_IDLE) {
            val pos = exo.currentPosition.coerceAtLeast(0L)
            val dur = exo.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.durationMs
            _state.update {
                it.copy(
                    isPlaying = exo.isPlaying,
                    isBuffering = exo.playbackState == Player.STATE_BUFFERING,
                    positionMs = pos,
                    durationMs = dur,
                )
            }
        } else {
            applyPlaybackSpeed(settings.speed)
            applyAudioOnlyTrackSelection(settings.audioOnly)
        }
        applyLoudnessBoost(settings.loudnessBoostMb)
        pendingPlayAction?.let { action ->
            pendingPlayAction = null
            action()
        }
    }

    // --- Separated Dual-Queue Operations ---
    // 1. OFFLINE_MUSIC ("Playlist actual"): isolated strictly for offline local audio tracks; allows duplicates.
    //    - Opening a playlist loads ONLY that playlist (customMode=true); subsequent song taps or enqueues append
    //      at the bottom without disturbing the playlist, allowing duplicates (e.g. [A, B] -> [A, B, A, C]).
    //    - Tapping a song when customMode=false loads all songs so Next/Prev browses the library seamlessly.
    // 2. MEDIA_QUEUE ("Cola de reproducción"): isolated strictly for online music/videos & downloaded local videos;
    //    - Playing/enqueuing videos or playlists appends in order at the end (allowing duplicates) until cleared.

    private fun currentBucketItems(kind: QueueKind): List<VideoItem> =
        if (kind == QueueKind.OFFLINE_MUSIC) offlineMusicQueue else mediaQueue

    private fun currentBucketIndex(kind: QueueKind): Int =
        if (kind == QueueKind.OFFLINE_MUSIC) offlineMusicIndex else mediaQueueIndex

    private fun currentShuffleMeta(kind: QueueKind): PlaylistShuffleMeta =
        if (kind == QueueKind.OFFLINE_MUSIC) offlinePlaylistShuffle else mediaPlaylistShuffle

    private fun setShuffleMeta(kind: QueueKind, meta: PlaylistShuffleMeta) {
        if (kind == QueueKind.OFFLINE_MUSIC) {
            offlinePlaylistShuffle = meta
        } else {
            mediaPlaylistShuffle = meta
        }
    }

    private fun enrichLocalItemArtwork(item: VideoItem): VideoItem {
        if (!item.isLocal || item.thumbnailUrl.isNotBlank() || item.localUri.isBlank()) return item
        val mediaId = LocalMediaScanner.extractCanonicalMediaId(item.localUri) ?: -1L
        if (mediaId <= 0L) return item
        val artUri = if (item.isLocalVideo) {
            LocalArtworkHelper.buildVideoArtUri(
                mediaId = mediaId,
                contentUri = item.localUri,
                title = item.title,
            )
        } else {
            LocalArtworkHelper.buildAudioArtUri(
                mediaId = mediaId,
                contentUri = item.localUri,
                albumId = item.albumId,
                album = item.album,
                title = item.title,
            )
        }
        return item.copy(thumbnailUrl = artUri)
    }

    private fun setBucketState(
        kind: QueueKind,
        items: List<VideoItem>,
        index: Int,
        customMode: Boolean? = null,
        title: String? = null,
        playlistId: String? = null,
    ) {
        val enrichedItems = items.map(::enrichLocalItemArtwork)
        val capped = if (enrichedItems.size > MAX_QUEUE_SIZE) enrichedItems.takeLast(MAX_QUEUE_SIZE) else enrichedItems
        val shift = (enrichedItems.size - capped.size).coerceAtLeast(0)
        val safeIdx = if (capped.isEmpty()) -1 else (index - shift).coerceIn(0, capped.lastIndex)
        if (kind == QueueKind.OFFLINE_MUSIC) {
            offlineMusicQueue = capped
            offlineMusicIndex = safeIdx
            if (customMode != null) offlineMusicCustomMode = customMode
            if (title != null) offlineMusicSourceTitle = title
            if (playlistId != null) offlineMusicSourcePlaylistId = playlistId
            if (capped.isEmpty()) {
                offlineMusicCustomMode = false
                offlineMusicSourceTitle = ""
                offlineMusicSourcePlaylistId = ""
                offlinePlaylistShuffle = PlaylistShuffleMeta()
            }
        } else {
            mediaQueue = capped
            mediaQueueIndex = safeIdx
            if (capped.isEmpty()) {
                mediaPlaylistShuffle = PlaylistShuffleMeta()
            }
        }
    }

    private fun schedulePersistBucket(kind: QueueKind, immediate: Boolean = false) {
        val itemsSnapshot = currentBucketItems(kind)
        val idxSnapshot = currentBucketIndex(kind)
        val customSnapshot = if (kind == QueueKind.OFFLINE_MUSIC) offlineMusicCustomMode else false
        val titleSnapshot = if (kind == QueueKind.OFFLINE_MUSIC) offlineMusicSourceTitle else ""
        val playlistIdSnapshot = if (kind == QueueKind.OFFLINE_MUSIC) offlineMusicSourcePlaylistId else ""
        val activeSnapshot = activeQueueKind

        val targetJob = scope.launch(Dispatchers.IO) {
            if (!immediate) delay(300L)
            libraryRepo.saveQueueBucket(
                kind = kind,
                items = itemsSnapshot,
                currentIndex = idxSnapshot,
                customMode = customSnapshot,
                title = titleSnapshot,
                playlistId = playlistIdSnapshot,
                activeKind = activeSnapshot,
            )
        }
        if (kind == QueueKind.OFFLINE_MUSIC) {
            persistOfflineJob?.cancel()
            persistOfflineJob = targetJob
        } else {
            persistMediaJob?.cancel()
            persistMediaJob = targetJob
        }
    }

    private fun syncActiveQueueState() {
        val items = currentBucketItems(activeQueueKind)
        val idx = currentBucketIndex(activeQueueKind)
        val meta = currentShuffleMeta(activeQueueKind)
        _state.update {
            it.copy(
                queue = items,
                currentIndex = idx,
                activeQueueKind = activeQueueKind,
                queueSourceTitle = if (activeQueueKind == QueueKind.OFFLINE_MUSIC) offlineMusicSourceTitle else "",
                isOfflineCustomPlaylist = activeQueueKind == QueueKind.OFFLINE_MUSIC && offlineMusicCustomMode,
                isPlaylistQueue = meta.isPlaylist,
                isPlaylistShuffleActive = meta.isPlaylist && meta.isShuffled,
                offlineQueueCount = offlineMusicQueue.size,
                mediaQueueCount = mediaQueue.size,
            )
        }
    }

    fun switchQueueKind(kind: QueueKind) {
        if (activeQueueKind == kind) return
        activeQueueKind = kind
        syncActiveQueueState()
        schedulePersistBucket(kind, immediate = true)
    }

    fun playItem(item: VideoItem, replaceQueue: Boolean = false, forceVideoMode: Boolean = false) {
        if (item.isPlaylist && item.playlistId.isNotBlank()) {
            playPlaylist(item.playlistId, replaceQueue = replaceQueue)
            return
        }
        if (forceVideoMode && _state.value.audioOnly) {
            settings = settings.copy(audioOnly = false)
            _state.update { it.copy(audioOnly = false) }
            scope.launch { settingsStore.update { it.copy(audioOnly = false) } }
        }
        val kind = item.queueKind
        val bucket = currentBucketItems(kind).toMutableList()
        val curIdx = currentBucketIndex(kind)

        if (replaceQueue || bucket.isEmpty()) {
            val nextCustom = if (kind == QueueKind.OFFLINE_MUSIC) true else null
            setShuffleMeta(kind, PlaylistShuffleMeta())
            updateBucketAndPlay(
                kind = kind,
                items = listOf(item),
                index = 0,
                customMode = nextCustom,
                title = if (kind == QueueKind.OFFLINE_MUSIC) "" else null,
            )
            return
        }

        // If tapping the exact currently playing item in the same queue, just refocus/restart without duplicating
        if (kind == activeQueueKind && curIdx in bucket.indices && bucket[curIdx].videoId == item.videoId && _state.value.currentItem?.videoId == item.videoId) {
            if (!_state.value.isPlaying) togglePlayPause()
            return
        }

        // Append at the end of its respective queue (duplicates allowed!) and play the newly added slot
        bucket.add(item)
        setShuffleMeta(kind, QueueShuffleEngine.appendTrackToOriginal(currentShuffleMeta(kind), item))
        val newIdx = bucket.lastIndex
        updateBucketAndPlay(kind = kind, items = bucket, index = newIdx)
    }

    /**
     * Called when tapping a song inside Offline -> Canciones or Offline -> Favoritos:
     * - If a custom playlist is active in "Playlist actual", appends this song at the bottom (allowing duplicates)
     *   without wiping the playlist, and plays it!
     * - Otherwise loads the full list so Next/Prev moves through all songs naturally.
     */
    fun playOfflineSongFromList(allSongs: List<VideoItem>, startIndex: Int) {
        val playable = allSongs.filter { it.isPlayable && it.isOfflineAudio }
        val target = playable.getOrNull(startIndex) ?: return

        if (offlineMusicCustomMode && offlineMusicQueue.isNotEmpty()) {
            val updated = offlineMusicQueue.toMutableList()
            updated.add(target)
            offlinePlaylistShuffle = QueueShuffleEngine.appendTrackToOriginal(offlinePlaylistShuffle, target)
            updateBucketAndPlay(
                kind = QueueKind.OFFLINE_MUSIC,
                items = updated,
                index = updated.lastIndex,
                customMode = true,
            )
            return
        }

        offlinePlaylistShuffle = PlaylistShuffleMeta()
        val (slice, idx) = sliceAroundStart(playable, startIndex)
        updateBucketAndPlay(
            kind = QueueKind.OFFLINE_MUSIC,
            items = slice,
            index = idx,
            customMode = false,
            title = "",
        )
    }

    /**
     * Plays ALL playable Favorites together (supports pure offline, pure online, AND mixed offline+online
     * favorites without dropping items of the other QueueKind!). Used by Void's "Mix rápido" and Library Favorites.
     */
    fun playFavorites(items: List<VideoItem>, shuffle: Boolean = true): Boolean {
        val playable = items.filter { it.isPlayable }
        if (playable.isEmpty()) return false

        val allOfflineAudio = playable.all { it.isOfflineAudio }
        val kind = if (allOfflineAudio) QueueKind.OFFLINE_MUSIC else QueueKind.MEDIA_QUEUE
        val capped = playable.take(MAX_QUEUE_SIZE)
        val ordered = if (shuffle) {
            QueueShuffleEngine.shuffleDifferentFrom(capped, forbiddenOrders = listOf(capped))
        } else {
            capped
        }
        setShuffleMeta(kind, PlaylistShuffleMeta())
        updateBucketAndPlay(
            kind = kind,
            items = ordered,
            index = 0,
            customMode = if (kind == QueueKind.OFFLINE_MUSIC) false else null,
            title = if (kind == QueueKind.OFFLINE_MUSIC) "" else null,
            playlistId = if (kind == QueueKind.OFFLINE_MUSIC) "" else null,
        )
        return true
    }

    /**
     * Opens a user Local Playlist into "Playlist actual" (ONLY that playlist's tracks) with toggleable
     * playlist shuffle memory (turning Shuffle OFF restores the exact original order; turning it ON again
     * produces a fresh different permutation).
     */
    fun openLocalPlaylist(
        items: List<VideoItem>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        playlistName: String = "",
        playlistId: String = "",
    ) {
        val playable = items.filter { it.isPlayable }
        if (playable.isEmpty()) return
        val firstIsVideo = playable.first().isLocalVideo || !playable.first().isOfflineAudio
        if (firstIsVideo) {
            playQueue(playable, startIndex = startIndex, shuffle = shuffle, forceVideoMode = playable.first().isLocalVideo)
            return
        }
        val offlineOnly = playable.filter { it.isOfflineAudio }
        if (offlineOnly.isEmpty()) return

        val isRealPlaylist = playlistId.isNotBlank()
        val safeStart = startIndex.coerceIn(0, offlineOnly.lastIndex)
        val (baseSlice, sliceStartIdx) = sliceAroundStart(offlineOnly, safeStart)

        if (isRealPlaylist) {
            val started = QueueShuffleEngine.startPlaylist(
                items = baseSlice,
                startIndex = sliceStartIdx,
                shuffle = shuffle,
            )
            offlinePlaylistShuffle = started.meta
            updateBucketAndPlay(
                kind = QueueKind.OFFLINE_MUSIC,
                items = started.queue,
                index = started.currentIndex,
                customMode = true,
                title = playlistName,
                playlistId = playlistId,
            )
        } else {
            offlinePlaylistShuffle = PlaylistShuffleMeta()
            val ordered = if (shuffle) {
                QueueShuffleEngine.shuffleDifferentFrom(baseSlice, forbiddenOrders = listOf(baseSlice))
            } else {
                baseSlice
            }
            val startIdx = if (shuffle) 0 else sliceStartIdx
            updateBucketAndPlay(
                kind = QueueKind.OFFLINE_MUSIC,
                items = ordered,
                index = startIdx,
                customMode = true,
                title = playlistName,
                playlistId = "",
            )
        }
    }

    /**
     * Live-appends a freshly downloaded or deduplicated offline track to "Playlist actual"
     * if and only if that exact offline playlist is currently playing.
     */
    fun appendToOfflinePlaylistQueueIfActive(playlistId: String, item: VideoItem) {
        if (playlistId.isBlank() || !item.isPlayable || !item.isOfflineAudio) return
        mainHandler.post {
            if (!offlineMusicCustomMode || offlineMusicSourcePlaylistId != playlistId) return@post
            if (offlineMusicQueue.size >= MAX_QUEUE_SIZE) return@post
            if (offlineMusicQueue.any { it.videoId == item.videoId }) return@post
            val updated = offlineMusicQueue + item
            offlinePlaylistShuffle = QueueShuffleEngine.appendTrackToOriginal(offlinePlaylistShuffle, item)
            setBucketState(
                kind = QueueKind.OFFLINE_MUSIC,
                items = updated,
                index = offlineMusicIndex.coerceIn(0, updated.lastIndex),
                customMode = true,
                playlistId = playlistId,
            )
            syncActiveQueueState()
            schedulePersistBucket(QueueKind.OFFLINE_MUSIC, immediate = false)
        }
    }

    /**
     * Opens an Online Playlist (Spotify / CSV / manual streaming playlist) into "Cola de reproducción"
     * (`QueueKind.MEDIA_QUEUE`) with toggleable playlist shuffle memory.
     */
    fun openOnlinePlaylist(
        items: List<OnlinePlaylistTrack>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
    ) {
        val mapped = items.map { it.toVideoItem() }.filter { it.isPlayable }
        if (mapped.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, mapped.lastIndex)
        val (baseSlice, sliceStartIdx) = sliceAroundStart(mapped, safeStart)
        val started = QueueShuffleEngine.startPlaylist(
            items = baseSlice,
            startIndex = sliceStartIdx,
            shuffle = shuffle,
        )
        mediaPlaylistShuffle = started.meta
        updateBucketAndPlay(
            kind = QueueKind.MEDIA_QUEUE,
            items = started.queue,
            index = started.currentIndex,
        )
    }

    fun playQueue(
        items: List<VideoItem>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        forceVideoMode: Boolean = false,
        customPlaylistName: String? = null,
    ) {
        val playable = items.filter { it.isPlayable }
        if (playable.isEmpty()) return
        if (forceVideoMode && _state.value.audioOnly) {
            settings = settings.copy(audioOnly = false)
            _state.update { it.copy(audioOnly = false) }
            scope.launch { settingsStore.update { it.copy(audioOnly = false) } }
        }
        val kind = playable.getOrNull(startIndex.coerceIn(0, playable.lastIndex))?.queueKind
            ?: playable.first().queueKind

        if (kind == QueueKind.OFFLINE_MUSIC) {
            val offlineOnly = playable.filter { it.isOfflineAudio }
            if (offlineOnly.isEmpty()) return
            offlinePlaylistShuffle = PlaylistShuffleMeta()
            val ordered = if (shuffle) {
                QueueShuffleEngine.shuffleDifferentFrom(offlineOnly, forbiddenOrders = listOf(offlineOnly))
            } else {
                offlineOnly
            }
            val safeStart = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
            val (slice, idx) = sliceAroundStart(ordered, safeStart)
            updateBucketAndPlay(
                kind = QueueKind.OFFLINE_MUSIC,
                items = slice,
                index = idx,
                customMode = customPlaylistName != null,
                title = customPlaylistName.orEmpty(),
            )
        } else {
            val mediaOnly = playable.filter { !it.isOfflineAudio }
            if (mediaOnly.isEmpty()) return
            mediaPlaylistShuffle = PlaylistShuffleMeta()
            val ordered = if (shuffle) {
                QueueShuffleEngine.shuffleDifferentFrom(mediaOnly, forbiddenOrders = listOf(mediaOnly))
            } else {
                mediaOnly
            }
            val safeStart = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
            // Append in order to MEDIA_QUEUE without wiping existing items unless empty
            val existing = mediaQueue.toMutableList()
            val baseOffset = existing.size
            existing.addAll(ordered)
            updateBucketAndPlay(
                kind = QueueKind.MEDIA_QUEUE,
                items = existing,
                index = baseOffset + safeStart,
            )
        }
    }

    private fun sliceAroundStart(items: List<VideoItem>, startIndex: Int): Pair<List<VideoItem>, Int> {
        if (items.size <= MAX_QUEUE_SIZE) {
            return items to startIndex.coerceIn(0, items.lastIndex)
        }
        val safeStart = startIndex.coerceIn(0, items.lastIndex)
        val windowStart = (safeStart - 50).coerceIn(0, (items.size - MAX_QUEUE_SIZE).coerceAtLeast(0))
        val slice = items.subList(windowStart, (windowStart + MAX_QUEUE_SIZE).coerceAtMost(items.size))
        return slice to (safeStart - windowStart).coerceIn(0, slice.lastIndex)
    }

    fun enqueueAll(items: List<VideoItem>): Int {
        val playable = items.filter { it.isPlayable }
        if (playable.isEmpty()) return 0
        val byKind = playable.groupBy { it.queueKind }
        var totalAdded = 0
        for ((kind, group) in byKind) {
            val bucket = currentBucketItems(kind).toMutableList()
            val curIdx = currentBucketIndex(kind)
            val wasEmpty = bucket.isEmpty()
            var added = 0
            for (track in group) {
                if (bucket.size >= MAX_QUEUE_SIZE) break
                // Duplicates explicitly allowed so user can queue songs multiple times!
                bucket.add(track)
                added++
            }
            if (added > 0) {
                totalAdded += added
                if (_state.value.currentItem == null && wasEmpty) {
                    updateBucketAndPlay(
                        kind = kind,
                        items = bucket,
                        index = 0,
                        customMode = if (kind == QueueKind.OFFLINE_MUSIC) true else null,
                    )
                } else {
                    val nextCustom = if (kind == QueueKind.OFFLINE_MUSIC && wasEmpty) true else null
                    setBucketState(kind, bucket, curIdx.coerceIn(0, bucket.lastIndex), customMode = nextCustom)
                    syncActiveQueueState()
                    schedulePersistBucket(kind)
                }
            }
        }
        return totalAdded
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val kind = activeQueueKind
        val q = currentBucketItems(kind).toMutableList()
        if (fromIndex !in q.indices || toIndex !in q.indices || fromIndex == toIndex) return
        val moved = q.removeAt(fromIndex)
        q.add(toIndex, moved)
        val cur = currentBucketIndex(kind)
        val nextCur = when {
            cur == fromIndex -> toIndex
            fromIndex < cur && toIndex >= cur -> cur - 1
            fromIndex > cur && toIndex <= cur -> cur + 1
            else -> cur
        }
        setBucketState(kind, q, nextCur)
        val meta = currentShuffleMeta(kind)
        if (meta.isPlaylist && !meta.isShuffled) {
            setShuffleMeta(kind, meta.copy(originalOrder = currentBucketItems(kind)))
        }
        syncActiveQueueState()
        // Debounced background IO persistence so drag-to-reorder stays locked at 60fps
        schedulePersistBucket(kind, immediate = false)
    }

    fun playPlaylist(
        playlistId: String,
        shuffle: Boolean = false,
        replaceQueue: Boolean = true,
        onLoaded: ((Int) -> Unit)? = null,
    ) {
        scope.launch {
            _state.update { it.copy(isResolving = true, errorMessage = null) }
            val raw = innerTube.getPlaylistItems(playlistId, limit = 100)
            val playable = raw.filter { !it.isPlaylist && it.videoId.length == 11 }
            if (playable.isEmpty()) {
                _state.update { it.copy(isResolving = false, errorMessage = "No se encontraron videos en la playlist.") }
                onLoaded?.invoke(0)
                return@launch
            }
            val capped = playable.take(MAX_QUEUE_SIZE)
            onLoaded?.invoke(capped.size)

            if (replaceQueue || mediaQueue.isEmpty()) {
                val started = QueueShuffleEngine.startPlaylist(
                    items = capped,
                    startIndex = 0,
                    shuffle = shuffle,
                )
                mediaPlaylistShuffle = started.meta
                updateBucketAndPlay(QueueKind.MEDIA_QUEUE, started.queue, started.currentIndex)
            } else {
                val orderedPlaylist = if (shuffle) {
                    QueueShuffleEngine.shuffleDifferentFrom(capped, forbiddenOrders = listOf(capped))
                } else {
                    capped
                }
                val combined = mediaQueue.toMutableList()
                val startIdx = combined.size
                combined.addAll(orderedPlaylist)
                mediaPlaylistShuffle = PlaylistShuffleMeta()
                updateBucketAndPlay(QueueKind.MEDIA_QUEUE, combined, startIdx)
            }
        }
    }

    fun enqueue(item: VideoItem, onAdded: ((Int) -> Unit)? = null) {
        if (item.isPlaylist && item.playlistId.isNotBlank()) {
            scope.launch {
                val raw = innerTube.getPlaylistItems(item.playlistId, limit = 100)
                val playable = raw.filter { !it.isPlaylist && it.videoId.length == 11 }
                if (playable.isEmpty()) {
                    onAdded?.invoke(0)
                    return@launch
                }
                val bucket = mediaQueue.toMutableList()
                val wasEmpty = bucket.isEmpty()
                var added = 0
                for (track in playable) {
                    if (bucket.size >= MAX_QUEUE_SIZE) break
                    bucket.add(track)
                    added++
                }
                if (_state.value.currentItem == null && wasEmpty && bucket.isNotEmpty()) {
                    updateBucketAndPlay(QueueKind.MEDIA_QUEUE, bucket, 0)
                } else if (added > 0) {
                    setBucketState(QueueKind.MEDIA_QUEUE, bucket, mediaQueueIndex.coerceIn(0, bucket.lastIndex))
                    syncActiveQueueState()
                    schedulePersistBucket(QueueKind.MEDIA_QUEUE)
                }
                onAdded?.invoke(added)
            }
            return
        }
        val kind = item.queueKind
        val bucket = currentBucketItems(kind).toMutableList()
        val curIdx = currentBucketIndex(kind)
        val wasEmpty = bucket.isEmpty()
        // Always append at the VERY END of the item's respective queue (duplicates allowed!)
        if (bucket.size < MAX_QUEUE_SIZE) {
            bucket.add(item)
        }
        if (_state.value.currentItem == null && wasEmpty && bucket.isNotEmpty()) {
            updateBucketAndPlay(
                kind = kind,
                items = bucket,
                index = 0,
                customMode = if (kind == QueueKind.OFFLINE_MUSIC) true else null,
            )
        } else {
            val nextCustom = if (kind == QueueKind.OFFLINE_MUSIC && wasEmpty) true else null
            setBucketState(kind, bucket, curIdx.coerceIn(0, bucket.lastIndex), customMode = nextCustom)
            syncActiveQueueState()
            schedulePersistBucket(kind)
        }
        onAdded?.invoke(1)
    }

    fun playNext(item: VideoItem, onAdded: ((Int) -> Unit)? = null) {
        if (item.isPlaylist && item.playlistId.isNotBlank()) {
            scope.launch {
                val raw = innerTube.getPlaylistItems(item.playlistId, limit = 100)
                val playable = raw.filter { !it.isPlaylist && it.videoId.length == 11 }
                if (playable.isEmpty()) {
                    onAdded?.invoke(0)
                    return@launch
                }
                val bucket = mediaQueue.toMutableList()
                if (bucket.isEmpty() || (_state.value.currentItem == null && activeQueueKind == QueueKind.MEDIA_QUEUE)) {
                    updateBucketAndPlay(QueueKind.MEDIA_QUEUE, playable.take(MAX_QUEUE_SIZE), 0)
                    onAdded?.invoke(playable.size)
                    return@launch
                }
                val curIdx = mediaQueueIndex.coerceIn(0, bucket.lastIndex)
                val insertAt = (curIdx + 1).coerceIn(0, bucket.size)
                bucket.addAll(insertAt, playable)
                setBucketState(QueueKind.MEDIA_QUEUE, bucket, curIdx)
                syncActiveQueueState()
                schedulePersistBucket(QueueKind.MEDIA_QUEUE)
                onAdded?.invoke(playable.size)
            }
            return
        }
        val kind = item.queueKind
        val bucket = currentBucketItems(kind).toMutableList()
        if (bucket.isEmpty()) {
            if (_state.value.currentItem == null) {
                updateBucketAndPlay(
                    kind = kind,
                    items = listOf(item),
                    index = 0,
                    customMode = if (kind == QueueKind.OFFLINE_MUSIC) true else null,
                )
            } else {
                setBucketState(kind, listOf(item), 0, customMode = if (kind == QueueKind.OFFLINE_MUSIC) true else null)
                syncActiveQueueState()
                schedulePersistBucket(kind)
            }
            onAdded?.invoke(1)
            return
        }
        val curIdx = currentBucketIndex(kind).coerceIn(0, bucket.lastIndex)
        val insertAt = (curIdx + 1).coerceIn(0, bucket.size)
        // Duplicates allowed so user can replay a song immediately next!
        bucket.add(insertAt, item)
        setBucketState(kind, bucket, curIdx)
        syncActiveQueueState()
        schedulePersistBucket(kind)
        onAdded?.invoke(1)
    }

    fun playQueueIndex(index: Int) {
        val kind = activeQueueKind
        val q = currentBucketItems(kind)
        if (index !in q.indices) return
        updateBucketAndPlay(kind, q, index)
    }

    fun removeFromQueue(index: Int) {
        val kind = activeQueueKind
        val q = currentBucketItems(kind).toMutableList()
        if (index !in q.indices) return
        val cur = currentBucketIndex(kind)
        val removed = q.removeAt(index)
        setShuffleMeta(kind, QueueShuffleEngine.removeTrackFromOriginal(currentShuffleMeta(kind), removed))
        val nextCur = when {
            q.isEmpty() -> -1
            index < cur -> cur - 1
            index == cur -> cur.coerceAtMost(q.lastIndex)
            else -> cur
        }
        if (index == cur) {
            if (nextCur >= 0) {
                updateBucketAndPlay(kind, q, nextCur)
            } else {
                stopAndClear()
            }
        } else {
            setBucketState(kind, q, nextCur)
            syncActiveQueueState()
            schedulePersistBucket(kind)
        }
    }

    fun shuffleUpcoming(): ShuffleActionResult {
        val kind = activeQueueKind
        val q = currentBucketItems(kind)
        val cur = currentBucketIndex(kind)
        val out = QueueShuffleEngine.toggleOrShuffle(
            currentQueue = q,
            currentIndex = cur,
            meta = currentShuffleMeta(kind),
        )
        if (out.result == ShuffleActionResult.NOT_ENOUGH_ITEMS) {
            return out.result
        }
        setShuffleMeta(kind, out.meta)
        setBucketState(kind, out.queue, out.currentIndex)
        syncActiveQueueState()
        schedulePersistBucket(kind)
        return out.result
    }

    fun clearQueue(keepCurrent: Boolean = false) {
        val kind = activeQueueKind
        val current = _state.value.currentItem
        setShuffleMeta(kind, PlaylistShuffleMeta())
        if (keepCurrent && current != null && current.queueKind == kind) {
            setBucketState(
                kind = kind,
                items = listOf(current),
                index = 0,
                customMode = if (kind == QueueKind.OFFLINE_MUSIC) true else null,
            )
            syncActiveQueueState()
            schedulePersistBucket(kind, immediate = true)
        } else {
            stopAndClear()
        }
    }

    fun stopAndClear() {
        val kind = activeQueueKind
        cancelFadeAndRestoreVolume()
        resolveJob?.cancel()
        persistCurrentPosition()
        attachedExo?.stop()
        attachedExo?.clearMediaItems()
        storyboardManager.clearCache()
        setShuffleMeta(kind, PlaylistShuffleMeta())
        setBucketState(kind, emptyList(), -1, customMode = false, title = "", playlistId = "")
        _state.update {
            it.copy(
                currentItem = null,
                currentBundle = null,
                queue = emptyList(),
                currentIndex = -1,
                activeQueueKind = kind,
                queueSourceTitle = "",
                isOfflineCustomPlaylist = false,
                isPlaylistQueue = false,
                isPlaylistShuffleActive = false,
                offlineQueueCount = offlineMusicQueue.size,
                mediaQueueCount = mediaQueue.size,
                isPlaying = false,
                isBuffering = false,
                isResolving = false,
                positionMs = 0L,
                durationMs = 0L,
                chapters = emptyList(),
                sponsorSegments = emptyList(),
                skippedNotice = null,
                errorMessage = null,
            )
        }
        schedulePersistBucket(kind, immediate = true)
    }

    private fun updateBucketAndPlay(
        kind: QueueKind,
        items: List<VideoItem>,
        index: Int,
        customMode: Boolean? = null,
        title: String? = null,
        playlistId: String? = null,
    ) {
        setBucketState(kind, items, index, customMode = customMode, title = title, playlistId = playlistId)
        activeQueueKind = kind
        val activeItems = currentBucketItems(kind)
        val activeIdx = currentBucketIndex(kind)
        val activeMeta = currentShuffleMeta(kind)
        val target = activeItems.getOrNull(activeIdx) ?: return
        persistCurrentPosition()
        _state.update {
            it.copy(
                queue = activeItems,
                currentIndex = activeIdx,
                activeQueueKind = kind,
                queueSourceTitle = if (kind == QueueKind.OFFLINE_MUSIC) offlineMusicSourceTitle else "",
                isOfflineCustomPlaylist = kind == QueueKind.OFFLINE_MUSIC && offlineMusicCustomMode,
                isPlaylistQueue = activeMeta.isPlaylist,
                isPlaylistShuffleActive = activeMeta.isPlaylist && activeMeta.isShuffled,
                offlineQueueCount = offlineMusicQueue.size,
                mediaQueueCount = mediaQueue.size,
                currentItem = target,
                isResolving = true,
                isBuffering = true,
                positionMs = 0L,
                durationMs = target.effectiveDurationSec * 1000L,
                chapters = emptyList(),
                sponsorSegments = emptyList(),
                skippedNotice = null,
                errorMessage = null,
            )
        }
        schedulePersistBucket(kind, immediate = true)
        loadAndStartPlayback(target)
    }

    // --- Core Stream Loading ---

    private fun loadAndStartPlayback(
        item: VideoItem,
        forceRefresh: Boolean = false,
        resumePositionOverrideMs: Long = 0L,
    ) {
        ensureServiceConnected()
        resolveJob?.cancel()
        videoDisableJob?.cancel()
        prefetchedNextForVideoId = null
        skippedSegmentUuids.clear()
        retriedFreshResolve = forceRefresh
        localRecoveryAttempts = 0
        stallRecoveryAttempts = 0
        resetStallWatchdog(anchorPosMs = resumePositionOverrideMs)

        if (item.isLocal) {
            loadAndStartLocalPlayback(
                item = item,
                disableId3Fallback = forceRefresh,
                resumePositionOverrideMs = resumePositionOverrideMs,
            )
            return
        }

        resolveJob = scope.launch {
            try {
                // Lazy matching for unresolved Online Playlist tracks (0 YouTube searches at import time!)
                var targetItem = item
                if (!item.isLocal && item.videoId.length != 11 && item.matchQuery.isNotBlank()) {
                    val matched = YouTubeTrackMatcher.findBestMatch(
                        innerTube = innerTube,
                        query = item.matchQuery,
                        expectedDurationSec = item.effectiveDurationSec,
                        expectedTitle = item.title,
                        expectedArtist = item.channel,
                    )
                    if (matched == null) {
                        if (item.onlineTrackId.isNotBlank()) {
                            libraryRepo.markOnlineTrackMatchFailed(
                                item.onlineTrackId,
                                "No se encontró coincidencia de audio.",
                            )
                        }
                        _state.update {
                            it.copy(
                                isResolving = false,
                                isBuffering = false,
                                errorMessage = "No se encontró audio para \"${item.title}\". Puedes elegir otra versión manualmente.",
                            )
                        }
                        return@launch
                    }
                    if (item.onlineTrackId.isNotBlank()) {
                        libraryRepo.updateOnlineTrackMatch(
                            trackId = item.onlineTrackId,
                            resolvedVideoId = matched.videoId,
                            resolvedUrl = matched.normalizedUrl,
                            thumbnailUrl = matched.normalizedThumbnailUrl,
                        )
                    }
                    targetItem = item.copy(
                        videoId = matched.videoId,
                        url = matched.normalizedUrl,
                        thumbnailUrl = matched.normalizedThumbnailUrl.ifBlank { item.thumbnailUrl },
                        durationSec = item.effectiveDurationSec.takeIf { it > 0 } ?: matched.effectiveDurationSec,
                        matchQuery = "",
                    )
                    val patchedQueue = mediaQueue.toMutableList()
                    val qIdx = mediaQueueIndex
                    if (qIdx in patchedQueue.indices && patchedQueue[qIdx].videoId == item.videoId) {
                        patchedQueue[qIdx] = targetItem
                        mediaQueue = patchedQueue
                        mediaPlaylistShuffle = QueueShuffleEngine.patchTrackInMeta(
                            meta = mediaPlaylistShuffle,
                            oldVideoId = item.videoId,
                            onlineTrackId = item.onlineTrackId,
                            updated = targetItem,
                        )
                        _state.update { it.copy(currentItem = targetItem, queue = patchedQueue) }
                    }
                }

                // Parallelize SQLite resume lookup with network stream resolution
                val resumeDeferred = async(Dispatchers.IO) {
                    if (settings.resumePlayback && !forceRefresh && targetItem.videoId.length == 11) {
                        libraryRepo.getResumePositionSec(targetItem.videoId)
                    } else {
                        0.0
                    }
                }

                val bundle = streamResolver.resolve(targetItem.videoId, forceRefresh = forceRefresh)
                val resumeSec = resumeDeferred.await()

                val enrichedItem = targetItem.copy(
                    title = if (targetItem.onlineTrackId.isNotBlank()) targetItem.title else bundle.title.ifBlank { targetItem.title },
                    channel = if (targetItem.onlineTrackId.isNotBlank() && targetItem.channel.isNotBlank()) targetItem.channel else bundle.channel.ifBlank { targetItem.channel },
                    durationSec = bundle.durationSec.takeIf { it > 0 } ?: targetItem.effectiveDurationSec,
                    thumbnailUrl = bundle.bestThumbnail.ifBlank { targetItem.normalizedThumbnailUrl },
                )

                val updatedQueue = mediaQueue.toMutableList()
                val curIdx = mediaQueueIndex
                if (curIdx in updatedQueue.indices && updatedQueue[curIdx].videoId == targetItem.videoId) {
                    updatedQueue[curIdx] = enrichedItem
                    mediaQueue = updatedQueue
                }

                storyboardManager.setStoryboard(if (_state.value.audioOnly) null else bundle.storyboard)

                val isAudioMode = _state.value.audioOnly
                val effectiveQuality = resolveEffectiveQuality()
                val (vUrl, aUrl) = selectStreamsForPolicy(bundle, effectiveQuality, audioOnly = isAudioMode)
                fallbackQueue = bundle.selectFallbackStreams(
                    quality = effectiveQuality,
                    maxAutoHeight = autoMaxHeight(),
                    audioOnly = isAudioMode || effectiveQuality.equals("audio_only", ignoreCase = true),
                ).toMutableList()

                _state.update {
                    it.copy(
                        currentItem = enrichedItem,
                        currentBundle = bundle,
                        queue = updatedQueue,
                        isResolving = false,
                        availableHeights = bundle.availableHeights(),
                        activeQualityLabel = formatActiveQualityLabel(effectiveQuality, bundle, it.audioOnly),
                        chapters = bundle.chapters,
                        durationMs = (bundle.durationSec * 1000L).takeIf { d -> d > 0L } ?: it.durationMs,
                        errorMessage = null,
                    )
                }

                val startMs = if (resumePositionOverrideMs >= 1_000L) {
                    resumePositionOverrideMs
                } else {
                    (resumeSec * 1000.0).toLong().coerceAtLeast(0L)
                }
                startExoWithStreams(enrichedItem, bundle, vUrl, aUrl, startPositionMs = startMs)

                // Record playback history ONLY for real 11-char IDs (never synthetic "sp_..." IDs)
                if (enrichedItem.videoId.length == 11) {
                    launch { libraryRepo.recordHistory(enrichedItem, positionSec = resumeSec) }
                }
                updatedQueue.getOrNull(curIdx + 1)?.let { nextItem ->
                    if (!nextItem.isLocal && nextItem.videoId.length == 11) {
                        prefetchedNextForVideoId = enrichedItem.videoId
                        streamResolver.prefetch(nextItem.videoId)
                    } else if (!nextItem.isLocal && nextItem.matchQuery.isNotBlank()) {
                        prefetchedNextForVideoId = enrichedItem.videoId
                        launch(Dispatchers.IO) {
                            runCatching {
                                val nextMatched = YouTubeTrackMatcher.findBestMatch(
                                    innerTube = innerTube,
                                    query = nextItem.matchQuery,
                                    expectedDurationSec = nextItem.effectiveDurationSec,
                                    expectedTitle = nextItem.title,
                                    expectedArtist = nextItem.channel,
                                ) ?: return@runCatching
                                if (nextItem.onlineTrackId.isNotBlank()) {
                                    libraryRepo.updateOnlineTrackMatch(
                                        trackId = nextItem.onlineTrackId,
                                        resolvedVideoId = nextMatched.videoId,
                                        resolvedUrl = nextMatched.normalizedUrl,
                                        thumbnailUrl = nextMatched.normalizedThumbnailUrl,
                                    )
                                }
                                val resolvedNext = nextItem.copy(
                                    videoId = nextMatched.videoId,
                                    url = nextMatched.normalizedUrl,
                                    thumbnailUrl = nextMatched.normalizedThumbnailUrl.ifBlank { nextItem.thumbnailUrl },
                                    matchQuery = "",
                                )
                                mainHandler.post {
                                    val q = mediaQueue.toMutableList()
                                    val idxNext = q.indexOfFirst { it.videoId == nextItem.videoId }
                                    if (idxNext in q.indices) {
                                        q[idxNext] = resolvedNext
                                        mediaQueue = q
                                        if (activeQueueKind == QueueKind.MEDIA_QUEUE) {
                                            _state.update { it.copy(queue = q) }
                                        }
                                    }
                                }
                                streamResolver.prefetch(nextMatched.videoId)
                            }
                        }
                    }
                }

                // Parallel: fetch related + chapters + SponsorBlock
                fetchRelatedAndChapters(enrichedItem, bundle)
                if (settings.sponsorBlockEnabled) {
                    fetchSponsorSegments(enrichedItem.videoId)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val friendly = if (t is RateLimitException || t.cause is RateLimitException) {
                    "Límite temporal de peticiones alcanzado (HTTP 429). Espera unos minutos antes de reintentar."
                } else {
                    t.message ?: "No se pudo reproducir este contenido."
                }
                _state.update {
                    it.copy(
                        isResolving = false,
                        isBuffering = false,
                        errorMessage = friendly,
                    )
                }
            }
        }
    }

    private fun loadAndStartLocalPlayback(
        item: VideoItem,
        disableId3Fallback: Boolean,
        resumePositionOverrideMs: Long = 0L,
    ) {
        relatedJob?.cancel()
        sponsorJob?.cancel()
        storyboardManager.clearCache()
        fallbackQueue.clear()

        resolveJob = scope.launch {
            try {
                val safeItem = enrichLocalItemArtwork(item)
                val uriStr = safeItem.localUri.ifBlank { safeItem.url }.trim()
                if (uriStr.isBlank()) {
                    throw IllegalStateException("URI local vacía")
                }
                val parsedUri = Uri.parse(uriStr)

                // Verify local file/URI is accessible & non-empty on IO before passing to ExoPlayer
                val readable = withContext(Dispatchers.IO) {
                    runCatching {
                        appContext.contentResolver.openAssetFileDescriptor(parsedUri, "r")?.use { afd ->
                            afd.length != 0L
                        } ?: false
                    }.getOrDefault(false)
                }
                if (!readable) {
                    throw IllegalStateException("El archivo local ya no existe o no se puede leer.")
                }

                // Use explicit resume override when resuming a paused/restored offline song or video;
                // otherwise resume long downloaded videos and start freshly tapped songs cleanly at 0:00.
                val startMs = if (resumePositionOverrideMs >= 1_000L) {
                    resumePositionOverrideMs
                } else {
                    val resumeSec = withContext(Dispatchers.IO) {
                        if (safeItem.isLocalVideo && safeItem.effectiveDurationSec >= 120 && settings.resumePlayback && !disableId3Fallback) {
                            libraryRepo.getResumePositionSec(safeItem.videoId)
                        } else {
                            0.0
                        }
                    }
                    (resumeSec * 1000.0).toLong().coerceAtLeast(0L)
                }

                // Extract cover bytes offline so Android media notification & lockscreen always display album art
                val artworkBytes = LocalArtworkHelper.loadNotificationArtBytes(appContext, safeItem)

                _state.update {
                    it.copy(
                        currentItem = safeItem,
                        currentBundle = null,
                        isResolving = false,
                        availableHeights = emptyList(),
                        activeQualityLabel = if (safeItem.isLocalVideo) "Local" else "Audio",
                        relatedItems = emptyList(),
                        chapters = emptyList(),
                        sponsorSegments = emptyList(),
                        durationMs = (safeItem.effectiveDurationSec * 1000L).takeIf { d -> d > 0L } ?: it.durationMs,
                        errorMessage = null,
                    )
                }

                startExoWithLocalMedia(
                    item = safeItem,
                    uri = parsedUri,
                    artworkBytes = artworkBytes,
                    startPositionMs = startMs,
                    disableId3Metadata = disableId3Fallback,
                )

                launch { libraryRepo.recordHistory(item, positionSec = startMs / 1000.0) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isResolving = false,
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = t.message ?: "No se pudo abrir el archivo local.",
                    )
                }
            }
        }
    }

    private fun startExoWithLocalMedia(
        item: VideoItem,
        uri: Uri,
        artworkBytes: ByteArray?,
        startPositionMs: Long,
        disableId3Metadata: Boolean,
    ) {
        val action: () -> Unit = {
            val exo = attachedExo
            if (exo != null) {
                videoDisableJob?.cancel()
                cancelFadeAndRestoreVolume(exo)
                val dataSourceFactory = DefaultDataSource.Factory(appContext)
                // Respect accurate Xing/VBRI seek tables on normal VBR MP3 playback; only force
                // aggressive CBR-always + disable-ID3 on fallback retry for malformed files.
                val extractorsFactory = if (disableId3Metadata) {
                    DefaultExtractorsFactory()
                        .setConstantBitrateSeekingEnabled(true)
                        .setConstantBitrateSeekingAlwaysEnabled(true)
                        .setMp3ExtractorFlags(
                            Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING_ALWAYS or
                                Mp3Extractor.FLAG_DISABLE_ID3_METADATA
                        )
                } else {
                    DefaultExtractorsFactory()
                        .setConstantBitrateSeekingEnabled(true)
                        .setConstantBitrateSeekingAlwaysEnabled(false)
                        .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
                }

                val metaBuilder = MediaMetadata.Builder()
                    .setTitle(item.title)
                    .setArtist(item.channel.ifBlank { "Artista desconocido" })
                    .setAlbumTitle(item.album.ifBlank { item.title })
                if (artworkBytes != null && artworkBytes.isNotEmpty()) {
                    metaBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }

                // Do NOT force a MIME type so misnamed files (e.g. M4A container named .mp3) sniff cleanly!
                val mediaItem = MediaItem.Builder()
                    .setUri(uri)
                    .setMediaMetadata(metaBuilder.build())
                    .build()

                loadedWithVideoTrack = item.isLocalVideo
                val source = ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory)
                    .createMediaSource(mediaItem)

                applyAudioOnlyTrackSelection(_state.value.effectiveAudioOnly)
                exo.setMediaSource(source, startPositionMs)
                exo.prepare()
                applyPlaybackSpeed(if (_state.value.isTemp2xBoost) 2.0f else settings.speed)
                exo.volume = 1.0f
                exo.playWhenReady = true
            }
        }

        if (attachedExo != null) {
            action()
        } else {
            pendingPlayAction = action
            ensureServiceConnected()
        }
    }

    private fun startExoWithStreams(
        item: VideoItem,
        bundle: StreamBundle,
        videoUrl: String?,
        audioUrl: String?,
        startPositionMs: Long,
    ) {
        val action: () -> Unit = {
            val exo = attachedExo
            if (exo != null) {
                videoDisableJob?.cancel()
                cancelFadeAndRestoreVolume(exo)
                val mediaSource = buildMediaSource(item, bundle, videoUrl, audioUrl)
                if (mediaSource != null) {
                    // Apply audio-only track disable BEFORE prepare() so ExoPlayer skips downloading
                    // video chunks in Audio-Only mode while keeping instant 0ms switch-back ready!
                    applyAudioOnlyTrackSelection(_state.value.audioOnly)
                    exo.setMediaSource(mediaSource, startPositionMs)
                    exo.prepare()
                    applyPlaybackSpeed(if (_state.value.isTemp2xBoost) 2.0f else settings.speed)
                    exo.volume = 1.0f
                    exo.playWhenReady = true
                } else {
                    _state.update { it.copy(isBuffering = false, errorMessage = "Sin streams reproducibles.") }
                }
            }
        }

        if (attachedExo != null) {
            action()
        } else {
            pendingPlayAction = action
            ensureServiceConnected()
        }
    }

    private fun buildMediaSource(
        item: VideoItem,
        bundle: StreamBundle,
        videoUrl: String?,
        audioUrl: String?,
    ): MediaSource? {
        val ua = bundle.httpHeaders["User-Agent"] ?: SharedHttpClient.DESKTOP_USER_AGENT
        val extraHeaders = bundle.httpHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        val dataSourceFactory = YouTubeChunkedDataSource.Factory(
            client = SharedHttpClient.playbackClient,
            userAgent = ua,
            extraHeaders = extraHeaders,
        )

        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(bundle.artist.ifBlank { item.channel })
            .setAlbumTitle(bundle.album.ifBlank { item.title })
            .setArtworkUri(Uri.parse(bundle.bestThumbnail.ifBlank { item.normalizedThumbnailUrl }))
            .build()

        fun createSource(url: String, withMetadata: Boolean): MediaSource {
            val itemBuilder = MediaItem.Builder().setUri(Uri.parse(url))
            if (withMetadata) itemBuilder.setMediaMetadata(metadata)
            val mi = itemBuilder.build()
            val isHls = url.contains(".m3u8", ignoreCase = true) || url.contains("/manifest/hls", ignoreCase = true)
            return if (isHls) {
                HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mi)
            } else {
                ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mi)
            }
        }

        // Always build MergingMediaSource when videoUrl is available (ExoPlayer does NOT fetch
        // video chunks while TRACK_TYPE_VIDEO is disabled, enabling instant ~100ms Video<->Audio toggle!)
        return when {
            !videoUrl.isNullOrBlank() && !audioUrl.isNullOrBlank() && videoUrl != audioUrl -> {
                loadedWithVideoTrack = true
                val vSrc = createSource(videoUrl, withMetadata = true)
                val aSrc = createSource(audioUrl, withMetadata = false)
                MergingMediaSource(/* adjustPeriodTimeOffsets = */ true, vSrc, aSrc)
            }
            !videoUrl.isNullOrBlank() -> {
                loadedWithVideoTrack = true
                createSource(videoUrl, withMetadata = true)
            }
            !audioUrl.isNullOrBlank() -> {
                loadedWithVideoTrack = false
                createSource(audioUrl, withMetadata = true)
            }
            else -> {
                loadedWithVideoTrack = false
                null
            }
        }
    }

    private fun currentSafeResumePositionMs(): Long = computeSafeResumePositionMs(
        exoPositionMs = attachedExo?.currentPosition,
        statePositionMs = _state.value.positionMs,
        durationMs = _state.value.durationMs,
    )

    private fun resetStallWatchdog(anchorPosMs: Long = _state.value.positionMs) {
        bufferingStartedAtMs = 0L
        frozenReadySinceMs = 0L
        lastWatchdogPosMs = anchorPosMs
        healthyAnchorPosMs = anchorPosMs
        watchdogNudged = false
    }

    private fun handlePlaybackError(error: PlaybackException) {
        val bundle = _state.value.currentBundle
        val item = _state.value.currentItem
        val resumePos = currentSafeResumePositionMs()
        Log.w(
            "HyprPlayback",
            "handlePlaybackError code=${error.errorCodeName} local=${item?.isLocal} audioOnly=${_state.value.audioOnly} resumePos=${resumePos}ms",
            error,
        )

        // Local file error recovery: ALWAYS preserve mid-track resumePos (never jump back to 0:00!)
        // and never hit YouTube!
        if (item != null && item.isLocal) {
            if (localRecoveryAttempts < MAX_LOCAL_RECOVERY_ATTEMPTS) {
                localRecoveryAttempts++
                val useId3Fallback = resumePos < 1_000L || localRecoveryAttempts >= 2
                resetStallWatchdog(anchorPosMs = resumePos)
                _state.update { it.copy(isBuffering = true, errorMessage = null) }
                loadAndStartLocalPlayback(
                    item = item,
                    disableId3Fallback = useId3Fallback,
                    resumePositionOverrideMs = resumePos,
                )
                return
            }
            _state.update {
                it.copy(
                    isResolving = false,
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = "No se pudo reproducir el archivo local (${error.errorCodeName}).",
                )
            }
            return
        }

        // Do NOT retry or hammer fallback tiers if ExoPlayer received HTTP 429
        val isHttp429 = generateSequence<Throwable>(error) { it.cause }.any { cause ->
            cause is RateLimitException ||
                (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException && cause.responseCode == 429)
        }
        if (isHttp429) {
            _state.update {
                it.copy(
                    isResolving = false,
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = "Límite temporal de peticiones alcanzado (HTTP 429). Espera unos minutos antes de reintentar.",
                )
            }
            return
        }

        // 1. Try cached fallback streams (in Music mode: alternate audio-only -> <=360p muxed -> HLS)
        if (bundle != null && item != null && fallbackQueue.isNotEmpty()) {
            val nextPair = fallbackQueue.removeAt(0)
            resetStallWatchdog(anchorPosMs = resumePos)
            _state.update { it.copy(isBuffering = true, errorMessage = null) }
            startExoWithStreams(item, bundle, nextPair.first, nextPair.second, startPositionMs = resumePos)
            return
        }

        // 2. Re-resolve once via NewPipeExtractor (handles expired URLs / HTTP 403), preserving resumePos
        if (item != null && !retriedFreshResolve) {
            retriedFreshResolve = true
            streamResolver.invalidate(item.videoId)
            resetStallWatchdog(anchorPosMs = resumePos)
            scope.launch {
                _state.update { it.copy(isResolving = true, isBuffering = true, errorMessage = null) }
                runCatching {
                    val fresh = streamResolver.resolve(
                        item.videoId,
                        forceRefresh = true,
                        preferNewPipeFirst = true,
                    )
                    val isAudioMode = _state.value.audioOnly
                    val q = resolveEffectiveQuality()
                    val (v, a) = selectStreamsForPolicy(fresh, q, audioOnly = isAudioMode)
                    fallbackQueue = fresh.selectFallbackStreams(
                        quality = q,
                        maxAutoHeight = autoMaxHeight(),
                        audioOnly = isAudioMode || q.equals("audio_only", ignoreCase = true),
                    ).toMutableList()
                    _state.update { it.copy(currentBundle = fresh, isResolving = false) }
                    startExoWithStreams(item, fresh, v, a, startPositionMs = resumePos)
                }.onFailure { err ->
                    _state.update {
                        it.copy(
                            isResolving = false,
                            isBuffering = false,
                            errorMessage = "Error de reproducción (${error.errorCodeName}): ${err.message ?: "intenta de nuevo"}",
                        )
                    }
                }
            }
            return
        }

        _state.update {
            it.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = "Error de reproducción: ${error.errorCodeName}",
            )
        }
    }

    private fun recoverFromPlaybackStall(reason: String) {
        val item = _state.value.currentItem ?: return
        val bundle = _state.value.currentBundle
        if (stallRecoveryAttempts >= MAX_STALL_RECOVERY_ATTEMPTS) return
        stallRecoveryAttempts++
        val resumePos = currentSafeResumePositionMs()
        resetStallWatchdog(anchorPosMs = resumePos)
        Log.w(
            "HyprPlayback",
            "recoverFromPlaybackStall reason=$reason attempt=$stallRecoveryAttempts local=${item.isLocal} audioOnly=${_state.value.audioOnly} resumePos=${resumePos}ms",
        )

        if (item.isLocal) {
            _state.update { it.copy(isBuffering = true, errorMessage = null) }
            loadAndStartLocalPlayback(
                item = item,
                disableId3Fallback = stallRecoveryAttempts >= 2,
                resumePositionOverrideMs = resumePos,
            )
            return
        }

        if (bundle != null && fallbackQueue.isNotEmpty()) {
            val nextPair = fallbackQueue.removeAt(0)
            _state.update { it.copy(isBuffering = true, errorMessage = null) }
            startExoWithStreams(item, bundle, nextPair.first, nextPair.second, startPositionMs = resumePos)
            return
        }

        if (!retriedFreshResolve) {
            retriedFreshResolve = true
            streamResolver.invalidate(item.videoId)
            scope.launch {
                _state.update { it.copy(isResolving = true, isBuffering = true, errorMessage = null) }
                runCatching {
                    val fresh = streamResolver.resolve(
                        item.videoId,
                        forceRefresh = true,
                        preferNewPipeFirst = true,
                    )
                    val isAudioMode = _state.value.audioOnly
                    val q = resolveEffectiveQuality()
                    val (v, a) = selectStreamsForPolicy(fresh, q, audioOnly = isAudioMode)
                    fallbackQueue = fresh.selectFallbackStreams(
                        quality = q,
                        maxAutoHeight = autoMaxHeight(),
                        audioOnly = isAudioMode || q.equals("audio_only", ignoreCase = true),
                    ).toMutableList()
                    _state.update { it.copy(currentBundle = fresh, isResolving = false) }
                    startExoWithStreams(item, fresh, v, a, startPositionMs = resumePos)
                }.onFailure { err ->
                    _state.update {
                        it.copy(
                            isResolving = false,
                            isBuffering = false,
                            errorMessage = err.message ?: "Conexión lenta o interrumpida. Intenta de nuevo.",
                        )
                    }
                }
            }
        }
    }

    private fun fetchRelatedAndChapters(item: VideoItem, bundle: StreamBundle) {
        relatedJob?.cancel()
        relatedJob = scope.launch {
            val (related, chapters) = innerTube.getRelatedAndChapters(
                videoId = item.videoId,
                limit = 18,
                isMusic = item.isMusic,
                durationSec = bundle.durationSec,
            )
            if (_state.value.currentItem?.videoId == item.videoId) {
                _state.update { cur ->
                    cur.copy(
                        relatedItems = related,
                        chapters = if (cur.chapters.isNotEmpty()) cur.chapters else chapters,
                    )
                }
            }
        }
    }

    private fun fetchSponsorSegments(videoId: String) {
        sponsorJob?.cancel()
        sponsorJob = scope.launch {
            val segments = sponsorBlock.getSegments(videoId)
            if (_state.value.currentItem?.videoId == videoId) {
                _state.update { it.copy(sponsorSegments = segments) }
            }
        }
    }

    // --- Transport Controls ---

    private fun cancelFadeAndRestoreVolume(exo: ExoPlayer? = attachedExo) {
        fadeJob?.cancel()
        fadeJob = null
        isFadingOut = false
        exo?.volume = 1.0f
    }

    private fun playWithOptionalFadeIn() {
        val exo = attachedExo ?: return
        if (exo.playbackState == Player.STATE_ENDED) {
            cancelFadeAndRestoreVolume(exo)
            exo.seekTo(0L)
            exo.playWhenReady = true
            return
        }
        if (isFadingOut) {
            fadeJob?.cancel()
            isFadingOut = false
            val startVol = exo.volume.coerceIn(0.05f, 1.0f)
            val rampMs = (settings.pauseFadeDurationMs / 2).coerceIn(100, 220).toLong()
            _state.update { it.copy(isPlaying = true) }
            exo.playWhenReady = true
            fadeJob = scope.launch {
                val t0 = android.os.SystemClock.elapsedRealtime()
                while (isActive) {
                    val frac = ((android.os.SystemClock.elapsedRealtime() - t0).toFloat() / rampMs.toFloat()).coerceIn(0f, 1f)
                    exo.volume = startVol + (1.0f - startVol) * frac
                    if (frac >= 1f) break
                    delay(16L)
                }
                exo.volume = 1.0f
            }
            return
        }
        if (settings.pauseFadeEnabled) {
            fadeJob?.cancel()
            val rampMs = (settings.pauseFadeDurationMs / 2).coerceIn(100, 180).toLong()
            exo.volume = 0.05f
            exo.playWhenReady = true
            fadeJob = scope.launch {
                val t0 = android.os.SystemClock.elapsedRealtime()
                while (isActive) {
                    val frac = ((android.os.SystemClock.elapsedRealtime() - t0).toFloat() / rampMs.toFloat()).coerceIn(0f, 1f)
                    exo.volume = 0.05f + 0.95f * frac
                    if (frac >= 1f) break
                    delay(16L)
                }
                exo.volume = 1.0f
            }
        } else {
            cancelFadeAndRestoreVolume(exo)
            exo.playWhenReady = true
        }
    }

    fun togglePlayPause() {
        val exo = attachedExo
        val curItem = _state.value.currentItem
        if (exo == null || exo.playbackState == Player.STATE_IDLE || exo.mediaItemCount == 0) {
            if (curItem != null) {
                val resumeMs = _state.value.positionMs.takeIf { it >= 1_000L }
                    ?: loadCheckpointPosMs(curItem.videoId)
                loadAndStartPlayback(curItem, resumePositionOverrideMs = resumeMs)
            }
            return
        }
        if (exo.playbackState == Player.STATE_ENDED) {
            cancelFadeAndRestoreVolume(exo)
            exo.seekTo(0L)
            exo.playWhenReady = true
            return
        }
        if (exo.playWhenReady && !isFadingOut) {
            pause()
        } else {
            playWithOptionalFadeIn()
        }
    }

    fun pause() {
        val exo = attachedExo ?: return
        if (!settings.pauseFadeEnabled || !exo.isPlaying) {
            cancelFadeAndRestoreVolume(exo)
            exo.playWhenReady = false
            persistCurrentPosition()
            return
        }
        if (isFadingOut) return
        fadeJob?.cancel()
        isFadingOut = true
        _state.update { it.copy(isPlaying = false) }
        val totalMs = settings.pauseFadeDurationMs.coerceIn(200, 700).toLong()
        val startVol = exo.volume.coerceIn(0.05f, 1.0f)
        fadeJob = scope.launch {
            try {
                val t0 = android.os.SystemClock.elapsedRealtime()
                while (isActive) {
                    val elapsed = android.os.SystemClock.elapsedRealtime() - t0
                    val frac = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    val inv = 1f - frac
                    // Smooth perceptual quadratic curve down to 0
                    exo.volume = startVol * inv * inv
                    if (frac >= 1f) break
                    delay(16L)
                }
                exo.playWhenReady = false
                exo.volume = 1.0f
                isFadingOut = false
                persistCurrentPosition()
            } catch (ce: CancellationException) {
                isFadingOut = false
                throw ce
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(Long.MAX_VALUE / 2))
        resetStallWatchdog(anchorPosMs = clamped)
        attachedExo?.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        persistCheckpointNow()
    }

    fun seekBy(deltaMs: Long) {
        val cur = attachedExo?.currentPosition ?: _state.value.positionMs
        val dur = _state.value.durationMs
        val target = if (dur > 0L) (cur + deltaMs).coerceIn(0L, dur) else (cur + deltaMs).coerceAtLeast(0L)
        seekTo(target)
    }

    fun skipNext() {
        val st = _state.value
        val kind = activeQueueKind
        val q = currentBucketItems(kind)
        if (q.isEmpty()) return
        val nextIdx = currentBucketIndex(kind) + 1
        when {
            nextIdx in q.indices -> updateBucketAndPlay(kind, q, nextIdx)
            st.loopMode == LoopMode.QUEUE -> updateBucketAndPlay(kind, q, 0)
            kind == QueueKind.MEDIA_QUEUE && !st.isLocalMedia && settings.autoplayRelated && st.relatedItems.isNotEmpty() -> {
                val playedIds = q.map { it.videoId }.toSet()
                val nextRel = st.relatedItems.firstOrNull { it.videoId !in playedIds }
                    ?: st.relatedItems.first()
                // Autoplay appends chronologically at the END of the media queue
                val mutableQ = q.toMutableList()
                mutableQ.add(nextRel)
                if (mutableQ.size > MAX_QUEUE_SIZE) mutableQ.removeAt(0)
                updateBucketAndPlay(QueueKind.MEDIA_QUEUE, mutableQ, mutableQ.lastIndex)
            }
        }
    }

    fun skipPrevious() {
        val curPos = attachedExo?.currentPosition ?: _state.value.positionMs
        if (curPos > 4_000L) {
            seekTo(0L)
            return
        }
        val st = _state.value
        val kind = activeQueueKind
        val q = currentBucketItems(kind)
        if (q.isEmpty()) return
        val prevIdx = currentBucketIndex(kind) - 1
        when {
            prevIdx in q.indices -> updateBucketAndPlay(kind, q, prevIdx)
            st.loopMode == LoopMode.QUEUE -> updateBucketAndPlay(kind, q, q.lastIndex)
            else -> seekTo(0L)
        }
    }

    fun toggleAudioOnly() {
        setAudioOnly(!_state.value.audioOnly)
    }

    fun setAudioOnly(enabled: Boolean) {
        if (_state.value.isLocalAudio && !enabled) return
        if (_state.value.audioOnly == enabled) return
        videoDisableJob?.cancel()

        val bundle = _state.value.currentBundle
        val item = _state.value.currentItem
        val effectiveQuality = resolveEffectiveQuality()
        val updatedLabel = when {
            item?.isLocal == true -> if (enabled || !item.isLocalVideo) "Audio" else "Local"
            bundle != null -> formatActiveQualityLabel(effectiveQuality, bundle, audioOnlyOverride = enabled)
            else -> if (enabled) "Audio" else "Auto (${autoMaxHeight()}p)"
        }

        // Sync in-memory settings immediately so settingsFlow.collect does not trigger a duplicate track reset
        settings = settings.copy(audioOnly = enabled)
        _state.update { it.copy(audioOnly = enabled, activeQualityLabel = updatedLabel) }
        scope.launch { settingsStore.update { it.copy(audioOnly = enabled) } }

        if (enabled) {
            storyboardManager.clearCache()
            // Immediately disable TRACK_TYPE_VIDEO & cap <=360p so HD video chunks stop downloading at once
            applyAudioOnlyTrackSelection(true)
            if (bundle != null) {
                fallbackQueue = bundle.selectFallbackStreams(
                    quality = effectiveQuality,
                    maxAutoHeight = autoMaxHeight(),
                    audioOnly = true,
                ).toMutableList()
            }
        } else {
            storyboardManager.setStoryboard(bundle?.storyboard)
            if (bundle != null) {
                val q = if (effectiveQuality.equals("audio_only", true)) "auto" else effectiveQuality
                fallbackQueue = bundle.selectFallbackStreams(
                    quality = q,
                    maxAutoHeight = autoMaxHeight(),
                    audioOnly = false,
                ).toMutableList()
            }
            if (loadedWithVideoTrack) {
                // Fast resume when video track is already attached
                applyAudioOnlyTrackSelection(false)
            } else if (bundle != null && item != null) {
                // Music mode started with pure audio-only: seamlessly attach video at exact current position
                val pos = currentSafeResumePositionMs()
                val q = if (effectiveQuality.equals("audio_only", true)) "auto" else effectiveQuality
                val (vUrl, aUrl) = selectStreamsForPolicy(bundle, q, audioOnly = false)
                applyAudioOnlyTrackSelection(false)
                startExoWithStreams(item, bundle, vUrl, aUrl, startPositionMs = pos)
            } else {
                applyAudioOnlyTrackSelection(false)
            }
        }
    }

    fun setQuality(quality: String) {
        scope.launch { settingsStore.update { it.copy(preferredQuality = quality) } }
        val bundle = _state.value.currentBundle ?: return
        val item = _state.value.currentItem ?: return
        val pos = currentSafeResumePositionMs()
        val isAudioMode = _state.value.audioOnly
        val (vUrl, aUrl) = selectStreamsForPolicy(bundle, quality, audioOnly = isAudioMode)
        fallbackQueue = bundle.selectFallbackStreams(
            quality = quality,
            maxAutoHeight = autoMaxHeight(),
            audioOnly = isAudioMode || quality.equals("audio_only", ignoreCase = true),
        ).toMutableList()
        _state.update {
            it.copy(
                selectedQuality = quality,
                activeQualityLabel = formatActiveQualityLabel(quality, bundle, it.audioOnly),
            )
        }
        if (!isAudioMode) {
            startExoWithStreams(item, bundle, vUrl, aUrl, startPositionMs = pos)
        } else {
            loadedWithVideoTrack = false
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _state.update { it.copy(speed = clamped) }
        applyPlaybackSpeed(clamped)
        scope.launch { settingsStore.update { it.copy(speed = clamped) } }
    }

    fun setTemporary2xBoost(active: Boolean) {
        if (_state.value.isTemp2xBoost == active) return
        _state.update { it.copy(isTemp2xBoost = active) }
        applyPlaybackSpeed(if (active) 2.0f else settings.speed)
    }

    fun cycleLoopMode() {
        val next = _state.value.loopMode.next()
        _state.update { it.copy(loopMode = next) }
        scope.launch { settingsStore.update { it.copy(loopMode = next) } }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingSec = 0) }
            attachedExo?.volume = 1.0f
            return
        }
        val mins = option.durationMinutes
        if (option == SleepTimerOption.END_OF_TRACK || mins == null || mins < 0) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.END_OF_TRACK, sleepTimerRemainingSec = -1) }
            return
        }
        val totalSec = mins * 60
        _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingSec = totalSec) }
        sleepTimerJob = scope.launch {
            var remaining = totalSec
            while (isActive && remaining > 0) {
                delay(1_000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
                // Gentle 5-second audio fade-out before pausing
                if (remaining in 1..5) {
                    attachedExo?.volume = remaining / 5f
                }
            }
            if (isActive) {
                attachedExo?.playWhenReady = false
                attachedExo?.volume = 1.0f
                _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingSec = 0) }
            }
        }
    }

    fun undoLastSponsorSkip() {
        val notice = _state.value.skippedNotice ?: return
        seekTo(notice.returnPositionMs)
        _state.update { it.copy(skippedNotice = null) }
    }

    fun setLoudnessBoost(millibels: Int) {
        val clamped = millibels.coerceIn(0, 1500)
        applyLoudnessBoost(clamped)
        scope.launch { settingsStore.update { it.copy(loudnessBoostMb = clamped) } }
    }

    /** Zero-latency DSP preview while dragging EQ bars or bass slider (no disk I/O). */
    fun previewEqualizerLive(enabled: Boolean, bandsDb: List<Int>, bassBoost: Int) {
        PlaybackBridge.applyEqualizerLive(enabled = enabled, bandsDb = bandsDb, bassBoost = bassBoost)
    }

    /** Persists and applies an updated EqualizerConfig immediately. */
    fun commitEqualizer(config: EqualizerConfig) {
        val clean = config.normalized()
        settings = settings.copy(equalizer = clean)
        PlaybackBridge.applyEqualizer(clean)
        _state.update {
            it.copy(
                equalizerEnabled = clean.enabled,
                equalizerProfileName = clean.activeDisplayName,
            )
        }
        scope.launch { settingsStore.update { it.copy(equalizer = clean) } }
    }

    fun selectEqualizerProfile(profileId: String) {
        val next = settings.equalizer.selectProfile(profileId)
        commitEqualizer(next)
    }

    fun disableEqualizer() {
        val next = settings.equalizer.copy(enabled = false)
        commitEqualizer(next)
    }

    fun toggleEqualizer(enabled: Boolean) {
        val next = settings.equalizer.copy(enabled = enabled)
        commitEqualizer(next)
    }

    fun retryCurrent() {
        val item = _state.value.currentItem ?: return
        val resumePos = currentSafeResumePositionMs()
        if (!item.isLocal) {
            streamResolver.invalidate(item.videoId)
        }
        loadAndStartPlayback(item, forceRefresh = true, resumePositionOverrideMs = resumePos)
    }

    fun onTrimMemory() {
        storyboardManager.clearCache()
    }

    // --- Internals ---

    private fun handleTrackEnded() {
        // Sleep timer "End of Track"
        if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingSec = 0) }
            return
        }
        when (_state.value.loopMode) {
            LoopMode.ONE -> {
                attachedExo?.seekTo(0L)
                attachedExo?.playWhenReady = true
            }
            LoopMode.QUEUE, LoopMode.OFF -> {
                if (_state.value.hasNext || (!_state.value.isLocalMedia && settings.autoplayRelated && _state.value.relatedItems.isNotEmpty())) {
                    skipNext()
                }
            }
        }
    }

    private fun applyAudioOnlyTrackSelection(audioOnly: Boolean) {
        val exo = attachedExo ?: return
        val curParams = exo.trackSelectionParameters
        val currentlyDisabled = curParams.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO)
        val currentlyCapped = curParams.maxVideoHeight == StreamBundle.MUSIC_FALLBACK_MAX_HEIGHT
        if (currentlyDisabled == audioOnly && currentlyCapped == audioOnly) return
        val builder = curParams.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
        if (audioOnly) {
            // Ensure adaptive HLS or muxed fallback can NEVER auto-upgrade above 360p in Music mode
            builder.setMaxVideoSize(640, StreamBundle.MUSIC_FALLBACK_MAX_HEIGHT)
        } else {
            builder.clearVideoSizeConstraints()
        }
        exo.trackSelectionParameters = builder.build()
    }

    private fun applyPlaybackSpeed(speed: Float) {
        attachedExo?.playbackParameters = PlaybackParameters(speed.coerceIn(0.5f, 2.0f))
    }

    private fun applyLoudnessBoost(millibels: Int) {
        val sessionId = attachedExo?.audioSessionId ?: return
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return
        runCatching {
            if (millibels <= 0) {
                loudnessEnhancer?.enabled = false
                loudnessEnhancer?.release()
                loudnessEnhancer = null
            } else {
                val enhancer = loudnessEnhancer ?: LoudnessEnhancer(sessionId).also { loudnessEnhancer = it }
                enhancer.setTargetGain(millibels)
                enhancer.enabled = true
            }
        }
    }

    private fun resolveEffectiveQuality(): String {
        if (settings.dataSaverEnabled && isOnMeteredNetwork()) {
            return settings.mobileDataQuality
        }
        return settings.preferredQuality
    }

    private fun computeDisplayMaxHeight(): Int {
        val (w, h) = runCatching {
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = wm.maximumWindowMetrics.bounds
                b.width() to b.height()
            } else if (wm != null) {
                val dm = DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                dm.widthPixels to dm.heightPixels
            } else {
                val dm = appContext.resources.displayMetrics
                dm.widthPixels to dm.heightPixels
            }
        }.getOrElse {
            val dm = appContext.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
        val shortSide = minOf(w, h)
        // Strictly cap Auto to what the physical display panel can render (never waste bandwidth/CPU on 2K/4K on 720p/1080p screens)
        return when {
            shortSide <= 480 -> 480
            shortSide <= 720 -> 720
            shortSide <= 1080 -> 1080
            shortSide <= 1440 -> 1440
            else -> 2160
        }
    }

    private fun autoMaxHeight(): Int = _state.value.displayMaxHeight

    private fun selectStreamsForPolicy(
        bundle: StreamBundle,
        quality: String,
        audioOnly: Boolean = _state.value.audioOnly,
    ): Pair<String?, String?> {
        if (audioOnly || quality.equals("audio_only", ignoreCase = true)) {
            if (quality.equals("audio_only", ignoreCase = true) && !_state.value.audioOnly) {
                _state.update { it.copy(audioOnly = true) }
            }
            // In Music mode, stream pure audio-only (or strictly <=360p/240p if only muxed exists)
            // so Auto video quality changes never stall or degrade Music mode.
            return bundle.selectMusicModeStreams(maxFallbackVideoHeight = StreamBundle.MUSIC_FALLBACK_MAX_HEIGHT)
        }
        return bundle.selectStreams(quality = quality, preferHls = false, maxAutoHeight = autoMaxHeight())
    }

    private fun formatActiveQualityLabel(
        quality: String,
        bundle: StreamBundle,
        audioOnlyOverride: Boolean = _state.value.audioOnly,
    ): String {
        if (audioOnlyOverride || quality == "audio_only") return "Audio"
        if (quality.equals("auto", ignoreCase = true)) {
            val maxH = autoMaxHeight()
            val topAuto = bundle.availableHeights().firstOrNull { it <= maxH } ?: bundle.availableHeights().firstOrNull()
            return if (topAuto != null) "Auto (${topAuto}p)" else "Auto"
        }
        return "${quality.filter(Char::isDigit)}p"
    }

    private fun isOnMeteredNetwork(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } else {
            cm.isActiveNetworkMetered
        }
    }

    private fun loadCheckpointPosMs(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        val savedVid = checkpointPrefs.getString(KEY_CHECKPOINT_VID, null)
        if (savedVid != videoId) return 0L
        return checkpointPrefs.getLong(KEY_CHECKPOINT_POS_MS, 0L).coerceAtLeast(0L)
    }

    fun persistCheckpointNow() {
        val vid = _state.value.currentItem?.videoId ?: return
        val exo = attachedExo
        val posMs = if (exo != null && exo.mediaItemCount > 0 && exo.playbackState != Player.STATE_IDLE) {
            exo.currentPosition.coerceAtLeast(0L)
        } else {
            _state.value.positionMs.coerceAtLeast(0L)
        }
        if (posMs >= 1_000L) {
            checkpointPrefs.edit()
                .putString(KEY_CHECKPOINT_VID, vid)
                .putLong(KEY_CHECKPOINT_POS_MS, posMs)
                .putLong(KEY_CHECKPOINT_AT_MS, System.currentTimeMillis())
                .apply()
            scope.launch { libraryRepo.updateHistoryPosition(vid, posMs / 1000.0) }
        }
    }

    private fun persistCurrentPosition() {
        persistCheckpointNow()
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val exo = attachedExo
                if (exo != null &&
                    _state.value.hasActiveMedia &&
                    exo.mediaItemCount > 0 &&
                    exo.playbackState != Player.STATE_IDLE
                ) {
                    val rawPos = exo.currentPosition.coerceAtLeast(0L)
                    // Never clobber known mid-track position with a transient 0ms while re-buffering/recovering
                    val pos = if (rawPos == 0L &&
                        exo.playbackState == Player.STATE_BUFFERING &&
                        _state.value.positionMs >= 2_000L
                    ) {
                        _state.value.positionMs
                    } else {
                        rawPos
                    }
                    val dur = exo.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.durationMs
                    val rawBuf = exo.bufferedPosition
                    val buf = if (rawBuf == C.TIME_END_OF_SOURCE) dur else rawBuf.coerceAtLeast(0L)
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            bufferedPositionMs = buf,
                        )
                    }

                    // Stall & codec-freeze watchdog (always resumes at exact mid-track position, never 0:00)
                    val elapsedNow = SystemClock.elapsedRealtime()
                    val stNow = _state.value
                    val canWatchStall = exo.playWhenReady &&
                        !stNow.isResolving &&
                        stNow.errorMessage == null &&
                        !isFadingOut
                    if (canWatchStall) {
                        val deltaPos = pos - lastWatchdogPosMs
                        val posJumpedBack = lastWatchdogPosMs >= 0L && deltaPos < -500L
                        val posAdvanced = lastWatchdogPosMs >= 0L && deltaPos >= 100L
                        if (posJumpedBack) {
                            lastWatchdogPosMs = pos
                            healthyAnchorPosMs = pos
                            frozenReadySinceMs = 0L
                            bufferingStartedAtMs = 0L
                            watchdogNudged = false
                        } else if (posAdvanced) {
                            lastWatchdogPosMs = pos
                            frozenReadySinceMs = 0L
                            bufferingStartedAtMs = 0L
                            watchdogNudged = false
                            if (pos - healthyAnchorPosMs >= HEALTHY_PLAYBACK_RESET_MS) {
                                localRecoveryAttempts = 0
                                stallRecoveryAttempts = 0
                                healthyAnchorPosMs = pos
                            }
                        } else if (lastWatchdogPosMs < 0L) {
                            lastWatchdogPosMs = pos
                            healthyAnchorPosMs = pos
                        }

                        when (exo.playbackState) {
                            Player.STATE_BUFFERING -> {
                                frozenReadySinceMs = 0L
                                if (bufferingStartedAtMs == 0L) {
                                    bufferingStartedAtMs = elapsedNow
                                } else {
                                    val limitMs = if (stNow.isLocalMedia) LOCAL_BUFFER_STALL_MS else ONLINE_BUFFER_STALL_MS
                                    if (elapsedNow - bufferingStartedAtMs >= limitMs) {
                                        recoverFromPlaybackStall(reason = "buffering_${elapsedNow - bufferingStartedAtMs}ms")
                                    }
                                }
                            }
                            Player.STATE_READY -> {
                                bufferingStartedAtMs = 0L
                                val nearEnd = dur > 0L && pos >= (dur - 1_500L)
                                if (!posAdvanced && !posJumpedBack && !nearEnd) {
                                    if (frozenReadySinceMs == 0L) {
                                        frozenReadySinceMs = elapsedNow
                                    } else if (elapsedNow - frozenReadySinceMs >= FROZEN_READY_STALL_MS) {
                                        if (!watchdogNudged) {
                                            // First gently nudge stalled MediaCodec / AudioTrack at exact pos
                                            watchdogNudged = true
                                            frozenReadySinceMs = elapsedNow
                                            Log.w("HyprPlayback", "Frozen STATE_READY at ${pos}ms (local=${stNow.isLocalMedia}); nudging decoder")
                                            exo.seekTo(pos)
                                        } else {
                                            recoverFromPlaybackStall(reason = "ready_freeze_${elapsedNow - frozenReadySinceMs}ms")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        bufferingStartedAtMs = 0L
                        frozenReadySinceMs = 0L
                        lastWatchdogPosMs = pos
                        watchdogNudged = false
                    }

                    // SponsorBlock auto-skip
                    if (settings.sponsorBlockEnabled && exo.isPlaying) {
                        val posSec = pos / 1000.0
                        val hit = _state.value.sponsorSegments.firstOrNull { seg ->
                            seg.uuid !in skippedSegmentUuids &&
                                posSec >= seg.startTimeSec &&
                                posSec < seg.endTimeSec - 0.5
                        }
                        if (hit != null) {
                            skippedSegmentUuids.add(hit.uuid)
                            val targetMs = (hit.endTimeSec * 1000.0).toLong()
                            exo.seekTo(targetMs)
                            showSkippedNotice(SkippedSegmentNotice(hit, pos))
                        }
                    }

                    // Prefetch next item in queue once playback passes 70%
                    if (dur > 10_000L && pos > dur * 0.70) {
                        val st = _state.value
                        val curId = st.currentItem?.videoId
                        if (curId != null && prefetchedNextForVideoId != curId) {
                            prefetchedNextForVideoId = curId
                            val nextItem = st.queue.getOrNull(st.currentIndex + 1)
                            if (nextItem != null && !nextItem.isLocal && nextItem.videoId.length == 11) {
                                streamResolver.prefetch(nextItem.videoId)
                            }
                        }
                    }

                    // Periodic position checkpoint every 5s so even sudden OS kills retain exact position
                    val now = System.currentTimeMillis()
                    if (exo.isPlaying && (now - lastSavedHistoryMs) >= 5_000L) {
                        lastSavedHistoryMs = now
                        persistCurrentPosition()
                    }
                }
                delay(500L)
            }
        }
    }

    private fun showSkippedNotice(notice: SkippedSegmentNotice) {
        noticeDismissJob?.cancel()
        _state.update { it.copy(skippedNotice = notice) }
        noticeDismissJob = scope.launch {
            delay(4_500L)
            _state.update { it.copy(skippedNotice = null) }
        }
    }

    companion object {
        internal fun computeSafeResumePositionMs(
            exoPositionMs: Long?,
            statePositionMs: Long,
            durationMs: Long,
        ): Long {
            val exoPos = exoPositionMs?.takeIf { it > 1_000L } ?: 0L
            val statePos = statePositionMs.coerceAtLeast(0L)
            val best = maxOf(exoPos, statePos)
            return if (durationMs > 5_000L) {
                best.coerceIn(0L, (durationMs - 1_500L).coerceAtLeast(0L))
            } else {
                best
            }
        }

        private const val MAX_QUEUE_SIZE = 500
        private const val MAX_LOCAL_RECOVERY_ATTEMPTS = 2
        private const val MAX_STALL_RECOVERY_ATTEMPTS = 2
        private const val LOCAL_BUFFER_STALL_MS = 7_000L
        private const val ONLINE_BUFFER_STALL_MS = 16_000L
        private const val FROZEN_READY_STALL_MS = 6_000L
        private const val HEALTHY_PLAYBACK_RESET_MS = 10_000L
        private const val CHECKPOINT_PREFS = "hyprtube_playback_checkpoint"
        private const val KEY_CHECKPOINT_VID = "vid"
        private const val KEY_CHECKPOINT_POS_MS = "pos_ms"
        private const val KEY_CHECKPOINT_AT_MS = "saved_at"
    }
}
