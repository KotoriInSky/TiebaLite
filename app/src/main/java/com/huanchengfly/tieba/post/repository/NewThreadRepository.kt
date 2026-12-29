package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.models.protos.addThread.AddThreadResponse
import com.huanchengfly.tieba.post.components.voice.UploadedVoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

sealed interface NewThreadResult {
    data class Posted(val threadId: Long, val message: String) : NewThreadResult

    data object VerificationRequired : NewThreadResult

    /** The account is not logged in or the login session expired. */
    data class NotLoggedIn(val code: Int, val message: String) : NewThreadResult

    /** The server explicitly refused the thread. */
    data class Rejected(val code: Int, val message: String) : NewThreadResult

    /** The server reported no error but returned no thread ID, e.g. when the thread is held for review. */
    data class Unconfirmed(val message: String) : NewThreadResult
}

object NewThreadRepository {
    fun addThread(
        title: String,
        content: String,
        forumId: Long,
        forumName: String,
        tbs: String? = null,
        ext: String = "",
        section: ForumSection? = null,
        voice: UploadedVoice? = null,
    ): Flow<NewThreadResult> =
        TiebaApi.getInstance()
            .addThreadFlow(
                title,
                content,
                forumId.toString(),
                forumName,
                tbs,
                ext = ext,
                tabId = section?.id ?: 0,
                tabName = section?.name.orEmpty(),
                voice = voice
            )
            .map { it.toNewThreadResult() }
            .onEach {
                if (it is NewThreadResult.Posted) {
                    BlockedPosts.checkAfterPosting(PostedItem.Thread(it.threadId))
                }
            }

    /**
     * Whether the thread definitely was not created (either the server explicitly refused it, or
     * the request never left the device). After any other error, such as a read timeout or HTTP
     * 5xx, the thread may have been created, so posting it again could duplicate it.
     */
    fun isDefiniteFailure(throwable: Throwable): Boolean =
        PostSubmissionError.isDefiniteFailure(throwable)
}

internal fun AddThreadResponse.toNewThreadResult(): NewThreadResult {
    val data = data_
    val errorCode = error?.error_code ?: 0
    val threadId = data?.tid?.toLongOrNull() ?: 0L

    if (errorCode == 0 && threadId > 0L) {
        return NewThreadResult.Posted(threadId, data?.msg.orEmpty())
    }

    if (PostSubmissionError.requiresVerification(data?.info, data?.anti)) {
        return NewThreadResult.VerificationRequired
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
            isReply = false,
        )
        return if (PostSubmissionError.isNotLoggedInCode(errorCode)) {
            NewThreadResult.NotLoggedIn(errorCode, message)
        } else {
            NewThreadResult.Rejected(errorCode, message)
        }
    }

    return NewThreadResult.Unconfirmed(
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

/** The markup that places an uploaded picture in the content of a post. */
fun UploadPictureResultBean.toContentTag(): String {
    // ImageUploader only returns results that carry picId and picInfo
    val originPic = checkNotNull(picInfo).originPic
    return "#(pic,$picId,${originPic.width},${originPic.height})"
}

fun buildPostContent(text: String, imageTags: List<String>): String =
    (listOf(text.trim()).filter { it.isNotEmpty() } + imageTags).joinToString("\n")
