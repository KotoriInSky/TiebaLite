package com.huanchengfly.tieba.post.ui.page.pictureeditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.huanchengfly.tieba.post.App
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/** The edited pictures, and how they were made: opening one again goes on with the stickers. */
internal object EditedPictures {
    class Entry(val source: String, val edit: PictureEdit)

    private const val MAX_ENTRIES = 64
    private val entries = object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > MAX_ENTRIES
    }

    private val directory by lazy {
        File(App.INSTANCE.cacheDir, "edited_pictures").apply {
            mkdirs()
            // Nothing that is still being written uses such old ones
            val oldest = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
            listFiles()?.forEach { if (it.lastModified() < oldest) it.delete() }
        }
    }

    fun find(uri: String): Entry? = synchronized(entries) { entries[uri] }

    /** Saves the result at full size and returns its address. */
    fun save(
        context: Context,
        source: String,
        edit: PictureEdit,
        stickers: Map<String, Bitmap>
    ): String {
        val result = try {
            render(context, source, edit, stickers, MAX_PIXELS)
        } catch (e: OutOfMemoryError) {
            try {
                render(context, source, edit, stickers, MAX_PIXELS / 4)
            } catch (e: OutOfMemoryError) {
                throw IOException(e)
            }
        }
        val isTransparent = result.isTransparent()
        val file = File.createTempFile("picture", if (isTransparent) ".png" else ".jpg", directory)
        try {
            val format =
                if (isTransparent) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val isWritten = file.outputStream().use { result.compress(format, 95, it) }
            if (!isWritten) throw IOException("Cannot write the picture")
        } catch (e: IOException) {
            file.delete()
            throw e
        } finally {
            result.recycle()
        }
        val uri = Uri.fromFile(file).toString()
        synchronized(entries) { entries[uri] = Entry(source, edit) }
        return uri
    }

    private fun render(
        context: Context,
        source: String,
        edit: PictureEdit,
        stickers: Map<String, Bitmap>,
        maxPixels: Int
    ): Bitmap {
        val picture = decodePicture(context, Uri.parse(source), maxPixels)
        val width = if (edit.isSideways) picture.height else picture.width
        val height = if (edit.isSideways) picture.width else picture.height
        val left = (edit.crop.left * width).roundToInt().coerceIn(0, width - 1)
        val top = (edit.crop.top * height).roundToInt().coerceIn(0, height - 1)
        val right = (edit.crop.right * width).roundToInt().coerceIn(left + 1, width)
        val bottom = (edit.crop.bottom * height).roundToInt().coerceIn(top + 1, height)
        try {
            val result = Bitmap.createBitmap(right - left, bottom - top, Bitmap.Config.ARGB_8888)
            Canvas(result).drawPicture(
                picture = picture,
                edit = edit,
                frame = PictureFrame(
                    -left.toFloat(), -top.toFloat(), width.toFloat(), height.toFloat()
                ),
                stickers = stickers
            )
            return result
        } finally {
            picture.recycle()
        }
    }

    private const val MAX_PIXELS = 32_000_000
}

private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

/** Draws what the editor shows as well as what it saves, so that both are the same. */
internal fun Canvas.drawPicture(
    picture: Bitmap,
    edit: PictureEdit,
    frame: PictureFrame,
    stickers: Map<String, Bitmap>
) {
    val width = if (edit.isSideways) frame.height else frame.width
    val height = if (edit.isSideways) frame.width else frame.height
    drawBitmap(
        picture,
        Matrix().apply {
            postTranslate(-picture.width / 2f, -picture.height / 2f)
            postScale(
                width / picture.width * if (edit.isMirrored) -1 else 1,
                height / picture.height
            )
            postRotate(90f * edit.quarterTurns)
            postTranslate(frame.left + frame.width / 2, frame.top + frame.height / 2)
        },
        paint
    )
    edit.stickers.forEach { sticker ->
        val bitmap = stickers[sticker.url] ?: return@forEach
        val box = sticker.boxIn(frame, bitmap.aspectRatio)
        drawBitmap(
            bitmap,
            Matrix().apply {
                postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
                postScale(box.width / bitmap.width, box.height / bitmap.height)
                postRotate(box.degrees)
                postTranslate(box.centerX, box.centerY)
            },
            paint
        )
    }
}

internal val Bitmap.aspectRatio get() = width.toFloat() / height

/** Decodes the picture the right way up. A big one gets smaller to stay within the limits. */
internal fun decodePicture(
    context: Context,
    uri: Uri,
    maxPixels: Int,
    maxSide: Int = Int.MAX_VALUE
): Bitmap {
    fun <T> read(block: (InputStream) -> T): T =
        (context.contentResolver.openInputStream(uri) ?: throw IOException("No data")).use(block)

    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    read { BitmapFactory.decodeStream(it, null, options) }
    if (options.outWidth <= 0 || options.outHeight <= 0) throw IOException("Not a picture")
    var sample = 1
    while (
        options.outWidth.toLong() / sample * (options.outHeight / sample) > maxPixels ||
        max(options.outWidth, options.outHeight) / sample > maxSide
    ) {
        sample *= 2
    }
    val bitmap = read {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: throw IOException("Not a picture")

    val orientation = runCatching {
        read { ExifInterface(it) }.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bitmap
    }
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        .also { if (it !== bitmap) bitmap.recycle() }
}

/** Removes the empty border, so that the frame around a sticker fits. */
internal fun decodeSticker(file: File): Bitmap? {
    val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
    val width = bitmap.width
    val row = IntArray(width)
    var left = width
    var right = -1
    var top = -1
    var bottom = -1
    for (y in 0 until bitmap.height) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        val first = row.indexOfFirst { it.isVisible }
        if (first < 0) continue
        if (top < 0) top = y
        bottom = y
        left = minOf(left, first)
        right = maxOf(right, row.indexOfLast { it.isVisible })
    }
    if (right < 0) return bitmap
    val cropped = Bitmap.createBitmap(bitmap, left, top, right - left + 1, bottom - top + 1)
    if (cropped !== bitmap) bitmap.recycle()
    return cropped
}

private val Int.isVisible get() = this ushr 24 > 8

private fun Bitmap.isTransparent(): Boolean {
    val row = IntArray(width)
    return (0 until height).any { y ->
        getPixels(row, 0, width, 0, y, width, 1)
        row.any { it ushr 24 != 0xFF }
    }
}
