package com.huanchengfly.tieba.post.repository

import android.content.ContentValues
import androidx.core.database.sqlite.transaction
import com.huanchengfly.tieba.post.models.database.PrivateChatPeer
import com.huanchengfly.tieba.post.models.database.PrivateChatPosition
import com.huanchengfly.tieba.post.models.database.PrivateMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.litepal.LitePal
import org.litepal.extension.find
import org.litepal.extension.findFirst

/** The private messages on this device. All functions access the database directly. */
internal object PrivateMessageStore {
    private val changes = MutableStateFlow(0L)

    fun conversations(account: String): Flow<List<Conversation>> = observe {
        val peers = LitePal.where("account = ?", account).find<PrivateChatPeer>()
            .associateBy { it.uid }
        LitePal.where("account = ?", account).find<PrivateMessage>()
            .groupBy { it.peerId }
            .map { (peerId, messages) ->
                Conversation(
                    peer = peers[peerId] ?: PrivateChatPeer(account = account, uid = peerId),
                    lastMessage = messages.maxWith(MessageOrder),
                    unreadCount = messages.count { it.unread }
                )
            }
            .sortedByDescending { it.lastMessage.timeSeconds }
    }

    /** The messages of one conversation, newest first. */
    fun messages(account: String, peerId: Long): Flow<List<PrivateMessage>> = observe {
        findConversation(account, peerId).sortedWith(MessageOrder.reversed())
    }

    /** ID of the last message fetched from a mailbox, or null if that never happened. */
    fun position(account: String, mailboxType: Int): Long? =
        LitePal.where("account = ? and mailboxType = ?", account, "$mailboxType")
            .findFirst<PrivateChatPosition>()?.messageId

    /** Where an older version of the app stopped. Everything up to there is no news. */
    fun oldPosition(account: String): Long? =
        LitePal.where("account = ? and (mailboxType is null or mailboxType = 0)", account)
            .findFirst<PrivateChatPosition>()?.messageId

    @Synchronized
    fun saveFetched(
        account: String,
        mailboxType: Int,
        messages: List<PrivateMessage>,
        peers: List<PrivateChatPeer>,
        position: Long,
    ) {
        val known = LitePal.where(
            "account = ? and (messageId = 0 or messageId >= ?)",
            account,
            (messages.minOfOrNull { it.messageId } ?: Long.MAX_VALUE).toString()
        ).find<PrivateMessage>()
        val result = reconcile(messages, known)
        // The position must not advance past messages that could not be saved
        LitePal.getDatabase().transaction {
            peers.associateBy { it.uid }.values.forEach(::savePeer)
            result.confirmed.forEach { (message, messageId) -> markSent(message, messageId) }
            LitePal.saveAll(result.added)
            check(
                PrivateChatPosition(account, position, mailboxType)
                    .saveOrUpdate("account = ? and mailboxType = ?", account, "$mailboxType")
            )
        }
        notifyChange()
    }

    @Synchronized
    fun addOutgoing(account: String, peer: PrivateChatPeer, type: Int, text: String): PrivateMessage {
        val message = PrivateMessage(
            account = account,
            peerId = peer.uid,
            recordId = nextRecordId(findConversation(account, peer.uid)),
            outgoing = true,
            type = type,
            content = text,
            timeSeconds = System.currentTimeMillis() / 1000,
            status = PrivateMessage.STATUS_SENDING
        )
        message.save()
        if (peer.name.isNotEmpty()) savePeer(peer.copy(account = account))
        notifyChange()
        return message
    }

    /** The server accepted [message]. It may have been fetched again in the meantime. */
    @Synchronized
    fun confirm(message: PrivateMessage, messageId: Long) {
        val isKnown = LitePal
            .where("account = ? and messageId = ?", message.account, messageId.toString())
            .find<PrivateMessage>()
            .any { it.id != message.id }
        if (isKnown) {
            LitePal.delete(PrivateMessage::class.java, message.id)
        } else {
            markSent(message, messageId)
        }
        notifyChange()
    }

    @Synchronized
    fun setStatus(message: PrivateMessage, status: Int) {
        // A message confirmed by a fetch stays confirmed
        update("id = ? and messageId = 0", message.id.toString()) { put("status", status) }
        notifyChange()
    }

    /** Nothing can still be on its way when a connection starts. */
    @Synchronized
    fun failUnfinished(account: String) {
        update(
            "account = ? and status = ?", account, PrivateMessage.STATUS_SENDING.toString()
        ) { put("status", PrivateMessage.STATUS_FAILED) }
        notifyChange()
    }

    @Synchronized
    fun markRead(account: String, peerId: Long) {
        val changed = update(
            "account = ? and peerId = ? and unread = 1", account, peerId.toString()
        ) { put("unread", 0) }
        if (changed > 0) notifyChange()
    }

    @Synchronized
    fun setUserName(account: String, uid: Long, userName: String) {
        val changed = LitePal.updateAll(
            PrivateChatPeer::class.java,
            ContentValues().apply { put("userName", userName) },
            "account = ? and uid = ?", account, uid.toString()
        )
        if (changed > 0) notifyChange()
    }

    private fun savePeer(peer: PrivateChatPeer) {
        check(peer.saveOrUpdate("account = ? and uid = ?", peer.account, peer.uid.toString()))
    }

    private fun findConversation(account: String, peerId: Long): List<PrivateMessage> =
        LitePal.where("account = ? and peerId = ?", account, peerId.toString()).find()

    private fun markSent(message: PrivateMessage, messageId: Long) {
        update("id = ?", message.id.toString()) {
            put("messageId", messageId)
            put("status", PrivateMessage.STATUS_SENT)
        }
    }

    private fun update(vararg conditions: String, values: ContentValues.() -> Unit): Int =
        LitePal.updateAll(
            PrivateMessage::class.java,
            ContentValues().apply(values),
            *conditions
        )

    private fun notifyChange() = changes.update { it + 1 }

    private fun <T> observe(query: () -> T): Flow<T> =
        changes.map { query() }.flowOn(Dispatchers.IO)

    private val MessageOrder = compareBy<PrivateMessage>({ it.timeSeconds }, { it.recordId }, { it.id })
}
