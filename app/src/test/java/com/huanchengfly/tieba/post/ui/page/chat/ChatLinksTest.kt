package com.huanchengfly.tieba.post.ui.page.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLinksTest {
    private fun urls(text: String) = findLinks(text).map { it.url }

    @Test
    fun `finds links between Chinese text`() {
        val text = "看这个https://tieba.baidu.com/p/123?pid=4&cid=0#4，好的"
        val link = findLinks(text).single()
        assertEquals("https://tieba.baidu.com/p/123?pid=4&cid=0#4", link.url)
        assertEquals(link.url, text.substring(link.start, link.end))
        assertEquals(
            listOf("http://a.cn/1", "HTTPS://b.cn"), urls("http://a.cn/1 和\nHTTPS://b.cn。")
        )
    }

    @Test
    fun `completes links to Tieba`() {
        val text = "去 tieba.baidu.com/p/123 看"
        val link = findLinks(text).single()
        assertEquals("https://tieba.baidu.com/p/123", link.url)
        assertEquals("tieba.baidu.com/p/123", text.substring(link.start, link.end))
        assertTrue(urls("a@tieba.baidu.com/x xtieba.baidu.com/p/1 tieba.baidu.com").isEmpty())
    }

    @Test
    fun `leaves out what follows the link`() {
        assertEquals(listOf("https://a.cn/p/1"), urls("(https://a.cn/p/1)."))
        assertEquals(listOf("https://a.cn/p/1"), urls("https://a.cn/p/1#(滑稽)"))
        assertTrue(urls("https:// http://... 没有链接 1/2").isEmpty())
    }
}
