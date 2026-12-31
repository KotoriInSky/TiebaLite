package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

/** A private copy of a picked image that is ready for ImageUploader. Delete [file] after use. */
class PostImageFile private constructor(
    val file: File,
    val uploadAsOrigin: Boolean
) {
    companion object {
        private const val MAX_ROTATE_SIDE = 4096
        private const val MAX_SQUARE_SIDE = 900

        /**
         * Copies the image, as the photo picker does not promise a readable file path.
         * Animated pictures keep their original data, as compressing them leaves one frame.
         */
        fun create(context: Context, uri: Uri, originImage: Boolean): PostImageFile {
            val file = File.createTempFile("post", ".img", context.cacheDir)
            try {
                val input = try {
                    context.contentResolver.openInputStream(uri)
                } catch (e: SecurityException) {
                    throw IOException("没有权限读取该图片，请重新选择", e)
                } catch (e: java.io.FileNotFoundException) {
                    throw IOException("无法读取图片，文件可能已被移动或删除", e)
                } ?: throw IOException("无法读取图片")
                input.use { source -> file.outputStream().use { source.copyTo(it) } }
                val uploadAsOrigin = originImage || isGif(file)
                return PostImageFile(file, uploadAsOrigin)
            } catch (e: Throwable) {
                file.delete()
                throw e
            }
        }

        /** Makes a square picture from the middle of the image, as rating items have. */
        fun createSquare(context: Context, uri: Uri): PostImageFile {
            val image = create(context, uri, originImage = false)
            try {
                applyRotation(image.file)
                val bitmap = decode(image.file, MAX_SQUARE_SIDE * 2)
                    ?: throw IOException("无法读取图片")
                val sourceSide = min(bitmap.width, bitmap.height)
                val side = min(sourceSide, MAX_SQUARE_SIDE)
                val scale = side.toFloat() / sourceSide
                val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
                val matrix = Matrix().apply {
                    postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
                    postScale(scale, scale)
                    postTranslate(side / 2f, side / 2f)
                }
                Canvas(square).apply {
                    // JPEG has no transparency
                    drawColor(Color.WHITE)
                    drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
                }
                image.file.outputStream()
                    .use { square.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                return PostImageFile(image.file, uploadAsOrigin = false)
            } catch (e: Throwable) {
                image.file.delete()
                throw e
            }
        }

        /** Decodes the image with its longer side at most [maxSide] pixels. */
        private fun decode(file: File, maxSide: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = 1
                while (max(bounds.outWidth, bounds.outHeight) / inSampleSize > maxSide) {
                    inSampleSize *= 2
                }
            }
            return BitmapFactory.decodeFile(file.path, options)
        }

        private fun isGif(file: File): Boolean = file.inputStream().use(::isGif)

        /** Reads the start of a picture. */
        fun isGif(input: InputStream): Boolean {
            val header = ByteArray(3)
            return input.read(header) == header.size &&
                    String(header, Charsets.US_ASCII) == "GIF"
        }

        /** Compressing drops the EXIF data, so a photo that relies on it would end up sideways. */
        private fun applyRotation(file: File) {
            val orientation = runCatching {
                ExifInterface(file.path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val matrix = exifTransformMatrix(orientation) ?: return
            val bitmap = decode(file, MAX_ROTATE_SIDE) ?: return
            val rotated = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height,
                matrix, true
            )
            try {
                file.outputStream().use { rotated.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            } finally {
                if (rotated !== bitmap) {
                    rotated.recycle()
                }
                bitmap.recycle()
            }
        }

        internal fun exifTransformMatrix(orientation: Int): Matrix? = when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { postRotate(180f) }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { postScale(1f, -1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply {
                postRotate(90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { postRotate(90f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply {
                postRotate(270f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { postRotate(270f) }
            else -> null
        }

        internal fun isExifRotated90Or270(orientation: Int): Boolean = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE -> true
            else -> false
        }
    }
}
