package com.huanchengfly.tieba.post.ui.page.chat

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The messages here follow what the official app reads; none of them came from the server. */
class ChannelMessageTest {
    private fun raw(id: Long, text: JsonObject) = buildJsonObject {
        put("msgid", id)
        put("msg_key", "key$id")
        put("type", 80)
        put("from_user", 1)
        put("create_time", 1000 + id)
        put("content", buildJsonObject { put("text", text.toString()) }.toString())
    }

    private fun userMessage(
        contentType: Int,
        body: JsonObject,
        extra: JsonObjectBuilder.() -> Unit = {},
    ) = raw(7, buildJsonObject {
        put("content_type", contentType.toString())
        put("content_body", body.toString())
        put("baidu_uk", UK)
        put("name", "某人")
        put("portrait", "tb.1.abc?t=1700000000")
        put("ext", buildJsonObject {
            put("type", 1)
            put("level", 9)
            put("robot_role", 0)
        }.toString())
        extra()
    })

    private fun service(type: Int, id: Long = 8, info: JsonObjectBuilder.() -> Unit) =
        raw(id, buildJsonObject {
            put("type", 109)
            put("data", buildJsonObject {
                put("service_type", type)
                putJsonObject("service_info", info)
            }.toString())
        })

    private fun JsonObjectBuilder.display(text: String, visible: Int = 1) =
        putJsonObject("msg_conf") {
            put("is_visible", visible)
            put("show_content", text)
        }

    private fun message(raw: JsonObject) = parseChannelEvent(raw, account = 5)?.message

    @Test
    fun `reads a text`() {
        assertEquals(
            ChannelMessage(
                id = 7,
                key = "key7",
                timeSeconds = 1007,
                sender = ChannelSender(123456789, "某人", "tb.1.abc", level = 9),
                contents = listOf(ChatContent.Text("你好#(滑稽)"))
            ),
            message(userMessage(0, buildJsonObject { put("text", "你好#(滑稽)") }))
        )
    }

    @Test
    fun `reads pictures with and without a text`() {
        val image = buildJsonObject {
            put("url", "https://a/big.jpg")
            put("thumbnail", "https://a/small.jpg")
            put("w", 640)
            put("h", 480)
        }
        val picture = ChatContent.Picture("https://a/small.jpg", "https://a/big.jpg", 640, 480)
        assertEquals(listOf(picture), message(userMessage(1, image))?.contents)
        assertEquals(
            listOf(picture, ChatContent.Text("看")),
            message(
                userMessage(84, buildJsonObject {
                    put("text", "看")
                    put("image", image.toString())
                })
            )?.contents
        )
        assertEquals(
            listOf(ChatContent.Picture("https://a/big.jpg", "https://a/big.jpg", 0, 0)),
            message(userMessage(1, buildJsonObject { put("url", "https://a/big.jpg") }))?.contents
        )
    }

    @Test
    fun `reads replies`() {
        val message = message(userMessage(0, buildJsonObject { put("text", "是") }) {
            put("re_data", buildJsonObject {
                put("re_content_type", "1")
                put("re_baidu_uk", UK)
                put("re_nickname", "他")
                put("re_msg_id", "3")
                put("re_content_body", """{"text":"","url":"https://a/b.jpg"}""")
            }.toString())
        })
        assertEquals(
            ChannelQuote(
                123456789, "他", ChatContent.Picture("https://a/b.jpg", "https://a/b.jpg", 0, 0)
            ),
            message?.quote
        )
    }

    @Test
    fun `recognises bots`() {
        val sender = message(userMessage(0, buildJsonObject { put("text", "1") }) {
            putJsonObject("ext") { put("robot_role", 1) }
        })?.sender
        assertEquals(true, sender?.isBot)
        assertEquals(0, sender?.level)
    }

