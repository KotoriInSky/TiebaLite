package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.models.protos.addThread.AddThreadResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.components.voice.UploadedVoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

sealed interface NewThreadResult {
    data class Posted(val threadId: Long, val message: String) : NewThreadResult

    data object VerificationRequired : NewThreadResult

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
     * Whether the server definitely refused the thread. After any other error, such as a
     * timeout, the thread may have been created, so posting it again could duplicate it.
     */
    fun isDefiniteFailure(throwable: Throwable): Boolean =
        throwable is TiebaApiException || throwable is TiebaNotLoggedInException
}

internal fun AddThreadResponse.toNewThreadResult(): NewThreadResult {
    val data = data_
    val message = data?.msg.orEmpty()
    val threadId = data?.tid?.toLongOrNull() ?: 0L
    return when {
        threadId > 0L -> NewThreadResult.Posted(threadId, message)

        data?.info?.need_vcode == "1" ||
                !data?.info?.vcode_md5.isNullOrEmpty() ||
                !data?.anti?.vcode_md5.isNullOrEmpty() -> NewThreadResult.VerificationRequired

        else -> NewThreadResult.Unconfirmed(message)
    }
}

/** The markup that places an uploaded picture in the content of a post. */
fun UploadPictureResultBean.toContentTag(): String {
    // ImageUploader only returns results that carry picId and picInfo
    val originPic = checkNotNull(picInfo).originPic
    return "#(pic,$picId,${originPic.width},${originPic.height})"
}

fun buildPostContent(text: String, imageTags: List<String>): String =
    (listOf(text.trim()).filter { it.isNotEmpty() } + imageTags).joinToString("\n")
