package dev.jon.hyprtube.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jon.hyprtube.AppContainer
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.extractor.SpotifyPlaylistFetcher
import dev.jon.hyprtube.extractor.YouTubeTrackMatcher
import dev.jon.hyprtube.local.LocalArtworkHelper
import dev.jon.hyprtube.local.LocalMediaScanner
import dev.jon.hyprtube.local.LocalMediaState
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.DownloadTask
import dev.jon.hyprtube.model.LocalFolderInfo
import dev.jon.hyprtube.model.LocalPlaylist
import dev.jon.hyprtube.model.OnlinePlaylist
import dev.jon.hyprtube.model.OnlinePlaylistTrack
import dev.jon.hyprtube.model.PlaylistDestination
import dev.jon.hyprtube.model.PlaylistImportJob
import dev.jon.hyprtube.model.PlaylistImportTrack
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.StorageStats
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.AudioFxSheet
import dev.jon.hyprtube.ui.components.ChaptersSheet
import dev.jon.hyprtube.ui.components.DownloadOptionsSheet
import dev.jon.hyprtube.ui.components.HyprAdaptiveOptionPanel
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.HyprMiniPlayerView
import dev.jon.hyprtube.ui.components.HyprProgressBar
import dev.jon.hyprtube.ui.components.HyprUpdateBanner
import dev.jon.hyprtube.ui.components.OpenSourceLicensesSheet
import dev.jon.hyprtube.ui.components.SimpleOptionSheet
import dev.jon.hyprtube.ui.components.SleepTimerSheet
import dev.jon.hyprtube.ui.downloads.DownloadsScreen
import dev.jon.hyprtube.ui.library.LibraryScreen
import dev.jon.hyprtube.ui.offline.AddTracksToPlaylistSheet
import dev.jon.hyprtube.ui.offline.ConvertOfflineToOnlineSheet
import dev.jon.hyprtube.ui.offline.ConvertOnlineToOfflineSheet
import dev.jon.hyprtube.ui.offline.FolderScannerSheet
import dev.jon.hyprtube.ui.offline.HyprInlineTextField
import dev.jon.hyprtube.ui.offline.ImportPlaylistSheet
import dev.jon.hyprtube.ui.offline.LocalSortSheet
import dev.jon.hyprtube.ui.offline.ManualMatchPickerSheet
import dev.jon.hyprtube.ui.offline.OfflineScreen
import dev.jon.hyprtube.ui.offline.PendingTrackSheet
import dev.jon.hyprtube.ui.offline.RenamePlaylistSheet
import dev.jon.hyprtube.ui.offline.SaveToPlaylistSheet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import dev.jon.hyprtube.player.ShuffleActionResult
import dev.jon.hyprtube.ui.player.PipVideoOnlyView
import dev.jon.hyprtube.ui.player.PlayerSheet
import dev.jon.hyprtube.ui.search.ExploreScreen
import dev.jon.hyprtube.ui.search.RecommendationFeed
import dev.jon.hyprtube.ui.settings.EqualizerSettingsScreen
import dev.jon.hyprtube.ui.settings.SettingsScreen
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.LocalHyprThemeMode
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.computeHyprLayoutMetrics
import dev.jon.hyprtube.ui.theme.hyprAppBackground
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape
import dev.jon.hyprtube.update.InstallLaunchResult
import dev.jon.hyprtube.update.UpdatePhase
import dev.jon.hyprtube.update.UpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

private data class PlaybackShellState(
    val hasActiveMedia: Boolean = false,
    val currentItemId: String? = null,
    val displayMaxHeight: Int = 1080,
    val hasChapters: Boolean = false,
    val availableHeights: List<Int> = emptyList(),
    val selectedQuality: String = "auto",
    val speed: Float = 1.0f,
    val loopMode: dev.jon.hyprtube.model.LoopMode = dev.jon.hyprtube.model.LoopMode.OFF,
    val sleepTimerOption: dev.jon.hyprtube.model.SleepTimerOption = dev.jon.hyprtube.model.SleepTimerOption.OFF,
    val sleepTimerRemainingSec: Int = 0,
    val loudnessBoostMb: Int = 0,
)

/**
 * Isolated holder for all modal/sheet overlay triggers.
 * Because `HyprTubeRoot` never reads these state properties directly in its body, opening or
 * closing any menu/sheet recomposes ONLY `RootModalOverlays` + `RootNavigationBackHandler`,
 * leaving all 5 keep-alive tabs completely untouched!
 */
@Stable
private class RootModalState {
    var downloadTarget by mutableStateOf<VideoItem?>(null)
    var showQualitySheet by mutableStateOf(false)
    var showSpeedSheet by mutableStateOf(false)
    var showSleepTimerSheet by mutableStateOf(false)
    var showAudioFxSheet by mutableStateOf(false)
    var showChaptersSheet by mutableStateOf(false)
    var showLicensesSheet by mutableStateOf(false)
    var showFolderScannerSheet by mutableStateOf(false)
    var showLocalSortSheet by mutableStateOf(false)
    var localTrackMenuTarget by mutableStateOf<Pair<VideoItem, () -> Unit>?>(null)
    var saveToPlaylistTargets by mutableStateOf<List<VideoItem>?>(null)
    var renamePlaylistTarget by mutableStateOf<LocalPlaylist?>(null)
    var renameOnlinePlaylistTarget by mutableStateOf<OnlinePlaylist?>(null)
    var addTracksPlaylistTarget by mutableStateOf<LocalPlaylist?>(null)
    var importSheetRequest by mutableStateOf<Pair<String, PlaylistDestination>?>(null)
    var convertToOfflineTarget by mutableStateOf<OnlinePlaylist?>(null)
    var convertToOnlineTarget by mutableStateOf<LocalPlaylist?>(null)
    var pendingTrackTarget by mutableStateOf<PlaylistImportTrack?>(null)
    var manualMatchImportTrack by mutableStateOf<PlaylistImportTrack?>(null)
    var manualMatchOnlineTrack by mutableStateOf<OnlinePlaylistTrack?>(null)

    fun hasOpenPanel(hasChapters: Boolean): Boolean =
        downloadTarget != null ||
            showQualitySheet ||
            showSpeedSheet ||
            showSleepTimerSheet ||
            showAudioFxSheet ||
            showLicensesSheet ||
            showFolderScannerSheet ||
            showLocalSortSheet ||
            localTrackMenuTarget != null ||
            saveToPlaylistTargets != null ||
            renamePlaylistTarget != null ||
            renameOnlinePlaylistTarget != null ||
            addTracksPlaylistTarget != null ||
            importSheetRequest != null ||
            convertToOfflineTarget != null ||
            convertToOnlineTarget != null ||
            pendingTrackTarget != null ||
            manualMatchImportTrack != null ||
            manualMatchOnlineTrack != null ||
            (showChaptersSheet && hasChapters)

    fun dismissTopPanel(): Boolean = when {
        downloadTarget != null -> { downloadTarget = null; true }
        showQualitySheet -> { showQualitySheet = false; true }
        showSpeedSheet -> { showSpeedSheet = false; true }
        showSleepTimerSheet -> { showSleepTimerSheet = false; true }
        showAudioFxSheet -> { showAudioFxSheet = false; true }
        showChaptersSheet -> { showChaptersSheet = false; true }
        showLicensesSheet -> { showLicensesSheet = false; true }
        showFolderScannerSheet -> { showFolderScannerSheet = false; true }
        showLocalSortSheet -> { showLocalSortSheet = false; true }
        localTrackMenuTarget != null -> { localTrackMenuTarget = null; true }
        saveToPlaylistTargets != null -> { saveToPlaylistTargets = null; true }
        renamePlaylistTarget != null -> { renamePlaylistTarget = null; true }
        renameOnlinePlaylistTarget != null -> { renameOnlinePlaylistTarget = null; true }
        addTracksPlaylistTarget != null -> { addTracksPlaylistTarget = null; true }
        importSheetRequest != null -> { importSheetRequest = null; true }
        convertToOfflineTarget != null -> { convertToOfflineTarget = null; true }
        convertToOnlineTarget != null -> { convertToOnlineTarget = null; true }
        pendingTrackTarget != null -> { pendingTrackTarget = null; true }
        manualMatchImportTrack != null -> { manualMatchImportTrack = null; true }
        manualMatchOnlineTrack != null -> { manualMatchOnlineTrack = null; true }
        else -> false
    }
}

