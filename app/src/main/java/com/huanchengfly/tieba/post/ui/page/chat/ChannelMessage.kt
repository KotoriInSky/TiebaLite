package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.repository.child
import com.huanchengfly.tieba.post.repository.number
import com.huanchengfly.tieba.post.repository.text
import com.huanchengfly.tieba.post.ui.page.chat.ChatContent.Companion.toVoice
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

@Immutable
data class ChannelMessage(
    val id: Long,
    val key: String,
    val timeSeconds: Long,
    /** Null for notices of the channel itself */
    val sender: ChannelSender?,
    val contents: List<ChatContent>,
    val quote: ChannelQuote? = null,
)

@Immutable
data class ChannelSender(
    /** 0 if unknown */
    val uid: Long,
    val name: String,
    val portrait: String,
    /** Level in the forum of the channel, or 0 */
    val level: Int = 0,
    val isBot: Boolean = false,
)

@Immutable
data class ChannelQuote(val senderId: Long, val senderName: String, val content: ChatContent)

/** One entry of the history. It can have no [message] of its own but take back earlier ones. */
internal class ChannelEvent(
    val id: Long,
    val message: ChannelMessage? = null,
    val withdrawn: List<Withdrawn> = emptyList(),
) {
    /** Either value can be missing: the ID as 0, the key as an empty string. */
    data class Withdrawn(val id: Long, val key: String)
}

/** Reads the raw entry of the message service. Some notices are only meant for one [account]. */
internal fun parseChannelEvent(raw: JsonObject, account: Long): ChannelEvent? {
    val id = raw.number("msgid") ?: return null
    val body = raw.child("content")?.child("text") ?: return ChannelEvent(id)
    if ("data" in body) return body.toServiceEvent(id, raw, account)
    return ChannelEvent(
        id = id,
        message = ChannelMessage(
            id = id,
            key = raw.text("msg_key").orEmpty(),
            timeSeconds = raw.number("create_time") ?: 0,
            sender = body.toSender(),
            contents = body.toContents("content_type", "content_body"),
            quote = body.child("re_data")?.toQuote()
        )
    )
}

private const val CONTENT_TEXT = "0"
private const val CONTENT_PICTURE = "1"
private const val CONTENT_VOICE = "2"
private const val CONTENT_TEXT_AND_PICTURE = "84"

private fun JsonObject.toContents(typeName: String, bodyName: String): List<ChatContent> {
    val body = child(bodyName) ?: this
    val contents = when (text(typeName)) {
        CONTENT_TEXT -> listOfNotNull(body.text("text")?.let(ChatContent::Text))
        CONTENT_PICTURE -> listOf(body.toPicture())
        CONTENT_VOICE -> listOf(body.toVoice())
        CONTENT_TEXT_AND_PICTURE -> listOfNotNull(
            body.child("image")?.toPicture(),
            body.text("text")?.let(ChatContent::Text)
        )

        else -> emptyList()
    }
    return contents.ifEmpty { listOf(ChatContent.Unsupported) }
}

/** The address is empty if the server took it away. */
private fun JsonObject.toPicture(): ChatContent.Picture {
    val url = text("thumbnail") ?: text("url").orEmpty()
    return ChatContent.Picture(
        url = url,
        originUrl = text("url") ?: url,
        width = number("w")?.toInt() ?: 0,
        height = number("h")?.toInt() ?: 0
    )
}

private fun JsonObject.toSender(): ChannelSender {
    val extra = child("ext")
    return ChannelSender(
        uid = text("baidu_uk")?.let(::decodeUserId) ?: 0,
        name = text("name") ?: extra?.text("user_name").orEmpty(),
        portrait = (text("portrait") ?: extra?.text("portrait")).toPortrait(),
        level = extra?.number("level")?.toInt() ?: 0,
        isBot = (extra?.number("robot_role") ?: 0) > 0
    )
}

private fun JsonObject.toQuote(): ChannelQuote = ChannelQuote(
    senderId = text("re_baidu_uk")?.let(::decodeUserId) ?: 0,
    senderName = text("re_nickname").orEmpty(),
    content = toContents("re_content_type", "re_content_body")
        .let { contents -> contents.find { it is ChatContent.Text } ?: contents.first() }
)

private const val COMMAND_REACTION = "110"

private const val SERVICE_ANNOUNCEMENT = 7001L
private const val SERVICE_SHARED_FORUM = 7009L
private const val SERVICE_SHARED_THREAD = 7010L
private const val SERVICE_TIP = 7017L
private const val SERVICE_FEATURED = 7018L
private const val SERVICE_ACTIVITY = 7022L
private const val SERVICE_DELETED = 7025L
private val SERVICE_WITHDRAWN = setOf(7002L, 7015L, 7023L)

