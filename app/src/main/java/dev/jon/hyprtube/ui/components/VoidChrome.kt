package dev.jon.hyprtube.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidDimens
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles

/**
 * Ultra-minimal Editorial Header from HyprTube Void:
 * `HYPRTUBE • <TAG>` in Space Mono 11.5sp + `Space Grotesk` 22sp title + trailing pill/circle actions.
 */
@Composable
fun VoidEditorialHeader(
    tag: String,
    dotColor: Color,
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = VoidDimens.PageMargin)
            .padding(top = 18.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = "HYPRTUBE",
                    style = VoidTextStyles.LabelSm,
                    color = VoidColors.OnSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = tag.uppercase(),
                    style = VoidTextStyles.LabelSm,
                    color = VoidColors.OnSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                text = title,
                style = VoidTextStyles.HeadlineLgMobile,
                color = VoidColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

/**
 * 44dp circular icon button matching Void's `w-11 h-11 rounded-full bg-surface-container-low border border-outline-variant`.
 */
@Composable
fun VoidCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 18.dp,
    border: Boolean = true,
) {
    val bg = if (active) VoidColors.Primary else VoidColors.SurfaceContainerLow
    val fg = if (active) VoidColors.OnPrimary else VoidColors.OnSurface
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (border && !active) Modifier.border(1.dp, VoidColors.OutlineVariant, CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Pill capsule button matching Void's `min-h-[44px] rounded-full` action buttons.
 */
@Composable
fun VoidPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    primary: Boolean = false,
    minHeight: Dp = 44.dp,
    horizontalPadding: Dp = 14.dp,
    textColor: Color? = null,
) {
    val bg = if (primary) VoidColors.Primary else VoidColors.SurfaceContainerLow
    val fg = textColor ?: if (primary) VoidColors.OnPrimary else VoidColors.OnSurface
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (!primary) Modifier.border(1.dp, VoidColors.OutlineVariant, CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = text,
            style = VoidTextStyles.LabelSm,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Segmented capsule switcher matching Void's `p-1 rounded-full bg-surface-container-low border border-outline-variant`.
 */
@Composable
fun VoidSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    bordered: Boolean = true,
    fillWidth: Boolean = true,
    minHeight: Dp = 32.dp,
) {
    val compactFourCol = fillWidth && options.size >= 4
    Row(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(CircleShape)
            .background(VoidColors.SurfaceContainerLow)
            .then(
                if (bordered) Modifier.border(1.dp, VoidColors.OutlineVariant, CircleShape)
                else Modifier
            )
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .then(if (fillWidth) Modifier.weight(1f) else Modifier)
                    .defaultMinSize(minHeight = minHeight)
                    .clip(CircleShape)
                    .background(if (selected) VoidColors.Primary else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(horizontal = if (compactFourCol) 2.dp else if (fillWidth) 6.dp else 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = if (compactFourCol) {
                        VoidTextStyles.LabelXs.copy(fontSize = 10.sp, letterSpacing = 0.sp)
                    } else {
                        VoidTextStyles.LabelSm
                    },
                    color = if (selected) VoidColors.OnPrimary else VoidColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Hoisted shapes for virtualized Void tonal grouped rows — avoids allocating new
 * `RoundedCornerShape` objects per row and avoids RRect clipping completely on middle rows.
 */
val VoidGroupedRowTopShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
val VoidGroupedRowBottomShape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)

/**
 * Single-pass Draw-phase surface for virtualized tonal grouped rows:
 * clips ONLY top/bottom rows, paints container fill + 1dp hairline bottom divider in one draw pass
 * with zero nested Column or HorizontalDivider child composables.
 */
fun Modifier.voidGroupedRowSurface(
    isFirst: Boolean,
    isLast: Boolean,
    containerColor: Color = VoidColors.SurfaceContainerLow,
    dividerColor: Color = VoidColors.OutlineVariant,
): Modifier {
    val clipped = when {
        isFirst && isLast -> this.clip(VoidShapes.Xl)
        isFirst -> this.clip(VoidGroupedRowTopShape)
        isLast -> this.clip(VoidGroupedRowBottomShape)
        else -> this
    }
    return clipped.drawBehind {
        drawRect(color = containerColor)
        if (!isLast) {
            val strokePx = 1.dp.toPx()
            val y = size.height - strokePx * 0.5f
            drawLine(
                color = dividerColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = strokePx,
            )
        }
    }
}

/**
 * Ultra-lightweight 3-dot vertical overflow icon drawn purely in Draw phase (3 circles).
 * Eliminates `rememberVectorPainter` subcomposition overhead on every list row during fast flings.
 */
@Composable
fun VoidMoreDotsIcon(
    tint: Color = VoidColors.OnSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier
            .size(16.dp)
            .drawBehind {
                val r = 1.35.dp.toPx()
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val step = 4.6.dp.toPx()
                drawCircle(color = tint, radius = r, center = Offset(cx, cy - step))
                drawCircle(color = tint, radius = r, center = Offset(cx, cy))
                drawCircle(color = tint, radius = r, center = Offset(cx, cy + step))
            },
    )
}

/**
 * Lightweight chevron-right icon drawn directly in Draw phase (2 strokes).
 */
@Composable
fun VoidChevronRightIcon(
    tint: Color = VoidColors.OnSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier
            .size(16.dp)
            .drawBehind {
                val sw = 1.6.dp.toPx()
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val dx = 3.dp.toPx()
                val dy = 4.5.dp.toPx()
                val tip = Offset(cx + dx, cy)
                drawLine(color = tint, start = Offset(cx - dx, cy - dy), end = tip, strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color = tint, start = tip, end = Offset(cx - dx, cy + dy), strokeWidth = sw, cap = StrokeCap.Round)
            },
    )
}

/**
 * Void 36x20 toggle pill (`w-9 h-5 rounded-full`), crisp stark white when ON, graphite when OFF.
 * Rendered purely in Draw phase (1 node, zero relayouts during toggle animation).
 */
@Composable
fun VoidTogglePill(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "voidToggleThumb",
    )
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Spacer(
            modifier = Modifier
                .width(36.dp)
                .height(20.dp)
                .drawBehind {
                    val trackRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                    val trackColor = lerp(VoidColors.SurfaceContainerHighest, VoidColors.Primary, fraction)
                    val thumbColor = lerp(VoidColors.OnSurfaceVariant, VoidColors.OnPrimary, fraction)
                    drawRoundRect(color = trackColor, cornerRadius = trackRadius)
                    val thumbRadius = 8.dp.toPx()
                    val pad = 2.dp.toPx() + thumbRadius
                    val cx = pad + (size.width - pad * 2f) * fraction
                    drawCircle(color = thumbColor, radius = thumbRadius, center = Offset(cx, size.height * 0.5f))
                },
        )
    }
}

/**
 * Unified Tonal Surface Group matching Void's `rounded-xl bg-surface-container-low divide-y divide-outline-variant`.
 */
@Composable
fun VoidTonalGroup(
    modifier: Modifier = Modifier,
    containerColor: Color = VoidColors.SurfaceContainerLow,
    border: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(VoidShapes.Xl)
            .background(containerColor)
            .then(
                if (border) Modifier.border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
                else Modifier
            ),
        content = content,
    )
}

