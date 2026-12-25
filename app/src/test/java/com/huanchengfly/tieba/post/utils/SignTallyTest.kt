package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.models.SignDataBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignTallyTest {
    private fun forum(id: Int, level: Int) = SignDataBean("forum$id", "$id", "user", "tbs", level)

    @Test
    fun reportsWhatHappened() {
        assertEquals(SignTally.Outcome.NOTHING_TO_SIGN, SignTally(0).outcome)
        assertEquals(SignTally.Outcome.ALL_SIGNED, SignTally(2).withSigned(2).outcome)
        assertEquals(
            SignTally.Outcome.ALL_FAILED,
            SignTally(2).withFailure("a").withFailure("b").outcome
        )
        val mixed = SignTally(3).withSigned().withFailure("banned").withSigned()
        assertEquals(SignTally.Outcome.SOME_FAILED, mixed.outcome)
        assertEquals(3, mixed.processed)
        assertEquals("banned", mixed.lastError)
    }

    @Test
    fun officialSignSkipsLowLevelsAndIsSplit() {
        val forums = (1..120).map { forum(it, level = 7) } + forum(200, level = 6)
        val batches = officialSignBatches(forums, minLevel = 7)
        assertEquals(listOf(50, 50, 20), batches.map { it.size })
        assertTrue(batches.flatten().none { it.forumId == "200" })
    }

    @Test
    fun officialSignSendsNothingWithoutSuitableForums() {
        assertTrue(officialSignBatches(listOf(forum(1, level = 3)), minLevel = 7).isEmpty())
    }
}
