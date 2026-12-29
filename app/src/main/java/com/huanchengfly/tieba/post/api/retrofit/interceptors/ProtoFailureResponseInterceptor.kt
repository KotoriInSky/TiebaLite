package com.huanchengfly.tieba.post.api.retrofit.interceptors

import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.protos.ProtoCommonResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import okhttp3.Interceptor
import okhttp3.Response

object ProtoFailureResponseInterceptor : Interceptor {
    /** These have their data where all the others have the error: it would be taken for one. */
    private val DATA_BEFORE_ERROR = setOf("/c/f/forum/getBawuInfo")

    /** Endpoints whose callers inspect both [ProtoCommonResponse.error] and response data (e.g. anti-spam/vcode info). */
    private val PASSTHROUGH_ERROR_PATHS = setOf("/c/c/thread/add", "/c/c/post/add")

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val path = chain.request().url.encodedPath
        if (path in DATA_BEFORE_ERROR || path in PASSTHROUGH_ERROR_PATHS) return response
        val body = response.body
        if (!response.isSuccessful || body == null || body.contentLength() == 0L) return response

        val inputStream = body.source().also {
            it.request(Long.MAX_VALUE)
        }.buffer.clone().inputStream()

        val protoCommonResponse = try {
            ProtoCommonResponse.ADAPTER.decode(inputStream)
        } catch (exception: Exception) {
            //如果返回内容解析失败, 说明它不是一个合法的 json
            //如果在拦截器抛出 MalformedJsonException 会导致 Retrofit 的异步请求一直卡着直到超时
            return response
        } finally {
            inputStream.close()
        }

        val error = protoCommonResponse.error
        if (error != null && error.error_code != 0) {
            val errorMsg = error.user_msg.ifBlank { error.error_msg }
            throw TiebaApiException(CommonResponse(error.error_code, errorMsg))
        }
        return response
    }
}