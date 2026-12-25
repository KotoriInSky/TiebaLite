package com.huanchengfly.tieba.post.ui.page.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageArrivalsTest {
    private val arrivals = MessageArrivals()

    private fun update(vararg keys: Long, isFollowing: Boolean = true) =
        arrivals.update(keys.toList(), isFollowing)

    @Test
    fun `the first messages do not arrive`() {
        assertFalse(update())
        assertFalse(update(3, 2, 1))
        assertEquals(0, arrivals.takeCount())
        assertFalse(arrivals.takeAnimation(3))
    }

    @Test
    fun `new messages are animated once`() {
        update(2, 1)
        assertTrue(update(4, 3, 2, 1))
        assertEquals(2, arrivals.takeCount())
        assertEquals(0, arrivals.takeCount())
        assertTrue(arrivals.takeAnimation(4))
        assertFalse(arrivals.takeAnimation(4))
        assertFalse(arrivals.takeAnimation(2))
    }

    @Test
    fun `older messages are not new`() {
        update(5, 4)
        assertFalse(update(5, 4, 3, 2))
        assertEquals(0, arrivals.takeCount())
        assertFalse(arrivals.takeAnimation(3))
    }

    @Test
    fun `counts but does not animate out of sight`() {
        update(1)
        update(2, 1, isFollowing = false)
        update(3, 2, 1, isFollowing = false)
        assertFalse(arrivals.isFollowing)
        assertEquals(2, arrivals.takeCount())
        assertFalse(arrivals.takeAnimation(3))
    }

    @Test
    fun `does not animate a flood`() {
        update(1)
        assertTrue(update(9, 8, 7, 6, 5, 4, 3, 2, 1))
        assertEquals(8, arrivals.takeCount())
        assertFalse(arrivals.takeAnimation(9))
    }

    @Test
    fun `survives the loss of the newest message`() {
        update(3, 2, 1)
        assertFalse(update(2, 1))
        assertTrue(update(4, 2, 1))
        assertEquals(1, arrivals.takeCount())
    }

    @Test
    fun `another list is not an addition`() {
        update(2, 1)
        assertFalse(update(12, 11))
        assertEquals(0, arrivals.takeCount())
    }
}
