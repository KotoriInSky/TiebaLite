package com.huanchengfly.tieba.post.ui.page.pictureeditor

import android.graphics.Bitmap
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val PicturePadding = 28.dp
private val TouchReach = 24.dp
private val MinStickerSize = 32.dp
private val MinCropSize = 48.dp
private val HandleSize = 44.dp
private val MinFrameSize = 64.dp

private fun PicturePart.toRect() = Rect(left, top, right, bottom)
private fun Rect.toPart() = PicturePart(left, top, right, bottom)

private fun PictureFrame.toScreen(part: PicturePart) = Rect(
    toScreenX(part.left), toScreenY(part.top), toScreenX(part.right), toScreenY(part.bottom)
)

/** The picture with its stickers, which fingers can move, or with the frame to crop it. */
@Composable
internal fun PictureCanvas(
    viewModel: PictureEditorViewModel,
    picture: Bitmap,
    motion: PictureMotion,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val density = LocalDensity.current
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val padding = with(density) { PicturePadding.toPx() }
        val edit = viewModel.edit
        val cropDraft = viewModel.cropDraft

        // Moves along when the crop changes. Turning and flipping have their own movement.
        val shownRect by key(edit.quarterTurns, edit.isMirrored) {
            animateRectAsState(
                targetValue = viewModel.visiblePart.toRect(),
                animationSpec = tween(PictureMotion.ANIMATION_MILLIS),
                label = "ShownPart"
            )
        }
        val shownPart = shownRect.toPart()
        val pictureWidth = (if (edit.isSideways) picture.height else picture.width).toFloat()
        val pictureHeight = (if (edit.isSideways) picture.width else picture.height).toFloat()
        val frame = PictureFrame.fit(
            pictureWidth, pictureHeight, shownPart, area.width, area.height, padding
        )
        val currentFrame by rememberUpdatedState(frame)
        // A turned picture has another size on the screen, which has to change on the way too
        val sizeBeforeTurn = run {
            val turnedBack = edit.crop.let { PicturePart(it.top, it.left, it.bottom, it.right) }
            PictureFrame.fit(
                pictureHeight, pictureWidth, turnedBack, area.width, area.height, padding
            ).longerSide / frame.longerSide
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val degreesLeft = motion.degreesLeft.value
                    val sideways = abs(degreesLeft % 180f).let { min(it, 180f - it) } / 90f
                    val scale = 1f + (sizeBeforeTurn - 1f) * sideways
                    rotationZ = degreesLeft
                    scaleX = scale * motion.horizontalScale.value
                    scaleY = scale
                }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (cropDraft != null) Modifier.systemGestureExclusion() else Modifier)
                    .pointerInput(viewModel, cropDraft != null, area) {
                        if (viewModel.cropDraft != null) {
                            detectCropGestures(viewModel) { currentFrame }
                        } else {
                            detectStickerGestures(viewModel) { currentFrame }
                        }
                    }
            ) {
                val shown = frame.toScreen(shownPart)
                clipRect(shown.left, shown.top, shown.right, shown.bottom) {
                    drawIntoCanvas {
                        it.nativeCanvas.drawPicture(picture, edit, frame, viewModel.stickers)
                    }
                }
                if (cropDraft != null) {
                    drawCropFrame(shown = shown, crop = frame.toScreen(cropDraft))
                } else {
                    viewModel.selectedStickerBox(frame)
                        ?.let { drawStickerFrame(it.withRoomForHandles(this)) }
                }
            }
            viewModel.selectedStickerBox(frame)?.withRoomForHandles(density)?.let { box ->
                StickerHandle(
                    position = box.deleteHandle(area),
                    icon = Icons.Rounded.Close,
                    description = stringResource(id = R.string.desc_remove_sticker),
                    onClick = viewModel::removeSelectedSticker
                )
                // The gestures of the canvas take care of this one
                StickerHandle(
                    position = box.resizeHandle(area),
                    icon = Icons.Rounded.OpenInFull,
                    description = null,
                    iconModifier = Modifier.rotate(90f + box.degrees)
                )
            }
        }
    }
}

