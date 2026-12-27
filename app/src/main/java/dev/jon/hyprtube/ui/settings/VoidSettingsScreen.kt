package dev.jon.hyprtube.ui.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.local.LocalMediaState
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.AppThemeMode
import dev.jon.hyprtube.model.StorageStats
import dev.jon.hyprtube.ui.components.VoidChevronRightIcon
import dev.jon.hyprtube.ui.components.VoidEditorialHeader
import dev.jon.hyprtube.ui.components.VoidTogglePill
import dev.jon.hyprtube.ui.components.voidGroupedRowSurface
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import dev.jon.hyprtube.update.UpdatePhase
import dev.jon.hyprtube.update.UpdateState

private val VoidSetTitleNormalStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface)
private val VoidSetTitleErrorStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.Error)
private val VoidSetSubActiveStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.Secondary)
private val VoidSetSubMutedStyle = VoidTextStyles.LabelXs.copy(color = VoidColors.OnSurfaceVariant)
private val VoidSetTrailingNormalStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.Secondary)
private val VoidSetTrailingErrorStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.Error)

/**
 * Exact Jetpack Compose translation of `hyprtube_ajustes_bento/code.html`:
 * Editorial Header (`HYPRTUBE • SISTEMA` / `"Ajustes"`),
 * Unified linear tonal groups (`rounded-xl bg-surface-container-low divide-y divide-outline-variant`),
 * 3-column Theme Mode Selector (`Void Bento | Ambient | Akira HUD`),
 * and 100% of HyprTube's real settings wired live!
 */
