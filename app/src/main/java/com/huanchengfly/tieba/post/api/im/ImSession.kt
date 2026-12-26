package com.huanchengfly.tieba.post.api.im

import com.huanchengfly.tieba.post.api.ClientVersion
import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgRequest
import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgRequestData
import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgResponse
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgRequest
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgRequestData
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgResponse
import com.huanchengfly.tieba.post.api.models.protos.im.ImError
import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupCursor
import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupInfo
import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupMessages
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoRequest
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoRequestData
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.Closeable
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** The message server answered, but refused the request. */
class ImServerException(val code: Int, message: String) : Exception(message)

/**
 * A connection to the message server for the account that logged in on it.
 *
 * The server offers no TLS. Everything after the login is encrypted by [ImCipher], but the login
 * itself carries the BDUSS in plain text, so [open] must only be called with the user's consent.
 */
internal class ImSession private constructor(private val cipher: ImCipher) : Closeable {
    private lateinit var socket: WebSocket
    private val opened = CompletableDeferred<Unit>()
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<ByteArray>>()
    private val notices = Channel<Unit>(Channel.CONFLATED)
    private val lastRequestId = AtomicInteger((System.currentTimeMillis() / 1000).toInt())

    @Volatile
    private var failure: IOException? = null

    /** The mailboxes with messages from users and from official accounts */
    var mailboxes: List<ImGroupInfo> = emptyList()
        private set

    /** Waits until the server reports something new. Returns false after [timeoutMillis]. */
    suspend fun awaitNotice(timeoutMillis: Long): Boolean =
        withTimeoutOrNull(timeoutMillis) { notices.receive() } != null

    /** Ends [awaitNotice] early. */
    fun wake() {
        notices.trySend(Unit)
    }

    /** The messages that follow [afterId], oldest first. There are none for an [afterId] of 0. */
    suspend fun fetch(mailboxId: Long, afterId: Long): ImGroupMessages {
        val request = GetGroupMsgRequest(
            cuid = CUID,
            data_ = GetGroupMsgRequestData(
                groupMids = listOf(ImGroupCursor(groupId = mailboxId, lastMsgId = afterId)),
                gettype = "1"
            )
        )
        val response =
            GetGroupMsgResponse.ADAPTER.decode(request(COMMAND_FETCH, request.encode(), cipher))
        response.error.throwIfFailed()
        val messages = response.data_?.groupMsg?.find { it.groupInfo?.groupId == mailboxId }
            ?: return ImGroupMessages()
        return messages.copy(msgList = messages.msgList.sortedBy { it.msgId })
    }

    /** Sends a text and returns the ID the server gave it. */
    suspend fun send(userId: Long, type: Int, content: String, recordId: Long): Long {
        val request = CommitPersonalMsgRequest(
            CommitPersonalMsgRequestData(
                toUid = userId,
                msgType = type,
                content = content,
                recordId = recordId
            )
        )
        val response =
            CommitPersonalMsgResponse.ADAPTER.decode(request(COMMAND_SEND, request.encode(), cipher))
        response.error.throwIfFailed()
        response.data_?.blockInfo?.let {
            if (it.blockErrno != 0) throw ImServerException(it.blockErrno, it.blockErrmsg)
        }
        return response.data_?.msgId?.takeIf { it != 0L }
            ?: throw ImServerException(0, response.error?.errmsg.orEmpty())
    }

    /** Disconnects at once. A regular close could wait a minute for the server to agree. */
    override fun close() {
        fail(IOException("Closed"))
        socket.cancel()
    }

    private suspend fun logIn(bduss: String) {
        val request = UpdateClientInfoRequest(
            cuid = CUID,
            data_ = UpdateClientInfoRequestData(
                bduss = bduss,
                device = DEVICE,
                secretKey = cipher.sealedSecret()
            )
        )
        val response =
            UpdateClientInfoResponse.ADAPTER.decode(request(COMMAND_LOG_IN, request.encode(), null))
        response.error.throwIfFailed()
        val data = response.data_
        if (data?.userInfo == null || data.userInfo.userId == 0L) {
            throw ImServerException(0, response.error?.errmsg.orEmpty())
        }
        mailboxes = data.groupInfo
            .filter { it.groupType == GROUP_TYPE_PRIVATE || it.groupType == GROUP_TYPE_OFFICIAL }
    }

