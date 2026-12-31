package com.huanchengfly.tieba.post.ui.page.newthread

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.huanchengfly.tieba.post.components.video.VideoUploader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max

const val ALL_VIDEOS_BUCKET_ID = "__all_videos__"
const val DEFAULT_ALL_VIDEOS_BUCKET_NAME = "全部视频"
const val DEFAULT_UNKNOWN_BUCKET_NAME = "其他视频"

data class LocalVideoItem(
    val id: Long,
    val uri: String,
    val displayName: String,
    val durationMillis: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val bucketId: String,
    val bucketName: String,
    val dateModifiedSeconds: Long,
)

data class VideoBucket(
    val id: String,
    val name: String,
    val items: List<LocalVideoItem>,
)

fun buildVideoBuckets(
    videos: List<LocalVideoItem>,
    allBucketName: String = DEFAULT_ALL_VIDEOS_BUCKET_NAME,
    unknownBucketName: String = DEFAULT_UNKNOWN_BUCKET_NAME,
): List<VideoBucket> {
    if (videos.isEmpty()) return emptyList()

    val grouped = linkedMapOf<String, MutableList<LocalVideoItem>>()
    val bucketNames = linkedMapOf<String, String>()
    videos.forEach { video ->
        val resolvedName = video.bucketName.trim().ifEmpty { unknownBucketName }
        val resolvedId = video.bucketId.trim().ifEmpty { "name:$resolvedName" }
        grouped.getOrPut(resolvedId) { mutableListOf() }.add(video)
        bucketNames.putIfAbsent(resolvedId, resolvedName)
    }

    val folderBuckets = grouped.entries
        .map { (id, items) ->
            VideoBucket(
                id = id,
                name = bucketNames[id] ?: unknownBucketName,
                items = items.toList(),
            )
        }
        .sortedWith(
            compareByDescending<VideoBucket> { it.items.size }
                .thenByDescending { bucket -> bucket.items.maxOfOrNull { it.dateModifiedSeconds } ?: 0L }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )

    return buildList(folderBuckets.size + 1) {
        add(VideoBucket(id = ALL_VIDEOS_BUCKET_ID, name = allBucketName, items = videos))
        addAll(folderBuckets)
    }
}