private fun PictureEditorViewModel.boxOf(sticker: PlacedSticker, frame: PictureFrame): StickerBox? =
    stickers[sticker.url]?.let { sticker.boxIn(frame, it.aspectRatio) }

private fun PictureEditorViewModel.selectedStickerBox(frame: PictureFrame): StickerBox? =
    selectedSticker?.let { boxOf(it, frame) }

/** The frame around a small sticker is bigger, as its handles would cover the sticker otherwise. */
private fun StickerBox.withRoomForHandles(density: Density): StickerBox {
    val minSize = with(density) { MinFrameSize.toPx() }
    return copy(width = max(width, minSize), height = max(height, minSize))
}

/** The handles stay on the screen, however big the sticker is. */
private fun StickerBox.handle(isEnd: Boolean, area: Size): Offset {
    val (x, y) = corner(right = isEnd, bottom = isEnd)
    return Offset(x.coerceIn(0f, area.width), y.coerceIn(0f, area.height))
}

private fun StickerBox.deleteHandle(area: Size) = handle(isEnd = false, area)
private fun StickerBox.resizeHandle(area: Size) = handle(isEnd = true, area)

@Composable
private fun StickerHandle(
    position: Offset,
    icon: ImageVector,
    description: String?,
    iconModifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .offset {
                val half = HandleSize.toPx() / 2
                IntOffset((position.x - half).roundToInt(), (position.y - half).roundToInt())
            }
            .size(HandleSize)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = Color.Black,
                modifier = iconModifier.size(16.dp)
            )
        }
    }
}

private fun DrawScope.drawStickerFrame(box: StickerBox) {
    val path = Path()
    listOf(false to false, true to false, true to true, false to true)
        .map { (right, bottom) -> box.corner(right, bottom) }
        .forEachIndexed { index, (x, y) -> if (index == 0) path.moveTo(x, y) else path.lineTo(x, y) }
    path.close()
    // Also to be seen on a white picture
    drawPath(path, Color.Black.copy(alpha = 0.4f), style = Stroke(3.dp.toPx()))
    drawPath(path, Color.White, style = Stroke(1.5.dp.toPx()))
}

private fun DrawScope.drawCropFrame(shown: Rect, crop: Rect) {
    val shade = Color.Black.copy(alpha = 0.6f)
    drawRect(shade, shown.topLeft, Size(shown.width, crop.top - shown.top))
    drawRect(shade, Offset(shown.left, crop.bottom), Size(shown.width, shown.bottom - crop.bottom))
    drawRect(shade, Offset(shown.left, crop.top), Size(crop.left - shown.left, crop.height))
    drawRect(shade, Offset(crop.right, crop.top), Size(shown.right - crop.right, crop.height))

    val thin = 1.dp.toPx()
    for (third in 1..2) {
        val x = crop.left + crop.width * third / 3
        val y = crop.top + crop.height * third / 3
        val color = Color.White.copy(alpha = 0.4f)
        drawLine(color, Offset(x, crop.top), Offset(x, crop.bottom), thin)
        drawLine(color, Offset(crop.left, y), Offset(crop.right, y), thin)
    }
    drawRect(Color.White, crop.topLeft, crop.size, style = Stroke(thin))

    val thick = 3.dp.toPx()
    val length = min(20.dp.toPx(), min(crop.width, crop.height) / 2)
    for ((x, inX) in listOf(crop.left to 1, crop.right to -1)) {
        for ((y, inY) in listOf(crop.top to 1, crop.bottom to -1)) {
            // Outside of the thin line, and closed at the corner
            val cornerX = x - inX * thick / 2
            val cornerY = y - inY * thick / 2
            drawLine(
                Color.White,
                Offset(cornerX - inX * thick / 2, cornerY),
                Offset(cornerX + inX * length, cornerY),
                thick
            )
            drawLine(
                Color.White,
                Offset(cornerX, cornerY - inY * thick / 2),
                Offset(cornerX, cornerY + inY * length),
                thick
            )
        }
    }
}

