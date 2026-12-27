package dev.jon.hyprtube.ui.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.local.LocalMediaState
import dev.jon.hyprtube.model.AppSettings
import dev.jon.hyprtube.model.AppThemeMode
import dev.jon.hyprtube.model.StorageStats
import dev.jon.hyprtube.ui.components.AkiraScreenTitleStrip
import dev.jon.hyprtube.ui.components.AkiraSquareSwitch
import dev.jon.hyprtube.ui.components.AkiraTopBrandHeader
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprBrushes
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.akiraCardSurface
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape
import dev.jon.hyprtube.update.UpdatePhase
import dev.jon.hyprtube.update.UpdateState

@Composable
fun SettingsScreen(
    settings: AppSettings,
    stats: StorageStats,
    localState: LocalMediaState = LocalMediaState(),
    displayMaxHeight: Int = 1080,
    updateState: UpdateState = UpdateState(),
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onOpenFolderScanner: () -> Unit = {},
    onRescanOffline: () -> Unit = {},
    onOpenBatterySettings: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenLicenses: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    sleepTimerLabel: String = "OFF",
    onOpenQueue: (() -> Unit)? = null,
    bottomInsetPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (isVoidTheme()) {
        VoidSettingsScreen(
            settings = settings,
            stats = stats,
            localState = localState,
            displayMaxHeight = displayMaxHeight,
            sleepTimerLabel = sleepTimerLabel,
            updateState = updateState,
            onUpdateSettings = onUpdateSettings,
            onCheckForUpdates = onCheckForUpdates,
            onDownloadUpdate = onDownloadUpdate,
            onInstallUpdate = onInstallUpdate,
            onCancelUpdateDownload = onCancelUpdateDownload,
            onOpenFolderScanner = onOpenFolderScanner,
            onRescanOffline = onRescanOffline,
            onOpenEqualizer = onOpenEqualizer,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenBatterySettings = onOpenBatterySettings,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onClearCache = onClearCache,
            onClearHistory = onClearHistory,
            onOpenLicenses = onOpenLicenses,
            bottomInsetPadding = bottomInsetPadding,
        )
        return
    }
    val isAkira = isAkiraTheme()
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    var fallbackDraft by remember(settings.fallbackInstanceUrl) { mutableStateOf(settings.fallbackInstanceUrl) }
    var fadeMsDraft by remember(settings.pauseFadeDurationMs) {
        mutableFloatStateOf(settings.pauseFadeDurationMs.coerceIn(200, 700).toFloat())
    }
    val layout = LocalHyprLayout.current

    Column(modifier = Modifier.fillMaxSize()) {
        if (isAkira && !layout.useNavRail) {
            AkiraTopBrandHeader(onOpenQueue = onOpenQueue)
        }
    Box(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val listMod = if (layout.settingsMaxWidth != Dp.Unspecified) {
            Modifier
                .widthIn(max = layout.settingsMaxWidth)
                .fillMaxSize()
                .padding(horizontal = layout.screenMarginH)
        } else {
            Modifier
                .fillMaxSize()
                .padding(horizontal = layout.screenMarginH)
        }
        LazyColumn(
            modifier = listMod,
            contentPadding = PaddingValues(
                top = 12.dp,
                bottom = bottomInsetPadding.calculateBottomPadding() + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(HyprDimens.SectionGap),
        ) {
        item(key = "title") {
            if (isAkira) {
                AkiraScreenTitleStrip(
                    title = "AJUSTES",
                    telemetry = "CONFIG // MOTOR V${BuildConfig.VERSION_NAME}",
                    accentColor = AkiraColors.Primary,
                    telemetryColor = AkiraColors.Secondary,
                )
            } else {
                Text(
                    text = "Ajustes",
                    style = MaterialTheme.typography.headlineSmall,
                    color = HyprColors.TextPrimary,
                )
            }
        }

        // 0. Apariencia / Switch de tema (Hypr Ambient <-> HyprTube Akira)
        item(key = "sec_theme_header") {
            if (isAkira) {
                Text(
                    text = "00 // APARIENCIA Y TEMA",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Primary,
                )
            } else {
                Text(
                    text = "Apariencia",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_theme_card") {
            HyprSettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Tema de la interfaz",
                        style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.bodyMedium,
                        color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                    )
                    Text(
                        text = if (isAkira) "CAMBIA ENTRE AMBIENT, AKIRA HUD Y VOID BENTO AL INSTANTE" else "Cambia entre Hypr Ambient, Akira HUD y Void Bento sin perder funciones",
                        style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                        color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeOptionCard(
                        title = "Ambient",
                        subtitle = "Esmeralda",
                        accentColor = HyprColors.BrandStart,
                        selected = settings.themeMode == AppThemeMode.AMBIENT,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.AMBIENT) } },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeOptionCard(
                        title = "Akira",
                        subtitle = "Cyberpunk",
                        accentColor = AkiraColors.Primary,
                        selected = settings.themeMode == AppThemeMode.AKIRA,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.AKIRA) } },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeOptionCard(
                        title = "Void",
                        subtitle = "Bento Dark",
                        accentColor = VoidColors.Primary,
                        selected = settings.themeMode == AppThemeMode.VOID,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.VOID) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 1. Reproducción
        item(key = "sec_playback_header") {
            if (isAkira) {
                Text(
                    text = "01 // REPRODUCCIÓN",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Secondary,
                )
            } else {
                Text(
                    text = "Reproducción",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_playback_card") {
            HyprSettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Calidad preferida (Wi-Fi)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HyprColors.TextPrimary,
                    )
                    Text(
                        text = "Auto limita hasta ${displayMaxHeight}p según tu pantalla",
                        style = MaterialTheme.typography.bodySmall,
                        color = HyprColors.TextSecondary,
                    )
                }
                ChipSelectorRow(
                    options = listOf(
                        "auto" to "Auto",
                        "1080" to "1080p",
                        "720" to "720p",
                        "480" to "480p",
                        "360" to "360p",
                        "1440" to "2K",
                        "2160" to "4K",
                    ),
                    selected = settings.preferredQuality,
                    onSelect = { q -> onUpdateSettings { it.copy(preferredQuality = q) } },
                )
                SettingsToggleRow(
                    title = "Solo música por defecto",
                    subtitle = "Ahorra batería y datos",
                    checked = settings.audioOnly,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(audioOnly = v) } },
                )
                SettingsToggleRow(
                    title = "Reanudar donde lo dejaste",
                    subtitle = "Recuerda la posición",
                    checked = settings.resumePlayback,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(resumePlayback = v) } },
                )
                SettingsToggleRow(
                    title = "SponsorBlock",
                    subtitle = "Salta patrocinios e intros",
                    checked = settings.sponsorBlockEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(sponsorBlockEnabled = v) } },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    SettingsToggleRow(
                        title = "PiP automático",
                        subtitle = "Ventana flotante al salir",
                        checked = settings.pipAutoEnter,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(pipAutoEnter = v) } },
                    )
                }
                SettingsToggleRow(
                    title = "Autoplay de relacionados",
                    subtitle = "Continúa al terminar la cola",
                    checked = settings.autoplayRelated,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoplayRelated = v) } },
                )
                SettingsToggleRow(
                    title = "Pausa con desvanecimiento",
                    subtitle = if (settings.pauseFadeEnabled) {
                        "Reduce el volumen suavemente al pausar (${fadeMsDraft.toInt()} ms)"
                    } else {
                        "Pausa inmediata sin desvanecimiento de audio"
                    },
                    checked = settings.pauseFadeEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(pauseFadeEnabled = v) } },
                )
                AnimatedVisibility(visible = settings.pauseFadeEnabled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isAkira) {
                                    Modifier.akiraCardSurface(
                                        background = AkiraColors.SurfaceContainerLow,
                                        borderColor = AkiraColors.OutlineVariant,
                                    )
                                } else {
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(HyprColors.Background.copy(alpha = 0.65f))
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isAkira) "DURACIÓN DEL DESVANECIMIENTO" else "Duración del desvanecimiento",
                                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                            )
                            Text(
                                text = "${fadeMsDraft.toInt()} ms",
                                style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.labelMedium,
                                color = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                            )
                        }
                        Slider(
                            value = fadeMsDraft,
                            onValueChange = { raw ->
                                // Snap smoothly in 25ms increments within [200, 700]
                                val snapped = ((raw / 25f).toInt() * 25).coerceIn(200, 700)
                                fadeMsDraft = snapped.toFloat()
                            },
                            onValueChangeFinished = {
                                val finalMs = fadeMsDraft.toInt().coerceIn(200, 700)
                                onUpdateSettings { it.copy(pauseFadeDurationMs = finalMs) }
                            },
                            valueRange = 200f..700f,
                            colors = SliderDefaults.colors(
                                thumbColor = if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart,
                                activeTrackColor = if (isAkira) AkiraColors.Primary else HyprColors.BrandStart,
                                inactiveTrackColor = if (isAkira) AkiraColors.SurfaceContainerHighest else HyprColors.ProgressTrack,
                            ),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "200 ms",
                                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.labelSmall,
                                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                            )
                            Text(
                                text = "700 ms",
                                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.labelSmall,
                                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                            )
                        }
                    }
                }
                SettingsToggleRow(
                    title = "Ignorar botones de audífonos Bluetooth",
                    subtitle = "Bloquea pausas y saltos táctiles desde AirPods u otros audífonos",
                    checked = settings.ignoreBluetoothButtons,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(ignoreBluetoothButtons = v) } },
                )
            }
        }

        // 1b. Ecualizador (10 bandas + graves + perfiles propios)
        item(key = "sec_eq_header") {
            if (isAkira) {
                Text(
                    text = "01B // ECUALIZADOR Y PERFILES",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Primary,
                )
            } else {
                Text(
                    text = "Ecualizador",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_eq_card") {
            val eq = settings.equalizer
            val eqSubtitle = buildString {
                if (eq.enabled) {
                    append("Activo · ")
                    append(eq.activeDisplayName ?: "Personalizado")
                    if (eq.bassBoost > 0) append(" · Graves ${eq.bassBoost}%")
                } else {
                    append("Apagado")
                }
                append(" · ${eq.profiles.size} ")
                append(if (eq.profiles.size == 1) "perfil" else "perfiles")
            }
            HyprSettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (isAkira) "ECUALIZADOR 10 BANDAS" else "Ecualizador 10 bandas",
                            style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.bodyMedium,
                            color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                        )
                        Text(
                            text = if (isAkira) eqSubtitle.uppercase() else eqSubtitle,
                            style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                            color = if (eq.enabled) {
                                if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart
                            } else {
                                if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    EqualizerMiniCurve(
                        bandsDb = eq.bandsDb,
                        active = eq.enabled,
                        themeMode = settings.themeMode,
                        modifier = Modifier
                            .width(64.dp)
                            .height(26.dp),
                    )
                }
                HyprChip(
                    text = if (isAkira) "ABRIR ECUALIZADOR Y PERFILES" else "Abrir ecualizador y perfiles",
                    selected = eq.enabled,
                    leadingIcon = HyprIcons.AudioBoost,
                    fillWidth = true,
                    onClick = onOpenEqualizer,
                )
            }
        }

        // 2. Datos y red
        item(key = "sec_data_header") {
            if (isAkira) {
                Text(
                    text = "02 // RED Y DESCARGAS",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Tertiary,
                )
            } else {
                Text(
                    text = "Datos y red",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_data_card") {
            HyprSettingsCard {
                SettingsToggleRow(
                    title = "Ahorro de datos",
                    subtitle = "Baja la calidad con datos móviles",
                    checked = settings.dataSaverEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(dataSaverEnabled = v) } },
                )
                if (settings.dataSaverEnabled) {
                    ChipSelectorRow(
                        options = listOf("480" to "480p", "360" to "360p", "audio_only" to "Solo Música"),
                        selected = settings.mobileDataQuality,
                        onSelect = { q -> onUpdateSettings { it.copy(mobileDataQuality = q) } },
                    )
                }
                if (BuildConfig.ENABLE_DOWNLOADS) {
                    SettingsToggleRow(
                        title = "Descargar solo por Wi-Fi",
                        subtitle = "Pausa descargas con datos móviles",
                        checked = settings.wifiOnlyDownloads,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(wifiOnlyDownloads = v) } },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Instancia Fallback (Piped / Invidious)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HyprColors.TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.PillRadius))
                                .background(if (isAkira) AkiraColors.SurfaceContainerLow else HyprColors.Background)
                                .then(
                                    if (isAkira) Modifier.border(1.dp, AkiraColors.Outline, AkiraShapes.Sm)
                                    else Modifier
                                )
                                .padding(horizontal = if (isAkira) 10.dp else 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (fallbackDraft.isEmpty()) {
                                Text(
                                    text = "https://pipedapi.ejemplo.org",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
                                    maxLines = 1,
                                )
                            }
                            BasicTextField(
                                value = fallbackDraft,
                                onValueChange = { fallbackDraft = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                                ),
                                cursorBrush = SolidColor(if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (isAkira) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(chamferSm)
                                    .background(AkiraColors.Secondary)
                                    .clickable { onUpdateSettings { it.copy(fallbackInstanceUrl = fallbackDraft.trim()) } }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "GUARDAR",
                                    style = AkiraTextStyles.LabelSm,
                                    color = AkiraColors.OnSecondary,
                                )
                            }
                        } else {
                            HyprChip(
                                text = "Guardar",
                                selected = true,
                                onClick = { onUpdateSettings { it.copy(fallbackInstanceUrl = fallbackDraft.trim()) } },
                            )
                        }
                    }
                }
            }
        }

        // 3. Música y carpetas offline
        item(key = "sec_offline_header") {
            if (isAkira) {
                Text(
                    text = "03 // BÓVEDA Y SISTEMA",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Primary,
                )
            } else {
                Text(
                    text = "Música y carpetas offline",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_offline_card") {
            HyprSettingsCard {
                val activeFoldersCount = localState.folders.count { it.isEnabled }
                Text(
                    text = "${localState.audioTracks.size} canciones · ${localState.appVideos.size} videos · $activeFoldersCount carpetas activas · mínimo ${settings.localMinDurationSec} s",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                ) {
                    HyprChip(
                        text = if (localState.isScanning) "Escaneando…" else "Carpetas",
                        selected = true,
                        leadingIcon = HyprIcons.Folder,
                        fillWidth = true,
                        onClick = onOpenFolderScanner,
                        modifier = Modifier.weight(1f),
                    )
                    HyprChip(
                        text = "Re-escanear",
                        selected = false,
                        leadingIcon = HyprIcons.Refresh,
                        fillWidth = true,
                        onClick = onRescanOffline,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 4. Segundo plano
        item(key = "sec_bg_header") {
            if (isAkira) {
                Text(
                    text = "04 // SEGUNDO PLANO",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Secondary,
                )
            } else {
                Text(
                    text = "Segundo plano",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_bg_card") {
            HyprSettingsCard {
                Text(
                    text = "Marcar HyprTube como Sin restricciones evita cortes de audio con pantalla apagada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                )
                HyprChip(
                    text = "Abrir optimización de batería",
                    selected = true,
                    fillWidth = true,
                    onClick = onOpenBatterySettings,
                )
            }
        }

        // 4. Biblioteca y respaldo
        item(key = "sec_backup_header") {
            if (isAkira) {
                Text(
                    text = "05 // BIBLIOTECA Y RESPALDO",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Tertiary,
                )
            } else {
                Text(
                    text = "Biblioteca y respaldo",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_backup_card") {
            HyprSettingsCard {
                Text(
                    text = "Historial: ${stats.historyCount} · Favoritos: ${stats.favoritesCount} · Cola: ${stats.queueCount} · Caché: ${stats.apiCacheCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                ) {
                    HyprChip(
                        text = "Exportar JSON",
                        selected = false,
                        fillWidth = true,
                        onClick = onExportBackup,
                        modifier = Modifier.weight(1f),
                    )
                    HyprChip(
                        text = "Importar JSON",
                        selected = false,
                        fillWidth = true,
                        onClick = onImportBackup,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                ) {
                    HyprChip(
                        text = "Limpiar caché",
                        selected = false,
                        fillWidth = true,
                        onClick = onClearCache,
                        modifier = Modifier.weight(1f),
                    )
                    HyprChip(
                        text = "Borrar historial",
                        selected = false,
                        fillWidth = true,
                        onClick = onClearHistory,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 6. Actualizaciones automáticas (GitHub Releases)
        item(key = "sec_updates_header") {
            if (isAkira) {
                Text(
                    text = "06 // ACTUALIZACIONES GITHUB",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Secondary,
                )
            } else {
                Text(
                    text = "Actualizaciones",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_updates_card") {
            val pct = (updateState.progress * 100f).toInt().coerceIn(0, 100)
            val statusText = when (updateState.phase) {
                UpdatePhase.IDLE -> "Versión instalada: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
                UpdatePhase.CHECKING -> "Comprobando GitHub Releases…"
                UpdatePhase.UP_TO_DATE -> "Al día · v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
                UpdatePhase.AVAILABLE -> "Nueva versión v${updateState.release?.versionName ?: ""} disponible"
                UpdatePhase.DOWNLOADING -> "Descargando v${updateState.release?.versionName ?: ""} · $pct%"
                UpdatePhase.READY -> "v${updateState.release?.versionName ?: ""} lista para instalar (se borra al actualizar)"
                UpdatePhase.ERROR -> updateState.errorMessage ?: "Error al comprobar actualizaciones"
            }
            HyprSettingsCard {
                SettingsToggleRow(
                    title = "Actualizaciones automáticas",
                    subtitle = "Comprueba y descarga nuevas APK desde GitHub Releases",
                    checked = settings.autoUpdateEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoUpdateEnabled = v) } },
                )
                AnimatedVisibility(visible = settings.autoUpdateEnabled) {
                    SettingsToggleRow(
                        title = "Solo descargar con Wi-Fi",
                        subtitle = "Evita bajar la APK usando datos móviles",
                        checked = settings.autoUpdateWifiOnly,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoUpdateWifiOnly = v) } },
                    )
                }
                Text(
                    text = if (isAkira) statusText.uppercase() else statusText,
                    style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                    color = when (updateState.phase) {
                        UpdatePhase.READY -> if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart
                        UpdatePhase.ERROR -> HyprColors.Error
                        else -> if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary
                    },
                )
                if (updateState.phase == UpdatePhase.DOWNLOADING) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(if (isAkira) AkiraColors.SurfaceContainerHighest else HyprColors.ProgressTrack),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(updateState.progress.coerceIn(0.03f, 1f))
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(if (isAkira) AkiraColors.Secondary else HyprColors.BrandStart),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                ) {
                    when (updateState.phase) {
                        UpdatePhase.READY -> {
                            HyprChip(
                                text = "Instalar v${updateState.release?.versionName ?: ""}",
                                selected = true,
                                leadingIcon = HyprIcons.Check,
                                fillWidth = true,
                                onClick = onInstallUpdate,
                                modifier = Modifier.weight(1f),
                            )
                            HyprChip(
                                text = "Comprobar",
                                selected = false,
                                leadingIcon = HyprIcons.Refresh,
                                fillWidth = true,
                                onClick = onCheckForUpdates,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        UpdatePhase.AVAILABLE -> {
                            HyprChip(
                                text = "Descargar v${updateState.release?.versionName ?: ""}",
                                selected = true,
                                leadingIcon = HyprIcons.Download,
                                fillWidth = true,
                                onClick = onDownloadUpdate,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        UpdatePhase.DOWNLOADING -> {
                            HyprChip(
                                text = "Cancelar descarga",
                                selected = false,
                                leadingIcon = HyprIcons.Close,
                                fillWidth = true,
                                onClick = onCancelUpdateDownload,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        else -> {
                            HyprChip(
                                text = if (updateState.phase == UpdatePhase.CHECKING) "Buscando…" else "Buscar actualizaciones",
                                selected = updateState.phase != UpdatePhase.CHECKING,
                                leadingIcon = HyprIcons.Refresh,
                                fillWidth = true,
                                onClick = { if (updateState.phase != UpdatePhase.CHECKING) onCheckForUpdates() },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 7. Acerca de, privacidad y licencias
        item(key = "sec_about_header") {
            if (isAkira) {
                Text(
                    text = "07 // ACERCA DE Y LICENCIAS",
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.OnSurfaceVariant,
                )
            } else {
                Text(
                    text = "Acerca de y licencias",
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                )
            }
        }
        item(key = "sec_about_card") {
            HyprSettingsCard {
                Text(
                    text = "HyprTube es un cliente multimedia alternativo de código abierto (GPLv3), sin afiliación con Google ni YouTube. Eres responsable de respetar los derechos de autor del contenido que reproduzcas o guardes (uso personal, Creative Commons o dominio público).",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                )
                Text(
                    text = "Privacidad: tu biblioteca e historial son 100 % locales (sin cuentas ni telemetría). SponsorBlock es opcional y solo consulta el ID público del video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                )
                HyprChip(
                    text = "Licencias Open Source",
                    selected = false,
                    fillWidth = true,
                    onClick = onOpenLicenses,
                )
            }
        }

        item(key = "footer") {
            Text(
                text = "HyprTube Android ${BuildConfig.VERSION_NAME} · GPLv3 · API ${Build.VERSION.SDK_INT} (${Build.MODEL})",
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
            )
        }
    }
    }
    }
}

@Composable
private fun ThemeOptionCard(
    title: String,
    subtitle: String,
    accentColor: androidx.compose.ui.graphics.Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val shape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(12.dp)
    val bg = when {
        isAkira && selected -> AkiraColors.SurfaceContainerHigh
        isAkira -> AkiraColors.SurfaceContainerLow
        selected -> HyprColors.ChipSelectedBg
        else -> HyprColors.Background.copy(alpha = 0.55f)
    }
    val borderColor = when {
        selected -> accentColor
        isAkira -> AkiraColors.OutlineVariant
        else -> HyprColors.SubtleDivider
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .then(if (isAkira && selected) Modifier.akiraLeftAccent(accentColor, 3.dp) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(if (isAkira) AkiraShapes.None else CircleShape)
                    .background(accentColor),
            )
            Text(
                text = if (isAkira) title.uppercase() else title,
                style = if (isAkira) AkiraTextStyles.LabelMd else MaterialTheme.typography.titleSmall,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
                maxLines = 1,
            )
        }
        Text(
            text = if (isAkira) subtitle.uppercase() else subtitle,
            style = if (isAkira) AkiraTextStyles.LabelSm.copy(fontSize = 9.5.sp, letterSpacing = 0.4.sp) else MaterialTheme.typography.bodySmall,
            color = if (selected) accentColor else if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HyprSettingsCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    val isAkira = isAkiraTheme()
    val shape = if (isAkira) AkiraShapes.Sm else RoundedCornerShape(HyprDimens.CardRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isAkira) AkiraColors.SurfaceContainer else HyprColors.SurfaceGlass)
            .then(if (isAkira) Modifier.border(1.dp, AkiraColors.OutlineVariant, shape) else Modifier)
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(if (isAkira) 8.dp else 6.dp),
        content = content,
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val isAkira = isAkiraTheme()
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 3.dp,
        label = "settingsSwitchThumb",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = if (isAkira) AkiraTextStyles.BodyMd else MaterialTheme.typography.titleMedium,
                color = if (isAkira) AkiraColors.OnSurface else HyprColors.TextPrimary,
            )
            Text(
                text = if (isAkira) subtitle.uppercase() else subtitle,
                style = if (isAkira) AkiraTextStyles.LabelSm else MaterialTheme.typography.bodySmall,
                color = if (isAkira) AkiraColors.OnSurfaceVariant else HyprColors.TextSecondary,
            )
        }
        if (isAkira) {
            AkiraSquareSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        } else {
            Box(
                modifier = Modifier
                    .width(HyprDimens.SwitchW)
                    .height(HyprDimens.SwitchH)
                    .clip(CircleShape)
                    .then(
                        if (checked) {
                            Modifier.background(HyprBrushes.BrandHorizontal)
                        } else {
                            Modifier.background(HyprColors.SwitchOff)
                        }
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = thumbOffset)
                        .size(HyprDimens.SwitchThumb)
                        .clip(CircleShape)
                        .background(HyprColors.SwitchThumb),
                )
            }
        }
    }
}

@Composable
private fun ChipSelectorRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
    ) {
        options.forEach { (key, label) ->
            HyprChip(
                text = label,
                selected = key == selected,
                onClick = { onSelect(key) },
            )
        }
    }
}
