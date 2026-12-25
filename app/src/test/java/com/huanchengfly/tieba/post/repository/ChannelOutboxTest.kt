package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.im.ChannelServerException
import com.huanchengfly.tieba.post.repository.OutgoingChannelMessage.Status
import com.huanchengfly.tieba.post.ui.page.chat.ChannelMessage
import com.huanchengfly.tieba.post.ui.page.chat.ChannelSender
import com.huanchengfly.tieba.post.ui.page.chat.ChannelUiState
import com.huanchengfly.tieba.post.ui.page.chat.ChatContent
import com.huanchengfly.tieba.post.ui.page.chat.parseChannelEvent
import com.huanchengfly.tieba.post.ui.page.chat.withOutgoing
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ChannelOutboxTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private val author = ChannelAuthor(1, "me", "portrait")
    private val access = ChannelAccess(canTalk = true, role = 2, level = 9, forumId = 5)
    private val sent = ArrayList<OutgoingChannelMessage>()
    private var answer = CompletableDeferred<Unit>()

    private fun outbox(patienceMillis: Long = 60_000) = ChannelOutbox(scope, patienceMillis) {
        sent += it
        answer.await()
    }

    private val ChannelOutbox.only get() = messages.value.single()

    @After
    fun stop() = scope.cancel()

    @Test
    fun `keeps a message until it is in the history`() {
        val outbox = outbox()
        outbox.add(7, author, access, "hello")
        assertEquals(Status.Sending, outbox.only.status)
        answer.complete(Unit)
        assertEquals(Status.Accepted, outbox.only.status)
        outbox.confirm(setOf("another"))
        assertEquals(1, outbox.messages.value.size)
        outbox.confirm(setOf(outbox.only.key))
        assertTrue(outbox.messages.value.isEmpty())
    }

    @Test
    fun `mentions a message that does not show up`() = runBlocking {
        val outbox = outbox(patienceMillis = 10)
        answer.complete(Unit)
        outbox.add(7, author, access, "hello")
        withTimeout(5_000) { outbox.messages.first { it.single().status == Status.Missing } }
        assertEquals(1, sent.size)
    }

    @Test
    fun `sends again only on request and with the same key`() {
        val outbox = outbox()
        outbox.add(7, author, access, "hello")
        // Still on its way
        outbox.resend(outbox.only.key)
        assertEquals(1, sent.size)

        answer.completeExceptionally(ChannelServerException(22, "no"))
        assertEquals(Status.Refused, outbox.only.status)
        assertEquals("no", outbox.only.error?.message)
        assertEquals(1, sent.size)

        answer = CompletableDeferred()
        outbox.resend(outbox.only.key)
        outbox.resend(outbox.only.key)
        assertEquals(2, sent.size)
        assertEquals(sent[0].key, sent[1].key)
        assertEquals(sent[0].content, sent[1].content)
        assertNull(outbox.only.error)

        answer.completeExceptionally(IOException("timeout"))
        assertEquals(Status.Unanswered, outbox.only.status)

        answer = CompletableDeferred()
        outbox.resend(outbox.only.key)
        answer.completeExceptionally(MessageNotSentException("offline"))
        assertEquals(Status.Unsent, outbox.only.status)
        outbox.discard(outbox.only.key)
        assertTrue(outbox.messages.value.isEmpty())
    }

    @Test
    fun `every message has its own key and ID`() {
        val outbox = outbox()
        repeat(2) { outbox.add(7, author, access, "same") }
        val (second, first) = outbox.messages.value
        assertNotEquals(first.key, second.key)
        assertNotEquals(first.localId, second.localId)
    }

    @Test
    fun `writes what the history can read`() {
        val text = "\"quoted\"\n#(呵呵) & 50%"
        val content = channelTextContent(7, author, access, text)
        val event = parseChannelEvent(buildJsonObject {
            put("msgid", 5)
            put("msg_key", "key")
            put("content", content)
        }, 0)
        assertEquals(listOf(ChatContent.Text(text)), event?.message?.contents)
        assertEquals(ChannelSender(1, "me", "portrait", level = 9), event?.message?.sender)
    }

    @Test
    fun `a message keeps its place when it arrives`() {
        val outbox = outbox()
        outbox.add(7, author, access, "hello")
        val message = outbox.only
        val older = ChannelMessage(4, "key4", 4, null, emptyList())
        val arrived = ChannelMessage(5, message.key, 5, null, emptyList())

        val before = ChannelUiState(messages = persistentListOf(older))
        assertEquals(listOf(message.localId, 4L), before.withOutgoing(listOf(message)).map { it.id })

        // Both know the message for a moment
        val after = ChannelUiState(
            messages = persistentListOf(arrived, older),
            localIds = persistentMapOf(message.key to message.localId)
        )
        val entries = after.withOutgoing(listOf(message))
        assertEquals(listOf(message.localId, 4L), entries.map { it.id })
        assertNull(entries.first().outgoing)
    }

    @Test
    fun `reads who may talk`() {
        fun parse(json: String) = parseChannelAccess(Json.parseToJsonElement(json))

        val allowed = parse(
            """{"basic_info": {"forum_id": "5"}, "mask_info": [],
                "user_info": {"identity_role": "2", "forum_level": 9, "is_can_talk": 1}}"""
        )
        assertEquals(access, allowed)

        val decorated = parse(
            """{"user_info": {"bubble_info": {"id": 3}, "main_data": [], "second_data": null,
                "feed_head": "x"}}"""
        )!!.appearance
        assertEquals(setOf("bubble_info", "main_data"), decorated.keys)
        val content = channelTextContent(7, author, ChannelAccess(true, appearance = decorated), "")
        fun JsonElement.inside(name: String) =
            Json.parseToJsonElement(jsonObject.getValue(name).jsonPrimitive.content)
        val extra = Json.parseToJsonElement(content).inside("text").inside("ext").jsonObject
        assertEquals(decorated["bubble_info"], extra["bubble_info"])

        val masked = parse("""{"user_info": {}, "mask_info": [{"mask_type": 7011, "content": "5级"}]}""")
        assertFalse(masked!!.canTalk)
        assertEquals("5级", masked.reason)

        val refused = parse("""{"user_info": {"is_can_talk": "0", "cannot_talk_text": "no"}}""")
        assertFalse(refused!!.canTalk)
        assertEquals("no", refused.reason)

        assertNull(parse("[]"))
        assertNull(parseChannelAccess(null))
    }
}
