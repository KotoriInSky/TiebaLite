package com.huanchengfly.tieba.post.ui.page.newthread

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.components.video.SelectedVideo
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowWidthSizeClass
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.SheetDefaults
import com.huanchengfly.tieba.post.ui.widgets.compose.SheetDragHandle
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.EditorSheetStyle
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToLong

private enum class VideoPreviewTab {
    PLAY,
    COVER,
}

@Composable
internal fun VideoPanel(
    selectedVideo: SelectedVideo?,
    uploadingProgress: Int,
    enabled: Boolean,
    useBuiltInPicker: Boolean,
    onPickVideo: () -> Unit,
    onPickWithAlternate: () -> Unit,
    onCoverTimeChange: (Long) -> Unit,
    onRemoveVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alternateLabel = stringResource(
        id = if (useBuiltInPicker) {
            R.string.btn_use_system_video_picker
        } else {
            R.string.btn_use_built_in_video_picker
        }
    )
    var previewInitialTab by remember(selectedVideo?.uri) { mutableStateOf<VideoPreviewTab?>(null) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (selectedVideo == null) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ExtendedTheme.colors.chip)
                    .clickable(enabled = enabled, onClick = onPickVideo),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(id = R.string.desc_add_video),
                    tint = ExtendedTheme.colors.text,
                    modifier = Modifier.size(40.dp)
                )
            }
            Text(
                text = stringResource(id = R.string.tip_pick_video_limit),
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary
            )
            Chip(
                text = alternateLabel,
                onClick = if (enabled) onPickWithAlternate else null
            )
        } else {
            SelectedVideoCard(
                video = selectedVideo,
                uploadingProgress = uploadingProgress,
                enabled = enabled,
                onPreview = { previewInitialTab = VideoPreviewTab.PLAY },
                onPickCover = { previewInitialTab = VideoPreviewTab.COVER },
                onReplace = onPickVideo,
                onRemove = onRemoveVideo,
            )
            if (enabled && uploadingProgress <= 0) {
                Chip(
                    text = alternateLabel,
                    onClick = onPickWithAlternate
                )
            }
        }
    }

    val openTab = previewInitialTab
    if (selectedVideo != null && openTab != null) {
        VideoPreviewDialog(
            video = selectedVideo,
            initialTab = openTab,
            onConfirmCoverTime = { coverMs ->
                onCoverTimeChange(coverMs)
                previewInitialTab = null
            },
            onDismiss = { previewInitialTab = null },
        )
    }
}

