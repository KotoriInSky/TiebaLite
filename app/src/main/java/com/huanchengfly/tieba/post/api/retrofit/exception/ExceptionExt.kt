package com.huanchengfly.tieba.post.api.retrofit.exception

import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.Error
import retrofit2.HttpException

fun Throwable.getErrorCode(): Int {
    return when (this) {
        is TiebaException -> code
        is HttpException -> code()
        else -> Error.ERROR_UNKNOWN
    }
}

fun Throwable.getErrorMessage(): String {
    if (this is HttpException) {
        return runCatching { App.INSTANCE.getString(R.string.error_http, code()) }
            .getOrDefault("服务器返回异常（HTTP ${code()}）")
    }
    return if (message.isNullOrEmpty()) {
        runCatching { App.INSTANCE.getString(R.string.error_unknown) }
            .getOrDefault("未知错误")
    } else {
        message!!
    }
}