    private suspend fun request(command: Int, body: ByteArray, cipher: ImCipher?): ByteArray {
        val requestId = lastRequestId.incrementAndGet()
        val answer = CompletableDeferred<ByteArray>()
        pending[requestId] = answer
        try {
            failure?.let { throw it }
            if (!socket.send(ImPacket(command, requestId, body).encode(cipher))) {
                throw failure ?: IOException("Not connected")
            }
            return withTimeoutOrNull(TIMEOUT_MILLIS) { answer.await() }
                ?: throw IOException("The message server did not answer")
        } finally {
            pending.remove(requestId)
        }
    }

    private fun fail(error: IOException) {
        if (failure == null) failure = error
        opened.completeExceptionally(error)
        pending.values.forEach { it.completeExceptionally(error) }
        notices.close(error)
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            opened.complete(Unit)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            val packet = try {
                ImPacket.decode(bytes, cipher)
            } catch (e: IOException) {
                fail(e)
                webSocket.cancel()
                return
            }
            if (packet.command == COMMAND_NOTICE) {
                notices.trySend(Unit)
            } else {
                pending[packet.requestId]?.complete(packet.body)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            fail(IOException("The message server closed the connection"))
            webSocket.close(NORMAL_CLOSURE, null)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            fail(t as? IOException ?: IOException(t))
        }
    }

    companion object {
        const val URL = "ws://im.tieba.baidu.com:8000"
        const val MESSAGE_TYPE_TEXT = 1
        const val MESSAGE_TYPE_PICTURE = 2
        const val MESSAGE_TYPE_VOICE = 3
        const val GROUP_TYPE_PRIVATE = 6
        const val GROUP_TYPE_OFFICIAL = 30

        private const val COMMAND_LOG_IN = 1001
        private const val COMMAND_FETCH = 202003
        private const val COMMAND_NOTICE = 202006
        private const val COMMAND_SEND = 205001
        private const val NORMAL_CLOSURE = 1000
        private const val TIMEOUT_MILLIS = 15_000L
        private const val SECRET_SIZE = 32

        private val VERSION = ClientVersion.TIEBA_V12.version
        private val CUID = "-|com.baidu.tieba$VERSION"
        private val DEVICE = """{"_client_type":"2","_client_version":"$VERSION"}"""

        internal val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
                .pingInterval(30, TimeUnit.SECONDS)
                .addInterceptor(ExtensionInterceptor)
                .build()
        }

        /** Connects and logs in. The [bduss] travels unencrypted. */
        suspend fun open(
            bduss: String,
            url: String = URL,
            client: OkHttpClient = httpClient,
            cipher: ImCipher = ImCipher(ByteArray(SECRET_SIZE).also(SecureRandom()::nextBytes)),
        ): ImSession {
            val session = ImSession(cipher)
            session.socket =
                client.newWebSocket(Request.Builder().url(url).build(), session.listener)
            try {
                session.opened.await()
                session.logIn(bduss)
            } catch (e: Throwable) {
                session.close()
                throw e
            }
            return session
        }

        private fun ImError?.throwIfFailed() {
            if (this != null && errorno != 0) throw ImServerException(errorno, errmsg)
        }
    }

    /**
     * The server wants its own protocol version in the header where OkHttp negotiates compression,
     * and OkHttp refuses connections that answer with an extension it does not know.
     */
    private object ExtensionInterceptor : Interceptor {
        private const val HEADER = "Sec-WebSocket-Extensions"

        override fun intercept(chain: Interceptor.Chain): Response =
            chain.proceed(
                chain.request().newBuilder().header(HEADER, "im_version=2.3").build()
            ).newBuilder().removeHeader(HEADER).build()
    }
}
