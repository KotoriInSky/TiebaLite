package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.protos.Anti
import com.huanchengfly.tieba.post.api.models.protos.Error
import com.huanchengfly.tieba.post.api.models.protos.PostAntiInfo
import com.huanchengfly.tieba.post.api.models.protos.ReplyExp
import com.huanchengfly.tieba.post.api.models.protos.Toast
import com.huanchengfly.tieba.post.api.models.protos.ToastContent
import com.huanchengfly.tieba.post.api.models.protos.VcodeInfo
import com.huanchengfly.tieba.post.api.models.protos.addPost.AddPostResponse
import com.huanchengfly.tieba.post.api.models.protos.addPost.AddPostResponseData
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ProtoFailureResponseInterceptor
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test

class AddPostRepositoryTest {
    private fun result(data: AddPostResponseData?, error: Error? = null) =
        AddPostResponse(error = error, data_ = data).toAddPostResult(fallbackThreadId = "100")

    @Test
    fun readsPostedReplyIdsAndExp() {
        assertEquals(
            AddPostResult.Posted(threadId = "999", postId = "12345", expInc = "4"),
            result(AddPostResponseData(tid = "999", pid = "12345", exp = ReplyExp(inc = "4")))
        )
        assertEquals(
            AddPostResult.Posted(threadId = "100", postId = "12345", expInc = ""),
            result(AddPostResponseData(tid = "", pid = "12345"))
        )
        assertEquals(
            AddPostResult.Posted(threadId = "999", postId = "12345", expInc = ""),
            result(
                AddPostResponseData(
                    tid = "999",
                    pid = "12345",
                    anti = VcodeInfo(vcode_md5 = "unused")
                )
            )
        )
    }

    @Test
    fun detectsVerificationWithOrWithoutErrorCode() {
        assertEquals(
            AddPostResult.VerificationRequired,
            result(AddPostResponseData(info = PostAntiInfo(need_vcode = "1")))
        )
        assertEquals(
            AddPostResult.VerificationRequired,
            result(
                data = AddPostResponseData(anti = VcodeInfo(vcode_md5 = "xyz")),
                error = Error(error_code = 5, error_msg = "need vcode")
            )
        )
        assertEquals(
            AddPostResult.Rejected(220034, "回贴过于频繁，请稍后再试"),
            result(
                data = AddPostResponseData(
                    info = PostAntiInfo(need_vcode = "0", vcode_md5 = "unused"),
                    anti = VcodeInfo(vcode_md5 = "unused")
                ),
                error = Error(error_code = 220034, error_msg = "")
            )
        )
    }

    @Test
    fun extractsUserMsgAntiDetailsAndReplyCodeFallbacks() {
        assertEquals(
            AddPostResult.NotLoggedIn(110001, "登录状态已失效，请重新登录"),
            result(null, Error(error_code = 110001, error_msg = ""))
        )
        assertEquals(
            AddPostResult.Rejected(220034, "回贴过于频繁，请稍后再试"),
            result(null, Error(error_code = 220034, error_msg = ""))
        )
        assertEquals(
            AddPostResult.Rejected(230308, "登录凭证（tbs）已失效，请刷新贴子后重试"),
            result(null, Error(error_code = 230308, error_msg = "unknown error"))
        )
        assertEquals(
            AddPostResult.Rejected(301, "你已被本吧禁言\n可能触发敏感词：违禁词；预计还需 2 天解封"),
            result(
                AddPostResponseData(
                    info = PostAntiInfo(confilter_hitwords = listOf("违禁词")),
                    anti_stat = Anti(forbid_info = "你已被本吧禁言", days_tofree = 2)
                ),
                Error(error_code = 301, error_msg = "系统错误")
            )
        )
    }

    @Test
    fun missingPostIdIsUnconfirmedWithDetail() {
        assertEquals(AddPostResult.Unconfirmed(""), result(null))
        assertEquals(
            AddPostResult.Unconfirmed("回复审核中"),
            result(
                AddPostResponseData(
                    pid = "0",
                    toast = Toast(content = listOf(ToastContent(text = "回复审核中")))
                )
            )
        )
    }

    @Test
    fun interceptorPassesThroughAddPostErrors() {
        val response = AddPostResponse(
            error = Error(error_code = 5, error_msg = "need vcode"),
            data_ = AddPostResponseData(info = PostAntiInfo(need_vcode = "1"))
        )
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().body(Buffer().write(response.encode())).build())
            val client = OkHttpClient.Builder().addInterceptor(ProtoFailureResponseInterceptor).build()
            val req = Request.Builder().url(server.url("/c/c/post/add?cmd=309731")).build()
            client.newCall(req).execute().use {
                val decoded = AddPostResponse.ADAPTER.decode(it.body.bytes())
                assertEquals(AddPostResult.VerificationRequired, decoded.toAddPostResult())
            }
        }
    }
}
