package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Chat channels, either those of a forum or those the user subscribed to. */
@Serializable
data class ChannelListBean(
    // Missing if there are no channels
    val data: JsonElement? = null,
)

/** Everything about one chat channel, including what the user may do there. */
@Serializable
data class ChannelDetailBean(
    val data: JsonElement? = null,
)
