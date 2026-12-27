package dev.jon.hyprtube.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.jon.hyprtube.model.AppThemeMode
import dev.jon.hyprtube.model.EqualizerConfig
import dev.jon.hyprtube.model.EqualizerProfile
import dev.jon.hyprtube.player.HyprEqualizerAudioProcessor
import dev.jon.hyprtube.ui.components.AkiraSquareSwitch
import dev.jon.hyprtube.ui.components.HyprChip
import dev.jon.hyprtube.ui.components.VoidTogglePill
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
import dev.jon.hyprtube.ui.theme.LocalHyprThemeMode
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import dev.jon.hyprtube.ui.theme.akiraCardSurface
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

@Stable
private class EqualizerDraftState(initial: EqualizerConfig) {
    var enabled by mutableStateOf(initial.enabled)
    val bands = mutableStateListOf<Int>().apply {
        addAll(EqualizerConfig.normalizeBands(initial.bandsDb))
    }
    var bass by mutableIntStateOf(initial.bassBoost.coerceIn(0, EqualizerConfig.MAX_BASS))
    var activeProfileId by mutableStateOf(initial.activeProfileId)

    fun syncFrom(config: EqualizerConfig) {
        enabled = config.enabled
        val norm = EqualizerConfig.normalizeBands(config.bandsDb)
        for (i in 0 until EqualizerConfig.BAND_COUNT) {
            if (bands[i] != norm[i]) bands[i] = norm[i]
        }
        bass = config.bassBoost.coerceIn(0, EqualizerConfig.MAX_BASS)
        activeProfileId = config.activeProfileId
    }

    fun snapshotBands(): List<Int> = List(EqualizerConfig.BAND_COUNT) { bands[it] }
}

/**
 * Lark Player-inspired 10-band Graphic Equalizer + Bass Boost controller + Custom Profile builder
 * inside Settings, adapting completely to Ambient, Akira HUD, and Void Bento themes.
 */
