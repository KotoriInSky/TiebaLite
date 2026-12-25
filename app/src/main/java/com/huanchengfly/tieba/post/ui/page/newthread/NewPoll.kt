package com.huanchengfly.tieba.post.ui.page.newthread

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLEncoder

/** A poll to be created together with a thread. The limits are those of the official client. */
@Serializable
data class NewPoll(
    val title: String = "",
    val options: List<String> = listOf("", ""),
    val isMultiChoice: Boolean = false,
    val durationDays: Int = 7,
) {
    enum class Problem { NO_TITLE, TOO_FEW_OPTIONS, EMPTY_OPTION, DUPLICATE_OPTION }

    fun findProblem(): Problem? {
        val texts = options.map { it.trim() }
        return when {
            title.isBlank() -> Problem.NO_TITLE
            texts.size < MIN_OPTIONS -> Problem.TOO_FEW_OPTIONS
            texts.any { it.isEmpty() } -> Problem.EMPTY_OPTION
            texts.distinct().size < texts.size -> Problem.DUPLICATE_OPTION
            else -> null
        }
    }

    /** The markup that creates the poll when it is part of the content of a new thread. */
    fun toContentTag(): String {
        val data = PollData(
            title = title.trim(),
            expireType = durationDays,
            isMulti = if (isMultiChoice) 1 else 0,
            options = options.mapIndexed { index, text -> PollDataOption(index + 1, text.trim()) }
        )
        return "#(poll,${URLEncoder.encode(Json.encodeToString(data), "UTF-8")})"
    }

    companion object {
        const val MIN_OPTIONS = 2
        const val MAX_OPTIONS = 20
        const val MAX_TITLE_WIDTH = 40
        const val MAX_OPTION_WIDTH = 28
        const val NO_TIME_LIMIT = -1
        val DURATIONS = listOf(1, 7, 30, NO_TIME_LIMIT)

        /** Cuts [text] to [maxWidth], where a Chinese character counts as 2. */
        fun limitWidth(text: String, maxWidth: Int): String {
            var width = 0
            var end = 0
            while (end < text.length) {
                val codePoint = text.codePointAt(end)
                width += if (codePoint < 0x80) 1 else 2
                if (width > maxWidth) break
                end += Character.charCount(codePoint)
            }
            return text.substring(0, end)
        }
    }
}

@Serializable
private data class PollData(
    val title: String,
    @SerialName("expire_type") val expireType: Int,
    @SerialName("is_multi") val isMulti: Int,
    val options: List<PollDataOption>,
)

@Serializable
private data class PollDataOption(val id: Int, val text: String)
