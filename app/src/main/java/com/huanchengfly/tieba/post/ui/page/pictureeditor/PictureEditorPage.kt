package com.huanchengfly.tieba.post.ui.page.pictureeditor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val EditorBackground = Color(0xFF121212)
private val ControlsHeight = 152.dp

/** Lets the picture turn and flip to its new state instead of jumping there. */
@Stable
internal class PictureMotion(private val scope: CoroutineScope) {
    /** How far the picture still is from the way it is drawn */
    val degreesLeft = Animatable(0f)
    val horizontalScale = Animatable(1f)

    fun turn() {
        scope.launch {
            // A second tap goes on from where the first one is
            degreesLeft.snapTo(degreesLeft.value - 90f)
            degreesLeft.animateTo(0f, tween(ANIMATION_MILLIS))
        }
    }

    fun mirror() {
        scope.launch {
            horizontalScale.snapTo(-horizontalScale.value)
            horizontalScale.animateTo(1f, tween(ANIMATION_MILLIS))
        }
    }

    companion object {
        const val ANIMATION_MILLIS = 250
    }
}

@Composable
internal fun PictureEditorPage(viewModel: PictureEditorViewModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val motion = remember { PictureMotion(scope) }
    val discardDialogState = rememberDialogState()
    val isCropping = viewModel.cropDraft != null
    val isReady = viewModel.picture != null && !viewModel.isSaving

    ConfirmDialog(
        dialogState = discardDialogState,
        onConfirm = onClose,
        confirmText = stringResource(id = R.string.button_discard_edit),
        title = { Text(text = stringResource(id = R.string.title_discard_edit)) }
    ) {
        Text(text = stringResource(id = R.string.message_discard_edit))
    }

    fun close() {
        when {
            viewModel.isSaving -> {}
            viewModel.cropDraft != null -> viewModel.cancelCropping()
            viewModel.isChanged -> discardDialogState.show()
            else -> onClose()
        }
    }
    BackHandler(onBack = ::close)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorBackground)
            .safeDrawingPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = ::close) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(id = R.string.button_cancel),
                    tint = Color.White
                )
            }
            Text(
                text = stringResource(
                    id = if (isCropping) R.string.btn_crop_picture else R.string.title_edit_picture
                ),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            if (viewModel.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .size(24.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = stringResource(id = R.string.button_finish),
                    color = Color.White.copy(alpha = if (isReady) 1f else 0.4f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(100))
                        .clickable(enabled = isReady, role = Role.Button) {
                            if (viewModel.cropDraft != null) {
                                viewModel.finishCropping()
                            } else {
                                viewModel.save()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            val picture = viewModel.picture
            if (picture != null) {
                PictureCanvas(
                    viewModel = viewModel,
                    picture = picture,
                    motion = motion,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
            }
        }
        // As high in both cases, so that the picture does not move
        Crossfade(
            targetState = isCropping,
            label = "PictureEditorControls",
            modifier = Modifier
                .fillMaxWidth()
                .height(ControlsHeight)
        ) { showCropping ->
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
                if (showCropping) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        EditorButton(
                            icon = Icons.Rounded.Refresh,
                            text = stringResource(id = R.string.btn_reset_crop),
                            enabled = isCropping && viewModel.cropDraft != PicturePart.Whole,
                            onClick = { viewModel.changeCrop(PicturePart.Whole) }
                        )
                    }
                } else {
                    StickerRow(
                        viewModel = viewModel,
                        enabled = isReady && !isCropping,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        EditorButton(
                            icon = Icons.Rounded.Flip,
                            text = stringResource(id = R.string.btn_mirror_picture),
                            enabled = isReady && !isCropping,
                            onClick = {
                                viewModel.mirror()
                                motion.mirror()
                            }
                        )
                        EditorButton(
                            icon = Icons.Rounded.Rotate90DegreesCw,
                            text = stringResource(id = R.string.btn_turn_picture),
                            enabled = isReady && !isCropping,
                            onClick = {
                                viewModel.turn()
                                motion.turn()
                            }
                        )
                        EditorButton(
                            icon = Icons.Rounded.Crop,
                            text = stringResource(id = R.string.btn_crop_picture),
                            enabled = isReady && !isCropping,
                            onClick = viewModel::startCropping
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorButton(icon: ImageVector, text: String, enabled: Boolean, onClick: () -> Unit) {
    val color = Color.White.copy(alpha = if (enabled) 1f else 0.4f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color)
        Text(text = text, color = color, fontSize = 12.sp)
    }
}

@Composable
private fun StickerRow(
    viewModel: PictureEditorViewModel,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val urls = viewModel.stickerUrls
    if (urls.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            if (viewModel.isStickerListFailed) {
                Text(
                    text = stringResource(id = R.string.tip_stickers_failed),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = viewModel::loadStickers)
                        .padding(16.dp)
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            }
        }
        return
    }
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(urls, key = { _, url -> url }) { index, url ->
            val description = stringResource(id = R.string.desc_sticker, index + 1)
            val bitmap = viewModel.stickers[url]
            val isFailed = url in viewModel.failedStickers
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable(
                        enabled = enabled && (bitmap != null || isFailed),
                        role = Role.Button
                    ) {
                        if (bitmap != null) viewModel.addSticker(url) else viewModel.loadSticker(url)
                    }
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    bitmap != null -> Image(
                        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                        contentDescription = description,
                        modifier = Modifier.fillMaxSize()
                    )

                    isFailed -> Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(id = R.string.button_retry),
                        tint = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
