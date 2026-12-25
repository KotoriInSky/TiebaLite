package com.huanchengfly.tieba.post.api.im

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class ChannelMessageApiTest {
    private val server = MockWebServer()
    private val api by lazy { ChannelMessageApi(server.url("/").toString(), OkHttpClient()) }

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun fetch() = runBlocking { api.fetch("test", "device", 7, 1, Long.MAX_VALUE, 60) }

    private fun answer(body: String) = server.enqueue(MockResponse.Builder().body(body).build())

    @Test
    fun `signs the sorted parameters`() {
        val signed = ChannelMessageApi.signed(
            mapOf("count" to JsonPrimitive(-20), "appid" to JsonPrimitive(1))
        )
        // md5("appid=1count=-20")
        assertEquals(SIGN, signed.getValue("sign").jsonPrimitive.content)
    }

    @Test
    fun `asks for a range of messages`() {
        answer("""{"err_code": 0, "messages": [{"msgid": 5}], "has_more": false}""")
        assertEquals(5L, fetch().single().getValue("msgid").jsonPrimitive.long)

        val request = server.takeRequest()
        assertEquals("/rest/3.0/im/fetch_mcast_msg_client", request.url.encodedPath)
        assertEquals("BDUSS=test", request.headers["Cookie"])
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(7L, body.getValue("mcast_id").jsonPrimitive.long)
        assertEquals(Long.MAX_VALUE, body.getValue("msgid_end").jsonPrimitive.long)
        assertEquals(-60L, body.getValue("count").jsonPrimitive.long)
        assertTrue("sign" in body)
    }

    @Test
    fun `reports what the server refuses`() {
        // What it really answers without a login
        answer("""{"err_code": 430, "err_msg": "param invalid: param bduss error", "messages": null}""")
        val error = assertThrows(ChannelServerException::class.java) { fetch() }
        assertEquals(430, error.code)
        assertEquals("param invalid: param bduss error", error.message)
    }

    @Test
    fun `an empty channel is not an error`() {
        answer("""{"err_code": 0, "messages": null}""")
        assertTrue(fetch().isEmpty())
    }

    @Test
    fun `fails on something other than JSON`() {
        answer("<html>")
        assertThrows(IOException::class.java) { fetch() }
    }

    @Test
    fun `asks for a connection`() = runBlocking {
        val servers = """{"protocol": "quic", "domain": "q.baidu.com", "port": "1", "version": "1"},
            {"protocol": "tls", "domain": "baidu.com.example.org", "port": "2"},
            {"protocol": "tls", "domain": "common.lcs.baidu.com", "port": "443"}"""
        answer("""{"error_code": "0", "token": "pass", "protocols": [$servers]}""")
        assertEquals(ChannelPass("pass", "common.lcs.baidu.com", 443), api.requestPass("device"))
        val request = server.takeRequest()
        assertEquals("/rest/5.0/generate_lcm_token", request.url.encodedPath)
        assertEquals(null, request.headers["Cookie"])

        answer("""{"error_code": "0", "token": "pass"}""")
        assertEquals(ChannelPass("pass", "lcs.baidu.com", 443), api.requestPass("device"))
    }

    @Test
    fun `does not call a refusal a success`() {
        // Seen on 2026-12-25
        answer("""{"error_code": 1507, "error_msg": "success"}""")
        val error = assertThrows(ChannelServerException::class.java) {
            runBlocking { api.enter("test", "device", 7) }
        }
        assertEquals(1507, error.code)
        assertEquals("", error.message)
    }

    @Test
    fun `enters and leaves a channel`() = runBlocking {
        repeat(2) { answer("""{"error_code": 0, "error_msg": "ok"}""") }
        api.enter("test", "device", 7)
        api.exit("test", "device", 7)
        for (name in listOf("enter", "exit")) {
            val request = server.takeRequest()
            assertEquals("/rest/3.0/im/chatroom/${name}_chatroom_client", request.url.encodedPath)
            assertEquals("BDUSS=test", request.headers["Cookie"])
            val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
            assertEquals(7L, body.getValue("room_id").jsonPrimitive.long)
            val fields = body.mapValues { it.value.jsonPrimitive.content }
            assertEquals(ChannelMessageApi.sign(fields - "sign"), fields["sign"])
        }
    }

    @Test
    fun `an answer without a code is not a success`() {
        answer("{}")
        assertThrows(IOException::class.java) {
            runBlocking { api.enter("test", "device", 7) }
        }
    }

    private companion object {
        const val SIGN = "c1074597a5b8fdda09b0838e6482f1c6"
    }
}
