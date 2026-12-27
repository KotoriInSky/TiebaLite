package com.huanchengfly.tieba.post.ui.page.pictureeditor

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A part of the picture, from 0 to 1 in both directions. */
data class PicturePart(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2

    companion object {
        val Whole = PicturePart(0f, 0f, 1f, 1f)
    }
}

/** Where a sticker is. Turning or cropping the picture does not change its size. */
data class PlacedSticker(
    val id: Long,
    val url: String,
    /** The middle, from 0 to 1 in both directions of the turned picture */
    val x: Float,
    val y: Float,
    /** The longer side, as a part of the longer side of the picture */
    val size: Float,
    /** Clockwise */
    val degrees: Float = 0f,
)

/**
 * What is done to a picture: it is mirrored first and turned after that. The [crop] and the
 * [stickers] belong to the turned picture. Nothing here changes the picture itself.
 */
data class PictureEdit(
    val isMirrored: Boolean = false,
    val quarterTurns: Int = 0,
    val crop: PicturePart = PicturePart.Whole,
    val stickers: List<PlacedSticker> = emptyList(),
) {
    val isSideways get() = quarterTurns % 2 != 0

    fun turned() = copy(
        quarterTurns = (quarterTurns + 1) % 4,
        crop = PicturePart(1 - crop.bottom, crop.left, 1 - crop.top, crop.right),
        stickers = stickers.map { it.copy(x = 1 - it.y, y = it.x, degrees = it.degrees + 90) }
    )

    /** Left and right change places. Stickers go along but are not mirrored, as many have text. */
    fun mirrored() = copy(
        isMirrored = !isMirrored,
        // The picture is mirrored before it is turned, which makes it turn the other way
        quarterTurns = (4 - quarterTurns) % 4,
        crop = PicturePart(1 - crop.right, crop.top, 1 - crop.left, crop.bottom),
        stickers = stickers.map { it.copy(x = 1 - it.x, degrees = -it.degrees) }
    )

    fun withSticker(sticker: PlacedSticker) = copy(stickers = stickers + sticker)

    fun withoutSticker(id: Long) = copy(stickers = stickers.filter { it.id != id })

    fun changeSticker(id: Long, change: (PlacedSticker) -> PlacedSticker) =
        copy(stickers = stickers.map { if (it.id == id) change(it) else it })

    fun withStickerOnTop(id: Long) =
        copy(stickers = stickers.filter { it.id != id } + stickers.filter { it.id == id })
}

/** The sides of the crop frame that move. All of them move the frame. */
data class CropSides(
    val left: Boolean = false,
    val top: Boolean = false,
    val right: Boolean = false,
    val bottom: Boolean = false,
) {
    val isNone get() = !left && !top && !right && !bottom

    companion object {
        val All = CropSides(left = true, top = true, right = true, bottom = true)

        /** What a finger at [x], [y] holds. The reach is a part of the picture as well. */
        fun at(part: PicturePart, x: Float, y: Float, reachX: Float, reachY: Float): CropSides {
            if (x < part.left - reachX || x > part.right + reachX ||
                y < part.top - reachY || y > part.bottom + reachY
            ) return CropSides()
            val toLeft = abs(x - part.left)
            val toRight = abs(x - part.right)
            val toTop = abs(y - part.top)
            val toBottom = abs(y - part.bottom)
            // In a small frame both sides are in reach
            val sides = CropSides(
                left = toLeft <= reachX && toLeft <= toRight,
                right = toRight <= reachX && toRight < toLeft,
                top = toTop <= reachY && toTop <= toBottom,
                bottom = toBottom <= reachY && toBottom < toTop,
            )
            return if (sides.isNone) All else sides
        }
    }
}

/** Moves the [sides] by [dx] and [dy] within the picture. The part stays at least that big. */
fun PicturePart.dragged(
    sides: CropSides,
    dx: Float,
    dy: Float,
    minWidth: Float,
    minHeight: Float,
): PicturePart {
    if (sides == CropSides.All) {
        val moveX = dx.coerceIn(-left, 1 - right)
        val moveY = dy.coerceIn(-top, 1 - bottom)
        return PicturePart(left + moveX, top + moveY, right + moveX, bottom + moveY)
    }
    // A part that is already smaller must not jump
    val leastWidth = min(minWidth, width)
    val leastHeight = min(minHeight, height)
    return PicturePart(
        left = if (sides.left) (left + dx).coerceIn(0f, right - leastWidth) else left,
        top = if (sides.top) (top + dy).coerceIn(0f, bottom - leastHeight) else top,
        right = if (sides.right) (right + dx).coerceIn(left + leastWidth, 1f) else right,
        bottom = if (sides.bottom) (bottom + dy).coerceIn(top + leastHeight, 1f) else bottom,
    )
}

