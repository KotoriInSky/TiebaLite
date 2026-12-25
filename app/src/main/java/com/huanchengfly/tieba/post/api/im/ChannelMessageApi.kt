package com.huanchengfly.tieba.post.api.im

import com.huanchengfly.tieba.post.api.ClientVersion
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ConnectivityInterceptor
import com.huanchengfly.tieba.post.toMD5
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.io.IOException
import java.util.concurrent.TimeUnit

class ChannelServerException(override val code: Int, message: String) : TiebaException(message)

/** Some refusals come with the message "success". */
internal fun isReason(message: String) =
    message.isNotBlank() && !message.equals("success", ignoreCase = true)

/**
 * Reads the messages of chat channels. Unlike private messages they come over HTTPS, from the
 * message service that Tieba shares with other Baidu apps. [ChannelConnection] is for writing.
 */
internal class ChannelMessageApi(
    baseUrl: String = "https://pim.baidu.com/",
    client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(ConnectivityInterceptor)
        .build(),
) {
    private val service = Retrofit.Builder().baseUrl(baseUrl).client(client).build()
        .create(Service::class.java)

    /**
     * Returns the newest messages with an ID between [begin] and [end], up to [count] of them.
     */
    suspend fun fetch(
        bduss: String,
        deviceId: String,
        channelId: Long,
        begin: Long,
        end: Long,
        count: Int,
    ): List<JsonObject> = withContext(Dispatchers.IO) {
        val parameters = signed(
            mapOf(
                "appid" to JsonPrimitive(TIEBA_APP_ID),
                "mcast_id" to JsonPrimitive(channelId),
                "msgid_begin" to JsonPrimitive(begin),
                "msgid_end" to JsonPrimitive(end),
                // Counted from the end if negative
                "count" to JsonPrimitive(-count),
                "category" to JsonPrimitive(CATEGORY_CHANNEL),
                "app_version" to JsonPrimitive(ClientVersion.TIEBA_V22.version),
                "sdk_version" to JsonPrimitive(SDK_VERSION),
                "device_id" to JsonPrimitive(deviceId),
                "device_type" to JsonPrimitive(DEVICE_TYPE_ANDROID),
                "timestamp" to JsonPrimitive(System.currentTimeMillis() / 1000)
            )
        )
        val body = service.fetch(
            cookie = "BDUSS=$bduss",
            body = parameters.toString().toRequestBody(JSON_TYPE)
        ).string()
        val response = parse(body)
        response.throwIfRefused(response.code("err_code") ?: 0)
        (response["messages"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    }

    /** The server only takes messages from users who have entered the channel. */
    suspend fun enter(bduss: String, deviceId: String, channelId: Long) {
        val body = roomParameters(deviceId, channelId).toString().toRequestBody(JSON_TYPE)
        checkRoomAnswer { service.enter("BDUSS=$bduss", body) }
    }

    suspend fun exit(bduss: String, deviceId: String, channelId: Long) {
        val body = roomParameters(deviceId, channelId).toString().toRequestBody(JSON_TYPE)
        checkRoomAnswer { service.exit("BDUSS=$bduss", body) }
    }

    private suspend fun checkRoomAnswer(request: suspend () -> ResponseBody) =
        withContext(Dispatchers.IO) {
            val response = parse(request().string())
            response.throwIfRefused(response.code("error_code") ?: throw IOException())
        }

    private fun roomParameters(deviceId: String, channelId: Long) = signed(
        mapOf(
            "appid" to JsonPrimitive(TIEBA_APP_ID),
            "room_id" to JsonPrimitive(channelId),
            "app_version" to JsonPrimitive(ClientVersion.TIEBA_V22.version),
            "sdk_version" to JsonPrimitive(SDK_VERSION),
            "cuid" to JsonPrimitive(deviceId),
            "device_id" to JsonPrimitive(deviceId),
            "account_type" to JsonPrimitive(ACCOUNT_TYPE_BAIDU),
            "timestamp" to JsonPrimitive(System.currentTimeMillis() / 1000)
        )
    )

    /** Asks for access to the permanent connection. The account does not matter for it. */
    suspend fun requestPass(deviceId: String): ChannelPass = withContext(Dispatchers.IO) {
        val time = System.currentTimeMillis()
        val version = ChannelConnection.CONNECTION_SDK_VERSION
        val parameters = JsonObject(
            mapOf(
                "request_id" to JsonPrimitive("$time"),
                "cuid" to JsonPrimitive(deviceId),
                "device_type" to JsonPrimitive("android"),
                "app_id" to JsonPrimitive("$TIEBA_APP_ID"),
                "app_version" to JsonPrimitive(ClientVersion.TIEBA_V22.version),
                "sdk_version" to JsonPrimitive(version),
                "ts" to JsonPrimitive(time),
                "sign" to JsonPrimitive("$TIEBA_APP_ID${deviceId}android$time".toMD5().lowercase())
            )
        )
        val body = service.requestPass(parameters.toString().toRequestBody(JSON_TYPE)).string()
        val response = parse(body)
        response.throwIfRefused(response.code("error_code") ?: throw IOException())
        val token = response.text("token")?.takeIf(String::isNotEmpty) ?: throw IOException()
        // Whoever is at the other end gets the login, so it has to be Baidu
        val server = (response["protocols"] as? JsonArray).orEmpty()
            .filterIsInstance<JsonObject>()
            .firstOrNull {
                it.text("protocol") == "tls" && it.text("domain").orEmpty().endsWith(".baidu.com")
            }
        ChannelPass(
            token = token,
            host = server?.text("domain") ?: DEFAULT_HOST,
            port = server?.code("port") ?: DEFAULT_PORT
        )
    }

    private fun parse(body: String): JsonObject =
        runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: throw IOException()

    private fun JsonObject.text(name: String): String? =
        (this[name] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.code(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.throwIfRefused(code: Int) {
        if (code == 0) return
        val message = listOf("err_msg", "error_msg")
            .firstNotNullOfOrNull { name -> text(name)?.takeIf(::isReason) }
        throw ChannelServerException(code, message.orEmpty())
    }

    private interface Service {
        @POST("rest/3.0/im/fetch_mcast_msg_client")
        suspend fun fetch(
            @Header("Cookie") cookie: String,
            @Body body: RequestBody,
        ): ResponseBody

        @POST("rest/3.0/im/chatroom/enter_chatroom_client")
        suspend fun enter(
            @Header("Cookie") cookie: String,
            @Body body: RequestBody,
        ): ResponseBody

        @POST("rest/3.0/im/chatroom/exit_chatroom_client")
        suspend fun exit(
            @Header("Cookie") cookie: String,
            @Body body: RequestBody,
        ): ResponseBody

        @POST("rest/5.0/generate_lcm_token")
        suspend fun requestPass(@Body body: RequestBody): ResponseBody
    }

    companion object {
        internal const val TIEBA_APP_ID = 10773430L
        private const val CATEGORY_CHANNEL = 4
        private const val ACCOUNT_TYPE_BAIDU = 1
        private const val DEVICE_TYPE_ANDROID = 2
        internal const val SDK_VERSION = 11250036
        private const val DEFAULT_HOST = "lcs.baidu.com"
        private const val DEFAULT_PORT = 443
        private val JSON_TYPE = "application/json".toMediaType()

        internal fun signed(parameters: Map<String, JsonPrimitive>): JsonObject {
            val sign = sign(parameters.mapValues { it.value.content })
            return JsonObject(parameters + ("sign" to JsonPrimitive(sign)))
        }

        internal fun sign(parameters: Map<String, String>): String = parameters.toSortedMap()
            .entries.joinToString("") { (name, value) -> "$name=$value" }
            .toMD5()
            .lowercase()
    }
}
