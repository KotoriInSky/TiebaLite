package com.huanchengfly.tieba.post.ui.page.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageArrivalsTest {
    private val arrivals = MessageArrivals()

    private fun update(
        vararg keys: Long,
        isFollowing: Boolean = true,
        isCaughtUp: Boolean = true,
        hasSpace: Boolean = false,
        own: Long? = null,
    ) = arrivals.update(keys.toList(), isFollowing, isCaughtUp, hasSpace) { it == own }

    private fun assertOnlyMentioned() {
        assertFalse(arrivals.isMoving)
        assertFalse(arrivals.staysAtBottom)
    }

    private fun assertSimplyThere(vararg keys: Long) {
        assertFalse(arrivals.isMoving)
        assertTrue(arrivals.staysAtBottom)
        keys.forEach { assertFalse(arrivals.takeGrowth(it)) }
    }

    @Test
    fun `the first messages do not arrive`() {
        assertFalse(update())
        assertFalse(update(3, 2, 1))
        assertEquals(0, arrivals.takeCount())
        assertEquals(0, arrivals.revision)
        assertOnlyMentioned()
    }

    @Test
    fun `the list moves to new messages`() {
        update(2, 1)
        assertTrue(update(4, 3, 2, 1))
        assertTrue(arrivals.isMoving)
        assertFalse(arrivals.staysAtBottom)
        // Only one of the two movements at a time
        assertFalse(arrivals.takeGrowth(4))
        assertEquals(2, arrivals.takeCount())
        assertEquals(0, arrivals.takeCount())
    }

    @Test
    fun `new messages grow once where there is space`() {
        update(2, 1)
        update(4, 3, 2, 1, hasSpace = true)
        assertFalse(arrivals.isMoving)
        assertTrue(arrivals.staysAtBottom)
        assertTrue(arrivals.takeGrowth(4))
        assertFalse(arrivals.takeGrowth(4))
        assertTrue(arrivals.takeGrowth(3))
        assertFalse(arrivals.takeGrowth(2))
    }

    @Test
    fun `missed messages are simply there`() {
        update(2, 1)
        update(3, 2, 1, isCaughtUp = false)
        assertSimplyThere(3)
        update(4, 3, 2, 1, isCaughtUp = false, hasSpace = true)
        assertSimplyThere(4)
    }

    @Test
    fun `older messages are not new`() {
        update(5, 4)
        assertFalse(update(5, 4, 3, 2))
        assertEquals(0, arrivals.takeCount())
        assertEquals(0, arrivals.revision)
    }

    @Test
    fun `only mentions messages while scrolled up`() {
        update(1)
        update(2, 1, isFollowing = false)
        assertOnlyMentioned()
        update(3, 2, 1, isFollowing = false, isCaughtUp = false)
        assertOnlyMentioned()
        assertFalse(arrivals.takeGrowth(3))
        assertEquals(2, arrivals.takeCount())
    }

    @Test
    fun `goes to an own message from anywhere`() {
        update(1)
        update(-1, 1, isFollowing = false, isCaughtUp = false, own = -1)
        assertTrue(arrivals.isMoving)
    }

    @Test
    fun `an unsent message does not pull the list down for others`() {
        update(-1, 1)
        assertTrue(update(-1, 2, 1, isFollowing = false, own = -1))
        assertOnlyMentioned()
        assertEquals(1, arrivals.takeCount())
    }

    @Test
    fun `grows above an unsent message`() {
        update(-1, 1)
        assertTrue(update(-1, 2, 1, own = -1))
        assertFalse(arrivals.isMoving)
        assertTrue(arrivals.staysAtBottom)
        assertTrue(arrivals.takeGrowth(2))
    }

    @Test
    fun `a flood does not grow`() {
        update(1)
        assertTrue(update(9, 8, 7, 6, 5, 4, 3, 2, 1, hasSpace = true))
        assertEquals(8, arrivals.takeCount())
        assertSimplyThere(9, 2)
    }

    @Test
    fun `every arrival counts as a change`() {
        update(1)
        update(2, 1)
        update(2, 1)
        assertEquals(1, arrivals.revision)
        update(3, 2, 1)
        assertEquals(2, arrivals.revision)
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
