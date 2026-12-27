package dev.jon.hyprtube.player

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.model.EqualizerConfig
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.jon.hyprtube.MainActivity
import dev.jon.hyprtube.R

/**
 * Foreground Media3 MediaSessionService handling background playback, lockscreen controls,
 * Bluetooth AVRCP / headphone disconnect, Samsung One UI Media Output, safe buffered-percentage
 * clamping (prevents upstream Media3 Long.MIN_VALUE Ints.checkedCast crash), and a direct
 * Close (X) button right inside the Android media notification.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    private val serviceHandler = Handler(Looper.getMainLooper())
    private var keepPausedForeground: Boolean = false
    private var closedByUser: Boolean = false

    private val releasePausedForegroundRunnable = Runnable {
        keepPausedForeground = false
        mediaSession?.let { session ->
            runCatching { super.onUpdateNotification(session, false) }
        }
    }

    private fun schedulePausedForegroundGrace() {
        keepPausedForeground = true
        serviceHandler.removeCallbacks(releasePausedForegroundRunnable)
        serviceHandler.postDelayed(releasePausedForegroundRunnable, PAUSE_FOREGROUND_GRACE_MS)
        mediaSession?.let { session ->
            runCatching { onUpdateNotification(session, true) }
        }
    }

    private fun cancelPausedForegroundGrace() {
        keepPausedForeground = false
        serviceHandler.removeCallbacks(releasePausedForegroundRunnable)
    }

    private val closeSessionCommand = SessionCommand(ACTION_CLOSE_PLAYER, Bundle.EMPTY)

    private val closeCommandButton: CommandButton by lazy {
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_close)
            .setDisplayName("Cerrar")
            .setSessionCommand(closeSessionCommand)
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build()
    }

    override fun onCreate() {
        super.onCreate()

        // Enable decoder fallback so Samsung Exynos / Unisoc / older MediaCodec profiles never crash,
        // and inject our zero-allocation 10-band Graphic EQ + Bass Boost DSP processor into ExoPlayer's AudioSink.
        val eqProcessor = PlaybackBridge.equalizerProcessor
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(eqProcessor))
                    .build()
            }
        }.setEnableDecoderFallback(true)

        // Time-prioritized buffer prevents starvation on both high-bitrate offline MP4s and flaky online
        // streams, with 2.5s rebuffer cushion to eliminate rapid stall/rebuffer ping-pong loops.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500,
            )
            .setTargetBufferBytes(24 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(/* backBufferDurationMs = */ 5_000, /* retainBackBufferFromKeyframe = */ false)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        // Lightweight warning-only telemetry for diagnosing codec/buffer/load anomalies via ADB logcat
        exo.addAnalyticsListener(object : AnalyticsListener {
            override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
                Log.w("HyprPlayback", "onPlayerError pos=${eventTime.eventPlaybackPositionMs}ms code=${error.errorCodeName}", error)
            }

            override fun onVideoCodecError(eventTime: AnalyticsListener.EventTime, videoCodecError: Exception) {
                Log.w("HyprPlayback", "onVideoCodecError pos=${eventTime.eventPlaybackPositionMs}ms", videoCodecError)
            }

            override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
                Log.w("HyprPlayback", "onAudioCodecError pos=${eventTime.eventPlaybackPositionMs}ms", audioCodecError)
            }

            override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
                Log.w("HyprPlayback", "onAudioSinkError pos=${eventTime.eventPlaybackPositionMs}ms", audioSinkError)
            }

            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: LoadEventInfo,
                mediaLoadData: MediaLoadData,
                error: IOException,
                wasCanceled: Boolean,
            ) {
                if (!wasCanceled) {
                    Log.w("HyprPlayback", "onLoadError pos=${eventTime.eventPlaybackPositionMs}ms trackType=${mediaLoadData.trackType} msg=${error.message}")
                }
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                if (droppedFrames >= 20) {
                    Log.w("HyprPlayback", "droppedVideoFrames=$droppedFrames elapsedMs=$elapsedMs pos=${eventTime.eventPlaybackPositionMs}ms")
                }
            }
        })
        if (BuildConfig.DEBUG) {
            exo.addAnalyticsListener(object : AnalyticsListener {
                override fun onVideoDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    Log.d("HyprVideoPerf", "decoder=$decoderName initMs=$initializationDurationMs")
                }

                override fun onVideoInputFormatChanged(
                    eventTime: AnalyticsListener.EventTime,
                    format: Format,
                    decoderReuseEvaluation: DecoderReuseEvaluation?,
                ) {
                    Log.d("HyprVideoPerf", "format=${format.width}x${format.height} fps=${format.frameRate} mime=${format.sampleMimeType} codecs=${format.codecs}")
                }

                override fun onDroppedVideoFrames(
                    eventTime: AnalyticsListener.EventTime,
                    droppedFrames: Int,
                    elapsedMs: Long,
                ) {
                    Log.w("HyprVideoPerf", "DROPPED frames=$droppedFrames elapsedMs=$elapsedMs")
                }

                override fun onVideoFrameProcessingOffset(
                    eventTime: AnalyticsListener.EventTime,
                    totalProcessingOffsetUs: Long,
                    frameCount: Int,
                ) {
                    if (frameCount > 0) {
                        val avgMs = (totalProcessingOffsetUs / frameCount) / 1000.0
                        Log.d("HyprVideoPerf", "renderedFrames=$frameCount avgOffsetMs=$avgMs")
                    }
                }
            })
        }
        player = exo
        exo.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) {
                    closedByUser = false
                    cancelPausedForegroundGrace()
                } else if (!closedByUser &&
                    exo.mediaItemCount > 0 &&
                    exo.playbackState != Player.STATE_IDLE &&
                    exo.playbackState != Player.STATE_ENDED
                ) {
                    // Keep media notification alive in foreground for up to 15 minutes when paused
                    // so aggressive OEM killers (XOS / MIUI / One UI) don't kill the session on app switch.
                    schedulePausedForegroundGrace()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_IDLE, Player.STATE_ENDED -> cancelPausedForegroundGrace()
                    Player.STATE_READY, Player.STATE_BUFFERING -> {
                        if (!closedByUser && !exo.playWhenReady && exo.mediaItemCount > 0) {
                            schedulePausedForegroundGrace()
                        } else if (exo.playWhenReady) {
                            closedByUser = false
                            cancelPausedForegroundGrace()
                        }
                    }
                }
            }
        })

        fun isBlockedBluetoothRequest(): Boolean {
            if (!PlaybackBridge.ignoreBluetoothButtons) return false
            val pkg = mediaSession?.controllerForCurrentRequest?.packageName.orEmpty()
            return pkg.contains("bluetooth", ignoreCase = true)
        }

        val forwardingPlayer = object : ForwardingPlayer(exo) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ->
                        PlaybackBridge.onHasNext?.invoke() ?: true
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                        PlaybackBridge.onHasPrevious?.invoke() ?: true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean = PlaybackBridge.onHasNext?.invoke() ?: true
            override fun hasPreviousMediaItem(): Boolean = PlaybackBridge.onHasPrevious?.invoke() ?: true

            override fun seekToNext() {
                if (isBlockedBluetoothRequest()) return
                PlaybackBridge.onSkipNext?.invoke()
            }

            override fun seekToNextMediaItem() {
                if (isBlockedBluetoothRequest()) return
                PlaybackBridge.onSkipNext?.invoke()
            }

            override fun seekToPrevious() {
                if (isBlockedBluetoothRequest()) return
                if (exo.currentPosition > 4_000L) {
                    exo.seekTo(0L)
                } else {
                    PlaybackBridge.onSkipPrevious?.invoke()
                }
            }

            override fun seekToPreviousMediaItem() {
                if (isBlockedBluetoothRequest()) return
                PlaybackBridge.onSkipPrevious?.invoke()
            }

            override fun pause() {
                if (isBlockedBluetoothRequest()) return
                val handled = PlaybackBridge.onPauseRequested?.invoke() ?: false
                if (!handled) super.pause()
            }

            override fun play() {
                if (isBlockedBluetoothRequest()) return
                val handled = PlaybackBridge.onPlayRequested?.invoke() ?: false
                if (!handled) super.play()
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (isBlockedBluetoothRequest()) return
                if (!playWhenReady) {
                    val handled = PlaybackBridge.onPauseRequested?.invoke() ?: false
                    if (handled) return
                } else {
                    val handled = PlaybackBridge.onPlayRequested?.invoke() ?: false
                    if (handled) return
                }
                super.setPlayWhenReady(playWhenReady)
            }

            // Guard against Media3 1.8.0 upstream bug where MergingMediaSource can report
            // C.TIME_END_OF_SOURCE (Long.MIN_VALUE) as bufferedPosition, causing BasePlayer.getBufferedPercentage()
            // -> Util.percentInt -> Ints.checkedCast(Long) to throw IllegalArgumentException on main thread!
            override fun getDuration(): Long {
                val d = super.getDuration()
                return if (d == C.TIME_UNSET || d == C.TIME_END_OF_SOURCE || d < 0L) C.TIME_UNSET else d
            }

            override fun getBufferedPosition(): Long {
                val b = super.getBufferedPosition()
                if (b == C.TIME_END_OF_SOURCE) {
                    val d = getDuration()
                    return if (d != C.TIME_UNSET) d else super.getCurrentPosition().coerceAtLeast(0L)
                }
                if (b == C.TIME_UNSET || b < 0L) return super.getCurrentPosition().coerceAtLeast(0L)
                return b
            }

            override fun getTotalBufferedDuration(): Long {
                val total = super.getTotalBufferedDuration()
                return if (total < 0L || total == C.TIME_END_OF_SOURCE || total == C.TIME_UNSET) 0L else total
            }

            override fun getBufferedPercentage(): Int {
                val dur = getDuration()
                if (dur == C.TIME_UNSET || dur <= 0L) return 0
                val buf = getBufferedPosition().coerceIn(0L, dur)
                return ((buf.toDouble() / dur.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            }
        }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            100,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(MEDIA_CHANNEL_ID)
            .setNotificationId(MEDIA_NOTIFICATION_ID)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_launcher_monochrome)
        setMediaNotificationProvider(notificationProvider)

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val defaultResult = super.onConnect(session, controller)
                val sessionCommands = defaultResult.availableSessionCommands.buildUpon()
                    .add(closeSessionCommand)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(defaultResult.availablePlayerCommands)
                    .setMediaButtonPreferences(listOf(closeCommandButton))
                    .build()
            }

            override fun onMediaButtonEvent(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                intent: Intent,
            ): Boolean {
                if (PlaybackBridge.ignoreBluetoothButtons) {
                    @Suppress("DEPRECATION")
                    val keyEvent: KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    } else {
                        intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                    }
                    if (keyEvent == null || PlaybackBridge.isBlockedHeadsetKeyCode(keyEvent.keyCode)) {
                        // Silently consume Bluetooth/headset AVRCP button event so accidental touches don't pause/skip
                        return true
                    }
                }
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == ACTION_CLOSE_PLAYER) {
                    closePlaybackAndService()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(pendingIntent)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(listOf(closeCommandButton))
            .build()

        PlaybackBridge.attachPlayer(exo)
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val p = player
        val keepPaused = !closedByUser &&
            keepPausedForeground &&
            p != null &&
            p.mediaItemCount > 0 &&
            p.playbackState != Player.STATE_IDLE &&
            p.playbackState != Player.STATE_ENDED
        super.onUpdateNotification(session, startInForegroundRequired || keepPaused)
    }

    private fun closePlaybackAndService() {
        closedByUser = true
        cancelPausedForegroundGrace()
        PlaybackBridge.onCloseRequested?.invoke()
        player?.let { exo ->
            runCatching {
                exo.playWhenReady = false
                exo.stop()
                exo.clearMediaItems()
            }
        }
        runCatching {
            @Suppress("DEPRECATION")
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(MEDIA_NOTIFICATION_ID)
        }
        stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        // Keep service & notification alive while actively playing OR during the 15-minute paused grace window
        val hasActiveOrGracePaused = p != null &&
            p.mediaItemCount > 0 &&
            p.playbackState != Player.STATE_IDLE &&
            p.playbackState != Player.STATE_ENDED &&
            (p.playWhenReady || keepPausedForeground)
        if (!hasActiveOrGracePaused) {
            closePlaybackAndService()
        }
    }

    override fun onDestroy() {
        serviceHandler.removeCallbacksAndMessages(null)
        PlaybackBridge.detachPlayer(player)
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }

    companion object {
        const val MEDIA_CHANNEL_ID = "hyprtube_media_playback"
        const val MEDIA_NOTIFICATION_ID = 1001
        const val EXTRA_OPEN_PLAYER = "hyprtube_open_player"
        const val ACTION_CLOSE_PLAYER = "dev.jon.hyprtube.ACTION_CLOSE_PLAYER"
        private const val PAUSE_FOREGROUND_GRACE_MS = 15L * 60L * 1000L
    }
}

