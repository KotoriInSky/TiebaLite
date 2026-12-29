package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.PicInfo
import com.huanchengfly.tieba.post.api.models.PicInfoItem
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.models.protos.Anti
import com.huanchengfly.tieba.post.api.models.protos.Error
import com.huanchengfly.tieba.post.api.models.protos.PostAntiInfo
import com.huanchengfly.tieba.post.api.models.protos.Toast
import com.huanchengfly.tieba.post.api.models.protos.ToastContent
import com.huanchengfly.tieba.post.api.models.protos.VcodeInfo
import com.huanchengfly.tieba.post.api.models.protos.addThread.AddThreadResponse
import com.huanchengfly.tieba.post.api.models.protos.addThread.AddThreadResponseData
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ProtoFailureResponseInterceptor
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class NewThreadRepositoryTest {
    private fun result(data: AddThreadResponseData?, error: Error? = null) =
        AddThreadResponse(error = error, data_ = data).toNewThreadResult()

    @Test
    fun readsThreadId() {
        assertEquals(
            NewThreadResult.Posted(9876543210L, "ok"),
            result(AddThreadResponseData(tid = "9876543210", msg = "ok"))
        )
        assertEquals(
            NewThreadResult.Posted(9876543210L, "ok"),
            result(
                AddThreadResponseData(
                    tid = "9876543210",
                    msg = "ok",
                    anti = VcodeInfo(vcode_md5 = "unused")
                )
            )
        )
    }

    @Test
    fun detectsVerificationRequestWithOrWithoutErrorCode() {
        assertEquals(
            NewThreadResult.VerificationRequired,
            result(AddThreadResponseData(info = PostAntiInfo(need_vcode = "1")))
        )
        assertEquals(
            NewThreadResult.VerificationRequired,
            result(AddThreadResponseData(anti = VcodeInfo(vcode_md5 = "abc")))
        )
        assertEquals(
            NewThreadResult.VerificationRequired,
            result(
                data = AddThreadResponseData(info = PostAntiInfo(need_vcode = "1")),
                error = Error(error_code = 5, error_msg = "need vcode")
            )
        )
        assertEquals(
            NewThreadResult.Rejected(220034, "发贴过于频繁，请稍后再试"),
            result(
                data = AddThreadResponseData(
                    info = PostAntiInfo(need_vcode = "0", vcode_md5 = "unused"),
                    anti = VcodeInfo(vcode_md5 = "unused")
                ),
                error = Error(error_code = 220034, error_msg = "")
            )
        )
    }

    @Test
    fun extractsUserMsgAndAntiDetailsOnRejection() {
        assertEquals(
            NewThreadResult.Rejected(100, "本吧需要关注后才能发贴"),
            result(
                data = null,
                error = Error(error_code = 100, error_msg = "unknown error", user_msg = "本吧需要关注后才能发贴")
            )
        )
        assertEquals(
            NewThreadResult.Rejected(200, "账号在本吧被封禁\n预计还需 3 天解封"),
            result(
                data = AddThreadResponseData(
                    anti_stat = Anti(forbid_info = "账号在本吧被封禁", days_tofree = 3)
                ),
                error = Error(error_code = 200, error_msg = "")
            )
        )
        assertEquals(
            NewThreadResult.Rejected(300, "内容包含违规信息\n可能触发敏感词：违禁词A、违禁词B"),
            result(
                data = AddThreadResponseData(
                    info = PostAntiInfo(
                        block_content = "内容包含违规信息",
                        confilter_hitwords = listOf("违禁词A", "违禁词B", "违禁词A")
                    )
                ),
                error = Error(error_code = 300, error_msg = "系统错误")
            )
        )
    }

    @Test
    fun mapsKnownErrorCodesAndNotLoggedIn() {
        assertEquals(
            NewThreadResult.NotLoggedIn(110001, "登录状态已失效，请重新登录"),
            result(data = null, error = Error(error_code = 110001, error_msg = ""))
        )
        assertEquals(
            NewThreadResult.Rejected(220034, "发贴过于频繁，请稍后再试"),
            result(data = null, error = Error(error_code = 220034, error_msg = ""))
        )
        assertEquals(
            NewThreadResult.Rejected(230308, "登录凭证（tbs）已失效，请返回吧主页刷新后重试"),
            result(data = null, error = Error(error_code = 230308, error_msg = "unknown error"))
        )
    }

    @Test
    fun missingThreadIdUsesRicherDetailFields() {
        assertEquals(NewThreadResult.Unconfirmed(""), result(null))
        assertEquals(
            NewThreadResult.Unconfirmed("review"),
            result(AddThreadResponseData(tid = "0", msg = "review"))
        )
        assertEquals(
            NewThreadResult.Unconfirmed("贴子已进入人工审核"),
            result(
                AddThreadResponseData(
                    tid = "0",
                    toast = Toast(content = listOf(ToastContent(text = "贴子已进入"), ToastContent(text = "人工审核")))
                )
            )
        )
        assertEquals(
            NewThreadResult.Unconfirmed("预审提示"),
            result(AddThreadResponseData(tid = "0", pre_msg = "预审提示"))
        )
    }

    @Test
    fun distinguishesDefiniteFailureFromTimeout() {
        assertTrue(
            NewThreadRepository.isDefiniteFailure(TiebaApiException(CommonResponse(5, "error")))
        )
        assertTrue(NewThreadRepository.isDefiniteFailure(TiebaNotLoggedInException()))
        assertTrue(NewThreadRepository.isDefiniteFailure(NoConnectivityException(isTimeout = false)))
        assertFalse(NewThreadRepository.isDefiniteFailure(NoConnectivityException(isTimeout = true)))
        assertFalse(NewThreadRepository.isDefiniteFailure(SocketTimeoutException()))
    }

    @Test
    fun interceptorPassesThroughAddThreadAndPrefersUserMsgElsewhere() {
        val addThreadResp = AddThreadResponse(
            error = Error(error_code = 5, error_msg = "need vcode"),
            data_ = AddThreadResponseData(info = PostAntiInfo(need_vcode = "1"))
        )
        val otherErrorResp = AddThreadResponse(
            error = Error(error_code = 42, error_msg = "raw", user_msg = "用户可读提示")
        )
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().body(Buffer().write(addThreadResp.encode())).build())
            server.enqueue(MockResponse.Builder().body(Buffer().write(otherErrorResp.encode())).build())
            val client = OkHttpClient.Builder().addInterceptor(ProtoFailureResponseInterceptor).build()

            val addReq = Request.Builder().url(server.url("/c/c/thread/add?cmd=309730")).build()
            client.newCall(addReq).execute().use {
                val decoded = AddThreadResponse.ADAPTER.decode(it.body.bytes())
                assertEquals(NewThreadResult.VerificationRequired, decoded.toNewThreadResult())
            }

            val otherReq = Request.Builder().url(server.url("/c/f/frs/page?cmd=301001")).build()
            val thrown = runCatching { client.newCall(otherReq).execute() }.exceptionOrNull()
            assertTrue(thrown is TiebaApiException)
            assertEquals(42, (thrown as TiebaApiException).code)
            assertEquals("用户可读提示", thrown.message)
        }
    }

    @Test
    fun buildsContent() {
        val pic = PicInfoItem("800", "600", "0", "")
        val tag = UploadPictureResultBean(
            errorCode = "0",
            errorMsg = "",
            chunkNo = "1",
            picId = "abc",
            picInfo = PicInfo(pic, pic, pic)
        ).toContentTag()
        assertEquals("#(pic,abc,800,600)", tag)
        assertEquals("hi #(呵呵)\n$tag\n$tag", buildPostContent(" hi #(呵呵)\n", listOf(tag, tag)))
        assertEquals(tag, buildPostContent("  ", listOf(tag)))
        assertEquals("hi", buildPostContent("hi", emptyList()))
    }

    @Test
    fun draftSurvivesEncoding() {
        val draft = NewThreadDraft("标题", "第一行\n#(呵呵) \"引号\"")
        assertEquals(draft, NewThreadDraft.decode(draft.encode()))
        assertNull(NewThreadDraft.decode("plain text"))
        assertTrue(NewThreadDraft(" ", "\n").isEmpty)
    }
}
