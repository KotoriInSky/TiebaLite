package com.huanchengfly.tieba.post.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AutoSignScheduleTest {
    private fun time(year: Int, month: Int, day: Int, hour: Int, minute: Int): Calendar =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute)
        }

    @Test
    fun runsTodayBeforeTheChosenTime() {
        val now = time(2026, Calendar.MARCH, 5, 8, 59)
        assertFalse(AutoSignSchedule.isPassedToday("09:00", now))
        assertEquals(
            time(2026, Calendar.MARCH, 5, 9, 0).timeInMillis,
            AutoSignSchedule.nextTrigger("09:00", now)
        )
    }

    @Test
    fun runsTomorrowAfterTheChosenTime() {
        val now = time(2026, Calendar.DECEMBER, 31, 9, 0)
        assertTrue(AutoSignSchedule.isPassedToday("09:00", now))
        assertEquals(
            time(2027, Calendar.JANUARY, 1, 9, 0).timeInMillis,
            AutoSignSchedule.nextTrigger("09:00", now)
        )
    }

    @Test
    fun toleratesInvalidTime() {
        val now = time(2026, Calendar.MARCH, 5, 1, 0)
        val expected = time(2026, Calendar.MARCH, 5, 9, 0).timeInMillis
        assertEquals(expected, AutoSignSchedule.nextTrigger(null, now))
        assertEquals(expected, AutoSignSchedule.nextTrigger("", now))
    }

    @Test
    fun sameDayOfAnotherMonthIsAnotherDay() {
        assertNotEquals(
            AutoSignSchedule.dayKey(time(2026, Calendar.MARCH, 5, 1, 0)),
            AutoSignSchedule.dayKey(time(2026, Calendar.APRIL, 5, 1, 0))
        )
    }
}
