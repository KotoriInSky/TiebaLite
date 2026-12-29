package com.huanchengfly.tieba.post.models

import kotlinx.serialization.Serializable

@Serializable
data class ThreadHistoryInfoBean(
    val isSeeLz: Boolean = false,
    val pid: String? = null,
    val forumName: String? = null,
    val floor: String? = null,
) : BaseBean()

data class LastReadFloor(
    val postId: Long,
    val floor: Int,
    val isSeeLz: Boolean,
)

fun ThreadHistoryInfoBean.toLastReadFloorOrNull(): LastReadFloor? {
    val parsedPid = pid?.toLongOrNull()?.takeIf { it > 0L } ?: return null
    val parsedFloor = floor?.toIntOrNull()?.takeIf { it > 1 } ?: return null
    return LastReadFloor(
        postId = parsedPid,
        floor = parsedFloor,
        isSeeLz = isSeeLz,
    )
}