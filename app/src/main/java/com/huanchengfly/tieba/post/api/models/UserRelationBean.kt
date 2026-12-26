package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Who someone follows, or who follows them. The two answers differ and are read by the repository. */
@Serializable
data class UserRelationBean(
    @SerialName("follow_list")
    val follows: JsonElement? = null,
    @SerialName("has_more")
    val hasMoreFollows: JsonElement? = null,
    @SerialName("user_list")
    val fans: JsonElement? = null,
    @SerialName("page")
    val fansPage: JsonElement? = null,
)
