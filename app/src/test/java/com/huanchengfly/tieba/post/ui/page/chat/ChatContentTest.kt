package com.huanchengfly.tieba.post.ui.page.chat

import com.huanchengfly.tieba.post.components.voice.UploadedVoice
import com.huanchengfly.tieba.post.repository.voiceMessageContent
import com.huanchengfly.tieba.post.ui.widgets.voiceUrlOf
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
    }

    @Test
    fun `voices can be played if the message has an ID or an address`() {
        val id = "0123456789abcdef0123456789abcdef_123456789"
        val url = "https://tiebac.baidu.com/c/p/voice?voice_md5=$id&play_from=pb_voice_play"
        assertEquals(
            ChatContent.Voice(url, 8000),
            ChatContent.parse(3, """[{"voice_md5":"$id","during_time":8}]""")
        )
        assertEquals(
            ChatContent.Voice("https://example.com/a.amr", 12000),
            ChatContent.parse(3, """{"url":"//example.com/a.amr","duration":"12000"}""")
        )
        assertEquals(ChatContent.Voice(url), ChatContent.parse(3, id))
        // Nothing to play, but still a voice
        assertEquals(ChatContent.Voice(), ChatContent.parse(3, ""))
        assertEquals(ChatContent.Voice(), ChatContent.parse(3, """{"url":"file:///data/a"}"""))
    }

    @Test
    fun `voices are sent like by the official app and can be read again`() {
        val id = "7ac66c0f148de9519b8bd264312c4d64_1234567890"
        val content = voiceMessageContent(UploadedVoice(id, durationSeconds = 5))
        assertEquals(
            """[{"type":10,"during_time":5.0,"has_read":0,"isUploaded":true,"voice_md5":"$id"}]""",
            content
        )
        assertEquals(ChatContent.Voice(voiceUrlOf(id), 5000), ChatContent.parse(3, content))
    }
}
