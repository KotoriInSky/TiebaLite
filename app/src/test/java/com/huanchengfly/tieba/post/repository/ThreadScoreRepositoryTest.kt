package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.AddScoreBean
import com.huanchengfly.tieba.post.api.models.ThreadScoreItem
import com.huanchengfly.tieba.post.api.models.ThreadScoreListBean
import com.huanchengfly.tieba.post.api.models.ThreadScoreSummary
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThreadScoreRepositoryTest {
    // Same settings as the converter of the JSON interfaces
    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Test
    fun readsServerList() {
        val data = json.decodeFromString<ThreadScoreListBean>(
            """{"ctime":"0","error_code":0,"data":{"total_count":14,"total_user_num":6211,"has_more":1,
            "user_level":0,"score_level_limit":0,"items":[{"id":190769,"pic":"http://a/b.jpg","title":"t",
            "content":"c","hot_comment":{"id":1},"score_user_num":[{"key":2,"value":894}],
            "total_user_num":1032,"avg_score":"2.6"}]}}"""
        ).data
        assertEquals(6211L, data.totalUserNum)
        assertEquals(1, data.hasMore)
        assertEquals(
            ThreadScoreItem(190769, "http://a/b.jpg", "t", "c", "2.6", 1032, 0),
            data.items.single()
        )
    }

    @Test
    fun readsNewAverageAfterRating() {
        fun summary(text: String) = json.decodeFromString<AddScoreBean>(text).summary
        assertEquals(
            ThreadScoreSummary("7.5", 4),
            summary("""{"error_code":0,"data":{"info":{"avg_score":"7.5","total_user_num":4,"score_user_num":[]}}}""")
        )
        assertEquals("7.5", summary("""{"data":{"info":{"avg_score":7.5}}}""")?.avgScore)
        assertNull(summary("""{"error_code":0,"data":[]}"""))
        assertNull(summary("""{"error_code":0}"""))
    }

    @Test
    fun ratingKeepsOldAverageWhenServerReturnsNone() {
        val item = ThreadScoreItem(id = 1, avgScore = "6.0", totalUserNum = 3)
        assertEquals(item.copy(myScore = 8), item.withRating(4, null))
        assertEquals(
            item.copy(myScore = 10, avgScore = "7.0", totalUserNum = 4),
            item.withRating(5, ThreadScoreSummary("7.0", 4))
        )
    }
}
