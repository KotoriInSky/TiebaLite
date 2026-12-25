package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupMessages
import com.huanchengfly.tieba.post.api.models.protos.im.ImMessage
import com.huanchengfly.tieba.post.api.models.protos.im.ImUser
import com.huanchengfly.tieba.post.models.database.PrivateChatPeer
import com.huanchengfly.tieba.post.models.database.PrivateMessage

/** A note about how far the other side has read. It is not a message. */
private const val TYPE_READ_RECEIPT = 22

internal fun ImMessage.toPrivateMessage(account: String, unread: Boolean): PrivateMessage? {
    val outgoing = userId.toString() == account
    val peerId = if (outgoing) toUid else userId
    if (peerId == 0L || msgId == 0L || msgType == TYPE_READ_RECEIPT) return null
    return PrivateMessage(
        account = account,
        peerId = peerId,
        messageId = msgId,
        recordId = recordId,
        outgoing = outgoing,
        type = msgType,
        content = content,
        timeSeconds = createTime.toLong(),
        unread = unread && !outgoing
    )
}

/** The other side of the conversation, if the message says who that is. */
internal fun ImMessage.peer(account: String, official: Boolean = false): PrivateChatPeer? =
    listOfNotNull(userInfo, toUserInfo)
        .find { it.userId != 0L && it.userId.toString() != account }
        ?.let {
            PrivateChatPeer(
                account = account,
                uid = it.userId,
                name = it.displayName,
                portrait = it.portrait,
                official = official,
                userName = it.userName.ifEmpty { null }
            )
        }

private val ImUser.displayName: String
    get() = userNameShow.ifEmpty { userName }

/**
 * Fetches everything that follows [savedPosition], page by page, or everything there is if
 * nothing was fetched before. The IDs are shared by all users, so gaps between them are huge.
 */
internal suspend fun fetchFollowing(
    savedPosition: Long?,
    fetch: suspend (afterId: Long) -> ImGroupMessages,
    save: suspend (messages: List<ImMessage>, position: Long) -> Unit,
) {
    var position = savedPosition ?: FIRST_POSITION
    repeat(MAX_PAGES) { page ->
        val fetched = fetch(position)
        val lastId = fetched.msgList.maxOfOrNull { it.msgId } ?: 0
        if (lastId <= position) {
            // What arrives from now on is news
            if (savedPosition == null && page == 0) save(emptyList(), position)
            return
        }
        position = lastId
        save(fetched.msgList, position)
    }
}

/** The server answers 0 with nothing. */
private const val FIRST_POSITION = 1L
private const val MAX_PAGES = 100

internal class Reconciliation(
    val added: List<PrivateMessage>,
    /** Messages sent from this device, with the ID the server gave them */
    val confirmed: List<Pair<PrivateMessage, Long>>,
)

/**
 * Compares messages [incoming] from the server with those already [known]. The server also returns
 * what this device sent, which must neither show up twice nor stay marked as failed.
 */
internal fun reconcile(
    incoming: List<PrivateMessage>,
    known: List<PrivateMessage>,
): Reconciliation {
    val knownIds = known.mapTo(HashSet()) { it.messageId }
    val unconfirmed = known.filterTo(ArrayList()) { it.outgoing && it.messageId == 0L }
    val added = ArrayList<PrivateMessage>()
    val confirmed = ArrayList<Pair<PrivateMessage, Long>>()
    incoming.distinctBy { it.messageId }.forEach { message ->
        if (message.messageId in knownIds) return@forEach
        val own = unconfirmed.find {
            message.outgoing && it.peerId == message.peerId &&
                    it.recordId == message.recordId && it.content == message.content
        }
        if (own != null) {
            unconfirmed.remove(own)
            confirmed += own to message.messageId
        } else {
            added += message
        }
    }
    return Reconciliation(added, confirmed)
}

/** The official app numbers messages the same way: after everything the conversation contains. */
internal fun nextRecordId(conversation: List<PrivateMessage>): Long =
    (conversation.maxOfOrNull { maxOf(it.recordId, it.messageId * 100) } ?: 0L) + 1
