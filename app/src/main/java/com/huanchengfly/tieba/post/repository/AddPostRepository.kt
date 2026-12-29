package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.addPost.AddPostResponse
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.components.voice.UploadedVoice
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

sealed interface AddPostResult {
    data class Posted(
        val threadId: String,
        val postId: String,
        val expInc: String,
    ) : AddPostResult

    data object VerificationRequired : AddPostResult

    /** The account is not logged in or the login session expired. */
    data class NotLoggedIn(val code: Int, val message: String) : AddPostResult

    /** The server explicitly refused the reply. */
    data class Rejected(val code: Int, val message: String) : AddPostResult

    /** The server reported no error but returned no post ID, e.g. when the reply is held for review. */
    data class Unconfirmed(val message: String) : AddPostResult
}

object AddPostRepository {
    fun addPost(
        content: String,
        forumId: Long,
        forumName: String,
        threadId: Long,
        tbs: String? = null,
        nameShow: String? = null,
        postId: Long? = null,
        subPostId: Long? = null,
        replyUserId: Long? = null,
        voice: UploadedVoice? = null,
    ): Flow<AddPostResult> =
        TiebaApi.getInstance()
            .addPostFlow(
                content,
                forumId.toString(),
                forumName,
                threadId.toString(),
                tbs,
                nameShow,
                postId?.toString(),
                subPostId?.toString(),
                replyUserId?.toString(),
                voice
            )
            .map { it.toAddPostResult(fallbackThreadId = threadId.toString()) }
            .onEach { result ->
                if (result !is AddPostResult.Posted) return@onEach
                val newPostId = result.postId.toLongOrNull() ?: return@onEach
                BlockedPosts.checkAfterPosting(
                    if (postId != null) {
                        PostedItem.SubPost(threadId, postId, newPostId)
                    } else {
                        PostedItem.Floor(threadId, newPostId)
                    }
                )
                GlobalScope.launch {
                    if (postId != null) {
                        emitGlobalEvent(
                            GlobalEvent.ReplySuccess(
                                threadId,
                                postId,
                                postId,
                                subPostId,
                                newPostId
                            )
                        )
                    } else {
                        emitGlobalEvent(GlobalEvent.ReplySuccess(threadId, newPostId))
                    }
                }
            }
}

internal fun AddPostResponse.toAddPostResult(fallbackThreadId: String = ""): AddPostResult {
    val data = data_
    val errorCode = error?.error_code ?: 0
    val newPostId = data?.pid?.toLongOrNull() ?: 0L

    if (errorCode == 0 && newPostId > 0L) {
        return AddPostResult.Posted(
            threadId = data?.tid?.ifBlank { fallbackThreadId } ?: fallbackThreadId,
            postId = newPostId.toString(),
            expInc = data?.exp?.inc.orEmpty(),
        )
    }

    if (PostSubmissionError.requiresVerification(data?.info, data?.anti)) {
        return AddPostResult.VerificationRequired
    }

    if (errorCode != 0) {
        val message = PostSubmissionError.buildRejectionMessage(
            error = error,
            info = data?.info,
            antiStat = data?.anti_stat,
            toast = data?.toast,
            msg = data?.msg.orEmpty(),
            preMsg = data?.pre_msg.orEmpty(),
            extMsg = data?.ext_msg.orEmpty(),
            colorMsg = data?.color_msg.orEmpty(),
            isReply = true,
        )
        return if (PostSubmissionError.isNotLoggedInCode(errorCode)) {
            AddPostResult.NotLoggedIn(errorCode, message)
        } else {
            AddPostResult.Rejected(errorCode, message)
        }
    }

    return AddPostResult.Unconfirmed(
        PostSubmissionError.extractUnconfirmedDetail(
            info = data?.info,
            antiStat = data?.anti_stat,
            toast = data?.toast,
            msg = data?.msg.orEmpty(),
            preMsg = data?.pre_msg.orEmpty(),
            extMsg = data?.ext_msg.orEmpty(),
            colorMsg = data?.color_msg.orEmpty(),
        )
    )
}
