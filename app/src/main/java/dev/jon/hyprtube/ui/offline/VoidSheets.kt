package dev.jon.hyprtube.ui.offline

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.download.TrackDedupIndex
import dev.jon.hyprtube.extractor.SpotifyPlaylistFetcher
import dev.jon.hyprtube.local.LocalMediaState
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.ExternalPlaylist
import dev.jon.hyprtube.model.LocalFolderInfo
import dev.jon.hyprtube.model.PlaylistDestination
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.ui.components.VoidCircleIconButton
import dev.jon.hyprtube.ui.components.VoidPillButton
import dev.jon.hyprtube.ui.components.VoidSegmentedBar
import dev.jon.hyprtube.ui.components.VoidTogglePill
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Exact Jetpack Compose translation of `hyprtube_carpetas_locales_sheet/code.html`:
 * Void Bottom Sheet with drag handle, `"Carpetas locales"` + active/tracks count + `+ Escanear`,
 * borderless tonal Bento folder rows with circular white checkmarks, audio duration & voice note
 * filters, quick rescan row, and 4/8 thumb action footer (`Cancelar` / `Aplicar carpetas`).
 */
private val VoidFolderTitleActiveStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface)
private val VoidFolderTitleMutedStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurfaceVariant)
private val VoidFolderMetaActiveStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.Secondary)
private val VoidFolderMetaMutedStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.OnSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoidFolderScannerSheet(
    localState: LocalMediaState,
    settings: AppSettings,
    onScanNow: () -> Unit,
    onRequestPermission: () -> Unit,
    onUpdateMinDuration: (Int) -> Unit,
    onToggleExcludeVoiceNotes: (Boolean) -> Unit,
    onToggleFolder: (LocalFolderInfo, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val activeFolders = remember(localState.folders) { localState.folders.count { it.isEnabled } }
    val layout = LocalHyprLayout.current
    val sheetMaxH = (layout.heightDp * 0.86f).coerceAtLeast(320.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VoidColors.Scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = sheetMaxH)
                .clip(VoidShapes.SheetTop)
                .background(VoidColors.SurfaceContainerLow)
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = VoidDimens.PageMargin)
                .padding(top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Drag handle
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Spacer(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Outline),
                )
            }

            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Carpetas locales",
                        style = VoidTextStyles.HeadlineLgMobile,
                        color = VoidColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$activeFolders ACTIVAS · ${localState.audioTracks.size} PISTAS",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.OnSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(CircleShape)
                        .background(VoidColors.SurfaceContainer)
                        .clickable {
                            if (!localState.hasAudioPermission) onRequestPermission()
                            else if (!localState.isScanning) onScanNow()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            !localState.hasAudioPermission -> "Permiso"
                            localState.isScanning -> "Escaneando..."
                            else -> "+ Escanear"
                        },
                        style = VoidTextStyles.LabelSm,
                        color = VoidColors.OnSurface,
                    )
                }
            }

            // Virtualized Folder List + Audio Filters (instant sheet open even with 50+ folders!)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (localState.folders.isEmpty()) {
                    item(key = "folders_empty", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(VoidShapes.Xl)
                                .background(VoidColors.SurfaceContainer)
                                .padding(16.dp),
                        ) {
                            Text(
                                text = if (localState.hasAudioPermission) {
                                    "No se encontraron carpetas con audio. Pulsa + Escanear."
                                } else {
                                    "Concede permiso de almacenamiento para explorar tus carpetas."
                                },
                                style = VoidTextStyles.BodyMd,
                                color = VoidColors.OnSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(
                        items = localState.folders,
                        key = { it.path.ifBlank { it.displayName } },
                        contentType = { "folder_row" },
                    ) { folder ->
                        val enabled = folder.isEnabled
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .clip(VoidShapes.Xl)
                                .background(if (enabled) VoidColors.SurfaceContainer else VoidColors.Background60)
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                    onClick = { onToggleFolder(folder, !enabled) },
                                )
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(VoidShapes.Lg)
                                    .background(if (enabled) VoidColors.SurfaceContainerHigh else VoidColors.SurfaceContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = VoidIcons.Folder,
                                    contentDescription = null,
                                    tint = if (enabled) VoidColors.Primary else VoidColors.OnSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                BasicText(
                                    text = folder.path.ifBlank { folder.displayName },
                                    style = if (enabled) VoidFolderTitleActiveStyle else VoidFolderTitleMutedStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = remember(folder.eligibleCount, enabled, folder.isAutoExcluded) {
                                    buildString {
                                        append("${folder.eligibleCount} pistas")
                                        if (!enabled) append(" · Oculta")
                                        else if (folder.isAutoExcluded) append(" · Incluida manual")
                                    }
                                }
                                BasicText(
                                    text = sub,
                                    style = if (enabled) VoidFolderMetaActiveStyle else VoidFolderMetaMutedStyle,
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (enabled) VoidColors.Primary else VoidColors.SurfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (enabled) {
                                    Icon(
                                        imageVector = VoidIcons.Check,
                                        contentDescription = null,
                                        tint = VoidColors.OnPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Min duration chips
                item(key = "folder_filters", contentType = "filters") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.Background50)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (settings.localMinDurationSec <= 0) {
                                "DURACIÓN MÍNIMA · TODOS LOS AUDIOS"
                            } else {
                                "OMITIR AUDIOS MENORES A ${settings.localMinDurationSec} S"
                            },
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(0 to "Todos", 15 to "15s", 30 to "30s", 45 to "45s", 60 to "60s", 120 to "2m").forEach { (sec, label) ->
                                val selected = settings.localMinDurationSec == sec
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) VoidColors.Primary else VoidColors.SurfaceContainer)
                                        .clickable { onUpdateMinDuration(sec) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = VoidTextStyles.LabelXs,
                                        color = if (selected) VoidColors.OnPrimary else VoidColors.Secondary,
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleExcludeVoiceNotes(!settings.localExcludeVoiceNotes) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Omitir notas de voz y tonos", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface)
                                Text("WHATSAPP · GRABACIONES", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant)
                            }
                            VoidTogglePill(
                                checked = settings.localExcludeVoiceNotes,
                                onCheckedChange = onToggleExcludeVoiceNotes,
                            )
                        }
                    }
                }

                // Quick Rescan Row
                item(key = "folder_rescan", contentType = "rescan") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                            .clip(VoidShapes.Xl)
                            .background(VoidColors.Background50)
                            .clickable { if (!localState.isScanning) onScanNow() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Reescanear biblioteca local",
                            style = VoidTextStyles.LabelSm,
                            color = VoidColors.Secondary,
                        )
                        Text(
                            text = if (localState.isScanning) "Escaneando..." else "Ahora",
                            style = VoidTextStyles.LabelXs,
                            color = VoidColors.OnSurfaceVariant,
                        )
                    }
                }
            }

            // Bottom Thumb Actions (4 / 8 split)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(4f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(VoidColors.SurfaceContainer)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Cancelar", style = VoidTextStyles.LabelSm, color = VoidColors.OnSurface)
                }
                Box(
                    modifier = Modifier
                        .weight(8f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Primary)
                        .clickable {
                            if (localState.hasAudioPermission && !localState.isScanning) onScanNow()
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Aplicar carpetas", style = VoidTextStyles.LabelSm, color = VoidColors.OnPrimary)
                }
            }
        }
    }
}