/** Settings changes, effects and the like, which the official app does not show either */
private val SERVICE_INVISIBLE =
    setOf(7003L, 7004L, 7005L, 7006L, 7007L, 7008L, 7011L, 7012L, 7013L, 7014L, 7016L, 7019L, 7024L)

private fun JsonObject.toServiceEvent(id: Long, raw: JsonObject, account: Long): ChannelEvent {
    val data = child("data")
    val service = data?.number("service_type") ?: 0
    val info = data?.child("service_info")
    if (info == null || service in SERVICE_INVISIBLE || text("type") == COMMAND_REACTION) {
        return ChannelEvent(id)
    }
    val display = info.child("msg_conf")
    val notice = display?.text("show_content")?.takeIf { display.text("is_visible") == "1" }
    val content = when (service) {
        SERVICE_SHARED_THREAD -> info.child("thread_info")?.toSharedThread()
        SERVICE_SHARED_FORUM -> info.child("forum_info")?.forumName()?.let(ChatContent::SharedForum)
        else -> null
    }
    val text = when {
        content != null -> null
        service == SERVICE_TIP -> info.text("msg_content").takeIf {
            val addressee = info.child("user_to")?.text("uk")
            addressee == null || decodeUserId(addressee) == account
        }

        service == SERVICE_ANNOUNCEMENT || service == SERVICE_FEATURED ||
                service == SERVICE_ACTIVITY || service == SERVICE_DELETED ||
                service in SERVICE_WITHDRAWN -> notice

        // Meant for apps that do not know the type
        else -> notice ?: display?.text("low_version_content")
            ?.takeIf { display.number("low_version_type") != null }
    }
    val shown = content ?: text?.let(ChatContent::Text)
    return ChannelEvent(
        id = id,
        message = shown?.let {
            ChannelMessage(
                id = id,
                key = raw.text("msg_key").orEmpty(),
                timeSeconds = raw.number("create_time") ?: 0,
                sender = if (content != null) info.child("user_from")?.toServiceSender() else null,
                contents = listOf(it)
            )
        },
        withdrawn = when (service) {
            SERVICE_DELETED -> listOfNotNull(info.child("obj_msg_info")?.withdrawn("msg_id", "msg_key"))
            in SERVICE_WITHDRAWN -> listOfNotNull(info.withdrawn("recall_msgid", "recall_msgkey")) +
                    (info["recall_msg"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
                        .flatMap { it.keys }
                        .mapNotNull { it.toLongOrNull() }
                        .map { ChannelEvent.Withdrawn(it, "") }

            else -> emptyList()
        }
    )
}

private fun JsonObject.withdrawn(idName: String, keyName: String): ChannelEvent.Withdrawn? {
    val id = number(idName) ?: 0
    val key = text(keyName).orEmpty()
    return if (id == 0L && key.isEmpty()) null else ChannelEvent.Withdrawn(id, key)
}

private fun JsonObject.toServiceSender() = ChannelSender(
    uid = text("uk")?.let(::decodeUserId) ?: 0,
    name = text("username").orEmpty(),
    portrait = text("avatar").toPortrait(),
    level = number("forum_level")?.toInt() ?: 0
)

private fun JsonObject.toSharedThread(): ChatContent.SharedThread? {
    return ChatContent.SharedThread(
        threadId = number("id") ?: number("tid") ?: return null,
        title = text("title").orEmpty(),
        forumName = (child("forum_info") ?: child("forumInfo"))?.forumName().orEmpty()
    )
}

private fun JsonObject.forumName(): String? =
    text("forum_name") ?: text("forumName") ?: text("name")

/** Without the version at the end, which would make every change of it a new picture. */
private fun String?.toPortrait(): String = orEmpty().substringBefore('?')

private val userIdKey = SecretKeySpec("AFD311832EDEEAEF".toByteArray(), "AES")
private val userIdVector = IvParameterSpec("2011121211143000".toByteArray())

internal fun encodeUserId(uid: Long): String {
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.ENCRYPT_MODE, userIdKey, userIdVector)
    return cipher.doFinal("$uid".toByteArray()).toByteString().base64Url().trimEnd('=')
}

/** Channels name users by their encrypted ID. The key is the same for everyone. */
internal fun decodeUserId(encrypted: String): Long = runCatching {
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, userIdKey, userIdVector)
    String(cipher.doFinal(encrypted.decodeBase64()!!.toByteArray())).toLong()
}.getOrDefault(0)
