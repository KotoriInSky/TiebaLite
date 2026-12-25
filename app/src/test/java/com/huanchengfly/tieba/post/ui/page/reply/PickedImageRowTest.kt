package com.huanchengfly.tieba.post.ui.page.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PickedImageRowTest {
    /** Distance left after [total] ms in frames of [frame] ms. */
    private fun distanceLeft(frame: Float, total: Float): Float {
        var left = 1000f
        repeat((total / frame).toInt()) { left -= left * followFraction(frame) }
        return left
    }

    @Test
    fun `the row is as fast on every display`() {
        assertEquals(distanceLeft(16f, 160f), distanceLeft(8f, 160f), 1f)
    }

    @Test
    fun `the end is reached in time and never passed`() {
        assertTrue(distanceLeft(8f, 600f) in 0f..1f)
        assertTrue(followFraction(5_000f) <= 1f)
        assertEquals(0f, followFraction(0f), 0f)
    }
}
