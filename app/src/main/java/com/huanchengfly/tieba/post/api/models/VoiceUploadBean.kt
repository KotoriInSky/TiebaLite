package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** The answer to a part of a voice, or to the end of it, which has the ID in the [info]. */
@Serializable
data class VoiceUploadBean(
    val error: JsonElement? = null,
    val info: JsonElement? = null,
)
