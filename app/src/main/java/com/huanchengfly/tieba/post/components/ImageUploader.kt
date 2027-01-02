package com.huanchengfly.tieba.post.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.BOUNDARY
import com.huanchengfly.tieba.post.api.booleanToString
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.api.retrofit.body.MyMultipartBody
import com.huanchengfly.tieba.post.api.retrofit.body.buildMultipartBody
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaException
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorCode
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.PostSubmissionError
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.MD5Util
import com.huanchengfly.tieba.post.utils.PostImageFile
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.withContext
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class ImageUploader(
    private val forumName: String,
    private val chunkSize: Int = DEFAULT_CHUNK_SIZE,
    private val groupId: String = "1",
    /** Null for what the user has chosen in the settings */
    private val watermarkType: String? = null,
) {
    internal sealed interface ChunkRetryAction {
        data object Proceed : ChunkRetryAction
        data class RetryChunk(val nextChunkIndex: Int) : ChunkRetryAction
        data object ReencodeToJpegAndRestart : ChunkRetryAction
        data class Fail(val exception: UploadPictureFailedException) : ChunkRetryAction
    }

    companion object {
        const val DEFAULT_CHUNK_SIZE = 512000

        const val IMAGE_MAX_SIZE = 5242880
        const val ORIGIN_IMAGE_MAX_SIZE = 10485760

        const val PIC_WATER_TYPE_NO = "0"
        const val PIC_WATER_TYPE_USER_NAME = "1"
        const val PIC_WATER_TYPE_FORUM_NAME = "2"

        /** What the official app sends with pictures in private messages */
        const val PIC_WATER_TYPE_NOT_SHOWN = "3"

        // Server chunk error codes from official Tieba 23.0.1.0 (ImageUploadResult)
        internal const val ERROR_CHUNK_DATA = 2230211
        internal const val ERROR_CHUNK_NO = 2230203
        internal const val ERROR_CHUNK_FILE = 2230204
        internal const val ERROR_CHUNK_NET = 110003
        internal const val MAX_CHUNK_RETRY = 3
        private const val CHUNK_RETRY_BACKOFF_MS = 300L

        private const val MIN_ORIGIN_JPEG_QUALITY = 55
        private const val MIN_STANDARD_JPEG_QUALITY = 50
        private const val JPEG_QUALITY_STEP = 5
        private const val MIN_DOWNSCALE_SHORT_SIDE = 320
        private const val MAX_DOWNSCALE_ROUNDS = 5
        private const val DOWNSCALE_FACTOR = 0.8f
        private const val METADATA_INSPECT_BYTES = 128 * 1024

        private val DECODE_SAMPLE_FALLBACKS = intArrayOf(1, 2, 4, 8)
        private val DOWNSCALE_JPEG_QUALITIES = intArrayOf(82, 72, 62)

        private val SERVER_COMPATIBLE_MIME_TYPES = setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/gif",
            "image/webp",
        )

        private val COMPLEX_JPEG_XMP_MARKERS = listOf(
            "MotionPhoto",
            "MicroVideo",
            "hdrgm:Version",
            "hdr-gain-map",
            "GainMap",
        )

        internal fun isServerCompatibleRawMime(mimeType: String?): Boolean =
            mimeType?.lowercase(Locale.US) in SERVER_COMPATIBLE_MIME_TYPES

        internal fun hasExifTransform(orientation: Int): Boolean = when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_FLIP_VERTICAL,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270 -> true
            else -> false
        }

        internal fun hasComplexJpegMetadata(headerBytes: ByteArray): Boolean {
            if (headerBytes.size < 2 ||
                headerBytes[0] != 0xFF.toByte() ||
                headerBytes[1] != 0xD8.toByte()
            ) {
                return false
            }
            val ascii = String(headerBytes, Charsets.ISO_8859_1)
            return COMPLEX_JPEG_XMP_MARKERS.any { ascii.contains(it) }
        }

        private fun hasComplexJpegMetadata(file: File, mimeType: String?): Boolean {
            val normalized = mimeType?.lowercase(Locale.US)
            if (normalized != "image/jpeg" && normalized != "image/jpg") return false
            val toRead = min(file.length(), METADATA_INSPECT_BYTES.toLong()).toInt()
            if (toRead <= 0) return false
            val buffer = ByteArray(toRead)
            val read = runCatching {
                file.inputStream().use { it.read(buffer) }
            }.getOrDefault(0)
            if (read <= 0) return false
            return hasComplexJpegMetadata(if (read == buffer.size) buffer else buffer.copyOf(read))
        }

        internal fun canUploadRawFile(
            isOriginImage: Boolean,
            fileLength: Long,
            maxSize: Long,
            mimeType: String?,
            orientation: Int = ExifInterface.ORIENTATION_NORMAL,
            hasComplexMetadata: Boolean = false,
        ): Boolean {
            if (fileLength !in 1..maxSize) return false
            val normalized = mimeType?.lowercase(Locale.US)
            // Keep animated GIF/WebP intact (matching official ce7.m)
            if (normalized == "image/gif" || normalized == "image/webp") {
                return true
            }
            return isOriginImage &&
                isServerCompatibleRawMime(normalized) &&
                !hasExifTransform(orientation) &&
                !hasComplexMetadata
        }

        internal fun selectInitialQuality(
            fileLength: Long,
            maxSize: Long,
            isOriginImage: Boolean,
        ): Int {
            if (isOriginImage) {
                return when {
                    fileLength >= maxSize * 3 -> 80
                    fileLength >= maxSize * 2 -> 85
                    fileLength >= (maxSize * 3) / 2 -> 90
                    else -> 95
                }
            }
            return when {
                fileLength >= maxSize * 3 -> 75
                fileLength >= maxSize * 2 -> 80
                else -> 88
            }
        }

        internal fun adjustDimensionsForExif(
            width: Int,
            height: Int,
            orientation: Int,
        ): Pair<Int, Int> = if (PostImageFile.isExifRotated90Or270(orientation)) {
            height to width
        } else {
            width to height
        }

        internal fun fallbackMessageForCode(code: Int): String = when {
            PostSubmissionError.isNotLoggedInCode(code) -> "登录状态已失效，请重新登录"
            code == ERROR_CHUNK_DATA -> "图片数据或格式异常，请更换图片或关闭原图后重试"
            code == ERROR_CHUNK_NO -> "图片分片校验失败，请重试"
            code == ERROR_CHUNK_FILE -> "图片分片上传异常，请重试"
            code == ERROR_CHUNK_NET -> "服务器网络繁忙，请稍后重试"
            else -> "上传图片失败"
        }

        private fun isGenericUploadErrorText(text: String): Boolean {
            if (text.isBlank()) return true
            val lower = text.lowercase(Locale.US)
            return lower == "unknown error" ||
                lower == "system error" ||
                lower == "error" ||
                lower == "fail" ||
                lower == "failed"
        }

        internal fun extractServerFailure(result: UploadPictureResultBean): UploadPictureFailedException? {
            val code = result.errorCode.trim().toIntOrNull()
            val message = result.errorMsg.trim()
            if (code != null && code != 0) {
                return UploadPictureFailedException(
                    code = code,
                    message = if (isGenericUploadErrorText(message)) {
                        fallbackMessageForCode(code)
                    } else {
                        message
                    },
                )
            }
            return null
        }

        internal fun decideChunkAction(
            result: UploadPictureResultBean,
            currentChunkIndex: Int,
            totalChunks: Int,
            tryCount: Int,
            canReencodeToJpeg: Boolean,
        ): ChunkRetryAction {
            val failure = extractServerFailure(result) ?: return ChunkRetryAction.Proceed
            if (failure.code == ERROR_CHUNK_DATA && canReencodeToJpeg) {
                return ChunkRetryAction.ReencodeToJpegAndRestart
            }
            if (tryCount < MAX_CHUNK_RETRY) {
                when (failure.code) {
                    ERROR_CHUNK_NO -> {
                        val expectedChunkNo = result.chunkNo.trim().toIntOrNull()
                        if (expectedChunkNo == 0 && currentChunkIndex > 0) {
                            return ChunkRetryAction.RetryChunk(0)
                        }
                        if (expectedChunkNo != null &&
                            expectedChunkNo in 1..totalChunks &&
                            expectedChunkNo - 1 != currentChunkIndex
                        ) {
                            return ChunkRetryAction.RetryChunk(expectedChunkNo - 1)
                        }
                    }

                    ERROR_CHUNK_FILE,
                    ERROR_CHUNK_NET -> return ChunkRetryAction.RetryChunk(currentChunkIndex)
                }
            }
            return ChunkRetryAction.Fail(failure)
        }

        internal fun buildMissingResultException(
            result: UploadPictureResultBean,
        ): UploadPictureFailedException {
            val code = result.errorCode.trim().toIntOrNull()?.takeIf { it != 0 } ?: -1
            val message = result.errorMsg.trim().ifEmpty { "上传图片失败" }
            return UploadPictureFailedException(code = code, message = message)
        }

        private fun decodeBitmapOomSafe(filePath: String): Bitmap? {
            for (sample in DECODE_SAMPLE_FALLBACKS) {
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                }
                val bitmap = try {
                    BitmapFactory.decodeFile(filePath, options)
                } catch (_: OutOfMemoryError) {
                    System.gc()
                    null
                }
                if (bitmap != null && !bitmap.isRecycled) {
                    return bitmap
                }
            }
            return null
        }
    }

    private data class PreparedUploadImage(
        val file: File,
        val width: Int,
        val height: Int,
        val fileLength: Long,
        val saveOrigin: Boolean,
        val isCleanJpeg: Boolean,
        val isGif: Boolean,
        val maxSize: Long,
    )

    fun uploadImages(
        filePaths: List<String>,
        isOriginImage: Boolean = false,
    ): Flow<List<UploadPictureResultBean>> {
        return filePaths.asFlow()
            .map { filePath ->
                uploadSinglePicture(filePath, isOriginImage)
            }
            .runningFold<UploadPictureResultBean, MutableList<UploadPictureResultBean>>(initial = mutableListOf()) { list, result ->
                list.add(result)
                list
            }
            .filter { it.size == filePaths.size }
    }

    private suspend fun prepareImage(
        filePath: String,
        isOriginImage: Boolean,
    ): PreparedUploadImage = withContext(Dispatchers.IO) {
        val originFile = File(filePath)
        val originLength = originFile.length()
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(filePath, bounds)
        val rawWidth = bounds.outWidth
        val rawHeight = bounds.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) {
            throw UploadPictureFailedException(message = "图片已损坏或格式不受支持")
        }

        val mimeType = bounds.outMimeType?.lowercase(Locale.US)
        val isGif = mimeType == "image/gif" || originFile.inputStream().use(PostImageFile::isGif)
        val maxSize = if (isOriginImage || isGif) {
            ORIGIN_IMAGE_MAX_SIZE.toLong()
        } else {
            IMAGE_MAX_SIZE.toLong()
        }
        val maxSizeMb = maxSize / (1024 * 1024)

        if (isGif) {
            if (originLength > maxSize) {
                throw UploadPictureFailedException(message = "动图大小超过限制（最大 ${maxSizeMb}MB）")
            }
            val tempFile = File.createTempFile("temp", ".tmp")
            try {
                originFile.copyTo(tempFile, overwrite = true)
                return@withContext PreparedUploadImage(
                    file = tempFile,
                    width = rawWidth,
                    height = rawHeight,
                    fileLength = tempFile.length(),
                    saveOrigin = true,
                    isCleanJpeg = false,
                    isGif = true,
                    maxSize = maxSize,
                )
            } catch (e: Throwable) {
                tempFile.delete()
                throw e
            }
        }

        val orientation = runCatching {
            ExifInterface(filePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val complexMetadata = hasComplexJpegMetadata(originFile, mimeType)

        val tempFile = File.createTempFile("temp", ".tmp")
        try {
            if (canUploadRawFile(isOriginImage, originLength, maxSize, mimeType, orientation, complexMetadata)) {
                originFile.copyTo(tempFile, overwrite = true)
                val (displayWidth, displayHeight) = adjustDimensionsForExif(
                    rawWidth,
                    rawHeight,
                    orientation
                )
                return@withContext PreparedUploadImage(
                    file = tempFile,
                    width = displayWidth,
                    height = displayHeight,
                    fileLength = tempFile.length(),
                    saveOrigin = isOriginImage || mimeType == "image/webp",
                    isCleanJpeg = false,
                    isGif = false,
                    maxSize = maxSize,
                )
            }

            encodeToCleanJpeg(
                sourceFile = originFile,
                tempFile = tempFile,
                rawWidth = rawWidth,
                rawHeight = rawHeight,
                originLength = originLength,
                mimeType = mimeType,
                orientation = orientation,
                hasComplexMetadata = complexMetadata,
                isOriginImage = isOriginImage,
                maxSize = maxSize,
                allowRawFallbackIfSmaller = !isOriginImage,
            )
        } catch (e: Throwable) {
            tempFile.delete()
            throw e
        }
    }

    private fun encodeToCleanJpeg(
        sourceFile: File,
        tempFile: File,
        rawWidth: Int,
        rawHeight: Int,
        originLength: Long,
        mimeType: String?,
        orientation: Int,
        hasComplexMetadata: Boolean,
        isOriginImage: Boolean,
        maxSize: Long,
        allowRawFallbackIfSmaller: Boolean,
    ): PreparedUploadImage {
        val maxSizeMb = maxSize / (1024 * 1024)
        // Decode at full resolution first (matching official ce7.k) and only downsample on OOM.
        val decoded = decodeBitmapOomSafe(sourceFile.path)
            ?: throw UploadPictureFailedException(message = "无法解码图片，请尝试更换图片")

        val oriented = PostImageFile.exifTransformMatrix(orientation)?.let { matrix ->
            try {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } finally {
                decoded.recycle()
            }
        } ?: decoded

        var currentBitmap = oriented
        try {
            val startQuality = selectInitialQuality(originLength, maxSize, isOriginImage)
            val minQuality = if (isOriginImage) MIN_ORIGIN_JPEG_QUALITY else MIN_STANDARD_JPEG_QUALITY
            var quality = startQuality
            var bestBytes: ByteArray? = null
            var isFirstPass = true

            while (quality >= minQuality) {
                val compressed = ImageUtil.compressImage(currentBitmap, quality = quality)
                bestBytes = compressed
                // Do not inflate an already-clean non-origin photo that needs no rotation
                if (
                    isFirstPass &&
                    allowRawFallbackIfSmaller &&
                    originLength in 1..maxSize &&
                    isServerCompatibleRawMime(mimeType) &&
                    !hasExifTransform(orientation) &&
                    !hasComplexMetadata &&
                    compressed.size > originLength
                ) {
                    sourceFile.copyTo(tempFile, overwrite = true)
                    return PreparedUploadImage(
                        file = tempFile,
                        width = rawWidth,
                        height = rawHeight,
                        fileLength = tempFile.length(),
                        saveOrigin = false,
                        isCleanJpeg = false,
                        isGif = false,
                        maxSize = maxSize,
                    )
                }
                isFirstPass = false
                if (compressed.size <= maxSize) {
                    break
                }
                quality -= JPEG_QUALITY_STEP
            }

            // Only downscale if quality compression alone still exceeds the server byte limit
            var round = 0
            while ((bestBytes?.size ?: Int.MAX_VALUE) > maxSize && round < MAX_DOWNSCALE_ROUNDS) {
                val shortSide = min(currentBitmap.width, currentBitmap.height)
                if (shortSide < MIN_DOWNSCALE_SHORT_SIDE) break
                val nextWidth = max(1, (currentBitmap.width * DOWNSCALE_FACTOR).roundToInt())
                val nextHeight = max(1, (currentBitmap.height * DOWNSCALE_FACTOR).roundToInt())
                val scaled = Bitmap.createScaledBitmap(currentBitmap, nextWidth, nextHeight, true)
                if (scaled !== currentBitmap) {
                    currentBitmap.recycle()
                    currentBitmap = scaled
                }
                for (downscaleQuality in DOWNSCALE_JPEG_QUALITIES) {
                    val compressed = ImageUtil.compressImage(currentBitmap, quality = downscaleQuality)
                    bestBytes = compressed
                    if (compressed.size <= maxSize) {
                        break
                    }
                }
                round++
            }

            val finalBytes = bestBytes
                ?: throw UploadPictureFailedException(message = "无法解码图片，请尝试更换图片")
            if (finalBytes.size > maxSize) {
                throw UploadPictureFailedException(message = "图片大小超过限制（最大 ${maxSizeMb}MB）")
            }

            tempFile.writeBytes(finalBytes)
            return PreparedUploadImage(
                file = tempFile,
                width = currentBitmap.width,
                height = currentBitmap.height,
                fileLength = tempFile.length(),
                saveOrigin = isOriginImage,
                isCleanJpeg = true,
                isGif = false,
                maxSize = maxSize,
            )
        } finally {
            if (!currentBitmap.isRecycled) {
                currentBitmap.recycle()
            }
        }
    }

    private suspend fun reencodePreparedToCleanJpeg(
        current: PreparedUploadImage,
    ): PreparedUploadImage = withContext(Dispatchers.IO) {
        val nextTemp = File.createTempFile("temp", ".tmp")
        try {
            encodeToCleanJpeg(
                sourceFile = current.file,
                tempFile = nextTemp,
                rawWidth = current.width,
                rawHeight = current.height,
                originLength = current.fileLength,
                mimeType = "image/jpeg",
                orientation = ExifInterface.ORIENTATION_NORMAL,
                hasComplexMetadata = true,
                isOriginImage = current.saveOrigin,
                maxSize = current.maxSize,
                allowRawFallbackIfSmaller = false,
            )
        } catch (e: Throwable) {
            nextTemp.delete()
            throw e
        }
    }

    suspend fun uploadSinglePicture(
        filePath: String,
        isOriginImage: Boolean = false,
    ): UploadPictureResultBean {
        var prepared = prepareImage(filePath, isOriginImage)
        try {
            val picWatermarkType = watermarkType
                ?: App.INSTANCE.appPreferences.picWatermarkType
                ?: PIC_WATER_TYPE_FORUM_NAME
            val userName = AccountUtil.getLoginInfo()?.name.orEmpty()

            var reencodeFallbackUsed = prepared.isCleanJpeg || prepared.isGif
            var fileMd5 = withContext(Dispatchers.IO) { MD5Util.toMd5(prepared.file) }
            var totalChunkNum = calculateChunkCount(prepared.fileLength, chunkSize)
            var chunkIndex = 0
            var tryCount = 0
            var lastResult: UploadPictureResultBean? = null

            while (chunkIndex < totalChunkNum) {
                val isFinish = chunkIndex == totalChunkNum - 1
                val curChunkSize = calculateCurrentChunkSize(
                    fileLength = prepared.fileLength,
                    chunkSize = chunkSize,
                    chunkIndex = chunkIndex,
                    totalChunkNum = totalChunkNum,
                )
                val chunkBytes = ByteArray(curChunkSize)
                withContext(Dispatchers.IO) {
                    RandomAccessFile(prepared.file, "r").use {
                        it.seek(chunkIndex * chunkSize.toLong())
                        it.readFully(chunkBytes)
                    }
                }
                val body = buildMultipartBody(BOUNDARY) {
                    setType(MyMultipartBody.FORM)
                    addFormDataPart("alt", "json")
                    addFormDataPart("chunkNo", "${chunkIndex + 1}")
                    if (forumName.isNotEmpty()) addFormDataPart("forum_name", forumName)
                    addFormDataPart("groupId", groupId)
                    addFormDataPart("height", "${prepared.height}")
                    addFormDataPart("isFinish", isFinish.booleanToString())
                    addFormDataPart("is_bjh", "0")
                    addFormDataPart("pic_water_type", picWatermarkType)
                    addFormDataPart("resourceId", "$fileMd5$chunkSize")
                    addFormDataPart("saveOrigin", prepared.saveOrigin.booleanToString())
                    addFormDataPart("size", "${prepared.fileLength}")
                    if (forumName.isNotEmpty()) addFormDataPart("small_flow_fname", forumName)
                    if (picWatermarkType == PIC_WATER_TYPE_USER_NAME && userName.isNotEmpty()) {
                        addFormDataPart("user_name", userName)
                    }
                    addFormDataPart("width", "${prepared.width}")
                    addFormDataPart("chunk", "file", chunkBytes.toRequestBody())
                }

                val chunkResult = try {
                    RetrofitTiebaApi.OFFICIAL_TIEBA_API.uploadPicture(body).last()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: UploadPictureFailedException) {
                    throw e
                } catch (e: NoConnectivityException) {
                    if (e.isTimeout && tryCount < MAX_CHUNK_RETRY) {
                        tryCount++
                        delay(CHUNK_RETRY_BACKOFF_MS * tryCount)
                        continue
                    }
                    throw UploadPictureFailedException(e.getErrorCode(), e.getErrorMessage(), e)
                } catch (e: Throwable) {
                    throw UploadPictureFailedException(e.getErrorCode(), e.getErrorMessage(), e)
                }

                when (
                    val action = decideChunkAction(
                        result = chunkResult,
                        currentChunkIndex = chunkIndex,
                        totalChunks = totalChunkNum,
                        tryCount = tryCount,
                        canReencodeToJpeg = !reencodeFallbackUsed,
                    )
                ) {
                    ChunkRetryAction.Proceed -> {
                        lastResult = chunkResult
                        chunkIndex++
                    }

                    is ChunkRetryAction.RetryChunk -> {
                        tryCount++
                        chunkIndex = action.nextChunkIndex
                        delay(CHUNK_RETRY_BACKOFF_MS * tryCount)
                    }

                    ChunkRetryAction.ReencodeToJpegAndRestart -> {
                        val oldFile = prepared.file
                        prepared = reencodePreparedToCleanJpeg(prepared)
                        withContext(Dispatchers.IO) { oldFile.delete() }
                        reencodeFallbackUsed = true
                        fileMd5 = withContext(Dispatchers.IO) { MD5Util.toMd5(prepared.file) }
                        totalChunkNum = calculateChunkCount(prepared.fileLength, chunkSize)
                        chunkIndex = 0
                        tryCount++
                        lastResult = null
                    }

                    is ChunkRetryAction.Fail -> throw action.exception
                }
            }

            val finalResult = lastResult ?: throw UploadPictureFailedException(message = "上传图片失败")
            if (finalResult.picId.isNullOrEmpty() || finalResult.picInfo == null) {
                throw buildMissingResultException(finalResult)
            }
            return finalResult
        } finally {
            withContext(Dispatchers.IO) {
                prepared.file.delete()
            }
        }
    }

    private fun calculateChunkCount(fileLength: Long, chunkSize: Int): Int {
        val isMultiple = fileLength % chunkSize == 0L
        return (fileLength / chunkSize + if (isMultiple) 0 else 1).toInt()
    }

    private fun calculateCurrentChunkSize(
        fileLength: Long,
        chunkSize: Int,
        chunkIndex: Int,
        totalChunkNum: Int,
    ): Int {
        val isFinish = chunkIndex == totalChunkNum - 1
        if (!isFinish) return chunkSize
        val remainder = fileLength % chunkSize
        return if (remainder == 0L) chunkSize else remainder.toInt()
    }
}

class UploadPictureFailedException(
    override val code: Int = -1,
    override val message: String = "上传图片失败",
    cause: Throwable? = null,
) : TiebaException(message, cause)
