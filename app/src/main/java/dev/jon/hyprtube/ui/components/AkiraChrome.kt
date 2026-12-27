package dev.jon.hyprtube.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape

/**
 * Shared Cyber-HUD top brand header used across portrait screens in HyprTube Akira mode:
 * Chamfered crimson emblem + HYPRTUBE V6 + SYS.ON // NEO-TOKYO + optional Cyan Queue button.
 */
@Composable
fun AkiraTopBrandHeader(
    onOpenQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    bottomContent: (@Composable () -> Unit)? = null,
) {
    val chamferSm = rememberCyberChamferSmShape(8.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AkiraColors.SurfaceContainerLow)
            .drawBehind {
                drawLine(
                    color = AkiraColors.OutlineVariant,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "HYPRTUBE",
                            style = AkiraTextStyles.HeadlineLgMobile,
                            color = AkiraColors.OnSurface,
                        )
                        Box(
                            modifier = Modifier
                                .background(AkiraColors.Tertiary)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = AkiraTextStyles.LabelSm,
                                color = AkiraColors.OnTertiary,
                            )
                        }
                    }
                    Text(
                        text = "MÚSICA Y VIDEO",
                        style = AkiraTextStyles.LabelSm,
                        color = AkiraColors.Secondary,
                    )
                }
            }

            if (onOpenQueue != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(chamferSm)
                        .background(AkiraColors.SurfaceContainerHigh)
                        .border(1.dp, AkiraColors.Secondary, chamferSm)
                        .clickable(onClick = onOpenQueue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AkiraIcons.Queue,
                        contentDescription = "Abrir cola de reproducción",
                        tint = AkiraColors.Secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        bottomContent?.invoke()
    }
}

/**
 * Screen title strip with vertical neon accent bar and right-aligned telemetry tag.
 */
@Composable
fun AkiraScreenTitleStrip(
    title: String,
    telemetry: String,
    accentColor: Color = AkiraColors.Primary,
    telemetryColor: Color = AkiraColors.Tertiary,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = AkiraColors.OutlineVariant,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            Spacer(
                modifier = Modifier
                    .width(10.dp)
                    .height(20.dp)
                    .background(accentColor),
            )
            Text(
                text = title.uppercase(),
                style = AkiraTextStyles.HeadlineLgMobile,
                color = AkiraColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (telemetry.isNotBlank()) {
            Text(
                text = telemetry.uppercase(),
                style = AkiraTextStyles.LabelSm,
                color = telemetryColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * Section divider header with square neon dot, Exo 2 uppercase title, and optional right telemetry/action.
 */
@Composable
fun AkiraSectionHeader(
    title: String,
    dotColor: Color = AkiraColors.Primary,
    trailingText: String? = null,
    trailingColor: Color = AkiraColors.Tertiary,
    onTrailingClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = AkiraColors.OutlineVariant,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            Spacer(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor),
            )
            Text(
                text = title.uppercase(),
                style = AkiraTextStyles.HeadlineSm,
                color = AkiraColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText.uppercase(),
                style = AkiraTextStyles.LabelSm,
                color = trailingColor,
                maxLines = 1,
                modifier = if (onTrailingClick != null) {
                    Modifier.clickable(onClick = onTrailingClick).padding(vertical = 2.dp)
                } else {
                    Modifier
                },
            )
        }
    }
}

/**
 * Angular square-knob toggle matching `hyprtube_ajustes_cyberpunk_akira`:
 * 44x24dp `2dp` track, Electric Cyan fill + black square knob on right when ON;
 * SurfaceContainerHighest + Outline border + muted knob on left when OFF.
 */
@Composable
fun AkiraSquareSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(24.dp)
                .clip(AkiraShapes.Sm)
                .background(if (checked) AkiraColors.Secondary else AkiraColors.SurfaceContainerHighest)
                .then(
                    if (!checked) {
                        Modifier.border(1.dp, AkiraColors.Outline, AkiraShapes.Sm)
                    } else {
                        Modifier
                    }
                )
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Spacer(
                modifier = Modifier
                    .size(16.dp)
                    .background(if (checked) AkiraColors.OnSecondary else AkiraColors.OnSurfaceVariant),
            )
        }
    }
}

/**
 * Solid neon telemetry pill/badge (0dp or 2dp corners) matching Akira HUD labels.
 */
@Composable
fun AkiraTagBadge(
    text: String,
    containerColor: Color = AkiraColors.Background,
    contentColor: Color = AkiraColors.Secondary,
    borderColor: Color? = null,
    horizontalPad: Dp = 6.dp,
    verticalPad: Dp = 2.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(containerColor, AkiraShapes.None)
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, AkiraShapes.None) else Modifier
            )
            .padding(horizontal = horizontalPad, vertical = verticalPad),
    ) {
        Text(
            text = text.uppercase(),
            style = AkiraTextStyles.LabelSm,
            color = contentColor,
            maxLines = 1,
        )
    }
}
