package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** What the official app loads for the head of a forum, only partly. */
@Serializable
data class ForumHeadBean(
    // Not always an object if there is nothing in it
    val activityhead: JsonElement? = null,
)
