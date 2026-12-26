package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.im.ImSession
import com.huanchengfly.tieba.post.api.models.PicInfo
import com.huanchengfly.tieba.post.api.models.PicInfoItem
import com.huanchengfly.tieba.post.ui.page.chat.ChatContent
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureMessageTest {
    @Test
    fun `a sent picture is read like a received one`() {
        fun item(name: String, width: Int, height: Int) =
            PicInfoItem("$width", "$height", "jpg", "https://example.com/$name.jpg")
        val content = pictureMessageContent(
            PicInfo(item("origin", 4000, 3000), item("big", 1600, 1200), item("small", 400, 300))
        )
        assertEquals(
            """[{"big_src":"https://example.com/big.jpg","bsize":"400,300",""" +
                    """"src":"https://example.com/small.jpg","type":"3"}]""",
            content
        )
        assertEquals(
            ChatContent.Picture(
                url = "https://example.com/small.jpg",
                originUrl = "https://example.com/big.jpg",
                width = 400,
                height = 300
            ),
            ChatContent.parse(ImSession.MESSAGE_TYPE_PICTURE, content)
        )
    }
}
