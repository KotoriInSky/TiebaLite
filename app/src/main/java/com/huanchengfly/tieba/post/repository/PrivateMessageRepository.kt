package com.huanchengfly.tieba.post.repository

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.snapshotFlow
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.im.ImServerException
import com.huanchengfly.tieba.post.api.im.ImSession
import com.huanchengfly.tieba.post.api.models.PicInfo
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.components.ImageUploader
import com.huanchengfly.tieba.post.components.voice.RecordedVoice
import com.huanchengfly.tieba.post.components.voice.UploadedVoice
import com.huanchengfly.tieba.post.components.voice.VoicePurpose
import com.huanchengfly.tieba.post.components.voice.VoiceUploader
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.PrivateChatPeer
import com.huanchengfly.tieba.post.models.database.PrivateMessage
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.PostImageFile
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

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

    /** Counts the attempts to get new messages, whether they worked or not. */
    private val finishedFetches = MutableStateFlow(0)
    private var askedUserNamesAccount: String? = null
    private val askedUserNames = object : LinkedHashMap<Long, Unit>(MAX_ASKED_USER_NAMES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Unit>): Boolean =
            size > MAX_ASKED_USER_NAMES
    }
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

    /** Asks for new messages and returns once there is an answer. Only works while connected. */
    suspend fun refresh() {
        val before = finishedFetches.value
        val session = activeSession.value?.session
        when {
            session != null -> session.wake()
            connection.value is ChatConnection.Offline -> reconnect()
        }
        withTimeoutOrNull(REFRESH_TIMEOUT_MILLIS) { finishedFetches.first { it > before } }
    }

    /** Closes the connection as soon as nothing collects it, without the usual delay. */
    fun disconnect() = disconnects.update { it + 1 }

    /** Asks for the user names that were not saved, a few each time. */
    suspend fun loadUserNames(peers: List<PrivateChatPeer>) {
        val currentAccount = AccountUtil.currentAccount?.uid
        val targets = synchronized(askedUserNames) {
            if (askedUserNamesAccount != currentAccount) {
                askedUserNames.clear()
                askedUserNamesAccount = currentAccount
            }
            peers.asSequence()
                .filter { !it.official && it.userName == null && askedUserNames.put(it.uid, Unit) == null }
                .take(USER_NAMES_AT_ONCE)
                .toList()
        }
        targets.forEach { peer ->
            runCatchingExceptions {
                val user = TiebaApi.getInstance().userProfileFlow(peer.uid).first().data_?.user
                if (user != null) withContext(Dispatchers.IO) {
                    PrivateMessageStore.setUserName(peer.account, peer.uid, user.name)
                }
            }
        }
    }

    fun markRead(peerId: Long) {
        val account = AccountUtil.currentAccount?.uid ?: return
        scope.launch { PrivateMessageStore.markRead(account, peerId) }
    }

    fun sendText(peer: PrivateChatPeer, text: String) =
        send(peer, ImSession.MESSAGE_TYPE_TEXT, text)

    private fun send(peer: PrivateChatPeer, type: Int, content: String) {
        val account = AccountUtil.currentAccount?.uid ?: return
        scope.launch { deliver(PrivateMessageStore.addOutgoing(account, peer, type, content)) }
    }

    /** Goes on if the page is left. Returns false if the voice did not even become a message. */
    suspend fun sendVoice(peer: PrivateChatPeer, voice: RecordedVoice): Boolean {
        val account = AccountUtil.currentAccount?.uid ?: return false
        return scope.async {
            val content = try {
                voiceMessageContent(VoiceUploader.upload(voice, VoicePurpose.PrivateMessage))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableSendErrors.tryEmit(e.getErrorMessage())
                return@async false
            }
            voice.delete()
            val message = PrivateMessageStore
                .addOutgoing(account, peer, ImSession.MESSAGE_TYPE_VOICE, content)
            launch { deliver(message) }
            true
        }.await()
    }

    /** Throws if it did not work. */
    suspend fun uploadPicture(uri: String, asOrigin: Boolean): UploadPictureResultBean =
        withContext(Dispatchers.IO) {
            val image = PostImageFile.create(App.INSTANCE, Uri.parse(uri), asOrigin)
            try {
                // As in the official app, pictures belong to the mailbox with the private messages
                val mailbox = activeSession.value?.session?.mailboxes
                    ?.find { it.groupType == ImSession.GROUP_TYPE_PRIVATE }?.groupId ?: 0
                ImageUploader(
                    forumName = "",
                    groupId = "$mailbox",
                    watermarkType = ImageUploader.PIC_WATER_TYPE_NOT_SHOWN
                ).uploadSinglePicture(image.file.path, image.uploadAsOrigin)
            } finally {
                image.file.delete()
            }
        }

    fun sendPicture(peer: PrivateChatPeer, picture: UploadPictureResultBean) {
        val info = picture.picInfo ?: return
        send(peer, ImSession.MESSAGE_TYPE_PICTURE, pictureMessageContent(info))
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
            val messageId = session.send(
                message.peerId, message.type, message.content, message.recordId
            )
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
                    finishedFetches.update { it + 1 }
                    emit(ChatConnection.Online)
                    while (true) {
                        session.awaitNotice(POLL_MILLIS)
                        fetchNew(session, account.uid)
                        finishedFetches.update { it + 1 }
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
            finishedFetches.update { it + 1 }
            emit(ChatConnection.Offline(error?.getErrorMessage().orEmpty(), willRetry))
            if (!willRetry) return@flow
            delay(FIRST_RETRY_MILLIS shl (failures - 1))
        }
    }.catch {
        // The server refused the login; trying again would not change that
        if (it !is ImServerException) throw it
        finishedFetches.update { count -> count + 1 }
        emit(ChatConnection.Offline(it.getErrorMessage(), willRetry = false))
    }

    private suspend fun fetchNew(session: ImSession, account: String) {
        session.mailboxes.forEach { mailbox ->
            val savedPosition = PrivateMessageStore.position(account, mailbox.groupType)
            // What was there before this device is not news
            val readPosition = savedPosition ?: PrivateMessageStore.oldPosition(account)
            val isOfficial = mailbox.groupType == ImSession.GROUP_TYPE_OFFICIAL
            fetchFollowing(
                savedPosition = savedPosition,
                fetch = { session.fetch(mailbox.groupId, it) },
                save = { messages, position ->
                    PrivateMessageStore.saveFetched(
                        account = account,
                        mailboxType = mailbox.groupType,
                        messages = messages.mapNotNull {
                            val isNews = readPosition != null && it.msgId > readPosition
                            it.toPrivateMessage(account, unread = isNews)
                        },
                        peers = messages.mapNotNull { it.peer(account, isOfficial) },
                        position = position
                    )
                }
            )
        }
    }

    private const val LINGER_MILLIS = 3_000L
    private const val POLL_MILLIS = 30_000L
    private const val REFRESH_TIMEOUT_MILLIS = 15_000L
    private const val USER_NAMES_AT_ONCE = 20
    private const val MAX_ASKED_USER_NAMES = 500
    private const val FIRST_RETRY_MILLIS = 2_000L
    private const val MAX_RETRIES = 5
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

/** The same as from the official app. */
internal fun pictureMessageContent(picture: PicInfo): String = buildJsonArray {
    addJsonObject {
        put("big_src", picture.bigPic.picUrl)
        put("bsize", "${picture.smallPic.width},${picture.smallPic.height}")
        put("src", picture.smallPic.picUrl)
        put("type", "3")
    }
}.toString()

/** The same as from the official app, where the time is in seconds. */
internal fun voiceMessageContent(voice: UploadedVoice): String = buildJsonArray {
    addJsonObject {
        put("type", 10)
        put("during_time", voice.durationSeconds.toFloat())
        put("has_read", 0)
        put("isUploaded", true)
        put("voice_md5", voice.id)
    }
}.toString()
