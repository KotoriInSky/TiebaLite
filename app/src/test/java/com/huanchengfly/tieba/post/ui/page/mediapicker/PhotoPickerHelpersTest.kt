package com.huanchengfly.tieba.post.ui.page.mediapicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoPickerHelpersTest {
    private fun photo(
        id: Long,
        bucketId: String = "b1",
        bucketName: String = "Camera",
        dateModified: Long = 100L,
        mimeType: String = "image/jpeg",
        displayName: String = "IMG_$id.jpg",
    ) = LocalPhotoItem(
        id = id,
        uri = "content://media/external/images/media/$id",
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = 1024_000L,
        width = 1080,
        height = 1920,
        bucketId = bucketId,
        bucketName = bucketName,
        dateModifiedSeconds = dateModified,
    )

    @Test
    fun buildPhotoBuckets_returnsEmptyForEmptyList() {
        assertTrue(buildPhotoBuckets(emptyList()).isEmpty())
    }

    @Test
    fun buildPhotoBuckets_groupsAndSortsByCountThenRecency() {
        val photos = listOf(
            photo(1, bucketId = "s", bucketName = "Screenshots", dateModified = 500),
            photo(2, bucketId = "c", bucketName = "Camera", dateModified = 200),
            photo(3, bucketId = "c", bucketName = "Camera", dateModified = 300),
            photo(4, bucketId = "", bucketName = "", dateModified = 100),
        )
        val buckets = buildPhotoBuckets(photos, allBucketName = "全部照片", unknownBucketName = "其他照片")
        assertEquals(4, buckets.size)
        assertEquals(ALL_PHOTOS_BUCKET_ID, buckets[0].id)
        assertEquals(4, buckets[0].items.size)
        assertEquals("Camera", buckets[1].name)
        assertEquals(2, buckets[1].items.size)
        assertEquals("Screenshots", buckets[2].name)
        assertEquals("其他照片", buckets[3].name)
    }

    @Test
    fun photoFormatBadge_marksSpecialFormatsAndLeavesStandardJpegPngClean() {
        assertEquals("", photoFormatBadge("image/jpeg", "a.jpg"))
        assertEquals("", photoFormatBadge("image/png", "a.png"))
        assertEquals("GIF", photoFormatBadge("image/gif", "anim.gif"))
        assertEquals("WEBP", photoFormatBadge("image/webp", "pic.webp"))
        assertEquals("HEIC", photoFormatBadge("image/heic", "photo.heic"))
        assertEquals("HEIC", photoFormatBadge("", "photo.HEIF"))
        assertEquals("AVIF", photoFormatBadge("image/avif", "pic.avif"))
        assertEquals("RAW", photoFormatBadge("image/x-adobe-dng", "raw.dng"))
    }

    @Test
    fun togglePhotoSelection_preservesOrderAndEnforcesMaxLimit() {
        val first = togglePhotoSelection(emptyList(), "u1", maxItems = 2)
        assertEquals(listOf("u1"), first)

        val second = togglePhotoSelection(first!!, "u2", maxItems = 2)
        assertEquals(listOf("u1", "u2"), second)

        // Reaching max limit returns null
        assertNull(togglePhotoSelection(second!!, "u3", maxItems = 2))

        // Removing existing item works even at max limit
        val removed = togglePhotoSelection(second, "u1", maxItems = 2)
        assertEquals(listOf("u2"), removed)
    }

    @Test
    fun formatPhotoSizeAndMeta_formatsDimensionsSizeAndSpecialBadge() {
        assertEquals("0B", formatPhotoSize(-5L))
        assertEquals("512B", formatPhotoSize(512L))
        assertEquals("250KB", formatPhotoSize(250L * 1024L))
        assertEquals("3.5MB", formatPhotoSize((3.5 * 1024 * 1024).toLong()))

        val jpeg = photo(10, mimeType = "image/jpeg", displayName = "IMG_10.jpg")
        assertEquals("1080×1920 · 1000KB", formatPhotoMeta(jpeg))

        val gif = photo(11, mimeType = "image/gif", displayName = "funny.gif").copy(
            width = 640,
            height = 480,
            sizeBytes = 2L * 1024 * 1024,
        )
        assertEquals("640×480 · 2.0MB · GIF", formatPhotoMeta(gif))
    }

    @Test
    fun computeScaledDimensions_preservesAspectRatioAndNeverUpscales() {
        assertEquals(800 to 600, computeScaledDimensions(800, 600, 1440))
        assertEquals(1440 to 1080, computeScaledDimensions(2880, 2160, 1440))
        assertEquals(720 to 1440, computeScaledDimensions(1440, 2880, 1440))
        assertEquals(0 to 0, computeScaledDimensions(0, 0, 1440))
    }
}
