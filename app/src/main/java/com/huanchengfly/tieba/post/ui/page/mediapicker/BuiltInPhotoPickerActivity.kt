package com.huanchengfly.tieba.post.ui.page.mediapicker

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.utils.PermissionUtils
import com.huanchengfly.tieba.post.utils.getClipDataUris
import com.huanchengfly.tieba.post.utils.isPhotoPickerAvailable
import kotlinx.coroutines.launch

class BuiltInPhotoPickerActivity : BaseComposeActivity() {
    companion object {
        private const val EXTRA_MAX_ITEMS = "extra_max_items"
        private const val EXTRA_MIME_TYPE = "extra_mime_type"
        private const val RESULT_URIS = "result_uris"

        fun createIntent(
            context: Context,
            maxItems: Int = 1,
            mimeType: String? = null,
        ): Intent = Intent(context, BuiltInPhotoPickerActivity::class.java).apply {
            putExtra(EXTRA_MAX_ITEMS, maxItems.coerceAtLeast(1))
            if (!mimeType.isNullOrBlank()) {
                putExtra(EXTRA_MIME_TYPE, mimeType)
            }
        }

        fun extractResultUris(intent: Intent?): List<Uri> {
            if (intent == null) return emptyList()
            val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(RESULT_URIS, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra(RESULT_URIS)
            }
            return uris?.toList().orEmpty()
        }
    }

    private fun finishWithUris(uris: List<Uri>) {
        val resultIntent = Intent().apply {
            putParcelableArrayListExtra(RESULT_URIS, ArrayList(uris))
        }
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }

    @Composable
    override fun Content() {
        val maxItems = remember { intent.getIntExtra(EXTRA_MAX_ITEMS, 1).coerceAtLeast(1) }
        val mimeType = remember { intent.getStringExtra(EXTRA_MIME_TYPE) }

        BuiltInPhotoPickerScreen(
            maxItems = maxItems,
            mimeType = mimeType,
            onClose = { finish() },
            onConfirmUris = ::finishWithUris,
        )
    }
}

