package com.huanchengfly.tieba.post.api.models.protos

val ThreadInfo.poll: PollInfo?
    get() = (poll_info
        // A shared thread carries the poll of the original thread, which OriginThreadCard shows
        ?: origin_thread_info?.poll_info.takeIf { is_share_thread != 1 })
        ?.takeIf { it.choices.isNotEmpty() }

val OriginThreadInfo.poll: PollInfo?
    get() = poll_info?.takeIf { it.choices.isNotEmpty() }

val PostInfoList.poll: PollInfo?
    get() = poll_info?.takeIf { it.choices.isNotEmpty() }

private const val THREAD_TYPE_SCORE = 75

val ThreadInfo.isScoreThread: Boolean
    get() = threadType == THREAD_TYPE_SCORE

/** The options, including those of a two-sided poll. */
val PollInfo.choices: List<PollOption>
    get() = options.ifEmpty { listOfNotNull(two_options?.pros, two_options?.cons) }

val PollInfo.isMultiChoice: Boolean
    get() = is_multi == 1

val PollInfo.isVoted: Boolean
    get() = is_polled == 1

val PollInfo.votedOptionIds: Set<Int>
    get() = polled_value.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()

fun PollInfo.isEnded(nowSeconds: Long = System.currentTimeMillis() / 1000): Boolean =
    end_time in 1..nowSeconds

/** Share of all votes that went to [option], from 0 to 1. */
fun PollInfo.shareOf(option: PollOption): Float {
    val votes = total_poll.takeIf { it > 0 } ?: choices.sumOf { it.num }
    return if (votes <= 0) 0f else (option.num.toFloat() / votes).coerceIn(0f, 1f)
}

/** The server does not return new counts after a vote, so they are updated here. */
fun PollInfo.withVote(optionIds: Set<Int>): PollInfo {
    if (isVoted) return this
    fun PollOption.voted() = if (id in optionIds) copy(num = num + 1) else this
    return copy(
        is_polled = 1,
        polled_value = optionIds.joinToString(","),
        total_num = total_num + 1,
        total_poll = total_poll + optionIds.size,
        options = options.map { it.voted() },
        two_options = two_options?.let {
            it.copy(pros = it.pros?.voted(), cons = it.cons?.voted())
        }
    )
}

fun ThreadInfo.withVote(optionIds: Set<Int>): ThreadInfo =
    if (poll_info != null) {
        copy(poll_info = poll_info.withVote(optionIds))
    } else {
        copy(
            origin_thread_info = origin_thread_info?.let {
                it.copy(poll_info = it.poll_info?.withVote(optionIds))
            }
        )
    }