@Composable
fun VoidHairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = VoidColors.OutlineVariant,
    )
}

/**
 * Void Progress Track (`h-1` / `4dp` rounded-full `#22222B` track with stark `#F5F5F7` fill).
 * Drawn purely in Draw phase (zero Measure/Layout passes on progress updates).
 */
@Composable
fun VoidLinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    fillColor: Color = VoidColors.Primary,
    trackColor: Color = VoidColors.SurfaceContainerHighest,
) {
    val clamped = progress.coerceIn(0f, 1f)
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                val r = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                drawRoundRect(color = trackColor, cornerRadius = r)
                if (clamped > 0f) {
                    val fillW = (size.width * clamped).coerceIn(0f, size.width)
                    drawRoundRect(color = fillColor, size = Size(fillW, size.height), cornerRadius = r)
                }
            },
    )
}

/**
 * Portrait Floating Void Mini-Player matching `code.html`:
 * `rounded-xl bg-surface-container border border-outline-variant px-3 py-2`
 * 40dp cover + Geist title / Space Mono artist + 44dp primary Play circle + 44dp Skip Next circle.
 * Preserves vertical swipe up to expand and horizontal swipe to skip prev/next.
 */
@Composable
fun VoidMiniPlayerCard(
    item: VideoItem,
    isPlaying: Boolean,
    isResolving: Boolean,
    isBuffering: Boolean,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    progressBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragAccumX by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(VoidShapes.Xl)
            .background(VoidColors.SurfaceContainer)
            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount < -18f) onExpand()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumX = 0f },
                    onDragEnd = {
                        if (dragAccumX < -90f) onSkipNext()
                        else if (dragAccumX > 90f) onSkipPrevious()
                        dragAccumX = 0f
                    },
                ) { _, dragAmount -> dragAccumX += dragAmount }
            }
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier
                    .size(40.dp)
                    .clip(VoidShapes.Md)
                    .background(VoidColors.SurfaceContainerHigh),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = item.title,
                    style = VoidTextStyles.LabelLg,
                    color = VoidColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = when {
                    isResolving -> "Resolviendo..."
                    isBuffering -> "Cargando..."
                    else -> item.channel.ifBlank { if (item.isLocal) "Local" else "YouTube" }
                }
                Text(
                    text = sub,
                    style = VoidTextStyles.LabelSm,
                    color = VoidColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isResolving || isBuffering) {
                        CircularProgressIndicator(
                            color = VoidColors.OnPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) VoidIcons.Pause else VoidIcons.Play,
                            contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                            tint = VoidColors.OnPrimary,
                            modifier = Modifier
                                .size(16.dp)
                                .then(if (!isPlaying) Modifier.offset(x = 1.dp) else Modifier),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSkipNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = VoidIcons.SkipNext,
                        contentDescription = "Siguiente pista",
                        tint = VoidColors.Secondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Box(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 5.dp)) {
            progressBar()
        }
    }
}

