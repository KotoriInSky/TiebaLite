package com.huanchengfly.tieba.post.api.im

import com.huanchengfly.tieba.post.api.models.protos.channel.LcmResponse
import com.huanchengfly.tieba.post.api.models.protos.channel.RpcData
import com.huanchengfly.tieba.post.api.models.protos.channel.RpcMeta
import com.huanchengfly.tieba.post.api.models.protos.channel.RpcNotifyMeta
import com.huanchengfly.tieba.post.api.models.protos.channel.RpcResponseMeta
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.Buffer
import okio.ByteString.Companion.decodeHex
import okio.GzipSink
import okio.buffer
import okio.sink
import okio.source
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class ChannelConnectionTest {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val requests = CopyOnWriteArrayList<Pair<Long, JsonObject>>()
    private val answers = ConcurrentHashMap(
        mapOf(
            50L to """{"err_code": 0, "uk": 11, "trigger_id": [22], "role": 3}""",
            185L to """{"err_code": 0, "msgid": 5}"""
        )
    )
    private var passError = 0

    @After
    fun stop() = server.close()

    private fun serve() = thread(isDaemon = true) {
        runCatching {
            server.accept().use { socket ->
                val source = socket.source().buffer()
                val sink = socket.sink().buffer()
                while (true) {
                    val packet = ChannelPacket.read(source)
                    val request = packet.meta.request!!
                    var compressType = 0
                    val payload = if (request.serviceId == 1L) {
                        val lcm = RpcData.ADAPTER.decode(packet.payload).lcmRequest!!
                        assertEquals("pass", lcm.token)
                        RpcData(lcmResponse = LcmResponse(lcm.logId, passError, "no", 60_000)).encode()
                    } else {
                        val body = Json.parseToJsonElement(packet.payload.decodeToString())
                        requests += request.methodId to body.jsonObject
                        val answer = answers[request.methodId] ?: """{"err_code": 0}"""
                        if (answer == "hang up") return@use
                        compressType = 1
                        val buffer = Buffer()
                        GzipSink(buffer).buffer().use { it.writeUtf8(answer) }
                        buffer.readByteArray()
                    }
                    // News can come at any time
                    ChannelPacket(
                        RpcMeta(notify = RpcNotifyMeta(3, 196, request.logId)), ByteArray(3)
                    ).write(sink)
                    val response = RpcResponseMeta(request.serviceId, request.methodId, request.logId)
                    ChannelPacket(
                        RpcMeta(response = response, compressType = compressType), payload
                    ).write(sink)
                }
            }
        }
    }

    private suspend fun open(): ChannelConnection {
        serve()
        return ChannelConnection.open(ChannelPass("pass", "unused", 1), "bduss", "device") { _, _ ->
            Socket(server.inetAddress, server.localPort)
        }
    }

    @Test
    fun `writes the header the server expects`() {
        val buffer = Buffer()
        val packet = ChannelPacket(RpcMeta(correlationId = 5), byteArrayOf(9))
        packet.write(buffer)
        assertEquals("6c637001" + "00000003" + "00000002" + "2005" + "09", buffer.snapshot().hex())
        assertArrayEquals(byteArrayOf(9), ChannelPacket.read(buffer).payload)
        assertThrows(IOException::class.java) {
            ChannelPacket.read(Buffer().write("6c6370017fffffff00000001".decodeHex()))
        }
    }

    @Test
    fun `logs in, joins and sends`() = runBlocking {
        open().use {
            it.logIn()
            it.join(7)
            it.send(7, "key", "content")
            it.quit(7)
        }
        assertEquals(listOf(50L, 201L, 185L, 202L), requests.map { it.first })
        val (login, join, send) = requests.map { it.second }
        fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content
        assertEquals("bduss", login.text("token"))
        assertEquals("7", join.text("mcast_id"))
        assertEquals("11", join.text("uk"))
        assertEquals("22", send.text("origin_id"))
        assertEquals("3", send.text("role"))
        assertEquals("81", send.text("type"))
        assertEquals("content", send.text("content"))
        assertEquals("key", send.text("msg_key"))
        // Must never be made up
        assertFalse("app_safe_ext" in send)
        assertFalse("client_identifier" in login)
    }

    @Test
    fun `reports the reason of a refusal`() {
        answers[185] = """{"err_code": 1204, "msg": "internal", "display_tips": true, "tips": "慢点"}"""
        runBlocking {
            open().use { connection ->
                val error = runCatching { connection.send(7, "key", "content") }.exceptionOrNull()
                assertEquals(1204, (error as ChannelServerException).code)
                assertEquals("慢点", error.message)
                assertTrue(connection.isOpen)
            }
        }
    }

    @Test
    fun `notices a lost connection`() = runBlocking {
        answers[185] = "hang up"
        open().use { connection ->
            val error = runCatching { connection.send(7, "key", "content") }.exceptionOrNull()
            assertTrue("$error", error is IOException)
            assertFalse(connection.isOpen)
        }
        assertEquals(1, requests.size)
    }

    @Test
    fun `needs a valid pass`() {
        passError = 2001
        val error = assertThrows(ChannelServerException::class.java) { runBlocking { open() } }
        assertEquals(2001, error.code)
    }
}
