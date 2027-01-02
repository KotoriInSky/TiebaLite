package com.huanchengfly.tieba.post.api.retrofit.interceptors

import com.huanchengfly.tieba.post.api.Header
import com.huanchengfly.tieba.post.utils.AccountUtil
import okhttp3.Interceptor
import okhttp3.Response

object AddWebCookieInterceptor : Interceptor {
    internal fun buildWebCookie(
        rawCookie: String?,
        bduss: String?,
        sToken: String?,
    ): String {
        val trimmed = rawCookie?.trim().orEmpty()
        val parsedKeys = AccountUtil.parseCookie(trimmed).keys
            .mapTo(mutableSetOf()) { it.uppercase() }
        val parts = mutableListOf<String>()
        if (trimmed.isNotEmpty()) {
            parts += trimmed.trimEnd(';')
        }
        if (!bduss.isNullOrBlank() && "BDUSS" !in parsedKeys) {
            parts += "BDUSS=$bduss"
        }
        if (!sToken.isNullOrBlank() && "STOKEN" !in parsedKeys) {
            parts += "STOKEN=$sToken"
        }
        return parts.joinToString("; ")
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var headers = request.headers
        val httpUrl = request.url
        val body = request.body

        var addCookie = true
        val addCookieHeader = headers[Header.ADD_WEB_COOKIE]
        if (addCookieHeader != null) {
            if (addCookieHeader == Header.ADD_WEB_COOKIE_FALSE) addCookie = false
            headers = headers.newBuilder()
                .removeAll(Header.ADD_WEB_COOKIE)
                .build()
        }

        if (addCookie) {
            val cookie = buildWebCookie(
                rawCookie = AccountUtil.getCookie(),
                bduss = AccountUtil.getBduss(),
                sToken = AccountUtil.getSToken(),
            )
            headers = headers.newBuilder()
                .removeAll(Header.COOKIE)
                .add(Header.COOKIE, cookie)
                .build()
        }

        return chain.proceed(
            request.newBuilder()
                .headers(headers)
                .url(httpUrl)
                .method(request.method, body)
                .build()
        )
    }

}