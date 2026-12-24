package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException

class SignRetryPolicyTest {
    private fun apiError(code: Int) = TiebaApiException(CommonResponse(code, "error"))

    private fun httpError(code: Int) =
        HttpException(Response.error<Any>(code, "".toResponseBody()))

    @Test
    fun retriesConnectionProblemsAndServerErrors() {
        assertTrue(SignRetryPolicy.shouldRetry(SocketTimeoutException(), 0))
        assertTrue(SignRetryPolicy.shouldRetry(NoConnectivityException(), 0))
        assertTrue(SignRetryPolicy.shouldRetry(httpError(502), 0))
    }

    @Test
    fun doesNotRetryAnswersThatWillNotChange() {
        assertFalse(SignRetryPolicy.shouldRetry(apiError(340006), 0))
        assertFalse(SignRetryPolicy.shouldRetry(apiError(160002), 0))
        assertFalse(SignRetryPolicy.shouldRetry(TiebaNotLoggedInException(), 0))
        assertFalse(SignRetryPolicy.shouldRetry(httpError(403), 0))
        assertFalse(SignRetryPolicy.shouldRetry(IllegalStateException(), 0))
    }

    @Test
    fun stopsAfterMaxRetries() {
        var requests = 0
        val result = runCatching {
            runBlocking {
                flow<Unit> {
                    requests++
                    throw SocketTimeoutException()
                }.retryWhen { e, done -> SignRetryPolicy.shouldRetry(e, done) }.first()
            }
        }
        assertTrue(result.exceptionOrNull() is SocketTimeoutException)
        assertEquals(3, requests)
    }

    @Test
    fun recognizesAlreadySigned() {
        assertTrue(SignRetryPolicy.isAlreadySigned(apiError(160002)))
        assertFalse(SignRetryPolicy.isAlreadySigned(apiError(340006)))
        assertFalse(SignRetryPolicy.isAlreadySigned(SocketTimeoutException()))
    }
}
