package com.huanchengfly.tieba.post.api.retrofit.exception

import com.huanchengfly.tieba.post.api.Error.ERROR_NETWORK

class NoConnectivityException(
    msg: String = "无互联网连接",
    /** Whether the request may already have reached the server (e.g. a read timeout). */
    val isTimeout: Boolean = false,
) : TiebaLocalException(ERROR_NETWORK, msg) {
    override fun toString(): String {
        return "NoConnectivityException(message=$message, isTimeout=$isTimeout)"
    }
}