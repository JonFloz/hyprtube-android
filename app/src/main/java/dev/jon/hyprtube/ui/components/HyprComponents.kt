package dev.jon.hyprtube.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.jon.hyprtube.BuildConfig
import dev.jon.hyprtube.model.AppThemeMode
import dev.jon.hyprtube.model.ChapterItem
import dev.jon.hyprtube.model.DownloadMode
import dev.jon.hyprtube.model.EqualizerConfig
import dev.jon.hyprtube.model.SearchMode
import dev.jon.hyprtube.model.SleepTimerOption
import dev.jon.hyprtube.model.VideoItem
import dev.jon.hyprtube.model.YouTubeUrlParser
import dev.jon.hyprtube.player.PlaybackUiState
import dev.jon.hyprtube.ui.settings.EqualizerMiniCurve
import dev.jon.hyprtube.ui.theme.LocalHyprThemeMode
import dev.jon.hyprtube.ui.theme.AkiraColors
import dev.jon.hyprtube.ui.theme.AkiraIcons
import dev.jon.hyprtube.ui.theme.AkiraShapes
import dev.jon.hyprtube.ui.theme.AkiraTextStyles
import dev.jon.hyprtube.ui.theme.HyprBrushes
import dev.jon.hyprtube.ui.theme.HyprColors
import dev.jon.hyprtube.ui.theme.HyprDimens
import dev.jon.hyprtube.ui.theme.HyprIcons
import dev.jon.hyprtube.ui.theme.HyprTabularSmall
import dev.jon.hyprtube.ui.theme.HyprTypography
import dev.jon.hyprtube.ui.theme.LocalHyprLayout
import dev.jon.hyprtube.ui.theme.VoidColors
import dev.jon.hyprtube.ui.theme.VoidIcons
import dev.jon.hyprtube.ui.theme.VoidShapes
import dev.jon.hyprtube.ui.theme.VoidTextStyles
import dev.jon.hyprtube.ui.theme.akiraCardSurface
import dev.jon.hyprtube.ui.theme.akiraLeftAccent
import dev.jon.hyprtube.ui.theme.formatTwoDigits
import dev.jon.hyprtube.ui.theme.isAkiraTheme
import dev.jon.hyprtube.ui.theme.isVoidTheme
import dev.jon.hyprtube.ui.theme.rememberCyberChamferSmShape

private val VoidVideoRowTitleStyle = VoidTextStyles.TitleMd.copy(color = VoidColors.OnSurface)
private val VoidVideoRowMetaNormalStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.OnSurfaceVariant)
private val VoidVideoRowMetaPlayingStyle = VoidTextStyles.LabelSm.copy(color = VoidColors.Secondary)
private val AkiraVideoRowTitleNormalStyle = AkiraTextStyles.BodyMd.copy(color = AkiraColors.OnSurface)
private val AkiraVideoRowTitlePlayingStyle = AkiraTextStyles.BodyMd.copy(color = AkiraColors.Secondary)
private val AkiraVideoRowMetaStyle = AkiraTextStyles.LabelSm.copy(color = AkiraColors.OnSurfaceVariant)
private val AmbientVideoRowTitleNormalStyle = HyprTypography.titleMedium.copy(color = HyprColors.TextPrimary)
private val AmbientVideoRowTitlePlayingStyle = HyprTypography.titleMedium.copy(color = HyprColors.TextWhite)
private val AmbientVideoRowMetaStyle = HyprTypography.bodySmall.copy(color = HyprColors.TextSecondary)

/**
 * Standardized Coil thumbnail size buckets shared across Ambient, Akira HUD, and Void Bento.
 *
 * Benefits:
 * 1. Explicit `.size(w, h)` bypasses Coil's `ConstraintsSizeResolver` layout wait so cached
 *    bitmaps resolve synchronously on Frame 0 during fast scrolls in Explore & Library.
 * 2. Unified `memoryCacheKey` + `diskCacheKey` guarantees ~100% RAM cache reuse when switching
 *    between Ambient (92x56dp), Akira (46x46dp), and Void (48x48dp / 64x48dp) — zero blank
 *    flashes or re-decodes after changing themes!
 */
enum class HyprThumbBucket(val widthPx: Int, val heightPx: Int) {
    LIST(256, 256),
    HERO(480, 270),
}

@Composable
fun HyprThumbImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    bucket: HyprThumbBucket = HyprThumbBucket.LIST,
    contentScale: ContentScale = ContentScale.Crop,
    cornerRadius: Dp = 0.dp,
    cornerMaskColor: Color = Color.Unspecified,
) {
    val context = LocalContext.current
    val request = remember(url, bucket) {
        if (url.isBlank()) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(url)
                .size(bucket.widthPx, bucket.heightPx)
                .memoryCacheKey("$url@${bucket.widthPx}x${bucket.heightPx}")
                .diskCacheKey(url)
                .build()
        }
    }
    val maskMod = if (cornerRadius > 0.dp && cornerMaskColor != Color.Unspecified) {
        Modifier.drawWithCache {
            val r = cornerRadius.toPx()
            val fullRect = Rect(0f, 0f, size.width, size.height)
            val cornerMask = Path().apply {
                op(
                    Path().apply { addRect(fullRect) },
                    Path().apply { addRoundRect(RoundRect(fullRect, CornerRadius(r, r))) },
                    PathOperation.Difference,
                )
            }
            onDrawWithContent {
                drawContent()
                drawPath(path = cornerMask, color = cornerMaskColor)
            }
        }
    } else {
        Modifier
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier.then(maskMod),
    )
}

/**
 * Pill chip following Hypr Ambient spec:
 * - Padding 8 vertical, 14 horizontal.
 * - Unselected: white 7% surface.
 * - Selected: #17171D fill + 1.5dp brand horizontal gradient border (never solid gradient fill).
 */
@Composable
fun HyprChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null,
    fillWidth: Boolean = false,
) {
    if (isAkiraTheme()) {
        val shape = AkiraShapes.Sm
        val bg = if (selected) AkiraColors.Primary else AkiraColors.SurfaceContainer
        val fg = if (selected) AkiraColors.OnPrimary else AkiraColors.OnSurfaceVariant
        Row(
            modifier = modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .clip(shape)
                .background(bg)
                .then(
                    if (!selected) {
                        Modifier.border(1.dp, AkiraColors.OutlineVariant, shape)
                    } else {
                        Modifier
                    }
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text.uppercase(),
                style = AkiraTextStyles.LabelMd,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = "Quitar",
                    tint = if (selected) AkiraColors.OnPrimary else AkiraColors.OnSurfaceVariant,
                    modifier = Modifier
                        .size(14.dp)
                        .then(
                            if (onTrailingClick != null) {
                                Modifier.clickable(onClick = onTrailingClick)
                            } else {
                                Modifier
                            }
                        ),
                )
            }
        }
        return
    }

    if (isVoidTheme()) {
        val bg = if (selected) VoidColors.Primary else VoidColors.SurfaceContainerLow
        val fg = if (selected) VoidColors.OnPrimary else VoidColors.Secondary
        Row(
            modifier = modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .defaultMinSize(minHeight = 40.dp)
                .clip(CircleShape)
                .background(bg)
                .then(
                    if (!selected) Modifier.border(1.dp, VoidColors.OutlineVariant, CircleShape)
                    else Modifier
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = text,
                style = VoidTextStyles.LabelMd,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = "Quitar",
                    tint = if (selected) VoidColors.OnPrimary else VoidColors.OnSurfaceVariant,
                    modifier = Modifier
                        .size(14.dp)
                        .then(
                            if (onTrailingClick != null) Modifier.clickable(onClick = onTrailingClick)
                            else Modifier
                        ),
                )
            }
        }
        return
    }

    val shape = RoundedCornerShape(HyprDimens.PillRadius)
    Row(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(shape)
            .background(if (selected) HyprColors.ChipSelectedBg else HyprColors.SurfaceGlass)
            .then(
                if (selected) {
                    Modifier.border(
                        width = HyprDimens.ChipSelectedBorder,
                        brush = HyprBrushes.BrandHorizontal,
                        shape = shape,
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = HyprDimens.ChipPadH, vertical = HyprDimens.ChipPadV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = HyprColors.TextPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = HyprColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
        )
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = "Quitar",
                tint = HyprColors.TextSecondary,
                modifier = Modifier
                    .size(14.dp)
                    .then(
                        if (onTrailingClick != null) {
                            Modifier.clickable(onClick = onTrailingClick)
                        } else {
                            Modifier
                        }
                    ),
            )
        }
    }
}

