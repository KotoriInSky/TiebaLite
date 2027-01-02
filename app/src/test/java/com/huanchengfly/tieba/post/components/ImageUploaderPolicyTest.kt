package com.huanchengfly.tieba.post.components

import android.media.ExifInterface
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.FailureResponseInterceptor
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.SubmitFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toMediaUploadFailure
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response as OkHttpResponse
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class ImageUploaderPolicyTest {

    @Test
    fun `canUploadRawFile rejects HEIC and AVIF even when origin under limit`() {
        val maxOrigin = ImageUploader.ORIGIN_IMAGE_MAX_SIZE.toLong()
        assertFalse(ImageUploader.canUploadRawFile(true, 2_000_000L, maxOrigin, "image/heic"))
        assertFalse(ImageUploader.canUploadRawFile(true, 2_000_000L, maxOrigin, "image/heif"))
        assertFalse(ImageUploader.canUploadRawFile(true, 2_000_000L, maxOrigin, "image/avif"))
        assertFalse(ImageUploader.canUploadRawFile(true, 2_000_000L, maxOrigin, null))
    }

    @Test
    fun `canUploadRawFile allows clean origin formats and rejects EXIF rotation or complex metadata`() {
        val maxOrigin = ImageUploader.ORIGIN_IMAGE_MAX_SIZE.toLong()
        assertTrue(ImageUploader.canUploadRawFile(true, 8_000_000L, maxOrigin, "image/jpeg"))
        assertTrue(ImageUploader.canUploadRawFile(true, 4_000_000L, maxOrigin, "image/PNG"))
        assertTrue(ImageUploader.canUploadRawFile(true, 4_000_000L, maxOrigin, "image/webp"))
        // Animated WebP/GIF stay raw even when non-origin within limit
        assertTrue(ImageUploader.canUploadRawFile(false, 4_000_000L, maxOrigin, "image/webp"))
        assertFalse(ImageUploader.canUploadRawFile(true, maxOrigin + 1, maxOrigin, "image/jpeg"))
        assertFalse(ImageUploader.canUploadRawFile(false, 2_000_000L, maxOrigin, "image/jpeg"))
        // EXIF-rotated phone photos must be rotated & re-encoded (official ce7.g behavior)
        assertFalse(
            ImageUploader.canUploadRawFile(
                isOriginImage = true,
                fileLength = 3_000_000L,
                maxSize = maxOrigin,
                mimeType = "image/jpeg",
                orientation = ExifInterface.ORIENTATION_ROTATE_90,
            )
        )
        // MotionPhoto / UltraHDR XMP photos must be re-encoded to clean JPEG
        assertFalse(
            ImageUploader.canUploadRawFile(
                isOriginImage = true,
                fileLength = 3_000_000L,
                maxSize = maxOrigin,
                mimeType = "image/jpeg",
                hasComplexMetadata = true,
            )
        )
    }

    @Test
    fun `hasComplexJpegMetadata detects MotionPhoto and UltraHDR GainMap markers`() {
        val motionHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            "GCamera:MotionPhoto=\"1\"".toByteArray(Charsets.ISO_8859_1)
        val ultraHdrHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            "xmlns:hdrgm=\"http://ns.adobe.com/hdr-gain-map/1.0/\"".toByteArray(Charsets.ISO_8859_1)
        val normalJpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            "Exif\u0000\u0000Xiaomi".toByteArray(Charsets.ISO_8859_1)

        assertTrue(ImageUploader.hasComplexJpegMetadata(motionHeader))
        assertTrue(ImageUploader.hasComplexJpegMetadata(ultraHdrHeader))
        assertFalse(ImageUploader.hasComplexJpegMetadata(normalJpegHeader))
    }

    @Test
    fun `selectInitialQuality follows official origin size tiers`() {
        val limit = ImageUploader.ORIGIN_IMAGE_MAX_SIZE.toLong()
        assertEquals(95, ImageUploader.selectInitialQuality(5_000_000L, limit, isOriginImage = true))
        assertEquals(95, ImageUploader.selectInitialQuality(12_000_000L, limit, isOriginImage = true))
        assertEquals(90, ImageUploader.selectInitialQuality(16_000_000L, limit, isOriginImage = true))
        assertEquals(85, ImageUploader.selectInitialQuality(22_000_000L, limit, isOriginImage = true))
        assertEquals(80, ImageUploader.selectInitialQuality(35_000_000L, limit, isOriginImage = true))
    }

    @Test
    fun `decideChunkAction handles official retry codes and 2230211 JPEG fallback`() {
        val dataErr = UploadPictureResultBean("2230211", "data error", chunkNo = "1")
        assertEquals(
            ImageUploader.ChunkRetryAction.ReencodeToJpegAndRestart,
            ImageUploader.decideChunkAction(dataErr, 0, 2, tryCount = 0, canReencodeToJpeg = true)
        )
        assertTrue(
            ImageUploader.decideChunkAction(dataErr, 0, 2, tryCount = 0, canReencodeToJpeg = false)
                is ImageUploader.ChunkRetryAction.Fail
        )

        val chunkNoErr = UploadPictureResultBean("2230203", "chunk mismatch", chunkNo = "1")
        assertEquals(
            ImageUploader.ChunkRetryAction.RetryChunk(0),
            ImageUploader.decideChunkAction(chunkNoErr, 1, 3, tryCount = 0, canReencodeToJpeg = false)
        )
        // Same chunkNo as current should fail instead of dead-looping
        assertTrue(
            ImageUploader.decideChunkAction(chunkNoErr, 0, 3, tryCount = 0, canReencodeToJpeg = false)
                is ImageUploader.ChunkRetryAction.Fail
        )

        val netErr = UploadPictureResultBean("110003", "net error", chunkNo = "2")
        assertEquals(
            ImageUploader.ChunkRetryAction.RetryChunk(1),
            ImageUploader.decideChunkAction(netErr, 1, 3, tryCount = 2, canReencodeToJpeg = false)
        )
        assertTrue(
            ImageUploader.decideChunkAction(netErr, 1, 3, tryCount = 3, canReencodeToJpeg = false)
                is ImageUploader.ChunkRetryAction.Fail
        )
    }

    @Test
    fun `adjustDimensionsForExif swaps width and height for portrait rotations`() {
        assertEquals(
            3024 to 4032,
            ImageUploader.adjustDimensionsForExif(4032, 3024, ExifInterface.ORIENTATION_ROTATE_90)
        )
        assertEquals(
            3024 to 4032,
            ImageUploader.adjustDimensionsForExif(4032, 3024, ExifInterface.ORIENTATION_ROTATE_270)
        )
        assertEquals(
            4032 to 3024,
            ImageUploader.adjustDimensionsForExif(4032, 3024, ExifInterface.ORIENTATION_ROTATE_180)
        )
        assertEquals(
            4032 to 3024,
            ImageUploader.adjustDimensionsForExif(4032, 3024, ExifInterface.ORIENTATION_NORMAL)
        )
    }

    @Test
    fun `extractServerFailure and buildMissingResultException preserve server error details`() {
        val failedBean = UploadPictureResultBean(
            errorCode = "220034",
            errorMsg = "图片格式不支持",
            chunkNo = "1",
        )
        val failure = ImageUploader.extractServerFailure(failedBean)
        assertNotNull(failure)
        assertEquals(220034, failure?.code)
        assertEquals("图片格式不支持", failure?.message)

        val missingPicBean = UploadPictureResultBean(
            errorCode = "0",
            errorMsg = "服务端处理超时",
            chunkNo = "3",
        )
        assertNull(ImageUploader.extractServerFailure(missingPicBean))
        val missingEx = ImageUploader.buildMissingResultException(missingPicBean)
        assertEquals(-1, missingEx.code)
        assertEquals("服务端处理超时", missingEx.message)
    }

    @Test
    fun `toMediaUploadFailure omits duplicate code for HttpException`() {
        val httpError = HttpException(Response.error<Any>(502, "bad gateway".toResponseBody(null)))
        val wrapped = UploadPictureFailedException(502, "服务器返回异常（HTTP 502）", httpError)
        val failure = wrapped.toMediaUploadFailure(imageNumber = 1) as SubmitFailure.UploadFailed
        assertNull(failure.code)
        assertEquals("服务器返回异常（HTTP 502）", failure.message)
    }

    @Test
    fun `FailureResponseInterceptor passes through uploadPicture errors and rejects other endpoints`() {
        val errorJson = """{"error_code":"2230203","error_msg":"chunk error","chunkNo":"1"}"""
        val client = OkHttpClient.Builder()
            .addInterceptor(FailureResponseInterceptor)
            .addInterceptor { chain ->
                OkHttpResponse.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(errorJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val uploadRequest = Request.Builder()
            .url("https://c.tieba.baidu.com/c/s/uploadPicture")
            .build()
        val uploadResponse = client.newCall(uploadRequest).execute()
        assertEquals(200, uploadResponse.code)
        assertEquals(errorJson, uploadResponse.body?.string())

        val otherRequest = Request.Builder()
            .url("https://c.tieba.baidu.com/c/s/login")
            .build()
        assertThrows(TiebaApiException::class.java) {
            client.newCall(otherRequest).execute()
        }
    }

    @Test
    fun `UploadPictureResultBean decodes error payloads with missing chunkNo or numeric error_code`() {
        val json = Json {
            isLenient = true
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
        val decoded = json.decodeFromString<UploadPictureResultBean>(
            """{"error_code":2230211,"error_msg":""}"""
        )
        assertEquals("2230211", decoded.errorCode)
        assertEquals("", decoded.errorMsg)
        assertEquals("", decoded.chunkNo)

        val failure = ImageUploader.extractServerFailure(decoded)
        assertNotNull(failure)
        assertEquals(ImageUploader.ERROR_CHUNK_DATA, failure?.code)
        assertEquals(
            ImageUploader.fallbackMessageForCode(ImageUploader.ERROR_CHUNK_DATA),
            failure?.message
        )
    }

    @Test
    fun `decideChunkAction restarts from chunk 0 when 2230203 reports chunkNo 0 on later chunk`() {
        val chunkZeroErr = UploadPictureResultBean("2230203", "chunk mismatch", chunkNo = "0")
        assertEquals(
            ImageUploader.ChunkRetryAction.RetryChunk(0),
            ImageUploader.decideChunkAction(chunkZeroErr, 2, 4, tryCount = 0, canReencodeToJpeg = false)
        )
        assertTrue(
            ImageUploader.decideChunkAction(chunkZeroErr, 0, 4, tryCount = 0, canReencodeToJpeg = false)
                is ImageUploader.ChunkRetryAction.Fail
        )
    }

    @Test
    fun `toMediaUploadFailure maps 110001 UploadPictureFailedException to NotLoggedIn`() {
        val notLoggedIn = UploadPictureFailedException(110001, "登录状态已失效，请重新登录")
        val failure = notLoggedIn.toMediaUploadFailure(imageNumber = 1)
        assertTrue(failure is SubmitFailure.NotLoggedIn)
        assertEquals(110001, (failure as SubmitFailure.NotLoggedIn).code)
    }
}
