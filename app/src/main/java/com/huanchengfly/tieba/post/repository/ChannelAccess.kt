package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** What the server says about the user in a chat channel. */
@Immutable
data class ChannelAccess(
    val canTalk: Boolean,
    /** Why the user cannot talk, in the words of the server. Can be empty. */
    val reason: String = "",
    /** Rank of the user in the channel, 0 for most */
    val role: Int = 0,
    /** Level in the forum of the channel */
    val level: Int = 0,
    val forumId: Long = 0,
    /** How others see the messages of the user. Goes into each of them the way it came. */
    val appearance: JsonObject = JsonObject(emptyMap()),
)

private val APPEARANCE_FIELDS = listOf("bubble_info", "main_data", "second_data")

/** Null if the server sent something else than the details of a channel. */
internal fun parseChannelAccess(data: JsonElement?): ChannelAccess? {
    val detail = data as? JsonObject ?: return null
    val user = detail.child("user_info") ?: return null
    // Every entry is a reason against talking: banned, level too low, only for moderators...
    val obstacles = (detail["mask_info"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    val refusal = user.text("cannot_talk_text").takeIf { user.text("is_can_talk") == "0" }
    return ChannelAccess(
        canTalk = obstacles.isEmpty() && refusal == null,
        reason = obstacles.firstNotNullOfOrNull { it.text("content") } ?: refusal.orEmpty(),
        role = user.number("identity_role")?.toInt() ?: 0,
        level = user.number("forum_level")?.toInt() ?: 0,
        forumId = detail.child("basic_info")?.number("forum_id") ?: 0,
        appearance = JsonObject(user.filter { (name, value) ->
            name in APPEARANCE_FIELDS && value !is JsonNull
        })
    )
}
