package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Immutable
import org.litepal.crud.LitePalSupport

/** The server only hands out private messages once per position, so they are kept on the device. */
@Immutable
data class PrivateMessage(
    /** User ID of the account the message belongs to */
    val account: String = "",
    val peerId: Long = 0,
    /** 0 as long as the server has not confirmed the message */
    val messageId: Long = 0,
    /** Number the sending device gave the message within the conversation */
    val recordId: Long = 0,
    val outgoing: Boolean = false,
    val type: Int = 0,
    val content: String = "",
    val timeSeconds: Long = 0,
    val unread: Boolean = false,
    val status: Int = STATUS_SENT,
) : LitePalSupport() {
    val id: Long = 0L

    companion object {
        const val STATUS_SENT = 0
        const val STATUS_SENDING = 1
        const val STATUS_FAILED = 2
    }
}

@Immutable
data class PrivateChatPeer(
    val account: String = "",
    val uid: Long = 0,
    val name: String = "",
    val portrait: String = "",
) : LitePalSupport() {
    val id: Long = 0L
}

/** The last message an [account] fetched from the server. */
data class PrivateChatPosition(
    val account: String = "",
    val messageId: Long = 0,
) : LitePalSupport() {
    val id: Long = 0L
}