@Composable
fun EqualizerSettingsScreen(
    config: EqualizerConfig,
    onLivePreview: (enabled: Boolean, bandsDb: List<Int>, bassBoost: Int) -> Unit,
    onCommitConfig: (EqualizerConfig) -> Unit,
    onBack: () -> Unit,
    bottomInsetPadding: PaddingValues = PaddingValues(0.dp),
) {
    val themeMode = LocalHyprThemeMode.current
    val layout = LocalHyprLayout.current

    // Isolated @Stable draft state so live 60fps bar/bass dragging NEVER recomposes the whole screen or LazyColumn!
    val draft = remember { EqualizerDraftState(config) }
    val latestConfig by rememberUpdatedState(config)

    LaunchedEffect(config) {
        draft.syncFrom(config)
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<EqualizerProfile?>(null) }

    val activeProfileState = remember {
        derivedStateOf {
            val id = draft.activeProfileId ?: return@derivedStateOf null
            latestConfig.allProfiles.firstOrNull { it.id == id }
        }
    }
    val isModifiedState = remember {
        derivedStateOf {
            val active = activeProfileState.value ?: return@derivedStateOf false
            if (active.bassBoost != draft.bass) return@derivedStateOf true
            for (i in 0 until EqualizerConfig.BAND_COUNT) {
                if (active.bandsDb.getOrElse(i) { 0 } != draft.bands[i]) return@derivedStateOf true
            }
            false
        }
    }

    fun buildDraftConfig(
        enabled: Boolean = draft.enabled,
        bands: List<Int> = draft.snapshotBands(),
        bass: Int = draft.bass,
        activeId: String? = draft.activeProfileId,
    ): EqualizerConfig = latestConfig.copy(
        enabled = enabled,
        activeProfileId = activeId,
        bandsDb = bands,
        bassBoost = bass,
    ).normalized()

    val horizontalMargin = if (themeMode == AppThemeMode.VOID) VoidDimens.PageMargin else layout.screenMarginH
    val profileColumns = if (layout.useNavRail || layout.settingsMaxWidth != Dp.Unspecified) 3 else 2

    Column(modifier = Modifier.fillMaxSize()) {
        // Header bar: Back + Title + Master ON/OFF toggle (reads draft.enabled & derived subtitle inside its own scope)
        EqualizerTopHeader(
            themeMode = themeMode,
            enabledProvider = { draft.enabled },
            subtitleProvider = {
                val active = activeProfileState.value
                when {
                    !draft.enabled -> "Apagado"
                    active != null && isModifiedState.value -> "${active.name} · Modificado"
                    active != null -> active.name
                    else -> "Personalizado"
                }
            },
            onBack = onBack,
            onToggleEnabled = { nextEnabled ->
                draft.enabled = nextEnabled
                onLivePreview(nextEnabled, draft.snapshotBands(), draft.bass)
                onCommitConfig(buildDraftConfig(enabled = nextEnabled))
            },
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val listMod = if (layout.settingsMaxWidth != Dp.Unspecified) {
                Modifier
                    .widthIn(max = layout.settingsMaxWidth)
                    .fillMaxSize()
            } else {
                Modifier.fillMaxSize()
            }

            LazyColumn(
                modifier = listMod,
                contentPadding = PaddingValues(
                    start = horizontalMargin,
                    end = horizontalMargin,
                    top = 8.dp,
                    bottom = bottomInsetPadding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. 10-Band Vertical Graphic Equalizer (Lark Player layout)
                item(key = "eq_bands_card") {
                    EqualizerSurfaceCard(themeMode = themeMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when (themeMode) {
                                    AppThemeMode.AKIRA -> "10 BANDAS // -12 A +12 DB"
                                    AppThemeMode.VOID -> "10 BANDAS · DB"
                                    AppThemeMode.AMBIENT -> "10 bandas (-12 a +12 dB)"
                                },
                                style = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm
                                    AppThemeMode.VOID -> VoidTextStyles.LabelXs
                                    AppThemeMode.AMBIENT -> MaterialTheme.typography.bodySmall
                                },
                                color = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.Secondary
                                    AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                    AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                                },
                            )
                            Text(
                                text = when (themeMode) {
                                    AppThemeMode.AKIRA -> "DOBLE TOQUE = 0"
                                    AppThemeMode.VOID -> "2x toque = 0"
                                    AppThemeMode.AMBIENT -> "Doble toque = 0"
                                },
                                style = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm.copy(fontSize = 9.5.sp)
                                    AppThemeMode.VOID -> VoidTextStyles.LabelXs
                                    AppThemeMode.AMBIENT -> MaterialTheme.typography.labelSmall
                                },
                                color = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                                    AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                    AppThemeMode.AMBIENT -> HyprColors.TextSecondary.copy(alpha = 0.78f)
                                },
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        LarkEqualizerBars(
                            bandsState = draft.bands,
                            enabledProvider = { draft.enabled },
                            themeMode = themeMode,
                            barHeight = if (layout.heightDp < 520.dp) 144.dp else 188.dp,
                            onBandLiveChange = { idx, db ->
                                if (draft.bands[idx] == db && draft.enabled) return@LarkEqualizerBars
                                draft.enabled = true
                                draft.bands[idx] = db
                                onLivePreview(true, draft.snapshotBands(), draft.bass)
                            },
                            onBandCommit = {
                                onCommitConfig(buildDraftConfig(enabled = true))
                            },
                        )
                    }
                }

                // 2. Bass Boost Controller
                item(key = "eq_bass_card") {
                    val bassVal = draft.bass
                    val eqEnabled = draft.enabled
                    EqualizerSurfaceCard(themeMode = themeMode) {
                        val bassGainDb = (bassVal / 100.0) * HyprEqualizerAudioProcessor.MAX_BASS_GAIN_DB
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (themeMode == AppThemeMode.AKIRA) "REFUERZO DE GRAVES" else "Refuerzo de graves",
                                    style = when (themeMode) {
                                        AppThemeMode.AKIRA -> AkiraTextStyles.TitleMd
                                        AppThemeMode.VOID -> VoidTextStyles.TitleMd
                                        AppThemeMode.AMBIENT -> MaterialTheme.typography.titleSmall
                                    },
                                    color = when (themeMode) {
                                        AppThemeMode.AKIRA -> AkiraColors.OnSurface
                                        AppThemeMode.VOID -> VoidColors.OnSurface
                                        AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                                    },
                                )
                                Text(
                                    text = if (bassVal > 0) {
                                        "Sub-bajo 75 Hz · +${"%.1f".format(bassGainDb)} dB · Limiter activo"
                                    } else {
                                        "Sub-bajo limpio (75 Hz, máx. +6 dB)"
                                    },
                                    style = when (themeMode) {
                                        AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm
                                        AppThemeMode.VOID -> VoidTextStyles.LabelXs
                                        AppThemeMode.AMBIENT -> MaterialTheme.typography.bodySmall
                                    },
                                    color = when (themeMode) {
                                        AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                                        AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                        AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                                    },
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(
                                        when (themeMode) {
                                            AppThemeMode.AKIRA -> AkiraShapes.Sm
                                            AppThemeMode.VOID -> CircleShape
                                            AppThemeMode.AMBIENT -> RoundedCornerShape(HyprDimens.PillRadius)
                                        }
                                    )
                                    .background(
                                        when {
                                            !eqEnabled || bassVal == 0 -> when (themeMode) {
                                                AppThemeMode.AKIRA -> AkiraColors.SurfaceContainerLow
                                                AppThemeMode.VOID -> VoidColors.SurfaceContainer
                                                AppThemeMode.AMBIENT -> HyprColors.Background.copy(alpha = 0.6f)
                                            }
                                            themeMode == AppThemeMode.AKIRA -> AkiraColors.Primary
                                            themeMode == AppThemeMode.VOID -> VoidColors.Primary
                                            else -> HyprColors.ChipSelectedBg
                                        }
                                    )
                                    .then(
                                        if (themeMode == AppThemeMode.AMBIENT && eqEnabled && bassVal > 0) {
                                            Modifier.border(1.dp, HyprBrushes.BrandHorizontal, RoundedCornerShape(HyprDimens.PillRadius))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "$bassVal%",
                                    style = when (themeMode) {
                                        AppThemeMode.AKIRA -> AkiraTextStyles.LabelMd
                                        AppThemeMode.VOID -> VoidTextStyles.LabelMd
                                        AppThemeMode.AMBIENT -> HyprTabularSmall
                                    },
                                    color = when {
                                        !eqEnabled || bassVal == 0 -> when (themeMode) {
                                            AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                                            AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                            AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                                        }
                                        themeMode == AppThemeMode.AKIRA -> AkiraColors.OnPrimary
                                        themeMode == AppThemeMode.VOID -> VoidColors.OnPrimary
                                        else -> HyprColors.TextPrimary
                                    },
                                )
                            }
                        }

                        Slider(
                            value = bassVal.toFloat(),
                            onValueChange = { raw ->
                                val nextBass = raw.roundToInt().coerceIn(0, EqualizerConfig.MAX_BASS)
                                val nextEnabled = if (nextBass > 0) true else draft.enabled
                                draft.bass = nextBass
                                draft.enabled = nextEnabled
                                onLivePreview(nextEnabled, draft.snapshotBands(), nextBass)
                            },
                            onValueChangeFinished = {
                                onCommitConfig(buildDraftConfig(enabled = draft.enabled, bass = draft.bass))
                            },
                            valueRange = 0f..100f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (eqEnabled) 1f else 0.55f),
                            colors = SliderDefaults.colors(
                                thumbColor = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.Secondary
                                    AppThemeMode.VOID -> VoidColors.Primary
                                    AppThemeMode.AMBIENT -> HyprColors.TextWhite
                                },
                                activeTrackColor = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.Primary
                                    AppThemeMode.VOID -> VoidColors.Primary
                                    AppThemeMode.AMBIENT -> HyprColors.BrandStart
                                },
                                inactiveTrackColor = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.SurfaceContainerHighest
                                    AppThemeMode.VOID -> VoidColors.SurfaceContainerHighest
                                    AppThemeMode.AMBIENT -> HyprColors.ProgressTrack
                                },
                            ),
                        )
                    }
                }

                // 3. Action bar: Save new profile, Update active custom profile (when modified), Reset flat
                item(key = "eq_actions_row") {
                    val isMod = isModifiedState.value
                    val activeProf = activeProfileState.value
                    val canUpdateInPlace = isMod && activeProf != null && !activeProf.isBuiltIn
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnimatedVisibility(visible = canUpdateInPlace) {
                            activeProf?.let { current ->
                                EqualizerActionButton(
                                    label = "Guardar cambios en «${current.name}»",
                                    primary = true,
                                    themeMode = themeMode,
                                    onClick = {
                                        val next = buildDraftConfig(enabled = true)
                                            .updateExistingProfile(
                                                profileId = current.id,
                                                newBandsDb = draft.snapshotBands(),
                                                newBassBoost = draft.bass,
                                            )
                                        onCommitConfig(next)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EqualizerActionButton(
                                label = "Guardar perfil",
                                primary = !canUpdateInPlace,
                                themeMode = themeMode,
                                onClick = { showCreateDialog = true },
                                modifier = Modifier.weight(1.35f),
                            )
                            EqualizerActionButton(
                                label = "Restablecer",
                                primary = false,
                                themeMode = themeMode,
                                onClick = {
                                    for (i in 0 until EqualizerConfig.BAND_COUNT) draft.bands[i] = 0
                                    draft.bass = 0
                                    draft.activeProfileId = EqualizerConfig.PRESET_NORMAL_ID
                                    onLivePreview(draft.enabled, EqualizerConfig.FLAT_BANDS, 0)
                                    onCommitConfig(
                                        buildDraftConfig(
                                            bands = EqualizerConfig.FLAT_BANDS,
                                            bass = 0,
                                            activeId = EqualizerConfig.PRESET_NORMAL_ID,
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 4a. Built-in Acustically Tuned Profiles Header & Grid
                item(key = "eq_builtin_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when (themeMode) {
                                AppThemeMode.AKIRA -> "PERFILES PREDETERMINADOS"
                                AppThemeMode.VOID -> "Perfiles predeterminados"
                                AppThemeMode.AMBIENT -> "Perfiles predeterminados"
                            },
                            style = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm
                                AppThemeMode.VOID -> VoidTextStyles.HeadlineSm
                                AppThemeMode.AMBIENT -> MaterialTheme.typography.titleMedium
                            },
                            color = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraColors.Secondary
                                AppThemeMode.VOID -> VoidColors.OnSurface
                                AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                            },
                        )
                        Text(
                            text = "${config.builtInProfiles.size}",
                            style = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraTextStyles.LabelMd
                                AppThemeMode.VOID -> VoidTextStyles.LabelSm
                                AppThemeMode.AMBIENT -> MaterialTheme.typography.bodySmall
                            },
                            color = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraColors.Secondary
                                AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                            },
                        )
                    }
                }

                val builtInRows = config.builtInProfiles.chunked(profileColumns)
                items(
                    count = builtInRows.size,
                    key = { rowIdx -> "eq_builtin_row_${builtInRows[rowIdx].joinToString("_") { it.id }}" },
                ) { rowIdx ->
                    val rowItems = builtInRows[rowIdx]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { profile ->
                            val isSelected = draft.enabled && draft.activeProfileId == profile.id && !isModifiedState.value
                            EqualizerProfileCard(
                                profile = profile,
                                selected = isSelected,
                                themeMode = themeMode,
                                onSelect = {
                                    val next = latestConfig.selectProfile(profile.id)
                                    draft.syncFrom(next)
                                    onLivePreview(true, next.bandsDb, next.bassBoost)
                                    onCommitConfig(next)
                                },
                                onRename = null,
                                onDelete = null,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(profileColumns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // 4b. Custom Profiles Header
                item(key = "eq_profiles_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when (themeMode) {
                                AppThemeMode.AKIRA -> "PERFILES PROPIOS // AUDIOFX"
                                AppThemeMode.VOID -> "Perfiles propios"
                                AppThemeMode.AMBIENT -> "Perfiles propios"
                            },
                            style = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm
                                AppThemeMode.VOID -> VoidTextStyles.HeadlineSm
                                AppThemeMode.AMBIENT -> MaterialTheme.typography.titleMedium
                            },
                            color = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraColors.Tertiary
                                AppThemeMode.VOID -> VoidColors.OnSurface
                                AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                            },
                        )
                        Text(
                            text = "${config.profiles.size}",
                            style = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraTextStyles.LabelMd
                                AppThemeMode.VOID -> VoidTextStyles.LabelSm
                                AppThemeMode.AMBIENT -> MaterialTheme.typography.bodySmall
                            },
                            color = when (themeMode) {
                                AppThemeMode.AKIRA -> AkiraColors.Secondary
                                AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                            },
                        )
                    }
                }

                // 5. Custom Profiles Grid or Empty State
                if (config.profiles.isEmpty()) {
                    item(key = "eq_profiles_empty") {
                        EqualizerSurfaceCard(themeMode = themeMode) {
                            Text(
                                text = "Aún no tienes perfiles propios",
                                style = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraTextStyles.TitleMd
                                    AppThemeMode.VOID -> VoidTextStyles.TitleMd
                                    AppThemeMode.AMBIENT -> MaterialTheme.typography.titleSmall
                                },
                                color = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.OnSurface
                                    AppThemeMode.VOID -> VoidColors.OnSurface
                                    AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                                },
                            )
                            Text(
                                text = "Reproduce una canción, mueve las 10 barras y los graves a tu gusto, y pulsa «Guardar perfil». Tus perfiles aparecerán en el botón AudioFX / Ecualizador del reproductor.",
                                style = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraTextStyles.BodySm
                                    AppThemeMode.VOID -> VoidTextStyles.BodyMd
                                    AppThemeMode.AMBIENT -> MaterialTheme.typography.bodySmall
                                },
                                color = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                                    AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                    AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                                },
                            )
                        }
                    }
                } else {
                    val rows = config.profiles.chunked(profileColumns)
                    items(
                        count = rows.size,
                        key = { rowIdx -> "eq_prof_row_${rows[rowIdx].joinToString("_") { it.id }}" },
                    ) { rowIdx ->
                        val rowItems = rows[rowIdx]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { profile ->
                                val isSelected = draft.enabled && draft.activeProfileId == profile.id
                                EqualizerProfileCard(
                                    profile = profile,
                                    selected = isSelected,
                                    themeMode = themeMode,
                                    onSelect = {
                                        val next = latestConfig.selectProfile(profile.id)
                                        draft.syncFrom(next)
                                        onLivePreview(true, next.bandsDb, next.bassBoost)
                                        onCommitConfig(next)
                                    },
                                    onRename = { renameTarget = profile },
                                    onDelete = {
                                        val next = buildDraftConfig().deleteProfile(profile.id)
                                        if (draft.activeProfileId == profile.id) {
                                            draft.activeProfileId = null
                                        }
                                        onCommitConfig(next)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(profileColumns - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ProfileNameDialog(
            title = "Nuevo perfil de ecualizador",
            initialName = "",
            confirmLabel = "Guardar",
            themeMode = themeMode,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                val newId = "eq_${UUID.randomUUID().toString().take(8)}"
                val next = buildDraftConfig(enabled = true)
                    .saveAsNewProfile(rawName = name, id = newId)
                draft.syncFrom(next)
                onLivePreview(true, next.bandsDb, next.bassBoost)
                onCommitConfig(next)
                showCreateDialog = false
            },
        )
    }

    renameTarget?.let { target ->
        ProfileNameDialog(
            title = "Renombrar perfil",
            initialName = target.name,
            confirmLabel = "Guardar",
            themeMode = themeMode,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                val next = buildDraftConfig().updateExistingProfile(
                    profileId = target.id,
                    newName = newName,
                )
                onCommitConfig(next)
                renameTarget = null
            },
        )
    }
}

@Composable
private fun EqualizerTopHeader(
    themeMode: AppThemeMode,
    enabledProvider: () -> Boolean,
    subtitleProvider: () -> String,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val enabled = enabledProvider()
    val activeSubtitle = subtitleProvider()
    val backIcon = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraIcons.ArrowBack
        AppThemeMode.VOID -> VoidIcons.ChevronLeft
        AppThemeMode.AMBIENT -> HyprIcons.ArrowBack
    }
    val horizontalPad = if (themeMode == AppThemeMode.VOID) VoidDimens.PageMargin else HyprDimens.ScreenMarginH

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(
                    when (themeMode) {
                        AppThemeMode.AKIRA -> AkiraShapes.Sm
                        AppThemeMode.VOID -> CircleShape
                        AppThemeMode.AMBIENT -> CircleShape
                    }
                )
                .background(
                    when (themeMode) {
                        AppThemeMode.AKIRA -> AkiraColors.SurfaceContainer
                        AppThemeMode.VOID -> VoidColors.SurfaceContainerLow
                        AppThemeMode.AMBIENT -> HyprColors.SurfaceGlass
                    }
                )
                .then(
                    when (themeMode) {
                        AppThemeMode.AKIRA -> Modifier.border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                        AppThemeMode.VOID -> Modifier.border(1.dp, VoidColors.OutlineVariant, CircleShape)
                        AppThemeMode.AMBIENT -> Modifier
                    }
                )
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = backIcon,
                contentDescription = "Volver a Ajustes",
                tint = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraColors.OnSurface
                    AppThemeMode.VOID -> VoidColors.OnSurface
                    AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                },
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (themeMode == AppThemeMode.AKIRA) "ECUALIZADOR" else "Ecualizador",
                style = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraTextStyles.HeadlineLgMobile
                    AppThemeMode.VOID -> VoidTextStyles.HeadlineLgMobile
                    AppThemeMode.AMBIENT -> MaterialTheme.typography.headlineSmall
                },
                color = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraColors.OnSurface
                    AppThemeMode.VOID -> VoidColors.OnSurface
                    AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (themeMode == AppThemeMode.AKIRA) activeSubtitle.uppercase() else activeSubtitle,
                style = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm
                    AppThemeMode.VOID -> VoidTextStyles.LabelXs
                    AppThemeMode.AMBIENT -> MaterialTheme.typography.bodySmall
                },
                color = when {
                    !enabled -> when (themeMode) {
                        AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                        AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                        AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                    }
                    themeMode == AppThemeMode.AKIRA -> AkiraColors.Secondary
                    themeMode == AppThemeMode.VOID -> VoidColors.Primary
                    else -> HyprColors.BrandStart
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Theme-native master ON/OFF switch
        when (themeMode) {
            AppThemeMode.AKIRA -> AkiraSquareSwitch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )
            AppThemeMode.VOID -> VoidTogglePill(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )
            AppThemeMode.AMBIENT -> AmbientPillSwitch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )
        }
    }
}

