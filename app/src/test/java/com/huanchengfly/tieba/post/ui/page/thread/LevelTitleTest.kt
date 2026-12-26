package com.huanchengfly.tieba.post.ui.page.thread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LevelTitleTest {
    @Test
    fun `titles are complete, however long`() {
        assertEquals("铁杆吧友", levelTitle("铁杆吧友"))
        assertEquals("终界呼唤", levelTitle(" 终界呼唤 "))
        assertEquals("一二三😀五六七八九十", levelTitle("一二三😀五六七八九十"))
    }

    @Test
    fun `without a title there is nothing to show`() {
        assertNull(levelTitle(null))
        assertNull(levelTitle(""))
        assertNull(levelTitle(" "))
    }
}
