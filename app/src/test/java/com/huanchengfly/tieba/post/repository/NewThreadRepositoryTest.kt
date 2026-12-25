package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.PicInfo
import com.huanchengfly.tieba.post.api.models.PicInfoItem
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.models.protos.PostAntiInfo
import com.huanchengfly.tieba.post.api.models.protos.VcodeInfo
import com.huanchengfly.tieba.post.api.models.protos.addThread.AddThreadResponse
import com.huanchengfly.tieba.post.api.models.protos.addThread.AddThreadResponseData
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class NewThreadRepositoryTest {
    private fun result(data: AddThreadResponseData?) =
        AddThreadResponse(data_ = data).toNewThreadResult()

    @Test
    fun readsThreadId() {
        assertEquals(
            NewThreadResult.Posted(9876543210L, "ok"),
            result(AddThreadResponseData(tid = "9876543210", msg = "ok"))
        )
    }

    @Test
    fun detectsVerificationRequest() {
        assertEquals(
            NewThreadResult.VerificationRequired,
            result(AddThreadResponseData(info = PostAntiInfo(need_vcode = "1")))
        )
        assertEquals(
            NewThreadResult.VerificationRequired,
            result(AddThreadResponseData(anti = VcodeInfo(vcode_md5 = "abc")))
        )
    }

    @Test
    fun missingThreadIdIsNotReportedAsFailureOrSuccess() {
        assertEquals(NewThreadResult.Unconfirmed(""), result(null))
        assertEquals(
            NewThreadResult.Unconfirmed("review"),
            result(AddThreadResponseData(tid = "0", msg = "review"))
        )
    }

    @Test
    fun onlyServerRefusalsAreDefiniteFailures() {
        assertTrue(
            NewThreadRepository.isDefiniteFailure(TiebaApiException(CommonResponse(5, "error")))
        )
        assertTrue(NewThreadRepository.isDefiniteFailure(TiebaNotLoggedInException()))
        assertFalse(NewThreadRepository.isDefiniteFailure(NoConnectivityException()))
        assertFalse(NewThreadRepository.isDefiniteFailure(SocketTimeoutException()))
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
