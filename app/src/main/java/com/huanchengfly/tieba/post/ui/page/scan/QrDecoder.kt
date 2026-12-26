package com.huanchengfly.tieba.post.ui.page.scan

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlin.math.max

private val HINTS = mapOf(DecodeHintType.TRY_HARDER to true)

/** Null if there is no readable code. */
internal fun decodeQrCode(source: LuminanceSource, binarizeAll: Boolean = false): String? {
    val binarizer = if (binarizeAll) GlobalHistogramBinarizer(source) else HybridBinarizer(source)
    return try {
        QRCodeReader().decode(BinaryBitmap(binarizer), HINTS).text?.takeIf { it.isNotBlank() }
    } catch (e: ReaderException) {
        null
    }
}

/** Reads the pictures of the camera. Only for a single thread. */
internal class CameraQrDecoder {
    private var data = ByteArray(0)
    private var isInverted = false

    fun decode(image: ImageProxy): String? {
        // The first plane is the brightness
        val plane = image.planes[0]
        val buffer = plane.buffer.apply { rewind() }
        val size = plane.rowStride * image.height
        if (data.size != size) data = ByteArray(size)
        buffer.get(data, 0, minOf(buffer.remaining(), size))
        val source = PlanarYUVLuminanceSource(
            data, plane.rowStride, image.height, 0, 0, image.width, image.height, false
        )
        // Light codes on dark ground take turns with the usual ones, to keep up with the camera
        isInverted = !isInverted
        return decodeQrCode(if (isInverted) source.invert() else source)
    }
}

/** Null if the picture has no readable code. Not for the main thread. */
internal fun decodeQrCode(context: Context, uri: Uri): String? {
    fun <T> open(read: (java.io.InputStream) -> T) =
        context.contentResolver.openInputStream(uri)?.use(read)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open { BitmapFactory.decodeStream(it, null, bounds) }
    val longest = max(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) return null
    // A code is easier to find in a smaller picture, but a small code only in a large one
    return listOf(1000, 2500).map { sampleSize(longest, it) }.distinct().firstNotNullOfOrNull {
        val options = BitmapFactory.Options().apply { inSampleSize = it }
        val bitmap = open { input -> BitmapFactory.decodeStream(input, null, options) }
            ?: return@firstNotNullOfOrNull null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        bitmap.recycle()
        decodeQrCode(source) ?: decodeQrCode(source, binarizeAll = true)
        ?: decodeQrCode(source.invert())
    }
}

/** The power of two that brings [longest] below [limit]. */
internal fun sampleSize(longest: Int, limit: Int): Int {
    var size = 1
    while (longest / size > limit) size *= 2
    return size
}