    @Test
    fun `does not fail on unknown or broken content`() {
        val unsupported = listOf(ChatContent.Unsupported)
        assertEquals(unsupported, message(userMessage(77, JsonObject(emptyMap())))?.contents)
        // The server took the picture away
        val blocked = listOf(ChatContent.Picture("", "", 0, 0))
        assertEquals(blocked, message(userMessage(1, JsonObject(emptyMap())))?.contents)
        assertNull(message(buildJsonObject { put("msgid", 1); put("content", "{") }))
        assertNull(message(buildJsonObject { put("msgid", 1); put("content", JsonArray(emptyList())) }))
        assertNull(parseChannelEvent(JsonObject(emptyMap()), 0))
        assertNull(message(raw(1, buildJsonObject { put("type", 109); put("data", "") })))
    }

    @Test
    fun `shows notices only if they are visible`() {
        val shown = message(service(7001) { display("公告更新") })
        assertNull(shown?.sender)
        assertEquals(listOf(ChatContent.Text("公告更新")), shown?.contents)
        assertNull(message(service(7001) { display("公告更新", visible = 0) }))
        assertNull(message(service(7003) { display("设置") }))
    }

    @Test
    fun `shows tips only to whom they are meant for`() {
        fun tip(uk: String?) = message(service(7017) {
            put("msg_content", "提示")
            if (uk != null) putJsonObject("user_to") { put("uk", uk) }
        })
        assertEquals(listOf(ChatContent.Text("提示")), tip(null)?.contents)
        assertNull(tip(UK))
    }

    @Test
    fun `falls back to the text for old apps`() {
        fun unknown(type: Int) = message(service(7999) {
            putJsonObject("msg_conf") {
                put("low_version_type", type)
                put("low_version_content", "请升级")
            }
        })
        assertEquals(listOf(ChatContent.Text("请升级")), unknown(1)?.contents)
        assertNull(unknown(0))
    }

    @Test
    fun `reads shared threads`() {
        val message = message(service(7010) {
            putJsonObject("user_from") {
                put("uk", UK)
                put("username", "某人")
                put("avatar", "tb.1.abc")
            }
            putJsonObject("thread_info") {
                put("id", 99)
                put("title", "标题")
                putJsonObject("forum_info") { put("name", "测试") }
            }
        })
        assertEquals(listOf(ChatContent.SharedThread(99, "标题", "测试")), message?.contents)
        assertEquals(123456789L, message?.sender?.uid)
    }

    @Test
    fun `finds out what was withdrawn`() {
        val recalled = parseChannelEvent(service(7002) {
            put("recall_msgid", 3)
            put("recall_msgkey", "key3")
            put("recall_msg", buildJsonArray { add(buildJsonObject { put("4", "key4") }) })
            display("管理员撤回了一条消息")
        }, 0)
        assertEquals(
            listOf(ChannelEvent.Withdrawn(3, "key3"), ChannelEvent.Withdrawn(4, "")),
            recalled?.withdrawn
        )
        assertEquals(listOf(ChatContent.Text("管理员撤回了一条消息")), recalled?.message?.contents)

        val deleted = parseChannelEvent(service(7025) {
            putJsonObject("obj_msg_info") { put("msg_id", "5"); put("msg_key", "key5") }
        }, 0)
        assertEquals(listOf(ChannelEvent.Withdrawn(5, "key5")), deleted?.withdrawn)
        assertNull(deleted?.message)
    }

    @Test
    fun `decodes user IDs`() {
        assertEquals(1L, decodeUserId("WwsmfX8i6mnIQU9u1amzYQ"))
        assertEquals(1234567890L, decodeUserId("J5lKUi5hb4wDg04lLRwjAg"))
        assertEquals(0L, decodeUserId(""))
        assertEquals(0L, decodeUserId("not a user"))
    }

    @Test
    fun `encodes user IDs`() {
        assertEquals("WwsmfX8i6mnIQU9u1amzYQ", encodeUserId(1))
        assertEquals("J5lKUi5hb4wDg04lLRwjAg", encodeUserId(1234567890))
    }

    private companion object {
        /** 123456789 */
        const val UK = "ru79Dd_Vb1J4qiBxw5rfZQ"
    }
}
