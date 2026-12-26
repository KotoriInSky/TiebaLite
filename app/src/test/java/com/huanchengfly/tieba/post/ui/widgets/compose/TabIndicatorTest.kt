package com.huanchengfly.tieba.post.ui.widgets.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabIndicatorTest {
    private val centers = listOf(50f, 150f, 300f)

    private fun bounds(position: Float) = tabIndicatorBounds(position, centers, 20f)

    @Test
    fun `rests in the middle of the tab`() {
        assertEquals(40f to 60f, bounds(0f))
        assertEquals(140f to 160f, bounds(1f))
        assertEquals(290f to 310f, bounds(2f))
    }

    @Test
    fun `stretches on the way but never goes back`() {
        val steps = (0..200).map { bounds(it / 100f) }
        steps.zipWithNext { (left, right), (nextLeft, nextRight) ->
            assertTrue(nextLeft >= left && nextRight >= right)
            // No jump where one tab ends and the next begins
            assertTrue(nextLeft - left < 4f && nextRight - right < 4f)
        }
        assertTrue(steps.all { (left, right) -> right - left >= 19.99f })
        assertEquals(75f - 10f to 125f + 10f, bounds(0.5f))
    }

    @Test
    fun `stays within the tabs`() {
        assertEquals(bounds(0f), bounds(-0.3f))
        assertEquals(bounds(2f), bounds(2.4f))
        assertEquals(40f to 60f, tabIndicatorBounds(1f, listOf(50f), 20f))
    }
}
