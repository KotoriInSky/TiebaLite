package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** One page of the things that can be rated in a rating thread. */
@Serializable
data class ThreadScoreListBean(
    val data: Data = Data(),
) {
    @Serializable
    data class Data(
        val items: List<ThreadScoreItem> = emptyList(),
        @SerialName("has_more") val hasMore: Int = 0,
        @SerialName("total_user_num") val totalUserNum: Long = 0,
        @SerialName("user_level") val userLevel: Int = 0,
        @SerialName("score_level_limit") val levelLimit: Int = 0,
    )
}

/** Scores go from 2 to 10, two for each star. */
@Serializable
data class ThreadScoreItem(
    val id: Long = 0,
    val pic: String = "",
    val title: String = "",
    val content: String = "",
    @SerialName("avg_score") val avgScore: String = "",
    @SerialName("total_user_num") val totalUserNum: Long = 0,
    @SerialName("my_score") val myScore: Int = 0,
)

@Serializable
data class AddScoreBean(
    // Not typed here: a surprise in this part must not turn an accepted rating into a failure
    val data: JsonElement? = null,
)

@Serializable
data class ThreadScoreSummary(
    @SerialName("avg_score") val avgScore: String = "",
    @SerialName("total_user_num") val totalUserNum: Long = 0,
)