/**
 * 3dp progress track (white 12%) with brand horizontal gradient fill (#33CCFF -> #FF4FD8).
 * Drawn purely in the Draw phase (zero re-measure/re-layout when progress ticks).
 */
@Composable
fun HyprProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = HyprDimens.ProgressBarH,
    akiraFillColor: Color = AkiraColors.Primary,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val akira = isAkiraTheme()
    val void = isVoidTheme()
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                if (akira) {
                    drawRect(color = AkiraColors.SurfaceContainerHighest)
                    if (clamped > 0f) {
                        val fillW = (size.width * clamped).coerceIn(0f, size.width)
                        drawRect(
                            color = akiraFillColor,
                            size = Size(fillW, size.height),
                        )
                    }
                } else if (void) {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = VoidColors.SurfaceContainerHighest,
                        cornerRadius = radius,
                    )
                    if (clamped > 0f) {
                        val fillW = (size.width * clamped).coerceIn(0f, size.width)
                        drawRoundRect(
                            color = VoidColors.Primary,
                            size = Size(fillW, size.height),
                            cornerRadius = radius,
                        )
                    }
                } else {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = HyprColors.ProgressTrack,
                        cornerRadius = radius,
                    )
                    if (clamped > 0f) {
                        val fillW = (size.width * clamped).coerceAtLeast(size.height)
                        drawRoundRect(
                            brush = HyprBrushes.BrandHorizontal,
                            size = Size(fillW.coerceAtMost(size.width), size.height),
                            cornerRadius = radius,
                        )
                    }
                }
            },
    )
}

/**
 * Custom 40x23 toggle switch matching mockup-codigo.html (.sw / .sw.y)
 * with 48dp minimum touch target.
 */
@Composable
fun HyprSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isAkiraTheme()) {
        AkiraSquareSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
        )
        return
    }
    if (isVoidTheme()) {
        VoidTogglePill(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
        )
        return
    }
    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "hyprSwitchThumb",
    )
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = HyprDimens.MinTouchTarget, minHeight = HyprDimens.MinTouchTarget)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Spacer(
            modifier = Modifier
                .width(HyprDimens.SwitchW)
                .height(HyprDimens.SwitchH)
                .drawBehind {
                    val r = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                    if (fraction > 0.01f) {
                        drawRoundRect(color = HyprColors.SwitchOff, cornerRadius = r)
                        drawRoundRect(brush = HyprBrushes.BrandHorizontal, alpha = fraction, cornerRadius = r)
                    } else {
                        drawRoundRect(color = HyprColors.SwitchOff, cornerRadius = r)
                    }
                    val thumbR = HyprDimens.SwitchThumb.toPx() * 0.5f
                    val pad = 3.dp.toPx() + thumbR
                    val cx = pad + (size.width - pad * 2f) * fraction
                    drawCircle(color = HyprColors.SwitchThumb, radius = thumbR, center = Offset(cx, size.height * 0.5f))
                },
        )
    }
}

/**
 * Translucent pill search bar (padding 13 vertical x 16 horizontal) with Paste URL & Clear support.
 */
@Composable
fun HyprSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onPasteUrl: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isAkiraTheme()) {
        val chamferSm = rememberCyberChamferSmShape(8.dp)
        Row(
            modifier = modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
                .clip(AkiraShapes.Sm)
                .background(AkiraColors.SurfaceContainer)
                .border(1.dp, AkiraColors.Outline, AkiraShapes.Sm)
                .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = AkiraIcons.Search,
                contentDescription = null,
                tint = AkiraColors.Secondary,
                modifier = Modifier.size(16.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Buscar videos, música o pegar enlace...",
                        style = AkiraTextStyles.BodyMd,
                        color = AkiraColors.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = AkiraTextStyles.BodyMd.copy(color = AkiraColors.OnSurface),
                    cursorBrush = SolidColor(AkiraColors.Secondary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(AkiraShapes.Sm)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AkiraIcons.Close,
                        contentDescription = "Limpiar búsqueda",
                        tint = AkiraColors.OnSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(chamferSm)
                    .background(AkiraColors.Secondary)
                    .clickable(onClick = onPasteUrl)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = AkiraIcons.Link,
                    contentDescription = "Pegar enlace",
                    tint = AkiraColors.OnSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "URL",
                    style = AkiraTextStyles.LabelMd,
                    color = AkiraColors.OnSecondary,
                )
            }
        }
        return
    }

    if (isVoidTheme()) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(CircleShape)
                .background(VoidColors.SurfaceContainerLow)
                .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = VoidIcons.Search,
                contentDescription = null,
                tint = VoidColors.OnSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Buscar canción, video o pegar URL...",
                        style = VoidTextStyles.BodyMd,
                        color = VoidColors.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = VoidTextStyles.BodyMd.copy(color = VoidColors.OnSurface),
                    cursorBrush = SolidColor(VoidColors.Primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(CircleShape)
                    .background(VoidColors.SurfaceContainer)
                    .clickable(onClick = onPasteUrl)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "URL",
                    style = VoidTextStyles.LabelSm,
                    color = VoidColors.Secondary,
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = VoidIcons.Close,
                        contentDescription = "Limpiar búsqueda",
                        tint = VoidColors.OnSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        return
    }

    val shape = RoundedCornerShape(HyprDimens.PillRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HyprDimens.MinTouchTarget)
            .clip(shape)
            .background(HyprColors.SurfaceGlass)
            .padding(horizontal = HyprDimens.SearchPadH, vertical = HyprDimens.SearchPadV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = "Buscar videos o pegar enlace",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HyprColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = HyprColors.TextPrimary),
                cursorBrush = SolidColor(HyprColors.BrandStart),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HyprIcons.Close,
                    contentDescription = "Limpiar",
                    tint = HyprColors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onPasteUrl),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HyprIcons.Link,
                    contentDescription = "Pegar enlace",
                    tint = HyprColors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Subtle, symmetric alpha horizontal fading-edge overflow using Offscreen compositing + BlendMode.DstIn.
 * Pair with `padding(horizontal = (marginH - 8.dp).coerceAtLeast(0.dp))` and inner `contentPadding = PaddingValues(horizontal = 8.dp)`
 * so both edges always fade smoothly and symmetrically without dimming the first/last item at rest.
 */
