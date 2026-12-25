package com.huanchengfly.tieba.post.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TiebaEmoticonsTest {
    @Test
    fun panelOffersEachNameOnce() {
        val panel = TiebaEmoticons.panel
        assertEquals(103, panel.size)
        assertEquals(panel.size, panel.distinctBy { it.id }.size)
        assertEquals(panel.size, panel.distinctBy { it.name }.size)
    }

    @Test
    fun panelPicturesMatchTheNamesInPosts() {
        TiebaEmoticons.panel.forEach {
            assertEquals(it.id, TiebaEmoticons.idsByName[it.name])
            assertTrue(it.id in TiebaEmoticons.ids)
        }
        assertEquals("image_emoticon25", TiebaEmoticons.idsByName["滑稽"])
        assertEquals("image_emoticon31", TiebaEmoticons.idsByName["生气"])
    }

    @Test
    fun leavesOutEmojiOfOtherProducts() {
        assertTrue(TiebaEmoticons.ids.all { it.startsWith("image_emoticon") })
    }

    @Test
    fun namesAreRecognizedInText() {
        val regex = Regex(EmoticonUtil.getRegex(EmoticonUtil.EMOTICON_ALL_TYPE))
        TiebaEmoticons.panel.forEach {
            assertEquals(it.name, regex.matchEntire("#(${it.name})")?.groupValues?.get(1))
        }
    }
}
