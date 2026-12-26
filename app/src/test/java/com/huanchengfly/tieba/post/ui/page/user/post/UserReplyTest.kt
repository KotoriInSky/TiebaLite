package com.huanchengfly.tieba.post.ui.page.user.post

import com.huanchengfly.tieba.post.api.models.protos.Abstract
import com.huanchengfly.tieba.post.api.models.protos.getText
import org.junit.Assert.assertEquals
import org.junit.Test

class UserReplyTest {
    private val names = mapOf("image_emoticon25" to "滑稽")

    @Test
    fun `emoticons, pictures and voices are part of a reply`() {
        val content = listOf(
            Abstract(type = 0, text = "a   b "),
            Abstract(type = 2, text = "image_emoticon25"),
            Abstract(type = 4, text = "@someone"),
            Abstract(type = 3, src = "https://example.com/1.jpg"),
            Abstract(type = 10, voiceMD5 = "0123")
        )
        assertEquals("a b #(滑稽)@someone[图片][语音]", content.getText(names::get))
    }

    @Test
    fun `an unknown emoticon does not vanish`() {
        assertEquals("[表情]", listOf(Abstract(type = 2, text = "new")).getText(names::get))
    }

    @Test
    fun `the title does not say twice that it is a reply`() {
        assertEquals("标题", repliedThreadTitle("回复：标题"))
        assertEquals("标题", repliedThreadTitle("回复:标题 "))
        assertEquals("标题 回复：1", repliedThreadTitle("标题 回复：1"))
    }
}
