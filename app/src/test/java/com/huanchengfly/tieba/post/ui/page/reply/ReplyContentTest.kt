package com.huanchengfly.tieba.post.ui.page.reply

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyContentTest {
    private val tags = listOf("#(pic,abc,560,420)", "#(pic,def,100,200)")

    @Test
    fun `a reply to a floor is the text and the pictures`() {
        assertEquals("text", buildReplyContent("text"))
        assertEquals(
            "text\n#(pic,abc,560,420)\n#(pic,def,100,200)",
            buildReplyContent("text", tags, subPostId = 0L)
        )
    }

    @Test
    fun `a reply to a sub post names the user with and without pictures`() {
        fun content(imageTags: List<String>) = buildReplyContent(
            text = "text",
            imageTags = imageTags,
            subPostId = 1L,
            replyUserName = "昵称",
            replyUserPortrait = "tb.1.example"
        )
        assertEquals("回复 #(reply, tb.1.example, 昵称) :text", content(emptyList()))
        assertEquals(
            "回复 #(reply, tb.1.example, 昵称) :text\n#(pic,abc,560,420)",
            content(tags.take(1))
        )
    }

    @Test
    fun `without the user there is no prefix`() {
        assertEquals("text", buildReplyContent("text", subPostId = 1L, replyUserName = "昵称"))
    }

    @Test
    fun `a picture alone is enough`() {
        assertEquals("\n#(pic,abc,560,420)", buildReplyContent("", tags.take(1)))
    }
}
