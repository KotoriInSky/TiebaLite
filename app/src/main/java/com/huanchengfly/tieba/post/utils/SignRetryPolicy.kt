package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import retrofit2.HttpException
import java.io.IOException

/**
 * Decides which one-tap sign-in failures are worth another request.
 */
object SignRetryPolicy {
    const val MAX_RETRIES = 2L

    private const val ERROR_ALREADY_SIGNED = 160002

    /**
     * Only connection problems and server-side HTTP errors are retried. When the server answered
     * with an API error (banned, closed forum, rate limit...), asking again would not help and
     * could trigger risk control.
     *
     * @param retriesDone number of retries already made for this forum
     */
    fun shouldRetry(cause: Throwable, retriesDone: Long): Boolean {
        if (retriesDone >= MAX_RETRIES) return false
        return when (cause) {
            // Both extend IOException, so they have to be ruled out first
            is TiebaApiException, is TiebaNotLoggedInException -> false
            is HttpException -> cause.code() >= 500
            is IOException -> true
            else -> false
        }
    }

    /**
     * The request may have reached the server although its response was lost, in which case the
     * retry reports that the forum is already signed.
     */
    fun isAlreadySigned(cause: Throwable): Boolean =
        cause is TiebaApiException && cause.code == ERROR_ALREADY_SIGNED
}
