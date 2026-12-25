package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Immutable
data class Channel(
    val id: Long,
    val name: String,
    val avatar: String = "",
    val forumId: Long = 0,
    val forumName: String = "",
    /** Forums can sort their channels into groups. */
    val groupName: String = "",
    val lastMessage: ChannelPreview? = null,
)

/** A forum that has channels */
@Immutable
@Serializable
data class ChannelForum(
    val id: Long,
    val name: String,
    val avatar: String = "",
    /** How busy its channels are, in the words of the server */
    val activity: String = "",
    /** Someone there wrote to the user. */
    val isMentioned: Boolean = false,
)

@Immutable
data class ChannelPreview(
    val messageId: Long,
    val senderId: Long,
    val senderName: String,
    val text: String,
    val timeSeconds: Long,
)

@Immutable
data class ForumChannels(
    val channels: List<Channel>,
    /** How busy the channels are, in the words of the server */
    val activity: String = "",
)

@Immutable
@Serializable
data class RecentChannel(
    val id: Long,
    val name: String,
    val avatar: String = "",
    val forumId: Long = 0,
    val forumName: String = "",
    /** The newest message seen on this device, or 0 */
    val lastReadId: Long = 0,
) {
    fun toChannel() = Channel(id, name, avatar, forumId, forumName)
}

private const val MAX_RECENT = 20

private val json = Json { ignoreUnknownKeys = true }

internal fun decodeRecentChannels(encoded: String?): List<RecentChannel> =
    encoded?.let { runCatching { json.decodeFromString<List<RecentChannel>>(it) }.getOrNull() }
        .orEmpty()

internal fun encodeRecentChannels(channels: List<RecentChannel>): String =
    json.encodeToString(channels)

/** Null if the server sent something else than a list of forums. */
internal fun parseChannelForums(data: JsonElement?): List<ChannelForum>? {
    val forums = (data as? JsonObject)?.get("channel_list") as? JsonArray ?: return null
    return forums.filterIsInstance<JsonObject>().mapNotNull {
        ChannelForum(
            id = it.number("forum_id") ?: return@mapNotNull null,
            name = it.text("forum_name").orEmpty(),
            avatar = it.text("avatar").orEmpty(),
            activity = it.text("hot_num_value").orEmpty(),
            isMentioned = it.text("is_at") == "1"
        )
    }.distinctBy { it.id }
}

/** Adds the forums of [channels] the server did not list. */
internal fun List<ChannelForum>.withForumsOf(channels: List<Channel>): List<ChannelForum> {
    val known = mapTo(HashSet()) { it.id }
    return this + channels
        .filter { it.forumId != 0L && it.forumName.isNotEmpty() && known.add(it.forumId) }
        .map { ChannelForum(it.forumId, it.forumName) }
}

internal fun List<RecentChannel>.withOpened(channel: Channel): List<RecentChannel> {
    val known = find { it.id == channel.id }
    val opened = RecentChannel(
        id = channel.id,
        name = channel.name.ifEmpty { known?.name.orEmpty() },
        avatar = channel.avatar.ifEmpty { known?.avatar.orEmpty() },
        forumId = channel.forumId.takeIf { it != 0L } ?: known?.forumId ?: 0,
        forumName = channel.forumName.ifEmpty { known?.forumName.orEmpty() },
        lastReadId = known?.lastReadId ?: 0
    )
    return (listOf(opened) + filter { it.id != channel.id }).take(MAX_RECENT)
}

internal fun List<RecentChannel>.withRead(channelId: Long, messageId: Long): List<RecentChannel> =
    map {
        if (it.id == channelId) it.copy(lastReadId = maxOf(it.lastReadId, messageId)) else it
    }

/** True if something was written since the channel was last open here. */
internal fun Channel.hasNews(recent: List<RecentChannel>): Boolean {
    val lastReadId = recent.find { it.id == id }?.lastReadId ?: 0
    return lastReadId != 0L && (lastMessage?.messageId ?: 0) > lastReadId
}

internal fun parseForumChannels(data: JsonElement?, forumName: String): ForumChannels {
    val content = data as? JsonObject ?: return ForumChannels(emptyList())
    return ForumChannels(
        channels = (content["list"] as? JsonArray).orEmpty()
            .filterIsInstance<JsonObject>()
            .flatMap { it.channels(forumName) }
            .distinctBy { it.id },
        activity = content.child("banner")?.text("hot_nums_text").orEmpty()
    )
}

internal fun parseSubscribedChannels(data: JsonElement?): List<Channel> {
    val content = data as? JsonObject ?: return emptyList()
    val groups = (content["list"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    return (listOf(content) + groups).flatMap { it.channels("") }.distinctBy { it.id }
}

private fun JsonObject.channels(forumName: String): List<Channel> {
    val groupName = text("group_name").orEmpty()
    return (this["room_list"] as? JsonArray).orEmpty().mapNotNull { room ->
        val info = (room as? JsonObject)?.child("room_info") ?: return@mapNotNull null
        // Only sent with subscriptions, where the user can hide a channel
        if (room.text("is_show") == "0") return@mapNotNull null
        Channel(
            id = room.number("room_id") ?: return@mapNotNull null,
            name = info.text("name").orEmpty(),
            avatar = info.text("avatar").orEmpty(),
            forumId = info.number("forum_id") ?: 0,
            forumName = info.text("forum_name") ?: forumName,
            groupName = groupName,
            lastMessage = room.child("msg_info")?.toPreview()
        )
    }
}

private fun JsonObject.toPreview(): ChannelPreview? = ChannelPreview(
    messageId = number("msg_id") ?: return null,
    senderId = number("from_uid") ?: 0,
    senderName = text("from_name").orEmpty(),
    text = text("content").orEmpty(),
    timeSeconds = number("msg_time") ?: 0
)

/** The text or number called [name], or null if it is missing or empty. */
internal fun JsonObject.text(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)

/** Null if it is missing or 0. */
internal fun JsonObject.number(name: String): Long? =
    text(name)?.toLongOrNull()?.takeIf { it != 0L }

/** The object called [name], which the servers often send as a string containing JSON. */
internal fun JsonObject.child(name: String): JsonObject? = when (val child = this[name]) {
    is JsonObject -> child
    is JsonPrimitive -> child.contentOrNull
        ?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() } as? JsonObject

    else -> null
}