@Composable
fun VoidSettingsScreen(
    settings: AppSettings,
    stats: StorageStats,
    localState: LocalMediaState,
    displayMaxHeight: Int,
    sleepTimerLabel: String,
    updateState: UpdateState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onOpenFolderScanner: () -> Unit,
    onRescanOffline: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenLicenses: () -> Unit,
    bottomInsetPadding: PaddingValues,
) {
    val layout = LocalHyprLayout.current
    var fallbackDraft by remember(settings.fallbackInstanceUrl) { mutableStateOf(settings.fallbackInstanceUrl) }
    var fadeMsDraft by remember(settings.pauseFadeDurationMs) {
        mutableFloatStateOf(settings.pauseFadeDurationMs.coerceIn(200, 700).toFloat())
    }
    var showQualitySelector by remember { mutableStateOf(false) }

    val qualityLabel = when (settings.preferredQuality) {
        "auto" -> "Auto (${displayMaxHeight}p)"
        "2160" -> "4K"
        "1440" -> "2K"
        else -> "${settings.preferredQuality}p"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        VoidEditorialHeader(
            tag = "CONFIGURACIÓN",
            dotColor = VoidColors.OnSurface,
            title = "Ajustes",
        )

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val listMod = if (layout.settingsMaxWidth != Dp.Unspecified) {
                Modifier.widthIn(max = layout.settingsMaxWidth).fillMaxSize()
            } else {
                Modifier.fillMaxSize()
            }

            LazyColumn(
                modifier = listMod,
                contentPadding = PaddingValues(
                    start = VoidDimens.PageMargin,
                    end = VoidDimens.PageMargin,
                    bottom = bottomInsetPadding.calculateBottomPadding() + 24.dp,
                ),
            ) {
                // 1. General (virtualized row-by-row for instant first-frame open!)
                item(key = "void_hdr_general", contentType = "sec_hdr") {
                    Text(
                        text = "General",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                if (BuildConfig.ENABLE_DOWNLOADS) {
                    item(key = "void_set_wifi", contentType = "toggle") {
                        VoidSettingsToggleRow(
                            title = "Solo Wi-Fi",
                            checked = settings.wifiOnlyDownloads,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(wifiOnlyDownloads = v) } },
                            isFirst = true,
                            isLast = false,
                        )
                    }
                }
                item(key = "void_set_audio_only", contentType = "toggle") {
                    VoidSettingsToggleRow(
                        title = "Solo música por defecto",
                        checked = settings.audioOnly,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(audioOnly = v) } },
                        isFirst = !BuildConfig.ENABLE_DOWNLOADS,
                        isLast = false,
                    )
                }
                item(key = "void_set_quality", contentType = "value_expand") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .voidGroupedRowSurface(isFirst = false, isLast = false),
                    ) {
                        VoidSettingsValueRow(
                            title = "Calidad de video",
                            subtitle = "PREFERIDA EN WI-FI",
                            trailingText = qualityLabel,
                            onClick = { showQualitySelector = !showQualitySelector },
                            applyGroupSurface = false,
                        )
                        AnimatedVisibility(visible = showQualitySelector) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    "auto" to "Auto",
                                    "1080" to "1080p",
                                    "720" to "720p",
                                    "480" to "480p",
                                    "360" to "360p",
                                    "1440" to "2K",
                                    "2160" to "4K",
                                ).forEach { (q, lbl) ->
                                    val sel = settings.preferredQuality == q
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (sel) VoidColors.Primary else VoidColors.SurfaceContainer)
                                            .clickable { onUpdateSettings { it.copy(preferredQuality = q) } }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = VoidTextStyles.LabelXs,
                                            color = if (sel) VoidColors.OnPrimary else VoidColors.Secondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "void_set_sb", contentType = "toggle") {
                    VoidSettingsToggleRow(
                        title = "SponsorBlock",
                        checked = settings.sponsorBlockEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(sponsorBlockEnabled = v) } },
                        isFirst = false,
                        isLast = false,
                    )
                }
                item(key = "void_set_resume", contentType = "toggle") {
                    VoidSettingsToggleRow(
                        title = "Reanudar donde lo dejaste",
                        checked = settings.resumePlayback,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(resumePlayback = v) } },
                        isFirst = false,
                        isLast = false,
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    item(key = "void_set_pip", contentType = "toggle") {
                        VoidSettingsToggleRow(
                            title = "PiP automático",
                            checked = settings.pipAutoEnter,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(pipAutoEnter = v) } },
                            isFirst = false,
                            isLast = false,
                        )
                    }
                }
                item(key = "void_set_autoplay", contentType = "toggle") {
                    VoidSettingsToggleRow(
                        title = "Autoplay de relacionados",
                        checked = settings.autoplayRelated,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoplayRelated = v) } },
                        isFirst = false,
                        isLast = true,
                    )
                }

                // 2. Theme Mode Selector (V6) — 3-Column Grid (`Void Bento | Ambient | Akira HUD`)
                item(key = "void_sec_theme", contentType = "theme_picker") {
                    Column(
                        modifier = Modifier.padding(top = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Apariencia", style = VoidTextStyles.HeadlineSm, color = VoidColors.OnSurface)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                AppThemeMode.VOID to "Void Bento",
                                AppThemeMode.AMBIENT to "Ambient",
                                AppThemeMode.AKIRA to "Akira HUD",
                            ).forEach { (mode, label) ->
                                val selected = settings.themeMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                        .clip(VoidShapes.Xl)
                                        .background(if (selected) VoidColors.Primary else VoidColors.SurfaceContainerLow)
                                        .then(
                                            if (!selected) Modifier.border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                                            else Modifier
                                        )
                                        .clickable { onUpdateSettings { it.copy(themeMode = mode) } }
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = VoidTextStyles.LabelSm,
                                        color = if (selected) VoidColors.OnPrimary else VoidColors.Secondary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Audio y motor
                item(key = "void_hdr_audio", contentType = "sec_hdr") {
                    Text(
                        text = "Audio y reproducción",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                    )
                }
                item(key = "void_set_eq", contentType = "chevron") {
                    val eq = settings.equalizer
                    val eqSub = if (eq.enabled) {
                        val activeName = (eq.activeDisplayName ?: "Personalizado").uppercase()
                        if (eq.bassBoost > 0) "ACTIVO · $activeName · GRAVES ${eq.bassBoost}%" else "ACTIVO · $activeName"
                    } else {
                        "APAGADO · ${eq.profiles.size} ${if (eq.profiles.size == 1) "PERFIL" else "PERFILES"}"
                    }
                    VoidSettingsChevronRow(
                        title = "Ecualizador",
                        subtitle = eqSub,
                        onClick = onOpenEqualizer,
                        isFirst = true,
                        isLast = false,
                    )
                }
                item(key = "void_set_fade", contentType = "toggle_expand") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .voidGroupedRowSurface(isFirst = false, isLast = false),
                    ) {
                        VoidSettingsToggleRow(
                            title = "Pausa con desvanecimiento",
                            customSubtitle = if (settings.pauseFadeEnabled) "${fadeMsDraft.toInt()} MS SUAVE" else "INACTIVO",
                            checked = settings.pauseFadeEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(pauseFadeEnabled = v) } },
                            applyGroupSurface = false,
                        )
                        AnimatedVisibility(visible = settings.pauseFadeEnabled) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(VoidColors.SurfaceContainer)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("DURACIÓN", style = VoidTextStyles.LabelXs, color = VoidColors.OnSurfaceVariant)
                                    Text("${fadeMsDraft.toInt()} ms", style = VoidTextStyles.LabelXs, color = VoidColors.Primary)
                                }
                                Slider(
                                    value = fadeMsDraft,
                                    onValueChange = { raw ->
                                        fadeMsDraft = ((raw / 25f).toInt() * 25).coerceIn(200, 700).toFloat()
                                    },
                                    onValueChangeFinished = {
                                        onUpdateSettings { it.copy(pauseFadeDurationMs = fadeMsDraft.toInt().coerceIn(200, 700)) }
                                    },
                                    valueRange = 200f..700f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = VoidColors.Primary,
                                        activeTrackColor = VoidColors.Primary,
                                        inactiveTrackColor = VoidColors.SurfaceContainerHighest,
                                    ),
                                )
                            }
                        }
                    }
                }
                item(key = "void_set_timer", contentType = "value") {
                    VoidSettingsValueRow(
                        title = "Temporizador",
                        subtitle = "APAGADO AUTOMÁTICO",
                        trailingText = sleepTimerLabel,
                        onClick = onOpenSleepTimer,
                        isFirst = false,
                        isLast = false,
                    )
                }
                item(key = "void_set_bt", contentType = "toggle") {
                    VoidSettingsToggleRow(
                        title = "Ignorar botones Bluetooth",
                        checked = settings.ignoreBluetoothButtons,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(ignoreBluetoothButtons = v) } },
                        isFirst = false,
                        isLast = true,
                    )
                }

                // 4. Datos, red y carpetas locales
                item(key = "void_hdr_net", contentType = "sec_hdr") {
                    Text(
                        text = "Red y archivos locales",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                    )
                }
                item(key = "void_set_datasaver", contentType = "toggle_expand") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .voidGroupedRowSurface(isFirst = true, isLast = false),
                    ) {
                        VoidSettingsToggleRow(
                            title = "Ahorro de datos móviles",
                            checked = settings.dataSaverEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(dataSaverEnabled = v) } },
                            applyGroupSurface = false,
                        )
                        AnimatedVisibility(visible = settings.dataSaverEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf("480" to "480p", "360" to "360p", "audio_only" to "Solo Música").forEach { (q, lbl) ->
                                    val sel = settings.mobileDataQuality == q
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (sel) VoidColors.Primary else VoidColors.SurfaceContainer)
                                            .clickable { onUpdateSettings { it.copy(mobileDataQuality = q) } }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = VoidTextStyles.LabelXs,
                                            color = if (sel) VoidColors.OnPrimary else VoidColors.Secondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "void_set_folders", contentType = "chevron") {
                    val activeFolders = remember(localState.folders) { localState.folders.count { it.isEnabled } }
                    VoidSettingsChevronRow(
                        title = "Carpetas locales",
                        subtitle = "${localState.audioTracks.size} PISTAS · $activeFolders CARPETAS ACTIVAS",
                        onClick = onOpenFolderScanner,
                        isFirst = false,
                        isLast = false,
                    )
                }
                item(key = "void_set_rescan", contentType = "chevron") {
                    VoidSettingsChevronRow(
                        title = "Re-escanear archivos locales",
                        subtitle = if (localState.isScanning) "ESCANEANDO..." else "ACTUALIZAR MÚSICA Y VIDEOS LOCALES",
                        onClick = onRescanOffline,
                        isFirst = false,
                        isLast = false,
                    )
                }
                item(key = "void_set_fallback", contentType = "fallback_input") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .voidGroupedRowSurface(isFirst = false, isLast = true)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Instancia Fallback (Piped / Invidious)", style = VoidTextStyles.TitleMd, color = VoidColors.OnSurface)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(VoidShapes.Lg)
                                    .background(VoidColors.SurfaceContainer)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (fallbackDraft.isEmpty()) {
                                    Text(
                                        text = "https://pipedapi.ejemplo.org",
                                        style = VoidTextStyles.BodyMd,
                                        color = VoidColors.OnSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = fallbackDraft,
                                    onValueChange = { fallbackDraft = it },
                                    singleLine = true,
                                    textStyle = VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface),
                                    cursorBrush = SolidColor(VoidColors.Primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(CircleShape)
                                    .background(VoidColors.Primary)
                                    .clickable { onUpdateSettings { it.copy(fallbackInstanceUrl = fallbackDraft.trim()) } }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Guardar", style = VoidTextStyles.LabelXs, color = VoidColors.OnPrimary)
                            }
                        }
                    }
                }

                // 5. Almacenamiento y respaldo
                item(key = "void_hdr_storage", contentType = "sec_hdr") {
                    Text(
                        text = "Almacenamiento",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                    )
                }
                item(key = "void_set_battery", contentType = "chevron") {
                    VoidSettingsChevronRow(
                        title = "Batería sin restricción",
                        subtitle = "EVITAR CORTES EN 2º PLANO",
                        onClick = onOpenBatterySettings,
                        isFirst = true,
                        isLast = false,
                    )
                }
                item(key = "void_set_export", contentType = "chevron") {
                    VoidSettingsChevronRow(
                        title = "Exportar copia (.json)",
                        subtitle = "${stats.favoritesCount} FAVS · ${stats.historyCount} HISTORIAL",
                        onClick = onExportBackup,
                        isFirst = false,
                        isLast = false,
                    )
                }
                item(key = "void_set_import", contentType = "chevron") {
                    VoidSettingsChevronRow(
                        title = "Importar copia (.json)",
                        subtitle = "RESTAURAR LISTAS Y AJUSTES",
                        onClick = onImportBackup,
                        isFirst = false,
                        isLast = false,
                    )
                }
                item(key = "void_set_cache", contentType = "value") {
                    VoidSettingsValueRow(
                        title = "Limpiar caché temporal",
                        subtitle = "${stats.apiCacheCount} ENTRADAS EN CACHÉ",
                        trailingText = "Limpiar",
                        isError = true,
                        onClick = onClearCache,
                        isFirst = false,
                        isLast = false,
                    )
                }
                item(key = "void_set_clear_hist", contentType = "value") {
                    VoidSettingsValueRow(
                        title = "Borrar historial",
                        subtitle = "${stats.historyCount} RECIENTES GUARDADOS",
                        trailingText = "Borrar",
                        isError = true,
                        onClick = onClearHistory,
                        isFirst = false,
                        isLast = true,
                    )
                }

                // 6. Actualizaciones automáticas (GitHub)
                item(key = "void_hdr_updates", contentType = "sec_hdr") {
                    Text(
                        text = "Actualizaciones",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                    )
                }
                item(key = "void_set_auto_update", contentType = "toggle") {
                    VoidSettingsToggleRow(
                        title = "Actualizaciones automáticas",
                        customSubtitle = if (settings.autoUpdateEnabled) "GITHUB RELEASES · ACTIVO" else "DESACTIVADO",
                        checked = settings.autoUpdateEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoUpdateEnabled = v) } },
                        isFirst = true,
                        isLast = false,
                    )
                }
                if (settings.autoUpdateEnabled) {
                    item(key = "void_set_update_wifi", contentType = "toggle") {
                        VoidSettingsToggleRow(
                            title = "Descargar updates solo en Wi-Fi",
                            checked = settings.autoUpdateWifiOnly,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoUpdateWifiOnly = v) } },
                            isFirst = false,
                            isLast = false,
                        )
                    }
                }
                item(key = "void_set_update_action", contentType = "update_action") {
                    val pct = (updateState.progress * 100f).toInt().coerceIn(0, 100)
                    val subtitle = when (updateState.phase) {
                        UpdatePhase.IDLE -> "INSTALADA V${BuildConfig.VERSION_NAME} (BUILD ${BuildConfig.VERSION_CODE})"
                        UpdatePhase.CHECKING -> "COMPROBANDO GITHUB RELEASES..."
                        UpdatePhase.UP_TO_DATE -> "AL DÍA · V${BuildConfig.VERSION_NAME}"
                        UpdatePhase.AVAILABLE -> "NUEVA V${updateState.release?.versionName ?: ""} DISPONIBLE"
                        UpdatePhase.DOWNLOADING -> "DESCARGANDO V${updateState.release?.versionName ?: ""} · $pct%"
                        UpdatePhase.READY -> "V${updateState.release?.versionName ?: ""} LISTA · SE BORRA AL ACTUALIZAR"
                        UpdatePhase.ERROR -> (updateState.errorMessage ?: "ERROR DE CONEXIÓN").uppercase()
                    }
                    val (title, trailing, clickAction) = when (updateState.phase) {
                        UpdatePhase.READY -> Triple("Instalar actualización", "Actualizar", onInstallUpdate)
                        UpdatePhase.AVAILABLE -> Triple("Descargar actualización", "Descargar", onDownloadUpdate)
                        UpdatePhase.DOWNLOADING -> Triple("Descargando APK universal", "Cancelar", onCancelUpdateDownload)
                        UpdatePhase.CHECKING -> Triple("Buscando en GitHub", "...", {})
                        else -> Triple("Buscar actualizaciones", "Comprobar", onCheckForUpdates)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .voidGroupedRowSurface(isFirst = false, isLast = true),
                    ) {
                        VoidSettingsValueRow(
                            title = title,
                            subtitle = subtitle,
                            trailingText = trailing,
                            isError = updateState.phase == UpdatePhase.ERROR || updateState.phase == UpdatePhase.DOWNLOADING,
                            onClick = clickAction,
                            applyGroupSurface = false,
                        )
                        if (updateState.phase == UpdatePhase.DOWNLOADING) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(VoidColors.SurfaceContainer),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(updateState.progress.coerceIn(0.03f, 1f))
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(VoidColors.Primary),
                                )
                            }
                        }
                    }
                }

                // 7. Acerca de y licencias
                item(key = "void_hdr_about", contentType = "sec_hdr") {
                    Text(
                        text = "Acerca de",
                        style = VoidTextStyles.HeadlineSm,
                        color = VoidColors.OnSurface,
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                    )
                }
                item(key = "void_set_licenses", contentType = "chevron") {
                    VoidSettingsChevronRow(
                        title = "Licencias Open Source",
                        subtitle = "HYPRTUBE GPLV3 · 100% LOCAL SIN TELEMETRÍA",
                        onClick = onOpenLicenses,
                        isFirst = true,
                        isLast = true,
                    )
                }
                item(key = "void_set_version", contentType = "version") {
                    Text(
                        text = "HyprTube Android ${BuildConfig.VERSION_NAME} · API ${Build.VERSION.SDK_INT} (${Build.MODEL})",
                        style = VoidTextStyles.LabelXs,
                        color = VoidColors.OnSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VoidSettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    customSubtitle: String? = null,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    applyGroupSurface: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (applyGroupSurface) Modifier.voidGroupedRowSurface(isFirst = isFirst, isLast = isLast) else Modifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = title,
                style = VoidSetTitleNormalStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = customSubtitle ?: if (checked) "ACTIVADO" else "INACTIVO",
                style = if (checked) VoidSetSubActiveStyle else VoidSetSubMutedStyle,
                maxLines = 1,
            )
        }
        VoidTogglePill(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun VoidSettingsValueRow(
    title: String,
    subtitle: String,
    trailingText: String,
    onClick: () -> Unit,
    isError: Boolean = false,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    applyGroupSurface: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (applyGroupSurface) Modifier.voidGroupedRowSurface(isFirst = isFirst, isLast = isLast) else Modifier)
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = title,
                style = if (isError) VoidSetTitleErrorStyle else VoidSetTitleNormalStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = subtitle,
                style = VoidSetSubMutedStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicText(
            text = trailingText,
            style = if (isError) VoidSetTrailingErrorStyle else VoidSetTrailingNormalStyle,
            maxLines = 1,
        )
    }
}

@Composable
private fun VoidSettingsChevronRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    isFirst: Boolean = false,
    isLast: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .voidGroupedRowSurface(isFirst = isFirst, isLast = isLast)
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = title,
                style = VoidSetTitleNormalStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = subtitle,
                style = VoidSetSubMutedStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        VoidChevronRightIcon()
    }
}