/**
 * Exact Jetpack Compose translation of `hyprtube_importar_spotify_csv/code.html`:
 * Full-screen Void import screen with Source Switcher (`Enlace Spotify | Archivo CSV`),
 * Spotify URL card + `Pegar`, CSV picker card, Parsed Playlist Preview Bento Card with
 * Match Summary strip (`EMPAREJADAS` / `EN BÓVEDA`), auto-download MP3/M4A toggle + formats,
 * and 4/8 bottom CTA (`Cancelar` / `Importar N pistas`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoidImportPlaylistSheet(
    initialUrl: String,
    initialDestination: PlaylistDestination,
    spotifyFetcher: SpotifyPlaylistFetcher,
    onPreviewOffline: suspend (ExternalPlaylist, Boolean) -> TrackDedupIndex.PreviewResult,
    onConfirmOnline: (external: ExternalPlaylist, customName: String, deduplicateInternal: Boolean) -> Unit,
    onConfirmOffline: (external: ExternalPlaylist, customName: String, mode: DownloadMode, quality: String, deduplicateInternal: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceTab by remember { mutableIntStateOf(0) } // 0 = Spotify URL, 1 = CSV
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var downloadOnImport by remember(initialDestination) {
        mutableStateOf(BuildConfig.ENABLE_DOWNLOADS && initialDestination == PlaylistDestination.OFFLINE)
    }
    var selectedFormatIdx by remember { mutableIntStateOf(0) }
    var deduplicateInternal by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var parsedPlaylist by remember { mutableStateOf<ExternalPlaylist?>(null) }
    var customName by remember { mutableStateOf("") }
    var offlinePreview by remember { mutableStateOf<TrackDedupIndex.PreviewResult?>(null) }

    val formats = remember {
        listOf(
            Triple("MP3 V0", DownloadMode.MP3, "V0"),
            Triple("MP3 320k", DownloadMode.MP3, "320k"),
            Triple("MP3 192k", DownloadMode.MP3, "192k"),
            Triple("MP3 128k", DownloadMode.MP3, "128k"),
            Triple("M4A", DownloadMode.M4A, "best"),
        )
    }

    fun analyzeUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) {
            errorMsg = "Pega un enlace de playlist o álbum de Spotify."
            return
        }
        isLoading = true
        errorMsg = null
        scope.launch {
            try {
                val parsed = spotifyFetcher.fetchFromUrl(trimmed)
                parsedPlaylist = parsed
                customName = parsed.name
                offlinePreview = if (BuildConfig.ENABLE_DOWNLOADS) {
                    runCatching { onPreviewOffline(parsed, deduplicateInternal) }.getOrNull()
                } else {
                    null
                }
            } catch (t: Throwable) {
                parsedPlaylist = null
                offlinePreview = null
                errorMsg = t.message ?: "No se pudo analizar el enlace."
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank() && parsedPlaylist == null && !isLoading) {
            analyzeUrl(initialUrl)
        }
    }

    LaunchedEffect(parsedPlaylist, deduplicateInternal) {
        val pl = parsedPlaylist ?: return@LaunchedEffect
        if (BuildConfig.ENABLE_DOWNLOADS) {
            offlinePreview = runCatching { onPreviewOffline(pl, deduplicateInternal) }.getOrNull()
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isLoading = true
        errorMsg = null
        scope.launch {
            try {
                val (fileName, text) = withContext(Dispatchers.IO) {
                    val displayName = voidQueryDisplayName(context, uri) ?: "Playlist CSV"
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    displayName to content
                }
                val parsed = spotifyFetcher.parseCsvOrPlainText(text, fileName)
                parsedPlaylist = parsed
                customName = parsed.name
            } catch (t: Throwable) {
                parsedPlaylist = null
                errorMsg = t.message ?: "No se pudo leer el archivo CSV / TXT."
            } finally {
                isLoading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = VoidDimens.PageMargin)
            .padding(top = 12.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VoidCircleIconButton(
                icon = VoidIcons.Close,
                contentDescription = "Cerrar importador",
                border = false,
                onClick = onDismiss,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Importar lista",
                    style = VoidTextStyles.HeadlineLgMobile,
                    color = VoidColors.OnSurface,
                )
                Text(
                    text = "SPOTIFY · ARCHIVO CSV",
                    style = VoidTextStyles.LabelXs,
                    color = VoidColors.OnSurfaceVariant,
                )
            }
        }

        // Scrollable Main Import Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Source Switcher
            VoidSegmentedBar(
                options = listOf("Enlace Spotify", "Archivo CSV"),
                selectedIndex = sourceTab,
                onSelect = { sourceTab = it },
                bordered = false,
                minHeight = 36.dp,
            )

            if (sourceTab == 0) {
                // Panel: Spotify URL
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(VoidShapes.Xl)
                        .background(VoidColors.SurfaceContainerLow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "URL DE PLAYLIST PÚBLICA",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.OnSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (urlInput.isEmpty()) {
                                Text(
                                    text = "Pega el enlace de Spotify...",
                                    style = VoidTextStyles.BodyMd,
                                    color = VoidColors.OnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface),
                                cursorBrush = SolidColor(VoidColors.Primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { analyzeUrl(urlInput) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainerHigh)
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                    if (clip.isNotBlank()) {
                                        urlInput = clip
                                        analyzeUrl(clip)
                                    } else {
                                        Toast.makeText(context, "Portapapeles vacío", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Pegar", style = VoidTextStyles.LabelSm, color = VoidColors.OnSurface)
                        }
                    }
                    VoidPillButton(
                        text = if (isLoading) "Analizando..." else "Analizar enlace",
                        primary = parsedPlaylist == null,
                        minHeight = 40.dp,
                        onClick = { if (!isLoading) analyzeUrl(urlInput) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                // Panel: CSV Upload
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(VoidShapes.Xl)
                        .background(VoidColors.SurfaceContainerLow)
                        .clickable {
                            csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                        }
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(VoidColors.SurfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = VoidIcons.Upload,
                            contentDescription = null,
                            tint = VoidColors.Primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text("Seleccionar archivo .csv", style = VoidTextStyles.TitleMd, color = VoidColors.OnSurface)
                    Text("Exportify · TuneMyMusic · Soundiiz", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant)
                }
            }

            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = VoidColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Text("Leyendo metadatos de la lista...", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurfaceVariant)
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(VoidShapes.Lg)
                        .background(VoidColors.Error.copy(alpha = 0.14f))
                        .border(1.dp, VoidColors.Error.copy(alpha = 0.45f), VoidShapes.Lg)
                        .padding(12.dp),
                ) {
                    Text(errorMsg!!, style = VoidTextStyles.BodyMd, color = VoidColors.Error)
                }
            }

            // Parsed Playlist Preview Bento Card
            parsedPlaylist?.let { parsed ->
                val preview = offlinePreview
                val totalDurSec = parsed.tracks.sumOf { it.durationSec.coerceAtLeast(0) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(VoidShapes.Xl)
                        .background(VoidColors.SurfaceContainerLow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (parsed.coverUrl.isNotBlank()) {
                                AsyncImage(
                                    model = parsed.coverUrl,
                                    contentDescription = parsed.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(VoidIcons.Queue, contentDescription = null, tint = VoidColors.Secondary, modifier = Modifier.size(22.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("LISTA DETECTADA", style = VoidTextStyles.LabelXs, color = VoidColors.Success)
                            BasicTextField(
                                value = customName,
                                onValueChange = { customName = it },
                                singleLine = true,
                                textStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface),
                                cursorBrush = SolidColor(VoidColors.Primary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val durLabel = if (totalDurSec > 0) " · ${YouTubeUrlParser.formatDuration(totalDurSec)}" else ""
                            Text(
                                text = "${parsed.tracks.size} pistas$durLabel",
                                style = VoidTextStyles.LabelXs,
                                color = VoidColors.Secondary,
                            )
                        }
                    }

                    // Match Summary Bento Strip (2 cols)
                    val toDownloadCount = preview?.toDownloadCount ?: parsed.tracks.size
                    val localMatchCount = preview?.alreadyOnDevice?.size ?: 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer)
                                .padding(10.dp),
                        ) {
                            Text("EMPAREJADAS", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant)
                            Text(
                                text = "$toDownloadCount YouTube",
                                style = VoidTextStyles.TitleMd,
                                color = VoidColors.OnSurface,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer)
                                .padding(10.dp),
                        ) {
                            Text("YA DESCARGADAS", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant)
                            Text(
                                text = "$localMatchCount Locales",
                                style = VoidTextStyles.TitleMd,
                                color = VoidColors.OnSurface,
                            )
                        }
                    }

                    // Auto-download Toggle Row
                    if (BuildConfig.ENABLE_DOWNLOADS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer)
                                .clickable { downloadOnImport = !downloadOnImport }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Descargar MP3 al importar",
                                style = VoidTextStyles.BodyMd,
                                color = VoidColors.OnSurface,
                            )
                            Text(
                                text = if (downloadOnImport) "ACTIVADO" else "SOLO ONLINE",
                                style = VoidTextStyles.LabelXs,
                                color = if (downloadOnImport) VoidColors.Primary else VoidColors.OnSurfaceVariant,
                            )
                        }

                        if (downloadOnImport) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                formats.forEachIndexed { idx, (label, _, _) ->
                                    val selected = idx == selectedFormatIdx
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (selected) VoidColors.Primary else VoidColors.SurfaceContainer)
                                            .clickable { selectedFormatIdx = idx }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            style = VoidTextStyles.LabelXs,
                                            color = if (selected) VoidColors.OnPrimary else VoidColors.Secondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(VoidShapes.Lg)
                            .background(VoidColors.SurfaceContainer)
                            .clickable { deduplicateInternal = !deduplicateInternal }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Omitir duplicados internos", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary)
                        Text(
                            text = if (deduplicateInternal) "SÍ" else "NO",
                            style = VoidTextStyles.LabelXs,
                            color = if (deduplicateInternal) VoidColors.Primary else VoidColors.OnSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Bottom Thumb CTA (4 / 8 split)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(4f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(VoidColors.SurfaceContainerLow)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("Cancelar", style = VoidTextStyles.LabelSm, color = VoidColors.OnSurface)
            }
            val parsed = parsedPlaylist
            val canConfirm = parsed != null && !isLoading
            Box(
                modifier = Modifier
                    .weight(8f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(if (canConfirm) VoidColors.Primary else VoidColors.SurfaceContainerHigh)
                    .clickable(enabled = canConfirm) {
                        val pl = parsed ?: return@clickable
                        val finalName = customName.trim().ifBlank { pl.name }
                        if (downloadOnImport && BuildConfig.ENABLE_DOWNLOADS) {
                            val (_, mode, qual) = formats[selectedFormatIdx]
                            onConfirmOffline(pl, finalName, mode, qual, deduplicateInternal)
                        } else {
                            onConfirmOnline(pl, finalName, deduplicateInternal)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (parsed != null) "Importar ${parsed.tracks.size} pistas" else "Importar lista",
                    style = VoidTextStyles.LabelSm,
                    color = if (canConfirm) VoidColors.OnPrimary else VoidColors.OnSurfaceVariant,
                )
            }
        }
    }
}

private fun voidQueryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
