package com.huanchengfly.tieba.post.api.im

import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgRequest
import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgResponse
import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgResponseData
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgRequest
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgResponse
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgResponseData
import com.huanchengfly.tieba.post.api.models.protos.im.ImBlockInfo
import com.huanchengfly.tieba.post.api.models.protos.im.ImError
import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupInfo
import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupMessages
import com.huanchengfly.tieba.post.api.models.protos.im.ImMessage
import com.huanchengfly.tieba.post.api.models.protos.im.ImUser
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoRequest
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoResponse
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoResponseData
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class ImSessionTest {
    private val cipher = ImCipher(ByteArray(32) { it.toByte() })
    private val server = MockWebServer()
    private var loginResponse = UpdateClientInfoResponse(
        data_ = UpdateClientInfoResponseData(
            groupInfo = listOf(
                ImGroupInfo(groupId = 8, groupType = 8),
                ImGroupInfo(groupId = 77, groupType = 6, lastMsgId = 12)
            ),
            userInfo = ImUser(userId = 1)
        )
    )
    private var sendResponse =
        CommitPersonalMsgResponse(data_ = CommitPersonalMsgResponseData(msgId = 13))

    private val messageServer = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            val request = ImPacket.decode(bytes, cipher)
            fun answer(body: ByteArray, encrypted: Boolean = true) = webSocket.send(
                ImPacket(request.command, request.requestId, body)
                    .encode(cipher.takeIf { encrypted })
            )
            when (request.command) {
                1001 -> {
                    assertEquals(0x08, bytes[0].toInt())
                    val data = UpdateClientInfoRequest.ADAPTER.decode(request.body).data_!!
                    assertEquals("test", data.bduss)
                    assertEquals(256, data.secretKey.size)
                    answer(loginResponse.encode(), encrypted = false)
                }

                202003 -> {
                    val cursor =
                        GetGroupMsgRequest.ADAPTER.decode(request.body).data_!!.groupMids.single()
                    val messages = listOf(12L, 11L).filter { it > cursor.lastMsgId }
                    answer(
                        GetGroupMsgResponse(
                            data_ = GetGroupMsgResponseData(
                                listOf(
                                    ImGroupMessages(
                                        ImGroupInfo(groupId = cursor.groupId),
                                        messages.map { ImMessage(msgId = it) }
                                    )
                                )
                            )
                        ).encode()
                    )
                    webSocket.send(ImPacket(202006, 0, ByteArray(0)).encode(cipher))
                }

                205001 -> {
                    val data = CommitPersonalMsgRequest.ADAPTER.decode(request.body).data_!!
                    if (data.content == "disconnect") {
                        webSocket.close(1001, null)
                    } else {
                        assertEquals("你好", data.content)
                        assertEquals(1, data.msgType)
                        answer(sendResponse.encode())
                    }
                }
            }
        }
    }

    @Before
    fun setUp() {
        server.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(messageServer)
                .addHeader("Sec-WebSocket-Extensions", "im_version=2.3")
                .build()
        )
        server.start()
    }

    @After
    fun tearDown() = server.close()

    private suspend fun open() =
        ImSession.open("test", server.url("/").toString(), cipher = cipher)

    @Test
    fun `logs in and fetches messages in order`() = runBlocking {
        open().use { session ->
            assertEquals(
                listOf("im_version=2.3"),
                server.takeRequest().headers.values("Sec-WebSocket-Extensions")
            )
            assertEquals(77L, session.mailboxes.single().groupId)
            assertEquals(listOf(11L, 12L), session.fetch(77, 0).msgList.map { it.msgId })
            assertEquals(listOf(12L), session.fetch(77, 11).msgList.map { it.msgId })
        }
    }

    @Test
    fun `reports news`() = runBlocking {
        open().use { session ->
            assertFalse(session.awaitNotice(50))
            session.fetch(77, 0)
            assertTrue(session.awaitNotice(5_000))
        }
    }

    @Test
    fun `sends texts`() = runBlocking {
        open().use { session -> assertEquals(13L, session.sendText(5, "你好", 1)) }
    }

    @Test
    fun `reports refused messages`() = runBlocking {
        sendResponse = CommitPersonalMsgResponse(
            data_ = CommitPersonalMsgResponseData(blockInfo = ImBlockInfo(9, "对方不接收私信"))
        )
        open().use { session ->
            val error = assertThrows(ImServerException::class.java) {
                runBlocking { session.sendText(5, "你好", 1) }
            }
            assertEquals("对方不接收私信", error.message)
        }
    }

    @Test
    fun `reports a refused login`() {
        loginResponse = UpdateClientInfoResponse(error = ImError(110000, "未登录"))
        val error = assertThrows(ImServerException::class.java) { runBlocking { open() } }
        assertEquals(110000, error.code)
    }

    @Test
    fun `everything fails once the connection is gone`() = runBlocking {
        open().use { session ->
            assertThrows(IOException::class.java) {
                runBlocking { session.sendText(5, "disconnect", 1) }
            }
            assertThrows(IOException::class.java) { runBlocking { session.awaitNotice(5_000) } }
            assertThrows(IOException::class.java) { runBlocking { session.fetch(77, 0) } }
        }
        Unit
    }
}
