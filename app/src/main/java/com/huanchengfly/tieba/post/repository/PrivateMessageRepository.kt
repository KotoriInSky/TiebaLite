package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.snapshotFlow
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.im.ImServerException
import com.huanchengfly.tieba.post.api.im.ImSession
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.PrivateChatPeer
import com.huanchengfly.tieba.post.models.database.PrivateMessage
import com.huanchengfly.tieba.post.utils.AccountUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

@Immutable
data class Conversation(
    val peer: PrivateChatPeer,
    val lastMessage: PrivateMessage,
    val unreadCount: Int,
)

sealed interface ChatConnection {
    /** The user has to agree first, because the login is not encrypted. */
    data object NeedsConsent : ChatConnection
    data object LoggedOut : ChatConnection
    data object Connecting : ChatConnection
    data object Online : ChatConnection
    data class Offline(val message: String, val willRetry: Boolean) : ChatConnection
}

@OptIn(ExperimentalCoroutinesApi::class)
object PrivateMessageRepository {
    private class ActiveSession(val account: String, val session: ImSession)

    private val consentKey = booleanPreferencesKey("private_message_risk_accepted")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeSession = MutableStateFlow<ActiveSession?>(null)
    private val reconnects = MutableStateFlow(0)
    private val disconnects = MutableStateFlow(0)
    private val mutableSendErrors = MutableSharedFlow<String>(extraBufferCapacity = 1)

    private val account: Flow<Account?> =
        snapshotFlow { AccountUtil.currentAccount }.distinctUntilChangedBy { it?.uid to it?.bduss }

    private val consent: Flow<Boolean>
        get() = App.INSTANCE.dataStore.data.map { it[consentKey] == true }.distinctUntilChanged()

    /**
     * The connection only exists while this is collected, which the chat pages do while they are
     * visible. The delay keeps it open when the user goes from one chat page to another.
     */
    val connection: StateFlow<ChatConnection> by lazy {
        combine(account, consent, reconnects) { account, consent, _ -> account to consent }
            .flatMapLatest { (account, consent) ->
                when {
                    account == null -> flowOf(ChatConnection.LoggedOut)
                    !consent -> flowOf(ChatConnection.NeedsConsent)
                    else -> stayConnected(account)
                }
            }
            .stateIn(
                scope,
                whileCollected(LINGER_MILLIS, disconnects),
                ChatConnection.Connecting
            )
    }

    /** What stands in the way of a connection, or null. Collecting this does not open one. */
    val obstacle: Flow<ChatConnection?>
        get() = combine(account, consent) { account, consent ->
            when {
                account == null -> ChatConnection.LoggedOut
                !consent -> ChatConnection.NeedsConsent
                else -> null
            }
        }.distinctUntilChanged()

    /** Why the last message could not be sent. */
    val sendErrors: SharedFlow<String> = mutableSendErrors.asSharedFlow()

    val conversations: Flow<List<Conversation>> = account.flatMapLatest {
        if (it == null) flowOf(emptyList()) else PrivateMessageStore.conversations(it.uid)
    }

    /** Newest first. */
    fun messages(peerId: Long): Flow<List<PrivateMessage>> = account.flatMapLatest {
        if (it == null) flowOf(emptyList()) else PrivateMessageStore.messages(it.uid, peerId)
    }

    fun acceptRisk() {
        scope.launch { App.INSTANCE.dataStore.edit { it[consentKey] = true } }
    }

    fun reconnect() = reconnects.update { it + 1 }

    /** Closes the connection as soon as nothing collects it, without the usual delay. */
    fun disconnect() = disconnects.update { it + 1 }

    fun markRead(peerId: Long) {
        val account = AccountUtil.currentAccount?.uid ?: return
        scope.launch { PrivateMessageStore.markRead(account, peerId) }
    }

    fun sendText(peer: PrivateChatPeer, text: String) {
        val account = AccountUtil.currentAccount?.uid ?: return
        scope.launch {
            deliver(
                PrivateMessageStore.addOutgoing(account, peer, ImSession.MESSAGE_TYPE_TEXT, text)
            )
        }
    }

    /** Keeps the record ID, so the server can tell that it is the same message. */
    fun resend(message: PrivateMessage) {
        scope.launch {
            PrivateMessageStore.setStatus(message, PrivateMessage.STATUS_SENDING)
            deliver(message)
        }
    }

