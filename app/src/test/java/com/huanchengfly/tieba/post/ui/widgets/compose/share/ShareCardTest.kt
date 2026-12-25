package com.huanchengfly.tieba.post.ui.widgets.compose.share

import com.google.zxing.qrcode.decoder.Decoder
import com.huanchengfly.tieba.post.api.models.protos.Media
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.VideoInfo
import com.huanchengfly.tieba.post.ui.common.PicContentRender
import com.huanchengfly.tieba.post.ui.common.TextContentRender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardTest {
    private val thread = ThreadInfo(
        id = 1,
        threadId = 2,
        title = "标题",
        author = User(name = "account", nameShow = "昵称", portrait = "https://example.com/a"),
        forumInfo = SimpleForum(name = "测试", avatar = "https://example.com/f"),
        media = listOf(Media(bigPic = "big", width = 200, height = 100), Media(srcPic = "src")),
        replyNum = 3,
        agreeNum = 4
    )

    @Test
    fun `the code leads to the link`() {
        listOf(thread.toShareCard(), ForumShareCard("三国杀 测试&吧")).forEach {
            assertEquals(it.url, Decoder().decode(encodeQrCode(it.url)).text)
        }
    }

    @Test
    fun `links have no characters that end them early`() {
        val url = ForumShareCard("三国杀 测试&吧").url
        assertTrue(url, url.all { it.code < 128 && it != ' ' })
        assertEquals("https://tieba.baidu.com/f?kw=", url.substringBefore('=') + "=")
        assertEquals(1, url.count { it == '=' })
    }

    @Test
    fun `takes everything from a thread in a list`() {
        val card = thread.toShareCard()
        assertEquals("https://tieba.baidu.com/p/2", card.url)
        assertEquals(ShareAuthor("昵称", "https://example.com/a"), card.author)
        assertEquals("测试", card.forumName)
        assertEquals(listOf(SharePicture("big", 2f), SharePicture("src")), card.pictures)
    }

    @Test
    fun `a video only shows its cover`() {
        val card = thread.copy(videoInfo = VideoInfo(thumbnailUrl = "cover")).toShareCard()
        assertTrue(card.isVideo)
        assertEquals(listOf(SharePicture("cover")), card.pictures)
    }

    @Test
    fun `takes text and pictures of the first post`() {
        val picture = PicContentRender("pic", "", false, 0, 100, 200, "")
        val card = thread.toShareCard()
            .withContent(listOf(TextContentRender("a\n"), picture, TextContentRender("b")))
        assertEquals("a\nb", card.text)
        assertEquals(listOf(SharePicture("pic", 0.5f)), card.pictures)
    }

    @Test
    fun `does not say the same twice`() {
        val card = ThreadShareCard(1, "", "很长的一段...", "很长的一段文字")
        assertEquals("", card.withoutRepeatedTitle().title)
        assertEquals("其他", card.copy(title = "其他").withoutRepeatedTitle().title)
        assertEquals("", card.copy(title = "").withoutRepeatedTitle().title)
    }

    @Test
    fun `sizes may be missing`() {
        assertNull(pictureRatio(0, 10))
        assertNull(pictureRatio(10, 0))
    }
}
