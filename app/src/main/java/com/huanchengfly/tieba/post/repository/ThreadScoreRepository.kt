package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.AddScoreBean
import com.huanchengfly.tieba.post.api.models.ThreadScoreItem
import com.huanchengfly.tieba.post.api.models.ThreadScoreListBean
import com.huanchengfly.tieba.post.api.models.ThreadScoreSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

const val SCORE_PER_STAR = 2

object ThreadScoreRepository {
    fun load(threadId: Long, forumId: Long, page: Int): Flow<ThreadScoreListBean.Data> =
        TiebaApi.getInstance().threadScoreListFlow(threadId, forumId, page).map { it.data }

    /** Emits the new average, or null when the server accepted the rating without returning one. */
    fun rate(threadId: Long, forumId: Long, itemId: Long, stars: Int): Flow<ThreadScoreSummary?> =
        TiebaApi.getInstance()
            .addScoreFlow(threadId, forumId, itemId, stars * SCORE_PER_STAR)
            .map { it.summary }
}

private val json = Json {
    isLenient = true
    ignoreUnknownKeys = true
    coerceInputValues = true
}

internal val AddScoreBean.summary: ThreadScoreSummary?
    get() = ((data as? JsonObject)?.get("info") as? JsonObject)
        ?.let { runCatching { json.decodeFromJsonElement<ThreadScoreSummary>(it) }.getOrNull() }

internal fun ThreadScoreItem.withRating(stars: Int, summary: ThreadScoreSummary?): ThreadScoreItem =
    copy(
        myScore = stars * SCORE_PER_STAR,
        avgScore = summary?.avgScore?.ifBlank { null } ?: avgScore,
        totalUserNum = summary?.totalUserNum?.takeIf { it > 0 } ?: totalUserNum
    )
