package com.huanchengfly.tieba.post.ui.widgets.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SmoothScrollTest {
    private val frame = 1 / 60f
    private val maxVelocity = 16_000f

    /** Velocities until the distance is covered */
    private fun run(distance: Float, change: (left: Float) -> Float = { it }): List<Float> {
        var left = distance
        var velocity = 0f
        val velocities = mutableListOf<Float>()
        while (abs(left) >= 1f && velocities.size < 600) {
            velocity = nextScrollVelocity(velocity, change(left), frame, maxVelocity)
            velocities += velocity
            left = if (abs(velocity * frame) >= abs(left)) 0f else left - velocity * frame
        }
        return velocities
    }

    @Test
    fun `arrives soon from anywhere`() {
        listOf(30f, 500f, 2_000f, 8_000f, -2_000f).forEach {
            val seconds = run(it).size * frame
            assertTrue("$it took $seconds", seconds < 1.3f)
        }
    }

    @Test
    fun `speeds up once and slows down once`() {
        val velocities = run(3_000f)
        val fastest = velocities.indexOf(velocities.max())
        assertEquals(velocities.take(fastest + 1).sorted(), velocities.take(fastest + 1))
        assertEquals(velocities.drop(fastest).sortedDescending(), velocities.drop(fastest))
    }

    @Test
    fun `never turns back`() {
        assertTrue(run(3_000f).all { it > 0 })
        assertTrue(run(-3_000f).all { it < 0 })
    }

    @Test
    fun `does not jerk when the guess was wrong`() {
        // Twice as far as it seemed until the item came into view
        val velocities = run(4_000f) { if (it > 2_000f) it / 2 else it }
        val largest = velocities.zipWithNext { a, b -> abs(b - a) }.max()
        assertTrue("$largest", largest < maxVelocity * 0.5f)
        assertTrue(velocities.all { it > 0 })
    }
}
