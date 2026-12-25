package com.huanchengfly.tieba.post.ui.common

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.api.models.protos.picSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailsTest {
    private fun pic(id: String) = PicContentRender(
        picUrl = "https://example.com/small/$id.jpg",
        originUrl = "https://example.com/$id.jpg",
        showOriginBtn = true,
        originSize = 100,
        width = 560,
        height = 420,
        picId = id
    )

    private fun List<PbContentRender>.indexes() =
        filterIsInstance<ThumbnailsContentRender>()
            .flatMap { it.pics }
            .map { it.photoViewData?.index }

    @Test
    fun `pictures after the text are one group`() {
        val text = TextContentRender("text ")
        val renders =
            listOf(text, pic("a"), TextContentRender(" "), pic("b")).withThumbnails(subPostId = 7)

        assertEquals(2, renders.size)
        assertEquals(text, renders[0])
        assertEquals(listOf(0, 1), renders.indexes())
        assertEquals("[图片]\n[图片]", renders[1].toString())
        assertEquals("[图片][图片]", renders[1].toAnnotationString().text)
    }

    @Test
    fun `every picture opens all pictures of the sub post`() {
        val renders = listOf(pic("a"), TextContentRender("text"), pic("b")).withThumbnails(7)

        assertEquals(3, renders.size)
        assertEquals(listOf(0, 1), renders.indexes())
        renders.filterIsInstance<ThumbnailsContentRender>().forEach {
            val data = it.pics.single().photoViewData!!
            assertNull(data.data)
            assertEquals(listOf("a", "b"), data.picItems.map { item -> item.picId })
            assertEquals("https://example.com/a.jpg", data.picItems.first().originUrl)
            assertTrue(data.picItems.all { item -> item.postId == 7L })
        }
    }

    @Test
    fun `the viewer gets a repeated picture only once`() {
        val renders = listOf(pic("a"), pic("b"), pic("a")).withThumbnails(7)

        assertEquals(listOf(0, 1, 0), renders.indexes())
        val pics = (renders.single() as ThumbnailsContentRender).pics
        assertEquals(2, pics.first().photoViewData!!.picItems.size)
    }

    @Test
    fun `without pictures nothing changes`() {
        val renders = listOf(TextContentRender("text"), TextContentRender(" "))
        assertEquals(renders, renders.withThumbnails(7))
    }

    @Test
    fun `thumbnails keep the shape and never enlarge`() {
        assertEquals(DpSize(160.dp, 80.dp), thumbnailSize(320, 160))
        assertEquals(DpSize(100.dp, 200.dp), thumbnailSize(400, 800))
        assertEquals(DpSize(60.dp, 70.dp), thumbnailSize(60, 70))
        assertEquals(DpSize(48.dp, 200.dp), thumbnailSize(100, 4000))
    }

    @Test
    fun `the size of a picture survives bad data`() {
        assertEquals(560 to 420, picSize("560,420", 0, 0))
        assertEquals(300 to 200, picSize("", 300, 200))
        assertEquals(300 to 200, picSize("0,0", 300, 200))
        assertEquals(1 to 1, picSize("560", 0, 0))
    }
}
