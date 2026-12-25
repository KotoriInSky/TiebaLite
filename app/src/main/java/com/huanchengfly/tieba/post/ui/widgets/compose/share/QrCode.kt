package com.huanchengfly.tieba.post.ui.widgets.compose.share

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.floor

/** One entry per module, without a margin. */
internal fun encodeQrCode(text: String): BitMatrix = QRCodeWriter().encode(
    text,
    BarcodeFormat.QR_CODE,
    0,
    0,
    mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 0
    )
)

/** Needs some free room of a light color around it. */
@Composable
internal fun QrCode(text: String, color: Color, modifier: Modifier = Modifier) {
    val code = remember(text) { encodeQrCode(text) }
    Canvas(modifier = modifier) {
        // Whole pixels, or there would be fine lines between the modules
        val module = floor(size.minDimension / code.width).coerceAtLeast(1f)
        val left = floor((size.width - module * code.width) / 2)
        val top = floor((size.height - module * code.height) / 2)
        for (y in 0 until code.height) {
            for (x in 0 until code.width) {
                if (code[x, y]) {
                    drawRect(color, Offset(left + x * module, top + y * module), Size(module, module))
                }
            }
        }
    }
}
