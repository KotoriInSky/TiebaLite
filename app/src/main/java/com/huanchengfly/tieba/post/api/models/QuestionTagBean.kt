package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class QuestionTag(
    val id: String = "",
    val name: String = "",
    val pic: String = "",
)

@Serializable
data class QuestionTagListData(
    @SerialName("has_more") val hasMore: Int = 0,
    @SerialName("tag_list") val tagList: List<QuestionTag> = emptyList(),
)

@Serializable
data class QuestionTagListBean(
    val data: QuestionTagListData? = null,
)

@Serializable
data class CreateQuestionTagData(
    @SerialName("tag_info") val tagInfo: QuestionTag? = null,
)

@Serializable
data class CreateQuestionTagBean(
    val data: CreateQuestionTagData? = null,
)
