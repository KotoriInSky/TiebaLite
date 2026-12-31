package com.huanchengfly.tieba.post.ui.page.newthread

import com.huanchengfly.tieba.post.components.video.VideoUploader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPickerHelpersTest {

    private fun sampleVideo(
        id: Long,
        bucketId: String = "cam",
        bucketName: String = "Camera",
        dateModified: Long = 1000L,
        sizeBytes: Long = 5L * 1024 * 1024,
        durationMillis: Long = 12_000L,
    ) = LocalVideoItem(
        id = id,
        uri = "content://media/external/video/media/$id",
        displayName = "video_$id.mp4",
        durationMillis = durationMillis,
        sizeBytes = sizeBytes,
        width = 1080,
        height = 1920,
        bucketId = bucketId,
        bucketName = bucketName,
        dateModifiedSeconds = dateModified,
    )

    @Test
    fun buildVideoBuckets_returnsEmptyForEmptyInput() {
        assertTrue(buildVideoBuckets(emptyList()).isEmpty())
    }

    @Test
    fun buildVideoBuckets_prependsAllBucketAndSortsFoldersByCountDesc() {
        val videos = listOf(
            sampleVideo(1, bucketId = "downloads", bucketName = "Downloads", dateModified = 500L),
            sampleVideo(2, bucketId = "camera", bucketName = "Camera", dateModified = 400L),
            sampleVideo(3, bucketId = "camera", bucketName = "Camera", dateModified = 300L),
            sampleVideo(4, bucketId = "camera", bucketName = "Camera", dateModified = 200L),
            sampleVideo(5, bucketId = "screen", bucketName = "ScreenRecorder", dateModified = 600L),
            sampleVideo(6, bucketId = "screen", bucketName = "ScreenRecorder", dateModified = 100L),
        )

        val buckets = buildVideoBuckets(videos)
        assertEquals(4, buckets.size)

        assertEquals(ALL_VIDEOS_BUCKET_ID, buckets[0].id)
        assertEquals("全部视频", buckets[0].name)
        assertEquals(6, buckets[0].items.size)

        assertEquals("camera", buckets[1].id)
        assertEquals("Camera", buckets[1].name)
        assertEquals(3, buckets[1].items.size)

        assertEquals("screen", buckets[2].id)
        assertEquals("ScreenRecorder", buckets[2].name)
        assertEquals(2, buckets[2].items.size)

        assertEquals("downloads", buckets[3].id)
        assertEquals("Downloads", buckets[3].name)
        assertEquals(1, buckets[3].items.size)
    }

    @Test
    fun buildVideoBuckets_normalizesBlankBucketMetadataAndTieBreaksByNewestDate() {
        val videos = listOf(
            sampleVideo(1, bucketId = "", bucketName = "   ", dateModified = 100L),
            sampleVideo(2, bucketId = "older", bucketName = "Older", dateModified = 200L),
            sampleVideo(3, bucketId = "newer", bucketName = "Newer", dateModified = 500L),
        )

        val buckets = buildVideoBuckets(videos)
        assertEquals(listOf(ALL_VIDEOS_BUCKET_ID, "newer", "older", "name:其他视频"), buckets.map { it.id })
        assertEquals("其他视频", buckets.last().name)
    }

    @Test
    fun formatVideoDuration_formatsZeroSubMinuteMinuteAndHours() {
        assertEquals("00:00", formatVideoDuration(-500L))
        assertEquals("00:00", formatVideoDuration(0L))
        assertEquals("00:09", formatVideoDuration(9_400L))
        assertEquals("01:05", formatVideoDuration(65_000L))
        assertEquals("59:59", formatVideoDuration(3_599_000L))
        assertEquals("1:00:00", formatVideoDuration(3_600_000L))
        assertEquals("1:02:05", formatVideoDuration(3_725_000L))
        assertEquals("02:15", formatVideoDurationSeconds(135))
        assertEquals("00:00", formatVideoDurationSeconds(-3))
    }

    @Test
    fun formatVideoSize_formatsBytesKbMbAndGb() {
        assertEquals("0B", formatVideoSize(-10L))
        assertEquals("0B", formatVideoSize(0L))
        assertEquals("512B", formatVideoSize(512L))
        assertEquals("1KB", formatVideoSize(1024L))
        assertEquals("420KB", formatVideoSize(420L * 1024L))
        assertEquals("12.4MB", formatVideoSize((12.4 * 1024 * 1024).toLong()))
        assertEquals("500.0MB", formatVideoSize(VideoUploader.MAX_VIDEO_SIZE_BYTES))
        assertEquals("1.50GB", formatVideoSize((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun isVideoOversize_enforces500MbBoundaryStrictly() {
        val limit = VideoUploader.MAX_VIDEO_SIZE_BYTES
        assertEquals(500L * 1024 * 1024, limit)
        assertFalse(isVideoOversize(0L))
        assertFalse(isVideoOversize(limit - 1L))
        assertFalse(isVideoOversize(limit))
        assertTrue(isVideoOversize(limit + 1L))
        assertTrue(isVideoOversize(1024L * 1024 * 1024))
    }

    @Test
    fun clampCoverTimeMs_clampsNegativeAndOverflowValues() {
        assertEquals(0L, clampCoverTimeMs(-500L, durationSeconds = 30))
        assertEquals(8_500L, clampCoverTimeMs(8_500L, durationSeconds = 30))
        assertEquals(30_000L, clampCoverTimeMs(45_000L, durationSeconds = 30))
        // Unknown duration (0s) still guards against negative timestamps
        assertEquals(4_200L, clampCoverTimeMs(4_200L, durationSeconds = 0))
        assertEquals(0L, clampCoverTimeMs(-100L, durationSeconds = 0))
    }
}
