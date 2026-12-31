package com.huanchengfly.tieba.post.ui.widgets.compose.share

import com.google.zxing.qrcode.decoder.Decoder
import com.huanchengfly.tieba.post.api.models.protos.Agree
import com.huanchengfly.tieba.post.api.models.protos.BazhuSign
import com.huanchengfly.tieba.post.api.models.protos.Media
import com.huanchengfly.tieba.post.api.models.protos.NewGodInfo
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.VideoInfo
import com.huanchengfly.tieba.post.ui.common.PicContentRender
import com.huanchengfly.tieba.post.ui.common.TextContentRender
import com.huanchengfly.tieba.post.ui.common.ThumbnailsContentRender
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        listOf(
            thread.toShareCard(),
            ForumShareCard("三国杀 测试&吧"),
            UserShareCard(uid = 123456L, name = "测试用户", portrait = "tb.1.abc 测试&x"),
            UserShareCard(uid = 654321L, name = "无头像"),
            ReplyShareCard(threadId = 100L, postId = 200L),
            ReplyShareCard(threadId = 100L, postId = 0L),
        ).forEach {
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

    @Test
    fun `user share card URL is ASCII-safe and omits blank portrait`() {
        val withPortrait = UserShareCard(
            uid = 99L,
            name = "昵称",
            portrait = "tb.1.中文 测试&key=val"
        ).url
        assertTrue(withPortrait, withPortrait.all { it.code < 128 && it != ' ' })
        assertTrue(withPortrait.startsWith("https://tieba.baidu.com/home/main?id="))
        assertTrue(withPortrait.endsWith("&uid=99"))

        val withoutPortrait = UserShareCard(uid = 99L, name = "昵称", portrait = "   ").url
        assertEquals("https://tieba.baidu.com/home/main?uid=99", withoutPortrait)
    }

    @Test
    fun `maps user proto fields and badge priority`() {
        val bazhuUser = User(
            id = 42L,
            name = "account",
            nameShow = "展示昵称",
            portrait = "https://example.com/u",
            intro = "旧简介",
            display_intro = "新简介",
            tb_age = "5.2",
            concern_num = 10,
            fans_num = 200,
            total_agree_num = 3000,
            bazhu_grade = BazhuSign(desc = "测试吧吧主"),
            new_god_data = NewGodInfo(status = 1, field_name = "游戏"),
        )
        val bazhuCard = bazhuUser.toShareCard()
        assertEquals(42L, bazhuCard.uid)
        assertEquals("展示昵称", bazhuCard.name)
        assertEquals("https://example.com/u", bazhuCard.avatar)
        assertEquals("新简介", bazhuCard.intro)
        assertEquals("5.2", bazhuCard.tbAge)
        assertEquals(10, bazhuCard.concernNum)
        assertEquals(200, bazhuCard.fansNum)
        assertEquals(3000L, bazhuCard.totalAgreeNum)
        assertEquals("测试吧吧主", bazhuCard.badge)

        val godUser = bazhuUser.copy(
            nameShow = "",
            display_intro = "",
            bazhu_grade = null,
            new_god_data = NewGodInfo(status = 1, field_name = "游戏"),
        )
        val godCard = godUser.toShareCard()
        assertEquals("account", godCard.name)
        assertEquals("旧简介", godCard.intro)
        assertEquals("游戏", godCard.badge)

        val inactiveGodCard = godUser.copy(
            new_god_data = NewGodInfo(status = 0, field_name = "游戏")
        ).toShareCard()
        assertEquals("", inactiveGodCard.badge)
    }

    @Test
    fun `reply share card URL includes pid when present`() {
        assertEquals(
            "https://tieba.baidu.com/p/123?pid=456",
            ReplyShareCard(threadId = 123L, postId = 456L).url
        )
        assertEquals(
            "https://tieba.baidu.com/p/123",
            ReplyShareCard(threadId = 123L, postId = 0L).url
        )
    }

    @Test
    fun `maps post to reply share card with content and lz detection`() {
        val pic = PicContentRender("https://example.com/p1.jpg", "", false, 0, 300, 150, "p1")
        val post = Post(
            id = 555L,
            floor = 3,
            author_id = 0L,
            author = User(id = 77L, name = "lz_acc", nameShow = "楼主大大", portrait = "https://example.com/a"),
            agree = Agree(diffAgreeNum = 12L),
        )
        val card = post.toReplyShareCard(
            threadId = 111L,
            threadTitle = "原贴标题",
            forumName = "测试",
            forumAvatar = "https://example.com/f",
            contents = listOf(TextContentRender("第一行 "), pic, TextContentRender(" 第二行")),
            threadAuthorId = 77L,
        )
        assertEquals(111L, card.threadId)
        assertEquals(555L, card.postId)
        assertEquals(3, card.floor)
        assertEquals("https://tieba.baidu.com/p/111?pid=555", card.url)
        assertEquals("测试", card.forumName)
        assertEquals("https://example.com/f", card.forumAvatar)
        assertEquals("原贴标题", card.threadTitle)
        assertEquals(ShareAuthor("楼主大大", "https://example.com/a"), card.author)
        assertTrue(card.isLz)
        assertEquals("第一行\n第二行", card.text)
        assertEquals(listOf(SharePicture("https://example.com/p1.jpg", 2f)), card.pictures)
        assertEquals(12L, card.agreeNum)
        assertFalse(card.isSubPost)

        val nonLz = post.toReplyShareCard(
            threadId = 111L,
            threadTitle = "原贴标题",
            forumName = "测试",
            forumAvatar = null,
            contents = emptyList(),
            threadAuthorId = 88L,
        )
        assertFalse(nonLz.isLz)
    }

    @Test
    fun `maps sub post to reply share card extracting thumbnail pictures`() {
        val thumb = PicContentRender("https://example.com/s1.jpg", "", false, 0, 100, 200, "s1")
        val subPost = SubPostList(
            id = 999L,
            author_id = 88L,
            author = User(id = 88L, name = "reply_user", portrait = "https://example.com/r"),
            agree = Agree(diffAgreeNum = 5L),
        )
        val card = subPost.toReplyShareCard(
            threadId = 111L,
            floorPostId = 555L,
            floor = 4,
            threadTitle = "主题标题",
            forumName = "测试",
            forumAvatar = "https://example.com/f",
            contents = listOf(
                TextContentRender("楼中楼内容"),
                ThumbnailsContentRender(persistentListOf(thumb)),
            ),
            threadAuthorId = 88L,
        )
        assertEquals(111L, card.threadId)
        assertEquals(555L, card.postId)
        assertEquals(4, card.floor)
        assertEquals("https://tieba.baidu.com/p/111?pid=555", card.url)
        assertTrue(card.isSubPost)
        assertTrue(card.isLz)
        assertEquals("楼中楼内容", card.text)
        assertEquals(listOf(SharePicture("https://example.com/s1.jpg", 0.5f)), card.pictures)
        assertEquals(5L, card.agreeNum)
    }
}
