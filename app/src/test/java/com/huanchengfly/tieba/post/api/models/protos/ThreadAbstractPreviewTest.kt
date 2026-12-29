package com.huanchengfly.tieba.post.api.models.protos

import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadAbstractPreviewTest {
    private val noOpRegister: (String, String) -> Unit = { _, _ -> }

    @Test
    fun stopsAtFirstInlineImageBetweenParagraphs() {
        val contents = listOf(
            PbContent(type = 0, text = "第一段正文内容"),
            PbContent(type = 3, src = "https://example.com/1.jpg"),
            PbContent(type = 0, text = "第二段正文内容"),
        )
        assertEquals("第一段正文内容", contents.firstParagraphText(noOpRegister))
    }

    @Test
    fun stopsAtFirstNewlineInsideTextBlock() {
        val contents = listOf(
            PbContent(type = 0, text = "\n  第一段文字  \r\n第二段文字"),
            PbContent(type = 0, text = "第三段文字"),
        )
        assertEquals("第一段文字", contents.firstParagraphText(noOpRegister))
    }

    @Test
    fun skipsLeadingImagesAndTakesFirstTextParagraph() {
        val contents = listOf(
            PbContent(type = 3, src = "https://example.com/leading.jpg"),
            PbContent(type = 0, text = "图片下方的第一段"),
            PbContent(type = 3, src = "https://example.com/second.jpg"),
            PbContent(type = 0, text = "第二段"),
        )
        assertEquals("图片下方的第一段", contents.firstParagraphText(noOpRegister))
    }

    @Test
    fun preservesLinksMentionsAndEmoticonsInFirstParagraph() {
        val contents = listOf(
            PbContent(type = 0, text = "看看 "),
            PbContent(type = 4, text = "@贴吧用户"),
            PbContent(type = 0, text = " 发的 "),
            PbContent(type = 1, text = "测试链接"),
            PbContent(type = 2, text = "image_emoticon25", c = "滑稽"),
            PbContent(type = 0, text = "\n第二段不显示"),
        )
        assertEquals("看看 @贴吧用户 发的 测试链接#(滑稽)", contents.firstParagraphText(noOpRegister))
    }

    @Test
    fun returnsEmptyWhenOnlyMedia() {
        val contents = listOf(
            PbContent(type = 3, src = "https://example.com/only.jpg"),
            PbContent(type = 5, src = "https://example.com/video.jpg"),
        )
        assertEquals("", contents.firstParagraphText(noOpRegister))
    }
}
