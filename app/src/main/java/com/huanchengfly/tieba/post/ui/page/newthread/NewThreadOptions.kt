package com.huanchengfly.tieba.post.ui.page.newthread

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.Serializable

/** A topic selected in the thread composer (from `c/f/recommend/getSugTopic`). */
@Serializable
data class SelectedTopic(
    val id: String,
    val name: String,
    val discussNum: Long = 0L,
    val desc: String = "",
)

/** A grouped section of topics returned by `getSugTopic`. */
data class TopicGroup(
    val title: String,
    val topics: ImmutableList<SelectedTopic> = persistentListOf(),
)

/** Thread visibility range mapped to `is_hide` and `ext.is_hide`. */
enum class ThreadVisibility(val isHide: Int) {
    PUBLIC(0),
    PRIVATE(1);

    companion object {
        fun fromIsHide(isHide: Int): ThreadVisibility =
            if (isHide == 1) PRIVATE else PUBLIC
    }
}

/** A question-thread tag selected or newly created for `is_question=1`. */
@Serializable
data class SelectedQuestionTag(
    val id: String,
    val name: String,
    val isCreated: Boolean = false,
)

/** Built-in content declaration presets, merged with any server presets from `c/f/publisher/conf`. */
val DEFAULT_CONTENT_STATEMENTS: List<String> = listOf(
    "内容由AI生成",
    "虚构演绎，仅供娱乐",
    "个人观点，仅供参考",
    "内容源自网络",
    "原创内容，转载请注明出处",
)