fun Modifier.fadingHorizontalEdge(
    enabled: Boolean,
    edgeWidth: Dp = 12.dp,
): Modifier = if (!enabled) {
    this
} else {
    this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithCache {
            val edgePx = edgeWidth.toPx().coerceAtMost(size.width * 0.16f)
            val startBrush = if (edgePx > 1f) {
                Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.45f to Color.Black.copy(alpha = 0.65f),
                    1.0f to Color.Black,
                    startX = 0f,
                    endX = edgePx,
                )
            } else {
                null
            }
            val endBrush = if (edgePx > 1f) {
                Brush.horizontalGradient(
                    0.0f to Color.Black,
                    0.55f to Color.Black.copy(alpha = 0.65f),
                    1.0f to Color.Transparent,
                    startX = size.width - edgePx,
                    endX = size.width,
                )
            } else {
                null
            }
            val edgeSize = Size(edgePx, size.height)
            val endTopLeft = Offset(size.width - edgePx, 0f)
            onDrawWithContent {
                drawContent()
                if (startBrush != null && endBrush != null) {
                    drawRect(
                        brush = startBrush,
                        topLeft = Offset.Zero,
                        size = edgeSize,
                        blendMode = BlendMode.DstIn,
                    )
                    drawRect(
                        brush = endBrush,
                        topLeft = endTopLeft,
                        size = edgeSize,
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
        }
}

@Composable
fun HyprModeChipRow(
    selectedMode: SearchMode,
    onSelectMode: (SearchMode) -> Unit,
    distributeEvenly: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (isAkiraTheme()) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val label = when (mode) {
                    SearchMode.ALL -> "TODO"
                    SearchMode.MUSIC -> "MÚSICA"
                    SearchMode.VIDEO -> "VIDEOS"
                    SearchMode.PLAYLIST -> "LISTAS"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(AkiraShapes.Sm)
                        .background(if (selected) AkiraColors.Primary else AkiraColors.SurfaceContainer)
                        .then(
                            if (!selected) Modifier.border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                            else Modifier
                        )
                        .clickable { onSelectMode(mode) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = AkiraTextStyles.LabelMd,
                        color = if (selected) AkiraColors.OnPrimary else AkiraColors.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (distributeEvenly && maxWidth >= 300.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchMode.entries.forEach { mode ->
                    HyprChip(
                        text = mode.label,
                        selected = mode == selectedMode,
                        onClick = { onSelectMode(mode) },
                    )
                }
            }
        } else {
            val scrollState = rememberScrollState()
            val canScroll by remember(scrollState) {
                derivedStateOf { scrollState.canScrollBackward || scrollState.canScrollForward }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fadingHorizontalEdge(enabled = canScroll, edgeWidth = 12.dp)
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchMode.entries.forEach { mode ->
                    HyprChip(
                        text = mode.label,
                        selected = mode == selectedMode,
                        onClick = { onSelectMode(mode) },
                    )
                }
            }
        }
    }
}

/**
 * Clean Hypr Ambient video row:
 * 92x56 rounded-10 thumbnail, 15 bold title, 11 secondary subtitle, right overflow menu (or custom trailing action).
 */
@Composable
fun HyprVideoRow(
    item: VideoItem,
    isFavorite: Boolean,
    isCurrentlyPlaying: Boolean = false,
    progressFraction: Float? = null,
    showDurationInMeta: Boolean = false,
    rowIndex: Int? = null,
    showHeartAction: Boolean = false,
    trailingIcon: ImageVector? = null,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onEnqueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    if (isAkiraTheme()) {
        val accentColor = if (rowIndex != null) AkiraColors.rowAccent(rowIndex) else AkiraColors.Secondary
        val metaLine = remember(
            item.channel,
            item.durationSec,
            item.viewsText,
            item.videoCountText,
            item.isPlaylist,
            showDurationInMeta,
        ) {
            buildList {
                if (item.channel.isNotBlank()) add(item.channel.uppercase())
                if (showDurationInMeta || item.displayDuration.isNotBlank()) {
                    val dur = if (item.isPlaylist) item.videoCountText.ifBlank { "PLAYLIST" } else item.displayDuration
                    if (dur.isNotBlank()) add(dur.uppercase())
                }
            }.joinToString(" // ")
        }

        Column(
            modifier = modifier
                .fillMaxWidth()
                .akiraCardSurface(
                    background = if (isCurrentlyPlaying) AkiraColors.SurfaceContainerHigh else AkiraColors.SurfaceContainer,
                    borderColor = if (isCurrentlyPlaying) AkiraColors.Secondary else AkiraColors.OutlineVariant,
                    leftAccentColor = if (rowIndex != null) accentColor else null,
                    leftAccentWidth = 2.dp,
                )
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (rowIndex != null) {
                    Text(
                        text = formatTwoDigits(rowIndex + 1),
                        style = AkiraTextStyles.LabelSm,
                        color = accentColor,
                        modifier = Modifier.width(20.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(AkiraColors.SurfaceContainerHighest),
                ) {
                    HyprThumbImage(
                        url = item.normalizedThumbnailUrl,
                        contentDescription = item.title,
                        bucket = HyprThumbBucket.LIST,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BasicText(
                        text = item.title,
                        style = if (isCurrentlyPlaying) AkiraVideoRowTitlePlayingStyle else AkiraVideoRowTitleNormalStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (metaLine.isNotBlank()) {
                        BasicText(
                            text = metaLine,
                            style = AkiraVideoRowMetaStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (showHeartAction) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clickable(interactionSource = null, indication = null, onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFavorite) AkiraIcons.HeartFilled else AkiraIcons.Heart,
                            contentDescription = if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                            tint = if (isFavorite) AkiraColors.Primary else AkiraColors.OnSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 46.dp)
                            .clickable(interactionSource = null, indication = null, onClick = { menuExpanded = true }),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (trailingIcon != null) {
                            Icon(
                                imageVector = trailingIcon,
                                contentDescription = "Opciones",
                                tint = AkiraColors.OnSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            VoidMoreDotsIcon(tint = AkiraColors.OnSurfaceVariant)
                        }
                    }
                    if (menuExpanded) {
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = AkiraColors.SurfaceContainerLow,
                            border = BorderStroke(1.dp, AkiraColors.Outline),
                        ) {
                            if (onRemoveFromQueue != null) {
                                DropdownMenuItem(
                                    text = { Text("Quitar de la cola", style = AkiraTextStyles.BodyMd, color = AkiraColors.Error) },
                                    onClick = { menuExpanded = false; onRemoveFromQueue() },
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (item.isPlaylist) "Reproducir playlist siguiente" else "Reproducir siguiente",
                                        style = AkiraTextStyles.BodyMd,
                                        color = AkiraColors.OnSurface,
                                    )
                                },
                                onClick = { menuExpanded = false; onPlayNext() },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (item.isPlaylist) "Añadir playlist a la cola" else "Añadir al final de la cola",
                                        style = AkiraTextStyles.BodyMd,
                                        color = AkiraColors.OnSurface,
                                    )
                                },
                                onClick = { menuExpanded = false; onEnqueue() },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                                        style = AkiraTextStyles.BodyMd,
                                        color = AkiraColors.Primary,
                                    )
                                },
                                onClick = { menuExpanded = false; onToggleFavorite() },
                            )
                            if (onAddToPlaylist != null && !item.isPlaylist) {
                                DropdownMenuItem(
                                    text = { Text("Añadir a playlist", style = AkiraTextStyles.BodyMd, color = AkiraColors.OnSurface) },
                                    onClick = { menuExpanded = false; onAddToPlaylist() },
                                )
                            }
                            if (BuildConfig.ENABLE_DOWNLOADS && !item.isPlaylist && !item.isLocal) {
                                DropdownMenuItem(
                                    text = { Text("Descargar MP4 / MP3", style = AkiraTextStyles.BodyMd, color = AkiraColors.Tertiary) },
                                    onClick = { menuExpanded = false; onDownload() },
                                )
                            }
                            if (!item.isLocal) {
                                DropdownMenuItem(
                                    text = { Text("Compartir enlace", style = AkiraTextStyles.BodyMd, color = AkiraColors.Secondary) },
                                    onClick = { menuExpanded = false; onShare() },
                                )
                            }
                        }
                    }
                }
            }

            if (progressFraction != null && progressFraction > 0.02f) {
                HyprProgressBar(
                    progress = progressFraction,
                    height = 3.dp,
                    akiraFillColor = accentColor,
                )
            }
        }
        return
    }

    if (isVoidTheme()) {
        val metaLine = remember(
            item.channel,
            item.durationSec,
            item.viewsText,
            item.videoCountText,
            item.isPlaylist,
            showDurationInMeta,
        ) {
            buildList {
                if (item.channel.isNotBlank()) add(item.channel)
                val dur = if (item.isPlaylist) item.videoCountText.ifBlank { "Playlist" } else item.displayDuration
                if (dur.isNotBlank()) add(dur)
                if (showDurationInMeta && item.viewsText.isNotBlank()) add(item.viewsText)
            }.joinToString(" · ")
        }
        val rowBg = if (isCurrentlyPlaying) VoidColors.SurfaceContainer else VoidColors.SurfaceContainerLow
        Column(
            modifier = modifier
                .fillMaxWidth()
                .drawBehind {
                    val r = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                    val sw = 1.dp.toPx()
                    drawRoundRect(color = rowBg, cornerRadius = r)
                    drawRoundRect(
                        color = VoidColors.OutlineVariant,
                        topLeft = Offset(sw * 0.5f, sw * 0.5f),
                        size = Size(size.width - sw, size.height - sw),
                        cornerRadius = r,
                        style = Stroke(width = sw),
                    )
                }
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HyprThumbImage(
                    url = item.normalizedThumbnailUrl,
                    contentDescription = item.title,
                    bucket = HyprThumbBucket.LIST,
                    cornerRadius = 12.dp,
                    cornerMaskColor = rowBg,
                    modifier = Modifier
                        .size(width = if (item.isMusic) 48.dp else 64.dp, height = 48.dp)
                        .background(VoidColors.SurfaceContainer),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BasicText(
                        text = item.title,
                        style = VoidVideoRowTitleStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (metaLine.isNotBlank()) {
                        BasicText(
                            text = metaLine,
                            style = if (isCurrentlyPlaying) VoidVideoRowMetaPlayingStyle else VoidVideoRowMetaNormalStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (showHeartAction) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFavorite) VoidIcons.HeartFilled else VoidIcons.Heart,
                            contentDescription = if (isFavorite) "Quitar de favoritas" else "Guardar en favoritas",
                            tint = if (isFavorite) VoidColors.Primary else VoidColors.OnSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 52.dp)
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                onClick = { menuExpanded = true },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (trailingIcon != null) {
                            Icon(
                                imageVector = trailingIcon,
                                contentDescription = "Opciones",
                                tint = VoidColors.OnSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            VoidMoreDotsIcon()
                        }
                    }
                    if (menuExpanded) {
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = VoidColors.SurfaceContainer,
                            border = BorderStroke(1.dp, VoidColors.OutlineVariant),
                        ) {
                            if (onRemoveFromQueue != null) {
                                DropdownMenuItem(
                                    text = { Text("Quitar de la cola", style = VoidTextStyles.BodyMd, color = VoidColors.Error) },
                                    onClick = { menuExpanded = false; onRemoveFromQueue() },
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (item.isPlaylist) "Reproducir playlist siguiente" else "Reproducir siguiente",
                                        style = VoidTextStyles.BodyMd,
                                        color = VoidColors.OnSurface,
                                    )
                                },
                                onClick = { menuExpanded = false; onPlayNext() },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (item.isPlaylist) "Añadir playlist a la cola" else "Añadir al final de la cola",
                                        style = VoidTextStyles.BodyMd,
                                        color = VoidColors.OnSurface,
                                    )
                                },
                                onClick = { menuExpanded = false; onEnqueue() },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                                        style = VoidTextStyles.BodyMd,
                                        color = VoidColors.OnSurface,
                                    )
                                },
                                onClick = { menuExpanded = false; onToggleFavorite() },
                            )
                            if (onAddToPlaylist != null && !item.isPlaylist) {
                                DropdownMenuItem(
                                    text = { Text("Añadir a playlist", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurface) },
                                    onClick = { menuExpanded = false; onAddToPlaylist() },
                                )
                            }
                            if (BuildConfig.ENABLE_DOWNLOADS && !item.isPlaylist && !item.isLocal) {
                                DropdownMenuItem(
                                    text = { Text("Descargar MP4 / MP3", style = VoidTextStyles.BodyMd, color = VoidColors.Secondary) },
                                    onClick = { menuExpanded = false; onDownload() },
                                )
                            }
                            if (!item.isLocal) {
                                DropdownMenuItem(
                                    text = { Text("Compartir enlace", style = VoidTextStyles.BodyMd, color = VoidColors.OnSurfaceVariant) },
                                    onClick = { menuExpanded = false; onShare() },
                                )
                            }
                        }
                    }
                }
            }
            if (progressFraction != null && progressFraction > 0.02f) {
                VoidLinearProgress(
                    progress = progressFraction,
                    height = 3.dp,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                )
            }
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
    ) {
        Box(
            modifier = Modifier
                .width(HyprDimens.VideoThumbW)
                .height(HyprDimens.VideoThumbH)
                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(HyprColors.SurfaceGlass),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier.matchParentSize(),
            )
            if (progressFraction != null && progressFraction > 0.02f) {
                HyprProgressBar(
                    progress = progressFraction,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BasicText(
                text = item.title,
                style = if (isCurrentlyPlaying) AmbientVideoRowTitlePlayingStyle else AmbientVideoRowTitleNormalStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val metaLine = remember(
                item.channel,
                item.durationSec,
                item.viewsText,
                item.videoCountText,
                item.isPlaylist,
                showDurationInMeta,
            ) {
                buildList {
                    if (item.channel.isNotBlank()) add(item.channel)
                    if (showDurationInMeta) {
                        val dur = if (item.isPlaylist) item.videoCountText.ifBlank { "Playlist" } else item.displayDuration
                        if (dur.isNotBlank()) add(dur)
                        if (item.viewsText.isNotBlank()) add(item.viewsText)
                    }
                }.joinToString(" · ")
            }
            if (metaLine.isNotBlank()) {
                BasicText(
                    text = metaLine,
                    style = AmbientVideoRowMetaStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 36.dp, minHeight = HyprDimens.MinTouchTarget)
                    .clickable(interactionSource = null, indication = null, onClick = { menuExpanded = true }),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (trailingIcon != null) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = "Opciones",
                        tint = HyprColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    VoidMoreDotsIcon(tint = HyprColors.TextSecondary)
                }
            }
            if (menuExpanded) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = HyprColors.SheetBg,
                border = BorderStroke(1.dp, HyprColors.SubtleDivider),
            ) {
                if (onRemoveFromQueue != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Quitar de la cola",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HyprColors.Error,
                            )
                        },
                        onClick = { menuExpanded = false; onRemoveFromQueue() },
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            if (item.isPlaylist) "Reproducir playlist siguiente" else "Reproducir siguiente",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HyprColors.TextPrimary,
                        )
                    },
                    onClick = { menuExpanded = false; onPlayNext() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (item.isPlaylist) "Añadir playlist a la cola" else "Añadir al final de la cola",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HyprColors.TextPrimary,
                        )
                    },
                    onClick = { menuExpanded = false; onEnqueue() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HyprColors.TextPrimary,
                        )
                    },
                    onClick = { menuExpanded = false; onToggleFavorite() },
                )
                if (onAddToPlaylist != null && !item.isPlaylist) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Añadir a playlist",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HyprColors.TextPrimary,
                            )
                        },
                        onClick = { menuExpanded = false; onAddToPlaylist() },
                    )
                }
                if (BuildConfig.ENABLE_DOWNLOADS && !item.isPlaylist && !item.isLocal) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Descargar MP4 / MP3",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HyprColors.BrandStart,
                            )
                        },
                        onClick = { menuExpanded = false; onDownload() },
                    )
                }
                if (!item.isLocal) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Compartir enlace",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HyprColors.TextSecondary,
                            )
                        },
                        onClick = { menuExpanded = false; onShare() },
                    )
                }
            }
            }
        }
    }
}

