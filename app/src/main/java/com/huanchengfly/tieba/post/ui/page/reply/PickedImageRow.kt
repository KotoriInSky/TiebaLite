package com.huanchengfly.tieba.post.ui.page.reply

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.menuBackground
import com.huanchengfly.tieba.post.ui.page.pictureeditor.isReplacement
import com.huanchengfly.tieba.post.ui.widgets.compose.PickedImage
import kotlin.math.exp

private const val ANIMATION_MILLIS = 200
private const val FOLLOW_MILLIS = 600
private val ItemSpacing = 16.dp

/** How much of the way to the end is done after [millis]: fast at first, then ever slower. */
internal fun followFraction(millis: Float): Float = 1f - exp(-millis.coerceAtLeast(0f) / 70f)

/** Goes along with the end while new pictures make the row longer. A touch takes over at once. */
private suspend fun ScrollState.followEnd() = scroll {
    val start = withFrameMillis { it }
    var previous = start
    while (previous - start < FOLLOW_MILLIS) {
        val now = withFrameMillis { it }
        scrollBy((maxValue - value) * followFraction((now - previous).toFloat()))
        previous = now
    }
    scrollBy((maxValue - value).toFloat())
}

/**
 * The picked pictures with the state of their upload, and a button to add more.
 *
 * @param onMoveToCursor null if the pictures have no place in the text
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PickedImageRow(
    images: List<String>,
    uploads: Map<String, ImageUpload>,
    enabled: Boolean,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onRemove: (index: Int) -> Unit,
    onEdit: (image: String) -> Unit,
    modifier: Modifier = Modifier,
    onMoveToCursor: ((image: String) -> Unit)? = null,
) {
    // An edited picture takes the place of the one before without moving the others
    val imagesInPlace = remember { images.toMutableSet() }
    // Also holds the removed pictures until they have shrunk away
    var shownImages by remember { mutableStateOf(images) }
    val scrollState = rememberScrollState()
    var previousImages by remember { mutableStateOf(images) }
    LaunchedEffect(images) {
        val isEdited = isReplacement(previousImages, images)
        val hasNew = images.any { it !in previousImages }
        previousImages = images
        if (isEdited) {
            imagesInPlace += images
            shownImages = images
        } else {
            shownImages = keepRemovedImages(shownImages, images)
            if (hasNew) scrollState.followEnd()
        }
    }

    Row(
        modifier = modifier.horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically
    ) {
        shownImages.forEach { image ->
            key(image) {
                val isSelected = image in images
                val visibleState = remember { MutableTransitionState(image in imagesInPlace) }
                visibleState.targetState = isSelected
                LaunchedEffect(isSelected, visibleState.isIdle) {
                    if (!isSelected && visibleState.isIdle) shownImages = shownImages - image
                }
                AnimatedVisibility(
                    visibleState = visibleState,
                    enter = fadeIn(tween(ANIMATION_MILLIS)) +
                            scaleIn(tween(ANIMATION_MILLIS), initialScale = 0.8f) +
                            expandHorizontally(tween(ANIMATION_MILLIS)),
                    exit = fadeOut(tween(ANIMATION_MILLIS)) +
                            scaleOut(tween(ANIMATION_MILLIS), targetScale = 0.6f) +
                            shrinkHorizontally(tween(ANIMATION_MILLIS))
                ) {
                    var isMenuOpen by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.padding(end = ItemSpacing)) {
                        PickedImage(
                            imageUri = image,
                            contentDescription = stringResource(id = R.string.desc_image),
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(1f)
                                .combinedClickable(
                                    enabled = enabled && isSelected,
                                    onClickLabel = stringResource(id = R.string.title_edit_picture),
                                    onLongClickLabel = onMoveToCursor?.let {
                                        stringResource(id = R.string.btn_move_picture_to_cursor)
                                    },
                                    onLongClick = onMoveToCursor?.let { { isMenuOpen = true } }
                                ) { onEdit(image) }
                        )
                        if (enabled) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                                    .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                                    .padding(3.dp)
                                    .size(12.dp)
                            )
                        }
                        if (onMoveToCursor != null) {
                            DropdownMenu(
                                expanded = isMenuOpen,
                                onDismissRequest = { isMenuOpen = false },
                                modifier = Modifier
                                    .background(ExtendedTheme.colors.menuBackground)
                            ) {
                                DropdownMenuItem(
                                    onClick = {
                                        isMenuOpen = false
                                        onMoveToCursor(image)
                                    }
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.btn_move_picture_to_cursor),
                                        color = ExtendedTheme.colors.text
                                    )
                                }
                            }
                        }
                        UploadMark(upload = uploads[image], modifier = Modifier.matchParentSize())
                        if (enabled) {
                            IconButton(
                                onClick = {
                                    images.indexOf(image).takeIf { it >= 0 }?.let(onRemove)
                                },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(id = R.string.desc_remove_image)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (canAdd) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .background(ExtendedTheme.colors.chip)
                    .clickable(enabled = enabled, onClick = onAdd),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(id = R.string.desc_add_image),
                    modifier = Modifier.size(48.dp)
                )
            }
        }
    }
}

private enum class Mark(val description: Int?) {
    NONE(null),
    UPLOADING(R.string.desc_image_uploading),
    DONE(R.string.desc_image_uploaded),
    FAILED(R.string.desc_image_upload_failed)
}

@Composable
private fun UploadMark(upload: ImageUpload?, modifier: Modifier = Modifier) {
    val mark = when (upload) {
        null -> Mark.NONE
        ImageUpload.Uploading -> Mark.UPLOADING
        is ImageUpload.Done -> Mark.DONE
        is ImageUpload.Failed -> Mark.FAILED
    }
    val description = mark.description?.let { stringResource(id = it) }
    Crossfade(
        targetState = mark,
        animationSpec = tween(ANIMATION_MILLIS),
        label = "UploadMark",
        modifier = modifier.semantics { if (description != null) contentDescription = description }
    ) { current ->
        when (current) {
            Mark.NONE -> {}

            Mark.UPLOADING -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            }

            Mark.DONE -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomEnd
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                        .size(18.dp)
                )
            }

            Mark.FAILED -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
