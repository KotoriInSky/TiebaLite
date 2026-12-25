package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.protos.addPollPost.AddPollPostResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

object PollRepository {
    fun vote(threadId: Long, forumId: Long, optionIds: Set<Int>): Flow<AddPollPostResponse> =
        TiebaApi.getInstance()
            .addPollPostFlow(threadId, forumId, optionIds.sorted())
            .onEach { it.throwIfFailed() }
}

/** The shared interceptor expects the error in field 1, but this response has it in field 2. */
internal fun AddPollPostResponse.throwIfFailed() {
    val data = data_
    val error = error
    if (data != null && data.error_code != 0) {
        throw TiebaApiException(CommonResponse(data.error_code, data.error_msg))
    }
    if (error != null && error.error_code != 0) {
        throw TiebaApiException(CommonResponse(error.error_code, error.error_msg))
    }
}
