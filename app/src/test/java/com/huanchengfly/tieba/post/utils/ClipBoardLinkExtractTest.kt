package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.components.extractClipBoardUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipBoardLinkExtractTest {

    @Test
    fun extractsForumUrlWithEncodedQueryParams() {
        val url = "https://tieba.baidu.com/f?kw=%E5%AD%99%E7%AC%91%E5%B7%9D&ie=utf-8"
        assertEquals(url, extractClipBoardUrl(url))
    }

    @Test
    fun extractsForumUrlWithChineseQueryParams() {
        val url = "https://tieba.baidu.com/f?kw=孙笑川&ie=utf-8"
        assertEquals(url, extractClipBoardUrl(url))
    }

    @Test
    fun extractsThreadUrlWithPidAndSeeLz() {
        val url = "https://tieba.baidu.com/p/123456789?pid=999&see_lz=1"
        assertEquals(url, extractClipBoardUrl(url))
    }

    @Test
    fun extractsWappMoQMUrl() {
        val url = "https://wapp.baidu.com/mo/q/m?kz=12345"
        assertEquals(url, extractClipBoardUrl(url))
    }

    @Test
    fun extractsCustomSchemes() {
        assertEquals(
            "tbfrs://tieba.baidu.com/?kw=test",
            extractClipBoardUrl("tbfrs://tieba.baidu.com/?kw=test")
        )
        assertEquals(
            "com.baidu.tieba://unidispatch/pb?tid=123",
            extractClipBoardUrl("com.baidu.tieba://unidispatch/pb?tid=123")
        )
    }

    @Test
    fun stripsSurroundingChineseTextAndTrailingPunctuation() {
        assertEquals(
            "https://tieba.baidu.com/p/123456789?pid=999&see_lz=1",
            extractClipBoardUrl("快来看看这个帖子 https://tieba.baidu.com/p/123456789?pid=999&see_lz=1，挺有趣的！")
        )
        assertEquals(
            "https://tieba.baidu.com/f?kw=android&ie=utf-8",
            extractClipBoardUrl("Link: (https://tieba.baidu.com/f?kw=android&ie=utf-8).")
        )
        assertEquals(
            "tbfrs://tieba.baidu.com/?kw=test",
            extractClipBoardUrl("复制这段打开：tbfrs://tieba.baidu.com/?kw=test！")
        )
    }

    @Test
    fun returnsNullForPlainTextWithoutUrl() {
        assertNull(extractClipBoardUrl("今天天气不错，没有什么链接"))
        assertNull(extractClipBoardUrl(""))
    }
}
