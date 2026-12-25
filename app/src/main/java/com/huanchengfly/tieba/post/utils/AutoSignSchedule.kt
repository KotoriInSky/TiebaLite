package com.huanchengfly.tieba.post.utils

import java.util.Calendar

/** Time calculations for the daily automatic sign-in. */
object AutoSignSchedule {
    private const val DEFAULT_HOUR = 9

    /** Identifies a day, also across months and years. */
    fun dayKey(now: Calendar): Int = now[Calendar.YEAR] * 1000 + now[Calendar.DAY_OF_YEAR]

    /** @param time time of day as "HH:mm" */
    fun isPassedToday(time: String?, now: Calendar): Boolean =
        !today(time, now).after(now)

    /** The next moment with this time of day that is not over yet. */
    fun nextTrigger(time: String?, now: Calendar): Long =
        today(time, now)
            .apply { if (!after(now)) add(Calendar.DAY_OF_YEAR, 1) }
            .timeInMillis

    private fun today(time: String?, now: Calendar): Calendar {
        val parts = time.orEmpty().split(":")
        return (now.clone() as Calendar).apply {
            this[Calendar.HOUR_OF_DAY] = parts.getOrNull(0)?.toIntOrNull() ?: DEFAULT_HOUR
            this[Calendar.MINUTE] = parts.getOrNull(1)?.toIntOrNull() ?: 0
            this[Calendar.SECOND] = 0
            this[Calendar.MILLISECOND] = 0
        }
    }
}
