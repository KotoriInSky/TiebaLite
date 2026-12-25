package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupMessages
import com.huanchengfly.tieba.post.api.models.protos.im.ImMessage
import com.huanchengfly.tieba.post.api.models.protos.im.ImUser
import com.huanchengfly.tieba.post.models.database.PrivateMessage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateMessageSyncTest {
    private val me = ImUser(userId = 1, userName = "me")
    private val friend = ImUser(userId = 2, userName = "friend", portrait = "p")

    private fun own(messageId: Long, recordId: Long, content: String = "a") = PrivateMessage(
        account = "1", peerId = 2, messageId = messageId, recordId = recordId,
        outgoing = true, content = content
    )

    @Test
    fun `sorts messages into the conversation with the other side`() {
        val received = ImMessage(
            msgId = 5, userId = 2, toUid = 1, userInfo = friend, toUserInfo = me, createTime = 9
        )
        val message = received.toPrivateMessage("1", unread = true)!!
        assertEquals(2L, message.peerId)
        assertTrue(message.unread && !message.outgoing)
        assertEquals("friend", received.peer("1")?.name)

        val sent = ImMessage(msgId = 6, userId = 1, toUid = 2, userInfo = me, toUserInfo = friend)
        val own = sent.toPrivateMessage("1", unread = true)!!
        assertEquals(2L, own.peerId)
        assertTrue(own.outgoing && !own.unread)
        assertEquals("p", sent.peer("1")?.portrait)
    }

    @Test
    fun `prefers the nickname`() {
        val user = friend.copy(userNameShow = "昵称")
        assertEquals("昵称", ImMessage(userInfo = user).peer("1")?.name)
        assertEquals(user.userName, ImMessage(userInfo = user).peer("1")?.userName)
        assertNull(ImMessage(userInfo = me).peer("1"))
    }

    @Test
    fun `ignores read receipts`() {
        assertNull(ImMessage(msgId = 5, userId = 2, msgType = 22).toPrivateMessage("1", true))
    }

    /** Like the real server: nothing for 0, and only a few messages at once. */
    private fun mailbox(vararg ids: Long): suspend (Long) -> ImGroupMessages = { after ->
        ImGroupMessages(
            msgList = ids.filter { after != 0L && it > after }.take(2).map { ImMessage(msgId = it) }
        )
    }

    @Test
    fun `fetches everything the first time`() = runBlocking {
        val ids = mutableListOf<Long>()
        val positions = mutableListOf<Long>()
        // Real IDs lie far apart
        fetchFollowing(null, mailbox(100, 387_000_000_000, 387_900_000_000, 387_922_990_613)) { messages, position ->
            ids += messages.map { it.msgId }
            positions += position
        }
        assertEquals(listOf(100, 387_000_000_000, 387_900_000_000, 387_922_990_613), ids)
        assertEquals(listOf(387_000_000_000, 387_922_990_613), positions)
    }

    @Test
    fun `an empty mailbox is remembered`() = runBlocking {
        val positions = mutableListOf<Long>()
        fetchFollowing(null, mailbox()) { _, position -> positions += position }
        assertEquals(listOf(1L), positions)
        fetchFollowing(1, mailbox()) { _, position -> positions += position }
        assertEquals(listOf(1L), positions)
        fetchFollowing(1, mailbox(5)) { _, position -> positions += position }
        assertEquals(listOf(1L, 5L), positions)
    }

    @Test
    fun `adds only what is new`() {
        val result = reconcile(listOf(own(5, 1), own(6, 2), own(6, 2)), listOf(own(5, 1)))
        assertEquals(listOf(6L), result.added.map { it.messageId })
        assertTrue(result.confirmed.isEmpty())
    }

    @Test
    fun `recognises what this device sent`() {
        val pending = own(0, 7)
        val result = reconcile(listOf(own(9, 7)), listOf(pending))
        assertTrue(result.added.isEmpty())
        assertSame(pending, result.confirmed.single().first)
        assertEquals(9L, result.confirmed.single().second)
    }

    @Test
    fun `keeps a different message with the same number`() {
        val result = reconcile(listOf(own(9, 7, "other device")), listOf(own(0, 7)))
        assertEquals(1, result.added.size)
        assertTrue(result.confirmed.isEmpty())
    }

    @Test
    fun `numbers follow everything in the conversation`() {
        assertEquals(1L, nextRecordId(emptyList()))
        assertEquals(501L, nextRecordId(listOf(own(5, 3))))
        assertEquals(502L, nextRecordId(listOf(own(5, 3), own(0, 501))))
    }
}
