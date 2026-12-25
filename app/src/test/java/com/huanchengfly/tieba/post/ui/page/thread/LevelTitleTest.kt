package com.huanchengfly.tieba.post.ui.page.thread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LevelTitleTest {
    @Test
    fun `short titles stay as they are`() {
        assertEquals("铁杆吧友", shortLevelName("铁杆吧友"))
        assertEquals("终界呼唤", shortLevelName(" 终界呼唤 "))
        assertEquals("一二三四五", shortLevelName("一二三四五"))
    }

    @Test
    fun `without a title there is nothing to show`() {
        assertNull(shortLevelName(null))
        assertNull(shortLevelName(""))
        assertNull(shortLevelName(" "))
    }

    @Test
    fun `long titles are shortened`() {
        assertEquals("一二三四…", shortLevelName("一二三四五六"))
    }

    @Test
    fun `an emoji is not cut in half`() {
        assertEquals("一二三😀…", shortLevelName("一二三😀五六"))
        assertEquals("一二三四😀", shortLevelName("一二三四😀"))
    }
}
