package com.huanchengfly.tieba.post.api.im

import com.huanchengfly.tieba.post.api.ClientVersion
import com.huanchengfly.tieba.post.api.im.ChannelMessageApi.Companion.SDK_VERSION
import com.huanchengfly.tieba.post.api.im.ChannelMessageApi.Companion.TIEBA_APP_ID
import com.huanchengfly.tieba.post.api.models.protos.channel.LcmCommon
import com.huanchengfly.tieba.post.api.models.protos.channel.LcmRequest
import com.huanchengfly.tieba.post.api.models.protos.channel.LcmResponse
import com.huanchengfly.tieba.post.api.models.protos.channel.RpcData
import com.huanchengfly.tieba.post.api.models.protos.channel.RpcMeta
import com.huanchengfly.tieba.post.api.models.protos.channel.RpcRequestMeta
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okio.buffer
import okio.sink
import okio.source
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Allows one connection to [host]. */
internal data class ChannelPass(val token: String, val host: String, val port: Int)

/**
 * The permanent connection of the message service, which the official app uses to write into
 * channels. The value with which the official app proves that it runs on a trustworthy device is
 * left out: it can neither be had here nor should it be made up.
 */
internal class ChannelConnection private constructor(
    private val socket: Socket,
    private val bduss: String,
    private val deviceId: String,
) : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val source = socket.source().buffer()
    private val sink = socket.sink().buffer()
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<ChannelPacket>>()
    private val lastRequest = AtomicLong(System.currentTimeMillis() % 1_000_000 * 1_000)

    @Volatile
    private var failure: IOException? = null
    private var userKey = 0L
    private var originId = 0L
    private var role = 0

    val isOpen: Boolean get() = failure == null

    private fun start() {
        scope.launch {
            try {
                while (true) {
                    val packet = ChannelPacket.read(source)
                    // Without an answer in it, it is news that the history will bring anyway
                    packet.meta.response?.let { pending[it.logId]?.complete(packet) }
                }
            } catch (e: Exception) {
                fail(e as? IOException ?: IOException(e))
            }
        }
    }

    private suspend fun authorize(token: String) {
        val common = LcmCommon(
            cuid = deviceId,
            deviceType = "android",
            appId = "$TIEBA_APP_ID",
            appVersion = VERSION,
            sdkVersion = CONNECTION_SDK_VERSION
        )
        val interval = lcm(METHOD_AUTHORIZE) { it.copy(token = token, common = common) }
            .nextIntervalMs
        scope.launch {
            var next = interval
            while (true) {
                delay(next.coerceIn(MIN_PING_MILLIS, MAX_PING_MILLIS))
                next = try {
                    lcm(METHOD_PING) { it }.nextIntervalMs
                } catch (e: Exception) {
                    fail(e as? IOException ?: IOException(e))
                    break
                }
            }
        }
    }

    /** Must come first. Tells the server who is writing. */
    suspend fun logIn() {
        val answer = im(SERVICE_ACCOUNT, METHOD_LOG_IN) {
            put("device_id", "android_$deviceId")
            put("account_type", ACCOUNT_TYPE_BAIDU)
            put("token", bduss)
            put("version", 4)
            put("app_version", VERSION)
            put("tail", 0)
            put("timeout", 10)
            put("user_type", 0)
            put("rpc", """{"rpc_retry_time":0}""")
            putJsonObject("device_info") {
                put("app_version", VERSION)
                put("platform", "android")
                put("appid", "$TIEBA_APP_ID")
            }
        }
        userKey = answer.long("uk") ?: 0
        originId = ((answer["trigger_id"] as? JsonArray)?.firstOrNull() as? JsonPrimitive)
            ?.longOrNull ?: 0
        role = answer.long("role")?.toInt() ?: 0
    }

    suspend fun join(channelId: Long) {
        im(SERVICE_CHANNEL, METHOD_JOIN) {
            putAccount()
            put("mcast_id", channelId)
            put("msg_key", "")
            put("is_reliable", false)
        }
    }

    suspend fun quit(channelId: Long) {
        im(SERVICE_CHANNEL, METHOD_QUIT) {
            putAccount()
            put("mcast_id", channelId)
            put("msg_key", "")
        }
    }

    /** The [key] identifies the message and comes back with it in the history. */
    suspend fun send(channelId: Long, key: String, content: String) {
        im(SERVICE_CHANNEL, METHOD_SEND) {
            putAccount()
            put("mcast_id", channelId)
            put("role", role)
            put("token", bduss)
            put("account_type", ACCOUNT_TYPE_BAIDU)
            put("type", MESSAGE_TYPE_CHANNEL)
            put("content", content)
            put("msg_key", key)
        }
    }

    override fun close() = fail(IOException("Closed"))

    private fun JsonObjectBuilder.putAccount() {
        put("uk", userKey)
        put("origin_id", originId)
    }

    private suspend fun im(
        service: Long,
        method: Long,
        parameters: JsonObjectBuilder.() -> Unit,
    ): JsonObject {
        val body = buildJsonObject {
            put("method", method)
            put("appid", TIEBA_APP_ID)
            put("sdk_version", SDK_VERSION)
            parameters()
        }
        val payload = call(service, method, newLogId(service, method), body.toString().toByteArray())
        val answer = runCatching { Json.parseToJsonElement(payload.decodeToString()) }
            .getOrNull() as? JsonObject ?: throw IOException("Unreadable answer")
        val code = (answer["err_code"] as? JsonPrimitive)?.intOrNull
            ?: throw IOException("Unreadable answer")
        if (code != 0) {
            // The tips are meant for users, the message rather is not
            val message = listOf("tips_new", "tips", "msg").firstNotNullOfOrNull { name ->
                (answer[name] as? JsonPrimitive)?.contentOrNull?.takeIf(::isReason)
            }
            throw ChannelServerException(code, message.orEmpty())
        }
        return answer
    }

    private suspend fun lcm(method: Long, change: (LcmRequest) -> LcmRequest): LcmResponse {
        val logId = newLogId(SERVICE_CONNECTION, method)
        val request = change(LcmRequest(logId = logId, timestamp = System.currentTimeMillis()))
        val payload = call(SERVICE_CONNECTION, method, logId, RpcData(lcmRequest = request).encode())
        val response = RpcData.ADAPTER.decode(payload).lcmResponse
            ?: throw IOException("Unreadable answer")
        if (response.errorCode != 0) {
            throw ChannelServerException(response.errorCode, response.errorMsg)
        }
        return response
    }

    private suspend fun call(
        service: Long,
        method: Long,
        logId: Long,
        payload: ByteArray,
    ): ByteArray {
        val meta = RpcMeta(
            request = RpcRequestMeta(service, method, logId, needCommon = 1),
            correlationId = logId,
            acceptCompressType = 1
        )
        val answer = CompletableDeferred<ChannelPacket>()
        pending[logId] = answer
        try {
            failure?.let { throw it }
            withContext(Dispatchers.IO) {
                synchronized(sink) { ChannelPacket(meta, payload).write(sink) }
            }
            val packet = withTimeoutOrNull(TIMEOUT_MILLIS) { answer.await() }
                ?: throw IOException("The message server did not answer")
            packet.meta.response?.let {
                if (it.errorCode != 0) throw ChannelServerException(it.errorCode, it.errorText)
            }
            return packet.payload
        } finally {
            pending.remove(logId)
        }
    }

    private fun newLogId(service: Long, method: Long) =
        service * 1_000_000_000_000_000 + lastRequest.incrementAndGet() * 1_000 + method

    private fun fail(error: IOException) {
        if (failure == null) failure = error
        // Ends the blocking read
        runCatching { socket.close() }
        pending.values.forEach { it.completeExceptionally(error) }
        scope.cancel()
    }

    private fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

    companion object {
        private const val SERVICE_CONNECTION = 1L
        private const val SERVICE_ACCOUNT = 2L
        private const val SERVICE_CHANNEL = 3L
        private const val METHOD_AUTHORIZE = 1L
        private const val METHOD_PING = 3L
        private const val METHOD_LOG_IN = 50L
        private const val METHOD_SEND = 185L
        private const val METHOD_JOIN = 201L
        private const val METHOD_QUIT = 202L
        private const val ACCOUNT_TYPE_BAIDU = 1
        private const val MESSAGE_TYPE_CHANNEL = 81
        private const val TIMEOUT_MILLIS = 20_000L
        private const val MIN_PING_MILLIS = 10_000L
        private const val MAX_PING_MILLIS = 60_000L
        internal const val CONNECTION_SDK_VERSION = "3460016"
        private val VERSION = ClientVersion.TIEBA_V22.version

        /** Opens the connection, which does not tell yet whose it is. See [logIn]. */
        suspend fun open(
            pass: ChannelPass,
            bduss: String,
            deviceId: String,
            connect: (host: String, port: Int) -> Socket = ::connectSecurely,
        ): ChannelConnection {
            val socket = withContext(Dispatchers.IO) { connect(pass.host, pass.port) }
            val connection = ChannelConnection(socket, bduss, deviceId)
            try {
                connection.start()
                connection.authorize(pass.token)
            } catch (e: Throwable) {
                connection.close()
                throw e
            }
            return connection
        }

        private fun connectSecurely(host: String, port: Int): Socket {
            val plain = Socket()
            try {
                plain.connect(InetSocketAddress(host, port), TIMEOUT_MILLIS.toInt())
                plain.soTimeout = TIMEOUT_MILLIS.toInt()
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val socket = factory.createSocket(plain, host, port, true) as SSLSocket
                // Unlike HTTP clients a bare socket does not check the name by itself
                socket.sslParameters = socket.sslParameters.apply {
                    endpointIdentificationAlgorithm = "HTTPS"
                }
                socket.startHandshake()
                socket.soTimeout = 0
                return socket
            } catch (e: Throwable) {
                runCatching { plain.close() }
                throw e
            }
        }
    }
}
