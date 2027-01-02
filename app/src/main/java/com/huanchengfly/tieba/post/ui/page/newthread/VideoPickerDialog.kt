package com.huanchengfly.tieba.post.ui.page.newthread

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerBadgeShape
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerBucketChip
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerBucketRow
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerCardHeader
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerEmptyState
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerExitAnimDurationMillis
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerGridColumns
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerGridContentPadding
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerGridSpacing
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerLoadingState
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerPartialAccessBanner
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerSelectionBadge
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerSheetOverlay
import com.huanchengfly.tieba.post.ui.page.mediapicker.MediaPickerTileShape
import com.huanchengfly.tieba.post.ui.page.mediapicker.mediaPickerTonalSurfaceColor
import com.huanchengfly.tieba.post.ui.widgets.compose.AppToastHost
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.ProvideContentColor
import com.huanchengfly.tieba.post.ui.widgets.compose.dialogs.getActivityWindow
import com.huanchengfly.tieba.post.ui.widgets.compose.dialogs.getDialogWindow
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.EditorSheetStyle
import com.huanchengfly.tieba.post.utils.ThemeUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val coroutineScope = rememberCoroutineScope()
    val allBucketLabel = stringResource(id = R.string.video_bucket_all)
    val unknownBucketLabel = stringResource(id = R.string.video_bucket_other)

    var showDialog by remember { mutableStateOf(false) }
    var sheetVisible by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var buckets by remember { mutableStateOf<List<VideoBucket>>(emptyList()) }
    var selectedBucketId by remember { mutableStateOf(ALL_VIDEOS_BUCKET_ID) }

    LaunchedEffect(dialogState.show) {
        if (dialogState.show) {
            isDismissing = false
            showDialog = true
            sheetVisible = false
            delay(16)
            sheetVisible = true
        } else if (showDialog && !isDismissing) {
            isDismissing = true
            sheetVisible = false
            delay(MediaPickerExitAnimDurationMillis.toLong())
            showDialog = false
            isDismissing = false
        }
    }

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

    fun dismissWithAnimation(afterDismiss: (() -> Unit)? = null) {
        if (isDismissing) return
        isDismissing = true
        sheetVisible = false
        coroutineScope.launch {
            delay(MediaPickerExitAnimDurationMillis.toLong())
            dialogState.show = false
            showDialog = false
            isDismissing = false
            afterDismiss?.invoke()
        }
    }

    val activeVideos = remember(buckets, selectedBucketId) {
        buckets.firstOrNull { it.id == selectedBucketId }?.items
            ?: buckets.firstOrNull()?.items.orEmpty()
    }
    val bucketChips = remember(buckets) {
        buckets.map { MediaPickerBucketChip(id = it.id, name = it.name, count = it.items.size) }
    }

    if (!showDialog) return

    Dialog(
        onDismissRequest = { dismissWithAnimation() },
        properties = EditorSheetStyle.properties,
    ) {
        val view = LocalView.current
        val dialogWindow = getDialogWindow()
        val activityWindow = getActivityWindow()

        SideEffect {
            val window = dialogWindow ?: return@SideEffect
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setWindowAnimations(0)
            @Suppress("DEPRECATION")
            window.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = activityWindow?.let {
                    WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars
                } ?: ThemeUtil.isStatusBarFontDark()
                isAppearanceLightNavigationBars = ThemeUtil.isNavigationBarFontDark()
            }
        }

        BackHandler { dismissWithAnimation() }

        ProvideContentColor(color = ExtendedTheme.colors.text) {
            Box(modifier = Modifier.fillMaxSize()) {
                MediaPickerSheetOverlay(
                    visible = sheetVisible,
                    onDismissRequest = { dismissWithAnimation() },
                    header = { dragModifier ->
                        MediaPickerCardHeader(
                            title = stringResource(id = R.string.title_video_picker),
                            systemPickerLabel = stringResource(id = R.string.btn_system_video_picker),
                            onSystemPickerClick = { dismissWithAnimation(onOpenSystemPicker) },
                            onClose = { dismissWithAnimation() },
                            modifier = dragModifier,
                        )
                    },
                    banner = if (partialAccess && !permissionDenied) {
                        {
                            MediaPickerPartialAccessBanner(
                                message = stringResource(id = R.string.text_video_picker_partial_access),
                                actionText = stringResource(id = R.string.btn_retry_video_permission),
                                onActionClick = onRequestPermission,
                            )
                        }
                    } else {
                        null
                    },
                    buckets = if (!permissionDenied && bucketChips.isNotEmpty()) {
                        {
                            MediaPickerBucketRow(
                                buckets = bucketChips,
                                selectedBucketId = selectedBucketId,
                                onSelectBucket = { selectedBucketId = it },
                            )
                        }
                    } else {
                        null
                    },
                ) {
                    when {
                        permissionDenied -> {
                            MediaPickerEmptyState(
                                icon = Icons.Outlined.VideoLibrary,
                                message = stringResource(id = R.string.text_video_picker_permission_denied),
                                primaryText = stringResource(id = R.string.btn_use_system_video_picker),
                                onPrimaryClick = { dismissWithAnimation(onOpenSystemPicker) },
                                secondaryText = stringResource(id = R.string.btn_retry_video_permission),
                                onSecondaryClick = onRequestPermission,
                            )
                        }

                        isLoading -> {
                            MediaPickerLoadingState(
                                message = stringResource(id = R.string.text_video_picker_loading),
                            )
                        }

                        activeVideos.isEmpty() -> {
                            MediaPickerEmptyState(
                                icon = Icons.Outlined.VideoLibrary,
                                message = stringResource(id = R.string.text_video_picker_empty),
                                primaryText = stringResource(id = R.string.btn_use_system_video_picker),
                                onPrimaryClick = { dismissWithAnimation(onOpenSystemPicker) },
                            )
                        }

                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(MediaPickerGridColumns),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = MediaPickerGridContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(MediaPickerGridSpacing),
                                verticalArrangement = Arrangement.spacedBy(MediaPickerGridSpacing),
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
                                                val chosen = Uri.parse(item.uri)
                                                onSelect(chosen)
                                                dismissWithAnimation()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                AppToastHost()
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MediaPickerTileShape)
            .background(mediaPickerTonalSurfaceColor())
            .then(
                if (isSelected) {
                    Modifier.border(width = 2.dp, color = ExtendedTheme.colors.accent, shape = MediaPickerTileShape)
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

        if (isSelected && !isOversize) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.16f))
            )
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
                        .clip(MediaPickerBadgeShape)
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
                    .clip(MediaPickerBadgeShape)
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
                .clip(MediaPickerBadgeShape)
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        )

        MediaPickerSelectionBadge(
            selected = isSelected,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}
