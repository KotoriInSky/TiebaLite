package com.huanchengfly.tieba.post.api.models.protos

import com.huanchengfly.tieba.post.api.models.protos.addPollPost.AddPollPostResponse
import com.huanchengfly.tieba.post.api.models.protos.addPollPost.AddPollPostResponseData
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.repository.throwIfFailed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PollExtensionsTest {
    private val poll = PollInfo(
        total_num = 3,
        total_poll = 4,
        options = listOf(PollOption(id = 1, num = 1), PollOption(id = 2, num = 3))
    )

    @Test
    fun voteUpdatesCountsOnce() {
        val voted = poll.withVote(setOf(1, 2))
        assertTrue(voted.isVoted)
        assertEquals(setOf(1, 2), voted.votedOptionIds)
        assertEquals(4L, voted.total_num)
        assertEquals(6L, voted.total_poll)
        assertEquals(listOf(2L, 4L), voted.options.map { it.num })
        assertEquals(voted, voted.withVote(setOf(1)))
    }

    @Test
    fun twoSidedPollIsSupported() {
        val twoSided = PollInfo(
            two_options = ProsAndConsInfo(PollOption(id = 1, num = 1), PollOption(id = 2, num = 1))
        )
        assertEquals(listOf(1, 2), twoSided.choices.map { it.id })
        assertEquals(2L, twoSided.withVote(setOf(1)).choices.first().num)
    }

    @Test
    fun calculatesShare() {
        assertEquals(0.75f, poll.shareOf(poll.options[1]), 0f)
        assertEquals(0f, PollInfo().shareOf(PollOption(num = 0)), 0f)
    }

    @Test
    fun pollWithoutEndTimeStaysOpen() {
        assertFalse(poll.isEnded(100))
        assertFalse(poll.copy(end_time = 101).isEnded(100))
        assertTrue(poll.copy(end_time = 100).isEnded(100))
    }

    @Test
    fun findsPollOfThreadButNotOfSharedOriginal() {
        val origin = OriginThreadInfo(poll_info = poll)
        assertEquals(poll, ThreadInfo(poll_info = poll).poll)
        assertEquals(poll, ThreadInfo(origin_thread_info = origin).poll)
        assertNull(ThreadInfo(origin_thread_info = origin, is_share_thread = 1).poll)
        assertNull(ThreadInfo(poll_info = PollInfo()).poll)
        assertTrue(ThreadInfo(origin_thread_info = origin).withVote(setOf(2)).poll!!.isVoted)
    }

    @Test
    fun reportsErrorInEitherField() {
        AddPollPostResponse(data_ = AddPollPostResponseData()).throwIfFailed()
        assertThrows(TiebaApiException::class.java) {
            AddPollPostResponse(error = Error(error_code = 1)).throwIfFailed()
        }
        assertThrows(TiebaApiException::class.java) {
            AddPollPostResponse(data_ = AddPollPostResponseData(error_code = 1)).throwIfFailed()
        }
    }
}
