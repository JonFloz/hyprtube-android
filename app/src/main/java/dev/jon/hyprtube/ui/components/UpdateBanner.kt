package dev.jon.hyprtube.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprBrushes
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape
import dev.jon.hyprtube.update.UpdatePhase
import dev.jon.hyprtube.update.UpdateState

@Composable
fun HyprUpdateBanner(
    state: UpdateState,
    onInstallClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAkira = isAkiraTheme()
    val isVoid = isVoidTheme()
    val chamferSm = rememberCyberChamferSmShape(8.dp)

    AnimatedVisibility(
        visible = state.shouldShowBanner,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        modifier = modifier,
    ) {
        val release = state.release ?: return@AnimatedVisibility
        val isReady = state.phase == UpdatePhase.READY
        val pct = (state.progress * 100f).toInt().coerceIn(0, 100)

        val containerShape = when {
            isAkira -> AkiraShapes.Sm
            isVoid -> VoidShapes.Xl
            else -> RoundedCornerShape(16.dp)
        }
        val bgColor = when {
            isAkira -> AkiraColors.SurfaceContainerHigh
            isVoid -> VoidColors.SurfaceContainerHigh
            else -> HyprColors.SheetBg
        }
        val borderColor = when {
            isAkira -> if (isReady) AkiraColors.Secondary else AkiraColors.Primary
            isVoid -> if (isReady) VoidColors.Primary else VoidColors.OutlineVariant
            else -> if (isReady) HyprColors.BrandStart else HyprColors.SubtleDivider
        }
        val accentColor = when {
            isAkira -> AkiraColors.Secondary
            isVoid -> VoidColors.Primary
            else -> HyprColors.BrandStart
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(containerShape)
                .background(bgColor)
                .border(1.dp, borderColor, containerShape)
                .then(if (isAkira) Modifier.akiraLeftAccent(accentColor, 3.dp) else Modifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(if (isAkira) AkiraShapes.Sm else CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isReady) HyprIcons.Check else HyprIcons.Download,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = when {
                            isReady && isAkira -> "NUEVA VERSIÓN // v${release.versionName}"
                            isReady -> "Actualización v${release.versionName} lista"
                            isAkira -> "DESCARGANDO v${release.versionName} · $pct%"
                            else -> "Descargando v${release.versionName} · $pct%"
                        },
                        style = when {
                            isAkira -> AkiraTextStyles.LabelMd
                            isVoid -> VoidTextStyles.TitleMd
                            else -> MaterialTheme.typography.titleSmall
                        },
                        color = when {
                            isAkira -> AkiraColors.OnSurface
                            isVoid -> VoidColors.OnSurface
                            else -> HyprColors.TextPrimary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            isReady -> "Toca Actualizar para instalar (la APK se borrará al terminar)"
                            else -> "Descarga automática desde GitHub Releases"
                        },
                        style = when {
                            isAkira -> AkiraTextStyles.LabelSm
                            isVoid -> VoidTextStyles.LabelXs
                            else -> MaterialTheme.typography.bodySmall
                        },
                        color = when {
                            isAkira -> AkiraColors.OnSurfaceVariant
                            isVoid -> VoidColors.OnSurfaceVariant
                            else -> HyprColors.TextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isReady) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 34.dp)
                            .clip(
                                when {
                                    isAkira -> chamferSm
                                    isVoid -> CircleShape
                                    else -> CircleShape
                                }
                            )
                            .then(
                                when {
                                    isAkira -> Modifier.background(AkiraColors.Secondary)
                                    isVoid -> Modifier.background(VoidColors.Primary)
                                    else -> Modifier.background(HyprBrushes.BrandHorizontal)
                                }
                            )
                            .clickable(onClick = onInstallClick)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isAkira) "ACTUALIZAR" else "Actualizar",
                            style = when {
                                isAkira -> AkiraTextStyles.LabelSm
                                isVoid -> VoidTextStyles.LabelXs
                                else -> MaterialTheme.typography.labelMedium
                            },
                            color = when {
                                isAkira -> AkiraColors.OnSecondary
                                isVoid -> VoidColors.OnPrimary
                                else -> HyprColors.Background
                            },
                            maxLines = 1,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HyprIcons.Close,
                        contentDescription = "Cerrar aviso",
                        tint = when {
                            isAkira -> AkiraColors.OnSurfaceVariant
                            isVoid -> VoidColors.OnSurfaceVariant
                            else -> HyprColors.TextSecondary
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (!isReady) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isAkira -> AkiraColors.SurfaceContainerHighest
                                isVoid -> VoidColors.SurfaceContainer
                                else -> HyprColors.ProgressTrack
                            }
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(state.progress.coerceIn(0.03f, 1f))
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                }
            }
        }
    }
}