/** Where the whole turned picture is on the screen or in the finished picture, in pixels. */
data class PictureFrame(val left: Float, val top: Float, val width: Float, val height: Float) {
    val longerSide get() = max(width, height)

    fun toScreenX(x: Float) = left + x * width
    fun toScreenY(y: Float) = top + y * height
    fun toPictureX(x: Float) = (x - left) / width
    fun toPictureY(y: Float) = (y - top) / height

    companion object {
        /** Shows the [part] of a picture as big as possible in the middle of the area. */
        fun fit(
            pictureWidth: Float,
            pictureHeight: Float,
            part: PicturePart,
            areaWidth: Float,
            areaHeight: Float,
            padding: Float,
        ): PictureFrame {
            val scale = min(
                (areaWidth - 2 * padding).coerceAtLeast(1f) / (part.width * pictureWidth),
                (areaHeight - 2 * padding).coerceAtLeast(1f) / (part.height * pictureHeight)
            )
            val width = pictureWidth * scale
            val height = pictureHeight * scale
            return PictureFrame(
                left = areaWidth / 2 - part.centerX * width,
                top = areaHeight / 2 - part.centerY * height,
                width = width,
                height = height
            )
        }
    }
}

/** A sticker on the screen, in pixels. */
data class StickerBox(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val degrees: Float,
) {
    /** Turns a point that is relative to the middle along with the sticker. */
    fun corner(right: Boolean, bottom: Boolean): Pair<Float, Float> {
        val (x, y) = turn(
            if (right) width / 2 else -width / 2,
            if (bottom) height / 2 else -height / 2,
            degrees
        )
        return centerX + x to centerY + y
    }

    /** Small stickers can be touched next to them too. */
    fun contains(x: Float, y: Float, minReach: Float): Boolean {
        val (insideX, insideY) = turn(x - centerX, y - centerY, -degrees)
        return abs(insideX) <= max(width / 2, minReach) && abs(insideY) <= max(height / 2, minReach)
    }
}

/** [aspectRatio] is that of the sticker, its width by its height. */
fun PlacedSticker.boxIn(frame: PictureFrame, aspectRatio: Float): StickerBox {
    val longerSide = size * frame.longerSide
    return StickerBox(
        centerX = frame.toScreenX(x),
        centerY = frame.toScreenY(y),
        width = if (aspectRatio >= 1) longerSide else longerSide * aspectRatio,
        height = if (aspectRatio >= 1) longerSide / aspectRatio else longerSide,
        degrees = degrees
    )
}

/**
 * Moves, scales and turns the sticker around a point on the screen, as fingers do. Its middle
 * stays in the visible [part], so that it cannot get lost.
 */
fun PlacedSticker.transformed(
    frame: PictureFrame,
    part: PicturePart,
    pivotX: Float,
    pivotY: Float,
    panX: Float,
    panY: Float,
    zoom: Float,
    turnDegrees: Float,
    minSize: Float,
    maxSize: Float,
): PlacedSticker {
    val newSize = (size * zoom).coerceIn(min(minSize, size), max(maxSize, size))
    val realZoom = newSize / size
    val (offsetX, offsetY) = turn(
        (frame.toScreenX(x) - pivotX) * realZoom,
        (frame.toScreenY(y) - pivotY) * realZoom,
        turnDegrees
    )
    return copy(
        x = frame.toPictureX(pivotX + offsetX + panX).coerceIn(part.left, part.right),
        y = frame.toPictureY(pivotY + offsetY + panY).coerceIn(part.top, part.bottom),
        size = newSize,
        degrees = degrees + turnDegrees
    )
}

private fun turn(x: Float, y: Float, degrees: Float): Pair<Float, Float> {
    val radians = Math.toRadians(degrees.toDouble())
    val sin = sin(radians).toFloat()
    val cos = cos(radians).toFloat()
    return x * cos - y * sin to x * sin + y * cos
}

/** Whether only one picture of the list has changed, and in its place. */
internal fun isReplacement(previous: List<String>, current: List<String>): Boolean =
    previous.size == current.size && previous.indices.count { previous[it] != current[it] } == 1

/** The list with [edited] in the place of [original]. */
internal fun List<String>.replacePicture(original: String, edited: String): List<String> =
    map { if (it == original) edited else it }.distinct()
