package com.huanchengfly.tieba.post.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnreadNotifierTest {
    @Test
    fun `the same unread messages are no news`() {
        assertTrue(hasNewMessages(count = 2, lastCount = 0))
        assertFalse(hasNewMessages(count = 2, lastCount = 2))
    }

    @Test
    fun `more messages and messages after reading are news`() {
        assertTrue(hasNewMessages(count = 3, lastCount = 2))
        assertTrue(hasNewMessages(count = 1, lastCount = 5))
    }

    @Test
    fun `nothing unread is no news`() {
        assertFalse(hasNewMessages(count = 0, lastCount = 4))
    }

    @Test
    fun `kinds do not replace each other`() {
        val kinds = UnreadKind.entries
        assertEquals(kinds.size, kinds.map { it.notificationId }.toSet().size)
        assertEquals(kinds.size, kinds.map { it.channelId }.toSet().size)
        assertEquals(kinds.size, kinds.map { it.key }.toSet().size)
    }
}