/**
 * Compact Landscape Mini-Player matching `hyprtube_explorar_horizontal_bento/code.html`:
 * `h-12 rounded-xl bg-surface-container-low px-3`, 32dp cover, single-line Title · Artist, Prev/Play/Next circles.
 */
@Composable
fun VoidLandscapeMiniPlayerCard(
    item: VideoItem,
    isPlaying: Boolean,
    isResolving: Boolean,
    isBuffering: Boolean,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    progressBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(VoidShapes.Xl)
            .background(VoidColors.SurfaceContainerLow)
            .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Xl)
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier
                    .size(32.dp)
                    .clip(VoidShapes.Sm)
                    .background(VoidColors.SurfaceContainerHigh),
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.title,
                    style = VoidTextStyles.BodyMd,
                    color = VoidColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val sub = when {
                    isResolving -> " · Resolviendo..."
                    isBuffering -> " · Cargando..."
                    item.channel.isNotBlank() -> " · ${item.channel}"
                    else -> ""
                }
                if (sub.isNotEmpty()) {
                    Text(
                        text = sub,
                        style = VoidTextStyles.BodyMd,
                        color = VoidColors.Secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSkipPrevious),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = VoidIcons.SkipPrev,
                        contentDescription = "Anterior",
                        tint = VoidColors.OnSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(VoidColors.Primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) VoidIcons.Pause else VoidIcons.Play,
                        contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                        tint = VoidColors.OnPrimary,
                        modifier = Modifier
                            .size(15.dp)
                            .then(if (!isPlaying) Modifier.offset(x = 1.dp) else Modifier),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSkipNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = VoidIcons.SkipNext,
                        contentDescription = "Siguiente",
                        tint = VoidColors.OnSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Box(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 4.dp)) {
            progressBar()
        }
    }
}
