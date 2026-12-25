package com.huanchengfly.tieba.post.ui.page.newthread

import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.repository.toContentTag
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Something to be rated in a new rating thread. */
@Serializable
data class NewScoreItem(
    val name: String = "",
    val description: String = "",
    // Access to a picked image ends with the app process, so a draft can not keep it
    @Transient val imageUri: String? = null,
)

/** The ratings to be created together with a thread. The limits are those of the official client. */
@Serializable
data class NewScore(
    val items: List<NewScoreItem> = emptyList(),
    /** The forum level needed to rate, or 0. */
    val levelLimit: Int = 0,
) {
    enum class Problem {
        TITLE_LENGTH, TEXT_TOO_LONG, TOO_FEW_ITEMS, NO_NAME, DUPLICATE_NAME, NO_IMAGE;

        /** Whether it has to be solved in the thread itself and not in the rating items. */
        val isInThread: Boolean
            get() = this == TITLE_LENGTH || this == TEXT_TOO_LONG
    }

    val isEmpty: Boolean
        get() = items.isEmpty()

    fun findProblem(): Problem? {
        val names = items.map { item -> item.name.filterNot { it.isWhitespace() } }
        return when {
            items.size < MIN_ITEMS -> Problem.TOO_FEW_ITEMS
            names.any { it.isEmpty() } -> Problem.NO_NAME
            names.distinct().size < names.size -> Problem.DUPLICATE_NAME
            items.any { it.imageUri == null } -> Problem.NO_IMAGE
            else -> null
        }
    }

    /** Like [findProblem], including the [title] and [text] of the thread. */
    fun findProblem(title: String, text: String): Problem? = when {
        lengthOf(title.trim()) !in TITLE_LENGTH -> Problem.TITLE_LENGTH
        lengthOf(text.trim()) > MAX_TEXT_LENGTH -> Problem.TEXT_TOO_LONG
        else -> findProblem()
    }

    /** The extra data that turns a new thread into a rating thread, given the picture of each item. */
    fun toExt(images: List<UploadPictureResultBean>): String {
        require(images.size == items.size)
        val data = ScoreExt(
            scoreInfo = ScoreInfo(
                items = items.zip(images) { item, image ->
                    ScoreInfoItem(
                        title = item.name.trim(),
                        content = item.description.trim(),
                        pic = image.toContentTag(),
                        picSource = image.picId.orEmpty()
                    )
                },
                levelLimit = levelLimit
            ),
            isHide = 0,
            needFollowForum = 0
        )
        return Json.encodeToString(data)
    }

    companion object {
        const val MIN_ITEMS = 3
        const val MAX_ITEMS = 50
        const val MAX_NAME_LENGTH = 18
        const val MAX_DESCRIPTION_LENGTH = 20
        const val MAX_LEVEL_LIMIT = 18
        const val MAX_TEXT_LENGTH = 100
        val TITLE_LENGTH = 5..15

        private val EMOTICON = Regex("""#\([^()]+\)""")

        /** Counts an emoticon as one character. */
        private fun lengthOf(text: String): Int =
            EMOTICON.replace(text, "#").let { it.codePointCount(0, it.length) }

        /** Removes emoji, which the names of rating items may not contain, and what is too long. */
        fun cleanName(text: String): String = limitLength(
            buildString {
                text.codePoints().forEach { if (!isEmoji(it)) appendCodePoint(it) }
            },
            MAX_NAME_LENGTH
        )

        fun limitLength(text: String, maxLength: Int): String =
            if (text.codePointCount(0, text.length) <= maxLength) {
                text
            } else {
                text.substring(0, text.offsetByCodePoints(0, maxLength))
            }

        private fun isEmoji(codePoint: Int): Boolean =
            codePoint in 0x1F000..0x1FFFF || codePoint in 0x2122..0x2B55 ||
                    codePoint in EMOJI_PARTS

        // ©, ®, joiner, keycap, variation selector, and the emoji among the CJK signs
        private val EMOJI_PARTS =
            setOf(0xA9, 0xAE, 0x200D, 0x20E3, 0xFE0F, 0x3030, 0x303D, 0x3297, 0x3299)
    }
}

@Serializable
private data class ScoreExt(
    @SerialName("score_info") val scoreInfo: ScoreInfo,
    @SerialName("is_hide") val isHide: Int,
    @SerialName("need_follow_forum") val needFollowForum: Int,
)

@Serializable
private data class ScoreInfo(
    @SerialName("score_items") val items: List<ScoreInfoItem>,
    @SerialName("score_level_limit") val levelLimit: Int,
)

@Serializable
private data class ScoreInfoItem(
    val title: String,
    val content: String,
    val pic: String,
    @SerialName("pic_src") val picSource: String,
)
