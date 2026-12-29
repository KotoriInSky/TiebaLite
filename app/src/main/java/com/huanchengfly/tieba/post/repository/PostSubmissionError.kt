package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.Error
import com.huanchengfly.tieba.post.api.models.protos.Anti
import com.huanchengfly.tieba.post.api.models.protos.Error as ProtoError
import com.huanchengfly.tieba.post.api.models.protos.PostAntiInfo
import com.huanchengfly.tieba.post.api.models.protos.Toast
import com.huanchengfly.tieba.post.api.models.protos.VcodeInfo
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException

/** Shared error and anti-spam parsing for posting new threads and replies. */
object PostSubmissionError {
    internal const val ERROR_CODE_NOT_LOGGED_IN = 110001
    internal const val ERROR_CODE_RATE_LIMITED = 220034
    internal const val ERROR_CODE_INVALID_TBS = 230308

    /**
     * Whether the post/reply definitely was not created (either the server explicitly refused it,
     * or the request never left the device). After any other error, such as a read timeout or HTTP
     * 5xx, it may already have been created.
     */
    fun isDefiniteFailure(throwable: Throwable): Boolean = when (throwable) {
        is TiebaApiException,
        is TiebaNotLoggedInException -> true

        is NoConnectivityException -> !throwable.isTimeout
        else -> false
    }

    fun isNotLoggedInCode(code: Int): Boolean =
        code == ERROR_CODE_NOT_LOGGED_IN ||
                code == Error.ERROR_NOT_LOGGED_IN ||
                code == Error.ERROR_LOGGED_IN_EXPIRED

    fun fallbackMessageForCode(code: Int, isReply: Boolean = false): String? = when (code) {
        ERROR_CODE_NOT_LOGGED_IN,
        Error.ERROR_NOT_LOGGED_IN,
        Error.ERROR_LOGGED_IN_EXPIRED -> "登录状态已失效，请重新登录"

        ERROR_CODE_RATE_LIMITED ->
            if (isReply) "回贴过于频繁，请稍后再试" else "发贴过于频繁，请稍后再试"

        ERROR_CODE_INVALID_TBS ->
            if (isReply) "登录凭证（tbs）已失效，请刷新贴子后重试"
            else "登录凭证（tbs）已失效，请返回吧主页刷新后重试"

        else -> null
    }

    fun requiresVerification(info: PostAntiInfo?, anti: VcodeInfo?): Boolean =
        when (info?.need_vcode) {
            "1" -> true
            "0" -> false
            else -> !info?.vcode_md5.isNullOrEmpty() || !anti?.vcode_md5.isNullOrEmpty()
        }

    fun buildRejectionMessage(
        error: ProtoError?,
        info: PostAntiInfo?,
        antiStat: Anti?,
        toast: Toast?,
        msg: String,
        preMsg: String,
        extMsg: String,
        colorMsg: String,
        isReply: Boolean = false,
    ): String {
        val errorCode = error?.error_code ?: 0
        val userMsg = error?.user_msg?.trim().orEmpty()
        val errorMsg = error?.error_msg?.trim().orEmpty()
        val dataDetail = extractBaseDetail(info, antiStat, toast, msg, preMsg, extMsg, colorMsg)

        val primary = listOf(
            userMsg.takeUnless(::isGenericErrorText),
            errorMsg.takeUnless(::isGenericErrorText),
            dataDetail.takeIf { it.isNotEmpty() },
            fallbackMessageForCode(errorCode, isReply),
            userMsg.takeIf { it.isNotEmpty() },
            errorMsg.takeIf { it.isNotEmpty() },
        ).firstOrNull { !it.isNullOrBlank() } ?: "未知错误"

        return appendAntiExtras(primary, info, antiStat)
    }

    fun extractUnconfirmedDetail(
        info: PostAntiInfo?,
        antiStat: Anti?,
        toast: Toast?,
        msg: String,
        preMsg: String,
        extMsg: String,
        colorMsg: String,
    ): String {
        val base = extractBaseDetail(info, antiStat, toast, msg, preMsg, extMsg, colorMsg)
        return appendAntiExtras(base, info, antiStat)
    }

    private fun extractBaseDetail(
        info: PostAntiInfo?,
        antiStat: Anti?,
        toast: Toast?,
        msg: String,
        preMsg: String,
        extMsg: String,
        colorMsg: String,
    ): String {
        val toastText = toast?.content.orEmpty()
            .joinToString("") { it.text }
            .trim()
        val forbidInfo = antiStat?.forbid_info?.trim().orEmpty()
        val blockContent = info?.block_content?.trim().orEmpty()
        return listOf(
            blockContent,
            forbidInfo,
            toastText,
            msg.trim(),
            preMsg.trim(),
            extMsg.trim(),
            colorMsg.trim(),
        ).firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    private fun appendAntiExtras(base: String, info: PostAntiInfo?, antiStat: Anti?): String {
        val extras = buildList {
            val hitWords = info?.confilter_hitwords.orEmpty()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            if (hitWords.isNotEmpty() && hitWords.none { base.contains(it) }) {
                add("可能触发敏感词：${hitWords.joinToString("、")}")
            }
            val daysToFree = antiStat?.days_tofree ?: 0
            if (daysToFree > 0 && !base.contains("$daysToFree")) {
                add("预计还需 $daysToFree 天解封")
            }
        }
        return when {
            extras.isEmpty() -> base
            base.isEmpty() -> extras.joinToString("；")
            else -> "$base\n${extras.joinToString("；")}"
        }
    }

    private fun isGenericErrorText(text: String): Boolean {
        if (text.isBlank()) return true
        val lower = text.lowercase()
        return lower == "unknown error" ||
                lower == "system error" ||
                text == "未知错误" ||
                text == "系统错误"
    }
}