/**
 * Process-local bridge connecting PlaybackService's ExoPlayer to PlayerController cleanly.
 */
object PlaybackBridge {
    @Volatile
    var activePlayer: ExoPlayer? = null
        private set

    @Volatile
    var onPlayerAttached: ((ExoPlayer) -> Unit)? = null

    @Volatile
    var onSkipNext: (() -> Unit)? = null

    @Volatile
    var onSkipPrevious: (() -> Unit)? = null

    @Volatile
    var onHasNext: (() -> Boolean)? = null

    @Volatile
    var onHasPrevious: (() -> Boolean)? = null

    @Volatile
    var onCloseRequested: (() -> Unit)? = null

    @Volatile
    var onPauseRequested: (() -> Boolean)? = null

    @Volatile
    var onPlayRequested: (() -> Boolean)? = null

    @Volatile
    var ignoreBluetoothButtons: Boolean = false

    val equalizerProcessor: HyprEqualizerAudioProcessor = HyprEqualizerAudioProcessor()

    fun applyEqualizer(config: EqualizerConfig) {
        equalizerProcessor.updateParameters(config)
    }

    fun applyEqualizerLive(enabled: Boolean, bandsDb: List<Int>, bassBoost: Int) {
        equalizerProcessor.updateParameters(enabled = enabled, bandsDb = bandsDb, bassBoost = bassBoost)
    }

    fun isBlockedHeadsetKeyCode(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_HEADSETHOOK -> true
        else -> false
    }

    fun attachPlayer(player: ExoPlayer) {
        activePlayer = player
        onPlayerAttached?.invoke(player)
    }

    fun detachPlayer(player: ExoPlayer?) {
        if (activePlayer === player) {
            activePlayer = null
        }
    }
}
