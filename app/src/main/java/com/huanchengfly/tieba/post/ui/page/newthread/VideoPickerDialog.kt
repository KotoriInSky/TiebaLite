package com.huanchengfly.tieba.post.ui.page.newthread

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowWidthSizeClass
import com.huanchengfly.tieba.post.ui.widgets.compose.BaseDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.dialogs.DirectionState

private val OversizeBadgeColor = Color(0xFFD32F2F)

@Composable
fun VideoPickerDialog(
    dialogState: DialogState,
    selectedVideoUri: String?,
    permissionDenied: Boolean,
    partialAccess: Boolean = false,
    reloadTrigger: Int = 0,
    onSelect: (Uri) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onRequestPermission: () -> Unit,
) {
    val context = LocalContext.current
    val allBucketLabel = stringResource(id = R.string.video_bucket_all)
    val unknownBucketLabel = stringResource(id = R.string.video_bucket_other)
    val windowWidthSizeClass = LocalWindowSizeClass.current.widthSizeClass
    val isCompact = windowWidthSizeClass == WindowWidthSizeClass.Compact

    var isLoading by remember { mutableStateOf(false) }
    var buckets by remember { mutableStateOf<List<VideoBucket>>(emptyList()) }
    var selectedBucketId by remember { mutableStateOf(ALL_VIDEOS_BUCKET_ID) }

    LaunchedEffect(dialogState.show, permissionDenied, reloadTrigger) {
        if (dialogState.show && !permissionDenied) {
            isLoading = true
            val videos = LocalVideoRepository.queryLocalVideos(context)
            val built = buildVideoBuckets(
                videos = videos,
                allBucketName = allBucketLabel,
                unknownBucketName = unknownBucketLabel,
            )
            buckets = built
            if (built.none { it.id == selectedBucketId }) {
                selectedBucketId = ALL_VIDEOS_BUCKET_ID
            }
            isLoading = false
        }
    }

    val activeVideos = remember(buckets, selectedBucketId) {
        buckets.firstOrNull { it.id == selectedBucketId }?.items
            ?: buckets.firstOrNull()?.items.orEmpty()
    }

    BaseDialog(
        dialogState = dialogState,
        direction = if (isCompact) DirectionState.BOTTOM else DirectionState.CENTER,
        imePadding = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(fraction = if (isCompact) 1f else 0.72f)
                .fillMaxHeight(fraction = if (isCompact) 0.82f else 0.80f)
                .padding(horizontal = if (isCompact) 0.dp else 16.dp)
                .clip(
                    if (isCompact) {
                        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    } else {
                        RoundedCornerShape(24.dp)
                    }
                )
                .background(ExtendedTheme.colors.windowBackground)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.title_video_picker),
                    style = MaterialTheme.typography.h6,
                    fontWeight = FontWeight.Bold,
                    color = ExtendedTheme.colors.text,
                    modifier = Modifier.weight(1f)
                )
                Chip(
                    text = stringResource(id = R.string.btn_system_video_picker),
                    onClick = {
                        dismiss()
                        onOpenSystemPicker()
                    }
                )
                IconButton(onClick = { dismiss() }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(id = R.string.btn_close),
                        tint = ExtendedTheme.colors.text
                    )
                }
            }

            if (partialAccess && !permissionDenied) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ExtendedTheme.colors.chip.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.text_video_picker_partial_access),
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(id = R.string.btn_retry_video_permission),
                        style = MaterialTheme.typography.caption,
                        fontWeight = FontWeight.Bold,
                        color = ExtendedTheme.colors.accent,
                        modifier = Modifier.clickable(onClick = onRequestPermission)
                    )
                }
            }

            if (!permissionDenied && buckets.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(buckets, key = { it.id }) { bucket ->
                        Chip(
                            text = "${bucket.name} (${bucket.items.size})",
                            invertColor = selectedBucketId == bucket.id,
                            onClick = { selectedBucketId = bucket.id }
                        )
                    }
                }
            }

            VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    permissionDenied -> {
                        VideoPickerEmptyState(
                            message = stringResource(id = R.string.text_video_picker_permission_denied),
                            primaryText = stringResource(id = R.string.btn_use_system_video_picker),
                            onPrimaryClick = {
                                dismiss()
                                onOpenSystemPicker()
                            },
                            secondaryText = stringResource(id = R.string.btn_retry_video_permission),
                            onSecondaryClick = onRequestPermission,
                        )
                    }

                    isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = ExtendedTheme.colors.accent
                            )
                            Text(
                                text = stringResource(id = R.string.text_video_picker_loading),
                                style = MaterialTheme.typography.caption,
                                color = ExtendedTheme.colors.textSecondary
                            )
                        }
                    }

                    activeVideos.isEmpty() -> {
                        VideoPickerEmptyState(
                            message = stringResource(id = R.string.text_video_picker_empty),
                            primaryText = stringResource(id = R.string.btn_use_system_video_picker),
                            onPrimaryClick = {
                                dismiss()
                                onOpenSystemPicker()
                            },
                        )
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(activeVideos, key = { it.id }) { item ->
                                val isSelected = selectedVideoUri == item.uri
                                val oversize = isVideoOversize(item.sizeBytes)
                                VideoGridTile(
                                    item = item,
                                    isSelected = isSelected,
                                    isOversize = oversize,
                                    onClick = {
                                        if (oversize) {
                                            context.toastShort(R.string.toast_video_too_large)
                                        } else {
                                            onSelect(Uri.parse(item.uri))
                                            dismiss()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPickerEmptyState(
    message: String,
    primaryText: String,
    onPrimaryClick: () -> Unit,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = Icons.Outlined.VideoLibrary,
            contentDescription = null,
            tint = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.body2,
            color = ExtendedTheme.colors.textSecondary,
            textAlign = TextAlign.Center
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
private fun VideoGridTile(
    item: LocalVideoItem,
    isSelected: Boolean,
    isOversize: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val initialThumb = remember(item.id) { LocalVideoRepository.getCachedThumbnail(item.id) }
    val thumbnail by produceState<Bitmap?>(initialValue = initialThumb, key1 = item.id, key2 = item.uri) {
        if (value == null || value?.isRecycled == true) {
            value = LocalVideoRepository.loadThumbnail(context, item.id, item.uri)
        }
    }

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(ExtendedTheme.colors.chip)
            .then(
                if (isSelected) {
                    Modifier.border(width = 2.dp, color = ExtendedTheme.colors.accent, shape = shape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
    ) {
        val bmp = thumbnail?.takeUnless { it.isRecycled }
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1F242D)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Videocam,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        if (isOversize) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(id = R.string.badge_video_oversize),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(OversizeBadgeColor.copy(alpha = 0.9f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (item.sizeBytes > 0L) {
            Text(
                text = formatVideoSize(item.sizeBytes),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }

        Text(
            text = formatVideoDuration(item.durationMillis),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(ExtendedTheme.colors.accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = ExtendedTheme.colors.onAccent,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