private suspend fun PointerInputScope.detectCropGestures(
    viewModel: PictureEditorViewModel,
    frame: () -> PictureFrame,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val start = viewModel.cropDraft ?: return@awaitEachGesture
        val startFrame = frame()
        val reach = TouchReach.toPx()
        val sides = CropSides.at(
            part = start,
            x = startFrame.toPictureX(down.position.x),
            y = startFrame.toPictureY(down.position.y),
            reachX = reach / startFrame.width,
            reachY = reach / startFrame.height
        )
        if (sides.isNone) return@awaitEachGesture
        down.consume()
        while (true) {
            val change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
            if (!change.pressed) break
            // From the start and not from the last event, so that the frame stays at the finger
            val moved = change.position - down.position
            viewModel.changeCrop(
                start.dragged(
                    sides = sides,
                    dx = moved.x / startFrame.width,
                    dy = moved.y / startFrame.height,
                    minWidth = min(1f, MinCropSize.toPx() / startFrame.width),
                    minHeight = min(1f, MinCropSize.toPx() / startFrame.height)
                )
            )
            change.consume()
        }
    }
}

/**
 * One finger moves the sticker that it touches, or scales and turns the selected one by its handle.
 * Two fingers do all of it with the selected sticker, wherever they are.
 */
private suspend fun PointerInputScope.detectStickerGestures(
    viewModel: PictureEditorViewModel,
    frame: () -> PictureFrame,
) {
    val area = Size(size.width.toFloat(), size.height.toFloat())
    awaitEachGesture {
        val down = awaitFirstDown()
        if (viewModel.isSaving) return@awaitEachGesture
        down.consume()
        val reach = TouchReach.toPx()
        val selectedBox = viewModel.selectedStickerBox(frame())
        val isResizing = selectedBox != null &&
                (selectedBox.withRoomForHandles(this).resizeHandle(area) - down.position)
                    .getDistance() <= reach
        val touched = if (isResizing) {
            viewModel.selectedSticker
        } else {
            // The top one comes last
            viewModel.edit.stickers.findLast {
                viewModel.boxOf(it, frame())
                    ?.contains(down.position.x, down.position.y, minReach = reach) == true
            }
        }
        if (touched != null) viewModel.selectSticker(touched.id)

        var hadTwoFingers = false
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            val box = viewModel.selectedStickerBox(frame())
            if (box == null) {
                event.changes.forEach { it.consume() }
                continue
            }
            var pivot = Offset(box.centerX, box.centerY)
            var pan = Offset.Zero
            var zoom = 1f
            var degrees = 0f
            if (pressed.size > 1) {
                hadTwoFingers = true
                val centroid = event.calculateCentroid(useCurrent = false)
                if (centroid != Offset.Unspecified) {
                    // Scaling around fingers that are beside the sticker would push it away
                    if (box.contains(centroid.x, centroid.y, minReach = reach)) pivot = centroid
                    pan = event.calculatePan()
                    zoom = event.calculateZoom()
                    degrees = event.calculateRotation()
                }
            } else if (isResizing) {
                val change = pressed.single()
                val before = change.previousPosition - pivot
                val after = change.position - pivot
                if (change.previousPressed && before.getDistance() > 1f && after.getDistance() > 1f) {
                    zoom = after.getDistance() / before.getDistance()
                    degrees = Math.toDegrees(
                        (atan2(after.y, after.x) - atan2(before.y, before.x)).toDouble()
                    ).toFloat()
                }
            } else if (touched != null || hadTwoFingers) {
                pan = event.calculatePan()
            }
            if (pan != Offset.Zero || zoom != 1f || degrees != 0f) {
                val currentFrame = frame()
                val part = viewModel.edit.crop
                val shown = currentFrame.toScreen(part)
                viewModel.changeSelectedSticker {
                    it.transformed(
                        frame = currentFrame,
                        part = part,
                        pivotX = pivot.x,
                        pivotY = pivot.y,
                        panX = pan.x,
                        panY = pan.y,
                        zoom = zoom,
                        turnDegrees = degrees,
                        minSize = MinStickerSize.toPx() / currentFrame.longerSide,
                        maxSize = 3 * max(shown.width, shown.height) / currentFrame.longerSide
                    )
                }
            }
            event.changes.forEach { it.consume() }
        }
        // A tap beside the stickers
        if (touched == null && !hadTwoFingers) viewModel.selectSticker(null)
    }
}
