package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** The black list the account has on the server, read by the repository. */
@Serializable
data class AccountBlacklistBean(
    @SerialName("user_perm_list")
    val users: JsonElement? = null,
)