@Composable
private fun SelectedVideoCard(
    video: SelectedVideo,
    uploadingProgress: Int,
    enabled: Boolean,
    onPreview: () -> Unit,
    onPickCover: () -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    val initialThumb = remember(video.uri, video.coverTimeMs) {
        if (video.coverTimeMs > 0L) {
            LocalVideoRepository.getCachedFrameAtTime(video.uri, video.coverTimeMs)
                ?: LocalVideoRepository.getCachedThumbnailByUri(video.uri)
        } else {
            LocalVideoRepository.getCachedThumbnailByUri(video.uri)
        }
    }
    val thumbnail by produceState<Bitmap?>(
        initialValue = initialThumb,
        key1 = video.uri,
        key2 = video.coverTimeMs,
    ) {
        val loaded = if (video.coverTimeMs > 0L) {
            LocalVideoRepository.loadFrameAtTime(context, video.uri, video.coverTimeMs)
                ?: LocalVideoRepository.loadThumbnailByUri(context, video.uri)
        } else {
            LocalVideoRepository.loadThumbnailByUri(context, video.uri)
        }
        if (loaded != null && !loaded.isRecycled) {
            value = loaded
        }
    }

    val durationText = formatVideoDurationSeconds(video.durationSeconds)
    val coverLabel = if (video.coverTimeMs > 0L) {
        stringResource(id = R.string.label_video_cover_time, formatVideoDuration(video.coverTimeMs))
    } else {
        ""
    }
    val metaText = buildList {
        if (video.width > 0 && video.height > 0) {
            add("${video.width}×${video.height}")
        }
        if (video.fileSizeBytes > 0L) {
            add(formatVideoSize(video.fileSizeBytes))
        }
        if (coverLabel.isNotEmpty()) {
            add(coverLabel)
        }
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ExtendedTheme.colors.floorCard)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1F242D))
                .clickable(enabled = enabled && uploadingProgress <= 0, onClick = onPreview),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumbnail?.takeUnless { it.isRecycled }
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = video.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Videocam,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(id = R.string.desc_play_video),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = durationText,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = video.displayName.ifBlank { stringResource(id = R.string.label_selected_video) },
                style = MaterialTheme.typography.subtitle2,
                fontWeight = FontWeight.Bold,
                color = ExtendedTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (metaText.isNotBlank()) {
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (uploadingProgress > 0) {
                LinearProgressIndicator(
                    progress = (uploadingProgress / 100f).coerceIn(0f, 1f),
                    color = ExtendedTheme.colors.accent,
                    backgroundColor = ExtendedTheme.colors.divider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(100))
                )
                Text(
                    text = stringResource(
                        id = R.string.text_new_thread_uploading_video,
                        uploadingProgress
                    ),
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.accent
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onPickCover,
                        enabled = enabled,
                        color = ExtendedTheme.colors.accent,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.btn_pick_video_cover),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = onReplace,
                        enabled = enabled,
                        color = ExtendedTheme.colors.accent,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.btn_replace_video),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = onRemove,
                        enabled = enabled,
                        color = ExtendedTheme.colors.textSecondary,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.btn_remove_video_short),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPreviewDialog(
    video: SelectedVideo,
    initialTab: VideoPreviewTab,
    onConfirmCoverTime: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var activeTab by remember(video.uri, initialTab) { mutableStateOf(initialTab) }
    val fallbackDurationMs = max(1000L, video.durationSeconds.coerceAtLeast(1).toLong() * 1000L)
    var actualDurationMs by remember(video.uri) { mutableLongStateOf(fallbackDurationMs) }
    val maxDurationMs = max(1000L, actualDurationMs)

    var isPlaying by remember(video.uri) { mutableStateOf(initialTab == VideoPreviewTab.PLAY) }
    var playbackPosMs by remember(video.uri) { mutableLongStateOf(0L) }
    var isScrubbingPlay by remember(video.uri) { mutableStateOf(false) }

    var coverSliderMs by remember(video.uri, video.coverTimeMs) {
        mutableLongStateOf(video.coverTimeMs.coerceIn(0L, maxDurationMs))
    }
    var coverBitmap by remember(video.uri) {
        mutableStateOf(
            LocalVideoRepository.getCachedFrameAtTime(video.uri, video.coverTimeMs, sizePx = 720)
                ?: LocalVideoRepository.getCachedFrameAtTime(video.uri, video.coverTimeMs)
                ?: LocalVideoRepository.getCachedThumbnailByUri(video.uri)
        )
    }
    var isLoadingCoverFrame by remember(video.uri) { mutableStateOf(false) }
    var hasLoadedInitialCover by remember(video.uri) { mutableStateOf(false) }

    val exoPlayer = remember(video.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(video.uri)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = (initialTab == VideoPreviewTab.PLAY)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = exoPlayer.duration
                if (dur > 0L) {
                    actualDurationMs = dur
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(activeTab) {
        if (activeTab == VideoPreviewTab.COVER && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(activeTab, isPlaying, isScrubbingPlay) {
        while (activeTab == VideoPreviewTab.PLAY && isPlaying && !isScrubbingPlay) {
            playbackPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0L) actualDurationMs = dur
            delay(200L)
        }
    }

    LaunchedEffect(activeTab, video.uri, coverSliderMs) {
        if (activeTab != VideoPreviewTab.COVER) return@LaunchedEffect
        if (hasLoadedInitialCover) {
            delay(120L)
        }
        isLoadingCoverFrame = true
        val frame = LocalVideoRepository.loadFrameAtTime(
            context = context,
            uriString = video.uri,
            timeMs = coverSliderMs,
            sizePx = 720,
        )
        if (frame != null && !frame.isRecycled) {
            coverBitmap = frame
        }
        hasLoadedInitialCover = true
        isLoadingCoverFrame = false
    }

    val isCompact = LocalWindowSizeClass.current.widthSizeClass == WindowWidthSizeClass.Compact
    val sheetShape = if (isCompact) SheetDefaults.TopShape else RoundedCornerShape(SheetDefaults.CornerRadius)

    Dialog(
        onDismissRequest = onDismiss,
        properties = EditorSheetStyle.properties,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SheetDefaults.ScrimColor)
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
                .statusBarsPadding(),
            contentAlignment = if (isCompact) Alignment.BottomCenter else Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .then(
                        if (isCompact) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                                .widthIn(max = 460.dp)
                                .fillMaxWidth(0.92f)
                                .padding(16.dp)
                        }
                    )
                    .clip(sheetShape)
                    .background(ExtendedTheme.colors.windowBackground)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .then(if (isCompact) Modifier.navigationBarsPadding() else Modifier)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (isCompact) 0.dp else 16.dp,
                        bottom = 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isCompact) {
                    SheetDragHandle(topPadding = 10.dp, bottomPadding = 0.dp)
                }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = video.displayName.ifBlank { stringResource(id = R.string.title_video_preview) },
                    style = MaterialTheme.typography.subtitle1,
                    fontWeight = FontWeight.Bold,
                    color = ExtendedTheme.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(id = R.string.btn_close),
                        tint = ExtendedTheme.colors.textSecondary
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Chip(
                    text = stringResource(id = R.string.tab_video_preview_play),
                    invertColor = activeTab == VideoPreviewTab.PLAY,
                    onClick = { activeTab = VideoPreviewTab.PLAY }
                )
                Chip(
                    text = stringResource(id = R.string.tab_video_preview_cover),
                    invertColor = activeTab == VideoPreviewTab.COVER,
                    onClick = { activeTab = VideoPreviewTab.COVER }
                )
            }

            if (activeTab == VideoPreviewTab.PLAY) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .clickable {
                            if (exoPlayer.isPlaying) {
                                exoPlayer.pause()
                            } else {
                                exoPlayer.play()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                player = exoPlayer
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (!isPlaying) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(id = R.string.desc_play_video),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(
                                id = if (isPlaying) R.string.desc_pause_video else R.string.desc_play_video
                            ),
                            tint = ExtendedTheme.colors.text
                        )
                    }
                    Text(
                        text = formatVideoDuration(playbackPosMs),
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary
                    )
                    Slider(
                        value = playbackPosMs.coerceIn(0L, maxDurationMs).toFloat(),
                        onValueChange = { pos ->
                            isScrubbingPlay = true
                            playbackPosMs = pos.roundToLong().coerceIn(0L, maxDurationMs)
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(playbackPosMs)
                            isScrubbingPlay = false
                        },
                        valueRange = 0f..maxDurationMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = ExtendedTheme.colors.accent,
                            activeTrackColor = ExtendedTheme.colors.accent,
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatVideoDuration(maxDurationMs),
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val currentPos = exoPlayer.currentPosition.coerceIn(0L, maxDurationMs)
                            exoPlayer.pause()
                            coverSliderMs = currentPos
                            activeTab = VideoPreviewTab.COVER
                        },
                        color = ExtendedTheme.colors.accent
                    ) {
                        Text(text = stringResource(id = R.string.btn_use_current_frame_as_cover))
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = coverBitmap?.takeUnless { it.isRecycled }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = video.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    if (isLoadingCoverFrame) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    }

                    Text(
                        text = formatVideoDuration(coverSliderMs),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                Text(
                    text = stringResource(id = R.string.tip_video_cover_scrub),
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatVideoDuration(coverSliderMs),
                        style = MaterialTheme.typography.caption,
                        fontWeight = FontWeight.Medium,
                        color = ExtendedTheme.colors.text
                    )
                    Slider(
                        value = coverSliderMs.coerceIn(0L, maxDurationMs).toFloat(),
                        onValueChange = { pos ->
                            coverSliderMs = pos.roundToLong().coerceIn(0L, maxDurationMs)
                        },
                        valueRange = 0f..maxDurationMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = ExtendedTheme.colors.accent,
                            activeTrackColor = ExtendedTheme.colors.accent,
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatVideoDuration(maxDurationMs),
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        color = ExtendedTheme.colors.textSecondary
                    ) {
                        Text(text = stringResource(id = R.string.button_cancel))
                    }
                    Button(
                        onClick = { onConfirmCoverTime(coverSliderMs) }
                    ) {
                        Text(text = stringResource(id = R.string.btn_set_video_cover))
                    }
                }
            }
        }
        }
    }
}
