package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.im.ChannelServerException
import com.huanchengfly.tieba.post.ui.page.chat.encodeUserId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/** Nothing has been sent, so trying again cannot send it twice. */
internal class MessageNotSentException(message: String) : Exception(message)

/** Who writes into a channel */
data class ChannelAuthor(val uid: Long, val name: String, val portrait: String)

/** A message written here that has not been seen in the history of its channel yet. */
@Immutable
data class OutgoingChannelMessage(
    /** Negative, unlike the IDs from the server */
    val localId: Long,
    /** Stays the same if the message is sent again */
    val key: String,
    val channelId: Long,
    val author: ChannelAuthor,
    val text: String,
    /** What is sent */
    val content: String,
    val timeSeconds: Long,
    val status: Status = Status.Sending,
    /** Why it failed */
    val error: Throwable? = null,
) {
    enum class Status {
        Sending,

        /** The server took it. It should be in the history soon. */
        Accepted,

        /** The server took it, but it did not show up. */
        Missing,

        /** It never left the device */
        Unsent,

        /** Refused by the server */
        Refused,

        /** No answer, so it may or may not have arrived */
        Unanswered,
    }
}

/**
 * Sends messages and keeps them until they are found in the history of their channel. Nothing is
 * ever sent a second time unless [resend] is called.
 */
internal class ChannelOutbox(
    private val scope: CoroutineScope,
    private val patienceMillis: Long = 30_000,
    private val send: suspend (OutgoingChannelMessage) -> Unit,
) {
    private val lastLocalId = AtomicLong(0)
    private val _messages = MutableStateFlow<List<OutgoingChannelMessage>>(emptyList())

    /** The latest first */
    val messages: StateFlow<List<OutgoingChannelMessage>> = _messages.asStateFlow()

    fun add(channelId: Long, author: ChannelAuthor, access: ChannelAccess, text: String) {
        val nowMillis = System.currentTimeMillis()
        val message = OutgoingChannelMessage(
            localId = lastLocalId.decrementAndGet(),
            key = encodeUserId(author.uid) + nowMillis * 1000 + Random.nextLong(),
            channelId = channelId,
            author = author,
            text = text,
            content = channelTextContent(channelId, author, access, text),
            timeSeconds = nowMillis / 1000
        )
        _messages.update { listOf(message) + it }
        submit(message)
    }

    fun resend(key: String) {
        val message = _messages.value.find { it.key == key } ?: return
        val status = OutgoingChannelMessage.Status.Sending
        // Only one of several quick taps gets through
        if (message.status == status || !replace(message, message.copy(status = status, error = null))) {
            return
        }
        submit(message)
    }

    fun discard(key: String) = _messages.update { list -> list.filter { it.key != key } }

    /** Forgets the messages that are in the history now. */
    fun confirm(keys: Set<String>) = _messages.update { list ->
        if (list.any { it.key in keys }) list.filter { it.key !in keys } else list
    }

    private fun submit(message: OutgoingChannelMessage) {
        scope.launch {
            try {
                send(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val status = when (e) {
                    is MessageNotSentException -> OutgoingChannelMessage.Status.Unsent
                    is ChannelServerException -> OutgoingChannelMessage.Status.Refused
                    else -> OutgoingChannelMessage.Status.Unanswered
                }
                return@launch setStatus(message.key, status, e)
            }
            setStatus(message.key, OutgoingChannelMessage.Status.Accepted)
            delay(patienceMillis)
            _messages.update { list ->
                list.map {
                    if (it.key == message.key && it.status == OutgoingChannelMessage.Status.Accepted) {
                        it.copy(status = OutgoingChannelMessage.Status.Missing)
                    } else {
                        it
                    }
                }
            }
        }
    }

    private fun setStatus(
        key: String,
        status: OutgoingChannelMessage.Status,
        error: Throwable? = null,
    ) = _messages.update { list ->
        list.map { if (it.key == key) it.copy(status = status, error = error) else it }
    }

    private fun replace(old: OutgoingChannelMessage, new: OutgoingChannelMessage): Boolean {
        while (true) {
            val list = _messages.value
            if (old !in list) return false
            if (_messages.compareAndSet(list, list.map { if (it == old) new else it })) return true
        }
    }
}

private const val CONTENT_TYPE_TEXT = "0"
private const val TIEBA_TYPE_TEXT = 1

/** A text message in the format of the message service, with JSON inside of JSON. */
internal fun channelTextContent(
    channelId: Long,
    author: ChannelAuthor,
    access: ChannelAccess,
    text: String,
): String {
    val extra = buildJsonObject {
        put("type", TIEBA_TYPE_TEXT)
        put("session_id", channelId)
        put("user_name", author.name)
        put("portrait", author.portrait)
        put("role", access.role)
        put("robot_role", 0)
        put("level", access.level)
        put("forum_id", access.forumId)
        put("from", "android")
        put("version", "")
        put("is_sys_msg", 0)
        put("send_status", 0)
        putJsonObject("content") {}
        access.appearance.forEach { (name, value) -> put(name, value) }
    }
    val message = buildJsonObject {
        put("room_id", "$channelId")
        put("type", "0")
        put("to_uid", "0")
        put("vip", "0")
        put("name", author.name)
        put("portrait", author.portrait)
        put("content_type", CONTENT_TYPE_TEXT)
        put("content_body", buildJsonObject { put("text", text) }.toString())
        put("src", "")
        put("baidu_uk", encodeUserId(author.uid))
        put("ext", extra.toString())
    }
    return buildJsonObject {
        put("text", message.toString())
        putJsonObject("ext") { put("sub_app_identity", "-1") }
    }.toString()
}