@Composable
fun HyprTubeRoot(
    container: AppContainer,
    isInPipMode: Boolean,
    isFullscreen: Boolean,
    externalUrlTrigger: String?,
    openPlayerTrigger: Int,
    onExternalUrlConsumed: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRequestStoragePermissionIfNeeded: () -> Unit,
    onRequestMediaPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val localView = LocalView.current
    val imm = remember(localView) {
        localView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    }
    val scope = rememberCoroutineScope()

    // Observe ONLY non-ticking shell fields here so 500ms positionMs playback ticks NEVER recompose
    // OfflineScreen / ExploreScreen / DownloadsScreen while scrolling!
    val playbackShell by remember(container) {
        container.playerController.state
            .map { st ->
                PlaybackShellState(
                    hasActiveMedia = st.hasActiveMedia,
                    currentItemId = st.currentItem?.videoId,
                    displayMaxHeight = st.displayMaxHeight,
                    hasChapters = st.chapters.isNotEmpty(),
                    availableHeights = st.availableHeights,
                    selectedQuality = st.selectedQuality,
                    speed = st.speed,
                    loopMode = st.loopMode,
                    sleepTimerOption = st.sleepTimerOption,
                    sleepTimerRemainingSec = st.sleepTimerRemainingSec,
                    loudnessBoostMb = st.loudnessBoostMb,
                )
            }
            .distinctUntilChanged()
    }.collectAsState(initial = PlaybackShellState())
    val settings by container.settingsStore.settingsFlow.collectAsState(initial = AppSettings())
    val favorites by container.libraryRepo.favoritesFlow.collectAsState(initial = emptyList())
    val favoriteIds by container.libraryRepo.favoriteIdsFlow.collectAsState(initial = emptySet())
    val history by container.libraryRepo.historyFlow.collectAsState(initial = emptyList())
    val continueWatching by container.libraryRepo.continueWatchingFlow.collectAsState(initial = emptyList())
    val recentSearches by container.libraryRepo.recentSearchesFlow.collectAsState(initial = emptyList())
    val downloads by container.libraryRepo.downloadsFlow.collectAsState(initial = emptyList())
    val activeDownloadCount by container.libraryRepo.activeDownloadCountFlow.collectAsState(initial = 0)
    val stats by container.libraryRepo.statsFlow.collectAsState(initial = StorageStats())
    val localState by container.localMediaRepo.state.collectAsState()
    val localPlaylists by container.libraryRepo.localPlaylistsFlow.collectAsState(initial = emptyList())
    val onlinePlaylists by container.libraryRepo.onlinePlaylistsFlow.collectAsState(initial = emptyList())
    val importJobs by container.libraryRepo.playlistImportJobsFlow.collectAsState(initial = emptyList())
    val updateState by container.updateManager.state.collectAsState()

    val triggerInstallUpdate: () -> Unit = {
        when (container.updateManager.installReadyApk(context)) {
            InstallLaunchResult.LAUNCHED -> Unit
            InstallLaunchResult.NEEDS_INSTALL_PERMISSION -> {
                Toast.makeText(
                    context,
                    "Activa 'Instalar apps desconocidas' para HyprTube y vuelve atrás",
                    Toast.LENGTH_LONG,
                ).show()
            }
            InstallLaunchResult.MISSING_APK -> {
                Toast.makeText(context, "APK no encontrada; comprobando de nuevo…", Toast.LENGTH_SHORT).show()
                container.updateManager.checkNowManual()
            }
            InstallLaunchResult.ERROR -> {
                Toast.makeText(context, "No se pudo abrir el instalador de Android", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Derive Music shelf items cleanly from local music/favorites/history without extra network calls (max 10)
    val musicShelfItems = remember(favorites, history, continueWatching) {
        val flaggedMusic = (favorites + history)
            .filter { it.isMusic && !it.isPlaylist }
            .distinctBy { it.videoId }
        if (flaggedMusic.size >= 3) {
            flaggedMusic.take(10)
        } else {
            val continueIds = continueWatching.mapTo(HashSet()) { it.videoId }
            val fallback = (favorites + history)
                .filter { !it.isPlaylist }
                .sortedBy { it.videoId in continueIds }
                .distinctBy { it.videoId }
            (flaggedMusic + fallback).distinctBy { it.videoId }.take(10)
        }
    }

    val selectedNavState = rememberSaveable { mutableIntStateOf(0) }
    var isPlayerExpanded by rememberSaveable { mutableStateOf(false) }
    var showEqualizerInSettings by rememberSaveable { mutableStateOf(false) }
    var openQueueTrigger by remember { mutableIntStateOf(0) }

    // Search State
    var query by rememberSaveable { mutableStateOf("") }
    var searchMode by rememberSaveable { mutableStateOf(SearchMode.ALL) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // DB-cached tracked Recommendations state (Explore + Library Relacionados)
    var exploreRecFeed by remember { mutableStateOf(RecommendationFeed()) }
    var isLoadingExploreRecs by remember { mutableStateOf(false) }
    var libraryRecFeed by remember { mutableStateOf(RecommendationFeed()) }
    var recRefreshNonce by remember { mutableIntStateOf(0) }

    val offlineArtists = remember(localState.audioTracks) {
        localState.audioTracks
            .asSequence()
            .map { it.channel.trim() }
            .filter {
                it.isNotBlank() &&
                    !it.equals("Artista desconocido", ignoreCase = true) &&
                    !it.equals("Desconocido", ignoreCase = true)
            }
            .distinct()
            .take(6)
            .toList()
    }
    val exploreRecSignature = remember(searchMode, recentSearches, history, musicShelfItems, offlineArtists) {
        container.recommendationEngine.buildSeedSignature(
            mode = searchMode,
            recentSearches = recentSearches,
            recentHistory = history,
            musicItems = musicShelfItems,
            offlineArtists = offlineArtists,
        )
    }
    val libraryRecSignature = remember(recentSearches, history, musicShelfItems, offlineArtists) {
        container.recommendationEngine.buildSeedSignature(
            mode = SearchMode.ALL,
            recentSearches = recentSearches,
            recentHistory = history,
            musicItems = musicShelfItems,
            offlineArtists = offlineArtists,
        )
    }

    // Isolated Option Panels state holder (mutating it NEVER recomposes HyprTubeRoot or background tabs!)
    val modalState = remember { RootModalState() }
    var openOfflinePlaylistId by remember { mutableStateOf<String?>(null) }
    var openLibraryTabOverride by remember { mutableStateOf<Int?>(null) }

    fun dismissKeyboardAndFocus(onlyIfImeVisible: Boolean = false) {
        if (onlyIfImeVisible) {
            val imeVisible = androidx.core.view.ViewCompat.getRootWindowInsets(localView)
                ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
            if (!imeVisible) return
        }
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        imm?.hideSoftInputFromWindow(localView.windowToken, 0)
    }

    fun handleDirectUrlOrSearch(rawInput: String, modeOverride: SearchMode = searchMode) {
        val text = rawInput.trim()
        if (text.isEmpty()) return
        dismissKeyboardAndFocus()

        // Detect Spotify playlist or album URLs BEFORE YouTubeUrlParser (works from Explore bar & ACTION_SEND!)
        if (SpotifyPlaylistFetcher.parseSpotifyUrl(text) != null) {
            modalState.importSheetRequest = text to PlaylistDestination.ONLINE
            return
        }
        if (SpotifyPlaylistFetcher.isSpotifyUrl(text)) {
            Toast.makeText(
                context,
                "Pega un enlace de playlist o álbum de Spotify (open.spotify.com/playlist/… o /album/…)",
                Toast.LENGTH_LONG,
            ).show()
            return
        }

        val vid = YouTubeUrlParser.extractVideoId(text)
        val plId = YouTubeUrlParser.extractPlaylistId(text)

        when {
            plId != null && vid == null -> {
                container.playerController.playPlaylist(plId)
                isPlayerExpanded = true
            }
            vid != null -> {
                val item = VideoItem(
                    videoId = vid,
                    title = "Cargando video…",
                    url = "https://www.youtube.com/watch?v=$vid",
                )
                container.playerController.playItem(item)
                isPlayerExpanded = true
            }
            else -> {
                query = text
                suggestions = emptyList()
                isSearching = true
                searchError = null
                scope.launch {
                    container.libraryRepo.addRecentSearch(text, modeOverride)
                    val found = container.innerTube.search(text, modeOverride, limit = 24)
                    searchResults = found
                    isSearching = false
                    if (found.isEmpty()) {
                        searchError = "No se encontraron resultados para \"$text\"."
                    }
                }
            }
        }
    }

    // Debounced autocomplete suggestions
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2 || YouTubeUrlParser.isYouTubeUrl(q)) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(280L)
        if (searchResults.isEmpty()) {
            suggestions = container.innerTube.getSearchSuggestions(q)
        }
    }

    // Handle shared YouTube links from Intent
    LaunchedEffect(externalUrlTrigger) {
        val url = externalUrlTrigger ?: return@LaunchedEffect
        onExternalUrlConsumed()
        handleDirectUrlOrSearch(url)
    }

    LaunchedEffect(isPlayerExpanded) {
        if (isPlayerExpanded) dismissKeyboardAndFocus()
    }

    LaunchedEffect(openPlayerTrigger, playbackShell.hasActiveMedia) {
        if (openPlayerTrigger > 0 && playbackShell.hasActiveMedia) {
            isPlayerExpanded = true
        }
    }

    // Reactive DB-cached 15-item recommendations for Explore (auto-updates on new search, play, or tab switch)
    LaunchedEffect(exploreRecSignature, recRefreshNonce) {
        val force = recRefreshNonce > 0
        if (!force) {
            val cached = container.recommendationEngine.loadCachedOnly(searchMode, exploreRecSignature)
            if (cached != null && cached.items.isNotEmpty()) {
                exploreRecFeed = cached
                if (searchMode == SearchMode.ALL) {
                    libraryRecFeed = cached
                }
                isLoadingExploreRecs = false
                return@LaunchedEffect
            }
        }
        isLoadingExploreRecs = true
        val fresh = runCatching {
            container.recommendationEngine.loadRecommendations(
                mode = searchMode,
                recentSearches = recentSearches,
                recentHistory = history,
                musicItems = musicShelfItems,
                offlineArtists = offlineArtists,
                forceRefresh = force,
            )
        }.getOrNull()
        if (fresh != null) {
            exploreRecFeed = fresh
            if (searchMode == SearchMode.ALL) {
                libraryRecFeed = fresh
            }
        }
        isLoadingExploreRecs = false
    }

    // Isolated tab-change side effects so switching tabs NEVER recomposes HyprTubeRoot or any other tab!
    TabNavigationEffects(
        selectedNavState = selectedNavState,
        container = container,
        libraryRecSignature = libraryRecSignature,
        recRefreshNonce = recRefreshNonce,
        recentSearches = recentSearches,
        history = history,
        musicShelfItems = musicShelfItems,
        offlineArtists = offlineArtists,
        hasLibraryRecItems = libraryRecFeed.items.isNotEmpty(),
        localState = localState,
        onLibraryRecFeedLoaded = { libraryRecFeed = it },
    )

    // Dedicated borderless PiP video-only mode
    if (isInPipMode) {
        PipVideoOnlyView(exoPlayer = container.playerController.getExoPlayer())
        return
    }

    val hasExploreSearchData = query.isNotBlank() ||
        searchResults.isNotEmpty() ||
        suggestions.isNotEmpty() ||
        searchError != null ||
        isSearching

    RootNavigationBackHandler(
        selectedNavState = selectedNavState,
        modalState = modalState,
        hasChapters = playbackShell.hasChapters,
        isFullscreen = isFullscreen,
        isPlayerExpanded = isPlayerExpanded,
        hasExploreSearchData = hasExploreSearchData,
        showEqualizerInSettings = showEqualizerInSettings,
        onHandleBack = {
            when {
                modalState.dismissTopPanel() -> Unit
                isFullscreen -> onToggleFullscreen()
                isPlayerExpanded -> isPlayerExpanded = false
                selectedNavState.intValue == NAV_SETTINGS && showEqualizerInSettings -> {
                    showEqualizerInSettings = false
                }
                selectedNavState.intValue == NAV_EXPLORE && hasExploreSearchData -> {
                    dismissKeyboardAndFocus()
                    query = ""
                    suggestions = emptyList()
                    searchResults = emptyList()
                    searchError = null
                    isSearching = false
                }
            }
        },
    )

    fun handlePlayNext(item: VideoItem) {
        container.playerController.playNext(item) { count ->
            val msg = when {
                item.isPlaylist && count > 0 -> "Playlist añadida a continuación (+$count)"
                item.isPlaylist -> "No se pudo cargar la playlist"
                else -> "Reproducir siguiente"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun handleEnqueue(item: VideoItem) {
        container.playerController.enqueue(item) { count ->
            val targetLabel = if (item.isOfflineAudio) "Playlist actual" else "la cola"
            val msg = when {
                item.isPlaylist && count > 0 -> "Playlist añadida al final de $targetLabel (+$count)"
                item.isPlaylist -> "No se pudo cargar la playlist"
                else -> "Añadido al final de $targetLabel"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareItem(item: VideoItem) {
        val live = container.playerController.state.value
        val posSec = if (item.videoId == live.currentItem?.videoId && live.positionMs > 5000L) {
            (live.positionMs / 1000L).toInt()
        } else {
            0
        }
        val shareUrl = if (posSec > 0 && !item.isPlaylist) {
            "${item.normalizedUrl}&t=${posSec}s"
        } else {
            item.normalizedUrl
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, "${item.title}\n$shareUrl")
        }
        context.startActivity(Intent.createChooser(intent, "Compartir enlace"))
    }

    fun startDownload(item: VideoItem, mode: DownloadMode, quality: String) {
        if (!BuildConfig.ENABLE_DOWNLOADS) return
        onRequestStoragePermissionIfNeeded()
        container.downloadCoordinator.enqueueDownload(item, mode, quality)
        modalState.downloadTarget = null
        Toast.makeText(context, "Descarga iniciada (${mode.label})", Toast.LENGTH_SHORT).show()
    }

    fun playDownloadedTaskOffline(task: DownloadTask) {
        val uri = task.contentUri.trim()
        if (uri.isBlank()) {
            Toast.makeText(context, "Guardado en ${task.outputPath}", Toast.LENGTH_LONG).show()
            return
        }
        val isVideo = task.mode == DownloadMode.MP4
        val canonicalId = LocalMediaScanner.extractCanonicalMediaId(uri)
        val taskFileName = task.outputPath.substringAfterLast('/').trim().lowercase(Locale.ROOT)
        val scannedList = if (isVideo) localState.appVideos else localState.audioTracks
        val matched = scannedList.firstOrNull { item ->
            (canonicalId != null && LocalMediaScanner.extractCanonicalMediaId(item.localUri) == canonicalId) ||
                item.localUri == uri ||
                (taskFileName.isNotEmpty() && item.localPath.substringAfterLast('/').trim().lowercase(Locale.ROOT) == taskFileName)
        }
        if (matched != null) {
            container.playerController.playItem(matched, forceVideoMode = isVideo)
            isPlayerExpanded = true
            return
        }
        val stableId = canonicalId ?: (task.id.hashCode().toLong() and 0x7FFFFFFFL)
        val artUri = if (isVideo) {
            LocalArtworkHelper.buildVideoArtUri(
                mediaId = stableId,
                contentUri = uri,
                title = task.title,
            )
        } else {
            LocalArtworkHelper.buildAudioArtUri(
                mediaId = stableId,
                contentUri = uri,
                albumId = -1L,
                album = "",
                title = task.title,
            )
        }
        val localItem = VideoItem(
            videoId = when {
                canonicalId != null && isVideo -> "local_video_$canonicalId"
                canonicalId != null -> "local_audio_$canonicalId"
                else -> "local_dl_${task.id}"
            },
            title = task.title.ifBlank { "Archivo descargado" },
            channel = task.channel.ifBlank { "HyprTube" },
            thumbnailUrl = artUri,
            isMusic = !isVideo,
            url = uri,
            isLocal = true,
            isLocalVideo = isVideo,
            localUri = uri,
            localPath = task.outputPath,
            folderPath = task.outputDir,
        )
        container.playerController.playItem(localItem, forceVideoMode = isVideo)
        isPlayerExpanded = true
    }

    fun playImportTrackOffline(track: PlaylistImportTrack) {
        val uri = track.localUri.trim()
        if (uri.isBlank()) return
        val matched = localState.audioTracks.firstOrNull {
            it.videoId == track.localItemVideoId || it.localUri == uri
        }
        val item = matched ?: VideoItem(
            videoId = track.localItemVideoId.ifBlank { "dl_pl_${track.id}" },
            title = track.title,
            channel = track.artists.ifBlank { "Desconocido" },
            durationSec = track.durationSec,
            isMusic = true,
            url = uri,
            isLocal = true,
            isLocalVideo = false,
            localUri = uri,
            localPath = track.localPath,
            album = track.album,
        )
        container.playerController.playItem(item)
        isPlayerExpanded = true
    }

    fun openOfflinePlaylistSafe(list: List<VideoItem>, startIdx: Int, shuffle: Boolean, name: String, playlistId: String) {
        val playable = list.filter { it.isPlayable }
        if (playable.isEmpty()) {
            Toast.makeText(
                context,
                "Aún no hay canciones descargadas. Aparecerán en la cola conforme terminen.",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        container.playerController.openLocalPlaylist(
            items = playable,
            startIndex = startIdx,
            shuffle = shuffle,
            playlistName = name,
            playlistId = playlistId,
        )
        isPlayerExpanded = true
    }

    fun toggleFolderEnabled(folder: LocalFolderInfo, enabled: Boolean) {
        val key = folder.path.lowercase(Locale.ROOT)
        scope.launch {
            container.settingsStore.update { cur ->
                val excluded = cur.localExcludedFolders.filterNot { it.equals(key, ignoreCase = true) }.toMutableList()
                val forced = cur.localForceIncludedFolders.filterNot { it.equals(key, ignoreCase = true) }.toMutableList()
                if (enabled) {
                    if (folder.isAutoExcluded) forced.add(key)
                } else {
                    excluded.add(key)
                }
                cur.copy(
                    localExcludedFolders = excluded.sorted(),
                    localForceIncludedFolders = forced.sorted(),
                )
            }
        }
    }

    val onQueryChangeHandler: (String) -> Unit = {
        query = it
        if (it.isEmpty()) {
            searchResults = emptyList()
            searchError = null
        } else if (searchResults.isNotEmpty()) {
            searchResults = emptyList()
        }
    }
    val onSelectModeHandler: (SearchMode) -> Unit = { mode ->
        searchMode = mode
        if (query.isNotBlank()) handleDirectUrlOrSearch(query, mode)
    }
    val onClearSearchHandler: () -> Unit = {
        query = ""
        searchResults = emptyList()
        suggestions = emptyList()
        searchError = null
    }
    val onPasteUrlHandler: () -> Unit = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
        if (clip.isNotBlank()) {
            query = clip
            handleDirectUrlOrSearch(clip)
        } else {
            Toast.makeText(context, "Portapapeles vacío", Toast.LENGTH_SHORT).show()
        }
    }

    val observeImportTracksStable: (String) -> Flow<List<PlaylistImportTrack>> = remember(container) {
        { plId -> container.libraryRepo.observeImportTracks(plId) }
    }

    val themeMode = LocalHyprThemeMode.current
    val isAkira = isAkiraTheme()
    val isVoid = isVoidTheme()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .hyprAppBackground(themeMode),
    ) {
        val layoutMetrics = remember(maxWidth, maxHeight) {
            computeHyprLayoutMetrics(maxWidth, maxHeight)
        }
        val isWide = layoutMetrics.useNavRail

        val navItems = remember(isVoid, isAkira, isWide, activeDownloadCount, updateState.phase) {
            buildList {
                add(
                    NavDest(
                        id = NAV_EXPLORE,
                        label = when {
                            isVoid -> "Explorar"
                            isAkira && isWide -> "Expl"
                            else -> "Explorar"
                        },
                        icon = when {
                            isVoid -> VoidIcons.Search
                            isAkira -> AkiraIcons.NavExplore
                            else -> HyprIcons.Search
                        },
                        badge = 0,
                    )
                )
                add(
                    NavDest(
                        id = NAV_OFFLINE,
                        label = when {
                            isVoid -> "Offline"
                            isAkira && isWide -> "Off"
                            else -> "Offline"
                        },
                        icon = when {
                            isVoid -> VoidIcons.NavOffline
                            isAkira -> AkiraIcons.NavOffline
                            else -> HyprIcons.MusicNote
                        },
                        badge = 0,
                    )
                )
                add(
                    NavDest(
                        id = NAV_LIBRARY,
                        label = if (isVoid) "Biblio" else "Biblioteca",
                        icon = when {
                            isVoid -> VoidIcons.NavLibrary
                            isAkira -> AkiraIcons.NavLibrary
                            else -> HyprIcons.Library
                        },
                        badge = 0,
                    )
                )
                if (BuildConfig.ENABLE_DOWNLOADS) {
                    add(
                        NavDest(
                            id = NAV_DOWNLOADS,
                            label = if (isVoid) "Bajar" else "Descargas",
                            icon = when {
                                isVoid -> VoidIcons.NavDownloads
                                isAkira -> AkiraIcons.NavDownloads
                                else -> HyprIcons.Download
                            },
                            badge = activeDownloadCount,
                        )
                    )
                }
                add(
                    NavDest(
                        id = NAV_SETTINGS,
                        label = "Ajustes",
                        icon = when {
                            isVoid -> VoidIcons.NavSettings
                            isAkira -> AkiraIcons.NavSettings
                            else -> HyprIcons.Settings
                        },
                        badge = if (updateState.phase == UpdatePhase.READY) 1 else 0,
                    )
                )
            }
        }

        val contentBottomPadding = when {
            isVoid && !isWide -> 12.dp
            isVoid && isWide -> if (playbackShell.hasActiveMedia) 72.dp else 12.dp
            playbackShell.hasActiveMedia -> 76.dp
            else -> 12.dp
        }
        val contentBottomInsets = remember(contentBottomPadding) { PaddingValues(bottom = contentBottomPadding) }

        val onOpenQueueHeader: (() -> Unit)? = if (playbackShell.hasActiveMedia) {
            {
                isPlayerExpanded = true
                openQueueTrigger++
            }
        } else {
            null
        }

        val renderMainContent: @Composable () -> Unit = {
            MainScreenContent(
                selectedNavState = selectedNavState,
                isWideLayout = isWide,
                query = query,
                searchMode = searchMode,
                suggestions = suggestions,
                searchResults = searchResults,
                isSearching = isSearching,
                searchError = searchError,
                recentSearches = recentSearches,
                continueWatching = continueWatching,
                musicItems = musicShelfItems,
                recommendationFeed = exploreRecFeed,
                isLoadingRecommendations = isLoadingExploreRecs,
                libraryRecommendationFeed = libraryRecFeed,
                playerController = container.playerController,
                currentPlayingId = playbackShell.currentItemId,
                displayMaxHeight = playbackShell.displayMaxHeight,
                favorites = favorites,
                favoriteIds = favoriteIds,
                history = history,
                downloads = downloads,
                importJobs = importJobs,
                onlinePlaylists = onlinePlaylists,
                observeImportTracks = observeImportTracksStable,
                openOfflinePlaylistId = openOfflinePlaylistId,
                onOpenOfflinePlaylistIdConsumed = { openOfflinePlaylistId = null },
                openLibraryTabOverride = openLibraryTabOverride,
                onOpenLibraryTabConsumed = { openLibraryTabOverride = null },
                localState = localState,
                localPlaylists = localPlaylists,
                settings = settings,
                stats = stats,
                bottomPadding = contentBottomInsets,
                onQueryChange = onQueryChangeHandler,
                onSelectMode = onSelectModeHandler,
                onSubmitSearch = { handleDirectUrlOrSearch(it) },
                onClearSearch = onClearSearchHandler,
                onPasteUrl = onPasteUrlHandler,
                onDeleteRecent = { q -> scope.launch { container.libraryRepo.deleteRecentSearch(q) } },
                onRefreshRecommendations = { recRefreshNonce++ },
                onPlayItem = { item ->
                    container.playerController.playItem(item, forceVideoMode = item.isLocalVideo)
                    isPlayerExpanded = true
                },
                onPlayAllFavorites = { shuffle ->
                    val started = container.playerController.playFavorites(favorites, shuffle = shuffle)
                    if (started) {
                        isPlayerExpanded = true
                    } else {
                        Toast.makeText(context, "Añade canciones a Favoritas primero", Toast.LENGTH_SHORT).show()
                    }
                },
                onEnqueueAllRelated = { items ->
                    val count = container.playerController.enqueueAll(items)
                    Toast.makeText(context, "+$count relacionados añadidos a la cola", Toast.LENGTH_SHORT).show()
                },
                onPlayNext = ::handlePlayNext,
                onEnqueue = ::handleEnqueue,
                onToggleFavorite = { item -> scope.launch { container.libraryRepo.toggleFavorite(item) } },
                onDownload = { item -> modalState.downloadTarget = item },
                onShare = ::shareItem,
                onRequestMediaPermissions = onRequestMediaPermissions,
                onOpenFolderScanner = { modalState.showFolderScannerSheet = true },
                onOpenSortSheet = { modalState.showLocalSortSheet = true },
                onOpenLocalTrackMenu = { item, onSelectMultiple -> modalState.localTrackMenuTarget = item to onSelectMultiple },
                onRescanOffline = {
                    container.localMediaRepo.scanNow(triggerSystemRescan = true)
                    Toast.makeText(context, "Escaneando carpetas…", Toast.LENGTH_SHORT).show()
                },
                onPlayOfflineQueue = { list, startIdx, shuffle, forceVideo ->
                    container.playerController.playQueue(list, startIndex = startIdx, shuffle = shuffle, forceVideoMode = forceVideo)
                    isPlayerExpanded = true
                },
                onPlayOfflineSong = { list, idx ->
                    container.playerController.playOfflineSongFromList(list, idx)
                    isPlayerExpanded = true
                },
                onOpenLocalPlaylist = ::openOfflinePlaylistSafe,
                onOpenImportOnline = { modalState.importSheetRequest = "" to PlaylistDestination.ONLINE },
                onOpenImportOffline = { modalState.importSheetRequest = "" to PlaylistDestination.OFFLINE },
                onPlayOnlinePlaylist = { pl, startIdx, shuffle ->
                    if (pl.items.isNotEmpty()) {
                        container.playerController.openOnlinePlaylist(pl.items, startIndex = startIdx, shuffle = shuffle)
                        isPlayerExpanded = true
                    }
                },
                onConvertOnlineToOffline = { pl -> modalState.convertToOfflineTarget = pl },
                onConvertOfflineToOnline = { pl -> modalState.convertToOnlineTarget = pl },
                onRenameOnlinePlaylist = { pl -> modalState.renameOnlinePlaylistTarget = pl },
                onDeleteOnlinePlaylist = { pl ->
                    scope.launch {
                        container.libraryRepo.deleteOnlinePlaylist(pl.id)
                        Toast.makeText(context, "Playlist \"${pl.name}\" eliminada", Toast.LENGTH_SHORT).show()
                    }
                },
                onRemoveOnlineTrack = { plId, trackId ->
                    scope.launch { container.libraryRepo.removeTrackFromOnlinePlaylist(plId, trackId) }
                },
                onChooseOnlineManualMatch = { t -> modalState.manualMatchOnlineTrack = t },
                onEnsureOnlinePlaylistMetadata = { pl -> container.resolveOnlinePlaylistMetadataInBackground(pl) },
                onOpenPendingTrack = { t -> modalState.pendingTrackTarget = t },
                onPauseImportJob = { plId -> container.downloadCoordinator.pausePlaylistImport(plId) },
                onResumeImportJob = { plId -> container.downloadCoordinator.resumePlaylistImport(plId) },
                onRetryFailedImportJob = { plId -> container.downloadCoordinator.retryFailedForPlaylist(plId) },
                onCancelImportJob = { plId -> container.downloadCoordinator.cancelPlaylistImport(plId) },
                onHideImportJob = { plId -> container.downloadCoordinator.cancelAndDeletePlaylistImport(plId) },
                onOpenImportedPlaylistOffline = { plId ->
                    openOfflinePlaylistId = plId
                    selectedNavState.intValue = NAV_OFFLINE
                },
                onConvertImportPlaylistToOnline = { plId ->
                    localPlaylists.firstOrNull { it.id == plId }?.let { modalState.convertToOnlineTarget = it }
                },
                onPrioritizeImportTrack = { trackId -> container.downloadCoordinator.prioritizeImportTrack(trackId) },
                onOpenImportTrackManualMatch = { t -> modalState.manualMatchImportTrack = t },
                onPlayImportTrackOffline = ::playImportTrackOffline,
                onOpenDownloadsTab = { if (BuildConfig.ENABLE_DOWNLOADS) selectedNavState.intValue = NAV_DOWNLOADS },
                onPlayLocalVideo = { video ->
                    container.playerController.playItem(video, forceVideoMode = true)
                    isPlayerExpanded = true
                },
                onEnqueueAllOffline = { list ->
                    val count = container.playerController.enqueueAll(list)
                    val targetLabel = if (list.firstOrNull()?.isOfflineAudio == true) "Playlist actual" else "la cola"
                    Toast.makeText(context, "+$count pistas añadidas a $targetLabel", Toast.LENGTH_SHORT).show()
                },
                onOpenSaveToPlaylist = { items -> modalState.saveToPlaylistTargets = items },
                onOpenCreatePlaylist = { modalState.saveToPlaylistTargets = emptyList() },
                onOpenRenamePlaylist = { pl -> modalState.renamePlaylistTarget = pl },
                onDeletePlaylist = { pl ->
                    scope.launch {
                        container.downloadCoordinator.cancelAndDeletePlaylistImport(pl.id)
                        container.libraryRepo.deleteLocalPlaylist(pl.id)
                        Toast.makeText(
                            context,
                            "Playlist \"${pl.name}\" eliminada (los archivos ya descargados se conservan)",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onOpenAddTracksToPlaylist = { pl -> modalState.addTracksPlaylistTarget = pl },
                onRemoveTrackFromPlaylist = { plId, vid ->
                    scope.launch { container.libraryRepo.removeItemFromLocalPlaylist(plId, vid) }
                },
                onReorderPlaylist = { plId, orderedIds ->
                    scope.launch { container.libraryRepo.reorderLocalPlaylistItems(plId, orderedIds) }
                },
                onCancelDownload = { container.downloadCoordinator.cancelDownload(it) },
                onRetryDownload = { container.downloadCoordinator.retryDownload(it) },
                onPlayDownloadedOffline = ::playDownloadedTaskOffline,
                onOpenDownload = { task ->
                    val intent = container.downloadCoordinator.createOpenFileIntent(task)
                    if (intent != null) {
                        runCatching { context.startActivity(intent) }
                            .onFailure { Toast.makeText(context, "Guardado en ${task.outputPath}", Toast.LENGTH_LONG).show() }
                    }
                },
                onDeleteDownload = { container.downloadCoordinator.deleteTask(it) },
                onClearFinishedDownloads = {
                    container.downloadCoordinator.clearFinished()
                    container.downloadCoordinator.clearFinishedImportJobs()
                },
                onUpdateSettings = { transform -> scope.launch { container.settingsStore.update(transform) } },
                updateState = updateState,
                onCheckForUpdates = { container.updateManager.checkNowManual() },
                onDownloadUpdate = { container.updateManager.downloadPendingRelease() },
                onInstallUpdate = triggerInstallUpdate,
                onCancelUpdateDownload = { container.updateManager.cancelDownload() },
                onOpenBatterySettings = onOpenBatterySettings,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onClearCache = {
                    scope.launch {
                        container.libraryRepo.clearApiCache()
                        container.innerTube.clearRamCache()
                        container.streamResolver.clearCache()
                        Toast.makeText(context, "Caché limpiada", Toast.LENGTH_SHORT).show()
                    }
                },
                onClearHistory = {
                    scope.launch {
                        container.libraryRepo.clearHistory()
                        Toast.makeText(context, "Historial borrado", Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenLicenses = { modalState.showLicensesSheet = true },
                showEqualizerInSettings = showEqualizerInSettings,
                onOpenEqualizer = { showEqualizerInSettings = true },
                onCloseEqualizer = { showEqualizerInSettings = false },
                onPreviewEqualizerLive = { enabled, bands, bass ->
                    container.playerController.previewEqualizerLive(enabled, bands, bass)
                },
                onCommitEqualizer = { eqConfig ->
                    container.playerController.commitEqualizer(eqConfig)
                },
                onOpenSleepTimer = { modalState.showSleepTimerSheet = true },
                sleepTimerLabel = if (playbackShell.sleepTimerRemainingSec > 0) {
                    YouTubeUrlParser.formatDuration(playbackShell.sleepTimerRemainingSec)
                } else {
                    "OFF"
                },
                onQuickDownloadUrl = { rawUrl ->
                    val vid = YouTubeUrlParser.extractVideoId(rawUrl)
                    if (vid != null) {
                        modalState.downloadTarget = VideoItem(
                            videoId = vid,
                            title = "Video de YouTube ($vid)",
                            url = "https://www.youtube.com/watch?v=$vid",
                        )
                    } else if (SpotifyPlaylistFetcher.parseSpotifyUrl(rawUrl) != null) {
                        modalState.importSheetRequest = rawUrl to PlaylistDestination.OFFLINE
                    } else {
                        Toast.makeText(context, "Pega un enlace válido de YouTube o Spotify", Toast.LENGTH_SHORT).show()
                    }
                },
                onNavigateOffline = { selectedNavState.intValue = NAV_OFFLINE },
                onNavigateLibrary = { selectedNavState.intValue = NAV_LIBRARY },
                onOpenQueue = onOpenQueueHeader,
            )
        }

        CompositionLocalProvider(LocalHyprLayout provides layoutMetrics) {
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                HyprNavRail(
                    items = navItems,
                    selectedIndexState = selectedNavState,
                    railWidth = when {
                        isVoid -> 64.dp
                        isAkira -> 58.dp
                        else -> layoutMetrics.navRailWidth
                    },
                    hasActiveQueue = playbackShell.hasActiveMedia,
                    onOpenQueue = { onOpenQueueHeader?.invoke() },
                    onSelect = {
                        dismissKeyboardAndFocus(onlyIfImeVisible = true)
                        selectedNavState.intValue = it
                    },
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End)),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!isFullscreen && !isInPipMode) {
                            HyprUpdateBanner(
                                state = updateState,
                                onInstallClick = triggerInstallUpdate,
                                onDismiss = { container.updateManager.dismissBanner() },
                            )
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            renderMainContent()
                        }
                    }

                    if (playbackShell.hasActiveMedia && !isPlayerExpanded) {
                        val miniMod = if (layoutMetrics.miniPlayerMaxWidth != Dp.Unspecified) {
                            Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = layoutMetrics.miniPlayerMaxWidth)
                        } else {
                            Modifier.align(Alignment.BottomCenter)
                        }
                        Box(
                            modifier = miniMod
                                .fillMaxWidth()
                                .then(if (isVoid) Modifier.background(VoidColors.Background) else Modifier),
                        ) {
                            HyprMiniPlayerSlot(
                                playerController = container.playerController,
                                favoriteIds = favoriteIds,
                                onToggleFavorite = { item -> scope.launch { container.libraryRepo.toggleFavorite(item) } },
                                onExpand = { isPlayerExpanded = true },
                            )
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .statusBarsPadding(),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!isFullscreen && !isInPipMode) {
                            HyprUpdateBanner(
                                state = updateState,
                                onInstallClick = triggerInstallUpdate,
                                onDismiss = { container.updateManager.dismissBanner() },
                            )
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            renderMainContent()
                        }
                    }

                    if (!isVoid && playbackShell.hasActiveMedia && !isPlayerExpanded) {
                        val miniMod = if (layoutMetrics.miniPlayerMaxWidth != Dp.Unspecified) {
                            Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = layoutMetrics.miniPlayerMaxWidth)
                        } else {
                            Modifier.align(Alignment.BottomCenter)
                        }
                        HyprMiniPlayerSlot(
                            playerController = container.playerController,
                            favoriteIds = favoriteIds,
                            onToggleFavorite = { item -> scope.launch { container.libraryRepo.toggleFavorite(item) } },
                            onExpand = { isPlayerExpanded = true },
                            modifier = miniMod,
                        )
                    }
                }

                if (isVoid) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VoidColors.Background)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp)
                            .padding(top = 8.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (playbackShell.hasActiveMedia && !isPlayerExpanded) {
                            HyprMiniPlayerSlot(
                                playerController = container.playerController,
                                favoriteIds = favoriteIds,
                                onToggleFavorite = { item -> scope.launch { container.libraryRepo.toggleFavorite(item) } },
                                onExpand = { isPlayerExpanded = true },
                            )
                        }
                        VoidExpandingPillNavBar(
                            items = navItems,
                            selectedIndexState = selectedNavState,
                            onSelect = {
                                dismissKeyboardAndFocus(onlyIfImeVisible = true)
                                selectedNavState.intValue = it
                            },
                        )
                    }
                } else {
                    HyprBottomBar(
                        items = navItems,
                        selectedIndexState = selectedNavState,
                        onSelect = {
                            dismissKeyboardAndFocus(onlyIfImeVisible = true)
                            selectedNavState.intValue = it
                        },
                    )
                }
            }
        }

        // Expandable Full-Screen Hypr Ambient Player Overlay
        AnimatedVisibility(
            visible = isPlayerExpanded && playbackShell.hasActiveMedia,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            val livePlayback by container.playerController.state.collectAsState()
            PlayerSheet(
                playback = livePlayback,
                exoPlayer = container.playerController.getExoPlayer(),
                storyboardManager = container.storyboardManager,
                favoriteIds = favoriteIds,
                isFullscreen = isFullscreen,
                hasExternalOverlayOpen = modalState.hasOpenPanel(playbackShell.hasChapters),
                openQueueTrigger = openQueueTrigger,
                onConsumeOpenQueue = { openQueueTrigger = 0 },
                onCollapse = {
                    openQueueTrigger = 0
                    if (isFullscreen) onToggleFullscreen()
                    isPlayerExpanded = false
                },
                onToggleFullscreen = onToggleFullscreen,
                onEnterPip = onEnterPip,
                onTogglePlayPause = { container.playerController.togglePlayPause() },
                onSeekTo = { container.playerController.seekTo(it) },
                onSeekBy = { container.playerController.seekBy(it) },
                onSkipNext = { container.playerController.skipNext() },
                onSkipPrevious = { container.playerController.skipPrevious() },
                onShuffleUpcoming = {
                    val msg = when (container.playerController.shuffleUpcoming()) {
                        ShuffleActionResult.PLAYLIST_SHUFFLED -> "Playlist mezclada"
                        ShuffleActionResult.PLAYLIST_RESTORED_ORIGINAL -> "Orden original restaurado"
                        ShuffleActionResult.QUEUE_SHUFFLED -> "Cola mezclada"
                        ShuffleActionResult.NOT_ENOUGH_ITEMS -> "Se necesitan al menos 2 pistas para mezclar"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                onSetAudioOnly = { enabled -> container.playerController.setAudioOnly(enabled) },
                onToggleAudioOnly = { container.playerController.toggleAudioOnly() },
                onOpenQuality = { modalState.showQualitySheet = true },
                onOpenSpeed = { modalState.showSpeedSheet = true },
                onCycleLoop = {
                    val next = playbackShell.loopMode.next()
                    container.playerController.cycleLoopMode()
                    Toast.makeText(context, next.label, Toast.LENGTH_SHORT).show()
                },
                onOpenSleepTimer = { modalState.showSleepTimerSheet = true },
                onOpenAudioFx = { modalState.showAudioFxSheet = true },
                onOpenChapters = { modalState.showChaptersSheet = true },
                onToggleFavorite = { item -> scope.launch { container.libraryRepo.toggleFavorite(item) } },
                onDownload = { item -> modalState.downloadTarget = item },
                onShare = ::shareItem,
                onTemp2xBoost = { container.playerController.setTemporary2xBoost(it) },
                onUndoSponsorSkip = { container.playerController.undoLastSponsorSkip() },
                onRetry = { container.playerController.retryCurrent() },
                onPlayQueueIndex = { container.playerController.playQueueIndex(it) },
                onMoveQueueItem = { from, to -> container.playerController.moveQueueItem(from, to) },
                onRemoveFromQueue = { container.playerController.removeFromQueue(it) },
                onClearQueue = { keepCurrent ->
                    container.playerController.clearQueue(keepCurrent = keepCurrent)
                    Toast.makeText(
                        context,
                        if (keepCurrent) "Cola limpiada" else "Cola vaciada",
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                onSaveQueueAsPlaylist = { items ->
                    if (items.isNotEmpty()) modalState.saveToPlaylistTargets = items
                },
                onPlayRelated = { container.playerController.playItem(it) },
                onPlayNext = ::handlePlayNext,
                onEnqueue = ::handleEnqueue,
                onAddToPlaylist = { item -> modalState.saveToPlaylistTargets = listOf(item) },
            )
        }

        // Isolated Modal/Sheet Overlays (opening/closing any menu recomposes ONLY this scope!)
        RootModalOverlays(
            modalState = modalState,
            container = container,
            playbackShell = playbackShell,
            settings = settings,
            localState = localState,
            favoriteIds = favoriteIds,
            localPlaylists = localPlaylists,
            onlinePlaylists = onlinePlaylists,
            importJobs = importJobs,
            isFullscreen = isFullscreen,
            onRequestMediaPermissions = onRequestMediaPermissions,
            onRequestStoragePermissionIfNeeded = onRequestStoragePermissionIfNeeded,
            onStartDownload = ::startDownload,
            onHandlePlayNext = ::handlePlayNext,
            onHandleEnqueue = ::handleEnqueue,
            onToggleFolderEnabled = ::toggleFolderEnabled,
            onOpenOfflinePlaylist = { plId ->
                openOfflinePlaylistId = plId
                selectedNavState.intValue = NAV_OFFLINE
            },
            onOpenLibraryOnlineTab = {
                openLibraryTabOverride = 3
                selectedNavState.intValue = NAV_LIBRARY
            },
            onExpandPlayer = { isPlayerExpanded = true },
            onOpenEqualizerInSettings = {
                if (isFullscreen) onToggleFullscreen()
                isPlayerExpanded = false
                selectedNavState.intValue = NAV_SETTINGS
                showEqualizerInSettings = true
            },
        )
        }
    }
}

@Composable
private fun RootModalOverlays(
    modalState: RootModalState,
    container: AppContainer,
    playbackShell: PlaybackShellState,
    settings: AppSettings,
    localState: LocalMediaState,
    favoriteIds: Set<String>,
    localPlaylists: List<LocalPlaylist>,
    onlinePlaylists: List<OnlinePlaylist>,
    importJobs: List<PlaylistImportJob>,
    isFullscreen: Boolean,
    onRequestMediaPermissions: () -> Unit,
    onRequestStoragePermissionIfNeeded: () -> Unit,
    onStartDownload: (VideoItem, DownloadMode, String) -> Unit,
    onHandlePlayNext: (VideoItem) -> Unit,
    onHandleEnqueue: (VideoItem) -> Unit,
    onToggleFolderEnabled: (LocalFolderInfo, Boolean) -> Unit,
    onOpenOfflinePlaylist: (String) -> Unit,
    onOpenLibraryOnlineTab: () -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenEqualizerInSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

        // Adaptive Option Panels (260dp Right Side Panel in Landscape/Fullscreen, 22dp Bottom Sheet in Portrait)
        modalState.downloadTarget?.let { target ->
            val heights = if (target.videoId == playbackShell.currentItemId) playbackShell.availableHeights else emptyList()
            DownloadOptionsSheet(
                item = target,
                availableHeights = heights,
                isFullscreen = isFullscreen,
                onDismiss = { modalState.downloadTarget = null },
                onSelect = { mode, quality -> onStartDownload(target, mode, quality) },
            )
        }

        if (modalState.showQualitySheet) {
            val heights = playbackShell.availableHeights.ifEmpty { listOf(2160, 1440, 1080, 720, 480, 360) }
            val opts = listOf("auto" to "Auto (máx. ${playbackShell.displayMaxHeight}p)") + heights.map { h ->
                h.toString() to when (h) {
                    2160 -> "2160p (4K)"
                    1440 -> "1440p (2K)"
                    else -> "${h}p"
                }
            }
            SimpleOptionSheet(
                title = "Calidad de video",
                options = opts,
                selectedKey = playbackShell.selectedQuality,
                isFullscreen = isFullscreen,
                onDismiss = { modalState.showQualitySheet = false },
                onSelect = { q ->
                    modalState.showQualitySheet = false
                    container.playerController.setQuality(q)
                },
            )
        }

        if (modalState.showSpeedSheet) {
            val speeds = listOf("0.5", "0.75", "1.0", "1.25", "1.5", "1.75", "2.0").map { it to "${it}x" }
            SimpleOptionSheet(
                title = "Velocidad",
                options = speeds,
                selectedKey = playbackShell.speed.toString(),
                isFullscreen = isFullscreen,
                onDismiss = { modalState.showSpeedSheet = false },
                onSelect = { s ->
                    modalState.showSpeedSheet = false
                    container.playerController.setSpeed(s.toFloatOrNull() ?: 1.0f)
                },
            )
        }

        if (modalState.showSleepTimerSheet) {
            SleepTimerSheet(
                activeOption = playbackShell.sleepTimerOption,
                remainingSec = playbackShell.sleepTimerRemainingSec,
                isFullscreen = isFullscreen,
                onDismiss = { modalState.showSleepTimerSheet = false },
                onSelect = { opt ->
                    modalState.showSleepTimerSheet = false
                    container.playerController.setSleepTimer(opt)
                },
            )
        }

        if (modalState.showAudioFxSheet) {
            AudioFxSheet(
                equalizer = settings.equalizer,
                isFullscreen = isFullscreen,
                onSelectOff = { container.playerController.disableEqualizer() },
                onSelectProfile = { profileId -> container.playerController.selectEqualizerProfile(profileId) },
                onOpenEqualizerSettings = {
                    modalState.showAudioFxSheet = false
                    onOpenEqualizerInSettings()
                },
                onDismiss = { modalState.showAudioFxSheet = false },
            )
        }

        if (modalState.showChaptersSheet && playbackShell.hasChapters) {
            val livePlayback by container.playerController.state.collectAsState()
            ChaptersSheet(
                chapters = livePlayback.chapters,
                currentPositionMs = livePlayback.positionMs,
                isFullscreen = isFullscreen,
                onSelectChapter = { ch ->
                    modalState.showChaptersSheet = false
                    container.playerController.seekTo((ch.startTimeSec * 1000.0).toLong())
                },
                onDismiss = { modalState.showChaptersSheet = false },
            )
        }

        if (modalState.showLicensesSheet) {
            OpenSourceLicensesSheet(
                isFullscreen = isFullscreen,
                onDismiss = { modalState.showLicensesSheet = false },
            )
        }

        if (modalState.showFolderScannerSheet) {
            FolderScannerSheet(
                localState = localState,
                settings = settings,
                isFullscreen = isFullscreen,
                onScanNow = { container.localMediaRepo.scanNow(triggerSystemRescan = true) },
                onRequestPermission = onRequestMediaPermissions,
                onUpdateMinDuration = { sec ->
                    scope.launch { container.settingsStore.update { it.copy(localMinDurationSec = sec) } }
                },
                onToggleExcludeVoiceNotes = { exclude ->
                    scope.launch { container.settingsStore.update { it.copy(localExcludeVoiceNotes = exclude) } }
                },
                onToggleFolder = onToggleFolderEnabled,
                onDismiss = { modalState.showFolderScannerSheet = false },
            )
        }

        if (modalState.showLocalSortSheet) {
            LocalSortSheet(
                activeField = settings.localSortField,
                activeDirection = settings.localSortDirection,
                isFullscreen = isFullscreen,
                onSelectSort = { field, dir ->
                    scope.launch {
                        container.settingsStore.update {
                            it.copy(localSortField = field, localSortDirection = dir)
                        }
                    }
                },
                onDismiss = { modalState.showLocalSortSheet = false },
            )
        }

        modalState.localTrackMenuTarget?.let { (menuTarget, onStartSelect) ->
            val isFav = menuTarget.videoId in favoriteIds
            HyprAdaptiveOptionPanel(
                title = menuTarget.title,
                subtitle = menuTarget.channel.takeIf { it.isNotBlank() },
                isFullscreen = isFullscreen,
                onDismiss = { modalState.localTrackMenuTarget = null },
            ) {
                HyprChip(
                    text = "Reproducir siguiente",
                    selected = false,
                    fillWidth = true,
                    onClick = {
                        modalState.localTrackMenuTarget = null
                        onHandlePlayNext(menuTarget)
                    },
                )
                HyprChip(
                    text = "Añadir al final de la cola",
                    selected = false,
                    fillWidth = true,
                    onClick = {
                        modalState.localTrackMenuTarget = null
                        onHandleEnqueue(menuTarget)
                    },
                )
                HyprChip(
                    text = "Añadir a playlist",
                    selected = true,
                    leadingIcon = HyprIcons.PlaylistAdd,
                    fillWidth = true,
                    onClick = {
                        modalState.localTrackMenuTarget = null
                        modalState.saveToPlaylistTargets = listOf(menuTarget)
                    },
                )
                HyprChip(
                    text = if (isFav) "Quitar de favoritos" else "Guardar en favoritos",
                    selected = false,
                    leadingIcon = if (isFav) HyprIcons.HeartFilled else HyprIcons.Heart,
                    fillWidth = true,
                    onClick = {
                        modalState.localTrackMenuTarget = null
                        scope.launch { container.libraryRepo.toggleFavorite(menuTarget) }
                    },
                )
                HyprChip(
                    text = if (menuTarget.isLocalVideo) "Seleccionar varios" else "Seleccionar varias",
                    selected = false,
                    fillWidth = true,
                    onClick = {
                        modalState.localTrackMenuTarget = null
                        onStartSelect()
                    },
                )
            }
        }

        modalState.saveToPlaylistTargets?.let { itemsToSave ->
            val savingOnlineItems = itemsToSave.isNotEmpty() && itemsToSave.all { !it.isLocal }
            if (savingOnlineItems) {
                SaveToPlaylistSheet(
                    itemsToSave = itemsToSave,
                    playlists = onlinePlaylists.map { opl ->
                        LocalPlaylist(id = opl.id, name = opl.name, items = opl.items.map { it.toVideoItem() })
                    },
                    isFullscreen = isFullscreen,
                    onCreatePlaylist = { name, items ->
                        modalState.saveToPlaylistTargets = null
                        scope.launch {
                            container.libraryRepo.createOnlinePlaylistFromVideoItems(name, items)
                            Toast.makeText(context, "Playlist online \"$name\" guardada (${items.size} pistas)", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onAddToExisting = { playlistId, items ->
                        modalState.saveToPlaylistTargets = null
                        scope.launch {
                            val added = container.libraryRepo.addVideoItemsToOnlinePlaylist(playlistId, items)
                            val msg = if (added > 0) "+$added pistas añadidas a la playlist online" else "Esas pistas ya estaban en la playlist"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDismiss = { modalState.saveToPlaylistTargets = null },
                )
            } else {
                SaveToPlaylistSheet(
                    itemsToSave = itemsToSave,
                    playlists = localPlaylists,
                    isFullscreen = isFullscreen,
                    onCreatePlaylist = { name, items ->
                        modalState.saveToPlaylistTargets = null
                        scope.launch {
                            container.libraryRepo.createLocalPlaylist(name, items)
                            val msg = if (items.isEmpty()) {
                                "Playlist \"$name\" creada"
                            } else {
                                "Playlist \"$name\" guardada (${items.size} pistas)"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onAddToExisting = { playlistId, items ->
                        modalState.saveToPlaylistTargets = null
                        scope.launch {
                            val added = container.libraryRepo.addItemsToLocalPlaylist(playlistId, items)
                            val msg = if (added > 0) "+$added pistas añadidas a la playlist" else "Esas pistas ya estaban en la playlist"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDismiss = { modalState.saveToPlaylistTargets = null },
                )
            }
        }

        modalState.renameOnlinePlaylistTarget?.let { targetOpl ->
            var draft by remember(targetOpl.id) { mutableStateOf(targetOpl.name) }
            HyprAdaptiveOptionPanel(
                title = "Renombrar playlist online",
                subtitle = targetOpl.name,
                isFullscreen = isFullscreen,
                onDismiss = { modalState.renameOnlinePlaylistTarget = null },
            ) {
                HyprInlineTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = "Nombre de la playlist",
                    onDone = {
                        val cleaned = draft.trim()
                        if (cleaned.isNotEmpty()) {
                            modalState.renameOnlinePlaylistTarget = null
                            scope.launch {
                                container.libraryRepo.renameOnlinePlaylist(targetOpl.id, cleaned)
                                Toast.makeText(context, "Renombrada a \"$cleaned\"", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
                HyprChip(
                    text = "Guardar",
                    selected = draft.isNotBlank(),
                    fillWidth = true,
                    onClick = {
                        val cleaned = draft.trim()
                        if (cleaned.isNotEmpty()) {
                            modalState.renameOnlinePlaylistTarget = null
                            scope.launch {
                                container.libraryRepo.renameOnlinePlaylist(targetOpl.id, cleaned)
                                Toast.makeText(context, "Renombrada a \"$cleaned\"", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            }
        }

        modalState.importSheetRequest?.let { (initUrl, initDest) ->
            ImportPlaylistSheet(
                initialUrl = initUrl,
                initialDestination = initDest,
                spotifyFetcher = container.spotifyFetcher,
                onPreviewOffline = { external, dedup ->
                    container.downloadCoordinator.previewExternalPlaylistOffline(
                        external = external,
                        localAudioTracks = localState.audioTracks,
                        deduplicateInternal = dedup,
                    )
                },
                onConfirmOnline = { external, customName, dedup ->
                    modalState.importSheetRequest = null
                    scope.launch {
                        val createdId = container.libraryRepo.createOnlinePlaylistFromExternal(
                            external = external,
                            customName = customName,
                            deduplicateInternal = dedup,
                        )
                        container.libraryRepo.getOnlinePlaylist(createdId)?.let { createdPl ->
                            container.resolveOnlinePlaylistMetadataInBackground(createdPl)
                        }
                        onOpenLibraryOnlineTab()
                        Toast.makeText(context, "Playlist online \"$customName\" creada", Toast.LENGTH_SHORT).show()
                    }
                },
                onConfirmOffline = { external, customName, mode, quality, dedup ->
                    if (!BuildConfig.ENABLE_DOWNLOADS) return@ImportPlaylistSheet
                    modalState.importSheetRequest = null
                    onRequestStoragePermissionIfNeeded()
                    scope.launch {
                        val plId = container.downloadCoordinator.startOfflinePlaylistImport(
                            external = external,
                            customName = customName,
                            mode = mode,
                            quality = quality,
                            localAudioTracks = localState.audioTracks,
                            deduplicateInternal = dedup,
                        )
                        onOpenOfflinePlaylist(plId)
                        Toast.makeText(context, "Descargando \"$customName\" en segundo plano", Toast.LENGTH_SHORT).show()
                    }
                },
                isFullscreen = isFullscreen,
                onDismiss = { modalState.importSheetRequest = null },
            )
        }

        modalState.convertToOfflineTarget?.let { targetOpl ->
            ConvertOnlineToOfflineSheet(
                playlist = targetOpl,
                onPreview = { pl ->
                    container.downloadCoordinator.previewOnlinePlaylistOffline(pl, localState.audioTracks)
                },
                onConfirm = { mode, quality, keepOnlineCopy ->
                    if (!BuildConfig.ENABLE_DOWNLOADS) return@ConvertOnlineToOfflineSheet
                    modalState.convertToOfflineTarget = null
                    onRequestStoragePermissionIfNeeded()
                    scope.launch {
                        val localPlId = container.downloadCoordinator.convertOnlineToOffline(
                            onlinePlaylist = targetOpl,
                            mode = mode,
                            quality = quality,
                            localAudioTracks = localState.audioTracks,
                            keepOnlineCopy = keepOnlineCopy,
                        )
                        onOpenOfflinePlaylist(localPlId)
                        Toast.makeText(context, "Pasando \"${targetOpl.name}\" a Offline…", Toast.LENGTH_SHORT).show()
                    }
                },
                isFullscreen = isFullscreen,
                onDismiss = { modalState.convertToOfflineTarget = null },
            )
        }

        modalState.convertToOnlineTarget?.let { targetLocalPl ->
            val jobForPl = importJobs.firstOrNull { it.playlistId == targetLocalPl.id }
            ConvertOfflineToOnlineSheet(
                playlist = targetLocalPl,
                activeImportJob = jobForPl,
                onConfirm = { keepOfflineCopy ->
                    modalState.convertToOnlineTarget = null
                    scope.launch {
                        if (!keepOfflineCopy) {
                            container.downloadCoordinator.cancelPlaylistImport(targetLocalPl.id)
                        }
                        val createdId = container.libraryRepo.convertOfflineToOnlineTransaction(
                            localPlaylistId = targetLocalPl.id,
                            keepOfflineCopy = keepOfflineCopy,
                        )
                        if (createdId != null) {
                            onOpenLibraryOnlineTab()
                            Toast.makeText(
                                context,
                                "\"${targetLocalPl.name}\" disponible en Biblioteca → Playlists",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                isFullscreen = isFullscreen,
                onDismiss = { modalState.convertToOnlineTarget = null },
            )
        }

        modalState.pendingTrackTarget?.let { pTrack ->
            PendingTrackSheet(
                track = pTrack,
                onPrioritizeDownload = {
                    modalState.pendingTrackTarget = null
                    container.downloadCoordinator.prioritizeImportTrack(pTrack.id)
                    Toast.makeText(context, "\"${pTrack.title}\" pasa a siguiente en cola", Toast.LENGTH_SHORT).show()
                },
                onChooseManualMatch = {
                    modalState.pendingTrackTarget = null
                    modalState.manualMatchImportTrack = pTrack
                },
                onStreamNow = {
                    modalState.pendingTrackTarget = null
                    scope.launch {
                        val matched = if (pTrack.resolvedVideoId.length == 11) {
                            VideoItem(
                                videoId = pTrack.resolvedVideoId,
                                title = pTrack.title,
                                channel = pTrack.artists,
                                durationSec = pTrack.durationSec,
                                thumbnailUrl = pTrack.thumbnailUrl,
                                isMusic = true,
                                url = pTrack.resolvedUrl.ifBlank { "https://www.youtube.com/watch?v=${pTrack.resolvedVideoId}" },
                            )
                        } else {
                            YouTubeTrackMatcher.findBestMatch(
                                innerTube = container.innerTube,
                                query = pTrack.searchQuery,
                                expectedDurationSec = pTrack.durationSec,
                                expectedTitle = pTrack.title,
                                expectedArtist = pTrack.artists,
                            )
                        }
                        if (matched != null) {
                            container.playerController.playItem(matched)
                            onExpandPlayer()
                        } else {
                            Toast.makeText(context, "No se encontró audio para streaming", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onRemove = {
                    modalState.pendingTrackTarget = null
                    container.downloadCoordinator.removeImportTrack(pTrack.id)
                },
                isFullscreen = isFullscreen,
                onDismiss = { modalState.pendingTrackTarget = null },
            )
        }

        modalState.manualMatchImportTrack?.let { mTrack ->
            ManualMatchPickerSheet(
                title = mTrack.title,
                initialQuery = mTrack.searchQuery,
                innerTube = container.innerTube,
                onSelectMatch = { chosen ->
                    modalState.manualMatchImportTrack = null
                    container.downloadCoordinator.setManualMatchForTrack(mTrack.id, chosen)
                    Toast.makeText(context, "Versión elegida · descargando siguiente", Toast.LENGTH_SHORT).show()
                },
                isFullscreen = isFullscreen,
                onDismiss = { modalState.manualMatchImportTrack = null },
            )
        }

        modalState.manualMatchOnlineTrack?.let { oTrack ->
            ManualMatchPickerSheet(
                title = oTrack.title,
                initialQuery = oTrack.searchQuery.ifBlank { "${oTrack.artists} - ${oTrack.title}" },
                innerTube = container.innerTube,
                onSelectMatch = { chosen ->
                    modalState.manualMatchOnlineTrack = null
                    scope.launch {
                        container.libraryRepo.updateOnlineTrackMatch(
                            trackId = oTrack.id,
                            resolvedVideoId = chosen.videoId,
                            resolvedUrl = chosen.normalizedUrl,
                            thumbnailUrl = chosen.normalizedThumbnailUrl,
                        )
                        Toast.makeText(context, "Versión actualizada", Toast.LENGTH_SHORT).show()
                    }
                },
                isFullscreen = isFullscreen,
                onDismiss = { modalState.manualMatchOnlineTrack = null },
            )
        }

        modalState.renamePlaylistTarget?.let { targetPl ->
            RenamePlaylistSheet(
                playlist = targetPl,
                isFullscreen = isFullscreen,
                onRename = { newName ->
                    modalState.renamePlaylistTarget = null
                    scope.launch {
                        container.libraryRepo.renameLocalPlaylist(targetPl.id, newName)
                        Toast.makeText(context, "Renombrada a \"$newName\"", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { modalState.renamePlaylistTarget = null },
            )
        }

        modalState.addTracksPlaylistTarget?.let { targetPl ->
            val freshPl = localPlaylists.firstOrNull { it.id == targetPl.id } ?: targetPl
            AddTracksToPlaylistSheet(
                playlist = freshPl,
                availableAudio = localState.audioTracks,
                availableVideos = localState.appVideos,
                isFullscreen = isFullscreen,
                onConfirmAdd = { selected ->
                    modalState.addTracksPlaylistTarget = null
                    scope.launch {
                        val added = container.libraryRepo.addItemsToLocalPlaylist(freshPl.id, selected)
                        Toast.makeText(context, "+$added pistas añadidas a \"${freshPl.name}\"", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { modalState.addTracksPlaylistTarget = null },
            )
        }
}

private const val NAV_EXPLORE = 0
private const val NAV_OFFLINE = 1
private const val NAV_LIBRARY = 2
private const val NAV_DOWNLOADS = 3
private const val NAV_SETTINGS = 4

private data class NavDest(
    val id: Int,
    val label: String,
    val icon: ImageVector,
    val badge: Int,
)

@Composable
private fun TabNavigationEffects(
    selectedNavState: IntState,
    container: AppContainer,
    libraryRecSignature: String,
    recRefreshNonce: Int,
    recentSearches: List<dev.jon.hyprtube.model.RecentSearch>,
    history: List<VideoItem>,
    musicShelfItems: List<VideoItem>,
    offlineArtists: List<String>,
    hasLibraryRecItems: Boolean,
    localState: LocalMediaState,
    onLibraryRecFeedLoaded: (RecommendationFeed) -> Unit,
) {
    val selectedNav = selectedNavState.intValue

    LaunchedEffect(selectedNav, libraryRecSignature, recRefreshNonce) {
        if (selectedNav != NAV_LIBRARY && hasLibraryRecItems) return@LaunchedEffect
        val force = recRefreshNonce > 0 && selectedNav == NAV_LIBRARY
        if (!force) {
            val cached = container.recommendationEngine.loadCachedOnly(SearchMode.ALL, libraryRecSignature)
            if (cached != null && cached.items.isNotEmpty()) {
                onLibraryRecFeedLoaded(cached)
                return@LaunchedEffect
            }
        }
        val fresh = runCatching {
            container.recommendationEngine.loadRecommendations(
                mode = SearchMode.ALL,
                recentSearches = recentSearches,
                recentHistory = history,
                musicItems = musicShelfItems,
                offlineArtists = offlineArtists,
                forceRefresh = force,
            )
        }.getOrNull()
        if (fresh != null) {
            onLibraryRecFeedLoaded(fresh)
        }
    }

    LaunchedEffect(selectedNav, localState.hasAudioPermission, localState.hasVideoPermission) {
        if (selectedNav == NAV_OFFLINE &&
            (localState.hasAudioPermission || localState.hasVideoPermission) &&
            localState.lastScannedAtMs == 0L &&
            !localState.isScanning
        ) {
            container.localMediaRepo.scanNow(triggerSystemRescan = false)
        }
    }
}

@Composable
private fun RootNavigationBackHandler(
    selectedNavState: IntState,
    modalState: RootModalState,
    hasChapters: Boolean,
    isFullscreen: Boolean,
    isPlayerExpanded: Boolean,
    hasExploreSearchData: Boolean,
    showEqualizerInSettings: Boolean,
    onHandleBack: () -> Unit,
) {
    val hasActiveExploreSearch = selectedNavState.intValue == NAV_EXPLORE && hasExploreSearchData
    val hasOpenEqualizer = selectedNavState.intValue == NAV_SETTINGS && showEqualizerInSettings
    val hasOpenOptionPanel = modalState.hasOpenPanel(hasChapters)
    BackHandler(
        enabled = hasOpenOptionPanel || isFullscreen || isPlayerExpanded || hasOpenEqualizer || hasActiveExploreSearch,
        onBack = onHandleBack,
    )
}

@Composable
private fun VoidExpandingPillNavBar(
    items: List<NavDest>,
    selectedIndexState: IntState,
    onSelect: (Int) -> Unit,
) {
    val selectedIndex = selectedIndexState.intValue
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(VoidColors.SurfaceContainerLow)
            .border(1.dp, VoidColors.OutlineVariant, CircleShape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { dest ->
            val selected = dest.id == selectedIndex
            if (selected) {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Primary)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(dest.id) },
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = VoidColors.OnPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = dest.label,
                        style = VoidTextStyles.LabelSm,
                        color = VoidColors.OnPrimary,
                        maxLines = 1,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(dest.id) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.label,
                            tint = VoidColors.OnSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        if (dest.badge > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(VoidColors.Warning),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HyprBottomBar(
    items: List<NavDest>,
    selectedIndexState: IntState,
    onSelect: (Int) -> Unit,
) {
    val selectedIndex = selectedIndexState.intValue
    val isAkira = isAkiraTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.BottomBarBg)
            .then(
                if (isAkira) {
                    Modifier.drawBehind {
                        drawLine(
                            color = AkiraColors.Outline,
                            start = Offset.Zero,
                            end = Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                } else {
                    Modifier
                }
            )
            .navigationBarsPadding()
            .padding(top = if (isAkira) 2.dp else 10.dp, bottom = if (isAkira) 4.dp else 14.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { dest ->
            val selected = dest.id == selectedIndex
            if (isAkira) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(dest.id) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.56f)
                                .height(2.dp)
                                .background(AkiraColors.Primary),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 36.dp)
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(AkiraColors.SurfaceContainer)
                                        .border(1.dp, AkiraColors.Primary.copy(alpha = 0.55f), AkiraShapes.None)
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = if (selected) AkiraColors.Primary else AkiraColors.OnSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            if (dest.badge > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(6.dp)
                                        .background(AkiraColors.Tertiary),
                                )
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(dest.id) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.label,
                            tint = if (selected) HyprColors.NavActiveIcon else HyprColors.TextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        if (dest.badge > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(HyprColors.BrandStart),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) HyprColors.TextWhite else HyprColors.TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HyprNavRail(
    items: List<NavDest>,
    selectedIndexState: IntState,
    railWidth: Dp = 62.dp,
    hasActiveQueue: Boolean = false,
    onOpenQueue: () -> Unit = {},
    onSelect: (Int) -> Unit,
) {
    val selectedIndex = selectedIndexState.intValue
    val isAkira = isAkiraTheme()
    val isVoid = isVoidTheme()
    val chamferSm = rememberCyberChamferSmShape(6.dp)
    // Directional Start-only insets so both landscape rotations have ZERO wasted gaps
    // on either side of the rail while preserving full-size icons & labels.
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val cutoutStartDp = with(density) {
        WindowInsets.displayCutout.getLeft(this, layoutDirection).toDp()
    }
    val extraCutoutPad = (cutoutStartDp * 0.45f).coerceIn(0.dp, 20.dp)

    if (isVoid) {
        val mainItems = items.filter { it.id != NAV_SETTINGS }
        val settingsItem = items.firstOrNull { it.id == NAV_SETTINGS }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                .background(VoidColors.SurfaceContainerLowest)
                .drawBehind {
                    drawLine(
                        color = VoidColors.OutlineVariant,
                        start = Offset(size.width, 0f),
                        end = Offset(size.width, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = extraCutoutPad)
                    .width(railWidth)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(VoidColors.SurfaceContainerLow),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "H",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.Primary,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    mainItems.forEach { dest ->
                        val selected = dest.id == selectedIndex
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) VoidColors.Primary else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelect(dest.id) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box {
                                Icon(
                                    imageVector = dest.icon,
                                    contentDescription = dest.label,
                                    tint = if (selected) VoidColors.OnPrimary else VoidColors.OnSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                if (dest.badge > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) VoidColors.OnPrimary else VoidColors.Warning),
                                    )
                                }
                            }
                        }
                    }
                }

                if (settingsItem != null) {
                    val selected = settingsItem.id == selectedIndex
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) VoidColors.Primary else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(settingsItem.id) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = settingsItem.icon,
                            contentDescription = settingsItem.label,
                            tint = if (selected) VoidColors.OnPrimary else VoidColors.OnSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .background(if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.BottomBarBg)
            .then(
                if (isAkira) {
                    Modifier.drawBehind {
                        drawLine(
                            color = AkiraColors.Outline,
                            start = Offset(size.width, 0f),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                } else {
                    Modifier
                }
            )
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = extraCutoutPad)
                .width(railWidth)
                .verticalScroll(rememberScrollState())
                .padding(vertical = if (isAkira) 8.dp else 4.dp, horizontal = if (isAkira) 4.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isAkira) Arrangement.SpaceBetween else Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            if (isAkira) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(chamferSm)
                        .background(AkiraColors.Primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AkiraIcons.Emblem,
                        contentDescription = null,
                        tint = AkiraColors.OnPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items.forEach { dest ->
                    val selected = dest.id == selectedIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                            .then(
                                if (isAkira && selected) {
                                    Modifier
                                        .background(AkiraColors.SurfaceContainer)
                                        .akiraLeftAccent(AkiraColors.Primary, 2.dp)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(dest.id) },
                            )
                            .padding(vertical = if (isAkira) 10.dp else 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        Box {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = when {
                                    isAkira && selected -> AkiraColors.Primary
                                    isAkira -> AkiraColors.OnSurfaceVariant
                                    selected -> HyprColors.NavActiveIcon
                                    else -> HyprColors.TextSecondary
                                },
                                modifier = Modifier.size(22.dp),
                            )
                            if (dest.badge > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(6.dp)
                                        .clip(if (isAkira) AkiraShapes.None else CircleShape)
                                        .background(if (isAkira) AkiraColors.Tertiary else HyprColors.BrandStart),
                                )
                            }
                        }
                        if (!isAkira) {
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) HyprColors.TextWhite else HyprColors.TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (isAkira && hasActiveQueue) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(AkiraShapes.Sm)
                        .background(AkiraColors.SurfaceContainer)
                        .border(1.dp, AkiraColors.Secondary, AkiraShapes.Sm)
                        .clickable(onClick = onOpenQueue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AkiraIcons.Queue,
                        contentDescription = "Abrir reproductor / cola",
                        tint = AkiraColors.Secondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

private data class MiniPlayerBodyState(
    val currentItem: VideoItem? = null,
    val isPlaying: Boolean = false,
    val isResolving: Boolean = false,
    val isBuffering: Boolean = false,
)

@Composable
private fun HyprMiniPlayerSlot(
    playerController: dev.jon.hyprtube.player.PlayerController,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: ((VideoItem) -> Unit)? = null,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Only recompose MiniPlayer artwork/title/play-button when non-ticking fields change!
    val bodyState by remember(playerController) {
        playerController.state
            .map { st ->
                MiniPlayerBodyState(
                    currentItem = st.currentItem,
                    isPlaying = st.isPlaying,
                    isResolving = st.isResolving,
                    isBuffering = st.isBuffering,
                )
            }
            .distinctUntilChanged()
    }.collectAsState(initial = MiniPlayerBodyState())

    val item = bodyState.currentItem ?: return
    HyprMiniPlayerView(
        item = item,
        isPlaying = bodyState.isPlaying,
        isResolving = bodyState.isResolving,
        isBuffering = bodyState.isBuffering,
        isFavorite = item.videoId in favoriteIds,
        onToggleFavorite = onToggleFavorite?.let { cb -> { cb(item) } },
        onExpand = onExpand,
        onTogglePlayPause = { playerController.togglePlayPause() },
        onSkipNext = { playerController.skipNext() },
        onSkipPrevious = { playerController.skipPrevious() },
        progressBar = { HyprMiniPlayerProgressSlot(playerController = playerController) },
        modifier = modifier,
    )
}

@Composable
private fun HyprMiniPlayerProgressSlot(
    playerController: dev.jon.hyprtube.player.PlayerController,
) {
    val progress by remember(playerController) {
        playerController.state
            .map { st ->
                if (st.durationMs > 0L) {
                    (st.positionMs.toFloat() / st.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
            .distinctUntilChanged()
    }.collectAsState(initial = 0f)
    HyprProgressBar(
        progress = progress,
        akiraFillColor = AkiraColors.Secondary,
    )
}

/**
 * Lazy-mounts each bottom-bar screen on first visit and keeps its composition, LazyListState, and
 * Skia RenderNode alive in hardware. After first visit, tab switches NEVER recompose, re-measure,
 * or re-record the screen — they only flip `alpha` and `translationX` inside `graphicsLayer`!
 *
 * Keying `mounted` by `themeMode` ensures that switching Ambient <-> Akira <-> Void unmounts
 * off-screen tabs immediately (zero 5-screen synchronous rebuild freeze!) and mounts each
 * screen cleanly on demand while preserving 100% of Coil RAM/disk caches and DB state.
 */
@Composable
private fun LazyKeepAliveTab(
    tabId: Int,
    selectedNavState: IntState,
    themeMode: dev.jon.hyprtube.model.AppThemeMode,
    content: @Composable () -> Unit,
) {
    var mounted by remember(themeMode) { mutableStateOf(false) }
    if (!mounted) {
        if (selectedNavState.intValue == tabId) {
            mounted = true
        } else {
            return
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val visible = selectedNavState.intValue == tabId
                alpha = if (visible) 1f else 0f
                translationX = if (visible) 0f else 100_000f
            },
    ) {
        content()
    }
}

@Composable
private fun MainScreenContent(
    selectedNavState: IntState,
    isWideLayout: Boolean,
    query: String,
    searchMode: SearchMode,
    suggestions: List<String>,
    searchResults: List<VideoItem>,
    isSearching: Boolean,
    searchError: String?,
    recentSearches: List<dev.jon.hyprtube.model.RecentSearch>,
    continueWatching: List<VideoItem>,
    musicItems: List<VideoItem>,
    recommendationFeed: RecommendationFeed,
    isLoadingRecommendations: Boolean,
    libraryRecommendationFeed: RecommendationFeed,
    playerController: dev.jon.hyprtube.player.PlayerController,
    currentPlayingId: String?,
    displayMaxHeight: Int,
    favorites: List<VideoItem>,
    favoriteIds: Set<String>,
    history: List<VideoItem>,
    downloads: List<DownloadTask>,
    importJobs: List<PlaylistImportJob>,
    onlinePlaylists: List<OnlinePlaylist>,
    observeImportTracks: (String) -> Flow<List<PlaylistImportTrack>>,
    openOfflinePlaylistId: String?,
    onOpenOfflinePlaylistIdConsumed: () -> Unit,
    openLibraryTabOverride: Int?,
    onOpenLibraryTabConsumed: () -> Unit,
    localState: LocalMediaState,
    localPlaylists: List<LocalPlaylist>,
    settings: AppSettings,
    stats: StorageStats,
    bottomPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelectMode: (SearchMode) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPasteUrl: () -> Unit,
    onDeleteRecent: (String) -> Unit,
    onRefreshRecommendations: () -> Unit,
    onPlayItem: (VideoItem) -> Unit,
    onPlayAllFavorites: (Boolean) -> Unit,
    onEnqueueAllRelated: (List<VideoItem>) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onEnqueue: (VideoItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onOpenFolderScanner: () -> Unit,
    onOpenSortSheet: () -> Unit,
    onOpenLocalTrackMenu: (VideoItem, () -> Unit) -> Unit,
    onRescanOffline: () -> Unit,
    onPlayOfflineQueue: (List<VideoItem>, Int, Boolean, Boolean) -> Unit,
    onPlayOfflineSong: (List<VideoItem>, Int) -> Unit,
    onOpenLocalPlaylist: (List<VideoItem>, Int, Boolean, String, String) -> Unit,
    onOpenImportOnline: () -> Unit,
    onOpenImportOffline: () -> Unit,
    onPlayOnlinePlaylist: (OnlinePlaylist, Int, Boolean) -> Unit,
    onConvertOnlineToOffline: (OnlinePlaylist) -> Unit,
    onConvertOfflineToOnline: (LocalPlaylist) -> Unit,
    onRenameOnlinePlaylist: (OnlinePlaylist) -> Unit,
    onDeleteOnlinePlaylist: (OnlinePlaylist) -> Unit,
    onRemoveOnlineTrack: (String, String) -> Unit,
    onChooseOnlineManualMatch: (OnlinePlaylistTrack) -> Unit,
    onEnsureOnlinePlaylistMetadata: (OnlinePlaylist) -> Unit,
    onOpenPendingTrack: (PlaylistImportTrack) -> Unit,
    onPauseImportJob: (String) -> Unit,
    onResumeImportJob: (String) -> Unit,
    onRetryFailedImportJob: (String) -> Unit,
    onCancelImportJob: (String) -> Unit,
    onHideImportJob: (String) -> Unit,
    onOpenImportedPlaylistOffline: (String) -> Unit,
    onConvertImportPlaylistToOnline: (String) -> Unit,
    onPrioritizeImportTrack: (String) -> Unit,
    onOpenImportTrackManualMatch: (PlaylistImportTrack) -> Unit,
    onPlayImportTrackOffline: (PlaylistImportTrack) -> Unit,
    onOpenDownloadsTab: () -> Unit,
    onPlayLocalVideo: (VideoItem) -> Unit,
    onEnqueueAllOffline: (List<VideoItem>) -> Unit,
    onOpenSaveToPlaylist: (List<VideoItem>) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onOpenRenamePlaylist: (LocalPlaylist) -> Unit,
    onDeletePlaylist: (LocalPlaylist) -> Unit,
    onOpenAddTracksToPlaylist: (LocalPlaylist) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onReorderPlaylist: (String, List<String>) -> Unit,
    onCancelDownload: (String) -> Unit,
    onRetryDownload: (DownloadTask) -> Unit,
    onPlayDownloadedOffline: (DownloadTask) -> Unit,
    onOpenDownload: (DownloadTask) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onClearFinishedDownloads: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    updateState: UpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenLicenses: () -> Unit,
    showEqualizerInSettings: Boolean = false,
    onOpenEqualizer: () -> Unit = {},
    onCloseEqualizer: () -> Unit = {},
    onPreviewEqualizerLive: (Boolean, List<Int>, Int) -> Unit = { _, _, _ -> },
    onCommitEqualizer: (dev.jon.hyprtube.model.EqualizerConfig) -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    sleepTimerLabel: String = "OFF",
    onQuickDownloadUrl: (String) -> Unit = {},
    onNavigateOffline: () -> Unit = {},
    onNavigateLibrary: () -> Unit = {},
    onOpenQueue: (() -> Unit)? = null,
) {
    val isOfflineActiveProvider = remember(selectedNavState) {
        { selectedNavState.intValue == NAV_OFFLINE }
    }
    val activeThemeMode = LocalHyprThemeMode.current

    Box(modifier = Modifier.fillMaxSize()) {
        LazyKeepAliveTab(tabId = NAV_EXPLORE, selectedNavState = selectedNavState, themeMode = activeThemeMode) {
            ExploreScreen(
                isWideLayout = isWideLayout,
                query = query,
                searchMode = searchMode,
                suggestions = suggestions,
                results = searchResults,
                isSearching = isSearching,
                searchError = searchError,
                recentSearches = recentSearches,
                continueWatching = continueWatching,
                musicItems = musicItems,
                recommendationFeed = recommendationFeed,
                isLoadingRecommendations = isLoadingRecommendations,
                favoriteIds = favoriteIds,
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
                onOpenImportPlaylist = onOpenImportOnline,
                favoritesCount = favorites.size,
                offlineCount = localState.audioTracks.size + localState.appVideos.size,
                localPlaylists = localPlaylists,
                onlinePlaylists = onlinePlaylists,
                onShuffleFavorites = { onPlayAllFavorites(true) },
                onNavigateOffline = onNavigateOffline,
                onNavigateLibrary = onNavigateLibrary,
                onOpenOfflinePlaylistId = onOpenImportedPlaylistOffline,
                onPlayOnlinePlaylist = { opl -> onPlayOnlinePlaylist(opl, 0, false) },
                onOpenQueue = onOpenQueue,
                bottomInsetPadding = bottomPadding,
            )
        }

        LazyKeepAliveTab(tabId = NAV_OFFLINE, selectedNavState = selectedNavState, themeMode = activeThemeMode) {
            OfflineScreen(
                isWideLayout = isWideLayout,
                isActiveTabProvider = isOfflineActiveProvider,
                localState = localState,
                settings = settings,
                playlists = localPlaylists,
                importJobs = importJobs,
                observeImportTracks = observeImportTracks,
                openPlaylistIdOverride = openOfflinePlaylistId,
                onOpenPlaylistIdConsumed = onOpenOfflinePlaylistIdConsumed,
                favorites = favorites,
                favoriteIds = favoriteIds,
                currentPlayingId = currentPlayingId,
                onRequestMediaPermission = onRequestMediaPermissions,
                onOpenFolderScanner = onOpenFolderScanner,
                onOpenSortSheet = onOpenSortSheet,
                onOpenTrackMenu = onOpenLocalTrackMenu,
                onRescanNow = onRescanOffline,
                onPlayQueue = onPlayOfflineQueue,
                onPlayOfflineSong = onPlayOfflineSong,
                onOpenLocalPlaylist = onOpenLocalPlaylist,
                onPlayLocalVideo = onPlayLocalVideo,
                onPlayNext = onPlayNext,
                onEnqueue = onEnqueue,
                onEnqueueAll = onEnqueueAllOffline,
                onToggleFavorite = onToggleFavorite,
                onOpenSaveToPlaylist = onOpenSaveToPlaylist,
                onOpenCreatePlaylist = onOpenCreatePlaylist,
                onOpenImportPlaylist = onOpenImportOffline,
                onConvertPlaylistToOnline = onConvertOfflineToOnline,
                onOpenPendingTrack = onOpenPendingTrack,
                onPauseImportJob = onPauseImportJob,
                onResumeImportJob = onResumeImportJob,
                onRetryFailedImportJob = onRetryFailedImportJob,
                onOpenDownloads = onOpenDownloadsTab,
                onOpenRenamePlaylist = onOpenRenamePlaylist,
                onDeletePlaylist = onDeletePlaylist,
                onOpenAddTracksToPlaylist = onOpenAddTracksToPlaylist,
                onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
                onReorderPlaylist = onReorderPlaylist,
                onOpenQueue = onOpenQueue,
                bottomInsetPadding = bottomPadding,
            )
        }

        LazyKeepAliveTab(tabId = NAV_LIBRARY, selectedNavState = selectedNavState, themeMode = activeThemeMode) {
            val liveRelated by remember(playerController) {
                playerController.state
                    .map { it.relatedItems }
                    .distinctUntilChanged()
            }.collectAsState(initial = emptyList())
            val mergedRelated = remember(liveRelated, libraryRecommendationFeed.items) {
                if (liveRelated.isNotEmpty()) {
                    (liveRelated.take(8) + libraryRecommendationFeed.items)
                        .distinctBy { it.videoId }
                        .take(15)
                } else {
                    libraryRecommendationFeed.items.take(15)
                }
            }
            LibraryScreen(
                related = mergedRelated,
                relatedSubtitle = libraryRecommendationFeed.subtitle,
                favorites = favorites,
                history = history,
                onlinePlaylists = onlinePlaylists,
                favoriteIds = favoriteIds,
                currentPlayingId = currentPlayingId,
                onPlayItem = onPlayItem,
                onPlayAllFavorites = onPlayAllFavorites,
                onEnqueueAllRelated = { onEnqueueAllRelated(mergedRelated) },
                onRefreshRelated = onRefreshRecommendations,
                onPlayNext = onPlayNext,
                onEnqueue = onEnqueue,
                onToggleFavorite = onToggleFavorite,
                onDownload = onDownload,
                onShare = onShare,
                onClearHistory = onClearHistory,
                onOpenImportOnline = onOpenImportOnline,
                onPlayOnlinePlaylist = onPlayOnlinePlaylist,
                onConvertOnlineToOffline = onConvertOnlineToOffline,
                onRenameOnlinePlaylist = onRenameOnlinePlaylist,
                onDeleteOnlinePlaylist = onDeleteOnlinePlaylist,
                onRemoveOnlineTrack = onRemoveOnlineTrack,
                onChooseOnlineManualMatch = onChooseOnlineManualMatch,
                onEnsureOnlinePlaylistMetadata = onEnsureOnlinePlaylistMetadata,
                initialTabOverride = openLibraryTabOverride,
                onInitialTabConsumed = onOpenLibraryTabConsumed,
                localPlaylists = localPlaylists,
                onOpenCreatePlaylist = onOpenCreatePlaylist,
                onConvertLocalToOnline = onConvertOfflineToOnline,
                onOpenLocalPlaylistInOffline = onOpenImportedPlaylistOffline,
                onOpenQueue = onOpenQueue,
                bottomInsetPadding = bottomPadding,
            )
        }

        LazyKeepAliveTab(tabId = NAV_DOWNLOADS, selectedNavState = selectedNavState, themeMode = activeThemeMode) {
            DownloadsScreen(
                tasks = downloads,
                importJobs = importJobs,
                observeImportTracks = observeImportTracks,
                onCancel = onCancelDownload,
                onRetry = onRetryDownload,
                onPlayOffline = onPlayDownloadedOffline,
                onOpen = onOpenDownload,
                onDelete = onDeleteDownload,
                onClearFinished = onClearFinishedDownloads,
                onPauseImportJob = onPauseImportJob,
                onResumeImportJob = onResumeImportJob,
                onRetryFailedImportJob = onRetryFailedImportJob,
                onCancelImportJob = onCancelImportJob,
                onHideImportJob = onHideImportJob,
                onOpenImportedPlaylistOffline = onOpenImportedPlaylistOffline,
                onConvertImportPlaylistToOnline = onConvertImportPlaylistToOnline,
                onPrioritizeImportTrack = onPrioritizeImportTrack,
                onOpenImportTrackManualMatch = onOpenImportTrackManualMatch,
                onPlayImportTrackOffline = onPlayImportTrackOffline,
                onQuickDownloadUrl = onQuickDownloadUrl,
                onOpenQueue = onOpenQueue,
                bottomInsetPadding = bottomPadding,
            )
        }

        LazyKeepAliveTab(tabId = NAV_SETTINGS, selectedNavState = selectedNavState, themeMode = activeThemeMode) {
            if (showEqualizerInSettings) {
                EqualizerSettingsScreen(
                    config = settings.equalizer,
                    onLivePreview = onPreviewEqualizerLive,
                    onCommitConfig = onCommitEqualizer,
                    onBack = onCloseEqualizer,
                    bottomInsetPadding = bottomPadding,
                )
            } else {
                SettingsScreen(
                    settings = settings,
                    stats = stats,
                    localState = localState,
                    displayMaxHeight = displayMaxHeight,
                    updateState = updateState,
                    onUpdateSettings = onUpdateSettings,
                    onCheckForUpdates = onCheckForUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onInstallUpdate = onInstallUpdate,
                    onCancelUpdateDownload = onCancelUpdateDownload,
                    onOpenFolderScanner = onOpenFolderScanner,
                    onRescanOffline = onRescanOffline,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onClearCache = onClearCache,
                    onClearHistory = onClearHistory,
                    onOpenLicenses = onOpenLicenses,
                    onOpenEqualizer = onOpenEqualizer,
                    onOpenSleepTimer = onOpenSleepTimer,
                    sleepTimerLabel = sleepTimerLabel,
                    onOpenQueue = onOpenQueue,
                    bottomInsetPadding = bottomPadding,
                )
            }
        }
    }
}
