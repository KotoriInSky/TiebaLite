package com.huanchengfly.tieba.post.ui.page.mediapicker

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max

const val ALL_PHOTOS_BUCKET_ID = "__all_photos__"
const val DEFAULT_ALL_PHOTOS_BUCKET_NAME = "全部照片"
const val DEFAULT_UNKNOWN_PHOTO_BUCKET_NAME = "其他照片"

data class LocalPhotoItem(
    val id: Long,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val bucketId: String,
    val bucketName: String,
    val dateModifiedSeconds: Long,
)

data class PhotoBucket(
    val id: String,
    val name: String,
    val items: List<LocalPhotoItem>,
)

fun buildPhotoBuckets(
    photos: List<LocalPhotoItem>,
    allBucketName: String = DEFAULT_ALL_PHOTOS_BUCKET_NAME,
    unknownBucketName: String = DEFAULT_UNKNOWN_PHOTO_BUCKET_NAME,
): List<PhotoBucket> {
    if (photos.isEmpty()) return emptyList()

    val grouped = linkedMapOf<String, MutableList<LocalPhotoItem>>()
    val bucketNames = linkedMapOf<String, String>()
    photos.forEach { photo ->
        val resolvedName = photo.bucketName.trim().ifEmpty { unknownBucketName }
        val resolvedId = photo.bucketId.trim().ifEmpty { "name:$resolvedName" }
        grouped.getOrPut(resolvedId) { mutableListOf() }.add(photo)
        bucketNames.putIfAbsent(resolvedId, resolvedName)
    }

    val folderBuckets = grouped.entries
        .map { (id, items) ->
            PhotoBucket(
                id = id,
                name = bucketNames[id] ?: unknownBucketName,
                items = items.toList(),
            )
        }
        .sortedWith(
            compareByDescending<PhotoBucket> { it.items.size }
                .thenByDescending { bucket -> bucket.items.maxOfOrNull { it.dateModifiedSeconds } ?: 0L }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )

    return buildList(folderBuckets.size + 1) {
        add(PhotoBucket(id = ALL_PHOTOS_BUCKET_ID, name = allBucketName, items = photos))
        addAll(folderBuckets)
    }
}

fun photoFormatBadge(mimeType: String, displayName: String = ""): String {
    val mime = mimeType.lowercase(Locale.US)
    val name = displayName.lowercase(Locale.US)
    return when {
        mime.contains("gif") || name.endsWith(".gif") -> "GIF"
        mime.contains("webp") || name.endsWith(".webp") -> "WEBP"
        mime.contains("heic") || mime.contains("heif") ||
            name.endsWith(".heic") || name.endsWith(".heif") -> "HEIC"

        mime.contains("avif") || name.endsWith(".avif") -> "AVIF"
        mime.contains("dng") || name.endsWith(".dng") -> "RAW"
        else -> ""
    }
}

/**
 * Toggles [uri] in an ordered multi-select photo list.
 * Returns `null` when [uri] is not selected and [selected] has already reached [maxItems].
 */
fun togglePhotoSelection(
    selected: List<String>,
    uri: String,
    maxItems: Int,
): List<String>? {
    if (uri in selected) {
        return selected.filterNot { it == uri }
    }
    val safeMax = maxItems.coerceAtLeast(1)
    if (selected.size >= safeMax) return null
    return selected + uri
}

fun formatPhotoSize(sizeBytes: Long): String {
    val safeBytes = sizeBytes.coerceAtLeast(0L)
    return when {
        safeBytes < 1024L -> "${safeBytes}B"
        safeBytes < 1024L * 1024L -> "${(safeBytes / 1024L).coerceAtLeast(1L)}KB"
        safeBytes < 1024L * 1024L * 1024L ->
            String.format(Locale.US, "%.1fMB", safeBytes / (1024.0 * 1024.0))

        else -> String.format(Locale.US, "%.2fGB", safeBytes / (1024.0 * 1024.0 * 1024.0))
    }
}

fun formatPhotoMeta(photo: LocalPhotoItem): String = buildList {
    if (photo.width > 0 && photo.height > 0) {
        add("${photo.width}×${photo.height}")
    }
    if (photo.sizeBytes > 0L) {
        add(formatPhotoSize(photo.sizeBytes))
    }
    val badge = photoFormatBadge(photo.mimeType, photo.displayName)
    if (badge.isNotEmpty()) {
        add(badge)
    }
}.joinToString(" · ")

internal fun computeScaledDimensions(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0 || maxSide <= 0) return width to height
    val longest = max(width, height)
    if (longest <= maxSide) return width to height
    val ratio = maxSide.toFloat() / longest.toFloat()
    return max(1, (width * ratio).toInt()) to max(1, (height * ratio).toInt())
}

object LocalPhotoRepository {
    private const val DEFAULT_THUMB_SIZE_PX = 320
    private const val DEFAULT_PREVIEW_SIZE_PX = 1440
    private const val THUMB_CACHE_MAX_KB = 24 * 1024 // 24 MB
    private const val PREVIEW_CACHE_MAX_KB = 32 * 1024 // 32 MB

    private val thumbnailCache: LruCache<Long, Bitmap> =
        object : LruCache<Long, Bitmap>(THUMB_CACHE_MAX_KB) {
            override fun sizeOf(key: Long, value: Bitmap): Int =
                (value.byteCount / 1024).coerceAtLeast(1)
        }

    private val previewCache: LruCache<Long, Bitmap> =
        object : LruCache<Long, Bitmap>(PREVIEW_CACHE_MAX_KB) {
            override fun sizeOf(key: Long, value: Bitmap): Int =
                (value.byteCount / 1024).coerceAtLeast(1)
        }