    private suspend fun deliver(message: PrivateMessage) {
        try {
            val session = activeSession.value?.takeIf { it.account == message.account }?.session
                ?: throw IOException(App.INSTANCE.getString(R.string.text_chat_not_connected))
            val messageId = session.sendText(message.peerId, message.content, message.recordId)
            PrivateMessageStore.confirm(message, messageId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PrivateMessageStore.setStatus(message, PrivateMessage.STATUS_FAILED)
            mutableSendErrors.tryEmit(e.getErrorMessage())
        }
    }

    private fun stayConnected(account: Account): Flow<ChatConnection> = flow {
        PrivateMessageStore.failUnfinished(account.uid)
        var failures = 0
        while (true) {
            emit(ChatConnection.Connecting)
            val error = try {
                ImSession.open(account.bduss).use { session ->
                    fetchNew(session, account.uid)
                    activeSession.value = ActiveSession(account.uid, session)
                    failures = 0
                    emit(ChatConnection.Online)
                    while (true) {
                        session.awaitNotice(POLL_MILLIS)
                        fetchNew(session, account.uid)
                    }
                    @Suppress("UNREACHABLE_CODE")
                    null
                }
            } catch (e: IOException) {
                e
            } finally {
                activeSession.value = null
            }
            // Every attempt exposes the login, so they must not go on forever
            val willRetry = ++failures <= MAX_RETRIES
            emit(ChatConnection.Offline(error?.getErrorMessage().orEmpty(), willRetry))
            if (!willRetry) return@flow
            delay(FIRST_RETRY_MILLIS shl (failures - 1))
        }
    }.catch {
        // The server refused the login; trying again would not change that
        if (it !is ImServerException) throw it
        emit(ChatConnection.Offline(it.getErrorMessage(), willRetry = false))
    }

    private suspend fun fetchNew(session: ImSession, account: String) {
        val mailbox = session.mailbox ?: return
        val savedPosition = PrivateMessageStore.position(account)
        var position = savedPosition ?: 0L
        repeat(MAX_PAGES) { page ->
            var fetched = session.fetch(mailbox.groupId, position)
            if (fetched.msgList.isEmpty() && savedPosition == null && page == 0) {
                // Not every server version accepts a start at the very beginning
                position = (mailbox.lastMsgId - FIRST_FETCH_SIZE).coerceAtLeast(0)
                fetched = session.fetch(mailbox.groupId, position)
            }
            val lastId = fetched.msgList.lastOrNull()?.msgId ?: return
            if (lastId <= position) return
            position = lastId
            PrivateMessageStore.saveFetched(
                account = account,
                // What was there before this device is not news
                messages = fetched.msgList.mapNotNull {
                    it.toPrivateMessage(account, unread = savedPosition != null)
                },
                peers = fetched.msgList.mapNotNull { it.peer(account) },
                position = position
            )
            if (fetched.hasMore == 0 && position >= mailbox.lastMsgId) return
        }
    }

    private const val LINGER_MILLIS = 3_000L
    private const val POLL_MILLIS = 30_000L
    private const val FIRST_RETRY_MILLIS = 2_000L
    private const val MAX_RETRIES = 5
    private const val MAX_PAGES = 100
    private const val FIRST_FETCH_SIZE = 200
}

/**
 * Like [SharingStarted.WhileSubscribed] without a replay, but a new value of [stopRequests] skips
 * the [lingerMillis].
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun whileCollected(lingerMillis: Long, stopRequests: StateFlow<Int>) =
    SharingStarted { subscriptionCount ->
        var handledRequest = stopRequests.value
        var started = false
        combine(subscriptionCount, stopRequests) { count, request -> (count > 0) to request }
            .distinctUntilChanged()
            .transformLatest { (collected, request) ->
                if (collected) {
                    started = true
                    emit(SharingCommand.START)
                } else {
                    if (started && request == handledRequest) delay(lingerMillis)
                    handledRequest = request
                    if (started) {
                        started = false
                        emit(SharingCommand.STOP_AND_RESET_REPLAY_CACHE)
                    }
                }
            }
            .distinctUntilChanged()
    }
