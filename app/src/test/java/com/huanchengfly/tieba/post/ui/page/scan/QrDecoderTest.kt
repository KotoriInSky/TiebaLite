package com.huanchengfly.tieba.post.ui.page.scan

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrDecoderTest {
    private val text = "https://tieba.baidu.com/p/123?from=扫码"

    /** A picture of the camera, whose rows are longer than what is seen of them. */
    private fun picture(
        rowStride: Int = 704,
        width: Int = 640,
        height: Int = 480,
        isDark: Boolean = false,
        rotate: Boolean = false
    ): PlanarYUVLuminanceSource {
        val light = if (isDark) 30 else 220
        val dark = if (isDark) 220 else 30
        val data = ByteArray(rowStride * height) { light.toByte() }
        val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 0)
        val code = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
        for (y in 0 until code.height * 6) for (x in 0 until code.width * 6) {
            val isSet = if (rotate) code[y / 6, code.height - 1 - x / 6] else code[x / 6, y / 6]
            if (isSet) data[(y + 100) * rowStride + x + 180] = dark.toByte()
        }
        return PlanarYUVLuminanceSource(data, rowStride, height, 0, 0, width, height, false)
    }

    @Test
    fun `reads a code in a picture of the camera`() {
        assertEquals(text, decodeQrCode(picture()))
        assertEquals(text, decodeQrCode(picture(), binarizeAll = true))
    }

    @Test
    fun `the camera may be turned`() {
        assertEquals(text, decodeQrCode(picture(rotate = true)))
    }

    @Test
    fun `reads light codes on dark ground`() {
        assertEquals(text, decodeQrCode(picture(isDark = true).invert()))
    }

    @Test
    fun `a picture without a code has no result`() {
        val data = ByteArray(640 * 480) { (it % 251).toByte() }
        assertNull(decodeQrCode(PlanarYUVLuminanceSource(data, 640, 480, 0, 0, 640, 480, false)))
    }

    @Test
    fun `large pictures are read smaller`() {
        assertEquals(1, sampleSize(1000, 1000))
        assertEquals(2, sampleSize(1001, 1000))
        assertEquals(8, sampleSize(8000, 1000))
        assertEquals(4, sampleSize(8000, 2500))
    }
}