    fun getCachedThumbnail(photoId: Long): Bitmap? =
        thumbnailCache.get(photoId)?.takeUnless { it.isRecycled }

    fun getCachedPreview(photoId: Long): Bitmap? =
        previewCache.get(photoId)?.takeUnless { it.isRecycled }

    suspend fun queryLocalPhotos(
        context: Context,
        singleMimeType: String? = null,
    ): List<LocalPhotoItem> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED,
        )
        val filterMime = singleMimeType?.trim()?.takeIf { it.isNotEmpty() && !it.endsWith("/*") }
        val selection = if (filterMime != null) {
            "${MediaStore.Images.Media.MIME_TYPE} = ?"
        } else {
            null
        }
        val selectionArgs = filterMime?.let { arrayOf(it) }
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"

        val items = mutableListOf<LocalPhotoItem>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val widthIdx = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val bucketIdIdx = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameIdx = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateModIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    if (id <= 0L) continue
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val displayName = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        cursor.getString(nameIdx).orEmpty()
                    } else {
                        ""
                    }
                    val mimeType = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) {
                        cursor.getString(mimeIdx).orEmpty()
                    } else {
                        ""
                    }
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    val width = if (widthIdx >= 0 && !cursor.isNull(widthIdx)) {
                        cursor.getInt(widthIdx).coerceAtLeast(0)
                    } else {
                        0
                    }
                    val height = if (heightIdx >= 0 && !cursor.isNull(heightIdx)) {
                        cursor.getInt(heightIdx).coerceAtLeast(0)
                    } else {
                        0
                    }
                    val bucketId = if (bucketIdIdx >= 0 && !cursor.isNull(bucketIdIdx)) {
                        cursor.getString(bucketIdIdx).orEmpty()
                    } else {
                        ""
                    }
                    val bucketName = if (bucketNameIdx >= 0 && !cursor.isNull(bucketNameIdx)) {
                        cursor.getString(bucketNameIdx).orEmpty()
                    } else {
                        ""
                    }
                    val dateModified = if (dateModIdx >= 0 && !cursor.isNull(dateModIdx)) {
                        cursor.getLong(dateModIdx).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    items += LocalPhotoItem(
                        id = id,
                        uri = uri,
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = size,
                        width = width,
                        height = height,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        dateModifiedSeconds = dateModified,
                    )
                }
            }
        }
        items
    }

    suspend fun loadThumbnail(
        context: Context,
        photoId: Long,
        uriString: String,
        sizePx: Int = DEFAULT_THUMB_SIZE_PX,
    ): Bitmap? {
        getCachedThumbnail(photoId)?.let { return it }
        return withContext(Dispatchers.IO) {
            getCachedThumbnail(photoId)?.let { return@withContext it }
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            val loaded = decodeThumbnail(context, uri, photoId, sizePx)
            if (loaded != null && !loaded.isRecycled) {
                thumbnailCache.put(photoId, loaded)
            }
            loaded
        }
    }

    suspend fun loadPreview(
        context: Context,
        photoId: Long,
        uriString: String,
        maxSidePx: Int = DEFAULT_PREVIEW_SIZE_PX,
    ): Bitmap? {
        getCachedPreview(photoId)?.let { return it }
        return withContext(Dispatchers.IO) {
            getCachedPreview(photoId)?.let { return@withContext it }
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            val loaded = decodePreviewBitmap(context, uri, maxSidePx)
            if (loaded != null && !loaded.isRecycled) {
                previewCache.put(photoId, loaded)
            }
            loaded
        }
    }

    private fun decodePreviewBitmap(
        context: Context,
        uri: Uri,
        maxSidePx: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (dstW, dstH) = computeScaledDimensions(
                        info.size.width,
                        info.size.height,
                        maxSidePx,
                    )
                    if (dstW > 0 && dstH > 0) {
                        decoder.setTargetSize(dstW, dstH)
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return decodeDownsampledBitmap(context, uri, maxSidePx, Bitmap.Config.ARGB_8888)
    }

    private fun decodeThumbnail(
        context: Context,
        uri: Uri,
        photoId: Long,
        sizePx: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val loaded = runCatching {
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            }.getOrNull()
            if (loaded != null) return loaded
        } else if (photoId > 0L) {
            @Suppress("DEPRECATION")
            val legacy = runCatching {
                MediaStore.Images.Thumbnails.getThumbnail(
                    context.contentResolver,
                    photoId,
                    MediaStore.Images.Thumbnails.MINI_KIND,
                    null,
                )
            }.getOrNull()
            if (legacy != null) return scaleToSquareBound(legacy, sizePx)
        }
        return decodeDownsampledBitmap(context, uri, sizePx, Bitmap.Config.RGB_565)
    }

    private fun decodeDownsampledBitmap(
        context: Context,
        uri: Uri,
        targetSizePx: Int,
        config: Bitmap.Config = Bitmap.Config.RGB_565,
    ): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val outW = bounds.outWidth
        val outH = bounds.outHeight
        if (outW <= 0 || outH <= 0) return null

        var sampleSize = 1
        while (outW / (sampleSize * 2) >= targetSizePx && outH / (sampleSize * 2) >= targetSizePx) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = config
        }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }?.let { scaleToSquareBound(it, targetSizePx) }
    }.getOrNull()

    private fun scaleToSquareBound(bitmap: Bitmap, maxSide: Int): Bitmap {
        val (dstW, dstH) = computeScaledDimensions(bitmap.width, bitmap.height, maxSide)
        if (dstW == bitmap.width && dstH == bitmap.height) return bitmap
        val scaled = Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