@Composable
private fun AmbientPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 3.dp,
        label = "eqSwitchThumb",
    )
    Box(
        modifier = Modifier
            .size(width = HyprDimens.SwitchW, height = HyprDimens.SwitchH)
            .clip(RoundedCornerShape(HyprDimens.PillRadius))
            .background(
                brush = if (checked) HyprBrushes.BrandHorizontal else SolidColor(HyprColors.SwitchOff),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(HyprDimens.SwitchThumb)
                .clip(CircleShape)
                .background(HyprColors.SwitchThumb),
        )
    }
}

/**
 * Custom 10-band interactive vertical graphic equalizer inspired directly by Lark Player.
 * Locks onto the touched column on ACTION_DOWN so single-finger adjustments are ultra-precise
 * and never stolen by vertical scrolling.
 */
@Composable
private fun LarkEqualizerBars(
    bandsState: List<Int>,
    enabledProvider: () -> Boolean,
    themeMode: AppThemeMode,
    barHeight: Dp,
    onBandLiveChange: (bandIndex: Int, db: Int) -> Unit,
    onBandCommit: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val enabled = enabledProvider()
    val latestOnChange by rememberUpdatedState(onBandLiveChange)
    val latestOnCommit by rememberUpdatedState(onBandCommit)

    var activeBandIdx by remember { mutableIntStateOf(-1) }
    var lastTapBand by remember { mutableIntStateOf(-1) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }

    val trackColor = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.SurfaceContainerHighest
        AppThemeMode.VOID -> VoidColors.SurfaceContainerHighest
        AppThemeMode.AMBIENT -> HyprColors.ProgressTrack
    }
    val zeroGuideColor = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.OutlineVariant
        AppThemeMode.VOID -> VoidColors.Outline.copy(alpha = 0.45f)
        AppThemeMode.AMBIENT -> HyprColors.SubtleDivider
    }
    val fillPositiveStart = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.Secondary
        AppThemeMode.VOID -> VoidColors.Primary
        AppThemeMode.AMBIENT -> HyprColors.BrandStart
    }
    val fillPositiveEnd = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.Primary
        AppThemeMode.VOID -> VoidColors.Secondary
        AppThemeMode.AMBIENT -> HyprColors.BrandEnd
    }
    val thumbColor = when (themeMode) {
        AppThemeMode.AKIRA -> if (enabled) AkiraColors.OnSurface else AkiraColors.OnSurfaceVariant
        AppThemeMode.VOID -> if (enabled) VoidColors.Primary else VoidColors.OnSurfaceVariant
        AppThemeMode.AMBIENT -> if (enabled) HyprColors.TextWhite else HyprColors.TextSecondary
    }
    val haloColor = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.Secondary.copy(alpha = 0.30f)
        AppThemeMode.VOID -> VoidColors.Primary.copy(alpha = 0.22f)
        AppThemeMode.AMBIENT -> HyprColors.BrandStart.copy(alpha = 0.30f)
    }

    val labelStyle = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm.copy(fontSize = 10.sp, letterSpacing = 0.sp)
        AppThemeMode.VOID -> VoidTextStyles.LabelXs.copy(fontSize = 10.sp, letterSpacing = 0.sp)
        AppThemeMode.AMBIENT -> HyprTabularSmall.copy(fontSize = 10.sp)
    }
    val mutedTextColor = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
        AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
        AppThemeMode.AMBIENT -> HyprColors.TextSecondary
    }
    val activeTextColor = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.Secondary
        AppThemeMode.VOID -> VoidColors.Primary
        AppThemeMode.AMBIENT -> HyprColors.TextPrimary
    }

    val zeroDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.52f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Top Row: integer dB values above each column (0, +4, -2, ...)
        Row(modifier = Modifier.fillMaxWidth()) {
            for (i in 0 until EqualizerConfig.BAND_COUNT) {
                BandDbLabel(
                    bandIndex = i,
                    bandsState = bandsState,
                    enabled = enabled,
                    isDragging = activeBandIdx == i,
                    style = labelStyle,
                    activeColor = activeTextColor,
                    mutedColor = mutedTextColor,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Interactive 10-band Vertical Sliders (drawWithCache -> zero per-frame Brush/PathEffect allocations)
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .pointerInput(Unit) {
                    val padPx = 12.dp.toPx()
                    fun yToDb(y: Float): Int {
                        val usableH = (size.height - padPx * 2f).coerceAtLeast(1f)
                        val fraction = ((y - padPx) / usableH).coerceIn(0f, 1f)
                        val rawDb = EqualizerConfig.MAX_DB - fraction * (EqualizerConfig.MAX_DB - EqualizerConfig.MIN_DB)
                        return rawDb.roundToInt().coerceIn(EqualizerConfig.MIN_DB, EqualizerConfig.MAX_DB)
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val colWidth = (size.width.toFloat() / EqualizerConfig.BAND_COUNT).coerceAtLeast(1f)
                        val band = (down.position.x / colWidth).toInt().coerceIn(0, EqualizerConfig.BAND_COUNT - 1)
                        activeBandIdx = band

                        val downPos = down.position
                        var moved = false
                        var prevDb = bandsState.getOrElse(band) { 0 }
                        val initialDb = yToDb(down.position.y)
                        if (initialDb != prevDb) {
                            prevDb = initialDb
                            latestOnChange(band, initialDb)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        val pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                break
                            }
                            if (abs(change.position.y - downPos.y) > 10f || abs(change.position.x - downPos.x) > 10f) {
                                moved = true
                            }
                            change.consume()
                            val nextDb = yToDb(change.position.y)
                            if (nextDb != prevDb) {
                                prevDb = nextDb
                                latestOnChange(band, nextDb)
                                if (nextDb == 0) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }

                        // Double-tap on same band resets it cleanly to 0 dB
                        if (!moved) {
                            val now = System.currentTimeMillis()
                            if (band == lastTapBand && (now - lastTapTimeMs) <= 300L) {
                                latestOnChange(band, 0)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastTapBand = -1
                                lastTapTimeMs = 0L
                            } else {
                                lastTapBand = band
                                lastTapTimeMs = now
                            }
                        } else {
                            lastTapBand = -1
                            lastTapTimeMs = 0L
                        }

                        activeBandIdx = -1
                        latestOnCommit()
                    }
                }
                .drawWithCache {
                    val padPx = 12.dp.toPx()
                    val usableH = (size.height - padPx * 2f).coerceAtLeast(1f)
                    val centerY = padPx + usableH * 0.5f
                    val colWidth = size.width / EqualizerConfig.BAND_COUNT
                    val trackStroke = 2.5.dp.toPx()
                    val activeStroke = 3.5.dp.toPx()
                    val thumbRadius = 5.5.dp.toPx()
                    val guideStroke = 1.dp.toPx()
                    val haloW = 18.dp.toPx()
                    val haloH = 14.dp.toPx()
                    val akiraWDrag = 12.dp.toPx()
                    val akiraWIdle = 10.dp.toPx()
                    val akiraHDrag = 7.dp.toPx()
                    val akiraHIdle = 6.dp.toPx()
                    val cap = if (themeMode == AppThemeMode.AKIRA) StrokeCap.Butt else StrokeCap.Round
                    val fillBrush = Brush.verticalGradient(
                        colors = listOf(fillPositiveEnd, fillPositiveStart),
                        startY = padPx,
                        endY = size.height - padPx,
                    )
                    val dbSpan = (EqualizerConfig.MAX_DB - EqualizerConfig.MIN_DB).toFloat()

                    onDrawBehind {
                        // Subtle horizontal 0 dB center guide line
                        drawLine(
                            color = zeroGuideColor,
                            start = Offset(colWidth * 0.25f, centerY),
                            end = Offset(size.width - colWidth * 0.25f, centerY),
                            strokeWidth = guideStroke,
                            pathEffect = zeroDashEffect,
                        )

                        for (i in 0 until EqualizerConfig.BAND_COUNT) {
                            val cx = colWidth * (i + 0.5f)
                            val db = bandsState.getOrElse(i) { 0 }.coerceIn(EqualizerConfig.MIN_DB, EqualizerConfig.MAX_DB)
                            val fraction = (EqualizerConfig.MAX_DB - db) / dbSpan
                            val ty = padPx + fraction * usableH
                            val isDraggingThis = activeBandIdx == i

                            // Background full-height rail
                            drawLine(
                                color = trackColor,
                                start = Offset(cx, padPx),
                                end = Offset(cx, size.height - padPx),
                                strokeWidth = trackStroke,
                                cap = cap,
                            )

                            // Active fill from center 0 dB to thumb
                            if (enabled && db != 0) {
                                drawLine(
                                    brush = fillBrush,
                                    start = Offset(cx, centerY),
                                    end = Offset(cx, ty),
                                    strokeWidth = activeStroke,
                                    cap = cap,
                                )
                            }

                            // Active touch halo
                            if (isDraggingThis) {
                                if (themeMode == AppThemeMode.AKIRA) {
                                    drawRect(
                                        color = haloColor,
                                        topLeft = Offset(cx - haloW / 2f, ty - haloH / 2f),
                                        size = Size(haloW, haloH),
                                    )
                                } else {
                                    drawCircle(
                                        color = haloColor,
                                        radius = thumbRadius * 2.15f,
                                        center = Offset(cx, ty),
                                    )
                                }
                            }

                            // Crisp thumb handle (square HUD cap in Akira, clean Lark-style dot in Ambient & Void)
                            if (themeMode == AppThemeMode.AKIRA) {
                                val w = if (isDraggingThis) akiraWDrag else akiraWIdle
                                val h = if (isDraggingThis) akiraHDrag else akiraHIdle
                                drawRect(
                                    color = if (isDraggingThis || (enabled && db != 0)) AkiraColors.Secondary else thumbColor,
                                    topLeft = Offset(cx - w / 2f, ty - h / 2f),
                                    size = Size(w, h),
                                )
                            } else {
                                drawCircle(
                                    color = thumbColor,
                                    radius = if (isDraggingThis) thumbRadius * 1.25f else thumbRadius,
                                    center = Offset(cx, ty),
                                )
                            }
                        }
                    }
                },
        )

        // Bottom Row: Frequency labels (31, 63, 125, 250, 500, 1K, 2K, 4K, 8K, 16K)
        Row(modifier = Modifier.fillMaxWidth()) {
            EqualizerConfig.BAND_LABELS.forEachIndexed { idx, freqLabel ->
                Text(
                    text = freqLabel,
                    style = labelStyle,
                    color = if (activeBandIdx == idx) activeTextColor else mutedTextColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BandDbLabel(
    bandIndex: Int,
    bandsState: List<Int>,
    enabled: Boolean,
    isDragging: Boolean,
    style: androidx.compose.ui.text.TextStyle,
    activeColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    val db = bandsState.getOrElse(bandIndex) { 0 }
    val highlighted = enabled && (db != 0 || isDragging)
    val label = if (db > 0) "+$db" else "$db"
    Text(
        text = label,
        style = style,
        color = if (highlighted) activeColor else mutedColor,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

/**
 * Compact 10-band EQ curve sparkline used inside both Settings profile cards and the Player AudioFX sheet.
 */
@Composable
fun EqualizerMiniCurve(
    bandsDb: List<Int>,
    active: Boolean,
    themeMode: AppThemeMode,
    modifier: Modifier = Modifier,
) {
    val lineColor = when {
        !active -> when (themeMode) {
            AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant.copy(alpha = 0.7f)
            AppThemeMode.VOID -> VoidColors.OnSurfaceVariant.copy(alpha = 0.7f)
            AppThemeMode.AMBIENT -> HyprColors.TextSecondary.copy(alpha = 0.7f)
        }
        themeMode == AppThemeMode.AKIRA -> AkiraColors.Secondary
        themeMode == AppThemeMode.VOID -> VoidColors.Primary
        else -> HyprColors.BrandStart
    }
    val secondaryColor = when {
        !active -> lineColor
        themeMode == AppThemeMode.AKIRA -> AkiraColors.Primary
        themeMode == AppThemeMode.VOID -> VoidColors.Secondary
        else -> HyprColors.BrandEnd
    }
    val zeroColor = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.OutlineVariant
        AppThemeMode.VOID -> VoidColors.OutlineVariant
        AppThemeMode.AMBIENT -> HyprColors.SubtleDivider
    }

    Spacer(
        modifier = modifier.drawWithCache {
            val padY = 3.dp.toPx()
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
            val centerY = padY + usableH * 0.5f
            val count = EqualizerConfig.BAND_COUNT
            val stepX = if (count > 1) size.width / (count - 1) else size.width
            val span = (EqualizerConfig.MAX_DB - EqualizerConfig.MIN_DB).toFloat()
            val baselineStroke = 1.dp.toPx()

            val path = Path()
            for (i in 0 until count) {
                val x = i * stepX
                val db = bandsDb.getOrElse(i) { 0 }.coerceIn(EqualizerConfig.MIN_DB, EqualizerConfig.MAX_DB)
                val y = padY + ((EqualizerConfig.MAX_DB - db) / span) * usableH
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val curveBrush = Brush.horizontalGradient(listOf(lineColor, secondaryColor))
            val curveStroke = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )

            onDrawBehind {
                drawLine(
                    color = zeroColor,
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = baselineStroke,
                )
                drawPath(
                    path = path,
                    brush = curveBrush,
                    style = curveStroke,
                )
            }
        },
    )
}

@Composable
private fun EqualizerProfileCard(
    profile: EqualizerProfile,
    selected: Boolean,
    themeMode: AppThemeMode,
    onSelect: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraShapes.Sm
        AppThemeMode.VOID -> VoidShapes.Xl
        AppThemeMode.AMBIENT -> RoundedCornerShape(HyprDimens.CardRadius)
    }
    val bg = when (themeMode) {
        AppThemeMode.AKIRA -> if (selected) AkiraColors.SurfaceContainerHigh else AkiraColors.SurfaceContainer
        AppThemeMode.VOID -> if (selected) VoidColors.SurfaceContainerHigh else VoidColors.SurfaceContainerLow
        AppThemeMode.AMBIENT -> if (selected) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass
    }
    val borderMod = when {
        themeMode == AppThemeMode.AKIRA -> Modifier
            .border(if (selected) 1.5.dp else 1.dp, if (selected) AkiraColors.Secondary else AkiraColors.OutlineVariant, shape)
            .then(if (selected) Modifier.akiraLeftAccent(AkiraColors.Primary, 3.dp) else Modifier)
        themeMode == AppThemeMode.VOID -> Modifier
            .border(if (selected) 1.5.dp else 1.dp, if (selected) VoidColors.Primary else VoidColors.OutlineVariant, shape)
        selected -> Modifier.border(1.5.dp, HyprBrushes.BrandHorizontal, shape)
        else -> Modifier.border(1.dp, HyprColors.SubtleDivider, shape)
    }

    val deleteIcon = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraIcons.Trash
        AppThemeMode.VOID -> VoidIcons.Trash
        AppThemeMode.AMBIENT -> HyprIcons.Delete
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .then(borderMod)
            .clickable(onClick = onSelect)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EqualizerMiniCurve(
                bandsDb = profile.bandsDb,
                active = selected,
                themeMode = themeMode,
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .padding(end = 6.dp),
            )

            if (onRename != null || onDelete != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onRename != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(if (themeMode == AppThemeMode.AKIRA) AkiraShapes.Sm else CircleShape)
                                .clickable(onClick = onRename),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AkiraIcons.Edit,
                                contentDescription = "Renombrar ${profile.name}",
                                tint = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                                    AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                                    AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                                },
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    if (onDelete != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(if (themeMode == AppThemeMode.AKIRA) AkiraShapes.Sm else CircleShape)
                                .clickable(onClick = onDelete),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = deleteIcon,
                                contentDescription = "Eliminar ${profile.name}",
                                tint = when (themeMode) {
                                    AppThemeMode.AKIRA -> AkiraColors.Error
                                    AppThemeMode.VOID -> VoidColors.Error
                                    AppThemeMode.AMBIENT -> HyprColors.Error
                                },
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (themeMode == AppThemeMode.AKIRA) profile.name.uppercase() else profile.name,
                style = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraTextStyles.LabelLg
                    AppThemeMode.VOID -> VoidTextStyles.TitleMd.copy(fontSize = 14.sp)
                    AppThemeMode.AMBIENT -> MaterialTheme.typography.titleSmall
                },
                color = when (themeMode) {
                    AppThemeMode.AKIRA -> if (selected) AkiraColors.Secondary else AkiraColors.OnSurface
                    AppThemeMode.VOID -> VoidColors.OnSurface
                    AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val metaText = buildString {
                if (selected) append("Activo")
                if (profile.subtitle.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(profile.subtitle)
                } else if (profile.bassBoost > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("Graves ${profile.bassBoost}%")
                } else if (isEmpty()) {
                    append("10 bandas")
                }
            }
            Text(
                text = if (themeMode == AppThemeMode.AKIRA) metaText.uppercase() else metaText,
                style = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm.copy(fontSize = 10.sp)
                    AppThemeMode.VOID -> VoidTextStyles.LabelXs
                    AppThemeMode.AMBIENT -> MaterialTheme.typography.bodySmall
                },
                color = when {
                    selected -> when (themeMode) {
                        AppThemeMode.AKIRA -> AkiraColors.Primary
                        AppThemeMode.VOID -> VoidColors.Secondary
                        AppThemeMode.AMBIENT -> HyprColors.BrandStart
                    }
                    themeMode == AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                    themeMode == AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                    else -> HyprColors.TextSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EqualizerSurfaceCard(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit,
) {
    when (themeMode) {
        AppThemeMode.AKIRA -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .akiraCardSurface(
                    background = AkiraColors.SurfaceContainer,
                    borderColor = AkiraColors.OutlineVariant,
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }

        AppThemeMode.VOID -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(VoidShapes.Xl)
                .background(VoidColors.SurfaceContainerLow)
                .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }

        AppThemeMode.AMBIENT -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(HyprDimens.CardRadius))
                .background(HyprColors.SurfaceGlass)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

@Composable
private fun EqualizerActionButton(
    label: String,
    primary: Boolean,
    themeMode: AppThemeMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    when (themeMode) {
        AppThemeMode.AKIRA -> Box(
            modifier = modifier
                .defaultMinSize(minHeight = 42.dp)
                .clip(if (primary) chamferSm else AkiraShapes.Sm)
                .background(if (primary) AkiraColors.Secondary else AkiraColors.SurfaceContainer)
                .then(if (!primary) Modifier.border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm) else Modifier)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.uppercase(),
                style = AkiraTextStyles.LabelMd,
                color = if (primary) AkiraColors.OnSecondary else AkiraColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AppThemeMode.VOID -> Box(
            modifier = modifier
                .defaultMinSize(minHeight = 42.dp)
                .clip(CircleShape)
                .background(if (primary) VoidColors.Primary else VoidColors.SurfaceContainerLow)
                .then(if (!primary) Modifier.border(1.dp, VoidColors.OutlineVariant, CircleShape) else Modifier)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = VoidTextStyles.LabelSm,
                color = if (primary) VoidColors.OnPrimary else VoidColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AppThemeMode.AMBIENT -> HyprChip(
            text = label,
            selected = primary,
            fillWidth = true,
            onClick = onClick,
            modifier = modifier,
        )
    }
}

@Composable
private fun ProfileNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    themeMode: AppThemeMode,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val shape = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraShapes.Sm
        AppThemeMode.VOID -> VoidShapes.Xl
        AppThemeMode.AMBIENT -> RoundedCornerShape(HyprDimens.SheetTopRadius)
    }
    val containerBg = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.SurfaceContainer
        AppThemeMode.VOID -> VoidColors.SurfaceContainerLow
        AppThemeMode.AMBIENT -> HyprColors.SheetBg
    }
    val borderColor = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.Secondary
        AppThemeMode.VOID -> VoidColors.OutlineVariant
        AppThemeMode.AMBIENT -> HyprColors.SubtleDivider
    }
    val fieldShape = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraShapes.Sm
        AppThemeMode.VOID -> VoidShapes.Lg
        AppThemeMode.AMBIENT -> RoundedCornerShape(HyprDimens.ThumbRadius)
    }
    val fieldBg = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraColors.SurfaceContainerLow
        AppThemeMode.VOID -> VoidColors.SurfaceContainer
        AppThemeMode.AMBIENT -> HyprColors.Background
    }

    fun submit() {
        val clean = text.trim()
        if (clean.isNotEmpty()) onConfirm(clean)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(containerBg)
                .border(1.dp, borderColor, shape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (themeMode == AppThemeMode.AKIRA) title.uppercase() else title,
                style = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraTextStyles.HeadlineSm
                    AppThemeMode.VOID -> VoidTextStyles.HeadlineSm
                    AppThemeMode.AMBIENT -> MaterialTheme.typography.titleMedium
                },
                color = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraColors.OnSurface
                    AppThemeMode.VOID -> VoidColors.OnSurface
                    AppThemeMode.AMBIENT -> HyprColors.TextPrimary
                },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
                    .clip(fieldShape)
                    .background(fieldBg)
                    .border(
                        1.dp,
                        when (themeMode) {
                            AppThemeMode.AKIRA -> AkiraColors.Outline
                            AppThemeMode.VOID -> VoidColors.Outline
                            AppThemeMode.AMBIENT -> HyprColors.SubtleDivider
                        },
                        fieldShape,
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = "Ej. Bass Heavy, Vocal, Audífonos...",
                        style = when (themeMode) {
                            AppThemeMode.AKIRA -> AkiraTextStyles.BodySm
                            AppThemeMode.VOID -> VoidTextStyles.BodyMd
                            AppThemeMode.AMBIENT -> MaterialTheme.typography.bodyMedium
                        },
                        color = when (themeMode) {
                            AppThemeMode.AKIRA -> AkiraColors.OnSurfaceVariant
                            AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
                            AppThemeMode.AMBIENT -> HyprColors.TextSecondary
                        },
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { if (it.length <= 36) text = it },
                    singleLine = true,
                    textStyle = when (themeMode) {
                        AppThemeMode.AKIRA -> AkiraTextStyles.BodyMd.copy(color = AkiraColors.OnSurface)
                        AppThemeMode.VOID -> VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface)
                        AppThemeMode.AMBIENT -> MaterialTheme.typography.bodyMedium.copy(color = HyprColors.TextPrimary)
                    },
                    cursorBrush = SolidColor(
                        when (themeMode) {
                            AppThemeMode.AKIRA -> AkiraColors.Secondary
                            AppThemeMode.VOID -> VoidColors.Primary
                            AppThemeMode.AMBIENT -> HyprColors.BrandStart
                        }
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqualizerActionButton(
                    label = "Cancelar",
                    primary = false,
                    themeMode = themeMode,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                EqualizerActionButton(
                    label = confirmLabel,
                    primary = true,
                    themeMode = themeMode,
                    onClick = ::submit,
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (text.isBlank()) 0.45f else 1f),
                )
            }
        }
    }
}
