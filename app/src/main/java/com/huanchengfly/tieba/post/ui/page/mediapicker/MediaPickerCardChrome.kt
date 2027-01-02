package com.huanchengfly.tieba.post.ui.page.mediapicker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.invertChipBackground
import com.huanchengfly.tieba.post.ui.common.theme.compose.invertChipContent
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.SheetDefaults
import com.huanchengfly.tieba.post.ui.widgets.compose.SheetDragHandle
import com.huanchengfly.tieba.post.ui.widgets.compose.SlideEasing
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.utils.ThemeUtil
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal val MediaPickerScrimColor = SheetDefaults.ScrimColor
internal const val MediaPickerEnterAnimDurationMillis = SheetDefaults.EnterDurationMillis
internal const val MediaPickerExitAnimDurationMillis = SheetDefaults.ExitDurationMillis

internal val MediaPickerSheetShape = SheetDefaults.TopShape
internal val MediaPickerTileShape = RoundedCornerShape(12.dp)
internal val MediaPickerBadgeShape = RoundedCornerShape(6.dp)
internal const val MediaPickerGridColumns = 3
internal val MediaPickerGridContentPadding = PaddingValues(14.dp)
internal val MediaPickerGridSpacing = 8.dp
internal const val MediaPickerSheetHeightFraction = 0.84f
internal val MediaPickerSheetMaxWidth = 640.dp

data class MediaPickerBucketChip(
    val id: String,
    val name: String,
    val count: Int,
)

@Composable
fun mediaPickerCardSurfaceColor(): Color {
    return ExtendedTheme.colors.windowBackground
}

@Composable
fun mediaPickerTonalSurfaceColor(
    cardColor: Color = mediaPickerCardSurfaceColor(),
): Color {
    val colors = ExtendedTheme.colors
    return if (colors.chip != cardColor && colors.chip.alpha >= 0.5f) {
        colors.chip
    } else {
        colors.text.copy(alpha = 0.08f)
    }
}

@Composable
fun mediaPickerDividerColor(
    cardColor: Color = mediaPickerCardSurfaceColor(),
): Color {
    val colors = ExtendedTheme.colors
    return if (colors.divider != cardColor && colors.divider.alpha >= 0.5f) {
        colors.divider
    } else {
        colors.text.copy(alpha = 0.08f)
    }
}

/**
 * Shared bottom-up floating sheet container for both the built-in photo picker and video picker.
 * Slides smoothly up from the bottom edge, supports dragging down on the handle/header to dismiss,
 * and keeps the sheet surface extending cleanly behind the translucent navigation bar.
 */
@Composable
fun MediaPickerSheetOverlay(
    visible: Boolean,
    dismissEnabled: Boolean = true,
    onDismissRequest: () -> Unit,
    header: @Composable (dragModifier: Modifier) -> Unit,
    banner: (@Composable () -> Unit)? = null,
    buckets: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val dragDismissDistancePx = with(density) { 360.dp.toPx() }
    val dragOffset = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible && dragOffset.value != 0f) {
            dragOffset.snapTo(0f)
        }
    }

    val dragProgress = (dragOffset.value / dragDismissDistancePx).coerceIn(0f, 1f)
    val baseScrimAlpha by animateFloatAsState(
        targetValue = if (visible) MediaPickerScrimColor.alpha else 0f,
        animationSpec = tween(
            durationMillis = if (visible) {
                MediaPickerEnterAnimDurationMillis
            } else {
                MediaPickerExitAnimDurationMillis
            }
        ),
        label = "MediaPickerScrimAlpha",
    )
    val effectiveScrimAlpha = (baseScrimAlpha * (1f - dragProgress * 0.65f)).coerceIn(0f, 1f)

    val draggableState = rememberDraggableState { delta ->
        if (!dismissEnabled) return@rememberDraggableState
        val next = (dragOffset.value + delta).coerceAtLeast(0f)
        coroutineScope.launch { dragOffset.snapTo(next) }
    }
    val dragModifier = Modifier.draggable(
        state = draggableState,
        orientation = Orientation.Vertical,
        enabled = dismissEnabled,
        onDragStopped = { velocity ->
            if (dragOffset.value >= dismissThresholdPx || velocity > 900f) {
                onDismissRequest()
            } else {
                coroutineScope.launch {
                    dragOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
            }
        },
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = effectiveScrimAlpha))
                .pointerInput(dismissEnabled) {
                    detectTapGestures(
                        onTap = {
                            if (dismissEnabled) {
                                onDismissRequest()
                            }
                        }
                    )
                }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(
                        durationMillis = MediaPickerEnterAnimDurationMillis,
                        easing = SlideEasing,
                    ),
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(
                        durationMillis = MediaPickerExitAnimDurationMillis,
                        easing = SlideEasing,
                    ),
                ),
            ) {
                MediaPickerBottomSheet(
                    modifier = Modifier.offset { IntOffset(0, dragOffset.value.roundToInt()) },
                    dragModifier = dragModifier,
                    header = { header(dragModifier) },
                    banner = banner,
                    buckets = buckets,
                    footer = footer,
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun MediaPickerBottomSheet(
    modifier: Modifier = Modifier,
    dragModifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    banner: (@Composable () -> Unit)? = null,
    buckets: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val cardColor = mediaPickerCardSurfaceColor()
    val dividerColor = mediaPickerDividerColor(cardColor)
    val sheetInteractionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = MediaPickerSheetMaxWidth)
            .fillMaxHeight(fraction = MediaPickerSheetHeightFraction)
            .shadow(
                elevation = 16.dp,
                shape = MediaPickerSheetShape,
                ambientColor = Color.Black.copy(alpha = 0.20f),
                spotColor = Color.Black.copy(alpha = 0.26f),
            )
            .clip(MediaPickerSheetShape)
            .background(cardColor)
            .clickable(
                interactionSource = sheetInteractionSource,
                indication = null,
                onClick = {},
            )
            .navigationBarsPadding()
    ) {
        MediaPickerSheetHandle(modifier = dragModifier)
        header()
        banner?.invoke()
        buckets?.invoke()
        VerticalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = dividerColor,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            content = content,
        )
        if (footer != null) {
            VerticalDivider(color = dividerColor)
            footer()
        }
    }
}

