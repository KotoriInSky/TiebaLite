package com.huanchengfly.tieba.post.ui.page.chat

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatContentTest {
    @Test
    fun `a picture without an address is blocked`() {
        assertEquals(
            ChatContent.Picture("", "", 30, 40), ChatContent.parse(2, """[{"bsize": "30,40"}]""")
        )
    }

    @Test
    fun `tells a blocked picture from a missing connection`() {
        assertEquals(PictureFailure.Blocked, pictureFailure(IOException("HTTP code error. code=403")))
        assertEquals(PictureFailure.Blocked, pictureFailure(IllegalStateException("not a picture")))
        assertEquals(PictureFailure.Connection, pictureFailure(IOException(UnknownHostException())))
        assertEquals(PictureFailure.Connection, pictureFailure(SocketTimeoutException()))
    }

    @Test
    fun `text is never read as another format`() {
        assertEquals(ChatContent.Text("[1]"), ChatContent.parse(1, "[1]"))
        assertEquals(ChatContent.Text(""), ChatContent.parse(1, ""))
    }

    @Test
    fun `reads pictures`() {
        assertEquals(
            ChatContent.Picture("http://a/s.jpg", "http://a/b.jpg", 640, 480),
            ChatContent.parse(
                2,
                """[{"type":"3","src":"http://a/s.jpg","big_src":"http://a/b.jpg","bsize":"640,480"}]"""
            )
        )
        assertEquals(
            ChatContent.Picture("http://a/s.jpg", "http://a/s.jpg", 0, 0),
            ChatContent.parse(2, """[{"src":"http://a/s.jpg"}]""")
        )
    }

    @Test
    fun `reads shared threads`() {
        assertEquals(
            ChatContent.SharedThread(123, "标题", "测试"),
            ChatContent.parse(32, """{"id":123,"title":"标题","forum_name":"测试"}""")
        )
        assertEquals(
            ChatContent.SharedThread(123, "", ""),
            ChatContent.parse(32, """{"tid":"123"}""")
        )
    }

    @Test
    fun `reads notices and faces`() {
        assertEquals(ChatContent.Text("提示"), ChatContent.parse(6, """{"userMsg":"提示"}"""))
        assertEquals(
            ChatContent.Text("#(呵呵)"),
            ChatContent.parse(4, """[{"face_name":"#(呵呵)"}]""")
        )
    }

    @Test
    fun `does not fail on unknown or broken content`() {
        assertEquals(ChatContent.Unsupported, ChatContent.parse(99, "{}"))
        assertEquals(ChatContent.Unsupported, ChatContent.parse(2, "not json"))
        assertEquals(ChatContent.Unsupported, ChatContent.parse(2, "[]"))
        assertEquals(ChatContent.Unsupported, ChatContent.parse(32, """{"id":0}"""))
        assertEquals(ChatContent.Voice, ChatContent.parse(3, ""))
    }
}