@Composable
private fun BuiltInPhotoPickerScreen(
    maxItems: Int,
    mimeType: String?,
    onClose: () -> Unit,
    onConfirmUris: (List<Uri>) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allBucketLabel = stringResource(id = R.string.photo_bucket_all)
    val unknownBucketLabel = stringResource(id = R.string.photo_bucket_other)

    var permissionDenied by remember { mutableStateOf(false) }
    var partialAccess by remember { mutableStateOf(false) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var buckets by remember { mutableStateOf<List<PhotoBucket>>(emptyList()) }
    var selectedBucketId by remember { mutableStateOf(ALL_PHOTOS_BUCKET_ID) }
    var selectedUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var previewStartIndex by remember { mutableStateOf<Int?>(null) }

    fun handleTogglePhotoSelection(uri: String) {
        val updated = togglePhotoSelection(
            selected = selectedUris,
            uri = uri,
            maxItems = maxItems
        )
        if (updated == null) {
            context.toastShort(
                context.getString(
                    R.string.toast_photo_picker_max_limit,
                    maxItems
                )
            )
        } else {
            selectedUris = updated
        }
    }

    val systemPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uris = result.data?.getClipDataUris().orEmpty()
            if (uris.isNotEmpty()) {
                onConfirmUris(uris.take(maxItems))
            }
        }
    }

    fun launchSystemPhotoPicker() {
        val intent = if (isPhotoPickerAvailable()) {
            Intent(MediaStore.ACTION_PICK_IMAGES).apply {
                type = mimeType ?: "image/*"
                if (maxItems > 1) {
                    putExtra(
                        MediaStore.EXTRA_PICK_IMAGES_MAX,
                        maxItems.coerceAtMost(MediaStore.getPickImagesMaxLimit())
                    )
                }
            }
        } else {
            Intent(Intent.ACTION_GET_CONTENT).apply {
                type = mimeType ?: "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                if (maxItems > 1) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
        }
        runCatching { systemPickerLauncher.launch(intent) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || PermissionUtils.hasImageStorageAccess(context)) {
            permissionDenied = false
            partialAccess = PermissionUtils.hasPartialImageStoragePermission(context)
            reloadTrigger++
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            coroutineScope.launch {
                val accessiblePhotos = LocalPhotoRepository.queryLocalPhotos(context, mimeType)
                if (accessiblePhotos.isNotEmpty()) {
                    permissionDenied = false
                    partialAccess = true
                    reloadTrigger++
                } else {
                    permissionDenied = true
                    partialAccess = false
                    isLoading = false
                }
            }
        } else {
            permissionDenied = true
            partialAccess = false
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        if (PermissionUtils.hasImageStorageAccess(context)) {
            permissionDenied = false
            partialAccess = PermissionUtils.hasPartialImageStoragePermission(context)
            reloadTrigger++
        } else {
            permissionLauncher.launch(PermissionUtils.imageStoragePermission())
        }
    }

    LaunchedEffect(reloadTrigger, permissionDenied) {
        if (reloadTrigger > 0 && !permissionDenied) {
            isLoading = true
            val photos = LocalPhotoRepository.queryLocalPhotos(context, mimeType)
            val built = buildPhotoBuckets(
                photos = photos,
                allBucketName = allBucketLabel,
                unknownBucketName = unknownBucketLabel,
            )
            buckets = built
            if (built.none { it.id == selectedBucketId }) {
                selectedBucketId = ALL_PHOTOS_BUCKET_ID
            }
            isLoading = false
        }
    }

    val activePhotos = remember(buckets, selectedBucketId) {
        buckets.firstOrNull { it.id == selectedBucketId }?.items
            ?: buckets.firstOrNull()?.items.orEmpty()
    }

    LaunchedEffect(selectedBucketId, activePhotos.size) {
        if (activePhotos.isEmpty()) {
            previewStartIndex = null
        }
    }

    BackHandler(enabled = previewStartIndex != null) {
        previewStartIndex = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ExtendedTheme.colors.windowBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(id = R.string.btn_close),
                        tint = ExtendedTheme.colors.text
                    )
                }
                Text(
                    text = stringResource(id = R.string.title_photo_picker),
                    style = MaterialTheme.typography.h6,
                    fontWeight = FontWeight.Bold,
                    color = ExtendedTheme.colors.text,
                    modifier = Modifier.weight(1f)
                )
                Chip(
                    text = stringResource(id = R.string.btn_system_photo_picker),
                    onClick = ::launchSystemPhotoPicker
                )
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
                        text = stringResource(id = R.string.text_photo_picker_partial_access),
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(id = R.string.btn_retry_photo_permission),
                        style = MaterialTheme.typography.caption,
                        fontWeight = FontWeight.Bold,
                        color = ExtendedTheme.colors.accent,
                        modifier = Modifier.clickable {
                            permissionLauncher.launch(PermissionUtils.imageStoragePermission())
                        }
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
                        PhotoPickerEmptyState(
                            message = stringResource(id = R.string.text_photo_picker_permission_denied),
                            primaryText = stringResource(id = R.string.btn_use_system_photo_picker),
                            onPrimaryClick = ::launchSystemPhotoPicker,
                            secondaryText = stringResource(id = R.string.btn_retry_photo_permission),
                            onSecondaryClick = {
                                permissionLauncher.launch(PermissionUtils.imageStoragePermission())
                            }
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
                                text = stringResource(id = R.string.text_photo_picker_loading),
                                style = MaterialTheme.typography.caption,
                                color = ExtendedTheme.colors.textSecondary
                            )
                        }
                    }

                    activePhotos.isEmpty() -> {
                        PhotoPickerEmptyState(
                            message = stringResource(id = R.string.text_photo_picker_empty),
                            primaryText = stringResource(id = R.string.btn_use_system_photo_picker),
                            onPrimaryClick = ::launchSystemPhotoPicker,
                        )
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(activePhotos, key = { _, photo -> photo.id }) { index, photo ->
                                val selectionIndex = selectedUris.indexOf(photo.uri)
                                PhotoGridTile(
                                    photo = photo,
                                    selectionOrder = if (selectionIndex >= 0) selectionIndex + 1 else 0,
                                    showSelectionCircle = maxItems > 1,
                                    onClick = {
                                        if (maxItems <= 1) {
                                            onConfirmUris(listOf(Uri.parse(photo.uri)))
                                        } else {
                                            handleTogglePhotoSelection(photo.uri)
                                        }
                                    },
                                    onPreview = { previewStartIndex = index },
                                )
                            }
                        }
                    }
                }
            }

            if (maxItems > 1 && !permissionDenied) {
                VerticalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ExtendedTheme.colors.background)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(
                            id = R.string.text_photo_picker_selected_count,
                            selectedUris.size,
                            maxItems
                        ),
                        style = MaterialTheme.typography.body2,
                        color = ExtendedTheme.colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedUris.isNotEmpty()) {
                        TextButton(onClick = { selectedUris = emptyList() }) {
                            Text(text = stringResource(id = R.string.btn_clear_photo_selection))
                        }
                    }
                    Button(
                        onClick = {
                            onConfirmUris(selectedUris.map { Uri.parse(it) })
                        },
                        enabled = selectedUris.isNotEmpty()
                    ) {
                        Text(
                            text = if (selectedUris.isNotEmpty()) {
                                stringResource(id = R.string.button_sure, selectedUris.size)
                            } else {
                                stringResource(id = R.string.button_sure_default)
                            }
                        )
                    }
                }
            }
        }

        val startIndex = previewStartIndex
        if (startIndex != null && activePhotos.isNotEmpty()) {
            PhotoPreviewOverlay(
                photos = activePhotos,
                initialIndex = startIndex.coerceIn(0, activePhotos.lastIndex),
                maxItems = maxItems,
                selectedUris = selectedUris,
                onDismiss = { previewStartIndex = null },
                onToggleSelect = ::handleTogglePhotoSelection,
                onConfirmSingle = { uri -> onConfirmUris(listOf(Uri.parse(uri))) },
                onConfirmSelected = { onConfirmUris(selectedUris.map { Uri.parse(it) }) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoGridTile(
    photo: LocalPhotoItem,
    selectionOrder: Int,
    showSelectionCircle: Boolean,
    onClick: () -> Unit,
    onPreview: () -> Unit,
) {
    val context = LocalContext.current
    val isSelected = selectionOrder > 0
    val formatBadge = remember(photo.mimeType, photo.displayName) {
        photoFormatBadge(photo.mimeType, photo.displayName)
    }
    val thumbnail by produceState<Bitmap?>(
        initialValue = LocalPhotoRepository.getCachedThumbnail(photo.id),
        key1 = photo.id
    ) {
        if (value == null) {
            value = LocalPhotoRepository.loadThumbnail(context, photo.id, photo.uri)
        }
    }

    val tileShape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(tileShape)
            .background(ExtendedTheme.colors.chip)
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, ExtendedTheme.colors.accent, tileShape)
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onPreview,
            )
    ) {
        val bitmap = thumbnail
        if (bitmap != null && !bitmap.isRecycled) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Image,
                contentDescription = null,
                tint = ExtendedTheme.colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.16f))
            )
        }

        if (formatBadge.isNotEmpty()) {
            Text(
                text = formatBadge,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(5.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(onClick = onPreview),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.OpenInFull,
                contentDescription = stringResource(id = R.string.desc_preview_photo),
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(13.dp)
            )
        }

        if (showSelectionCircle) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) ExtendedTheme.colors.accent
                        else Color.Black.copy(alpha = 0.35f)
                    )
                    .border(
                        width = if (isSelected) 0.dp else 1.5.dp,
                        color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.9f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Text(
                        text = "$selectionOrder",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoPreviewOverlay(
    photos: List<LocalPhotoItem>,
    initialIndex: Int,
    maxItems: Int,
    selectedUris: List<String>,
    onDismiss: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onConfirmSingle: (String) -> Unit,
    onConfirmSelected: () -> Unit,
) {
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { photos.size },
    )
    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
    }

    val currentPhoto = photos.getOrNull(pagerState.currentPage) ?: return
    val currentSelectionIdx = selectedUris.indexOf(currentPhoto.uri)
    val currentSelectionOrder = if (currentSelectionIdx >= 0) currentSelectionIdx + 1 else 0
    val metaText = remember(currentPhoto) { formatPhotoMeta(currentPhoto) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isCurrentPageZoomed,
            key = { index -> photos[index].id },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            ZoomablePhotoPreviewPage(
                photo = photos[page],
                isCurrentPage = pagerState.currentPage == page,
                onZoomChanged = { zoomed ->
                    if (pagerState.currentPage == page) {
                        isCurrentPageZoomed = zoomed
                    }
                },
            )
        }

        // Top overlay bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.62f))
                .statusBarsPadding()
                .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(id = R.string.btn_close),
                    tint = Color.White
                )
            }
            Text(
                text = "${pagerState.currentPage + 1} / ${photos.size}",
                style = MaterialTheme.typography.subtitle1,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            if (maxItems > 1) {
                val isSelected = currentSelectionOrder > 0
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100))
                        .background(
                            if (isSelected) ExtendedTheme.colors.accent
                            else Color.White.copy(alpha = 0.16f)
                        )
                        .border(
                            width = if (isSelected) 0.dp else 1.dp,
                            color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(100)
                        )
                        .clickable { onToggleSelect(currentPhoto.uri) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) Color.White.copy(alpha = 0.25f)
                                else Color.Transparent
                            )
                            .border(
                                width = if (isSelected) 0.dp else 1.5.dp,
                                color = if (isSelected) Color.Transparent else Color.White,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Text(
                                text = "$currentSelectionOrder",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            id = if (isSelected) R.string.btn_selected_photo else R.string.btn_select_photo
                        ),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Button(
                    onClick = { onConfirmSingle(currentPhoto.uri) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.btn_use_this_photo),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Bottom overlay bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.68f))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (currentPhoto.displayName.isNotBlank()) {
                Text(
                    text = currentPhoto.displayName,
                    style = MaterialTheme.typography.body2,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (metaText.isNotBlank()) {
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.caption,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (maxItems > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(
                            id = R.string.text_photo_picker_selected_count,
                            selectedUris.size,
                            maxItems
                        ),
                        style = MaterialTheme.typography.body2,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onConfirmSelected,
                        enabled = selectedUris.isNotEmpty()
                    ) {
                        Text(
                            text = if (selectedUris.isNotEmpty()) {
                                stringResource(id = R.string.button_sure, selectedUris.size)
                            } else {
                                stringResource(id = R.string.button_sure_default)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhotoPreviewPage(
    photo: LocalPhotoItem,
    isCurrentPage: Boolean,
    onZoomChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val initialBitmap = remember(photo.id) {
        LocalPhotoRepository.getCachedPreview(photo.id)
            ?: LocalPhotoRepository.getCachedThumbnail(photo.id)
    }
    val previewBitmap by produceState<Bitmap?>(initialValue = initialBitmap, key1 = photo.id) {
        val loaded = LocalPhotoRepository.loadPreview(context, photo.id, photo.uri)
        if (loaded != null && !loaded.isRecycled) {
            value = loaded
        }
    }

    var scale by remember(photo.id) { mutableFloatStateOf(1f) }
    var offset by remember(photo.id) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && (scale != 1f || offset != Offset.Zero)) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(scale) {
        onZoomChanged(scale > 1.02f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(photo.id) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val targetScale = 2.5f
                            val centerX = containerSize.width / 2f
                            val centerY = containerSize.height / 2f
                            val desiredOffset = Offset(
                                x = (centerX - tapOffset.x) * (targetScale - 1f),
                                y = (centerY - tapOffset.y) * (targetScale - 1f),
                            )
                            scale = targetScale
                            offset = clampPreviewPanOffset(
                                offset = desiredOffset,
                                scale = targetScale,
                                containerWidth = containerSize.width.toFloat(),
                                containerHeight = containerSize.height.toFloat(),
                            )
                        }
                    }
                )
            }
            .pointerInput(photo.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                clampPreviewPanOffset(
                                    offset = offset + panChange,
                                    scale = newScale,
                                    containerWidth = containerSize.width.toFloat(),
                                    containerHeight = containerSize.height.toFloat(),
                                )
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (scale > 1.01f) {
                            val panChange = event.calculatePan()
                            if (panChange != Offset.Zero) {
                                offset = clampPreviewPanOffset(
                                    offset = offset + panChange,
                                    scale = scale,
                                    containerWidth = containerSize.width.toFloat(),
                                    containerHeight = containerSize.height.toFloat(),
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (scale <= 1.01f) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val bitmap = previewBitmap?.takeUnless { it.isRecycled }
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = photo.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(30.dp),
                strokeWidth = 2.5.dp,
                color = Color.White
            )
        }
    }
}

private fun clampPreviewPanOffset(
    offset: Offset,
    scale: Float,
    containerWidth: Float,
    containerHeight: Float,
): Offset {
    if (scale <= 1f || containerWidth <= 0f || containerHeight <= 0f) return Offset.Zero
    val maxX = ((scale - 1f) * containerWidth) / 2f
    val maxY = ((scale - 1f) * containerHeight) / 2f
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}

@Composable
private fun PhotoPickerEmptyState(
    message: String,
    primaryText: String,
    onPrimaryClick: () -> Unit,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = Icons.Outlined.PhotoLibrary,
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
