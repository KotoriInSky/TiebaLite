package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.models.protos.addThread.AddThreadResponse
import com.huanchengfly.tieba.post.components.voice.UploadedVoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
        topicId: String = "",
        isHide: Int = 0,
        isRepostToDynamic: Boolean = false,
        isQuestion: Boolean = false,
        questionTagId: String = "",
        isCreateTag: Boolean = false,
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
                voice = voice,
                topicId = topicId,
                isHide = isHide,
                isRepostToDynamic = isRepostToDynamic,
                isQuestion = isQuestion,
                questionTagId = questionTagId,
                isCreateTag = isCreateTag,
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

/**
 * Merges optional thread metadata (`is_hide`, `content_statement`) with any existing `ext` JSON
 * payload (such as a rating thread's `score_info`). Returns an empty string when no extra fields
 * are needed so plain threads keep the exact default wire payload.
 */
fun buildNewThreadExtJson(
    scoreExtJson: String = "",
    isHide: Int = 0,
    contentStatement: String = "",
): String {
    val trimmedStatement = contentStatement.trim()
    if (scoreExtJson.isBlank() && isHide == 0 && trimmedStatement.isEmpty()) return ""

    val entries = LinkedHashMap<String, JsonElement>()
    if (scoreExtJson.isNotBlank()) {
        val parsed = runCatching { Json.parseToJsonElement(scoreExtJson) as? JsonObject }.getOrNull()
        parsed?.forEach { (k, v) -> entries[k] = v }
    }
    if (isHide != 0 || scoreExtJson.isNotBlank()) {
        entries["is_hide"] = JsonPrimitive(isHide)
    }
    if (trimmedStatement.isNotEmpty()) {
        entries["content_statement"] = JsonPrimitive(trimmedStatement)
    }
    return Json.encodeToString(JsonObject(entries))
}

/**
 * Ensures the chosen topic `#topicName#` is present in the thread content without duplicating it
 * if the user already typed or inserted it.
 */
fun appendTopicTagIfMissing(text: String, topicName: String?): String {
    val cleanTopic = topicName?.trim().orEmpty()
    if (cleanTopic.isEmpty()) return text
    val tag = "#$cleanTopic#"
    if (text.contains(tag)) return text
    return if (text.isBlank()) tag else "$tag\n$text"
}