/**
 * Grid card for wide/tablet layouts, styled purely with Hypr Ambient tokens.
 */
@Composable
fun HyprVideoGridCard(
    item: VideoItem,
    isFavorite: Boolean,
    isCurrentlyPlaying: Boolean = false,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onEnqueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(HyprDimens.CardRadius))
            .background(HyprColors.SurfaceGlass)
            .then(
                if (isCurrentlyPlaying) {
                    Modifier.border(
                        HyprDimens.ChipSelectedBorder,
                        HyprBrushes.BrandHorizontal,
                        RoundedCornerShape(HyprDimens.CardRadius),
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                .background(HyprColors.SheetBg),
        ) {
            AsyncImage(
                model = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    item.channel.takeIf { it.isNotBlank() },
                    (if (item.isPlaylist) item.videoCountText.ifBlank { "Playlist" } else item.displayDuration).takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = HyprColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { menuExpanded = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HyprIcons.MoreVert,
                        contentDescription = "Opciones",
                        tint = HyprColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (menuExpanded) {
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = HyprColors.SheetBg,
                    border = BorderStroke(1.dp, HyprColors.SubtleDivider),
                ) {
                    DropdownMenuItem(
                        text = { Text("Reproducir siguiente", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onPlayNext() },
                    )
                    DropdownMenuItem(
                        text = { Text("Añadir al final de la cola", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onEnqueue() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isFavorite) "Quitar favorito" else "Favorito", color = HyprColors.TextPrimary) },
                        onClick = { menuExpanded = false; onToggleFavorite() },
                    )
                    if (BuildConfig.ENABLE_DOWNLOADS && !item.isPlaylist) {
                        DropdownMenuItem(
                            text = { Text("Descargar MP4 / MP3", color = HyprColors.BrandStart) },
                            onClick = { menuExpanded = false; onDownload() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Compartir", color = HyprColors.TextSecondary) },
                        onClick = { menuExpanded = false; onShare() },
                    )
                }
                }
            }
        }
    }
}

/**
 * Floating Hypr Ambient MiniPlayer:
 * Margin horizontal 8dp, bottom 6dp, bg #22222A, radius 14dp, thumb 54x38 (radius 10dp),
 * 15 bold title, 11 secondary author, Play/Pause icon, 3dp gradient bar along bottom.
 * Preserves swipe up to expand & swipe left/right to skip next/prev.
 */
@Composable
fun HyprMiniPlayer(
    playback: PlaybackUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = playback.currentItem ?: return
    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    HyprMiniPlayerView(
        item = item,
        isPlaying = playback.isPlaying,
        isResolving = playback.isResolving,
        isBuffering = playback.isBuffering,
        onExpand = onExpand,
        onTogglePlayPause = onTogglePlayPause,
        onSkipNext = onSkipNext,
        onSkipPrevious = onSkipPrevious,
        progressBar = { HyprProgressBar(progress = progress) },
        modifier = modifier,
    )
}

/**
 * Isolated MiniPlayer body: accepts a dedicated `progressBar` composable slot so 500ms playback
 * position ticks redraw ONLY the 3dp progress bar without ever recomposing the cover or title.
 */
@Composable
fun HyprMiniPlayerView(
    item: VideoItem,
    isPlaying: Boolean,
    isResolving: Boolean,
    isBuffering: Boolean,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    progressBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragAccumX by remember { mutableFloatStateOf(0f) }

    if (isAkiraTheme()) {
        val chamferSm = rememberCyberChamferSmShape(8.dp)
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clip(chamferSm)
                .background(AkiraColors.SurfaceContainer)
                .border(1.dp, AkiraColors.Outline, chamferSm)
                .akiraLeftAccent(AkiraColors.Primary, 4.dp)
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
                    .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HyprThumbImage(
                    url = item.normalizedThumbnailUrl,
                    contentDescription = item.title,
                    bucket = HyprThumbBucket.LIST,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(AkiraShapes.Sm)
                        .background(AkiraColors.SurfaceContainerHighest)
                        .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = item.title,
                        style = AkiraTextStyles.BodyMd,
                        color = AkiraColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val modeTag = if (item.isLocal) "LOCAL" else "EN LÍNEA"
                    val sub = when {
                        isResolving -> "CARGANDO..."
                        isBuffering -> "CARGANDO..."
                        else -> "${item.channel.ifBlank { "CANAL" }.uppercase()} · $modeTag"
                    }
                    Text(
                        text = sub,
                        style = AkiraTextStyles.LabelSm,
                        color = AkiraColors.Secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onToggleFavorite != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(AkiraShapes.Sm)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFavorite) AkiraIcons.HeartFilled else AkiraIcons.Heart,
                            contentDescription = if (isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                            tint = if (isFavorite) AkiraColors.Primary else AkiraColors.OnSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(AkiraShapes.Sm)
                        .background(AkiraColors.Primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) AkiraIcons.Pause else AkiraIcons.Play,
                        contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                        tint = AkiraColors.OnPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            progressBar()
        }
        return
    }

    if (isVoidTheme()) {
        val layout = LocalHyprLayout.current
        if (layout.useNavRail) {
            VoidLandscapeMiniPlayerCard(
                item = item,
                isPlaying = isPlaying,
                isResolving = isResolving,
                isBuffering = isBuffering,
                onExpand = onExpand,
                onTogglePlayPause = onTogglePlayPause,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                progressBar = progressBar,
                modifier = modifier,
            )
        } else {
            VoidMiniPlayerCard(
                item = item,
                isPlaying = isPlaying,
                isResolving = isResolving,
                isBuffering = isBuffering,
                onExpand = onExpand,
                onTogglePlayPause = onTogglePlayPause,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                progressBar = progressBar,
                modifier = modifier,
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = HyprDimens.MiniPlayerMarginH, end = HyprDimens.MiniPlayerMarginH, bottom = 6.dp)
            .clip(RoundedCornerShape(HyprDimens.MiniPlayerRadius))
            .background(HyprColors.MiniPlayerBg)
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
            .clickable(onClick = onExpand)
            .padding(start = 7.dp, top = 7.dp, end = 12.dp, bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.RowItemGap),
        ) {
            HyprThumbImage(
                url = item.normalizedThumbnailUrl,
                contentDescription = item.title,
                bucket = HyprThumbBucket.LIST,
                modifier = Modifier
                    .width(HyprDimens.MiniPlayerThumbW)
                    .height(HyprDimens.MiniPlayerThumbH)
                    .clip(RoundedCornerShape(HyprDimens.ThumbRadius))
                    .background(HyprColors.SurfaceGlass),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = HyprColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = when {
                    isResolving -> "Cargando…"
                    isBuffering -> "Cargando…"
                    else -> item.channel.ifBlank { "Canal" }
                }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = HyprColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) HyprIcons.Pause else HyprIcons.Play,
                    contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    tint = HyprColors.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        progressBar()
    }
}

/**
 * Adaptive Hypr Ambient option panel:
 * - Landscape / Fullscreen: right side panel 260dp wide, #17171DF5, padding 18dp (matches pantallas.png).
 * - Portrait: bottom sheet #1B1B22 with top corners 22dp (matches SKILL.md).
 */
@Composable
fun HyprAdaptiveOptionPanel(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (isAkiraTheme()) {
        val chamferSm = rememberCyberChamferSmShape(8.dp)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscapeOrWide = maxWidth > maxHeight || maxWidth >= 560.dp
            val scrimColor = if (isLandscapeOrWide) AkiraColors.ScrimLight else AkiraColors.Scrim
            val portraitMaxHeight = (maxHeight * 0.78f).coerceAtLeast(280.dp)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )

            if (isLandscapeOrWide) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(HyprDimens.SidePanelWidth)
                        .fillMaxHeight()
                        .background(AkiraColors.SurfaceContainerLow)
                        .akiraLeftAccent(AkiraColors.Primary, 2.dp)
                        .then(if (isFullscreen) Modifier.displayCutoutPadding() else Modifier.statusBarsPadding().navigationBarsPadding())
                        .imePadding()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AkiraPanelHeader(title = title, subtitle = subtitle, badge = badge, onDismiss = onDismiss)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(chamferSm)
                            .background(AkiraColors.Primary)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "CERRAR PANEL",
                            style = AkiraTextStyles.LabelSm,
                            color = AkiraColors.OnPrimary,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .heightIn(max = portraitMaxHeight)
                        .background(AkiraColors.SurfaceContainerLow)
                        .drawBehind {
                            drawLine(
                                color = AkiraColors.Primary,
                                start = Offset.Zero,
                                end = Offset(size.width, 0f),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                        .navigationBarsPadding()
                        .imePadding()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Spacer(
                            modifier = Modifier
                                .width(48.dp)
                                .height(4.dp)
                                .background(AkiraColors.Outline),
                        )
                    }
                    AkiraPanelHeader(title = title, subtitle = subtitle, badge = badge, onDismiss = onDismiss)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(chamferSm)
                            .background(AkiraColors.Primary)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "CERRAR",
                            style = AkiraTextStyles.LabelMd,
                            color = AkiraColors.OnPrimary,
                        )
                    }
                }
            }
        }
        return
    }

    if (isVoidTheme()) {
        val layout = LocalHyprLayout.current
        val isLandscapeOrWide = layout.isLandscape || layout.widthDp >= 560.dp
        val portraitMaxHeight = (layout.heightDp * 0.80f).coerceAtLeast(300.dp)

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

            if (isLandscapeOrWide) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(292.dp)
                        .fillMaxHeight()
                        .background(VoidColors.SurfaceContainerLow)
                        .drawBehind {
                            drawLine(
                                color = VoidColors.OutlineVariant,
                                start = Offset.Zero,
                                end = Offset(0f, size.height),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                        .then(if (isFullscreen) Modifier.displayCutoutPadding() else Modifier.statusBarsPadding().navigationBarsPadding())
                        .imePadding()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    VoidPanelHeader(title = title, subtitle = subtitle, badge = badge, onDismiss = onDismiss)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .heightIn(max = portraitMaxHeight)
                        .clip(VoidShapes.SheetTop)
                        .background(VoidColors.SurfaceContainerLow)
                        .navigationBarsPadding()
                        .imePadding()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(horizontal = 20.dp)
                        .padding(top = 12.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Spacer(
                            modifier = Modifier
                                .width(40.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(VoidColors.Outline),
                        )
                    }
                    VoidPanelHeader(title = title, subtitle = subtitle, badge = badge, onDismiss = onDismiss)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscapeOrWide = maxWidth > maxHeight || maxWidth >= 560.dp
        val scrimColor = if (isLandscapeOrWide) HyprColors.PanelScrimLandscape else HyprColors.PanelScrimPortrait
        val portraitMaxHeight = (maxHeight * 0.72f).coerceAtLeast(260.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        if (isLandscapeOrWide) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(HyprDimens.SidePanelWidth)
                    .fillMaxHeight()
                    .background(HyprColors.SidePanelBg)
                    .then(if (isFullscreen) Modifier.displayCutoutPadding() else Modifier.statusBarsPadding().navigationBarsPadding())
                    .imePadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(HyprDimens.ScreenMarginH),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PanelHeader(title = title, subtitle = subtitle, badge = badge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content,
                )
            }
        } else {
            val shape = RoundedCornerShape(
                topStart = HyprDimens.SheetTopRadius,
                topEnd = HyprDimens.SheetTopRadius,
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = portraitMaxHeight)
                    .clip(shape)
                    .background(HyprColors.SheetBg)
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(horizontal = HyprDimens.ScreenMarginH, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                PanelHeader(title = title, subtitle = subtitle, badge = badge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun AkiraPanelHeader(
    title: String,
    subtitle: String?,
    badge: String?,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AkiraShapes.Sm)
            .background(AkiraColors.SurfaceContainer)
            .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
            .akiraLeftAccent(AkiraColors.Primary, 4.dp)
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title.uppercase(),
                    style = AkiraTextStyles.HeadlineSm,
                    color = AkiraColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!badge.isNullOrBlank()) {
                    AkiraTagBadge(
                        text = badge,
                        containerColor = AkiraColors.Tertiary,
                        contentColor = AkiraColors.OnTertiary,
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle.uppercase(),
                    style = AkiraTextStyles.LabelSm,
                    color = AkiraColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(AkiraShapes.Sm)
                .background(AkiraColors.SurfaceContainerHigh)
                .border(1.dp, AkiraColors.OutlineVariant, AkiraShapes.Sm)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AkiraIcons.Close,
                contentDescription = "Cerrar",
                tint = AkiraColors.OnSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun VoidPanelHeader(
    title: String,
    subtitle: String?,
    badge: String?,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = VoidTextStyles.HeadlineLgMobile,
                    color = VoidColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!badge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(VoidColors.SurfaceContainer)
                            .border(1.dp, VoidColors.OutlineVariant, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = badge,
                            style = VoidTextStyles.LabelSm,
                            color = VoidColors.Secondary,
                        )
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = VoidTextStyles.LabelSm,
                    color = VoidColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(VoidColors.SurfaceContainer)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = VoidIcons.Close,
                contentDescription = "Cerrar",
                tint = VoidColors.OnSurface,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun PanelHeader(
    title: String,
    subtitle: String?,
    badge: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = HyprColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    style = HyprTabularSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = HyprColors.BrandStart,
                )
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = HyprColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadOptionsSheet(
    item: VideoItem,
    availableHeights: List<Int>,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (DownloadMode, String) -> Unit,
) {
    val rawHeights = (if (availableHeights.isNotEmpty()) availableHeights else listOf(2160, 1440, 1080, 720, 480, 360))
        .map { dev.jon.hyprtube.model.StreamBundle.snapToStandardHeight(it) }
        .distinct()
        .sortedDescending()
    val videoHeights = rawHeights.filter { it >= 360 }.ifEmpty { rawHeights }

    val isAkira = isAkiraTheme()
    val isVoid = isVoidTheme()
    HyprAdaptiveOptionPanel(
        title = "Descargar",
        subtitle = item.title,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        Text(
            text = when {
                isAkira -> "01 // VIDEO MP4 (MOVIES/HYPRTUBE)"
                isVoid -> "VIDEO MP4 · MOVIES/HYPRTUBE"
                else -> "Video MP4 (Movies/HyprTube)"
            },
            style = when {
                isAkira -> AkiraTextStyles.LabelSm
                isVoid -> VoidTextStyles.LabelSm
                else -> MaterialTheme.typography.bodySmall
            },
            color = when {
                isAkira -> AkiraColors.Secondary
                isVoid -> VoidColors.OnSurfaceVariant
                else -> HyprColors.TextSecondary
            },
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
            verticalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            videoHeights.forEach { h ->
                val label = when (h) {
                    2160 -> "2160p (4K)"
                    1440 -> "1440p (2K)"
                    else -> "${h}p"
                }
                HyprChip(
                    text = label,
                    selected = false,
                    onClick = { onSelect(DownloadMode.MP4, h.toString()) },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = when {
            isAkira -> AkiraColors.OutlineVariant
            isVoid -> VoidColors.OutlineVariant
            else -> HyprColors.SubtleDivider
        })
        Spacer(Modifier.height(2.dp))

        Text(
            text = when {
                isAkira -> "02 // AUDIO MP3 CON CARÁTULA"
                isVoid -> "AUDIO MP3 CON CARÁTULA"
                else -> "Audio MP3 con carátula"
            },
            style = when {
                isAkira -> AkiraTextStyles.LabelSm
                isVoid -> VoidTextStyles.LabelSm
                else -> MaterialTheme.typography.bodySmall
            },
            color = when {
                isAkira -> AkiraColors.Secondary
                isVoid -> VoidColors.OnSurfaceVariant
                else -> HyprColors.TextSecondary
            },
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
            verticalArrangement = Arrangement.spacedBy(HyprDimens.ChipGap),
        ) {
            listOf(
                "320K" to "MP3 320k",
                "V0" to "MP3 V0 (~245k)",
                "240K" to "MP3 240k",
                "192K" to "MP3 192k",
                "128K" to "MP3 128k",
            ).forEach { (q, lbl) ->
                HyprChip(
                    text = lbl,
                    selected = q == "V0",
                    onClick = { onSelect(DownloadMode.MP3, q) },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        HyprChip(
            text = "Audio M4A / Opus directo",
            selected = false,
            fillWidth = true,
            onClick = { onSelect(DownloadMode.M4A, "best") },
        )
    }
}

@Composable
fun SimpleOptionSheet(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    HyprAdaptiveOptionPanel(
        title = title,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        options.forEach { (key, label) ->
            HyprChip(
                text = label,
                selected = key == selectedKey,
                fillWidth = true,
                onClick = { onSelect(key) },
            )
        }
    }
}

@Composable
fun SleepTimerSheet(
    activeOption: SleepTimerOption,
    remainingSec: Int,
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (SleepTimerOption) -> Unit,
) {
    val badge = if (remainingSec > 0) YouTubeUrlParser.formatDuration(remainingSec) else null
    HyprAdaptiveOptionPanel(
        title = "Temporizador",
        badge = badge,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        SleepTimerOption.entries.forEach { opt ->
            HyprChip(
                text = opt.label,
                selected = opt == activeOption,
                fillWidth = true,
                onClick = { onSelect(opt) },
            )
        }
    }
}

@Composable
fun AudioFxSheet(
    equalizer: EqualizerConfig,
    isFullscreen: Boolean = false,
    onSelectOff: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onOpenEqualizerSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val themeMode = LocalHyprThemeMode.current
    val isAkira = themeMode == AppThemeMode.AKIRA
    val isVoid = themeMode == AppThemeMode.VOID
    val isCustomUnsaved = equalizer.enabled && (equalizer.activeProfile == null || equalizer.isModifiedFromActiveProfile)
    val badgeText = when {
        !equalizer.enabled -> "OFF"
        isCustomUnsaved -> "Personalizado"
        else -> equalizer.activeDisplayName ?: "Activo"
    }

    HyprAdaptiveOptionPanel(
        title = "Ecualizador",
        badge = badgeText,
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        // 1. Apagar ecualizador
        AudioFxProfileRow(
            title = "Apagado",
            subtitle = "Audio original sin ecualización",
            bandsDb = null,
            selected = !equalizer.enabled,
            themeMode = themeMode,
            onClick = onSelectOff,
        )

        // 2. If user has active unsaved curve (enabled without matching a saved profile), show it clearly
        if (isCustomUnsaved) {
            val customSub = if (equalizer.bassBoost > 0) {
                "Ajuste actual · Graves ${equalizer.bassBoost}%"
            } else {
                "Ajuste actual en Ajustes"
            }
            AudioFxProfileRow(
                title = "Personalizado",
                subtitle = customSub,
                bandsDb = equalizer.bandsDb,
                selected = true,
                themeMode = themeMode,
                onClick = onOpenEqualizerSettings,
            )
        }

        // 3. Built-in acoustically tuned presets (Modo Normal, AirPods, Audífonos QKZ, Parlante Bluetooth)
        AudioFxSectionLabel(
            text = if (isAkira) "PERFILES PREDETERMINADOS" else "Perfiles predeterminados",
            themeMode = themeMode,
        )
        equalizer.builtInProfiles.forEach { preset ->
            val isSelected = equalizer.enabled && equalizer.activeProfileId == preset.id && !equalizer.isModifiedFromActiveProfile
            val meta = buildString {
                if (preset.subtitle.isNotBlank()) append(preset.subtitle)
                if (preset.bassBoost > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("Graves ${preset.bassBoost}%")
                }
            }.ifBlank { "10 bandas" }
            AudioFxProfileRow(
                title = preset.name,
                subtitle = meta,
                bandsDb = preset.bandsDb,
                selected = isSelected,
                themeMode = themeMode,
                onClick = { onSelectProfile(preset.id) },
            )
        }

        // 4. User's custom profiles
        AudioFxSectionLabel(
            text = if (isAkira) "PERFILES PROPIOS (${equalizer.profiles.size})" else "Perfiles propios (${equalizer.profiles.size})",
            themeMode = themeMode,
        )
        if (equalizer.profiles.isEmpty()) {
            Text(
                text = "Crea y guarda tus propios perfiles desde Ajustes → Ecualizador.",
                style = if (isVoid) VoidTextStyles.BodyMd else MaterialTheme.typography.bodySmall,
                color = when {
                    isAkira -> AkiraColors.OnSurfaceVariant
                    isVoid -> VoidColors.OnSurfaceVariant
                    else -> HyprColors.TextSecondary
                },
                modifier = Modifier.padding(vertical = 2.dp),
            )
        } else {
            equalizer.profiles.forEach { profile ->
                val isSelected = equalizer.enabled && equalizer.activeProfileId == profile.id && !equalizer.isModifiedFromActiveProfile
                val meta = if (profile.bassBoost > 0) {
                    "Graves ${profile.bassBoost}%"
                } else {
                    "10 bandas"
                }
                AudioFxProfileRow(
                    title = profile.name,
                    subtitle = meta,
                    bandsDb = profile.bandsDb,
                    selected = isSelected,
                    themeMode = themeMode,
                    onClick = { onSelectProfile(profile.id) },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        HyprChip(
            text = "Configurar ecualizador",
            selected = false,
            fillWidth = true,
            onClick = onOpenEqualizerSettings,
        )
    }
}

@Composable
private fun AudioFxSectionLabel(
    text: String,
    themeMode: AppThemeMode,
) {
    Text(
        text = text,
        style = when (themeMode) {
            AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm
            AppThemeMode.VOID -> VoidTextStyles.LabelXs
            AppThemeMode.AMBIENT -> MaterialTheme.typography.labelSmall
        },
        color = when (themeMode) {
            AppThemeMode.AKIRA -> AkiraColors.Tertiary
            AppThemeMode.VOID -> VoidColors.OnSurfaceVariant
            AppThemeMode.AMBIENT -> HyprColors.TextSecondary
        },
        modifier = Modifier.padding(top = 6.dp, bottom = 1.dp),
    )
}

@Composable
private fun AudioFxProfileRow(
    title: String,
    subtitle: String,
    bandsDb: List<Int>?,
    selected: Boolean,
    themeMode: AppThemeMode,
    onClick: () -> Unit,
) {
    val shape = when (themeMode) {
        AppThemeMode.AKIRA -> AkiraShapes.Sm
        AppThemeMode.VOID -> VoidShapes.Lg
        AppThemeMode.AMBIENT -> RoundedCornerShape(HyprDimens.MiniPlayerRadius)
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(shape)
            .background(bg)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (themeMode == AppThemeMode.AKIRA) title.uppercase() else title,
                style = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraTextStyles.LabelLg
                    AppThemeMode.VOID -> VoidTextStyles.TitleMd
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
            Text(
                text = if (themeMode == AppThemeMode.AKIRA) subtitle.uppercase() else subtitle,
                style = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraTextStyles.LabelSm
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

        if (bandsDb != null) {
            EqualizerMiniCurve(
                bandsDb = bandsDb,
                active = selected,
                themeMode = themeMode,
                modifier = Modifier
                    .width(56.dp)
                    .height(22.dp),
            )
        }

        if (selected) {
            Icon(
                imageVector = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraIcons.Check
                    AppThemeMode.VOID -> VoidIcons.Check
                    AppThemeMode.AMBIENT -> HyprIcons.Check
                },
                contentDescription = "Seleccionado",
                tint = when (themeMode) {
                    AppThemeMode.AKIRA -> AkiraColors.Secondary
                    AppThemeMode.VOID -> VoidColors.Primary
                    AppThemeMode.AMBIENT -> HyprColors.BrandStart
                },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun ChaptersSheet(
    chapters: List<ChapterItem>,
    currentPositionMs: Long,
    isFullscreen: Boolean = false,
    onSelectChapter: (ChapterItem) -> Unit,
    onDismiss: () -> Unit,
) {
    HyprAdaptiveOptionPanel(
        title = "Capítulos",
        badge = "${chapters.size}",
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        val curSec = currentPositionMs / 1000.0
        chapters.forEach { ch ->
            val isCurrent = curSec >= ch.startTimeSec - 0.5 && (ch.endTimeSec <= ch.startTimeSec || curSec < ch.endTimeSec)
            val time = YouTubeUrlParser.formatDuration(ch.startTimeSec)
            HyprChip(
                text = "$time · ${ch.title}",
                selected = isCurrent,
                fillWidth = true,
                onClick = { onSelectChapter(ch) },
            )
        }
    }
}

@Composable
fun OpenSourceLicensesSheet(
    isFullscreen: Boolean = false,
    onDismiss: () -> Unit,
) {
    val entries = listOf(
        "HyprTube" to "GNU GPLv3 · Cliente multimedia alternativo de código abierto sin afiliación con Google/YouTube.",
        "NewPipeExtractor" to "GNU GPLv3 · Extracción de metadatos y streams (TeamNewPipe).",
        "LAME (libmp3lame)" to "GNU LGPLv2.1+ · Codificador MP3 nativo integrado en core-download.",
        "AndroidX & Media3" to "Apache 2.0 · Jetpack Compose, ExoPlayer, Room, DataStore y WorkManager.",
        "OkHttp & Coil 3" to "Apache 2.0 · Cliente HTTP y caché de miniaturas.",
        "Inter Font" to "SIL OFL 1.1 · Tipografía de interfaz (Rasmus Andersson).",
        "SponsorBlock API" to "Opcional y configurable · Consulta únicamente el ID/hash público del video sin telemetría.",
    )
    val isAkira = isAkiraTheme()
    val isVoid = isVoidTheme()
    HyprAdaptiveOptionPanel(
        title = "Licencias Open Source",
        isFullscreen = isFullscreen,
        onDismiss = onDismiss,
    ) {
        entries.forEach { (name, detail) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        when {
                            isAkira -> Modifier.akiraCardSurface(
                                background = AkiraColors.SurfaceContainer,
                                borderColor = AkiraColors.OutlineVariant,
                                leftAccentColor = AkiraColors.Secondary,
                                leftAccentWidth = 2.dp,
                            )
                            isVoid -> Modifier
                                .clip(VoidShapes.Lg)
                                .background(VoidColors.SurfaceContainer)
                                .border(1.dp, VoidColors.OutlineVariant, VoidShapes.Lg)
                            else -> Modifier
                                .clip(RoundedCornerShape(HyprDimens.CardRadius))
                                .background(HyprColors.SurfaceGlass)
                        }
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (isAkira) name.uppercase() else name,
                    style = when {
                        isAkira -> AkiraTextStyles.LabelMd
                        isVoid -> VoidTextStyles.TitleMd
                        else -> MaterialTheme.typography.titleMedium
                    },
                    color = when {
                        isAkira -> AkiraColors.OnSurface
                        isVoid -> VoidColors.OnSurface
                        else -> HyprColors.TextPrimary
                    },
                )
                Text(
                    text = detail,
                    style = if (isVoid) VoidTextStyles.BodyMd else MaterialTheme.typography.bodySmall,
                    color = when {
                        isAkira -> AkiraColors.OnSurfaceVariant
                        isVoid -> VoidColors.OnSurfaceVariant
                        else -> HyprColors.TextSecondary
                    },
                )
            }
        }
    }
}