@Composable
private fun MediaPickerSheetHandle(modifier: Modifier = Modifier) {
    SheetDragHandle(modifier = modifier, topPadding = 10.dp, bottomPadding = 2.dp)
}

@Composable
fun MediaPickerCardHeader(
    title: String,
    systemPickerLabel: String,
    onSystemPickerClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    extraAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.h6,
            fontWeight = FontWeight.Bold,
            color = ExtendedTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        extraAction?.invoke()
        MediaPickerPill(
            text = systemPickerLabel,
            selected = false,
            onClick = onSystemPickerClick,
        )
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(id = R.string.btn_close),
                tint = ExtendedTheme.colors.text,
            )
        }
    }
}

@Composable
fun MediaPickerPartialAccessBanner(
    message: String,
    actionText: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(mediaPickerTonalSurfaceColor())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.caption,
            color = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = actionText,
            style = MaterialTheme.typography.caption,
            fontWeight = FontWeight.Bold,
            color = ExtendedTheme.colors.accent,
            modifier = Modifier.clickable(onClick = onActionClick),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPickerBucketRow(
    buckets: List<MediaPickerBucketChip>,
    selectedBucketId: String,
    onSelectBucket: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canExpand = buckets.size > 2
    var expanded by remember(buckets.size) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "MediaPickerBucketChevron",
    )

    LaunchedEffect(selectedBucketId, expanded, buckets) {
        if (!expanded) {
            val selectedIndex = buckets.indexOfFirst { it.id == selectedBucketId }
            if (selectedIndex >= 0) {
                listState.animateScrollToItem(selectedIndex)
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        verticalAlignment = Alignment.Top,
    ) {
        if (expanded && canExpand) {
            FlowRow(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                buckets.forEach { bucket ->
                    MediaPickerPill(
                        text = "${bucket.name} (${bucket.count})",
                        selected = selectedBucketId == bucket.id,
                        onClick = {
                            onSelectBucket(bucket.id)
                            expanded = false
                        },
                    )
                }
            }
        } else {
            LazyRow(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = if (canExpand) 8.dp else 16.dp,
                    top = 6.dp,
                    bottom = 6.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(buckets, key = { it.id }) { bucket ->
                    MediaPickerPill(
                        text = "${bucket.name} (${bucket.count})",
                        selected = selectedBucketId == bucket.id,
                        onClick = { onSelectBucket(bucket.id) },
                    )
                }
            }
        }

        if (canExpand) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 6.dp, end = 12.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(mediaPickerTonalSurfaceColor())
                    .clickable { expanded = !expanded },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(
                        id = if (expanded) {
                            R.string.desc_collapse_media_folders
                        } else {
                            R.string.desc_expand_media_folders
                        }
                    ),
                    tint = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
                )
            }
        }
    }
}

@Composable
fun MediaPickerPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unselectedBg = mediaPickerTonalSurfaceColor()
    val unselectedFg = if (ThemeUtil.isTranslucentTheme(ExtendedTheme.colors.theme)) {
        ExtendedTheme.colors.textSecondary
    } else {
        ExtendedTheme.colors.onChip
    }
    val targetBg = if (selected) ExtendedTheme.colors.invertChipBackground else unselectedBg
    val targetFg = if (selected) ExtendedTheme.colors.invertChipContent else unselectedFg

    val backgroundColor by animateColorAsState(targetValue = targetBg, label = "MediaPickerPillBg")
    val contentColor by animateColorAsState(targetValue = targetFg, label = "MediaPickerPillFg")

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 30.dp)
            .clip(RoundedCornerShape(100))
            .background(backgroundColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MediaPickerLoadingState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.5.dp,
                color = ExtendedTheme.colors.accent,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary,
            )
        }
    }
}

@Composable
fun MediaPickerEmptyState(
    icon: ImageVector,
    message: String,
    primaryText: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.size(44.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.body2,
            color = ExtendedTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onPrimaryClick) {
            Text(text = primaryText)
        }
        if (secondaryText != null && onSecondaryClick != null) {
            TextButton(onClick = onSecondaryClick) {
                Text(text = secondaryText)
            }
        }
    }
}

@Composable
fun MediaPickerSelectionBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
    selectionOrder: Int = 0,
    showUnselectedRing: Boolean = false,
) {
    if (!selected && !showUnselectedRing) return

    Box(
        modifier = modifier
            .padding(6.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (selected) ExtendedTheme.colors.accent
                else Color.Black.copy(alpha = 0.35f)
            )
            .border(
                width = if (selected) 0.dp else 1.5.dp,
                color = if (selected) Color.Transparent else Color.White.copy(alpha = 0.9f),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            if (selectionOrder > 0) {
                Text(
                    text = "$selectionOrder",
                    color = ExtendedTheme.colors.onAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = ExtendedTheme.colors.onAccent,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