fun formatVideoDuration(durationMillis: Long): String {
    val totalSeconds = durationMillis.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatVideoDurationSeconds(durationSeconds: Int): String =
    formatVideoDuration(durationSeconds.coerceAtLeast(0).toLong() * 1000L)

fun formatVideoSize(sizeBytes: Long): String {
    val safeBytes = sizeBytes.coerceAtLeast(0L)
    return when {
        safeBytes < 1024L -> "${safeBytes}B"
        safeBytes < 1024L * 1024L -> "${(safeBytes / 1024L).coerceAtLeast(1L)}KB"
        safeBytes < 1024L * 1024L * 1024L ->
            String.format(Locale.US, "%.1fMB", safeBytes / (1024.0 * 1024.0))

        else -> String.format(Locale.US, "%.2fGB", safeBytes / (1024.0 * 1024.0 * 1024.0))
    }
}

fun isVideoOversize(
    sizeBytes: Long,
    maxBytes: Long = VideoUploader.MAX_VIDEO_SIZE_BYTES,
): Boolean = sizeBytes > maxBytes

fun clampCoverTimeMs(coverTimeMs: Long, durationSeconds: Int): Long {
    val safeMs = coverTimeMs.coerceAtLeast(0L)
    val maxMs = durationSeconds.coerceAtLeast(0).toLong() * 1000L
    return if (maxMs > 0L) safeMs.coerceAtMost(maxMs) else safeMs
}

object LocalVideoRepository {
    private const val DEFAULT_THUMB_SIZE_PX = 320
    private const val THUMB_CACHE_MAX_KB = 16 * 1024 // 16 MB
    private const val URI_THUMB_CACHE_MAX_KB = 4 * 1024 // 4 MB
    private const val FRAME_CACHE_MAX_KB = 8 * 1024 // 8 MB

    private val thumbnailCache: LruCache<Long, Bitmap> =
        object : LruCache<Long, Bitmap>(THUMB_CACHE_MAX_KB) {
            override fun sizeOf(key: Long, value: Bitmap): Int =
                (value.byteCount / 1024).coerceAtLeast(1)
        }

    private val uriThumbnailCache: LruCache<String, Bitmap> =
        object : LruCache<String, Bitmap>(URI_THUMB_CACHE_MAX_KB) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                (value.byteCount / 1024).coerceAtLeast(1)
        }

    private val frameCache: LruCache<String, Bitmap> =
        object : LruCache<String, Bitmap>(FRAME_CACHE_MAX_KB) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                (value.byteCount / 1024).coerceAtLeast(1)
        }

    fun getCachedThumbnail(videoId: Long): Bitmap? =
        thumbnailCache.get(videoId)?.takeUnless { it.isRecycled }

    fun getCachedThumbnailByUri(uriString: String): Bitmap? {
        val parsedId = parseMediaStoreVideoId(uriString)
        if (parsedId != null) {
            getCachedThumbnail(parsedId)?.let { return it }
        }
        return uriThumbnailCache.get(uriString)?.takeUnless { it.isRecycled }
    }

    fun getCachedFrameAtTime(
        uriString: String,
        timeMs: Long,
        sizePx: Int = DEFAULT_THUMB_SIZE_PX,
    ): Bitmap? {
        val key = frameCacheKey(uriString, timeMs, sizePx)
        return frameCache.get(key)?.takeUnless { it.isRecycled }
    }

    private fun frameCacheKey(uriString: String, timeMs: Long, sizePx: Int): String =
        "$uriString@${timeMs.coerceAtLeast(0L)}@$sizePx"

    suspend fun queryLocalVideos(context: Context): List<LocalVideoItem> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_MODIFIED,
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC, ${MediaStore.Video.Media._ID} DESC"
        val items = mutableListOf<LocalVideoItem>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val durationIdx = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val widthIdx = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val bucketIdIdx = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameIdx = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dateModIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    if (id <= 0L) continue
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val displayName = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        cursor.getString(nameIdx).orEmpty()
                    } else {
                        ""
                    }
                    val duration = if (durationIdx >= 0 && !cursor.isNull(durationIdx)) {
                        cursor.getLong(durationIdx).coerceAtLeast(0L)
                    } else {
                        0L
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
                    items += LocalVideoItem(
                        id = id,
                        uri = uri,
                        displayName = displayName,
                        durationMillis = duration,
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
        videoId: Long,
        uriString: String,
        sizePx: Int = DEFAULT_THUMB_SIZE_PX,
    ): Bitmap? {
        getCachedThumbnail(videoId)?.let { return it }
        return withContext(Dispatchers.IO) {
            getCachedThumbnail(videoId)?.let { return@withContext it }
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            val loaded = decodeThumbnail(context, uri, videoId, sizePx)
            if (loaded != null && !loaded.isRecycled) {
                thumbnailCache.put(videoId, loaded)
            }
            loaded
        }
    }

    suspend fun loadThumbnailByUri(
        context: Context,
        uriString: String,
        sizePx: Int = DEFAULT_THUMB_SIZE_PX,
    ): Bitmap? {
        val parsedId = parseMediaStoreVideoId(uriString)
        if (parsedId != null) {
            return loadThumbnail(context, parsedId, uriString, sizePx)
        }
        getCachedThumbnailByUri(uriString)?.let { return it }
        return withContext(Dispatchers.IO) {
            getCachedThumbnailByUri(uriString)?.let { return@withContext it }
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            val loaded = decodeThumbnail(context, uri, videoId = null, sizePx = sizePx)
            if (loaded != null && !loaded.isRecycled) {
                uriThumbnailCache.put(uriString, loaded)
            }
            loaded
        }
    }

    suspend fun loadFrameAtTime(
        context: Context,
        uriString: String,
        timeMs: Long,
        sizePx: Int = DEFAULT_THUMB_SIZE_PX,
    ): Bitmap? {
        val safeTimeMs = timeMs.coerceAtLeast(0L)
        getCachedFrameAtTime(uriString, safeTimeMs, sizePx)?.let { return it }
        return withContext(Dispatchers.IO) {
            getCachedFrameAtTime(uriString, safeTimeMs, sizePx)?.let { return@withContext it }
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            val loaded = extractFrameWithRetriever(context, uri, sizePx, safeTimeMs * 1000L)
            if (loaded != null && !loaded.isRecycled) {
                frameCache.put(frameCacheKey(uriString, safeTimeMs, sizePx), loaded)
            }
            loaded
        }
    }

    private fun decodeThumbnail(
        context: Context,
        uri: Uri,
        videoId: Long?,
        sizePx: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val loaded = runCatching {
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            }.getOrNull()
            if (loaded != null) return loaded
        } else if (videoId != null && videoId > 0L) {
            @Suppress("DEPRECATION")
            val legacy = runCatching {
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    videoId,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null,
                )
            }.getOrNull()
            if (legacy != null) return scaleToSquareBound(legacy, sizePx)
        }

        return extractFrameWithRetriever(context, uri, sizePx, timeUs = 0L)
    }

    private fun extractFrameWithRetriever(
        context: Context,
        uri: Uri,
        sizePx: Int,
        timeUs: Long = 0L,
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val safeTimeUs = timeUs.coerceAtLeast(0L)
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    safeTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    sizePx,
                    sizePx,
                ) ?: retriever.getFrameAtTime(safeTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(safeTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
                ?: retriever.getFrameAtTime(safeTimeUs)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            raw?.let { scaleToSquareBound(it, sizePx) }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleToSquareBound(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide || longest <= 0) return bitmap
        val ratio = maxSide.toFloat() / longest.toFloat()
        val dstW = max(1, (bitmap.width * ratio).toInt())
        val dstH = max(1, (bitmap.height * ratio).toInt())
        val scaled = Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun parseMediaStoreVideoId(uriString: String): Long? {
        if (!uriString.startsWith("content://media/")) return null
        return runCatching { ContentUris.parseId(Uri.parse(uriString)) }
            .getOrNull()
            ?.takeIf { it > 0L }
    }
}
