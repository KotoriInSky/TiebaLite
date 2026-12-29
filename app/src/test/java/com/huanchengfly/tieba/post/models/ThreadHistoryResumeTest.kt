package com.huanchengfly.tieba.post.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThreadHistoryResumeTest {
    @Test
    fun returnsLastReadFloorWhenPidAndFloorAboveFirst() {
        val bean = ThreadHistoryInfoBean(
            isSeeLz = true,
            pid = "123456789",
            forumName = "test",
            floor = "42",
        )
        assertEquals(
            LastReadFloor(postId = 123456789L, floor = 42, isSeeLz = true),
            bean.toLastReadFloorOrNull()
        )
    }

    @Test
    fun returnsNullForFirstFloorOrInvalidValues() {
        assertNull(ThreadHistoryInfoBean(pid = "123", floor = "1").toLastReadFloorOrNull())
        assertNull(ThreadHistoryInfoBean(pid = "123", floor = "0").toLastReadFloorOrNull())
        assertNull(ThreadHistoryInfoBean(pid = "0", floor = "15").toLastReadFloorOrNull())
        assertNull(ThreadHistoryInfoBean(pid = null, floor = "15").toLastReadFloorOrNull())
        assertNull(ThreadHistoryInfoBean(pid = "abc", floor = "15").toLastReadFloorOrNull())
        assertNull(ThreadHistoryInfoBean(pid = "123", floor = null).toLastReadFloorOrNull())
    }
}
