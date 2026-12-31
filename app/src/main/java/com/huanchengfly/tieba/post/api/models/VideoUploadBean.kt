package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Response envelope for `c/c/video/uploadVideoStatus` and `c/c/video/uploadVideoData`.
 * Kept flexible with [JsonElement] because server endpoints mix `error` object and top-level
 * `error_code` / `error_msg` representations.
 */
@Serializable
data class VideoUploadBean(
    val error: JsonElement? = null,
    val data: JsonElement? = null,
    @SerialName("error_code") val errorCode: JsonElement? = null,
    @SerialName("error_msg") val errorMsg: String? = null,
)
