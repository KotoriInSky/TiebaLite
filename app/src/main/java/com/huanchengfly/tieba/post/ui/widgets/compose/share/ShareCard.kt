package com.huanchengfly.tieba.post.ui.widgets.compose.share

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.models.SearchThreadBean
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.PostInfoList
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.VideoInfo
import com.huanchengfly.tieba.post.api.models.protos.abstractText
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import com.huanchengfly.tieba.post.api.models.protos.resolvedAuthorId
import com.huanchengfly.tieba.post.ui.common.PbContentRender
import com.huanchengfly.tieba.post.ui.common.PicContentRender
import com.huanchengfly.tieba.post.ui.common.TextContentRender
import com.huanchengfly.tieba.post.ui.common.ThumbnailsContentRender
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

@Immutable
data class UserShareCard(
    val uid: Long,
    val name: String,
    val portrait: String = "",
    val avatar: String? = null,
    val intro: String = "",
    val tbAge: String = "",
    val concernNum: Int = 0,
    val fansNum: Int = 0,
    val totalAgreeNum: Long = 0,
    val badge: String = "",
) : ShareCard {
    override val url: String
        get() = buildString {
            append("https://tieba.baidu.com/home/main?")
            if (portrait.isNotBlank()) {
                append("id=")
                append(URLEncoder.encode(portrait, "UTF-8"))
                append('&')
            }
            append("uid=")
            append(uid)
        }
}

@Immutable
data class ReplyShareCard(
    val threadId: Long,
    val postId: Long,
    val floor: Int = 0,
    val forumName: String = "",
    val forumAvatar: String? = null,
    val threadTitle: String = "",
    val author: ShareAuthor? = null,
    val isLz: Boolean = false,
    /** May contain emoticons like #(name) */
    val text: String = "",
    val pictures: List<SharePicture> = emptyList(),
    val agreeNum: Long = 0,
    val isSubPost: Boolean = false,
) : ShareCard {
    override val url: String
        get() = if (postId > 0L) {
            "https://tieba.baidu.com/p/$threadId?pid=$postId"
        } else {
            "https://tieba.baidu.com/p/$threadId"
        }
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

fun User.toShareCard(): UserShareCard = UserShareCard(
    uid = id,
    name = nameShow.ifBlank { name },
    portrait = portrait,
    avatar = StringUtil.getAvatarUrl(portrait),
    intro = display_intro.ifBlank { intro },
    tbAge = tb_age,
    concernNum = concern_num,
    fansNum = fans_num,
    totalAgreeNum = total_agree_num.toLong(),
    badge = bazhu_grade?.desc?.takeIf { it.isNotBlank() }
        ?: new_god_data?.takeIf { it.status != 0 && it.field_name.isNotBlank() }?.field_name
        ?: ""
)

internal data class ExtractedShareContent(
    val text: String,
    val pictures: List<SharePicture>,
    val isVideo: Boolean,
)

internal fun extractShareContent(contents: List<PbContentRender>): ExtractedShareContent {
    val video = contents.firstNotNullOfOrNull { it as? VideoContentRender }
        ?.takeIf { it.picUrl.isNotBlank() }
    val text = contents.filterIsInstance<TextContentRender>()
        .joinToString("\n") { it.toString().trim() }
        .trim()
    val pictures = video?.let {
        listOf(SharePicture(it.picUrl, pictureRatio(it.width, it.height)))
    } ?: contents.flatMap { render ->
        when (render) {
            is PicContentRender -> listOf(
                SharePicture(render.picUrl, pictureRatio(render.width, render.height))
            )

            is ThumbnailsContentRender -> render.pics.map {
                SharePicture(it.picUrl, pictureRatio(it.width, it.height))
            }

            else -> emptyList()
        }
    }
    return ExtractedShareContent(text = text, pictures = pictures, isVideo = video != null)
}

fun Post.toReplyShareCard(
    threadId: Long,
    threadTitle: String,
    forumName: String,
    forumAvatar: String?,
    contents: List<PbContentRender>,
    threadAuthorId: Long? = null,
): ReplyShareCard {
    val extracted = extractShareContent(contents)
    val authorId = resolvedAuthorId
    return ReplyShareCard(
        threadId = threadId,
        postId = id,
        floor = floor,
        forumName = forumName,
        forumAvatar = forumAvatar,
        threadTitle = threadTitle,
        author = author?.toShareAuthor(),
        isLz = threadAuthorId != null && threadAuthorId != 0L && authorId == threadAuthorId,
        text = extracted.text,
        pictures = extracted.pictures,
        agreeNum = agree?.diffAgreeNum ?: 0L,
        isSubPost = false,
    )
}

fun SubPostList.toReplyShareCard(
    threadId: Long,
    floorPostId: Long,
    floor: Int,
    threadTitle: String,
    forumName: String,
    forumAvatar: String?,
    contents: List<PbContentRender>,
    threadAuthorId: Long? = null,
): ReplyShareCard {
    val extracted = extractShareContent(contents)
    val authorId = resolvedAuthorId
    return ReplyShareCard(
        threadId = threadId,
        postId = floorPostId,
        floor = floor,
        forumName = forumName,
        forumAvatar = forumAvatar,
        threadTitle = threadTitle,
        author = author?.toShareAuthor(),
        isLz = threadAuthorId != null && threadAuthorId != 0L && authorId == threadAuthorId,
        text = extracted.text,
        pictures = extracted.pictures,
        agreeNum = agree?.diffAgreeNum ?: 0L,
        isSubPost = true,
    )
}

/** The first post as it is shown on the page of the thread. */
fun ThreadShareCard.withContent(contents: List<PbContentRender>): ThreadShareCard {
    val extracted = extractShareContent(contents)
    return copy(
        text = extracted.text,
        pictures = extracted.pictures,
        isVideo = extracted.isVideo
    )
}
