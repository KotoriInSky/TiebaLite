package com.huanchengfly.tieba.post.ui.widgets.compose.share

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.models.SearchThreadBean
import com.huanchengfly.tieba.post.api.models.protos.PostInfoList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.VideoInfo
import com.huanchengfly.tieba.post.api.models.protos.abstractText
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import com.huanchengfly.tieba.post.ui.common.PbContentRender
import com.huanchengfly.tieba.post.ui.common.PicContentRender
import com.huanchengfly.tieba.post.ui.common.TextContentRender
import com.huanchengfly.tieba.post.ui.common.VideoContentRender
import com.huanchengfly.tieba.post.utils.StringUtil
import java.net.URLEncoder

/** What a shared picture shows, and the link it leads to. */
@Immutable
sealed interface ShareCard {
    val url: String
}

@Immutable
data class SharePicture(
    val url: String,
    /** Width by height, null if unknown */
    val ratio: Float? = null,
)

@Immutable
data class ShareAuthor(val name: String, val avatar: String?)

@Immutable
data class ThreadShareCard(
    val threadId: Long,
    val forumName: String,
    val title: String,
    /** May contain emoticons like #(name) */
    val text: String = "",
    val forumAvatar: String? = null,
    val author: ShareAuthor? = null,
    /** All pictures of the thread, or just the cover of its video */
    val pictures: List<SharePicture> = emptyList(),
    val isVideo: Boolean = false,
    val replyNum: Long = 0,
    val agreeNum: Long = 0,
) : ShareCard {
    override val url: String
        get() = "https://tieba.baidu.com/p/$threadId"
}

@Immutable
data class ForumShareCard(
    val forumName: String,
    val avatar: String? = null,
    val slogan: String = "",
    val memberNum: Int = 0,
    val threadNum: Int = 0,
) : ShareCard {
    /** Encoded, or many apps would end the link at the first Chinese character. */
    override val url: String
        get() = "https://tieba.baidu.com/f?kw=" + URLEncoder.encode(forumName, "UTF-8")
}

/** Threads without a title of their own repeat the beginning of their text as the title. */
internal fun ThreadShareCard.withoutRepeatedTitle(): ThreadShareCard {
    val start = title.trim().removeSuffix("...").removeSuffix("…").trim()
    return if (start.isNotEmpty() && text.trim().startsWith(start)) copy(title = "") else this
}

internal fun pictureRatio(width: Int, height: Int): Float? =
    if (width > 0 && height > 0) width.toFloat() / height else null

private fun User.toShareAuthor() =
    ShareAuthor(nameShow.ifBlank { name }, StringUtil.getAvatarUrl(portrait))

private fun VideoInfo.toCover(): List<SharePicture> = listOfNotNull(
    thumbnailUrl.takeIf { it.isNotBlank() }?.let {
        SharePicture(it, pictureRatio(thumbnailWidth, thumbnailHeight))
    }
)

fun ThreadInfo.toShareCard(): ThreadShareCard = ThreadShareCard(
    threadId = threadId.takeIf { it != 0L } ?: id,
    forumName = forumInfo?.name.orEmpty().ifEmpty { forumName },
    forumAvatar = forumInfo?.avatar,
    title = title,
    text = abstractText,
    author = author?.toShareAuthor(),
    pictures = videoInfo?.toCover() ?: media.map {
        SharePicture(it.bigPic.ifBlank { it.srcPic }, pictureRatio(it.width, it.height))
    },
    isVideo = videoInfo != null,
    replyNum = replyNum.toLong(),
    agreeNum = agreeNum.toLong()
)

fun PostInfoList.toShareCard(): ThreadShareCard = ThreadShareCard(
    threadId = thread_id,
    forumName = forum_name,
    title = title,
    text = abstractText,
    author = ShareAuthor(name_show.ifBlank { user_name }, StringUtil.getAvatarUrl(user_portrait)),
    pictures = video_info?.toCover() ?: media.map {
        SharePicture(it.bigPic.ifBlank { it.srcPic }, pictureRatio(it.width, it.height))
    },
    isVideo = video_info != null,
    replyNum = reply_num.toLong(),
    agreeNum = agree_num.toLong()
)

/** A result may be a reply. What is shared is always the thread. */
fun SearchThreadBean.ThreadInfoBean.toShareCard(): ThreadShareCard {
    val threadId = tid.toLongOrNull() ?: 0L
    mainPost?.let {
        return ThreadShareCard(
            threadId = threadId,
            forumName = forumName,
            forumAvatar = forumInfo.avatar,
            title = it.title,
            text = it.content
        )
    }
    return ThreadShareCard(
        threadId = threadId,
        forumName = forumName,
        forumAvatar = forumInfo.avatar,
        title = title,
        text = content,
        author = ShareAuthor(
            user.showNickname?.ifBlank { null } ?: user.userName.orEmpty(),
            StringUtil.getAvatarUrl(user.portrait)
        ),
        pictures = media.filter { it.type == "pic" }.mapNotNull { pic ->
            (pic.bigPic ?: pic.smallPic ?: pic.waterPic)?.let {
                SharePicture(
                    it,
                    pictureRatio(pic.width.toIntOrNull() ?: 0, pic.height.toIntOrNull() ?: 0)
                )
            }
        },
        replyNum = postNum.toLongOrNull() ?: 0,
        agreeNum = likeNum.toLongOrNull() ?: 0
    )
}

fun ForumInfo.toShareCard() = ForumShareCard(
    forumName = name,
    avatar = avatar,
    slogan = slogan,
    memberNum = member_num,
    threadNum = thread_num
)

/** The first post as it is shown on the page of the thread. */
fun ThreadShareCard.withContent(contents: List<PbContentRender>): ThreadShareCard {
    val video = contents.firstNotNullOfOrNull { it as? VideoContentRender }
        ?.takeIf { it.picUrl.isNotBlank() }
    return copy(
        text = contents.filterIsInstance<TextContentRender>()
            .joinToString("\n") { it.toString().trim() }
            .trim(),
        pictures = video?.let { listOf(SharePicture(it.picUrl, pictureRatio(it.width, it.height))) }
            ?: contents.filterIsInstance<PicContentRender>()
                .map { SharePicture(it.picUrl, pictureRatio(it.width, it.height)) },
        isVideo = video != null
    )
}
